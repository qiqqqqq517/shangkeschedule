package com.shangkeschedule.ui.schedule.components

import com.shangkeschedule.data.db.main.TimeSlot
import kotlinx.datetime.LocalTime
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val MINUTES_PER_HOUR = 60
internal const val MIN_COURSE_HEIGHT_DP = 30f
internal const val SECTION_SNAP_STEP_24H = 0.25f

/** 节次文本：整数节显示整数（"1"），24 小时制的 0.25 步长保留小数（"6.25"） */
internal fun Float.toA11ySectionText(): String =
    if (this % 1f == 0f) this.toInt().toString() else this.toString()

/** 按 24 小时制 0.25 步长或节次模式整格吸附。 */
internal fun snapToGridStep(value: Float, is24HourMode: Boolean): Float =
    if (is24HourMode) (value / SECTION_SNAP_STEP_24H).roundToInt() * SECTION_SNAP_STEP_24H
    else value.roundToInt().toFloat()

/** 计算 24 小时制拖拽过程中左侧时间列高亮显示的小时与两位分钟字符串。 */
internal fun computeActiveDragTime(
    state: ScheduleGridState,
    expandedSnapshot: ISingleSchedulable,
    sectionHeightPx: Float,
    maxGridSections: Int
): Pair<Int?, String?> {
    val currentTargetSection = computeActiveDragTargetSection(
        state = state,
        expandedSnapshot = expandedSnapshot,
        sectionHeightPx = sectionHeightPx,
        maxGridSections = maxGridSections
    ) ?: return null to null

    val hour = floor(currentTargetSection).toInt().coerceIn(0, maxGridSections - 1)
    val minuteFraction = currentTargetSection - floor(currentTargetSection)
    val minute = (minuteFraction * MINUTES_PER_HOUR).roundToInt() % MINUTES_PER_HOUR
    return hour to minute.toString().padStart(2, '0')
}

private fun computeActiveDragTargetSection(
    state: ScheduleGridState,
    expandedSnapshot: ISingleSchedulable,
    sectionHeightPx: Float,
    maxGridSections: Int
): Float? {
    val moveIntentSnapshot = state.activeMoveIntent
    val minGap = SECTION_SNAP_STEP_24H
    return when {
        state.isTopHandleDragging -> {
            val proposedStart = snapToGridStep(
                expandedSnapshot.startSection + state.topHandleDragOffsetY / sectionHeightPx,
                is24HourMode = true
            )
            // 上界必须先夹到 ≥ 下界：endSection 可为 0（24H 模式下结束时间为 00:00），
            // 此时 endSection - minGap = -0.25 < 0 = 下界 → coerceIn 抛 IllegalArgumentException。
            proposedStart.coerceIn(0f, (expandedSnapshot.endSection - minGap).coerceAtLeast(0f))
        }
        state.isBottomHandleDragging -> {
            val proposedEnd = snapToGridStep(
                expandedSnapshot.endSection + state.bottomHandleDragOffsetY / sectionHeightPx,
                is24HourMode = true
            )
            proposedEnd.coerceIn(
                (expandedSnapshot.startSection + minGap).coerceAtMost(maxGridSections.toFloat()),
                maxGridSections.toFloat()
            )
        }
        moveIntentSnapshot != null -> {
            val targetStart = snapToGridStep(
                moveIntentSnapshot.initialStartSection + (state.bodyDragOffsetY / sectionHeightPx),
                is24HourMode = true
            )
            targetStart.coerceIn(0f, (maxGridSections - moveIntentSnapshot.duration).coerceAtLeast(0f))
        }
        else -> null
    }
}

private fun parseMinutesOfDay(text: String): Int? =
    runCatching { LocalTime.parse(text) }.getOrNull()?.let { it.hour * MINUTES_PER_HOUR + it.minute }

/** 计算当前时刻在课程表网格纵向上的连续进度（节次单位或小时单位）。 */
internal fun computeCurrentSectionProgress(
    now: LocalTime?,
    timeSlots: List<TimeSlot>,
    is24HourMode: Boolean,
    maxGridSections: Int
): Float? {
    val validNow = now?.takeIf { maxGridSections > 0 } ?: return null
    val nowMinutes = validNow.hour * MINUTES_PER_HOUR + validNow.minute
    return if (is24HourMode) {
        (nowMinutes / MINUTES_PER_HOUR.toFloat()).coerceIn(0f, maxGridSections.toFloat())
    } else {
        computeSlotSectionProgress(nowMinutes, timeSlots)
    }
}

private fun computeSlotSectionProgress(nowMinutes: Int, timeSlots: List<TimeSlot>): Float? {
    val intervals = timeSlots
        .sortedBy { it.number }
        .mapNotNull { slot ->
            val start = parseMinutesOfDay(slot.startTime)
            val end = parseMinutesOfDay(slot.endTime)
            if (start != null && end != null && end > start) Triple(slot.number, start, end) else null
        }
    val inside = intervals.firstOrNull { (_, start, end) -> nowMinutes in start..end }
    return if (inside != null) {
        val (number, start, end) = inside
        (number - 1) + (nowMinutes - start).toFloat() / (end - start).toFloat()
    } else {
        intervals.zipWithNext().firstOrNull { (_, next) ->
            nowMinutes < next.second
        }?.takeIf { (prev, _) ->
            nowMinutes >= prev.third
        }?.first?.first?.toFloat()
    }
}

internal fun computeCourseItemHeightPx(
    item: ISingleSchedulable,
    isExpanded: Boolean,
    state: ScheduleGridState,
    sectionHeightPx: Float,
    minGapPx: Float
): Int {
    val originalHeightPx = ((item.endSection - item.startSection) * sectionHeightPx).toInt()
    val adjusted = when {
        !isExpanded -> originalHeightPx
        state.isTopHandleDragging || state.topHandleDragOffsetY != 0f ->
            (originalHeightPx - state.topHandleDragOffsetY.roundToInt()).coerceAtLeast(minGapPx.toInt())
        state.isBottomHandleDragging || state.bottomHandleDragOffsetY != 0f ->
            (originalHeightPx + state.bottomHandleDragOffsetY.roundToInt()).coerceAtLeast(minGapPx.toInt())
        else -> originalHeightPx
    }
    return adjusted
}

internal fun computeCourseItemPosition(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    cellWidth: Int,
    sectionHeightPx: Float,
    minGapPx: Float
): Pair<Int, Int> {
    val isExpanded = state.expandedItem != null && state.expandedItem?.parentBlock === item.parentBlock
    val moveIntent = state.activeMoveIntent?.takeIf { it.parentBlock === item.parentBlock }
    val subColumnOffset = if (isExpanded) 0 else item.subColumnIndex * (cellWidth / item.subColumnCount)
    val originalX = item.columnIndex * cellWidth + subColumnOffset
    val originalY = (item.startSection * sectionHeightPx).toInt()

    return when {
        moveIntent != null -> {
            val intentOriginalX = item.columnIndex * cellWidth
            val intentOriginalY = (moveIntent.initialStartSection * sectionHeightPx).toInt()
            (intentOriginalX + state.bodyDragOffsetX).toInt() to (intentOriginalY + state.bodyDragOffsetY).toInt()
        }
        isExpanded && (state.isTopHandleDragging || state.topHandleDragOffsetY != 0f) -> {
            val originalHeightPx = ((item.endSection - item.startSection) * sectionHeightPx).toInt()
            val yPosition = if (originalHeightPx - state.topHandleDragOffsetY >= minGapPx) {
                (originalY + state.topHandleDragOffsetY).toInt()
            } else {
                (originalY + (originalHeightPx - minGapPx)).toInt()
            }
            originalX to yPosition
        }
        else -> originalX to originalY
    }
}
