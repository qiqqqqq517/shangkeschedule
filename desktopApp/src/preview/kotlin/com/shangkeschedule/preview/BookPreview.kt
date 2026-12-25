package com.shangkeschedule.preview

import com.shangkeschedule.data.model.AppThemePreset
import java.io.File

/**
 * 视觉回归预览宿主（仅本地校验用，不参与发布构建）。
 *
 * 用 ImageComposeScene 把**墨卷（INK）**主题的今日课表页离屏渲染成 PNG，输出到 build_qa/ink/。
 *
 * 运行：
 *   .\gradlew.bat :desktopApp:runPreview "-PpreviewMainClass=com.shangkeschedule.preview.BookPreviewKt"
 * 可用 -DinkPreviewDark / -DinkPreviewWidth / -DinkPreviewHeight / -DinkPreviewName 调整。
 */
fun main() = renderTodayPreview(
    preset = AppThemePreset.INK,
    outDir = File("../build_qa/ink"),
    propPrefix = "inkPreview",
    defaultShotName = "ink-today-preview",
    // 墨卷主题走自定义字体，异步加载更慢，需要更长的稳定帧等待
    settleMillis = 5000L,
)
