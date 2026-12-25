package com.shangkeschedule.data.api.webdav

import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.HttpClientFactory
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BasicAuthCredentials
import io.ktor.client.plugins.auth.providers.basic
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.SYSTEM

/** WebDAV URL 校验结果：默认要求 HTTPS，明文 HTTP 须由用户显式确认风险。 */
sealed interface WebDavUrlValidation {
    data object ValidHttps : WebDavUrlValidation
    data class RequiresInsecureConfirmation(val isPrivateOrLoopback: Boolean) : WebDavUrlValidation
    data object ValidAllowedHttp : WebDavUrlValidation
    data object Invalid : WebDavUrlValidation
}

/** 校验 WebDAV 服务地址（拒绝非法协议、缺失主机、内嵌凭据以及未经确认的明文 HTTP）。 */
fun validateWebDavUrl(rawUrl: String, allowInsecureHttp: Boolean = false): WebDavUrlValidation {
    val trimmed = rawUrl.trim()
    val parsed = if (trimmed.isNotEmpty()) runCatching { Url(trimmed) }.getOrNull() else null
    val validParsed = parsed?.takeIf {
        it.host.isNotBlank() && it.user == null && it.password == null
    }
    return if (validParsed == null) {
        WebDavUrlValidation.Invalid
    } else {
        when (validParsed.protocol.name.lowercase()) {
            "https" -> WebDavUrlValidation.ValidHttps
            "http" -> if (allowInsecureHttp) {
                WebDavUrlValidation.ValidAllowedHttp
            } else {
                WebDavUrlValidation.RequiresInsecureConfirmation(isPrivateOrLoopbackHost(validParsed.host))
            }
            else -> WebDavUrlValidation.Invalid
        }
    }
}

private fun isPrivateOrLoopbackHost(rawHost: String): Boolean {
    val host = rawHost.trim('[', ']').lowercase()
    return isLoopbackHost(host) || isPrivateIpv4Address(host)
}

private fun isPrivateIpv4Address(host: String): Boolean {
    val parts = host.split('.')
    val nums = if (parts.size == IPV4_SEGMENT_COUNT) parts.mapNotNull { it.toIntOrNull() } else emptyList()
    return nums.size == IPV4_SEGMENT_COUNT &&
        nums.all { it in 0..IPV4_MAX_OCTET } &&
        isPrivateIpv4(nums[0], nums[1])
}

private fun isLoopbackHost(host: String): Boolean =
    host in LOOPBACK_HOSTS || host.endsWith(".local")

private fun isPrivateIpv4(first: Int, second: Int): Boolean =
    first == PRIVATE_NET_10 ||
        first == LOOPBACK_NET_127 ||
        (first == PRIVATE_NET_172 && second in PRIVATE_NET_172_MIN_SECOND..PRIVATE_NET_172_MAX_SECOND) ||
        (first == PRIVATE_NET_192 && second == PRIVATE_NET_168)

private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "::1")

/** WebDAV 目录项（来自 PROPFIND Depth: 1）。 */
data class WebDavRemoteEntry(
    val name: String,
    val isDirectory: Boolean,
    val contentLength: Long,
    val lastModified: String? = null
)

/**
 * WebDAV 协议通信客户端
 * 职责：处理物理文件与目录的传输，支持多级目录级联创建。
 */
class WebDavClient(
    private val config: WebDavConfig
) {

    init {
        when (validateWebDavUrl(config.baseUrl, config.allowInsecureHttp)) {
            WebDavUrlValidation.ValidHttps,
            WebDavUrlValidation.ValidAllowedHttp -> Unit
            is WebDavUrlValidation.RequiresInsecureConfirmation ->
                throw IllegalArgumentException("WebDAV 默认要求 HTTPS；明文 HTTP 须先确认传输风险")
            WebDavUrlValidation.Invalid ->
                throw IllegalArgumentException("WebDAV 地址无效")
        }
    }

    private val client by lazy {
        // A17：连接超时保持 15 秒，请求超时放宽到 5 分钟以支持慢链路大备份包传输。
        if (!isSecure) {
            AppLog.w(
                TAG,
                "WebDAV 已按用户确认使用明文 http（${redactHost(config.baseUrl)}）：Basic 凭据未加密传输。",
            )
        }
        HttpClientFactory.create(
            connectTimeout = CONNECT_TIMEOUT_MS,
            request = REQUEST_TIMEOUT_MS
        ) {
            install(Auth) {
                basic {
                    credentials {
                        BasicAuthCredentials(username = config.username, password = config.password)
                    }
                    // 等待 401 挑战后再发送 Basic 凭据，防止 3xx 跨主机重定向泄漏凭据。
                    sendWithoutRequest { false }
                }
            }
        }
    }

    private val normalizedBaseUrl: String
        get() = if (config.baseUrl.endsWith("/")) config.baseUrl else "${config.baseUrl}/"

    /** 是否为加密传输（https）。用于决定是否就明文凭据留痕（P2-2 / A18 / E16）。 */
    private val isSecure: Boolean
        get() = config.baseUrl.trim().lowercase().startsWith("https://")

    /** 日志里只留主机名，不留完整 URL —— 避免把自建服务器的完整路径写进日志。 */
    private fun redactHost(url: String): String {
        val host = url.trim().removePrefix("https://").removePrefix("http://")
        return host.substringBefore('/').ifEmpty { "(空)" }
    }

    private fun buildFullUrl(relativePath: String): String {
        val root = config.getCleanRootPath()
        val relative = relativePath.trim('/')
        return "$normalizedBaseUrl$root$relative"
    }

    suspend fun ensureRootDirectoryExists(): Boolean {
        val rootDir = config.getCleanRootPath().trim('/')
        return ensureRemoteDirChainExists(rootDir)
    }

    private suspend fun ensureRemoteDirChainExists(relativeDirChain: String): Boolean {
        if (relativeDirChain.isEmpty()) return true

        val pathSegments = relativeDirChain.split('/').filter { it.isNotEmpty() }
        var currentPath = ""

        try {
            for (segment in pathSegments) {
                currentPath = if (currentPath.isEmpty()) segment else "$currentPath/$segment"
                val fullUrl = "$normalizedBaseUrl$currentPath/"

                val response = client.request(fullUrl) {
                    method = HttpMethod("MKCOL")
                }

                val isSuccess = response.status == io.ktor.http.HttpStatusCode.Created ||
                    response.status == io.ktor.http.HttpStatusCode.MethodNotAllowed

                if (!isSuccess) return false
            }
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "创建远端目录链失败", e)
            return false
        }
    }

    /** 上传本地文件 (PUT)。 */
    suspend fun uploadFile(localPath: Path, remoteFileName: String): Boolean {
        if (!FileSystem.SYSTEM.exists(localPath)) return false

        val rootPrefix = config.getCleanRootPath()
        val fileRelativeDir = remoteFileName.substringBeforeLast('/', "")
        val fullRelativeDirChain = if (fileRelativeDir.isEmpty()) {
            rootPrefix.trim('/')
        } else {
            "${rootPrefix.trim('/')}/${fileRelativeDir.trim('/')}"
        }

        if (!ensureRemoteDirChainExists(fullRelativeDirChain)) return false

        return try {
            val bytes = FileSystem.SYSTEM.read(localPath) { readByteArray() }
            val fullUrl = buildFullUrl(remoteFileName)
            val response = client.put(fullUrl) {
                setBody(bytes)
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "上传远端文件失败: ${remoteFileName.substringAfterLast('/')}", e)
            false
        }
    }

    /**
     * 下载远端文件 (GET)。
     *
     * 仅在 `readAvailable == -1` 时视为 EOF；校验 Content-Length；限制单文件大小；
     * 失败时自动删除半截本地文件。
     */
    suspend fun downloadFile(remoteFileName: String, targetLocalPath: Path): Boolean {
        var success = false
        var created = false
        return try {
            val response = client.get(buildFullUrl(remoteFileName))
            val expectedLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            val lengthAllowed = expectedLength == null || expectedLength <= MAX_DOWNLOAD_BYTES
            if (!response.status.isSuccess() || !lengthAllowed) {
                if (!lengthAllowed) {
                    AppLog.e(
                        TAG,
                        "WebDAV 下载被拒：声明长度 $expectedLength 超过上限 $MAX_DOWNLOAD_BYTES（$remoteFileName）"
                    )
                }
                return false
            }

            created = true
            val total = streamResponseToFile(response.bodyAsChannel(), targetLocalPath, remoteFileName)
            val lengthMatches = expectedLength == null || total == expectedLength
            if (!lengthMatches) {
                AppLog.e(TAG, "WebDAV 下载长度不符：期望 $expectedLength 实收 $total（$remoteFileName）")
            }
            success = lengthMatches
            lengthMatches
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "WebDAV 下载失败: $remoteFileName", e)
            false
        } finally {
            if (!success && created) {
                cleanupPartialDownload(targetLocalPath)
            }
        }
    }

    /** 删除远端目录（WebDAV DELETE collection）；目录不存在也返回 true。 */
    suspend fun deleteDirectory(remoteDir: String): Boolean {
        val clean = remoteDir.trim('/')
        if (clean.isEmpty()) return false
        val fullUrl = "${buildFullUrl(clean)}/"
        return try {
            val response = client.delete(fullUrl)
            response.status.isSuccess() || response.status.value == HTTP_NOT_FOUND
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "删除远端目录失败: ${clean.substringAfterLast('/')}", e)
            false
        }
    }

    /** 删除远端文件 (DELETE)；远端不存在 (404) 亦视为幂等成功。 */
    suspend fun deleteFile(remoteFileName: String): Boolean {
        val fullUrl = buildFullUrl(remoteFileName)
        return try {
            val response = client.delete(fullUrl)
            response.status.isSuccess() || response.status.value == HTTP_NOT_FOUND
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "删除远端文件失败: ${remoteFileName.substringAfterLast('/')}", e)
            false
        }
    }

    /** 移动并覆盖远端文件；失败时保留目标，未知状态不做破坏性清理。 */
    suspend fun moveFile(fromRemote: String, toRemote: String): Boolean {
        val fullFrom = buildFullUrl(fromRemote)
        val fullTo = buildFullUrl(toRemote)
        return try {
            val response = client.request(fullFrom) {
                method = HttpMethod("MOVE")
                header(HttpHeaders.Destination, fullTo)
                header("Overwrite", "T")
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(
                TAG,
                "移动远端文件失败: ${fromRemote.substringAfterLast('/')} → ${toRemote.substringAfterLast('/')}",
                e
            )
            false
        }
    }

    /**
     * 列出远端目录的直接子项（PROPFIND Depth: 1）。
     * 服务端不支持或请求失败时返回 null（调用方不得把 null 当作空目录执行清理）。
     */
    suspend fun listDirectory(remoteDir: String): List<WebDavRemoteEntry>? {
        val dirPath = remoteDir.trim('/')
        val fullUrl = if (dirPath.isEmpty()) buildFullUrl("") else "${buildFullUrl(dirPath)}/"
        val expectedDirPath = runCatching { Url(fullUrl).encodedPath.trimEnd('/') }.getOrNull() ?: return null
        return try {
            val response = client.request(fullUrl) {
                method = HttpMethod("PROPFIND")
                header("Depth", "1")
                header(HttpHeaders.ContentType, "application/xml; charset=utf-8")
                setBody(PROPFIND_REQUEST_BODY)
            }
            if (response.status.value != HTTP_MULTI_STATUS && !response.status.isSuccess()) return null
            parsePropfindEntries(response.bodyAsText(), expectedDirPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "列举远端目录失败: ${dirPath.substringAfterLast('/')}", e)
            null
        }
    }

    fun close() = client.close()
}

private suspend fun streamResponseToFile(
    byteChannel: ByteReadChannel,
    targetLocalPath: Path,
    remoteFileName: String
): Long {
    val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
    var total = 0L
    FileSystem.SYSTEM.write(targetLocalPath) {
        var read = byteChannel.readAvailable(buffer)
        while (read != -1) {
            if (read > 0) {
                total += read
                if (total > MAX_DOWNLOAD_BYTES) {
                    throw IllegalStateException(
                        "WebDAV 下载超过单文件上限 $MAX_DOWNLOAD_BYTES 字节（$remoteFileName）"
                    )
                }
                write(buffer, 0, read)
            }
            read = byteChannel.readAvailable(buffer)
        }
    }
    return total
}

private fun cleanupPartialDownload(targetLocalPath: Path) {
    // 失败时不留半截文件 —— 半截备份比没有备份更危险（会被当成完好的去恢复）。
    try {
        FileSystem.SYSTEM.delete(targetLocalPath)
    } catch (cleanupError: IOException) {
        AppLog.w(TAG, "删除下载失败的半截文件失败: ${targetLocalPath.name}", cleanupError)
    }
}

private const val PROPFIND_REQUEST_BODY =
    """<?xml version="1.0" encoding="utf-8"?>""" +
        """<d:propfind xmlns:d="DAV:">""" +
        """<d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop>""" +
        """</d:propfind>"""

private val PROPFIND_RESPONSE_SPLIT = Regex("""<(?:\w+:)?response\b""", RegexOption.IGNORE_CASE)
private val PROPFIND_HREF = Regex(
    """<(?:\w+:)?href[^>]*>(.*?)</(?:\w+:)?href>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val PROPFIND_COLLECTION = Regex("""<(?:\w+:)?collection\b""", RegexOption.IGNORE_CASE)
private val PROPFIND_LENGTH = Regex(
    """<(?:\w+:)?getcontentlength[^>]*>\s*(\d+)\s*</(?:\w+:)?getcontentlength>""",
    RegexOption.IGNORE_CASE
)
private val PROPFIND_MODIFIED = Regex(
    """<(?:\w+:)?getlastmodified[^>]*>(.*?)</(?:\w+:)?getlastmodified>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)

internal fun parsePropfindEntries(xml: String, expectedDirPath: String): List<WebDavRemoteEntry> {
    val normDir = expectedDirPath.trimEnd('/')
    return xml.split(PROPFIND_RESPONSE_SPLIT)
        .drop(1)
        .mapNotNull { chunk -> parsePropfindEntry(chunk, normDir) }
}

private fun parsePropfindEntry(chunk: String, normDir: String): WebDavRemoteEntry? {
    val rawHref = PROPFIND_HREF.find(chunk)?.groupValues?.get(1)?.trim() ?: return null
    val hrefPath = runCatching {
        if (rawHref.contains("://")) Url(rawHref).encodedPath else rawHref
    }.getOrDefault(rawHref).trimEnd('/')
    val segment = hrefPath.substringAfterLast('/')
    val isInvalid = hrefPath == normDir ||
        hrefPath.isEmpty() ||
        segment.isEmpty() ||
        segment == "." ||
        segment == ".."
    return if (isInvalid) {
        null
    } else {
        WebDavRemoteEntry(
            name = runCatching { segment.decodeURLPart() }.getOrDefault(segment),
            isDirectory = PROPFIND_COLLECTION.containsMatchIn(chunk),
            contentLength = PROPFIND_LENGTH.find(chunk)?.groupValues?.get(1)?.toLongOrNull() ?: 0L,
            lastModified = PROPFIND_MODIFIED.find(chunk)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        )
    }
}

/** 日志模块标签。 */
private const val TAG = "WebDavClient"

private const val IPV4_SEGMENT_COUNT = 4
private const val IPV4_MAX_OCTET = 255
private const val PRIVATE_NET_10 = 10
private const val LOOPBACK_NET_127 = 127
private const val PRIVATE_NET_172 = 172
private const val PRIVATE_NET_172_MIN_SECOND = 16
private const val PRIVATE_NET_172_MAX_SECOND = 31
private const val PRIVATE_NET_192 = 192
private const val PRIVATE_NET_168 = 168

private const val CONNECT_TIMEOUT_MS = 15_000L
private const val REQUEST_TIMEOUT_MS = 300_000L
private const val DOWNLOAD_BUFFER_SIZE = 8192
private const val HTTP_NOT_FOUND = 404
private const val HTTP_MULTI_STATUS = 207

/**
 * 单个备份文件允许下载的上限（无编号-34）。
 * 取 128 MiB：远高于任何真实备份模块（同仓 zip 路径的单条上限是 32 MiB）。
 */
private const val MAX_DOWNLOAD_BYTES = 128L * 1024 * 1024
