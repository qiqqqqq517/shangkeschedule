package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.WebPagePurpose
import com.shangkeschedule.data.parser.EmptyClassroomRoom
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_close
import shangkeschedule.shared.generated.resources.empty_classroom_capacity
import shangkeschedule.shared.generated.resources.empty_classroom_copied
import shangkeschedule.shared.generated.resources.empty_classroom_copy
import shangkeschedule.shared.generated.resources.empty_classroom_dialog_hint
import shangkeschedule.shared.generated.resources.empty_classroom_dialog_title
import shangkeschedule.shared.generated.resources.empty_classroom_found
import shangkeschedule.shared.generated.resources.empty_classroom_locate_found
import shangkeschedule.shared.generated.resources.empty_classroom_locate_not_found
import shangkeschedule.shared.generated.resources.empty_classroom_no_result
import shangkeschedule.shared.generated.resources.empty_classroom_scanning
import shangkeschedule.shared.generated.resources.grade_import_no_result
import shangkeschedule.shared.generated.resources.grade_import_success
import shangkeschedule.shared.generated.resources.grade_semester_unknown
import shangkeschedule.shared.generated.resources.scan_timeout
import shangkeschedule.shared.generated.resources.status_disabled
import shangkeschedule.shared.generated.resources.status_enabled
import shangkeschedule.shared.generated.resources.study_import_grade_none
import shangkeschedule.shared.generated.resources.study_import_no_adapter
import shangkeschedule.shared.generated.resources.study_import_no_result
import shangkeschedule.shared.generated.resources.study_import_reading
import shangkeschedule.shared.generated.resources.study_import_success
import shangkeschedule.shared.generated.resources.study_import_success_with_courses
import shangkeschedule.shared.generated.resources.study_import_success_with_grades
import shangkeschedule.shared.generated.resources.study_nav_timeout
import shangkeschedule.shared.generated.resources.study_page_not_found
import shangkeschedule.shared.generated.resources.study_scan_timeout
import shangkeschedule.shared.generated.resources.title_enter_url
import shangkeschedule.shared.generated.resources.title_loading
import shangkeschedule.shared.generated.resources.toast_devtools_enabled_format
import shangkeschedule.shared.generated.resources.toast_executing_import_script
import shangkeschedule.shared.generated.resources.toast_import_script_not_found
import shangkeschedule.shared.generated.resources.toast_load_import_script_failed
import shangkeschedule.shared.generated.resources.toast_navigating_to_timetable
import shangkeschedule.shared.generated.resources.toast_no_script_manual_import
import shangkeschedule.shared.generated.resources.toast_switched_to_desktop
import shangkeschedule.shared.generated.resources.toast_switched_to_phone
import shangkeschedule.shared.generated.resources.toast_timetable_entry_not_found
import shangkeschedule.shared.generated.resources.webview_load_error_detail
import shangkeschedule.shared.generated.resources.webview_load_error_fmt
import shangkeschedule.shared.generated.resources.webview_load_error_generic

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    initialUrl: String?,
    assetJsPath: String?,
    forceDesktopMode: Boolean = false,
    /**
     * 内嵌页面用途，见 [WebPagePurpose]：
     * - `COURSE`：底部显示「执行导入 / 跳到课表」（原有行为）；
     * - `GRADE`：底部显示「识别本页成绩」，用内置通用脚本抓成绩；
     * - `CERT`：纯浏览器（考证查分），底部不显示任何业务按钮；
     * - `EMPTY_CLASSROOM`：底部显示「定位空教室页 / 读取本页空教室」，
     *   用内置通用脚本读取本页空教室查询结果。
     */
    mode: String = WebPagePurpose.COURSE,
    // 导入真的落库成功后才通知调用方：本页（连同它下面的学校列表/适配器选择）可以
    // 从返回栈摘掉了。v4.64.27 之前导入完成后本页一直留在栈上，用户从结果页返回
    // 会回到「已经导完」的教务页，WebView 也连带保活整页网页与 JS 上下文。
    onImportSucceeded: () -> Unit = {},
    viewModel: WebViewModel = koinViewModel()
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    val isDeveloperModeEnabled by viewModel.isDeveloperModeEnabled.collectAsStateWithLifecycle()
    val startedEmpty = remember { initialUrl.isNullOrBlank() || initialUrl == "about:blank" }
    // v4.72.0：原先的 `showAddressBarToggleButton = startedEmpty || isDeveloperModeEnabled`
    // 已删除 —— 顶栏的地址栏编辑按钮现在对**所有用户、所有教务用途**常驻可见，
    // 不再有条件分支。放开的原因与风险见顶栏 actions 里「进入编辑态」处的注释。

    val titleEnterUrl = stringResource(Res.string.title_enter_url)
    val titleLoading = stringResource(Res.string.title_loading)
    val toastSwitchedToDesktop = stringResource(Res.string.toast_switched_to_desktop)
    val toastSwitchedToPhone = stringResource(Res.string.toast_switched_to_phone)
    val toastNoManualImport = stringResource(Res.string.toast_no_script_manual_import)
    val toastExecutingImport = stringResource(Res.string.toast_executing_import_script)
    val toastImportNotFoundFmt = stringResource(Res.string.toast_import_script_not_found, "%s")
    val toastLoadImportFailedFmt = stringResource(Res.string.toast_load_import_script_failed, "%s")
    val toastNavigatingToTimetable = stringResource(Res.string.toast_navigating_to_timetable)
    val toastTimetableEntryNotFound = stringResource(Res.string.toast_timetable_entry_not_found)
    val loadErrorGeneric = stringResource(Res.string.webview_load_error_generic)
    val loadErrorDetail = stringResource(Res.string.webview_load_error_detail)
    val loadErrorFmt = stringResource(Res.string.webview_load_error_fmt, "%s")
    val statusEnabled = stringResource(Res.string.status_enabled)
    val statusDisabled = stringResource(Res.string.status_disabled)
    val toastDevToolsEnabled = stringResource(Res.string.toast_devtools_enabled_format, statusEnabled)
    val toastDevToolsDisabled = stringResource(Res.string.toast_devtools_enabled_format, statusDisabled)

    // 用途分流：COURSE = 课表导入（原有行为），GRADE = 成绩识别，CERT = 纯浏览器，
    // EMPTY_CLASSROOM = 空教室查询（定位空教室页 / 读取本页结果）
    val isCourseMode = mode == WebPagePurpose.COURSE
    val isGradeMode = mode == WebPagePurpose.GRADE
    val isEmptyClassroomMode = mode == WebPagePurpose.EMPTY_CLASSROOM
    val isStudyMode = mode == WebPagePurpose.STUDY
    val toastGradeNoResult = stringResource(Res.string.grade_import_no_result)
    val toastEmptyNoResult = stringResource(Res.string.empty_classroom_no_result)
    val toastEmptyLocateFound = stringResource(Res.string.empty_classroom_locate_found)
    val toastEmptyLocateNotFound = stringResource(Res.string.empty_classroom_locate_not_found)
    val toastEmptyCopied = stringResource(Res.string.empty_classroom_copied)
    val emptyDialogTitle = stringResource(Res.string.empty_classroom_dialog_title)
    val emptyDialogHint = stringResource(Res.string.empty_classroom_dialog_hint)
    val emptyCopyText = stringResource(Res.string.empty_classroom_copy)
    val emptyCloseText = stringResource(Res.string.action_close)
    // 座位数模板（如「%1$d 人」）：不带参数取回原始模板，交给 data.parser 拼行
    val emptyCapacityPattern = stringResource(Res.string.empty_classroom_capacity)
    val statusReadingEmpty = stringResource(Res.string.empty_classroom_scanning)
    val toastStudyNoAdapter = stringResource(Res.string.study_import_no_adapter)
    val toastStudyNoResult = stringResource(Res.string.study_import_no_result)
    val toastStudyTimeout = stringResource(Res.string.study_scan_timeout)
    // v4.77.3：学业导入顺带导成绩 —— 成绩为空时的提示（此时不能走通用回落，见 GRADES 分支）
    val toastStudyGradeNone = stringResource(Res.string.study_import_grade_none)
    // R53-01：导航阶段无响应（页面加载事件不到达）的提示。
    val toastStudyNavTimeout = stringResource(Res.string.study_nav_timeout)
    // R40-03：成绩 / 空教室扫描超时此前无任何提示（连同运行态一并卡死）。
    val toastScanTimeout = stringResource(Res.string.scan_timeout)
    val toastStudyPageNotFound = stringResource(Res.string.study_page_not_found)
    val statusReadingStudy = stringResource(Res.string.study_import_reading)

    var currentUrl by remember { mutableStateOf(initialUrl ?: "about:blank") }
    var inputUrl by remember { mutableStateOf(if (startedEmpty) "" else (initialUrl ?: "")) }
    var loadingProgress by remember { mutableFloatStateOf(0f) }
    var pageTitle by remember { mutableStateOf(if (startedEmpty) titleEnterUrl else titleLoading) }
    // 加载看门狗计数器：每次发起加载（onSearch / 重试 / 初始）时 +1，重新计时

    var expanded by remember { mutableStateOf(false) }
    var isDesktopMode by remember { mutableStateOf(forceDesktopMode) }
    var isEditingUrl by remember { mutableStateOf(startedEmpty) }
    var isDevToolsEnabled by remember { mutableStateOf(false) }
    var showCourseTablePicker by remember { mutableStateOf(false) }
    // 一次导入的运行状态：Running 期间禁用「执行导入」，避免重复注入脚本造成并发落库
    var importRunState by remember { mutableStateOf<ImportRunState>(ImportRunState.Idle) }
    // 已通过前置校验并读入内存的适配脚本源码，选定课表后直接注入，不再二次读盘
    var pendingAdapterJsCode by remember { mutableStateOf<String?>(null) }
    // 成绩识别运行状态：Running 期间禁用按钮，避免重复注入扫描脚本
    var gradeScanRunning by remember { mutableStateOf(false) }
    // 适配脚本源码：与课表导入共用同一个 assetJsPath，但成绩 / 空教室 / 学业三个
    // 用途**在打开页面时就读进内存**（导入是点击后才读），因为钩子探测要在用户
    // 点按钮时立刻可用，不能让读盘失败卡在点击路径上。
    var adapterJsCode by remember { mutableStateOf<String?>(null) }
    // 学业识别（培养方案学分要求）运行状态
    var studyScanRunning by remember { mutableStateOf(false) }
    // v4.77.3 / v4.77.4：学业↔成绩双向顺带扫描续体协调器。
    // 任一结束路径（成功 / 返回空 / 抛错 / 无适配 / 缺钩子 / 未找到入口 / 超时）均经由它统一收尾，
    // 确保跳转 + 摘栈必然且仅执行一次，避免用户卡死在教务页。
    val gradeForStudy = remember { SecondaryScanContinuation() }
    val studyForGrade = remember { SecondaryScanContinuation() }
    /**
     * 已点了「学业情况」入口、等页面加载完再读（v4.75.3）。
     *
     * 点击菜单后页面还在跳转，此刻读 DOM 必定读到 0 条 —— 这正是此前「导入不进去」
     * 的直接原因。`onPageLoaded` 消费掉它并调钩子。
     */
    var pendingStudyRescan by remember { mutableStateOf(false) }
    /**
     * 「点菜单 → 等页面加载」的兜底计时器（R53-01）。
     *
     * 页面加载事件不到达时它是唯一的自救出口；正常加载完成会在 [onPageLoaded] 里取消。
     */
    var studyNavTimeoutJob by remember { mutableStateOf<Job?>(null) }
    // 回落用的脚本引用：钩子结果为空 / 钩子抛错时要能立刻走通用脚本，而通用脚本
    // 又需要用到挂在下面的状态与仓库实例。用 ref 而不是把逻辑内联进回调，
    // 是为了让「钩子失败」与「没有钩子」两条路径共用同一段回落代码。
    val runGenericGradeScanRef = remember { mutableStateOf<((String?) -> Unit)?>(null) }
    // v4.77.3：学业导入顺带导成绩的入口。**带 onDone 续体**（v4.77.4）：
    // 二级扫描必须在本页还活着时发起，扫完（或超时）再执行收尾（跳转 + 摘栈）。
    val startGradeScanForStudyRef = remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    // v4.77.4：成绩导入顺带导学业的入口（同样带续体，语义与上面一致）
    val startStudyScanForGradeRef = remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    val runGenericEmptyClassroomScanRef = remember { mutableStateOf<(() -> Unit)?>(null) }
    val commitEmptyClassroomsRef = remember { mutableStateOf<suspend (List<EmptyClassroomRoom>) -> Unit>({}) }
    LaunchedEffect(assetJsPath) {
        adapterJsCode = viewModel.readAdapterJs(assetJsPath)
    }
    // 空教室读取运行状态与结果：结果只在内存里（弹窗展示 + 一键复制），不落库
    var emptyScanRunning by remember { mutableStateOf(false) }
    var emptyRooms by remember { mutableStateOf<List<EmptyClassroomRoom>>(emptyList()) }
    var showEmptyRooms by remember { mutableStateOf(false) }
    // 加载失败的应用内错误提示（v4.64.26）：平台层会回传失败原因，此前这里把回调吞成空实现，
    // Android 上加载失败只会留下一片空白 WebView，用户既不知道发生了什么也没有重试入口。
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }
    val webViewController = rememberWebViewController()

    val coroutineScope = rememberCoroutineScope()
    val uiEventChannel = remember { Channel<WebUiEvent>(Channel.UNLIMITED) }
    val uiEventsFlow = remember(uiEventChannel) { uiEventChannel.receiveAsFlow() }

    // 适配钩子投递结果的处理器：handler 是 remember 出来的、构造时就得拿到回调，
    // 而回调里要用到的状态（成绩落库 / 弹窗 / 导航）在每次重组都可能变化。
    // 这里用 rememberUpdatedState 持有**最新的那一份**，既避免重建 handler
    // （重建会丢掉导入会话状态），又保证回调不读到旧闭包。
    val onAdapterScanDeliveredState by rememberUpdatedState(
        newValue = { action: String, base64Json: String ->
            when (action) {
                AdapterScanActions.GRADES -> {
                    coroutineScope.launch {
                        gradeScanRunning = false
                        val forStudy = gradeForStudy.active
                        val scanned = decodeScannedGrades(base64Json)
                        if (scanned.isEmpty()) {
                            // 钩子返回空：学业顺带模式只提示并收尾（不回落通用脚本），否则回落通用表头解析
                            if (forStudy) {
                                ToastManager.show(toastStudyGradeNone)
                                gradeForStudy.finishIfActive()
                            } else {
                                runGenericGradeScanRef.value?.invoke("钩子返回空")
                            }
                        } else {
                            val saved = runSuspendCatching {
                                viewModel.commitScannedGrades(
                                    scanned,
                                    getString(Res.string.grade_semester_unknown)
                                )
                            }.onFailure { AppLog.e("WebViewScreen", "写入扫描成绩失败", it) }.isSuccess
                            if (!saved) {
                                if (!gradeForStudy.finishIfActive()) {
                                    ToastManager.show(toastGradeNoResult)
                                }
                            } else if (forStudy) {
                                ToastManager.show(
                                    getString(Res.string.study_import_success_with_grades, scanned.size)
                                )
                                gradeForStudy.finishIfActive()
                            } else {
                                ToastManager.show(getString(Res.string.grade_import_success, scanned.size))
                                startStudyScanForGradeRef.value?.invoke {
                                    onNavigate(Destination.Grade)
                                    onImportSucceeded()
                                } ?: run {
                                    onNavigate(Destination.Grade)
                                    onImportSucceeded()
                                }
                            }
                        }
                    }
                }

                AdapterScanActions.EMPTY_CLASSROOMS -> {
                    coroutineScope.launch {
                        val scanned = decodeEmptyClassrooms(base64Json)
                        if (scanned.isEmpty()) {
                            runGenericEmptyClassroomScanRef.value?.invoke()
                        } else {
                            commitEmptyClassroomsRef.value(scanned)
                        }
                    }
                }

                AdapterScanActions.STUDY -> {
                    coroutineScope.launch {
                        studyScanRunning = false
                        val forGrade = studyForGrade.active
                        val payload = decodeScannedStudy(base64Json)
                        if (payload == null ||
                            (payload.requirements.isEmpty() && payload.courses.isEmpty())
                        ) {
                            if (!studyForGrade.finishIfActive()) {
                                ToastManager.show(toastStudyNoResult)
                            }
                        } else {
                            val coursesCount = runSuspendCatching {
                                viewModel.commitScannedStudy(payload)
                            }.onFailure { AppLog.e("WebViewScreen", "写入扫描学业数据失败", it) }.getOrNull()
                            if (coursesCount == null) {
                                if (!studyForGrade.finishIfActive()) {
                                    ToastManager.show(toastStudyNoResult)
                                }
                            } else if (forGrade) {
                                studyForGrade.finishIfActive()
                            } else {
                                ToastManager.show(
                                    if (coursesCount == 0) {
                                        getString(Res.string.study_import_success, payload.requirements.size)
                                    } else {
                                        getString(
                                            Res.string.study_import_success_with_courses,
                                            payload.requirements.size,
                                            coursesCount
                                        )
                                    }
                                )
                                startGradeScanForStudyRef.value?.invoke {
                                    onNavigate(Destination.StudyProgress)
                                    onImportSucceeded()
                                } ?: run {
                                    onNavigate(Destination.StudyProgress)
                                    onImportSucceeded()
                                }
                            }
                        }
                    }
                }
            }
        }
    )
    val onAdapterScanFailedState by rememberUpdatedState(
        newValue = { action: String ->
            when (action) {
                AdapterScanActions.GRADES -> {
                    if (gradeForStudy.active) {
                        gradeScanRunning = false
                        ToastManager.show(toastStudyGradeNone)
                        gradeForStudy.finishIfActive()
                    } else {
                        runGenericGradeScanRef.value?.invoke("钩子抛错") ?: run {
                            gradeScanRunning = false
                        }
                    }
                }
                AdapterScanActions.EMPTY_CLASSROOMS -> {
                    runGenericEmptyClassroomScanRef.value?.invoke() ?: run {
                        emptyScanRunning = false
                    }
                }
                // 学业没有通用回落：钩子失败在顺带模式下静默收尾，主动模式下如实告知
                AdapterScanActions.STUDY -> {
                    studyScanRunning = false
                    if (!studyForGrade.finishIfActive()) {
                        ToastManager.show(toastStudyNoResult)
                    }
                }
                else -> {
                    studyScanRunning = false
                }
            }
        }
    )

    val onAdapterScanTimeoutState by rememberUpdatedState(
        newValue = { action: String ->
            when (action) {
                AdapterScanActions.GRADES -> {
                    gradeScanRunning = false
                    if (!gradeForStudy.finishIfActive()) {
                        ToastManager.show(toastScanTimeout)
                    }
                }
                AdapterScanActions.EMPTY_CLASSROOMS -> {
                    emptyScanRunning = false
                    ToastManager.show(toastScanTimeout)
                }
                AdapterScanActions.STUDY -> {
                    studyScanRunning = false
                    if (!studyForGrade.finishIfActive()) {
                        ToastManager.show(toastStudyTimeout)
                    }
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

    /**
     * 成绩识别：**优先调用适配脚本钩子** `window.shangkeScanGrades()`，
     * 钩子缺失 / 抛错 / 返回空时回落到内置通用扫描脚本。
     *
     * 为什么要有钩子：通用脚本只能按表头猜列，而适配脚本知道本校用的哪个接口——
     * 南通大学（正方 V9）可以直接按学期调 `xskccjxxhcx` 接口，拿回**真实学期**与
     * 课程性质，比在 DOM 上猜可靠得多；也顺带解决了「成绩页要逐页翻」的问题。
     *
     * 结果为空（页面不是成绩表 / 钩子与通用脚本都认不出）只提示，不落库 ——
     * 用户可直接退回成绩页用「粘贴导入」兜底，不会因为自动识别失败而卡住。
     */
    val runGenericGradeScan: (String?) -> Unit = { fallbackReason ->
        // fallbackReason 只为调试留痕：钩子失败的原因已在 reportAdapterError 里记过日志
        if (fallbackReason != null) {
            AppLog.w("WebViewScreen", "成绩钩子不可用（$fallbackReason），回落通用脚本")
        }
        webViewController.evaluateJavascript(JS_SCAN_GRADES) { result ->
            coroutineScope.launch {
                gradeScanRunning = false
                val scanned = decodeScannedGrades(result)
                if (scanned.isEmpty()) {
                    ToastManager.show(toastGradeNoResult)
                } else {
                    val saved = runSuspendCatching {
                        viewModel.commitScannedGrades(scanned, getString(Res.string.grade_semester_unknown))
                    }.onFailure { AppLog.e("WebViewScreen", "写入通用扫描成绩失败", it) }.isSuccess
                    if (!saved) {
                        ToastManager.show(toastGradeNoResult)
                    } else {
                        ToastManager.show(getString(Res.string.grade_import_success, scanned.size))
                        onNavigate(Destination.Grade)
                        // ★ v4.76.18：通用回落（钩子不可用时的表头解析）成功后同样摘掉本页。
                        onImportSucceeded()
                    }
                }
            }
        }
    }

    val startGradeScan: () -> Unit = {
        if (!gradeScanRunning) {
            gradeScanRunning = true
            val adapterCode = adapterJsCode
            val handleNoGradeHook: (String) -> Unit = { reason ->
                if (gradeForStudy.active) {
                    gradeScanRunning = false
                    ToastManager.show(toastStudyGradeNone)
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

    // v4.77.3 / v4.77.4：学业导入顺带导成绩 —— 二级扫描结束后执行 onDone（跳转 + 摘栈）
    startGradeScanForStudyRef.value = { onDone ->
        if (gradeForStudy.armOrFinish(alreadyRunning = gradeScanRunning, done = onDone)) {
            startGradeScan()
        }
    }

    /**
     * 读取本页空教室：**优先调用适配脚本钩子** `window.shangkeScanEmptyClassrooms()`，
     * 钩子缺失 / 抛错 / 返回空时回落到内置通用识别脚本。
     *
     * 钩子能做的事比通用脚本多一整档：通用脚本只能读**用户已经查出来的结果表**，
     * 而适配脚本可以直接按校区 / 楼栋 / 周次 / 节次调本校接口查询（如南通大学
     * 正方 V9 的 `kxjsjxqxx` 接口），用户不必先自己在教务页点一遍查询。
     * 钩子没适配时旧路径完全不变，不构成回归。
     *
     * 与成绩识别不同，这里**不落库**：空教室是即时信息（换一周就作废），
     * 识别为空只提示，用户可在教务页改条件后直接再读一次，不会写脏本机数据。
     */
    suspend fun commitEmptyClassrooms(scanned: List<EmptyClassroomRoom>) {
        emptyScanRunning = false
        if (scanned.isEmpty()) {
            ToastManager.show(toastEmptyNoResult)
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

    /**
     * 学业情况：**只走适配脚本钩子** `window.shangkeScanStudy()`。
     *
     * 与成绩 / 空教室不同，这里没有通用回落脚本：培养方案「各类别应修学分」不存在
     * 可猜的通用表结构，硬猜出来的数字比没有更糟（用户会照着错的要求规划选课）。
     * 因此钩子缺失时明确提示「本校暂未适配」，不做假动作。
     *
     * 钩子只回传**要求**，已修学分由本机成绩表现算（见 GradeRepository.computeStudyProgress）。
     */
    /** 真正调用适配脚本钩子读培养方案（已确认当前页有数据时）。 */
    fun runStudyHook(adapterCode: String) {
        probeAndInvokeAdapterHook(
            webViewController, bridgeHandler, adapterCode,
            AdapterHooks.SCAN_STUDY, AdapterScanActions.STUDY
        ) {
            studyScanRunning = false
            if (!studyForGrade.finishIfActive()) {
                ToastManager.show(toastStudyNoAdapter)
            }
        }
    }

    val startStudyScan: () -> Unit = {
        if (!studyScanRunning) {
            val adapterCode = adapterJsCode
            if (adapterCode == null) {
                if (!studyForGrade.finishIfActive()) {
                    ToastManager.show(toastStudyNoAdapter)
                }
            } else {
                studyScanRunning = true
                webViewController.evaluateJavascript(JS_NAVIGATE_TO_STUDY) { navResult ->
                    when (navResult?.trim('"')) {
                        // 已在学业情况页：直接读，不要再走一轮「点菜单 → 等加载」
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
                                        ToastManager.show(toastStudyNavTimeout)
                                    }
                                }
                            }
                        }
                        else -> {
                            studyScanRunning = false
                            if (!studyForGrade.finishIfActive()) {
                                ToastManager.show(toastStudyPageNotFound)
                            }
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

    // v4.77.4：成绩导完顺带导学业 —— 若已在运行则直接收尾，否则进入学业扫描并在任意结束路径统一收尾
    startStudyScanForGradeRef.value = { onDone ->
        if (studyForGrade.armOrFinish(alreadyRunning = studyScanRunning, done = onDone)) {
            startStudyScan()
        }
    }

    // 把回落逻辑挂到 ref 上：钩子路径（在 bridgeHandler 回调里）与无钩子路径共用同一份实现
    runGenericGradeScanRef.value = runGenericGradeScan
    runGenericEmptyClassroomScanRef.value = runGenericEmptyClassroomScan

    // 「前置校验适配脚本 → 选课表 → 注入脚本」的唯一入口：读盘置于 IO 线程避免阻塞主线程。
    fun beginImport() {
        val jsPath = assetJsPath
        if (jsPath == null) {
            ToastManager.show(toastNoManualImport)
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
                onSuccess = { jsCode ->
                    pendingAdapterJsCode = jsCode
                    showCourseTablePicker = true
                },
                onFailure = { error ->
                    val msg = if (error is NoSuchElementException) {
                        toastImportNotFoundFmt.replace("%s", jsFilePath.toString())
                    } else {
                        toastLoadImportFailedFmt.replace("%s", error.message ?: "")
                    }
                    ToastManager.show(msg)
                }
            )
        }
    }

    val handleBackAction: () -> Unit = {
        if (loadErrorMessage != null) {
            // 加载失败是全屏覆盖（见下方渲染区）：此刻「返回」的语义是离开这个出错的页面，
            // 而不是去操作被盖住、看不见的网页历史。
            onBack()
        } else if (isEditingUrl) {
            // v4.72.0：取消编辑**保留用户刚输入的内容**。
            // 此前这里无条件把 inputUrl 覆盖成 WebView 当前地址，用户输了一半按返回键，
            // 输入被静默冲掉；地址栏放开给普通用户后，这个「输了白输」更容易踩到。
            isEditingUrl = false
            keyboardController?.hide()
        } else {
            if (webViewController.canGoBack()) {
                webViewController.goBack()
            } else {
                onBack()
            }
        }
    }

    PlatformBackHandler(enabled = true, onBack = handleBackAction)


    // 注：v4.73.0 曾在此实现「页面加载完成后自动导航到课表页」，但按用户要求已**整体撤回**，
    // 连带撤掉了为此新增的 `onPageLoadFinished` 钩子（commonMain/androidMain/jvmMain 三处
    // 的签名与实现都已复原）。撤回理由：教务导入涉及账号密码与验证码，页面何时跳转、
    // 点开哪个菜单必须完全交给用户决定，App 不应替用户自动点击或跳转登录/教务页面。
    // 「一键导航到课表」仍是底部栏的**手动**按钮，行为与撤回前完全一致。
    //
    // 后续若还要在此加自动化，只允许做**只读**能力（如「是否停在登录页」的提示）；
    // 任何自动跳转 / 自动点击一律不得引入。

    val onSearch: (String) -> Unit = { query ->
        normalizeWebUrl(query)?.let { formattedUrl ->
            keyboardController?.hide()
            currentUrl = formattedUrl
            isEditingUrl = false
            pageTitle = titleLoading
            loadErrorMessage = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            WebViewTopBar(
                pageTitle = pageTitle,
                inputUrl = inputUrl,
                isEditingUrl = isEditingUrl,
                expanded = expanded,
                isDesktopMode = isDesktopMode,
                isDeveloperModeEnabled = isDeveloperModeEnabled,
                isDevToolsEnabled = isDevToolsEnabled,
                onInputUrlChange = { inputUrl = it },
                onBackClick = handleBackAction,
                onSearch = onSearch,
                onEnterEditUrl = {
                    isEditingUrl = true
                    inputUrl = (initialUrl ?: "")
                        .takeIf { it.isNotBlank() && it != "about:blank" }
                        ?: run {
                            val rawUrl = webViewController.currentUrl
                            if (rawUrl.isBlank() || rawUrl == "about:blank") "" else rawUrl
                        }
                    keyboardController?.show()
                },
                onExpandedChange = { expanded = it },
                onRefresh = { webViewController.reload() },
                onUseCurrentUrl = {
                    val rawUrl = webViewController.currentUrl
                    inputUrl = if (rawUrl.isBlank() || rawUrl == "about:blank") inputUrl else rawUrl
                    isEditingUrl = true
                    keyboardController?.show()
                },
                onToggleDesktopMode = {
                    val realUrl = webViewController.currentUrl
                    if (realUrl.isNotBlank() && realUrl != "about:blank") {
                        currentUrl = realUrl
                    }
                    isDesktopMode = !isDesktopMode
                    ToastManager.show(if (isDesktopMode) toastSwitchedToDesktop else toastSwitchedToPhone)
                },
                onToggleDevTools = {
                    isDevToolsEnabled = !isDevToolsEnabled
                    webViewController.setDevToolsEnabled(isDevToolsEnabled)
                    ToastManager.show(if (isDevToolsEnabled) toastDevToolsEnabled else toastDevToolsDisabled)
                }
            )
        },
        bottomBar = {
            WebViewBottomBar(
                isCourseMode = isCourseMode,
                isGradeMode = isGradeMode,
                isEmptyClassroomMode = isEmptyClassroomMode,
                isStudyMode = isStudyMode,
                canExecuteImport = assetJsPath != null && importRunState !is ImportRunState.Running,
                gradeScanRunning = gradeScanRunning,
                emptyScanRunning = emptyScanRunning,
                studyScanRunning = studyScanRunning,
                onExecuteImport = { beginImport() },
                onNavigateToTimetable = {
                    webViewController.evaluateJavascript(JS_NAVIGATE_TO_TIMETABLE) { result ->
                        when (result?.trim('"')) {
                            "found" -> ToastManager.show(toastNavigatingToTimetable)
                            "notfound" -> ToastManager.show(toastTimetableEntryNotFound)
                            else -> Unit
                        }
                    }
                },
                onStartGradeScan = startGradeScan,
                onLocateEmptyClassroom = {
                    webViewController.evaluateJavascript(JS_NAVIGATE_TO_EMPTY_CLASSROOM) { result ->
                        when (result?.trim('"')) {
                            "found" -> ToastManager.show(toastEmptyLocateFound)
                            "notfound" -> ToastManager.show(toastEmptyLocateNotFound)
                            else -> Unit
                        }
                    }
                },
                onStartEmptyClassroomScan = startEmptyClassroomScan,
                onStartStudyScan = startStudyScan
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            PlatformWebView(
                modifier = Modifier.fillMaxSize(),
                url = currentUrl,
                isDesktopMode = isDesktopMode,
                isDevToolsEnabled = isDevToolsEnabled,
                controller = webViewController,
                bridgeHandler = bridgeHandler,
                onProgressChange = { loadingProgress = it },
                onTitleChange = { pageTitle = it },
                onNavigateToSchedule = { onNavigate(Destination.CourseSchedule) },
                onPageLoaded = onPageLoaded,
                onWebViewLoadError = { description ->
                    loadErrorMessage = if (description.isBlank()) {
                        loadErrorGeneric
                    } else {
                        loadErrorFmt.replace("%s", description)
                    }
                }
            )

            WebViewOverlaysHost(
                state = WebViewOverlayState(
                    loadingProgress = loadingProgress,
                    showRunningBanner = (isCourseMode && importRunState is ImportRunState.Running) ||
                        (isGradeMode && gradeScanRunning) ||
                        (isEmptyClassroomMode && emptyScanRunning) ||
                        (isStudyMode && studyScanRunning),
                    runningBannerText = when {
                        isEmptyClassroomMode -> statusReadingEmpty
                        isStudyMode -> statusReadingStudy
                        else -> toastExecutingImport
                    },
                    importFailedReason = (importRunState as? ImportRunState.Failed)?.reason,
                    loadErrorMessage = loadErrorMessage,
                    loadErrorDetail = loadErrorDetail,
                    showCourseTablePicker = showCourseTablePicker && assetJsPath != null,
                    showEmptyRooms = showEmptyRooms,
                    emptyRooms = emptyRooms,
                    emptyDialogTitle = emptyDialogTitle,
                    emptyDialogHint = emptyDialogHint,
                    emptyCapacityPattern = emptyCapacityPattern,
                    emptyCopyText = emptyCopyText,
                    emptyCloseText = emptyCloseText,
                    toastEmptyCopied = toastEmptyCopied
                ),
                uiEvents = uiEventsFlow,
                onRetryImport = {
                    importRunState = ImportRunState.Idle
                    beginImport()
                },
                onRetryLoad = {
                    loadErrorMessage = null
                    webViewController.reload()
                },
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
        }
    }
}

/**
 * 「点菜单 → 等学业页加载」的兜底超时（R53-01）。
 *
 * 与扫描看门狗同量级：太短会在教务系统慢响应时误报，太长则用户干等。
 * 20 秒足以覆盖一次典型的页面跳转；超时后复位运行态，用户可立即重试
 * （此时通常已在目标页，走 here 分支直接读）。
 */
private const val STUDY_NAV_TIMEOUT_MS = 20_000L
