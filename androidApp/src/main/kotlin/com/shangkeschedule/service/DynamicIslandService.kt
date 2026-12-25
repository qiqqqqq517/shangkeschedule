package com.shangkeschedule.service

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.shangkeschedule.R
import com.shangkeschedule.data.db.widget.WidgetCourse
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.WidgetRepository
import com.shangkeschedule.notification.identity.NotificationIds
import com.shangkeschedule.service.notification.notify.NotificationChannels
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.appCoroutineExceptionHandler
import com.shangkeschedule.tool.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 状态栏「灵动岛」前台服务（Android 16 实时更新 / Promoted Ongoing）。
 *
 * 生命周期由 [DynamicIslandManager] 的「时间窗口启停」策略控制：
 *  - 由窗口开始闹钟启动、窗口结束闹钟停止，窗口之外不常驻；
 *  - 本服务每隔 [UPDATE_INTERVAL_MS] 读取今日课程数据，实时计算当前状态并以 ongoing 通知呈现；
 *  - 每次刷新额外做窗口兜底检查：若当前已滑出显示窗口，立即自停并移除通知。
 *
 * 状态计算与通知构建已拆分至 `DynamicIslandNotificationBuilder.kt`。
 */
class DynamicIslandService : Service(), KoinComponent {

    private val widgetRepository: WidgetRepository by inject()
    private val appSettingsRepository: AppSettingsRepository by inject()

    private val serviceScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + appCoroutineExceptionHandler("DynamicIslandService")
    )
    private var tickerJob: Job? = null

    /** 最近一次真实投递的通知：重复 onStartCommand 时复用它进入前台，避免占位内容来回覆盖（v3.57.1）。
     *  ticker 在 IO 线程写入、onStartCommand 在主线程读取，故用 @Volatile 保证可见性。 */
    @Volatile
    private var lastNotification: Notification? = null

    /** 最近一次投递的通知内容签名；内容未变化时不再重复 notify（v3.57.1）。 */
    private var lastStateSignature: String? = null

    /** 最近一次投递通知的时刻（毫秒），用于内容长期不变时的保活重投。 */
    private var lastNotifyWallMillis = 0L

    companion object {
        private const val TAG = "DynamicIslandService"

        /** 灵动岛通知专用频道（v2：IMPORTANCE_DEFAULT，状态栏常驻可见；旧 v1 为 LOW 无法升级故换新 ID） */
        const val NOTIFICATION_CHANNEL_ID = NotificationChannels.DYNAMIC_ISLAND

        /** 灵动岛通知 ID（定义端在 NotificationIds，避免字面量副本漂移） */
        const val NOTIFICATION_ID = NotificationIds.DYNAMIC_ISLAND_ID

        /** 刷新间隔：课程粒度到分钟，20s 即可让进度条/倒计时顺滑变化 */
        private const val UPDATE_INTERVAL_MS = 20_000L

        /** 实时更新保活上限（v3.57.1）：内容长期不变时每 5 分钟重投一次，避免系统收回胶囊。 */
        private const val KEEP_ALIVE_REFRESH_MS = 5 * 60_000L

        /** ProgressStyle 分段长度（每节课等长段） */
        internal const val SEGMENT_LENGTH = 100
        internal const val CHIP_MAX_NAME_LEN = 6

        /**
         * 服务是否正在运行（v3.57.1）。
         * 仅用于同进程的 [DynamicIslandAlarmReceiver] 做「窗口开始闹钟重复投递」兜底判断。
         */
        @Volatile
        var isRunning: Boolean = false

        /** 已完成课程分段的颜色（绿色，完成感） */
        internal val SEGMENT_DONE_COLOR = Color.rgb(76, 175, 80)

        /** 灵动岛进行中课程分段调色盘（使用 floorMod 索引，避免负 colorInt 全部落入默认色）。 */
        internal val SEGMENT_COURSE_PALETTE = intArrayOf(
            Color.rgb(156, 39, 176), // 紫
            Color.rgb(244, 67, 54),  // 红
            Color.rgb(255, 152, 0),  // 橙
            Color.rgb(0, 150, 136),  // 青
            Color.rgb(33, 150, 243), // 蓝
            Color.rgb(255, 193, 7)   // 黄
        )

        private val ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE

        /** 启动前台服务（minSdk=26，直接走 startForegroundService） */
        fun start(context: Context) {
            val intent = Intent(context, DynamicIslandService::class.java)
            context.startForegroundService(intent)
        }

        /** 停止前台服务并移除通知 */
        fun stop(context: Context) {
            context.stopService(Intent(context, DynamicIslandService::class.java))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureDynamicIslandChannel(this)
        // v3.57.1：重复 start 不再投占位通知；已有真实通知时直接复用进前台避免内容抖动。
        val existing = lastNotification
        if (existing != null) {
            startForegroundCompat(existing)
        } else {
            startForegroundWithPlaceholder()
        }
        startTicker()
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundWithPlaceholder() {
        val placeholder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        lastNotification = placeholder
        startForegroundCompat(placeholder)
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startTicker() {
        // v3.57.1：循环已在运行就直接复用，不再 cancel + 重启。
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (isActive) {
                val keepRunning = runSuspendCatching { runTickerStep() }
                    .onFailure { AppLog.e(TAG, "更新灵动岛通知失败", it) }
                    .getOrDefault(true)
                if (!keepRunning) break
                delay(UPDATE_INTERVAL_MS)
            }
        }
    }

    /** 执行单轮灵动岛状态刷新；返回 false 表示应结束轮询并停止服务。 */
    private suspend fun runTickerStep(): Boolean {
        val settings = appSettingsRepository.getAppSettingsOnce()
        if (!settings.dynamicIslandEnabled) {
            AppLog.d(TAG, "灵动岛开关已关闭，服务自停")
            stopSelfAndCancel()
            return false
        }
        val now = LocalDateTime.now()
        val courses = loadTodayCourses()
        val nowMillis = System.currentTimeMillis()
        val activeWindow = courses?.let { loaded ->
            val today = now.toLocalDate()
            listOf(today, today.plusDays(1))
                .mapNotNull { date ->
                    DynamicIslandManager.computeWindow(
                        courses = loaded,
                        skippedDates = settings.skippedDates,
                        leadMinutes = settings.remindBeforeMinutes,
                        date = date
                    )
                }
                .firstOrNull { nowMillis in it.startMillis until it.endMillis }
        }
        return when {
            courses == null -> {
                AppLog.w(TAG, "读取今日课程失败，保留灵动岛服务并等待下一轮重试")
                true
            }
            activeWindow == null -> {
                AppLog.d(TAG, "当前不在灵动岛显示窗口内，服务自停")
                stopSelfAndCancel()
                false
            }
            else -> {
                publishActiveWindowState(courses, activeWindow.date, now, nowMillis, settings)
                true
            }
        }
    }

    private fun publishActiveWindowState(
        courses: List<WidgetCourse>,
        activeDate: LocalDate,
        now: LocalDateTime,
        nowMillis: Long,
        settings: AppSettingsModel
    ) {
        val activeDateStr = activeDate.format(ISO_DATE)
        val state = computeDynamicIslandState(
            context = this,
            courses = courses.filter { it.date == activeDateStr },
            now = now,
            skippedDates = settings.skippedDates
        )
        val requestPromoted = !settings.compatWearableSync
        val signature = dynamicIslandStateSignature(state, requestPromoted)
        if (signature != lastStateSignature || nowMillis - lastNotifyWallMillis >= KEEP_ALIVE_REFRESH_MS) {
            val notification = buildDynamicIslandNotification(this, state, requestPromoted)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID, notification)
            lastStateSignature = signature
            lastNotifyWallMillis = nowMillis
            lastNotification = notification
        }
    }

    private fun stopSelfAndCancel() {
        stopSelf()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
    }

    /**
     * 读取今日课程；读库失败返回 null，与「今日确实无课」的 emptyList 区分。
     */
    private suspend fun loadTodayCourses(): List<WidgetCourse>? {
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        return runSuspendCatching {
            widgetRepository.getWidgetCoursesByDateRange(today.format(ISO_DATE), tomorrow.format(ISO_DATE)).first()
        }.getOrNull()
    }
}
