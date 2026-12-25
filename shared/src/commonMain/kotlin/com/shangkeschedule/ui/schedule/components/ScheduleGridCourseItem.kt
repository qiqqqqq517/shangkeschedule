package com.shangkeschedule.ui.schedule.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_course_location_fmt
import shangkeschedule.shared.generated.resources.a11y_course_not_this_week
import shangkeschedule.shared.generated.resources.a11y_course_sections_fmt
import shangkeschedule.shared.generated.resources.a11y_course_teacher_fmt
import shangkeschedule.shared.generated.resources.a11y_list_separator
import kotlin.math.roundToInt

private const val EDGE_FLOAT_THRESHOLD_DP = -6.18f
private const val Z_INDEX_EXPANDED = 2f
private const val Z_INDEX_NORMAL = 1f
private const val Z_INDEX_DEMOTED = 0f

@Composable
internal fun buildCourseBlockA11yDescription(item: ISingleSchedulable): String {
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
internal fun ScheduleGridCourseItem(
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
    val isExpanded = state.expandedItem?.parentBlock === item.parentBlock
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
    val cellPressTint = resolveCoursePressTint(pressMode, LocalIsDarkTheme.current, appColors().primary)
    val entranceFraction by rememberCourseEntranceFraction(item = item, blockIndex = blockIndex)
    val blockA11yDescription = buildCourseBlockA11yDescription(item)
    val blockZIndex = when {
        isExpanded -> Z_INDEX_EXPANDED
        !item.parentBlock.isVisualDemoted -> Z_INDEX_NORMAL
        else -> Z_INDEX_DEMOTED
    }

    val itemModifier = Modifier
        .padding(style.courseBlockOuterPadding)
        .courseCellMotionLayer(pressMode, cellPressFraction, entranceFraction, cellMotion)
        .courseCellPressFeedback(
            pressMode = pressMode,
            pressFraction = if (pressFeedbackEnabled) cellPressFraction else 0f,
            pressPosition = cellPressPosition,
            tint = cellPressTint
        )
        .zIndex(blockZIndex)
        .courseBlockSemantics(blockA11yDescription, isExpanded, isReadOnlyBlock, item, state, actions)
        .courseBlockTapGesture(
            isExpanded = isExpanded,
            isReadOnlyBlock = isReadOnlyBlock,
            item = item,
            state = state,
            actions = actions,
            onLongPressHaptic = onLongPressHaptic,
            onPressStart = { offset ->
                cellPressPosition = offset
                cellPressed = true
            },
            onPressEnd = { cellPressed = false }
        )

    Box(modifier = itemModifier) {
        val canEdit = isExpanded && !item.parentBlock.isVisualDemoted
        CourseBlock(
            courseWrapper = item.courseWrapper,
            isVisualDemoted = item.parentBlock.isVisualDemoted,
            style = style,
            timeSlots = viewState.timeSlots,
            isFloating = isExpanded,
            forceTimeText = item.parentBlock.displayTimeRange,
            knownWidth = knownBlockWidth,
            knownHeight = knownBlockHeight,
            modifier = if (canEdit) {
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

        if (canEdit && state.activeMoveIntent == null) {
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

private fun Modifier.courseBlockSemantics(
    description: String,
    isExpanded: Boolean,
    isReadOnlyBlock: Boolean,
    item: ISingleSchedulable,
    state: ScheduleGridState,
    actions: ScheduleGridActions
): Modifier = semantics(mergeDescendants = true) {
    contentDescription = description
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

private fun Modifier.courseBlockTapGesture(
    isExpanded: Boolean,
    isReadOnlyBlock: Boolean,
    item: ISingleSchedulable,
    state: ScheduleGridState,
    actions: ScheduleGridActions,
    onLongPressHaptic: () -> Unit,
    onPressStart: (Offset) -> Unit,
    onPressEnd: () -> Unit
): Modifier = if (!isExpanded) {
    pointerInput(item) {
        detectTapGestures(
            onPress = { offset ->
                onPressStart(offset)
                try {
                    awaitRelease()
                } finally {
                    onPressEnd()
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
    pointerInput(item) {
        detectTapGestures(
            onTap = {
                state.expandedItem = null
                actions.onHoldStateChanged(false)
            }
        )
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
            finishCourseBodyDrag(
                item = item,
                state = state,
                actions = actions,
                displayDaysCount = displayDaysCount,
                firstDayOfWeek = firstDayOfWeek,
                is24HourMode = is24HourMode,
                maxGridSections = maxGridSections,
                sectionHeightPx = sectionHeightPx,
                density = density
            )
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

private fun finishCourseBodyDrag(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    actions: ScheduleGridActions,
    displayDaysCount: Int,
    firstDayOfWeek: Int,
    is24HourMode: Boolean,
    maxGridSections: Int,
    sectionHeightPx: Float,
    density: Density
) {
    val intent = state.activeMoveIntent ?: return
    if (state.gridWidthPx <= 0f) return

    val cellWidth = state.gridWidthPx / displayDaysCount
    val initialX = item.columnIndex * cellWidth + (item.subColumnIndex * (cellWidth / item.subColumnCount))
    val currentAbsoluteX = initialX + state.bodyDragOffsetX
    val blockWidth = cellWidth / item.subColumnCount
    val strictThresholdPx = with(density) { EDGE_FLOAT_THRESHOLD_DP.dp.toPx() }
    val touchLeftEdge = currentAbsoluteX <= strictThresholdPx
    val touchRightEdge = (currentAbsoluteX + blockWidth) >= (state.gridWidthPx - strictThresholdPx)

    if (touchLeftEdge || touchRightEdge) {
        actions.onInitiateFloatingMode(intent.parentBlock)
    } else {
        val deltaCols = (state.bodyDragOffsetX / cellWidth).roundToInt()
        val targetDisplayIdx = (item.columnIndex + deltaCols).coerceIn(0, displayDaysCount - 1)
        val targetDay = mapDisplayIndexToDay(targetDisplayIdx, firstDayOfWeek)
        val rawStart = intent.initialStartSection + (state.bodyDragOffsetY / sectionHeightPx)
        val targetStart = snapToGridStep(rawStart, is24HourMode)
            .coerceIn(0f, maxGridSections - intent.duration)
        val targetEnd = targetStart + intent.duration
        state.bodyDragOffsetX = targetDisplayIdx * cellWidth - initialX
        state.bodyDragOffsetY = (targetStart - intent.initialStartSection) * sectionHeightPx
        actions.onCourseMovedWithinGrid(intent.parentBlock, targetDay, targetStart, targetEnd)
    }
    state.resetAllStates()
    actions.onHoldStateChanged(false)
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
            state.isTopHandleDragging = isTop
            state.isBottomHandleDragging = !isTop
            if (isTop) state.topHandleDragOffsetY = 0f else state.bottomHandleDragOffsetY = 0f
        },
        onDragging = { deltaY ->
            updateResizeHandleOffset(item, state, is24HourMode, sectionHeightPx, deltaY)
        },
        onDragEnd = {
            finishResizeHandleDrag(state, actions, is24HourMode, maxGridSections, sectionHeightPx, snapScope)
        }
    )
}

private fun updateResizeHandleOffset(
    item: ISingleSchedulable,
    state: ScheduleGridState,
    is24HourMode: Boolean,
    sectionHeightPx: Float,
    deltaY: Float
) {
    val minGap = if (is24HourMode) SECTION_SNAP_STEP_24H else 1f
    val maxSpanPx = ((item.endSection - item.startSection) - minGap) * sectionHeightPx
    if (state.isTopHandleDragging) {
        val tentativeOffsetY = state.topHandleDragOffsetY + deltaY
        val exceedsLimit = if (is24HourMode) {
            item.startSection + (tentativeOffsetY / sectionHeightPx) > item.endSection - minGap
        } else {
            tentativeOffsetY > maxSpanPx
        }
        state.topHandleDragOffsetY = if (exceedsLimit) maxSpanPx else tentativeOffsetY
    } else if (state.isBottomHandleDragging) {
        val maxAllowedDragUpY = -maxSpanPx
        val tentativeOffsetY = state.bottomHandleDragOffsetY + deltaY
        val exceedsLimit = if (is24HourMode) {
            item.endSection + (tentativeOffsetY / sectionHeightPx) < item.startSection + minGap
        } else {
            tentativeOffsetY < maxAllowedDragUpY
        }
        state.bottomHandleDragOffsetY = if (exceedsLimit) maxAllowedDragUpY else tentativeOffsetY
    }
}

private fun finishResizeHandleDrag(
    state: ScheduleGridState,
    actions: ScheduleGridActions,
    is24HourMode: Boolean,
    maxGridSections: Int,
    sectionHeightPx: Float,
    snapScope: CoroutineScope
) {
    val currentItem = state.expandedItem ?: return
    val minGap = if (is24HourMode) SECTION_SNAP_STEP_24H else 1f
    val isTopHandle = state.isTopHandleDragging
    var finalStart = currentItem.startSection
    var finalEnd = currentItem.endSection

    if (isTopHandle) {
        val proposed = snapToGridStep(
            currentItem.startSection + state.topHandleDragOffsetY / sectionHeightPx,
            is24HourMode
        )
        finalStart = proposed.coerceIn(0f, (finalEnd - minGap).coerceAtLeast(0f))
    } else if (state.isBottomHandleDragging) {
        val proposed = snapToGridStep(
            currentItem.endSection + state.bottomHandleDragOffsetY / sectionHeightPx,
            is24HourMode
        )
        finalEnd = proposed.coerceIn(
            (finalStart + minGap).coerceAtMost(maxGridSections.toFloat()),
            maxGridSections.toFloat()
        )
    }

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
