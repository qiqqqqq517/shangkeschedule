package com.shangkeschedule.ui.settings.quickactions.delete

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.AppSectionHeader
import com.shangkeschedule.ui.components.AppSnackbarHost
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.DateRangePickerModal
import com.shangkeschedule.ui.settings.quickactions.asString
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_clear_dates
import shangkeschedule.shared.generated.resources.action_confirm
import shangkeschedule.shared.generated.resources.action_deselect_all
import shangkeschedule.shared.generated.resources.action_select_all
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.calendar_today_24px
import shangkeschedule.shared.generated.resources.close_24px
import shangkeschedule.shared.generated.resources.confirm_delete
import shangkeschedule.shared.generated.resources.course_time_day_section_details_tweak
import shangkeschedule.shared.generated.resources.course_time_day_time_details_tweak
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.dialog_delete_confirm_msg
import shangkeschedule.shared.generated.resources.filter_list_24px
import shangkeschedule.shared.generated.resources.hint_affected_count
import shangkeschedule.shared.generated.resources.hint_no_selection
import shangkeschedule.shared.generated.resources.item_quick_delete
import shangkeschedule.shared.generated.resources.label_day_of_week
import shangkeschedule.shared.generated.resources.label_dimension_dates
import shangkeschedule.shared.generated.resources.label_dimension_weeks_days
import shangkeschedule.shared.generated.resources.label_none
import shangkeschedule.shared.generated.resources.label_weeks_format
import shangkeschedule.shared.generated.resources.list_separator
import shangkeschedule.shared.generated.resources.quick_delete_dialog_select_date_title
import shangkeschedule.shared.generated.resources.quick_delete_filter_date_range_hint
import shangkeschedule.shared.generated.resources.quick_delete_filter_weeks_days_hint
import shangkeschedule.shared.generated.resources.quick_delete_label_days_prefix
import shangkeschedule.shared.generated.resources.title_current_week
import shangkeschedule.shared.generated.resources.title_select_weeks
import shangkeschedule.shared.generated.resources.week_days_full_names

/**
 * 快速删除界面：支持按“周次+星期”或“日期范围”筛选并批量清理课程。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickDeleteScreen(
    onBack: () -> Unit,
    viewModel: QuickDeleteViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    val snackbarHostState = remember { SnackbarHostState() }

    val sheetState = rememberModalBottomSheetState()
    var showFilterSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    // 悬浮面板玻璃：主内容 hazeSource，筛选面板背板模糊
    val hazeState = rememberHazeState()
    val successText = uiState.successMessage?.asString()
    val errorText = uiState.errorMessage?.asString()

    LaunchedEffect(successText, errorText) {
        successText?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.resetMessages()
        }
        errorText?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.resetMessages()
        }
    }

    Box(modifier = Modifier.fillMaxSize().hazeSource(hazeState)) {
        Scaffold(
            snackbarHost = { AppSnackbarHost(snackbarHostState) },
            topBar = {
                AppTopAppBar(
                    title = { Text(stringResource(Res.string.item_quick_delete)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(vectorResource(Res.drawable.arrow_back_24px), stringResource(Res.string.a11y_back))
                        }
                    }
                )
            },
            bottomBar = {
                if (uiState.affectedCourses.isNotEmpty()) {
                    QuickDeleteBottomBar(
                        enabled = !uiState.isLoading,
                        onDeleteClick = { showConfirmDialog = true }
                    )
                }
            }
        ) { padding ->
            QuickDeleteContentList(
                padding = padding,
                uiState = uiState,
                weekDays = weekDays,
                onOpenWeeksDaysFilter = { showFilterSheet = true },
                onClearWeeksDays = viewModel::clearWeeksAndDays,
                onOpenDateRangePicker = { showDateRangePicker = true },
                onClearDateRange = viewModel::clearDateRange
            )
        }

        if (showConfirmDialog) {
            AppDangerDialog(
                onDismissRequest = { showConfirmDialog = false },
                title = stringResource(Res.string.confirm_delete),
                text = stringResource(Res.string.dialog_delete_confirm_msg),
                confirmText = stringResource(Res.string.confirm_delete),
                onConfirm = {
                    showConfirmDialog = false
                    viewModel.executeDelete()
                },
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = { showConfirmDialog = false }
            )
        }

        if (showFilterSheet) {
            FilterBottomSheet(
                hazeState = hazeState,
                sheetState = sheetState,
                uiState = uiState,
                viewModel = viewModel,
                onDismiss = { showFilterSheet = false }
            )
        }

        if (showDateRangePicker) {
            DateRangePickerModal(
                title = stringResource(Res.string.quick_delete_dialog_select_date_title),
                onDismiss = { showDateRangePicker = false },
                onConfirm = { start, end ->
                    viewModel.setDateRange(start, end)
                    showDateRangePicker = false
                }
            )
        }
    }
}

@Composable
private fun QuickDeleteBottomBar(
    enabled: Boolean,
    onDeleteClick: () -> Unit
) {
    Surface(tonalElevation = 8.dp, shadowElevation = 8.dp) {
        // 删除执行期禁用按钮（v3.54.0），防止慢设备上重复触发确认
        Button(
            onClick = onDeleteClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(appSpacing().cardInner),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = appColors().danger,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) {
            Icon(vectorResource(Res.drawable.delete_24px), null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(Res.string.confirm_delete))
        }
    }
}

@Composable
private fun QuickDeleteContentList(
    padding: PaddingValues,
    uiState: QuickDeleteUiState,
    weekDays: List<String>,
    onOpenWeeksDaysFilter: () -> Unit,
    onClearWeeksDays: () -> Unit,
    onOpenDateRangePicker: () -> Unit,
    onClearDateRange: () -> Unit
) {
    // LazyColumn 的 content 是 LazyListScope（非 composable），必须在外部读取动效令牌
    val deleteMotion = LocalAppMotion.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = appSpacing().pageHorizontal),
        verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
    ) {
        item {
            Spacer(Modifier.height(appSpacing().sectionTitleGap))
            AppSectionHeader(stringResource(Res.string.label_dimension_weeks_days))
            WeeksDaysFilterCard(
                selectedWeeks = uiState.selectedWeeks,
                selectedDays = uiState.selectedDays,
                weekDays = weekDays,
                onClick = onOpenWeeksDaysFilter,
                onClear = onClearWeeksDays
            )
        }

        item {
            AppSectionHeader(stringResource(Res.string.label_dimension_dates))
            DateRangeFilterCard(
                startDate = uiState.startDate?.toString(),
                endDate = uiState.endDate?.toString(),
                onClick = onOpenDateRangePicker,
                onClear = onClearDateRange
            )
        }

        item {
            val count = uiState.affectedCourses.size
            Text(
                text = if (count > 0) stringResource(Res.string.hint_affected_count, count)
                else stringResource(Res.string.hint_no_selection),
                color = if (count > 0) appColors().danger else appColors().textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = appType().emphasisWeight,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // 列表增删补位：「减弱动态效果」下退化为瞬切
        items(
            items = uiState.affectedCourses,
            key = { it.courseWithWeeks.course.id + "#" + it.targetWeek }
        ) { previewItem ->
            Box(modifier = if (deleteMotion.reduceMotion) Modifier else Modifier.animateItem()) {
                DeletePreviewCard(previewItem.courseWithWeeks, previewItem.targetWeek)
            }
        }

        item { Spacer(Modifier.height(100.dp)) }
    }
}

@Composable
private fun WeeksDaysFilterCard(
    selectedWeeks: Set<Int>,
    selectedDays: Set<Int>,
    weekDays: List<String>,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    AppCard(
        onClick = onClick,
        modifier = Modifier.padding(vertical = appSpacing().sectionTitleGap)
    ) {
        Row(
            modifier = Modifier.padding(appSpacing().cardInner).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(vectorResource(Res.drawable.filter_list_24px), null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            WeeksDaysFilterSummary(
                selectedWeeks = selectedWeeks,
                selectedDays = selectedDays,
                weekDays = weekDays,
                modifier = Modifier.weight(1f)
            )
            if (selectedWeeks.isNotEmpty() || selectedDays.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(
                        vectorResource(Res.drawable.close_24px),
                        contentDescription = stringResource(Res.string.action_deselect_all),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeksDaysFilterSummary(
    selectedWeeks: Set<Int>,
    selectedDays: Set<Int>,
    weekDays: List<String>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        if (selectedWeeks.isEmpty() || selectedDays.isEmpty()) {
            Text(
                text = stringResource(Res.string.quick_delete_filter_weeks_days_hint),
                color = appColors().textSecondary
            )
            return@Column
        }
        val weeksContent = selectedWeeks.sorted().joinToString(", ")
        Text(
            text = stringResource(Res.string.label_weeks_format, weeksContent),
            style = MaterialTheme.typography.bodyMedium
        )
        // 列表分隔符随语言变化（zh 顿号 / en 半角逗号+空格），不得写死
        val daySeparator = stringResource(Res.string.list_separator)
        val daysContent = selectedDays.sorted().joinToString(daySeparator) {
            weekDays.getOrNull(it - 1).orEmpty()
        }
        Text(
            text = stringResource(Res.string.quick_delete_label_days_prefix, daysContent),
            style = MaterialTheme.typography.bodySmall,
            color = appColors().textSecondary
        )
    }
}

@Composable
private fun DateRangeFilterCard(
    startDate: String?,
    endDate: String?,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    val hasRange = startDate != null && endDate != null
    val dateText = if (hasRange) {
        "$startDate ~ $endDate"
    } else {
        stringResource(Res.string.quick_delete_filter_date_range_hint)
    }
    AppCard(
        onClick = onClick,
        modifier = Modifier.padding(vertical = appSpacing().sectionTitleGap)
    ) {
        Row(
            modifier = Modifier.padding(appSpacing().cardInner).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(vectorResource(Res.drawable.calendar_today_24px), null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(
                text = dateText,
                modifier = Modifier.weight(1f),
                color = if (startDate != null) appColors().textPrimary else appColors().textSecondary
            )
            if (startDate != null) {
                IconButton(onClick = onClear) {
                    Icon(
                        vectorResource(Res.drawable.close_24px),
                        contentDescription = stringResource(Res.string.action_clear_dates),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * 底部筛选抽屉，包含周次多选和星期多选。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    hazeState: dev.chrisbanes.haze.HazeState? = null,
    sheetState: SheetState,
    uiState: QuickDeleteUiState,
    viewModel: QuickDeleteViewModel,
    onDismiss: () -> Unit
) {
    val weekDays = stringArrayResource(Res.array.week_days_full_names)

    AppGlassBottomSheet(
        hazeState = hazeState,
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = appSpacing().pageHorizontal)
                .padding(bottom = appSpacing().contentBottom)
                .verticalScroll(rememberScrollState())
        ) {
            Text(stringResource(Res.string.title_select_weeks), style = MaterialTheme.typography.titleMedium)

            FlowRow(
                modifier = Modifier.padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (week in 1..uiState.semesterTotalWeeks.coerceAtLeast(1)) {
                    FilterChip(
                        selected = uiState.selectedWeeks.contains(week),
                        onClick = { viewModel.toggleWeek(week) },
                        label = {
                            Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                                Text(week.toString())
                            }
                        }
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), thickness = 0.5.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(Res.string.label_day_of_week), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    if (uiState.selectedDays.size == 7) viewModel.clearAllDays() else viewModel.selectAllDays()
                }) {
                    Text(
                        if (uiState.selectedDays.size == 7) stringResource(Res.string.action_deselect_all)
                        else stringResource(Res.string.action_select_all)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (day in 1..7) {
                    FilterChip(
                        selected = uiState.selectedDays.contains(day),
                        onClick = { viewModel.toggleDay(day) },
                        label = {
                            Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                                Text(weekDays.getOrNull(day - 1).orEmpty())
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(appSpacing().sectionGap))
            AppDialogActions(
                confirmText = stringResource(Res.string.action_confirm),
                onConfirm = onDismiss
            )
        }
    }
}

/**
 * 待删除课程的预览卡片，显示课程名称、具体周次和节次/时间信息。
 */
@Composable
fun DeletePreviewCard(
    courseWithWeeks: CourseWithWeeks,
    targetWeek: Int
) {
    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    val course = courseWithWeeks.course

    Card(
        colors = CardDefaults.cardColors(containerColor = appColors().dangerSoft.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(0.5.dp, appColors().danger.copy(alpha = 0.3f))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = appColors().danger,
                    fontWeight = appType().emphasisWeight
                )

                val weekText = stringResource(Res.string.title_current_week, targetWeek.toString())
                val dayString = weekDays.getOrNull(course.day - 1).orEmpty()
                val detailsText = if (course.isCustomTime) {
                    stringResource(
                        Res.string.course_time_day_time_details_tweak,
                        dayString,
                        course.customStartTime ?: stringResource(Res.string.label_none),
                        course.customEndTime ?: stringResource(Res.string.label_none)
                    )
                } else {
                    stringResource(
                        Res.string.course_time_day_section_details_tweak,
                        dayString,
                        (course.startSection ?: 0).toString(),
                        (course.endSection ?: 0).toString()
                    )
                }

                Text(
                    text = "$weekText · $detailsText",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Icon(vectorResource(Res.drawable.delete_24px), null, tint = appColors().danger.copy(alpha = 0.5f))
        }
    }
}
