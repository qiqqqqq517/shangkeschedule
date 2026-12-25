package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.runtime.Immutable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.shangkeschedule.data.parser.EmptyClassroomRoom
import com.shangkeschedule.data.parser.formatEmptyClassroomLine
import com.shangkeschedule.data.parser.formatEmptyClassroomText
import com.shangkeschedule.tool.copyToClipboard
import com.shangkeschedule.ui.components.CourseTablePickerDialog
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.dialog_title_select_table_for_import

/**
 * WebView 页面浮层与弹窗的聚合展示状态，避免主页面 Composable 承担全部覆盖层细节。
 */
@Immutable
internal data class WebViewOverlayState(
    val loadingProgress: Float,
    val showRunningBanner: Boolean,
    val runningBannerText: String,
    val importFailedReason: String?,
    val loadErrorMessage: String?,
    val loadErrorDetail: String,
    val showCourseTablePicker: Boolean,
    val showEmptyRooms: Boolean,
    val emptyRooms: List<EmptyClassroomRoom>,
    val emptyDialogTitle: String,
    val emptyDialogHint: String,
    val emptyCapacityPattern: String,
    val emptyCopyText: String,
    val emptyCloseText: String,
    val toastEmptyCopied: String
)

/**
 * 渲染 WebView 顶部进度条、运行/失败状态条、加载错误遮罩以及选课表/空教室/原生桥接弹窗。
 */
@Composable
internal fun BoxScope.WebViewOverlaysHost(
    state: WebViewOverlayState,
    uiEvents: Flow<WebUiEvent>,
    onRetryImport: () -> Unit,
    onRetryLoad: () -> Unit,
    onDismissTablePicker: () -> Unit,
    onTableSelected: (String) -> Unit,
    onDismissEmptyRooms: () -> Unit
) {
    if (state.loadingProgress < 1.0f) {
        LinearProgressIndicator(
            progress = { state.loadingProgress },
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            color = MaterialTheme.colorScheme.primary,
            trackColor = Color.Transparent
        )
    }

    if (state.showRunningBanner) {
        WebViewRunningBanner(
            text = state.runningBannerText,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    state.importFailedReason?.let { reason ->
        WebViewImportFailedBanner(
            reason = reason,
            onRetry = onRetryImport,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    state.loadErrorMessage?.let { message ->
        WebViewLoadErrorOverlay(
            message = message,
            detail = state.loadErrorDetail,
            onRetry = onRetryLoad
        )
    }

    if (state.showCourseTablePicker) {
        CourseTablePickerDialog(
            title = stringResource(Res.string.dialog_title_select_table_for_import),
            onDismissRequest = onDismissTablePicker,
            onTableSelected = { selectedTable -> onTableSelected(selectedTable.id) }
        )
    }

    if (state.showEmptyRooms) {
        EmptyClassroomResultDialog(
            title = state.emptyDialogTitle,
            hint = state.emptyDialogHint,
            rows = state.emptyRooms.map { formatEmptyClassroomLine(it, state.emptyCapacityPattern) },
            copyText = state.emptyCopyText,
            closeText = state.emptyCloseText,
            onCopy = {
                copyToClipboard(formatEmptyClassroomText(state.emptyRooms, state.emptyCapacityPattern))
                ToastManager.show(state.toastEmptyCopied)
            },
            onDismissRequest = onDismissEmptyRooms
        )
    }

    WebDialogHost(uiEvents = uiEvents)
}
