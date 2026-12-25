package com.shangkeschedule.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs

/**
 * 颜色选择器功能配置
 * 默认全开，按需关闭
 */
data class ColorPickerConfig(
    val showHue: Boolean = true,        // 色相
    val showSaturation: Boolean = true, // 饱和度
    val showValue: Boolean = true,      // 明度
    val showAlpha: Boolean = true,      // 不透明度
    val showHex: Boolean = true,        // 十六进制代码显示
    val showInputMode: Boolean = true   // 是否允许切换到数字输入模式
)

private const val HUE_SECTOR_DEG = 60f
private const val HUE_YELLOW_DEG = 120f
private const val HUE_CYAN_DEG = 180f
private const val HUE_BLUE_DEG = 240f
private const val HUE_MAGENTA_DEG = 300f
private const val HUE_FULL_CIRCLE = 360f
private const val HUE_RED_MOD = 6f
private const val HUE_GREEN_OFFSET = 2f
private const val HUE_BLUE_OFFSET = 4f
private const val SHIFT_ALPHA = 24
private const val SHIFT_RED = 16
private const val SHIFT_GREEN = 8
private const val BYTE_MASK = 0xFF
private const val HEX_RADIX = 16

internal object ColorInternalUtils {
    fun hsvToColor(h: Float, s: Float, v: Float, a: Float = 1f): Color {
        val c = v * s
        val x = c * (1 - abs((h / HUE_SECTOR_DEG) % 2 - 1))
        val m = v - c

        val (rPrime, gPrime, bPrime) = when {
            h < HUE_SECTOR_DEG -> Triple(c, x, 0f)
            h < HUE_YELLOW_DEG -> Triple(x, c, 0f)
            h < HUE_CYAN_DEG -> Triple(0f, c, x)
            h < HUE_BLUE_DEG -> Triple(0f, x, c)
            h < HUE_MAGENTA_DEG -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        return Color(
            red = rPrime + m,
            green = gPrime + m,
            blue = bPrime + m,
            alpha = a
        )
    }

    fun colorToHsv(color: Color): FloatArray {
        val r = color.red
        val g = color.green
        val b = color.blue

        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min

        var h = 0f
        if (delta != 0f) {
            h = when (max) {
                r -> ((g - b) / delta) % HUE_RED_MOD
                g -> ((b - r) / delta) + HUE_GREEN_OFFSET
                else -> ((r - g) / delta) + HUE_BLUE_OFFSET
            } * HUE_SECTOR_DEG
            if (h < 0f) h += HUE_FULL_CIRCLE
        }

        val s = if (max == 0f) 0f else delta / max
        return floatArrayOf(h, s, max)
    }

    fun colorToHex(color: Color): String {
        val argb = color.toArgb()
        val alpha = formatHexByte(argb shr SHIFT_ALPHA)
        val red = formatHexByte(argb shr SHIFT_RED)
        val green = formatHexByte(argb shr SHIFT_GREEN)
        val blue = formatHexByte(argb)
        return "#$alpha$red$green$blue"
    }

    private fun formatHexByte(value: Int): String =
        (value and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0').uppercase()
}
