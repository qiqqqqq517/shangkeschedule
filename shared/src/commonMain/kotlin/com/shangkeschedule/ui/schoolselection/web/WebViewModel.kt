package com.shangkeschedule.ui.schoolselection.web

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.repository.AppSettingsRepository
import com.shangkeschedule.data.repository.CourseConversionRepository
import com.shangkeschedule.data.repository.CurriculumRepository
import com.shangkeschedule.data.repository.GradeRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okio.FileSystem
import okio.Path
import org.koin.core.annotation.KoinViewModel
import org.koin.core.annotation.Named

@KoinViewModel
class WebViewModel(
    val courseConversionRepository: CourseConversionRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val gradeRepository: GradeRepository,
    private val curriculumRepository: CurriculumRepository,
    @Named("FilesDir") val filesDir: Path,
    val fileSystem: FileSystem
) : ViewModel() {
    val isDeveloperModeEnabled: StateFlow<Boolean> = appSettingsRepository.getAppSettings()
        .map { it.developerModeEnabled }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    /** 读取已安装的适配脚本源码；不存在或读取失败返回 null。 */
    fun readAdapterJs(assetJsPath: String?): String? =
        readAdapterJsOrNull(fileSystem, filesDir, assetJsPath)

    /** 落库扫描到的成绩列表（保留本校绩点与课程性质）。 */
    internal suspend fun commitScannedGrades(
        items: List<ScannedGrade>,
        defaultSemester: String
    ) = commitScannedGradesToRepo(gradeRepository, items, defaultSemester)

    /** 合并学业钩子回传的培养方案要求与可选课程清单；返回导入的课程条数。 */
    internal suspend fun commitScannedStudy(payload: ScannedStudyPayload): Int =
        mergeScannedStudyPayload(appSettingsRepository, curriculumRepository, payload)
}
