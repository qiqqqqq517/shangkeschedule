package com.shangkeschedule.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.BorderTypeProto
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.ui.theme.AppTypeGrid
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appCourseBlock
import com.shangkeschedule.ui.theme.CourseBlockBorder
import com.shangkeschedule.ui.theme.CourseBlockPalette
import com.shangkeschedule.ui.theme.CourseBlockShadow
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.mistFeatherRim
import com.shangkeschedule.ui.theme.mistShadow

private val LOCATION_BREAK_AFTER_REGEX = Regex("([@\\-])")
private val LOCATION_BREAK_BEFORE_REGEX = Regex("([（(])")
private val LOCATION_HAS_DELIM_REGEX = Regex("[\\-（(）)]")
private const val SHORT_LOCATION_NO_BREAK_LEN = 5
private const val NARROW_LOCATION_LETTER_SPACING_EM = -0.03f
private const val NARROW_SHORT_LOCATION_LETTER_SPACING_EM = -0.05f
private const val NARROW_SHORT_LOCATION_SCALE = 0.88f
private const val NARROW_CONTENT_WIDTH_DP = 66f
private const val ULTRA_NARROW_CONTENT_WIDTH_DP = 34f
private const val ULTRA_NARROW_MIN_SCALE = 0.72f
private const val DEFAULT_MIN_SCALE = 0.82f
private const val DEFAULT_MAX_SCALE = 1.06f
private const val COMPACT_MIN_LOCATION_HEIGHT_DP = 56f
private const val DEMOTED_TEXT_ALPHA_DARK = 0.82f
private const val DEMOTED_TEXT_ALPHA_LIGHT = 0.72f
private const val DEMOTED_BG_OVERLAY_DARK = 0.34f
private const val DEMOTED_BG_OVERLAY_LIGHT = 0.42f
private const val META_TIME_ALPHA = 0.80f
private const val META_SECONDARY_ALPHA = 0.88f
private const val META_LINE_RESERVED_TIME = 1.0f
private const val META_LINE_RESERVED_LOCATION = 1.4f
private const val META_LINE_RESERVED_TEACHER = 1.0f
private const val INNER_PADDING_WIDE_WIDTH_DP = 40f
private const val INNER_PADDING_WIDE_MAX_DP = 3f
private const val INNER_PADDING_COMPACT_MAX_DP = 2f

/**
 * 主题预设相关渲染参数：在 CourseBlock 入口统一计算一次，
 * 背景色、文字色、色条、阴影、内边距、虚化遮罩等均直接引用，避免多处重复判断主题。
 */
private data class CourseBlockPresetRender(
    val blockBackgroundColor: Color,
    val stripColor: Color,
    val textColor: Color,
    val sleepyShadowModifier: Modifier,
    val timetableStartPadding: Dp,
    val demotedOverlayAlpha: Float
)

@Composable
private fun buildPresetRenderSpec(
    colors: CourseBlockColors,
    style: ScheduleGridStyleComposed
): CourseBlockPresetRender {
    // A1/V2 第二批（v3.69.0）：「淡底 + 深色条」取色口径与「软模糊投影」两处身份分支
    // 收口为课程块角色 token（原为 主题身份相等判断 的相等判断）。
    val blockLook = appCourseBlock()
    // 云舒（SLEEPY）主题已删除，其专属投影分支不再存在。
    // 色条口径：冰川与松雾共用「淡底 + 深色条」；墨卷走实色块。
    val usesStripPalette = blockLook.palette == CourseBlockPalette.STRIP

    // 色条主题与松雾共用「淡底 + 深色条」取色口径
    val blockBackgroundColor = colors.background
    val stripColor = colors.accent
    val textColor = colors.content

    val shape = RoundedCornerShape(style.courseBlockCornerRadius)
    // 课程块投影：冰川与墨卷均不加投影，靠材质与留白分层；
    // 松雾改为常驻一层极淡软模糊投影（elevation 6dp）——低对比界面上课程块需要一点"离地感"
    // 才能与晕染底分开，但投影 alpha 极低，不会形成硬边落影。
    // 悬浮态由 floatingShadowModifier 单独抬升。
    // （软投影强度随块大小由调用方给，不进 token —— 见 AppCourseBlockTokens 注释）
    val sleepyShadowModifier = if (blockLook.shadow == CourseBlockShadow.SOFT_BLUR) {
        Modifier.mistShadow(shape = shape, elevation = 6.dp)
    } else {
        Modifier
    }
    val timetableStartPadding = blockLook.stripStartPadding
    // 非当前周降级遮罩：0.618 为墨卷主题有意的黄金比例设计值（豁免），通透沿用同一档位。
    val demotedOverlayAlpha = 0.618f

    return CourseBlockPresetRender(
        blockBackgroundColor = blockBackgroundColor,
        stripColor = stripColor,
        textColor = textColor,
        sleepyShadowModifier = sleepyShadowModifier,
        timetableStartPadding = timetableStartPadding,
        demotedOverlayAlpha = demotedOverlayAlpha
    )
}

@Composable
fun CourseBlock(
    courseWrapper: CourseWithWeeks,
    isVisualDemoted: Boolean,
    style: ScheduleGridStyleComposed,
    timeSlots: List<TimeSlot>,
    modifier: Modifier = Modifier,
    isFloating: Boolean = false, // 标记当前块是否处于长按选中/悬浮状态
    forceTimeText: String? = null, // 叠加视图作息不同时强制展示的起止时间（按课程所属表作息解析）
    knownWidth: Dp? = null,
    knownHeight: Dp? = null
) {
    val course = courseWrapper.course
    val isDarkTheme = LocalIsDarkTheme.current

    // 颜色适配
    val colorIndex = course.colorInt.takeIf { it in style.courseColorMaps.indices }
    val currentAlpha = if (isFloating) 0.95f else style.courseBlockAlpha
    val blockLook = appCourseBlock()
    val colorPair = colorIndex?.let { style.courseColorMaps[it] }
        ?: style.courseColorMaps.firstOrNull()
        ?: ScheduleGridStyle.DEFAULT_COLOR_MAPS.firstOrNull()
    val blockColors = resolveCourseBlockColors(
        palette = blockLook.palette,
        isDarkTheme = isDarkTheme,
        colorPair = colorPair,
        blockAlpha = currentAlpha,
        fallbackContent = MaterialTheme.colorScheme.onSurface,
        preferredContent = style.courseTextColor,
        // 课表设了背景图时改走「墨卷深色模式」口径（实色底 + 自适应文字），见 resolveCourseBlockColors
        hasWallpaper = style.backgroundImagePath.isNotEmpty()
    )
    val presetRender = buildPresetRenderSpec(
        colors = blockColors,
        style = style
    )

    // 字体基础大小（在 BoxWithConstraints 内根据块实际宽度做自适应缩放）
    val baseNameFontSize = AppTypeGrid.courseName * style.fontScale
    val baseMetaFontSize = AppTypeGrid.courseMeta * style.fontScale

    // 核心分支逻辑：判断 24小时模式 与 节次模式 的时间文本渲染
    val customStartTime = course.customStartTime
    val customEndTime = course.customEndTime
    val customTimeString = if (customStartTime != null && customEndTime != null) "$customStartTime - $customEndTime" else null
    val isCustomTimeCourse = customTimeString != null

    // 叠加视图作息不同时强制展示（"8:00-9:50"），优先级最高；否则按模式默认规则
    val timeTextToShow = forceTimeText ?: if (style.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
        // 24小时绝对时间轴模式：全部课程都显示起止时间
        if (isCustomTimeCourse) {
            customTimeString
        } else {
            val startSlot = timeSlots.find { it.number == course.startSection }
            val endSlot = timeSlots.find { it.number == course.endSection }
            if (startSlot != null && endSlot != null) "${startSlot.startTime} - ${endSlot.endTime}" else null
        }
    } else {
        // 传统节次模式：只有自定义课程显示起止时间；普通节次课程只有在开启展示开始时间时才显示开始时间
        if (isCustomTimeCourse) {
            customTimeString
        } else if (style.showStartTime) {
            timeSlots.find { it.number == course.startSection }?.startTime
        } else {
            null
        }
    }

    // 边框样式配置（悬浮 = 语义 info 强调色；通透 0.5dp 高光细边；墨卷 0.75dp 典籍装订细边）
    val usesSoftSameHueHairline =
        !isFloating && blockLook.palette == CourseBlockPalette.SOLID && blockLook.metaDividerThickness < 1.dp
    val borderColor = when {
        isFloating -> appColors().info
        usesSoftSameHueHairline -> blockColors.accent.copy(alpha = blockLook.metaDividerAlpha)
        else -> appColors().divider
    }
    val borderWidth = if (isFloating) 2.dp else blockLook.metaDividerThickness
    val borderAlpha = if (isFloating) 1.0f else style.courseBlockAlpha
    val shape = RoundedCornerShape(style.courseBlockCornerRadius)
    val borderModifier = if (blockLook.border == CourseBlockBorder.NONE) {
        Modifier
    } else when (style.borderType) {
        BorderTypeProto.BORDER_TYPE_SOLID -> {
            Modifier.border(borderWidth, borderColor.scaleAlpha(borderAlpha), shape)
        }
        BorderTypeProto.BORDER_TYPE_DASHED -> {
            Modifier.drawBehind {
                val strokeWidth = borderWidth.toPx()
                val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 10f), 0f)
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    color = borderColor.copy(alpha = borderAlpha),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth, pathEffect = dashPathEffect)
                )
            }
        }
        else -> {
            if (isFloating) Modifier.border(borderWidth, borderColor, shape) else Modifier
        }
    }

    val horizontalAlignment = if (style.textAlignCenterHorizontal) Alignment.CenterHorizontally else Alignment.Start
    val verticalArrangement = if (style.textAlignCenterVertical) Arrangement.Center else Arrangement.Top
    val textAlign = if (style.textAlignCenterHorizontal) TextAlign.Center else TextAlign.Start

    // 选中捏起时，增加三维物理阴影（松雾改用软模糊投影，投影边缘完全化开）
    val floatingShadowModifier = when {
        !isFloating -> Modifier
        blockLook.shadow == CourseBlockShadow.SOFT_BLUR -> Modifier.mistShadow(shape = shape, elevation = 12.dp)
        else -> Modifier.shadow(elevation = 8.dp, shape = shape, clip = false)
    }

    val sleepyShadowModifier = presetRender.sleepyShadowModifier

    val containerModifier = modifier
        .then(floatingShadowModifier)
        .then(sleepyShadowModifier)
        .fillMaxSize()
        .then(borderModifier)
        .clip(shape)
        .background(color = presetRender.blockBackgroundColor)
        .then(if (blockLook.featherRim) Modifier.mistFeatherRim(shape) else Modifier)

    val renderContent: @Composable (Dp, Dp) -> Unit = { w, h ->
        CourseBlockInnerContent(
            maxWidth = w,
            maxHeight = h,
            course = course,
            isDarkTheme = isDarkTheme,
            isVisualDemoted = isVisualDemoted,
            isFloating = isFloating,
            style = style,
            presetRender = presetRender,
            timeTextToShow = timeTextToShow,
            baseNameFontSize = baseNameFontSize,
            baseMetaFontSize = baseMetaFontSize,
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = verticalArrangement,
            textAlign = textAlign
        )
    }
    if (knownWidth != null && knownHeight != null) {
        Box(modifier = containerModifier) {
            renderContent(knownWidth, knownHeight)
        }
    } else {
        BoxWithConstraints(modifier = containerModifier) {
            renderContent(maxWidth, maxHeight)
        }
    }
}

private data class CourseBlockMetrics(
    val innerPadding: Dp,
    val timetableStartPadding: Dp,
    val contentWidth: Dp,
    val nameFontSize: androidx.compose.ui.unit.TextUnit,
    val metaFontSize: androidx.compose.ui.unit.TextUnit,
    val nameMaxLines: Int,
    val showLocation: Boolean,
    val showTeacher: Boolean
)

private fun computeCourseBlockMetrics(
    maxWidth: Dp,
    maxHeight: Dp,
    course: com.shangkeschedule.data.db.main.Course,
    style: ScheduleGridStyleComposed,
    timetableStartPadding: Dp,
    hasTimeText: Boolean,
    baseNameFontSize: Float,
    baseMetaFontSize: Float
): CourseBlockMetrics {
    val maxInnerPadding = if (maxWidth.value >= INNER_PADDING_WIDE_WIDTH_DP) {
        INNER_PADDING_WIDE_MAX_DP.dp
    } else {
        INNER_PADDING_COMPACT_MAX_DP.dp
    }
    val innerPadding = style.courseBlockInnerPadding.coerceAtMost(maxInnerPadding)
    val contentWidth = maxWidth - innerPadding * 2 - timetableStartPadding
    val contentHeight = maxHeight - innerPadding * 2
    val referenceWidth = 44.dp
    val minScale = if (contentWidth.value < ULTRA_NARROW_CONTENT_WIDTH_DP) {
        ULTRA_NARROW_MIN_SCALE
    } else {
        DEFAULT_MIN_SCALE
    }
    val maxScale = DEFAULT_MAX_SCALE
    val widthRatio = if (contentWidth > 0.dp) contentWidth / referenceWidth else 1f
    val adaptiveScale = widthRatio.coerceIn(minScale, maxScale)
    val nameFontSize = (baseNameFontSize * adaptiveScale).sp
    val metaFontSize = (baseMetaFontSize * adaptiveScale).sp
    val isCompact = contentWidth < 32.dp || contentHeight < 30.dp
    val isUltraNarrowShort = contentWidth.value < ULTRA_NARROW_CONTENT_WIDTH_DP &&
        contentHeight.value < COMPACT_MIN_LOCATION_HEIGHT_DP
    val showLocation = !style.hideLocation && !isUltraNarrowShort && course.position.isNotBlank()
    val showTeacher = !style.hideTeacher && !isCompact && course.teacher.isNotBlank()
    val reservedMetaLines =
        (if (hasTimeText) META_LINE_RESERVED_TIME else 0f) +
            (if (showLocation) META_LINE_RESERVED_LOCATION else 0f) +
            (if (showTeacher) META_LINE_RESERVED_TEACHER else 0f)
    val nameMaxLines = CourseNameLineBudget.linesFor(
        contentHeightDp = contentHeight.value,
        fontSizeDp = nameFontSize.value,
        metaFontSizeDp = metaFontSize.value,
        reservedMetaLines = reservedMetaLines
    )
    return CourseBlockMetrics(
        innerPadding = innerPadding,
        timetableStartPadding = timetableStartPadding,
        contentWidth = contentWidth,
        nameFontSize = nameFontSize,
        metaFontSize = metaFontSize,
        nameMaxLines = nameMaxLines,
        showLocation = showLocation,
        showTeacher = showTeacher
    )
}

@Composable
private fun CourseBlockInnerContent(
    maxWidth: Dp,
    maxHeight: Dp,
    course: com.shangkeschedule.data.db.main.Course,
    isDarkTheme: Boolean,
    isVisualDemoted: Boolean,
    isFloating: Boolean,
    style: ScheduleGridStyleComposed,
    presetRender: CourseBlockPresetRender,
    timeTextToShow: String?,
    baseNameFontSize: Float,
    baseMetaFontSize: Float,
    horizontalAlignment: Alignment.Horizontal,
    verticalArrangement: Arrangement.Vertical,
    textAlign: TextAlign
) {
    if (presetRender.timetableStartPadding > 0.dp) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(presetRender.stripColor)
        )
    }
    val metrics = computeCourseBlockMetrics(
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        course = course,
        style = style,
        timetableStartPadding = presetRender.timetableStartPadding,
        hasTimeText = timeTextToShow != null,
        baseNameFontSize = baseNameFontSize,
        baseMetaFontSize = baseMetaFontSize
    )
    if (isVisualDemoted && !isFloating) {
        DemotedCourseStripeOverlay(
            isDarkTheme = isDarkTheme,
            overlayAlpha = if (isDarkTheme) DEMOTED_BG_OVERLAY_DARK else DEMOTED_BG_OVERLAY_LIGHT
        )
    }
    val effectiveTextColor = if (isVisualDemoted && !isFloating) {
        presetRender.textColor.copy(
            alpha = if (isDarkTheme) DEMOTED_TEXT_ALPHA_DARK else DEMOTED_TEXT_ALPHA_LIGHT
        )
    } else {
        presetRender.textColor
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = metrics.innerPadding + metrics.timetableStartPadding,
                top = metrics.innerPadding,
                end = metrics.innerPadding,
                bottom = metrics.innerPadding
            ),
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = verticalArrangement
    ) {
        if (timeTextToShow != null) {
            Text(
                text = timeTextToShow,
                fontSize = metrics.metaFontSize,
                color = effectiveTextColor.copy(alpha = effectiveTextColor.alpha * META_TIME_ALPHA),
                fontWeight = appType().titleWeight,
                textAlign = textAlign,
                style = TextStyle(lineHeight = 1.em)
            )
        }
        Text(
            text = course.name,
            fontSize = metrics.nameFontSize,
            fontWeight = appType().emphasisWeight,
            color = effectiveTextColor,
            overflow = TextOverflow.Ellipsis,
            maxLines = metrics.nameMaxLines,
            textAlign = textAlign,
            modifier = Modifier.weight(1f, fill = false),
            style = TextStyle(lineHeight = 1.2.em)
        )
        if (metrics.showLocation) {
            CourseLocationText(
                position = course.position,
                removeLocationAt = style.removeLocationAt,
                contentWidth = metrics.contentWidth,
                fontSize = metrics.metaFontSize,
                color = effectiveTextColor.copy(alpha = effectiveTextColor.alpha * META_SECONDARY_ALPHA),
                textAlign = textAlign
            )
        }
        if (metrics.showTeacher) {
            Text(
                text = course.teacher,
                fontSize = metrics.metaFontSize,
                color = effectiveTextColor.copy(alpha = effectiveTextColor.alpha * META_SECONDARY_ALPHA),
                textAlign = textAlign,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = TextStyle(lineHeight = 1.1.em)
            )
        }
    }
}

private fun formatCourseLocation(
    position: String,
    removeLocationAt: Boolean,
    contentWidth: Dp
): Pair<String, Boolean> {
    val isShortPlain = position.length <= SHORT_LOCATION_NO_BREAK_LEN &&
        !LOCATION_HAS_DELIM_REGEX.containsMatchIn(position)
    val omitAt = removeLocationAt || (isShortPlain && contentWidth.value < ULTRA_NARROW_CONTENT_WIDTH_DP)
    val prefix = if (omitAt) "" else if (isShortPlain) "@" else "@\u200B"
    val body = if (isShortPlain) {
        position
    } else {
        position.replace(LOCATION_BREAK_AFTER_REGEX, "$1\u200B").replace(LOCATION_BREAK_BEFORE_REGEX, "\u200B$1")
    }
    return "$prefix$body" to isShortPlain
}

@Composable
private fun CourseLocationText(
    position: String,
    removeLocationAt: Boolean,
    contentWidth: Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    color: Color,
    textAlign: TextAlign
) {
    val (displayText, isShortPlainLocation) = formatCourseLocation(position, removeLocationAt, contentWidth)
    val isNarrowBlock = contentWidth.value < NARROW_CONTENT_WIDTH_DP
    val locationLetterSpacing = if (isNarrowBlock && isShortPlainLocation) {
        NARROW_SHORT_LOCATION_LETTER_SPACING_EM.em
    } else if (isNarrowBlock) {
        NARROW_LOCATION_LETTER_SPACING_EM.em
    } else {
        0.em
    }
    val effectiveFontSize = if (isNarrowBlock && isShortPlainLocation) {
        fontSize * NARROW_SHORT_LOCATION_SCALE
    } else {
        fontSize
    }
    Text(
        text = displayText,
        fontSize = effectiveFontSize,
        color = color,
        textAlign = textAlign,
        overflow = TextOverflow.Ellipsis,
        softWrap = !isShortPlainLocation,
        maxLines = if (isShortPlainLocation) 1 else 2,
        style = TextStyle(lineHeight = 1.1.em, letterSpacing = locationLetterSpacing)
    )
}

@Composable
private fun DemotedCourseStripeOverlay(
    isDarkTheme: Boolean,
    overlayAlpha: Float
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                color = (if (isDarkTheme) Color.Black else Color.White).copy(alpha = overlayAlpha)
            )
            .drawBehind {
                val stripeWidth = 5.dp.toPx()
                val stripeColor = (if (isDarkTheme) Color.White else Color.Black).copy(alpha = 0.06f)
                val brush = Brush.linearGradient(
                    0.0f to stripeColor, 0.45f to stripeColor,
                    0.55f to Color.Transparent, 1.0f to Color.Transparent,
                    start = Offset(0f, 0f), end = Offset(stripeWidth, stripeWidth), tileMode = TileMode.Repeated
                )
                drawRect(brush = brush)
            }
    )
}
