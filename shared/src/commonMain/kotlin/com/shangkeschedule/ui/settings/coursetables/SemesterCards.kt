package com.shangkeschedule.ui.settings.coursetables

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.theme.GroupCardStyle
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appGroupCard
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.claudeGroupBg
import com.shangkeschedule.ui.theme.claudeGroupBorder
import com.shangkeschedule.ui.theme.claudeReadingSerif
import com.shangkeschedule.ui.theme.iosGlassRim
import com.shangkeschedule.ui.theme.softSurface
import com.shangkeschedule.ui.theme.softTexture
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_copy
import shangkeschedule.shared.generated.resources.action_delete
import shangkeschedule.shared.generated.resources.action_semester_settings
import shangkeschedule.shared.generated.resources.action_view
import shangkeschedule.shared.generated.resources.action_view_timetable
import shangkeschedule.shared.generated.resources.calendar_today_24px
import shangkeschedule.shared.generated.resources.class_24px
import shangkeschedule.shared.generated.resources.content_copy_24px
import shangkeschedule.shared.generated.resources.courses_count_format
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.favorite_24px
import shangkeschedule.shared.generated.resources.manage_add_couple
import shangkeschedule.shared.generated.resources.manage_add_couple_desc
import shangkeschedule.shared.generated.resources.no_semester_configured
import shangkeschedule.shared.generated.resources.progress_percent_format
import shangkeschedule.shared.generated.resources.schedule_24px
import shangkeschedule.shared.generated.resources.school_year_format
import shangkeschedule.shared.generated.resources.semester_count_short_format
import shangkeschedule.shared.generated.resources.semester_progress_label
import shangkeschedule.shared.generated.resources.stat_courses_unit
import shangkeschedule.shared.generated.resources.stat_teaching_weeks_unit
import shangkeschedule.shared.generated.resources.status_current_semester
import shangkeschedule.shared.generated.resources.toast_set_current_semester
import shangkeschedule.shared.generated.resources.tune_24px
import shangkeschedule.shared.generated.resources.view_week_24px
import shangkeschedule.shared.generated.resources.visibility_24px
import shangkeschedule.shared.generated.resources.week_progress_format

/**
 * 学期卡容器：按 `appGroupCard()` 角色 token 适配书卷 / 通透 / 柔绘材质，
 * 额外支持主色高亮描边（当前学期卡）与长按（重命名）。
 */
@Composable
internal fun SemesterCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    highlightBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = appColors()
    val card = appGroupCard()
    val isPaper = card.style == GroupCardStyle.PAPER_GROUPED
    val isSoftCard = card.style == GroupCardStyle.SOFT_TEXTURE
    val shape = if (isPaper) RoundedCornerShape(14.dp) else appShapes().card
    val bg = containerColor ?: when (card.style) {
        GroupCardStyle.PAPER_GROUPED -> claudeGroupBg()
        else -> tokens.cardBg
    }
    val cardMotion = LocalAppMotion.current
    val animatedBorderColor by animateColorAsState(
        if (highlightBorder) tokens.primary else (if (isPaper) claudeGroupBorder() else tokens.divider),
        animationSpec = tween(cardMotion.tokens.colorDurationMs),
        label = "semesterCardBorder"
    )
    val surfaceModifier = if (isSoftCard) {
        Modifier
            .softSurface(shape = shape, containerColor = bg, elevation = 10.dp)
            .softTexture(shape)
    } else {
        Modifier
            .shadow(
                elevation = card.shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = tokens.shadow,
                spotColor = tokens.shadow
            )
            .clip(shape)
            .background(bg)
    }

    Column(
        modifier = modifier
            .then(surfaceModifier)
            .then(
                when {
                    onLongClick != null ->
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongClick
                        )
                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                }
            )
            .then(
                when {
                    isSoftCard -> Modifier
                    highlightBorder -> Modifier.border(card.highlightBorderWidth, animatedBorderColor, shape)
                    isPaper -> Modifier.border(0.5.dp, claudeGroupBorder(), shape)
                    else -> Modifier.iosGlassRim(shape)
                }
            )
    ) { content() }
}

/** 当前学期高亮卡。 */
@Composable
internal fun CurrentSemesterCard(
    semester: SemesterInfo?,
    currentWeek: Int?,
    weekPercent: Int?,
    onViewTimetable: () -> Unit,
    onSemesterSettings: () -> Unit,
    onRename: () -> Unit
) {
    val colors = appColors()
    val semesterInfo = semester ?: return

    SemesterCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (appGroupCard().style == GroupCardStyle.SOFT_TEXTURE) {
            colors.primarySoft
        } else {
            colors.cardBgElevated
        },
        highlightBorder = true,
        onLongClick = onRename
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(appSpacing().pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(appShapes().capsule)
                        .background(colors.primarySoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.status_current_semester),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = appType().titleWeight
                        ),
                        color = colors.primary
                    )
                }
            }
            Text(
                text = semesterInfo.table.name,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    letterSpacing = (-0.01).em
                ),
                color = colors.textPrimary
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SemesterMetaRow(
                    icon = vectorResource(Res.drawable.calendar_today_24px),
                    text = semesterInfo.dateRangeText()
                )
                SemesterMetaRow(
                    icon = vectorResource(Res.drawable.class_24px),
                    text = stringResource(Res.string.courses_count_format, semesterInfo.courseCount)
                )
            }

            if (weekPercent != null && currentWeek != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.semester_progress_label),
                            style = TextStyle(
                                fontFamily = claudeReadingSerif(),
                                fontSize = 11.sp,
                                fontWeight = appType().titleWeight,
                                letterSpacing = 0.1.em,
                                lineHeight = 13.sp
                            ),
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(
                                Res.string.week_progress_format,
                                currentWeek,
                                semesterInfo.totalWeeks
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(appShapes().capsule)
                            .background(colors.inputBg)
                    ) {
                        val fraction = (weekPercent.coerceIn(0, 100)) / 100f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(
                                    animateFloatAsState(
                                        targetValue = fraction,
                                        animationSpec = tween(LocalAppMotion.current.tokens.resizeDurationMs),
                                        label = "semesterProgress"
                                    ).value
                                )
                                .fillMaxHeight()
                                .clip(appShapes().capsule)
                                .background(colors.primary)
                        )
                    }
                    Text(
                        text = stringResource(Res.string.progress_percent_format, weekPercent),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = appType().titleWeight),
                        color = colors.primary,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            } else {
                Text(
                    text = stringResource(Res.string.no_semester_configured),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroFilledButton(
                    text = stringResource(Res.string.action_view_timetable),
                    icon = vectorResource(Res.drawable.view_week_24px),
                    onClick = onViewTimetable,
                    modifier = Modifier.weight(1f)
                )
                HeroSecondaryButton(
                    text = stringResource(Res.string.action_semester_settings),
                    icon = vectorResource(Res.drawable.tune_24px),
                    onClick = onSemesterSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** 历史学期（按学年分组）。 */
@Composable
internal fun HistoryYearGroup(
    group: YearGroup,
    onSwitch: (CourseTable) -> Unit,
    onView: (CourseTable) -> Unit,
    onRename: (CourseTable) -> Unit,
    onDelete: (CourseTable) -> Unit,
    onCopy: (CourseTable) -> Unit,
    onViewCouple: (CourseTable) -> Unit,
    onDeleteCouple: (CourseTable) -> Unit,
    onAddCouple: (String) -> Unit
) {
    val colors = appColors()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.school_year_format, group.startYear, group.startYear + 1),
                style = TextStyle(
                    fontFamily = claudeReadingSerif(),
                    fontSize = 12.sp,
                    fontWeight = appType().titleWeight,
                    letterSpacing = 0.14.em,
                    lineHeight = 15.sp
                ),
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(Res.string.semester_count_short_format, group.semesters.size),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }

        group.semesters.forEach { semesterInfo ->
            // 稳定 key：防止列表重排后行内 rememberPagerState 按位置继承前任页码
            key(semesterInfo.table.id) {
                SemesterSwipeRow(
                    selfCard = {
                        HistorySemesterCard(
                            semesterInfo = semesterInfo,
                            onSwitch = { onSwitch(semesterInfo.table) },
                            onView = { onView(semesterInfo.table) },
                            onRename = { onRename(semesterInfo.table) },
                            onDelete = { onDelete(semesterInfo.table) },
                            onCopy = { onCopy(semesterInfo.table) }
                        )
                    },
                    coupleCard = {
                        CoupleSwipePage(
                            couple = semesterInfo.couple,
                            selfTableId = semesterInfo.table.id,
                            onViewCouple = onViewCouple,
                            onDeleteCouple = onDeleteCouple,
                            onAddCouple = onAddCouple,
                            onRenameCouple = onRename
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun HistorySemesterCard(
    semesterInfo: SemesterInfo,
    onSwitch: () -> Unit,
    onView: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit
) {
    val colors = appColors()
    val switchSuccessMsg = stringResource(Res.string.toast_set_current_semester, semesterInfo.table.name)

    SemesterCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            ToastManager.show(switchSuccessMsg)
            onSwitch()
        },
        onLongClick = onRename
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(appSpacing().cardInner),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = semesterInfo.table.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = appType().titleWeight
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    SemesterStatusBadge(semesterInfo)
                }
                Text(
                    text = semesterInfo.dateRangeText(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }

            SemesterStatsRow(
                courseCount = semesterInfo.courseCount,
                totalWeeks = semesterInfo.totalWeeks
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GhostActionButton(
                    text = stringResource(Res.string.action_view),
                    icon = vectorResource(Res.drawable.visibility_24px),
                    danger = false,
                    onClick = onView,
                    modifier = Modifier.weight(1f)
                )
                GhostActionButton(
                    text = stringResource(Res.string.action_copy),
                    icon = vectorResource(Res.drawable.content_copy_24px),
                    danger = false,
                    onClick = onCopy,
                    modifier = Modifier.weight(1f)
                )
                GhostActionButton(
                    text = stringResource(Res.string.action_delete),
                    icon = vectorResource(Res.drawable.delete_24px),
                    danger = true,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** 学期卡并排容器：第 0 页 = 本人学期卡，第 1 页 = 情侣课表卡（或「添加情侣课表」）。 */
@Composable
internal fun SemesterSwipeRow(
    selfCard: @Composable () -> Unit,
    coupleCard: @Composable () -> Unit
) {
    val colors = appColors()
    val motionTokens = LocalAppMotion.current.tokens
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            Box(modifier = Modifier.fillMaxWidth()) {
                if (page == 0) selfCard() else coupleCard()
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(2) { index ->
                val active = pagerState.currentPage == index
                val dotSize by animateDpAsState(if (active) 7.dp else 5.dp, label = "dotSize")
                val dotColor by animateColorAsState(
                    if (active) colors.primary else colors.divider,
                    animationSpec = tween(motionTokens.colorDurationMs),
                    label = "dotColor"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

/** 情侣页内容：已有情侣课表 → 情侣卡；未创建 → 「添加情侣课表」虚线卡。 */
@Composable
internal fun CoupleSwipePage(
    couple: SemesterInfo?,
    selfTableId: String,
    onViewCouple: (CourseTable) -> Unit,
    onDeleteCouple: (CourseTable) -> Unit,
    onAddCouple: (String) -> Unit,
    onRenameCouple: (CourseTable) -> Unit
) {
    val motion = LocalAppMotion.current
    Crossfade(
        targetState = couple,
        animationSpec = tween(motion.tokens.statusFadeMs),
        label = "coupleSwipePage"
    ) { target ->
        if (target == null) {
            AddCoupleCard(onAdd = { onAddCouple(selfTableId) })
        } else {
            CoupleSemesterCard(
                couple = target,
                onView = { onViewCouple(target.table) },
                onDelete = { onDeleteCouple(target.table) },
                onRename = { onRenameCouple(target.table) }
            )
        }
    }
}

/** 情侣课表卡：徽标 + 名称 + 日期区间 + 统计 + 查看 / 删除。 */
@Composable
private fun CoupleSemesterCard(
    couple: SemesterInfo,
    onView: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit
) {
    val colors = appColors()

    SemesterCard(modifier = Modifier.fillMaxWidth(), onClick = onView, onLongClick = onRename) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(appSpacing().cardInner),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoupleBadge()
                Spacer(modifier = Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = couple.table.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = appType().titleWeight
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = couple.dateRangeText(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }

            SemesterStatsRow(
                courseCount = couple.courseCount,
                totalWeeks = couple.totalWeeks
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GhostActionButton(
                    text = stringResource(Res.string.action_view),
                    icon = vectorResource(Res.drawable.visibility_24px),
                    danger = false,
                    onClick = onView,
                    modifier = Modifier.weight(1f)
                )
                GhostActionButton(
                    text = stringResource(Res.string.action_delete),
                    icon = vectorResource(Res.drawable.delete_24px),
                    danger = true,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** 历史与情侣卡共用的统计行（上下分隔线 + 课程数 / 教学周）。 */
@Composable
private fun SemesterStatsRow(
    courseCount: Int,
    totalWeeks: Int
) {
    val colors = appColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = colors.divider,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = colors.divider,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatMini(
            value = courseCount.toString(),
            label = stringResource(Res.string.stat_courses_unit),
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(28.dp)
                .background(colors.divider)
        )
        StatMini(
            value = totalWeeks.toString(),
            label = stringResource(Res.string.stat_teaching_weeks_unit),
            modifier = Modifier.weight(1f)
        )
    }
}

/** 未创建情侣课表时的占位卡：虚线描边 + 爱心 + 「添加情侣课表」。 */
@Composable
private fun AddCoupleCard(onAdd: () -> Unit) {
    val colors = appColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(appShapes().card)
            .dashedBorder(colors.divider, cornerRadius = 14.dp)
            .clickable(onClick = onAdd)
            .padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.favorite_24px),
            contentDescription = null,
            tint = colors.danger,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(Res.string.manage_add_couple),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = appType().titleWeight),
            color = colors.textPrimary
        )
        Text(
            text = stringResource(Res.string.manage_add_couple_desc),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}
