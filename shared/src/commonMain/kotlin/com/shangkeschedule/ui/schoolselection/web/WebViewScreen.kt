package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.WebPagePurpose
import com.shangkeschedule.data.parser.EmptyClassroomRoom
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.empty_classroom_found

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    initialUrl: String?,
    assetJsPath: String?,
    forceDesktopMode: Boolean = false,
    mode: String = WebPagePurpose.COURSE,
    onImportSucceeded: () -> Unit = {},
    viewModel: WebViewModel = koinViewModel()
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDeveloperModeEnabled by viewModel.isDeveloperModeEnabled.collectAsStateWithLifecycle()
    val startedEmpty = remember { initialUrl.isNullOrBlank() || initialUrl == "about:blank" }
    val strings = rememberWebViewScreenStrings()
    val toastStudyTimeout = strings.toastStudyTimeout
    val toastStudyPageNotFound = strings.toastStudyPageNotFound

    var currentUrl by remember { mutableStateOf(initialUrl ?: "about:blank") }
    var inputUrl by remember { mutableStateOf(if (startedEmpty) "" else (initialUrl ?: "")) }
    var loadingProgress by remember { mutableFloatStateOf(0f) }
    var pageTitle by remember { mutableStateOf(if (startedEmpty) strings.titleEnterUrl else strings.titleLoading) }
    var expanded by remember { mutableStateOf(false) }
    var isDesktopMode by remember { mutableStateOf(forceDesktopMode) }
    var isEditingUrl by remember { mutableStateOf(startedEmpty) }
    var isDevToolsEnabled by remember { mutableStateOf(false) }
    var showCourseTablePicker by remember { mutableStateOf(false) }
    var importRunState by remember { mutableStateOf<ImportRunState>(ImportRunState.Idle) }
    var pendingAdapterJsCode by remember { mutableStateOf<String?>(null) }
    var gradeScanRunning by remember { mutableStateOf(false) }
    var adapterJsCode by remember { mutableStateOf<String?>(null) }
    var studyScanRunning by remember { mutableStateOf(false) }
    val gradeForStudy = remember { SecondaryScanContinuation() }
    val studyForGrade = remember { SecondaryScanContinuation() }
    var pendingStudyRescan by remember { mutableStateOf(false) }
    var studyNavTimeoutJob by remember { mutableStateOf<Job?>(null) }
    val runGenericGradeScanRef = remember { mutableStateOf<((String?) -> Unit)?>(null) }
    val startGradeScanForStudyRef = remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    val startStudyScanForGradeRef = remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    val runGenericEmptyClassroomScanRef = remember { mutableStateOf<(() -> Unit)?>(null) }
    val commitEmptyClassroomsRef = remember { mutableStateOf<suspend (List<EmptyClassroomRoom>) -> Unit>({}) }
    var emptyScanRunning by remember { mutableStateOf(false) }
    var emptyRooms by remember { mutableStateOf<List<EmptyClassroomRoom>>(emptyList()) }
    var showEmptyRooms by remember { mutableStateOf(false) }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(assetJsPath) { adapterJsCode = viewModel.readAdapterJs(assetJsPath) }

    val webViewController = rememberWebViewController()
    val coroutineScope = rememberCoroutineScope()
    val uiEventChannel = remember { Channel<WebUiEvent>(Channel.UNLIMITED) }
    val uiEventsFlow = remember(uiEventChannel) { uiEventChannel.receiveAsFlow() }

    val onAdapterScanDeliveredState by rememberUpdatedState(
        newValue = { action: String, base64Json: String ->
            when (action) {
                AdapterScanActions.GRADES -> coroutineScope.launch {
                    gradeScanRunning = false
                    deliverScannedGrades(
                        base64Json = base64Json,
                        viewModel = viewModel,
                        gradeForStudy = gradeForStudy,
                        strings = strings,
                        onFallbackGeneric = { reason -> runGenericGradeScanRef.value?.invoke(reason) },
                        onChainStudyThenFinish = { done ->
                            startStudyScanForGradeRef.value?.invoke(done) ?: done()
                        },
                        onFinishToGrades = {
                            onNavigate(Destination.Grade)
                            onImportSucceeded()
                        }
                    )
                }
                AdapterScanActions.EMPTY_CLASSROOMS -> coroutineScope.launch {
                    val scanned = decodeEmptyClassrooms(base64Json)
                    if (scanned.isEmpty()) {
                        runGenericEmptyClassroomScanRef.value?.invoke()
                    } else {
                        commitEmptyClassroomsRef.value(scanned)
                    }
                }
                AdapterScanActions.STUDY -> coroutineScope.launch {
                    studyScanRunning = false
                    deliverScannedStudy(
                        base64Json = base64Json,
                        viewModel = viewModel,
                        studyForGrade = studyForGrade,
                        strings = strings,
                        onChainGradeThenFinish = { done ->
                            startGradeScanForStudyRef.value?.invoke(done) ?: done()
                        },
                        onFinishToStudy = {
                            onNavigate(Destination.StudyProgress)
                            onImportSucceeded()
                        }
                    )
                }
            }
        }
    )

    val onAdapterScanFailedState by rememberUpdatedState(
        newValue = { action: String ->
            when (action) {
                AdapterScanActions.GRADES -> if (gradeForStudy.active) {
                    gradeScanRunning = false
                    ToastManager.show(strings.toastStudyGradeNone)
                    gradeForStudy.finishIfActive()
                } else {
                    runGenericGradeScanRef.value?.invoke("钩子抛错") ?: run { gradeScanRunning = false }
                }
                AdapterScanActions.EMPTY_CLASSROOMS ->
                    runGenericEmptyClassroomScanRef.value?.invoke() ?: run { emptyScanRunning = false }
                AdapterScanActions.STUDY -> {
                    studyScanRunning = false
                    if (!studyForGrade.finishIfActive()) ToastManager.show(strings.toastStudyNoResult)
                }
                else -> studyScanRunning = false
            }
        }
    )

    val onAdapterScanTimeoutState by rememberUpdatedState(
        newValue = { action: String ->
            when (action) {
                AdapterScanActions.GRADES -> {
                    gradeScanRunning = false
                    if (!gradeForStudy.finishIfActive()) ToastManager.show(strings.toastScanTimeout)
                }
                AdapterScanActions.EMPTY_CLASSROOMS -> {
                    emptyScanRunning = false
                    ToastManager.show(strings.toastScanTimeout)
                }
                AdapterScanActions.STUDY -> {
                    studyScanRunning = false
                    if (!studyForGrade.finishIfActive()) ToastManager.show(toastStudyTimeout)
                }
                else -> Unit
            }
        }
    )

    val bridgeHandler = remember(coroutineScope, viewModel, webViewController) {
        createWebViewBridgeHandler(
            coroutineScope = coroutineScope,
            uiEventChannel = uiEventChannel,
            courseConversionRepository = viewModel.courseConversionRepository,
            webViewController = webViewController,
            getImportRunState = { importRunState },
            onImportStateChanged = { importRunState = it },
            onNavigateSchedule = { onNavigate(Destination.CourseSchedule) },
            onNavigateSemesterSettings = { onNavigate(Destination.SemesterSettings) },
            onImportSucceeded = onImportSucceeded,
            onAdapterScanDelivered = { action, base64Json -> onAdapterScanDeliveredState(action, base64Json) },
            onAdapterScanFailed = { action -> onAdapterScanFailedState(action) },
            onAdapterScanTimeout = { action -> onAdapterScanTimeoutState(action) }
        )
    }

    val runGenericGradeScan: (String?) -> Unit = { fallbackReason ->
        launchGenericGradeScan(
            fallbackReason = fallbackReason,
            webViewController = webViewController,
            coroutineScope = coroutineScope,
            viewModel = viewModel,
            toastGradeNoResult = strings.toastGradeNoResult,
            onScanFinished = { gradeScanRunning = false },
            onSucceeded = {
                onNavigate(Destination.Grade)
                onImportSucceeded()
            }
        )
    }

    val startGradeScan: () -> Unit = {
        if (!gradeScanRunning) {
            gradeScanRunning = true
            val adapterCode = adapterJsCode
            val handleNoGradeHook: (String) -> Unit = { reason ->
                if (gradeForStudy.active) {
                    gradeScanRunning = false
                    ToastManager.show(strings.toastStudyGradeNone)
                    gradeForStudy.finishIfActive()
                } else {
                    runGenericGradeScan(reason)
                }
            }
            if (adapterCode == null) {
                handleNoGradeHook("无适配脚本")
            } else {
                probeAndInvokeAdapterHook(
                    webViewController, bridgeHandler, adapterCode,
                    AdapterHooks.SCAN_GRADES, AdapterScanActions.GRADES
                ) { handleNoGradeHook("适配脚本未提供钩子") }
            }
        }
    }

    startGradeScanForStudyRef.value = { onDone ->
        if (gradeForStudy.armOrFinish(alreadyRunning = gradeScanRunning, done = onDone)) startGradeScan()
    }

    suspend fun commitEmptyClassrooms(scanned: List<EmptyClassroomRoom>) {
        emptyScanRunning = false
        if (scanned.isEmpty()) {
            ToastManager.show(strings.toastEmptyNoResult)
        } else {
            emptyRooms = scanned
            showEmptyRooms = true
            ToastManager.show(getString(Res.string.empty_classroom_found, scanned.size))
        }
    }
    LaunchedEffect(commitEmptyClassroomsRef) { commitEmptyClassroomsRef.value = ::commitEmptyClassrooms }

    val runGenericEmptyClassroomScan: () -> Unit = {
        webViewController.evaluateJavascript(JS_SCAN_EMPTY_CLASSROOMS) { result ->
            coroutineScope.launch { commitEmptyClassrooms(decodeEmptyClassrooms(result)) }
        }
    }
    val startEmptyClassroomScan: () -> Unit = {
        if (!emptyScanRunning) {
            emptyScanRunning = true
            val adapterCode = adapterJsCode
            if (adapterCode == null) {
                runGenericEmptyClassroomScan()
            } else {
                probeAndInvokeAdapterHook(
                    webViewController, bridgeHandler, adapterCode,
                    AdapterHooks.SCAN_EMPTY_CLASSROOMS, AdapterScanActions.EMPTY_CLASSROOMS
                ) { runGenericEmptyClassroomScan() }
            }
        }
    }

    fun runStudyHook(adapterCode: String) {
        probeAndInvokeAdapterHook(
            webViewController, bridgeHandler, adapterCode,
            AdapterHooks.SCAN_STUDY, AdapterScanActions.STUDY
        ) {
            studyScanRunning = false
            if (!studyForGrade.finishIfActive()) ToastManager.show(strings.toastStudyNoAdapter)
        }
    }

    val startStudyScan: () -> Unit = {
        if (!studyScanRunning) {
            val adapterCode = adapterJsCode
            if (adapterCode == null) {
                if (!studyForGrade.finishIfActive()) ToastManager.show(strings.toastStudyNoAdapter)
            } else {
                studyScanRunning = true
                webViewController.evaluateJavascript(JS_NAVIGATE_TO_STUDY) { navResult ->
                    when (navResult?.trim('"')) {
                        "here" -> runStudyHook(adapterCode)
                        "found" -> {
                            pendingStudyRescan = true
                            studyNavTimeoutJob?.cancel()
                            studyNavTimeoutJob = coroutineScope.launch {
                                delay(STUDY_NAV_TIMEOUT_MS)
                                if (pendingStudyRescan) {
                                    pendingStudyRescan = false
                                    studyScanRunning = false
                                    if (!studyForGrade.finishIfActive()) {
                                        ToastManager.show(strings.toastStudyNavTimeout)
                                    }
                                }
                            }
                        }
                        else -> {
                            studyScanRunning = false
                            if (!studyForGrade.finishIfActive()) ToastManager.show(toastStudyPageNotFound)
                        }
                    }
                }
            }
        }
    }

    val onPageLoaded: () -> Unit = {
        if (pendingStudyRescan) {
            studyNavTimeoutJob?.cancel()
            studyNavTimeoutJob = null
            pendingStudyRescan = false
            val adapterCode = adapterJsCode
            if (adapterCode == null || !studyScanRunning) {
                studyScanRunning = false
                studyForGrade.finishIfActive()
            } else {
                runStudyHook(adapterCode)
            }
        }
    }

    startStudyScanForGradeRef.value = { onDone ->
        if (studyForGrade.armOrFinish(alreadyRunning = studyScanRunning, done = onDone)) startStudyScan()
    }
    runGenericGradeScanRef.value = runGenericGradeScan
    runGenericEmptyClassroomScanRef.value = runGenericEmptyClassroomScan

    val beginImport: () -> Unit = {
        launchCourseAdapterImport(assetJsPath, viewModel, coroutineScope, strings) { jsCode ->
            pendingAdapterJsCode = jsCode
            showCourseTablePicker = true
        }
    }

    val handleBackAction: () -> Unit = {
        when {
            loadErrorMessage != null -> onBack()
            isEditingUrl -> {
                isEditingUrl = false
                keyboardController?.hide()
            }
            webViewController.canGoBack() -> webViewController.goBack()
            else -> onBack()
        }
    }

    PlatformBackHandler(enabled = true, onBack = handleBackAction)

    WebViewScaffoldHost(
        uiState = WebViewHostUiState(
            mode = mode,
            assetJsPath = assetJsPath,
            initialUrl = initialUrl,
            currentUrl = currentUrl,
            inputUrl = inputUrl,
            pageTitle = pageTitle,
            loadingProgress = loadingProgress,
            expanded = expanded,
            isDesktopMode = isDesktopMode,
            isEditingUrl = isEditingUrl,
            isDeveloperModeEnabled = isDeveloperModeEnabled,
            isDevToolsEnabled = isDevToolsEnabled,
            importRunState = importRunState,
            gradeScanRunning = gradeScanRunning,
            emptyScanRunning = emptyScanRunning,
            studyScanRunning = studyScanRunning,
            loadErrorMessage = loadErrorMessage,
            showCourseTablePicker = showCourseTablePicker,
            showEmptyRooms = showEmptyRooms,
            emptyRooms = emptyRooms
        ),
        strings = strings,
        webViewController = webViewController,
        bridgeHandler = bridgeHandler,
        uiEventsFlow = uiEventsFlow,
        keyboardController = keyboardController,
        callbacks = WebViewHostCallbacks(
            onNavigate = onNavigate,
            onBackClick = handleBackAction,
            onInputUrlChange = { inputUrl = it },
            onCurrentUrlChange = { currentUrl = it },
            onPageTitleChange = { pageTitle = it },
            onProgressChange = { loadingProgress = it },
            onExpandedChange = { expanded = it },
            onIsDesktopModeChange = { isDesktopMode = it },
            onIsEditingUrlChange = { isEditingUrl = it },
            onIsDevToolsEnabledChange = { isDevToolsEnabled = it },
            onLoadErrorMessageChange = { loadErrorMessage = it },
            onPageLoaded = onPageLoaded,
            onBeginImport = beginImport,
            onRetryImport = {
                importRunState = ImportRunState.Idle
                beginImport()
            },
            onStartGradeScan = startGradeScan,
            onStartEmptyClassroomScan = startEmptyClassroomScan,
            onStartStudyScan = startStudyScan,
            onDismissTablePicker = {
                showCourseTablePicker = false
                pendingAdapterJsCode = null
            },
            onTableSelected = { tableId ->
                showCourseTablePicker = false
                val jsCode = pendingAdapterJsCode
                pendingAdapterJsCode = null
                if (jsCode != null) {
                    bridgeHandler.setImportTableId(tableId)
                    webViewController.executeScript(buildImportScript(tableId, jsCode))
                }
            },
            onDismissEmptyRooms = { showEmptyRooms = false }
        )
    )
}

/** 「点菜单 → 等学业页加载」的兜底超时（R53-01）。 */
private const val STUDY_NAV_TIMEOUT_MS = 20_000L
