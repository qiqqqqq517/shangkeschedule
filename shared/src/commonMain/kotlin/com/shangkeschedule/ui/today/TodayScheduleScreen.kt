package com.shangkeschedule.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.data.db.main.TodoItem
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.repository.GradeSummary
import com.shangkeschedule.ui.components.AdaptiveNavigationScaffold
import com.shangkeschedule.ui.components.AppEmptyState
import com.shangkeschedule.ui.components.AppErrorState
import com.shangkeschedule.ui.components.AppLoading
import com.shangkeschedule.ui.components.AppPageHeader
import com.shangkeschedule.ui.components.ThemedLoadingIndicator
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.LocalThemePreset
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.softWash
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.date_format_year_month_day
import shangkeschedule.shared.generated.resources.nav_today
import shangkeschedule.shared.generated.resources.next_card_label_agenda
import shangkeschedule.shared.generated.resources.next_card_today_ended
import shangkeschedule.shared.generated.resources.next_card_tomorrow_time
import shangkeschedule.shared.generated.resources.status_semester_ended
import shangkeschedule.shared.generated.resources.text_courses_count
import shangkeschedule.shared.generated.resources.text_no_courses_today
import shangkeschedule.shared.generated.resources.title_current_week
import shangkeschedule.shared.generated.resources.title_semester_not_set
import shangkeschedule.shared.generated.resources.title_today_courses
import shangkeschedule.shared.generated.resources.title_vacation_until_start
import shangkeschedule.shared.generated.resources.week_days_full_names

private const val DEFAULT_DAYS_ZERO = "0"
private const val DEFAULT_OVERDUE_DAYS = 1

/**
 * 今日课表页主入口。
 * 皮肤定义、下节课卡、时间轴与次级区段已分别拆至同包独立文件。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScheduleScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: TodayScheduleViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridStyle by viewModel.gridStyle.collectAsStateWithLifecycle()
    val gradeSummary by viewModel.gradeSummary.collectAsStateWithLifecycle()
    val isDark = LocalIsDarkTheme.current
    val themePreset = LocalThemePreset.current

    var refreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()
    val pullToRefreshState = rememberPullToRefreshState()
    val hazeState = rememberHazeState()

    Box(modifier = Modifier.fillMaxSize()) {
        AdaptiveNavigationScaffold(
            currentDestination = Destination.TodaySchedule,
            onTabSelected = { dest -> onNavigate(dest) }
        ) { outerPadding ->
            Scaffold(
                modifier = Modifier,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .hazeSource(hazeState)
                ) {
                    val stateFadeMs = LocalAppMotion.current.tokens.statusFadeMs
                    AnimatedContent(
                        targetState = uiState,
                        contentKey = { it::class },
                        transitionSpec = {
                            fadeIn(tween(stateFadeMs)) togetherWith fadeOut(tween(stateFadeMs))
                        },
                        label = "todayStateSwap"
                    ) { todayState ->
                        when (val state = todayState) {
                            is TodayUiState.Loading -> AppLoading()
                            is TodayUiState.Error -> AppErrorState(
                                hint = state.message,
                                fillScreen = true,
                                onRetry = viewModel::refresh
                            )
                            is TodayUiState.Success -> {
                                PullToRefreshBox(
                                    isRefreshing = refreshing,
                                    onRefresh = {
                                        refreshScope.launch {
                                            refreshing = true
                                            viewModel.refresh()
                                            delay(520)
                                            refreshing = false
                                        }
                                    },
                                    state = pullToRefreshState,
                                    modifier = Modifier.fillMaxSize(),
                                    indicator = {
                                        val pullProgress = pullToRefreshState.distanceFraction
                                        AnimatedVisibility(
                                            visible = refreshing || pullProgress > 0.01f,
                                            enter = fadeIn() + scaleIn(initialScale = 0.6f),
                                            exit = fadeOut() + scaleOut(targetScale = 0.6f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopCenter)
                                                    .padding(top = 14.dp)
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(appColors().cardBg),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                ThemedLoadingIndicator()
                                            }
                                        }
                                    }
                                ) {
                                    TodayContent(
                                        state = state,
                                        bottomInset = outerPadding.calculateBottomPadding(),
                                        gridStyle = gridStyle,
                                        isDark = isDark,
                                        onToggleTodo = viewModel::toggleTodo,
                                        onToggleEventDone = viewModel::toggleEventDone,
                                        onEditTodo = { onNavigate(Destination.Schedule) },
                                        onNavigateWeekly = { onNavigate(Destination.CourseSchedule) },
                                        onEditCourse = { courseId ->
                                            onNavigate(Destination.AddEditCourse(courseId))
                                        },
                                        gradeSummary = gradeSummary,
                                        onOpenGrades = { onNavigate(Destination.Grade) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TodayContent(
    state: TodayUiState.Success,
    bottomInset: Dp,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    onToggleTodo: (String, Boolean) -> Unit,
    onToggleEventDone: (String, Boolean) -> Unit,
    onEditTodo: (TodoItem) -> Unit,
    onNavigateWeekly: () -> Unit = {},
    onEditCourse: (String) -> Unit = {},
    gradeSummary: GradeSummary = GradeSummary(null, null, 0.0, 0, 0),
    onOpenGrades: () -> Unit = {},
    presetOverride: AppThemePreset? = null,
    nowOverride: LocalTime? = null
) {
    var currentTime by remember(nowOverride) {
        mutableStateOf(
            nowOverride ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time
        )
    }

    LaunchedEffect(nowOverride) {
        if (nowOverride != null) return@LaunchedEffect
        while (true) {
            delay(60_000)
            currentTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time
        }
    }

    val scrollState = rememberLazyListState()
    val themePreset = presetOverride ?: LocalThemePreset.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = appSpacing().pageHorizontal)
    ) {
        val weekDays = stringArrayResource(Res.array.week_days_full_names)
        val formattedDate = stringResource(
            Res.string.date_format_year_month_day,
            state.today.year.toString(),
            state.today.month.number.toString(),
            state.today.day.toString()
        )
        val dateStr = remember(state.today, weekDays, formattedDate) {
            val weekDayName = weekDays.getOrNull(state.today.dayOfWeek.isoDayNumber - 1).orEmpty()
            "$formattedDate $weekDayName"
        }

        val subTitle = when (state.status) {
            TodayStatus.NoSemesterConfig -> stringResource(Res.string.title_semester_not_set)
            TodayStatus.Vacation -> {
                val days = if (state.startDate != null) {
                    state.today.daysUntil(state.startDate).toString()
                } else DEFAULT_DAYS_ZERO
                stringResource(Res.string.title_vacation_until_start, days)
            }
            TodayStatus.SemesterEnded -> {
                val overdueDays = if (state.startDate != null) {
                    val targetDayOfWeek = DayOfWeek(state.firstDayOfWeek.coerceIn(1, 7))
                    val daysShift = (state.startDate.dayOfWeek.ordinal - targetDayOfWeek.ordinal + 7) % 7
                    val firstWeekStart = LocalDate.fromEpochDays(state.startDate.toEpochDays() - daysShift)
                    val semesterEndDate = LocalDate.fromEpochDays(
                        firstWeekStart.toEpochDays() + (state.totalWeeks * 7) - 1
                    )
                    semesterEndDate.daysUntil(state.today).coerceAtLeast(DEFAULT_OVERDUE_DAYS)
                } else {
                    DEFAULT_OVERDUE_DAYS
                }
                stringResource(Res.string.status_semester_ended, overdueDays)
            }
            TodayStatus.Normal -> stringResource(Res.string.title_current_week, state.weekIndex.toString())
        }

        val skin = when (themePreset) {
            AppThemePreset.SOFT -> SoftTodaySkin
            AppThemePreset.IOS -> Ios26TodaySkin
            AppThemePreset.CLAUDE -> ClaudeTodaySkin
        }
        TodayThemeContent(
            skin = skin,
            state = state,
            gridStyle = gridStyle,
            isDark = isDark,
            now = currentTime,
            bottomInset = bottomInset,
            statusText = subTitle,
            dateText = dateStr,
            scrollState = scrollState,
            onOpenWeeklySchedule = onNavigateWeekly,
            onEditCourse = onEditCourse,
            onToggleEventDone = onToggleEventDone,
            onToggleTodo = onToggleTodo,
            onEditTodo = onEditTodo,
            gradeSummary = gradeSummary,
            onOpenGrades = onOpenGrades
        )
        return@Column
    }
}

/** 三主题共用的今日页骨架。 */
@Composable
private fun TodayThemeContent(
    skin: TodaySkin,
    state: TodayUiState.Success,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    now: LocalTime,
    bottomInset: Dp,
    statusText: String,
    dateText: String,
    scrollState: LazyListState,
    onOpenWeeklySchedule: () -> Unit,
    onEditCourse: (String) -> Unit,
    onToggleEventDone: (String, Boolean) -> Unit,
    onToggleTodo: (String, Boolean) -> Unit,
    onEditTodo: (TodoItem) -> Unit,
    gradeSummary: GradeSummary,
    onOpenGrades: () -> Unit
) {
    val colors = appColors()
    val style = skin.cardStyle()
    var detailCourse by remember { mutableStateOf<Pair<CourseDisplayModel, Boolean>?>(null) }

    val nextSlot = remember(state, now) { resolveNextCardSlot(state, now, state.nextCardMode) }
    val tomorrowDate = skin.tomorrowDateText(state)
    val reduceMotion = LocalAppMotion.current.reduceMotion

    val topWashModifier = when (style.material) {
        TodayCardMaterial.GLASS -> {
            val washColors = if (isDark) {
                listOf(Color(0xFF111829), colors.pageBg, colors.pageBg)
            } else {
                listOf(Color(0xE6FFFFFF), Color(0xFFF2F6FC), colors.pageBg)
            }
            Modifier.background(Brush.verticalGradient(washColors))
        }
        TodayCardMaterial.SOFT -> Modifier.softWash(intensity = 0.95f)
        TodayCardMaterial.PAPER -> Modifier.background(colors.pageBg)
    }

    LazyColumn(
        state = scrollState,
        modifier = Modifier.fillMaxSize().then(topWashModifier),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = bottomInset + appSpacing().contentBottom)
    ) {
        item {
            val weekLabel = if (state.status == TodayStatus.Normal) {
                stringResource(Res.string.title_current_week, state.weekIndex.toString())
            } else {
                statusText
            }
            AppPageHeader(
                modifier = Modifier.statusBarsPadding(),
                title = stringResource(Res.string.nav_today),
                subtitle = dateText,
                leading = { TodayWeekPill(label = weekLabel) }
            )
        }

        when (val slot = nextSlot) {
            is NextCardSlot.Course -> item {
                val baseRange = todayTimeRange(slot.model)
                TodayNextClassCard(
                    data = NextCardData(
                        label = skin.nextLabelText(),
                        title = slot.model.course.name,
                        location = slot.model.course.position.takeIf { !gridStyle.hideLocation && it.isNotBlank() },
                        teacher = slot.model.course.teacher.takeIf { !gridStyle.hideTeacher && it.isNotBlank() },
                        timeRange = if (slot.isTomorrow) {
                            stringResource(Res.string.next_card_tomorrow_time, baseRange)
                        } else {
                            baseRange
                        },
                        minutesUntil = if (slot.isTomorrow) null else todayMinutesUntil(slot.model, now)
                    ),
                    isDark = isDark,
                    onClick = { detailCourse = slot.model to slot.isTomorrow },
                    style = style
                )
            }
            is NextCardSlot.Event -> item {
                TodayNextClassCard(
                    data = eventCardData(slot.event, state.today, now, stringResource(Res.string.next_card_label_agenda)),
                    isDark = isDark,
                    onClick = null,
                    style = style
                )
            }
            NextCardSlot.Ended -> item {
                TodayNextClassCard(
                    data = endedCardData(stringResource(Res.string.next_card_today_ended)),
                    isDark = isDark,
                    onClick = null,
                    style = style
                )
            }
            NextCardSlot.None -> Unit
        }

        item {
            TodayTimelineHeader(
                title = stringResource(Res.string.title_today_courses),
                count = stringResource(Res.string.text_courses_count, state.courses.size.toString())
            )
        }

        if (state.courses.isEmpty()) {
            item {
                AppEmptyState(
                    hint = stringResource(Res.string.text_no_courses_today),
                    modifier = Modifier.fillMaxWidth(),
                    fillScreen = false
                )
            }
        } else {
            itemsIndexed(
                state.courses,
                key = { _, model -> "${model.course.courseTableId}-${model.course.id}" }
            ) { index, model ->
                Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                    TodayTimelineItem(
                        model = model,
                        index = index,
                        isLast = index == state.courses.lastIndex,
                        gridStyle = gridStyle,
                        isDark = isDark,
                        now = now,
                        onClick = { detailCourse = model to false },
                        style = style
                    )
                }
            }
        }

        if (state.events.isNotEmpty()) {
            item {
                TodayEventsSection(events = state.events, onToggleDone = onToggleEventDone, style = style)
            }
        }

        if (state.tomorrowCourses.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        TodaySectionLabelRow(
                            label = tomorrowDate,
                            trailing = stringResource(
                                Res.string.text_courses_count,
                                state.tomorrowCourses.size.toString()
                            ),
                            fillWidth = false,
                            labelFont = style.sectionLabelFont
                        )
                    }
                    TodayGhostButton(
                        text = skin.viewAllText(),
                        onClick = onOpenWeeklySchedule
                    )
                }
            }
            itemsIndexed(
                state.tomorrowCourses,
                key = { _, model -> "tomorrow-${model.course.id}" }
            ) { _, model ->
                Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                    TodayTomorrowCard(model = model, gridStyle = gridStyle, isDark = isDark, style = style)
                }
            }
        }

        if (state.todos.isNotEmpty()) {
            item(key = "today-todos") {
                TodayTodosSection(
                    todos = state.todos,
                    onToggle = onToggleTodo,
                    onEdit = onEditTodo,
                    style = style
                )
            }
        }

        item(key = "today-grade") {
            TodayGradeCard(
                summary = gradeSummary,
                style = style,
                onClick = onOpenGrades
            )
        }
    }

    detailCourse?.let { (model, isTomorrow) ->
        TodayCourseDetailSheet(
            model = model,
            gridStyle = gridStyle,
            isDark = isDark,
            now = now,
            isTomorrow = isTomorrow,
            onDismiss = { detailCourse = null },
            onEdit = {
                detailCourse = null
                onEditCourse(model.course.id)
            },
            style = style
        )
    }
}
