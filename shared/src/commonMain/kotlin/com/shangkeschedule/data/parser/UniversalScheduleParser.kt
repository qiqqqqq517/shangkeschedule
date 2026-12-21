package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.TimeSlotJsonModel
import com.shangkeschedule.tool.AppLog
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 通用课表文本/文件导入解析器。
 * 支持格式：WakeUp分享文本、WakeUp/Sleepy JSON、ICS日历、CSV、HTML表格、纯文本、Excel 网格/列表。
 * ICS 与 Excel 网格实现已分别拆至 [IcsScheduleParser] 与 [ExcelGridScheduleParser]。
 */
object UniversalScheduleParser {
    private val RE_WHITESPACE = Regex("\\s+")
    private val RE_HTML_ROW = Regex("""(?is)<tr[^>]*>(.*?)</tr>""")
    private val RE_HTML_CELL = Regex("""(?is)<t[dh][^>]*>(.*?)</t[dh]>""")
    private val RE_HTML_TAG = Regex("""<[^>]+>""")
    private val RE_INT_RANGE_DASH = Regex("""(\d+)\s*[-~至到]\s*(\d+)""")
    private val RE_DIGITS_CAPTURE = Regex("""(\d+)""")

    fun parseAuto(content: String): ParseResult {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return ParseResult.Error("内容为空", ParseErrorCode.EMPTY_CONTENT)

        val attempts = mutableListOf<Pair<String, () -> ParseResult>>()

        if (trimmed.startsWith("【来自WakeUp课程表】") || (trimmed.contains("WakeUp", ignoreCase = true) && trimmed.contains("{"))) {
            attempts.add("WakeUp文本" to { parseWakeUpShareText(trimmed) })
        }
        if (trimmed.startsWith("{")) {
            attempts.add("JSON" to { parseWakeUpJson(trimmed) })
        }
        if (trimmed.contains("VEVENT")) {
            attempts.add("ICS" to { IcsScheduleParser.parseIcs(trimmed) })
        }
        if (trimmed.contains("<table", ignoreCase = true)) {
            attempts.add("HTML表格" to { parseHtmlTable(trimmed) })
        }
        if (isCsvContent(trimmed)) {
            attempts.add("CSV" to { parseCsv(trimmed) })
        }
        attempts.add("纯文本" to { parsePlainText(trimmed) })

        var lastError: ParseResult.Error? = null
        for ((_, attempt) in attempts) {
            when (val result = attempt()) {
                is ParseResult.Success -> return result
                is ParseResult.Error -> lastError = result
            }
        }
        return lastError ?: ParseResult.Error("无法识别内容格式", ParseErrorCode.UNRECOGNIZED_FORMAT)
    }

    /** 按指定格式类别解析（二级分类页强制格式用）。 */
    fun parseWithFormat(content: String, format: TextImportFormat?): ParseResult {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return ParseResult.Error("内容为空", ParseErrorCode.EMPTY_CONTENT)
        return when (format) {
            null -> parseAuto(trimmed)
            TextImportFormat.WAKEUP -> parseWakeUpShareText(trimmed)
                .takeIfErrorThen { parseWakeUpJson(trimmed) }
            TextImportFormat.JSON -> parseWakeUpJson(trimmed)
            TextImportFormat.ICS -> IcsScheduleParser.parseIcs(trimmed)
            TextImportFormat.CSV -> parseCsv(trimmed)
            TextImportFormat.HTML -> parseHtmlTable(trimmed)
            TextImportFormat.PLAIN -> parsePlainText(trimmed)
        }
    }

    private fun ParseResult.takeIfErrorThen(fallback: () -> ParseResult): ParseResult =
        if (this is ParseResult.Error) fallback() else this

    /** Excel 二维网格解析（ExcelScheduleParser.extractGrid 的后续步骤） */
    fun parseExcelGrid(grid: List<List<String>>): ParseResult {
        if (grid.isEmpty()) return ParseResult.Error("Excel 内容为空", ParseErrorCode.EXCEL_EMPTY)
        ExcelGridScheduleParser.parseGridTimetable(grid).let { result -> if (result is ParseResult.Success) return result }
        return ExcelGridScheduleParser.parseExcelAsList(grid)
    }

    /** 解析失败的可本地化错误码（P0-3）。 */
    enum class ParseErrorCode {
        EMPTY_CONTENT,
        UNRECOGNIZED_FORMAT,
        EXCEL_EMPTY,
        WAKEUP_NO_JSON,
        WAKEUP_TEXT_FAILED,
        JSON_NO_COURSES,
        JSON_FAILED,
        ICS_NO_EVENTS,
        ICS_FAILED,
        CSV_EMPTY,
        CSV_NO_COURSES,
        CSV_FAILED,
        HTML_NO_ROWS,
        HTML_NO_COURSES,
        HTML_FAILED,
        TEXT_EMPTY,
        TEXT_FORMAT_UNKNOWN,
        TEXT_FAILED,
        GRID_NOT_TIMETABLE,
        GRID_NO_COURSES,
        EXCEL_NO_COURSES,
    }

    /** 识别到的来源格式码。 */
    enum class ParseFormatCode {
        ICS_CALENDAR,
        CSV,
        HTML_TABLE,
        PLAIN_TEXT,
        EXCEL_GRID,
        EXCEL_LIST,
        EXCEL_POSITION_MAP,
    }

    sealed class ParseResult {
        data class Success(
            val model: CourseTableImportModel,
            val format: String,
            val formatCode: ParseFormatCode? = null,
        ) : ParseResult()

        data class Error(
            val message: String,
            val code: ParseErrorCode? = null,
        ) : ParseResult()
    }

    // ========== WakeUp 分享文本 ==========

    private fun parseWakeUpShareText(text: String): ParseResult {
        return try {
            val jsonStart = text.indexOf("{")
            if (jsonStart == -1) return ParseResult.Error("无法找到JSON数据", ParseErrorCode.WAKEUP_NO_JSON)

            val jsonStr = text.substring(jsonStart).trim()
                .replace("%7B", "{").replace("%7D", "}")
                .replace("%22", "\"").replace("%3A", ":")
                .replace("%2C", ",").replace("%5B", "[")
                .replace("%5D", "]").replace("%20", " ")
                .replace("%0A", "\n").replace("%0D", "\r")

            parseWakeUpJson(jsonStr)
        } catch (e: Exception) {
            AppLog.e(SCHEDULE_PARSER_TAG, "WakeUp文本解析失败", e)
            ParseResult.Error("WakeUp文本解析失败", ParseErrorCode.WAKEUP_TEXT_FAILED)
        }
    }

    // ========== WakeUp / Sleepy JSON ==========

    private fun parseWakeUpJson(jsonStr: String): ParseResult {
        return try {
            val json = CourseImportExport.json
            val obj = json.parseToJsonElement(jsonStr).jsonObject

            val courses = obj["courses"]?.jsonArray?.map { c ->
                val co = c.jsonObject
                ImportCourseJsonModel(
                    name = co["name"]?.jsonPrimitive?.content ?: "",
                    teacher = co["teacher"]?.jsonPrimitive?.content ?: "",
                    position = co["position"]?.jsonPrimitive?.content ?: "",
                    day = co["day"]?.jsonPrimitive?.intOrNull ?: 0,
                    startSection = co["startSection"]?.jsonPrimitive?.intOrNull,
                    endSection = co["endSection"]?.jsonPrimitive?.intOrNull,
                    weeks = co["weeks"]?.jsonArray?.map { it.jsonPrimitive.int } ?: emptyList(),
                    color = co["color"]?.jsonPrimitive?.intOrNull,
                    remark = co["remark"]?.jsonPrimitive?.content,
                    credit = co["credit"]?.jsonPrimitive?.content,
                    assessmentMethod = co["assessmentMethod"]?.jsonPrimitive?.content,
                    isLab = co["isLab"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                )
            }?.filter { it.name.isNotBlank() && it.day in 1..7 } ?: emptyList()

            val timeSlots = obj["timeSlots"]?.jsonArray?.map { t ->
                val to = t.jsonObject
                TimeSlotJsonModel(
                    number = to["number"]?.jsonPrimitive?.intOrNull ?: 0,
                    startTime = to["startTime"]?.jsonPrimitive?.content ?: "",
                    endTime = to["endTime"]?.jsonPrimitive?.content ?: "",
                    alias = to["alias"]?.jsonPrimitive?.content
                )
            }?.filter { it.number > 0 } ?: emptyList()

            if (courses.isEmpty()) return ParseResult.Error("JSON中未找到有效课程", ParseErrorCode.JSON_NO_COURSES)

            ParseResult.Success(CourseTableImportModel(courses = courses, timeSlots = timeSlots), "WakeUp JSON")
        } catch (e: Exception) {
            AppLog.e(SCHEDULE_PARSER_TAG, "JSON解析失败", e)
            ParseResult.Error("JSON解析失败", ParseErrorCode.JSON_FAILED)
        }
    }

    // ========== CSV ==========

    private fun isCsvContent(content: String): Boolean {
        val firstLine = content.lines().firstOrNull() ?: return false
        return firstLine.split(",").size >= 3 && firstLine.length < 500
    }

    private fun parseCsv(content: String): ParseResult {
        return try {
            val lines = content.lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) return ParseResult.Error("CSV内容为空", ParseErrorCode.CSV_EMPTY)

            val header = lines.first().split(",").map { it.trim().lowercase() }
            val dataLines = if (hasCsvHeader(header)) lines.drop(1) else lines

            val nameIdx = header.indexOfFirst { it.contains("课程") || it.contains("name") || it.contains("课名") }
            val teacherIdx = header.indexOfFirst { it.contains("教师") || it.contains("teacher") || it.contains("老师") }
            val positionIdx = header.indexOfFirst { it.contains("教室") || it.contains("位置") || it.contains("location") || it.contains("room") }
            val dayIdx = header.indexOfFirst { it.contains("星期") || it.contains("礼拜") || it.contains("周几") || it.contains("day") }
            val sectionIdx = header.indexOfFirst { it.contains("节次") || it.contains("节") || it.contains("section") }
            val weeksIdx = resolveWeeksColumnIndex(header, dayIdx)

            val courses = dataLines.mapNotNull { line ->
                val cols = line.split(",").map { it.trim() }
                if (cols.size < 2) return@mapNotNull null

                val name = if (nameIdx >= 0) cols.getOrElse(nameIdx) { "" } else cols.getOrElse(0) { "" }
                val teacher = if (teacherIdx >= 0) cols.getOrElse(teacherIdx) { "" } else cols.getOrElse(1) { "" }
                val position = if (positionIdx >= 0) cols.getOrElse(positionIdx) { "" } else cols.getOrElse(2) { "" }
                val dayStr = if (dayIdx >= 0) cols.getOrElse(dayIdx) { "" } else cols.getOrElse(3) { "" }
                val sectionStr = if (sectionIdx >= 0) cols.getOrElse(sectionIdx) { "" } else cols.getOrElse(4) { "" }
                val weeksStr = if (weeksIdx >= 0) cols.getOrElse(weeksIdx) { "" } else cols.getOrElse(5) { "" }

                val day = parseDay(dayStr)
                val (startSec, endSec) = parseSectionRange(sectionStr)
                val weeks = parseWeeksSimple(weeksStr)

                if (name.isBlank() || day !in 1..7) return@mapNotNull null

                ImportCourseJsonModel(
                    name = name, teacher = teacher,
                    position = position.ifBlank { "待定" },
                    day = day, startSection = startSec, endSection = endSec,
                    weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
                )
            }

            if (courses.isEmpty()) return ParseResult.Error("CSV中未找到有效课程", ParseErrorCode.CSV_NO_COURSES)
            ParseResult.Success(CourseTableImportModel(courses = courses), "CSV", ParseFormatCode.CSV)
        } catch (e: Exception) {
            AppLog.e(SCHEDULE_PARSER_TAG, "CSV解析失败", e)
            ParseResult.Error("CSV解析失败", ParseErrorCode.CSV_FAILED)
        }
    }

    private fun hasCsvHeader(header: List<String>): Boolean {
        return header.any { it.contains("课程") || it.contains("name") || it.contains("教师") || it.contains("teacher") }
    }

    // ========== HTML 表格 ==========

    private fun parseHtmlTable(content: String): ParseResult {
        return try {
            val rows = RE_HTML_ROW.findAll(content).map { it.groupValues[1] }.toList()
            if (rows.isEmpty()) return ParseResult.Error("未找到HTML表格行", ParseErrorCode.HTML_NO_ROWS)

            val courses = mutableListOf<ImportCourseJsonModel>()
            for (row in rows) {
                val cells = RE_HTML_CELL
                    .findAll(row).map { it.groupValues[1].replace(RE_HTML_TAG, "").trim() }.toList()

                if (cells.size < 3) continue
                val name = cells.getOrElse(0) { "" }
                if (name.isBlank() || name.contains("课程") || name.contains("课名")) continue

                val teacher = cells.getOrElse(1) { "" }
                val position = cells.getOrElse(2) { "" }
                val day = parseDay(cells.getOrElse(3) { "" })
                val (startSec, endSec) = parseSectionRange(cells.getOrElse(4) { "" })
                val weeks = parseWeeksSimple(cells.getOrElse(5) { "" })

                if (name.isNotBlank() && day in 1..7) {
                    courses.add(ImportCourseJsonModel(
                        name = name, teacher = teacher,
                        position = position.ifBlank { "待定" },
                        day = day, startSection = startSec, endSection = endSec,
                        weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
                    ))
                }
            }

            if (courses.isEmpty()) return ParseResult.Error("HTML表格中未找到有效课程", ParseErrorCode.HTML_NO_COURSES)
            ParseResult.Success(CourseTableImportModel(courses = courses), "HTML表格", ParseFormatCode.HTML_TABLE)
        } catch (e: Exception) {
            AppLog.e(SCHEDULE_PARSER_TAG, "HTML解析失败", e)
            ParseResult.Error("HTML解析失败", ParseErrorCode.HTML_FAILED)
        }
    }

    // ========== 纯文本 ==========

    private fun parsePlainText(content: String): ParseResult {
        return try {
            val lines = content.lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) return ParseResult.Error("文本内容为空", ParseErrorCode.TEXT_EMPTY)

            val courses = lines.mapNotNull { line ->
                val cols = splitCourseLine(line)
                if (cols.size < 2) return@mapNotNull null

                val name = cols.getOrElse(0) { "" }
                val teacher = cols.getOrElse(1) { "" }
                val position = cols.getOrElse(2) { "" }
                val day = parseDay(cols.getOrElse(3) { "" })
                val (startSec, endSec) = parseSectionRange(cols.getOrElse(4) { "" })
                val weeks = parseWeeksSimple(cols.getOrElse(5) { "" })

                if (name.isBlank() || day !in 1..7) return@mapNotNull null

                ImportCourseJsonModel(
                    name = name, teacher = teacher,
                    position = position.ifBlank { "待定" },
                    day = day, startSection = startSec, endSection = endSec,
                    weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
                )
            }

            if (courses.isEmpty()) {
                return ParseResult.Error("无法识别文本格式。请确保每行包含：课程名 教师 教室 星期 节次 周次", ParseErrorCode.TEXT_FORMAT_UNKNOWN)
            }
            ParseResult.Success(CourseTableImportModel(courses = courses), "纯文本", ParseFormatCode.PLAIN_TEXT)
        } catch (e: Exception) {
            AppLog.e(SCHEDULE_PARSER_TAG, "文本解析失败", e)
            ParseResult.Error("文本解析失败", ParseErrorCode.TEXT_FAILED)
        }
    }

    private fun splitCourseLine(line: String): List<String> {
        val strong = line.split("\t", ",", "|", "，", "、", "  ").map { it.trim() }.filter { it.isNotBlank() }
        if (strong.size >= 3) return strong
        val single = line.trim().split(RE_WHITESPACE).map { it.trim() }.filter { it.isNotBlank() }
        return if (single.size > strong.size) single else strong
    }

    // ========== 同包共用工具 ==========

    internal fun parseDay(s: String): Int {
        if (s.isBlank()) return 0
        s.toIntOrNull()?.let { if (it in 1..7) return it }

        val text = s.replace('週', '周')
        val cnMap = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7, "天" to 7)
        for ((k, v) in cnMap) {
            if (text.contains("周$k") || text.contains("星期$k") || text == k) return v
        }

        val enMap = mapOf("mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7)
        val lower = text.lowercase()
        for ((k, v) in enMap) {
            if (lower.contains(k)) return v
        }
        return 0
    }

    internal fun parseSectionRange(s: String): Pair<Int?, Int?> {
        if (s.isBlank()) return null to null
        RE_INT_RANGE_DASH.find(s)?.let {
            return it.groupValues[1].toInt() to it.groupValues[2].toInt()
        }
        RE_DIGITS_CAPTURE.find(s)?.let {
            val n = it.groupValues[1].toInt()
            return n to n
        }
        return null to null
    }

    internal fun parseWeeksSimple(s: String): List<Int> {
        if (s.isBlank()) return emptyList()
        val weeks = mutableSetOf<Int>()
        s.split(",", "，", "、", ";", " ").forEach { seg ->
            val trimmed = seg.trim()
            RE_INT_RANGE_DASH.find(trimmed)?.let {
                val start = it.groupValues[1].toInt()
                val end = it.groupValues[2].toInt()
                val parsed = (minOf(start, end)..maxOf(start, end)).toList()
                weeks.addAll(applyOddEvenFilter(parsed, trimmed))
            } ?: RE_DIGITS_CAPTURE.find(trimmed)?.let {
                weeks.addAll(applyOddEvenFilter(listOf(it.groupValues[1].toInt()), trimmed))
            }
        }
        return weeks.sorted()
    }

    /** (单)/(双) 周次过滤 */
    internal fun applyOddEvenFilter(weeks: List<Int>, token: String): List<Int> = when {
        token.contains("单") -> weeks.filter { it % 2 == 1 }
        token.contains("双") -> weeks.filter { it % 2 == 0 }
        else -> weeks
    }

    /** 优先精确匹配周次表头，并显式排除已用于星期的列（CSV 与 Excel 共用）。 */
    internal fun resolveWeeksColumnIndex(header: List<String>, dayIdx: Int): Int {
        val exact = header.withIndex().indexOfFirst { (idx, col) ->
            idx != dayIdx && (
                col.contains("周次") || col.contains("教学周") || col.contains("上课周") ||
                    col in setOf("week", "weeks", "week range", "week_range", "weekrange")
                )
        }
        if (exact >= 0) return exact
        return header.withIndex().indexOfFirst { (idx, col) ->
            idx != dayIdx &&
                (col.contains("周") || col.contains("week")) &&
                !col.contains("周几") && !col.contains("星期") && !col.contains("礼拜") &&
                !col.contains("weekday") && !col.contains("day")
        }
    }
}

/** 日志模块标签（N19：异常细节进日志，界面只返回通用错误码）。 */
internal const val SCHEDULE_PARSER_TAG = "UniversalScheduleParser"

/** 解析结果缺少周次信息时的兜底周数（P2-11：与默认学期 20 周一致）。 */
internal const val DEFAULT_WEEKS_WHEN_UNSPECIFIED = 20
