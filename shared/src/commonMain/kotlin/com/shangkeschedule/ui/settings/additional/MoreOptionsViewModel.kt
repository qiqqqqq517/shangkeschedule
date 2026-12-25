package com.shangkeschedule.ui.settings.additional

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.api.UpdateCheckClient
import com.shangkeschedule.data.api.UpdateCheckResult
import com.shangkeschedule.data.api.UpdateFailureKind
import com.shangkeschedule.data.api.UpdateManifest
import com.shangkeschedule.tool.AdapterRemoteUpdater
import com.shangkeschedule.tool.AdapterSyncResult
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.KoinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.adapter_remote_update_failed
import shangkeschedule.shared.generated.resources.sync_status_disabled
import shangkeschedule.shared.generated.resources.sync_status_failed
import shangkeschedule.shared.generated.resources.sync_status_up_to_date
import shangkeschedule.shared.generated.resources.sync_status_updated
import shangkeschedule.shared.generated.resources.update_check_available
import shangkeschedule.shared.generated.resources.update_check_failed_http
import shangkeschedule.shared.generated.resources.update_check_failed_network
import shangkeschedule.shared.generated.resources.update_check_failed_parse
import shangkeschedule.shared.generated.resources.update_check_failed_payload
import shangkeschedule.shared.generated.resources.update_check_up_to_date

/**
 * 「更多选项」页维护与更新检查状态。
 */
data class MoreOptionsUiState(
    val adapterSyncing: Boolean = false,
    val adapterSyncStatusText: String? = null,
    val checkingUpdate: Boolean = false,
    val updateStatusText: String? = null,
    val pendingUpdate: UpdateManifest? = null
)

/**
 * 「更多选项」页 ViewModel：
 * 承接教务适配远程同步与应用版本检查，将网络请求生命周期从 Composable 收敛至 viewModelScope。
 */
@KoinViewModel
class MoreOptionsViewModel(
    private val adapterRemoteUpdater: AdapterRemoteUpdater,
    private val updateCheckClient: UpdateCheckClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(MoreOptionsUiState())
    val uiState: StateFlow<MoreOptionsUiState> = _uiState.asStateFlow()

    val currentVersionName: String
        get() = updateCheckClient.currentVersionName

    val currentVersionCode: Int
        get() = updateCheckClient.currentVersionCode

    fun triggerAdapterSync() {
        if (_uiState.value.adapterSyncing) return
        _uiState.update { it.copy(adapterSyncing = true, adapterSyncStatusText = null) }
        viewModelScope.launch {
            val text = runSuspendCatching {
                when (val result = adapterRemoteUpdater.sync()) {
                    is AdapterSyncResult.Updated ->
                        getString(Res.string.sync_status_updated, result.fileCount)
                    AdapterSyncResult.UpToDate -> getString(Res.string.sync_status_up_to_date)
                    AdapterSyncResult.Disabled -> getString(Res.string.sync_status_disabled)
                    is AdapterSyncResult.VerificationFailed ->
                        getString(Res.string.adapter_remote_update_failed)
                    is AdapterSyncResult.PartiallyUpdated ->
                        getString(Res.string.sync_status_updated, result.updated)
                    is AdapterSyncResult.Failed -> getString(Res.string.sync_status_failed)
                }
            }.getOrElse { error ->
                AppLog.w(TAG, "手动同步教务适配失败", error)
                runSuspendCatching { getString(Res.string.sync_status_failed) }.getOrNull()
            }
            _uiState.update { it.copy(adapterSyncing = false, adapterSyncStatusText = text) }
            if (text != null) {
                ToastManager.show(text)
            }
        }
    }

    fun triggerUpdateCheck() {
        if (_uiState.value.checkingUpdate) return
        _uiState.update { it.copy(checkingUpdate = true, updateStatusText = null) }
        viewModelScope.launch {
            var discoveredManifest: UpdateManifest? = null
            val text = runSuspendCatching {
                when (val result = updateCheckClient.check()) {
                    is UpdateCheckResult.UpToDate ->
                        getString(Res.string.update_check_up_to_date, result.versionName)
                    is UpdateCheckResult.UpdateAvailable -> {
                        discoveredManifest = result.manifest
                        getString(Res.string.update_check_available, result.manifest.versionName)
                    }
                    is UpdateCheckResult.Failed -> when (result.kind) {
                        UpdateFailureKind.NETWORK -> getString(Res.string.update_check_failed_network)
                        UpdateFailureKind.HTTP ->
                            getString(Res.string.update_check_failed_http, result.httpCode)
                        UpdateFailureKind.PARSE -> getString(Res.string.update_check_failed_parse)
                        UpdateFailureKind.INCOMPLETE -> getString(Res.string.update_check_failed_payload)
                    }
                }
            }.getOrElse { error ->
                AppLog.w(TAG, "检查应用更新失败", error)
                runSuspendCatching { getString(Res.string.update_check_failed_network) }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    checkingUpdate = false,
                    updateStatusText = text,
                    pendingUpdate = discoveredManifest ?: it.pendingUpdate
                )
            }
            if (text != null) {
                ToastManager.show(text)
            }
        }
    }

    fun dismissPendingUpdate() {
        _uiState.update { it.copy(pendingUpdate = null) }
    }

    private companion object {
        const val TAG = "MoreOptionsViewModel"
    }
}
