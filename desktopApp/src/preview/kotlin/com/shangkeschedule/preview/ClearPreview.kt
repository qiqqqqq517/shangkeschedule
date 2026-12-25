package com.shangkeschedule.preview

import com.shangkeschedule.data.model.AppThemePreset
import java.io.File
import javax.imageio.ImageIO

/**
 * 视觉核验预览宿主（仅本地校验用，不参与发布构建）。
 *
 * 用 ImageComposeScene 把**冰川（GLACIER）**主题的今日课表页离屏渲染成 PNG，
 * 输出到 build_qa/glacier/，并附一份关键像素采样报告。
 *
 * 运行：
 *   .\gradlew.bat :desktopApp:runPreview "-PpreviewMainClass=com.shangkeschedule.preview.ClearPreviewKt"
 * 可用 -DglacierPreviewDark / -DglacierPreviewWidth / -DglacierPreviewHeight / -DglacierPreviewName 调整。
 */
fun main() = renderTodayPreview(
    preset = AppThemePreset.GLACIER,
    outDir = File("../build_qa/glacier"),
    propPrefix = "glacierPreview",
    defaultShotName = "glacier-today-light",
    adjustShotName = { name, dark ->
        if (dark && name.endsWith("-light")) name.replace("-light", "-dark") else name
    },
    afterSave = ::reportPixels,
)

/**
 * 关键像素采样报告：用「取色 + 出现次数」证明冰川主题确实生效。
 */
private fun reportPixels(file: File, dark: Boolean) {
    val img = ImageIO.read(file) ?: run {
        println("pixel report skipped: cannot read back png")
        return
    }
    fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)
    val counts = HashMap<Int, Int>()
    for (y in 0 until img.height step 2) {
        for (x in 0 until img.width step 2) {
            val c = img.getRGB(x, y) and 0xFFFFFF
            counts[c] = (counts[c] ?: 0) + 1
        }
    }
    val top = counts.entries.sortedByDescending { it.value }.take(12)
    println("--- pixel report (${if (dark) "dark" else "light"}) ---")
    println("top colors: " + top.joinToString(", ") { "${hex(it.key)}x${it.value}" })

    fun countOf(target: Int) = counts[target] ?: 0
    println("pageBg F4F7FB / 080C14 = ${countOf(if (dark) 0x080C14 else 0xF4F7FB)}")
    println("cardBg FFFFFF / 111827 = ${countOf(if (dark) 0x111827 else 0xFFFFFF)}")
    println("glacier blue           = ${countOf(if (dark) 0x6EA4FF else 0x1A64F0)}")
    println("mist cream F7F5EE      = ${countOf(0xF7F5EE)}  (必须为 0)")
    println("ink paper F6F2E9       = ${countOf(0xF6F2E9)}  (必须为 0)")
    println("ink seal A33627        = ${countOf(0xA33627)}  (必须为 0)")
}
