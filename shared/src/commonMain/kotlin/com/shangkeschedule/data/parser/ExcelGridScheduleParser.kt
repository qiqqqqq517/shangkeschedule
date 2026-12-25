package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseErrorCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseFormatCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseResult

/**
 * Excel 二维网格与列表课表解析器（自 `UniversalScheduleParser` 拆分）。
 *
 * 策略一：网格式课表（支持 ◇ 分隔与非 ◇ 松散单元格）；
 * 策略二：列表式课表（有表头按关键字映射，无表头按固定列位置映射）。
 */
internal object ExcelGridScheduleParser {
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

    private val cnDayMap = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7, "天" to 7)
    private val enDayMap = mapOf("mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7)

    /** 策略一：网格式课表。 */
    fun parseGridTimetable(grid: List<List<String>>): ParseResult {
        val headerRowIndex = grid.indexOfFirst { row ->
            row.count { dayOfHeaderStrict(it) != null } >= 2
        }
        if (headerRowIndex == -1) return ParseResult.Error("未识别为网格课表", ParseErrorCode.GRID_NOT_TIMETABLE)

        val dayColumns = sortedMapOf<Int, Int>()
        grid[headerRowIndex].forEachIndexed { col, cell ->
            dayOfHeaderStrict(cell)?.let { day -> dayColumns[col] = day }
        }
        if (dayColumns.isEmpty()) return ParseResult.Error("未识别为网格课表", ParseErrorCode.GRID_NOT_TIMETABLE)

        val firstDayCol = dayColumns.firstKey()
        val maxLabelCol = firstDayCol - 1

        val courses = mutableListOf<ImportCourseJsonModel>()
        for (r in (headerRowIndex + 1) until grid.size) {
            val row = grid[r]
            if (row.all { it.isBlank() }) continue

            var labelSections: Pair<Int, Int>? = null
            for (c in 0..maxLabelCol) {
                val labelText = row.getOrElse(c) { "" }
                if (labelText.isNotBlank()) {
                    parseSectionLabel(labelText)?.let { labelSections = it }
                }
            }

            for ((col, day) in dayColumns) {
                val cellText = row.getOrElse(col) { "" }
                if (cellText.isBlank()) continue
                cellText.split('\n')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { line ->
                        parseGridCellLine(line, day, labelSections)?.let { courses.add(it) }
                    }
            }
        }

        val uniqueCourses = courses
            .filter { it.name.isNotBlank() && it.day in 1..7 }
            .distinctBy { "${it.name}|${it.day}|${it.startSection}|${it.endSection}|${it.weeks}" }

        if (uniqueCourses.isEmpty()) return ParseResult.Error("网格课表中未识别到课程", ParseErrorCode.GRID_NO_COURSES)
        return ParseResult.Success(CourseTableImportModel(courses = uniqueCourses), "Excel 网格课表", ParseFormatCode.EXCEL_GRID)
    }

    /** 策略二：列表式课表（一行一门课）。 */
    fun parseExcelAsList(grid: List<List<String>>): ParseResult {
        val headerIdx = grid.indexOfFirst { row ->
            row.any { it.contains("课程") || it.lowercase().contains("name") || it.contains("教师") || it.lowercase().contains("teacher") }
        }

        val nameIdx: Int; val teacherIdx: Int; val positionIdx: Int
        val dayIdx: Int; val sectionIdx: Int; val weeksIdx: Int
        val dataRows: List<List<String>>

        if (headerIdx >= 0) {
            val header = grid[headerIdx].map { it.trim().lowercase() }
            nameIdx = header.indexOfFirst { it.contains("课程") || it.contains("课名") || it.contains("name") }
            teacherIdx = header.indexOfFirst { it.contains("教师") || it.contains("老师") || it.contains("teacher") }
            positionIdx = header.indexOfFirst { it.contains("教室") || it.contains("地点") || it.contains("位置") || it.contains("场地") || it.contains("location") || it.contains("room") }
            dayIdx = header.indexOfFirst { it.contains("星期") || it.contains("礼拜") || it.contains("周几") || it.contains("day") }
            sectionIdx = header.indexOfFirst { it.contains("节次") || it.contains("节") || it.contains("section") }
            weeksIdx = UniversalScheduleParser.resolveWeeksColumnIndex(header, dayIdx)
            dataRows = grid.drop(headerIdx + 1)
        } else {
            nameIdx = 0; teacherIdx = 1; positionIdx = 2; dayIdx = 3; sectionIdx = 4; weeksIdx = 5
            dataRows = grid
        }

        val skipKeywords = listOf("节次", "星期", "课程名", "课程", "教师", "教室", "name", "teacher", "上午", "下午", "晚上")
        val courses = dataRows.mapNotNull { row ->
            val get = { idx: Int -> if (idx >= 0) row.getOrElse(idx) { "" } else "" }
            val name = get(nameIdx).trim()
            if (name.isBlank() || name.length > 30) return@mapNotNull null
            if (skipKeywords.any { name.contains(it) }) return@mapNotNull null

            val day = UniversalScheduleParser.parseDay(get(dayIdx))
            if (day !in 1..7) return@mapNotNull null

            val (startSec, endSec) = UniversalScheduleParser.parseSectionRange(get(sectionIdx))
            val weeks = UniversalScheduleParser.parseWeeksSimple(get(weeksIdx))

            ImportCourseJsonModel(
                name = name,
                teacher = get(teacherIdx).trim(),
                position = get(positionIdx).trim().ifBlank { "待定" },
                day = day,
                startSection = startSec,
                endSection = endSec,
                weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
            )
        }

        if (courses.isEmpty()) return ParseResult.Error("Excel 中未识别到课程（请确认是课表文件）", ParseErrorCode.EXCEL_NO_COURSES)
        return ParseResult.Success(
            CourseTableImportModel(courses = courses),
            if (headerIdx >= 0) "Excel 列表课表" else "Excel 位置映射",
            if (headerIdx >= 0) ParseFormatCode.EXCEL_LIST else ParseFormatCode.EXCEL_POSITION_MAP,
        )
    }

    /** 严格匹配表头单元格：星期一 / 周一 / 礼拜天 / Mon 等；防止把课程内容误判为表头 */
    private fun dayOfHeaderStrict(s: String): Int? {
        val t = s.trim()
        if (t.isEmpty() || t.length > 5) return null
        RE_DAY_HEADER_CN.find(t)?.let { m ->
            return cnDayMap[m.groupValues[1]] ?: 0
        }
        val lower = t.lowercase()
        return enDayMap[lower.take(3)]
    }

    /** 节次标签解析：第一二节 → 1..2；第11 12节 → 11..12；第九十节 → 9..10；第3节 → 3..3 */
    private fun parseSectionLabel(text: String): Pair<Int, Int>? {
        val t = text.trim()
        RE_SECTION_LABEL_RANGE.find(t)?.let {
            val a = it.groupValues[1].toInt()
            val b = it.groupValues[2].toInt()
            return minOf(a, b) to maxOf(a, b)
        }
        RE_SECTION_LABEL_ADJACENT.find(t)?.let {
            return it.groupValues[1].toInt() to it.groupValues[2].toInt()
        }
        RE_SECTION_LABEL_SINGLE.find(t)?.let {
            val n = it.groupValues[1].toInt()
            return n to n
        }
        RE_SECTION_LABEL_CN.find(t)?.let {
            val nums = chineseSectionNumbers(it.groupValues[1])
            if (nums.isNotEmpty()) return nums.first() to nums.last()
        }
        return null
    }

    /** 中文节次序列 → 节次号列表。 */
    private fun chineseSectionNumbers(s: String): List<Int> {
        val digits = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        val out = mutableListOf<Int>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '十' -> {
                    val next = if (i + 1 < s.length) s[i + 1] else ' '
                    val nextDigit = digits[next]
                    if (nextDigit != null) {
                        out.add(10 + nextDigit)
                        i++
                    } else {
                        out.add(10)
                    }
                }
                else -> digits[c]?.let { out.add(it) }
            }
            i++
        }
        return out
    }

    /** 单元格单行课程解析（◇ 分隔格式优先，其次通用松散提取） */
    private fun parseGridCellLine(line: String, day: Int, fallbackSections: Pair<Int, Int>?): ImportCourseJsonModel? {
        val text = line.trim()
        if (text.isBlank()) return null
        val looksLikeSectionLabel = !text.contains('◇') && text.length <= 8 && text.contains('节')
        if (looksLikeSectionLabel && !text.contains(RE_DIGIT_DASH_DIGIT)) return null

        return if (text.contains('◇')) parseDiamondCourse(text, day, fallbackSections)
        else parseLooseCourse(text, day, fallbackSections)
    }

    /** ◇ 分隔格式：名称(56学时,3.5学分)◇1-12(1,2)◇教5-305【普通教室】◇薛丹 */
    private fun parseDiamondCourse(text: String, day: Int, fallbackSections: Pair<Int, Int>?): ImportCourseJsonModel? {
        val segs = text.split('◇').map { it.trim() }.filter { it.isNotBlank() }
        if (segs.isEmpty()) return null

        var name = segs[0]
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
        if (name.isBlank()) return null

        var weeks: List<Int> = emptyList()
        var sections: Pair<Int, Int>? = fallbackSections

        val wkSec = RE_WEEK_SECTION_TOKEN.find(segs.getOrElse(1) { "" })
        if (wkSec != null) {
            val a = wkSec.groupValues[1].toInt()
            val b = wkSec.groupValues[2].toInt()
            weeks = (minOf(a, b)..maxOf(a, b)).toList()
            val token = wkSec.groupValues[3].trim()
            weeks = UniversalScheduleParser.applyOddEvenFilter(weeks, token)
            parseSectionToken(token)?.let { sections = it }
        } else {
            RE_WEEK_RANGE.find(text)?.let { m ->
                val a = m.groupValues[1].toInt()
                val b = m.groupValues[2].toInt()
                weeks = (minOf(a, b)..maxOf(a, b)).toList()
            }
        }

        var position = ""
        var teacher = ""
        if (segs.size >= 3) {
            position = segs[2].replace(RE_CN_BRACKET, "").trim()
            teacher = segs.getOrElse(3) { "" }.trim()
        } else if (segs.size == 2) {
            teacher = segs[1].substringBefore('(').substringBefore('（').trim()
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

    /** 非 ◇ 单元格：名称 周次 节次 教室 教师 松散提取 */
    private fun parseLooseCourse(text: String, day: Int, fallbackSections: Pair<Int, Int>?): ImportCourseJsonModel? {
        var working = text

        var weeks: List<Int> = emptyList()
        RE_WEEK_RANGE.find(working)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            // v4.64.23：与 parseWeeksSimple 同步补 (单)/(双) 过滤。
            val parsed = (minOf(a, b)..maxOf(a, b)).toList()
            weeks = UniversalScheduleParser.applyOddEvenFilter(parsed, working)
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
        val name = tokens.firstOrNull() ?: return null
        if (name.length > 30) return null

        val roomHint = RE_ROOM_HINT
        val position = tokens.drop(1).firstOrNull { roomHint.containsMatchIn(it) } ?: ""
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

    /** 节次 token 解析：1,2 → 1..2；3 → 3..3；单/双 → null（仅用于周次过滤） */
    private fun parseSectionToken(token: String): Pair<Int, Int>? {
        val digits = RE_DIGITS_ALL.findAll(token).map { it.value.toInt() }.toList()
        return when {
            digits.size >= 2 -> minOf(digits.first(), digits.last()) to maxOf(digits.first(), digits.last())
            digits.size == 1 -> digits[0] to digits[0]
            else -> null
        }
    }
}
