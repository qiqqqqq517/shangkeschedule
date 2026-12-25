package com.shangkeschedule.ui.settings.quickactions.tweaks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.repository.CourseTableRepository.TweakMode
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppEmptyState
import com.shangkeschedule.ui.components.AppSnackbarHost
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.CourseTablePickerDialog
import com.shangkeschedule.ui.components.DatePickerModal
import com.shangkeschedule.ui.components.TelegramMenu
import com.shangkeschedule.ui.components.TelegramMenuItem
import com.shangkeschedule.ui.settings.quickactions.asString
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_arrow
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.a11y_save_tweak
import shangkeschedule.shared.generated.resources.action_select_table
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.arrow_downward_24px
import shangkeschedule.shared.generated.resources.arrow_drop_down_24px
import shangkeschedule.shared.generated.resources.arrow_forward_24px
import shangkeschedule.shared.generated.resources.check_24px
import shangkeschedule.shared.generated.resources.confirm_delete
import shangkeschedule.shared.generated.resources.course_time_day_section_details_tweak
import shangkeschedule.shared.generated.resources.course_time_day_time_details_tweak
import shangkeschedule.shared.generated.resources.date_format_month_day
import shangkeschedule.shared.generated.resources.dialog_text_confirm_tweak_clear_target
import shangkeschedule.shared.generated.resources.dialog_text_confirm_tweak_exchange
import shangkeschedule.shared.generated.resources.dialog_text_confirm_tweak_merge
import shangkeschedule.shared.generated.resources.dialog_text_confirm_tweak_overwrite
import shangkeschedule.shared.generated.resources.dialog_title_confirm_tweak
import shangkeschedule.shared.generated.resources.dialog_title_select_export_table
import shangkeschedule.shared.generated.resources.double_arrow_24px
import shangkeschedule.shared.generated.resources.error_tweak_empty_both
import shangkeschedule.shared.generated.resources.label_select_tweak_table
import shangkeschedule.shared.generated.resources.label_tweak_from_date
import shangkeschedule.shared.generated.resources.label_tweak_to_date
import shangkeschedule.shared.generated.resources.sync_alt_24px
import shangkeschedule.shared.generated.resources.text_error
import shangkeschedule.shared.generated.resources.text_no_course
import shangkeschedule.shared.generated.resources.text_tweak_hint
import shangkeschedule.shared.generated.resources.title_tweak_from_course
import shangkeschedule.shared.generated.resources.title_tweak_schedule
import shangkeschedule.shared.generated.resources.title_tweak_to_course
import shangkeschedule.shared.generated.resources.tweak_action_confirm_clear
import shangkeschedule.shared.generated.resources.tweak_mode_exchange
import shangkeschedule.shared.generated.resources.tweak_mode_merge
import shangkeschedule.shared.generated.resources.tweak_mode_overwrite
import shangkeschedule.shared.generated.resources.week_days_full_names

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TweakScheduleScreen(
    onBack: () -> Unit,
    viewModel: TweakScheduleViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCourseTablePicker by remember { mutableStateOf(false) }
    var showFromDatePicker by remember { mutableStateOf(false) }
    var showToDatePicker by remember { mutableStateOf(false) }
    // 调课执行前二次确认（批量移动课程，不可撤销）
    var showConfirmMove by remember { mutableStateOf(false) }

    val titleTweakSchedule = stringResource(Res.string.title_tweak_schedule)
    val a11yBack = stringResource(Res.string.a11y_back)
    val a11ySaveTweak = stringResource(Res.string.a11y_save_tweak)
    val labelSelectTweakTable = stringResource(Res.string.label_select_tweak_table)
    val actionSelectTable = stringResource(Res.string.action_select_table)
    val labelTweakFromDate = stringResource(Res.string.label_tweak_from_date)
    val labelTweakToDate = stringResource(Res.string.label_tweak_to_date)
    val textTweakHint = stringResource(Res.string.text_tweak_hint)
    val titleTweakFromCourse = stringResource(Res.string.title_tweak_from_course)
    val titleTweakToCourse = stringResource(Res.string.title_tweak_to_course)
    val dialogTitleSelectExportTable = stringResource(Res.string.dialog_title_select_export_table)
    val a11yArrow = stringResource(Res.string.a11y_arrow)

    val errorMessageText = uiState.errorMessage?.asString()
    val successMessageText = uiState.successMessage?.asString()

    LaunchedEffect(errorMessageText) {
        errorMessageText?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.resetMessages()
        }
    }
    LaunchedEffect(successMessageText) {
        successMessageText?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.resetMessages()
        }
    }

    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        topBar = {
            AppTopAppBar(
                title = { Text(titleTweakSchedule) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = a11yBack
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showConfirmMove = true }) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.check_24px),
                            contentDescription = a11ySaveTweak
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(
                start = appSpacing().pageHorizontal,
                end = appSpacing().pageHorizontal,
                top = appSpacing().pageTop,
                bottom = appSpacing().contentBottom
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = labelSelectTweakTable, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showCourseTablePicker = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = uiState.selectedCourseTable?.name ?: actionSelectTable)
                            Icon(
                                imageVector = vectorResource(Res.drawable.arrow_forward_24px),
                                contentDescription = actionSelectTable,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    DateButton(
                        label = labelTweakFromDate,
                        date = uiState.fromDate,
                        onClick = { showFromDatePicker = true }
                    )
                    DateButton(
                        label = labelTweakToDate,
                        date = uiState.toDate,
                        onClick = { showToDatePicker = true }
                    )
                }
            }
            item {
                Text(
                    text = textTweakHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors().textSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                TweakCoursesComparisonSection(
                    uiState = uiState,
                    titleFrom = titleTweakFromCourse,
                    titleTo = titleTweakToCourse,
                    a11yArrow = a11yArrow,
                    onModeSelected = viewModel::onTweakModeChanged
                )
            }
        }
    }

    TweakConfirmAndPickerDialogs(
        uiState = uiState,
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
        dialogTitleSelectExportTable = dialogTitleSelectExportTable,
        showConfirmMove = showConfirmMove,
        onDismissConfirmMove = { showConfirmMove = false },
        showCourseTablePicker = showCourseTablePicker,
        onDismissCourseTablePicker = { showCourseTablePicker = false },
        showFromDatePicker = showFromDatePicker,
        onDismissFromDatePicker = { showFromDatePicker = false },
        showToDatePicker = showToDatePicker,
        onDismissToDatePicker = { showToDatePicker = false }
    )
}

@Composable
private fun TweakCoursesComparisonSection(
    uiState: TweakScheduleUiState,
    titleFrom: String,
    titleTo: String,
    a11yArrow: String,
    onModeSelected: (TweakMode) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isLandscape = maxWidth > maxHeight
        val (modeIcon, _) = getTweakModeDisplayInfo(uiState.tweakMode)

        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(appSpacing().cardGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CourseDisplayCard(
                    modifier = Modifier.weight(1f),
                    title = titleFrom,
                    courses = uiState.fromCourses
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TweakModeSelector(
                        currentMode = uiState.tweakMode,
                        onModeSelected = onModeSelected
                    )
                    Icon(
                        imageVector = modeIcon,
                        contentDescription = a11yArrow,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                CourseDisplayCard(
                    modifier = Modifier.weight(1f),
                    title = titleTo,
                    courses = uiState.toCourses
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
            ) {
                CourseDisplayCard(title = titleFrom, courses = uiState.fromCourses)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val verticalIcon = when (uiState.tweakMode) {
                        TweakMode.EXCHANGE -> vectorResource(Res.drawable.sync_alt_24px)
                        TweakMode.OVERWRITE -> vectorResource(Res.drawable.double_arrow_24px)
                        TweakMode.MERGE -> vectorResource(Res.drawable.arrow_downward_24px)
                    }
                    val rotationAngle = if (uiState.tweakMode != TweakMode.MERGE) 90f else 0f
                    Icon(
                        imageVector = verticalIcon,
                        contentDescription = a11yArrow,
                        modifier = Modifier
                            .size(32.dp)
                            .rotate(rotationAngle),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    TweakModeSelector(
                        currentMode = uiState.tweakMode,
                        onModeSelected = onModeSelected
                    )
                }
                CourseDisplayCard(title = titleTo, courses = uiState.toCourses)
            }
        }
    }
}

@Composable
private fun TweakConfirmAndPickerDialogs(
    uiState: TweakScheduleUiState,
    viewModel: TweakScheduleViewModel,
    snackbarHostState: SnackbarHostState,
    dialogTitleSelectExportTable: String,
    showConfirmMove: Boolean,
    onDismissConfirmMove: () -> Unit,
    showCourseTablePicker: Boolean,
    onDismissCourseTablePicker: () -> Unit,
    showFromDatePicker: Boolean,
    onDismissFromDatePicker: () -> Unit,
    showToDatePicker: Boolean,
    onDismissToDatePicker: () -> Unit
) {
    if (showConfirmMove) {
        TweakConfirmMoveDialog(
            uiState = uiState,
            viewModel = viewModel,
            snackbarHostState = snackbarHostState,
            onDismiss = onDismissConfirmMove
        )
    }

    if (showCourseTablePicker) {
        CourseTablePickerDialog(
            title = dialogTitleSelectExportTable,
            onDismissRequest = onDismissCourseTablePicker,
            onTableSelected = {
                viewModel.onCourseTableSelected(it)
                onDismissCourseTablePicker()
            }
        )
    }

    if (showFromDatePicker) {
        DatePickerModal(
            onDateSelected = { it?.let { ms -> viewModel.onFromDateSelected(ms.toLocalDate()) } },
            onDismiss = onDismissFromDatePicker
        )
    }

    if (showToDatePicker) {
        DatePickerModal(
            onDateSelected = { it?.let { ms -> viewModel.onToDateSelected(ms.toLocalDate()) } },
            onDismiss = onDismissToDatePicker
        )
    }
}

@Composable
private fun TweakConfirmMoveDialog(
    uiState: TweakScheduleUiState,
    viewModel: TweakScheduleViewModel,
    snackbarHostState: SnackbarHostState,
    onDismiss: () -> Unit
) {
    val fromCount = uiState.fromCourses.size
    val toCount = uiState.toCourses.size
    val isEmptyClearOverwrite = uiState.tweakMode == TweakMode.OVERWRITE && fromCount == 0 && toCount > 0
    val isNoOp = (fromCount == 0 && toCount == 0) || (uiState.tweakMode == TweakMode.MERGE && fromCount == 0)
    if (isNoOp) {
        val emptyMsg = stringResource(Res.string.error_tweak_empty_both)
        LaunchedEffect(Unit) {
            onDismiss()
            snackbarHostState.showSnackbar(emptyMsg)
        }
        return
    }
    val confirmText = when (uiState.tweakMode) {
        TweakMode.MERGE -> stringResource(Res.string.dialog_text_confirm_tweak_merge, fromCount)
        TweakMode.OVERWRITE -> if (isEmptyClearOverwrite) {
            stringResource(Res.string.dialog_text_confirm_tweak_clear_target, toCount)
        } else {
            stringResource(Res.string.dialog_text_confirm_tweak_overwrite, fromCount, toCount)
        }
        TweakMode.EXCHANGE -> stringResource(
            Res.string.dialog_text_confirm_tweak_exchange,
            fromCount,
            toCount
        )
    }
    AppDangerDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.dialog_title_confirm_tweak),
        text = confirmText,
        confirmText = if (isEmptyClearOverwrite) {
            stringResource(Res.string.tweak_action_confirm_clear)
        } else {
            stringResource(Res.string.confirm_delete)
        },
        onConfirm = {
            onDismiss()
            viewModel.moveCourses(
                allowClearTarget = isEmptyClearOverwrite,
                expectedFromCount = fromCount,
                expectedToCount = toCount
            )
        }
    )
}

@Composable
private fun TweakModeSelector(currentMode: TweakMode, onModeSelected: (TweakMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val (_, label) = getTweakModeDisplayInfo(currentMode)

    Box {
        TextButton(onClick = { expanded = true }) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Icon(vectorResource(Res.drawable.arrow_drop_down_24px), contentDescription = null)
        }
        TelegramMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TweakMode.entries.forEach { mode ->
                val (mIcon, mLabel) = getTweakModeDisplayInfo(mode)
                TelegramMenuItem(
                    icon = mIcon,
                    text = mLabel,
                    onClick = {
                        onModeSelected(mode)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun getTweakModeDisplayInfo(mode: TweakMode): Pair<ImageVector, String> = when (mode) {
    TweakMode.MERGE ->
        vectorResource(Res.drawable.arrow_forward_24px) to stringResource(Res.string.tweak_mode_merge)
    TweakMode.OVERWRITE ->
        vectorResource(Res.drawable.double_arrow_24px) to stringResource(Res.string.tweak_mode_overwrite)
    TweakMode.EXCHANGE ->
        vectorResource(Res.drawable.sync_alt_24px) to stringResource(Res.string.tweak_mode_exchange)
}

@Composable
fun CourseDisplayCard(title: String, courses: List<CourseWithWeeks>, modifier: Modifier = Modifier) {
    val textNoCourse = stringResource(Res.string.text_no_course)
    val sectionFormatRes = Res.string.course_time_day_section_details_tweak
    val customTimeFormatRes = Res.string.course_time_day_time_details_tweak

    AppCard(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = appSpacing().cardInner, vertical = appSpacing().cardInner)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp)) {
                if (courses.isEmpty()) {
                    item {
                        AppEmptyState(
                            hint = textNoCourse,
                            modifier = Modifier.fillMaxWidth(),
                            fillScreen = false
                        )
                    }
                } else {
                    items(courses, key = { it.course.id }) { courseWithWeeks: CourseWithWeeks ->
                        val course = courseWithWeeks.course
                        val dayString = getLocalizedDayString(course.day)
                        val detailsText = if (course.isCustomTime) {
                            stringResource(
                                customTimeFormatRes,
                                dayString,
                                course.customStartTime ?: "??:??",
                                course.customEndTime ?: "??:??"
                            )
                        } else {
                            stringResource(
                                sectionFormatRes,
                                dayString,
                                (course.startSection ?: 0).toString(),
                                (course.endSection ?: 0).toString()
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(text = course.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = detailsText,
                                style = MaterialTheme.typography.bodySmall,
                                color = appColors().textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateButton(label: String, date: LocalDate, onClick: () -> Unit) {
    val dateDisplay = stringResource(
        Res.string.date_format_month_day,
        date.month.number,
        date.day
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = appColors().textSecondary
        )
        TextButton(onClick = onClick) { Text(text = dateDisplay, style = MaterialTheme.typography.titleMedium) }
    }
}

private fun Long.toLocalDate(): LocalDate =
    Instant.fromEpochMilliseconds(this)
        .toLocalDateTime(TimeZone.currentSystemDefault())
        .date

@Composable
private fun getLocalizedDayString(day: Int): String {
    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    return if (day in 1..7) weekDays[day - 1] else stringResource(Res.string.text_error)
}
