package com.shangkeschedule.ui.schedule

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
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
import com.shangkeschedule.ui.schedule.components.ScheduleGridViewState
import com.shangkeschedule.ui.schedule.components.WeekSelectorBottomSheet
import com.shangkeschedule.ui.schedule.components.rememberScheduleGridState
import com.shangkeschedule.ui.schedule.components.rememberWallpaperLuminance
import com.shangkeschedule.ui.schedule.components.textColorForWallpaper
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.systemBottomInset
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.time.Clock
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

    fun getPreviousOrSameDay(date: LocalDate, targetDayOfWeek: DayOfWeek): LocalDate {
        var current = date
        while (current.dayOfWeek != targetDayOfWeek) {
            current = current.plus(-1, DateTimeUnit.DAY)
        }
        return current
    }

    LaunchedEffect(pagerState.currentPage, uiState.firstDayOfWeek, today) {
        fun syncPagerDate(pageIndex: Int) {
            val offsetWeeks = (pageIndex - INFINITE_PAGER_CENTER).toLong()
            val firstDay = DayOfWeek(uiState.firstDayOfWeek)
            val thisMonday = getPreviousOrSameDay(today, firstDay)
            val targetMonday = thisMonday.plus(offsetWeeks * 7, DateTimeUnit.DAY)
            viewModel.updatePagerDate(targetMonday)
        }

        syncPagerDate(pagerState.currentPage)
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { pageIndex -> syncPagerDate(pageIndex) }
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

    AdaptiveNavigationScaffold(
        currentDestination = Destination.CourseSchedule,
        onTabSelected = { dest -> onNavigate(dest) },
        showNavigation = floatingCourse == null,
        isTransparent = composedStyle.backgroundImagePath.isNotEmpty(),
        contentColor = customTextColor,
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
                            val pageMondayDate = remember(pageIndex, uiState.firstDayOfWeek, today) {
                                val offsetWeeks = (pageIndex - INFINITE_PAGER_CENTER).toLong()
                                val firstDay = DayOfWeek(uiState.firstDayOfWeek)
                                getPreviousOrSameDay(today, firstDay).plus(offsetWeeks * 7, DateTimeUnit.DAY)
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
                                    onClickedBlock = { block -> selectedBlockForDetail = block },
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
                            } else {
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

                                val gridActions = remember(
                                    uiState.weekIndexInPager, uiState.totalWeeks, uiState.currentWeekNumber,
                                    floatingCourse, composedStyle, floatingDuration, snackbarMsg
                                ) {
                                    object : ScheduleGridActions {
                                        override fun onCourseBlockClicked(block: MergedCourseBlock) {
                                            selectedBlockForDetail = block
                                        }

                                        override fun onGridCellClicked(day: Int, section: Int) {
                                            if (floatingCourse != null) {
                                                val targetWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber ?: return
                                                val startSec = section.toFloat()
                                                val endSec = if (composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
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
                                            } else {
                                                val currentWeek = uiState.weekIndexInPager ?: 0
                                                if (currentWeek in 1..uiState.totalWeeks) {
                                                    coroutineScope.launch {
                                                        val currentWeekSet = setOf(currentWeek)
                                                        val presetData = if (composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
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
                                                        AddEditCourseChannel.sendEvent(presetData)
                                                        onNavigate(Destination.AddEditCourse())
                                                    }
                                                } else {
                                                    coroutineScope.launch {
                                                        snackbarHostState.showSnackbar(snackbarMsg)
                                                    }
                                                }
                                            }
                                        }

                                        override fun onTimeSlotClicked() {
                                            onNavigate(Destination.TimeSlotSettings())
                                        }

                                        override fun onHoldStateChanged(isHolding: Boolean) {
                                            isGridHolding = isHolding
                                        }

                                        override fun onCourseMovedWithinGrid(
                                            block: MergedCourseBlock,
                                            newDay: Int,
                                            newStartSection: Float,
                                            newEndSection: Float
                                        ) {
                                            val currentWeek = uiState.weekIndexInPager ?: 0
                                            if (currentWeek in 1..uiState.totalWeeks) {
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
                                            } else {
                                                coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
                                            }
                                        }

                                        override fun onCourseTimeAdjusted(
                                            block: MergedCourseBlock,
                                            newStart: Float,
                                            newEnd: Float
                                        ) {
                                            val currentWeek = uiState.weekIndexInPager ?: 0
                                            if (currentWeek in 1..uiState.totalWeeks) {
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
                                            } else {
                                                coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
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

                                ScheduleGrid(
                                    state = gridState,
                                    viewState = gridViewState,
                                    actions = gridActions,
                                    style = composedStyle,
                                    bottomInset = dynamicBottomPadding,
                                    modifier = Modifier
                                )
                            }
                        }

                        WeekPagerGlassSheen(pagerState = pagerState, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }

        // 悬浮玻璃件层必须与 hazeSource 平级，避免自引用导致 blur 跳过绘制。
        Box(modifier = Modifier.fillMaxSize()) {
            FloatingCourseBar(
                floatingCourse = floatingCourse,
                onCancelClick = { viewModel.exitFloatingMode() },
                glassBackdrop = pageGlassBackdrop,
                contentColor = customTextColor,
                isTransparent = composedStyle.backgroundImagePath.isNotEmpty(),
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
                hasWallpaper = composedStyle.backgroundImagePath.isNotEmpty(),
                hazeState = hazeState,
                onClick = {
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(INFINITE_PAGER_CENTER)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = appSpacing().navBarHorizontal,
                        bottom = navBarReserve + appSpacing().cardGap
                    )
            )
        }
    }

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
                showWeekSelector = false
            },
            onDismissRequest = { showWeekSelector = false }
        )
    }

    if (showTableSwitcher) {
        CourseTablePickerDialog(
            title = stringResource(Res.string.action_select_table),
            onDismissRequest = { showTableSwitcher = false },
            onTableSelected = { table: CourseTable ->
                viewModel.switchCourseTable(table.id)
                showTableSwitcher = false
            }
        )
    }

    selectedBlockForDetail?.let { selectedBlock ->
        CourseDetailBottomSheet(
            block = selectedBlock,
            onDismissRequest = { selectedBlockForDetail = null },
            onSaved = { selectedBlockForDetail = null },
            currentWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber,
            onDeleteOccurrence = { week ->
                selectedBlock.courses.firstOrNull()?.course?.id?.let { courseId ->
                    viewModel.deleteCourseWeekOccurrence(courseId, week)
                }
                selectedBlockForDetail = null
            },
            onOpenNotes = { course ->
                selectedBlockForDetail = null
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
