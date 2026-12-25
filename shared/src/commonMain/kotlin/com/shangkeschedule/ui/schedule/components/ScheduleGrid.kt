package com.shangkeschedule.ui.schedule.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.time.currentTimeFlow
import com.shangkeschedule.ui.components.rememberAppHaptics
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appColors
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.week_days_short_names
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

private const val GRID_LINE_ALPHA_WALLPAPER = 0.18f
private const val GRID_LINE_ALPHA_LIGHT = 0.11f
private const val GRID_LINE_ALPHA_DARK = 0.13f
private const val GRID_LINE_STROKE_PX_LIGHT = 1.5f
private const val GRID_LINE_STROKE_PX_DEFAULT = 1f
private const val NOW_LINE_FAINT_ALPHA = 0.28f
private const val NOW_LINE_STROKE_DP = 1.5f
private const val NOW_LINE_FAINT_STROKE_DP = 0.8f
private const val NOW_LINE_DOT_RADIUS_DP = 3f
private const val PAGE_SUB_TEXT_ALPHA = 0.7f
private const val WEEKDAYS_COUNT = 5
private const val HOURS_PER_DAY = 24
private const val EDGE_SCROLL_THRESHOLD_DP = 40
private const val EDGE_SCROLL_STEP_DP = 8
private const val EDGE_SCROLL_FRAME_MS = 16L

@Suppress("COMPOSE_APPLIER_CALL_MISMATCH")
@Composable
fun ScheduleGrid(
    state: ScheduleGridState,
    viewState: ScheduleGridViewState,
    actions: ScheduleGridActions,
    style: ScheduleGridStyleComposed,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp
) {
    Box(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        // 拖拽落位吸附的协程宿主（v3.43.0）
        val snapScope = rememberCoroutineScope()
        // 长按进入挂起模式触觉反馈（v3.54.0）
        val haptics = rememberAppHaptics()

        LaunchedEffect(viewState.mergedCourses) {
            state.resetAllStates()
            actions.onHoldStateChanged(false)
        }

        // 页面文字色：用户显式设过就用用户的；否则在「设了壁纸」时按壁纸明暗自动取黑/白
        // （v4.76.24）——浅色模式配深色图、深色模式配浅色图都会让侧边时间读不出来，
        // 这里按图片平均亮度自动翻转，亮度未知（未采样完/采样失败）则维持主题色不变。
        val themePageTextColor = MaterialTheme.colorScheme.onSurface
        val wallpaperLuminance by rememberWallpaperLuminance(style.backgroundImagePath)
        val pageTextColor = style.pageTextColor
            ?: textColorForWallpaper(wallpaperLuminance, themePageTextColor)
        val pageSubTextColor = pageTextColor.copy(alpha = PAGE_SUB_TEXT_ALPHA)
        val weekDays = stringArrayResource(Res.array.week_days_short_names).toList()
        val reorderedWeekDays = rearrangeDays(weekDays, viewState.firstDayOfWeek)
        val displayDays = if (viewState.showWeekends) reorderedWeekDays else reorderedWeekDays.take(WEEKDAYS_COUNT)

        val displayDaysCount = displayDays.size
        val is24HourMode = style.scheduleMode == ScheduleModeProto.TIME_24H_MODE
        val maxGridSections = if (is24HourMode) HOURS_PER_DAY else (viewState.timeSlots.maxOfOrNull { it.number } ?: 0)
        val totalGridHeight = style.sectionHeight * maxGridSections

        // 网格线：壁纸模式下跟随文字色保证明暗图上都清晰；
        // 无壁纸时适当提高浅/深色分界对比度（原 divider * 0.2 实际 alpha 仅 ~0.03 几乎隐形）。
        val isDark = LocalIsDarkTheme.current
        val gridLineColor = resolveGridLineColor(style.backgroundImagePath, pageTextColor, isDark)
        val nowLineColor = appColors().primary
        val currentLocalTime by produceState<LocalTime?>(
            initialValue = runCatching {
                Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time
            }.getOrNull()
        ) {
            currentTimeFlow().collect { value = it }
        }
        val strokeWidthPx = if (style.backgroundImagePath.isEmpty() && !isDark) {
            GRID_LINE_STROKE_PX_LIGHT
        } else {
            GRID_LINE_STROKE_PX_DEFAULT
        }

        val singleSchedulables = remember(viewState.mergedCourses, viewState.firstDayOfWeek, viewState.showWeekends) {
            calculateSingleSchedulables(viewState.mergedCourses, viewState.firstDayOfWeek, viewState.showWeekends)
        }
        val sectionHeightPx = with(density) { style.sectionHeight.toPx() }
        val minGapPx = if (is24HourMode) 0f else with(density) { MIN_COURSE_HEIGHT_DP.dp.toPx() }
        val currentSectionProgress = remember(currentLocalTime, viewState.timeSlots, is24HourMode, maxGridSections) {
            computeCurrentSectionProgress(
                now = currentLocalTime,
                timeSlots = viewState.timeSlots,
                is24HourMode = is24HourMode,
                maxGridSections = maxGridSections
            )
        }

        val expandedSnapshot = state.expandedItem
        val (activeDragHour, activeDragMinuteStr) = if (is24HourMode && expandedSnapshot != null) {
            computeActiveDragTime(state, expandedSnapshot, sectionHeightPx, maxGridSections)
        } else {
            null to null
        }

        AutoEdgeScrollEffect(state = state, sectionHeightPx = sectionHeightPx)

        Column(Modifier.fillMaxSize()) {
            DayHeader(
                style = style,
                displayDays = displayDays,
                dates = viewState.dates,
                currentYear = viewState.currentYear,
                currentWeek = viewState.currentWeek,
                todayIndex = viewState.todayIndex,
                lineColor = gridLineColor,
                textColor = pageTextColor,
                subTextColor = pageSubTextColor,
                strokeWidthPx = strokeWidthPx,
                hasWallpaper = style.backgroundImagePath.isNotEmpty()
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { state.viewportHeightPx = it.height.toFloat() }
                    .verticalScroll(state = state.gridScrollState, enabled = state.expandedItem == null)
                    // 底部留白放进滚动内容内部：网格视口延伸到玻璃底栏之下，
                    // 末节课程可滚动到导航条上方（对齐「我的」页内容穿越形态）
                    .padding(bottom = bottomInset)
            ) {
                TimeColumn(
                    style = style,
                    timeSlots = viewState.timeSlots,
                    maxGridSections = maxGridSections,
                    is24HourMode = is24HourMode,
                    onTimeSlotClicked = { actions.onTimeSlotClicked() },
                    modifier = Modifier.height(totalGridHeight),
                    lineColor = gridLineColor,
                    currentSectionIndex = viewState.currentSectionIndex,
                    textColor = pageTextColor,
                    subTextColor = pageSubTextColor,
                    strokeWidthPx = strokeWidthPx,
                    activeDragHour = activeDragHour,
                    activeDragMinuteStr = activeDragMinuteStr
                )

                // 仅用 1 个 BoxWithConstraints 获取整张网格宽度并下发给全部课程块，
                // 彻底消除原先每个 CourseBlock 各自的 SubcomposeLayout 测量开销。
                BoxWithConstraints(
                    modifier = Modifier
                        .height(totalGridHeight)
                        .weight(1f)
                ) {
                    val cellWidthDp = if (displayDaysCount > 0) maxWidth / displayDaysCount else 0.dp
                    val outerPaddingDp = style.courseBlockOuterPadding

                    Layout(
                        content = {
                            singleSchedulables.forEachIndexed { blockIndex, item ->
                                val isExpanded = state.expandedItem?.parentBlock === item.parentBlock
                                val rawWidthDp = cellWidthDp / if (isExpanded) 1 else item.subColumnCount
                                val rawHeightPx = computeCourseItemHeightPx(
                                    item = item,
                                    isExpanded = isExpanded,
                                    state = state,
                                    sectionHeightPx = sectionHeightPx,
                                    minGapPx = minGapPx
                                )
                                val rawHeightDp = with(density) { rawHeightPx.toDp() }
                                val knownBlockWidth = (rawWidthDp - outerPaddingDp * 2).coerceAtLeast(0.dp)
                                val knownBlockHeight = (rawHeightDp - outerPaddingDp * 2).coerceAtLeast(0.dp)

                                ScheduleGridCourseItem(
                                    item = item,
                                    blockIndex = blockIndex,
                                    state = state,
                                    viewState = viewState,
                                    actions = actions,
                                    style = style,
                                    displayDaysCount = displayDaysCount,
                                    is24HourMode = is24HourMode,
                                    maxGridSections = maxGridSections,
                                    sectionHeightPx = sectionHeightPx,
                                    knownBlockWidth = knownBlockWidth,
                                    knownBlockHeight = knownBlockHeight,
                                    onLongPressHaptic = { haptics.longPress() },
                                    snapScope = snapScope
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { state.gridWidthPx = it.width.toFloat() }
                            .drawBehind {
                                if (!style.hideGridLines) {
                                    drawScheduleGridLines(
                                        displayDaysCount = displayDaysCount,
                                        maxGridSections = maxGridSections,
                                        sectionHeightPx = sectionHeightPx,
                                        lineColor = gridLineColor,
                                        strokeWidthPx = strokeWidthPx
                                    )
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                drawCurrentTimeIndicator(
                                    progress = currentSectionProgress,
                                    todayIndex = viewState.todayIndex,
                                    displayDaysCount = displayDaysCount,
                                    sectionHeightPx = sectionHeightPx,
                                    nowLineColor = nowLineColor
                                )
                            }
                            .pointerInput(
                                displayDaysCount,
                                sectionHeightPx,
                                viewState.firstDayOfWeek,
                                maxGridSections,
                                is24HourMode,
                                state.expandedItem
                            ) {
                                detectTapGestures { offset ->
                                    if (state.expandedItem != null) {
                                        state.expandedItem = null
                                        actions.onHoldStateChanged(false)
                                        return@detectTapGestures
                                    }
                                    val cellWidth = size.width / displayDaysCount
                                    val dayIdx = (offset.x / cellWidth).toInt().coerceIn(0, displayDaysCount - 1)
                                    val secIdx = (offset.y / sectionHeightPx).toInt().coerceIn(0, maxGridSections - 1)
                                    val section = if (is24HourMode) secIdx else secIdx + 1
                                    actions.onGridCellClicked(
                                        mapDisplayIndexToDay(dayIdx, viewState.firstDayOfWeek),
                                        section
                                    )
                                }
                            }
                    ) { measurables, constraints ->
                        val cellWidth = constraints.maxWidth / displayDaysCount
                        val placeables = measurables.mapIndexed { index, measurable ->
                            val item = singleSchedulables[index]
                            val isExpanded = state.expandedItem?.parentBlock === item.parentBlock
                            val heightPx = computeCourseItemHeightPx(item, isExpanded, state, sectionHeightPx, minGapPx)
                            val widthPx = cellWidth / if (isExpanded) 1 else item.subColumnCount
                            measurable.measure(Constraints.fixed(widthPx, heightPx))
                        }
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeables.forEachIndexed { index, placeable ->
                                val item = singleSchedulables[index]
                                val (x, y) = computeCourseItemPosition(
                                    item = item,
                                    state = state,
                                    cellWidth = cellWidth,
                                    sectionHeightPx = sectionHeightPx,
                                    minGapPx = minGapPx
                                )
                                placeable.placeRelative(x, y)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun resolveGridLineColor(
    backgroundImagePath: String,
    pageTextColor: Color,
    isDark: Boolean
): Color = when {
    backgroundImagePath.isNotEmpty() -> pageTextColor.copy(alpha = GRID_LINE_ALPHA_WALLPAPER)
    isDark -> appColors().textPrimary.copy(alpha = GRID_LINE_ALPHA_DARK)
    else -> appColors().textPrimary.copy(alpha = GRID_LINE_ALPHA_LIGHT)
}

private fun DrawScope.drawScheduleGridLines(
    displayDaysCount: Int,
    maxGridSections: Int,
    sectionHeightPx: Float,
    lineColor: Color,
    strokeWidthPx: Float
) {
    val cellWidth = size.width / displayDaysCount
    for (i in 1..displayDaysCount) {
        val x = i * cellWidth
        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeWidthPx)
    }
    for (i in 1..maxGridSections) {
        val y = i * sectionHeightPx
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = strokeWidthPx)
    }
}

private fun DrawScope.drawCurrentTimeIndicator(
    progress: Float?,
    todayIndex: Int,
    displayDaysCount: Int,
    sectionHeightPx: Float,
    nowLineColor: Color
) {
    if (progress == null || todayIndex !in 0 until displayDaysCount) return
    val y = (progress * sectionHeightPx).coerceIn(0f, size.height)
    val cellWidth = size.width / displayDaysCount
    val startX = todayIndex * cellWidth
    val endX = startX + cellWidth
    drawLine(
        color = nowLineColor.copy(alpha = NOW_LINE_FAINT_ALPHA),
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = NOW_LINE_FAINT_STROKE_DP.dp.toPx()
    )
    drawLine(
        color = nowLineColor,
        start = Offset(startX, y),
        end = Offset(endX, y),
        strokeWidth = NOW_LINE_STROKE_DP.dp.toPx()
    )
    drawCircle(
        color = nowLineColor,
        radius = NOW_LINE_DOT_RADIUS_DP.dp.toPx(),
        center = Offset(startX, y)
    )
}

@Composable
private fun AutoEdgeScrollEffect(
    state: ScheduleGridState,
    sectionHeightPx: Float
) {
    val density = LocalDensity.current
    LaunchedEffect(state.isEditingActive) {
        if (!state.isEditingActive) return@LaunchedEffect
        val threshold = with(density) { EDGE_SCROLL_THRESHOLD_DP.dp.toPx() }
        val scrollSpeed = with(density) { EDGE_SCROLL_STEP_DP.dp.toPx() }
        while (state.expandedItem != null) {
            val item = state.expandedItem ?: break
            val scrollAmount = computeEdgeScrollAmount(item, state, sectionHeightPx, threshold, scrollSpeed)
            if (scrollAmount != 0f) {
                state.gridScrollState.scrollBy(scrollAmount)
                applyEdgeScrollOffset(state, scrollAmount)
            }
            delay(EDGE_SCROLL_FRAME_MS.milliseconds)
        }
    }
}

private fun computeEdgeScrollAmount(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    sectionHeightPx: Float,
    threshold: Float,
    scrollSpeed: Float
): Float {
    val scrollValue = state.gridScrollState.value
    val (relativeTop, relativeBottom) = when {
        state.activeMoveIntent != null -> (
            item.startSection * sectionHeightPx + state.bodyDragOffsetY - scrollValue
            ) to (
            item.endSection * sectionHeightPx + state.bodyDragOffsetY - scrollValue
            )
        state.isTopHandleDragging ->
            (item.startSection * sectionHeightPx + state.topHandleDragOffsetY - scrollValue) to null
        state.isBottomHandleDragging ->
            null to (item.endSection * sectionHeightPx + state.bottomHandleDragOffsetY - scrollValue)
        else -> null to null
    }
    val maxScroll = state.gridScrollState.maxValue
    return when {
        relativeTop != null && relativeTop < threshold && scrollValue > 0 ->
            -scrollSpeed.coerceAtMost(scrollValue.toFloat())
        relativeBottom != null &&
            state.viewportHeightPx > 0f &&
            relativeBottom > state.viewportHeightPx - threshold &&
            scrollValue < maxScroll ->
            scrollSpeed.coerceAtMost((maxScroll - scrollValue).toFloat())
        else -> 0f
    }
}

private fun applyEdgeScrollOffset(state: ScheduleGridState, scrollAmount: Float) {
    when {
        state.activeMoveIntent != null -> state.bodyDragOffsetY += scrollAmount
        state.isTopHandleDragging -> state.topHandleDragOffsetY += scrollAmount
        state.isBottomHandleDragging -> state.bottomHandleDragOffsetY += scrollAmount
    }
}
