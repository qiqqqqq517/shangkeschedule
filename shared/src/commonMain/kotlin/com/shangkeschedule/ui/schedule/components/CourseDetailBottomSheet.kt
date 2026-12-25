package com.shangkeschedule.ui.schedule.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.schedule.MergedCourseBlock
import com.shangkeschedule.ui.settings.SettingItem
import com.shangkeschedule.ui.settings.course.AddEditCourseViewModel
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.desc_course_notes
import shangkeschedule.shared.generated.resources.label_assessment_method
import shangkeschedule.shared.generated.resources.label_credit
import shangkeschedule.shared.generated.resources.label_is_lab
import shangkeschedule.shared.generated.resources.label_remark
import shangkeschedule.shared.generated.resources.label_section_range_suffix
import shangkeschedule.shared.generated.resources.sticky_note_2_24px
import shangkeschedule.shared.generated.resources.title_course_notes
import shangkeschedule.shared.generated.resources.today_meta_room
import shangkeschedule.shared.generated.resources.today_meta_teacher
import shangkeschedule.shared.generated.resources.today_meta_time
import shangkeschedule.shared.generated.resources.today_meta_weeks
import shangkeschedule.shared.generated.resources.today_sheet_close
import shangkeschedule.shared.generated.resources.today_sheet_edit
import shangkeschedule.shared.generated.resources.week_days_full_names

/**
 * 课程详情弹窗（v4.62.0 起支持弹窗内就地编辑；v4.63.0 起编辑态可「只删本次」）。
 *
 * 打开即只读预览，版式与原本完全一致：「星期」小节标题 + 课程名大标题，圆角容器内
 * label/value 分隔行，底部「关闭 / 编辑课程」。点「编辑课程」后同一弹窗切换为编辑态。
 * crush 课程恒为只读，仅「关闭」。
 *
 * 复用 [AddEditCourseViewModel]，多方案、周次、时间、配色、学分等字段与整页编辑走同一套保存逻辑；
 * 编辑态自带独立 [ViewModelStore]，随编辑态建立、退出或关闭时清理。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailBottomSheet(
    block: MergedCourseBlock,
    onDismissRequest: () -> Unit,
    onSaved: () -> Unit,
    currentWeek: Int? = null,
    onDeleteOccurrence: (Int) -> Unit = {},
    /** 点「课堂笔记」时回调（传入当前展示的课程），由调用方负责跳转。 */
    onOpenNotes: (Course) -> Unit = {},
    hazeState: dev.chrisbanes.haze.HazeState? = null
) {
    val courseWrapper = block.courses.firstOrNull() ?: return
    val course = courseWrapper.course

    // 打开即为只读预览，点「编辑课程」才切到就地编辑；crush 课程恒为只读
    var isEditing by remember(course.id) { mutableStateOf(false) }

    if (course.isCrush || !isEditing) {
        ReadOnlyCourseDetailSheet(
            courseWrapper = courseWrapper,
            onDismissRequest = onDismissRequest,
            onEditClick = { isEditing = true },
            onOpenNotes = onOpenNotes,
            hazeState = hazeState
        )
    } else {
        EditableCourseDetailSheet(
            courseId = course.id,
            fallbackName = course.name,
            fallbackDay = course.day,
            currentWeek = currentWeek,
            onDismissRequest = onDismissRequest,
            onSaved = onSaved,
            onDeleteOccurrence = onDeleteOccurrence,
            onCancelEditing = { isEditing = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadOnlyCourseDetailSheet(
    courseWrapper: CourseWithWeeks,
    onDismissRequest: () -> Unit,
    onEditClick: () -> Unit,
    onOpenNotes: (Course) -> Unit,
    hazeState: dev.chrisbanes.haze.HazeState?
) {
    val course = courseWrapper.course
    val colors = appColors()
    val weeksDisplayStr = formatWeeks(courseWrapper.weeks.map { it.weekNumber })

    val weekDaysFullNames = stringArrayResource(Res.array.week_days_full_names)
    val dayStr = remember(course.day, weekDaysFullNames) {
        weekDaysFullNames.getOrNull(course.day - 1) ?: ""
    }

    val sectionSuffix = stringResource(Res.string.label_section_range_suffix)
    val timeStr = if (course.isCustomTime) {
        "${course.customStartTime} - ${course.customEndTime}"
    } else {
        "${course.startSection ?: 0}-${course.endSection ?: 0} $sectionSuffix"
    }

    AppGlassBottomSheet(
        hazeState = hazeState,
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 40.dp)
        ) {
            Text(
                text = dayStr,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = appType().titleWeight,
                    letterSpacing = 0.1.em
                ),
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = course.name,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = appType().titleWeight,
                    lineBreak = LineBreak.Heading
                ),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(appSpacing().cardGap))

            val detailRows = buildCourseDetailRows(
                course = course,
                timeStr = timeStr,
                weeksDisplayStr = weeksDisplayStr
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(appShapes().chip)
                    .border(0.5.dp, colors.divider, appShapes().chip)
            ) {
                detailRows.forEachIndexed { index, (label, value) ->
                    if (index > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    }
                    DetailRow(label = label, value = value)
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                // 课堂笔记入口：与上方 DetailRow 一致的 16dp 横向内边距对齐
                SettingItem(
                    title = stringResource(Res.string.title_course_notes),
                    subtitle = stringResource(Res.string.desc_course_notes),
                    leadingIcon = vectorResource(Res.drawable.sticky_note_2_24px),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onClick = { onOpenNotes(course) }
                )
            }

            Spacer(modifier = Modifier.height(appSpacing().sectionGap))

            val textClose = stringResource(Res.string.today_sheet_close)
            if (course.isCrush) {
                SheetActionButton(
                    text = textClose,
                    backgroundColor = colors.inputBg,
                    contentColor = colors.textPrimary,
                    onClick = onDismissRequest,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SheetActionButton(
                        text = textClose,
                        backgroundColor = colors.inputBg,
                        contentColor = colors.textPrimary,
                        onClick = onDismissRequest,
                        modifier = Modifier.weight(1f)
                    )
                    SheetActionButton(
                        text = stringResource(Res.string.today_sheet_edit),
                        backgroundColor = colors.primary,
                        contentColor = colors.textOnPrimary,
                        onClick = onEditClick,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * 可编辑详情弹窗外壳：仅负责弹层专属 ViewModelStore 与 ViewModel 解析。
 */
@Composable
private fun EditableCourseDetailSheet(
    courseId: String,
    fallbackName: String,
    fallbackDay: Int,
    currentWeek: Int?,
    onDismissRequest: () -> Unit,
    onSaved: () -> Unit,
    onDeleteOccurrence: (Int) -> Unit,
    onCancelEditing: () -> Unit
) {
    // 弹层专属 ViewModelStore：实例随编辑态开关而生灭，避免与整页编辑共用实例导致状态串味
    val sheetStore = remember { ViewModelStore() }
    DisposableEffect(sheetStore) {
        onDispose { sheetStore.clear() }
    }
    val sheetStoreOwner = remember(sheetStore) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = sheetStore
        }
    }

    CompositionLocalProvider(LocalViewModelStoreOwner provides sheetStoreOwner) {
        val viewModel: AddEditCourseViewModel = koinViewModel()
        EditableCourseDetailContent(
            courseId = courseId,
            fallbackName = fallbackName,
            fallbackDay = fallbackDay,
            currentWeek = currentWeek,
            viewModel = viewModel,
            onDismissRequest = onDismissRequest,
            onSaved = onSaved,
            onDeleteOccurrence = onDeleteOccurrence,
            onCancelEditing = onCancelEditing
        )
    }
}

@Composable
private fun buildCourseDetailRows(
    course: Course,
    timeStr: String,
    weeksDisplayStr: String
): List<Pair<String, String>> {
    val labelTime = stringResource(Res.string.today_meta_time)
    val labelRoom = stringResource(Res.string.today_meta_room)
    val labelTeacher = stringResource(Res.string.today_meta_teacher)
    val labelWeeks = stringResource(Res.string.today_meta_weeks)
    val labelCredit = stringResource(Res.string.label_credit)
    val labelAssessment = stringResource(Res.string.label_assessment_method)
    val labelIsLab = stringResource(Res.string.label_is_lab)
    val labelRemark = stringResource(Res.string.label_remark)
    return buildList {
        add(labelTime to timeStr)
        if (course.position.isNotBlank()) add(labelRoom to course.position)
        if (course.teacher.isNotBlank()) add(labelTeacher to course.teacher)
        if (weeksDisplayStr.isNotEmpty()) add(labelWeeks to weeksDisplayStr)
        course.credit?.takeIf { it.isNotBlank() }?.let { add(labelCredit to it) }
        course.assessmentMethod?.takeIf { it.isNotBlank() }?.let { add(labelAssessment to it) }
        if (course.isLab) add(labelIsLab to "✓")
        course.remark?.takeIf { it.isNotBlank() }?.let { add(labelRemark to it) }
    }
}
