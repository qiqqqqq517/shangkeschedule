package com.shangkeschedule.ui.schoolselection.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.WebPagePurpose
import com.shangkeschedule.data.parser.EmptyClassroomRoom
import com.shangkeschedule.data.parser.formatEmptyClassroomLine
import com.shangkeschedule.data.parser.formatEmptyClassroomText
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseConversionRepository
import com.shangkeschedule.data.repository.CurriculumRepository
import com.shangkeschedule.data.repository.GradeRepository
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.copyToClipboard
import com.shangkeschedule.ui.components.CourseTablePickerDialog
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_close
import shangkeschedule.shared.generated.resources.dialog_title_select_table_for_import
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
    /**
     * v4.77.3：学业导入时**顺带把成绩也导了**。
     *
     * 原因（用户反馈）：学业页的「已获学分 / 已修门数」都来自本机成绩表，
     * 而学业钩子只带回「要求 + 课程清单」⇒ 单独导学业时所有数字都是 0，
     * 必须再单独导一次成绩才正常。而成绩钩子走的是**接口**（不依赖当前页面），
     * 在学业页同样能调 ⇒ 没有理由让用户跑两遍、登录两次。
     *
     * 置 true 表示"这次成绩扫描是学业导入带出来的"：成功后**留在学业页**、
     * 不跳成绩页、不重复摘栈，只把成绩条数并进学业提示。
     */
    var gradeScanForStudy by remember { mutableStateOf(false) }
    /** v4.77.4：二级成绩扫描结束后要执行的收尾（跳转 + 摘栈），由学业分支传入。 */
    var gradeScanDoneForStudy by remember { mutableStateOf<(() -> Unit)?>(null) }
    /** v4.77.4：二级学业扫描结束后要执行的收尾（跳成绩页 + 摘栈），由成绩分支传入。 */
    var studyScanDoneForGrade by remember { mutableStateOf<(() -> Unit)?>(null) }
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
    /**
     * v4.77.4：反向联动 —— 成绩导完后**自动接着导学业**。
     *
     * 与 v4.77.3（学业→成绩）配对，让两个方向都只需跑一次：
     * 学业钩子读 DOM、必须在学业页，所以先复用 [JS_NAVIGATE_TO_STUDY] 跳过去，
     * 等 [onPageLoaded] 再读（`pendingStudyRescan` 承接，带超时兜底）。
     *
     * 置 true 表示"这次学业扫描是成绩导入带出来的"：成功后**留在原地不动**
     * （不重复摘栈、不弹两遍成功提示），失败也只安静跳过 —— 用户本来只是来导成绩的，
     * 顺带失败不该打扰他。
     */
    var studyScanForGrade by remember { mutableStateOf(false) }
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
        adapterJsCode = readAdapterJsOrNull(viewModel.fileSystem, viewModel.filesDir, assetJsPath)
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
    val courseConversionRepository: CourseConversionRepository = koinInject()
    val gradeRepository: GradeRepository = koinInject()
    // 学业钩子还可能带回培养方案**课程清单**（v4.75.0）
    val curriculumRepository: CurriculumRepository = koinInject()
    // 学业情况钩子回传的培养方案学分要求要写进应用设置（与学业情况页同源）
    val appSettingsRepository: AppSettingsRepository = koinInject()
    val uiEventChannel = remember { Channel<WebUiEvent>(Channel.UNLIMITED) }
    val uiEventsFlow = remember(uiEventChannel) { uiEventChannel.receiveAsFlow() }

    // 成绩落库：三个调用点（钩子回调、通用回落、钩子失败回落）都在协程里，
    // 且本函数声明在它们之前，因此直接调用即可，不需要 ref 转发。
    suspend fun commitScannedGrades(
        items: List<ScannedGrade>,
        defaultSemester: String
    ) = commitScannedGradesToRepo(gradeRepository, items, defaultSemester)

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
                        val forStudy = gradeScanForStudy
                        gradeScanForStudy = false
                        val scanned = decodeScannedGrades(base64Json)
                        if (scanned.isEmpty()) {
                            // 钩子返回空（页面没打开成绩页 / 学校接口变了）→ 回落通用脚本，
                            // 而不是直接报「没识别到」：通用表头解析往往仍能救回来。
                            // 注意：学业带出来的扫描回落**没有意义**（通用脚本读的是本页表头，
                            // 而当前是学业页），所以这种情况只提示、不回落。
                            if (forStudy) {
                                ToastManager.show(toastStudyGradeNone)
                            } else {
                                runGenericGradeScanRef.value?.invoke("钩子返回空")
                            }
                        } else {
                            commitScannedGrades(scanned, getString(Res.string.grade_semester_unknown))
                            if (forStudy) {
                                // v4.77.3：学业导入顺带导的成绩 —— 留在学业页，
                                // 只把条数并进提示；跳转与摘栈由 onDone 续体执行（v4.77.4）。
                                ToastManager.show(
                                    getString(Res.string.study_import_success_with_grades, scanned.size)
                                )
                                gradeScanDoneForStudy?.invoke()
                                gradeScanDoneForStudy = null
                            } else {
                                ToastManager.show(getString(Res.string.grade_import_success, scanned.size))
                                // ★ v4.77.4：**先发起二级扫描，再收尾**。
                                // 反过来（v4.77.3 的写法）会在 WebView 已被摘掉之后才去发扫描，
                                // 指令根本到不了页面 ⇒ 症状是「成绩导完了，学业仍是空的」。
                                // 这里把跳转 + 摘栈包成续体，交给二级扫描跑完再执行。
                                startStudyScanForGradeRef.value?.invoke {
                                    onNavigate(Destination.Grade)
                                    // ★ v4.76.18：摘掉本页（连同下面的学校列表 / 适配器选择）。
                                    // 此前只有课表导入调了它，成绩 / 学业成功后没调 ⇒ 用户从成绩页
                                    // 返回会又回到「已经导完」的教务页（WebView 还连带保活整页与 JS 上下文）。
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
                        val payload = decodeScannedStudy(base64Json)
                        // v4.77.4：这轮学业扫描是不是成绩导入顺带带出来的？
                        val forGrade = studyScanForGrade
                        studyScanForGrade = false
                        // v4.75.0：学业钩子现在还可能带回**培养方案课程清单**，
                        // 因此「拿到课程但没拿到学分要求」也该算成功，不能只判 requirements。
                        if (payload == null ||
                            (payload.requirements.isEmpty() && payload.courses.isEmpty())
                        ) {
                            // 顺带失败不打扰：用户本来是来导成绩的，只在他主动点「读培养方案」时提示。
                            if (!forGrade) {
                                ToastManager.show(toastStudyNoResult)
                            } else {
                                // v4.77.4：顺带模式失败也要执行收尾，否则成绩页的跳转/摘栈
                                // 永远不会发生，用户卡在教务页。
                                studyScanDoneForGrade?.invoke()
                                studyScanDoneForGrade = null
                            }
                        } else {
                            val coursesCount = mergeScannedStudyPayload(appSettingsRepository, curriculumRepository, payload)
                            if (!forGrade) {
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
                            }
                            // ★ v4.77.4 修正顺序：**必须先发起二级扫描，再跳转 / 摘栈**。
                            // v4.77.3 把 `startGradeScanForStudy` 写在 onNavigate + onImportSucceeded
                            // **之后**，而导航栈只渲染最后一个目的地 ⇒ WebView 连同 JS 上下文已被
                            // 销毁，那条顺带扫描根本发不出去（症状：学业导完，成绩仍为空）。
                            // 现在交给 ref：它先跑二级扫描，扫完（或超时）再执行 onDone 里的收尾。
                            if (forGrade) {
                                // 顺带模式：成绩页的收尾（跳转/摘栈）由本续体执行 —— 必须等
                                // 学业扫描真的结束才做，否则 WebView 先没了、扫描就白发了。
                                studyScanDoneForGrade?.invoke()
                                studyScanDoneForGrade = null
                            } else {
                                startGradeScanForStudyRef.value?.invoke {
                                    onNavigate(Destination.StudyProgress)
                                    // ★ v4.76.18：同样把本页摘出返回栈，否则从学业情况页返回会回到教务页。
                                    onImportSucceeded()
                                } ?: run {
                                    // 二级扫描入口尚未挂上（理论上不会发生）：退化为只收尾，
                                    // 不让用户因为联动失败而卡在教务页。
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
                AdapterScanActions.GRADES -> runGenericGradeScanRef.value?.invoke("钩子抛错")
                AdapterScanActions.EMPTY_CLASSROOMS -> runGenericEmptyClassroomScanRef.value?.invoke()
                // 学业没有通用回落：钩子失败只能如实告知
                AdapterScanActions.STUDY -> {
                    studyScanRunning = false
                    // v4.77.4：顺带模式（成绩导入带出来的）失败要静默并**仍执行收尾**，
                    // 否则成绩页的跳转/摘栈永远不会发生，用户卡在教务页。
                    if (studyScanForGrade) {
                        studyScanForGrade = false
                        studyScanDoneForGrade?.invoke()
                        studyScanDoneForGrade = null
                    } else {
                        ToastManager.show(toastStudyNoResult)
                    }
                }
                // R52-02：**无论哪个 action 都先复位学业态**。旧实现把
                // `studyScanRunning = false` 只写在 STUDY 分支里，else -> Unit，
                // 与 onAdapterScanTimeout 的三动作逐一复位不对称。
                // 未知 / 将来新增的 action 走到这里时学业态不会被复位，界面永久卡住。
                else -> {
                    studyScanRunning = false
                }
            }
            // R52-02 兜底：只要回调走到这里，学业态就不该再是运行中
            // （三个已知分支各自已复位，这里防止将来新增分支漏写）。
            studyScanRunning = false
        }
    )

    /**
     * 扫描超时（v4.75.2）：与「读了但为空」分开提示。
     *
     * 超时几乎总是「教务页还没加载出内容 / 没登录 / 适配脚本没注入成功」，
     * 提示用户去确认这些，而不是让人以为是「这页没有培养方案信息」。
     *
     * R40-03：**三个动作的运行态都必须复位**。旧实现把 `studyScanRunning = false` 写在
     * `when` 之外（对成绩 / 空教室模式是空操作）且 `else -> Unit`，于是成绩或空教室扫描
     * 超时后 `gradeScanRunning` / `emptyScanRunning` 永不复位 —— 按钮永久禁用 +
     *「正在读取…」常驻，用户既无结果也**无法在本页重试**，只能退出重进。
     * 全仓仅两处置 false（delivered 与通用回落），二者都要求 JS 回传，与「超时」互斥。
     * 提示文案：学业沿用既有的超时文案；成绩 / 空教室用通用「读取超时」文案。
     */
    val onAdapterScanTimeoutState by rememberUpdatedState(
        newValue = { action: String ->
            when (action) {
                AdapterScanActions.GRADES -> {
                    gradeScanRunning = false
                    // v4.77.4：学业带出来的成绩扫描超时 —— 静默并执行收尾，
                    // 否则用户被卡在教务页（跳转/摘栈都还没发生）。
                    if (gradeScanForStudy) {
                        gradeScanForStudy = false
                        gradeScanDoneForStudy?.invoke()
                        gradeScanDoneForStudy = null
                    } else {
                        ToastManager.show(toastScanTimeout)
                    }
                }
                AdapterScanActions.EMPTY_CLASSROOMS -> {
                    emptyScanRunning = false
                    ToastManager.show(toastScanTimeout)
                }
                AdapterScanActions.STUDY -> {
                    studyScanRunning = false
                    // v4.77.4：成绩带出来的学业扫描超时 —— 同上，静默 + 收尾。
                    if (studyScanForGrade) {
                        studyScanForGrade = false
                        studyScanDoneForGrade?.invoke()
                        studyScanDoneForGrade = null
                    } else {
                        ToastManager.show(toastStudyTimeout)
                    }
                }
                else -> Unit
            }
        }
    )

    val bridgeHandler = remember(coroutineScope, courseConversionRepository, webViewController) {
        createWebViewBridgeHandler(
            coroutineScope = coroutineScope,
            uiEventChannel = uiEventChannel,
            courseConversionRepository = courseConversionRepository,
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
                    commitScannedGrades(scanned, getString(Res.string.grade_semester_unknown))
                    ToastManager.show(getString(Res.string.grade_import_success, scanned.size))
                    onNavigate(Destination.Grade)
                    // ★ v4.76.18：通用回落（钩子不可用时的表头解析）成功后同样摘掉本页。
                    onImportSucceeded()
                }
            }
        }
    }

    val startGradeScan: () -> Unit = {
        if (!gradeScanRunning) {
            gradeScanRunning = true
            val adapterCode = adapterJsCode
            if (adapterCode == null) {
                runGenericGradeScan("无适配脚本")
            } else {
                probeAndInvokeAdapterHook(
                    webViewController, bridgeHandler, adapterCode,
                    AdapterHooks.SCAN_GRADES, AdapterScanActions.GRADES
                ) { runGenericGradeScan("适配脚本未提供钩子") }
            }
        }
    }

    // v4.77.3 / v4.77.4：把「学业导入顺带导成绩」接到同一套成绩扫描上 —— 先置标记，
    // 让 GRADES 分支知道成功后该做什么；onDone 是**二级扫描结束后**才执行的收尾
    //（跳转 + 摘栈），这样二级扫描发起时本页仍然活着。
    startGradeScanForStudyRef.value = { onDone ->
        if (!gradeScanRunning) {
            gradeScanForStudy = true
            gradeScanDoneForStudy = onDone
            startGradeScan()
        } else {
            // 成绩扫描已在跑（用户自己点的）：不打断，直接收尾，避免卡住。
            onDone()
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
            ToastManager.show(toastStudyNoAdapter)
        }
    }

    /**
     * v4.75.3：**先走到学业情况页，再读**。
     *
     * App 打开的是学校配置的首页（`import_url`），而钩子要在学业情况页里
     * 找培养方案数据（实测：首页 `p.title1` 命中 0、学业页命中 14）。
     * 此前没有这一步 ⇒ 用户在首页点「读取」必然读到 0 条，表现为「导入不进去」。
     *
     * `found` → 点击入口后等 `onPageLoaded` 再读（`pendingStudyRescan` 承接）；
     * `notfound` → 页面不是学业页且找不到入口，如实提示让用户自己去地址栏进。
     */
    val startStudyScan: () -> Unit = {
        if (!studyScanRunning) {
            val adapterCode = adapterJsCode
            if (adapterCode == null) {
                ToastManager.show(toastStudyNoAdapter)
            } else {
                studyScanRunning = true
                webViewController.evaluateJavascript(JS_NAVIGATE_TO_STUDY) { navResult ->
                    when (navResult?.trim('"')) {
                        // 已在学业情况页：直接读，不要再走一轮「点菜单 → 等加载」
                        "here" -> runStudyHook(adapterCode)
                        "found" -> {
                            pendingStudyRescan = true
                            // R53-01：「点菜单 → 等页面加载」这条路径此前**没有任何超时兜底**。
                            // 页面加载事件不到达（点击落空、跳转被拦、加载事件丢失、
                            // 用户手动切走）时 pendingStudyRescan 永远为 true、studyScanRunning
                            // 永远为 true ⇒ 按钮永久禁用 + 常驻「正在读取…」，用户无法在本页重试。
                            studyNavTimeoutJob?.cancel()
                            studyNavTimeoutJob = coroutineScope.launch {
                                delay(STUDY_NAV_TIMEOUT_MS)
                                if (pendingStudyRescan) {
                                    pendingStudyRescan = false
                                    studyScanRunning = false
                                    ToastManager.show(toastStudyNavTimeout)
                                }
                            }
                        }
                        else -> {
                            studyScanRunning = false
                            ToastManager.show(toastStudyPageNotFound)
                        }
                    }
                }
            }
        }
    }

    /**
     * 页面加载完成后，若有「等学业页加载好再读」的待办，就在这里调钩子。
     *
     * 与 [startStudyScan] 分开：前者负责发起跳转，这里负责在正确的时机消费。
     * `onPageFinished` 早于本文档提及的「进度 1.0」但晚于 DOM 可读，所以放在这里。
     */
    val onPageLoaded: () -> Unit = {
        if (pendingStudyRescan) {
            // R53-01：页面真的加载完了，取消兜底计时器，避免它随后误报超时。
            studyNavTimeoutJob?.cancel()
            studyNavTimeoutJob = null
            pendingStudyRescan = false
            val adapterCode = adapterJsCode
            if (adapterCode == null || !studyScanRunning) {
                studyScanRunning = false
            } else {
                runStudyHook(adapterCode)
            }
        }
    }

    // v4.77.4：成绩导完顺带导学业 —— 复用 startStudyScan 那套「跳到学业页再读」的机制
    //（JS_NAVIGATE_TO_STUDY + pendingStudyRescan + 超时兜底）。置 studyScanForGrade 让
    // STUDY 分支知道这轮是顺带的：不重复摘栈、不弹两遍提示，失败也安静跳过。
    // 注意必须先于「成绩页收尾」发起 —— 本页一被摘掉，WebView 就没了，扫描发不出去。
    startStudyScanForGradeRef.value = { onDone ->
        studyScanForGrade = true
        studyScanDoneForGrade = onDone
        startStudyScan()
    }

    // 把回落逻辑挂到 ref 上：钩子路径（在 bridgeHandler 回调里）与无钩子路径共用同一份实现
    runGenericGradeScanRef.value = runGenericGradeScan
    runGenericEmptyClassroomScanRef.value = runGenericEmptyClassroomScan

    // 「前置校验适配脚本 → 选课表 → 注入脚本」的唯一入口：导入按钮与失败重试共用，
    // 避免两处各写一遍读盘/校验（重试时重新读一遍脚本，适配脚本被更新过也能立刻生效）。
    fun beginImport() {
        val jsPath = assetJsPath
        if (jsPath == null) {
            ToastManager.show(toastNoManualImport)
            return
        }
        // 前置校验：先确认适配脚本确实读得到，再让用户去选课表，
        // 避免「选完课表才发现脚本不存在」的倒置体验
        val jsFilePath = viewModel.filesDir / "repo" / "schools" / "resources" / jsPath
        if (!viewModel.fileSystem.exists(jsFilePath)) {
            ToastManager.show(toastImportNotFoundFmt.replace("%s", jsFilePath.toString()))
            return
        }
        try {
            pendingAdapterJsCode = viewModel.fileSystem.read(jsFilePath) { readUtf8() }
            showCourseTablePicker = true
        } catch (e: Exception) {
            ToastManager.show(toastLoadImportFailedFmt.replace("%s", e.message ?: ""))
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

            if (loadingProgress < 1.0f) {
                LinearProgressIndicator(
                    progress = { loadingProgress },
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent
                )
            }


            if ((isCourseMode && importRunState is ImportRunState.Running) ||
                (isGradeMode && gradeScanRunning) ||
                (isEmptyClassroomMode && emptyScanRunning) ||
                (isStudyMode && studyScanRunning)
            ) {
                WebViewRunningBanner(
                    text = when {
                        isEmptyClassroomMode -> statusReadingEmpty
                        isStudyMode -> statusReadingStudy
                        else -> toastExecutingImport
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            (importRunState as? ImportRunState.Failed)?.let { failed ->
                WebViewImportFailedBanner(
                    reason = failed.reason,
                    onRetry = {
                        importRunState = ImportRunState.Idle
                        beginImport()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            loadErrorMessage?.let { message ->
                WebViewLoadErrorOverlay(
                    message = message,
                    detail = loadErrorDetail,
                    onRetry = {
                        loadErrorMessage = null
                        webViewController.reload()
                    }
                )
            }

            if (showCourseTablePicker && assetJsPath != null) {
                CourseTablePickerDialog(
                    title = stringResource(Res.string.dialog_title_select_table_for_import),
                    onDismissRequest = {
                        showCourseTablePicker = false
                        pendingAdapterJsCode = null
                    },
                    onTableSelected = { selectedTable ->
                        showCourseTablePicker = false
                        val tableId = selectedTable.id
                        val jsCode = pendingAdapterJsCode
                        pendingAdapterJsCode = null

                        if (jsCode != null) {
                            bridgeHandler.setImportTableId(tableId)

                            webViewController.executeScript(buildImportScript(tableId, jsCode))

                            // 不再发 toast：底部状态条已经用同一句「正在执行导入脚本…」常驻显示，
                            // 两条同文案提示会互相覆盖（ToastManager 是 CONFLATED 语义）
                        }
                    }
                )
            }
            if (showEmptyRooms) {
                EmptyClassroomResultDialog(
                    title = emptyDialogTitle,
                    hint = emptyDialogHint,
                    rows = emptyRooms.map { formatEmptyClassroomLine(it, emptyCapacityPattern) },
                    copyText = emptyCopyText,
                    closeText = emptyCloseText,
                    onCopy = {
                        copyToClipboard(formatEmptyClassroomText(emptyRooms, emptyCapacityPattern))
                        ToastManager.show(toastEmptyCopied)
                    },
                    onDismissRequest = { showEmptyRooms = false }
                )
            }
            WebDialogHost(uiEvents = uiEventsFlow)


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