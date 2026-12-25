package com.shangkeschedule.ui.theme

import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.data.model.AppThemePreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ThemeAppearanceConfigTest {
    @Test
    fun unrelatedSettingsDoNotChangeAppearanceConfig() {
        val base = AppSettingsModel()
        val mutated = base.copy(
            currentCourseTableId = "table-other",
            reminderEnabled = true,
            remindBeforeMinutes = 30,
            skippedDates = setOf("2026-12-25"),
            autoModeEnabled = true,
            developerModeEnabled = true,
            starPromptShown = true,
            morningAlarmEnabled = true,
            morningAlarmLeadMinutes = 60,
            profileNickname = "tester",
            profileSchool = "TestU",
            coupleScheduleEnabled = true,
            showNonCurrentWeekCourses = true,
        )
        assertEquals(base.toThemeAppearanceConfig(), mutated.toThemeAppearanceConfig())
    }

    @Test
    fun visualSettingsChangeAppearanceConfig() {
        val base = AppSettingsModel()
        assertNotEquals(
            base.toThemeAppearanceConfig(),
            base.copy(themeMode = AppThemeMode.DARK).toThemeAppearanceConfig()
        )
        assertNotEquals(
            base.toThemeAppearanceConfig(),
            base.copy(themePreset = AppThemePreset.CLAUDE).toThemeAppearanceConfig()
        )
        assertNotEquals(
            base.toThemeAppearanceConfig(),
            base.copy(glassBlurRadiusDp = 12f).toThemeAppearanceConfig()
        )
        assertNotEquals(
            base.toThemeAppearanceConfig(),
            base.copy(glassRefractionEnabled = true).toThemeAppearanceConfig()
        )
        assertNotEquals(
            base.toThemeAppearanceConfig(),
            base.copy(reduceMotionEnabled = true).toThemeAppearanceConfig()
        )
    }

    @Test
    fun defaultAppearanceConfigMatchesDefaultAppSettings() {
        assertEquals(ThemeAppearanceConfig(), AppSettingsModel().toThemeAppearanceConfig())
    }
}
