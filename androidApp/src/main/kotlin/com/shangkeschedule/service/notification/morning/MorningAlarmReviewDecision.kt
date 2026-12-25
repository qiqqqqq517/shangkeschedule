package com.shangkeschedule.service.notification.morning

import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.MorningAlarmMode
import com.shangkeschedule.data.model.MorningAlarmWeeklyTimes
import com.shangkeschedule.notification.plan.MorningAlarmSemesterProjection
import com.shangkeschedule.notification.plan.MorningAlarmWeeklyRisk
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber

internal object MorningAlarmReviewDecision {
    enum class Notice { POST, CANCEL, KEEP }

    fun notice(enabled: Boolean, pending: Boolean, clearResolved: Boolean): Notice = when {
        !enabled -> Notice.CANCEL
        pending -> Notice.POST
        clearResolved -> Notice.CANCEL
        else -> Notice.KEEP
    }

    fun requiresReview(
        settings: AppSettingsModel,
        confirmed: Map<DayOfWeek, LocalTime>,
        projection: MorningAlarmSemesterProjection.Result
    ): Boolean {
        if (settings.morningAlarmMode != MorningAlarmMode.HYBRID_WEEKLY) {
            return settings.morningAlarmWeeklyTimes.isNotEmpty()
        }
        val times = settings.morningAlarmWeeklyTimes
        val normalizedValid = times.isNotEmpty() && times == MorningAlarmWeeklyTimes.normalize(times)
        val expected = if (normalizedValid) {
            times.mapKeys { (day, _) -> DayOfWeek.entries.first { it.isoDayNumber == day } }
                .mapValues { (_, value) -> LocalTime.parse(value) }
        } else {
            null
        }
        val start = projection.coverageStart
        val end = projection.coverageEnd
        return expected == null ||
            confirmed != expected ||
            !projection.complete ||
            start == null ||
            end == null ||
            MorningAlarmWeeklyRisk.assess(start, end, true, projection.alarms, expected).unsafe.isNotEmpty()
    }

    fun sameSettings(first: AppSettingsModel, second: AppSettingsModel): Boolean =
        first.morningAlarmEnabled == second.morningAlarmEnabled &&
            first.morningAlarmMode == second.morningAlarmMode &&
            first.morningAlarmWeeklyTimes == second.morningAlarmWeeklyTimes &&
            first.morningAlarmWeeklyRevision == second.morningAlarmWeeklyRevision &&
            first.morningAlarmLeadMinutes == second.morningAlarmLeadMinutes &&
            first.currentCourseTableId == second.currentCourseTableId &&
            first.skippedDates == second.skippedDates
}
