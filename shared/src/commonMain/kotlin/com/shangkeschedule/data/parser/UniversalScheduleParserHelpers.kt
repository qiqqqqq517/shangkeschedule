package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.TimeSlotJsonModel
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal const val PARSER_DAYS_PER_WEEK = 7
internal const val PARSER_CSV_MIN_COLUMNS = 3
internal const val PARSER_CSV_COLUMN_COUNT = 6
internal const val PARSER_CSV_HEADER_MAX_LENGTH = 500
internal const val PARSER_DEFAULT_POSITION_COL = 2
internal const val PARSER_DEFAULT_DAY_COL = 3
internal const val PARSER_DEFAULT_SECTION_COL = 4
internal const val PARSER_DEFAULT_WEEKS_COL = 5
private const val MAX_PARSED_WEEK = 100

private val RE_PARSER_WHITESPACE = Regex("""\s+""")
private val RE_PARSER_HTML_CELL = Regex("""(?is)<t[dh][^>]*>(.*?)</t[dh]>""")
private val RE_PARSER_HTML_TAG = Regex("""<[^>]+>""")
private val RE_PARSER_INT_RANGE_DASH = Regex("""(\d+)\s*[-~至到]\s*(\d+)""")
private val RE_PARSER_DIGITS_CAPTURE = Regex("""(\d+)""")

private val PARSER_CN_DAYS = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7, "天" to 7)
private val PARSER_EN_DAYS = mapOf(
    "mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7
)

internal fun parseWakeUpJsonCourseList(obj: JsonObject): List<ImportCourseJsonModel> =
    obj["courses"]?.jsonArray?.map { c ->
        val co = c.jsonObject
        ImportCourseJsonModel(
            name = co["name"]?.jsonPrimitive?.content ?: "",
            teacher = co["teacher"]?.jsonPrimitive?.content ?: "",
            position = co["position"]?.jsonPrimitive?.content ?: "",
            day = co["day"]?.jsonPrimitive?.intOrNull ?: 0,
            startSection = co["startSection"]?.jsonPrimitive?.intOrNull,
            endSection = co["endSection"]?.jsonPrimitive?.intOrNull,
            weeks = co["weeks"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList(),
            color = co["color"]?.jsonPrimitive?.intOrNull,
            remark = co["remark"]?.jsonPrimitive?.content,
            credit = co["credit"]?.jsonPrimitive?.content,
            assessmentMethod = co["assessmentMethod"]?.jsonPrimitive?.content,
            isLab = co["isLab"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
        )
    }?.filter { it.name.isNotBlank() && it.day in 1..PARSER_DAYS_PER_WEEK }.orEmpty()

internal fun parseWakeUpJsonTimeSlotList(obj: JsonObject): List<TimeSlotJsonModel> =
    obj["timeSlots"]?.jsonArray?.map { t ->
        val to = t.jsonObject
        TimeSlotJsonModel(
            number = to["number"]?.jsonPrimitive?.intOrNull ?: 0,
            startTime = to["startTime"]?.jsonPrimitive?.content ?: "",
            endTime = to["endTime"]?.jsonPrimitive?.content ?: "",
            alias = to["alias"]?.jsonPrimitive?.content
        )
    }?.filter { it.number > 0 }.orEmpty()

internal fun parseCsvCourseRow(line: String, headerIndices: List<Int>): ImportCourseJsonModel? {
    val cols = splitCsvLine(line).map { it.trim() }
    val name = cols.getOrElse(if (headerIndices[0] >= 0) headerIndices[0] else 0) { "" }
    val dayStr = cols.getOrElse(if (headerIndices[3] >= 0) headerIndices[3] else PARSER_DEFAULT_DAY_COL) { "" }
    val day = parseDayValue(dayStr)
    return if (cols.size < 2 || name.isBlank() || day !in 1..PARSER_DAYS_PER_WEEK) {
        null
    } else {
        val teacher = cols.getOrElse(if (headerIndices[1] >= 0) headerIndices[1] else 1) { "" }
        val position = cols.getOrElse(
            if (headerIndices[2] >= 0) headerIndices[2] else PARSER_DEFAULT_POSITION_COL
        ) { "" }
        val sectionStr = cols.getOrElse(
            if (headerIndices[4] >= 0) headerIndices[4] else PARSER_DEFAULT_SECTION_COL
        ) { "" }
        val weeksStr = cols.getOrElse(
            if (headerIndices[5] >= 0) headerIndices[5] else PARSER_DEFAULT_WEEKS_COL
        ) { "" }
        val (startSec, endSec) = parseSectionRangeValue(sectionStr)
        val weeks = parseWeeksSimpleValue(weeksStr)
        ImportCourseJsonModel(
            name = name,
            teacher = teacher,
            position = position.ifBlank { "待定" },
            day = day,
            startSection = startSec,
            endSection = endSec,
            weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
        )
    }
}

internal fun parseHtmlTableCourseRow(row: String): ImportCourseJsonModel? {
    val cells = RE_PARSER_HTML_CELL
        .findAll(row).map { it.groupValues[1].replace(RE_PARSER_HTML_TAG, "").trim() }.toList()
    val name = cells.getOrElse(0) { "" }
    val day = parseDayValue(cells.getOrElse(PARSER_DEFAULT_DAY_COL) { "" })
    val isValidRow = cells.size >= PARSER_CSV_MIN_COLUMNS &&
        name.isNotBlank() &&
        !name.contains("课程") &&
        !name.contains("课名") &&
        day in 1..PARSER_DAYS_PER_WEEK
    return if (!isValidRow) {
        null
    } else {
        val (startSec, endSec) = parseSectionRangeValue(cells.getOrElse(PARSER_DEFAULT_SECTION_COL) { "" })
        val weeks = parseWeeksSimpleValue(cells.getOrElse(PARSER_DEFAULT_WEEKS_COL) { "" })
        ImportCourseJsonModel(
            name = name,
            teacher = cells.getOrElse(1) { "" },
            position = cells.getOrElse(PARSER_DEFAULT_POSITION_COL) { "" }.ifBlank { "待定" },
            day = day,
            startSection = startSec,
            endSection = endSec,
            weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
        )
    }
}

internal fun parsePlainTextCourseLine(line: String): ImportCourseJsonModel? {
    val cols = splitCourseTextLine(line)
    val name = cols.getOrElse(0) { "" }
    val day = parseDayValue(cols.getOrElse(PARSER_DEFAULT_DAY_COL) { "" })
    return if (cols.size < 2 || name.isBlank() || day !in 1..PARSER_DAYS_PER_WEEK) {
        null
    } else {
        val (startSec, endSec) = parseSectionRangeValue(cols.getOrElse(PARSER_DEFAULT_SECTION_COL) { "" })
        val weeks = parseWeeksSimpleValue(cols.getOrElse(PARSER_DEFAULT_WEEKS_COL) { "" })
        ImportCourseJsonModel(
            name = name,
            teacher = cols.getOrElse(1) { "" },
            position = cols.getOrElse(PARSER_DEFAULT_POSITION_COL) { "" }.ifBlank { "待定" },
            day = day,
            startSection = startSec,
            endSection = endSec,
            weeks = weeks.ifEmpty { (1..DEFAULT_WEEKS_WHEN_UNSPECIFIED).toList() }
        )
    }
}

private fun splitCourseTextLine(line: String): List<String> {
    val strong = line.split("\t", ",", "|", "，", "、", "  ").map { it.trim() }.filter { it.isNotBlank() }
    val single = line.trim().split(RE_PARSER_WHITESPACE).map { it.trim() }.filter { it.isNotBlank() }
    return if (strong.size >= PARSER_CSV_MIN_COLUMNS || single.size <= strong.size) strong else single
}

internal fun parseDayValue(s: String): Int {
    val trimmed = s.trim()
    val numeric = trimmed.toIntOrNull()?.takeIf { it in 1..PARSER_DAYS_PER_WEEK }
    val text = trimmed.replace('週', '周')
    val lower = text.lowercase()
    return numeric
        ?: PARSER_CN_DAYS.entries.firstOrNull { (k, _) ->
            text.contains("周$k") || text.contains("星期$k") || text == k
        }?.value
        ?: PARSER_EN_DAYS.entries.firstOrNull { (k, _) -> lower.contains(k) }?.value
        ?: 0
}

internal fun parseSectionRangeValue(s: String): Pair<Int?, Int?> {
    val range = if (s.isNotBlank()) RE_PARSER_INT_RANGE_DASH.find(s) else null
    val single = if (s.isNotBlank() && range == null) RE_PARSER_DIGITS_CAPTURE.find(s) else null
    val rangeStart = range?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
    val rangeEnd = range?.groupValues?.get(2)?.toIntOrNull()?.takeIf { it > 0 }
    val singleValue = single?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
    return when {
        rangeStart != null && rangeEnd != null -> minOf(rangeStart, rangeEnd) to maxOf(rangeStart, rangeEnd)
        singleValue != null -> singleValue to singleValue
        else -> null to null
    }
}

internal fun parseWeeksSimpleValue(s: String): List<Int> {
    if (s.isBlank()) return emptyList()
    val weeks = mutableSetOf<Int>()
    s.split(",", "，", "、", ";", " ").forEach { seg ->
        val trimmed = seg.trim()
        val rangeMatch = RE_PARSER_INT_RANGE_DASH.find(trimmed)
        if (rangeMatch != null) {
            val start = rangeMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..MAX_PARSED_WEEK }
            val end = rangeMatch.groupValues[2].toIntOrNull()?.takeIf { it in 1..MAX_PARSED_WEEK }
            if (start != null && end != null) {
                weeks.addAll(applyOddEvenWeekFilter((minOf(start, end)..maxOf(start, end)).toList(), trimmed))
            }
        } else {
            val singleWeek = RE_PARSER_DIGITS_CAPTURE.find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
            if (singleWeek != null && singleWeek in 1..MAX_PARSED_WEEK) {
                weeks.addAll(applyOddEvenWeekFilter(listOf(singleWeek), trimmed))
            }
        }
    }
    return weeks.sorted()
}

internal fun applyOddEvenWeekFilter(weeks: List<Int>, token: String): List<Int> = when {
    token.contains("单") -> weeks.filter { it % 2 == 1 }
    token.contains("双") -> weeks.filter { it % 2 == 0 }
    else -> weeks
}

internal fun resolveCsvHeaderIndices(header: List<String>): List<Int> {
    val dayIdx = header.indexOfFirst {
        it.contains("星期") || it.contains("礼拜") || it.contains("周几") || it.contains("day")
    }
    return listOf(
        header.indexOfFirst { it.contains("课程") || it.contains("name") || it.contains("课名") },
        header.indexOfFirst { it.contains("教师") || it.contains("teacher") || it.contains("老师") },
        header.indexOfFirst {
            it.contains("教室") || it.contains("位置") || it.contains("location") || it.contains("room")
        },
        dayIdx,
        header.indexOfFirst { it.contains("节次") || it.contains("节") || it.contains("section") },
        UniversalScheduleParser.resolveWeeksColumnIndex(header, dayIdx)
    )
}
