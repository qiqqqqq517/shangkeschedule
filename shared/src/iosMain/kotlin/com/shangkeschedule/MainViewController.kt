package com.shangkeschedule

import androidx.compose.ui.window.ComposeUIViewController
import org.koin.mp.KoinPlatform
import org.koin.plugin.module.dsl.startKoin

private fun ensureIosKoinStarted() {
    if (KoinPlatform.getKoinOrNull() == null) {
        startKoin<IosAppConfig>()
    }
}

// Compose Multiplatform iOS 官方约定入口函数名（Swift 侧调用 MainViewControllerKt.MainViewController()）
@Suppress("FunctionNaming")
fun MainViewController() = run {
    ensureIosKoinStarted()
    ComposeUIViewController { App() }
}
