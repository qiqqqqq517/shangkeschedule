package com.shangkeschedule.service.notification.reminder

import android.content.Context
import android.content.Intent
import com.shangkeschedule.data.db.widget.WidgetCourse
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.notification.plan.ReminderEngine
import com.shangkeschedule.notification.plan.ReminderPlan
import com.shangkeschedule.service.notification.alarm.AlarmScheduler
import com.shangkeschedule.service.notification.notify.PostedNotificationRegistry
import com.shangkeschedule.service.notification.receiver.ReminderAlarmReceiver
import com.shangkeschedule.tool.AppLog
import kotlinx.datetime.LocalDateTime

/**
 * 课程提醒**排程策略**：把「每节课开始前 N 分钟」挂成系统闹钟，并回收已失效的站内提醒。
 *
 * 从 `NotificationScheduler` 按作用拆出，只负责课程提醒这一件事：
 *  1. 用 [ReminderEngine.reminderDateTime] 算每节课的提醒时刻，已过期的跳过；
 *  2. 请求码经 [AlarmScheduler] 按 occurrence 身份分配（**本轮内**同一 occurrence 复用同一个码，
 *     跨轮不保证稳定——见 `AlarmCodeBook`：每轮 `reset()` 后重新编号。精确撤销靠
 *     `AlarmScheduler.cancelAll()` 每轮全量扫掉 `61000–61199` 整段，不依赖记住某个码）；
 *  3. 已投递、但本轮不再计划的提醒通知由 [PostedNotificationRegistry] 回收
 *     —— 旧实现只 `AlarmManager.cancel()` 不 `NotificationManager.cancel()`，提醒会永久残留状态栏。
 *
 * 总开关关闭时**连带回收**站内提醒，而不只是「不排新闹钟」。
 */
internal class CourseReminderScheduler(
    private val context: Context,
    private val alarms: AlarmScheduler
) {

    private val registry = PostedNotificationRegistry(context)

    private companion object {
        private const val TAG = "CourseReminderScheduler"
    }

    /**
     * 按总开关排程课程提醒。
     *
     * @param courses 已由 [ReminderEngine.effectiveCourses] 过滤过的有效课程
     * @param now     当前时刻（用于丢弃已过期的提醒时刻）
     * @return 本轮实际挂上的提醒条数
     */
    fun sync(settings: AppSettingsModel, courses: List<WidgetCourse>, now: LocalDateTime): ReminderSchedulingResult {
        if (!settings.reminderEnabled) {
            // 总开关关闭：连带回收站内提醒（旧实现只清闹钟，通知留在状态栏）
            registry.clear()
            return ReminderSchedulingResult(0, 0)
        }
        return schedule(courses, settings.remindBeforeMinutes, now)
    }

    private fun schedule(
        courses: List<WidgetCourse>,
        leadMinutes: Int,
        now: LocalDateTime
    ): ReminderSchedulingResult {
        // 「选哪几节课、挂到哪一刻、用哪个码」在 ReminderPlan 里（纯逻辑，可单测）；
        // 本方法只负责把决策结果落到系统闹钟 + 回收失效通知。
        val entries = ReminderPlan.select(
            courses = courses,
            leadMinutes = leadMinutes,
            now = now,
            availableSlots = alarms.totalSlots - alarms.usedSlots,
            codeOf = alarms::codeFor
        )

        // P2-25（2026-10-06）：逐条隔离异常。此前这一循环没有任何 try/catch，任一条 setExact
        // 抛 SecurityException（部分 OEM 对精确闹钟的数量/权限施加额外限制）就会中止整轮，
        // 导致**当天其余课程全部没有提醒**，并且连下面的 registry.pruneExcept 也一并跳过 ——
        // 后者留着会让「已删除/已改期课程」的陈旧通知继续驻留。
        val result = scheduleReminderEntries(entries,
            schedule = { entry -> alarms.setExact(applicationIntent(entry.course), entry.code, entry.triggerAt) },
            onFailure = { entry, error -> AppLog.w(TAG, "课程提醒排程失败：${entry.key}", error) }
        )

        // 回收：将待触发计划与仍有效（已提醒但未开课）的通知分开计算，
        // 避免新增无关日程触发重排时把已显示的课前提醒提前撤回。
        val activePosted = ReminderPlan.activeNotificationKeys(courses, leadMinutes, now)
        registry.pruneExcept(activePosted)
        return result
    }

    /** 独立清理已投递的课程提醒通知（供读库失败但用户已关闭开关时使用）。 */
    fun clearNotifications() {
        registry.clear()
    }

    /** 课程提醒广播的 Intent（接收器 = [ReminderAlarmReceiver]）。 */
    private fun applicationIntent(course: WidgetCourse): Intent =
        Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_COURSE_REMINDER
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_ID, course.id)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_DATE, course.date)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_NAME, course.name)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_TEACHER, course.teacher)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_POSITION, course.position)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_START, course.startTime)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_END, course.endTime)
            putExtra(ReminderAlarmReceiver.EXTRA_COURSE_COLOR, course.colorInt)
        }
}
