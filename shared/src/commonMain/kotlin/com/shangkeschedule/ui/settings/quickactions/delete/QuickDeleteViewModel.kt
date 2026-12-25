package com.shangkeschedule.ui.settings.quickactions.delete

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseTableRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import com.shangkeschedule.ui.settings.quickactions.UiTextRes
import org.koin.core.annotation.KoinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.error_load_failed
import shangkeschedule.shared.generated.resources.error_op_failed
import shangkeschedule.shared.generated.resources.quick_delete_success
import shangkeschedule.shared.generated.resources.title_semester_not_set

/**
 * 预览项包装类：明确这门课属于哪一周，用于 UI 平铺显示
 */
data class AffectedCourseItem(
    val courseWithWeeks: CourseWithWeeks,
    val targetWeek: Int
)

@Immutable
data class QuickDeleteUiState(
    val allCourseTables: List<CourseTable> = emptyList(),
    val selectedCourseTable: CourseTable? = null,

    // 筛选维度：周次和星期
    val selectedWeeks: Set<Int> = emptySet(),
    val selectedDays: Set<Int> = emptySet(),

    // 筛选维度：日期范围
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,

    // 预览数据
    val affectedCourses: List<AffectedCourseItem> = emptyList(),
    val semesterStartDate: LocalDate? = null,
    val semesterStartDateStr: String? = null,
    val semesterTotalWeeks: Int = DEFAULT_SEMESTER_TOTAL_WEEKS,
    val firstDayOfWeek: Int = DayOfWeek.MONDAY.isoDayNumber,
    val isLoading: Boolean = false,
    val errorMessage: UiTextRes? = null,
    val successMessage: UiTextRes? = null
)

private const val DEFAULT_SEMESTER_TOTAL_WEEKS = 20
private const val MAX_DATE_RANGE_DAYS = 400

/**
 * 将日期范围转换为有效周次与星期的组合，使用统一周次解析器并过滤开学前与超学期日期。
 */
internal fun collectDateRangeWeekDayPairs(
    start: LocalDate,
    end: LocalDate,
    totalWeeks: Int,
    weekResolver: (LocalDate) -> Int?
): Set<Pair<Int, Int>> {
    if (start > end || totalWeeks <= 0) return emptySet()
    val result = mutableSetOf<Pair<Int, Int>>()
    var curr = start
    var steps = 0
    while (curr <= end && steps < MAX_DATE_RANGE_DAYS) {
        val week = weekResolver(curr)
        if (week != null && week in 1..totalWeeks) {
            result.add(week to curr.dayOfWeek.isoDayNumber)
        }
        curr = curr.plus(DatePeriod(days = 1))
        steps++
    }
    return result
}

private fun buildQuickDeleteQueryPairs(
    state: QuickDeleteUiState,
    weekIndexResolver: (targetDate: LocalDate, startDateStr: String, firstDayOfWeek: Int) -> Int?
): Set<Pair<Int, Int>> {
    val queryPairs = mutableSetOf<Pair<Int, Int>>()
    if (state.selectedWeeks.isNotEmpty() && state.selectedDays.isNotEmpty()) {
        state.selectedWeeks.forEach { w ->
            state.selectedDays.forEach { d -> queryPairs.add(w to d) }
        }
    }
    val start = state.startDate
    val end = state.endDate
    val semesterStartDateStr = state.semesterStartDateStr
    if (start != null && end != null && !semesterStartDateStr.isNullOrBlank()) {
        queryPairs.addAll(
            collectDateRangeWeekDayPairs(start, end, state.semesterTotalWeeks) { curr ->
                weekIndexResolver(curr, semesterStartDateStr, state.firstDayOfWeek)
            }
        )
    }
    return queryPairs
}

private fun flattenAffectedCourses(
    allCourses: List<CourseWithWeeks>,
    queryPairs: Set<Pair<Int, Int>>
): List<AffectedCourseItem> = allCourses.flatMap { courseWithWeeks ->
    queryPairs
        .filter { (w, d) ->
            courseWithWeeks.course.day == d &&
                courseWithWeeks.weeks.any { it.weekNumber == w }
        }
        .map { AffectedCourseItem(courseWithWeeks, it.first) }
}.sortedWith(
    compareBy(
        { it.targetWeek },
        { it.courseWithWeeks.course.day },
        { it.courseWithWeeks.course.startSection }
    )
)

@KoinViewModel
class QuickDeleteViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickDeleteUiState())
    val uiState: StateFlow<QuickDeleteUiState> = _uiState.asStateFlow()
    private var previewJob: Job? = null

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            try {
                // 获取当前设置和所有课表
                val settings = appSettingsRepository.getAppSettings().first()
                val allTables = courseTableRepository.getAllCourseTables().first()
                val selectedTable = allTables.find { it.id == settings.currentCourseTableId } ?: allTables.firstOrNull()

                // 解析当前课表的学期配置
                val courseConfig = selectedTable?.let { appSettingsRepository.getCourseConfigOnce(it.id) }
                val semesterStartDateStr = courseConfig?.semesterStartDate
                val semesterStartDate = try {
                    semesterStartDateStr?.let { LocalDate.parse(it) }
                } catch (_: Exception) { null }
                val totalWeeks = (courseConfig?.semesterTotalWeeks ?: DEFAULT_SEMESTER_TOTAL_WEEKS).coerceAtLeast(1)
                val firstDayOfWeek = courseConfig?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber

                _uiState.update { it.copy(
                    allCourseTables = allTables,
                    selectedCourseTable = selectedTable,
                    semesterStartDate = semesterStartDate,
                    semesterStartDateStr = semesterStartDateStr,
                    semesterTotalWeeks = totalWeeks,
                    firstDayOfWeek = firstDayOfWeek
                ) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(errorMessage = UiTextRes(Res.string.error_load_failed)) }
            }
        }
    }

    // --- 筛选逻辑控制 ---

    fun toggleWeek(week: Int) {
        _uiState.update { s ->
            val new = if (s.selectedWeeks.contains(week)) s.selectedWeeks - week else s.selectedWeeks + week
            s.copy(selectedWeeks = new)
        }
        refreshPreview()
    }

    fun toggleDay(day: Int) {
        _uiState.update { s ->
            val new = if (s.selectedDays.contains(day)) s.selectedDays - day else s.selectedDays + day
            s.copy(selectedDays = new)
        }
        refreshPreview()
    }

    fun selectAllDays() {
        _uiState.update { it.copy(selectedDays = (1..7).toSet()) }
        refreshPreview()
    }

    fun clearAllDays() {
        _uiState.update { it.copy(selectedDays = emptySet()) }
        refreshPreview()
    }

    fun clearWeeksAndDays() {
        _uiState.update { it.copy(selectedWeeks = emptySet(), selectedDays = emptySet()) }
        refreshPreview()
    }

    fun setDateRange(start: LocalDate, end: LocalDate) {
        _uiState.update { state ->
            val hint = if (state.semesterStartDateStr.isNullOrBlank()) {
                UiTextRes(Res.string.title_semester_not_set)
            } else {
                state.errorMessage
            }
            state.copy(startDate = start, endDate = end, errorMessage = hint)
        }
        refreshPreview()
    }

    fun clearDateRange() {
        _uiState.update { it.copy(startDate = null, endDate = null) }
        refreshPreview()
    }

    /**
     * 核心刷新预览：将多维度选择转换为 (周次, 星期) 的并集
     */
    private fun refreshPreview() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val state = _uiState.value
            val tableId = state.selectedCourseTable?.id ?: return@launch
            val noWeekDaySelection = state.selectedWeeks.isEmpty() || state.selectedDays.isEmpty()
            val noDateRangeSelection = state.startDate == null || state.endDate == null

            if (noWeekDaySelection && noDateRangeSelection) {
                _uiState.update { it.copy(affectedCourses = emptyList(), isLoading = false) }
            } else {
                _uiState.update { it.copy(isLoading = true) }
                try {
                    val queryPairs = buildQuickDeleteQueryPairs(state) { targetDate, startDateStr, firstDayOfWeek ->
                        appSettingsRepository.getWeekIndexAtDate(
                            targetDate = targetDate,
                            startDateStr = startDateStr,
                            firstDayOfWeekInt = firstDayOfWeek
                        )
                    }
                    val sortedList = if (queryPairs.isEmpty()) {
                        emptyList()
                    } else {
                        // 查询并平铺数据：一次拉取课表全量课程后内存按 (周,日) 匹配，
                        // 替代此前逐组合调用 getCoursesForDay（全选时可达 140 次全表查询，v3.54.0）
                        flattenAffectedCourses(courseTableRepository.getCoursesWithWeeksOnce(tableId), queryPairs)
                    }
                    _uiState.update { it.copy(affectedCourses = sortedList, isLoading = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _uiState.update {
                        it.copy(errorMessage = UiTextRes(Res.string.error_load_failed), isLoading = false)
                    }
                }
            }
        }
    }

    /**
     * 执行删除逻辑
     */
    fun executeDelete() {
        var snapshot: Pair<String, List<AffectedCourseItem>>? = null
        _uiState.update { state ->
            val tableId = state.selectedCourseTable?.id
            if (state.isLoading || tableId.isNullOrBlank() || state.affectedCourses.isEmpty()) {
                state
            } else {
                snapshot = tableId to state.affectedCourses
                state.copy(isLoading = true)
            }
        }
        snapshot?.let { (tableId, currentAffected) ->
            previewJob?.cancel()
            viewModelScope.launch {
                try {
                    val pairs = currentAffected.map { it.targetWeek to it.courseWithWeeks.course.day }.distinct()
                    courseTableRepository.deleteCoursesOnDates(tableId, pairs)
                    _uiState.update {
                        it.copy(
                            successMessage = UiTextRes(Res.string.quick_delete_success),
                            affectedCourses = emptyList(),
                            isLoading = false,
                            selectedWeeks = emptySet(),
                            selectedDays = emptySet(),
                            startDate = null,
                            endDate = null
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            errorMessage = UiTextRes(Res.string.error_op_failed, listOf(e.message ?: "")),
                            isLoading = false
                        )
                    }
                }
            }
        }
    }

    fun resetMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }
}
