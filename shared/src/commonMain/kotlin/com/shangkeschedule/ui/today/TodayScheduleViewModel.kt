package com.shangkeschedule.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseTableConfig
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.ScheduleEvent
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.db.main.TodoItem
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.model.NextCardMode
import com.shangkeschedule.data.model.TimeSlotSchedule
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseTableRepository
import com.shangkeschedule.data.repository.GradeRepository
import com.shangkeschedule.data.repository.GradeSummary
import com.shangkeschedule.data.repository.ScheduleEventRepository
import com.shangkeschedule.data.repository.StyleSettingsRepository
import com.shangkeschedule.data.repository.TimeSlotRepository
import com.shangkeschedule.data.repository.TodoRepository
import com.shangkeschedule.data.time.currentDateFlow
import com.shangkeschedule.tool.AppLog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.KoinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.error_schedule_load_failed
import kotlin.time.Clock

private const val TAG = "TodayScheduleViewModel"

@KoinViewModel
class TodayScheduleViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val styleSettingsRepository: StyleSettingsRepository,
    private val timeSlotRepository: TimeSlotRepository,
    private val todoRepository: TodoRepository,
    private val scheduleEventRepository: ScheduleEventRepository,
    private val gradeRepository: GradeRepository
) : ViewModel() {

    /** 今日页实际消费的设置窄键，拦截主题、动效、提醒等无关写入。 */
    private data class TodaySettingsKey(
        val tableId: String,
        val skippedDates: Set<String>,
        val coupleScheduleEnabled: Boolean,
        val selfCourseColorIndex: Int,
        val crushCourseColorIndex: Int,
        val nextCardMode: NextCardMode
    )

    /**
     * 某日课程流（含情侣叠加）：本人课程 +（开关开启且存在配对情侣课表时）情侣课表课程。
     *
     * 情侣课程按情侣课表自己的作息解析节次时间并烘焙进副本的 customStart/EndTime
     * （不落库），后续列表页统一按当前表 slotMap 解析时间时，TA 的课程用的就是
     * TA 自己的作息而非本人的。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun mergedDayCoursesFlow(
        settingsKey: TodaySettingsKey,
        tableId: String,
        weekIndex: Int,
        dayOfWeek: Int,
        targetDate: LocalDate
    ): Flow<List<CourseWithWeeks>> {
        val selfFlow = courseTableRepository.getCoursesForDay(tableId, weekIndex, dayOfWeek)
        if (!settingsKey.coupleScheduleEnabled) return selfFlow

        // 当前表本身就是情侣课表（单独显示）时查不到配对表 → 自动回落为仅本人（即 TA）课程
        return courseTableRepository.getCoupleTableFor(tableId).flatMapLatest { coupleTable ->
            if (coupleTable == null) return@flatMapLatest selfFlow

            val coupleConfigFlow = appSettingsRepository.getCourseTableConfigFlow(coupleTable.id)
            combine(
                selfFlow,
                courseTableRepository.getCoursesForDay(coupleTable.id, weekIndex, dayOfWeek),
                timeSlotRepository.getScheduleFlow(coupleTable.id, coupleConfigFlow)
            ) { selfCourses, coupleCourses, coupleSchedule ->
                val slotByNumber = coupleSchedule.forDate(targetDate).associateBy { it.number }
                val selfColored = selfCourses.map { cw ->
                    cw.copy(course = cw.course.copy(colorInt = settingsKey.selfCourseColorIndex))
                }
                val coupleColored = coupleCourses.map { cw ->
                    val course = cw.course
                    val startSlot = slotByNumber[course.startSection]
                    val endSlot = slotByNumber[course.endSection]
                    cw.copy(
                        course = course.copy(
                            colorInt = settingsKey.crushCourseColorIndex,
                            customStartTime = course.customStartTime ?: startSlot?.startTime,
                            customEndTime = course.customEndTime ?: endSlot?.endTime
                        )
                    )
                }
                selfColored + coupleColored
            }
        }
    }

    companion object {
        private const val DEFAULT_SEMESTER_TOTAL_WEEKS = 20
        private const val MAX_TIME_SORT_KEY = "99:99"

        /** 「下一次日程」跨天查询窗口：今天起的天数。 */
        private const val EVENT_LOOKAHEAD_DAYS = 30
    }

    val gridStyle: StateFlow<ScheduleGridStyle> = styleSettingsRepository.styleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleGridStyle())

    /**
     * 今日页「成绩 / GPA」卡数据（v4.66.0）。
     *
     * 成绩在今日页只做「一眼可见 + 入口」，完整管理仍在成绩页：原先成绩页唯一的入口是
     * 「教务抓取成功后跳转」，用户升级后根本找不到它。空数据时 courseCount = 0，
     * 卡片降级为引导文案（点进去录入 / 导入），不渲染空数字。
     */
    val gradeSummary: StateFlow<GradeSummary> = combine(
        gradeRepository.getAllGrades(),
        appSettingsRepository.getAppSettings().map { it.gpaScale }.distinctUntilChanged()
    ) { grades, scale ->
        gradeRepository.computeSummary(grades, scale)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        GradeSummary(null, null, 0.0, 0, 0)
    )

    /**
     * 手动刷新触发器（v3.43.0 ·《交互动效审查》P2「下拉刷新」）。
     *
     * 每次 +1 都会让 [uiState] 的整条查询链重新装配，从而强制从数据库重读一遍。
     * 本页数据本是 DB Flow 驱动（自动推送），因此刷新的语义是「立刻重读一次」，
     * 而不是「首次加载」——用来消解用户「数据是不是没更新」的疑虑。
     */
    private val refreshTrigger = MutableStateFlow(0)

    /** 下拉刷新入口：重读今日课程 / 日程 / 待办。 */
    fun refresh() {
        refreshTrigger.value += 1
    }

    /**
     * 一次订阅的完整查询链（v4.64.28）。
     * 拆成独立属性的原因：`catch` 若挂在最外层，接住异常后整条 flow 即 completed ——
     * 此后 `refreshTrigger` 再 +1 也没人收集，重试会变成死按钮。
     * 包进 [refreshTrigger] 的 flatMapLatest 之后，重试才能真正重建这条链。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val todayDataFlow: Flow<TodayUiState> = combine(
        appSettingsRepository.getAppSettings()
            .map { settings ->
                TodaySettingsKey(
                    tableId = settings.currentCourseTableId,
                    skippedDates = settings.skippedDates,
                    coupleScheduleEnabled = settings.coupleScheduleEnabled,
                    selfCourseColorIndex = settings.selfCourseColorIndex,
                    crushCourseColorIndex = settings.crushCourseColorIndex,
                    nextCardMode = settings.nextCardMode
                )
            }
            .distinctUntilChanged(),
        // 跨天自动重算：today 不再是流装配期的一次性快照，午夜后状态机与课程查询全部刷新
        currentDateFlow()
    ) { settingsKey, today ->
        settingsKey to today
    }.flatMapLatest { (settingsKey, today) ->
            val tableId = settingsKey.tableId
            val todayStr = today.toString()
            val dayOfWeek = today.dayOfWeek.isoDayNumber

            appSettingsRepository.getCourseTableConfigFlow(tableId).flatMapLatest { config: CourseTableConfig? ->
                timeSlotRepository.getScheduleFlow(tableId, flowOf(config)).map { schedule: TimeSlotSchedule ->

                    val startDate = config?.semesterStartDate?.let {
                        runCatching { LocalDate.parse(it) }.getOrNull()
                    }

                    val totalWeeks = config?.semesterTotalWeeks ?: DEFAULT_SEMESTER_TOTAL_WEEKS
                    val firstDayOfWeek = config?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber
                    // 直接复用已持有的 config 与 today 计算周次，移除内层重复订阅的 calculateCurrentWeekFromDb()
                    val weekIndex = if (config != null) {
                        appSettingsRepository.getWeekIndexAtDate(
                            targetDate = today,
                            startDateStr = config.semesterStartDate,
                            firstDayOfWeekInt = firstDayOfWeek
                        )?.takeIf { it in 1..totalWeeks }
                    } else {
                        null
                    }

                    // 判定今天是否在跳过日期集合中
                    val isSkippedDay = settingsKey.skippedDates.contains(todayStr)

                    val status = when {
                        config?.semesterStartDate == null -> TodayStatus.NoSemesterConfig
                        startDate != null && today < startDate -> TodayStatus.Vacation
                        weekIndex == null -> TodayStatus.SemesterEnded
                        else -> TodayStatus.Normal
                    }

                    // 明日状态、周次与跳过日独立按明日计算（开学前一天也可正常预览开学首日课程）
                    val tomorrowDate = today.plus(1, DateTimeUnit.DAY)
                    val tomorrowWeekIndex = appSettingsRepository.getWeekIndexAtDate(
                        targetDate = tomorrowDate,
                        startDateStr = config?.semesterStartDate,
                        firstDayOfWeekInt = firstDayOfWeek
                    )
                    val tomorrowStatus = when {
                        config?.semesterStartDate == null -> TodayStatus.NoSemesterConfig
                        startDate != null && tomorrowDate < startDate -> TodayStatus.Vacation
                        tomorrowWeekIndex == null || tomorrowWeekIndex !in 1..totalWeeks -> TodayStatus.SemesterEnded
                        else -> TodayStatus.Normal
                    }
                    val isTomorrowSkipped = settingsKey.skippedDates.contains(tomorrowDate.toString())

                    DataSnapshot(
                        status = status,
                        weekIndex = weekIndex,
                        timeSlots = schedule.forDate(today),
                        tomorrowTimeSlots = schedule.forDate(tomorrowDate),
                        tomorrowStatus = tomorrowStatus,
                        tomorrowWeekIndex = tomorrowWeekIndex,
                        isTomorrowSkipped = isTomorrowSkipped,
                        startDate = startDate,
                        totalWeeks = totalWeeks,
                        firstDayOfWeek = firstDayOfWeek,
                        isSkippedDay = isSkippedDay
                    )
                }.flatMapLatest { snapshot ->
                    val tomorrowDate = today.plus(1, DateTimeUnit.DAY)
                    // 只有 Normal 状态且不是跳过日期时才查询数据库
                    val coursesFlow: Flow<List<CourseWithWeeks>> =
                        if (snapshot.status == TodayStatus.Normal && snapshot.weekIndex != null && !snapshot.isSkippedDay) {
                            mergedDayCoursesFlow(settingsKey, tableId, snapshot.weekIndex, dayOfWeek, today)
                        } else {
                            flowOf(emptyList())
                        }

                    val tomorrowDayOfWeek = tomorrowDate.dayOfWeek.isoDayNumber
                    val tomorrowCoursesFlow: Flow<List<CourseWithWeeks>> =
                        if (snapshot.tomorrowStatus == TodayStatus.Normal &&
                            snapshot.tomorrowWeekIndex != null &&
                            !snapshot.isTomorrowSkipped
                        ) {
                            mergedDayCoursesFlow(settingsKey, tableId, snapshot.tomorrowWeekIndex, tomorrowDayOfWeek, tomorrowDate)
                        } else {
                            flowOf(emptyList())
                        }
                    // 今日待办与课程并行组合进同一状态；待办不受学期状态影响，跨天随 currentDateFlow 自动重算
                    // 今日日程事件与待办同源，按日期过滤
                    // 下节课卡「下一次日程」需要跨天：额外取今天起 EVENT_LOOKAHEAD_DAYS 天内的日程
                    val upcomingEndStr = today.plus(EVENT_LOOKAHEAD_DAYS, DateTimeUnit.DAY).toString()
                    combine(
                        coursesFlow,
                        tomorrowCoursesFlow,
                        todoRepository.getTodosByDate(todayStr),
                        scheduleEventRepository.getEventsByDate(todayStr),
                        scheduleEventRepository.getEventsBetweenDates(todayStr, upcomingEndStr)
                    ) { courses, tomorrowCourses, todos, events, upcomingEvents ->
                        createSuccessState(courses, tomorrowCourses, snapshot, today, todos, events, settingsKey.nextCardMode, upcomingEvents)
                    }
                }
            }
        }
        // 显式类型实参把链路拓宽为 Flow<TodayUiState>：Flow 是协变的，仅靠属性声明的
        // Flow<TodayUiState> 不会反向影响推断，R 会被最内层 combine 固定成 Success，
        // 于是 catch 里 emit(Error) 变成类型错误。
        .catch<TodayUiState> { e ->
            // 此前这条链没有任何兜底：Room/DataStore 抛异常会直接取消收集协程，
            // 今日页便永久停在加载动画上，用户既不知情也没有重试入口。
            AppLog.e(TAG, "今日数据加载失败", e)
            emit(TodayUiState.Error(getString(Res.string.error_schedule_load_failed)))
        }
        .onStart { emit(TodayUiState.Loading) }

    /**
     * 今日页 UI 状态；[refreshTrigger] 变化即重建 [todayDataFlow]（下拉刷新与错误态重试共用）。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TodayUiState> = refreshTrigger
        .flatMapLatest { todayDataFlow }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState.Loading)

    // ─── 待办操作 ───

    /** 新增一条今日待办（日期取系统当天）。 */
    fun addTodo(title: String, note: String?, time: String?) {
        viewModelScope.launch {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            todoRepository.addTodo(today.toString(), title, note, time)
        }
    }

    /** 编辑一条待办。 */
    fun updateTodo(todo: TodoItem) {
        viewModelScope.launch {
            todoRepository.updateTodo(todo)
        }
    }

    /** 翻转一条待办的完成状态。 */
    fun toggleTodo(todoId: String, done: Boolean) {
        viewModelScope.launch {
            todoRepository.setDone(todoId, done)
        }
    }

    /** 翻转一条日程事件（「待办」分类）的完成状态。 */
    fun toggleEventDone(eventId: String, done: Boolean) {
        viewModelScope.launch {
            scheduleEventRepository.setDone(eventId, done)
        }
    }

    /** 删除一条待办。 */
    fun deleteTodo(todoId: String) {
        viewModelScope.launch {
            todoRepository.deleteTodo(todoId)
        }
    }

    /**
     * 内部辅助快照类
     */
    private data class DataSnapshot(
        val status: TodayStatus,
        val weekIndex: Int?,
        val timeSlots: List<TimeSlot>,
        val tomorrowTimeSlots: List<TimeSlot>,
        val tomorrowStatus: TodayStatus,
        val tomorrowWeekIndex: Int?,
        val isTomorrowSkipped: Boolean,
        val startDate: LocalDate?,
        val totalWeeks: Int,
        val firstDayOfWeek: Int,
        val isSkippedDay: Boolean
    )

    private fun createSuccessState(
        courses: List<CourseWithWeeks>,
        tomorrowCourses: List<CourseWithWeeks>,
        snapshot: DataSnapshot,
        today: LocalDate,
        todos: List<TodoItem> = emptyList(),
        events: List<ScheduleEvent> = emptyList(),
        nextCardMode: NextCardMode = NextCardMode.AUTO_NEXT,
        upcomingEvents: List<ScheduleEvent> = emptyList()
    ): TodayUiState.Success {
        val slotMap = snapshot.timeSlots.associateBy { it.number }
        val tomorrowSlotMap = snapshot.tomorrowTimeSlots.associateBy { it.number }

        val displayModels = courses.map { item ->
            val startSlot = slotMap[item.course.startSection]
            val endSlot = slotMap[item.course.endSection]
            CourseDisplayModel(
                course = item.course,
                startTime = item.course.customStartTime ?: startSlot?.startTime,
                endTime = item.course.customEndTime ?: endSlot?.endTime
            )
        }.sortedWith(
            compareBy<CourseDisplayModel> { it.startTime ?: MAX_TIME_SORT_KEY }
                .thenBy { it.endTime ?: MAX_TIME_SORT_KEY }
        )

        val tomorrowDisplayModels = tomorrowCourses.map { item ->
            val startSlot = tomorrowSlotMap[item.course.startSection]
            val endSlot = tomorrowSlotMap[item.course.endSection]
            CourseDisplayModel(
                course = item.course,
                startTime = item.course.customStartTime ?: startSlot?.startTime,
                endTime = item.course.customEndTime ?: endSlot?.endTime
            )
        }.sortedWith(
            compareBy<CourseDisplayModel> { it.startTime ?: MAX_TIME_SORT_KEY }
                .thenBy { it.endTime ?: MAX_TIME_SORT_KEY }
        )

        return TodayUiState.Success(
            courses = displayModels,
            tomorrowCourses = tomorrowDisplayModels,
            todos = todos,
            events = events,
            weekIndex = snapshot.weekIndex ?: 0,
            today = today,
            tomorrowDate = today.plus(1, DateTimeUnit.DAY),
            status = snapshot.status,
            startDate = snapshot.startDate,
            totalWeeks = snapshot.totalWeeks,
            firstDayOfWeek = snapshot.firstDayOfWeek,
            nextCardMode = nextCardMode,
            upcomingEvents = upcomingEvents
        )
    }
}

@androidx.compose.runtime.Immutable
data class CourseDisplayModel(
    val course: Course,
    val startTime: String?,
    val endTime: String?
)

enum class TodayStatus { Normal, NoSemesterConfig, SemesterEnded, Vacation }

@androidx.compose.runtime.Immutable
sealed class TodayUiState {
    data object Loading : TodayUiState()

    /**
     * 数据源异常（v4.64.28）：链路抛异常时的兜底态。
     * 页面据此渲染错误提示 + 重试按钮（[TodayScheduleViewModel.refresh]）。
     */
    data class Error(val message: String) : TodayUiState()

    data class Success(
        val courses: List<CourseDisplayModel>,
        val tomorrowCourses: List<CourseDisplayModel>,
        val todos: List<TodoItem>,
        val events: List<ScheduleEvent> = emptyList(),
        val weekIndex: Int,
        val today: LocalDate,
        /** 明日预览区标题所用日期（= [today] + 1 天），v4.77.6 起独立字段。 */
        val tomorrowDate: LocalDate = today.plus(1, DateTimeUnit.DAY),
        val status: TodayStatus,
        val startDate: LocalDate?,
        val totalWeeks: Int,
        val firstDayOfWeek: Int,
        /** 下节课卡「今日课程结束后」行为（v3.47.0）。 */
        val nextCardMode: NextCardMode = NextCardMode.AUTO_NEXT,
        /** 今天起未来若干天的日程（供「下一次日程」跨天解析，按日期升序）。 */
        val upcomingEvents: List<ScheduleEvent> = emptyList()
    ) : TodayUiState()
}
