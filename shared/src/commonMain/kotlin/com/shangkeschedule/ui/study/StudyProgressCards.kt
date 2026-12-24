package com.shangkeschedule.ui.study

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.ProgressIndicatorDefaults.drawStopIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.model.PendingCurriculumCourse
import com.shangkeschedule.data.model.StudyCategoryProgress
import com.shangkeschedule.data.model.StudyProgress
import com.shangkeschedule.ui.grade.formatNumber
import com.shangkeschedule.ui.settings.SectionCard
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.edit_24px
import shangkeschedule.shared.generated.resources.study_category_course_plan
import shangkeschedule.shared.generated.resources.study_category_courses
import shangkeschedule.shared.generated.resources.study_category_failed
import shangkeschedule.shared.generated.resources.study_category_missing
import shangkeschedule.shared.generated.resources.study_category_no_requirement
import shangkeschedule.shared.generated.resources.study_category_plan_unknown
import shangkeschedule.shared.generated.resources.study_category_ratio
import shangkeschedule.shared.generated.resources.study_curriculum_empty
import shangkeschedule.shared.generated.resources.study_curriculum_summary
import shangkeschedule.shared.generated.resources.study_curriculum_summary_school
import shangkeschedule.shared.generated.resources.study_metric_courses
import shangkeschedule.shared.generated.resources.study_metric_earned
import shangkeschedule.shared.generated.resources.study_metric_missing
import shangkeschedule.shared.generated.resources.study_metric_pending
import shangkeschedule.shared.generated.resources.study_metric_planned
import shangkeschedule.shared.generated.resources.study_need_requirement_hint
import shangkeschedule.shared.generated.resources.study_no_grade_hint
import shangkeschedule.shared.generated.resources.study_open_grades
import shangkeschedule.shared.generated.resources.study_overview_percent
import shangkeschedule.shared.generated.resources.study_overview_title
import shangkeschedule.shared.generated.resources.study_overview_value
import shangkeschedule.shared.generated.resources.study_pending_more
import shangkeschedule.shared.generated.resources.study_uncategorized
import shangkeschedule.shared.generated.resources.study_view_grades

/** 未修课程区最多列出的课程数。 */
private const val MAX_PENDING_PREVIEW = 30

@Composable
internal fun StudyOverviewCard(
    progress: StudyProgress,
    onOpenGrades: () -> Unit
) {
    val tokens = appColors()
    val earnedText = formatNumber(progress.totalEarnedCredits)
    val requiredText = formatNumber(progress.totalRequiredCredits)
    val percentText = "${(progress.ratio * 100f).roundToInt()}%"

    SectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = appSpacing().cardGap)
        ) {
            Text(
                text = stringResource(Res.string.study_overview_title),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = stringResource(
                        Res.string.study_overview_value,
                        earnedText,
                        requiredText
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = appType().titleWeight,
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(Res.string.study_overview_percent, percentText),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            StudyProgressBar(ratio = progress.ratio)
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StudyMetricCell(
                    modifier = Modifier.weight(1f),
                    value = earnedText,
                    label = stringResource(Res.string.study_metric_earned)
                )
                StudyMetricCell(
                    modifier = Modifier.weight(1f),
                    value = formatNumber(progress.totalMissingCredits),
                    label = stringResource(Res.string.study_metric_missing)
                )
                StudyMetricCell(
                    modifier = Modifier.weight(1f),
                    value = progress.totalCourses.toString(),
                    label = stringResource(Res.string.study_metric_courses)
                )
            }
            progress.displayTargetCourses?.let { target ->
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    StudyMetricCell(
                        modifier = Modifier.weight(1f),
                        value = target.toString(),
                        label = stringResource(Res.string.study_metric_planned)
                    )
                    StudyMetricCell(
                        modifier = Modifier.weight(1f),
                        value = progress.totalRemainingCourses.toString(),
                        label = stringResource(Res.string.study_metric_pending)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (progress.hasAnyCurriculum) {
                        stringResource(
                            Res.string.study_curriculum_summary,
                            progress.totalPlannedCourses,
                            (progress.totalPlannedCourses - progress.totalRemainingCourses)
                                .coerceAtLeast(0),
                            progress.totalRemainingCourses
                        )
                    } else {
                        stringResource(
                            Res.string.study_curriculum_summary_school,
                            target,
                            progress.totalCourses,
                            progress.totalRemainingCourses
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.primary
                )
            }
            if (!progress.hasAnyRequirement) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(Res.string.study_need_requirement_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
            if (!progress.hasAnyGrade) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(Res.string.study_no_grade_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(
                    if (progress.hasAnyGrade) Res.string.study_view_grades
                    else Res.string.study_open_grades
                ),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primary,
                modifier = Modifier.clickable(onClick = onOpenGrades)
            )
        }
    }
}

@Composable
private fun StudyMetricCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = appColors()
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary
        )
    }
}

@Composable
internal fun StudyCategoryRow(
    item: StudyCategoryProgress,
    onClick: () -> Unit
) {
    val tokens = appColors()
    val rawName = item.displayName.trim().ifBlank { item.category.trim() }
    val name = rawName.ifBlank { stringResource(Res.string.study_uncategorized) }
    val creditsLabel = if (item.hasRequirement) {
        stringResource(
            Res.string.study_category_ratio,
            formatNumber(item.earnedCredits),
            formatNumber(item.requiredCredits)
        )
    } else {
        stringResource(Res.string.study_category_no_requirement)
    }
    val details = buildList {
        if (item.hasRequirement && item.missingCredits > 0.0) {
            add(stringResource(Res.string.study_category_missing, formatNumber(item.missingCredits)))
        }
        if (item.failedCount > 0) {
            add(stringResource(Res.string.study_category_failed, item.failedCount))
        }
        val target = item.targetCourses
        when {
            target != null && target > 0 -> add(
                stringResource(
                    Res.string.study_category_course_plan,
                    target,
                    item.doneCourses,
                    item.remainingCourses
                )
            )
            item.courseCount > 0 -> add(
                stringResource(Res.string.study_category_courses, item.courseCount)
            )
            else -> add(stringResource(Res.string.study_category_plan_unknown, item.courseCount))
        }
    }.joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary
            )
            Text(
                text = creditsLabel,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = vectorResource(Res.drawable.edit_24px),
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        StudyProgressBar(ratio = item.ratio)
        if (details.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = details,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary
            )
        }
    }
}

@Composable
internal fun PendingCoursesCard(progress: StudyProgress) {
    val tokens = appColors()
    val pendingGroups = progress.categories
        .map { it to it.pendingCourseList }
        .filter { it.second.isNotEmpty() }
    val totalPending = pendingGroups.sumOf { it.second.size }

    SectionCard {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = appSpacing().cardGap)) {
            if (totalPending == 0) {
                Text(
                    text = stringResource(Res.string.study_curriculum_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                return@Column
            }
            var remaining = MAX_PENDING_PREVIEW
            pendingGroups.forEach { (category, courses) ->
                if (remaining <= 0) return@forEach
                val shown = courses.take(remaining)
                remaining -= shown.size
                Text(
                    text = category.displayName.trim()
                        .ifBlank { category.category.trim() }
                        .ifBlank { stringResource(Res.string.study_uncategorized) },
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.primary
                )
                shown.forEach { course ->
                    PendingCourseRow(course = course)
                }
            }
            if (totalPending > MAX_PENDING_PREVIEW) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.study_pending_more, MAX_PENDING_PREVIEW),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PendingCourseRow(course: PendingCurriculumCourse) {
    val tokens = appColors()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = course.courseName,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary
        )
        val meta = buildList {
            course.credit?.let { add(formatNumber(it)) }
            course.suggestedTerm?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary
            )
        }
    }
}

@Composable
internal fun CurriculumCourseRow(
    item: CurriculumCourse,
    onClick: () -> Unit
) {
    val tokens = appColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.courseName,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary
            )
            val meta = buildList {
                item.category?.takeIf { it.isNotBlank() }?.let { add(it) }
                item.credit?.let { add(formatNumber(it)) }
                item.suggestedTerm?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }
        Icon(
            imageVector = vectorResource(Res.drawable.edit_24px),
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(14.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyProgressBar(
    ratio: Float,
    modifier: Modifier = Modifier
) {
    val tokens = appColors()
    val trackColor = tokens.primary.copy(alpha = 0.15f)
    LinearProgressIndicator(
        progress = { ratio },
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = tokens.primary,
        trackColor = trackColor,
        // stop indicator 与轨道同色，避免 0% 时右侧出现纯色圆点
        drawStopIndicator = {
            drawStopIndicator(
                drawScope = this,
                stopSize = ProgressIndicatorDefaults.LinearTrackStopIndicatorSize,
                color = trackColor,
                strokeCap = ProgressIndicatorDefaults.LinearStrokeCap,
            )
        }
    )
}
