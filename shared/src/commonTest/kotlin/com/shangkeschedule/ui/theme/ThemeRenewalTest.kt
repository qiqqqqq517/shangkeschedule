package com.shangkeschedule.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.ui.schedule.components.resolveCourseBlockColors
import com.shangkeschedule.ui.today.TODAY_FINISHED_COURSE_CONTENT_ALPHA
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ThemeRenewalTest {
    @Test
    fun threeThemesUseNewDistinctIdentities() {
        val iosLight = appColorTokens(false, AppThemePreset.IOS)
        val softLight = appColorTokens(false, AppThemePreset.SOFT)
        val claudeLight = appColorTokens(false, AppThemePreset.CLAUDE)
        val iosDark = appColorTokens(true, AppThemePreset.IOS)
        val softDark = appColorTokens(true, AppThemePreset.SOFT)
        val claudeDark = appColorTokens(true, AppThemePreset.CLAUDE)

        assertEquals(0xFF2558E0.toInt(), iosLight.primary.toArgb())
        assertEquals(0xFF2B6B5A.toInt(), softLight.primary.toArgb())
        assertEquals(0xFF8E2B25.toInt(), claudeLight.primary.toArgb())

        assertEquals(0xFFF6F8FC.toInt(), iosLight.pageBg.toArgb())
        assertEquals(0xFFF5F3EC.toInt(), softLight.pageBg.toArgb())
        assertEquals(0xFFF3EDE1.toInt(), claudeLight.pageBg.toArgb())

        assertEquals(0xFF0A0D13.toInt(), iosDark.pageBg.toArgb())
        assertEquals(0xFF141916.toInt(), softDark.pageBg.toArgb())
        assertEquals(0xFF181310.toInt(), claudeDark.pageBg.toArgb())

        // 三套主题各自保持鲜明双色渐变，不退化为同色
        assertNotEquals(iosLight.gradientStart.toArgb(), iosLight.gradientEnd.toArgb())
        assertNotEquals(softLight.gradientStart.toArgb(), softLight.gradientEnd.toArgb())
        assertNotEquals(claudeLight.gradientStart.toArgb(), claudeLight.gradientEnd.toArgb())
    }

    @Test
    fun shapeAndTypographyExpressDifferentPersonalities() {
        val density = Density(1f)
        val size = Size(320f, 180f)
        fun androidx.compose.foundation.shape.CornerBasedShape.radius() =
            topStart.toPx(size, density).dp
        assertEquals(14.dp, appShapeTokens(AppThemePreset.IOS).card.radius())
        assertEquals(26.dp, appShapeTokens(AppThemePreset.SOFT).card.radius())
        assertEquals(8.dp, appShapeTokens(AppThemePreset.CLAUDE).card.radius())

        assertEquals(20.dp, appShapeTokens(AppThemePreset.IOS).heroCard.radius())
        assertEquals(30.dp, appShapeTokens(AppThemePreset.SOFT).heroCard.radius())
        assertEquals(10.dp, appShapeTokens(AppThemePreset.CLAUDE).heroCard.radius())

        assertNotEquals(
            appTypeTokens(AppThemePreset.IOS).pageTitle,
            appTypeTokens(AppThemePreset.CLAUDE).pageTitle
        )
        assertNotEquals(
            appTypeTokens(AppThemePreset.IOS).titleWeight,
            appTypeTokens(AppThemePreset.SOFT).titleWeight
        )
    }

    @Test
    fun primaryTextAndButtonsRemainReadableInEveryPreset() {
        for (preset in AppThemePreset.entries) for (dark in listOf(false, true)) {
            val colors = appColorTokens(dark, preset)
            for (surface in listOf(colors.pageBg, colors.cardBg, colors.cardBgElevated, colors.inputBg)) {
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
            assertTrue(
                contrastRatio(colors.badgeFg, colors.badgeBg) >= 4.5,
                "$preset dark=$dark badge"
            )
        }
    }

    @Test
    fun allCoursePaletteSwatchesMeetHighContrast() {
        for (preset in AppThemePreset.entries) for (dark in listOf(false, true)) {
            val palette = preset.gridStyle.courseColorMaps
            palette.forEachIndexed { idx, pair ->
                val resolved = resolveCourseBlockColors(
                    palette = appCourseBlockTokens(preset).palette,
                    isDarkTheme = dark,
                    colorPair = pair,
                    blockAlpha = 1f,
                    fallbackContent = if (dark) Color.White else Color.Black
                )
                val ratio = contrastRatio(resolved.content, resolved.background)
                assertTrue(
                    ratio >= 7.0,
                    "$preset dark=$dark swatch #$idx contrast=$ratio < 7.0"
                )
            }
        }
    }

    @Test
    fun finishedCoursesKeepTheirContentReadable() {
        assertEquals(1f, TODAY_FINISHED_COURSE_CONTENT_ALPHA)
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
