package com.shangkeschedule.ui.schedule.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.time.currentTimeFlow
import com.shangkeschedule.ui.components.rememberAppHaptics
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.MotionPressMode
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import shangkeschedule.shared.generated.resources.Res
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.a11y_course_location_fmt
import shangkeschedule.shared.generated.resources.a11y_course_not_this_week
import shangkeschedule.shared.generated.resources.a11y_course_sections_fmt
import shangkeschedule.shared.generated.resources.a11y_course_teacher_fmt
import shangkeschedule.shared.generated.resources.a11y_list_separator
import shangkeschedule.shared.generated.resources.week_days_short_names
import kotlin.math.roundToInt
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
private const val MINUTES_PER_HOUR = 60
private const val MIN_COURSE_HEIGHT_DP = 30f

/** 节次文本：整数节显示整数（"1"），24 小时制的 0.25 步长保留小数（"6.25"） */
private fun Float.toA11ySectionText(): String =
    if (this % 1f == 0f) this.toInt().toString() else this.toString()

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
        val pageSubTextColor = pageTextColor.copy(alpha = 0.7f)
        val weekDays = stringArrayResource(Res.array.week_days_short_names).toList()
        val reorderedWeekDays = rearrangeDays(weekDays, viewState.firstDayOfWeek)
        val displayDays = if (viewState.showWeekends) reorderedWeekDays else reorderedWeekDays.take(5)

        val displayDaysCount = displayDays.size
        val is24HourMode = style.scheduleMode == ScheduleModeProto.TIME_24H_MODE
        val maxGridSections = if (is24HourMode) 24 else (viewState.timeSlots.maxOfOrNull { it.number } ?: 0)

        val totalGridHeight = style.sectionHeight * maxGridSections
        // 网格线：壁纸模式下跟随文字色保证明暗图上都清晰；
        // 无壁纸时适当提高浅/深色分界对比度（原 divider * 0.2 实际 alpha 仅 ~0.03 几乎隐形）。
        val isDark = LocalIsDarkTheme.current
        val gridLineColor = when {
            style.backgroundImagePath.isNotEmpty() -> pageTextColor.copy(alpha = GRID_LINE_ALPHA_WALLPAPER)
            isDark -> appColors().textPrimary.copy(alpha = GRID_LINE_ALPHA_DARK)
            else -> appColors().textPrimary.copy(alpha = GRID_LINE_ALPHA_LIGHT)
        }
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
                    style = style, timeSlots = viewState.timeSlots, maxGridSections = maxGridSections,
                    is24HourMode = is24HourMode, onTimeSlotClicked = { actions.onTimeSlotClicked() },
                    modifier = Modifier.height(totalGridHeight), lineColor = gridLineColor,
                    currentSectionIndex = viewState.currentSectionIndex, textColor = pageTextColor,
                    subTextColor = pageSubTextColor, strokeWidthPx = strokeWidthPx,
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
                    val gridWidthDp = maxWidth
                    val cellWidthDp = if (displayDaysCount > 0) gridWidthDp / displayDaysCount else 0.dp
                    val outerPaddingDp = style.courseBlockOuterPadding

                    Layout(
                        content = {
                            singleSchedulables.forEachIndexed { blockIndex, item ->
                                val isExpanded = state.expandedItem != null &&
                                    state.expandedItem?.parentBlock === item.parentBlock
                                val rawWidthDp = cellWidthDp / if (isExpanded) 1 else item.subColumnCount
                                val rawHeightPx = computeCourseItemHeightPx(
                                    item,
                                    isExpanded,
                                    state,
                                    sectionHeightPx,
                                    minGapPx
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
                                    val cellWidth = size.width / displayDaysCount
                                    for (i in 1..displayDaysCount) {
                                        val x = i * cellWidth
                                        drawLine(gridLineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeWidthPx)
                                    }
                                    for (i in 1..maxGridSections) {
                                        val y = i * sectionHeightPx
                                        drawLine(gridLineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = strokeWidthPx)
                                    }
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                val progress = currentSectionProgress
                                if (progress != null && viewState.todayIndex in 0 until displayDaysCount) {
                                    val y = (progress * sectionHeightPx).coerceIn(0f, size.height)
                                    val cellWidth = size.width / displayDaysCount
                                    val startX = viewState.todayIndex * cellWidth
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
                            }
                            .pointerInput(displayDaysCount, sectionHeightPx, viewState.firstDayOfWeek, maxGridSections, is24HourMode, state.expandedItem) {
                                detectTapGestures { offset ->
                                    if (state.expandedItem != null) {
                                        state.expandedItem = null
                                        actions.onHoldStateChanged(false)
                                        return@detectTapGestures
                                    }
                                    val dayIdx = (offset.x / (size.width / displayDaysCount)).toInt().coerceIn(0, displayDaysCount - 1)
                                    val secIdx = (offset.y / sectionHeightPx).toInt().coerceIn(0, maxGridSections - 1)
                                    actions.onGridCellClicked(mapDisplayIndexToDay(dayIdx, viewState.firstDayOfWeek), if (is24HourMode) secIdx else (secIdx + 1))
                                }
                            }
                    ) { measurables, constraints ->
                        val cellWidth = constraints.maxWidth / displayDaysCount
                        val placeables = measurables.mapIndexed { index, measurable ->
                            val item = singleSchedulables[index]
                            val isExpanded = state.expandedItem != null && state.expandedItem?.parentBlock === item.parentBlock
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

private fun computeActiveDragTime(
    state: ScheduleGridState,
    expandedSnapshot: ISingleSchedulable,
    sectionHeightPx: Float,
    maxGridSections: Int
): Pair<Int?, String?> {
    val moveIntentSnapshot = state.activeMoveIntent
    val currentTargetSection = when {
        state.isTopHandleDragging -> {
            val minGap = 0.25f
            val deltaSection = state.topHandleDragOffsetY / sectionHeightPx
            var proposedStart = expandedSnapshot.startSection + deltaSection
            proposedStart = (proposedStart / 0.25f).roundToInt() * 0.25f
            // 上界必须先夹到 ≥ 下界：endSection 可为 0（24H 模式下结束时间为 00:00），
            // 此时 endSection - minGap = -0.25 < 0 = 下界 → coerceIn 抛 IllegalArgumentException。
            proposedStart.coerceIn(0f, (expandedSnapshot.endSection - minGap).coerceAtLeast(0f))
        }
        state.isBottomHandleDragging -> {
            val minGap = 0.25f
            val deltaSection = state.bottomHandleDragOffsetY / sectionHeightPx
            var proposedEnd = expandedSnapshot.endSection + deltaSection
            proposedEnd = (proposedEnd / 0.25f).roundToInt() * 0.25f
            proposedEnd.coerceIn(
                (expandedSnapshot.startSection + minGap).coerceAtMost(maxGridSections.toFloat()),
                maxGridSections.toFloat()
            )
        }
        moveIntentSnapshot != null -> {
            val duration = moveIntentSnapshot.duration
            var targetStart = moveIntentSnapshot.initialStartSection + (state.bodyDragOffsetY / sectionHeightPx)
            targetStart = (targetStart / 0.25f).roundToInt() * 0.25f
            targetStart.coerceIn(0f, (maxGridSections - duration).coerceAtLeast(0f))
        }
        else -> null
    } ?: return null to null

    val hour = kotlin.math.floor(currentTargetSection).toInt().coerceIn(0, maxGridSections - 1)
    val minuteFraction = currentTargetSection - kotlin.math.floor(currentTargetSection)
    val minute = (minuteFraction * MINUTES_PER_HOUR).roundToInt() % MINUTES_PER_HOUR
    return hour to minute.toString().padStart(2, '0')
}

private fun parseMinutesOfDay(text: String): Int? =
    runCatching { LocalTime.parse(text) }.getOrNull()?.let { it.hour * MINUTES_PER_HOUR + it.minute }

private fun computeCurrentSectionProgress(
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
    if (inside != null) {
        val (number, start, end) = inside
        return (number - 1) + (nowMinutes - start).toFloat() / (end - start).toFloat()
    }
    return intervals.zipWithNext().firstOrNull { (_, next) ->
        nowMinutes < next.second
    }?.takeIf { (prev, _) ->
        nowMinutes >= prev.third
    }?.first?.first?.toFloat()
}

@Composable
private fun AutoEdgeScrollEffect(
    state: ScheduleGridState,
    sectionHeightPx: Float
) {
    val density = LocalDensity.current
    LaunchedEffect(state.isEditingActive) {
        if (!state.isEditingActive) return@LaunchedEffect
        val threshold = with(density) { 40.dp.toPx() }
        val scrollSpeed = with(density) { 8.dp.toPx() }
        while (true) {
            val item = state.expandedItem ?: break
            var relativeTop: Float? = null
            var relativeBottom: Float? = null

            if (state.activeMoveIntent != null) {
                relativeTop = item.startSection * sectionHeightPx + state.bodyDragOffsetY - state.gridScrollState.value
                relativeBottom = item.endSection * sectionHeightPx + state.bodyDragOffsetY - state.gridScrollState.value
            } else if (state.isTopHandleDragging) {
                relativeTop = item.startSection * sectionHeightPx + state.topHandleDragOffsetY - state.gridScrollState.value
            } else if (state.isBottomHandleDragging) {
                relativeBottom = item.endSection * sectionHeightPx + state.bottomHandleDragOffsetY - state.gridScrollState.value
            }

            var scrollAmount = 0f
            if (relativeTop != null && relativeTop < threshold && state.gridScrollState.value > 0) {
                scrollAmount = -scrollSpeed
                if (state.gridScrollState.value + scrollAmount < 0) scrollAmount = -state.gridScrollState.value.toFloat()
            } else if (relativeBottom != null && state.viewportHeightPx > 0f && relativeBottom > state.viewportHeightPx - threshold) {
                val maxScroll = state.gridScrollState.maxValue
                if (state.gridScrollState.value < maxScroll) {
                    scrollAmount = scrollSpeed
                    if (state.gridScrollState.value + scrollAmount > maxScroll) {
                        scrollAmount = (maxScroll - state.gridScrollState.value).toFloat()
                    }
                }
            }

            if (scrollAmount != 0f) {
                state.gridScrollState.scrollBy(scrollAmount)
                if (state.activeMoveIntent != null) {
                    state.bodyDragOffsetY += scrollAmount
                } else if (state.isTopHandleDragging) {
                    state.topHandleDragOffsetY += scrollAmount
                } else if (state.isBottomHandleDragging) {
                    state.bottomHandleDragOffsetY += scrollAmount
                }
            }
            delay(16.milliseconds)
        }
    }
}

@Composable
private fun buildCourseBlockA11yDescription(item: ISingleSchedulable): String {
    val a11ySeparator = stringResource(Res.string.a11y_list_separator)
    val a11yCourse = item.courseWrapper.course
    val parts = mutableListOf<String>()
    parts.add(a11yCourse.name)
    if (a11yCourse.customStartTime != null && a11yCourse.customEndTime != null) {
        parts.add("${a11yCourse.customStartTime} - ${a11yCourse.customEndTime}")
    } else {
        parts.add(
            stringResource(
                Res.string.a11y_course_sections_fmt,
                item.startSection.toA11ySectionText(),
                item.endSection.toA11ySectionText()
            )
        )
    }
    if (a11yCourse.position.isNotBlank()) {
        parts.add(stringResource(Res.string.a11y_course_location_fmt, a11yCourse.position))
    }
    if (a11yCourse.teacher.isNotBlank()) {
        parts.add(stringResource(Res.string.a11y_course_teacher_fmt, a11yCourse.teacher))
    }
    if (item.parentBlock.isVisualDemoted) {
        parts.add(stringResource(Res.string.a11y_course_not_this_week))
    }
    return parts.joinToString(a11ySeparator)
}

@Composable
private fun ScheduleGridCourseItem(
    item: ISingleSchedulable,
    blockIndex: Int,
    state: ScheduleGridState,
    viewState: ScheduleGridViewState,
    actions: ScheduleGridActions,
    style: ScheduleGridStyleComposed,
    displayDaysCount: Int,
    is24HourMode: Boolean,
    maxGridSections: Int,
    sectionHeightPx: Float,
    knownBlockWidth: Dp,
    knownBlockHeight: Dp,
    onLongPressHaptic: () -> Unit,
    snapScope: CoroutineScope
) {
    val density = LocalDensity.current
    val isExpanded = state.expandedItem != null && state.expandedItem?.parentBlock === item.parentBlock
    // crush 标记为旧结构遗留（迁移后恒为 false）；叠加视图中来自配对情侣课表的块同样只读。
    val isReadOnlyBlock = item.parentBlock.courses.any { it.course.isCrush } || item.parentBlock.isForeignTable

    val cellMotion = LocalAppMotion.current
    var cellPressed by remember(item) { mutableStateOf(false) }
    val cellPressFraction by animateFloatAsState(
        targetValue = if (cellPressed) 1f else 0f,
        animationSpec = cellMotion.tokens.cellPressSpec,
        label = "courseCellPress"
    )
    val pressMode = cellMotion.profile.pressMode
    val pressFeedbackEnabled = cellMotion.isEnabled(AnimationGroup.COURSE_CELL)
    var cellPressPosition by remember(item) { mutableStateOf(Offset.Zero) }
    val cellPressTint = if (pressMode == MotionPressMode.CONCENTRATION) {
        appColors().primary.copy(alpha = 0.14f)
    } else if (LocalIsDarkTheme.current) {
        Color.White.copy(alpha = 0.05f)
    } else {
        Color.Black.copy(alpha = 0.05f)
    }
    val entranceInitialAlpha = cellMotion.tokens.entranceInitialAlpha
    val entranceEnabled = cellMotion.isEnabled(AnimationGroup.PAGE_ENTRANCE) &&
        cellMotion.tokens.entranceDurationMs > 0
    var entranceEntered by remember { mutableStateOf(!entranceEnabled) }
    LaunchedEffect(item) {
        if (!entranceEntered) {
            val stagger = (blockIndex * cellMotion.tokens.entranceStaggerMs)
                .coerceAtMost(cellMotion.tokens.entranceStaggerCapMs)
            delay(stagger.toLong())
            entranceEntered = true
        }
    }
    val entranceFraction by animateFloatAsState(
        targetValue = if (entranceEntered) 1f else 0f,
        animationSpec = tween(
            durationMillis = cellMotion.tokens.entranceDurationMs,
            easing = cellMotion.tokens.entranceEasing
        ),
        label = "courseCellEntrance"
    )
    val blockA11yDescription = buildCourseBlockA11yDescription(item)

    Box(
        modifier = Modifier
            .padding(style.courseBlockOuterPadding)
            .graphicsLayer {
                if (pressMode == MotionPressMode.SCALE) {
                    val pressScale = 1f + (cellMotion.tokens.cellPressScale - 1f) * cellPressFraction
                    scaleX = pressScale
                    scaleY = pressScale
                    translationY = -cellMotion.tokens.cellLiftDp.toPx() * cellPressFraction +
                        cellMotion.tokens.entranceSlideDp.toPx() * (1f - entranceFraction)
                } else {
                    translationY = cellMotion.tokens.entranceSlideDp.toPx() * (1f - entranceFraction)
                }
                alpha = entranceInitialAlpha + (1f - entranceInitialAlpha) * entranceFraction
            }
            .courseCellPressFeedback(
                pressMode = pressMode,
                pressFraction = if (pressFeedbackEnabled) cellPressFraction else 0f,
                pressPosition = cellPressPosition,
                tint = cellPressTint
            )
            .zIndex(
                when {
                    isExpanded -> 2f
                    !item.parentBlock.isVisualDemoted -> 1f
                    else -> 0f
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = blockA11yDescription
                if (!isExpanded) {
                    onClick {
                        actions.onCourseBlockClicked(item.parentBlock)
                        true
                    }
                    onLongClick {
                        if (!isReadOnlyBlock) {
                            state.expandedItem = item
                            actions.onHoldStateChanged(true)
                        }
                        true
                    }
                } else {
                    onClick {
                        state.expandedItem = null
                        actions.onHoldStateChanged(false)
                        true
                    }
                }
            }
            .then(
                if (!isExpanded) {
                    Modifier.pointerInput(item) {
                        detectTapGestures(
                            onPress = { offset ->
                                cellPressPosition = offset
                                cellPressed = true
                                try {
                                    awaitRelease()
                                } finally {
                                    cellPressed = false
                                }
                            },
                            onTap = { actions.onCourseBlockClicked(item.parentBlock) },
                            onLongPress = {
                                if (!isReadOnlyBlock) {
                                    onLongPressHaptic()
                                    state.expandedItem = item
                                    actions.onHoldStateChanged(true)
                                }
                            }
                        )
                    }
                } else {
                    Modifier.pointerInput(item) {
                        detectTapGestures(onTap = { state.expandedItem = null; actions.onHoldStateChanged(false) })
                    }
                }
            )
    ) {
        CourseBlock(
            courseWrapper = item.courseWrapper,
            isVisualDemoted = item.parentBlock.isVisualDemoted,
            style = style,
            timeSlots = viewState.timeSlots,
            isFloating = isExpanded,
            forceTimeText = item.parentBlock.displayTimeRange,
            knownWidth = knownBlockWidth,
            knownHeight = knownBlockHeight,
            modifier = if (isExpanded && !item.parentBlock.isVisualDemoted) {
                Modifier.expandedCourseDragModifier(
                    item = item,
                    state = state,
                    actions = actions,
                    displayDaysCount = displayDaysCount,
                    firstDayOfWeek = viewState.firstDayOfWeek,
                    is24HourMode = is24HourMode,
                    maxGridSections = maxGridSections,
                    sectionHeightPx = sectionHeightPx,
                    density = density
                )
            } else {
                Modifier
            }
        )

        if (isExpanded && state.activeMoveIntent == null && !item.parentBlock.isVisualDemoted) {
            ExpandedCourseResizeHandles(
                item = item,
                state = state,
                actions = actions,
                is24HourMode = is24HourMode,
                maxGridSections = maxGridSections,
                sectionHeightPx = sectionHeightPx,
                snapScope = snapScope
            )
        }
    }
}

private fun Modifier.expandedCourseDragModifier(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    actions: ScheduleGridActions,
    displayDaysCount: Int,
    firstDayOfWeek: Int,
    is24HourMode: Boolean,
    maxGridSections: Int,
    sectionHeightPx: Float,
    density: Density
): Modifier = pointerInput(item, state.gridWidthPx) {
    detectDragGestures(
        onDragStart = {
            state.activeMoveIntent = CourseMoveIntent(
                item.parentBlock,
                item.startSection,
                item.endSection - item.startSection
            )
            state.bodyDragOffsetX = 0f
            state.bodyDragOffsetY = 0f
        },
        onDragEnd = {
            val intent = state.activeMoveIntent
            if (intent != null && state.gridWidthPx > 0f) {
                val cellWidth = state.gridWidthPx / displayDaysCount
                val initialX = item.columnIndex * cellWidth + (item.subColumnIndex * (cellWidth / item.subColumnCount))
                val currentAbsoluteX = initialX + state.bodyDragOffsetX
                val blockWidth = cellWidth / item.subColumnCount
                val strictThresholdPx = with(density) { (-6.18).dp.toPx() }
                val touchLeftEdge = currentAbsoluteX <= strictThresholdPx
                val touchRightEdge = (currentAbsoluteX + blockWidth) >= (state.gridWidthPx - strictThresholdPx)

                if (touchLeftEdge || touchRightEdge) {
                    actions.onInitiateFloatingMode(intent.parentBlock)
                } else {
                    val deltaCols = (state.bodyDragOffsetX / cellWidth).roundToInt()
                    val targetDisplayIdx = (item.columnIndex + deltaCols).coerceIn(0, displayDaysCount - 1)
                    val targetDay = mapDisplayIndexToDay(targetDisplayIdx, firstDayOfWeek)
                    var targetStart = intent.initialStartSection + (state.bodyDragOffsetY / sectionHeightPx)
                    targetStart = if (is24HourMode) (targetStart / 0.25f).roundToInt() * 0.25f else targetStart.roundToInt().toFloat()
                    targetStart = targetStart.coerceIn(0f, maxGridSections - intent.duration)
                    val targetEnd = targetStart + intent.duration

                    val targetX = targetDisplayIdx * cellWidth
                    state.bodyDragOffsetX = targetX - initialX
                    state.bodyDragOffsetY = (targetStart - intent.initialStartSection) * sectionHeightPx
                    actions.onCourseMovedWithinGrid(intent.parentBlock, targetDay, targetStart, targetEnd)
                }
                // 正常落位与边缘进入悬浮模式都必须清理拖拽/按住状态，避免滚动/滑周永久卡死。
                state.resetAllStates()
                actions.onHoldStateChanged(false)
            }
        },
        onDragCancel = {
            state.resetAllStates()
            actions.onHoldStateChanged(false)
        },
        onDrag = { change, dragAmount ->
            change.consume()
            state.bodyDragOffsetX += dragAmount.x
            state.bodyDragOffsetY += dragAmount.y
        }
    )
}

@Composable
private fun BoxScope.ExpandedCourseResizeHandles(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    actions: ScheduleGridActions,
    is24HourMode: Boolean,
    maxGridSections: Int,
    sectionHeightPx: Float,
    snapScope: CoroutineScope
) {
    CourseEditHandles(
        onDragStart = { isTop ->
            if (isTop) {
                state.isTopHandleDragging = true
                state.isBottomHandleDragging = false
                state.topHandleDragOffsetY = 0f
            } else {
                state.isTopHandleDragging = false
                state.isBottomHandleDragging = true
                state.bottomHandleDragOffsetY = 0f
            }
        },
        onDragging = { deltaY ->
            val minGap = if (is24HourMode) 0.25f else 1f
            if (state.isTopHandleDragging) {
                val maxAllowedDragY = ((item.endSection - item.startSection) - minGap) * sectionHeightPx
                val tentativeOffsetY = state.topHandleDragOffsetY + deltaY
                state.topHandleDragOffsetY = if (is24HourMode) {
                    val proposedStart = item.startSection + (tentativeOffsetY / sectionHeightPx)
                    if (proposedStart > item.endSection - minGap) maxAllowedDragY else tentativeOffsetY
                } else {
                    tentativeOffsetY.coerceAtMost(maxAllowedDragY)
                }
            } else if (state.isBottomHandleDragging) {
                val maxAllowedDragUpY = -(((item.endSection - item.startSection) - minGap) * sectionHeightPx)
                val tentativeOffsetY = state.bottomHandleDragOffsetY + deltaY
                state.bottomHandleDragOffsetY = if (is24HourMode) {
                    val proposedEnd = item.endSection + (tentativeOffsetY / sectionHeightPx)
                    if (proposedEnd < item.startSection + minGap) maxAllowedDragUpY else tentativeOffsetY
                } else {
                    tentativeOffsetY.coerceAtLeast(maxAllowedDragUpY)
                }
            }
        },
        onDragEnd = {
            val currentItem = state.expandedItem ?: return@CourseEditHandles
            val minGap = if (is24HourMode) 0.25f else 1f
            var finalStart = currentItem.startSection
            var finalEnd = currentItem.endSection

            if (state.isTopHandleDragging) {
                val deltaSection = state.topHandleDragOffsetY / sectionHeightPx
                var proposedStart = currentItem.startSection + deltaSection
                proposedStart = if (is24HourMode) (proposedStart / 0.25f).roundToInt() * 0.25f else proposedStart.roundToInt().toFloat()
                finalStart = proposedStart.coerceIn(0f, (finalEnd - minGap).coerceAtLeast(0f))
            } else if (state.isBottomHandleDragging) {
                val deltaSection = state.bottomHandleDragOffsetY / sectionHeightPx
                var proposedEnd = currentItem.endSection + deltaSection
                proposedEnd = if (is24HourMode) (proposedEnd / 0.25f).roundToInt() * 0.25f else proposedEnd.roundToInt().toFloat()
                finalEnd = proposedEnd.coerceIn(
                    (finalStart + minGap).coerceAtMost(maxGridSections.toFloat()),
                    maxGridSections.toFloat()
                )
            }

            val isTopHandle = state.isTopHandleDragging
            val targetOffsetY = if (isTopHandle) {
                (finalStart - currentItem.startSection) * sectionHeightPx
            } else {
                (finalEnd - currentItem.endSection) * sectionHeightPx
            }
            val fromOffsetY = if (isTopHandle) state.topHandleDragOffsetY else state.bottomHandleDragOffsetY
            snapScope.launch {
                animateSpringSettle { t ->
                    val y = fromOffsetY + (targetOffsetY - fromOffsetY) * t
                    if (isTopHandle) state.topHandleDragOffsetY = y else state.bottomHandleDragOffsetY = y
                }
                if (finalStart != currentItem.startSection || finalEnd != currentItem.endSection) {
                    actions.onCourseTimeAdjusted(currentItem.parentBlock, finalStart, finalEnd)
                }
            }
        }
    )
}

private fun computeCourseItemHeightPx(
    item: ISingleSchedulable,
    isExpanded: Boolean,
    state: ScheduleGridState,
    sectionHeightPx: Float,
    minGapPx: Float
): Int {
    val originalHeightPx = ((item.endSection - item.startSection) * sectionHeightPx).toInt()
    if (!isExpanded) return originalHeightPx
    return when {
        state.isTopHandleDragging || state.topHandleDragOffsetY != 0f ->
            (originalHeightPx - state.topHandleDragOffsetY.roundToInt()).coerceAtLeast(minGapPx.toInt())
        state.isBottomHandleDragging || state.bottomHandleDragOffsetY != 0f ->
            (originalHeightPx + state.bottomHandleDragOffsetY.roundToInt()).coerceAtLeast(minGapPx.toInt())
        else -> originalHeightPx
    }
}

private fun computeCourseItemPosition(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    cellWidth: Int,
    sectionHeightPx: Float,
    minGapPx: Float
): Pair<Int, Int> {
    val isExpanded = state.expandedItem != null && state.expandedItem?.parentBlock === item.parentBlock
    val isMoving = state.activeMoveIntent != null && state.activeMoveIntent?.parentBlock === item.parentBlock
    val originalX = item.columnIndex * cellWidth + (if (isExpanded) 0 else item.subColumnIndex * (cellWidth / item.subColumnCount))
    val originalY = (item.startSection * sectionHeightPx).toInt()

    if (isMoving) {
        val intent = state.activeMoveIntent
        if (intent != null) {
            val intentOriginalX = item.columnIndex * cellWidth
            val intentOriginalY = (intent.initialStartSection * sectionHeightPx).toInt()
            return (intentOriginalX + state.bodyDragOffsetX).toInt() to (intentOriginalY + state.bodyDragOffsetY).toInt()
        }
    } else if (isExpanded && (state.isTopHandleDragging || state.topHandleDragOffsetY != 0f)) {
        val originalHeightPx = ((item.endSection - item.startSection) * sectionHeightPx).toInt()
        val yPosition = if (originalHeightPx - state.topHandleDragOffsetY >= minGapPx) {
            (originalY + state.topHandleDragOffsetY).toInt()
        } else {
            (originalY + (originalHeightPx - minGapPx)).toInt()
        }
        return originalX to yPosition
    }
    return originalX to originalY
}

// ============================================================================
// v3.43.0 新增：主题化按压反馈 + 拖拽落位吸附
// ============================================================================

/**
 * 课程格按压反馈（按主题分档）。
 *
 * - [MotionPressMode.SCALE]（通透）：反馈由 `graphicsLayer` 的缩放 / 抬起承担，此处不绘制；
 * - [MotionPressMode.CONCENTRATION]（柔绘）：从触点向外做**软边径向浓度**——
 *   没有环状外缘、没有中心高光点，边缘缓慢衰减到透明，与"化开"一致；
 * - [MotionPressMode.COLOR_DARKEN]（书卷）：整块底色**均匀加深**，无方向、无扩散，
 *   静态纸面上不会出现"水波"。
 *
 * 两种非缩放档都只影响颜色通道，元素几何完全不动——这是柔绘软投影 / 羽化环与
 * 书卷不透明纸卡描边在按压时保持静止的前提。
 */
private fun Modifier.courseCellPressFeedback(
    pressMode: MotionPressMode,
    pressFraction: Float,
    pressPosition: Offset,
    tint: Color
): Modifier {
    if (pressMode == MotionPressMode.SCALE || pressFraction <= 0.001f) return this
    return this.drawWithContent {
        drawContent()
        when (pressMode) {
            MotionPressMode.CONCENTRATION -> {
                val center = if (pressPosition == Offset.Zero) {
                    Offset(size.width / 2f, size.height / 2f)
                } else {
                    pressPosition
                }
                val radius = maxOf(size.width, size.height) * 1.05f
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to tint.copy(alpha = tint.alpha * pressFraction),
                            0.5f to tint.copy(alpha = tint.alpha * 0.58f * pressFraction),
                            1f to Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }

            MotionPressMode.COLOR_DARKEN -> drawRect(
                color = tint.copy(alpha = tint.alpha * pressFraction)
            )

            MotionPressMode.SCALE -> Unit
        }
    }
}

/**
 * 临界阻尼弹簧补间一个 0→1 进度，逐帧回调。
 *
 * 用于拖拽落位 / 尺寸调整的「吸附」：位移曲线是零过冲的临界阻尼收束，
 * 相比此前的直接赋值（硬跳）有明确的方向感与落定感。
 */
private suspend fun animateSpringSettle(onFrame: (Float) -> Unit) {
    val anim = Animatable(0f)
    anim.animateTo(
        targetValue = 1f,
        animationSpec = spring(
            dampingRatio = 1f,
            stiffness = Spring.StiffnessMediumLow
        )
    ) {
        onFrame(value)
    }
    onFrame(1f)
}
