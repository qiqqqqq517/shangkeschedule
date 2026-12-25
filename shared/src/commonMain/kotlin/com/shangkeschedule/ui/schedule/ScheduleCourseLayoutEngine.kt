package com.shangkeschedule.ui.schedule

import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import kotlinx.datetime.LocalTime

private const val GRID_ORIGIN = 1.0f
private const val DEFAULT_FALLBACK_HOUR = 8
private const val HOURS_PER_DAY = 24
private const val MINUTES_PER_HOUR = 60
private const val SECONDS_PER_HOUR = 3600
private const val MIN_SECTION_BLOCK_HEIGHT = 0.3f
private const val COERCE_MARGIN = 0.1f
private const val OVERLAP_EPSILON = 0.01f
private const val TWO_DIGIT_THRESHOLD = 10

/**
 * 周课表课程排版与坐标换算纯计算引擎（自 `WeeklyScheduleViewModel` 拆分）。
 * 无 ViewModel / Repository / Flow 依赖。
 */
internal object ScheduleCourseLayoutEngine {
    /** 将任意 [LocalTime] 转化为网格上的 Float 纵坐标。 */
    fun timeToGridScale(
        time: LocalTime,
        parsedSlots: List<ParsedTimeSlot>,
        mode: ScheduleModeProto
    ): Float = when (mode) {
        ScheduleModeProto.TIME_24H_MODE -> {
            val currentMinutes = time.hour * MINUTES_PER_HOUR + time.minute
            GRID_ORIGIN + currentMinutes.toFloat() / MINUTES_PER_HOUR.toFloat()
        }
        ScheduleModeProto.SECTION_MODE -> sectionTimeToGridScale(time, parsedSlots)
    }

    /** 反向坐标时间换算器。 */
    fun gridScaleToTime(
        gridSection: Float,
        parsedSlots: List<ParsedTimeSlot>,
        mode: ScheduleModeProto
    ): LocalTime = when (mode) {
        ScheduleModeProto.TIME_24H_MODE -> {
            val totalMinutes = (gridSection * MINUTES_PER_HOUR.toFloat())
                .toInt()
                .coerceIn(0, HOURS_PER_DAY * MINUTES_PER_HOUR - 1)
            LocalTime(totalMinutes / MINUTES_PER_HOUR, totalMinutes % MINUTES_PER_HOUR)
        }
        ScheduleModeProto.SECTION_MODE -> sectionGridScaleToTime(gridSection, parsedSlots)
    }

    /** 展平排版调度引擎入口。 */
    fun mergeCourses(
        courses: List<CourseWithWeeks>,
        timeSlots: List<TimeSlot>,
        currentWeek: Int,
        mode: ScheduleModeProto = ScheduleModeProto.SECTION_MODE,
        timeSlotsByTable: Map<String, List<TimeSlot>> = emptyMap(),
        gridTableId: String? = null,
        showTimeRanges: Boolean = false
    ): List<MergedCourseBlock> {
        if (timeSlots.isEmpty() && mode == ScheduleModeProto.SECTION_MODE) return emptyList()

        val parsedSlots = timeSlots.sortedParsedTimeSlots()
        val parsedSlotsByTable = timeSlotsByTable.mapValues { (_, slots) -> slots.sortedParsedTimeSlots() }
        return buildMergedBlocks(
            courses = courses,
            parsedSlots = parsedSlots,
            parsedSlotsByTable = parsedSlotsByTable,
            gridTableId = gridTableId,
            currentWeek = currentWeek,
            mode = mode,
            showTimeRanges = showTimeRanges
        )
    }
}

private fun sectionTimeToGridScale(time: LocalTime, parsedSlots: List<ParsedTimeSlot>): Float {
    val maxSectionScale = ((parsedSlots.maxOfOrNull { it.slot.number } ?: 0) + 1).toFloat()
    val firstSlotStart = parsedSlots.firstOrNull()?.startTime
    val lastSlotEnd = parsedSlots.lastOrNull()?.endTime
    return when {
        firstSlotStart == null || lastSlotEnd == null || time < firstSlotStart -> GRID_ORIGIN
        time >= lastSlotEnd -> maxSectionScale
        else -> {
            val currentSlot = parsedSlots.find { time in it.startTime..it.endTime }
            if (currentSlot != null) {
                val duration = (currentSlot.endTime.toSecondOfDay() - currentSlot.startTime.toSecondOfDay()) /
                    MINUTES_PER_HOUR
                val safeDuration = duration.coerceAtLeast(1)
                val elapsedMinutes = (time.toSecondOfDay() - currentSlot.startTime.toSecondOfDay()) /
                    MINUTES_PER_HOUR
                currentSlot.slot.number.toFloat() + elapsedMinutes.toFloat() / safeDuration
            } else {
                parsedSlots.find { it.startTime > time }?.slot?.number?.toFloat() ?: maxSectionScale
            }
        }
    }
}

private fun sectionGridScaleToTime(gridSection: Float, parsedSlots: List<ParsedTimeSlot>): LocalTime {
    if (parsedSlots.isEmpty()) return LocalTime(DEFAULT_FALLBACK_HOUR, 0)

    val targetScale = gridSection + GRID_ORIGIN
    val integerPart = targetScale.toInt()
    val fraction = targetScale - integerPart
    val matchedSlot = parsedSlots.find { it.slot.number == integerPart }
    return if (matchedSlot != null) {
        val totalDuration = (matchedSlot.endTime.toSecondOfDay() - matchedSlot.startTime.toSecondOfDay()) /
            MINUTES_PER_HOUR
        val addedMinutes = (fraction * totalDuration).toInt()
        val totalSeconds = matchedSlot.startTime.toSecondOfDay() + addedMinutes * MINUTES_PER_HOUR
        LocalTime(
            (totalSeconds / SECONDS_PER_HOUR) % HOURS_PER_DAY,
            (totalSeconds % SECONDS_PER_HOUR) / MINUTES_PER_HOUR
        )
    } else if (integerPart < parsedSlots.first().slot.number) {
        parsedSlots.first().startTime
    } else {
        parsedSlots.last().endTime
    }
}

private fun buildMergedBlocks(
    courses: List<CourseWithWeeks>,
    parsedSlots: List<ParsedTimeSlot>,
    parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>,
    gridTableId: String?,
    currentWeek: Int,
    mode: ScheduleModeProto,
    showTimeRanges: Boolean
): List<MergedCourseBlock> {
    val maxSection = if (mode == ScheduleModeProto.TIME_24H_MODE) {
        HOURS_PER_DAY.toFloat()
    } else {
        (parsedSlots.maxOfOrNull { it.slot.number } ?: 0).toFloat()
    }
    val limit = maxSection + GRID_ORIGIN
    val minSafeHeight = if (mode == ScheduleModeProto.TIME_24H_MODE) 0.0f else MIN_SECTION_BLOCK_HEIGHT

    val normalizedList = courses.mapNotNull { cw ->
        normalizeCourse(cw, parsedSlots, parsedSlotsByTable, mode, limit, minSafeHeight)
    }

    val result = mutableListOf<MergedCourseBlock>()
    normalizedList.groupBy { it.raw.course.day }.forEach { (day, dailyCourses) ->
        if (dailyCourses.isEmpty()) return@forEach

        val filteredCourses = filterNonActiveCourseOverlaps(dailyCourses, currentWeek)

        // 本人课程优先排序，确保时间重叠时本人占左列、情侣课程占右列
        val sorted = filteredCourses.sortedWith(
            compareBy<NormalizedCourse> { it.raw.course.courseTableId != gridTableId }
                .thenBy { it.start }
                .thenByDescending { it.end - it.start }
        )

        val clusters = buildOverlappingClusters(sorted)
        for (cluster in clusters) {
            result.addAll(
                buildClusterBlocks(
                    day, cluster, mode, maxSection, currentWeek,
                    gridTableId, parsedSlots, parsedSlotsByTable, showTimeRanges
                )
            )
        }
    }
    return result
}

private fun resolveCourseTimeRange(
    cw: CourseWithWeeks,
    fallbackSlots: List<ParsedTimeSlot>,
    parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>
): Pair<LocalTime, LocalTime>? = runCatching {
    val c = cw.course
    val ownSlots = parsedSlotsByTable[c.courseTableId] ?: fallbackSlots
    if (c.isCustomTime) {
        val start = c.customStartTime?.let(LocalTime::parse)
        val end = c.customEndTime?.let(LocalTime::parse)
        if (start != null && end != null) start to end else null
    } else {
        val startSlot = ownSlots.find { it.slot.number == c.startSection }
        val endSlot = ownSlots.find { it.slot.number == c.endSection }
        if (startSlot != null && endSlot != null) startSlot.startTime to endSlot.endTime else null
    }
}.getOrNull()

private fun normalizeCourse(
    cw: CourseWithWeeks,
    parsedSlots: List<ParsedTimeSlot>,
    parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>,
    mode: ScheduleModeProto,
    limit: Float,
    minSafeHeight: Float
): NormalizedCourse? = resolveCourseTimeRange(cw, parsedSlots, parsedSlotsByTable)?.let { (sTime, eTime) ->
    val s = ScheduleCourseLayoutEngine.timeToGridScale(sTime, parsedSlots, mode)
    val e = ScheduleCourseLayoutEngine.timeToGridScale(eTime, parsedSlots, mode)

    var finalStart = s
    var finalEnd = e
    if (finalStart >= limit) {
        finalEnd = limit
        finalStart = limit - minSafeHeight
    } else if (finalEnd <= GRID_ORIGIN) {
        finalStart = GRID_ORIGIN
        finalEnd = GRID_ORIGIN + minSafeHeight
    }

    if (finalEnd - finalStart < minSafeHeight) {
        if (finalEnd + minSafeHeight <= limit) {
            finalEnd = finalStart + minSafeHeight
        } else {
            finalStart = finalEnd - minSafeHeight
        }
    }

    NormalizedCourse(
        raw = cw,
        start = finalStart.coerceIn(GRID_ORIGIN, limit - COERCE_MARGIN),
        end = finalEnd.coerceIn(GRID_ORIGIN + COERCE_MARGIN, limit)
    )
}

/** 过滤掉与当前周活跃课程或已保留课程在时间上重叠的非本周课程（幽灵块）。 */
private fun filterNonActiveCourseOverlaps(
    dailyCourses: List<NormalizedCourse>,
    currentWeek: Int
): List<NormalizedCourse> {
    fun isActiveInWeek(c: NormalizedCourse): Boolean =
        c.raw.weeks.any { it.weekNumber == currentWeek }

    fun timeOverlaps(a: NormalizedCourse, b: NormalizedCourse): Boolean =
        a.start < b.end - OVERLAP_EPSILON && a.end > b.start + OVERLAP_EPSILON

    val actives = dailyCourses.filter(::isActiveInWeek)
    val ghosts = dailyCourses.filterNot(::isActiveInWeek).sortedBy { it.start }

    val result = actives.toMutableList()
    val kept = actives.toMutableList()
    for (ghost in ghosts) {
        if (kept.none { timeOverlaps(ghost, it) }) {
            kept.add(ghost)
            result.add(ghost)
        }
    }
    return result
}

private fun buildOverlappingClusters(sorted: List<NormalizedCourse>): List<List<NormalizedCourse>> {
    fun weeksOverlap(a: CourseWithWeeks, b: CourseWithWeeks): Boolean {
        val bWeeks = b.weeks.map { it.weekNumber }.toSet()
        return a.weeks.any { it.weekNumber in bWeeks }
    }

    val clusters = mutableListOf<MutableList<NormalizedCourse>>()

    for (item in sorted) {
        val overlappingClusters = clusters.filter { cluster ->
            cluster.any { existing ->
                item.start < existing.end - OVERLAP_EPSILON &&
                    item.end > existing.start + OVERLAP_EPSILON &&
                    weeksOverlap(item.raw, existing.raw)
            }
        }
        if (overlappingClusters.isEmpty()) {
            clusters.add(mutableListOf(item))
        } else {
            val mergedCluster = overlappingClusters.first()
            mergedCluster.add(item)
            for (i in 1 until overlappingClusters.size) {
                mergedCluster.addAll(overlappingClusters[i])
                clusters.remove(overlappingClusters[i])
            }
        }
    }
    return clusters
}

private fun buildClusterBlocks(
    day: Int,
    cluster: List<NormalizedCourse>,
    mode: ScheduleModeProto,
    maxSection: Float,
    currentWeek: Int,
    gridTableId: String?,
    parsedGridSlots: List<ParsedTimeSlot>,
    parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>,
    showTimeRanges: Boolean
): List<MergedCourseBlock> {
    val columnEnds = mutableListOf<Float>()
    val itemToColumnIndex = mutableMapOf<NormalizedCourse, Int>()

    for (item in cluster) {
        var assignedIndex = -1
        for (i in columnEnds.indices) {
            if (columnEnds[i] <= item.start + OVERLAP_EPSILON) {
                assignedIndex = i
                columnEnds[i] = item.end
                break
            }
        }
        if (assignedIndex == -1) {
            columnEnds.add(item.end)
            assignedIndex = columnEnds.size - 1
        }
        itemToColumnIndex[item] = assignedIndex
    }

    val totalSubColumns = columnEnds.size
    return cluster.map { item ->
        val cw = item.raw
        val isCurrentWeekActive = cw.weeks.any { it.weekNumber == currentWeek }
        val myColumnIndex = itemToColumnIndex[item] ?: 0
        MergedCourseBlock(
            day = day,
            startSection = (item.start - GRID_ORIGIN).coerceIn(0f, maxSection),
            endSection = (item.end - GRID_ORIGIN).coerceIn(0f, maxSection),
            courses = listOf(cw),
            needsProportionalRendering = (mode == ScheduleModeProto.TIME_24H_MODE) || cw.course.isCustomTime,
            isVisualDemoted = !isCurrentWeekActive,
            nonActiveRanges = listOf(myColumnIndex.toFloat() to totalSubColumns.toFloat()),
            isForeignTable = gridTableId != null && cw.course.courseTableId != gridTableId,
            displayTimeRange = if (showTimeRanges) {
                formatCourseTimeRange(cw, parsedGridSlots, parsedSlotsByTable)
            } else {
                null
            }
        )
    }
}

/** 课程起止时间文本（如 "8:00-9:50"），按所属课表作息解析。 */
private fun formatCourseTimeRange(
    cw: CourseWithWeeks,
    parsedGridSlots: List<ParsedTimeSlot>,
    parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>
): String? = resolveCourseTimeRange(cw, parsedGridSlots, parsedSlotsByTable)?.let { (start, end) ->
    "${start.trimLeadingZero()}-${end.trimLeadingZero()}"
}

private fun LocalTime.trimLeadingZero(): String = buildString {
    if (hour > 0) append(hour) else append("0")
    append(':')
    if (minute < TWO_DIGIT_THRESHOLD) append('0')
    append(minute)
}
