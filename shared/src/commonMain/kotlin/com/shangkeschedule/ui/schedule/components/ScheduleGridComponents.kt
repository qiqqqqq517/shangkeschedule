package com.shangkeschedule.ui.schedule.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.ui.schedule.MergedCourseBlock
import com.shangkeschedule.ui.theme.AppTypeGrid
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appScheduleHighlight
import com.shangkeschedule.ui.theme.appType

private const val TODAY_DATE_TEXT_ALPHA = 0.85f
private const val DAYS_PER_WEEK = 7
private const val WEEKDAYS_COUNT = 5

/**
 * 课表项统一调度接口
 */
interface ISingleSchedulable {
    val columnIndex: Int
    val subColumnIndex: Int
    val subColumnCount: Int
    val startSection: Float
    val endSection: Float
    val courseWrapper: CourseWithWeeks
    val parentBlock: MergedCourseBlock
}

/**
 * 核心设计：移动意图（Move Intent）
 */
data class CourseMoveIntent(
    val parentBlock: MergedCourseBlock,
    val initialStartSection: Float,
    val duration: Float
)

/**
 * 1. 数据收拢：外部向课表传递的纯展示数据与基础配置
 */
@Immutable
data class ScheduleGridViewState(
    val dates: List<String>,
    val currentYear: String,
    val currentWeek: String? = null,
    val timeSlots: List<TimeSlot>,
    val mergedCourses: List<MergedCourseBlock>,
    val showWeekends: Boolean,
    val todayIndex: Int,
    val firstDayOfWeek: Int,
    val currentSectionIndex: Int = -1
)

/**
 * 2. 动作收拢：外部业务逻辑响应的交互回调接口
 */
interface ScheduleGridActions {
    fun onCourseBlockClicked(block: MergedCourseBlock)
    fun onGridCellClicked(day: Int, section: Int)
    fun onTimeSlotClicked()
    fun onHoldStateChanged(isHolding: Boolean) {}
    fun onCourseMovedWithinGrid(
        block: MergedCourseBlock,
        newDay: Int,
        newStartSection: Float,
        newEndSection: Float
    ) {}
    fun onCourseTimeAdjusted(block: MergedCourseBlock, newStart: Float, newEnd: Float) {}
    fun onInitiateFloatingMode(block: MergedCourseBlock) {}
}

/**
 * 3. 运行状态收拢：课表内部手势运行时的临时状态管理类
 */
@Stable
class ScheduleGridState(
    val gridScrollState: ScrollState
) {
    var expandedItem by mutableStateOf<ISingleSchedulable?>(null)

    var activeMoveIntent by mutableStateOf<CourseMoveIntent?>(null)
    var bodyDragOffsetX by mutableStateOf(0f)
    var bodyDragOffsetY by mutableStateOf(0f)

    var isTopHandleDragging by mutableStateOf(false)
    var isBottomHandleDragging by mutableStateOf(false)

    var topHandleDragOffsetY by mutableStateOf(0f)
    var bottomHandleDragOffsetY by mutableStateOf(0f)

    var gridWidthPx by mutableStateOf(0f)
    var viewportHeightPx by mutableStateOf(0f)

    val isEditingActive: Boolean
        get() = expandedItem != null && (activeMoveIntent != null || isTopHandleDragging || isBottomHandleDragging)

    fun resetAllStates() {
        expandedItem = null
        activeMoveIntent = null
        isTopHandleDragging = false
        isBottomHandleDragging = false
        topHandleDragOffsetY = 0f
        bottomHandleDragOffsetY = 0f
        bodyDragOffsetX = 0f
        bodyDragOffsetY = 0f
    }
}

/**
 * 方便在 Composable 中创建并记住 ScheduleGridState 实例的快捷函数
 */
@Composable
fun rememberScheduleGridState(
    gridScrollState: ScrollState = rememberScrollState()
): ScheduleGridState = remember(gridScrollState) {
    ScheduleGridState(gridScrollState)
}

/**
 * 课表顶部日期/星期标头组件（时间轴组件已拆至 `ScheduleGridTimeColumn.kt`）
 */
@Composable
fun DayHeader(
    style: ScheduleGridStyleComposed,
    displayDays: List<String>,
    dates: List<String>,
    currentYear: String,
    currentWeek: String?,
    todayIndex: Int,
    lineColor: Color,
    textColor: Color,
    subTextColor: Color,
    strokeWidthPx: Float,
    hasWallpaper: Boolean = false
) {
    val highlight = appScheduleHighlight()
    val shouldShowDate = !style.hideDateUnderDay && style.dayHeaderHeight >= 42.dp
    Box(Modifier.fillMaxWidth().height(style.dayHeaderHeight)) {
        Row(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(style.timeColumnWidth)
                    .fillMaxHeight()
                    .drawBehind {
                        if (!style.hideGridLines) {
                            drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidthPx)
                            drawLine(
                                lineColor,
                                Offset(0f, size.height),
                                Offset(size.width, size.height),
                                strokeWidthPx
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = currentYear,
                        fontSize = AppTypeGrid.timeLabel,
                        fontWeight = appType().titleWeight,
                        color = subTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle.Default
                    )
                    if (!currentWeek.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = currentWeek,
                            fontSize = AppTypeGrid.timeSmall,
                            fontWeight = appType().captionWeight,
                            color = subTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle.Default
                        )
                    }
                }
            }

            val displayDaysCount = displayDays.size
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .drawBehind {
                        if (!style.hideGridLines) {
                            val cellWidth = size.width / displayDaysCount
                            for (i in 1..displayDaysCount) {
                                val x = i * cellWidth
                                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeWidthPx)
                            }
                            drawLine(
                                lineColor,
                                Offset(0f, size.height),
                                Offset(size.width, size.height),
                                strokeWidthPx
                            )
                        }
                    }
            ) {
                displayDays.forEachIndexed { index, day ->
                    DayHeaderCell(
                        day = day,
                        dateLabel = dates.getOrNull(index),
                        isToday = index == todayIndex,
                        shouldShowDate = shouldShowDate,
                        hasWallpaper = hasWallpaper,
                        todayColumnAlpha = highlight.todayColumnAlpha,
                        textColor = textColor,
                        subTextColor = subTextColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeaderCell(
    day: String,
    dateLabel: String?,
    isToday: Boolean,
    shouldShowDate: Boolean,
    hasWallpaper: Boolean,
    todayColumnAlpha: Float,
    textColor: Color,
    subTextColor: Color,
    modifier: Modifier = Modifier
) {
    val usePrimaryAnchor = isToday && !hasWallpaper
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = if (isToday) 2.dp else 0.dp, vertical = if (isToday) 3.dp else 0.dp)
            .clip(if (isToday) RoundedCornerShape(8.dp) else RectangleShape)
            .background(
                if (isToday) {
                    appColors().primarySoft.copy(alpha = todayColumnAlpha)
                } else {
                    Color.Transparent
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = day,
                fontSize = AppTypeGrid.dayHeader,
                fontWeight = appType().emphasisWeight,
                color = if (usePrimaryAnchor) appColors().primary else textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(lineHeight = 18.sp)
            )
            if (shouldShowDate && dateLabel != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateLabel,
                    fontSize = AppTypeGrid.timeSmall,
                    color = if (usePrimaryAnchor) {
                        appColors().primary.copy(alpha = TODAY_DATE_TEXT_ALPHA)
                    } else {
                        subTextColor
                    },
                    fontWeight = appType().bodyWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(lineHeight = 13.sp)
                )
            }
        }
    }
}

/**
 * 课表编辑状态下的拉伸手柄（上下边界调整）
 */
@Composable
fun BoxScope.CourseEditHandles(
    onDragStart: (isTop: Boolean) -> Unit,
    onDragging: (deltaY: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val handleBoxSize = 32.dp
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(x = (-16).dp, y = (-16).dp)
            .size(handleBoxSize)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart(true) },
                    onDragEnd = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragging(dragAmount.y)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        EditHandleDot()
    }
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(x = 16.dp, y = 16.dp)
            .size(handleBoxSize)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart(false) },
                    onDragEnd = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragging(dragAmount.y)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        EditHandleDot()
    }
}

@Composable
private fun EditHandleDot() {
    Box(
        modifier = Modifier
            .size(12.dp)
            .background(appColors().info, CircleShape)
    )
}

/**
 * 计算扁平化的可调度项列表
 */
fun calculateSingleSchedulables(
    mergedCourses: List<MergedCourseBlock>,
    firstDayOfWeek: Int,
    showWeekends: Boolean
): List<ISingleSchedulable> {
    val list = mutableListOf<ISingleSchedulable>()
    mergedCourses.forEach { block ->
        val displayIdx = mapDayToDisplayIndex(block.day, firstDayOfWeek, showWeekends)
        if (displayIdx != -1) {
            val layoutInfo = block.nonActiveRanges.firstOrNull() ?: (0f to 1f)
            block.courses.firstOrNull()?.let { course ->
                list.add(object : ISingleSchedulable {
                    override val columnIndex = displayIdx
                    override val subColumnIndex = layoutInfo.first.toInt()
                    override val subColumnCount = layoutInfo.second.toInt()
                    override val startSection = block.startSection
                    override val endSection = block.endSection
                    override val courseWrapper = course
                    override val parentBlock = block.copy(courses = listOf(course))
                })
            }
        }
    }
    return list
}

fun rearrangeDays(originalDays: List<String>, firstDayOfWeek: Int): List<String> {
    val startIndex = (firstDayOfWeek - 1).coerceIn(0, DAYS_PER_WEEK - 1)
    return originalDays.subList(startIndex, originalDays.size) + originalDays.subList(0, startIndex)
}

fun mapDayToDisplayIndex(courseDay: Int, firstDayOfWeek: Int, showWeekends: Boolean): Int {
    val idx = (courseDay - firstDayOfWeek + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val maxColumns = if (showWeekends) DAYS_PER_WEEK else WEEKDAYS_COUNT
    return if (idx >= maxColumns) -1 else idx
}

fun mapDisplayIndexToDay(idx: Int, firstDayOfWeek: Int): Int =
    (firstDayOfWeek - 1 + idx) % DAYS_PER_WEEK + 1
