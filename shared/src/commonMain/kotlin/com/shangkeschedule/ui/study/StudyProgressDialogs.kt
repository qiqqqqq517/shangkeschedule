package com.shangkeschedule.ui.study

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.model.StudyCategoryProgress
import com.shangkeschedule.data.repository.ParsedCurriculum
import com.shangkeschedule.data.repository.ParsedCurriculumCourse
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.grade.formatNumber
import com.shangkeschedule.ui.theme.appColors
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.grade_cancel
import shangkeschedule.shared.generated.resources.grade_category_label
import shangkeschedule.shared.generated.resources.grade_delete
import shangkeschedule.shared.generated.resources.grade_save
import shangkeschedule.shared.generated.resources.study_category_add
import shangkeschedule.shared.generated.resources.study_category_display_label
import shangkeschedule.shared.generated.resources.study_category_display_placeholder
import shangkeschedule.shared.generated.resources.study_category_edit
import shangkeschedule.shared.generated.resources.study_category_key_label
import shangkeschedule.shared.generated.resources.study_category_key_placeholder
import shangkeschedule.shared.generated.resources.study_category_key_readonly
import shangkeschedule.shared.generated.resources.study_category_key_required
import shangkeschedule.shared.generated.resources.study_category_suggestions
import shangkeschedule.shared.generated.resources.study_curriculum_add
import shangkeschedule.shared.generated.resources.study_curriculum_credit_label
import shangkeschedule.shared.generated.resources.study_curriculum_edit
import shangkeschedule.shared.generated.resources.study_curriculum_name_label
import shangkeschedule.shared.generated.resources.study_curriculum_name_placeholder
import shangkeschedule.shared.generated.resources.study_curriculum_name_required
import shangkeschedule.shared.generated.resources.study_curriculum_paste_empty
import shangkeschedule.shared.generated.resources.study_curriculum_paste_hint
import shangkeschedule.shared.generated.resources.study_curriculum_paste_parse
import shangkeschedule.shared.generated.resources.study_curriculum_paste_placeholder
import shangkeschedule.shared.generated.resources.study_curriculum_paste_result
import shangkeschedule.shared.generated.resources.study_curriculum_paste_title
import shangkeschedule.shared.generated.resources.study_curriculum_term_label
import shangkeschedule.shared.generated.resources.study_curriculum_term_placeholder
import shangkeschedule.shared.generated.resources.study_required_courses_invalid
import shangkeschedule.shared.generated.resources.study_required_courses_label
import shangkeschedule.shared.generated.resources.study_required_courses_placeholder
import shangkeschedule.shared.generated.resources.study_required_credits_invalid
import shangkeschedule.shared.generated.resources.study_required_credits_label
import shangkeschedule.shared.generated.resources.study_required_credits_placeholder
import shangkeschedule.shared.generated.resources.study_requirement_delete
import shangkeschedule.shared.generated.resources.study_uncategorized

@Composable
internal fun StudyRequirementDialog(
    initial: StudyCategoryProgress?,
    knownCategories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (category: String, credits: Double, requiredCourses: Int?, displayName: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    val tokens = appColors()
    val isNew = initial == null
    val initialCredits = initial?.requiredCredits ?: 0.0
    var category by remember { mutableStateOf(initial?.category.orEmpty()) }
    var displayName by remember { mutableStateOf(initial?.displayName.orEmpty()) }
    var creditText by remember { mutableStateOf(if (initialCredits > 0.0) formatNumber(initialCredits) else "") }
    var courseCountText by remember {
        mutableStateOf(initial?.requiredCourses?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var categoryError by remember { mutableStateOf(false) }
    var creditError by remember { mutableStateOf(false) }
    var courseCountError by remember { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (isNew) Res.string.study_category_add else Res.string.study_category_edit
                )
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isNew) {
                    AppTextField(
                        value = category,
                        onValueChange = {
                            category = it
                            categoryError = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(Res.string.study_category_key_label),
                        placeholder = stringResource(Res.string.study_category_key_placeholder),
                        isError = categoryError
                    )
                    if (categoryError) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(Res.string.study_category_key_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.danger
                        )
                    }
                    if (knownCategories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(
                                Res.string.study_category_suggestions,
                                knownCategories.joinToString(" / ")
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                } else {
                    Text(
                        text = stringResource(
                            Res.string.study_category_key_readonly,
                            initial.category.ifBlank {
                                stringResource(Res.string.study_uncategorized)
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.study_category_display_label),
                    placeholder = stringResource(Res.string.study_category_display_placeholder)
                )
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = creditText,
                    onValueChange = {
                        creditText = it
                        creditError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.study_required_credits_label),
                    placeholder = stringResource(Res.string.study_required_credits_placeholder),
                    isError = creditError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (creditError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.study_required_credits_invalid),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.danger
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = courseCountText,
                    onValueChange = {
                        courseCountText = it
                        courseCountError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.study_required_courses_label),
                    placeholder = stringResource(Res.string.study_required_courses_placeholder),
                    isError = courseCountError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                if (courseCountError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.study_required_courses_invalid),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.danger
                    )
                }
                if (onDelete != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(Res.string.study_requirement_delete),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger,
                        modifier = Modifier.clickable(onClick = onDelete)
                    )
                }
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.grade_save),
                onConfirm = {
                    val key = category.trim()
                    val rawCredits = creditText.trim()
                    val credits = rawCredits.toDoubleOrNull()
                    val rawCourseCount = courseCountText.trim()
                    val courseCount = rawCourseCount.toIntOrNull()
                    categoryError = isNew && key.isEmpty()
                    creditError = when {
                        rawCredits.isEmpty() -> false
                        credits == null -> true
                        else -> credits < 0.0 || credits > CreditRequirement.MAX_REQUIRED_CREDITS
                    }
                    courseCountError = when {
                        rawCourseCount.isEmpty() -> false
                        courseCount == null -> true
                        else -> courseCount < 0 || courseCount > CreditRequirement.MAX_REQUIRED_COURSES
                    }
                    if (!categoryError && !creditError && !courseCountError) {
                        onConfirm(key, credits ?: 0.0, courseCount?.takeIf { it > 0 }, displayName)
                    }
                },
                dismissText = stringResource(Res.string.grade_cancel),
                onDismiss = onDismiss
            )
        }
    )
}

@Composable
internal fun CurriculumCourseDialog(
    initial: CurriculumCourse?,
    knownCategories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, category: String?, credit: Double?, term: String?) -> Unit,
    onDelete: (() -> Unit)?
) {
    val tokens = appColors()
    var name by remember { mutableStateOf(initial?.courseName.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category.orEmpty()) }
    var creditText by remember { mutableStateOf(initial?.credit?.let { formatNumber(it) }.orEmpty()) }
    var term by remember { mutableStateOf(initial?.suggestedTerm.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }
    var creditError by remember { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (initial == null) Res.string.study_curriculum_add else Res.string.study_curriculum_edit
                )
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.study_curriculum_name_label),
                    placeholder = stringResource(Res.string.study_curriculum_name_placeholder),
                    isError = nameError
                )
                if (nameError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.study_curriculum_name_required),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.danger
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = category,
                    onValueChange = { category = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.grade_category_label),
                    placeholder = stringResource(Res.string.study_category_key_placeholder)
                )
                if (knownCategories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            Res.string.study_category_suggestions,
                            knownCategories.joinToString(" / ")
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = creditText,
                    onValueChange = {
                        creditText = it
                        creditError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.study_curriculum_credit_label),
                    isError = creditError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (creditError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.study_required_credits_invalid),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.danger
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = term,
                    onValueChange = { term = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.study_curriculum_term_label),
                    placeholder = stringResource(Res.string.study_curriculum_term_placeholder)
                )
                if (onDelete != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(Res.string.grade_delete),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger,
                        modifier = Modifier.clickable(onClick = onDelete)
                    )
                }
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.grade_save),
                onConfirm = {
                    val rawCredit = creditText.trim()
                    val credit = rawCredit.toDoubleOrNull()
                    nameError = name.trim().isEmpty()
                    creditError = when {
                        rawCredit.isEmpty() -> false
                        credit == null -> true
                        else -> credit < 0.0 || credit > 30.0
                    }
                    if (!nameError && !creditError) {
                        onConfirm(
                            name.trim(),
                            category.trim().ifBlank { null },
                            credit?.takeIf { it > 0.0 },
                            term.trim().ifBlank { null }
                        )
                    }
                },
                dismissText = stringResource(Res.string.grade_cancel),
                onDismiss = onDismiss
            )
        }
    )
}

/** 粘贴导入培养方案对话框：粘贴 → 解析 → 可编辑草稿 → 导入。 */
@Composable
internal fun CurriculumPasteDialog(
    onDismiss: () -> Unit,
    onParse: (String) -> ParsedCurriculum,
    onImport: (ParsedCurriculum) -> Unit
) {
    val tokens = appColors()
    var rawText by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf(ParsedCurriculum()) }
    var parseAttempted by remember { mutableStateOf(false) }
    val draftCourses = remember { mutableStateListOf<ParsedCurriculumCourse>() }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(Res.string.study_curriculum_paste_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(Res.string.study_curriculum_paste_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                AppTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = stringResource(Res.string.study_curriculum_paste_placeholder),
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8
                )
                Spacer(modifier = Modifier.height(10.dp))
                AppDialogActions(
                    confirmText = stringResource(Res.string.study_curriculum_paste_parse),
                    onConfirm = {
                        val result = onParse(rawText)
                        parsed = result
                        draftCourses.clear()
                        draftCourses.addAll(result.courses)
                        parseAttempted = true
                    },
                    dismissText = stringResource(Res.string.grade_cancel),
                    onDismiss = onDismiss
                )

                if (!parsed.isEmpty) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(
                            Res.string.study_curriculum_paste_result,
                            parsed.requirements.size,
                            draftCourses.size
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    parsed.requirements.forEach { requirement ->
                        Text(
                            text = "${requirement.effectiveDisplayName} · " +
                                formatNumber(requirement.requiredCredits) +
                                requirement.requiredCourses?.let { " · $it" }.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    draftCourses.forEachIndexed { index, draft ->
                        CurriculumDraftRow(
                            draft = draft,
                            onChange = { updated -> draftCourses[index] = updated },
                            onRemove = { draftCourses.removeAt(index) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                } else if (parseAttempted) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(Res.string.study_curriculum_paste_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger
                    )
                }
            }
        },
        confirmButton = {
            if (!parsed.isEmpty) {
                AppDialogActions(
                    confirmText = stringResource(Res.string.grade_save),
                    onConfirm = {
                        onImport(parsed.copy(courses = draftCourses.toList()))
                    },
                    dismissText = stringResource(Res.string.grade_cancel),
                    onDismiss = onDismiss
                )
            }
        }
    )
}

@Composable
private fun CurriculumDraftRow(
    draft: ParsedCurriculumCourse,
    onChange: (ParsedCurriculumCourse) -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppTextField(
            value = draft.courseName,
            onValueChange = { onChange(draft.copy(courseName = it)) },
            modifier = Modifier.weight(1f)
        )
        AppTextField(
            value = draft.category.orEmpty(),
            onValueChange = {
                onChange(draft.copy(category = it.trim().takeIf { c -> c.isNotEmpty() }))
            },
            modifier = Modifier.width(80.dp)
        )
        AppTextField(
            value = draft.credit?.let { formatNumber(it) } ?: "",
            onValueChange = {
                onChange(draft.copy(credit = it.trim().takeIf { c -> c.isNotEmpty() }?.toDoubleOrNull()))
            },
            modifier = Modifier.width(64.dp)
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = vectorResource(Res.drawable.delete_24px),
                contentDescription = stringResource(Res.string.grade_delete),
                tint = appColors().textSecondary
            )
        }
    }
}
