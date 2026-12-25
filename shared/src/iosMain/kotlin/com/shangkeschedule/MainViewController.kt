package com.shangkeschedule

import androidx.compose.ui.window.ComposeUIViewController
import org.koin.mp.KoinPlatform
import org.koin.plugin.module.dsl.startKoin

private fun ensureIosKoinStarted() {
    if (KoinPlatform.getKoinOrNull() == null) {
        startKoin<IosAppConfig>()
    }
}

fun MainViewController() = run {
    ensureIosKoinStarted()
    ComposeUIViewController { App() }
}
