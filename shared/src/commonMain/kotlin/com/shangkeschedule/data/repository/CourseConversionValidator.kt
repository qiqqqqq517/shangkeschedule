package com.shangkeschedule.data.repository

import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseWeek
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.CourseImportExport.CourseConfigJsonModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.TimeSlotJsonModel
import kotlin.random.Random
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private const val MAX_REMARK_LENGTH = 300
private const val MINUTES_PER_HOUR = 60
private const val DAYS_PER_WEEK = 7
private const val MAX_SECTIONS = 24
private const val MAX_SEMESTER_WEEKS = 100
private const val MAX_CLASS_DURATION = 240
private const val MAX_BREAK_DURATION = 180
private const val MAX_ALIAS_LENGTH = 5
private const val MAX_MISSING_WEEKS_PREVIEW = 5

private val TIME_REGEX = Regex("^(0[0-9]|1[0-9]|2[0-3]):[0-5][0-9]$")

private val CREDIT_KEY_PATTERN = listOf(
    "学分", "Credit", "credits?", "Score", "points?", "XF", "xf", "kcxf"
).joinToString("|")

private val ASSESSMENT_KEY_PATTERN = listOf(
    "考核(?:方式)?", "Assessment", "ExamType", "ExamMethod", "ksfs", "KSFS"
).joinToString("|")

// 用于从备注文本中识别课程属性（学分 / 考核方式 / 实验课）
private val CREDIT_REGEX = Regex(
    """(?<![A-Za-z])(?:$CREDIT_KEY_PATTERN)(?![A-Za-z])\s*[:：=]?\s*([0-9]+(?:\.[0-9]+)?)""",
    RegexOption.IGNORE_CASE
)
private val CREDIT_SUFFIX_REGEX = Regex(
    """([0-9]+(?:\.[0-9]+)?)\s*(?:学分|credit)""",
    RegexOption.IGNORE_CASE
)
private val ASSESSMENT_REGEX = Regex(
    """(?<![A-Za-z])(?:$ASSESSMENT_KEY_PATTERN)(?![A-Za-z])\s*[:：=]?\s*([^\s,，;；、\n\r]+)""",
    RegexOption.IGNORE_CASE
)

internal data class ExtractedCourseAttributes(
    val credit: String? = null,
    val assessmentMethod: String? = null,
    val isLab: Boolean = false
)

/**
 * 课表导入校验、属性提取、实体构建与稳定身份匹配辅助对象（自 `CourseConversionRepository` 拆分）。
 */
@OptIn(ExperimentalUuidApi::class)
internal object CourseConversionValidator {

    /**
     * 从备注文本中提取学分、考核方式、实验课等结构化信息。
     * 支持类似 "学分：4"、"4学分"、"考核方式：考试"、"实验课" 等常见格式。
     */
    fun extractCourseAttributes(remark: String?): ExtractedCourseAttributes {
        if (remark.isNullOrBlank()) return ExtractedCourseAttributes()

        val credit = CREDIT_REGEX.find(remark)?.groupValues?.get(1)
            ?: CREDIT_SUFFIX_REGEX.find(remark)?.groupValues?.get(1)
        val assessmentMethod = ASSESSMENT_REGEX.find(remark)?.groupValues?.get(1)
        val isLab = remark.contains("实验课") ||
            remark.contains("实验") ||
            remark.contains("Lab", ignoreCase = true) ||
            remark.contains("Experiment", ignoreCase = true)

        return ExtractedCourseAttributes(credit, assessmentMethod, isLab)
    }

    fun validateTimeSlotsOrThrow(timeSlots: List<TimeSlotJsonModel>) {
        if (timeSlots.isEmpty()) return

        // v2 起备份把全部作息方案拍平在同一列表（每套方案编号各自从 1 起），
        // 编号连续性与时间重叠都必须**按 schemeId 分组内**校验——全局校验会让多方案备份恢复必然失败
        timeSlots.groupBy { it.schemeId }.forEach { (_, schemeSlots) ->
            val sortedSlots = schemeSlots.sortedBy { it.number }
            var lastEndTimeInMinutes = -1

            sortedSlots.forEachIndexed { index, slot ->
                require(slot.number in 1..MAX_SECTIONS && (index == 0 || slot.number > sortedSlots[index - 1].number)) {
                    "时间段编号非法或重复"
                }
                require(TIME_REGEX.matches(slot.startTime) && TIME_REGEX.matches(slot.endTime)) {
                    "时间格式错误"
                }

                val startMinutes = parseToMinutes(slot.startTime)
                val endMinutes = parseToMinutes(slot.endTime)
                require(startMinutes < endMinutes) { "开始时间必须早于结束时间" }
                require(lastEndTimeInMinutes == -1 || startMinutes >= lastEndTimeInMinutes) {
                    "时间段配置存在重叠"
                }

                lastEndTimeInMinutes = endMinutes
            }
        }
    }

    fun validateCustomCourseTimeOrThrow(course: ImportCourseJsonModel) {
        if (!course.isCustomTime) return

        val startTime = course.customStartTime
        val endTime = course.customEndTime

        require(!startTime.isNullOrBlank() && !endTime.isNullOrBlank()) { "自定义时间不能为空" }
        require(TIME_REGEX.matches(startTime) && TIME_REGEX.matches(endTime)) { "自定义时间格式错误" }

        val startMinutes = parseToMinutes(startTime)
        val endMinutes = parseToMinutes(endTime)
        require(startMinutes < endMinutes) { "自定义开始时间必须早于结束时间" }
    }

    fun validateCourseConfigOrThrow(config: CourseConfigJsonModel) {
        config.semesterStartDate?.let { startDate ->
            try {
                LocalDate.parse(startDate)
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException("学期开始日期格式错误，应为 yyyy-MM-dd")
            }
        }
        require(config.semesterTotalWeeks in 1..MAX_SEMESTER_WEEKS) { "学期总周数必须在 1 到 100 之间" }
        require(config.defaultClassDuration in 1..MAX_CLASS_DURATION) { "默认上课时长必须在 1 到 240 分钟之间" }
        require(config.defaultBreakDuration in 0..MAX_BREAK_DURATION) { "默认休息时长必须在 0 到 180 分钟之间" }
        require(config.firstDayOfWeek in 1..DAYS_PER_WEEK) { "每周起始日必须在 1 到 7 之间" }
    }

    fun validateNonRestoreWeeksOrThrow(courses: List<ImportCourseJsonModel>) {
        require(courses.isNotEmpty()) { "解析结果为空，已保留原有课表" }
        val missingWeeks = courses.filter { course -> course.weeks.none { it > 0 } }
        require(missingWeeks.isEmpty()) {
            val names = missingWeeks
                .map { it.name.ifBlank { "未命名课程" } }
                .distinct()
                .take(MAX_MISSING_WEEKS_PREVIEW)
                .joinToString("、")
            if (missingWeeks.size == courses.size) {
                "导入的课程均缺少有效周次信息，已保留原有课表"
            } else {
                "以下课程缺少有效周次，请修正后再导入：$names"
            }
        }
    }

    fun buildCourseEntities(
        coursesJsonModel: List<ImportCourseJsonModel>,
        tableId: String,
        colorSize: Int,
        isCrush: Boolean,
        preserveId: Boolean,
        conflictingIds: Set<String> = emptySet()
    ): Pair<List<Course>, List<CourseWeek>> {
        val courseEntities = ArrayList<Course>(coursesJsonModel.size)
        val courseWeekEntities = mutableListOf<CourseWeek>()

        val nameToColorMap = mutableMapOf<String, Int>()
        var colorOffset = if (colorSize > 0) Random.nextInt(colorSize) else 0

        coursesJsonModel.forEach { jsonCourse ->
            val courseId = if (preserveId && jsonCourse.id != null && jsonCourse.id !in conflictingIds) {
                jsonCourse.id
            } else {
                Uuid.random().toString()
            }
            val courseIndex = getOrAssignColorByName(
                jsonCourse = jsonCourse,
                colorSize = colorSize,
                nameToColorMap = nameToColorMap,
                getNextAutoColor = {
                    val next = if (colorSize > 0) colorOffset % colorSize else 0
                    colorOffset++
                    next
                }
            )
            courseEntities.add(buildSingleCourse(jsonCourse, courseId, tableId, courseIndex, isCrush))
            jsonCourse.weeks.forEach { week ->
                courseWeekEntities.add(CourseWeek(courseId = courseId, weekNumber = week.coerceAtLeast(1)))
            }
        }
        return Pair(courseEntities, courseWeekEntities)
    }

    fun buildTimeSlotEntities(
        tableId: String,
        timeSlots: List<TimeSlotJsonModel>,
        includeAlias: Boolean
    ): List<TimeSlot> = timeSlots.map { jsonModel ->
        TimeSlot(
            number = jsonModel.number,
            startTime = jsonModel.startTime,
            endTime = jsonModel.endTime,
            courseTableId = tableId,
            alias = if (includeAlias) jsonModel.alias?.take(MAX_ALIAS_LENGTH) else null,
            schemeId = jsonModel.schemeId
        )
    }

    fun matchPreservedCourseId(
        incoming: Course,
        existingById: Map<String, Course>,
        existingByIdentity: Map<List<Any?>, List<Course>>,
        existingWeeks: Map<String, Set<Int>>,
        incomingWeeks: Map<String, Set<Int>>,
        usedIds: Set<String>,
        reservedIds: Set<String>,
        matchByContent: Boolean
    ): Course? {
        val sameId = existingById[incoming.id]?.takeUnless { it.id in usedIds }
        val candidates = if (matchByContent && sameId == null) {
            existingByIdentity[incoming.identityKey()].orEmpty()
                .filter { it.id !in usedIds && it.id !in reservedIds }
        } else {
            emptyList()
        }
        return sameId
            ?: candidates.filter {
                it.teacher == incoming.teacher &&
                    it.position == incoming.position &&
                    existingWeeks[it.id] == incomingWeeks[incoming.id].orEmpty()
            }.minByOrNull { it.id }
            ?: candidates.filter {
                it.teacher == incoming.teacher && it.position == incoming.position
            }.singleOrNull()
            ?: candidates.singleOrNull()
    }

    fun parseSemesterStartDateOrNull(dateText: String?): LocalDate? =
        dateText?.let {
            try {
                LocalDate.parse(it)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
}

private fun buildSingleCourse(
    jsonCourse: ImportCourseJsonModel,
    courseId: String,
    tableId: String,
    colorIndex: Int,
    isCrush: Boolean
): Course {
    val extracted = CourseConversionValidator.extractCourseAttributes(jsonCourse.remark)
    // 防护：钳制 day / 节次 / 周次范围，防止异常导入数据产生越界下标或负高度课程块。
    val rawStart = jsonCourse.startSection?.coerceIn(1, MAX_SECTIONS)
    val rawEnd = jsonCourse.endSection?.coerceIn(1, MAX_SECTIONS)
    val (safeStart, safeEnd) = if (rawStart != null && rawEnd != null && rawStart > rawEnd) {
        rawEnd to rawStart
    } else {
        rawStart to rawEnd
    }
    return Course(
        id = courseId,
        courseTableId = tableId,
        name = jsonCourse.name,
        teacher = jsonCourse.teacher,
        position = jsonCourse.position,
        day = jsonCourse.day.coerceIn(1, DAYS_PER_WEEK),
        startSection = safeStart,
        endSection = safeEnd,
        isCustomTime = jsonCourse.isCustomTime,
        customStartTime = jsonCourse.customStartTime,
        customEndTime = jsonCourse.customEndTime,
        colorInt = colorIndex,
        remark = jsonCourse.remark?.take(MAX_REMARK_LENGTH),
        credit = jsonCourse.credit ?: extracted.credit,
        assessmentMethod = jsonCourse.assessmentMethod ?: extracted.assessmentMethod,
        isLab = jsonCourse.isLab || extracted.isLab,
        isCrush = isCrush
    )
}

internal fun Course.identityKey(): List<Any?> = listOf(
    name.trim(),
    day,
    isCustomTime,
    if (isCustomTime) customStartTime else startSection,
    if (isCustomTime) customEndTime else endSection
)

private fun parseToMinutes(timeStr: String): Int {
    val time = LocalTime.parse(timeStr)
    return time.hour * MINUTES_PER_HOUR + time.minute
}

private fun getOrAssignColorByName(
    jsonCourse: ImportCourseJsonModel,
    colorSize: Int,
    nameToColorMap: MutableMap<String, Int>,
    getNextAutoColor: () -> Int
): Int {
    val trimmedName = jsonCourse.name.trim()
    val existingColor = nameToColorMap[trimmedName]
    if (existingColor != null) return existingColor

    val importedColor = jsonCourse.color
    val finalColor = if (importedColor != null && importedColor in 0 until colorSize) {
        importedColor
    } else {
        getNextAutoColor()
    }
    nameToColorMap[trimmedName] = finalColor
    return finalColor
}
