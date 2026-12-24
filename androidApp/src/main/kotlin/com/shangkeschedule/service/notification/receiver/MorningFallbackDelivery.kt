package com.shangkeschedule.service.notification.receiver

import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.notification.morning.MorningAlarmSyncGate

internal fun dispatchMorningFallback(readEnabled: () -> Boolean, post: () -> Unit) = MorningAlarmSyncGate.run {
    if (readEnabled()) post()
}

/** 课前提醒投递前复核开关与跳过日期；读库失败时保守放弃，避免关闭后旧闹钟继续发通知。 */
internal suspend fun dispatchCourseReminder(
    readSettings: suspend () -> AppSettingsModel,
    courseDate: String,
    post: (compatWearableSync: Boolean) -> Unit
) {
    val settings = readSettings()
    if (!settings.reminderEnabled) return
    if (courseDate in settings.skippedDates) return
    post(settings.compatWearableSync)
}
