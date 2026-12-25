package com.shangkeschedule.ui.schoolselection.web

import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.model.CreditRequirement
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseConversionRepository
import com.shangkeschedule.data.repository.CurriculumRepository
import com.shangkeschedule.data.repository.GradeRepository
import com.shangkeschedule.tool.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path

private val EMPTY_SCHEME_REGEX = Regex("^https?:///?$", RegexOption.IGNORE_CASE)

/** 判断地址栏输入是否满足提交条件（协议头后须有主机名）。 */
internal fun isValidEditableWebUrl(input: String): Boolean {
    val t = input.trim()
    return t.isNotBlank() && !t.startsWith("about:") &&
        !EMPTY_SCHEME_REGEX.matches(t)
}

/** 规范化用户输入的 URL（缺少协议头时默认补 https://）。 */
internal fun normalizeWebUrl(query: String): String? {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return null
    return if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
        "https://$trimmed"
    } else {
        trimmed
    }
}

/** 读取已安装的适配脚本源码；不存在或读取失败返回 null。 */
internal fun readAdapterJsOrNull(
    fileSystem: FileSystem,
    filesDir: Path,
    assetJsPath: String?
): String? {
    val jsPath = assetJsPath ?: return null
    val jsFilePath = filesDir / "repo" / "schools" / "resources" / jsPath
    return runCatching {
        if (fileSystem.exists(jsFilePath)) {
            fileSystem.read(jsFilePath) { readUtf8() }
        } else {
            null
        }
    }.getOrNull()
}

/** 落库扫描到的成绩列表（保留本校绩点与课程性质）。 */
internal suspend fun commitScannedGradesToRepo(
    gradeRepository: GradeRepository,
    items: List<ScannedGrade>,
    defaultSemester: String
) {
    gradeRepository.importGrades(
        items.map { item ->
            gradeRepository.buildGrade(
                semester = item.semester?.trim().takeUnless { it.isNullOrEmpty() } ?: defaultSemester,
                courseName = item.courseName,
                credit = item.credit,
                scoreText = item.scoreText,
                source = Grade.SOURCE_IMPORT,
                gradePoint = item.gradePoint,
                category = item.category
            )
        }
    )
}

/**
 * 合并学业钩子回传的培养方案要求与可选课程清单；返回导入的课程条数。
 */
internal suspend fun mergeScannedStudyPayload(
    appSettingsRepository: AppSettingsRepository,
    curriculumRepository: CurriculumRepository,
    payload: ScannedStudyPayload
): Int {
    appSettingsRepository.mutateCreditRequirements { current ->
        val incoming = payload.requirements.filter { it.category.isNotBlank() }
        val incomingKeys = incoming.map { it.category.trim() }.toSet()
        val kept = current.filter { it.category.trim() !in incomingKeys }
        kept + incoming.map {
            CreditRequirement(
                category = it.category.trim(),
                requiredCredits = it.requiredCredits.coerceIn(0.0, CreditRequirement.MAX_REQUIRED_CREDITS),
                requiredCourses = it.requiredCourses
                    ?.takeIf { count -> count > 0 }
                    ?.coerceAtMost(CreditRequirement.MAX_REQUIRED_COURSES)
            )
        }
    }
    val courses = payload.courses.filter { it.courseName.isNotBlank() }
    if (courses.isNotEmpty()) {
        curriculumRepository.importCourses(
            courses.map {
                curriculumRepository.buildCourse(
                    courseName = it.courseName,
                    category = it.category,
                    credit = it.credit,
                    suggestedTerm = it.suggestedTerm,
                    source = CurriculumCourse.SOURCE_IMPORT
                )
            }
        )
    }
    return courses.size
}

/**
 * 先探测适配脚本是否声明指定能力钩子，存在即开始桥接扫描并注入调用，否则走回落回调。
 */
internal fun probeAndInvokeAdapterHook(
    webViewController: WebViewController,
    bridgeHandler: WebBridgeHandler,
    adapterCode: String,
    hookName: String,
    action: String,
    onMissing: () -> Unit
) {
    webViewController.evaluateJavascript(
        buildAdapterHookProbeScript(adapterCode, hookName)
    ) { probe ->
        if (probe?.trim('"') == "present") {
            bridgeHandler.beginAdapterScan(action)
            webViewController.executeScript(
                buildAdapterHookInvokeScript(adapterCode, hookName, action)
            )
        } else {
            onMissing()
        }
    }
}

/** 构造 WebView 桥接处理器（封装导入完成后的路由判定）。 */
internal fun createWebViewBridgeHandler(
    coroutineScope: CoroutineScope,
    uiEventChannel: Channel<WebUiEvent>,
    courseConversionRepository: CourseConversionRepository,
    webViewController: WebViewController,
    getImportRunState: () -> ImportRunState,
    onImportStateChanged: (ImportRunState) -> Unit,
    onNavigateSchedule: () -> Unit,
    onNavigateSemesterSettings: () -> Unit,
    onImportSucceeded: () -> Unit,
    onAdapterScanDelivered: (String, String) -> Unit,
    onAdapterScanFailed: (String) -> Unit,
    onAdapterScanTimeout: (String) -> Unit
): WebBridgeHandler = WebBridgeHandler(
    coroutineScope = coroutineScope,
    uiEventChannel = uiEventChannel,
    courseConversionRepository = courseConversionRepository,
    onTaskCompleted = {
        coroutineScope.launch {
            val semesterStartSet = runSuspendCatching {
                courseConversionRepository.isSemesterStartDateSet()
            }.getOrDefault(false)
            when (getImportRunState()) {
                is ImportRunState.Succeeded -> {
                    if (semesterStartSet) {
                        onNavigateSchedule()
                    } else {
                        onNavigateSemesterSettings()
                    }
                    onImportSucceeded()
                }
                is ImportRunState.Failed -> Unit
                else -> {
                    if (semesterStartSet) {
                        onNavigateSchedule()
                    } else {
                        onNavigateSemesterSettings()
                    }
                }
            }
        }
    },
    evaluateJs = { script, callback -> webViewController.evaluateJavascript(script, callback) },
    onImportStateChanged = onImportStateChanged,
    onAdapterScanDelivered = onAdapterScanDelivered,
    onAdapterScanFailed = onAdapterScanFailed,
    onAdapterScanTimeout = onAdapterScanTimeout
)
