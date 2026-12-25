package com.shangkeschedule.ui.settings.notification

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.api.date.ApiDateImporter
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.data.db.widget.WidgetCourse
import com.shangkeschedule.data.model.AutoControlMode
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.MorningAlarmMode
import com.shangkeschedule.data.model.MorningAlarmWeeklyTimes
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.MorningAlarmSemesterRepository
import com.shangkeschedule.data.repository.WidgetRepository
import com.shangkeschedule.notification.plan.MorningAlarmHybridPlan
import com.shangkeschedule.notification.plan.MorningAlarmPlan
import com.shangkeschedule.notification.plan.MorningAlarmSemesterProjection
import com.shangkeschedule.notification.plan.MorningAlarmWeeklyRisk
import com.shangkeschedule.tool.HolidayRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import org.koin.core.annotation.KoinViewModel

/**
 * 通知设置页面弹窗状态
 */
sealed interface NotificationDialogType {
    data object None : NotificationDialogType
    data object EditRemindMinutes : NotificationDialogType
    data object AutoModeSelection : NotificationDialogType
    data object ClearConfirmation : NotificationDialogType

    /** 管理跳过日期：手动增删放假 / 停课日期。 */
    data object ManageSkippedDates : NotificationDialogType

    /** 编辑早八闹钟的提前分钟数。 */
    data object EditMorningAlarmLead : NotificationDialogType

    /** 配置用户自行核对的每周系统闹钟。 */
    data object EditMorningAlarmWeekly : NotificationDialogType
}

/** 仅完整区间可用于放行每周闹钟；无效星期或时间一律拒绝。 */
internal fun morningWeeklyUnsafeDays(
    projection: MorningAlarmSemesterProjection.Result,
    times: Map<Int, String>
): Set<Int> {
    if (times.isEmpty() || MorningAlarmWeeklyTimes.normalize(times) != times) return times.keys
    val start = projection.coverageStart ?: return times.keys
    val end = projection.coverageEnd ?: return times.keys
    val weekly = times.mapKeys { (day, _) -> DayOfWeek.entries.first { it.isoDayNumber == day } }
        .mapValues { (_, time) -> LocalTime.parse(time) }
    return MorningAlarmWeeklyRisk.assess(start, end, projection.complete, projection.alarms, weekly)
        .unsafe.keys.map { it.isoDayNumber }.toSet()
}

/**
 * 通知设置页面 UI 状态
 *
 * @property reminderEnabled 课程提醒开关
 * @property remindBeforeMinutes 提前提醒分钟数
 * @property skippedDates 跳过的节假日日期集合
 * @property isLoading 是否正在加载或导入数据
 * @property exactAlarmStatus 系统精确闹钟权限允许状态
 * @property dndPermissionStatus 系统勿扰权限允许状态
 * @property autoModeEnabled 自动模式（勿扰/静音）开关
 * @property autoControlMode 自动控制模式类型
 * @property compatWearableSync 穿戴设备兼容同步开关
 * @property dynamicIslandEnabled 灵动岛（Android 16 实时更新）开关
 * @property morningAlarmEnabled 早八闹钟开关
 * @property morningAlarmLeadMinutes 早八闹钟提前分钟数
 * @property morningAlarmMode 早八闹钟排程方式（逐日 / 结合每周重复）
 * @property morningAlarmWeeklyTimes 用户已确认的每周响铃星期与时刻（ISO 星期 → HH:mm）
 * @property morningAlarmWeekdaySuggestions 按课表算出的各星期建议时刻（勾选每周时的初值）
 * @property nextMorningAlarm 下一个早八闹钟预览；null = 近期无需早起
 * @property activeDialog 当前展示的弹窗类型
 */
@Immutable
data class NotificationSettingsUiState(
    val reminderEnabled: Boolean = false,
    val remindBeforeMinutes: Int = 15,
    val skippedDates: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val exactAlarmStatus: Boolean = false,
    val dndPermissionStatus: Boolean = false,
    val autoModeEnabled: Boolean = false,
    val autoControlMode: AutoControlMode = AutoControlMode.DND,
    val compatWearableSync: Boolean = false,
    val dynamicIslandEnabled: Boolean = false,
    val nextClassNotificationEnabled: Boolean = false,
    val examCountdownReminderEnabled: Boolean = false,
    val morningAlarmEnabled: Boolean = false,
    val morningAlarmLeadMinutes: Int = 45,
    val morningAlarmMode: MorningAlarmMode = MorningAlarmMode.SMART_DAILY,
    val morningAlarmWeeklyTimes: Map<Int, String> = emptyMap(),
    val morningAlarmWeekdaySuggestions: Map<Int, String> = emptyMap(),
    val nextMorningAlarm: MorningAlarmPlan.MorningAlarm? = null,
    val activeDialog: NotificationDialogType = NotificationDialogType.None
)

/**
 * 通知设置 ViewModel
 *
 * 负责管理通知设置页面的 UI 状态及与配置存储库的数据持久化交互。
 *
 * 相对旧实现的两点重构：
 *  1. 所有写操作改走 `AppSettingsRepository` 的**单字段原子更新**方法，
 *     不再 `first()` 读→`copy()`→整写 30+ 键（既有读写竞态，又会连带重写无关设置）；
 *  2. 新增早八闹钟的状态与「下一个闹钟」预览（读课程表算第一节课）。
 */
@KoinViewModel
class NotificationSettingsViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val widgetRepository: WidgetRepository,
    private val morningAlarmSemesterRepository: MorningAlarmSemesterRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationSettingsUiState())
    val uiState: StateFlow<NotificationSettingsUiState> = _uiState.asStateFlow()
    private var previewJob: Job? = null

    init {
        loadSettings()
    }

    /**
     * 加载本地通知设置配置
     */
    private fun loadSettings() {
        viewModelScope.launch {
            appSettingsRepository.getAppSettings().collect { settings ->
                _uiState.update {
                    it.copy(
                        reminderEnabled = settings.reminderEnabled,
                        remindBeforeMinutes = settings.remindBeforeMinutes,
                        skippedDates = settings.skippedDates,
                        autoModeEnabled = settings.autoModeEnabled,
                        autoControlMode = settings.autoControlMode,
                        compatWearableSync = settings.compatWearableSync,
                        dynamicIslandEnabled = settings.dynamicIslandEnabled,
                        nextClassNotificationEnabled = settings.nextClassNotificationEnabled,
                        examCountdownReminderEnabled = settings.examCountdownReminderEnabled,
                        morningAlarmEnabled = settings.morningAlarmEnabled,
                        morningAlarmLeadMinutes = settings.morningAlarmLeadMinutes,
                        morningAlarmMode = settings.morningAlarmMode,
                        morningAlarmWeeklyTimes = settings.morningAlarmWeeklyTimes
                    )
                }
                refreshMorningAlarmPreview()
            }
        }
    }

    /**
     * 重算「下一个早八闹钟」预览与「各星期建议时刻」。
     *
     * 读课程表里未来 7 天的课，取每天最早的一节按提前量回推：
     *  - [NotificationSettingsUiState.nextMorningAlarm] 取最近的一条（null = 近期无需早起）；
     *  - [NotificationSettingsUiState.morningAlarmWeekdaySuggestions] 按**实际响铃星期**汇总，
     *    作为周核对弹窗里勾选某天时的初值。此前该弹窗把初值写死成 `"07:15"`，
     *    与用户设置的提前量和当天第一节完全脱钩。
     */
    fun refreshMorningAlarmPreview() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val computed = runSuspendCatching {
                withContext(Dispatchers.IO) {
                    val state = _uiState.value
                    val today = Clock.System.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault())
                        .date
                    val courses: List<WidgetCourse> = widgetRepository
                        .getWidgetCoursesByDateRange(today.toString(), today.plusDaysCompat(7).toString())
                        .first()
                    MorningAlarmPlan.plan(
                        courses = courses,
                        skippedDates = state.skippedDates,
                        today = today,
                        days = 7,
                        leadMinutes = state.morningAlarmLeadMinutes
                    )
                }
            }.getOrNull()
            val suggestions = computed
                ?.let { MorningAlarmHybridPlan.suggestTimes(it) }
                ?.mapKeys { (day, _) -> day.isoDayNumber }
                ?.mapValues { (_, time) -> MorningAlarmPlan.formatTime(time) }
                .orEmpty()
            _uiState.update {
                it.copy(
                    nextMorningAlarm = computed?.firstOrNull(),
                    morningAlarmWeekdaySuggestions = suggestions
                )
            }
        }
    }

    private fun LocalDate.plusDaysCompat(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

    /**
     * 显示指定的弹窗
     */
    fun showDialog(type: NotificationDialogType) {
        _uiState.update { it.copy(activeDialog = type) }
    }

    /**
     * 关闭当前弹窗
     */
    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = NotificationDialogType.None) }
    }

    /**
     * 更新精确闹钟权限允许状态
     */
    fun updateExactAlarmStatus(hasPermission: Boolean) {
        _uiState.update { it.copy(exactAlarmStatus = hasPermission) }
    }

    /**
     * 更新勿扰权限允许状态
     */
    fun updateDndPermissionStatus(hasPermission: Boolean) {
        _uiState.update { it.copy(dndPermissionStatus = hasPermission) }
    }

    /** 更新课程提醒开关状态。 */
    fun updateReminderEnabled(isEnabled: Boolean) {
        viewModelScope.launch { appSettingsRepository.updateReminderEnabled(isEnabled) }
    }

    /** 更新穿戴设备兼容同步开关状态。 */
    fun updateCompatWearableSync(isEnabled: Boolean) {
        viewModelScope.launch { appSettingsRepository.updateCompatWearableSync(isEnabled) }
    }

    /** 更新状态栏「灵动岛」开关（Android 16 实时更新）。 */
    fun updateDynamicIslandEnabled(isEnabled: Boolean) {
        viewModelScope.launch { appSettingsRepository.updateDynamicIslandEnabled(isEnabled) }
    }

    /**
     * 更新「下一节课常驻通知」开关。
     *
     * 不需要在这里手动触发重排：该字段已进 [SyncManager] 的
     * `NotificationSettingsSignature`，开关一变就会走 `NotificationScheduler.reschedule()`
     * 立刻投递/撤下通知并（反）注册 15 分钟刷新任务。
     */
    fun updateNextClassNotificationEnabled(isEnabled: Boolean) {
        viewModelScope.launch { appSettingsRepository.updateNextClassNotificationEnabled(isEnabled) }
    }

    /** 更新「考试倒计时提醒」开关（同样由设置签名驱动重排）。 */
    fun updateExamCountdownReminderEnabled(isEnabled: Boolean) {
        viewModelScope.launch { appSettingsRepository.updateExamCountdownReminderEnabled(isEnabled) }
    }

    /** 更新早八闹钟开关。 */
    fun updateMorningAlarmEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            appSettingsRepository.updateMorningAlarmEnabled(isEnabled)
            refreshMorningAlarmPreview()
        }
    }

    /** 保存早八闹钟提前分钟数并关闭弹窗。 */
    fun updateMorningAlarmLeadMinutes(minutes: Int) {
        viewModelScope.launch {
            appSettingsRepository.updateMorningAlarmLeadMinutes(minutes)
            refreshMorningAlarmPreview()
            dismissDialog()
        }
    }

    /** 保存后回读完整快照，供平台侧绑定当前 revision 进行人工确认。 */
    suspend fun saveMorningAlarmSchedule(mode: MorningAlarmMode, times: Map<Int, String>, revision: String): AppSettingsModel {
        appSettingsRepository.updateMorningAlarmSchedule(mode, times, revision)
        return appSettingsRepository.getAppSettingsOnce()
    }

    suspend fun currentMorningAlarmSchedule(): AppSettingsModel = appSettingsRepository.getAppSettingsOnce()

    /** 每次创建或保存前重新读取课表；未知状态按全部选中星期有风险处理。 */
    suspend fun unsafeMorningAlarmWeekdays(times: Map<Int, String>): Set<Int> = withContext(Dispatchers.IO) {
        try {
            val settings = appSettingsRepository.getAppSettingsOnce()
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val projection = morningAlarmSemesterRepository.read(today, settings.morningAlarmLeadMinutes)
            morningWeeklyUnsafeDays(projection, times)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            times.keys
        }
    }

    /**
     * 保存提前提醒分钟数并关闭弹窗
     */
    fun updateRemindBeforeMinutes(minutes: Int) {
        viewModelScope.launch {
            appSettingsRepository.updateRemindBeforeMinutes(minutes)
            dismissDialog()
        }
    }

    /**
     * 更新自动模式开关状态及控制类型，更新完成后关闭弹窗。
     * 开关与模式一起原子写入（避免「已开启但模式仍是旧值」的中间态被调度器读到）。
     */
    fun updateAutoMode(isEnabled: Boolean, newControlMode: AutoControlMode) {
        viewModelScope.launch {
            appSettingsRepository.updateAutoMode(isEnabled, newControlMode)
            dismissDialog()
        }
    }

    /**
     * 从网络同步并更新节假日跳过日期
     *
     * @param onResult 导入结果回调，value 为本次合并的假期日期条数
     */
    // R59-01：改用 Result<Int> 携带实际导入条数；旧实现内部吞异常且不重抛，外层 runCatching 恒得 Success，
    // UI 无法区分「导入成功」与「远端不可达、什么都没导入」。
    fun updateHolidays(onResult: (Result<Int>) -> Unit = {}) {
        var started = false
        _uiState.update { state ->
            if (state.isLoading) {
                state
            } else {
                started = true
                state.copy(isLoading = true)
            }
        }
        if (!started) return
        viewModelScope.launch {
            val result = try {
                runSuspendCatching {
                    withContext(Dispatchers.IO) {
                        ApiDateImporter.importAndSaveSkippedDates(appSettingsRepository)
                    }
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
            refreshMorningAlarmPreview()
            onResult(result)
        }
    }

    /**
     * 清除所有已跳过的节假日日期
     *
     * @param onResult 清除结果回调
     */
    fun clearSkippedDates(onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val result = runSuspendCatching { appSettingsRepository.updateSkippedDates(emptySet()) }
            if (result.isSuccess) {
                refreshMorningAlarmPreview()
                dismissDialog()
            }
            onResult(result)
        }
    }

    /**
     * 手动新增一个跳过日期（放假 / 停课）。
     *
     * 与「联网更新节假日」共用同一份集合，写入即生效：设置变更经 DataStore Flow
     * 传导到提醒排程、早八闹钟与小组件课表，无需额外触发同步。
     */
    fun addSkippedDate(date: LocalDate) {
        viewModelScope.launch {
            runSuspendCatching { appSettingsRepository.addSkippedDates(listOf(date.toString())) }
            refreshMorningAlarmPreview()
        }
    }

    /** 手动移除一个跳过日期。 */
    fun removeSkippedDate(date: String) {
        viewModelScope.launch {
            runSuspendCatching { appSettingsRepository.removeSkippedDate(date) }
            refreshMorningAlarmPreview()
        }
    }

    /**
     * 按区间批量新增跳过日期（寒假、国庆等连续假期）。
     *
     * @param onResult 回调 false 表示区间非法（结束早于开始，或超过
     *                 [HolidayRange.MAX_DAYS] 天）而**未写入任何日期**。
     */
    fun addSkippedDateRange(start: LocalDate, end: LocalDate, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val dates = HolidayRange.expand(start, end)
            if (dates == null) {
                onResult(false)
                return@launch
            }
            val result = runSuspendCatching { appSettingsRepository.addSkippedDates(dates) }
            refreshMorningAlarmPreview()
            onResult(result.isSuccess)
        }
    }
}
