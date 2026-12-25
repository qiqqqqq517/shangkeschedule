package com.shangkeschedule.ui.settings.conversion

import org.jetbrains.compose.resources.getString
import shangkeschedule.shared.generated.resources.Res

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.di.AppStorage
import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.repository.CourseConversionRepository
import com.shangkeschedule.tool.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.SYSTEM
import org.koin.core.annotation.KoinViewModel
import shangkeschedule.shared.generated.resources.error_export_failed
import shangkeschedule.shared.generated.resources.error_export_table_not_found
import shangkeschedule.shared.generated.resources.error_ics_export_data_failed
import shangkeschedule.shared.generated.resources.error_sync_calendar_failed
import shangkeschedule.shared.generated.resources.toast_sync_calendar_success
import shangkeschedule.shared.generated.resources.*

/**
 * 课表导入/导出界面的 ViewModel。
 * 负责处理跨平台课表数据的导入、导出、日历同步等业务逻辑，并通过状态与一次性事件与 UI 交互。
 */
@KoinViewModel
class CourseTableConversionViewModel(
    private val courseConversionRepository: CourseConversionRepository,
    private val appStorage: AppStorage
) : ViewModel() {

    // UI 状态流：维护界面加载状态及各类对话框的显隐控制
    private val _uiState = MutableStateFlow(ConversionUiState())
    val uiState = _uiState.asStateFlow()

    // UI 事件通道：用于向前端发送一次性副作用事件（如拉起文件选择器、弹出提示消息等）
    private val _events = Channel<ConversionEvent>()
    val events = _events.receiveAsFlow()

    /**
     * 点击导出 JSON 按钮：显示导出选择对话框并指定类型为 JSON
     */
    fun onExportClick() {
        _uiState.update {
            it.copy(showExportTableDialog = true, exportType = ExportType.JSON)
        }
    }

    /**
     * 点击导出 ICS 按钮：显示导出选择对话框并指定类型为 ICS
     */
    fun onExportIcsClick() {
        _uiState.update {
            it.copy(showExportTableDialog = true, exportType = ExportType.ICS)
        }
    }

    /**
     * 关闭所有弹窗对话框
     */
    fun dismissDialog() {
        _uiState.update {
            it.copy(showImportTableDialog = false, showExportTableDialog = false)
        }
    }

    /**
     * 当用户在弹窗中选择具体某张课表进行导入时触发
     */
    fun onImportTableSelected(tableId: String) {
        viewModelScope.launch {
            _events.send(ConversionEvent.LaunchImportFilePicker(tableId))
            dismissDialog()
        }
    }

    /**
     * 当用户在弹窗中确认导出课表时触发（根据当前 exportType 区分 JSON 或 ICS）
     */
    fun onExportTableSelected(tableId: String, alarmMinutes: Int?) {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                if (_uiState.value.exportType == ExportType.JSON) {
                    val jsonModel = courseConversionRepository.exportCourseTableToJson(tableId)
                    if (jsonModel != null) {
                        val jsonString = CourseImportExport.json.encodeToString(
                            CourseImportExport.CourseTableExportModel.serializer(),
                            jsonModel
                        )
                        _events.send(ConversionEvent.LaunchExportFileCreator(jsonString))
                    } else {
                        val message = getString(Res.string.error_export_table_not_found)
                        _events.send(ConversionEvent.ShowMessage(message))
                    }
                } else if (_uiState.value.exportType == ExportType.ICS) {
                    val icsContent = courseConversionRepository.exportToIcsString(tableId, alarmMinutes)
                    if (icsContent != null) {
                        _events.send(ConversionEvent.LaunchExportIcsFileCreator(icsContent))
                    } else {
                        val message = getString(Res.string.error_ics_export_data_failed)
                        _events.send(ConversionEvent.ShowMessage(message))
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorMessage = e.message ?: ""
                val message = getString(Res.string.error_export_failed, errorMessage)
                _events.send(ConversionEvent.ShowMessage(message))
            } finally {
                _uiState.update { it.copy(isLoading = false) }
                dismissDialog()
            }
        }
    }

    /**
     * 在 IO 线程将待分享的导出文件写入缓存目录，返回绝对路径；失败返回 null。
     */
    suspend fun writeShareTempFile(fileName: String, bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val shareTempDir = appStorage.cacheDir / "share_temp"
            val tempFilePath = shareTempDir / fileName
            FileSystem.SYSTEM.createDirectories(shareTempDir)
            FileSystem.SYSTEM.write(tempFilePath) {
                write(bytes)
            }
            tempFilePath.toString()
        }.getOrNull()
    }

    /**
     * 点击同步到系统日历按钮触发的逻辑
     */
    fun onSyncToCalendarClick() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val success = courseConversionRepository.syncCurrentTableToSystemCalendar()
                val message = if (success) {
                    getString(Res.string.toast_sync_calendar_success)
                } else {
                    getString(Res.string.error_sync_calendar_failed)
                }
                _events.send(ConversionEvent.ShowMessage(message))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                val message = getString(Res.string.error_sync_calendar_failed)
                _events.send(ConversionEvent.ShowMessage(message))
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }
}

/**
 * 课表转换界面的 UI 状态数据类
 */
data class ConversionUiState(
    val isLoading: Boolean = false,
    val showImportTableDialog: Boolean = false,
    val showExportTableDialog: Boolean = false,
    val exportType: ExportType = ExportType.NONE
)

/**
 * 导出类型枚举
 */
enum class ExportType {
    NONE,
    JSON,
    ICS
}

/**
 * 界面一次性副作用事件密封类
 */
sealed class ConversionEvent {
    data class LaunchImportFilePicker(val tableId: String) : ConversionEvent()
    data class LaunchExportFileCreator(val jsonContent: String) : ConversionEvent()
    data class LaunchExportIcsFileCreator(val icsContent: String) : ConversionEvent()
    data class ShowMessage(val message: String) : ConversionEvent()
}
