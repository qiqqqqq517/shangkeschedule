package com.shangkeschedule.ui.settings.style

import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.ui.schedule.MergedCourseBlock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.getString
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.style_demo_conflict_a
import shangkeschedule.shared.generated.resources.style_demo_conflict_b
import shangkeschedule.shared.generated.resources.style_demo_early_morning
import shangkeschedule.shared.generated.resources.style_demo_late_night_seminar
import shangkeschedule.shared.generated.resources.style_demo_position
import shangkeschedule.shared.generated.resources.style_demo_precise_rendering
import shangkeschedule.shared.generated.resources.style_demo_regular_course
import shangkeschedule.shared.generated.resources.style_demo_teacher

private val DEMO_TIME_SLOTS = listOf(
    "08:20" to "09:05",
    "09:15" to "10:00",
    "10:20" to "11:05",
    "11:15" to "12:00",
    "14:00" to "14:45",
    "14:55" to "15:40",
    "16:00" to "16:45",
    "16:55" to "17:40"
)

private const val DEMO_DAY_WEDNESDAY = 3
private const val DEMO_COLOR_INDEX_CONFLICT_B = 3

internal fun createStyleDemoTimeSlots(dummyTableId: String): List<TimeSlot> =
    DEMO_TIME_SLOTS.mapIndexed { idx, (start, end) ->
        TimeSlot(idx + 1, start, end, dummyTableId)
    }

internal suspend fun createStyleDemoCourses(
    dummyTableId: String,
    is24HourMode: Boolean
): List<MergedCourseBlock> = if (is24HourMode) {
    listOf(
        // 24小时绝对时间模式：全部是自定义时间（自由时间），需要携带具体的时间字符串
        createStyleDemoBlock(
            tableId = dummyTableId,
            day = 1,
            start = 0.0f,
            end = 1.75f,
            name = getString(Res.string.style_demo_late_night_seminar),
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "00:00",
            customEndTime = "00:45",
            colorInt = 0
        ),
        createStyleDemoBlock(
            tableId = dummyTableId,
            day = 2,
            start = 0.5f,
            end = 2.0f,
            name = getString(Res.string.style_demo_early_morning),
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "01:00",
            customEndTime = "02:00",
            colorInt = 1
        )
    )
} else {
    listOf(
        // 传统节次模式 1：标准节次课程（对应第1节到第2节），isCustomTime 为 false，不传时间字符串
        createStyleDemoBlock(
            tableId = dummyTableId,
            day = 1,
            start = 0f,
            end = 2f,
            name = getString(Res.string.style_demo_regular_course),
            startSection = 1,
            endSection = 2,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 0
        ),
        // 传统节次模式 2：精准自由时间演示（完整呈现在前 2 节可视区内）
        createStyleDemoBlock(
            tableId = dummyTableId,
            day = 2,
            start = 0.25f,
            end = 1.85f,
            name = getString(Res.string.style_demo_precise_rendering),
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "08:40",
            customEndTime = "10:10",
            colorInt = 1
        ),
        // 传统节次模式 3：冲突课程 A（第 1–2 节，完整呈现在前 2 节可视区内）
        createStyleDemoBlock(
            tableId = dummyTableId,
            day = DEMO_DAY_WEDNESDAY,
            start = 0f,
            end = 2f,
            name = getString(Res.string.style_demo_conflict_a),
            startSection = 1,
            endSection = 2,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            subColumn = 0f,
            totalColumns = 2f,
            colorInt = 2
        ),
        // 传统节次模式 4：冲突课程 B（非当前周降级显示，完整呈现在前 2 节可视区内）
        createStyleDemoBlock(
            tableId = dummyTableId,
            day = DEMO_DAY_WEDNESDAY,
            start = 0.5f,
            end = 2f,
            name = getString(Res.string.style_demo_conflict_b),
            startSection = 1,
            endSection = 2,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            subColumn = 1f,
            totalColumns = 2f,
            isNonCurrentWeek = true,
            colorInt = DEMO_COLOR_INDEX_CONFLICT_B
        )
    )
}

@OptIn(ExperimentalUuidApi::class)
private suspend fun createStyleDemoBlock(
    tableId: String,
    day: Int,
    start: Float,
    end: Float,
    name: String,
    startSection: Int?,
    endSection: Int?,
    isCustomTime: Boolean,
    customStartTime: String?,
    customEndTime: String?,
    subColumn: Float = 0f,
    totalColumns: Float = 1f,
    isNonCurrentWeek: Boolean = false,
    colorInt: Int
): MergedCourseBlock {
    val course = Course(
        id = Uuid.random().toString(),
        courseTableId = tableId,
        name = name,
        teacher = getString(Res.string.style_demo_teacher),
        position = getString(Res.string.style_demo_position),
        day = day,
        startSection = startSection,
        endSection = endSection,
        isCustomTime = isCustomTime,
        customStartTime = customStartTime,
        customEndTime = customEndTime,
        colorInt = colorInt,
        remark = ""
    )

    return MergedCourseBlock(
        day = day,
        startSection = start,
        endSection = end,
        courses = listOf(CourseWithWeeks(course, emptyList())),
        needsProportionalRendering = isCustomTime,
        isVisualDemoted = isNonCurrentWeek,
        nonActiveRanges = listOf(subColumn to totalColumns)
    )
}
