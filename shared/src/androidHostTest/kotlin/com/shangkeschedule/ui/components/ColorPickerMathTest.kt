package com.shangkeschedule.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorPickerMathTest {

    @Test
    fun hsvRoundTripPreservesPrimaryAndSecondaryColors() {
        val samples = listOf(
            Color.Red,
            Color.Green,
            Color.Blue,
            Color.Yellow,
            Color.Cyan,
            Color.Magenta,
            Color.White,
            Color.Black,
            Color.Gray,
            Color(red = 0.25f, green = 0.55f, blue = 0.85f, alpha = 0.5f)
        )
        samples.forEach { expected ->
            val hsv = ColorInternalUtils.colorToHsv(expected)
            val actual = ColorInternalUtils.hsvToColor(hsv[0], hsv[1], hsv[2], expected.alpha)
            assertEquals("red mismatch for $expected", expected.red, actual.red, 0.001f)
            assertEquals("green mismatch for $expected", expected.green, actual.green, 0.001f)
            assertEquals("blue mismatch for $expected", expected.blue, actual.blue, 0.001f)
            assertEquals("alpha mismatch for $expected", expected.alpha, actual.alpha, 0.001f)
        }
    }

    @Test
    fun colorToHexFormatsUppercaseArgbWithZeroPadding() {
        assertEquals("#FFFF0000", ColorInternalUtils.colorToHex(Color.Red))
        assertEquals("#FF000000", ColorInternalUtils.colorToHex(Color.Black))
        assertEquals("#FFFFFFFF", ColorInternalUtils.colorToHex(Color.White))
        assertEquals("#80050A0F", ColorInternalUtils.colorToHex(Color(0x80050A0F)))
    }
}
