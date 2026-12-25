package com.shangkeschedule.ui.schedule

import androidx.compose.runtime.Immutable
import com.shangkeschedule.data.db.main.CourseTableConfig
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed.Companion.toComposedStyle
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/**
 * 课表展示块：封装单次或冲突课程。
 * startSection/endSection：逻辑节次偏移量（0.0 代表网格最顶端）。
 */
@Immutable
data class MergedCourseBlock(
    val day: Int,
    val startSection: Float,
    val endSection: Float,
    val courses: List<CourseWithWeeks>,
    val needsProportionalRendering: Boolean = false,
    val isVisualDemoted: Boolean = false,
    val nonActiveRanges: List<Pair<Float, Float>> = emptyList(),
    /** 双人叠加视图中来自配对情侣课表的课程块：仅展示，禁止拖拽/跨周移动。 */
    val isForeignTable: Boolean = false,
    /** 叠加且双方作息不同时课程卡顶部显示的起止时间（如 "8:00-9:50"）。 */
    val displayTimeRange: String? = null
)

@Immutable
data class WeeklyScheduleUiState(
    val style: ScheduleGridStyleComposed = ScheduleGridStyle().toComposedStyle(),
    val showWeekends: Boolean = false,
    val totalWeeks: Int = 20,
    val timeSlots: List<TimeSlot> = emptyList(),
    val courseCache: Map<String, List<MergedCourseBlock>> = emptyMap(),
    val currentMergedCourses: List<MergedCourseBlock> = emptyList(),
    val isSemesterSet: Boolean = false,
    val semesterStartDate: LocalDate? = null,
    val firstDayOfWeek: Int = DayOfWeek.MONDAY.isoDayNumber,
    val weekIndexInPager: Int? = null,
    val currentWeekNumber: Int? = null,
    val pagerMondayDate: LocalDate = getTodayLocalDate().startOfWeek(DayOfWeek.MONDAY),
    val currentSectionIndex: Int = -1,
    val daysUntilStart: Long = 0,
    val floatingCourse: CourseWithWeeks? = null,
    val floatingSourceWeek: Int? = null,
    /** 双人叠加视图是否生效（开关开 + 当前为本人课表 + 存在配对情侣课表）。 */
    val coupleOverlayActive: Boolean = false,
    /** 双方作息时间是否不一样（叠加视图下决定课程卡是否显示起止时间）。 */
    val coupleTimesDiffer: Boolean = false,
    /** 每张课表各自的生效作息。 */
    val timeSlotsByTable: Map<String, List<TimeSlot>> = emptyMap()
)

/** 规范化课程坐标的中间对象。 */
internal data class NormalizedCourse(
    val raw: CourseWithWeeks,
    val start: Float,
    val end: Float
)

/** 预解析后的节次时间，避免同一批 timeSlots 被反复 LocalTime.parse。 */
internal data class ParsedTimeSlot(
    val slot: TimeSlot,
    val startTime: LocalTime,
    val endTime: LocalTime
)

/** 五路基础流聚合的源快照，仅携带当前课表 ID 以拦截无关设置写入。 */
internal data class ScheduleSourceSnapshot(
    val currentTableId: String,
    val config: CourseTableConfig?,
    val style: ScheduleGridStyle,
    val mondayDate: LocalDate,
    val timeSlots: List<TimeSlot>,
    val today: LocalDate
)

/** 课程装配源键：只含课程链真正消费的字段，拦截无关 DataStore 写入。 */
internal data class CourseSourceKey(
    val tableId: String,
    val coupleEnabled: Boolean,
    val showNonCurrentWeek: Boolean,
    val selfColor: Int,
    val coupleColor: Int,
    val config: CourseTableConfig?,
    val scheduleMode: ScheduleModeProto,
    val mondayDate: LocalDate,
    val timeSlots: List<TimeSlot>
)

/** 情侣叠加显示偏好：只保留影响课程装配链的字段。 */
internal data class CoupleDisplayPrefs(
    val coupleEnabled: Boolean = false,
    val showTimeRanges: Boolean = false
)

/** 情侣课表叠加上下文。 */
internal data class CoupleOverlayContext(
    val active: Boolean = false,
    val coupleTableId: String? = null,
    val coupleTimeSlots: List<TimeSlot> = emptyList(),
    val timesDiffer: Boolean = false,
    val showTimeRanges: Boolean = false
)

internal fun getTodayLocalDate(): LocalDate =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

internal fun getCurrentLocalTime(): LocalTime =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time

internal fun LocalDate.startOfWeek(firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY): LocalDate {
    val dayOfWeek = this.dayOfWeek.isoDayNumber
    val targetIso = firstDayOfWeek.isoDayNumber
    val diff = (dayOfWeek - targetIso + 7) % 7
    return this.minus(diff, DateTimeUnit.DAY)
}

internal fun LocalTime.formatToHHmm(): String {
    val hourStr = hour.toString().padStart(2, '0')
    val minuteStr = minute.toString().padStart(2, '0')
    return "$hourStr:$minuteStr"
}

internal fun List<TimeSlot>.sortedParsedTimeSlots(): List<ParsedTimeSlot> =
    map { slot ->
        ParsedTimeSlot(
            slot = slot,
            startTime = LocalTime.parse(slot.startTime),
            endTime = LocalTime.parse(slot.endTime)
        )
    }.sortedBy { it.slot.number }
