package com.shangkeschedule

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import org.koin.plugin.module.dsl.startKoin
import javax.imageio.ImageIO

private fun loadWindowIcon(): BitmapPainter? = runCatching {
    val stream = Thread.currentThread().contextClassLoader
        ?.getResourceAsStream("icons/app_icon.png")
        ?: return@runCatching null
    stream.use { input ->
        ImageIO.read(input)?.toComposeImageBitmap()?.let(::BitmapPainter)
    }
}.getOrNull()

fun main() {
    val dependencies = startKoin<DesktopAppConfig>()
    try {
        application {
            val windowIcon = remember { loadWindowIcon() }
            Window(
                onCloseRequest = ::exitApplication,
                title = "上课 · ShangKeSchedule",
                icon = windowIcon,
            ) {
                App()
            }
        }
    } finally {
        dependencies.close()
    }
}
