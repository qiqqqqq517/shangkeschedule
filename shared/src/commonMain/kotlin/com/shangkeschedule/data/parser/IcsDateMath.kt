package com.shangkeschedule.data.parser

internal const val ICS_DAYS_PER_WEEK = 7
internal const val ICS_MONTHS_PER_YEAR = 12
internal const val ICS_MINUTES_PER_HOUR = 60
internal const val ICS_MINUTES_PER_DAY = 24 * ICS_MINUTES_PER_HOUR
internal const val ICS_UTC_PLUS_8_MINUTES = 8 * ICS_MINUTES_PER_HOUR
private const val ICS_YMD_LENGTH = 8
private const val ICS_TIME_MIN_AFTER_T = 5
private const val ICS_YEAR_END = 4
private const val ICS_MONTH_END = 6
private const val ICS_DAY_END = 8
private const val ICS_ZELLER_MONTH_FACTOR = 26
private const val ICS_ZELLER_MONTH_DIVISOR = 10
private const val ICS_CENTURY_YEARS = 100
private const val ICS_LEAP_CYCLE_YEARS = 4
private const val ICS_CIVIL_EPOCH_OFFSET = 719468
private const val ICS_DAYS_PER_ERA = 146097
private const val ICS_ERA_YEARS = 400
private const val ICS_ERA_NEG_OFFSET = 399
private const val ICS_DAYS_PER_4_YEARS = 1460
private const val ICS_DAYS_PER_100_YEARS = 36524
private const val ICS_DAYS_PER_YEAR = 365
private const val ICS_MONTH_MAGIC_NUM = 153
private const val ICS_MONTH_MAGIC_DEN = 5
private const val ICS_MARCH_OFFSET = 3
private const val ICS_MARCH_THRESHOLD = 10
private const val ICS_MONTH_WRAP_OFFSET = 9
private const val ICS_ISO_YEAR_WIDTH = 4
private const val ICS_ISO_DATE_PART_WIDTH = 2
private const val ICS_EPOCH_WEEKDAY_OFFSET = 3

internal fun parseIcsDay(s: String): Int {
    val dateStr = s.substringBefore('T').replace("-", "")
    if (dateStr.length < ICS_YMD_LENGTH) return 0
    return try {
        val y = dateStr.substring(0, ICS_YEAR_END).toInt()
        val m = dateStr.substring(ICS_YEAR_END, ICS_MONTH_END).toInt()
        val d = dateStr.substring(ICS_MONTH_END, ICS_DAY_END).toInt()
        val (yy, mm) = if (m <= 2) y - 1 to m + ICS_MONTHS_PER_YEAR else y to m
        val c = yy / ICS_CENTURY_YEARS
        val yy2 = yy % ICS_CENTURY_YEARS
        val rawW = (
            yy2 + yy2 / ICS_LEAP_CYCLE_YEARS + c / ICS_LEAP_CYCLE_YEARS - 2 * c +
                (ICS_ZELLER_MONTH_FACTOR * (mm + 1)) / ICS_ZELLER_MONTH_DIVISOR + d - 1
            ) % ICS_DAYS_PER_WEEK
        val w = if (rawW < 0) rawW + ICS_DAYS_PER_WEEK else rawW
        if (w == 0) ICS_DAYS_PER_WEEK else w
    } catch (_: NumberFormatException) {
        0
    }
}

internal fun parseIcsMinutes(s: String): Int {
    val tIdx = s.indexOf('T')
    if (tIdx == -1 || s.length < tIdx + ICS_TIME_MIN_AFTER_T) return -1
    return try {
        val h = s.substring(tIdx + 1, tIdx + ICS_MARCH_OFFSET).toInt()
        val min = s.substring(tIdx + ICS_MARCH_OFFSET, tIdx + ICS_TIME_MIN_AFTER_T).toInt()
        h * ICS_MINUTES_PER_HOUR + min
    } catch (_: NumberFormatException) {
        -1
    }
}

internal fun parseIcsYmdToEpochDays(dateStr: String): Int = icsDaysFromYmd(
    y = dateStr.substring(0, ICS_YEAR_END).toInt(),
    m = dateStr.substring(ICS_YEAR_END, ICS_MONTH_END).toInt(),
    d = dateStr.substring(ICS_MONTH_END, ICS_DAY_END).toInt()
)

/** 将 Gregorian 天数（1970-01-01 为 0）回退对齐到所在周的首日（1=周一..7=周日）。 */
internal fun alignToWeekStartDays(epochDays: Int, firstDayOfWeek: Int = 1): Int {
    val isoDay = ((epochDays + ICS_EPOCH_WEEKDAY_OFFSET) % ICS_DAYS_PER_WEEK + ICS_DAYS_PER_WEEK) %
        ICS_DAYS_PER_WEEK + 1
    val diff = (isoDay - firstDayOfWeek + ICS_DAYS_PER_WEEK) % ICS_DAYS_PER_WEEK
    return epochDays - diff
}

/** Gregorian 天数转 ISO 日期 yyyy-MM-dd（Howard Hinnant civil_from_days）。 */
internal fun icsIsoDateFromDays(days: Int): String {
    val z = days + ICS_CIVIL_EPOCH_OFFSET
    val era = (if (z >= 0) z else z - (ICS_DAYS_PER_ERA - 1)) / ICS_DAYS_PER_ERA
    val doe = z - era * ICS_DAYS_PER_ERA
    val yoe = (doe - doe / ICS_DAYS_PER_4_YEARS + doe / ICS_DAYS_PER_100_YEARS - doe / (ICS_DAYS_PER_ERA - 1)) /
        ICS_DAYS_PER_YEAR
    val y = yoe + era * ICS_ERA_YEARS
    val doy = doe - (ICS_DAYS_PER_YEAR * yoe + yoe / ICS_LEAP_CYCLE_YEARS - yoe / ICS_CENTURY_YEARS)
    val mp = (ICS_MONTH_MAGIC_DEN * doy + 2) / ICS_MONTH_MAGIC_NUM
    val d = doy - (ICS_MONTH_MAGIC_NUM * mp + 2) / ICS_MONTH_MAGIC_DEN + 1
    val m = mp + (if (mp < ICS_MARCH_THRESHOLD) ICS_MARCH_OFFSET else -ICS_MONTH_WRAP_OFFSET)
    val year = y + (if (m <= 2) 1 else 0)
    val yearStr = year.toString().padStart(ICS_ISO_YEAR_WIDTH, '0')
    val monthStr = m.toString().padStart(ICS_ISO_DATE_PART_WIDTH, '0')
    val dayStr = d.toString().padStart(ICS_ISO_DATE_PART_WIDTH, '0')
    return "$yearStr-$monthStr-$dayStr"
}

/** Gregorian 历法日期到 1970-01-01 的天数（Howard Hinnant days_from_civil）。 */
internal fun icsDaysFromYmd(y: Int, m: Int, d: Int): Int {
    val yy = if (m <= 2) y - 1 else y
    val era = if (yy >= 0) yy / ICS_ERA_YEARS else (yy - ICS_ERA_NEG_OFFSET) / ICS_ERA_YEARS
    val yoe = yy - era * ICS_ERA_YEARS
    val mp = if (m > 2) m - ICS_MARCH_OFFSET else m + ICS_MONTH_WRAP_OFFSET
    val doy = (ICS_MONTH_MAGIC_NUM * mp + 2) / ICS_MONTH_MAGIC_DEN + d - 1
    val doe = yoe * ICS_DAYS_PER_YEAR + yoe / ICS_LEAP_CYCLE_YEARS - yoe / ICS_CENTURY_YEARS + doy
    return era * ICS_DAYS_PER_ERA + doe - ICS_CIVIL_EPOCH_OFFSET
}
