package com.shangkeschedule.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.ui.glass.GlassBackdrop
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.GroupCardStyle
import com.shangkeschedule.ui.theme.LiquidGlass
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalThemePreset
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appGroupCard
import com.shangkeschedule.ui.theme.appSectionHeader
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appSurface
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_retry

/**
 * 基线补充组件（UI 一致性收敛件，v2 风格规范 §3/§4）：
 * [AppSectionHeader] 分区标题 · [AppEmptyState] 空状态 · [AppLoading] 加载态 ·
 * [AppFab] 统一 FAB · [AppSelectableCard] 可选中卡片。
 * 弹窗与底部面板已拆至 `AppDialogAndSheetComponents.kt`，主题化加载动画变体在 `ThemedLoadingIndicators.kt`。
 */

/**
 * 分区标题：labelLarge + 主色 SemiBold，左侧 4dp 视觉对齐卡片内文。
 * 替代各页面自绘的 labelLarge/titleSmall/titleLarge/titleMedium 混杂分区头。
 */
@Composable
fun AppSectionHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    val header = appSectionHeader()
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = header.textSize,
            fontWeight = header.textWeight,
            letterSpacing = header.letterSpacing
        ),
        fontWeight = header.textWeight,
        color = appColors().textSecondary,
        modifier = modifier
            .padding(start = 4.dp, bottom = appSpacing().sectionTitleGap)
            .semantics { heading() }
    )
}

/**
 * 空状态：状态图标、提示与后续操作共用一张主题卡片。
 * [fillScreen] = true 时撑满父容器高度并居中（整页空态）；false 时保留自然高度。
 */
@Composable
fun AppEmptyState(
    hint: String,
    modifier: Modifier = Modifier,
    fillScreen: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    AppStateCard(
        hint = hint,
        kind = AppStateKind.EMPTY,
        modifier = modifier,
        fillScreen = fillScreen,
        actionLabel = actionLabel,
        onAction = onAction,
    )
}

/**
 * 错误状态：与空态共用卡片结构，以警示色图标区分，并将重试入口放在卡内。
 */
@Composable
fun AppErrorState(
    hint: String,
    modifier: Modifier = Modifier,
    fillScreen: Boolean = false,
    onRetry: (() -> Unit)? = null
) {
    val retryLabel = stringResource(Res.string.action_retry)
    AppStateCard(
        hint = hint,
        kind = AppStateKind.ERROR,
        modifier = modifier,
        fillScreen = fillScreen,
        actionLabel = retryLabel,
        onAction = onRetry,
    )
}

/**
 * 主题化加载指示器（v3.43.0 ·《交互动效审查》P2）。
 */
@Composable
fun ThemedLoadingIndicator(modifier: Modifier = Modifier) {
    val motion = LocalAppMotion.current
    val animated = motion.isEnabled(AnimationGroup.PAGE_ENTRANCE) && motion.tokens.pulseDurationMs > 0
    when (LocalThemePreset.current) {
        AppThemePreset.MIST -> MistBreathingDots(animated = animated, modifier = modifier)
        AppThemePreset.INK -> InkBreathDot(animated = animated, modifier = modifier)
        else -> GlacierSegmentedSpinner(animated = animated, modifier = modifier)
    }
}

/**
 * 统一加载态：居中圆形进度指示。
 */
@Composable
fun AppLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ThemedLoadingIndicator(modifier = rememberContentEnterMotion())
    }
}

/**
 * 统一 FAB：56dp 圆形、大投影 + 按压缩放（Telegram 形态，v2 规范 §4.1）。
 */
@Composable
fun AppFab(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    glassBackdrop: GlassBackdrop? = null,
    hazeState: HazeState? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberFabPressedScale(interaction)
    if (glassBackdrop == null && hazeState == null) {
        FloatingActionButton(
            onClick = onClick,
            modifier = modifier
                .size(appSpacing().fab)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            shape = CircleShape,
            containerColor = appColors().primary,
            contentColor = appColors().textOnPrimary,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 6.dp,
                pressedElevation = 10.dp
            ),
            interactionSource = interaction
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(appSpacing().fab)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.Center
        ) {
            LiquidGlass(
                modifier = Modifier.fillMaxSize(),
                glassBackdrop = glassBackdrop,
                shape = CircleShape,
                containerColor = appColors().inputBg,
                shadowElevation = 8.dp,
                hazeState = hazeState
            )
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = appColors().primary
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
            )
        }
    }
}

/**
 * 主题化对话框入场修饰符（v3.43.0 ·《交互动效审查》P0-2）。
 */
@Composable
fun rememberDialogEnterMotion(): Modifier {
    val motion = LocalAppMotion.current
    if (!motion.isEnabled(AnimationGroup.DIALOG)) return Modifier
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(motion.tokens.dialogEnterMs, easing = motion.tokens.expandEasing),
        label = "dialogEnterMotion"
    )
    val scale = 0.94f + 0.06f * progress
    return Modifier.graphicsLayer {
        alpha = progress
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 内容入场修饰符：主题化淡入 + 轻微上浮（PAGE_ENTRANCE 角色）。
 */
@Composable
fun rememberContentEnterMotion(key: Any? = Unit): Modifier {
    val motion = LocalAppMotion.current
    if (!motion.isEnabled(AnimationGroup.PAGE_ENTRANCE)) return Modifier
    var entered by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(motion.tokens.entranceDurationMs, easing = motion.tokens.entranceEasing),
        label = "contentEnterMotion"
    )
    val initial = motion.tokens.entranceInitialAlpha
    return Modifier.graphicsLayer {
        alpha = initial + (1f - initial) * progress
        translationY = motion.tokens.entranceSlideDp.toPx() * (1f - progress)
    }
}

/**
 * 可选中卡片（选中态唯一化）：白卡 + 选中时 primarySoft 底 + 2dp 主色描边。
 */
@Composable
fun AppSelectableCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color? = null,
    shape: Shape = appShapes().card,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = appColors()
    val useGroupBg = appGroupCard().style == GroupCardStyle.PAPER_GROUPED
    val bg = when {
        containerColor != null -> containerColor
        selected -> tokens.primarySoft
        useGroupBg -> appColors().cardBg
        else -> tokens.cardBg
    }
    val animatedBg by animateColorAsState(
        targetValue = bg,
        animationSpec = tween(LocalAppMotion.current.tokens.statusFadeMs),
        label = "selectableCardBg"
    )
    Column(
        modifier = modifier
            .appSurface(
                shape = shape,
                containerColor = animatedBg,
                elevation = 8.dp,
                selected = selected
            )
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            )
    ) { content() }
}
