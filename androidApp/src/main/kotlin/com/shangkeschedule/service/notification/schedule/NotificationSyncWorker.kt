package com.shangkeschedule.service.notification.schedule

import android.content.Context
import com.shangkeschedule.tool.AppLog
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.WidgetRepository
import com.shangkeschedule.tool.runSuspendCatching
import org.koin.android.annotation.KoinWorker

/**
 * 通知排程薄壳 Worker。
 *
 * 只做一件事：构造 `NotificationScheduler` 并调用 `reschedule()`。
 * 之所以经过 WorkManager（而不是直接在 `SyncManager` 的协程里跑）：
 *  - 进程可能随时被杀，WorkManager 的持久化队列保证排程不丢；
 *  - 拿到系统级重试（`Result.retry()`）。
 *
 * 取代旧版的 `CourseNotificationWorker`（课程提醒）与 `DndSchedulerWorker`（自动勿扰）：
 * 两者各自读库、各自清理闹钟，且异常路径互不一致
 * （`DndSchedulerWorker` 抛异常即 failure，调度链断到下次触发源）。
 */
@KoinWorker
class NotificationSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
    private val appSettingsRepository: AppSettingsRepository,
    private val widgetRepository: WidgetRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val scheduler = NotificationScheduler(
            context = applicationContext,
            appSettingsRepository = appSettingsRepository,
            widgetRepository = widgetRepository
        )
        return runSuspendCatching {
            val summary = scheduler.reschedule()
            when {
                summary.readFailed -> {
                    AppLog.w(TAG, "排程读库失败，稍后重试")
                    Result.retry()
                }
                summary.failedStrategies > 0 -> {
                    AppLog.w(TAG, "有 ${summary.failedStrategies} 个策略排程失败，稍后重试补齐")
                    Result.retry()
                }
                else -> {
                    AppLog.d(
                        TAG,
                        "排程完成：课程提醒 ${summary.reminderCount} 条、自动模式 ${summary.autoModeCount} 条、" +
                            "早八 ${summary.morningAlarmResult}"
                    )
                    Result.success()
                }
            }
        }.getOrElse { e ->
            AppLog.e(TAG, "通知排程失败", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "NotificationSyncWorker"

        /** 唯一任务名：同一次设置/课表变更链上的重复触发会被 REPLACE 合并。 */
        const val UNIQUE_WORK_NAME = "NotificationSyncWorker_Sync_Update"

        /**
         * 请求一次重排（自愈入口）。
         *
         * R41-09：`reschedule()` 返回的 [NotificationScheduler.RescheduleSummary.failedStrategies]
         * 此前只在 Worker 自身内部被消费；TimeChangeReceiver / AlarmPermissionReceiver /
         * SyncManager 三处调用方直接丢弃该值 ⇒ 策略级失败只留日志，用户侧「当日提醒真空」
         * 且**不可自愈**（没有重试入口）。
         * 修法：把这三处的失败统一收敛到本方法 —— 唯一任务名保证同一时刻只有一个在跑，
         * 退避与重试由 WorkManager 负责，不额外引入调度逻辑。
         */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<NotificationSyncWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
