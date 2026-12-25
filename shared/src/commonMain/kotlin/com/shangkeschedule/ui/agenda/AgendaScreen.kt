package com.shangkeschedule.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.ui.components.AdaptiveNavigationScaffold
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppEmptyState
import com.shangkeschedule.ui.components.AppErrorState
import com.shangkeschedule.ui.components.AppLoading
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.agenda_count_format
import shangkeschedule.shared.generated.resources.agenda_delete_message
import shangkeschedule.shared.generated.resources.agenda_delete_title
import shangkeschedule.shared.generated.resources.agenda_empty
import shangkeschedule.shared.generated.resources.agenda_lunar_format
import shangkeschedule.shared.generated.resources.confirm_delete
import shangkeschedule.shared.generated.resources.week_days_full_names

/**
 * 「日程」页：月历周条 + 当日课程/自建日程时间轴。
 *
 * 与「今日课表」页共享同一套玻璃底栏与主题 tokens；
 * 日历面板、条目卡片、创建弹窗与时间纯函数已分别拆入同包独立文件。
 */
@Composable
fun AgendaScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: AgendaViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedDate by viewModel.currentSelectedDate.collectAsStateWithLifecycle()

    var showCreateSheet by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var deletingEntry by remember { mutableStateOf<AgendaEntry?>(null) }
    val hazeState = rememberHazeState()

    Box(modifier = Modifier.fillMaxSize()) {
        AdaptiveNavigationScaffold(
            currentDestination = Destination.Schedule,
            onTabSelected = { dest -> onNavigate(dest) }
        ) { outerPadding ->
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .hazeSource(hazeState)
                ) {
                    val loadError = uiState.error
                    when {
                        loadError != null -> AppErrorState(
                            hint = loadError,
                            fillScreen = true,
                            onRetry = viewModel::retryLoad
                        )
                        !uiState.isLoaded -> AppLoading()
                        else -> AgendaContent(
                            state = uiState,
                            bottomInset = outerPadding.calculateBottomPadding(),
                            onCreate = { showCreateSheet = true },
                            onSelectDate = viewModel::selectDate,
                            onPreviousMonth = viewModel::previousMonth,
                            onNextMonth = viewModel::nextMonth,
                            onGoToToday = viewModel::goToToday,
                            onOpenMonthPicker = { showMonthPicker = true },
                            onDeleteEntry = { deletingEntry = it },
                            onToggleEntry = viewModel::toggleEntryDone
                        )
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        AgendaCreateSheet(
            initialDate = selectedDate,
            hazeState = hazeState,
            onDismiss = { showCreateSheet = false },
            onCreate = { date, title, category, allDay, start, end, location, note ->
                viewModel.addEvent(date, title, category, allDay, start, end, location, note)
                showCreateSheet = false
            }
        )
    }

    deletingEntry?.let { entry ->
        AppDangerDialog(
            onDismissRequest = { deletingEntry = null },
            title = stringResource(Res.string.agenda_delete_title),
            text = stringResource(Res.string.agenda_delete_message, entry.title),
            confirmText = stringResource(Res.string.confirm_delete),
            onConfirm = {
                viewModel.deleteEntry(entry)
                deletingEntry = null
            }
        )
    }

    if (showMonthPicker) {
        AgendaMonthPickerSheet(
            currentYear = uiState.month.year,
            currentMonth = uiState.month.month,
            today = uiState.today,
            hazeState = hazeState,
            onDismiss = { showMonthPicker = false },
            onSelectMonth = { year, month ->
                viewModel.selectMonth(year, month)
                showMonthPicker = false
            }
        )
    }
}

@Composable
private fun AgendaContent(
    state: AgendaUiState,
    bottomInset: Dp,
    onCreate: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGoToToday: () -> Unit,
    onOpenMonthPicker: () -> Unit,
    onDeleteEntry: (AgendaEntry) -> Unit,
    onToggleEntry: (AgendaEntry) -> Unit
) {
    val tokens = appColors()
    val spacing = appSpacing()
    val weekFullNames = stringArrayResource(Res.array.week_days_full_names)
    var monthExpanded by rememberSaveable { mutableStateOf(false) }

    // 每 30 秒刷新当前分钟，用于「已结束 / 进行中」状态实时翻转
    var nowMinutes by remember { mutableIntStateOf(currentMinutesOfDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMinutes = currentMinutesOfDay()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        AgendaDatePanel(
            state = state,
            expanded = monthExpanded,
            onToggleExpanded = { monthExpanded = !monthExpanded },
            onSelectDate = { date ->
                onSelectDate(date)
                monthExpanded = false
            },
            onShiftMonth = { delta ->
                if (delta > 0) onNextMonth() else onPreviousMonth()
            },
            onOpenMonthPicker = onOpenMonthPicker,
            onGoToToday = {
                onGoToToday()
                monthExpanded = false
            }
        )

        AgendaDayHeader(
            state = state,
            weekFullNames = weekFullNames,
            onCreate = onCreate,
            modifier = Modifier.padding(
                start = spacing.pageHorizontal,
                end = spacing.pageHorizontal,
                top = 4.dp
            )
        )

        Text(
            text = stringResource(Res.string.agenda_lunar_format, state.lunarText) +
                " · " + stringResource(Res.string.agenda_count_format, state.entries.size),
            fontSize = appType().caption,
            color = tokens.textSecondary,
            modifier = Modifier.padding(
                start = spacing.pageHorizontal,
                end = spacing.pageHorizontal,
                top = 2.dp,
                bottom = 6.dp
            )
        )

        if (state.entries.isEmpty()) {
            AppEmptyState(
                hint = stringResource(Res.string.agenda_empty),
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            val grouped = remember(state.entries) {
                state.entries.groupBy(::entryGroup).toSortedMap()
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = spacing.pageHorizontal,
                    end = spacing.pageHorizontal,
                    top = 4.dp,
                    bottom = bottomInset + spacing.contentBottom
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                grouped.forEach { (group, entries) ->
                    item(key = "group_$group") {
                        AgendaGroupHeader(group = group, count = entries.size)
                    }
                    items(
                        items = entries,
                        key = { entry ->
                            when {
                                entry.isCourse -> "course_${entry.id}"
                                entry.source == AgendaEntrySource.TODO -> "todo_${entry.id}"
                                else -> "event_${entry.id}"
                            }
                        }
                    ) { entry ->
                        Box(modifier = Modifier.animateItem()) {
                            AgendaEntryRow(
                                entry = entry,
                                selectedDate = state.selectedDate,
                                today = state.today,
                                nowMinutes = nowMinutes,
                                onDelete = { onDeleteEntry(entry) },
                                onToggleDone = { onToggleEntry(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}
