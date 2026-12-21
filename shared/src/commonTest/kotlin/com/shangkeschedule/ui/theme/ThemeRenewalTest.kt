package com.shangkeschedule.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.ui.today.todayFinishedCourseContentAlpha
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ThemeRenewalTest {
    @Test
    fun threeThemesUseNewDistinctIdentities() {
        assertEquals(0xFF2165A6.toInt(), appColorTokens(false, AppThemePreset.IOS).primary.toArgb())
        assertEquals(0xFF73548F.toInt(), appColorTokens(false, AppThemePreset.SOFT).primary.toArgb())
        assertEquals(0xFF9A4938.toInt(), appColorTokens(false, AppThemePreset.CLAUDE).primary.toArgb())
        assertEquals(0xFFF4F7FA.toInt(), appColorTokens(false, AppThemePreset.IOS).pageBg.toArgb())
        assertEquals(0xFFF7F3F8.toInt(), appColorTokens(false, AppThemePreset.SOFT).pageBg.toArgb())
        assertEquals(0xFFF7F3EB.toInt(), appColorTokens(false, AppThemePreset.CLAUDE).pageBg.toArgb())
    }

    @Test
    fun shapeAndTypographyExpressDifferentPersonalities() {
        val density = Density(1f)
        val size = Size(320f, 180f)
        fun androidx.compose.foundation.shape.CornerBasedShape.radius() =
            topStart.toPx(size, density).dp
        assertEquals(20.dp, appShapeTokens(AppThemePreset.IOS).card.radius())
        assertEquals(24.dp, appShapeTokens(AppThemePreset.SOFT).card.radius())
        assertEquals(12.dp, appShapeTokens(AppThemePreset.CLAUDE).card.radius())
        assertNotEquals(
            appTypeTokens(AppThemePreset.IOS).pageTitle,
            appTypeTokens(AppThemePreset.CLAUDE).pageTitle
        )
    }

    @Test
    fun primaryTextAndButtonsRemainReadableInEveryPreset() {
        for (preset in AppThemePreset.entries) for (dark in listOf(false, true)) {
            val colors = appColorTokens(dark, preset)
            for (surface in listOf(colors.pageBg, colors.cardBg, colors.cardBgElevated)) {
                assertTrue(
                    contrastRatio(colors.textPrimary, surface) >= 4.5,
                    "$preset dark=$dark primary text on $surface"
                )
                assertTrue(
                    contrastRatio(colors.textSecondary, surface) >= 4.5,
                    "$preset dark=$dark secondary text on $surface"
                )
            }
            assertTrue(
                contrastRatio(colors.textOnPrimary, colors.primary) >= 4.5,
                "$preset dark=$dark primary button"
            )
        }
    }

    @Test
    fun finishedCoursesKeepTheirContentReadable() {
        assertEquals(1f, todayFinishedCourseContentAlpha)
    }
}

private fun contrastRatio(foreground: Color, background: Color): Double {
    val first = foreground.compositeOver(background).relativeLuminance()
    val second = background.relativeLuminance()
    return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
}

private fun Color.compositeOver(background: Color): Color = Color(
    red = red * alpha + background.red * (1f - alpha),
    green = green * alpha + background.green * (1f - alpha),
    blue = blue * alpha + background.blue * (1f - alpha),
    alpha = 1f
)

private fun Color.relativeLuminance(): Double {
    fun channel(value: Float): Double {
        val normalized = value.toDouble()
        return if (normalized <= 0.04045) normalized / 12.92
        else ((normalized + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(red) + 0.7152 * channel(green) + 0.0722 * channel(blue)
}
