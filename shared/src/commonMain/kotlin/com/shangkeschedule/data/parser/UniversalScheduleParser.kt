package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.tool.AppLog
import kotlinx.serialization.json.jsonObject

private val RE_HTML_ROW = Regex("""(?is)<tr[^>]*>(.*?)</tr>""")

/**
 * 通用课表文本/文件导入解析器。
 * 支持格式：WakeUp分享文本、WakeUp/Sleepy JSON、ICS日历、CSV、HTML表格、纯文本、Excel 网格/列表。
 * ICS、Excel 网格及行级解析实现已分别拆至 [IcsScheduleParser]、[ExcelGridScheduleParser] 与 helper 文件。
 */
object UniversalScheduleParser {

    fun parseAuto(content: String): ParseResult {
        val trimmed = content.trim()
        return if (trimmed.isEmpty()) {
            ParseResult.Error("内容为空", ParseErrorCode.EMPTY_CONTENT)
        } else {
            val attempts = buildParseAttempts(trimmed)
            var lastError: ParseResult.Error? = null
            var success: ParseResult.Success? = null
            for (attempt in attempts) {
                when (val result = attempt()) {
                    is ParseResult.Success -> {
                        success = result
                        break
                    }
                    is ParseResult.Error -> lastError = result
                }
            }
            success ?: lastError ?: ParseResult.Error("无法识别内容格式", ParseErrorCode.UNRECOGNIZED_FORMAT)
        }
    }

    /** 按指定格式类别解析（二级分类页强制格式用）。 */
    fun parseWithFormat(content: String, format: TextImportFormat?): ParseResult {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return ParseResult.Error("内容为空", ParseErrorCode.EMPTY_CONTENT)
        return when (format) {
            null -> parseAuto(trimmed)
            TextImportFormat.WAKEUP -> parseWakeUpShareText(trimmed).takeIfErrorThen { parseWakeUpJson(trimmed) }
            TextImportFormat.JSON -> parseWakeUpJson(trimmed)
            TextImportFormat.ICS -> IcsScheduleParser.parseIcs(trimmed)
            TextImportFormat.CSV -> parseCsv(trimmed)
            TextImportFormat.HTML -> parseHtmlTable(trimmed)
            TextImportFormat.PLAIN -> parsePlainText(trimmed)
        }
    }

    /** Excel 二维网格解析（ExcelScheduleParser.extractGrid 的后续步骤）。 */
    fun parseExcelGrid(grid: List<List<String>>): ParseResult = if (grid.isEmpty()) {
        ParseResult.Error("Excel 内容为空", ParseErrorCode.EXCEL_EMPTY)
    } else {
        ExcelGridScheduleParser.parseGridTimetable(grid).takeIfErrorThen {
            ExcelGridScheduleParser.parseExcelAsList(grid)
        }
    }

    internal fun parseDay(s: String): Int = parseDayValue(s)
    internal fun parseSectionRange(s: String): Pair<Int?, Int?> = parseSectionRangeValue(s)
    internal fun parseWeeksSimple(s: String): List<Int> = parseWeeksSimpleValue(s)
    internal fun applyOddEvenFilter(weeks: List<Int>, token: String): List<Int> = applyOddEvenWeekFilter(weeks, token)

    /** 优先精确匹配周次表头，并显式排除已用于星期的列（CSV 与 Excel 共用）。 */
    internal fun resolveWeeksColumnIndex(header: List<String>, dayIdx: Int): Int {
        val exact = header.withIndex().indexOfFirst { (idx, col) ->
            idx != dayIdx && (
                col.contains("周次") || col.contains("教学周") || col.contains("上课周") ||
                    col in setOf("week", "weeks", "week range", "week_range", "weekrange")
                )
        }
        return if (exact >= 0) {
            exact
        } else {
            header.withIndex().indexOfFirst { (idx, col) ->
                idx != dayIdx &&
                    (col.contains("周") || col.contains("week")) &&
                    !col.contains("周几") && !col.contains("星期") && !col.contains("礼拜") &&
                    !col.contains("weekday") && !col.contains("day")
            }
        }
    }

    internal fun runParserStep(
        logMessage: String,
        errorMessage: String,
        errorCode: ParseErrorCode,
        block: () -> ParseResult
    ): ParseResult = try {
        block()
    } catch (e: Exception) {
        AppLog.e(SCHEDULE_PARSER_TAG, logMessage, e)
        ParseResult.Error(errorMessage, errorCode)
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
}

private fun UniversalScheduleParser.ParseResult.takeIfErrorThen(
    fallback: () -> UniversalScheduleParser.ParseResult
): UniversalScheduleParser.ParseResult =
    if (this is UniversalScheduleParser.ParseResult.Error) fallback() else this

private fun buildParseAttempts(trimmed: String): List<() -> UniversalScheduleParser.ParseResult> = buildList {
    val looksLikeWakeUp = trimmed.startsWith("【来自WakeUp课程表】") ||
        (trimmed.contains("WakeUp", ignoreCase = true) && trimmed.contains("{"))
    if (looksLikeWakeUp) add { parseWakeUpShareText(trimmed) }
    if (trimmed.startsWith("{")) add { parseWakeUpJson(trimmed) }
    if (trimmed.contains("VEVENT")) add { IcsScheduleParser.parseIcs(trimmed) }
    if (trimmed.contains("<table", ignoreCase = true)) add { parseHtmlTable(trimmed) }
    if (isCsvContent(trimmed)) add { parseCsv(trimmed) }
    add { parsePlainText(trimmed) }
}

private fun parseWakeUpShareText(text: String): UniversalScheduleParser.ParseResult =
    UniversalScheduleParser.runParserStep(
        logMessage = "WakeUp文本解析失败",
        errorMessage = "WakeUp文本解析失败",
        errorCode = UniversalScheduleParser.ParseErrorCode.WAKEUP_TEXT_FAILED
    ) {
        val jsonStart = text.indexOf("{")
        if (jsonStart == -1) {
            UniversalScheduleParser.ParseResult.Error(
                "无法找到JSON数据",
                UniversalScheduleParser.ParseErrorCode.WAKEUP_NO_JSON
            )
        } else {
            val jsonStr = text.substring(jsonStart).trim()
                .replace("%7B", "{").replace("%7D", "}")
                .replace("%22", "\"").replace("%3A", ":")
                .replace("%2C", ",").replace("%5B", "[")
                .replace("%5D", "]").replace("%20", " ")
                .replace("%0A", "\n").replace("%0D", "\r")
            parseWakeUpJson(jsonStr)
        }
    }

private fun parseWakeUpJson(jsonStr: String): UniversalScheduleParser.ParseResult =
    UniversalScheduleParser.runParserStep(
        logMessage = "JSON解析失败",
        errorMessage = "JSON解析失败",
        errorCode = UniversalScheduleParser.ParseErrorCode.JSON_FAILED
    ) {
        val obj = CourseImportExport.json.parseToJsonElement(jsonStr).jsonObject
        val courses = parseWakeUpJsonCourseList(obj)
        val timeSlots = parseWakeUpJsonTimeSlotList(obj)
        if (courses.isEmpty()) {
            UniversalScheduleParser.ParseResult.Error(
                "JSON中未找到有效课程",
                UniversalScheduleParser.ParseErrorCode.JSON_NO_COURSES
            )
        } else {
            UniversalScheduleParser.ParseResult.Success(
                CourseTableImportModel(courses = courses, timeSlots = timeSlots),
                "WakeUp JSON"
            )
        }
    }

private fun isCsvContent(content: String): Boolean {
    val firstLine = content.lines().firstOrNull() ?: return false
    return splitCsvLine(firstLine).size >= PARSER_CSV_MIN_COLUMNS && firstLine.length < PARSER_CSV_HEADER_MAX_LENGTH
}

/** 按 RFC 4180 引号规则拆分单行 CSV（支持引号内逗号与 `""` 转义）。 */
internal fun splitCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                current.append('"')
                i++
            }
            ch == '"' -> inQuotes = !inQuotes
            ch == ',' && !inQuotes -> {
                result.add(current.toString())
                current.clear()
            }
            else -> current.append(ch)
        }
        i++
    }
    result.add(current.toString())
    return result
}

private fun parseCsv(content: String): UniversalScheduleParser.ParseResult =
    UniversalScheduleParser.runParserStep(
        logMessage = "CSV解析失败",
        errorMessage = "CSV解析失败",
        errorCode = UniversalScheduleParser.ParseErrorCode.CSV_FAILED
    ) {
        val lines = content.lines().filter { it.isNotBlank() }
        val header = lines.firstOrNull()?.let(::splitCsvLine)?.map { it.trim().lowercase() }.orEmpty()
        val hasHeader = header.any {
            it.contains("课程") || it.contains("name") || it.contains("教师") || it.contains("teacher")
        }
        val dataLines = if (hasHeader) lines.drop(1) else lines
        val headerIndices = if (hasHeader) {
            resolveCsvHeaderIndices(header)
        } else {
            List(PARSER_CSV_COLUMN_COUNT) { -1 }
        }
        val courses = dataLines.mapNotNull { line -> parseCsvCourseRow(line, headerIndices) }
        when {
            lines.isEmpty() ->
                UniversalScheduleParser.ParseResult.Error(
                    "CSV内容为空",
                    UniversalScheduleParser.ParseErrorCode.CSV_EMPTY
                )
            courses.isEmpty() ->
                UniversalScheduleParser.ParseResult.Error(
                    "CSV中未找到有效课程",
                    UniversalScheduleParser.ParseErrorCode.CSV_NO_COURSES
                )
            else -> UniversalScheduleParser.ParseResult.Success(
                CourseTableImportModel(courses = courses),
                "CSV",
                UniversalScheduleParser.ParseFormatCode.CSV
            )
        }
    }

private fun parseHtmlTable(content: String): UniversalScheduleParser.ParseResult =
    UniversalScheduleParser.runParserStep(
        logMessage = "HTML解析失败",
        errorMessage = "HTML解析失败",
        errorCode = UniversalScheduleParser.ParseErrorCode.HTML_FAILED
    ) {
        val rows = RE_HTML_ROW.findAll(content).map { it.groupValues[1] }.toList()
        val courses = rows.mapNotNull { row -> parseHtmlTableCourseRow(row) }
        when {
            rows.isEmpty() ->
                UniversalScheduleParser.ParseResult.Error(
                    "未找到HTML表格行",
                    UniversalScheduleParser.ParseErrorCode.HTML_NO_ROWS
                )
            courses.isEmpty() ->
                UniversalScheduleParser.ParseResult.Error(
                    "HTML表格中未找到有效课程",
                    UniversalScheduleParser.ParseErrorCode.HTML_NO_COURSES
                )
            else -> UniversalScheduleParser.ParseResult.Success(
                CourseTableImportModel(courses = courses),
                "HTML表格",
                UniversalScheduleParser.ParseFormatCode.HTML_TABLE
            )
        }
    }

private fun parsePlainText(content: String): UniversalScheduleParser.ParseResult =
    UniversalScheduleParser.runParserStep(
        logMessage = "文本解析失败",
        errorMessage = "文本解析失败",
        errorCode = UniversalScheduleParser.ParseErrorCode.TEXT_FAILED
    ) {
        val lines = content.lines().filter { it.isNotBlank() }
        val courses = lines.mapNotNull { line -> parsePlainTextCourseLine(line) }
        when {
            lines.isEmpty() ->
                UniversalScheduleParser.ParseResult.Error(
                    "文本内容为空",
                    UniversalScheduleParser.ParseErrorCode.TEXT_EMPTY
                )
            courses.isEmpty() -> UniversalScheduleParser.ParseResult.Error(
                "无法识别文本格式。请确保每行包含：课程名 教师 教室 星期 节次 周次",
                UniversalScheduleParser.ParseErrorCode.TEXT_FORMAT_UNKNOWN
            )
            else -> UniversalScheduleParser.ParseResult.Success(
                CourseTableImportModel(courses = courses),
                "纯文本",
                UniversalScheduleParser.ParseFormatCode.PLAIN_TEXT
            )
        }
    }

/** 日志模块标签（N19：异常细节进日志，界面只返回通用错误码）。 */
internal const val SCHEDULE_PARSER_TAG = "UniversalScheduleParser"

/** 解析结果缺少周次信息时的兜底周数（P2-11：与默认学期 20 周一致）。 */
internal const val DEFAULT_WEEKS_WHEN_UNSPECIFIED = 20
