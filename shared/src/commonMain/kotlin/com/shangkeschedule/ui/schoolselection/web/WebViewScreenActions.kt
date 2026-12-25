package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.SoftwareKeyboardController
import com.shangkeschedule.Destination
import com.shangkeschedule.WebPagePurpose
import com.shangkeschedule.data.parser.EmptyClassroomRoom
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.grade_import_success
import shangkeschedule.shared.generated.resources.grade_semester_unknown
import shangkeschedule.shared.generated.resources.study_import_success
import shangkeschedule.shared.generated.resources.study_import_success_with_courses
import shangkeschedule.shared.generated.resources.study_import_success_with_grades

internal suspend fun deliverScannedGrades(
    base64Json: String,
    viewModel: WebViewModel,
    gradeForStudy: SecondaryScanContinuation,
    strings: WebViewScreenStrings,
    onFallbackGeneric: (String) -> Unit,
    onChainStudyThenFinish: (() -> Unit) -> Unit,
    onFinishToGrades: () -> Unit
) {
    val forStudy = gradeForStudy.active
    val scanned = decodeScannedGrades(base64Json)
    if (scanned.isEmpty()) {
        if (forStudy) {
            ToastManager.show(strings.toastStudyGradeNone)
            gradeForStudy.finishIfActive()
        } else {
            onFallbackGeneric("钩子返回空")
        }
        return
    }
    val saved = runSuspendCatching {
        viewModel.commitScannedGrades(scanned, getString(Res.string.grade_semester_unknown))
    }.onFailure { AppLog.e("WebViewScreen", "写入扫描成绩失败", it) }.isSuccess
    when {
        !saved -> if (!gradeForStudy.finishIfActive()) ToastManager.show(strings.toastGradeNoResult)
        forStudy -> {
            ToastManager.show(getString(Res.string.study_import_success_with_grades, scanned.size))
            gradeForStudy.finishIfActive()
        }
        else -> {
            ToastManager.show(getString(Res.string.grade_import_success, scanned.size))
            onChainStudyThenFinish(onFinishToGrades)
        }
    }
}

internal suspend fun deliverScannedStudy(
    base64Json: String,
    viewModel: WebViewModel,
    studyForGrade: SecondaryScanContinuation,
    strings: WebViewScreenStrings,
    onChainGradeThenFinish: (() -> Unit) -> Unit,
    onFinishToStudy: () -> Unit
) {
    val forGrade = studyForGrade.active
    val nonEmptyPayload = decodeScannedStudy(base64Json)
        ?.takeIf { it.requirements.isNotEmpty() || it.courses.isNotEmpty() }
    val coursesCount = if (nonEmptyPayload == null) {
        null
    } else {
        runSuspendCatching { viewModel.commitScannedStudy(nonEmptyPayload) }
            .onFailure { AppLog.e("WebViewScreen", "写入扫描学业数据失败", it) }
            .getOrNull()
    }
    when {
        coursesCount == null || nonEmptyPayload == null -> {
            if (!studyForGrade.finishIfActive()) ToastManager.show(strings.toastStudyNoResult)
        }
        forGrade -> studyForGrade.finishIfActive()
        else -> {
            val message = if (coursesCount == 0) {
                getString(Res.string.study_import_success, nonEmptyPayload.requirements.size)
            } else {
                getString(
                    Res.string.study_import_success_with_courses,
                    nonEmptyPayload.requirements.size,
                    coursesCount
                )
            }
            ToastManager.show(message)
            onChainGradeThenFinish(onFinishToStudy)
        }
    }
}

internal fun launchGenericGradeScan(
    fallbackReason: String?,
    webViewController: WebViewController,
    coroutineScope: CoroutineScope,
    viewModel: WebViewModel,
    toastGradeNoResult: String,
    onScanFinished: () -> Unit,
    onSucceeded: () -> Unit
) {
    if (fallbackReason != null) {
        AppLog.w("WebViewScreen", "成绩钩子不可用（$fallbackReason），回落通用脚本")
    }
    webViewController.evaluateJavascript(JS_SCAN_GRADES) { result ->
        coroutineScope.launch {
            onScanFinished()
            val scanned = decodeScannedGrades(result)
            val saved = if (scanned.isNotEmpty()) {
                runSuspendCatching {
                    viewModel.commitScannedGrades(scanned, getString(Res.string.grade_semester_unknown))
                }.onFailure { AppLog.e("WebViewScreen", "写入通用扫描成绩失败", it) }.isSuccess
            } else {
                false
            }
            if (saved) {
                ToastManager.show(getString(Res.string.grade_import_success, scanned.size))
                onSucceeded()
            } else {
                ToastManager.show(toastGradeNoResult)
            }
        }
    }
}

internal fun launchCourseAdapterImport(
    assetJsPath: String?,
    viewModel: WebViewModel,
    coroutineScope: CoroutineScope,
    strings: WebViewScreenStrings,
    onReady: (String) -> Unit
) {
    val jsPath = assetJsPath ?: run {
        ToastManager.show(strings.toastNoManualImport)
        return
    }
    val jsFilePath = viewModel.filesDir / "repo" / "schools" / "resources" / jsPath
    coroutineScope.launch {
        val readOutcome = withContext(Dispatchers.IO) {
            if (!viewModel.fileSystem.exists(jsFilePath)) {
                Result.failure(NoSuchElementException(jsFilePath.toString()))
            } else {
                runSuspendCatching { viewModel.fileSystem.read(jsFilePath) { readUtf8() } }
            }
        }
        readOutcome.fold(
            onSuccess = onReady,
            onFailure = { error ->
                val msg = if (error is NoSuchElementException) {
                    strings.toastImportNotFoundFmt.replace("%s", jsFilePath.toString())
                } else {
                    strings.toastLoadImportFailedFmt.replace("%s", error.message ?: "")
                }
                ToastManager.show(msg)
            }
        )
    }
}

internal data class WebViewHostUiState(
    val mode: String,
    val assetJsPath: String?,
    val initialUrl: String?,
    val currentUrl: String,
    val inputUrl: String,
    val pageTitle: String,
    val loadingProgress: Float,
    val expanded: Boolean,
    val isDesktopMode: Boolean,
    val isEditingUrl: Boolean,
    val isDeveloperModeEnabled: Boolean,
    val isDevToolsEnabled: Boolean,
    val importRunState: ImportRunState,
    val gradeScanRunning: Boolean,
    val emptyScanRunning: Boolean,
    val studyScanRunning: Boolean,
    val loadErrorMessage: String?,
    val showCourseTablePicker: Boolean,
    val showEmptyRooms: Boolean,
    val emptyRooms: List<EmptyClassroomRoom>
)

internal class WebViewHostCallbacks(
    val onNavigate: (Destination) -> Unit,
    val onBackClick: () -> Unit,
    val onInputUrlChange: (String) -> Unit,
    val onCurrentUrlChange: (String) -> Unit,
    val onPageTitleChange: (String) -> Unit,
    val onProgressChange: (Float) -> Unit,
    val onExpandedChange: (Boolean) -> Unit,
    val onIsDesktopModeChange: (Boolean) -> Unit,
    val onIsEditingUrlChange: (Boolean) -> Unit,
    val onIsDevToolsEnabledChange: (Boolean) -> Unit,
    val onLoadErrorMessageChange: (String?) -> Unit,
    val onPageLoaded: () -> Unit,
    val onBeginImport: () -> Unit,
    val onRetryImport: () -> Unit,
    val onStartGradeScan: () -> Unit,
    val onStartEmptyClassroomScan: () -> Unit,
    val onStartStudyScan: () -> Unit,
    val onDismissTablePicker: () -> Unit,
    val onTableSelected: (String) -> Unit,
    val onDismissEmptyRooms: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WebViewScaffoldHost(
    uiState: WebViewHostUiState,
    strings: WebViewScreenStrings,
    webViewController: WebViewController,
    bridgeHandler: WebBridgeHandler,
    uiEventsFlow: Flow<WebUiEvent>,
    keyboardController: SoftwareKeyboardController?,
    callbacks: WebViewHostCallbacks
) {
    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            WebViewTopBarHost(
                uiState = uiState,
                strings = strings,
                webViewController = webViewController,
                keyboardController = keyboardController,
                callbacks = callbacks
            )
        },
        bottomBar = {
            WebViewBottomBarHost(
                uiState = uiState,
                strings = strings,
                webViewController = webViewController,
                callbacks = callbacks
            )
        }
    ) { paddingValues ->
        WebViewContentHost(
            modifier = Modifier.padding(paddingValues).fillMaxSize(),
            uiState = uiState,
            strings = strings,
            webViewController = webViewController,
            bridgeHandler = bridgeHandler,
            uiEventsFlow = uiEventsFlow,
            callbacks = callbacks
        )
    }
}

@Composable
private fun WebViewTopBarHost(
    uiState: WebViewHostUiState,
    strings: WebViewScreenStrings,
    webViewController: WebViewController,
    keyboardController: SoftwareKeyboardController?,
    callbacks: WebViewHostCallbacks
) {
    WebViewTopBar(
        pageTitle = uiState.pageTitle,
        inputUrl = uiState.inputUrl,
        isEditingUrl = uiState.isEditingUrl,
        expanded = uiState.expanded,
        isDesktopMode = uiState.isDesktopMode,
        isDeveloperModeEnabled = uiState.isDeveloperModeEnabled,
        isDevToolsEnabled = uiState.isDevToolsEnabled,
        onInputUrlChange = callbacks.onInputUrlChange,
        onBackClick = callbacks.onBackClick,
        onSearch = { query ->
            normalizeWebUrl(query)?.let { formattedUrl ->
                keyboardController?.hide()
                callbacks.onCurrentUrlChange(formattedUrl)
                callbacks.onIsEditingUrlChange(false)
                callbacks.onPageTitleChange(strings.titleLoading)
                callbacks.onLoadErrorMessageChange(null)
            }
        },
        onEnterEditUrl = {
            callbacks.onIsEditingUrlChange(true)
            val preset = (uiState.initialUrl ?: "").takeIf { it.isNotBlank() && it != "about:blank" }
            val rawUrl = webViewController.currentUrl
            val resolved = preset ?: if (rawUrl.isBlank() || rawUrl == "about:blank") "" else rawUrl
            callbacks.onInputUrlChange(resolved)
            keyboardController?.show()
        },
        onExpandedChange = callbacks.onExpandedChange,
        onRefresh = { webViewController.reload() },
        onUseCurrentUrl = {
            val rawUrl = webViewController.currentUrl
            val nextUrl = if (rawUrl.isBlank() || rawUrl == "about:blank") uiState.inputUrl else rawUrl
            callbacks.onInputUrlChange(nextUrl)
            callbacks.onIsEditingUrlChange(true)
            keyboardController?.show()
        },
        onToggleDesktopMode = {
            val realUrl = webViewController.currentUrl
            if (realUrl.isNotBlank() && realUrl != "about:blank") {
                callbacks.onCurrentUrlChange(realUrl)
            }
            val nextDesktop = !uiState.isDesktopMode
            callbacks.onIsDesktopModeChange(nextDesktop)
            ToastManager.show(
                if (nextDesktop) strings.toastSwitchedToDesktop else strings.toastSwitchedToPhone
            )
        },
        onToggleDevTools = {
            val nextDevTools = !uiState.isDevToolsEnabled
            callbacks.onIsDevToolsEnabledChange(nextDevTools)
            webViewController.setDevToolsEnabled(nextDevTools)
            ToastManager.show(
                if (nextDevTools) strings.toastDevToolsEnabled else strings.toastDevToolsDisabled
            )
        }
    )
}

@Composable
private fun WebViewBottomBarHost(
    uiState: WebViewHostUiState,
    strings: WebViewScreenStrings,
    webViewController: WebViewController,
    callbacks: WebViewHostCallbacks
) {
    WebViewBottomBar(
        isCourseMode = uiState.mode == WebPagePurpose.COURSE,
        isGradeMode = uiState.mode == WebPagePurpose.GRADE,
        isEmptyClassroomMode = uiState.mode == WebPagePurpose.EMPTY_CLASSROOM,
        isStudyMode = uiState.mode == WebPagePurpose.STUDY,
        canExecuteImport = uiState.assetJsPath != null && uiState.importRunState !is ImportRunState.Running,
        gradeScanRunning = uiState.gradeScanRunning,
        emptyScanRunning = uiState.emptyScanRunning,
        studyScanRunning = uiState.studyScanRunning,
        onExecuteImport = callbacks.onBeginImport,
        onNavigateToTimetable = {
            webViewController.evaluateJavascript(JS_NAVIGATE_TO_TIMETABLE) { result ->
                when (result?.trim('"')) {
                    "found" -> ToastManager.show(strings.toastNavigatingToTimetable)
                    "notfound" -> ToastManager.show(strings.toastTimetableEntryNotFound)
                    else -> Unit
                }
            }
        },
        onStartGradeScan = callbacks.onStartGradeScan,
        onLocateEmptyClassroom = {
            webViewController.evaluateJavascript(JS_NAVIGATE_TO_EMPTY_CLASSROOM) { result ->
                when (result?.trim('"')) {
                    "found" -> ToastManager.show(strings.toastEmptyLocateFound)
                    "notfound" -> ToastManager.show(strings.toastEmptyLocateNotFound)
                    else -> Unit
                }
            }
        },
        onStartEmptyClassroomScan = callbacks.onStartEmptyClassroomScan,
        onStartStudyScan = callbacks.onStartStudyScan
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebViewContentHost(
    modifier: Modifier,
    uiState: WebViewHostUiState,
    strings: WebViewScreenStrings,
    webViewController: WebViewController,
    bridgeHandler: WebBridgeHandler,
    uiEventsFlow: Flow<WebUiEvent>,
    callbacks: WebViewHostCallbacks
) {
    val isCourseMode = uiState.mode == WebPagePurpose.COURSE
    val isGradeMode = uiState.mode == WebPagePurpose.GRADE
    val isEmptyClassroomMode = uiState.mode == WebPagePurpose.EMPTY_CLASSROOM
    val isStudyMode = uiState.mode == WebPagePurpose.STUDY
    Box(modifier = modifier) {
        PlatformWebView(
            modifier = Modifier.fillMaxSize(),
            url = uiState.currentUrl,
            isDesktopMode = uiState.isDesktopMode,
            isDevToolsEnabled = uiState.isDevToolsEnabled,
            controller = webViewController,
            bridgeHandler = bridgeHandler,
            onProgressChange = callbacks.onProgressChange,
            onTitleChange = callbacks.onPageTitleChange,
            onNavigateToSchedule = { callbacks.onNavigate(Destination.CourseSchedule) },
            onPageLoaded = callbacks.onPageLoaded,
            onWebViewLoadError = { description ->
                val message = if (description.isBlank()) {
                    strings.loadErrorGeneric
                } else {
                    strings.loadErrorFmt.replace("%s", description)
                }
                callbacks.onLoadErrorMessageChange(message)
            }
        )
        val showRunningBanner = (isCourseMode && uiState.importRunState is ImportRunState.Running) ||
            (isGradeMode && uiState.gradeScanRunning) ||
            (isEmptyClassroomMode && uiState.emptyScanRunning) ||
            (isStudyMode && uiState.studyScanRunning)
        val runningBannerText = when {
            isEmptyClassroomMode -> strings.statusReadingEmpty
            isStudyMode -> strings.statusReadingStudy
            else -> strings.toastExecutingImport
        }
        WebViewOverlaysHost(
            state = WebViewOverlayState(
                loadingProgress = uiState.loadingProgress,
                showRunningBanner = showRunningBanner,
                runningBannerText = runningBannerText,
                importFailedReason = (uiState.importRunState as? ImportRunState.Failed)?.reason,
                loadErrorMessage = uiState.loadErrorMessage,
                loadErrorDetail = strings.loadErrorDetail,
                showCourseTablePicker = uiState.showCourseTablePicker && uiState.assetJsPath != null,
                showEmptyRooms = uiState.showEmptyRooms,
                emptyRooms = uiState.emptyRooms,
                emptyDialogTitle = strings.emptyDialogTitle,
                emptyDialogHint = strings.emptyDialogHint,
                emptyCapacityPattern = strings.emptyCapacityPattern,
                emptyCopyText = strings.emptyCopyText,
                emptyCloseText = strings.emptyCloseText,
                toastEmptyCopied = strings.toastEmptyCopied
            ),
            uiEvents = uiEventsFlow,
            onRetryImport = callbacks.onRetryImport,
            onRetryLoad = {
                callbacks.onLoadErrorMessageChange(null)
                webViewController.reload()
            },
            onDismissTablePicker = callbacks.onDismissTablePicker,
            onTableSelected = callbacks.onTableSelected,
            onDismissEmptyRooms = callbacks.onDismissEmptyRooms
        )
    }
}
