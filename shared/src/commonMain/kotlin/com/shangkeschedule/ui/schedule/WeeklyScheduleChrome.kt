package com.shangkeschedule.ui.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shangkeschedule.Destination
import com.shangkeschedule.navigation.AddEditCourseChannel
import com.shangkeschedule.navigation.PresetCourseData
import com.shangkeschedule.ui.components.TelegramMenu
import com.shangkeschedule.ui.components.TelegramMenuDivider
import com.shangkeschedule.ui.components.TelegramMenuItem
import com.shangkeschedule.ui.components.rememberFabPressedScale
import com.shangkeschedule.ui.glass.GlassBackdrop
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.LiquidGlass
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.WeekPagerSheen
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.appWeekPager
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_back_to_current_week
import shangkeschedule.shared.generated.resources.action_select_table
import shangkeschedule.shared.generated.resources.add_24px
import shangkeschedule.shared.generated.resources.arrow_drop_down_24px
import shangkeschedule.shared.generated.resources.calendar_today_24px
import shangkeschedule.shared.generated.resources.class_24px
import shangkeschedule.shared.generated.resources.item_appearance_settings
import shangkeschedule.shared.generated.resources.item_more_options
import shangkeschedule.shared.generated.resources.item_school_system_import
import shangkeschedule.shared.generated.resources.item_time_slot_customization
import shangkeschedule.shared.generated.resources.label_view_mode_list
import shangkeschedule.shared.generated.resources.label_view_mode_week
import shangkeschedule.shared.generated.resources.more_vert_24px
import shangkeschedule.shared.generated.resources.palette_24px
import shangkeschedule.shared.generated.resources.schedule_24px
import shangkeschedule.shared.generated.resources.school_24px
import shangkeschedule.shared.generated.resources.swap_horiz_24px
import shangkeschedule.shared.generated.resources.title_add_course
import shangkeschedule.shared.generated.resources.title_manage_course_tables
import shangkeschedule.shared.generated.resources.view_agenda_24px
import shangkeschedule.shared.generated.resources.view_week_24px

/** 周课表顶栏：视图切换、周次胶囊、课表切换与溢出菜单。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeeklyScheduleTopBar(
    displayTitle: String,
    hasBackgroundImage: Boolean,
    customTextColor: Color,
    customSubTextColor: Color,
    scheduleViewMode: ScheduleViewMode,
    showOverflowMenu: Boolean,
    scrollBehavior: TopAppBarScrollBehavior,
    onWeekChipClick: () -> Unit,
    onToggleViewMode: () -> Unit,
    onTableSwitcherClick: () -> Unit,
    onOverflowMenuExpandedChange: (Boolean) -> Unit,
    onNavigate: (Destination) -> Unit
) {
    CenterAlignedTopAppBar(
        title = {
            // v4.77.0：壁纸上胶囊底色跟随文字色反向，避免浅色壁纸出现黑底黑字；
            // 无壁纸时使用卡片底色 + 0.5dp 发丝描边，与全站浅色层级统一。
            val weekChipBg = if (hasBackgroundImage) {
                if (customTextColor == Color.White) {
                    Color.Black.copy(alpha = 0.25f)
                } else {
                    Color.White.copy(alpha = 0.45f)
                }
            } else {
                appColors().cardBg
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(appShapes().capsule)
                    .background(weekChipBg)
                    .then(
                        if (!hasBackgroundImage) {
                            Modifier.border(0.5.dp, appColors().divider, appShapes().capsule)
                        } else {
                            Modifier
                        }
                    )
                    .clickable(onClick = onWeekChipClick)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = appType().sectionTitle),
                    fontWeight = appType().titleWeight,
                    color = customTextColor
                )
                Icon(
                    imageVector = vectorResource(Res.drawable.arrow_drop_down_24px),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = customSubTextColor
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onToggleViewMode) {
                Icon(
                    imageVector = vectorResource(
                        if (scheduleViewMode == ScheduleViewMode.WEEK) {
                            Res.drawable.view_agenda_24px
                        } else {
                            Res.drawable.view_week_24px
                        }
                    ),
                    contentDescription = stringResource(
                        if (scheduleViewMode == ScheduleViewMode.WEEK) {
                            Res.string.label_view_mode_list
                        } else {
                            Res.string.label_view_mode_week
                        }
                    ),
                    tint = customTextColor
                )
            }
        },
        actions = {
            IconButton(onClick = onTableSwitcherClick) {
                Icon(
                    imageVector = vectorResource(Res.drawable.swap_horiz_24px),
                    contentDescription = stringResource(Res.string.action_select_table),
                    tint = customTextColor
                )
            }
            IconButton(onClick = { onOverflowMenuExpandedChange(!showOverflowMenu) }) {
                Icon(
                    imageVector = vectorResource(Res.drawable.more_vert_24px),
                    contentDescription = stringResource(Res.string.item_more_options),
                    tint = customTextColor
                )
                TelegramMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onOverflowMenuExpandedChange(false) }
                ) {
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.school_24px),
                        text = stringResource(Res.string.item_school_system_import),
                        onClick = {
                            onOverflowMenuExpandedChange(false)
                            onNavigate(Destination.SchoolSelectionListScreen())
                        }
                    )
                    TelegramMenuDivider()
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.add_24px),
                        text = stringResource(Res.string.title_add_course),
                        onClick = {
                            onOverflowMenuExpandedChange(false)
                            // 必须先发预设事件，AddEditCourseViewModel 才不会停在空表单未加载态。
                            AddEditCourseChannel.sendEvent(
                                PresetCourseData(startSection = 1, endSection = 2)
                            )
                            onNavigate(Destination.AddEditCourse())
                        }
                    )
                    TelegramMenuDivider()
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.class_24px),
                        text = stringResource(Res.string.title_manage_course_tables),
                        onClick = {
                            onOverflowMenuExpandedChange(false)
                            onNavigate(Destination.ManageCourseTables)
                        }
                    )
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.palette_24px),
                        text = stringResource(Res.string.item_appearance_settings),
                        onClick = {
                            onOverflowMenuExpandedChange(false)
                            onNavigate(Destination.AppearanceSettings)
                        }
                    )
                    TelegramMenuItem(
                        icon = vectorResource(Res.drawable.schedule_24px),
                        text = stringResource(Res.string.item_time_slot_customization),
                        onClick = {
                            onOverflowMenuExpandedChange(false)
                            onNavigate(Destination.TimeSlotSettings())
                        }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
        scrollBehavior = scrollBehavior
    )
}

/** 「回到本周」悬浮圆钮：仅在滑动到非本周课程时出现，隐藏行为与底栏同步。 */
@Composable
internal fun BackToCurrentWeekFab(
    visible: Boolean,
    hideFraction: Float,
    hideRange: Dp,
    glassBackdrop: GlassBackdrop?,
    hasWallpaper: Boolean,
    hazeState: HazeState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hideRangePx = with(LocalDensity.current) { hideRange.toPx() }
    val fabMotion = LocalAppMotion.current
    val glassAnimEnabled = fabMotion.isEnabled(AnimationGroup.GLASS_FLOATING)
    Box(
        modifier = modifier.graphicsLayer {
            translationY = hideFraction * hideRangePx
            alpha = (1f - hideFraction).coerceIn(0f, 1f)
        }
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (glassAnimEnabled) {
                fadeIn(fabMotion.tokens.emphasisFadeSpec) +
                    scaleIn(fabMotion.tokens.emphasisScaleSpec, initialScale = fabMotion.tokens.emphasisInitialScale)
            } else {
                EnterTransition.None
            },
            exit = if (glassAnimEnabled) {
                fadeOut(fabMotion.tokens.emphasisFadeSpec) +
                    scaleOut(fabMotion.tokens.emphasisScaleSpec, targetScale = fabMotion.tokens.emphasisInitialScale)
            } else {
                ExitTransition.None
            }
        ) {
            val interaction = remember { MutableInteractionSource() }
            val pressedScale = rememberFabPressedScale(interaction)
            Box(
                modifier = Modifier
                    .size(appSpacing().touchMin)
                    .graphicsLayer {
                        scaleX = pressedScale
                        scaleY = pressedScale
                    },
                contentAlignment = Alignment.Center
            ) {
                LiquidGlass(
                    modifier = Modifier.fillMaxSize(),
                    glassBackdrop = null,
                    shape = CircleShape,
                    containerColor = appColors().inputBg,
                    isTransparent = hasWallpaper,
                    shadowElevation = 8.dp,
                    hazeState = hazeState
                )
                Icon(
                    imageVector = vectorResource(Res.drawable.calendar_today_24px),
                    contentDescription = stringResource(Res.string.a11y_back_to_current_week),
                    tint = appColors().primary,
                    modifier = Modifier.size(appIconSize().medium)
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
}

/** 周切换玻璃滑动过渡：页码落定时按主题策略执行整屏换气或斜向扫光。 */
@Composable
internal fun WeekPagerGlassSheen(
    pagerState: PagerState,
    modifier: Modifier = Modifier
) {
    val motion = LocalAppMotion.current
    val enabled = motion.isEnabled(AnimationGroup.WEEK_PAGER) &&
        motion.tokens.entranceDurationMs > 0
    if (!enabled) return

    val pager = appWeekPager()
    val breathe = pager.sheen == WeekPagerSheen.BREATHE
    val isDark = LocalIsDarkTheme.current

    val sheenFraction = remember { Animatable(0f) }
    var sheenVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        var settled = false
        snapshotFlow { pagerState.currentPage }.collect {
            if (!settled) {
                settled = true
                return@collect
            }
            if (sheenFraction.isRunning) return@collect
            sheenVisible = true
            sheenFraction.snapTo(0f)
            sheenFraction.animateTo(
                1f,
                tween(
                    durationMillis = (motion.tokens.entranceDurationMs * pager.durationScale).roundToInt(),
                    easing = if (pager.linearEasing) LinearEasing else motion.tokens.entranceEasing
                )
            )
            sheenVisible = false
        }
    }

    if (sheenVisible) {
        val fraction = sheenFraction.value
        Box(
            modifier = modifier.drawBehind {
                if (breathe) {
                    val breatheFactor = sin(fraction * Math.PI).toFloat()
                    val breatheColor = if (isDark) {
                        Color.Black.copy(alpha = 0.014f * breatheFactor)
                    } else {
                        Color.White.copy(alpha = 0.0126f * breatheFactor)
                    }
                    drawRect(color = breatheColor)
                } else {
                    val bandWidth = size.width * 0.20f
                    val travel = size.width + bandWidth * 2f
                    val x = -bandWidth + travel * fraction
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.042f),
                                1f to Color.Transparent
                            ),
                            start = Offset(x, 0f),
                            end = Offset(x + bandWidth, size.height)
                        )
                    )
                }
            }
        )
    }
}
