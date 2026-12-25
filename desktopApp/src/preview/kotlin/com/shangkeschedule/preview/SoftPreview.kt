package com.shangkeschedule.preview

import com.shangkeschedule.data.model.AppThemePreset
import java.io.File

/**
 * 视觉回归预览宿主（仅本地校验用，不参与发布构建）。
 *
 * 与 [BookPreviewKt] / [ClearPreviewKt] 同构，渲染**松雾（MIST）**主题：
 * 输出到 build_qa/mist/。
 *
 * 运行：
 *   .\gradlew.bat :desktopApp:runPreview "-PpreviewMainClass=com.shangkeschedule.preview.SoftPreviewKt"
 */
fun main() = renderTodayPreview(
    preset = AppThemePreset.MIST,
    outDir = File("../build_qa/mist"),
    propPrefix = "mistPreview",
    defaultShotName = "mist-today-light",
)
