package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseErrorCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseFormatCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseResult
import com.shangkeschedule.tool.AppLog

private const val DEFAULT_CLASS_START_MINUTES = 8 * ICS_MINUTES_PER_HOUR
private const val FALLBACK_SECTION_DURATION_MIN = 55
private const val ICS_DESC_LOCATION_LINE_MIN = 2
private const val ICS_DESC_TEACHER_LINE_MIN = 3
private const val ICS_DATE_DIGITS_LEN = 8

private val RE_ICS_DESC_SECTIONS = Regex("""第\s*(\d+)\s*[-~至]\s*(\d+)\s*节""")
private val RE_ICS_TEACHER_HINT = Regex("""[\s\-]+([^\s\-@（(]{2,10})\s*$""")
private val RE_ICS_WHITESPACE = Regex("""\s+""")
private val RE_RRULE_INTERVAL = Regex("""INTERVAL=(\d+)""")
private val RE_RRULE_COUNT = Regex("""COUNT=(\d+)""")
private val RE_RRULE_UNTIL = Regex("""UNTIL=(\d{8})T(\d{6})Z?""")

/**
 * ICS 日历课表解析器（自 `UniversalScheduleParser` 拆分）。
 *
 * 支持 RFC 5545 折行展开、VALARM 跳过、单遍转义还原、RRULE COUNT/UNTIL 计算与绝对日期映射。
 */
internal object IcsScheduleParser {

    fun parseIcs(content: String): ParseResult = try {
        val events = parseIcsEvents(content)
        val baseDate = events.mapNotNull { ev ->
            ev["DTSTART"]?.substringBefore('T')?.replace("-", "")?.takeIf { it.length == ICS_DATE_DIGITS_LEN }
        }.minOrNull()
        val baseDays = baseDate?.let { alignToWeekStartDays(parseIcsYmdToEpochDays(it), firstDayOfWeek = 1) } ?: 0
        val courses = events
            .mapNotNull { ev -> buildCourseFromIcsEvent(ev, baseDate != null, baseDays) }
            .filter { it.name.isNotBlank() && it.day in 1..ICS_DAYS_PER_WEEK }

        if (courses.isEmpty()) {
            ParseResult.Error("ICS中未找到有效课程事件", ParseErrorCode.ICS_NO_EVENTS)
        } else {
            ParseResult.Success(CourseTableImportModel(courses = courses), "ICS日历", ParseFormatCode.ICS_CALENDAR)
        }
    } catch (e: Exception) {
        AppLog.e(SCHEDULE_PARSER_TAG, "ICS解析失败", e)
        ParseResult.Error("ICS解析失败", ParseErrorCode.ICS_FAILED)
    }

    private fun unfoldIcsLines(content: String): List<String> {
        val raw = content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = mutableListOf<String>()
        for (line in raw) {
            val isContinuation = line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t')
            if (isContinuation && out.isNotEmpty()) {
                out[out.size - 1] = out[out.size - 1] + line.substring(1)
            } else {
                out.add(line)
            }
        }
        return out
    }

    private fun parseIcsEvents(content: String): List<Map<String, String>> {
        val events = mutableListOf<Map<String, String>>()
        val lines = unfoldIcsLines(content)
        var i = 0
        while (i < lines.size) {
            if (lines[i].trim() == "BEGIN:VEVENT") {
                val (event, nextIndex) = readSingleVEvent(lines, i + 1)
                events.add(event)
                i = nextIndex
            }
            i++
        }
        return events
    }

    private fun readSingleVEvent(lines: List<String>, startIndex: Int): Pair<Map<String, String>, Int> {
        val event = mutableMapOf<String, String>()
        var i = startIndex
        while (i < lines.size && lines[i].trim() != "END:VEVENT") {
            if (lines[i].trim() == "BEGIN:VALARM") {
                i = skipVAlarmBlock(lines, i + 1)
                continue
            }
            val colonIdx = lines[i].indexOf(':')
            if (colonIdx > 0) {
                val key = lines[i].substring(0, colonIdx).substringBefore(';').trim()
                val value = lines[i].substring(colonIdx + 1).trim()
                event[key] = value
            }
            i++
        }
        return event to i
    }

    private fun skipVAlarmBlock(lines: List<String>, startIndex: Int): Int {
        var i = startIndex
        while (i < lines.size && lines[i].trim() != "END:VALARM") i++
        return if (i < lines.size) i + 1 else lines.size
    }
}

private fun buildCourseFromIcsEvent(
    ev: Map<String, String>,
    hasBase: Boolean,
    baseDays: Int
): ImportCourseJsonModel? {
    val summary = ev["SUMMARY"]
    val startStr = ev["DTSTART"]
    val endStr = ev["DTEND"]
    return if (summary == null || startStr == null || endStr == null) {
        null
    } else {
        val (name, teacherHint) = parseSummaryNameAndTeacher(icsUnescape(summary))
        val desc = icsUnescape(ev["DESCRIPTION"] ?: "")
        val descLines = desc.lines().map { it.trim() }.filter { it.isNotBlank() }
        val (startSection, endSection) = parseEventSections(desc, startStr, endStr)
        val (position, teacher) = parseEventLocationAndTeacher(descLines, ev["LOCATION"], teacherHint)
        val (weeks, eventDates) = parseIcsWeeksAndDates(ev["RRULE"], startStr, hasBase, baseDays)
        ImportCourseJsonModel(
            name = name,
            teacher = teacher,
            position = position.ifBlank { "待定" },
            day = parseIcsDay(startStr),
            startSection = startSection,
            endSection = endSection,
            weeks = weeks.ifEmpty { listOf(1) },
            remark = ev["DESCRIPTION"],
            eventDates = eventDates.takeIf { it.isNotEmpty() }
        )
    }
}

private fun parseSummaryNameAndTeacher(summaryClean: String): Pair<String, String> {
    // P2-10：课程名不得因空格 / 连字符被截断，只在无歧义分隔符（@、（、(）处切分。
    val explicitIdx = summaryClean.indexOfFirst { it == '@' || it == '（' || it == '(' }
    return if (explicitIdx > 0) {
        summaryClean.substring(0, explicitIdx).trim() to ""
    } else {
        val trimmed = summaryClean.trim()
        val hint = RE_ICS_TEACHER_HINT.find(trimmed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        trimmed to hint
    }
}

private fun parseEventSections(desc: String, startStr: String, endStr: String): Pair<Int?, Int?> {
    val descSections = RE_ICS_DESC_SECTIONS.find(desc)
    val parsedStart = descSections?.groupValues?.get(1)?.toIntOrNull()
    val parsedEnd = descSections?.groupValues?.get(2)?.toIntOrNull()
    val hasValidDescSections = parsedStart != null && parsedEnd != null && minOf(parsedStart, parsedEnd) >= 1
    return if (hasValidDescSections) {
        minOf(parsedStart, parsedEnd) to maxOf(parsedStart, parsedEnd)
    } else {
        val startMinutes = parseIcsMinutes(startStr)
        val endMinutes = parseIcsMinutes(endStr)
        val startSec = if (startMinutes >= 0) {
            (((startMinutes - DEFAULT_CLASS_START_MINUTES) / FALLBACK_SECTION_DURATION_MIN) + 1).coerceAtLeast(1)
        } else {
            null
        }
        val endSec = if (endMinutes >= 0) {
            val rawEnd = (((endMinutes - DEFAULT_CLASS_START_MINUTES) / FALLBACK_SECTION_DURATION_MIN) + 1)
                .coerceAtLeast(1)
            if (startSec != null) rawEnd.coerceAtLeast(startSec) else rawEnd
        } else {
            null
        }
        startSec to endSec
    }
}

private fun parseEventLocationAndTeacher(
    descLines: List<String>,
    rawLocation: String?,
    teacherHint: String
): Pair<String, String> {
    var position = if (descLines.size >= ICS_DESC_LOCATION_LINE_MIN) descLines[1] else ""
    var teacher = if (descLines.size >= ICS_DESC_TEACHER_LINE_MIN) descLines[2] else ""
    if (position.isBlank()) {
        val loc = icsUnescape(rawLocation ?: "").trim()
        val lp = loc.split(RE_ICS_WHITESPACE).filter { it.isNotBlank() }
        if (lp.size >= ICS_DESC_LOCATION_LINE_MIN) {
            position = lp.dropLast(1).joinToString(" ")
            if (teacher.isBlank()) teacher = lp.last()
        } else {
            position = loc
        }
    }
    return position to teacher.ifBlank { teacherHint }
}

/** ICS 转义还原（N13：单遍扫描，避免 `\\n` 被误解码为换行）。 */
private fun icsUnescape(s: String): String {
    if (!s.contains('\\')) return s
    val sb = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c != '\\' || i == s.length - 1) {
            sb.append(c)
            i++
        } else {
            when (val next = s[i + 1]) {
                'n', 'N' -> sb.append('\n')
                ',' -> sb.append(',')
                ';' -> sb.append(';')
                '\\' -> sb.append('\\')
                else -> sb.append(c).append(next)
            }
            i += 2
        }
    }
    return sb.toString()
}

private fun parseIcsWeeksAndDates(
    rrule: String?,
    startStr: String,
    hasBase: Boolean,
    baseDays: Int
): Pair<List<Int>, List<String>> {
    val rr = rrule ?: ""
    val interval = RE_RRULE_INTERVAL.find(rr)?.groupValues?.get(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val count = RE_RRULE_COUNT.find(rr)?.groupValues?.get(1)?.toIntOrNull()
    val dateStr = startStr.substringBefore('T').replace("-", "")
    val startEpochDays = if (dateStr.length == ICS_DATE_DIGITS_LEN) parseIcsYmdToEpochDays(dateStr) else null
    val startWeek = if (hasBase && startEpochDays != null) {
        ((startEpochDays - baseDays) / ICS_DAYS_PER_WEEK) + 1
    } else {
        1
    }
    val untilGroups = if (hasBase) RE_RRULE_UNTIL.find(rr)?.groupValues else null

    return when {
        count != null && count > 0 -> {
            val weeks = (0 until count).map { startWeek + it * interval }
            val dates = startEpochDays?.let { start ->
                (0 until count).map { icsIsoDateFromDays(start + it * interval * ICS_DAYS_PER_WEEK) }
            }.orEmpty()
            weeks to dates
        }
        untilGroups != null -> expandUntilRecurrence(untilGroups, startEpochDays, startWeek, baseDays, interval)
        else -> listOf(startWeek) to startEpochDays?.let { listOf(icsIsoDateFromDays(it)) }.orEmpty()
    }
}

private fun expandUntilRecurrence(
    untilGroups: List<String>,
    startEpochDays: Int?,
    startWeek: Int,
    baseDays: Int,
    interval: Int
): Pair<List<Int>, List<String>> {
    val ud = parseIcsYmdToEpochDays(untilGroups[1])
    val uh = untilGroups[2].substring(0, 2).toIntOrNull() ?: 0
    val um = untilGroups[2].substring(2, 4).toIntOrNull() ?: 0
    val utcDays = if (uh * ICS_MINUTES_PER_HOUR + um + ICS_UTC_PLUS_8_MINUTES >= ICS_MINUTES_PER_DAY) ud + 1 else ud
    val lastInstanceDays = utcDays - 1
    return if (startEpochDays != null && lastInstanceDays >= startEpochDays) {
        val dates = mutableListOf<String>()
        val weeks = mutableListOf<Int>()
        var d = startEpochDays
        while (d <= lastInstanceDays) {
            dates += icsIsoDateFromDays(d)
            weeks += ((d - baseDays) / ICS_DAYS_PER_WEEK) + 1
            d += interval * ICS_DAYS_PER_WEEK
        }
        weeks to dates
    } else {
        val endWeek = ((lastInstanceDays - baseDays) / ICS_DAYS_PER_WEEK) + 1
        val weeks = if (endWeek >= startWeek) (startWeek..endWeek step interval).toList() else listOf(startWeek)
        weeks to emptyList()
    }
}
