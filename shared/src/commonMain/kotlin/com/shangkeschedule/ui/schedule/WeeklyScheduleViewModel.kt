package com.shangkeschedule.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseTableRepository
import com.shangkeschedule.data.repository.StyleSettingsRepository
import com.shangkeschedule.data.repository.TimeSlotRepository
import com.shangkeschedule.data.time.currentDateFlow
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.TimeTextUtils
import com.shangkeschedule.ui.schedule.components.ScheduleGridStyleComposed.Companion.toComposedStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.koin.core.annotation.KoinViewModel
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val TAG = "WeeklyScheduleViewModel"
private const val DEFAULT_FLOATING_DURATION_MINUTES = 60
private const val SECONDS_PER_MINUTE = 60
private const val HOURS_PER_DAY = 24

/**
 * 将 24H 模式结束时间映射为 1..24 的结束节次（整点落在前一小时格，非整点落在当前小时格）。
 */
internal fun resolve24HourEndSection(
    endTime: LocalTime,
    isTruncatedToMidnight: Boolean = false
): Int {
    val raw = when {
        isTruncatedToMidnight -> HOURS_PER_DAY
        endTime.minute > 0 -> endTime.hour + 1
        endTime.hour == 0 -> HOURS_PER_DAY
        else -> endTime.hour
    }
    return raw.coerceIn(1, HOURS_PER_DAY)
}

/**
 * 解析课程在 24H 跨周浮窗调课时的原始时长（分钟）：
 * 优先使用自定义起止时间，其次按节次对应作息时间计算，无法解析时回落默认 60 分钟。
 */
internal fun resolveOriginalCourseDurationMinutes(
    course: Course,
    parsedSlots: List<ParsedTimeSlot>
): Int {
    val customDuration = if (course.isCustomTime) {
        runCatching {
            val start = course.customStartTime?.let(LocalTime::parse)
            val end = course.customEndTime?.let(LocalTime::parse)
            if (start != null && end != null) {
                (end.toSecondOfDay() - start.toSecondOfDay()) / SECONDS_PER_MINUTE
            } else {
                null
            }
        }.getOrNull()?.takeIf { it > 0 }
    } else {
        null
    }
    val slotDuration = run {
        val startSlot = course.startSection?.let { num -> parsedSlots.find { it.slot.number == num } }
        val endSlot = course.endSection?.let { num -> parsedSlots.find { it.slot.number == num } }
        if (startSlot != null && endSlot != null && endSlot.endTime > startSlot.startTime) {
            (endSlot.endTime.toSecondOfDay() - startSlot.startTime.toSecondOfDay()) / SECONDS_PER_MINUTE
        } else {
            null
        }
    }
    return customDuration ?: slotDuration ?: DEFAULT_FLOATING_DURATION_MINUTES
}

/**
 * 周课表视图模型：负责状态流编排、手势调课持久化与双人叠加。
 * 状态模型与辅助扩展在 `WeeklyScheduleModels.kt`，排版与坐标换算在 `ScheduleCourseLayoutEngine.kt`。
 */
@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
@KoinViewModel
class WeeklyScheduleViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val timeSlotRepository: TimeSlotRepository,
    private val styleSettingsRepository: StyleSettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WeeklyScheduleUiState())

    /** 手势调课落库失败信号（v3.54.0）。 */
    private val _gestureSaveFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val gestureSaveFailed: SharedFlow<Unit> = _gestureSaveFailed.asSharedFlow()

    /** 「只删本次课」落库结果（v4.63.0）。 */
    private val _deleteOccurrenceResult = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val deleteOccurrenceResult: SharedFlow<Boolean> = _deleteOccurrenceResult.asSharedFlow()
    val uiState: StateFlow<WeeklyScheduleUiState> = _uiState.asStateFlow()

    private val _pagerMondayDate = MutableStateFlow(
        getTodayLocalDate().startOfWeek(DayOfWeek.MONDAY)
    )

    private val appSettingsFlow = appSettingsRepository.getAppSettings()
    private val currentTableIdFlow: Flow<String> = appSettingsFlow
        .map { it.currentCourseTableId }
        .distinctUntilChanged()
    private val styleFlow = styleSettingsRepository.styleFlow

    /** 周课表视图模式，持久化到 AppSettings。 */
    val scheduleViewModeState: StateFlow<ScheduleViewMode> = appSettingsFlow
        .map { it.scheduleViewMode }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ScheduleViewMode.WEEK
        )

    private val courseTableConfigFlow = currentTableIdFlow.flatMapLatest { tableId ->
        if (tableId.isNotEmpty()) {
            appSettingsRepository.getCourseTableConfigFlow(tableId)
        } else {
            flowOf(null)
        }
    }.distinctUntilChanged()

    private val timeSlotsFlow = currentTableIdFlow.flatMapLatest { tableId ->
        timeSlotRepository.getActiveTimeSlotsByConfigFlow(
            tableId,
            courseTableConfigFlow
        )
    }.distinctUntilChanged()

    private val currentTableFlow: Flow<CourseTable?> = currentTableIdFlow.flatMapLatest { tableId ->
        if (tableId.isEmpty()) {
            flowOf(null)
        } else {
            courseTableRepository.getAllCourseTables().map { tables ->
                tables.firstOrNull { it.id == tableId }
            }
        }
    }.distinctUntilChanged()

    private val coupleOverlayContextFlow: StateFlow<CoupleOverlayContext> = combine(
        appSettingsFlow
            .map { CoupleDisplayPrefs(it.coupleScheduleEnabled, it.coupleShowTimeRanges) }
            .distinctUntilChanged(),
        currentTableFlow,
        timeSlotsFlow
    ) { prefs, currentTable, selfSlots ->
        Triple(prefs, currentTable?.takeIf { !it.isCouple }, selfSlots)
    }
        .distinctUntilChanged()
        .flatMapLatest { (prefs, selfTable, selfSlots) ->
            if (!prefs.coupleEnabled || selfTable == null) {
                flowOf(CoupleOverlayContext())
            } else {
                courseTableRepository.getCoupleTableFor(selfTable.id).flatMapLatest { coupleTable ->
                    if (coupleTable == null) {
                        flowOf(CoupleOverlayContext())
                    } else {
                        val coupleConfigFlow = appSettingsRepository.getCourseTableConfigFlow(coupleTable.id)
                        timeSlotRepository.getActiveTimeSlotsByConfigFlow(coupleTable.id, coupleConfigFlow)
                            .map { coupleSlots ->
                                CoupleOverlayContext(
                                    active = true,
                                    coupleTableId = coupleTable.id,
                                    coupleTimeSlots = coupleSlots,
                                    timesDiffer = scheduleTimesDiffer(selfSlots, coupleSlots),
                                    showTimeRanges = prefs.showTimeRanges
                                )
                            }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoupleOverlayContext())

    private val currentCoursesFlow = combine(
        _pagerMondayDate,
        appSettingsFlow,
        courseTableConfigFlow,
        timeSlotsFlow,
        styleFlow
    ) { date, settings, config, slots, style ->
        CourseSourceKey(
            tableId = settings.currentCourseTableId,
            coupleEnabled = settings.coupleScheduleEnabled,
            showNonCurrentWeek = settings.showNonCurrentWeekCourses,
            selfColor = settings.selfCourseColorIndex,
            coupleColor = settings.crushCourseColorIndex,
            config = config,
            scheduleMode = style.scheduleMode,
            mondayDate = date,
            timeSlots = slots
        )
    }.distinctUntilChanged().flatMapLatest { source ->
        coupleOverlayContextFlow.flatMapLatest { overlay ->
            if (source.config != null) {
                val window = listOf(
                    source.mondayDate.minus(1, DateTimeUnit.WEEK),
                    source.mondayDate,
                    source.mondayDate.plus(1, DateTimeUnit.WEEK)
                )
                combine(window.map { day -> dayCoursesFlow(day, source, overlay) }) { results ->
                    results.toMap()
                }
            } else {
                flowOf(emptyMap())
            }
        }
        .flowOn(Dispatchers.Default)
    }

    private fun dayCoursesFlow(
        day: LocalDate,
        source: CourseSourceKey,
        overlay: CoupleOverlayContext
    ): Flow<Pair<String, List<MergedCourseBlock>>> {
        val config = source.config
            ?: return flowOf(day.toString() to emptyList())
        val mode = source.scheduleMode
        val tableId = source.tableId

        val pageWeekNum = appSettingsRepository.getWeekIndexAtDate(
            targetDate = day,
            startDateStr = config.semesterStartDate,
            firstDayOfWeekInt = config.firstDayOfWeek
        )

        val validPageWeek = pageWeekNum?.takeIf { it in 1..config.semesterTotalWeeks }

        val coursesFlow = if (source.showNonCurrentWeek && validPageWeek != null) {
            courseTableRepository.getCoursesWithWeeksByTableId(tableId).map { allCourses ->
                allCourses.filter { cw ->
                    cw.weeks.any { it.weekNumber >= validPageWeek }
                }
            }
        } else {
            courseTableRepository.getCoursesWithWeeksByDate(tableId, day, config)
        }

        val combinedCoursesFlow: Flow<List<CourseWithWeeks>> =
            if (overlay.active && overlay.coupleTableId != null) {
                val coupleCoursesFlow = if (source.showNonCurrentWeek && validPageWeek != null) {
                    courseTableRepository.getCoursesWithWeeksByTableId(overlay.coupleTableId).map { allCourses ->
                        allCourses.filter { cw ->
                            cw.weeks.any { it.weekNumber >= validPageWeek }
                        }
                    }
                } else {
                    courseTableRepository.getCoursesWithWeeksByDate(overlay.coupleTableId, day, config)
                }
                combine(coursesFlow, coupleCoursesFlow) { selfCourses, coupleCourses ->
                    val selfColored = selfCourses.map { cw ->
                        cw.copy(course = cw.course.copy(colorInt = source.selfColor))
                    }
                    val coupleColored = coupleCourses.map { cw ->
                        cw.copy(course = cw.course.copy(colorInt = source.coupleColor))
                    }
                    selfColored + coupleColored
                }
            } else {
                coursesFlow
            }

        val slotsByTable = buildMap {
            put(tableId, source.timeSlots)
            if (overlay.active && overlay.coupleTableId != null) {
                put(overlay.coupleTableId, overlay.coupleTimeSlots)
            }
        }

        return combinedCoursesFlow.map { courses ->
            day.toString() to ScheduleCourseLayoutEngine.mergeCourses(
                courses = courses,
                timeSlots = source.timeSlots,
                currentWeek = pageWeekNum ?: -1,
                mode = mode,
                timeSlotsByTable = slotsByTable,
                gridTableId = tableId,
                showTimeRanges = overlay.active && overlay.timesDiffer && overlay.showTimeRanges
            )
        }
    }

    private fun scheduleSignature(slots: List<TimeSlot>): List<String> =
        slots.sortedBy { it.number }.map { "${it.number}:${it.startTime}-${it.endTime}" }

    private fun scheduleTimesDiffer(selfSlots: List<TimeSlot>, coupleSlots: List<TimeSlot>): Boolean {
        if (selfSlots.isEmpty() && coupleSlots.isEmpty()) return false
        return scheduleSignature(selfSlots) != scheduleSignature(coupleSlots)
    }

    init {
        viewModelScope.launch {
            currentTableIdFlow.collect {
                if (_uiState.value.floatingCourse != null) exitFloatingMode()
            }
        }

        viewModelScope.launch {
            val baseSourceFlow = combine(
                currentTableIdFlow,
                courseTableConfigFlow,
                styleFlow,
                _pagerMondayDate,
                timeSlotsFlow
            ) { tableId, config, style, mondayDate, timeSlots ->
                ScheduleSourceSnapshot(
                    currentTableId = tableId,
                    config = config,
                    style = style,
                    mondayDate = mondayDate,
                    timeSlots = timeSlots,
                    today = getTodayLocalDate()
                )
            }

            val sourceFlow = combine(baseSourceFlow, currentDateFlow()) { snapshot, today ->
                snapshot.copy(today = today)
            }

            combine(sourceFlow, currentCoursesFlow, coupleOverlayContextFlow) { source, cache, overlay ->
                val config = source.config
                val style = source.style
                val mondayDate = source.mondayDate
                val timeSlots = source.timeSlots
                val composedStyle = style.toComposedStyle()
                val startDate = config?.semesterStartDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val firstDayOfWeekInt = config?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber
                val totalWeeks = config?.semesterTotalWeeks ?: 20
                val today = source.today

                val currentWeekNum = appSettingsRepository.getWeekIndexAtDate(
                    targetDate = today,
                    startDateStr = config?.semesterStartDate,
                    firstDayOfWeekInt = firstDayOfWeekInt
                )

                val weekIndex = appSettingsRepository.getWeekIndexAtDate(
                    targetDate = mondayDate,
                    startDateStr = config?.semesterStartDate,
                    firstDayOfWeekInt = firstDayOfWeekInt
                )

                val currentSectionIndex = calculateCurrentSectionIndex(timeSlots)
                val daysUntil = if (startDate != null && today < startDate) {
                    today.daysUntil(startDate).toLong()
                } else 0L

                val previousState = _uiState.value
                val slotsByTable = if (overlay.active && overlay.coupleTableId != null) {
                    mapOf(
                        source.currentTableId to timeSlots,
                        overlay.coupleTableId to overlay.coupleTimeSlots
                    )
                } else {
                    mapOf(source.currentTableId to timeSlots)
                }

                WeeklyScheduleUiState(
                    style = composedStyle,
                    showWeekends = config?.showWeekends ?: false,
                    totalWeeks = totalWeeks,
                    courseCache = cache,
                    currentMergedCourses = cache[mondayDate.toString()] ?: emptyList(),
                    timeSlots = timeSlots,
                    isSemesterSet = startDate != null,
                    semesterStartDate = startDate,
                    firstDayOfWeek = firstDayOfWeekInt,
                    weekIndexInPager = weekIndex,
                    currentWeekNumber = currentWeekNum,
                    pagerMondayDate = mondayDate,
                    currentSectionIndex = currentSectionIndex,
                    daysUntilStart = daysUntil,
                    floatingCourse = previousState.floatingCourse,
                    floatingSourceWeek = previousState.floatingSourceWeek,
                    coupleOverlayActive = overlay.active,
                    coupleTimesDiffer = overlay.timesDiffer,
                    timeSlotsByTable = slotsByTable
                )
            }.flowOn(Dispatchers.Default)
                .collect { _uiState.value = it }
        }

        viewModelScope.launch {
            currentTableIdFlow
                .flatMapLatest { tableId ->
                    courseTableRepository.getCoursesWithWeeksByTableId(tableId)
                }
                .distinctUntilChanged()
                .collect { courses ->
                    val style = styleFlow.firstOrNull() ?: return@collect
                    ensureDistinctCourseColors(courses, style)
                }
        }

        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val slots = _uiState.value.timeSlots
                val newIndex = calculateCurrentSectionIndex(slots)
                _uiState.update { state ->
                    if (newIndex != state.currentSectionIndex) {
                        state.copy(currentSectionIndex = newIndex)
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun calculateCurrentSectionIndex(timeSlots: List<TimeSlot>): Int {
        if (timeSlots.isEmpty()) return -1
        val now = getCurrentLocalTime()
        val currentMinutes = now.hour * 60 + now.minute

        timeSlots.forEachIndexed { _, slot ->
            val startMinutes = TimeTextUtils.parseMinutesOfDayOrNull(slot.startTime)
                ?: return@forEachIndexed
            val endMinutes = TimeTextUtils.parseMinutesOfDayOrNull(slot.endTime)
                ?: return@forEachIndexed
            if (currentMinutes in startMinutes until endMinutes) {
                return slot.number
            }
        }
        return -1
    }

    fun updatePagerDate(newDate: LocalDate) = _pagerMondayDate.update { newDate }

    fun updateScheduleViewMode(mode: ScheduleViewMode) = viewModelScope.launch {
        appSettingsRepository.updateScheduleViewMode(mode)
    }

    fun switchCourseTable(tableId: String) {
        viewModelScope.launch {
            appSettingsRepository.updateCurrentCourseTableId(tableId)
        }
    }

    fun deleteCourseWeekOccurrence(courseId: String, weekNumber: Int) {
        viewModelScope.launch {
            val succeeded = runSuspendCatching {
                courseTableRepository.deleteCourseWeekOccurrence(courseId, weekNumber)
            }.isSuccess
            _deleteOccurrenceResult.emit(succeeded)
        }
    }

    private suspend fun ensureDistinctCourseColors(courses: List<CourseWithWeeks>, style: ScheduleGridStyle) {
        val distinctCourses = courses
            .filter { !it.course.isCrush }
            .distinctBy { it.course.id }
        if (distinctCourses.isEmpty()) return

        val colorByName = style.resolveDistinctColorIndices(
            distinctCourses
                .groupBy { it.course.name }
                .mapValues { (_, group) -> group.map { it.course.colorInt } }
        )

        distinctCourses.forEach { courseWithWeeks ->
            val target = colorByName[courseWithWeeks.course.name] ?: return@forEach
            if (courseWithWeeks.course.colorInt != target) {
                courseTableRepository.updateCourseColor(courseWithWeeks.course.id, target)
            }
        }
    }

    fun enterFloatingMode(course: CourseWithWeeks, sourceWeek: Int) {
        _uiState.update {
            it.copy(
                floatingCourse = course,
                floatingSourceWeek = sourceWeek
            )
        }
    }

    fun exitFloatingMode() {
        _uiState.update {
            it.copy(
                floatingCourse = null,
                floatingSourceWeek = null
            )
        }
    }

    fun updateCourseTimeByFloatingGesture(
        targetWeek: Int,
        targetDay: Int,
        startSection: Float,
        endSection: Float,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val state = _uiState.value
                val courseWrapper = state.floatingCourse ?: return@launch
                val sourceWeek = state.floatingSourceWeek ?: return@launch
                val mode = state.style.scheduleMode
                val slots = state.timeSlots

                val currentSettings = appSettingsRepository.getAppSettingsOnce()
                val tableId = currentSettings.currentCourseTableId
                if (tableId.isBlank()) return@launch

                val originalCourse = courseWrapper.course

                val updatedCourseForTime = if (mode == ScheduleModeProto.TIME_24H_MODE) {
                    val parsedSlots = slots.sortedParsedTimeSlots()
                    val baseStartTime = ScheduleCourseLayoutEngine.gridScaleToTime(startSection, parsedSlots, mode)
                    val originalDurationMinutes = resolveOriginalCourseDurationMinutes(originalCourse, parsedSlots)
                    val newStartTime = baseStartTime
                    val startMinutesFromMidnight = newStartTime.hour * 60 + newStartTime.minute
                    val rawEndMinutes = startMinutesFromMidnight + originalDurationMinutes

                    val (finalEndTime, isTruncatedToMidnight) = if (rawEndMinutes >= 1440) {
                        LocalTime(23, 59) to true
                    } else {
                        val endSec = (newStartTime.toSecondOfDay() + originalDurationMinutes * 60) % (24 * 3600)
                        LocalTime(endSec / 3600, (endSec % 3600) / 60) to false
                    }
                    val calcStartSection = newStartTime.hour + 1
                    val finalEndSection = resolve24HourEndSection(finalEndTime, isTruncatedToMidnight)

                    originalCourse.copy(
                        day = targetDay,
                        isCustomTime = true,
                        customStartTime = newStartTime.formatToHHmm(),
                        customEndTime = finalEndTime.formatToHHmm(),
                        startSection = calcStartSection.coerceIn(1, HOURS_PER_DAY),
                        endSection = finalEndSection
                    )
                } else {
                    val maxSlotNumber = slots.maxOfOrNull { it.number } ?: return@launch
                    val newStartSection = startSection.toInt().coerceIn(1, maxSlotNumber)
                    val newEndSection = endSection.toInt().coerceIn(1, maxSlotNumber)
                    if (newStartSection > newEndSection ||
                        slots.none { it.number == newStartSection } || slots.none { it.number == newEndSection }) return@launch

                    originalCourse.copy(
                        day = targetDay,
                        isCustomTime = false,
                        customStartTime = null,
                        customEndTime = null,
                        startSection = newStartSection,
                        endSection = newEndSection
                    )
                }

                val isNoPositionChange = originalCourse.day == updatedCourseForTime.day &&
                    originalCourse.startSection == updatedCourseForTime.startSection &&
                    originalCourse.endSection == updatedCourseForTime.endSection &&
                    originalCourse.customStartTime == updatedCourseForTime.customStartTime &&
                    originalCourse.customEndTime == updatedCourseForTime.customEndTime

                if (sourceWeek == targetWeek && isNoPositionChange) {
                    return@launch
                }

                if (courseWrapper.weeks.size <= 1) {
                    courseTableRepository.upsertCourse(updatedCourseForTime, listOf(targetWeek))
                } else {
                    val remainingWeeks = courseWrapper.weeks
                        .map { it.weekNumber }
                        .filter { it != sourceWeek }
                    val finalClonedCourse = updatedCourseForTime.copy(id = Uuid.random().toString())
                    courseTableRepository.moveCourseSingleWeekOccurrence(
                        originalCourse = originalCourse,
                        remainingWeeks = remainingWeeks,
                        movedCourse = finalClonedCourse,
                        targetWeek = targetWeek
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "跨周复制课程失败", e)
                _gestureSaveFailed.tryEmit(Unit)
            } finally {
                _uiState.update {
                    it.copy(
                        floatingCourse = null,
                        floatingSourceWeek = null
                    )
                }
                onComplete()
            }
        }
    }

    fun updateCourseTimeByGesture(
        courseId: String,
        targetDay: Int,
        startSection: Float,
        endSection: Float,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val state = _uiState.value
                val mode = state.style.scheduleMode
                val slots = state.timeSlots
                val currentWeek = state.weekIndexInPager ?: state.currentWeekNumber ?: return@launch

                val currentSettings = appSettingsRepository.getAppSettingsOnce()
                val tableId = currentSettings.currentCourseTableId
                if (tableId.isBlank()) return@launch

                val allCoursesWithWeeks = courseTableRepository.getCoursesWithWeeksByTableId(tableId).firstOrNull() ?: return@launch
                val targetWrapper = allCoursesWithWeeks.find { it.course.id == courseId } ?: return@launch
                val originalCourse = targetWrapper.course

                val updatedCourseForTime = if (mode == ScheduleModeProto.TIME_24H_MODE) {
                    val parsedSlots = slots.sortedParsedTimeSlots()
                    val newStartTime = ScheduleCourseLayoutEngine.gridScaleToTime(startSection, parsedSlots, mode)
                    val newEndTime = ScheduleCourseLayoutEngine.gridScaleToTime(endSection, parsedSlots, mode)
                    if (newEndTime <= newStartTime) return@launch

                    originalCourse.copy(
                        day = targetDay,
                        isCustomTime = true,
                        customStartTime = newStartTime.formatToHHmm(),
                        customEndTime = newEndTime.formatToHHmm(),
                        startSection = (newStartTime.hour + 1).coerceIn(1, HOURS_PER_DAY),
                        endSection = resolve24HourEndSection(newEndTime)
                    )
                } else {
                    val maxSlotNumber = slots.maxOfOrNull { it.number } ?: return@launch
                    val newStartSection = (startSection.toInt() + 1).coerceIn(1, maxSlotNumber)
                    val newEndSection = endSection.toInt().coerceIn(1, maxSlotNumber)
                    if (newStartSection > newEndSection ||
                        slots.none { it.number == newStartSection } || slots.none { it.number == newEndSection }) return@launch

                    originalCourse.copy(
                        day = targetDay,
                        isCustomTime = false,
                        customStartTime = null,
                        customEndTime = null,
                        startSection = newStartSection,
                        endSection = newEndSection
                    )
                }
                val isNoPositionChange = originalCourse.day == updatedCourseForTime.day &&
                    originalCourse.startSection == updatedCourseForTime.startSection &&
                    originalCourse.endSection == updatedCourseForTime.endSection &&
                    originalCourse.customStartTime == updatedCourseForTime.customStartTime &&
                    originalCourse.customEndTime == updatedCourseForTime.customEndTime

                if (isNoPositionChange) {
                    return@launch
                }

                if (targetWrapper.weeks.size <= 1) {
                    val weekNumbers = targetWrapper.weeks.map { it.weekNumber }
                    courseTableRepository.upsertCourse(updatedCourseForTime, weekNumbers)
                } else {
                    val remainingWeeks = targetWrapper.weeks
                        .map { it.weekNumber }
                        .filter { it != currentWeek }
                    val finalClonedCourse = updatedCourseForTime.copy(id = Uuid.random().toString())
                    courseTableRepository.moveCourseSingleWeekOccurrence(
                        originalCourse = originalCourse,
                        remainingWeeks = remainingWeeks,
                        movedCourse = finalClonedCourse,
                        targetWeek = currentWeek
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "课程移动到目标周失败", e)
                _gestureSaveFailed.tryEmit(Unit)
            } finally {
                onComplete()
            }
        }
    }

    /** 展平排版调度引擎（委托给 [ScheduleCourseLayoutEngine]）。 */
    fun mergeCourses(
        courses: List<CourseWithWeeks>,
        timeSlots: List<TimeSlot>,
        currentWeek: Int,
        mode: ScheduleModeProto = ScheduleModeProto.SECTION_MODE,
        timeSlotsByTable: Map<String, List<TimeSlot>> = emptyMap(),
        gridTableId: String? = null,
        showTimeRanges: Boolean = false
    ): List<MergedCourseBlock> = ScheduleCourseLayoutEngine.mergeCourses(
        courses = courses,
        timeSlots = timeSlots,
        currentWeek = currentWeek,
        mode = mode,
        timeSlotsByTable = timeSlotsByTable,
        gridTableId = gridTableId,
        showTimeRanges = showTimeRanges
    )
}
