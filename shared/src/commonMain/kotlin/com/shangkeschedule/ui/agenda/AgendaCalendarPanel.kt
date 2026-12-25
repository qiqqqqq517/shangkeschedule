package com.shangkeschedule.ui.agenda

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.AppPageHeader
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_agenda_collapse_month
import shangkeschedule.shared.generated.resources.a11y_agenda_expand_month
import shangkeschedule.shared.generated.resources.a11y_agenda_next_month
import shangkeschedule.shared.generated.resources.a11y_agenda_next_year
import shangkeschedule.shared.generated.resources.a11y_agenda_prev_month
import shangkeschedule.shared.generated.resources.a11y_agenda_prev_year
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.agenda_back_to_today
import shangkeschedule.shared.generated.resources.agenda_select_month
import shangkeschedule.shared.generated.resources.agenda_year_format
import shangkeschedule.shared.generated.resources.arrow_drop_down_24px
import shangkeschedule.shared.generated.resources.chevron_right_24px
import shangkeschedule.shared.generated.resources.close_24px
import shangkeschedule.shared.generated.resources.item_more_options
import shangkeschedule.shared.generated.resources.month_names
import shangkeschedule.shared.generated.resources.more_vert_24px
import shangkeschedule.shared.generated.resources.nav_schedule
import shangkeschedule.shared.generated.resources.week_days_short_names

/** 日期滚轴一屏可见的天数（取奇数，保证中线唯一）。 */
private const val VISIBLE_DAYS = 7

/**
 * 顶部日期面板：月份行 + 日期滚轴 / 整月日历 + 展开把手。
 */
@Composable
internal fun AgendaDatePanel(
    state: AgendaUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onShiftMonth: (Int) -> Unit,
    onOpenMonthPicker: () -> Unit,
    onGoToToday: () -> Unit
) {
    val tokens = appColors()
    val shapes = appShapes()
    val motion = LocalAppMotion.current
    val monthNames = stringArrayResource(Res.array.month_names)
    val weekShortNames = stringArrayResource(Res.array.week_days_short_names)
    var menuExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val slideOffset = remember { Animatable(0f) }
    val slideEnabled = motion.isEnabled(AnimationGroup.WEEK_PAGER)
    val slideMs = if (slideEnabled) motion.tokens.entranceDurationMs else 0
    val slide: (Int) -> Unit = { direction ->
        scope.launch {
            if (slideMs <= 0) {
                slideOffset.snapTo(0f)
            } else {
                slideOffset.snapTo(direction.toFloat())
                slideOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = slideMs,
                        easing = motion.tokens.entranceEasing
                    )
                )
            }
        }
    }

    val expandMs = if (motion.reduceMotion) 0 else motion.tokens.expandDurationMs
    val threshold = with(LocalDensity.current) { 44.dp.toPx() }
    val currentExpanded by rememberUpdatedState(expanded)
    val shiftMonth by rememberUpdatedState(onShiftMonth)
    val slideBy by rememberUpdatedState(slide)
    val toggleExpanded by rememberUpdatedState(onToggleExpanded)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = slideOffset.value * size.width * 0.45f
                alpha = 1f - 0.35f * abs(slideOffset.value)
            }
            .pointerInput(Unit) {
                var dy = 0f
                var fired = false
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f; fired = false },
                    onDragCancel = { dy = 0f; fired = false },
                    onDragEnd = { dy = 0f; fired = false }
                ) { _, drag ->
                    if (fired) return@detectVerticalDragGestures
                    dy += drag
                    if (abs(dy) > threshold) {
                        fired = true
                        if ((dy > 0f) != currentExpanded) toggleExpanded()
                    }
                }
            }
    ) {
        AppPageHeader(
            bottomGapOverride = 4.dp,
            modifier = Modifier.padding(horizontal = appSpacing().pageHorizontal),
            title = stringResource(Res.string.nav_schedule),
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(shapes.chipSmall)
                            .clickable { onOpenMonthPicker() }
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = monthNames.getOrNull(state.month.month - 1).orEmpty(),
                            fontSize = appType().sectionTitle,
                            fontWeight = appType().titleWeight,
                            color = tokens.textPrimary
                        )
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_drop_down_24px),
                            contentDescription = stringResource(Res.string.agenda_select_month),
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(shapes.capsule)
                            .background(tokens.inputBg)
                            .border(0.5.dp, tokens.divider, shapes.capsule),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .width(34.dp)
                                .clip(shapes.capsule)
                                .clickable { onShiftMonth(-1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.chevron_right_24px),
                                contentDescription = stringResource(Res.string.a11y_agenda_prev_month),
                                tint = tokens.textSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = 180f }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(16.dp)
                                .background(tokens.divider)
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .width(34.dp)
                                .clip(shapes.capsule)
                                .clickable { onShiftMonth(1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.chevron_right_24px),
                                contentDescription = stringResource(Res.string.a11y_agenda_next_month),
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.more_vert_24px),
                            contentDescription = stringResource(Res.string.item_more_options),
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(appIconSize().small)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.agenda_back_to_today)) },
                            onClick = {
                                menuExpanded = false
                                onGoToToday()
                            }
                        )
                    }
                }
            }
        )

        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                val sizeSpec = tween<IntSize>(
                    durationMillis = expandMs,
                    easing = motion.tokens.expandEasing
                )
                val fadeSpec = tween<Float>(durationMillis = expandMs.coerceAtMost(220))
                val enterFade: EnterTransition = fadeIn(animationSpec = fadeSpec)
                val exitFade: ExitTransition = fadeOut(animationSpec = fadeSpec)
                val transform = if (targetState) {
                    expandVertically(
                        animationSpec = sizeSpec,
                        expandFrom = Alignment.Top
                    ) + enterFade togetherWith exitFade
                } else {
                    enterFade togetherWith exitFade
                }
                transform using SizeTransform(clip = false)
            },
            label = "agenda-date-panel",
            modifier = Modifier.padding(horizontal = appSpacing().cardInner)
        ) { showMonthGrid ->
            if (showMonthGrid) {
                AgendaMonthGrid(
                    cells = state.monthCells,
                    firstDayOfWeek = state.firstDayOfWeek,
                    weekShortNames = weekShortNames,
                    onSelectDate = onSelectDate,
                    onShiftMonth = { delta ->
                        shiftMonth(delta)
                        slideBy(delta)
                    }
                )
            } else {
                AgendaDateRail(
                    days = state.stripDays,
                    selectedDate = state.selectedDate,
                    weekShortNames = weekShortNames,
                    onSelectDate = onSelectDate
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clickable { onToggleExpanded() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.arrow_drop_down_24px),
                contentDescription = stringResource(
                    if (expanded) Res.string.a11y_agenda_collapse_month
                    else Res.string.a11y_agenda_expand_month
                ),
                tint = tokens.textSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = if (expanded) 180f else 0f }
            )
        }
    }
}

/** 可滑动浏览 + 点选更换的日期轴（滑动仅对齐浏览，不改变选中日）。 */
@Composable
private fun AgendaDateRail(
    days: List<AgendaDayCell>,
    selectedDate: LocalDate,
    weekShortNames: List<String>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cellWidth = maxWidth / VISIBLE_DAYS
        val edgePadding = (maxWidth - cellWidth) / 2
        val currentDays by rememberUpdatedState(days)
        var firstLayout by remember { mutableStateOf(true) }

        LaunchedEffect(selectedDate) {
            val target = currentDays.indexOfFirst { it.date == selectedDate }
            if (target < 0) return@LaunchedEffect
            if (firstLayout) {
                listState.scrollToItem(target)
                firstLayout = false
            } else {
                listState.animateScrollToItem(target)
            }
        }

        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                if (scrolling) return@collect
                val info = listState.layoutInfo
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                val nearest = info.visibleItemsInfo
                    .minByOrNull { abs(it.offset + it.size / 2f - center) }
                    ?: return@collect
                val delta = (nearest.offset + nearest.size / 2f) - center
                if (abs(delta) > 1f) listState.animateScrollBy(delta)
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = edgePadding)
        ) {
            items(items = days, key = { it.date.toString() }) { cell ->
                AgendaDateRailCell(
                    cell = cell,
                    weekdayLabel = weekShortNames
                        .getOrNull(cell.date.dayOfWeek.isoDayNumber - 1).orEmpty(),
                    width = cellWidth,
                    onClick = { onSelectDate(cell.date) }
                )
            }
        }
    }
}

@Composable
private fun AgendaDateRailCell(
    cell: AgendaDayCell,
    weekdayLabel: String,
    width: Dp,
    onClick: () -> Unit
) {
    val tokens = appColors()
    val shapes = appShapes()
    val highlight = cell.isSelected
    val numberColor = when {
        highlight -> tokens.textOnPrimary
        cell.isToday -> tokens.primary
        !cell.isInMonth -> tokens.textSecondary.copy(alpha = 0.55f)
        else -> tokens.textPrimary
    }
    val labelColor = when {
        highlight -> tokens.textOnPrimary.copy(alpha = 0.85f)
        cell.isInMonth -> tokens.textSecondary
        else -> tokens.textSecondary.copy(alpha = 0.5f)
    }

    Column(
        modifier = Modifier
            .width(width)
            .clip(shapes.chipSmall)
            .background(if (highlight) tokens.primary else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = weekdayLabel, fontSize = appType().timeLabel, color = labelColor)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = cell.date.day.toString(),
            fontSize = 16.sp,
            fontWeight = appType().emphasisWeight,
            color = numberColor
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = cell.lunarLabel,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = labelColor
        )
        Spacer(modifier = Modifier.height(1.dp))
        Box(
            modifier = Modifier
                .size(2.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !cell.hasEvents -> Color.Transparent
                        highlight -> tokens.textOnPrimary
                        else -> tokens.primary
                    }
                )
        )
    }
}

/** 整月日历：星期表头 + 固定 6 行 × 7 列日期格，支持左右滑动翻月。 */
@Composable
private fun AgendaMonthGrid(
    cells: List<AgendaDayCell>,
    firstDayOfWeek: Int,
    weekShortNames: List<String>,
    onSelectDate: (LocalDate) -> Unit,
    onShiftMonth: (Int) -> Unit
) {
    val tokens = appColors()
    val swipeThreshold = with(LocalDensity.current) { 48.dp.toPx() }
    val orderedWeekNames = (0 until 7).map { index ->
        weekShortNames.getOrNull((firstDayOfWeek - 1 + index) % 7).orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var dx = 0f
                var fired = false
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f; fired = false },
                    onDragCancel = { dx = 0f; fired = false },
                    onDragEnd = { dx = 0f; fired = false }
                ) { _, drag ->
                    if (fired) return@detectHorizontalDragGestures
                    dx += drag
                    if (abs(dx) > swipeThreshold) {
                        fired = true
                        onShiftMonth(if (dx < 0f) 1 else -1)
                    }
                }
            }
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            orderedWeekNames.forEach { name ->
                Text(
                    text = name,
                    fontSize = appType().hint,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp)
                )
            }
        }
        cells.chunked(7).forEach { rowCells ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                rowCells.forEach { cell ->
                    AgendaMonthDayCell(cell = cell, onSelectDate = onSelectDate)
                }
            }
        }
    }
}

@Composable
private fun RowScope.AgendaMonthDayCell(
    cell: AgendaDayCell,
    onSelectDate: (LocalDate) -> Unit
) {
    val tokens = appColors()
    val shapes = appShapes()
    val selected = cell.isSelected
    val numberColor = when {
        selected -> tokens.textOnPrimary
        cell.isToday -> tokens.primary
        !cell.isInMonth -> tokens.textSecondary.copy(alpha = 0.55f)
        else -> tokens.textPrimary
    }
    val labelColor = when {
        selected -> tokens.textOnPrimary.copy(alpha = 0.85f)
        cell.isInMonth -> tokens.textSecondary
        else -> tokens.textSecondary.copy(alpha = 0.5f)
    }

    Column(
        modifier = Modifier
            .weight(1f)
            .clip(shapes.chipSmall)
            .background(if (selected) tokens.primary else Color.Transparent)
            .clickable { onSelectDate(cell.date) }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = cell.date.day.toString(),
            fontSize = 15.sp,
            fontWeight = appType().emphasisWeight,
            color = numberColor
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = cell.lunarLabel,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = labelColor
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !cell.hasEvents -> Color.Transparent
                        selected -> tokens.textOnPrimary
                        else -> tokens.primary
                    }
                )
        )
    }
}

/** 月份选择器：年份可前后切换，点选 1–12 月直接跳转。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AgendaMonthPickerSheet(
    currentYear: Int,
    currentMonth: Int,
    today: LocalDate,
    hazeState: HazeState?,
    onDismiss: () -> Unit,
    onSelectMonth: (Int, Int) -> Unit
) {
    val tokens = appColors()
    val type = appType()
    val spacing = appSpacing()
    val monthNames = stringArrayResource(Res.array.month_names)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var year by remember { mutableIntStateOf(currentYear) }

    AppGlassBottomSheet(
        hazeState = hazeState,
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.pageHorizontal)
                .padding(bottom = spacing.sectionGap)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.agenda_select_month),
                    fontSize = type.sectionTitle,
                    fontWeight = appType().emphasisWeight,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.close_24px),
                        contentDescription = stringResource(Res.string.action_cancel),
                        tint = tokens.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { year -= 1 }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.chevron_right_24px),
                        contentDescription = stringResource(Res.string.a11y_agenda_prev_year),
                        tint = tokens.textSecondary,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = 180f }
                    )
                }
                Text(
                    text = stringResource(Res.string.agenda_year_format, year),
                    fontSize = type.pageTitle,
                    fontWeight = appType().emphasisWeight,
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { year += 1 }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.chevron_right_24px),
                        contentDescription = stringResource(Res.string.a11y_agenda_next_year),
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            for (rowIndex in 0 until 4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(appSpacing().sectionTitleGap)
                ) {
                    for (columnIndex in 0 until 3) {
                        val month = rowIndex * 3 + columnIndex + 1
                        AgendaMonthOption(
                            label = monthNames.getOrNull(month - 1).orEmpty(),
                            selected = year == currentYear && month == currentMonth,
                            isCurrentMonth = year == today.year && month == today.month.number,
                            onClick = { onSelectMonth(year, month) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun AgendaMonthOption(
    label: String,
    selected: Boolean,
    isCurrentMonth: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = appColors()
    val shapes = appShapes()
    val container = when {
        selected -> tokens.primary
        isCurrentMonth -> tokens.primarySoft
        else -> tokens.inputBg
    }
    val content = when {
        selected -> tokens.textOnPrimary
        isCurrentMonth -> tokens.primary
        else -> tokens.textPrimary
    }

    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shapes.chip)
            .background(container)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = appType().body,
            fontWeight = if (selected || isCurrentMonth) appType().titleWeight else appType().bodyWeight,
            color = content,
            maxLines = 1
        )
    }
}
