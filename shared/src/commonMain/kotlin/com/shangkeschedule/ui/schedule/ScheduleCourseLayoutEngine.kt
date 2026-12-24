package com.shangkeschedule.ui.schedule

import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import kotlinx.datetime.LocalTime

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
    ): Float {
        return when (mode) {
            ScheduleModeProto.TIME_24H_MODE -> {
                val currentMinutes = time.hour * 60 + time.minute
                val hourOffset = currentMinutes.toFloat() / 60f
                1.0f + hourOffset
            }
            ScheduleModeProto.SECTION_MODE -> {
                if (parsedSlots.isEmpty()) return 1.0f

                val firstSlotStart = parsedSlots.first().startTime
                val lastSlotEnd = parsedSlots.last().endTime

                if (time < firstSlotStart) return 1.0f
                if (time >= lastSlotEnd) return ((parsedSlots.maxOfOrNull { it.slot.number } ?: 0) + 1).toFloat()

                val currentSlot = parsedSlots.find {
                    time in it.startTime..it.endTime
                }

                if (currentSlot != null) {
                    val sTime = currentSlot.startTime
                    val eTime = currentSlot.endTime
                    val duration = (eTime.toSecondOfDay() - sTime.toSecondOfDay()) / 60
                    val safeDuration = if (duration <= 0) 1 else duration
                    val elapsedMinutes = (time.toSecondOfDay() - sTime.toSecondOfDay()) / 60
                    return currentSlot.slot.number.toFloat() + (elapsedMinutes.toFloat() / safeDuration)
                }

                val nextSlot = parsedSlots.find { it.startTime > time }
                nextSlot?.slot?.number?.toFloat() ?: ((parsedSlots.maxOfOrNull { it.slot.number } ?: 0) + 1).toFloat()
            }
        }
    }

    /** 反向坐标时间换算器。 */
    fun gridScaleToTime(
        gridSection: Float,
        parsedSlots: List<ParsedTimeSlot>,
        mode: ScheduleModeProto
    ): LocalTime {
        return when (mode) {
            ScheduleModeProto.TIME_24H_MODE -> {
                val totalMinutes = (gridSection * 60f).toInt().coerceIn(0, 24 * 60 - 1)
                val hour = totalMinutes / 60
                val minute = totalMinutes % 60
                LocalTime(hour, minute)
            }
            ScheduleModeProto.SECTION_MODE -> {
                if (parsedSlots.isEmpty()) return LocalTime(8, 0)

                val targetScale = gridSection + 1.0f
                val integerPart = targetScale.toInt()
                val fraction = targetScale - integerPart

                val matchedSlot = parsedSlots.find { it.slot.number == integerPart }
                if (matchedSlot != null) {
                    val sTime = matchedSlot.startTime
                    val eTime = matchedSlot.endTime
                    val totalDuration = (eTime.toSecondOfDay() - sTime.toSecondOfDay()) / 60
                    val addedMinutes = (fraction * totalDuration).toInt()
                    val totalSeconds = sTime.toSecondOfDay() + addedMinutes * 60
                    val finalHour = (totalSeconds / 3600) % 24
                    val finalMinute = (totalSeconds % 3600) / 60
                    LocalTime(finalHour, finalMinute)
                } else {
                    if (integerPart < parsedSlots.first().slot.number) {
                        parsedSlots.first().startTime
                    } else {
                        parsedSlots.last().endTime
                    }
                }
            }
        }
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
        return buildMergedBlocks(courses, parsedSlots, parsedSlotsByTable, gridTableId, currentWeek, mode, showTimeRanges)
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
        val maxSection = if (mode == ScheduleModeProto.TIME_24H_MODE) 24f else (parsedSlots.maxOfOrNull { it.slot.number } ?: 0).toFloat()
        val limit = maxSection + 1.0f
        val minSafeHeight = if (mode == ScheduleModeProto.TIME_24H_MODE) 0.0f else 0.3f

        val normalizedList = normalizeCourses(courses, parsedSlots, parsedSlotsByTable, mode, limit, minSafeHeight)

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

    private fun normalizeCourses(
        courses: List<CourseWithWeeks>,
        parsedSlots: List<ParsedTimeSlot>,
        parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>,
        mode: ScheduleModeProto,
        limit: Float,
        minSafeHeight: Float
    ): List<NormalizedCourse> {
        val normalizedList = mutableListOf<NormalizedCourse>()
        for (cw in courses) {
            normalizeCourse(cw, parsedSlots, parsedSlotsByTable, mode, limit, minSafeHeight)?.let {
                normalizedList.add(it)
            }
        }
        return normalizedList
    }

    private fun normalizeCourse(
        cw: CourseWithWeeks,
        parsedSlots: List<ParsedTimeSlot>,
        parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>,
        mode: ScheduleModeProto,
        limit: Float,
        minSafeHeight: Float
    ): NormalizedCourse? {
        return try {
            val c = cw.course
            val ownSlots = parsedSlotsByTable[c.courseTableId] ?: parsedSlots

            val (sTime, eTime) = if (c.isCustomTime) {
                LocalTime.parse(c.customStartTime ?: return null) to
                    LocalTime.parse(c.customEndTime ?: return null)
            } else {
                val startSlot = ownSlots.find { it.slot.number == c.startSection } ?: return null
                val endSlot = ownSlots.find { it.slot.number == c.endSection } ?: return null
                startSlot.startTime to endSlot.endTime
            }

            val s = timeToGridScale(sTime, parsedSlots, mode)
            val e = timeToGridScale(eTime, parsedSlots, mode)

            var finalStart = s
            var finalEnd = e
            if (finalStart >= limit) {
                finalEnd = limit
                finalStart = limit - minSafeHeight
            } else if (finalEnd <= 1.0f) {
                finalStart = 1.0f
                finalEnd = 1.0f + minSafeHeight
            }

            if (finalEnd - finalStart < minSafeHeight) {
                if (finalEnd + minSafeHeight <= limit) {
                    finalEnd = finalStart + minSafeHeight
                } else {
                    finalStart = finalEnd - minSafeHeight
                }
            }

            NormalizedCourse(cw, finalStart.coerceIn(1.0f, limit - 0.1f), finalEnd.coerceIn(1.0f + 0.1f, limit))
        } catch (_: Exception) {
            null
        }
    }

    /** 过滤掉与当前周活跃课程或已保留课程在时间上重叠的非本周课程（幽灵块）。 */
    private fun filterNonActiveCourseOverlaps(
        dailyCourses: List<NormalizedCourse>,
        currentWeek: Int
    ): List<NormalizedCourse> {
        fun isActiveInWeek(c: NormalizedCourse): Boolean =
            c.raw.weeks.any { it.weekNumber == currentWeek }

        fun timeOverlaps(a: NormalizedCourse, b: NormalizedCourse): Boolean =
            a.start < b.end - 0.01f && a.end > b.start + 0.01f

        val actives = dailyCourses.filter { isActiveInWeek(it) }
        val ghosts = dailyCourses.filter { !isActiveInWeek(it) }.sortedBy { it.start }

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
        val clusters = mutableListOf<MutableList<NormalizedCourse>>()

        for (item in sorted) {
            val overlappingClusters = clusters.filter { cluster ->
                cluster.any { existing ->
                    item.start < existing.end - 0.01f && item.end > existing.start + 0.01f &&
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
                if (columnEnds[i] <= item.start + 0.01f) {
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
        val blocks = mutableListOf<MergedCourseBlock>()

        for (item in cluster) {
            val cw = item.raw
            val isCurrentWeekActive = cw.weeks.any { it.weekNumber == currentWeek }
            val myColumnIndex = itemToColumnIndex[item] ?: 0

            blocks.add(
                MergedCourseBlock(
                    day = day,
                    startSection = (item.start - 1f).coerceIn(0f, maxSection),
                    endSection = (item.end - 1f).coerceIn(0f, maxSection),
                    courses = listOf(cw),
                    needsProportionalRendering = (mode == ScheduleModeProto.TIME_24H_MODE) || cw.course.isCustomTime,
                    isVisualDemoted = !isCurrentWeekActive,
                    nonActiveRanges = listOf(myColumnIndex.toFloat() to totalSubColumns.toFloat()),
                    isForeignTable = gridTableId != null && cw.course.courseTableId != gridTableId,
                    displayTimeRange = if (showTimeRanges) {
                        formatCourseTimeRange(cw, parsedGridSlots, parsedSlotsByTable)
                    } else null
                )
            )
        }
        return blocks
    }

    /** 课程起止时间文本（如 "8:00-9:50"），按所属课表作息解析。 */
    private fun formatCourseTimeRange(
        cw: CourseWithWeeks,
        parsedGridSlots: List<ParsedTimeSlot>,
        parsedSlotsByTable: Map<String, List<ParsedTimeSlot>>
    ): String? {
        return try {
            val c = cw.course
            val ownSlots = parsedSlotsByTable[c.courseTableId] ?: parsedGridSlots
            val (start, end) = if (c.isCustomTime) {
                LocalTime.parse(c.customStartTime ?: return null) to
                    LocalTime.parse(c.customEndTime ?: return null)
            } else {
                val startSlot = ownSlots.find { it.slot.number == c.startSection } ?: return null
                val endSlot = ownSlots.find { it.slot.number == c.endSection } ?: return null
                startSlot.startTime to endSlot.endTime
            }
            "${start.trimLeadingZero()}-${end.trimLeadingZero()}"
        } catch (_: Exception) {
            null
        }
    }

    private fun LocalTime.trimLeadingZero(): String = buildString {
        if (hour > 0) append(hour) else append("0")
        append(':')
        if (minute < 10) append('0')
        append(minute)
    }

    private fun weeksOverlap(a: CourseWithWeeks, b: CourseWithWeeks): Boolean {
        val bWeeks = b.weeks.map { it.weekNumber }.toSet()
        return a.weeks.any { it.weekNumber in bWeeks }
    }
}
