package com.shangkeschedule.ui.components

import androidx.compose.ui.platform.UriHandler
import com.shangkeschedule.tool.AppLog

/**
 * 安全打开外部 URI：捕获无浏览器 / 无邮件客户端等平台异常并记录脱敏日志，避免页面崩溃。
 */
internal fun UriHandler.openUriSafely(uri: String, tag: String = "UriHandler"): Boolean {
    if (uri.isBlank()) return false
    return runCatching {
        openUri(uri)
        true
    }.onFailure { error ->
        AppLog.w(tag, "无法打开外部链接(scheme=${uri.substringBefore(':')})", error)
    }.getOrDefault(false)
}
