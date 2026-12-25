package com.shangkeschedule.data.repository

import androidx.room3.withWriteTransaction
import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseDao
import com.shangkeschedule.data.db.main.CourseTableConfig
import com.shangkeschedule.data.db.main.CourseWeek
import com.shangkeschedule.data.db.main.CourseWeekDao
import com.shangkeschedule.data.db.main.MainAppDatabase
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.db.main.TimeSlotDao
import com.shangkeschedule.data.db.main.TimeSlotScheme
import com.shangkeschedule.data.model.CourseImportExport.CourseConfigJsonModel
import com.shangkeschedule.data.model.CourseImportExport.CourseTableExportModel
import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ExportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.SchemeMetaJsonModel
import com.shangkeschedule.data.model.CourseImportExport.TimeSlotJsonModel
import com.shangkeschedule.tool.CalendarAccountManager
import com.shangkeschedule.tool.IcsExportTool
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import org.koin.core.annotation.Single

private const val MAX_ALIAS_EXPORT_LENGTH = 5

/**
 * 解析导入后应沿用的作息方案ID。
 *
 * [CourseConfigJsonModel] 是 v2 备份模型，携带 `currentSchemeId`；但教务端下发的课表配置
 * 不含该字段，会落到默认值 `"default"`。因此把「等于默认值」视为**未指定**，
 * 保留用户既有设置；只有显式带了一个非默认方案名的备份，才采纳它。
 *
 * 独立成顶层函数，便于在不启动数据库的前提下做回归测试。
 */
internal fun resolveImportedSchemeId(
    incoming: String,
    current: CourseTableConfig?
): String {
    val isUnspecified = incoming.isBlank() || incoming == TimeSlot.DEFAULT_SCHEME_ID
    return if (isUnspecified) {
        current?.currentSchemeId ?: TimeSlot.DEFAULT_SCHEME_ID
    } else {
        incoming
    }
}

/**
 * 解析导入后应沿用的「冬夏作息自动切换」开关。
 *
 * 教务端下发的配置同样不含该字段，恒为 `false`。关掉自动切换是**用户可感知的设置**，
 * 不能被一次无关的导入悄悄改掉；v2 备份里 `true` 才代表用户显式开启过，
 * 故取「两者之一为 true 即为 true」。
 */
internal fun resolveImportedAutoSwitch(
    incoming: Boolean,
    current: CourseTableConfig?
): Boolean = incoming || (current?.autoSwitchScheme ?: false)

/**
 * 课表转换仓库，负责处理课程数据的导入、导出以及 ICS 生成等逻辑。
 */
@Single
class CourseConversionRepository(
    private val database: MainAppDatabase,
    private val courseDao: CourseDao,
    private val courseWeekDao: CourseWeekDao,
    private val timeSlotDao: TimeSlotDao,
    private val appSettingsRepository: AppSettingsRepository,
    private val styleSettingsRepository: StyleSettingsRepository,
    private val timeSlotRepository: TimeSlotRepository
) {
    suspend fun importCoursesFromList(
        tableId: String,
        coursesJsonModel: List<ImportCourseJsonModel>
    ): Int {
        // 空结果保护：若解析结果为 0 门课，直接拒绝，避免静默清空原课表。
        require(coursesJsonModel.isNotEmpty()) { "解析结果为空，已保留原有课表" }
        coursesJsonModel.forEach { CourseConversionValidator.validateCustomCourseTimeOrThrow(it) }

        // v4.75.14：**丢弃周次为空的课程**（落库侧兜底，不依赖各适配脚本自觉）。
        val importableCourses = coursesJsonModel.filter { it.weeks.isNotEmpty() && it.weeks.any { w -> w > 0 } }
        require(importableCourses.isNotEmpty()) {
            "解析出的课程均缺少周次信息，已保留原有课表"
        }

        val currentStyle = styleSettingsRepository.styleFlow.first()
        val (courseEntities, courseWeekEntities) = CourseConversionValidator.buildCourseEntities(
            coursesJsonModel = importableCourses,
            tableId = tableId,
            colorSize = currentStyle.courseColorMaps.size,
            isCrush = false,
            preserveId = false
        )

        database.withWriteTransaction {
            replaceCoursesPreservingNotes(
                courseDao, courseWeekDao, tableId, courseEntities, courseWeekEntities
            )
        }
        return importableCourses.size
    }

    /**
     * 从一个完整的 JSON 模型导入课表数据。
     * 逻辑说明：
     * 1. 课程数据（courses）：更新稳定身份，只删除本次已移除的课程。
     * 2. 时间段数据（timeSlots）：仅在 JSON 包含有效数据时覆盖，否则保留本地现状。
     * 3. 配置信息（config）：仅在 JSON 包含有效数据时覆盖，且会保留本地的 showWeekends 设置。
     */
    suspend fun importCourseTableFromJson(
        tableId: String,
        courseTableJsonModel: CourseTableImportModel,
        restoreMode: Boolean = false
    ) {
        courseTableJsonModel.courses.forEach { CourseConversionValidator.validateCustomCourseTimeOrThrow(it) }
        courseTableJsonModel.timeSlots?.let { CourseConversionValidator.validateTimeSlotsOrThrow(it) }
        courseTableJsonModel.config?.let { CourseConversionValidator.validateCourseConfigOrThrow(it) }

        val targetConfig = courseTableJsonModel.config?.let {
            CourseTableConfig(
                courseTableId = tableId,
                semesterStartDate = it.semesterStartDate,
                semesterTotalWeeks = it.semesterTotalWeeks,
                firstDayOfWeek = it.firstDayOfWeek
            )
        } ?: appSettingsRepository.getCourseConfigOnce(tableId)

        val normalizedCourses = normalizeImportedCourses(
            courses = courseTableJsonModel.courses,
            targetConfig = targetConfig,
            restoreMode = restoreMode,
            appSettingsRepository = appSettingsRepository
        )
        if (!restoreMode) {
            CourseConversionValidator.validateNonRestoreWeeksOrThrow(normalizedCourses)
        }

        val currentStyle = styleSettingsRepository.styleFlow.first()
        // Course.id 是全局主键：跨课表冲突的 id 一律重生 UUID，同表重复导入保留原 id 与笔记。
        val conflictingIds: Set<String> = courseDao.getAllCourseIdsOnce()
            .toSet() - courseDao.getCourseIdsByTableId(tableId).toSet()
        val (courseEntities, courseWeekEntities) = CourseConversionValidator.buildCourseEntities(
            coursesJsonModel = normalizedCourses,
            tableId = tableId,
            colorSize = currentStyle.courseColorMaps.size,
            isCrush = false,
            preserveId = true,
            conflictingIds = conflictingIds
        )
        val timeSlotEntities = courseTableJsonModel.timeSlots?.let {
            CourseConversionValidator.buildTimeSlotEntities(tableId, it, includeAlias = true)
        }
        val updatedConfig = buildUpdatedCourseConfig(
            tableId = tableId,
            configJson = courseTableJsonModel.config,
            restoreMode = restoreMode,
            appSettingsRepository = appSettingsRepository
        )

        persistImportedTable(
            database = database,
            courseDao = courseDao,
            courseWeekDao = courseWeekDao,
            timeSlotDao = timeSlotDao,
            appSettingsRepository = appSettingsRepository,
            timeSlotRepository = timeSlotRepository,
            tableId = tableId,
            courseEntities = courseEntities,
            courseWeekEntities = courseWeekEntities,
            timeSlotEntities = timeSlotEntities,
            schemeMetas = courseTableJsonModel.timeSlotSchemes,
            updatedConfig = updatedConfig,
            restoreMode = restoreMode
        )
    }

    /**
     * 导入预设时间段
     */
    suspend fun importTimeSlots(
        tableId: String,
        timeSlots: List<TimeSlotJsonModel>
    ) {
        // 空列表显式拒绝，避免清空该课表的全部作息。
        require(timeSlots.isNotEmpty()) { "时间段列表为空，已拒绝导入（否则会清空该课表的全部作息）" }
        CourseConversionValidator.validateTimeSlotsOrThrow(timeSlots)
        val timeSlotEntities = CourseConversionValidator.buildTimeSlotEntities(
            tableId = tableId,
            timeSlots = timeSlots,
            includeAlias = false
        )
        database.withWriteTransaction {
            replaceTimeSlotsByScheme(timeSlotDao, tableId, timeSlotEntities)
        }
    }

    /**
     * 从 JSON 模型更新指定课表的配置。
     */
    suspend fun importCourseConfig(
        tableId: String,
        configJsonModel: CourseConfigJsonModel
    ) {
        CourseConversionValidator.validateCourseConfigOrThrow(configJsonModel)
        val currentConfig = appSettingsRepository.getCourseConfigOnce(tableId)
        val updatedConfig = CourseTableConfig(
            courseTableId = tableId,
            showWeekends = currentConfig?.showWeekends ?: false,
            semesterStartDate = configJsonModel.semesterStartDate,
            semesterTotalWeeks = configJsonModel.semesterTotalWeeks,
            defaultClassDuration = configJsonModel.defaultClassDuration,
            defaultBreakDuration = configJsonModel.defaultBreakDuration,
            firstDayOfWeek = configJsonModel.firstDayOfWeek,
            currentSchemeId = resolveImportedSchemeId(configJsonModel.currentSchemeId, currentConfig),
            autoSwitchScheme = resolveImportedAutoSwitch(configJsonModel.autoSwitchScheme, currentConfig)
        )
        appSettingsRepository.insertOrUpdateCourseConfig(updatedConfig)
    }

    /**
     * 将指定课表下的所有数据导出为一个完整的 JSON 模型。
     */
    suspend fun exportCourseTableToJson(tableId: String): CourseTableExportModel? {
        val coursesWithWeeks = courseDao.getCoursesWithWeeksByTableId(tableId).first()
        val courseConfig = appSettingsRepository.getCourseConfigOnce(tableId)
        if (coursesWithWeeks.isEmpty() && courseConfig == null) return null

        val exportCourses = coursesWithWeeks.map { courseWithWeeks ->
            val course = courseWithWeeks.course
            ExportCourseJsonModel(
                id = course.id,
                name = course.name,
                teacher = course.teacher,
                position = course.position,
                day = course.day,
                startSection = course.startSection,
                endSection = course.endSection,
                color = course.colorInt,
                weeks = courseWithWeeks.weeks.map { it.weekNumber },
                isCustomTime = course.isCustomTime,
                customStartTime = course.customStartTime,
                customEndTime = course.customEndTime,
                remark = course.remark,
                credit = course.credit,
                assessmentMethod = course.assessmentMethod,
                isLab = course.isLab
            )
        }
        val configToExport = courseConfig ?: CourseTableConfig(courseTableId = tableId)
        val schemeIds = timeSlotRepository.getSchemeIdsByCourseTableId(tableId).first()
        val exportTimeSlots = schemeIds.flatMap { schemeId ->
            timeSlotRepository.getTimeSlotsByCourseTableId(tableId, schemeId).first().map { timeSlot ->
                TimeSlotJsonModel(
                    number = timeSlot.number,
                    startTime = timeSlot.startTime,
                    endTime = timeSlot.endTime,
                    alias = timeSlot.alias?.take(MAX_ALIAS_EXPORT_LENGTH),
                    schemeId = timeSlot.schemeId
                )
            }
        }
        val exportSchemeMetas = timeSlotRepository.getSchemeMetasOnce(tableId).map { meta ->
            SchemeMetaJsonModel(
                schemeId = meta.schemeId,
                startMonthDay = meta.startMonthDay,
                endMonthDay = meta.endMonthDay
            )
        }
        val exportConfig = CourseConfigJsonModel(
            semesterStartDate = configToExport.semesterStartDate,
            semesterTotalWeeks = configToExport.semesterTotalWeeks,
            defaultClassDuration = configToExport.defaultClassDuration,
            defaultBreakDuration = configToExport.defaultBreakDuration,
            firstDayOfWeek = configToExport.firstDayOfWeek,
            currentSchemeId = configToExport.currentSchemeId,
            autoSwitchScheme = configToExport.autoSwitchScheme,
            showWeekends = configToExport.showWeekends
        )
        return CourseTableExportModel(
            courses = exportCourses,
            timeSlots = exportTimeSlots,
            config = exportConfig,
            timeSlotSchemes = exportSchemeMetas
        )
    }

    /** 获取当前选中的课表 ID。 */
    suspend fun getCurrentTableId(): String =
        appSettingsRepository.getAppSettingsOnce().currentCourseTableId

    /** 当前课表是否已设置开学日期。 */
    suspend fun isSemesterStartDateSet(): Boolean {
        val tableId = getCurrentTableId()
        return !appSettingsRepository.getCourseConfigOnce(tableId)?.semesterStartDate.isNullOrBlank()
    }

    /** 将指定课表下的所有课程数据导出为 ICS 日历文件的内容字符串。 */
    suspend fun exportToIcsString(tableId: String, alarmMinutes: Int?): String? {
        val courses = courseDao.getCoursesWithWeeksByTableId(tableId).first()
        val appSettings = appSettingsRepository.getAppSettingsOnce()
        val courseConfig = appSettingsRepository.getCourseConfigOnce(tableId)
        val schedule = timeSlotRepository.getScheduleOnce(tableId, courseConfig)
        val semesterStartDate = CourseConversionValidator.parseSemesterStartDateOrNull(
            courseConfig?.semesterStartDate
        )
        return if (semesterStartDate == null || courseConfig == null || courseConfig.semesterTotalWeeks <= 0) {
            null
        } else {
            IcsExportTool.generateIcsFileContent(
                courses = courses,
                timeSlots = schedule.slots,
                semesterStartDate = semesterStartDate,
                semesterTotalWeeks = courseConfig.semesterTotalWeeks,
                firstDayOfWeekInt = courseConfig.firstDayOfWeek,
                alarmMinutes = alarmMinutes,
                skippedDates = appSettings.skippedDates,
                timeSlotsForDate = schedule::forDate
            )
        }
    }

    /** 一键同步当前课表到系统日历。 */
    suspend fun syncCurrentTableToSystemCalendar(): Boolean {
        val appSettings = appSettingsRepository.getAppSettingsOnce()
        val currentTableId = appSettings.currentCourseTableId
        val courses = if (currentTableId.isNotEmpty()) {
            courseDao.getCoursesWithWeeksByTableId(currentTableId).first()
        } else {
            emptyList()
        }
        val courseConfig = if (currentTableId.isNotEmpty()) {
            appSettingsRepository.getCourseConfigOnce(currentTableId)
        } else {
            null
        }
        val semesterStartDate = CourseConversionValidator.parseSemesterStartDateOrNull(
            courseConfig?.semesterStartDate
        )
        val hasValidTarget = currentTableId.isNotEmpty() && courses.isNotEmpty()
        val hasValidSemester = semesterStartDate != null &&
            courseConfig != null &&
            courseConfig.semesterTotalWeeks > 0
        return if (!hasValidTarget || !hasValidSemester) {
            false
        } else {
            val schedule = timeSlotRepository.getScheduleOnce(currentTableId, courseConfig)
            CalendarAccountManager.syncCurrentTableToSystemCalendar(
                courses = courses,
                timeSlots = schedule.slots,
                semesterStartDate = semesterStartDate,
                semesterTotalWeeks = courseConfig.semesterTotalWeeks,
                firstDayOfWeekInt = courseConfig.firstDayOfWeek,
                alarmMinutes = appSettings.remindBeforeMinutes,
                skippedDates = appSettings.skippedDates,
                timeSlotSchedule = schedule
            )
        }
    }
}

private fun normalizeImportedCourses(
    courses: List<ImportCourseJsonModel>,
    targetConfig: CourseTableConfig?,
    restoreMode: Boolean,
    appSettingsRepository: AppSettingsRepository
): List<ImportCourseJsonModel> {
    val startStr = targetConfig?.semesterStartDate
    return if (!restoreMode && !startStr.isNullOrBlank()) {
        val firstDay = targetConfig.firstDayOfWeek
        courses.map { course ->
            val dates = course.eventDates
            if (dates.isNullOrEmpty()) {
                course
            } else {
                val mappedWeeks = dates.mapNotNull { dateStr ->
                    runCatching { LocalDate.parse(dateStr) }.getOrNull()?.let { date ->
                        appSettingsRepository.getWeekIndexAtDate(date, startStr, firstDay)
                    }
                }.filter { it > 0 }.distinct().sorted()
                course.copy(weeks = mappedWeeks)
            }
        }
    } else {
        courses
    }
}

private suspend fun buildUpdatedCourseConfig(
    tableId: String,
    configJson: CourseConfigJsonModel?,
    restoreMode: Boolean,
    appSettingsRepository: AppSettingsRepository
): CourseTableConfig? = configJson?.let {
    val currentConfig = appSettingsRepository.getCourseConfigOnce(tableId)
    val defaultScheme = currentConfig?.currentSchemeId ?: TimeSlot.DEFAULT_SCHEME_ID
    CourseTableConfig(
        courseTableId = tableId,
        showWeekends = if (restoreMode) it.showWeekends else (currentConfig?.showWeekends ?: false),
        semesterStartDate = it.semesterStartDate,
        semesterTotalWeeks = it.semesterTotalWeeks,
        defaultClassDuration = it.defaultClassDuration,
        defaultBreakDuration = it.defaultBreakDuration,
        firstDayOfWeek = it.firstDayOfWeek,
        currentSchemeId = if (restoreMode) it.currentSchemeId else defaultScheme,
        autoSwitchScheme = if (restoreMode) it.autoSwitchScheme else (currentConfig?.autoSwitchScheme ?: false)
    )
}

private suspend fun persistImportedTable(
    database: MainAppDatabase,
    courseDao: CourseDao,
    courseWeekDao: CourseWeekDao,
    timeSlotDao: TimeSlotDao,
    appSettingsRepository: AppSettingsRepository,
    timeSlotRepository: TimeSlotRepository,
    tableId: String,
    courseEntities: List<Course>,
    courseWeekEntities: List<CourseWeek>,
    timeSlotEntities: List<TimeSlot>?,
    schemeMetas: List<SchemeMetaJsonModel>,
    updatedConfig: CourseTableConfig?,
    restoreMode: Boolean
) {
    database.withWriteTransaction {
        replaceCoursesPreservingNotes(
            courseDao, courseWeekDao, tableId, courseEntities, courseWeekEntities, matchByContent = !restoreMode
        )
        if (!timeSlotEntities.isNullOrEmpty()) {
            replaceTimeSlotsByScheme(timeSlotDao, tableId, timeSlotEntities)
        }
        if (schemeMetas.isNotEmpty()) {
            timeSlotRepository.deleteSchemeMetasByCourseTableId(tableId)
            schemeMetas.forEach { meta ->
                timeSlotRepository.upsertSchemeMeta(
                    TimeSlotScheme(
                        courseTableId = tableId,
                        schemeId = meta.schemeId,
                        startMonthDay = meta.startMonthDay,
                        endMonthDay = meta.endMonthDay
                    )
                )
            }
        }
        if (updatedConfig != null) {
            appSettingsRepository.insertOrUpdateCourseConfig(updatedConfig)
        }
    }
}

private suspend fun replaceTimeSlotsByScheme(
    timeSlotDao: TimeSlotDao,
    tableId: String,
    timeSlotEntities: List<TimeSlot>
) {
    val affectedSchemeIds = timeSlotEntities.map { it.schemeId }.toSet()
    if (affectedSchemeIds.isEmpty()) {
        timeSlotDao.deleteAllTimeSlotsByCourseTableId(tableId)
    } else {
        affectedSchemeIds.forEach { schemeId ->
            timeSlotDao.deleteTimeSlotsByScheme(tableId, schemeId)
        }
    }
    timeSlotDao.insertAll(timeSlotEntities)
}

/** 在调用方事务内替换课表；无稳定来源 ID 时仅复用可唯一确认的课程身份。 */
private suspend fun replaceCoursesPreservingNotes(
    courseDao: CourseDao,
    courseWeekDao: CourseWeekDao,
    tableId: String,
    courses: List<Course>,
    weeks: List<CourseWeek>,
    matchByContent: Boolean = true
) {
    require(courses.map { it.id }.distinct().size == courses.size) { "课程 ID 重复" }
    val existing = courseDao.getCoursesOnce(tableId)
    val existingById = existing.associateBy { it.id }
    val usedIds = mutableSetOf<String>()
    val remappedIds = mutableMapOf<String, String>()
    val existingByIdentity = existing.groupBy { it.identityKey() }
    val existingWeeks = existing.associate { it.id to courseWeekDao.getWeekNumbersByCourseId(it.id).toSet() }
    val incomingWeeks = weeks
        .groupBy { it.courseId }
        .mapValues { (_, values) -> values.map { it.weekNumber }.toSet() }
    // 有来源 ID 的条目先占位，避免内容匹配抢走它的身份。
    val reservedIds = courses.map { it.id }.filter { it in existingById }.toSet()
    for (incoming in courses) {
        val matched = CourseConversionValidator.matchPreservedCourseId(
            incoming = incoming,
            existingById = existingById,
            existingByIdentity = existingByIdentity,
            existingWeeks = existingWeeks,
            incomingWeeks = incomingWeeks,
            usedIds = usedIds,
            reservedIds = reservedIds,
            matchByContent = matchByContent
        )
        val id = matched?.id ?: incoming.id
        usedIds += id
        remappedIds[incoming.id] = id
        if (matched == null) courseDao.insertAll(listOf(incoming))
        else courseDao.update(incoming.copy(id = id))
        courseWeekDao.deleteByCourseId(id)
    }
    val removed = existing.map { it.id }.filter { it !in usedIds }
    if (removed.isNotEmpty()) courseDao.deleteCoursesByIds(removed)
    if (weeks.isNotEmpty()) {
        courseWeekDao.insertAll(weeks.map { it.copy(courseId = remappedIds.getValue(it.courseId)) })
    }
}
