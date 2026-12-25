package com.shangkeschedule.ui.schedule

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.shangkeschedule.Destination
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.time.currentDateFlow
import com.shangkeschedule.navigation.AddEditCourseChannel
import com.shangkeschedule.navigation.PresetCourseData
import com.shangkeschedule.ui.components.AdaptiveNavigationScaffold
import com.shangkeschedule.ui.components.AppSnackbarHost
import com.shangkeschedule.ui.components.CourseTablePickerDialog
import com.shangkeschedule.ui.schedule.components.CourseDetailBottomSheet
import com.shangkeschedule.ui.schedule.components.FloatingCourseBar
import com.shangkeschedule.ui.schedule.components.ScheduleGrid
import com.shangkeschedule.ui.schedule.components.ScheduleGridActions
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed
import com.shangkeschedule.ui.schedule.components.ScheduleGridViewState
import com.shangkeschedule.ui.schedule.components.WeekSelectorBottomSheet
import com.shangkeschedule.ui.schedule.components.rememberScheduleGridState
import com.shangkeschedule.ui.schedule.components.rememberWallpaperLuminance
import com.shangkeschedule.ui.schedule.components.textColorForWallpaper
import com.shangkeschedule.ui.glass.GlassBackdrop
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.systemBottomInset
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_select_table
import shangkeschedule.shared.generated.resources.format_week_display
import shangkeschedule.shared.generated.resources.snackbar_add_course_within_semester
import shangkeschedule.shared.generated.resources.snackbar_course_move_failed
import shangkeschedule.shared.generated.resources.title_current_week
import shangkeschedule.shared.generated.resources.title_semester_not_set
import shangkeschedule.shared.generated.resources.title_vacation
import shangkeschedule.shared.generated.resources.title_vacation_until_start
import shangkeschedule.shared.generated.resources.toast_delete_occurrence_failed
import shangkeschedule.shared.generated.resources.toast_delete_success

/** 无限时间轴的中值锚点。 */
private const val INFINITE_PAGER_CENTER = Int.MAX_VALUE / 2

/**
 * 周课表主屏幕组件。
 * 顶栏/悬浮钮/切周过渡已拆至 `WeeklyScheduleChrome.kt`，列表视图已拆至 `ScheduleListView.kt`。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WeeklyScheduleScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: WeeklyScheduleViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var today by remember {
        mutableStateOf(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date)
    }
    LaunchedEffect(Unit) {
        currentDateFlow().collect { newDate -> today = newDate }
    }

    val coroutineScope = rememberCoroutineScope()
    val snackbarMsg = stringResource(Res.string.snackbar_add_course_within_semester)

    val pagerState = rememberPagerState(
        initialPage = INFINITE_PAGER_CENTER,
        pageCount = { Int.MAX_VALUE }
    )

    LaunchedEffect(pagerState, uiState.firstDayOfWeek, today) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { pageIndex ->
                val targetMonday = computeWeekStartDate(pageIndex, uiState.firstDayOfWeek, today)
                viewModel.updatePagerDate(targetMonday)
            }
    }

    var showWeekSelector by remember { mutableStateOf(false) }
    var showTableSwitcher by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isGridHolding by remember { mutableStateOf(false) }
    var selectedBlockForDetail by remember { mutableStateOf<MergedCourseBlock?>(null) }

    val motion = LocalAppMotion.current
    var isNavBarHidden by remember { mutableStateOf(false) }
    val backToWeekHideSpec = remember(motion) {
        tween<Float>(durationMillis = motion.tokens.hideDurationMs, easing = motion.tokens.hideEasing)
    }
    val backToWeekHideFraction by animateFloatAsState(
        targetValue = if (isNavBarHidden) 1f else 0f,
        animationSpec = backToWeekHideSpec,
        label = "backToCurrentWeekHide"
    )

    val isRailLayout = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(
        currentWindowAdaptiveInfo()
    ) == NavigationSuiteType.NavigationRail
    val navBarReserve = if (isRailLayout) {
        0.dp
    } else {
        appSpacing().touchMin + 14.dp + appSpacing().navBarBottom * 2 + systemBottomInset()
    }

    val composedStyle = uiState.style
    val floatingCourse = uiState.floatingCourse
    val isOnCurrentWeekPage by remember {
        derivedStateOf { pagerState.currentPage == INFINITE_PAGER_CENTER }
    }
    val showBackToCurrentWeek = floatingCourse == null && !isOnCurrentWeekPage
    val hazeState = rememberHazeState()

    val floatingDuration by remember(floatingCourse, composedStyle.scheduleMode) {
        derivedStateOf {
            if (floatingCourse != null) {
                val start = floatingCourse.course.startSection?.toFloat() ?: 1f
                val end = floatingCourse.course.endSection?.toFloat() ?: 1f
                if (composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
                    (end - start).coerceAtLeast(1.0f)
                } else {
                    (end - start + 1f).coerceAtLeast(1.0f)
                }
            } else {
                1.0f
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val moveFailedMsg = stringResource(Res.string.snackbar_course_move_failed)
    LaunchedEffect(viewModel, moveFailedMsg) {
        viewModel.gestureSaveFailed.collect {
            snackbarHostState.showSnackbar(moveFailedMsg)
        }
    }

    val deleteOccurrenceSuccessMsg = stringResource(Res.string.toast_delete_success)
    val deleteOccurrenceFailedMsg = stringResource(Res.string.toast_delete_occurrence_failed)
    LaunchedEffect(viewModel, deleteOccurrenceSuccessMsg, deleteOccurrenceFailedMsg) {
        viewModel.deleteOccurrenceResult.collect { succeeded ->
            snackbarHostState.showSnackbar(
                if (succeeded) deleteOccurrenceSuccessMsg else deleteOccurrenceFailedMsg
            )
        }
    }

    val gridScrollState = rememberScrollState()
    val themePageTextColor = MaterialTheme.colorScheme.onSurface
    val wallpaperLuminance by rememberWallpaperLuminance(composedStyle.backgroundImagePath)
    val customTextColor = composedStyle.pageTextColor
        ?: textColorForWallpaper(wallpaperLuminance, themePageTextColor)
    val customSubTextColor = customTextColor.copy(alpha = 0.7f)

    val pagerWeekIndex = uiState.weekIndexInPager
    val displayTitle = when {
        !uiState.isSemesterSet || uiState.semesterStartDate == null -> {
            stringResource(Res.string.title_semester_not_set)
        }
        uiState.daysUntilStart > 0 -> {
            stringResource(Res.string.title_vacation_until_start, uiState.daysUntilStart.toString())
        }
        pagerWeekIndex != null && pagerWeekIndex in 1..uiState.totalWeeks -> {
            stringResource(Res.string.title_current_week, pagerWeekIndex.toString())
        }
        else -> {
            stringResource(Res.string.title_vacation)
        }
    }

    val scheduleViewMode by viewModel.scheduleViewModeState.collectAsStateWithLifecycle()

    val hasWallpaper = composedStyle.backgroundImagePath.isNotEmpty()
    AdaptiveNavigationScaffold(
        currentDestination = Destination.CourseSchedule,
        onTabSelected = { dest -> onNavigate(dest) },
        showNavigation = floatingCourse == null,
        isTransparent = hasWallpaper,
        // 无壁纸时不覆盖 contentColor，使「课表」激活态与其余三页一致使用品牌主色。
        contentColor = if (hasWallpaper) customTextColor else null,
        onNavBarHiddenChange = { hidden -> isNavBarHidden = hidden },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        val pageGlassBackdrop = null
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
        ) {
            if (composedStyle.backgroundImagePath.isNotEmpty()) {
                AsyncImage(
                    model = composedStyle.backgroundImagePath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = if (composedStyle.backgroundImagePath.isEmpty()) {
                    appColors().pageBg
                } else {
                    Color.Transparent
                },
                topBar = {
                    WeeklyScheduleTopBar(
                        displayTitle = displayTitle,
                        hasBackgroundImage = composedStyle.backgroundImagePath.isNotEmpty(),
                        customTextColor = customTextColor,
                        customSubTextColor = customSubTextColor,
                        scheduleViewMode = scheduleViewMode,
                        showOverflowMenu = showOverflowMenu,
                        scrollBehavior = scrollBehavior,
                        onWeekChipClick = {
                            if (!uiState.isSemesterSet || uiState.semesterStartDate == null) {
                                onNavigate(Destination.SemesterSettings)
                            } else {
                                showWeekSelector = true
                            }
                        },
                        onToggleViewMode = {
                            val newMode = if (scheduleViewMode == ScheduleViewMode.WEEK) {
                                ScheduleViewMode.LIST
                            } else {
                                ScheduleViewMode.WEEK
                            }
                            viewModel.updateScheduleViewMode(newMode)
                        },
                        onTableSwitcherClick = { showTableSwitcher = true },
                        onOverflowMenuExpandedChange = { showOverflowMenu = it },
                        onNavigate = onNavigate
                    )
                },
                snackbarHost = { AppSnackbarHost(hostState = snackbarHostState) }
            ) { scaffoldInnerPadding ->
                val dynamicBottomPadding = remember(innerPadding, floatingCourse) {
                    if (floatingCourse != null) 0.dp else innerPadding.calculateBottomPadding()
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = scaffoldInnerPadding.calculateStartPadding(LayoutDirection.Ltr),
                            top = scaffoldInnerPadding.calculateTopPadding(),
                            end = scaffoldInnerPadding.calculateEndPadding(LayoutDirection.Ltr)
                        )
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !isGridHolding
                        ) { pageIndex ->
                            WeeklySchedulePagerPage(
                                pageIndex = pageIndex,
                                today = today,
                                uiState = uiState,
                                composedStyle = composedStyle,
                                floatingCourse = floatingCourse,
                                floatingDuration = floatingDuration,
                                scheduleViewMode = scheduleViewMode,
                                gridScrollState = gridScrollState,
                                dynamicBottomPadding = dynamicBottomPadding,
                                customTextColor = customTextColor,
                                snackbarMsg = snackbarMsg,
                                snackbarHostState = snackbarHostState,
                                coroutineScope = coroutineScope,
                                viewModel = viewModel,
                                onSelectBlock = { selectedBlockForDetail = it },
                                onHoldStateChanged = { isGridHolding = it },
                                onNavigate = onNavigate
                            )
                        }

                        WeekPagerGlassSheen(pagerState = pagerState, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        // 悬浮玻璃件层必须与 hazeSource 平级，避免自引用导致 blur 跳过绘制。
        WeeklyScheduleOverlays(
            floatingCourse = floatingCourse,
            showBackToCurrentWeek = showBackToCurrentWeek,
            backToWeekHideFraction = backToWeekHideFraction,
            navBarReserve = navBarReserve,
            pageGlassBackdrop = pageGlassBackdrop,
            customTextColor = customTextColor,
            hasWallpaper = composedStyle.backgroundImagePath.isNotEmpty(),
            hazeState = hazeState,
            onCancelFloating = { viewModel.exitFloatingMode() },
            onBackToCurrentWeek = {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(INFINITE_PAGER_CENTER)
                }
            }
        )
    }

    WeeklyScheduleDialogs(
        showWeekSelector = showWeekSelector,
        showTableSwitcher = showTableSwitcher,
        selectedBlockForDetail = selectedBlockForDetail,
        hazeState = hazeState,
        uiState = uiState,
        pagerState = pagerState,
        coroutineScope = coroutineScope,
        viewModel = viewModel,
        onDismissWeekSelector = { showWeekSelector = false },
        onDismissTableSwitcher = { showTableSwitcher = false },
        onDismissCourseDetail = { selectedBlockForDetail = null },
        onNavigate = onNavigate
    )
}

private fun getPreviousOrSameDay(date: LocalDate, targetDayOfWeek: DayOfWeek): LocalDate {
    var current = date
    while (current.dayOfWeek != targetDayOfWeek) {
        current = current.plus(-1, DateTimeUnit.DAY)
    }
    return current
}

private fun computeWeekStartDate(
    pageIndex: Int,
    firstDayOfWeek: Int,
    today: LocalDate
): LocalDate {
    val offsetWeeks = (pageIndex - INFINITE_PAGER_CENTER).toLong()
    val firstDay = DayOfWeek(firstDayOfWeek)
    return getPreviousOrSameDay(today, firstDay).plus(offsetWeeks * 7, DateTimeUnit.DAY)
}

private fun buildPresetCourseData(
    day: Int,
    section: Int,
    currentWeek: Int,
    is24HourMode: Boolean
): PresetCourseData {
    val currentWeekSet = setOf(currentWeek)
    return if (is24HourMode) {
        val startHour = section.coerceIn(0, 23)
        val endHour = if (startHour >= 23) 23 else startHour + 1
        val startTimeStr = "${startHour.toString().padStart(2, '0')}:00"
        val endTimeStr = if (startHour >= 23) "23:59" else "${endHour.toString().padStart(2, '0')}:00"
        PresetCourseData(
            day = day,
            isCustomTime = true,
            customStartTime = startTimeStr,
            customEndTime = endTimeStr,
            presetWeeks = currentWeekSet
        )
    } else {
        PresetCourseData(
            day = day,
            startSection = section,
            endSection = section,
            isCustomTime = false,
            presetWeeks = currentWeekSet
        )
    }
}

@Composable
private fun WeeklySchedulePagerPage(
    pageIndex: Int,
    today: LocalDate,
    uiState: WeeklyScheduleUiState,
    composedStyle: ScheduleGridStyleComposed,
    floatingCourse: com.shangkeschedule.data.db.main.CourseWithWeeks?,
    floatingDuration: Float,
    scheduleViewMode: ScheduleViewMode,
    gridScrollState: ScrollState,
    dynamicBottomPadding: Dp,
    customTextColor: Color,
    snackbarMsg: String,
    snackbarHostState: SnackbarHostState,
    coroutineScope: CoroutineScope,
    viewModel: WeeklyScheduleViewModel,
    onSelectBlock: (MergedCourseBlock) -> Unit,
    onHoldStateChanged: (Boolean) -> Unit,
    onNavigate: (Destination) -> Unit
) {
    val pageMondayDate = remember(pageIndex, uiState.firstDayOfWeek, today) {
        computeWeekStartDate(pageIndex, uiState.firstDayOfWeek, today)
    }
    val pageYearString = remember(pageMondayDate) { pageMondayDate.year.toString() }
    val pageDateStrings = remember(pageMondayDate) {
        (0..6).map { i ->
            val d = pageMondayDate.plus(i.toLong(), DateTimeUnit.DAY)
            val month = d.month.number.toString().padStart(2, '0')
            val day = d.day.toString().padStart(2, '0')
            "$month-$day"
        }
    }
    val pageTodayIndex = remember(pageMondayDate, today) {
        val weekDates = (0..6).map { pageMondayDate.plus(it.toLong(), DateTimeUnit.DAY) }
        weekDates.indexOf(today)
    }
    val pageCourses = uiState.courseCache[pageMondayDate.toString()] ?: emptyList()

    if (scheduleViewMode == ScheduleViewMode.LIST) {
        ScheduleListView(
            pageCourses = pageCourses,
            pageMondayDate = pageMondayDate,
            timeSlots = uiState.timeSlots,
            showWeekends = uiState.showWeekends,
            firstDayOfWeek = uiState.firstDayOfWeek,
            composedStyle = composedStyle,
            bottomInset = dynamicBottomPadding,
            onClickedBlock = onSelectBlock,
            onLongClickedBlock = { block ->
                val targetCourseWrapper = block.courses.firstOrNull()
                val currentWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber
                if (targetCourseWrapper != null && currentWeek != null) {
                    viewModel.enterFloatingMode(
                        course = targetCourseWrapper,
                        sourceWeek = currentWeek
                    )
                }
            },
            onNavigate = onNavigate,
            pageTextColor = customTextColor
        )
        return
    }

    val gridState = rememberScheduleGridState(gridScrollState = gridScrollState)
    val weekIndex = uiState.weekIndexInPager
    val totalWeeks = uiState.totalWeeks
    val weekStr = if (weekIndex != null && weekIndex in 1..totalWeeks) {
        stringResource(Res.string.format_week_display, weekIndex)
    } else {
        null
    }

    val gridViewState = remember(
        pageDateStrings, pageYearString,
        uiState.timeSlots, uiState.showWeekends, uiState.firstDayOfWeek,
        uiState.currentSectionIndex, pageCourses, pageTodayIndex, weekStr
    ) {
        ScheduleGridViewState(
            dates = pageDateStrings,
            currentYear = pageYearString,
            currentWeek = weekStr,
            timeSlots = uiState.timeSlots,
            mergedCourses = pageCourses,
            showWeekends = uiState.showWeekends,
            todayIndex = pageTodayIndex,
            firstDayOfWeek = uiState.firstDayOfWeek,
            currentSectionIndex = if (pageTodayIndex >= 0) uiState.currentSectionIndex else -1
        )
    }

    val gridActions = rememberScheduleGridActions(
        uiState = uiState,
        floatingCourse = floatingCourse,
        composedStyle = composedStyle,
        floatingDuration = floatingDuration,
        snackbarMsg = snackbarMsg,
        snackbarHostState = snackbarHostState,
        coroutineScope = coroutineScope,
        viewModel = viewModel,
        onSelectBlock = onSelectBlock,
        onHoldStateChanged = onHoldStateChanged,
        onNavigate = onNavigate
    )

    ScheduleGrid(
        state = gridState,
        viewState = gridViewState,
        actions = gridActions,
        style = composedStyle,
        bottomInset = dynamicBottomPadding,
        modifier = Modifier
    )
}

@Composable
private fun rememberScheduleGridActions(
    uiState: WeeklyScheduleUiState,
    floatingCourse: com.shangkeschedule.data.db.main.CourseWithWeeks?,
    composedStyle: ScheduleGridStyleComposed,
    floatingDuration: Float,
    snackbarMsg: String,
    snackbarHostState: SnackbarHostState,
    coroutineScope: CoroutineScope,
    viewModel: WeeklyScheduleViewModel,
    onSelectBlock: (MergedCourseBlock) -> Unit,
    onHoldStateChanged: (Boolean) -> Unit,
    onNavigate: (Destination) -> Unit
): ScheduleGridActions {
    val latestOnSelectBlock by rememberUpdatedState(onSelectBlock)
    val latestOnHoldStateChanged by rememberUpdatedState(onHoldStateChanged)
    val latestOnNavigate by rememberUpdatedState(onNavigate)

    return remember(
        uiState.weekIndexInPager, uiState.totalWeeks, uiState.currentWeekNumber,
        floatingCourse, composedStyle, floatingDuration, snackbarMsg,
        snackbarHostState, coroutineScope, viewModel
    ) {
        object : ScheduleGridActions {
            override fun onCourseBlockClicked(block: MergedCourseBlock) {
                latestOnSelectBlock(block)
            }

            override fun onGridCellClicked(day: Int, section: Int) {
                val is24HourMode = composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE
                if (floatingCourse != null) {
                    val targetWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber ?: return
                    val startSec = section.toFloat()
                    val endSec = if (is24HourMode) {
                        startSec + floatingDuration
                    } else {
                        startSec + floatingDuration - 1f
                    }
                    coroutineScope.launch {
                        viewModel.updateCourseTimeByFloatingGesture(
                            targetWeek = targetWeek,
                            targetDay = day,
                            startSection = startSec,
                            endSection = endSec
                        )
                    }
                    return
                }

                val currentWeek = uiState.weekIndexInPager ?: 0
                if (currentWeek !in 1..uiState.totalWeeks) {
                    coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
                    return
                }
                coroutineScope.launch {
                    val presetData = buildPresetCourseData(day, section, currentWeek, is24HourMode)
                    AddEditCourseChannel.sendEvent(presetData)
                    latestOnNavigate(Destination.AddEditCourse())
                }
            }

            override fun onTimeSlotClicked() {
                latestOnNavigate(Destination.TimeSlotSettings())
            }

            override fun onHoldStateChanged(isHolding: Boolean) {
                latestOnHoldStateChanged(isHolding)
            }

            override fun onCourseMovedWithinGrid(
                block: MergedCourseBlock,
                newDay: Int,
                newStartSection: Float,
                newEndSection: Float
            ) {
                val currentWeek = uiState.weekIndexInPager ?: 0
                if (currentWeek !in 1..uiState.totalWeeks) {
                    coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
                    return
                }
                block.courses.firstOrNull()?.course?.id?.let { courseId ->
                    coroutineScope.launch {
                        viewModel.updateCourseTimeByGesture(
                            courseId = courseId,
                            targetDay = newDay,
                            startSection = newStartSection,
                            endSection = newEndSection
                        )
                    }
                }
            }

            override fun onCourseTimeAdjusted(
                block: MergedCourseBlock,
                newStart: Float,
                newEnd: Float
            ) {
                val currentWeek = uiState.weekIndexInPager ?: 0
                if (currentWeek !in 1..uiState.totalWeeks) {
                    coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
                    return
                }
                block.courses.firstOrNull()?.course?.id?.let { courseId ->
                    coroutineScope.launch {
                        viewModel.updateCourseTimeByGesture(
                            courseId = courseId,
                            targetDay = block.day,
                            startSection = newStart,
                            endSection = newEnd
                        )
                    }
                }
            }

            override fun onInitiateFloatingMode(block: MergedCourseBlock) {
                val targetCourseWrapper = block.courses.firstOrNull()
                val currentWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber
                if (targetCourseWrapper != null && currentWeek != null) {
                    viewModel.enterFloatingMode(
                        course = targetCourseWrapper,
                        sourceWeek = currentWeek
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyScheduleOverlays(
    floatingCourse: com.shangkeschedule.data.db.main.CourseWithWeeks?,
    showBackToCurrentWeek: Boolean,
    backToWeekHideFraction: Float,
    navBarReserve: Dp,
    pageGlassBackdrop: GlassBackdrop?,
    customTextColor: Color,
    hasWallpaper: Boolean,
    hazeState: HazeState,
    onCancelFloating: () -> Unit,
    onBackToCurrentWeek: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        FloatingCourseBar(
            floatingCourse = floatingCourse,
            onCancelClick = onCancelFloating,
            glassBackdrop = pageGlassBackdrop,
            contentColor = customTextColor,
            isTransparent = hasWallpaper,
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = systemBottomInset() + appSpacing().cardGap)
        )
        BackToCurrentWeekFab(
            visible = showBackToCurrentWeek,
            hideFraction = backToWeekHideFraction,
            hideRange = navBarReserve + appSpacing().cardGap + appSpacing().touchMin,
            glassBackdrop = pageGlassBackdrop,
            hasWallpaper = hasWallpaper,
            hazeState = hazeState,
            onClick = onBackToCurrentWeek,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = appSpacing().navBarHorizontal,
                    bottom = navBarReserve + appSpacing().cardGap
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeeklyScheduleDialogs(
    showWeekSelector: Boolean,
    showTableSwitcher: Boolean,
    selectedBlockForDetail: MergedCourseBlock?,
    hazeState: HazeState,
    uiState: WeeklyScheduleUiState,
    pagerState: PagerState,
    coroutineScope: CoroutineScope,
    viewModel: WeeklyScheduleViewModel,
    onDismissWeekSelector: () -> Unit,
    onDismissTableSwitcher: () -> Unit,
    onDismissCourseDetail: () -> Unit,
    onNavigate: (Destination) -> Unit
) {
    if (showWeekSelector) {
        WeekSelectorBottomSheet(
            hazeState = hazeState,
            totalWeeks = uiState.totalWeeks,
            currentWeek = uiState.currentWeekNumber ?: 1,
            selectedWeek = uiState.weekIndexInPager ?: (uiState.currentWeekNumber ?: 1),
            onWeekSelected = { week ->
                val currentWeekAtPage = uiState.weekIndexInPager
                    ?: (uiState.currentWeekNumber?.plus(pagerState.currentPage - INFINITE_PAGER_CENTER) ?: 1)
                val offset = week - currentWeekAtPage
                coroutineScope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage + offset)
                }
                onDismissWeekSelector()
            },
            onDismissRequest = onDismissWeekSelector
        )
    }

    if (showTableSwitcher) {
        CourseTablePickerDialog(
            title = stringResource(Res.string.action_select_table),
            onDismissRequest = onDismissTableSwitcher,
            onTableSelected = { table: CourseTable ->
                viewModel.switchCourseTable(table.id)
                onDismissTableSwitcher()
            }
        )
    }

    selectedBlockForDetail?.let { selectedBlock ->
        CourseDetailBottomSheet(
            block = selectedBlock,
            onDismissRequest = onDismissCourseDetail,
            onSaved = onDismissCourseDetail,
            currentWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber,
            onDeleteOccurrence = { week ->
                selectedBlock.courses.firstOrNull()?.course?.id?.let { courseId ->
                    viewModel.deleteCourseWeekOccurrence(courseId, week)
                }
                onDismissCourseDetail()
            },
            onOpenNotes = { course ->
                onDismissCourseDetail()
                val sectionLabel = if (course.startSection != null && course.endSection != null) {
                    "${course.startSection}-${course.endSection}"
                } else {
                    ""
                }
                onNavigate(Destination.CourseNote(course.id, course.name, sectionLabel))
            }
        )
    }
}
