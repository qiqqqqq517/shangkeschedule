package com.shangkeschedule.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import com.shangkeschedule.tool.AppLog
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.shangkeschedule.MainActivity
import com.shangkeschedule.R
import com.shangkeschedule.data.db.widget.WidgetCourse
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.WidgetRepository
import com.shangkeschedule.notification.identity.NotificationIds
import com.shangkeschedule.notification.plan.ReminderEngine
import com.shangkeschedule.service.notification.notify.NotificationChannels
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
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 状态栏「灵动岛」前台服务（Android 16 实时更新 / Promoted Ongoing）。
 *
 * 生命周期由 [DynamicIslandManager] 的「时间窗口启停」策略控制：
 *  - 由窗口开始闹钟启动、窗口结束闹钟停止，窗口之外不常驻；
 *  - 本服务每隔 [UPDATE_INTERVAL_MS] 读取今日课程数据，实时计算当前状态
 *    （正在上课 / 下一节课 / 今日无课 / 已结束）并以 ongoing 通知呈现；
 *  - 每次刷新额外做窗口兜底检查：若当前已滑出显示窗口（闹钟延迟 / 跨天等），
 *    立即自停并移除通知，避免「剩 -2 分钟」之类的错乱显示。
 *
 * Android 16（API 36）及以上通过 [NotificationCompat.Builder.setRequestPromotedOngoing]
 * 请求 Promoted Ongoing（Live Updates 状态栏胶囊），并用 [NotificationCompat.Builder.setShortCriticalText]
 * 设置胶囊短文本；进度采用官方「以进度为中心的通知」样式 [NotificationCompat.ProgressStyle]
 * （按官方文档 3.3 节与 Demo：setProgress + setProgressSegments 课程分段 + setProgressTrackerIcon +
 * setStyledByProgress，进度为天级刻度=已完成节数×100+课内百分比）。
 * 胶囊呈现条件（官方 Live Updates）：ongoing + ProgressStyle + 上述两项请求 + Manifest 声明
 * POST_PROMOTED_NOTIFICATIONS 权限；Android 16 基础版默认不渲染胶囊（按普通常驻通知展示），
 * QPR1 起（vivo OriginOS 6 已集成到原子岛）正式生效。低版本降级为兼容的
 * [NotificationCompat.Builder.setProgress] 水平进度条。
 * 开启「兼容穿戴设备同步通知」时不请求提升（与课程提醒 compatWearableSync 语义一致）。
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

        /**
         * 实时更新保活上限（v3.57.1）：内容长时间不变（如整节课的进度百分比取整后相同）时，
         * 也至少每 5 分钟重投一次，避免系统判定 Live Updates 长时间未更新而收回胶囊。
         * 内容真正变化时（倒计时/进度按分钟变化）照常立即刷新。
         */
        private const val KEEP_ALIVE_REFRESH_MS = 5 * 60_000L

        /** ProgressStyle 分段长度（每节课等长段） */
        internal const val SEGMENT_LENGTH = 100
        internal const val CHIP_MAX_NAME_LEN = 6

        /**
         * 服务是否正在运行（v3.57.1）。
         *
         * 仅用于同进程的 [DynamicIslandAlarmReceiver] 做「窗口开始闹钟重复投递」兜底判断，
         * 不是业务状态：进程被杀后随进程重置，[onDestroy] 时归位。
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

        private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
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
        ensureIslandChannel(this)
        // v3.57.1：重复 start（同步完成 / 窗口闹钟兜底 / 系统重启）不再投占位通知。
        // 旧实现每次 onStartCommand 都先 startForeground 一条「应用名」占位通知——它会覆盖真实
        // 课程内容、并丢掉 Live Updates 的提升请求（胶囊先消失再出现），是「灵动岛每隔几秒弹一次」
        // 的直接可见来源。已有真实通知时直接复用同一对象进前台：内容零抖动，且照样满足
        // startForegroundService 必须在 onStartCommand 内进入前台的要求。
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, placeholder, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, placeholder)
        }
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
        // 旧实现每次 onStartCommand 都重启循环，而新循环会立刻重算并（无脑）再投递一次通知，
        // 于是每多一次 start 就多一次「灵动岛弹出」。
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
        settings: com.shangkeschedule.data.model.AppSettingsModel
    ) {
        val activeDateStr = activeDate.format(ISO_DATE)
        val state = computeState(courses.filter { it.date == activeDateStr }, now, settings.skippedDates)
        val requestPromoted = !settings.compatWearableSync
        val signature = stateSignature(state, requestPromoted)
        if (signature != lastStateSignature || nowMillis - lastNotifyWallMillis >= KEEP_ALIVE_REFRESH_MS) {
            val notification = buildIslandNotification(this, state, requestPromoted)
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
     * 读取今日课程；读库失败返回 null，与「今日确实无课」的 emptyList 区分
     * （ticker 对前者保留服务重试，对后者按窗口外自停）。
     */
    private suspend fun loadTodayCourses(): List<WidgetCourse>? {
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        return runSuspendCatching {
            widgetRepository.getWidgetCoursesByDateRange(today.format(ISO_DATE), tomorrow.format(ISO_DATE)).first()
        }.getOrNull()
    }

    // ---------------------------------------------------------------------
    // 状态计算
    // ---------------------------------------------------------------------

    internal data class IslandState(
        val title: String,
        val text: String,
        val subText: String,
        val chipText: String,
        /** -1 表示不显示进度，0..100 表示当前节课内进度百分比（低版本普通水平进度条用） */
        val progress: Int,
        /**
         * ProgressStyle 天级刻度进度：相对分段总长（= 今日节数 × [SEGMENT_LENGTH]），
         * 取值 = 已完成节数 × 100 + 进行中课内百分比。
         * 官方语义中 setProgress 相对全部分段长度之和，直接用课内百分比
         * 会让进度点在多节课的日子只走到整条 1/N 处。
         */
        val dayProgress: Int = 0,
        /**
         * 今日课程分段（Android 16 以进度为中心的通知 NotificationCompat.ProgressStyle）。
         * 每个已排课程一个 segment：已完成=绿色、进行中=课程色、未开始=灰色。
         * 为 null 表示不渲染分段（今日无课 / 已结束）。
         */
        val segments: List<NotificationCompat.ProgressStyle.Segment>? = null
    )

    private fun computeState(
        courses: List<WidgetCourse>,
        now: LocalDateTime,
        skippedDates: Set<String> = emptySet()
    ): IslandState {
        // 口径与 ReminderEngine.effectiveCourses 对齐（v4.64.17）：跳过日与「结束≤开始」
        // 的脏数据都不该出现在灵动岛分段/倒计时里。
        // 此前这里只滤 isSkipped + 时间非空，既漏了节假日（skippedDates），
        // 又把零时长课算成「已完成」分段推高 dayProgress。
        val filtered = ReminderEngine.effectiveCourses(courses, skippedDates)
            .sortedWith(compareBy({ it.startTime }, { it.endTime }))

        val currentTime = now.toLocalTime()
        val activeParsed = filtered.mapNotNull { course ->
            val s = DynamicIslandManager.parseTime(course.startTime) ?: return@mapNotNull null
            val e = DynamicIslandManager.parseTime(course.endTime) ?: return@mapNotNull null
            Triple(course, s, e)
        }.firstOrNull { (_, s, e) -> !currentTime.isBefore(s) && currentTime.isBefore(e) }
        val nextParsed = if (activeParsed == null) {
            filtered.mapNotNull { course ->
                val s = DynamicIslandManager.parseTime(course.startTime) ?: return@mapNotNull null
                course to s
            }.firstOrNull { (_, s) -> currentTime.isBefore(s) }
        } else {
            null
        }

        return when {
            filtered.isEmpty() -> IslandState(
                title = getString(R.string.dynamic_island_no_class_title),
                text = getString(R.string.dynamic_island_no_class_text),
                subText = getString(R.string.dynamic_island_no_class_sub),
                chipText = getString(R.string.dynamic_island_chip_no_class),
                progress = -1,
                segments = null
            )
            activeParsed != null -> {
                val (active, s, e) = activeParsed
                val totalMin = Duration.between(s, e).toMinutes().coerceAtLeast(1)
                val elapsedMin = Duration.between(s, currentTime).toMinutes().coerceAtLeast(0)
                val pct = ((elapsedMin * PROGRESS_MAX_PERCENT) / totalMin)
                    .toInt()
                    .coerceIn(0, PROGRESS_MAX_PERCENT)
                val remainingMin = (totalMin - elapsedMin).coerceAtLeast(0)
                val doneCount = countDoneCourses(filtered, currentTime)
                IslandState(
                    title = active.name,
                    text = getString(
                        R.string.dynamic_island_in_class_text,
                        active.position.ifBlank { getString(R.string.notification_unknown_position) }
                    ),
                    subText = getString(R.string.dynamic_island_in_class_sub, remainingMin),
                    chipText = getString(
                        R.string.dynamic_island_chip_in_class_pct,
                        shortName(active.name),
                        pct
                    ),
                    progress = pct,
                    dayProgress = doneCount * SEGMENT_LENGTH + pct,
                    segments = buildSegments(filtered, currentTime)
                )
            }
            nextParsed != null -> {
                val (next, s) = nextParsed
                val minutesUntil = Duration.between(currentTime, s).toMinutes().coerceAtLeast(0)
                IslandState(
                    title = getString(R.string.dynamic_island_next_class_title),
                    text = getString(
                        R.string.dynamic_island_next_class_text,
                        next.name,
                        next.position.ifBlank { getString(R.string.notification_unknown_position) }
                    ),
                    subText = getString(
                        R.string.dynamic_island_next_class_sub,
                        getString(R.string.dynamic_island_minutes_format, minutesUntil),
                        s.format(TIME_FORMATTER)
                    ),
                    chipText = getString(R.string.dynamic_island_chip_next, shortName(next.name)),
                    progress = 0,
                    dayProgress = countDoneCourses(filtered, currentTime) * SEGMENT_LENGTH,
                    segments = buildSegments(filtered, currentTime)
                )
            }
            else -> IslandState(
                title = getString(R.string.dynamic_island_all_done_title),
                text = resources.getQuantityString(
                    R.plurals.dynamic_island_all_done_text,
                    filtered.size,
                    filtered.size
                ),
                subText = getString(R.string.dynamic_island_all_done_sub),
                chipText = getString(R.string.dynamic_island_chip_done),
                progress = -1,
                segments = null
            )
        }
    }

    // ---------------------------------------------------------------------
    // 通知构建（委托给文件级工具函数以保持 Service 成员精简）
    // ---------------------------------------------------------------------
}

private const val PROGRESS_MAX_PERCENT = 100

/** 状态栏芯片文本尽量短：课程名截断 */
private fun shortName(name: String): String =
    if (name.length > DynamicIslandService.CHIP_MAX_NAME_LEN) {
        name.take(DynamicIslandService.CHIP_MAX_NAME_LEN)
    } else {
        name
    }

private fun courseColor(colorInt: Int): Int =
    DynamicIslandService.SEGMENT_COURSE_PALETTE[
        Math.floorMod(colorInt, DynamicIslandService.SEGMENT_COURSE_PALETTE.size)
    ]

/** 今日已上完（结束时间 ≤ 当前）的课程数，用于 ProgressStyle 天级刻度定位。 */
private fun countDoneCourses(courses: List<WidgetCourse>, now: LocalTime): Int =
    courses.count { course ->
        val e = DynamicIslandManager.parseTime(course.endTime)
        e != null && !now.isBefore(e)
    }

/** 构建 Android 16 以进度为中心通知的分段：已完成（绿）→ 进行中（课程色）→ 未开始（灰）。 */
private fun buildSegments(
    courses: List<WidgetCourse>,
    now: LocalTime
): List<NotificationCompat.ProgressStyle.Segment> = courses.map { course ->
    val s = DynamicIslandManager.parseTime(course.startTime)
    val e = DynamicIslandManager.parseTime(course.endTime)
    val color = when {
        s == null || e == null -> Color.GRAY
        !now.isBefore(e) -> DynamicIslandService.SEGMENT_DONE_COLOR
        !now.isBefore(s) -> courseColor(course.colorInt)
        else -> Color.GRAY
    }
    NotificationCompat.ProgressStyle.Segment(DynamicIslandService.SEGMENT_LENGTH).setColor(color)
}

/** 通知内容签名：只取影响呈现的标量字段。 */
private fun stateSignature(state: DynamicIslandService.IslandState, requestPromoted: Boolean): String = listOf(
    requestPromoted.toString(),
    state.title,
    state.text,
    state.subText,
    state.chipText,
    state.progress.toString(),
    state.dayProgress.toString(),
    (state.segments?.size ?: 0).toString()
).joinToString("\u0001")

private fun ensureIslandChannel(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val channel = NotificationChannel(
        DynamicIslandService.NOTIFICATION_CHANNEL_ID,
        context.getString(R.string.dynamic_island_channel_name),
        NotificationManager.IMPORTANCE_DEFAULT
    ).apply {
        description = context.getString(R.string.dynamic_island_channel_desc)
        setShowBadge(false)
        setSound(null, null)
        setVibrationPattern(null)
        enableVibration(false)
        setBypassDnd(false)
    }
    nm.createNotificationChannel(channel)
}

private fun buildIslandNotification(
    context: Context,
    state: DynamicIslandService.IslandState,
    requestPromoted: Boolean
): Notification {
    val contentIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val builder = NotificationCompat.Builder(context, DynamicIslandService.NOTIFICATION_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(state.title)
        .setContentText(state.text)
        .setSubText(state.subText)
        .setContentIntent(contentIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setShowWhen(false)
        .setColor(context.getColor(R.color.ic_launcher_background))

    if (requestPromoted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
        builder.setRequestPromotedOngoing(true)
        builder.setShortCriticalText(state.chipText)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && state.segments != null) {
        val style = NotificationCompat.ProgressStyle()
            .setProgress(state.dayProgress.coerceAtLeast(0))
            .setProgressSegments(state.segments)
            .setStyledByProgress(false)
            .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_notification))
        builder.setStyle(style)
    } else if (state.progress >= 0) {
        builder.setProgress(PROGRESS_MAX_PERCENT, state.progress, false)
    }
    return builder.build()
}
