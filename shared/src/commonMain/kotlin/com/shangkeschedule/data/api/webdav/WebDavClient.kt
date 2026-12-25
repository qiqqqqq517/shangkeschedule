package com.shangkeschedule.data.api.webdav

import io.ktor.client.*
import io.ktor.client.plugins.*
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.HttpClientFactory
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BasicAuthCredentials
import io.ktor.client.plugins.auth.providers.basic
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readUTF8Line
import okio.FileSystem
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
    if (trimmed.isEmpty()) return WebDavUrlValidation.Invalid
    val parsed = runCatching { Url(trimmed) }.getOrNull() ?: return WebDavUrlValidation.Invalid
    if (parsed.host.isBlank()) return WebDavUrlValidation.Invalid
    if (parsed.user != null || parsed.password != null) return WebDavUrlValidation.Invalid
    return when (parsed.protocol.name.lowercase()) {
        "https" -> WebDavUrlValidation.ValidHttps
        "http" -> {
            if (allowInsecureHttp) WebDavUrlValidation.ValidAllowedHttp
            else WebDavUrlValidation.RequiresInsecureConfirmation(isPrivateOrLoopbackHost(parsed.host))
        }
        else -> WebDavUrlValidation.Invalid
    }
}

private fun isPrivateOrLoopbackHost(rawHost: String): Boolean {
    val host = rawHost.trim('[', ']').lowercase()
    if (isLoopbackHost(host)) return true
    val parts = host.split('.')
    if (parts.size != 4) return false
    val nums = parts.map { it.toIntOrNull() ?: return false }
    if (!nums.all { it in 0..255 }) return false
    return isPrivateIpv4(nums[0], nums[1])
}

private fun isLoopbackHost(host: String): Boolean =
    host in LOOPBACK_HOSTS || host.endsWith(".local")

private fun isPrivateIpv4(first: Int, second: Int): Boolean =
    first == 10 || first == 127 || (first == 172 && second in 16..31) || (first == 192 && second == 168)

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
        // A17：原 `request = 30_000`（30 秒）对「上传/下载整个备份包」这种长传输必然超时
        // —— 备份包可达数十 MB，慢链路上 30 秒远远不够，表现为用户反复失败但服务端正常。
        // 连接超时保持 15 秒（建立连接快慢与传输量无关），请求超时放宽到 5 分钟。
        if (!isSecure) {
            AppLog.w(
                TAG,
                "WebDAV 已按用户确认使用明文 http（${redactHost(config.baseUrl)}）：Basic 凭据未加密传输。",
            )
        }
        HttpClientFactory.create(
            connectTimeout = 15_000,
            request = 300_000
        ) {
            install(Auth) {
                basic {
                    credentials {
                        BasicAuthCredentials(username = config.username, password = config.password)
                    }
                    // FIX: 原先 sendWithoutRequest { true } 会在首个请求就预置 Basic 凭据，
                    // 若服务端返回 3xx 跳转到其他主机，凭据存在被一并带出的风险。
                    // 改为等待 401 挑战后再发送（WebDAV 标准交互，功能不受影响）。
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

                val isSuccess = response.status == HttpStatusCode.Created ||
                        response.status == HttpStatusCode.MethodNotAllowed

                if (!isSuccess) return false
            }
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "创建远端目录链失败", e)
            return false
        }
    }

    /**
     * 上传本地文件 (PUT)
     */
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
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "上传远端文件失败: ${remoteFileName.substringAfterLast('/')}", e)
            false
        }
    }

    /**
     * 下载远端文件 (GET)
     *
     * P2-19 / N17 / 无编号-34 修正：
     *  1. 原实现用 `read <= 0` 当 EOF。`readAvailable` 返回 **0** 的含义是「此刻没有更多
     *     数据、但连接并未关闭」，返回 **-1** 才是真正的流结束。把 0 也当成结束 ⇒
     *     连接中途卡顿时会**静默截断**文件，却仍然返回 `true`，上层拿半截备份去恢复。
     *     现只在 `-1` 时结束。
     *  2. 服务端给了 `Content-Length` 就必须与实际写入字节数一致，否则判失败。
     *  3. 任何失败路径都删除半截文件（原实现「失败后文件留盘且不删除」）。
     *  4. 加单文件上限，避免恶意/异常服务端无限流（超限即中止并删除）。
     */
    suspend fun downloadFile(remoteFileName: String, targetLocalPath: Path): Boolean {
        var success = false
        var created = false
        return try {
            val fullUrl = buildFullUrl(remoteFileName)
            val response = client.get(fullUrl)

            if (!response.status.isSuccess()) {
                return false
            }

            val expectedLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            if (expectedLength != null && expectedLength > MAX_DOWNLOAD_BYTES) {
                AppLog.e(TAG, "WebDAV 下载被拒：声明长度 $expectedLength 超过上限 $MAX_DOWNLOAD_BYTES（$remoteFileName）")
                return false
            }

            val byteChannel = response.bodyAsChannel()
            val buffer = ByteArray(8192)
            var total = 0L
            created = true
            FileSystem.SYSTEM.write(targetLocalPath) {
                while (true) {
                    val read = byteChannel.readAvailable(buffer)
                    if (read == -1) break          // 只有 -1 才是流结束
                    if (read == 0) continue        // 0 = 暂时无数据，继续等
                    total += read
                    if (total > MAX_DOWNLOAD_BYTES) {
                        throw IllegalStateException(
                            "WebDAV 下载超过单文件上限 $MAX_DOWNLOAD_BYTES 字节（$remoteFileName）"
                        )
                    }
                    write(buffer, 0, read)
                }
            }

            if (expectedLength != null && total != expectedLength) {
                AppLog.e(
                    TAG,
                    "WebDAV 下载长度不符：期望 $expectedLength 实收 $total（$remoteFileName）"
                )
                return false
            }
            success = true
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "WebDAV 下载失败: $remoteFileName", e)
            false
        } finally {
            // 失败时不留半截文件 —— 半截备份比没有备份更危险（会被当成完好的去恢复）。
            if (!success && created) {
                try {
                    FileSystem.SYSTEM.delete(targetLocalPath)
                } catch (cleanupError: Exception) {
                    AppLog.w(TAG, "删除下载失败的半截文件失败: ${targetLocalPath.name}", cleanupError)
                }
            }
        }
    }

    /**
     * 删除远端文件 (DELETE)
     *
     * P2-11：云端备份改为「暂存目录 + 最后提交」后，需要在提交失败时清场；
     * 也用于清理本次备份已不再包含的旧模块文件（否则旧模块会一直留在云端，
     * 恢复时按 meta.json 取用，若某模块被删过则会取到**陈旧**数据）。
     *
     * 语义：**远端文件不存在也返回 true**（幂等，清理动作不该因「本来就没有」而失败）。
     */
    suspend fun deleteFile(remoteFileName: String): Boolean {
        val fullUrl = buildFullUrl(remoteFileName)
        return try {
            val response = client.delete(fullUrl)
            response.status.isSuccess() || response.status.value == 404
        } catch (e: kotlinx.coroutines.CancellationException) {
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
            // Ktor 的 HttpMethod 没有 Move 常量，按 WebDAV RFC 4918 用原始方法名。
            val moveMethod = io.ktor.http.HttpMethod("MOVE")
            val response = client.request(fullFrom) {
                method = moveMethod
                header(io.ktor.http.HttpHeaders.Destination, fullTo)
                header("Overwrite", "T")
            }
            if (response.status.isSuccess()) return true

            // MOVE 后的 HEAD 无法证明目标在请求前不存在，失败时保留正式目标。
            false
        } catch (e: kotlinx.coroutines.CancellationException) {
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
                setBody(
                    """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
                )
            }
            if (response.status.value != 207 && !response.status.isSuccess()) return null
            val xml = response.bodyAsText()
            parsePropfindEntries(xml, expectedDirPath)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "列举远端目录失败: ${dirPath.substringAfterLast('/')}", e)
            null
        }
    }

    /** 删除远端目录（WebDAV DELETE collection）；目录不存在也返回 true。 */
    suspend fun deleteDirectory(remoteDir: String): Boolean {
        val clean = remoteDir.trim('/')
        if (clean.isEmpty()) return false
        val fullUrl = "${buildFullUrl(clean)}/"
        return try {
            val response = client.delete(fullUrl)
            response.status.isSuccess() || response.status.value == 404
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "删除远端目录失败: ${clean.substringAfterLast('/')}", e)
            false
        }
    }

    fun close() = client.close()
}

private val PROPFIND_RESPONSE_SPLIT = Regex("""<(?:\w+:)?response\b""", RegexOption.IGNORE_CASE)
private val PROPFIND_HREF = Regex("""<(?:\w+:)?href[^>]*>(.*?)</(?:\w+:)?href>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val PROPFIND_COLLECTION = Regex("""<(?:\w+:)?collection\b""", RegexOption.IGNORE_CASE)
private val PROPFIND_LENGTH = Regex("""<(?:\w+:)?getcontentlength[^>]*>\s*(\d+)\s*</(?:\w+:)?getcontentlength>""", RegexOption.IGNORE_CASE)
private val PROPFIND_MODIFIED = Regex("""<(?:\w+:)?getlastmodified[^>]*>(.*?)</(?:\w+:)?getlastmodified>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

internal fun parsePropfindEntries(xml: String, expectedDirPath: String): List<WebDavRemoteEntry> {
    val normDir = expectedDirPath.trimEnd('/')
    val chunks = xml.split(PROPFIND_RESPONSE_SPLIT).drop(1)
    val result = mutableListOf<WebDavRemoteEntry>()
    for (chunk in chunks) {
        val rawHref = PROPFIND_HREF.find(chunk)?.groupValues?.get(1)?.trim() ?: continue
        val hrefPath = runCatching {
            if (rawHref.contains("://")) Url(rawHref).encodedPath else rawHref
        }.getOrDefault(rawHref).trimEnd('/')
        if (hrefPath == normDir || hrefPath.isEmpty()) continue
        val segment = hrefPath.substringAfterLast('/')
        if (segment.isEmpty() || segment == "." || segment == "..") continue
        val decodedName = runCatching { segment.decodeURLPart() }.getOrDefault(segment)
        val isDir = PROPFIND_COLLECTION.containsMatchIn(chunk)
        val len = PROPFIND_LENGTH.find(chunk)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val mod = PROPFIND_MODIFIED.find(chunk)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        result += WebDavRemoteEntry(
            name = decodedName,
            isDirectory = isDir,
            contentLength = len,
            lastModified = mod
        )
    }
    return result
}

/** 日志模块标签。 */
private const val TAG = "WebDavClient"

/**
 * 单个备份文件允许下载的上限（无编号-34）。
 *
 * 取 128 MiB：远高于任何真实备份模块（同仓 zip 路径的单条上限是 32 MiB），
 * 只为拦住「恶意/异常服务端无限流」这一情形。超限即中止并删除半截文件。
 */
private const val MAX_DOWNLOAD_BYTES = 128L * 1024 * 1024
