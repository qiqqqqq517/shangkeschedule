package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.parser.EmptyClassroomRoom
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appType
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 「识别本页成绩」脚本回传的成绩条目（字段名与注入脚本 JSON 键一一对应）。
 */
@Serializable
internal data class ScannedGrade(
    val courseName: String = "",
    val credit: Double? = null,
    val scoreText: String = "",
    val semester: String? = null,
    val category: String? = null,
    val gradePoint: Double? = null
)

private val scannedPayloadJson = Json { ignoreUnknownKeys = true }

/** 解析注入脚本回传的 `Base64(JSON)` 成绩列表；失败一律返回空列表。 */
@OptIn(ExperimentalEncodingApi::class)
internal fun decodeScannedGrades(raw: String?): List<ScannedGrade> {
    val base64 = raw?.trim()?.trim('"')?.trim().orEmpty()
    if (base64.isEmpty()) return emptyList()
    return try {
        scannedPayloadJson.decodeFromString<List<ScannedGrade>>(Base64.decode(base64).decodeToString())
    } catch (_: Exception) {
        emptyList()
    }
}

/** 解析注入脚本回传的 `Base64(JSON)` 空教室列表；失败一律返回空列表。 */
@OptIn(ExperimentalEncodingApi::class)
internal fun decodeEmptyClassrooms(raw: String?): List<EmptyClassroomRoom> {
    val base64 = raw?.trim()?.trim('"')?.trim().orEmpty()
    if (base64.isEmpty()) return emptyList()
    return try {
        scannedPayloadJson.decodeFromString<List<EmptyClassroomRoom>>(
            Base64.decode(base64).decodeToString()
        )
    } catch (_: Exception) {
        emptyList()
    }
}

/** 解析学业情况钩子回传的 `Base64(JSON)` 培养方案学分要求；失败返回 null。 */
@OptIn(ExperimentalEncodingApi::class)
internal fun decodeScannedStudy(raw: String?): ScannedStudyPayload? {
    val base64 = raw?.trim()?.trim('"')?.trim().orEmpty()
    if (base64.isEmpty()) return null
    return try {
        scannedPayloadJson.decodeFromString<ScannedStudyPayload>(
            Base64.decode(base64).decodeToString()
        )
    } catch (_: Exception) {
        null
    }
}

/** 空教室识别结果弹窗：列表展示 + 一键复制全部。 */
@Composable
internal fun EmptyClassroomResultDialog(
    title: String,
    hint: String,
    rows: List<String>,
    copyText: String,
    closeText: String,
    onCopy: () -> Unit,
    onDismissRequest: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            Column {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = appType().body),
                    color = appColors().textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rows) { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = appType().body),
                            color = appColors().textPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = copyText,
                onConfirm = onCopy,
                dismissText = closeText,
                onDismiss = onDismissRequest
            )
        }
    )
}
