package com.shangkeschedule.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.ScheduleEvent
import com.shangkeschedule.data.model.NextCardMode
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.rememberStatusFadeAlpha
import com.shangkeschedule.ui.theme.mistFeatherRim
import com.shangkeschedule.ui.theme.mistShadow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.location_on_24px
import shangkeschedule.shared.generated.resources.person_24px
import shangkeschedule.shared.generated.resources.schedule_24px
import shangkeschedule.shared.generated.resources.today_countdown_hours_format
import shangkeschedule.shared.generated.resources.today_countdown_hours_minutes_format

private val GlassHeroRimLight = Color(0x28FFFFFF)
private val GlassHeroDotLight = Color(0xE6FFFFFF)
private val SoftHeroStartDark = Color(0xFF1B342D)
private val SoftHeroEndDark = Color(0xFF2F2420)
private val SoftHeroStartLight = Color(0xFFDEF0EA)
private val SoftHeroEndLight = Color(0xFFF9EAE3)
private val PaperHeroStartDark = Color(0xFF2C1D19)
private val SoftHeroDotDark = Color(0xFFE6A698)
private val SoftHeroDotLight = Color(0xFFB06154)
private val GlassHeroDarkBorder = Color(0x24FFFFFF)
private const val MINUTES_PER_HOUR = 60

/** 下节课卡要展示的内容（v3.47.0）。 */
internal sealed interface NextCardSlot {
    data class Course(val model: CourseDisplayModel, val isTomorrow: Boolean) : NextCardSlot
    data class Event(val event: ScheduleEvent) : NextCardSlot
    data object Ended : NextCardSlot
    data object None : NextCardSlot
}

/** 下节课卡渲染数据（三套主题共用）。 */
internal data class NextCardData(
    val label: String,
    val title: String,
    val location: String?,
    val teacher: String?,
    val timeRange: String,
    val minutesUntil: Int?,
    val faded: Boolean = false
)

internal fun parseTimeOrNull(text: String?): LocalTime? =
    text?.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

/** 统一解析「下节课卡」应展示的内容。 */
internal fun resolveNextCardSlot(
    state: TodayUiState.Success,
    now: LocalTime,
    mode: NextCardMode
): NextCardSlot {
    val ongoing = state.courses.firstOrNull { m ->
        val s = parseTimeOrNull(m.startTime)
        val e = parseTimeOrNull(m.endTime)
        s != null && e != null && s <= now && now < e
    }
    val upcoming = state.courses.firstOrNull { m ->
        val s = parseTimeOrNull(m.startTime)
        s != null && s > now
    }
    (ongoing ?: upcoming)?.let { return NextCardSlot.Course(it, isTomorrow = false) }

    when (mode) {
        NextCardMode.HIDE -> return NextCardSlot.None
        NextCardMode.TODAY_ENDED -> return NextCardSlot.Ended
        NextCardMode.AUTO_NEXT -> Unit
    }
    val todayStr = state.today.toString()
    val tomorrowStr = state.today.plus(1, DateTimeUnit.DAY).toString()
    fun keyOf(date: String, time: String?): Pair<String, Int> =
        date to (parseTimeOrNull(time)?.toSecondOfDay() ?: Int.MAX_VALUE)

    val nextEvent = state.upcomingEvents
        .asSequence()
        .filter { !it.done }
        .filter { !it.isAllDay }
        .filter { ev ->
            val s = parseTimeOrNull(ev.startTime) ?: return@filter false
            ev.date > todayStr || (ev.date == todayStr && s > now)
        }
        .minWithOrNull(
            compareBy({ it.date }, { parseTimeOrNull(it.startTime)?.toSecondOfDay() ?: Int.MAX_VALUE })
        )
    val tomorrowFirst = state.tomorrowCourses.firstOrNull()

    val eventKey = nextEvent?.let { keyOf(it.date, it.startTime) }
    val courseKey = tomorrowFirst?.let { keyOf(tomorrowStr, it.startTime) }
    val eventSooner = when {
        eventKey == null -> false
        courseKey == null -> true
        else -> eventKey.first < courseKey.first ||
            (eventKey.first == courseKey.first && eventKey.second <= courseKey.second)
    }
    if (eventSooner && nextEvent != null) return NextCardSlot.Event(nextEvent)
    if (tomorrowFirst != null) return NextCardSlot.Course(tomorrowFirst, isTomorrow = true)
    return NextCardSlot.None
}

internal fun eventCardData(event: ScheduleEvent, today: LocalDate, now: LocalTime, label: String): NextCardData {
    val isToday = event.date == today.toString()
    val start = event.startTime?.takeIf { it.isNotBlank() }
    val end = event.endTime?.takeIf { it.isNotBlank() }
    val range = if (isToday) {
        listOfNotNull(start, end).joinToString(" - ")
    } else {
        listOfNotNull(event.date.takeIf { it.length >= 10 }?.substring(5)?.replace('-', '/'), start)
            .joinToString(" ")
    }
    val minutes = if (isToday) {
        start?.let { parseTimeOrNull(it) }?.let { (it.toSecondOfDay() - now.toSecondOfDay()) / 60 }
    } else {
        null
    }
    return NextCardData(
        label = label,
        title = event.title,
        location = event.location?.takeIf { it.isNotBlank() },
        teacher = null,
        timeRange = range,
        minutesUntil = minutes
    )
}

internal fun endedCardData(message: String): NextCardData = NextCardData(
    label = "",
    title = message,
    location = null,
    teacher = null,
    timeRange = "",
    minutesUntil = null,
    faded = true
)

@Composable
internal fun TodayNextClassCard(
    data: NextCardData,
    isDark: Boolean,
    onClick: (() -> Unit)? = null,
    style: TodayCardStyle
) {
    val isDarkTheme = LocalIsDarkTheme.current
    val colors = appColors()
    val isGlassHero = style.material == TodayCardMaterial.GLASS
    val isSoftHero = style.material == TodayCardMaterial.SOFT
    val isPaperHero = style.material == TodayCardMaterial.PAPER
    val nextPalette = if (isDarkTheme) style.nextCardDark else null
    val labelColor = when {
        isGlassHero -> Color(0xEBFFFFFF)
        isSoftHero -> colors.textSecondary
        else -> nextPalette?.meta ?: colors.textSecondary
    }
    val nameColor = when {
        isGlassHero -> Color.White
        isSoftHero -> colors.textPrimary
        else -> nextPalette?.title ?: colors.textPrimary
    }
    val badgeBg = when {
        isGlassHero -> Color(0x2EFFFFFF)
        isSoftHero -> colors.cardBgElevated.copy(alpha = if (isDarkTheme) 0.78f else 0.88f)
        else -> colors.primarySoft
    }
    val badgeFg = when {
        isGlassHero -> Color.White
        isPaperHero -> colors.primary
        else -> colors.textPrimary
    }
    val gradient = when {
        isGlassHero -> listOf(colors.gradientStart, colors.gradientEnd)
        isSoftHero -> if (isDarkTheme) {
            listOf(SoftHeroStartDark, SoftHeroEndDark)
        } else {
            listOf(SoftHeroStartLight, SoftHeroEndLight)
        }
        else -> if (isDarkTheme) {
            listOf(PaperHeroStartDark, colors.cardBg)
        } else {
            listOf(colors.cardBgElevated, colors.cardBg)
        }
    }
    val border = when {
        isGlassHero -> if (isDarkTheme) GlassHeroDarkBorder else Color.Transparent
        isSoftHero -> Color.Transparent
        else -> if (isDarkTheme) colors.primary.copy(alpha = 0.28f) else colors.divider
    }
    val dotColor = when {
        // 用柔和白点而非青绿色，避免「下一节课」被误读为「进行中」。
        isGlassHero -> GlassHeroDotLight
        isSoftHero -> if (isDarkTheme) SoftHeroDotDark else SoftHeroDotLight
        else -> colors.primary
    }
    val shape = appShapes().heroCard
    val minutesUntil = data.minutesUntil
    val nextCardAlpha by rememberStatusFadeAlpha(data.faded, 0.62f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer { alpha = nextCardAlpha }
            .then(
                if (isSoftHero) Modifier.mistShadow(shape = shape, elevation = 10.dp)
                else Modifier
            )
            .clip(shape)
            .background(Brush.linearGradient(gradient))
            .then(
                when {
                    isSoftHero -> Modifier.mistFeatherRim(shape)
                    isGlassHero -> Modifier.border(
                        width = 0.5.dp,
                        color = if (isDarkTheme) border else GlassHeroRimLight,
                        shape = shape
                    )
                    else -> Modifier.border(0.75.dp, border, shape)
                }
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        if (isPaperHero) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp, top = 16.dp, bottom = 16.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primary)
            )
        }
        val stackForLargeFont = LocalDensity.current.fontScale >= 1.5f
        val heroContentPadding = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isPaperHero) 22.dp else 18.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 16.dp
            )
        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Column(modifier = contentModifier) {
                Row(
                    modifier = when {
                        isGlassHero -> Modifier
                            .clip(CircleShape)
                            .background(Color(0x29FFFFFF))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                        isSoftHero -> Modifier
                            .clip(CircleShape)
                            .background(colors.cardBgElevated.copy(alpha = if (isDarkTheme) 0.55f else 0.72f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                        else -> Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.primarySoft)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(if (isPaperHero) RoundedCornerShape(1.dp) else CircleShape)
                            .background(dotColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = data.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = appType().titleWeight,
                            letterSpacing = 0.08.em,
                            lineHeight = 12.sp
                        ),
                        color = if (isPaperHero) colors.primary else labelColor
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = appType().emphasisWeight,
                        lineHeight = 24.sp,
                        letterSpacing = (-0.01).em
                    ),
                    color = nameColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaLine = listOfNotNull(data.location, data.teacher).joinToString(" · ")
                if (metaLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TodayMetaRow(
                        icon = if (data.location != null) Res.drawable.location_on_24px else Res.drawable.person_24px,
                        text = metaLine,
                        tint = labelColor
                    )
                }
            }
        }
        val trailingContent: @Composable (Alignment.Horizontal) -> Unit = { alignment ->
            Column(
                horizontalAlignment = alignment,
                verticalArrangement = Arrangement.Center
            ) {
                if (data.timeRange.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.schedule_24px),
                            contentDescription = null,
                            modifier = Modifier.size(appIconSize().small),
                            tint = badgeFg
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = data.timeRange,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = appType().emphasisWeight,
                                lineHeight = 16.sp,
                                fontFeatureSettings = appType().timeFeature
                            ),
                            color = badgeFg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                if (minutesUntil != null && minutesUntil > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    if (minutesUntil >= MINUTES_PER_HOUR) {
                        val hours = minutesUntil / MINUTES_PER_HOUR
                        val remMinutes = minutesUntil % MINUTES_PER_HOUR
                        val rawCountdown = if (remMinutes == 0) {
                            stringResource(Res.string.today_countdown_hours_format, hours)
                        } else {
                            stringResource(Res.string.today_countdown_hours_minutes_format, hours, remMinutes)
                        }
                        val styledCountdown = buildAnnotatedString {
                            val digitStyle = SpanStyle(
                                fontSize = 18.sp,
                                fontWeight = appType().emphasisWeight,
                                color = nameColor,
                                fontFeatureSettings = appType().timeFeature
                            )
                            val labelStyle = SpanStyle(
                                fontSize = 11.sp,
                                fontWeight = appType().captionWeight,
                                color = labelColor
                            )
                            var idx = 0
                            while (idx < rawCountdown.length) {
                                val start = idx
                                val isDigit = rawCountdown[idx].isDigit()
                                while (idx < rawCountdown.length && rawCountdown[idx].isDigit() == isDigit) {
                                    idx++
                                }
                                withStyle(if (isDigit) digitStyle else labelStyle) {
                                    append(rawCountdown.substring(start, idx))
                                }
                            }
                        }
                        Text(
                            text = styledCountdown,
                            style = MaterialTheme.typography.labelMedium.copy(
                                lineHeight = 20.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = minutesUntil.toString(),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 22.sp,
                                    fontWeight = appType().emphasisWeight,
                                    lineHeight = 22.sp,
                                    letterSpacing = (-0.02).em
                                ),
                                color = nameColor
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(style.countdownLabel),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = appType().captionWeight,
                                    lineHeight = 13.sp
                                ),
                                color = labelColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }
                }
            }
        }
        if (stackForLargeFont) {
            Column(
                modifier = heroContentPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                mainContent(Modifier.fillMaxWidth())
                trailingContent(Alignment.Start)
            }
        } else {
            Row(
                modifier = heroContentPadding,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                mainContent(Modifier.weight(1f))
                trailingContent(Alignment.End)
            }
        }
    }
}
