package com.shangkeschedule.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.shangkeschedule.MainActivity
import com.shangkeschedule.R
import com.shangkeschedule.data.db.widget.WidgetCourse
import com.shangkeschedule.notification.plan.ReminderEngine
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val PROGRESS_MAX_PERCENT = 100
private val ISLAND_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

internal data class DynamicIslandState(
    val title: String,
    val text: String,
    val subText: String,
    val chipText: String,
    /** -1 表示不显示进度，0..100 表示当前节课内进度百分比（低版本普通水平进度条用） */
    val progress: Int,
    /**
     * ProgressStyle 天级刻度进度：相对分段总长（= 今日节数 × [DynamicIslandService.SEGMENT_LENGTH]），
     * 取值 = 已完成节数 × 100 + 进行中课内百分比。
     */
    val dayProgress: Int = 0,
    /**
     * 今日课程分段（Android 16 以进度为中心的通知 NotificationCompat.ProgressStyle）。
     * 为 null 表示不渲染分段（今日无课 / 已结束）。
     */
    val segments: List<NotificationCompat.ProgressStyle.Segment>? = null
)

internal fun computeDynamicIslandState(
    context: Context,
    courses: List<WidgetCourse>,
    now: LocalDateTime,
    skippedDates: Set<String> = emptySet()
): DynamicIslandState {
    // 口径与 ReminderEngine.effectiveCourses 对齐：跳过日与「结束≤开始」的脏数据不进灵动岛。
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
        filtered.isEmpty() -> DynamicIslandState(
            title = context.getString(R.string.dynamic_island_no_class_title),
            text = context.getString(R.string.dynamic_island_no_class_text),
            subText = context.getString(R.string.dynamic_island_no_class_sub),
            chipText = context.getString(R.string.dynamic_island_chip_no_class),
            progress = -1,
            segments = null
        )
        activeParsed != null -> buildInClassState(context, filtered, activeParsed, currentTime)
        nextParsed != null -> buildNextClassState(context, filtered, nextParsed, currentTime)
        else -> DynamicIslandState(
            title = context.getString(R.string.dynamic_island_all_done_title),
            text = context.resources.getQuantityString(
                R.plurals.dynamic_island_all_done_text,
                filtered.size,
                filtered.size
            ),
            subText = context.getString(R.string.dynamic_island_all_done_sub),
            chipText = context.getString(R.string.dynamic_island_chip_done),
            progress = -1,
            segments = null
        )
    }
}

private fun buildInClassState(
    context: Context,
    filtered: List<WidgetCourse>,
    activeParsed: Triple<WidgetCourse, LocalTime, LocalTime>,
    currentTime: LocalTime
): DynamicIslandState {
    val (active, start, end) = activeParsed
    val totalMin = Duration.between(start, end).toMinutes().coerceAtLeast(1)
    val elapsedMin = Duration.between(start, currentTime).toMinutes().coerceAtLeast(0)
    val pct = ((elapsedMin * PROGRESS_MAX_PERCENT) / totalMin).toInt().coerceIn(0, PROGRESS_MAX_PERCENT)
    val remainingMin = (totalMin - elapsedMin).coerceAtLeast(0)
    val doneCount = countDoneCourses(filtered, currentTime)
    val location = active.position.ifBlank { context.getString(R.string.notification_unknown_position) }
    return DynamicIslandState(
        title = active.name,
        text = context.getString(R.string.dynamic_island_in_class_text, location),
        subText = context.getString(R.string.dynamic_island_in_class_sub, remainingMin),
        chipText = context.getString(R.string.dynamic_island_chip_in_class_pct, shortName(active.name), pct),
        progress = pct,
        dayProgress = doneCount * DynamicIslandService.SEGMENT_LENGTH + pct,
        segments = buildSegments(filtered, currentTime)
    )
}

private fun buildNextClassState(
    context: Context,
    filtered: List<WidgetCourse>,
    nextParsed: Pair<WidgetCourse, LocalTime>,
    currentTime: LocalTime
): DynamicIslandState {
    val (next, start) = nextParsed
    val minutesUntil = Duration.between(currentTime, start).toMinutes().coerceAtLeast(0)
    val location = next.position.ifBlank { context.getString(R.string.notification_unknown_position) }
    return DynamicIslandState(
        title = context.getString(R.string.dynamic_island_next_class_title),
        text = context.getString(R.string.dynamic_island_next_class_text, next.name, location),
        subText = context.getString(
            R.string.dynamic_island_next_class_sub,
            context.getString(R.string.dynamic_island_minutes_format, minutesUntil),
            start.format(ISLAND_TIME_FORMATTER)
        ),
        chipText = context.getString(R.string.dynamic_island_chip_next, shortName(next.name)),
        progress = 0,
        dayProgress = countDoneCourses(filtered, currentTime) * DynamicIslandService.SEGMENT_LENGTH,
        segments = buildSegments(filtered, currentTime)
    )
}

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
internal fun dynamicIslandStateSignature(state: DynamicIslandState, requestPromoted: Boolean): String = listOf(
    requestPromoted.toString(),
    state.title,
    state.text,
    state.subText,
    state.chipText,
    state.progress.toString(),
    state.dayProgress.toString(),
    (state.segments?.size ?: 0).toString()
).joinToString("\u0001")

internal fun ensureDynamicIslandChannel(context: Context) {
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

internal fun buildDynamicIslandNotification(
    context: Context,
    state: DynamicIslandState,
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
