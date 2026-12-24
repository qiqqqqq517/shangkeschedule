package com.shangkeschedule.preview

import com.shangkeschedule.data.model.AppThemePreset
import java.io.File
import javax.imageio.ImageIO

/**
 * 视觉核验预览宿主（仅本地校验用，不参与发布构建）。
 *
 * 用 ImageComposeScene 把**通透（iOS 26）**主题的今日课表页离屏渲染成 PNG，
 * 输出到 build_qa/ios26/，并附一份关键像素采样报告（像素级验证在无可视化工具时也能跑）。
 *
 * 与 [BookPreviewKt] 的分工：那个渲染书卷主题，这个渲染通透主题——两套主题各自
 * 走自己的 CompositionLocal 链（`themePreset` 分别传 CLAUDE / IOS）。
 *
 * 运行：
 *   .\gradlew.bat :desktopApp:runPreview "-PpreviewMainClass=com.shangkeschedule.preview.ClearPreviewKt"
 * 可用 -DiosPreviewDark / -DiosPreviewWidth / -DiosPreviewHeight / -DiosPreviewName 调整。
 */
fun main() = renderTodayPreview(
    preset = AppThemePreset.IOS,
    outDir = File("../build_qa/ios26"),
    propPrefix = "iosPreview",
    defaultShotName = "ios26-today-light",
    // 深色档默认文件名自动带 -dark，省去每次手动指定
    adjustShotName = { name, dark ->
        if (dark && name.endsWith("-light")) name.replace("-light", "-dark") else name
    },
    afterSave = ::reportPixels,
)

/**
 * 关键像素采样报告：在无截图工具的环境下，用「取色 + 出现次数」证明主题确实生效。
 *
 * 检查项（通透浅色）：
 * - 浅色页面底使用澄净流光 #F4F7FA，深色使用蓝黑 #101820；
 * - 必须出现深海蓝 #2165A6 或深色浅蓝 #8ABCED；
 * - 不得出现书卷暖纸底 #F7F3EB 或赭红 #9A4938。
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
    println("pageBg F6F8FC / 0A0D13 = ${countOf(if (dark) 0x0A0D13 else 0xF6F8FC)}")
    println("cardBg FFFFFF / 131722 = ${countOf(if (dark) 0x131722 else 0xFFFFFF)}")
    println("cobalt blue          = ${countOf(if (dark) 0x6393F8 else 0x2558E0)}")
    println("soft sage F5F3EC     = ${countOf(0xF5F3EC)}  (必须为 0)")
    println("claude paper F3EDE1  = ${countOf(0xF3EDE1)}  (必须为 0)")
    println("claude seal 8E2B25   = ${countOf(0x8E2B25)}  (必须为 0)")
}
