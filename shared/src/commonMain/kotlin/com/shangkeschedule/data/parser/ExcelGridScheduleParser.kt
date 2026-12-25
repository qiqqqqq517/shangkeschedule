package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseErrorCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseFormatCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseResult

private const val MIN_HEADER_DAY_COLUMNS = 2
private const val MAX_DAY_HEADER_LENGTH = 5
private const val MAX_COURSE_NAME_LENGTH = 30
private const val MAX_SECTION_LABEL_LENGTH = 8
private const val CHINESE_TEN = 10
private const val DEFAULT_POSITION_COL = 2
private const val DEFAULT_DAY_COL = 3
private const val DEFAULT_SECTION_COL = 4
private const val DEFAULT_WEEKS_COL = 5
private const val MIN_DIAMOND_SEGS_WITH_ROOM = 3
private const val DIAMOND_TEACHER_SEG_IDX = 3
private const val DAYS_PER_WEEK = 7

private val RE_DAY_HEADER_CN = Regex("""^(?:星期|周|週|礼拜)?\s*([一二三四五六日天])$""")
private val RE_SECTION_LABEL_RANGE = Regex("""第?\s*(\d{1,2})\s*[-~至到]\s*(\d{1,2})\s*节?""")
private val RE_SECTION_LABEL_ADJACENT = Regex("""第\s*(\d{1,2})\s+(\d{1,2})\s*节""")
private val RE_SECTION_LABEL_SINGLE = Regex("""第\s*(\d{1,2})\s*节""")
private val RE_SECTION_LABEL_CN = Regex("""第([一二三四五六七八九十]+)节""")
private val RE_DIGIT_DASH_DIGIT = Regex("""\d\s*[-~]\s*\d""")
private val RE_PRACTICE_PREFIX = Regex("""^实践(?:课程|环节|课)?[:：]\s*(.+)$""")
private val RE_CREDIT_SUFFIX = Regex("""^(.*?)\s*[（(]([^()（）]*学分[^()（）]*)[)）]\s*$""")
private val RE_CREDIT_VALUE = Regex("""([0-9]+(?:\.[0-9]+)?)\s*学分""")
private val RE_WEEK_SECTION_TOKEN = Regex("""^(\d{1,2})\s*[-~]\s*(\d{1,2})\s*[（(]\s*([^()（）]*)\s*[)）]$""")
private val RE_WEEK_RANGE = Regex("""(\d{1,2})\s*[-~至到]\s*(\d{1,2})\s*周""")
private val RE_CN_BRACKET = Regex("""【[^】]*】""")
private val RE_SECTION_RANGE_LABEL = Regex("""第?\s*(\d{1,2})\s*[-~至到]\s*(\d{1,2})\s*节""")
private val RE_TOKEN_SPLIT = Regex("""[\s,，、|]+""")
private val RE_ROOM_HINT = Regex("""(楼|室|馆|厅|栋|层|教[\-A-Z0-9]|#|栋)""")
private val RE_DIGITS_ALL = Regex("""\d+""")

private val CN_DAY_MAP = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7, "天" to 7)
private val EN_DAY_MAP = mapOf(
    "mon" to 1, "monday" to 1,
    "tue" to 2, "tues" to 2, "tuesday" to 2,
    "wed" to 3, "wednesday" to 3,
    "thu" to 4, "thur" to 4, "thurs" to 4, "thursday" to 4,
    "fri" to 5, "friday" to 5,
    "sat" to 6, "saturday" to 6,
    "sun" to 7, "sunday" to 7
)
private val CHINESE_DIGITS = mapOf(
    '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
)
private val LIST_SKIP_KEYWORDS = listOf(
    "节次", "星期", "课程名", "课程", "教师", "教室", "name", "teacher", "上午", "下午", "晚上"
)

private data class ListColumnIndices(
    val nameIdx: Int,
    val teacherIdx: Int,
    val positionIdx: Int,
    val dayIdx: Int,
    val sectionIdx: Int,
    val weeksIdx: Int
)

/**
 * Excel 二维网格与列表课表解析器（自 `UniversalScheduleParser` 拆分）。
 *
 * 策略一：网格式课表（支持 ◇ 分隔与非 ◇ 松散单元格）；
 * 策略二：列表式课表（有表头按关键字映射，无表头按固定列位置映射）。
 */
internal object ExcelGridScheduleParser {

    /** 策略一：网格式课表。 */
    fun parseGridTimetable(grid: List<List<String>>): ParseResult {
        val headerRowIndex = grid.indexOfFirst { row ->
            row.count { dayOfHeaderStrict(it) != null } >= MIN_HEADER_DAY_COLUMNS
        }
        val dayColumns = sortedMapOf<Int, Int>()
        if (headerRowIndex != -1) {
            grid[headerRowIndex].forEachIndexed { col, cell ->
                dayOfHeaderStrict(cell)?.let { day -> dayColumns[col] = day }
            }
        }
        if (dayColumns.isEmpty()) {
            return ParseResult.Error("未识别为网格课表", ParseErrorCode.GRID_NOT_TIMETABLE)
        }
        val maxLabelCol = dayColumns.firstKey() - 1
        val uniqueCourses = grid.drop(headerRowIndex + 1)
            .flatMap { row -> extractGridRowCourses(row, maxLabelCol, dayColumns) }
            .filter { it.name.isNotBlank() && it.day in 1..DAYS_PER_WEEK }
            .distinctBy { "${it.name}|${it.day}|${it.startSection}|${it.endSection}|${it.weeks}" }

        return if (uniqueCourses.isEmpty()) {
            ParseResult.Error("网格课表中未识别到课程", ParseErrorCode.GRID_NO_COURSES)
        } else {
            ParseResult.Success(
                CourseTableImportModel(courses = uniqueCourses),
                "Excel 网格课表",
                ParseFormatCode.EXCEL_GRID
            )
        }
    }

    /** 策略二：列表式课表（一行一门课）。 */
    fun parseExcelAsList(grid: List<List<String>>): ParseResult {
        val headerIdx = grid.indexOfFirst(::isExcelListHeaderRow)
        val cols = if (headerIdx >= 0) resolveExcelListColumns(grid[headerIdx]) else defaultExcelListColumns()
        val dataRows = if (headerIdx >= 0) grid.drop(headerIdx + 1) else grid
        val courses = dataRows.mapNotNull { row -> parseExcelListRow(row, cols) }

        return if (courses.isEmpty()) {
            ParseResult.Error("Excel 中未识别到课程（请确认是课表文件）", ParseErrorCode.EXCEL_NO_COURSES)
        } else {
            ParseResult.Success(
                CourseTableImportModel(courses = courses),
                if (headerIdx >= 0) "Excel 列表课表" else "Excel 位置映射",
                if (headerIdx >= 0) ParseFormatCode.EXCEL_LIST else ParseFormatCode.EXCEL_POSITION_MAP
            )
        }
    }

    private fun dayOfHeaderStrict(s: String): Int? {
        val t = s.trim()
        val cnMatch = if (t.isNotEmpty() && t.length <= MAX_DAY_HEADER_LENGTH) RE_DAY_HEADER_CN.find(t) else null
        return when {
            t.isEmpty() -> null
            cnMatch != null -> CN_DAY_MAP[cnMatch.groupValues[1]]
            else -> EN_DAY_MAP[t.lowercase().trimEnd('.')]
        }
    }

    private fun parseGridCellLine(line: String, day: Int, fallbackSections: Pair<Int, Int>?): ImportCourseJsonModel? {
        val text = line.trim()
        val looksLikeSectionLabel = !text.contains('◇') &&
            text.length <= MAX_SECTION_LABEL_LENGTH &&
            text.contains('节') &&
            !text.contains(RE_DIGIT_DASH_DIGIT)
        return when {
            text.isBlank() || looksLikeSectionLabel -> null
            text.contains('◇') -> parseDiamondCourse(text, day, fallbackSections)
            else -> parseLooseCourse(text, day, fallbackSections)
        }
    }

    private fun parseDiamondCourse(text: String, day: Int, fallbackSections: Pair<Int, Int>?): ImportCourseJsonModel? {
        val segs = text.split('◇').map { it.trim() }.filter { it.isNotBlank() }
        val (name, remark, credit) = if (segs.isNotEmpty()) parseDiamondNameMeta(segs[0]) else Triple("", null, null)
        if (name.isBlank()) return null

        val (weeks, sections) = parseDiamondWeeksAndSections(text, segs.getOrElse(1) { "" }, fallbackSections)
        val (position, teacher) = when {
            segs.size >= MIN_DIAMOND_SEGS_WITH_ROOM ->
                segs[DEFAULT_POSITION_COL].replace(RE_CN_BRACKET, "").trim() to
                    segs.getOrElse(DIAMOND_TEACHER_SEG_IDX) { "" }.trim()
            segs.size == MIN_HEADER_DAY_COLUMNS ->
                "" to segs[1].substringBefore('(').substringBefore('（').trim()
            else -> "" to ""
        }
        return ImportCourseJsonModel(
            name = name,
            teacher = teacher,
            position = position.ifBlank { "待定" },
            day = day,
            startSection = sections?.first,
            endSection = sections?.second,
            weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() },
            credit = credit,
            remark = remark
        )
    }

    private fun parseLooseCourse(text: String, day: Int, fallbackSections: Pair<Int, Int>?): ImportCourseJsonModel? {
        var working = text
        var weeks: List<Int> = emptyList()
        RE_WEEK_RANGE.find(working)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            weeks = UniversalScheduleParser.applyOddEvenFilter((minOf(a, b)..maxOf(a, b)).toList(), working)
            working = working.replace(m.value, " ")
        }
        var sections: Pair<Int, Int>? = fallbackSections
        RE_SECTION_RANGE_LABEL.find(working)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            sections = minOf(a, b) to maxOf(a, b)
            working = working.replace(m.value, " ")
        }
        val tokens = working.split(RE_TOKEN_SPLIT).filter { it.isNotBlank() }
        val name = tokens.firstOrNull()?.takeIf { it.length <= MAX_COURSE_NAME_LENGTH } ?: return null
        val position = tokens.drop(1).firstOrNull { RE_ROOM_HINT.containsMatchIn(it) } ?: ""
        val teacher = tokens.drop(1).filter { it != position }.joinToString(" ")
        return ImportCourseJsonModel(
            name = name,
            teacher = teacher,
            position = position.ifBlank { "待定" },
            day = day,
            startSection = sections?.first,
            endSection = sections?.second,
            weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
        )
    }

    private fun extractGridRowCourses(
        row: List<String>,
        maxLabelCol: Int,
        dayColumns: Map<Int, Int>
    ): List<ImportCourseJsonModel> {
        if (row.all { it.isBlank() }) return emptyList()
        var labelSections: Pair<Int, Int>? = null
        for (c in 0..maxLabelCol) {
            val labelText = row.getOrElse(c) { "" }
            if (labelText.isNotBlank()) {
                parseSectionLabel(labelText)?.let { labelSections = it }
            }
        }
        return dayColumns.flatMap { (col, day) ->
            row.getOrElse(col) { "" }
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .mapNotNull { line -> parseGridCellLine(line, day, labelSections) }
        }
    }
}

private fun isExcelListHeaderRow(row: List<String>): Boolean = row.any { cell ->
    val lower = cell.lowercase()
    cell.contains("课程") || lower.contains("name") || cell.contains("教师") || lower.contains("teacher")
}

private fun defaultExcelListColumns() = ListColumnIndices(
    nameIdx = 0,
    teacherIdx = 1,
    positionIdx = DEFAULT_POSITION_COL,
    dayIdx = DEFAULT_DAY_COL,
    sectionIdx = DEFAULT_SECTION_COL,
    weeksIdx = DEFAULT_WEEKS_COL
)

private fun resolveExcelListColumns(headerRow: List<String>): ListColumnIndices {
    val header = headerRow.map { it.trim().lowercase() }
    val dayIdx = header.indexOfFirstKeyword("星期", "礼拜", "周几", "day")
    return ListColumnIndices(
        nameIdx = header.indexOfFirstKeyword("课程", "课名", "name"),
        teacherIdx = header.indexOfFirstKeyword("教师", "老师", "teacher"),
        positionIdx = header.indexOfFirstKeyword("教室", "地点", "位置", "场地", "location", "room"),
        dayIdx = dayIdx,
        sectionIdx = header.indexOfFirstKeyword("节次", "节", "section"),
        weeksIdx = UniversalScheduleParser.resolveWeeksColumnIndex(header, dayIdx)
    )
}

private fun List<String>.indexOfFirstKeyword(vararg keywords: String): Int =
    indexOfFirst { cell -> keywords.any { cell.contains(it) } }

private fun parseExcelListRow(row: List<String>, cols: ListColumnIndices): ImportCourseJsonModel? {
    fun get(idx: Int): String = if (idx >= 0) row.getOrElse(idx) { "" } else ""
    val name = get(cols.nameIdx).trim()
    val day = UniversalScheduleParser.parseDay(get(cols.dayIdx))
    val skip = name.isBlank() ||
        name.length > MAX_COURSE_NAME_LENGTH ||
        LIST_SKIP_KEYWORDS.any { name.contains(it) } ||
        day !in 1..DAYS_PER_WEEK
    return if (skip) {
        null
    } else {
        val (startSec, endSec) = UniversalScheduleParser.parseSectionRange(get(cols.sectionIdx))
        val weeks = UniversalScheduleParser.parseWeeksSimple(get(cols.weeksIdx))
        ImportCourseJsonModel(
            name = name,
            teacher = get(cols.teacherIdx).trim(),
            position = get(cols.positionIdx).trim().ifBlank { "待定" },
            day = day,
            startSection = startSec,
            endSection = endSec,
            weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
        )
    }
}

private fun parseSectionLabel(text: String): Pair<Int, Int>? {
    val t = text.trim()
    val range = RE_SECTION_LABEL_RANGE.find(t)
    val adjacent = RE_SECTION_LABEL_ADJACENT.find(t)
    val single = RE_SECTION_LABEL_SINGLE.find(t)
    val cnNums = RE_SECTION_LABEL_CN.find(t)?.let { chineseSectionNumbers(it.groupValues[1]) }
    return when {
        range != null -> {
            val a = range.groupValues[1].toInt()
            val b = range.groupValues[2].toInt()
            minOf(a, b) to maxOf(a, b)
        }
        adjacent != null -> adjacent.groupValues[1].toInt() to adjacent.groupValues[2].toInt()
        single != null -> single.groupValues[1].toInt().let { it to it }
        !cnNums.isNullOrEmpty() -> cnNums.first() to cnNums.last()
        else -> null
    }
}

private fun chineseSectionNumbers(s: String): List<Int> {
    val out = mutableListOf<Int>()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '十') {
            val next = if (i + 1 < s.length) s[i + 1] else ' '
            val nextDigit = CHINESE_DIGITS[next]
            if (nextDigit != null) {
                out.add(CHINESE_TEN + nextDigit)
                i++
            } else {
                out.add(CHINESE_TEN)
            }
        } else {
            CHINESE_DIGITS[c]?.let { out.add(it) }
        }
        i++
    }
    return out
}

private fun parseDiamondNameMeta(rawSegment: String): Triple<String, String?, String?> {
    var name = rawSegment
    var remark: String? = null
    RE_PRACTICE_PREFIX.find(name)?.let { m ->
        remark = "实践课程"
        name = m.groupValues[1].trim()
    }
    var credit: String? = null
    RE_CREDIT_SUFFIX.find(name)?.let { m ->
        name = m.groupValues[1].trim()
        credit = RE_CREDIT_VALUE.find(m.groupValues[2])?.groupValues?.get(1)
    }
    return Triple(name, remark, credit)
}

private fun parseDiamondWeeksAndSections(
    fullText: String,
    secondSegment: String,
    fallbackSections: Pair<Int, Int>?
): Pair<List<Int>, Pair<Int, Int>?> {
    val wkSec = RE_WEEK_SECTION_TOKEN.find(secondSegment)
    var weeks: List<Int> = emptyList()
    var sections: Pair<Int, Int>? = fallbackSections
    if (wkSec != null) {
        val a = wkSec.groupValues[1].toInt()
        val b = wkSec.groupValues[2].toInt()
        val token = wkSec.groupValues[3].trim()
        weeks = UniversalScheduleParser.applyOddEvenFilter((minOf(a, b)..maxOf(a, b)).toList(), token)
        parseSectionToken(token)?.let { sections = it }
    } else {
        RE_WEEK_RANGE.find(fullText)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            weeks = (minOf(a, b)..maxOf(a, b)).toList()
        }
    }
    return weeks to sections
}

private fun parseSectionToken(token: String): Pair<Int, Int>? {
    val digits = RE_DIGITS_ALL.findAll(token).map { it.value.toInt() }.toList()
    return when {
        digits.size >= MIN_HEADER_DAY_COLUMNS ->
            minOf(digits.first(), digits.last()) to maxOf(digits.first(), digits.last())
        digits.size == 1 -> digits[0] to digits[0]
        else -> null
    }
}
