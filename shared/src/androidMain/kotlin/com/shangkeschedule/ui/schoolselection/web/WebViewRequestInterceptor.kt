package com.shangkeschedule.ui.schoolselection.web

import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.HttpClientFactory
import com.shangkeschedule.tool.readAtMostBytes
import io.ktor.client.HttpClient
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.takeFrom
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.runBlocking
import java.util.Collections

private const val HTTP_REDIRECT_START = 300
private const val HTTP_REDIRECT_END = 399
private const val INTERCEPT_CONNECT_TIMEOUT_MS = 30_000L
private const val INTERCEPT_REQUEST_TIMEOUT_MS = 60_000L
private const val INTERCEPT_SOCKET_TIMEOUT_MS = 60_000L
private const val INTERCEPT_LOG_TAG = "WebViewInterceptor"
private const val HEX_PREVIEW_MAIN_BYTES = 8
private const val HEX_PREVIEW_CLEAN_BYTES = 16

private val STATIC_ASSET_EXTENSIONS = listOf(
    ".js", ".css", ".png", ".jpg", ".jpeg", ".gif", ".ico", ".woff",
    ".woff2", ".ttf", ".svg", ".webp", ".map", ".eot", ".otf"
)
private val CHARSET_HEADER_REGEX = Regex("""(?i)charset\s*=\s*[^;]+""")

/**
 * WebView 请求拦截器（电脑模式专用）
 * 用于过滤特定指纹 Header 并接管 XHR/Fetch POST 数据流
 */
class WebViewRequestInterceptor {
    companion object {
        // 拦截器直接代理 WebView 的请求，超时按「教务系统首字节慢」放宽到 60s；
        // 主框架不能自动跟随 3xx（WebView 解析不了 3xx，必须自己转成 JS 跳转），子资源可以。
        private val ktorClientNoRedirects = HttpClientFactory.create(
            followRedirects = false,
            connectTimeout = INTERCEPT_CONNECT_TIMEOUT_MS,
            request = INTERCEPT_REQUEST_TIMEOUT_MS,
            socket = INTERCEPT_SOCKET_TIMEOUT_MS
        )

        private val ktorClientWithRedirects = HttpClientFactory.create(
            followRedirects = true,
            connectTimeout = INTERCEPT_CONNECT_TIMEOUT_MS,
            request = INTERCEPT_REQUEST_TIMEOUT_MS,
            socket = INTERCEPT_SOCKET_TIMEOUT_MS
        )

        private const val POST_REGISTRY_MAX = 16
        private const val POST_REGISTRY_TTL_MS = 60_000L
        private const val MAX_INTERCEPT_BYTES = 4L * 1024 * 1024
        private const val POST_BODY_MAX_CHARS = 1_000_000
        private const val PROTOCOL_NORMALIZE_HOST = "jwgl.hbvtc.edu.cn"

        private val postBodyRegistry = Collections.synchronizedMap(mutableMapOf<String, RegisteredPostData>())
        private val oversizedPostIds = Collections.synchronizedMap(mutableMapOf<String, OversizedPostEntry>())

        private data class OversizedPostEntry(
            val length: Int,
            val createdAtMs: Long
        )

        private data class RegisteredPostData(
            val body: String,
            val contentType: String,
            val createdAtMs: Long
        )

        private fun isStaticAsset(url: String): Boolean {
            val path = url.substringBefore('?').substringBefore('#').lowercase()
            return STATIC_ASSET_EXTENSIONS.any { path.endsWith(it) }
        }

        private fun recordOversizedPost(id: String, length: Int) {
            synchronized(oversizedPostIds) {
                val now = System.currentTimeMillis()
                evictExpiredEntries(oversizedPostIds, now) { it.createdAtMs }
                if (oversizedPostIds.size >= POST_REGISTRY_MAX) {
                    oversizedPostIds.minByOrNull { it.value.createdAtMs }?.let { oldest ->
                        oversizedPostIds.remove(oldest.key)
                    }
                }
                oversizedPostIds[id] = OversizedPostEntry(length, now)
            }
        }

        private fun <T> evictExpiredEntries(
            map: MutableMap<String, T>,
            now: Long,
            timestampOf: (T) -> Long
        ) {
            val expired = map.filterValues { now - timestampOf(it) > POST_REGISTRY_TTL_MS }.keys.toList()
            expired.forEach { map.remove(it) }
        }

        fun registerPostData(id: String, body: String, contentType: String) {
            // R1-016：超限时留日志并记录 requestId 与体积，供回退点如实归因。
            if (body.length > POST_BODY_MAX_CHARS) {
                recordOversizedPost(id, body.length)
                AppLog.e(
                    INTERCEPT_LOG_TAG,
                    "POST body 超限被拒：len=${body.length} > $POST_BODY_MAX_CHARS（已回退原生栈，" +
                        "该请求可能因会话 Cookie 不匹配而失败）"
                )
                return
            }
            synchronized(postBodyRegistry) {
                val now = System.currentTimeMillis()
                evictExpiredEntries(postBodyRegistry, now) { it.createdAtMs }
                if (postBodyRegistry.size >= POST_REGISTRY_MAX) {
                    postBodyRegistry.minByOrNull { it.value.createdAtMs }?.let { oldest ->
                        postBodyRegistry.remove(oldest.key)
                        AppLog.w(INTERCEPT_LOG_TAG, "POST registry full, evicted oldest entry: ${oldest.key}")
                    }
                }
                postBodyRegistry[id] = RegisteredPostData(body, contentType, now)
            }
        }
    }

    private val cookieManager = CookieManager.getInstance()

    @Volatile
    private var currentMainFrameScheme: String? = null

    @Volatile
    private var currentMainFrameHost: String? = null

    fun intercept(request: WebResourceRequest, isDesktopMode: Boolean): WebResourceResponse? {
        val rawUrl = request.url.toString()
        if (request.isForMainFrame) {
            request.url.scheme?.let { currentMainFrameScheme = it }
            currentMainFrameHost = request.url.host?.lowercase()
        }
        return when {
            rawUrl.contains("res.wx.qq.com") && rawUrl.contains("wxLogin.js") -> wxLoginStubResponse()
            !rawUrl.startsWith("http") -> null
            else -> handleHttpRequest(request, rawUrl)
        }
    }

    private fun handleHttpRequest(request: WebResourceRequest, rawUrl: String): WebResourceResponse? {
        val requestIdHeader = request.requestHeaders["X-WebView-Post-Id"]
        val requestIdParam = request.url.getQueryParameter("_webview_post_id")
        val requestId = requestIdHeader ?: requestIdParam
        return if (!request.isForMainFrame && requestId == null) {
            val normalizedUrl = normalizeProtocolIfNeeded(rawUrl, isMainFrame = false)
            if (normalizedUrl == rawUrl) {
                null
            } else {
                AppLog.i(INTERCEPT_LOG_TAG, "PROTO-NORMALIZE $rawUrl -> $normalizedUrl (main=$currentMainFrameScheme)")
                forwardWithKtor(normalizedUrl, request, null, isMainFrame = false)
            }
        } else {
            val url = stripInternalPostIdParam(request, rawUrl, requestIdParam)
            val registeredData = requestId?.let { postBodyRegistry.remove(it) }
            if (request.method.uppercase() != "GET" && registeredData == null) {
                logOversizedPostFallbackIfRecorded(requestId)
                null
            } else {
                val finalUrl = normalizeProtocolIfNeeded(url, request.isForMainFrame)
                if (finalUrl != url) {
                    AppLog.i(
                        INTERCEPT_LOG_TAG,
                        "PROTO-NORMALIZE $url -> $finalUrl (main=$currentMainFrameScheme, method=${request.method})"
                    )
                }
                forwardWithKtor(finalUrl, request, registeredData, request.isForMainFrame)
            }
        }
    }

    private fun logOversizedPostFallbackIfRecorded(requestId: String?) {
        val rejectedLen = requestId?.let { oversizedPostIds.remove(it)?.length }
        if (rejectedLen != null) {
            AppLog.e(
                INTERCEPT_LOG_TAG,
                "POST 因体积超限（len=$rejectedLen 字符）回退原生栈：会话 Cookie 不匹配时" +
                    "教务系统会回「请先登录系统」，表现为操作无反应。"
            )
        }
    }

    private fun normalizeProtocolIfNeeded(url: String, isMainFrame: Boolean): String {
        val targetHost = hostOfUrl(url)
        val sessionScheme = currentMainFrameScheme
        val mainHost = currentMainFrameHost
        val sameSiteAllowed = targetHost != null && (mainHost == null || isSameSiteHost(mainHost, targetHost))
        val scheme = when {
            url.startsWith("https://") -> "https"
            url.startsWith("http://") -> "http"
            else -> null
        }
        val shouldNormalize = !isMainFrame &&
            targetHost == PROTOCOL_NORMALIZE_HOST &&
            !isStaticAsset(url) &&
            sessionScheme != null &&
            sameSiteAllowed &&
            scheme != null &&
            scheme != sessionScheme
        return if (shouldNormalize) sessionScheme + url.removePrefix(scheme) else url
    }

    private fun forwardWithKtor(
        url: String,
        request: WebResourceRequest,
        registeredData: RegisteredPostData?,
        isMainFrame: Boolean
    ): WebResourceResponse? {
        val client = if (isMainFrame) ktorClientNoRedirects else ktorClientWithRedirects
        return try {
            runBlocking {
                val response = executeKtorRequest(client, url, request, registeredData)
                syncResponseCookies(cookieManager, url, response)
                buildWebResourceResponse(url, request, response, isMainFrame)
            }
        } catch (e: Exception) {
            AppLog.e(INTERCEPT_LOG_TAG, "Error intercepting request: $url", e)
            null
        }
    }

    private suspend fun executeKtorRequest(
        client: HttpClient,
        url: String,
        request: WebResourceRequest,
        registeredData: RegisteredPostData?
    ): HttpResponse = client.request {
        this.url.takeFrom(url)
        this.method = HttpMethod.parse(request.method)
        if (registeredData != null) {
            val rawContentType = registeredData.contentType.ifBlank { "application/x-www-form-urlencoded" }
            val parsedContentType = runCatching { ContentType.parse(rawContentType) }
                .getOrDefault(ContentType.Application.FormUrlEncoded)
            setBody(ByteArrayContent(registeredData.body.toByteArray(Charsets.UTF_8), parsedContentType))
        }
        headers {
            request.requestHeaders.forEach { (key, value) ->
                if (!key.equals("X-Requested-With", ignoreCase = true) &&
                    !key.equals("X-WebView-Post-Id", ignoreCase = true)
                ) {
                    append(key, value)
                }
            }
            val cookies = cookieManager.getCookie(url)
            if (!cookies.isNullOrEmpty()) {
                append(HttpHeaders.Cookie, cookies)
            }
        }
    }

    private suspend fun buildWebResourceResponse(
        url: String,
        request: WebResourceRequest,
        response: HttpResponse,
        isMainFrame: Boolean
    ): WebResourceResponse? {
        val declaredLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
        val statusCode = response.status.value
        return when {
            declaredLength != null && declaredLength > MAX_INTERCEPT_BYTES -> {
                AppLog.i(INTERCEPT_LOG_TAG, "SKIP large response len=$declaredLength url=$url")
                null
            }
            statusCode in HTTP_REDIRECT_START..HTTP_REDIRECT_END -> buildRedirectResponse(url, response, isMainFrame)
            else -> buildBodyResponse(url, request, response, statusCode, isMainFrame)
        }
    }

    private suspend fun buildBodyResponse(
        url: String,
        request: WebResourceRequest,
        response: HttpResponse,
        statusCode: Int,
        isMainFrame: Boolean
    ): WebResourceResponse? {
        val contentTypeHeader = response.headers[HttpHeaders.ContentType]
        var (mimeType, encoding) = parseMimeAndEncoding(contentTypeHeader)
        val rawBytes = response.bodyAsChannel().toInputStream().use { it.readAtMostBytes(MAX_INTERCEPT_BYTES) }
            ?: run {
                AppLog.w(INTERCEPT_LOG_TAG, "SKIP oversized undeclared-body url=$url")
                return null
            }
        if (isMainFrame) {
            val preview = rawBytes.take(HEX_PREVIEW_MAIN_BYTES).joinToString(" ") { "%02x".format(it) }
            AppLog.i(
                INTERCEPT_LOG_TAG,
                "MAIN $url CT=$contentTypeHeader enc=$encoding mime=$mimeType len=${rawBytes.size} first8=$preview"
            )
        }
        encoding = detectEffectiveEncoding(rawBytes, encoding, isMainFrame)
        val responseHeadersMap = buildResponseHeaders(url, request, response, contentTypeHeader, encoding, isMainFrame)
        val servedBytes = if (mimeType.startsWith("text/html", ignoreCase = true)) {
            stripLeadingUtf8Bom(rawBytes)
        } else {
            rawBytes
        }
        if (isMainFrame) {
            val after = servedBytes.take(HEX_PREVIEW_CLEAN_BYTES).joinToString(" ") { "%02x".format(it) }
            AppLog.i(INTERCEPT_LOG_TAG, "AFTER-CLEAN len=${servedBytes.size} first16=$after enc=$encoding")
        }
        return WebResourceResponse(
            mimeType,
            encoding,
            statusCode,
            response.status.description.ifBlank { "OK" },
            responseHeadersMap,
            servedBytes.inputStream()
        )
    }

    private fun buildRedirectResponse(
        url: String,
        response: HttpResponse,
        isMainFrame: Boolean
    ): WebResourceResponse? {
        val location = if (isMainFrame) response.headers[HttpHeaders.Location] else null
        val absoluteLocation = location?.let { resolveAbsoluteUrl(url, it) }
        val allowed = absoluteLocation != null && isAllowedWebNavigationUrl(absoluteLocation)
        return when {
            absoluteLocation == null -> null
            !allowed -> {
                AppLog.w(INTERCEPT_LOG_TAG, "拒绝非法协议重定向（scheme 已拦截）")
                null
            }
            else -> {
                val safeLocation = escapeJsStringForHtml(absoluteLocation)
                val html = "<html><script>window.location.replace('$safeLocation');</script></html>"
                WebResourceResponse(
                    "text/html",
                    "UTF-8",
                    HTTP_OK_STATUS,
                    "OK",
                    mapOf("Cache-Control" to "no-cache"),
                    html.byteInputStream()
                )
            }
        }
    }

    private fun buildResponseHeaders(
        url: String,
        request: WebResourceRequest,
        response: HttpResponse,
        contentTypeHeader: String?,
        encoding: String,
        isMainFrame: Boolean
    ): MutableMap<String, String> {
        val responseHeadersMap = mutableMapOf<String, String>()
        response.headers.forEach { name, values ->
            if (!name.equals("Content-Encoding", ignoreCase = true)) {
                responseHeadersMap[name] = values.joinToString(", ")
            }
        }
        if (containsUtf8Charset(encoding) && !contentTypeHeader.isNullOrBlank()) {
            val fixedHeader = contentTypeHeader.replace(CHARSET_HEADER_REGEX, "charset=UTF-8")
            responseHeadersMap[HttpHeaders.ContentType] = fixedHeader
        }
        applySameSiteCorsHeaders(url, request, responseHeadersMap, isMainFrame)
        return responseHeadersMap
    }

    private fun applySameSiteCorsHeaders(
        url: String,
        request: WebResourceRequest,
        responseHeadersMap: MutableMap<String, String>,
        isMainFrame: Boolean
    ) {
        val hasAcao = responseHeadersMap.keys.any { it.equals("Access-Control-Allow-Origin", ignoreCase = true) }
        if (isMainFrame || hasAcao) return
        val origin = request.requestHeaders.entries
            .firstOrNull { it.key.equals("Origin", ignoreCase = true) }
            ?.value
        val originHost = origin?.let { hostOfUrl(it) }
        val targetHost = hostOfUrl(url)
        val isSameSiteOrigin = origin != null && originHost != null && targetHost != null &&
            isSameSiteHost(originHost, targetHost)
        if (isSameSiteOrigin) {
            responseHeadersMap["Access-Control-Allow-Origin"] = origin
            responseHeadersMap["Access-Control-Allow-Credentials"] = "true"
            val varyKey = responseHeadersMap.keys.firstOrNull { it.equals("Vary", ignoreCase = true) }
            when {
                varyKey == null -> responseHeadersMap["Vary"] = "Origin"
                !responseHeadersMap.getValue(varyKey).contains("Origin", ignoreCase = true) ->
                    responseHeadersMap[varyKey] = responseHeadersMap.getValue(varyKey) + ", Origin"
            }
        } else if (originHost != null) {
            AppLog.w(INTERCEPT_LOG_TAG, "CORS-BLOCK cross-site response: origin=$originHost target=$targetHost")
        }
    }
}

private fun wxLoginStubResponse(): WebResourceResponse = WebResourceResponse(
    "application/javascript",
    "UTF-8",
    HTTP_OK_STATUS,
    "OK",
    emptyMap(),
    "window.WxLogin = function () {};".byteInputStream()
)

private fun stripInternalPostIdParam(
    request: WebResourceRequest,
    rawUrl: String,
    requestIdParam: String?
): String {
    if (requestIdParam == null) return rawUrl
    val uriBuilder = request.url.buildUpon().clearQuery()
    request.url.queryParameterNames.forEach { name ->
        if (name != "_webview_post_id") {
            request.url.getQueryParameters(name).forEach { value ->
                uriBuilder.appendQueryParameter(name, value)
            }
        }
    }
    return uriBuilder.build().toString()
}

private fun syncResponseCookies(cookieManager: CookieManager, url: String, response: HttpResponse) {
    response.headers.getAll(HttpHeaders.SetCookie)?.forEach { cookieStr ->
        cookieManager.setCookie(url, cookieStr)
    }
    cookieManager.flush()
}

/** JSBridge 注入桥接，供 JS 侧暂存 POST Body 数据。 */
class WebPostBridge {
    @JavascriptInterface
    fun register(id: String, body: String, type: String) {
        WebViewRequestInterceptor.registerPostData(id, body, type)
    }
}
