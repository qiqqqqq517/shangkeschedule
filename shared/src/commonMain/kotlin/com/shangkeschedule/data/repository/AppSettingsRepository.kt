package com.shangkeschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.shangkeschedule.data.db.main.CourseTableConfig
import com.shangkeschedule.data.db.main.CourseTableConfigDao
import com.shangkeschedule.data.db.main.CourseTableDao
import com.shangkeschedule.data.model.AdapterSyncRecord
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.data.model.AutoControlMode
import com.shangkeschedule.data.model.CertCredential
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.model.GpaScale
import com.shangkeschedule.data.model.MorningAlarmMode
import com.shangkeschedule.data.model.NextCardMode
import com.shangkeschedule.data.model.RefreshRateMode
import com.shangkeschedule.data.model.StartScreen
import com.shangkeschedule.data.model.newMorningAlarmWeeklyRevision
import com.shangkeschedule.tool.appCoroutineExceptionHandler
import com.shangkeschedule.ui.schedule.ScheduleViewMode
import com.shangkeschedule.ui.theme.AnimationGroup
import com.shangkeschedule.ui.theme.AnimationStyle
import com.shangkeschedule.ui.theme.MotionSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single
import kotlin.time.Clock

/**
 * 应用配置领域仓库（薄门面）。
 *
 * 职责已拆分至同包协作者：
 * - [AppSettingsSecretsMigrator]：历史本机密钥/凭据一次性迁移
 * - [AppSettingsPreferenceWriters]：DataStore 整包与单字段原子写入
 * - [SemesterDateCalculator]：学期周次与开学日期纯日历计算
 */
@Single
class AppSettingsRepository(
    @Named("AppSettings") private val dataStore: DataStore<Preferences>,
    @Named("ApiConfig") private val secretsStore: DataStore<Preferences>,
    private val courseTableDao: CourseTableDao,
    private val courseTableConfigDao: CourseTableConfigDao
) {
    private val settingsScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + appCoroutineExceptionHandler("AppSettingsRepository")
    )
    private val secretsMigrator = AppSettingsSecretsMigrator(dataStore, secretsStore)
    private val writers = AppSettingsPreferenceWriters(dataStore)

    /** 关闭仓储生命周期前，等待共享流停止访问数据源。 */
    internal suspend fun close() {
        settingsScope.coroutineContext[Job]?.cancelAndJoin()
    }

    companion object {
        private val COURSE_CONFIG_TEMPLATE = CourseTableConfig(
            courseTableId = "",
            showWeekends = false,
            semesterStartDate = null,
            semesterTotalWeeks = 20,
            defaultClassDuration = 45,
            defaultBreakDuration = 10,
            firstDayOfWeek = DayOfWeek.MONDAY.isoDayNumber
        )
    }

    // ─── 全局设置流 (DataStore) ───

    /** 首表 ID 数据流：与 [CourseTableDao.getFirstTableOnce] 同序，表增删时自动刷新。 */
    private val firstTableIdFlow: Flow<String> =
        courseTableDao.getFirstTableFlow().map { it?.id ?: "" }

    private val sharedAppSettings: Flow<AppSettingsModel> = combine(
        dataStore.data,
        firstTableIdFlow
    ) { prefs, dbFirstTableId ->
        AppSettingsModel.fromPreferences(prefs, dbFirstTableId)
    }.shareIn(
        scope = settingsScope,
        started = SharingStarted.WhileSubscribed(5000),
        replay = 1
    )

    /** 获取应用设置共享热流。 */
    fun getAppSettings(): Flow<AppSettingsModel> = sharedAppSettings

    /** 获取一次性设置快照（冷读 DataStore 最新落盘值，保证写后立即读语义）。 */
    suspend fun getAppSettingsOnce(): AppSettingsModel {
        val prefs = dataStore.data.first()
        val dbFirstTableId = courseTableDao.getFirstTableOnce()?.id ?: ""
        return AppSettingsModel.fromPreferences(prefs, dbFirstTableId)
    }

    /** 仅读取深浅模式键，供启动期同步系统夜间模式。 */
    suspend fun currentThemeMode(): AppThemeMode =
        dataStore.data.first()[AppSettingsModel.KEY_THEME_MODE]
            ?.let { AppThemeMode.fromString(it) }
            ?: AppThemeMode.FOLLOW_SYSTEM

    // ─── 整包与子域原子写入（委派至 [AppSettingsPreferenceWriters]） ───

    suspend fun insertOrUpdateAppSettings(newSettings: AppSettingsModel) {
        writers.insertOrUpdateAppSettings(newSettings)
        cacheStoredThemeMode(newSettings.themeMode)
    }

    suspend fun updateSupplementalSettingsAtomically(settings: AppSettingsModel) =
        writers.updateSupplementalSettingsAtomically(settings)

    suspend fun updateCurrentCourseTableId(value: String) =
        writers.updateCurrentCourseTableId(value)

    suspend fun updateShowNonCurrentWeekCourses(value: Boolean) =
        writers.updateShowNonCurrentWeekCourses(value)

    suspend fun updateStartScreen(value: StartScreen) =
        writers.updateStartScreen(value)

    suspend fun updateThemeMode(value: AppThemeMode) {
        writers.updateThemeMode(value)
        cacheStoredThemeMode(value)
    }

    suspend fun updateDeveloperModeEnabled(value: Boolean) =
        writers.updateDeveloperModeEnabled(value)

    suspend fun updateCoupleScheduleEnabled(value: Boolean) =
        writers.updateCoupleScheduleEnabled(value)

    suspend fun updateCoupleShowTimeRanges(value: Boolean) =
        writers.updateCoupleShowTimeRanges(value)

    suspend fun updateSelfCourseColorIndex(value: Int) =
        writers.updateSelfCourseColorIndex(value)

    suspend fun updateCrushCourseColorIndex(value: Int) =
        writers.updateCrushCourseColorIndex(value)

    suspend fun updateThemePreset(preset: AppThemePreset) =
        writers.updateThemePreset(preset)

    suspend fun updateRefreshRateMode(mode: RefreshRateMode) =
        writers.updateRefreshRateMode(mode)

    suspend fun updateScheduleViewMode(mode: ScheduleViewMode) =
        writers.updateScheduleViewMode(mode)

    suspend fun updateReminderEnabled(enabled: Boolean) =
        writers.updateReminderEnabled(enabled)

    suspend fun updateRemindBeforeMinutes(minutes: Int) =
        writers.updateRemindBeforeMinutes(minutes)

    suspend fun updateSkippedDates(dates: Set<String>) =
        writers.updateSkippedDates(dates)

    suspend fun addSkippedDates(dates: Collection<String>) =
        writers.addSkippedDates(dates)

    suspend fun removeSkippedDate(date: String) =
        writers.removeSkippedDate(date)

    suspend fun updateAutoModeEnabled(enabled: Boolean) =
        writers.updateAutoModeEnabled(enabled)

    suspend fun updateAutoControlMode(mode: AutoControlMode) =
        writers.updateAutoControlMode(mode)

    suspend fun updateAutoMode(enabled: Boolean, mode: AutoControlMode) =
        writers.updateAutoMode(enabled, mode)

    suspend fun updateCompatWearableSync(enabled: Boolean) =
        writers.updateCompatWearableSync(enabled)

    suspend fun updateDynamicIslandEnabled(enabled: Boolean) =
        writers.updateDynamicIslandEnabled(enabled)

    suspend fun updateNextClassNotificationEnabled(enabled: Boolean) =
        writers.updateNextClassNotificationEnabled(enabled)

    suspend fun updateExamCountdownReminderEnabled(enabled: Boolean) =
        writers.updateExamCountdownReminderEnabled(enabled)

    suspend fun updateStarPromptShown(shown: Boolean) =
        writers.updateStarPromptShown(shown)

    suspend fun updateMorningAlarmEnabled(enabled: Boolean) =
        writers.updateMorningAlarmEnabled(enabled)

    suspend fun updateMorningAlarmLeadMinutes(minutes: Int) =
        writers.updateMorningAlarmLeadMinutes(minutes)

    suspend fun updateMorningAlarmSchedule(
        mode: MorningAlarmMode,
        weeklyTimes: Map<Int, String>,
        revision: String = newMorningAlarmWeeklyRevision()
    ) = writers.updateMorningAlarmSchedule(mode, weeklyTimes, revision)

    suspend fun updateGlassBlurRadius(radiusDp: Float) =
        writers.updateGlassBlurRadius(radiusDp)

    suspend fun updateGlassRefractionAll(
        enabled: Boolean,
        heightDp: Float,
        amountDp: Float,
        dispersion: Boolean,
        depthEffect: Boolean
    ) = writers.updateGlassRefractionAll(enabled, heightDp, amountDp, dispersion, depthEffect)

    suspend fun updateAnimationStyle(style: AnimationStyle) =
        writers.updateAnimationStyle(style)

    suspend fun setAnimationGroupEnabled(group: AnimationGroup, enabled: Boolean) =
        writers.setAnimationGroupEnabled(group, enabled)

    suspend fun updateReduceMotionEnabled(enabled: Boolean) =
        writers.updateReduceMotionEnabled(enabled)

    suspend fun updateMotionSpeed(speed: MotionSpeed) =
        writers.updateMotionSpeed(speed)

    suspend fun updateNextCardMode(mode: NextCardMode) =
        writers.updateNextCardMode(mode)

    suspend fun updateProfileInfo(
        nickname: String,
        school: String,
        college: String,
        major: String,
        grade: String,
        signature: String
    ) = writers.updateProfileInfo(nickname, school, college, major, grade, signature)

    suspend fun updateProfileAvatarPath(path: String) =
        writers.updateProfileAvatarPath(path)

    suspend fun updateGpaScale(scale: GpaScale) =
        writers.updateGpaScale(scale)

    suspend fun updateCreditRequirements(requirements: List<CreditRequirement>) =
        writers.updateCreditRequirements(requirements)

    suspend fun mutateCreditRequirements(
        transform: (List<CreditRequirement>) -> List<CreditRequirement>
    ) = writers.mutateCreditRequirements(transform)

    fun getAdapterSyncRecord(): Flow<AdapterSyncRecord?> = dataStore.data.map { prefs ->
        val atMillis = prefs[AppSettingsModel.KEY_ADAPTER_SYNC_AT]?.toLongOrNull()
        if (atMillis == null || atMillis <= 0L) {
            null
        } else {
            AdapterSyncRecord(
                atMillis = atMillis,
                kind = prefs[AppSettingsModel.KEY_ADAPTER_SYNC_KIND].orEmpty(),
                updatedCount = prefs[AppSettingsModel.KEY_ADAPTER_SYNC_COUNT]?.toIntOrNull() ?: 0
            )
        }
    }

    suspend fun updateAdapterSyncRecord(kind: String, updatedCount: Int, atMillis: Long) =
        writers.updateAdapterSyncRecord(kind, updatedCount, atMillis)

    suspend fun updateAiImportEnabled(enabled: Boolean) =
        writers.updateAiImportEnabled(enabled)

    suspend fun updateAiImportNoticeAccepted(accepted: Boolean) =
        writers.updateAiImportNoticeAccepted(accepted)

    // ─── 本机凭据与密钥 (secretsStore，不参与云备份) ───

    fun getCertCredentials(moduleIds: List<String>): Flow<Map<String, CertCredential>> =
        secretsStore.data
            .onStart { secretsMigrator.ensureMigrated() }
            .map { prefs ->
                moduleIds.associateWith { moduleId ->
                    CertCredential(
                        name = prefs[ApiConfigRepository.ApiKeys.Secrets.certName(moduleId)].orEmpty(),
                        ticket = prefs[ApiConfigRepository.ApiKeys.Secrets.certTicket(moduleId)].orEmpty()
                    )
                }
            }

    suspend fun updateCertCredential(moduleId: String, name: String, ticket: String) {
        secretsMigrator.ensureMigrated()
        secretsStore.edit { prefs ->
            prefs[ApiConfigRepository.ApiKeys.Secrets.certName(moduleId)] = name.trim()
            prefs[ApiConfigRepository.ApiKeys.Secrets.certTicket(moduleId)] = ticket.trim()
        }
    }

    suspend fun updateAiApiConfig(baseUrl: String, model: String, apiKey: String) {
        dataStore.edit { prefs ->
            prefs[AppSettingsModel.KEY_AI_API_BASE_URL] = baseUrl.trim()
            prefs[AppSettingsModel.KEY_AI_API_MODEL] = model.trim()
        }
        secretsMigrator.ensureMigrated()
        secretsStore.edit { secrets ->
            secrets[ApiConfigRepository.ApiKeys.Secrets.AI_API_KEY] = apiKey.trim()
        }
    }

    suspend fun getAiApiKey(): String {
        secretsMigrator.ensureMigrated()
        return secretsStore.data.first()[ApiConfigRepository.ApiKeys.Secrets.AI_API_KEY].orEmpty()
    }

    // ─── 课表物理配置 (Room) ───

    suspend fun getCourseConfigOnce(tableId: String): CourseTableConfig? =
        courseTableConfigDao.getConfigOnce(tableId)

    fun getCourseTableConfigFlow(courseTableId: String): Flow<CourseTableConfig?> =
        courseTableConfigDao.getConfigById(courseTableId)

    suspend fun insertOrUpdateCourseConfig(newConfig: CourseTableConfig) {
        val constrainedConfig = when {
            newConfig.firstDayOfWeek == DayOfWeek.SUNDAY.isoDayNumber -> {
                newConfig.copy(showWeekends = true)
            }
            !newConfig.showWeekends -> {
                newConfig.copy(firstDayOfWeek = DayOfWeek.MONDAY.isoDayNumber)
            }
            else -> newConfig
        }
        courseTableConfigDao.insertOrUpdate(constrainedConfig)
    }

    // ─── 学期周次与开学日期计算（委派至 [SemesterDateCalculator]） ───

    fun getWeekIndexAtDate(
        targetDate: LocalDate,
        startDateStr: String?,
        firstDayOfWeekInt: Int
    ): Int? = SemesterDateCalculator.getWeekIndexAtDate(targetDate, startDateStr, firstDayOfWeekInt)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun calculateCurrentWeekFromDb(): Flow<Int?> = getAppSettings()
        .map { it.currentCourseTableId }
        .distinctUntilChanged()
        .flatMapLatest { currentCourseId ->
            if (currentCourseId.isEmpty()) {
                return@flatMapLatest flowOf(null)
            }
            courseTableConfigDao.getConfigById(currentCourseId).map { config ->
                if (config == null) return@map null
                val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val rawWeek = SemesterDateCalculator.getWeekIndexAtDate(
                    targetDate = today,
                    startDateStr = config.semesterStartDate,
                    firstDayOfWeekInt = config.firstDayOfWeek
                ) ?: return@map null
                if (rawWeek in 1..config.semesterTotalWeeks) rawWeek else null
            }
        }

    suspend fun setSemesterStartDateFromWeek(week: Int?) {
        val appSettings = getAppSettingsOnce()
        val currentCourseId = appSettings.currentCourseTableId.ifEmpty { return }
        val currentConfig = courseTableConfigDao.getConfigOnce(currentCourseId)
            ?: COURSE_CONFIG_TEMPLATE.copy(courseTableId = currentCourseId)
        val newStartDate = week?.let {
            SemesterDateCalculator.calculateSemesterStartDate(it, currentConfig.firstDayOfWeek)
        }
        courseTableConfigDao.insertOrUpdate(currentConfig.copy(semesterStartDate = newStartDate))
    }
}
