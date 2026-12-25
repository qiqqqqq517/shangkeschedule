package com.shangkeschedule.ui.schedule

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shangkeschedule.Destination
import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.ui.schedule.components.AddScheduleGuide
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed
import com.shangkeschedule.ui.schedule.components.resolveCourseBlockColors
import com.shangkeschedule.ui.settings.import.ImportSource
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.AppAlpha
import com.shangkeschedule.ui.theme.CourseBlockShadow
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appCourseBlock
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.mistFeatherRim
import com.shangkeschedule.ui.theme.mistShadow
import kotlinx.coroutines.delay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.course_section_range
import shangkeschedule.shared.generated.resources.week_days_full_names

/**
 * 课表列表视图：按天分组展示本周课程，与周视图共享同一 HorizontalPager。
 */
@Composable
internal fun ScheduleListView(
    pageCourses: List<MergedCourseBlock>,
    pageMondayDate: LocalDate,
    timeSlots: List<TimeSlot>,
    showWeekends: Boolean,
    firstDayOfWeek: Int,
    composedStyle: ScheduleGridStyleComposed,
    bottomInset: Dp = 0.dp,
    onClickedBlock: (MergedCourseBlock) -> Unit,
    onLongClickedBlock: (MergedCourseBlock) -> Unit,
    onNavigate: (Destination) -> Unit,
    pageTextColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    val dayCount = if (showWeekends) 7 else 5
    val firstDay = firstDayOfWeek.coerceIn(1, 7)
    val orderedDays = (0 until dayCount).map { offset ->
        (firstDay - 1 + offset) % 7 + 1
    }
    val listEntranceMotion = LocalAppMotion.current
    val coursesByDay = remember(pageCourses) { pageCourses.groupBy { it.day } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset),
        verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
    ) {
        if (pageCourses.isEmpty()) {
            item(key = "empty-week") {
                AddScheduleGuide(
                    modifier = Modifier.padding(top = appSpacing().cardInner * 2),
                    onSchoolImport = { onNavigate(Destination.SchoolSelectionListScreen()) },
                    onFileImport = { onNavigate(Destination.ImportEntry(ImportSource.AUTO)) },
                    onManualAdd = { onNavigate(Destination.AddEditCourse()) }
                )
            }
        }
        orderedDays.forEach { day ->
            val dayBlocks = coursesByDay[day].orEmpty()
            if (dayBlocks.isEmpty()) return@forEach

            val dayOffset = (day - firstDay + 7) % 7
            val dayDate = pageMondayDate.plus(dayOffset.toLong(), DateTimeUnit.DAY)

            item(key = "day-header-$day") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = weekDays.getOrNull((day - 1).coerceAtLeast(0)).orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = appType().emphasisWeight,
                        color = pageTextColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${dayDate.month.number.toString().padStart(2, '0')}-${dayDate.day.toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.labelMedium,
                        color = pageTextColor.copy(alpha = 0.7f)
                    )
                }
            }

            itemsIndexed(
                items = dayBlocks,
                key = { _, block ->
                    "${day}-${block.startSection}-${block.endSection}-" +
                        block.courses.joinToString("_") { it.course.id }
                }
            ) { blockIdx, block ->
                ScheduleListViewBlock(
                    block = block,
                    timeSlots = timeSlots,
                    composedStyle = composedStyle,
                    entranceDelayMs = (listEntranceMotion.tokens.entranceStaggerMs * (dayOffset * 3 + blockIdx))
                        .coerceAtMost(listEntranceMotion.tokens.entranceStaggerCapMs),
                    onClick = { onClickedBlock(block) },
                    onLongClick = { onLongClickedBlock(block) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScheduleListViewBlock(
    block: MergedCourseBlock,
    timeSlots: List<TimeSlot>,
    composedStyle: ScheduleGridStyleComposed,
    entranceDelayMs: Int = 0,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val blockLook = appCourseBlock()
    val firstCourse = block.courses.firstOrNull()?.course
    val colorIndex = firstCourse?.colorInt ?: 0
    val colorPair = composedStyle.courseColorMaps.getOrElse(colorIndex) {
        composedStyle.courseColorMaps.firstOrNull() ?: ScheduleGridStyle.DEFAULT_COLOR_MAPS[0]
    }

    val blockColors = resolveCourseBlockColors(
        palette = blockLook.palette,
        isDarkTheme = isDark,
        colorPair = colorPair,
        blockAlpha = composedStyle.courseBlockAlpha,
        fallbackContent = MaterialTheme.colorScheme.onSurface,
        hasWallpaper = composedStyle.backgroundImagePath.isNotEmpty()
    )
    val bg = blockColors.background
    val textColor = blockColors.content
    val demotedAlpha = if (block.isVisualDemoted) AppAlpha.dimmed else 1f
    val cornerRadius = composedStyle.courseBlockCornerRadius
    val shape = RoundedCornerShape(cornerRadius)

    val shadowModifier = if (blockLook.shadow == CourseBlockShadow.SOFT_BLUR) {
        Modifier.mistShadow(shape = shape, elevation = 8.dp)
    } else {
        Modifier
    }

    val entranceMotion = LocalAppMotion.current
    val entranceEnabled = entranceMotion.isEnabled(AnimationGroup.PAGE_ENTRANCE) &&
        entranceMotion.tokens.entranceDurationMs > 0
    var entranceEntered by rememberSaveable { mutableStateOf(!entranceEnabled) }
    LaunchedEffect(Unit) {
        if (!entranceEntered) {
            delay(entranceDelayMs.toLong())
            entranceEntered = true
        }
    }
    val entranceFraction by animateFloatAsState(
        targetValue = if (entranceEntered) 1f else 0f,
        animationSpec = tween(
            durationMillis = entranceMotion.tokens.entranceDurationMs,
            easing = entranceMotion.tokens.entranceEasing
        ),
        label = "listBlockEntrance"
    )
    val entranceSlidePx = with(LocalDensity.current) { entranceMotion.tokens.entranceSlideDp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(shadowModifier)
            .graphicsLayer {
                val entranceAlpha = entranceMotion.tokens.entranceInitialAlpha +
                    (1f - entranceMotion.tokens.entranceInitialAlpha) * entranceFraction
                alpha = (demotedAlpha * entranceAlpha).coerceIn(0f, 1f)
                translationY = entranceSlidePx * (1f - entranceFraction)
            }
            .clip(shape)
            .background(color = bg)
            .then(if (blockLook.featherRim) Modifier.mistFeatherRim(shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier.padding(
                start = 12.dp,
                end = 12.dp,
                top = 10.dp,
                bottom = 10.dp
            )
        ) {
            block.courses.forEachIndexed { index, courseWrapper ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        thickness = blockLook.metaDividerThickness,
                        color = textColor.copy(alpha = blockLook.metaDividerAlpha)
                    )
                }

                val course = courseWrapper.course
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = appType().emphasisWeight,
                    color = textColor
                )

                val timeText = buildCourseTimeText(course, timeSlots)
                if (timeText.isNotBlank()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor.copy(alpha = 0.82f),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                if (course.customStartTime == null && course.startSection != null && course.endSection != null) {
                    Text(
                        text = stringResource(
                            Res.string.course_section_range,
                            course.startSection.toString(),
                            course.endSection.toString()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                val infoParts = buildList {
                    if (course.position.isNotBlank()) {
                        add(if (composedStyle.removeLocationAt) course.position else "@${course.position}")
                    }
                    if (!composedStyle.hideTeacher && course.teacher.isNotBlank()) add(course.teacher)
                }
                if (infoParts.isNotEmpty()) {
                    Text(
                        text = infoParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.78f),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

/** 根据 TimeSlot 或自定义时间生成列表视图中的时间字符串。 */
private fun buildCourseTimeText(
    course: Course,
    timeSlots: List<TimeSlot>
): String {
    val customStart = course.customStartTime
    val customEnd = course.customEndTime
    if (customStart != null && customEnd != null) return "$customStart - $customEnd"

    val first = course.startSection ?: return ""
    val last = course.endSection ?: return ""
    val startSlot = timeSlots.find { it.number == first }
    val endSlot = timeSlots.find { it.number == last }
    return if (startSlot != null && endSlot != null) {
        "${startSlot.startTime} - ${endSlot.endTime}"
    } else {
        ""
    }
}
