package com.shangkeschedule.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors

private const val STATIC_PHASE = 0.5f
private const val MIN_PULSE_PERIOD_MS = 600
private const val MIST_DOT_COUNT = 3
private const val MIST_STAGGER_DIVISOR = 4
private const val MIST_SCALE_MIN = 0.78f
private const val MIST_SCALE_DELTA = 0.22f
private const val MIST_ALPHA_MIN = 0.32f
private const val MIST_ALPHA_DELTA = 0.68f
private const val INK_RING_SCALE_MIN = 0.52f
private const val INK_RING_SCALE_DELTA = 0.48f
private const val INK_RING_ALPHA_MAX = 0.42f
private const val INK_DOT_ALPHA_MIN = 0.40f
private const val INK_DOT_ALPHA_DELTA = 0.60f
private const val GLACIER_SEGMENT_COUNT = 8
private const val GLACIER_SEGMENT_STEP_DEG = 45f
private const val GLACIER_ALPHA_MIN = 0.22f
private const val GLACIER_ALPHA_DELTA = 0.78f
private const val GLACIER_LAST_INDEX = 7f
private const val FULL_ROTATION_DEG = 360f

/**
 * 环境循环相位（v3.54.0）：[animated]=false 时**不创建** infiniteTransition 动画时钟，
 * 返回恒定中间值——此前三个变体无条件创建时钟，减弱动态下仍在逐帧驱动（白耗电）。
 * 相位值在调用方的 graphicsLayer 内延迟读取，动画期间不触发重组。
 */
@Composable
private fun rememberLoopPhase(
    animated: Boolean,
    period: Int,
    label: String,
    delayMillis: Int = 0,
    reverse: Boolean = true
): State<Float> = if (!animated) {
    remember(label) { mutableStateOf(STATIC_PHASE) }
} else {
    rememberInfiniteTransition(label = label).animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = period,
                delayMillis = delayMillis,
                easing = LinearOutSlowInEasing
            ),
            repeatMode = if (reverse) RepeatMode.Reverse else RepeatMode.Restart
        ),
        label = label
    )
}

/** 松雾：三枚柔光圆点，依次呼吸（错峰 1/4 周期，对称缓动）。 */
@Composable
internal fun MistBreathingDots(animated: Boolean, modifier: Modifier = Modifier) {
    val color = appColors().primary
    val period = LocalAppMotion.current.tokens.pulseDurationMs.coerceAtLeast(MIN_PULSE_PERIOD_MS)
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(MIST_DOT_COUNT) { i ->
            val phase = rememberLoopPhase(
                animated = animated,
                period = period,
                label = "mistDot$i",
                delayMillis = i * (period / MIST_STAGGER_DIVISOR)
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        // 缩放幅度刻意很小（0.78~1.0），配合浓度起伏即可读出「呼吸」
                        val f = if (animated) phase.value else STATIC_PHASE
                        scaleX = MIST_SCALE_MIN + MIST_SCALE_DELTA * f
                        scaleY = MIST_SCALE_MIN + MIST_SCALE_DELTA * f
                        alpha = MIST_ALPHA_MIN + MIST_ALPHA_DELTA * f
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/** 墨卷：单枚墨点浓淡起伏 + 一圈向外晕开的淡环（无位移、无旋转）。 */
@Composable
internal fun InkBreathDot(animated: Boolean, modifier: Modifier = Modifier) {
    val color = appColors().primary
    val period = LocalAppMotion.current.tokens.pulseDurationMs.coerceAtLeast(MIN_PULSE_PERIOD_MS)
    val phase = rememberLoopPhase(animated = animated, period = period, label = "inkBreath")
    Box(modifier = modifier.size(26.dp), contentAlignment = Alignment.Center) {
        // 晕开环：自小而大、同时淡出（「墨在纸上化开」）
        Box(
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    val f = if (animated) phase.value else STATIC_PHASE
                    val s = INK_RING_SCALE_MIN + INK_RING_SCALE_DELTA * f
                    scaleX = s
                    scaleY = s
                    alpha = (1f - f) * INK_RING_ALPHA_MAX
                }
                .border(1.dp, color, CircleShape)
        )
        // 墨点：浓度随时间起伏
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer {
                    val f = if (animated) phase.value else STATIC_PHASE
                    alpha = INK_DOT_ALPHA_MIN + INK_DOT_ALPHA_DELTA * (1f - f)
                }
                .clip(CircleShape)
                .background(color)
        )
    }
}

/** 冰川：八段环形指示器匀速旋转（对齐 UIActivityIndicator 语汇）。 */
@Composable
internal fun GlacierSegmentedSpinner(animated: Boolean, modifier: Modifier = Modifier) {
    val color = appColors().primary
    val period = LocalAppMotion.current.tokens.pulseDurationMs.coerceAtLeast(MIN_PULSE_PERIOD_MS)
    val angleState: State<Float>? = if (animated) {
        rememberInfiniteTransition(label = "glacierSpinner").animateFloat(
            initialValue = 0f,
            targetValue = FULL_ROTATION_DEG,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = period, easing = LinearEasing)
            ),
            label = "spinnerAngle"
        )
    } else {
        null
    }
    Box(
        modifier = modifier
            .size(24.dp)
            .graphicsLayer { rotationZ = angleState?.value ?: 0f },
        contentAlignment = Alignment.Center
    ) {
        repeat(GLACIER_SEGMENT_COUNT) { i ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = GLACIER_SEGMENT_STEP_DEG * i },
                contentAlignment = Alignment.TopCenter
            ) {
                val segAlpha = GLACIER_ALPHA_MIN + GLACIER_ALPHA_DELTA * (i / GLACIER_LAST_INDEX)
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(color.copy(alpha = segAlpha))
                )
            }
        }
    }
}
