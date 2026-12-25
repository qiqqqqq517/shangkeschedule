package com.shangkeschedule.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.ui.schedule.components.resolveCourseBlockColors
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.CourseBlockPalette
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.MotionPressMode
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.softFeatherRim
import com.shangkeschedule.ui.theme.softShadow
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.label_value_separator
import shangkeschedule.shared.generated.resources.location_on_24px
import shangkeschedule.shared.generated.resources.person_24px

internal const val TODAY_EMPTY_TIME_PLACEHOLDER = "--:--"
internal val TodayTomorrowAccentWidth = 4.dp

/** 课程时间区间文本（三主题统一）：优先自定义时间，否则用节次时间。 */
internal fun todayTimeRange(model: CourseDisplayModel): String {
    val start = model.startTime?.takeIf { it.isNotBlank() }
    val end = model.endTime?.takeIf { it.isNotBlank() }
    return when {
        start != null && end != null -> "$start - $end"
        start != null -> start
        end != null -> end
        else -> TODAY_EMPTY_TIME_PLACEHOLDER
    }
}

/** 距开课分钟数（已开课为负值）；无法解析时为 null。 */
internal fun todayMinutesUntil(model: CourseDisplayModel, now: LocalTime): Int? {
    val startText = model.startTime?.takeIf { it.isNotBlank() } ?: return null
    return try {
        val start = LocalTime.parse(startText)
        (start.toSecondOfDay() - now.toSecondOfDay()) / 60
    } catch (_: Exception) {
        null
    }
}

internal fun todaySectionCount(model: CourseDisplayModel): Int {
    val start = model.course.startSection
    val end = model.course.endSection
    return if (start != null && end != null) (end - start + 1).coerceAtLeast(1) else 1
}

internal fun todayIsCourseFinished(model: CourseDisplayModel, now: LocalTime): Boolean {
    val endText = model.endTime?.takeIf { it.isNotBlank() } ?: return false
    return try {
        LocalTime.parse(endText) < now
    } catch (_: Exception) {
        false
    }
}

internal fun todayIsCourseOngoing(model: CourseDisplayModel, now: LocalTime): Boolean {
    val startText = model.startTime?.takeIf { it.isNotBlank() } ?: return false
    val endText = model.endTime?.takeIf { it.isNotBlank() } ?: return false
    return try {
        val start = LocalTime.parse(startText)
        val end = LocalTime.parse(endText)
        now >= start && now < end
    } catch (_: Exception) {
        false
    }
}

internal fun todayAccentColor(
    model: CourseDisplayModel,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    palette: CourseBlockPalette
): Color {
    val colorPair = gridStyle.courseColorMaps.getOrNull(model.course.colorInt)
        ?: gridStyle.courseColorMaps.firstOrNull()
        ?: ScheduleGridStyle.DEFAULT_COLOR_MAPS.firstOrNull()
    return resolveCourseBlockColors(
        palette = palette,
        isDarkTheme = isDark,
        colorPair = colorPair,
        blockAlpha = 1f,
        fallbackContent = Color.Unspecified
    ).accent
}

/** 周次胶囊：页头副标题行左侧的标签。 */
@Composable
internal fun TodayWeekPill(label: String) {
    val colors = appColors()
    val type = appType()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.primarySoft)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = type.caption,
                fontWeight = type.captionWeight,
                letterSpacing = 0.02.em,
                lineHeight = 16.sp
            ),
            color = colors.primary,
            maxLines = 1
        )
    }
}

/** 分区标题行。 */
@Composable
internal fun TodaySectionLabelRow(
    label: String,
    trailing: String?,
    fillWidth: Boolean = true,
    labelFont: FontFamily
) {
    val colors = appColors()
    Row(
        modifier = (if (fillWidth) Modifier.fillMaxWidth() else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label.uppercase(),
            style = TextStyle(
                fontFamily = labelFont,
                fontSize = 12.sp,
                fontWeight = appType().titleWeight,
                letterSpacing = 0.14.em,
                lineHeight = 16.sp
            ),
            color = colors.textSecondary
        )
        if (trailing != null) {
            if (fillWidth) Spacer(modifier = Modifier.weight(1f))
            else Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = appType().captionWeight,
                    lineHeight = 16.sp
                ),
                color = colors.textSecondary
            )
        }
    }
}

/** 时间轴标题。 */
@Composable
internal fun TodayTimelineHeader(title: String, count: String) {
    val colors = appColors()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = appType().titleWeight,
                letterSpacing = 0.02.em,
                lineHeight = 17.sp
            ),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = count,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 12.sp,
                fontWeight = appType().captionWeight,
                lineHeight = 16.sp
            ),
            color = colors.textSecondary.copy(alpha = 0.72f)
        )
    }
}

internal data class TodayCardMotion(
    val interactionSource: MutableInteractionSource,
    val alpha: Float,
    val scale: Float,
    val translationYPx: Float
)

@Composable
internal fun rememberTodayCardMotion(index: Int, isFinished: Boolean): TodayCardMotion {
    val motion = LocalAppMotion.current
    val tokens = motion.tokens

    val entranceEnabled = motion.isEnabled(AnimationGroup.PAGE_ENTRANCE) && tokens.entranceDurationMs > 0
    var entered by rememberSaveable { mutableStateOf(!entranceEnabled) }
    val staggerMs = if (entranceEnabled) {
        (index * tokens.entranceStaggerMs).coerceAtMost(tokens.entranceStaggerCapMs)
    } else {
        0
    }
    LaunchedEffect(entranceEnabled) {
        if (!entered) {
            delay(staggerMs.toLong())
            entered = true
        }
    }
    val entrance by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(tokens.entranceDurationMs, easing = tokens.entranceEasing),
        label = "todayCardEntrance"
    )
    val entranceFactor = if (entranceEnabled) entrance else 1f

    val finishedAlpha by animateFloatAsState(
        targetValue = if (isFinished) TODAY_FINISHED_COURSE_CONTENT_ALPHA else 1f,
        animationSpec = tween(tokens.statusFadeMs, easing = tokens.entranceEasing),
        label = "todayCardStatusFade"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressTarget = if (pressed && motion.profile.pressMode == MotionPressMode.SCALE) {
        tokens.cellPressScale
    } else {
        1f
    }
    val pressScale by animateFloatAsState(
        targetValue = pressTarget,
        animationSpec = tokens.cellPressSpec,
        label = "todayCardPressScale"
    )

    val initialAlpha = tokens.entranceInitialAlpha
    val translationPx = with(LocalDensity.current) {
        (tokens.entranceSlideDp * (1f - entranceFactor)).toPx()
    }
    return TodayCardMotion(
        interactionSource = interactionSource,
        alpha = finishedAlpha * (initialAlpha + (1f - initialAlpha) * entranceFactor),
        scale = pressScale,
        translationYPx = translationPx
    )
}

/** 时间轴条目：左时间列 56dp + 圆点连线 + 右侧课程卡。 */
@Composable
internal fun TodayTimelineItem(
    model: CourseDisplayModel,
    index: Int,
    isLast: Boolean,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    now: LocalTime,
    onClick: () -> Unit,
    style: TodayCardStyle
) {
    val colors = appColors()
    val palette = if (index % 2 == 1) style.palettePeach else style.palettePlain
    val isFinished = todayIsCourseFinished(model, now)
    val isCurrent = !isFinished && todayIsCourseOngoing(model, now)
    val startTime = model.startTime?.takeIf { it.isNotBlank() }
        ?: todayTimeRange(model).substringBefore(" - ")

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
    ) {
        Box(modifier = Modifier.widthIn(min = 56.dp, max = 104.dp).fillMaxHeight()) {
            Text(
                text = startTime,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = appType().titleWeight,
                    lineHeight = 17.sp,
                    fontFeatureSettings = appType().timeFeature
                ),
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = 30.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(colors.divider)
                )
            }
            val dotMotion = LocalAppMotion.current
            val dotColor by animateColorAsState(
                targetValue = if (isCurrent) palette.dot else colors.pageBg,
                animationSpec = tween(
                    dotMotion.tokens.colorDurationMs,
                    easing = dotMotion.tokens.entranceEasing
                ),
                label = "currentDotColor"
            )
            val dotPulseState: State<Float>? = if (isCurrent && !dotMotion.reduceMotion) {
                rememberInfiniteTransition(label = "currentDotPulse").animateFloat(
                    initialValue = 1f,
                    targetValue = 0.55f,
                    animationSpec = infiniteRepeatable(
                        tween(dotMotion.tokens.pulseDurationMs.coerceAtLeast(1)),
                        RepeatMode.Reverse
                    ),
                    label = "currentDotPulseAlpha"
                )
            } else {
                null
            }
            val nodeShape = when (style.material) {
                TodayCardMaterial.PAPER -> RoundedCornerShape(2.dp)
                else -> CircleShape
            }
            val nodeSize = when (style.material) {
                TodayCardMaterial.SOFT -> 12.dp
                TodayCardMaterial.PAPER -> 8.dp
                TodayCardMaterial.GLASS -> 10.dp
            }
            val nodeOffsetX = when (style.material) {
                TodayCardMaterial.SOFT -> 11.dp
                TodayCardMaterial.PAPER -> 9.dp
                TodayCardMaterial.GLASS -> 10.dp
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = nodeOffsetX, y = 18.dp)
                    .graphicsLayer {
                        alpha = dotPulseState?.value ?: 1f
                        if (style.material == TodayCardMaterial.PAPER) {
                            rotationZ = 45f
                        }
                    }
                    .size(nodeSize)
                    .clip(nodeShape)
                    .background(dotColor)
                    .border(
                        width = if (style.material == TodayCardMaterial.PAPER) 1.5.dp else 1.dp,
                        color = palette.dot,
                        shape = nodeShape
                    )
            )
        }

        TodayTimelineCard(
            model = model,
            index = index,
            palette = palette,
            gridStyle = gridStyle,
            isFinished = isFinished,
            isCurrent = isCurrent,
            onClick = onClick,
            style = style,
            modifier = Modifier.weight(1f)
        )
    }
}

/** 时间轴课程卡：圆角统一读 appShapes().heroCard。 */
@Composable
internal fun TodayTimelineCard(
    model: CourseDisplayModel,
    index: Int,
    palette: TodayTimelinePalette,
    gridStyle: ScheduleGridStyle,
    isFinished: Boolean,
    isCurrent: Boolean = false,
    onClick: () -> Unit,
    style: TodayCardStyle,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    val shape = appShapes().heroCard
    val sectionCount = todaySectionCount(model)
    val cardMotion = rememberTodayCardMotion(index, isFinished)
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val titleTextStyle = MaterialTheme.typography.titleSmall.copy(
        fontSize = 16.sp,
        fontWeight = appType().titleWeight,
        lineHeight = 20.sp
    )
    val titleHeight = with(density) {
        maxOf(42.sp.toDp(), textMeasurer.measure("Ag课程\nAg课程", titleTextStyle).size.height.toDp())
    }
    val metaTextStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 12.sp, fontWeight = appType().captionWeight, lineHeight = 16.sp
    )
    val metaHeight = with(density) {
        maxOf(appIconSize().small, 18.sp.toDp(), textMeasurer.measure("Ag课程", metaTextStyle).size.height.toDp())
    }
    val factTextStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 11.5.sp, fontWeight = appType().captionWeight, lineHeight = 15.sp
    )
    val factHeight = with(density) {
        maxOf(17.sp.toDp(), textMeasurer.measure("Ag课程", factTextStyle).size.height.toDp())
    }
    val cardHeight = with(density) {
        (titleHeight.roundToPx() + metaHeight.roundToPx() * 2 +
            factHeight.roundToPx() + 42.dp.roundToPx()).toDp()
    }
    Box(
        modifier = modifier
            .height(cardHeight)
            .graphicsLayer(
                alpha = cardMotion.alpha,
                scaleX = cardMotion.scale,
                scaleY = cardMotion.scale,
                translationY = cardMotion.translationYPx
            )
            .then(
                when (style.material) {
                    TodayCardMaterial.SOFT -> Modifier.softShadow(shape = shape, elevation = 8.dp)
                    else -> Modifier
                }
            )
            .clip(shape)
            .background(
                if (style.material == TodayCardMaterial.GLASS && isCurrent) {
                    if (LocalIsDarkTheme.current) Color(0xFF162033) else Color(0xFFF8FAFF)
                } else {
                    colors.cardBg
                }
            )
            .then(
                when (style.material) {
                    TodayCardMaterial.SOFT -> Modifier.softFeatherRim(shape)
                    TodayCardMaterial.GLASS -> Modifier.border(
                        width = 0.5.dp,
                        color = if (isCurrent) colors.primary.copy(alpha = 0.28f) else colors.divider,
                        shape = shape
                    )
                    TodayCardMaterial.PAPER -> Modifier.border(
                        width = 1.dp,
                        color = if (isCurrent) colors.primary.copy(alpha = 0.55f) else colors.divider,
                        shape = shape
                    )
                }
            )
            .clickable(
                interactionSource = cardMotion.interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(
                    when (style.material) {
                        TodayCardMaterial.SOFT -> 4.dp
                        TodayCardMaterial.PAPER -> 3.dp
                        TodayCardMaterial.GLASS -> 3.dp
                    }
                )
                .height(
                    when (style.material) {
                        TodayCardMaterial.SOFT -> 44.dp
                        TodayCardMaterial.PAPER -> 42.dp
                        TodayCardMaterial.GLASS -> 36.dp
                    }
                )
                .clip(
                    if (style.material == TodayCardMaterial.PAPER) RoundedCornerShape(1.5.dp)
                    else RoundedCornerShape(4.dp)
                )
                .background(palette.dot)
        )
        Column(modifier = Modifier.fillMaxWidth().padding(start = 13.dp)) {
            Row(modifier = Modifier.height(titleHeight), verticalAlignment = Alignment.Top) {
                Text(
                    text = model.course.name,
                    style = titleTextStyle.copy(
                        textDecoration = if (isFinished) TextDecoration.LineThrough else null
                    ),
                    color = palette.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(style.sectionsFormat, sectionCount.toString()),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = appType().titleWeight,
                            lineHeight = 13.sp
                        ),
                        color = palette.badgeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TodayMetaSlot(
                    icon = Res.drawable.location_on_24px,
                    text = model.course.position.takeIf { !gridStyle.hideLocation && it.isNotBlank() },
                    tint = palette.meta,
                    height = metaHeight
                )
                TodayMetaSlot(
                    icon = Res.drawable.person_24px,
                    text = model.course.teacher.takeIf { !gridStyle.hideTeacher && it.isNotBlank() },
                    tint = palette.meta,
                    height = metaHeight
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.height(factHeight), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TodayFactText(
                    label = stringResource(style.noteType),
                    value = stringResource(if (model.course.isLab) style.typeLab else style.typeTheory)
                )
                val creditText = model.course.credit?.takeIf { it.isNotBlank() }
                if (creditText != null) {
                    TodayFactText(label = stringResource(style.metaCredit), value = creditText)
                }
            }
        }
    }
}

/** 课程事实文本：`标签：值`。 */
@Composable
internal fun TodayFactText(label: String, value: String) {
    val colors = appColors()
    val separator = stringResource(Res.string.label_value_separator)
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = appType().titleWeight, color = colors.textSecondary)) {
                append(label)
            }
            append(separator)
            append(value)
        },
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.5.sp,
            fontWeight = appType().captionWeight,
            lineHeight = 15.sp
        ),
        color = colors.textSecondary.copy(alpha = 0.9f),
        maxLines = 1
    )
}

/** 元信息行。 */
@Composable
internal fun TodayMetaRow(
    icon: DrawableResource,
    text: String,
    tint: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(appIconSize().small),
            tint = tint.copy(alpha = 0.85f)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = appType().captionWeight,
                lineHeight = 16.sp
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 元信息槽位：空字段与有数据字段共享相同行盒以保证等高。 */
@Composable
internal fun TodayMetaSlot(
    icon: DrawableResource,
    text: String?,
    tint: Color,
    height: Dp
) {
    Row(modifier = Modifier.heightIn(min = height), verticalAlignment = Alignment.CenterVertically) {
        if (text != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(appIconSize().small),
                tint = tint.copy(alpha = 0.85f)
            )
        } else {
            Spacer(modifier = Modifier.size(appIconSize().small))
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = text.orEmpty(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = appType().captionWeight,
                lineHeight = 16.sp
            ),
            color = tint,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
