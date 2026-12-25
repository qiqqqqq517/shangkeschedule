package com.shangkeschedule.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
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
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 三大主题设计不变量测试：
 * 不写死历史具体色号或固定圆角数字，只守护区分度、层级关系、命名清洁与无障碍可读性。
 */
class ThemeRenewalTest {
    @Test
    fun presetIdentifiersExcludeLegacyBrandNames() {
        for (preset in AppThemePreset.entries) {
            val lowerName = preset.name.lowercase()
            val lowerValue = preset.value.lowercase()
            assertFalse("ios" in lowerName || "claude" in lowerName, "unexpected name: ${preset.name}")
            assertFalse("ios" in lowerValue || "claude" in lowerValue, "unexpected value: ${preset.value}")
        }
    }

    @Test
    fun fromStringMigratesLegacyPresetValues() {
        assertEquals(AppThemePreset.MIST, AppThemePreset.fromString("SOFT"))
        assertEquals(AppThemePreset.INK, AppThemePreset.fromString("CLAUDE"))
        for (legacyGlacier in listOf("IOS", "ORIGINAL", "SLEEPY", "TIMETABLE", "AIRY")) {
            assertEquals(AppThemePreset.GLACIER, AppThemePreset.fromString(legacyGlacier), "value=$legacyGlacier")
        }
        assertEquals(AppThemePreset.GLACIER, AppThemePreset.fromString("UNKNOWN_PRESET"))
        assertEquals(AppThemePreset.GLACIER, AppThemePreset.fromString(null))
    }

    @Test
    fun threeThemesMaintainDistinctIdentitiesAndGradients() {
        val presets = AppThemePreset.entries
        assertTrue(presets.size == 3, "expected 3 theme presets, got ${presets.size}")

        for (dark in listOf(false, true)) {
            val tokens = presets.map { appColorTokens(dark, it) }
            assertEquals(
                presets.size,
                tokens.map { it.primary.toArgb() }.toSet().size,
                "dark=$dark primary colors must stay distinct across presets"
            )
            assertEquals(
                presets.size,
                tokens.map { it.pageBg.toArgb() }.toSet().size,
                "dark=$dark pageBg colors must stay distinct across presets"
            )
            tokens.forEachIndexed { idx, colorTokens ->
                assertNotEquals(
                    colorTokens.gradientStart.toArgb(),
                    colorTokens.gradientEnd.toArgb(),
                    "${presets[idx]} dark=$dark gradient must not collapse to a single color"
                )
            }
        }
    }

    @Test
    fun shapesAndTypographyPreserveThemeHierarchy() {
        val density = Density(1f)
        val size = Size(320f, 180f)
        fun CornerBasedShape.radius() = topStart.toPx(size, density).dp

        val inkCard = appShapeTokens(AppThemePreset.INK).card.radius()
        val glacierCard = appShapeTokens(AppThemePreset.GLACIER).card.radius()
        val mistCard = appShapeTokens(AppThemePreset.MIST).card.radius()
        assertTrue(inkCard < glacierCard && glacierCard < mistCard, "card radii must order INK < GLACIER < MIST")

        val inkHero = appShapeTokens(AppThemePreset.INK).heroCard.radius()
        val glacierHero = appShapeTokens(AppThemePreset.GLACIER).heroCard.radius()
        val mistHero = appShapeTokens(AppThemePreset.MIST).heroCard.radius()
        assertTrue(inkHero < glacierHero && glacierHero < mistHero, "hero radii must order INK < GLACIER < MIST")

        assertNotEquals(
            appTypeTokens(AppThemePreset.GLACIER).pageTitle,
            appTypeTokens(AppThemePreset.INK).pageTitle
        )
        assertNotEquals(
            appTypeTokens(AppThemePreset.GLACIER).titleWeight,
            appTypeTokens(AppThemePreset.MIST).titleWeight
        )
    }

    @Test
    fun previewSpecMatchesThemeTokensAndSwatches() {
        for (preset in AppThemePreset.entries) for (dark in listOf(false, true)) {
            val spec = themePresetPreviewSpec(preset, dark)
            val tokens = appColorTokens(dark, preset)
            assertEquals(tokens.pageBg, spec.pageBg)
            assertEquals(tokens.cardBg, spec.cardBg)
            assertEquals(tokens.primary, spec.primary)
            assertEquals(3, spec.swatchColors.size)
        }
    }

    @Test
    fun primaryTextButtonsBadgesAndSnackbarMeetWcagAa() {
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
            assertTrue(
                contrastRatio(colors.snackbarFg, colors.snackbarBg) >= 4.5,
                "$preset dark=$dark snackbar"
            )
        }
        val schemes = listOf(
            "GLACIER light" to glacierLightColorScheme(),
            "GLACIER dark" to glacierDarkColorScheme(),
            "MIST light" to mistLightColorScheme(),
            "MIST dark" to mistDarkColorScheme(),
            "INK light" to inkLightColorScheme(),
            "INK dark" to inkDarkColorScheme(),
        )
        for ((label, scheme) in schemes) {
            assertTrue(
                contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5,
                "$label onPrimary on primary"
            )
            assertTrue(
                contrastRatio(scheme.onError, scheme.error) >= 4.5,
                "$label onError on error"
            )
        }
    }

    @Test
    fun allCoursePaletteSwatchesMeetWcagAaa() {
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
    fun scheduleHighlightAndFinishedCourseRemainReadable() {
        for (preset in AppThemePreset.entries) {
            assertTrue(
                appScheduleHighlightTokens(preset).todayColumnAlpha >= 0.80f,
                "$preset todayColumnAlpha must stay clearly legible"
            )
        }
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
