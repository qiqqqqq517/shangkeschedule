package com.shangkeschedule.data.parser

import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseErrorCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseFormatCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseResult
import com.shangkeschedule.tool.AppLog

/**
 * ICS 日历课表解析器（自 `UniversalScheduleParser` 拆分）。
 *
 * 支持 RFC 5545 折行展开、VALARM 跳过、单遍转义还原、RRULE COUNT/UNTIL 计算与绝对日期映射。
 */
internal object IcsScheduleParser {
    private val RE_ICS_DESC_SECTIONS = Regex("第\\s*(\\d+)\\s*[-~至]\\s*(\\d+)\\s*节")
    /**
     * ICS SUMMARY 末尾的教师线索（P2-10）。
     * 只用于 DESCRIPTION 未给出教师时的兜底，**不参与课名切分**。
     */
    private val RE_ICS_TEACHER_HINT = Regex("""[\s\-]+([^\s\-@（(]{2,10})\s*$""")
    private val RE_WHITESPACE = Regex("\\s+")
    private val RE_RRULE_INTERVAL = Regex("INTERVAL=(\\d+)")
    private val RE_RRULE_COUNT = Regex("COUNT=(\\d+)")
    private val RE_RRULE_UNTIL = Regex("UNTIL=(\\d{8})T(\\d{6})Z?")

    fun parseIcs(content: String): ParseResult {
        return try {
            val events = parseIcsEvents(content)
            if (events.isEmpty()) return ParseResult.Error("ICS中未找到有效课程事件", ParseErrorCode.ICS_NO_EVENTS)

            // 基准日期对齐到最早事件所在周的周一（避免跨周边界把下周一算进第一周）
            val baseDate = events.mapNotNull { ev ->
                ev["DTSTART"]?.substringBefore('T')?.replace("-", "")?.takeIf { it.length == 8 }
            }.minOrNull()
            val baseDays = if (baseDate != null) {
                val rawBase = icsDaysFromYmd(baseDate.substring(0, 4).toInt(), baseDate.substring(4, 6).toInt(), baseDate.substring(6, 8).toInt())
                alignToWeekStartDays(rawBase, firstDayOfWeek = 1)
            } else 0
            val hasBase = baseDate != null

            val courses = events.mapNotNull { ev ->
                val summary = ev["SUMMARY"] ?: return@mapNotNull null
                val startStr = ev["DTSTART"] ?: return@mapNotNull null
                val endStr = ev["DTEND"] ?: return@mapNotNull null

                val summaryClean = icsUnescape(summary)
                // P2-10：课程名不得因空格 / 连字符被截断，只在无歧义分隔符（@、（、(）处切分。
                val explicitIdx = summaryClean.indexOfFirst { it == '@' || it == '（' || it == '(' }
                val name = if (explicitIdx > 0) summaryClean.substring(0, explicitIdx).trim()
                else summaryClean.trim()
                val teacherHint = if (explicitIdx <= 0) {
                    val m = RE_ICS_TEACHER_HINT.find(summaryClean.trim())
                    m?.groupValues?.getOrNull(1)?.trim() ?: ""
                } else ""

                // DESCRIPTION（WakeUp 导出格式：第1行节次、第2行地点、第3行教师）
                val desc = icsUnescape(ev["DESCRIPTION"] ?: "")
                val descLines = desc.lines().map { it.trim() }.filter { it.isNotBlank() }
                val descSections = RE_ICS_DESC_SECTIONS.find(desc)

                val day = parseIcsDay(startStr)

                var startSection: Int? = null
                var endSection: Int? = null
                if (descSections != null) {
                    startSection = descSections.groupValues[1].toIntOrNull()
                    endSection = descSections.groupValues[2].toIntOrNull()
                }
                if (startSection == null || endSection == null) {
                    val startMinutes = parseIcsMinutes(startStr)
                    val endMinutes = parseIcsMinutes(endStr)
                    startSection = if (startMinutes >= 0) ((startMinutes - 8 * 60) / 55) + 1 else null
                    endSection = if (endMinutes >= 0) ((endMinutes - 8 * 60) / 55) + 1 else null
                }

                var position = if (descLines.size >= 2) descLines[1] else ""
                var teacher = if (descLines.size >= 3) descLines[2] else ""
                if (position.isBlank()) {
                    val loc = icsUnescape(ev["LOCATION"] ?: "")
                    val lp = loc.trim().split(RE_WHITESPACE).filter { it.isNotBlank() }
                    if (lp.size >= 2) {
                        position = lp.dropLast(1).joinToString(" ")
                        if (teacher.isBlank()) teacher = lp.last()
                    } else {
                        position = loc.trim()
                    }
                }
                if (teacher.isBlank()) teacher = teacherHint

                val (weeks, eventDates) = parseIcsWeeksAndDates(ev["RRULE"], startStr, hasBase, baseDays)

                ImportCourseJsonModel(
                    name = name,
                    teacher = teacher,
                    position = position.ifBlank { "待定" },
                    day = day,
                    startSection = startSection,
                    endSection = endSection,
                    weeks = weeks.ifEmpty { listOf(1) },
                    remark = ev["DESCRIPTION"],
                    eventDates = eventDates.takeIf { it.isNotEmpty() }
                )
            }.filter { it.name.isNotBlank() && it.day in 1..7 }

            if (courses.isEmpty()) return ParseResult.Error("ICS中未找到有效课程事件", ParseErrorCode.ICS_NO_EVENTS)

            ParseResult.Success(CourseTableImportModel(courses = courses), "ICS日历", ParseFormatCode.ICS_CALENDAR)
        } catch (e: Exception) {
            AppLog.e(SCHEDULE_PARSER_TAG, "ICS解析失败", e)
            ParseResult.Error("ICS解析失败", ParseErrorCode.ICS_FAILED)
        }
    }

    /** RFC 5545 折行（folding）展开。 */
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

    /** 解析 VEVENT，跳过 VALARM 子块（避免 VALARM 的 DESCRIPTION 等字段覆盖 VEVENT 字段） */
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

    /**
     * ICS 转义还原（N13：单遍扫描，避免 `\\n` 被误解码为换行）。
     */
    private fun icsUnescape(s: String): String {
        if (!s.contains('\\')) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i == s.length - 1) {
                sb.append(c)
                i++
                continue
            }
            when (val next = s[i + 1]) {
                'n', 'N' -> { sb.append('\n'); i += 2 }
                ',' -> { sb.append(','); i += 2 }
                ';' -> { sb.append(';'); i += 2 }
                '\\' -> { sb.append('\\'); i += 2 }
                else -> { sb.append(c).append(next); i += 2 }
            }
        }
        return sb.toString()
    }

    private fun parseIcsDay(s: String): Int {
        val dateStr = s.substringBefore('T').replace("-", "")
        if (dateStr.length < 8) return 0
        return try {
            val y = dateStr.substring(0, 4).toInt()
            val m = dateStr.substring(4, 6).toInt()
            val d = dateStr.substring(6, 8).toInt()
            val (yy, mm) = if (m <= 2) y - 1 to m + 12 else y to m
            val c = yy / 100
            val yy2 = yy % 100
            var w = (yy2 + yy2 / 4 + c / 4 - 2 * c + (26 * (mm + 1)) / 10 + d - 1) % 7
            if (w < 0) w += 7
            if (w == 0) 7 else w
        } catch (_: Exception) { 0 }
    }

    private fun parseIcsMinutes(s: String): Int {
        val tIdx = s.indexOf('T')
        if (tIdx == -1 || s.length < tIdx + 5) return -1
        return try {
            val h = s.substring(tIdx + 1, tIdx + 3).toInt()
            val min = s.substring(tIdx + 3, tIdx + 5).toInt()
            h * 60 + min
        } catch (_: Exception) { -1 }
    }

    /** ICS 周次与绝对日期计算。 */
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
        val startEpochDays = if (dateStr.length == 8) {
            icsDaysFromYmd(dateStr.substring(0, 4).toInt(), dateStr.substring(4, 6).toInt(), dateStr.substring(6, 8).toInt())
        } else null
        val startWeek = if (hasBase && startEpochDays != null) {
            ((startEpochDays - baseDays) / 7) + 1
        } else 1

        if (count != null && count > 0) {
            val weeks = (0 until count).map { startWeek + it * interval }
            val dates = if (startEpochDays != null) {
                (0 until count).map { icsIsoDateFromDays(startEpochDays + it * interval * 7) }
            } else emptyList()
            return weeks to dates
        }

        val untilM = RE_RRULE_UNTIL.find(rr)?.groupValues
        if (untilM != null && hasBase) {
            val ud = icsDaysFromYmd(untilM[1].substring(0, 4).toInt(), untilM[1].substring(4, 6).toInt(), untilM[1].substring(6, 8).toInt())
            val uh = untilM[2].substring(0, 2).toIntOrNull() ?: 0
            val um = untilM[2].substring(2, 4).toIntOrNull() ?: 0
            val utcDays = if (uh * 60 + um + 8 * 60 >= 24 * 60) ud + 1 else ud
            val lastInstanceDays = utcDays - 1
            if (startEpochDays != null && lastInstanceDays >= startEpochDays) {
                val dates = mutableListOf<String>()
                val weeks = mutableListOf<Int>()
                var d = startEpochDays
                while (d <= lastInstanceDays) {
                    dates += icsIsoDateFromDays(d)
                    weeks += ((d - baseDays) / 7) + 1
                    d += interval * 7
                }
                return weeks to dates
            }
            val endWeek = ((lastInstanceDays - baseDays) / 7) + 1
            if (endWeek >= startWeek) {
                return (startWeek..endWeek step interval).toList() to emptyList()
            }
        }

        val singleDate = if (startEpochDays != null) listOf(icsIsoDateFromDays(startEpochDays)) else emptyList()
        return listOf(startWeek) to singleDate
    }

    /** 将 Gregorian 天数（1970-01-01 为 0）回退对齐到所在周的首日（1=周一..7=周日）。 */
    private fun alignToWeekStartDays(epochDays: Int, firstDayOfWeek: Int = 1): Int {
        val isoDay = ((epochDays + 3) % 7 + 7) % 7 + 1
        val diff = (isoDay - firstDayOfWeek + 7) % 7
        return epochDays - diff
    }

    /** Gregorian 天数转 ISO 日期 yyyy-MM-dd（Howard Hinnant civil_from_days）。 */
    private fun icsIsoDateFromDays(days: Int): String {
        val z = days + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + (if (mp < 10) 3 else -9)
        val year = y + (if (m <= 2) 1 else 0)
        return "${year.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    }

    /** Gregorian 历法日期到 1970-01-01 的天数（Howard Hinnant days_from_civil） */
    private fun icsDaysFromYmd(y: Int, m: Int, d: Int): Int {
        var yy = y
        if (m <= 2) yy -= 1
        val era = if (yy >= 0) yy / 400 else (yy - 399) / 400
        val yoe = yy - era * 400
        val mp = if (m > 2) m - 3 else m + 9
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }
}
