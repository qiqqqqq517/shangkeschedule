package com.shangkeschedule.ui.grade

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
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.repository.ParsedGrade
import com.shangkeschedule.data.repository.isValidGradeScoreText
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppSwitch
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.settings.SectionDivider
import com.shangkeschedule.ui.settings.SettingItem
import com.shangkeschedule.ui.theme.AccentTone
import com.shangkeschedule.ui.theme.appColors
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.grade_add_title
import shangkeschedule.shared.generated.resources.grade_cancel
import shangkeschedule.shared.generated.resources.grade_category_label
import shangkeschedule.shared.generated.resources.grade_category_placeholder
import shangkeschedule.shared.generated.resources.grade_course_name_label
import shangkeschedule.shared.generated.resources.grade_course_name_placeholder
import shangkeschedule.shared.generated.resources.grade_credit_invalid
import shangkeschedule.shared.generated.resources.grade_credit_label
import shangkeschedule.shared.generated.resources.grade_delete
import shangkeschedule.shared.generated.resources.grade_edit_title
import shangkeschedule.shared.generated.resources.grade_name_required
import shangkeschedule.shared.generated.resources.grade_note_label
import shangkeschedule.shared.generated.resources.grade_paste_empty
import shangkeschedule.shared.generated.resources.grade_paste_hint
import shangkeschedule.shared.generated.resources.grade_paste_import_count
import shangkeschedule.shared.generated.resources.grade_paste_parse
import shangkeschedule.shared.generated.resources.grade_paste_placeholder
import shangkeschedule.shared.generated.resources.grade_paste_result
import shangkeschedule.shared.generated.resources.grade_paste_title
import shangkeschedule.shared.generated.resources.grade_retake_label
import shangkeschedule.shared.generated.resources.grade_save
import shangkeschedule.shared.generated.resources.grade_score_invalid
import shangkeschedule.shared.generated.resources.grade_score_label
import shangkeschedule.shared.generated.resources.grade_score_placeholder
import shangkeschedule.shared.generated.resources.grade_semester_label
import shangkeschedule.shared.generated.resources.grade_semester_placeholder
import shangkeschedule.shared.generated.resources.grade_semester_required

/** 编辑对话框回传的字段集合。 */
internal data class GradeFormPayload(
    val semester: String,
    val courseName: String,
    val credit: Double?,
    val scoreText: String?,
    val category: String?,
    val isRetake: Boolean,
    val note: String?
)

/**
 * 新增 / 编辑成绩对话框。
 *
 * 只有课程名必填；学期在新增时必填（否则成绩会落进「未标注学期」组，
 * 而手动录入本来就有学期信息，没填多半是漏填）。学分与成绩都做本地校验，
 * 校验不通过不发请求。
 */
@Composable
internal fun GradeEditDialog(
    initial: Grade?,
    onDismiss: () -> Unit,
    onSave: (GradeFormPayload) -> Unit,
    onDelete: ((Grade) -> Unit)? = null
) {
    val tokens = appColors()
    var semester by remember { mutableStateOf(initial?.semester ?: "") }
    var courseName by remember { mutableStateOf(initial?.courseName ?: "") }
    var credit by remember { mutableStateOf(initial?.credit?.let { formatNumber(it) } ?: "") }
    var scoreText by remember { mutableStateOf(initial?.scoreText ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "") }
    var isRetake by remember { mutableStateOf(initial?.isRetake ?: false) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var validateAttempted by remember { mutableStateOf(false) }

    val isNameMissing = validateAttempted && courseName.isBlank()
    val isSemesterMissing = validateAttempted && initial == null && semester.isBlank()
    val parsedCredit = credit.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val isCreditInvalid = credit.isNotBlank() && (parsedCredit == null || parsedCredit < 0.0 || parsedCredit > 30.0)
    val isScoreInvalid = scoreText.isNotBlank() && !isValidScoreText(scoreText)

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (initial == null) Res.string.grade_add_title else Res.string.grade_edit_title
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                AppTextField(
                    value = semester,
                    onValueChange = { semester = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.grade_semester_label),
                    placeholder = stringResource(Res.string.grade_semester_placeholder),
                    isError = isSemesterMissing
                )
                if (isSemesterMissing) {
                    FieldError(stringResource(Res.string.grade_semester_required))
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.grade_course_name_label),
                    placeholder = stringResource(Res.string.grade_course_name_placeholder),
                    isError = isNameMissing
                )
                if (isNameMissing) {
                    FieldError(stringResource(Res.string.grade_name_required))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppTextField(
                        value = credit,
                        onValueChange = { credit = it },
                        modifier = Modifier.weight(1f),
                        label = stringResource(Res.string.grade_credit_label),
                        isError = isCreditInvalid
                    )
                    AppTextField(
                        value = scoreText,
                        onValueChange = { scoreText = it },
                        modifier = Modifier.weight(1f),
                        label = stringResource(Res.string.grade_score_label),
                        placeholder = stringResource(Res.string.grade_score_placeholder),
                        isError = isScoreInvalid
                    )
                }
                if (isCreditInvalid) {
                    FieldError(stringResource(Res.string.grade_credit_invalid))
                }
                if (isScoreInvalid) {
                    FieldError(stringResource(Res.string.grade_score_invalid))
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = category,
                    onValueChange = { category = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.grade_category_label),
                    placeholder = stringResource(Res.string.grade_category_placeholder)
                )
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.grade_note_label)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.grade_retake_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                    AppSwitch(checked = isRetake, onCheckedChange = { isRetake = it })
                }
                // 编辑态提供删除入口（删除前仍有二次确认）
                if (initial != null && onDelete != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionDivider()
                    SettingItem(
                        title = stringResource(Res.string.grade_delete),
                        leadingIcon = vectorResource(Res.drawable.delete_24px),
                        accent = AccentTone.DANGER,
                        onClick = { onDelete(initial) }
                    )
                }
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.grade_save),
                onConfirm = {
                    val isSemesterMissing = initial == null && semester.isBlank()
                    val hasInvalidInput = isCreditInvalid || isScoreInvalid
                    if (courseName.isBlank() || isSemesterMissing || hasInvalidInput) {
                        validateAttempted = true
                    } else {
                        onSave(
                            GradeFormPayload(
                                semester = semester.trim(),
                                courseName = courseName.trim(),
                                credit = parsedCredit,
                                scoreText = scoreText.trim().ifBlank { null },
                                category = category.trim().ifBlank { null },
                                isRetake = isRetake,
                                note = note.trim().ifBlank { null }
                            )
                        )
                    }
                },
                dismissText = stringResource(Res.string.grade_cancel),
                onDismiss = onDismiss
            )
        }
    )
}

/**
 * 粘贴导入对话框：粘贴文本 → 本地解析 → **可编辑草稿列表** → 确认导入。
 *
 * 解析只是启发式（教务页面复制出来的文本格式五花八门），所以草稿的课程名 / 学分 / 成绩
 * 都能就地改；确认前不会写库。
 */
@Composable
internal fun GradePasteDialog(
    onDismiss: () -> Unit,
    onParse: (String) -> List<ParsedGrade>,
    onImport: (String, List<ParsedGrade>) -> Unit
) {
    val tokens = appColors()
    var rawText by remember { mutableStateOf("") }
    var semester by remember { mutableStateOf("") }
    val drafts = remember { mutableStateListOf<ParsedGrade>() }
    var parseAttempted by remember { mutableStateOf(false) }
    // 学期是导入的必填项：仓库层遇到空学期会整批丢弃，必须在这里拦下来
    var semesterError by remember { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(Res.string.grade_paste_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(Res.string.grade_paste_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                AppTextField(
                    value = semester,
                    onValueChange = {
                        semester = it
                        if (it.isNotBlank()) semesterError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = stringResource(Res.string.grade_semester_label),
                    placeholder = stringResource(Res.string.grade_semester_placeholder)
                )
                if (semesterError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.grade_semester_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AppTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = stringResource(Res.string.grade_paste_placeholder),
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8
                )
                Spacer(modifier = Modifier.height(10.dp))
                AppDialogActions(
                    confirmText = stringResource(Res.string.grade_paste_parse),
                    onConfirm = {
                        drafts.clear()
                        drafts.addAll(onParse(rawText))
                        parseAttempted = true
                    },
                    dismissText = stringResource(Res.string.grade_cancel),
                    onDismiss = onDismiss
                )

                if (drafts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(Res.string.grade_paste_result),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    drafts.forEachIndexed { index, draft ->
                        DraftRow(
                            draft = draft,
                            onChange = { updated -> drafts[index] = updated },
                            onRemove = { drafts.removeAt(index) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                } else if (parseAttempted) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(Res.string.grade_paste_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.danger
                    )
                }
            }
        },
        confirmButton = {
            if (drafts.isNotEmpty()) {
                AppDialogActions(
                    confirmText = stringResource(Res.string.grade_paste_import_count, drafts.size),
                    onConfirm = {
                        if (semester.isBlank()) {
                            semesterError = true
                        } else {
                            onImport(semester.trim(), drafts.toList())
                        }
                    },
                    dismissText = stringResource(Res.string.grade_cancel),
                    onDismiss = onDismiss
                )
            }
        }
    )
}

/** 粘贴导入预览里的一行草稿（课程名 / 学分 / 成绩三格都可编辑）。 */
@Composable
private fun DraftRow(
    draft: ParsedGrade,
    onChange: (ParsedGrade) -> Unit,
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
            value = draft.credit?.let { formatNumber(it) } ?: "",
            onValueChange = {
                onChange(draft.copy(credit = it.trim().takeIf { c -> c.isNotEmpty() }?.toDoubleOrNull()))
            },
            modifier = Modifier.width(64.dp)
        )
        AppTextField(
            value = draft.scoreText,
            onValueChange = { onChange(draft.copy(scoreText = it)) },
            modifier = Modifier.width(72.dp)
        )
        // 课程性质（v4.75.0）：粘贴解析会顺手认出来，认错可在此就地改。
        // 这一格是「学业情况按类别统计」的数据来源，留空就落进「未分类」。
        AppTextField(
            value = draft.category.orEmpty(),
            onValueChange = { onChange(draft.copy(category = it.trim().takeIf { c -> c.isNotEmpty() })) },
            modifier = Modifier.width(72.dp)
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

/** 字段级错误文案（danger 小字）。 */
@Composable
private fun FieldError(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = appColors().danger,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/**
 * 成绩文本是否合法：百分制数字（0–100）或已知的等级词。
 * 与仓库层的解析口径保持一致（`GradeRepository.scoreValueOf` / `pointFromLevel`）。
 */
private fun isValidScoreText(text: String): Boolean = isValidGradeScoreText(text)
