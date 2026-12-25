package com.shangkeschedule

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.shangkeschedule.data.model.StartScreen
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseConversionRepository
import com.shangkeschedule.data.repository.CourseTableRepository
import com.shangkeschedule.navigation.navigateInTabSegments
import com.shangkeschedule.navigation.popWithinCurrentTabSegment
import com.shangkeschedule.navigation.rememberAppNavTransitionSpecs
import com.shangkeschedule.navigation.removeFlowInCurrentTabSegment
import com.shangkeschedule.tool.AppExternalLinks
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.ExternalTextImport
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.ui.adapters.AdapterStatusScreen
import com.shangkeschedule.ui.agenda.AgendaScreen
import com.shangkeschedule.ui.cert.CertExamScreen
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppErrorState
import com.shangkeschedule.ui.components.AppToastHost
import com.shangkeschedule.ui.components.ThemedLoadingIndicator
import com.shangkeschedule.ui.components.openUriSafely
import com.shangkeschedule.ui.couple.CoupleFreeTimeScreen
import com.shangkeschedule.ui.feedback.FeedbackScreen
import com.shangkeschedule.ui.grade.GradeScreen
import com.shangkeschedule.ui.note.CourseNoteScreen
import com.shangkeschedule.ui.schedule.WeeklyScheduleScreen
import com.shangkeschedule.ui.schoolselection.list.AdapterSelectionScreen
import com.shangkeschedule.ui.schoolselection.list.SchoolSelectionListScreen
import com.shangkeschedule.ui.schoolselection.web.WebViewScreen
import com.shangkeschedule.ui.settings.CoupleScheduleSettingsScreen
import com.shangkeschedule.ui.settings.SemesterSettingsScreen
import com.shangkeschedule.ui.settings.SettingsScreen
import com.shangkeschedule.ui.settings.SettingsViewModel
import com.shangkeschedule.ui.settings.additional.LanguageSettingScreen
import com.shangkeschedule.ui.settings.additional.LegalDocumentScreen
import com.shangkeschedule.ui.settings.additional.MoreOptionsScreen
import com.shangkeschedule.ui.settings.additional.OpenSourceLicensesScreen
import com.shangkeschedule.ui.settings.additional.WidgetTroubleshootScreen
import com.shangkeschedule.ui.settings.appearance.AnimationSettingsScreen
import com.shangkeschedule.ui.settings.appearance.AppearanceSettingsScreen
import com.shangkeschedule.ui.settings.appearance.CourseColorSettingsScreen
import com.shangkeschedule.ui.settings.appearance.GlassBlurScreen
import com.shangkeschedule.ui.settings.appearance.NextCardSettingsScreen
import com.shangkeschedule.ui.settings.appearance.PersonalizedDisplayScreen
import com.shangkeschedule.ui.settings.appearance.ScheduleStyleSettingsScreen
import com.shangkeschedule.ui.settings.appearance.ThemeSettingsScreen
import com.shangkeschedule.ui.settings.backup.BackupScreen
import com.shangkeschedule.ui.settings.conversion.CourseTableConversionScreen
import com.shangkeschedule.ui.settings.course.AddEditCourseScreen
import com.shangkeschedule.ui.settings.coursemanagement.CourseInstanceListScreen
import com.shangkeschedule.ui.settings.coursemanagement.CourseNameListScreen
import com.shangkeschedule.ui.settings.coursetables.ManageCourseTablesScreen
import com.shangkeschedule.ui.settings.import.AiImportScreen
import com.shangkeschedule.ui.settings.import.ImportEntryScreen
import com.shangkeschedule.ui.settings.import.ImportSource
import com.shangkeschedule.ui.settings.notification.NotificationSettingsScreen
import com.shangkeschedule.ui.settings.profile.ProfileInfoScreen
import com.shangkeschedule.ui.settings.quickactions.delete.QuickDeleteScreen
import com.shangkeschedule.ui.settings.quickactions.tweaks.TweakScheduleScreen
import com.shangkeschedule.ui.settings.time.TimeSlotManagementScreen
import com.shangkeschedule.ui.share.CourseShareScreen
import com.shangkeschedule.ui.share.ThemeShareScreen
import com.shangkeschedule.ui.study.StudyProgressScreen
import com.shangkeschedule.ui.theme.ShangKeScheduleTheme
import com.shangkeschedule.ui.today.TodayScheduleScreen
import com.shangkeschedule.widget.WidgetRoute
import com.shangkeschedule.widget.WidgetRouteHandoff
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_go_to_settings
import shangkeschedule.shared.generated.resources.star_prompt_go
import shangkeschedule.shared.generated.resources.star_prompt_message
import shangkeschedule.shared.generated.resources.star_prompt_never
import shangkeschedule.shared.generated.resources.star_prompt_title
import shangkeschedule.shared.generated.resources.webview_semester_prompt_later
import shangkeschedule.shared.generated.resources.webview_semester_prompt_message
import shangkeschedule.shared.generated.resources.webview_semester_prompt_title

@Composable
fun App() {
    val viewModel: SettingsViewModel = koinViewModel()
    val gate by viewModel.startGate.collectAsStateWithLifecycle()
    val themeAppearance by viewModel.themeAppearance.collectAsStateWithLifecycle()

    val gateError = gate.error
    when {
        gateError != null -> {
            ShangKeScheduleTheme(appearance = themeAppearance) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppErrorState(
                            hint = gateError,
                            fillScreen = true,
                            onRetry = viewModel::retryLoad
                        )
                    }
                }
            }
        }

        gate.isReady -> {
            ShangKeScheduleTheme(appearance = themeAppearance) {
                val startDest = remember(gate.startScreen) {
                    when (gate.startScreen) {
                        StartScreen.COURSE_SCHEDULE -> Destination.CourseSchedule
                        StartScreen.TODAY_SCHEDULE -> Destination.TodaySchedule
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    AppNavigation(startDestination = startDest)
                    AppToastHost()
                }
            }
        }

        else -> {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ThemedLoadingIndicator()
                }
            }
        }
    }
}

@Composable
fun AppNavigation(startDestination: Destination) {
    val backStack = rememberNavBackStack(
        configuration = navSavedStateConfig,
        startDestination
    )

    val onNavigate: (Destination) -> Unit = remember(backStack) {
        { dest -> navigateInTabSegments(backStack, dest) }
    }
    val onBack: () -> Unit = remember(backStack) {
        { popWithinCurrentTabSegment(backStack) }
    }
    val onRemoveFlow: (Destination) -> Unit = remember(backStack) {
        { dest -> removeFlowInCurrentTabSegment(backStack, dest) }
    }

    // 外部选中文本导入（ACTION_PROCESS_TEXT）
    val pendingExternalText by ExternalTextImport.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingExternalText) {
        if (!pendingExternalText.isNullOrBlank()) {
            onNavigate(Destination.ImportEntry(ImportSource.TEXT))
        }
    }

    // 桌面组件点击一次性交接路由
    val pendingWidgetRoute by WidgetRouteHandoff.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingWidgetRoute) {
        val route = pendingWidgetRoute ?: return@LaunchedEffect
        val target: Destination = when (route) {
            WidgetRoute.SCHEDULE -> Destination.CourseSchedule
            WidgetRoute.AGENDA -> Destination.Schedule
            else -> Destination.TodaySchedule
        }
        onNavigate(target)
        WidgetRouteHandoff.clear()
    }

    val navTransitions = rememberAppNavTransitionSpecs()

    NavDisplay(
        backStack = backStack,
        onBack = onBack,
        transitionSpec = {
            navTransitions.push(
                fromMain = initialState.metadata[ShangKeNavMetadata.IsMainScreenKey] ?: false,
                toMain = targetState.metadata[ShangKeNavMetadata.IsMainScreenKey] ?: false
            )
        },
        popTransitionSpec = {
            navTransitions.pop(
                fromMain = initialState.metadata[ShangKeNavMetadata.IsMainScreenKey] ?: false,
                toMain = targetState.metadata[ShangKeNavMetadata.IsMainScreenKey] ?: false
            )
        },
        predictivePopTransitionSpec = {
            navTransitions.predictivePop(
                fromMain = initialState.metadata[ShangKeNavMetadata.IsMainScreenKey] ?: false,
                toMain = targetState.metadata[ShangKeNavMetadata.IsMainScreenKey] ?: false
            )
        },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        )
    ) { key ->
        val destination = key as Destination
        NavEntry(
            key = key,
            metadata = metadata {
                put(ShangKeNavMetadata.IsMainScreenKey, destination.isMainScreen)
            }
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                ScreenContent(
                    targetDest = destination,
                    onNavigate = onNavigate,
                    onBack = onBack,
                    onRemoveSelf = { onRemoveFlow(destination) }
                )
            }
        }
    }

    // Tab 根接管系统返回（v3.55.0）：维持「不跨 Tab 返回、不退出」，避免预测性返回预览与实际不一致
    val tabRootBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = tabRootBackState,
        isBackEnabled = backStack.size > 1 && backStack.lastOrNull() is Destination.MainDestination,
        onBackCompleted = { /* Tab 根：吞掉返回 */ }
    )

    StarPromptHost()
}

/**
 * GitHub Star 提示宿主：挂在 [AppNavigation] 根部，确保单会话仅检查一次，避免随 NavEntry 跳转重复查库。
 */
@Composable
private fun StarPromptHost() {
    val scope = rememberCoroutineScope()
    val appSettingsRepository: AppSettingsRepository = koinInject()
    val courseTableRepository: CourseTableRepository = koinInject()
    val uriHandler = LocalUriHandler.current
    var showStarPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runSuspendCatching {
            if (appSettingsRepository.getAppSettingsOnce().starPromptShown) return@runSuspendCatching
            val oldestTableAt = courseTableRepository.getAllCourseTables().first()
                .minOfOrNull { it.createdAt } ?: return@runSuspendCatching
            val ageDays = (Clock.System.now().toEpochMilliseconds() - oldestTableAt) / MILLIS_PER_DAY
            if (ageDays >= STAR_PROMPT_MIN_TABLE_AGE_DAYS) showStarPrompt = true
        }.onFailure { AppLog.w("App", "检查 Star 提示状态失败", it) }
    }

    if (showStarPrompt) {
        val dismissStarPrompt: () -> Unit = {
            showStarPrompt = false
            scope.launch {
                runSuspendCatching {
                    appSettingsRepository.updateStarPromptShown(true)
                }.onFailure { AppLog.w("App", "记录 Star 提示已展示失败", it) }
            }
        }
        AppAlertDialog(
            onDismissRequest = dismissStarPrompt,
            title = { Text(stringResource(Res.string.star_prompt_title)) },
            text = { Text(stringResource(Res.string.star_prompt_message)) },
            confirmButton = {
                AppDialogActions(
                    confirmText = stringResource(Res.string.star_prompt_go),
                    onConfirm = {
                        dismissStarPrompt()
                        uriHandler.openUriSafely(AppExternalLinks.GITHUB_REPO, "StarPromptHost")
                    },
                    dismissText = stringResource(Res.string.star_prompt_never),
                    onDismiss = dismissStarPrompt
                )
            },
            dismissButton = {}
        )
    }
}

/** K5：最早一张课表建满多少天后才展示「GitHub Star」引导（新用户不打扰）。 */
private const val STAR_PROMPT_MIN_TABLE_AGE_DAYS = 7L

/** K5：毫秒 / 天。 */
private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

@Composable
fun ScreenContent(
    targetDest: Destination,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    onRemoveSelf: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val courseConversionRepository: CourseConversionRepository = koinInject()
    val appSettingsRepository: AppSettingsRepository = koinInject()
    var showSemesterStartPrompt by remember { mutableStateOf(false) }

    fun handleImportSuccess(importedTableId: String? = null) {
        scope.launch {
            val currentTableId = runSuspendCatching {
                courseConversionRepository.getCurrentTableId()
            }.getOrNull()

            if (!importedTableId.isNullOrBlank() && importedTableId != currentTableId) {
                runSuspendCatching {
                    appSettingsRepository.updateCurrentCourseTableId(importedTableId)
                }.onFailure { AppLog.w("App", "切换到导入的新课表失败", it) }
            }

            val semesterStartSet = runSuspendCatching {
                courseConversionRepository.isSemesterStartDateSet()
            }.onFailure { AppLog.w("App", "检查开学日期设置状态失败", it) }
                .getOrDefault(false)

            if (semesterStartSet) {
                onNavigate(Destination.ManageCourseTables)
                onRemoveSelf()
            } else {
                // 弹窗挂在 ScreenContent 上，暂不摘栈，交给弹窗「去设置」分支再摘
                showSemesterStartPrompt = true
            }
        }
    }

    DestinationContent(
        targetDest = targetDest,
        onNavigate = onNavigate,
        onBack = onBack,
        onRemoveSelf = onRemoveSelf,
        onImportSuccess = ::handleImportSuccess
    )

    if (showSemesterStartPrompt) {
        val finishImportWithoutSemesterSettings: () -> Unit = {
            showSemesterStartPrompt = false
            onNavigate(Destination.ManageCourseTables)
            onRemoveSelf()
        }
        AppAlertDialog(
            onDismissRequest = finishImportWithoutSemesterSettings,
            title = { Text(stringResource(Res.string.webview_semester_prompt_title)) },
            text = { Text(stringResource(Res.string.webview_semester_prompt_message)) },
            confirmButton = {
                AppDialogActions(
                    confirmText = stringResource(Res.string.action_go_to_settings),
                    onConfirm = {
                        showSemesterStartPrompt = false
                        onNavigate(Destination.SemesterSettings)
                        onRemoveSelf()
                    },
                    dismissText = stringResource(Res.string.webview_semester_prompt_later),
                    onDismiss = finishImportWithoutSemesterSettings
                )
            },
            dismissButton = {}
        )
    }
}

@Composable
private fun DestinationContent(
    targetDest: Destination,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    onRemoveSelf: () -> Unit,
    onImportSuccess: (String?) -> Unit
) {
    // 兼容分支刻意引用已弃用的旧导入 Destination，仅用于解码升级前序列化的返回栈。
    @Suppress("DEPRECATION")
    when (targetDest) {
        Destination.CourseSchedule -> WeeklyScheduleScreen(onNavigate, onBack)
        Destination.Settings -> SettingsScreen(onNavigate, onBack)
        Destination.TodaySchedule -> TodayScheduleScreen(onNavigate, onBack)
        Destination.Schedule -> AgendaScreen(onNavigate, onBack)
        is Destination.TimeSlotSettings -> TimeSlotManagementScreen(onBack, targetDest.targetCourseTableId)
        Destination.SemesterSettings -> SemesterSettingsScreen(onBack)
        Destination.CoupleScheduleSettings -> CoupleScheduleSettingsScreen(onNavigate, onBack)
        Destination.CoupleFreeTime -> CoupleFreeTimeScreen(onBack = onBack)
        Destination.ManageCourseTables -> ManageCourseTablesScreen(onBack, onNavigate)
        is Destination.SchoolSelectionListScreen -> SchoolSelectionListScreen(
            onNavigate, onBack, purpose = targetDest.purpose
        )
        Destination.CourseTableConversion -> CourseTableConversionScreen(onNavigate, onBack)
        Destination.NotificationSettings -> NotificationSettingsScreen(onBack)
        Destination.MoreOptions -> MoreOptionsScreen(onNavigate, onBack)
        Destination.OpenSourceLicenses -> OpenSourceLicensesScreen(onBack)
        Destination.TweakSchedule -> TweakScheduleScreen(onBack)
        Destination.CourseManagementList -> CourseNameListScreen(onNavigate, onBack)
        Destination.AppearanceSettings -> AppearanceSettingsScreen(onBack, onNavigate)
        Destination.ThemeSettings -> ThemeSettingsScreen(onBack, onNavigate = onNavigate)
        Destination.ProfileInfo -> ProfileInfoScreen(onBack)
        Destination.ScheduleStyleSettings -> ScheduleStyleSettingsScreen(onBack)
        Destination.PersonalizedDisplay -> PersonalizedDisplayScreen(onBack, onNavigate)
        Destination.CourseColorSettings -> CourseColorSettingsScreen(onBack)
        Destination.GlassBlurSettings -> GlassBlurScreen(onBack)
        Destination.AnimationSettings -> AnimationSettingsScreen(onBack)
        Destination.NextCardSettings -> NextCardSettingsScreen(onBack)
        Destination.QuickDelete -> QuickDeleteScreen(onBack)
        Destination.BackupAndRestore -> BackupScreen(onBack)
        Destination.LanguageSettings -> LanguageSettingScreen(onBack)
        Destination.Feedback -> FeedbackScreen(onBack)
        is Destination.LegalDocument -> LegalDocumentScreen(targetDest.type, onBack)
        Destination.Grade -> GradeScreen(onNavigate, onBack)
        Destination.CertExam -> CertExamScreen(onNavigate, onBack)
        Destination.AdapterStatus -> AdapterStatusScreen(onBack)
        Destination.StudyProgress -> StudyProgressScreen(onNavigate, onBack)
        is Destination.CourseNote -> CourseNoteScreen(
            courseId = targetDest.courseId,
            courseName = targetDest.courseName,
            sectionLabel = targetDest.sectionLabel,
            onBack = onBack
        )
        Destination.CourseShare -> CourseShareScreen(onBack = onBack)
        Destination.ThemeShare -> ThemeShareScreen(onBack = onBack)
        Destination.WidgetTroubleshoot -> WidgetTroubleshootScreen(onBack = onBack)

        is Destination.ImportEntry -> ImportEntryScreen(
            onBack = onBack,
            onImportSuccess = onImportSuccess,
            source = targetDest.source
        )
        Destination.AiImport -> AiImportScreen(
            onBack = onBack,
            onNavigate = onNavigate
        )

        // 旧导入页：仅在系统恢复升级前保存的返回栈时命中，一律重定向到统一导入页
        is Destination.FileImportHub,
        is Destination.ExcelImport,
        is Destination.JsonFileImport,
        is Destination.TextFileImport -> ImportEntryScreen(
            onBack = onBack,
            onImportSuccess = onImportSuccess,
            source = ImportSource.FILE
        )

        is Destination.TextImportHub,
        is Destination.TextImportFormatPage,
        is Destination.ShareTextImport -> ImportEntryScreen(
            onBack = onBack,
            onImportSuccess = onImportSuccess,
            source = ImportSource.TEXT
        )

        is Destination.AiImageImport -> AiImportScreen(
            onBack = onBack,
            onNavigate = onNavigate
        )

        is Destination.AdapterSelection -> AdapterSelectionScreen(
            onNavigate, onBack, targetDest.schoolIds, targetDest.schoolName, targetDest.tabNumber,
            purpose = targetDest.purpose
        )
        is Destination.WebView -> WebViewScreen(
            onNavigate, onBack, targetDest.initialUrl, targetDest.assetJsPath, targetDest.forceDesktopMode,
            mode = targetDest.mode,
            onImportSucceeded = { onRemoveSelf() }
        )
        is Destination.AddEditCourse -> AddEditCourseScreen(
            onBack, targetDest.courseId, targetDest.targetCourseTableId
        )
        is Destination.CourseManagementDetail -> CourseInstanceListScreen(
            targetDest.courseName, onBack, onNavigate
        )
    }
}
