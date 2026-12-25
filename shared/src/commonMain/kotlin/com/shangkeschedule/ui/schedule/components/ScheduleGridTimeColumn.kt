package com.shangkeschedule.ui.schedule.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.time.currentTimeFlow
import com.shangkeschedule.ui.theme.AppTypeGrid
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appScheduleHighlight
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.mistFeatherRim
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val FONT_WEIGHT_BASE = 700f
private const val FONT_WEIGHT_ACTIVE_DELTA = 100f
private const val FONT_WEIGHT_MAX = 1000
private const val TIME_24H_LABEL_OFFSET_Y = -7

/**
 * 课表左侧时间轴/节次轴组件
 */
@Composable
fun TimeColumn(
    style: ScheduleGridStyleComposed,
    timeSlots: List<TimeSlot>,
    maxGridSections: Int,
    is24HourMode: Boolean,
    onTimeSlotClicked: () -> Unit,
    modifier: Modifier,
    lineColor: Color,
    currentSectionIndex: Int = -1,
    textColor: Color,
    subTextColor: Color,
    strokeWidthPx: Float,
    activeDragHour: Int? = null,
    activeDragMinuteStr: String? = null
) {
    // 当前小时按分钟刷新；24H 模式不依赖普通节次的 currentSectionIndex
    val currentHour by produceState(
        initialValue = try {
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour
        } catch (_: Exception) {
            -1
        }
    ) {
        currentTimeFlow().collect { time -> value = time.hour }
    }

    val highlight = appScheduleHighlight()
    val activeSectionBackground = appColors().primarySoft.copy(alpha = highlight.activeSectionAlpha)
    val activeLeftBorderColor = MaterialTheme.colorScheme.primary
    val slotByNumber = remember(timeSlots) { timeSlots.associateBy { it.number } }

    Column(modifier.width(style.timeColumnWidth)) {
        for (index in 0 until maxGridSections) {
            val isCurrentActive = if (is24HourMode) currentHour == index else index + 1 == currentSectionIndex
            TimeColumnSlotCell(
                style = style,
                index = index,
                slot = slotByNumber[index + 1],
                is24HourMode = is24HourMode,
                isCurrentActive = isCurrentActive,
                activeSectionBackground = activeSectionBackground,
                activeLeftBorderColor = activeLeftBorderColor,
                lineColor = lineColor,
                textColor = textColor,
                subTextColor = subTextColor,
                strokeWidthPx = strokeWidthPx,
                activeDragHour = activeDragHour,
                activeDragMinuteStr = activeDragMinuteStr,
                onTimeSlotClicked = onTimeSlotClicked
            )
        }
    }
}

@Composable
private fun TimeColumnSlotCell(
    style: ScheduleGridStyleComposed,
    index: Int,
    slot: TimeSlot?,
    is24HourMode: Boolean,
    isCurrentActive: Boolean,
    activeSectionBackground: Color,
    activeLeftBorderColor: Color,
    lineColor: Color,
    textColor: Color,
    subTextColor: Color,
    strokeWidthPx: Float,
    activeDragHour: Int?,
    activeDragMinuteStr: String?,
    onTimeSlotClicked: () -> Unit
) {
    val highlight = appScheduleHighlight()
    val motion = LocalAppMotion.current
    val highlightFraction by animateFloatAsState(
        targetValue = if (isCurrentActive) 1f else 0f,
        animationSpec = tween(motion.tokens.colorDurationMs, easing = motion.tokens.expandEasing),
        label = "currentSlotHighlight"
    )
    val slotBackground by animateColorAsState(
        targetValue = if (isCurrentActive) activeSectionBackground else Color.Transparent,
        animationSpec = tween(motion.tokens.colorDurationMs, easing = motion.tokens.expandEasing),
        label = "currentSlotBackground"
    )
    val slotHeight = style.sectionHeight
    val cellModifier = Modifier
        .fillMaxWidth()
        .height(slotHeight)
        .clickable { onTimeSlotClicked() }
        .timeColumnCellDecoration(
            highlight = highlight,
            isCurrentActive = isCurrentActive,
            slotBackground = slotBackground,
            activeLeftBorderColor = activeLeftBorderColor,
            highlightFraction = highlightFraction,
            hideGridLines = style.hideGridLines,
            is24HourMode = is24HourMode,
            lineColor = lineColor,
            strokeWidthPx = strokeWidthPx
        )

    Box(
        modifier = cellModifier,
        contentAlignment = if (is24HourMode) Alignment.TopCenter else Alignment.Center
    ) {
        if (is24HourMode && activeDragMinuteStr != null && index == activeDragHour) {
            ActiveDragMinuteBadge(
                minuteStr = activeDragMinuteStr,
                slotHeight = slotHeight,
                textColor = textColor
            )
        }
        TimeSlotLabelContent(
            index = index,
            slot = slot,
            slotHeight = slotHeight,
            is24HourMode = is24HourMode,
            hideSectionTime = style.hideSectionTime,
            highlightFraction = highlightFraction,
            textColor = textColor,
            subTextColor = subTextColor
        )
    }
}

@Composable
private fun Modifier.timeColumnCellDecoration(
    highlight: com.shangkeschedule.ui.theme.AppScheduleHighlightTokens,
    isCurrentActive: Boolean,
    slotBackground: Color,
    activeLeftBorderColor: Color,
    highlightFraction: Float,
    hideGridLines: Boolean,
    is24HourMode: Boolean,
    lineColor: Color,
    strokeWidthPx: Float
): Modifier {
    val roundedMod = if (highlight.useRoundedHighlight && isCurrentActive) {
        Modifier.clip(appShapes().chipSmall)
    } else {
        Modifier
    }
    val innerBarMod = if (highlight.useInnerBar && isCurrentActive) {
        Modifier.drawBehind {
            val barWidth = 3.dp.toPx()
            val gradientColors = listOf(
                activeLeftBorderColor.copy(alpha = highlightFraction),
                Color.Transparent
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = gradientColors,
                    startX = 0f,
                    endX = barWidth
                ),
                topLeft = Offset.Zero,
                size = Size(barWidth, size.height)
            )
        }
    } else {
        Modifier
    }
    val rimMod = if (highlight.featherRim) Modifier.mistFeatherRim(appShapes().chipSmall) else Modifier
    return this
        .then(roundedMod)
        .background(slotBackground)
        .then(innerBarMod)
        .then(rimMod)
        .drawBehind {
            if (!hideGridLines) {
                drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidthPx)
                if (!is24HourMode) {
                    drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidthPx)
                }
            }
        }
}

@Composable
private fun ActiveDragMinuteBadge(
    minuteStr: String,
    slotHeight: Dp,
    textColor: Color
) {
    Box(modifier = Modifier.fillMaxWidth().height(slotHeight), contentAlignment = Alignment.Center) {
        Text(
            text = ":$minuteStr",
            fontSize = if (slotHeight < 32.dp) AppTypeGrid.timeCompact else AppTypeGrid.timeLabel,
            fontWeight = appType().emphasisWeight,
            color = textColor
        )
    }
}

@Composable
private fun TimeSlotLabelContent(
    index: Int,
    slot: TimeSlot?,
    slotHeight: Dp,
    is24HourMode: Boolean,
    hideSectionTime: Boolean,
    highlightFraction: Float,
    textColor: Color,
    subTextColor: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (is24HourMode) Arrangement.Top else Arrangement.Center,
        modifier = Modifier
            .padding(horizontal = 1.dp)
            .then(if (is24HourMode) Modifier.offset(y = TIME_24H_LABEL_OFFSET_Y.dp) else Modifier)
    ) {
        if (is24HourMode) {
            Text(
                text = "${index.toString().padStart(2, '0')}:00",
                fontSize = if (slotHeight < 32.dp) AppTypeGrid.timeCompact else AppTypeGrid.timeLabel,
                fontWeight = appType().captionWeight,
                color = textColor
            )
        } else if (slot != null) {
            val dynamicWeight = (FONT_WEIGHT_BASE + FONT_WEIGHT_ACTIVE_DELTA * highlightFraction)
                .roundToInt()
                .coerceIn(1, FONT_WEIGHT_MAX)
            Text(
                text = slot.alias ?: slot.number.toString(),
                fontSize = if (slotHeight < 32.dp) AppTypeGrid.timeCompact else 13.sp,
                fontWeight = FontWeight(dynamicWeight),
                color = textColor,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = TextStyle(lineHeight = 15.sp)
            )
            if (!hideSectionTime) {
                when {
                    slotHeight >= 52.dp -> {
                        Spacer(Modifier.height(1.dp))
                        TimeText(slot.startTime, subTextColor)
                        TimeText(slot.endTime, subTextColor)
                    }
                    slotHeight >= 38.dp -> {
                        Text(
                            text = "${slot.startTime}-${slot.endTime}",
                            fontSize = 9.sp,
                            color = subTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TimeText(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 9.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(lineHeight = 10.sp)
    )
}
