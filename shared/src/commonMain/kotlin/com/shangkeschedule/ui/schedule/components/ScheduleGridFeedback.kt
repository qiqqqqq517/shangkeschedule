package com.shangkeschedule.ui.schedule.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.AppMotion
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.MotionPressMode
import kotlinx.coroutines.delay

private const val PRESS_CONCENTRATION_ALPHA = 0.14f
private const val PRESS_DARKEN_ALPHA = 0.05f
private const val PRESS_MID_STOP_RATIO = 0.5f
private const val PRESS_MID_ALPHA_RATIO = 0.58f
private const val PRESS_RADIUS_SCALE = 1.05f
private const val PRESS_EPSILON = 0.001f

@Composable
internal fun rememberCourseEntranceFraction(
    item: ISingleSchedulable,
    blockIndex: Int
) = run {
    val cellMotion = LocalAppMotion.current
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
    animateFloatAsState(
        targetValue = if (entranceEntered) 1f else 0f,
        animationSpec = tween(
            durationMillis = cellMotion.tokens.entranceDurationMs,
            easing = cellMotion.tokens.entranceEasing
        ),
        label = "courseCellEntrance"
    )
}

internal fun resolveCoursePressTint(
    pressMode: MotionPressMode,
    isDark: Boolean,
    primary: Color
): Color = when {
    pressMode == MotionPressMode.CONCENTRATION -> primary.copy(alpha = PRESS_CONCENTRATION_ALPHA)
    isDark -> Color.White.copy(alpha = PRESS_DARKEN_ALPHA)
    else -> Color.Black.copy(alpha = PRESS_DARKEN_ALPHA)
}

internal fun Modifier.courseCellMotionLayer(
    pressMode: MotionPressMode,
    cellPressFraction: Float,
    entranceFraction: Float,
    cellMotion: AppMotion
): Modifier = graphicsLayer {
    if (pressMode == MotionPressMode.SCALE) {
        val pressScale = 1f + (cellMotion.tokens.cellPressScale - 1f) * cellPressFraction
        scaleX = pressScale
        scaleY = pressScale
        translationY = -cellMotion.tokens.cellLiftDp.toPx() * cellPressFraction +
            cellMotion.tokens.entranceSlideDp.toPx() * (1f - entranceFraction)
    } else {
        translationY = cellMotion.tokens.entranceSlideDp.toPx() * (1f - entranceFraction)
    }
    val initAlpha = cellMotion.tokens.entranceInitialAlpha
    alpha = initAlpha + (1f - initAlpha) * entranceFraction
}

/**
 * 课程格按压反馈（按主题分档）。
 *
 * - [MotionPressMode.SCALE]（冰川）：反馈由 `graphicsLayer` 的缩放 / 抬起承担，此处不绘制；
 * - [MotionPressMode.CONCENTRATION]（松雾）：从触点向外做软边径向浓度，边缘衰减到透明；
 * - [MotionPressMode.COLOR_DARKEN]（墨卷）：整块底色均匀加深，无方向、无扩散。
 */
internal fun Modifier.courseCellPressFeedback(
    pressMode: MotionPressMode,
    pressFraction: Float,
    pressPosition: Offset,
    tint: Color
): Modifier {
    if (pressMode == MotionPressMode.SCALE || pressFraction <= PRESS_EPSILON) return this
    return this.drawWithContent {
        drawContent()
        when (pressMode) {
            MotionPressMode.CONCENTRATION -> {
                val center = if (pressPosition == Offset.Zero) {
                    Offset(size.width / 2f, size.height / 2f)
                } else {
                    pressPosition
                }
                val radius = maxOf(size.width, size.height) * PRESS_RADIUS_SCALE
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to tint.copy(alpha = tint.alpha * pressFraction),
                            PRESS_MID_STOP_RATIO to
                                tint.copy(alpha = tint.alpha * PRESS_MID_ALPHA_RATIO * pressFraction),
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

/** 临界阻尼弹簧补间一个 0→1 进度，逐帧回调，用于拖拽落位与尺寸调整吸附。 */
internal suspend fun animateSpringSettle(onFrame: (Float) -> Unit) {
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
