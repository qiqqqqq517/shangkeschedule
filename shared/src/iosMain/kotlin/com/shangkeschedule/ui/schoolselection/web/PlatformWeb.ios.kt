package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.webview_load_error_detail

/**
 * iOS 端 WebView 能力降级桩：暂未接入 WKWebView，
 * 提供可编译的最小安全占位实现，确保三端 expect/actual 契约完整。
 */
actual val isDesktopPlatform: Boolean = false

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS 侧滑返回由导航容器处理，无硬件返回键。
}

/**
 * iOS 端 WebView 控制器降级桩：无副作用安全空实现。
 */
class IosWebViewController : WebViewController {
    override val currentUrl: String get() = ""

    override fun reload() = Unit

    override fun goBack(): Boolean = false

    override fun canGoBack(): Boolean = false

    override fun setDevToolsEnabled(enabled: Boolean) = Unit

    override fun executeScript(jsCode: String) = Unit

    override fun evaluateJavascript(script: String, callback: ((String?) -> Unit)?) {
        callback?.invoke(null)
    }
}

@Composable
actual fun rememberWebViewController(): WebViewController = remember { IosWebViewController() }

@Composable
actual fun PlatformWebView(
    modifier: Modifier,
    url: String,
    isDesktopMode: Boolean,
    isDevToolsEnabled: Boolean,
    controller: WebViewController,
    bridgeHandler: WebBridgeHandler,
    onProgressChange: (Float) -> Unit,
    onTitleChange: (String) -> Unit,
    onNavigateToSchedule: () -> Unit,
    onWebViewLoadError: (String) -> Unit,
    onPageLoaded: () -> Unit
) {
    val currentOnProgressChange by rememberUpdatedState(onProgressChange)
    val currentOnTitleChange by rememberUpdatedState(onTitleChange)

    LaunchedEffect(url) {
        currentOnProgressChange(1f)
        currentOnTitleChange("")
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(Res.string.webview_load_error_detail),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}
