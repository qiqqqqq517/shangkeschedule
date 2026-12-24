package com.shangkeschedule.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.NavMotionMode

/**
 * 导航转场策略集合（按主题动效档位收口：SLIDE / FADE_UP / LAYER_PUSH）。
 * 主页面（承载玻璃底栏的一屏）不参与转场动画，仅二级页滑入/滑出。
 */
internal class AppNavTransitionSpecs(
    private val navMode: NavMotionMode,
    private val navAnimEnabled: Boolean,
    private val navTrail: Float,
    private val navOffsetPx: Int,
    private val slideAnimSpec: androidx.compose.animation.core.FiniteAnimationSpec<IntOffset>,
    private val fadeAnimSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float>,
    private val navExitAnimSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float>
) {
    fun push(fromMain: Boolean, toMain: Boolean): ContentTransform =
        mainAwareTransform(fromMain, toMain) {
            when (navMode) {
                NavMotionMode.SLIDE ->
                    (slideInHorizontally(initialOffsetX = { it }, animationSpec = slideAnimSpec) +
                        fadeIn(animationSpec = fadeAnimSpec)) to
                        (slideOutHorizontally(
                            targetOffsetX = { -(it * navTrail).toInt() },
                            animationSpec = slideAnimSpec
                        ) + fadeOut(animationSpec = navExitAnimSpec))

                NavMotionMode.FADE_UP ->
                    (slideInVertically(
                        initialOffsetY = { navOffsetPx },
                        animationSpec = slideAnimSpec
                    ) + fadeIn(animationSpec = fadeAnimSpec)) to
                        fadeOut(animationSpec = navExitAnimSpec, targetAlpha = 0.85f)

                NavMotionMode.LAYER_PUSH ->
                    (slideInHorizontally(
                        initialOffsetX = { navOffsetPx },
                        animationSpec = slideAnimSpec
                    ) + fadeIn(animationSpec = fadeAnimSpec)) to
                        fadeOut(animationSpec = navExitAnimSpec, targetAlpha = 0.94f)
            }
        }

    fun pop(fromMain: Boolean, toMain: Boolean): ContentTransform =
        mainAwareTransform(fromMain, toMain) {
            when (navMode) {
                NavMotionMode.SLIDE ->
                    (slideInHorizontally(
                        initialOffsetX = { -(it * navTrail).toInt() },
                        animationSpec = slideAnimSpec
                    ) + fadeIn(animationSpec = fadeAnimSpec)) to
                        (slideOutHorizontally(targetOffsetX = { it }, animationSpec = slideAnimSpec) +
                            fadeOut(animationSpec = navExitAnimSpec))

                NavMotionMode.FADE_UP ->
                    (slideInVertically(
                        initialOffsetY = { -navOffsetPx },
                        animationSpec = slideAnimSpec
                    ) + fadeIn(animationSpec = fadeAnimSpec)) to
                        fadeOut(animationSpec = navExitAnimSpec)

                NavMotionMode.LAYER_PUSH ->
                    fadeIn(animationSpec = fadeAnimSpec) to
                        (slideOutHorizontally(
                            targetOffsetX = { navOffsetPx },
                            animationSpec = slideAnimSpec
                        ) + fadeOut(animationSpec = navExitAnimSpec))
            }
        }

    fun predictivePop(fromMain: Boolean, toMain: Boolean): ContentTransform =
        mainAwareTransform(fromMain, toMain) {
            when (navMode) {
                NavMotionMode.SLIDE ->
                    (slideInHorizontally(
                        initialOffsetX = { -(it * navTrail).toInt() },
                        animationSpec = slideAnimSpec
                    ) + fadeIn(animationSpec = fadeAnimSpec)) to
                        (slideOutHorizontally(targetOffsetX = { it }, animationSpec = slideAnimSpec) +
                            fadeOut(animationSpec = navExitAnimSpec))

                NavMotionMode.FADE_UP, NavMotionMode.LAYER_PUSH ->
                    fadeIn(animationSpec = fadeAnimSpec) to
                        fadeOut(animationSpec = navExitAnimSpec)
            }
        }

    private inline fun mainAwareTransform(
        fromMain: Boolean,
        toMain: Boolean,
        transitions: () -> Pair<EnterTransition, ExitTransition>
    ): ContentTransform {
        if (!navAnimEnabled || (fromMain && toMain)) {
            return EnterTransition.None togetherWith ExitTransition.None
        }
        val (enter, exit) = transitions()
        return (if (toMain) EnterTransition.None else enter) togetherWith
            (if (fromMain) ExitTransition.None else exit)
    }
}

@Composable
internal fun rememberAppNavTransitionSpecs(): AppNavTransitionSpecs {
    val motion = LocalAppMotion.current
    val navMode = motion.profile.navMode
    val navAnimEnabled = motion.isEnabled(AnimationGroup.NAV_TRANSITION)
    val navDurationMs = motion.tokens.navDurationMs
    val navEasing = motion.tokens.navEasing
    val navTrail = motion.tokens.navTrailFraction
    val navOffsetPx = with(LocalDensity.current) { motion.tokens.navOffsetDp.roundToPx() }

    val slideAnimSpec = remember(motion) {
        if (navMode == NavMotionMode.SLIDE) {
            // 通透：物理弹簧（零过冲、刚度中低）
            spring<IntOffset>(
                dampingRatio = 1f,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = IntOffset(1, 1)
            )
        } else {
            tween<IntOffset>(navDurationMs, easing = navEasing)
        }
    }
    val fadeAnimSpec = remember(motion) {
        if (navMode == NavMotionMode.SLIDE) {
            // 通透：淡入淡出与位移共用同参数物理弹簧
            spring<Float>(
                dampingRatio = 1f,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = 0.001f
            )
        } else {
            tween<Float>(navDurationMs, easing = navEasing)
        }
    }
    // 退场（淡出）慢进快出：旧页不陪新页走满全程
    val navExitAnimSpec = remember(motion) {
        tween<Float>(motion.tokens.navExitDurationMs, easing = motion.tokens.navExitEasing)
    }

    return remember(navMode, navAnimEnabled, navTrail, navOffsetPx, slideAnimSpec, fadeAnimSpec, navExitAnimSpec) {
        AppNavTransitionSpecs(
            navMode = navMode,
            navAnimEnabled = navAnimEnabled,
            navTrail = navTrail,
            navOffsetPx = navOffsetPx,
            slideAnimSpec = slideAnimSpec,
            fadeAnimSpec = fadeAnimSpec,
            navExitAnimSpec = navExitAnimSpec
        )
    }
}
