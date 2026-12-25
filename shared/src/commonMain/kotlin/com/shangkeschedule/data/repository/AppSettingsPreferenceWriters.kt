package com.shangkeschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.AutoControlMode
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.model.GpaScale
import com.shangkeschedule.data.model.MorningAlarmMode
import com.shangkeschedule.data.model.MorningAlarmWeeklyTimes
import com.shangkeschedule.data.model.NextCardMode
import com.shangkeschedule.data.model.RefreshRateMode
import com.shangkeschedule.data.model.StartScreen
import com.shangkeschedule.data.model.newMorningAlarmWeeklyRevision
import com.shangkeschedule.ui.schedule.ScheduleViewMode
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.AnimationStyle
import com.shangkeschedule.ui.theme.MotionSpeed

/**
 * 全局偏好 DataStore 原子写入协作者。
 *
 * 将「整包写入」与「按单字段原子编辑」从 [AppSettingsRepository] 拆离，
 * 避免仓库主体膨胀为 900+ 行上帝类，同时保持所有交互式修改仅写入目标键。
 */
internal class AppSettingsPreferenceWriters(
    private val dataStore: DataStore<Preferences>
) {
    suspend fun insertOrUpdateAppSettings(newSettings: AppSettingsModel) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_CURRENT_COURSE_TABLE_ID] = newSettings.currentCourseTableId
            prefs[AppSettingsModel.KEY_REMINDER_ENABLED] = newSettings.reminderEnabled
            prefs[AppSettingsModel.KEY_REMIND_BEFORE_MINUTES] = newSettings.remindBeforeMinutes
            prefs[AppSettingsModel.KEY_SKIPPED_DATES] = newSettings.skippedDates
            prefs[AppSettingsModel.KEY_AUTO_MODE_ENABLED] = newSettings.autoModeEnabled
            prefs[AppSettingsModel.KEY_AUTO_CONTROL_MODE] = newSettings.autoControlMode.value
            prefs[AppSettingsModel.KEY_COMPAT_WEARABLE_SYNC] = newSettings.compatWearableSync
            prefs[AppSettingsModel.KEY_DYNAMIC_ISLAND_ENABLED] = newSettings.dynamicIslandEnabled
            prefs[AppSettingsModel.KEY_SHOW_NON_CURRENT_WEEK_COURSES] = newSettings.showNonCurrentWeekCourses
            prefs[AppSettingsModel.KEY_START_SCREEN] = newSettings.startScreen.value
            prefs[AppSettingsModel.KEY_THEME_MODE] = newSettings.themeMode.value
            prefs[AppSettingsModel.KEY_THEME_PRESET] = newSettings.themePreset.value
            prefs[AppSettingsModel.KEY_DEVELOPER_MODE_ENABLED] = newSettings.developerModeEnabled
            prefs[AppSettingsModel.KEY_COUPLE_SCHEDULE_ENABLED] = newSettings.coupleScheduleEnabled
            prefs[AppSettingsModel.KEY_COUPLE_SHOW_TIME_RANGES] = newSettings.coupleShowTimeRanges
            prefs[AppSettingsModel.KEY_SELF_COURSE_COLOR_INDEX] = newSettings.selfCourseColorIndex
            prefs[AppSettingsModel.KEY_CRUSH_COURSE_COLOR_INDEX] = newSettings.crushCourseColorIndex
            prefs[AppSettingsModel.KEY_SCHEDULE_VIEW_MODE] = newSettings.scheduleViewMode.value
            prefs[AppSettingsModel.KEY_GLASS_BLUR_RADIUS_DP] = newSettings.glassBlurRadiusDp
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_ENABLED] = newSettings.glassRefractionEnabled
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_HEIGHT_DP] = newSettings.glassRefractionHeightDp
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_AMOUNT_DP] = newSettings.glassRefractionAmountDp
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_DISPERSION] = newSettings.glassRefractionDispersion
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_DEPTH_EFFECT] = newSettings.glassRefractionDepthEffect
            prefs[AppSettingsModel.KEY_ANIMATION_STYLE] = newSettings.animationStyle.value
            prefs[AppSettingsModel.KEY_DISABLED_ANIMATION_GROUPS] =
                newSettings.disabledAnimationGroups.map { it.value }.toSet()
            prefs[AppSettingsModel.KEY_REDUCE_MOTION_ENABLED] = newSettings.reduceMotionEnabled
            prefs[AppSettingsModel.KEY_MOTION_SPEED] = newSettings.motionSpeed.value
            prefs[AppSettingsModel.KEY_NEXT_CARD_MODE] = newSettings.nextCardMode.value
            prefs[AppSettingsModel.KEY_REFRESH_RATE_MODE] = newSettings.refreshRateMode.value
            prefs[AppSettingsModel.KEY_STAR_PROMPT_SHOWN] = newSettings.starPromptShown
        }
    }

    suspend fun updateSupplementalSettingsAtomically(settings: AppSettingsModel) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_PROFILE_NICKNAME] = settings.profileNickname
            prefs[AppSettingsModel.KEY_PROFILE_SCHOOL] = settings.profileSchool
            prefs[AppSettingsModel.KEY_PROFILE_COLLEGE] = settings.profileCollege
            prefs[AppSettingsModel.KEY_PROFILE_MAJOR] = settings.profileMajor
            prefs[AppSettingsModel.KEY_PROFILE_GRADE] = settings.profileGrade
            prefs[AppSettingsModel.KEY_PROFILE_SIGNATURE] = settings.profileSignature
            prefs[AppSettingsModel.KEY_PROFILE_AVATAR_PATH] = settings.profileAvatarPath
            prefs[AppSettingsModel.KEY_MORNING_ALARM_ENABLED] = settings.morningAlarmEnabled
            prefs[AppSettingsModel.KEY_MORNING_ALARM_LEAD_MINUTES] =
                settings.morningAlarmLeadMinutes.coerceIn(0, 180)
            prefs[AppSettingsModel.KEY_MORNING_ALARM_MODE] = settings.morningAlarmMode.name
            prefs[AppSettingsModel.KEY_MORNING_ALARM_WEEKLY_TIMES] =
                MorningAlarmWeeklyTimes.encode(settings.morningAlarmWeeklyTimes)
            prefs[AppSettingsModel.KEY_MORNING_ALARM_WEEKLY_REVISION] = newMorningAlarmWeeklyRevision()
            prefs[AppSettingsModel.KEY_NEXT_CLASS_NOTIFICATION_ENABLED] =
                settings.nextClassNotificationEnabled
            prefs[AppSettingsModel.KEY_EXAM_COUNTDOWN_REMINDER_ENABLED] =
                settings.examCountdownReminderEnabled
            prefs[AppSettingsModel.KEY_GPA_SCALE] = settings.gpaScale.value
            prefs[AppSettingsModel.KEY_CREDIT_REQUIREMENTS] =
                CreditRequirement.encode(settings.creditRequirements)
        }
    }

    suspend fun updateCurrentCourseTableId(value: String) {
        dataStore.edit { it[AppSettingsModel.KEY_CURRENT_COURSE_TABLE_ID] = value }
    }

    suspend fun updateShowNonCurrentWeekCourses(value: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_SHOW_NON_CURRENT_WEEK_COURSES] = value }
    }

    suspend fun updateStartScreen(value: StartScreen) {
        dataStore.edit { it[AppSettingsModel.KEY_START_SCREEN] = value.value }
    }

    suspend fun updateThemeMode(value: AppThemeMode) {
        dataStore.edit { it[AppSettingsModel.KEY_THEME_MODE] = value.value }
    }

    suspend fun updateDeveloperModeEnabled(value: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_DEVELOPER_MODE_ENABLED] = value }
    }

    suspend fun updateCoupleScheduleEnabled(value: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_COUPLE_SCHEDULE_ENABLED] = value }
    }

    suspend fun updateCoupleShowTimeRanges(value: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_COUPLE_SHOW_TIME_RANGES] = value }
    }

    suspend fun updateSelfCourseColorIndex(value: Int) {
        dataStore.edit { it[AppSettingsModel.KEY_SELF_COURSE_COLOR_INDEX] = value }
    }

    suspend fun updateCrushCourseColorIndex(value: Int) {
        dataStore.edit { it[AppSettingsModel.KEY_CRUSH_COURSE_COLOR_INDEX] = value }
    }

    suspend fun updateThemePreset(preset: AppThemePreset) {
        dataStore.edit { it[AppSettingsModel.KEY_THEME_PRESET] = preset.value }
    }

    suspend fun updateRefreshRateMode(mode: RefreshRateMode) {
        dataStore.edit { it[AppSettingsModel.KEY_REFRESH_RATE_MODE] = mode.value }
    }

    suspend fun updateScheduleViewMode(mode: ScheduleViewMode) {
        dataStore.edit { it[AppSettingsModel.KEY_SCHEDULE_VIEW_MODE] = mode.value }
    }

    suspend fun updateReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_REMINDER_ENABLED] = enabled }
    }

    suspend fun updateRemindBeforeMinutes(minutes: Int) {
        dataStore.edit { it[AppSettingsModel.KEY_REMIND_BEFORE_MINUTES] = minutes }
    }

    suspend fun updateSkippedDates(dates: Set<String>) {
        dataStore.edit { it[AppSettingsModel.KEY_SKIPPED_DATES] = dates }
    }

    suspend fun addSkippedDates(dates: Collection<String>) {
        if (dates.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[AppSettingsModel.KEY_SKIPPED_DATES] ?: emptySet()
            prefs[AppSettingsModel.KEY_SKIPPED_DATES] = current + dates
        }
    }

    suspend fun removeSkippedDate(date: String) {
        dataStore.edit { prefs ->
            val current = prefs[AppSettingsModel.KEY_SKIPPED_DATES] ?: emptySet()
            prefs[AppSettingsModel.KEY_SKIPPED_DATES] = current - date
        }
    }

    suspend fun updateAutoModeEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_AUTO_MODE_ENABLED] = enabled }
    }

    suspend fun updateAutoControlMode(mode: AutoControlMode) {
        dataStore.edit { it[AppSettingsModel.KEY_AUTO_CONTROL_MODE] = mode.value }
    }

    suspend fun updateAutoMode(enabled: Boolean, mode: AutoControlMode) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_AUTO_MODE_ENABLED] = enabled
            prefs[AppSettingsModel.KEY_AUTO_CONTROL_MODE] = mode.value
        }
    }

    suspend fun updateCompatWearableSync(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_COMPAT_WEARABLE_SYNC] = enabled }
    }

    suspend fun updateDynamicIslandEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_DYNAMIC_ISLAND_ENABLED] = enabled }
    }

    suspend fun updateNextClassNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_NEXT_CLASS_NOTIFICATION_ENABLED] = enabled }
    }

    suspend fun updateExamCountdownReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_EXAM_COUNTDOWN_REMINDER_ENABLED] = enabled }
    }

    suspend fun updateStarPromptShown(shown: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_STAR_PROMPT_SHOWN] = shown }
    }

    suspend fun updateMorningAlarmEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            if ((prefs[AppSettingsModel.KEY_MORNING_ALARM_ENABLED] ?: false) != enabled) {
                prefs[AppSettingsModel.KEY_MORNING_ALARM_WEEKLY_REVISION] = newMorningAlarmWeeklyRevision()
            }
            prefs[AppSettingsModel.KEY_MORNING_ALARM_ENABLED] = enabled
        }
    }

    suspend fun updateMorningAlarmLeadMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(0, 180)
        dataStore.edit { prefs ->
            if ((prefs[AppSettingsModel.KEY_MORNING_ALARM_LEAD_MINUTES] ?: 45) != clamped) {
                prefs[AppSettingsModel.KEY_MORNING_ALARM_WEEKLY_REVISION] = newMorningAlarmWeeklyRevision()
            }
            prefs[AppSettingsModel.KEY_MORNING_ALARM_LEAD_MINUTES] = clamped
        }
    }

    suspend fun updateMorningAlarmSchedule(
        mode: MorningAlarmMode,
        weeklyTimes: Map<Int, String>,
        revision: String
    ) {
        require(revision.matches(Regex("[A-Za-z0-9-]{1,80}")))
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_MORNING_ALARM_MODE] = mode.name
            prefs[AppSettingsModel.KEY_MORNING_ALARM_WEEKLY_TIMES] = MorningAlarmWeeklyTimes.encode(weeklyTimes)
            prefs[AppSettingsModel.KEY_MORNING_ALARM_WEEKLY_REVISION] = revision
        }
    }

    suspend fun updateGlassBlurRadius(radiusDp: Float) {
        dataStore.edit { it[AppSettingsModel.KEY_GLASS_BLUR_RADIUS_DP] = radiusDp }
    }

    suspend fun updateGlassRefractionAll(
        enabled: Boolean,
        heightDp: Float,
        amountDp: Float,
        dispersion: Boolean,
        depthEffect: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_ENABLED] = enabled
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_HEIGHT_DP] = heightDp
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_AMOUNT_DP] = amountDp
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_DISPERSION] = dispersion
            prefs[AppSettingsModel.KEY_GLASS_REFRACTION_DEPTH_EFFECT] = depthEffect
        }
    }

    suspend fun updateAnimationStyle(style: AnimationStyle) {
        dataStore.edit { it[AppSettingsModel.KEY_ANIMATION_STYLE] = style.value }
    }

    suspend fun setAnimationGroupEnabled(group: AnimationGroup, enabled: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[AppSettingsModel.KEY_DISABLED_ANIMATION_GROUPS] ?: emptySet()
            prefs[AppSettingsModel.KEY_DISABLED_ANIMATION_GROUPS] =
                if (enabled) current - group.value else current + group.value
        }
    }

    suspend fun updateReduceMotionEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_REDUCE_MOTION_ENABLED] = enabled }
    }

    suspend fun updateMotionSpeed(speed: MotionSpeed) {
        dataStore.edit { it[AppSettingsModel.KEY_MOTION_SPEED] = speed.value }
    }

    suspend fun updateNextCardMode(mode: NextCardMode) {
        dataStore.edit { it[AppSettingsModel.KEY_NEXT_CARD_MODE] = mode.value }
    }

    suspend fun updateProfileInfo(
        nickname: String,
        school: String,
        college: String,
        major: String,
        grade: String,
        signature: String
    ) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_PROFILE_NICKNAME] = nickname
            prefs[AppSettingsModel.KEY_PROFILE_SCHOOL] = school
            prefs[AppSettingsModel.KEY_PROFILE_COLLEGE] = college
            prefs[AppSettingsModel.KEY_PROFILE_MAJOR] = major
            prefs[AppSettingsModel.KEY_PROFILE_GRADE] = grade
            prefs[AppSettingsModel.KEY_PROFILE_SIGNATURE] = signature
        }
    }

    suspend fun updateProfileAvatarPath(path: String) {
        dataStore.edit { it[AppSettingsModel.KEY_PROFILE_AVATAR_PATH] = path }
    }

    suspend fun updateGpaScale(scale: GpaScale) {
        dataStore.edit { it[AppSettingsModel.KEY_GPA_SCALE] = scale.value }
    }

    suspend fun updateCreditRequirements(requirements: List<CreditRequirement>) {
        dataStore.edit { it[AppSettingsModel.KEY_CREDIT_REQUIREMENTS] = CreditRequirement.encode(requirements) }
    }

    suspend fun mutateCreditRequirements(
        transform: (List<CreditRequirement>) -> List<CreditRequirement>
    ) {
        dataStore.edit { prefs ->
            val current = CreditRequirement.decode(prefs[AppSettingsModel.KEY_CREDIT_REQUIREMENTS])
            prefs[AppSettingsModel.KEY_CREDIT_REQUIREMENTS] =
                CreditRequirement.encode(transform(current))
        }
    }

    suspend fun updateAdapterSyncRecord(kind: String, updatedCount: Int, atMillis: Long) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_ADAPTER_SYNC_AT] = atMillis.toString()
            prefs[AppSettingsModel.KEY_ADAPTER_SYNC_KIND] = kind
            prefs[AppSettingsModel.KEY_ADAPTER_SYNC_COUNT] = updatedCount.toString()
        }
    }

    suspend fun updateAiImportEnabled(enabled: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_AI_IMPORT_ENABLED] = enabled }
    }

    suspend fun updateAiImportNoticeAccepted(accepted: Boolean) {
        dataStore.edit { it[AppSettingsModel.KEY_AI_IMPORT_NOTICE_ACCEPTED] = accepted }
    }
}
