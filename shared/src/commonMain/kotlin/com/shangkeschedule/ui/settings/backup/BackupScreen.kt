package com.shangkeschedule.ui.settings.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.ui.theme.SettingsPageMaxWidth
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.data.api.webdav.WebDavUrlValidation
import com.shangkeschedule.data.api.webdav.validateWebDavUrl
import com.shangkeschedule.tool.FileExportStatus
import com.shangkeschedule.tool.FileImportError
import com.shangkeschedule.tool.FileManagerCallbacks
import com.shangkeschedule.tool.MAX_BACKUP_ZIP_BYTES
import com.shangkeschedule.tool.rememberFileManager
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppRadioRow
import com.shangkeschedule.ui.components.AppSectionHeader
import com.shangkeschedule.ui.components.AppSwitch
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.theme.AccentTone
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.settings.SettingItem
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import okio.Buffer
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_confirm
import shangkeschedule.shared.generated.resources.action_reset
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.backup_err_local_read_failed
import shangkeschedule.shared.generated.resources.backup_err_local_zip_too_large
import shangkeschedule.shared.generated.resources.backup_target_local_zip
import shangkeschedule.shared.generated.resources.backup_target_webdav
import shangkeschedule.shared.generated.resources.backup_webdav_allow_insecure_confirm
import shangkeschedule.shared.generated.resources.backup_webdav_insecure_message
import shangkeschedule.shared.generated.resources.backup_webdav_insecure_title
import shangkeschedule.shared.generated.resources.backup_webdav_invalid_url
import shangkeschedule.shared.generated.resources.backup_webdav_legacy_insecure_warning
import shangkeschedule.shared.generated.resources.backup_webdav_prune_action
import shangkeschedule.shared.generated.resources.backup_webdav_snapshots_summary
import shangkeschedule.shared.generated.resources.cloud_24px
import shangkeschedule.shared.generated.resources.desc_backup_data
import shangkeschedule.shared.generated.resources.desc_restore_data
import shangkeschedule.shared.generated.resources.desc_webdav_connected
import shangkeschedule.shared.generated.resources.desc_webdav_auto_sync_disabled
import shangkeschedule.shared.generated.resources.desc_webdav_auto_sync_enabled
import shangkeschedule.shared.generated.resources.desc_webdav_auto_sync_unconfigured
import shangkeschedule.shared.generated.resources.desc_webdav_path_hint
import shangkeschedule.shared.generated.resources.desc_webdav_unconfigured
import shangkeschedule.shared.generated.resources.dialog_title_backup_target
import shangkeschedule.shared.generated.resources.dialog_title_config_webdav
import shangkeschedule.shared.generated.resources.dialog_title_confirm_restore
import shangkeschedule.shared.generated.resources.dialog_title_confirm_webdav_disconnect
import shangkeschedule.shared.generated.resources.dialog_text_confirm_restore
import shangkeschedule.shared.generated.resources.dialog_text_confirm_webdav_disconnect
import shangkeschedule.shared.generated.resources.dialog_title_restore_source
import shangkeschedule.shared.generated.resources.action_restore
import shangkeschedule.shared.generated.resources.download_24px
import shangkeschedule.shared.generated.resources.error_stream_open_failed
import shangkeschedule.shared.generated.resources.error_webdav_unconfigured
import shangkeschedule.shared.generated.resources.item_backup_data
import shangkeschedule.shared.generated.resources.item_backup_restore
import shangkeschedule.shared.generated.resources.item_restore_data
import shangkeschedule.shared.generated.resources.item_webdav_config
import shangkeschedule.shared.generated.resources.item_webdav_auto_sync
import shangkeschedule.shared.generated.resources.label_webdav_account
import shangkeschedule.shared.generated.resources.label_webdav_path
import shangkeschedule.shared.generated.resources.label_webdav_pwd_empty
import shangkeschedule.shared.generated.resources.label_webdav_pwd_saved
import shangkeschedule.shared.generated.resources.label_webdav_url
import shangkeschedule.shared.generated.resources.section_data_maintenance
import shangkeschedule.shared.generated.resources.section_service_config
import shangkeschedule.shared.generated.resources.sync_alt_24px
import shangkeschedule.shared.generated.resources.title_loading
import shangkeschedule.shared.generated.resources.toast_operation_failed
import shangkeschedule.shared.generated.resources.toast_operation_success
import shangkeschedule.shared.generated.resources.upload_24px
import kotlin.time.Clock

/**
 * 备份/恢复的目标媒介枚举
 */
enum class BackupTarget(val stringRes: StringResource) {
    WEBDAV(Res.string.backup_target_webdav),
    LOCAL_ZIP(Res.string.backup_target_local_zip)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showConfigDialog by remember { mutableStateOf(false) }
    var showBackupTargetDialog by remember { mutableStateOf(false) }
    var showRestoreTargetDialog by remember { mutableStateOf(false) }
    // 等用户确认后才真正执行的恢复目标（WebDAV / 本地 Zip）
    var pendingRestoreTarget by remember { mutableStateOf<BackupTarget?>(null) }
    // 解除 WebDAV 绑定的二次确认
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    // 待用户确认明文 HTTP 风险的 WebDAV 配置
    var pendingInsecureConfig by remember { mutableStateOf<List<String>?>(null) }

    val streamOpenFailedMsg = stringResource(Res.string.error_stream_open_failed)
    val backupTooLargeMsg = stringResource(Res.string.backup_err_local_zip_too_large)
    val backupReadFailedMsg = stringResource(Res.string.backup_err_local_read_failed)
    val webdavInvalidUrlMsg = stringResource(Res.string.backup_webdav_invalid_url)
    val webdavUnconfiguredMsg = stringResource(Res.string.error_webdav_unconfigured)
    val opSuccessMsg = stringResource(Res.string.toast_operation_success)
    val opFailedPrefix = stringResource(Res.string.toast_operation_failed, "")

    // 初始化 KMP 平台的 FileManager 回调（备份 ZIP 走带上限流式通道，导出按实际写入结果反馈）
    val fileManager = rememberFileManager(
        FileManagerCallbacks(
            onFileStreamImported = { tempPath, _, error ->
                scope.launch {
                    when {
                        tempPath != null -> viewModel.importFromLocalZipFile(tempPath.toPath())
                        error == FileImportError.CANCELLED -> Unit
                        error == FileImportError.TOO_LARGE -> snackbarHostState.showSnackbar(backupTooLargeMsg)
                        else -> snackbarHostState.showSnackbar(backupReadFailedMsg)
                    }
                }
            },
            onFileExportResult = { status ->
                viewModel.onLocalExportResult(status)
            }
        )
    )

    LaunchedEffect(state.baseUrl, state.legacyInsecureWarning) {
        if (state.baseUrl.isNotBlank() && !state.legacyInsecureWarning) {
            viewModel.refreshWebDavSnapshots()
        }
    }

    LaunchedEffect(state.testResult) {
        when (val result = state.testResult) {
            is TestResult.Error -> {
                snackbarHostState.showSnackbar(
                    message = opFailedPrefix + result.message,
                    duration = SnackbarDuration.Short
                )
            }
            is TestResult.PartialSuccess -> {
                // P1-15 静默降级显性化：部分模块缺失时明确提示用户
                snackbarHostState.showSnackbar(
                    message = result.message,
                    duration = SnackbarDuration.Long
                )
            }
            is TestResult.Success -> {
                snackbarHostState.showSnackbar(
                    message = opSuccessMsg,
                    duration = SnackbarDuration.Short
                )
            }
            TestResult.Idle -> {}
        }
    }

    Scaffold(
        topBar = {
            AppTopAppBar(
                title = { Text(stringResource(Res.string.item_backup_restore)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back)
                        )
                    }
                }
            )
        },
        snackbarHost = { com.shangkeschedule.ui.components.AppSnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = SettingsPageMaxWidth)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = appSpacing().pageHorizontal,
                    end = appSpacing().pageHorizontal,
                    top = appSpacing().pageTop,
                    bottom = appSpacing().contentBottom
                ),
            verticalArrangement = Arrangement.spacedBy(appSpacing().listGap)
        ) {
            if (state.isBusy || state.isTesting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            BackupMaintenanceCard(
                isBusy = state.isBusy,
                onBackupClick = { showBackupTargetDialog = true },
                onRestoreClick = { showRestoreTargetDialog = true }
            )

            BackupServiceConfigCard(
                state = state,
                onConfigClick = { showConfigDialog = true },
                onToggleAutoSync = { viewModel.setWebDavAutoSyncEnabled(it) },
                onPruneSnapshots = { viewModel.pruneWebDavSnapshots() }
            )
        }
        }
    }

    BackupDialogs(
        state = state,
        showConfigDialog = showConfigDialog,
        showBackupTargetDialog = showBackupTargetDialog,
        showRestoreTargetDialog = showRestoreTargetDialog,
        pendingRestoreTarget = pendingRestoreTarget,
        showDisconnectConfirm = showDisconnectConfirm,
        pendingInsecureConfig = pendingInsecureConfig,
        webdavInvalidUrlMsg = webdavInvalidUrlMsg,
        webdavUnconfiguredMsg = webdavUnconfiguredMsg,
        onDismissConfig = { showConfigDialog = false },
        onRequestDisconnect = {
            showConfigDialog = false
            showDisconnectConfirm = true
        },
        onRequestInsecureConfirm = { cfg ->
            showConfigDialog = false
            pendingInsecureConfig = cfg
        },
        onDismissBackupTarget = { showBackupTargetDialog = false },
        onDismissRestoreTarget = { showRestoreTargetDialog = false },
        onSelectPendingRestore = { pendingRestoreTarget = it },
        onDismissPendingRestore = { pendingRestoreTarget = null },
        onDismissDisconnectConfirm = { showDisconnectConfirm = false },
        onDismissInsecureConfirm = { pendingInsecureConfig = null },
        onTestWebDav = { u, n, p, r, allowInsecureHttp ->
            viewModel.testWebDavConnection(u, n, p, r, allowInsecureHttp = allowInsecureHttp)
        },
        onBackupWebDav = { viewModel.backupToWebDav() },
        onExportLocalZip = {
            scope.launch {
                val buffer = Buffer()
                if (!viewModel.exportToLocalZip(buffer)) return@launch
                val bytes = buffer.readByteArray()
                if (bytes.isEmpty()) {
                    snackbarHostState.showSnackbar(streamOpenFailedMsg)
                    return@launch
                }
                val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                val year = now.year
                val month = now.month.number.toString().padStart(2, '0')
                val day = now.day.toString().padStart(2, '0')
                fileManager.exportFile("ShangKe_Backup_${year}${month}${day}.zip", bytes)
            }
        },
        onRestoreWebDav = { viewModel.restoreFromWebDav() },
        onPickLocalZip = { fileManager.importFileStream(listOf("zip"), MAX_BACKUP_ZIP_BYTES) },
        onDisconnectWebDav = { viewModel.disconnectWebDav() },
        onShowMessage = { message -> scope.launch { snackbarHostState.showSnackbar(message) } }
    )
}

@Composable
private fun BackupMaintenanceCard(
    isBusy: Boolean,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit
) {
    CardGroup(title = stringResource(Res.string.section_data_maintenance)) {
        MenuActionItem(
            title = stringResource(Res.string.item_backup_data),
            subtitle = stringResource(Res.string.desc_backup_data),
            icon = vectorResource(Res.drawable.upload_24px),
            enabled = !isBusy,
            onClick = onBackupClick
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = appSpacing().pageHorizontal),
            color = appColors().divider,
            thickness = 0.5.dp
        )
        MenuActionItem(
            title = stringResource(Res.string.item_restore_data),
            subtitle = stringResource(Res.string.desc_restore_data),
            icon = vectorResource(Res.drawable.download_24px),
            enabled = !isBusy,
            onClick = onRestoreClick
        )
    }
}

@Composable
private fun BackupServiceConfigCard(
    state: BackupUiState,
    onConfigClick: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onPruneSnapshots: () -> Unit
) {
    val autoSyncEnabled = state.baseUrl.isNotBlank() && !state.legacyInsecureWarning && !state.isBusy
    CardGroup(title = stringResource(Res.string.section_service_config)) {
        MenuActionItem(
            title = stringResource(Res.string.item_webdav_config),
            subtitle = when {
                state.baseUrl.isBlank() -> stringResource(Res.string.desc_webdav_unconfigured)
                state.legacyInsecureWarning -> stringResource(Res.string.backup_webdav_legacy_insecure_warning)
                else -> stringResource(Res.string.desc_webdav_connected, state.baseUrl)
            },
            icon = vectorResource(Res.drawable.cloud_24px),
            onClick = onConfigClick
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = appSpacing().pageHorizontal),
            color = appColors().divider,
            thickness = 0.5.dp
        )
        SettingItem(
            title = stringResource(Res.string.item_webdav_auto_sync),
            subtitle = when {
                state.baseUrl.isBlank() -> stringResource(Res.string.desc_webdav_auto_sync_unconfigured)
                state.legacyInsecureWarning -> stringResource(Res.string.backup_webdav_legacy_insecure_warning)
                state.autoSyncEnabled -> stringResource(Res.string.desc_webdav_auto_sync_enabled)
                else -> stringResource(Res.string.desc_webdav_auto_sync_disabled)
            },
            leadingIcon = vectorResource(Res.drawable.sync_alt_24px),
            onClick = if (autoSyncEnabled) {
                { onToggleAutoSync(!state.autoSyncEnabled) }
            } else {
                null
            },
            trailingContent = {
                AppSwitch(
                    checked = state.autoSyncEnabled,
                    onCheckedChange = if (autoSyncEnabled) onToggleAutoSync else null,
                    enabled = autoSyncEnabled
                )
            }
        )
        val summary = state.snapshotSummary
        if (state.baseUrl.isNotBlank() && !state.legacyInsecureWarning && summary != null) {
            val sizeMb = ((summary.totalBytes / (1024.0 * 1024.0)) * 10.0).toInt() / 10.0
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = appSpacing().pageHorizontal),
                color = appColors().divider,
                thickness = 0.5.dp
            )
            MenuActionItem(
                title = stringResource(Res.string.backup_webdav_prune_action),
                subtitle = stringResource(
                    Res.string.backup_webdav_snapshots_summary,
                    summary.snapshots.size,
                    "${sizeMb} MiB"
                ),
                icon = vectorResource(Res.drawable.cloud_24px),
                enabled = !state.isBusy,
                onClick = onPruneSnapshots
            )
        }
    }
}

@Composable
private fun BackupDialogs(
    state: BackupUiState,
    showConfigDialog: Boolean,
    showBackupTargetDialog: Boolean,
    showRestoreTargetDialog: Boolean,
    pendingRestoreTarget: BackupTarget?,
    showDisconnectConfirm: Boolean,
    pendingInsecureConfig: List<String>?,
    webdavInvalidUrlMsg: String,
    webdavUnconfiguredMsg: String,
    onDismissConfig: () -> Unit,
    onRequestDisconnect: () -> Unit,
    onRequestInsecureConfirm: (List<String>) -> Unit,
    onDismissBackupTarget: () -> Unit,
    onDismissRestoreTarget: () -> Unit,
    onSelectPendingRestore: (BackupTarget) -> Unit,
    onDismissPendingRestore: () -> Unit,
    onDismissDisconnectConfirm: () -> Unit,
    onDismissInsecureConfirm: () -> Unit,
    onTestWebDav: (String, String, String, String, Boolean) -> Unit,
    onBackupWebDav: () -> Unit,
    onExportLocalZip: () -> Unit,
    onRestoreWebDav: () -> Unit,
    onPickLocalZip: () -> Unit,
    onDisconnectWebDav: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    if (showConfigDialog) {
        WebDavConfigDialog(
            state = state,
            onDismiss = onDismissConfig,
            onSave = { u, n, p, r ->
                when (validateWebDavUrl(u, allowInsecureHttp = false)) {
                    WebDavUrlValidation.ValidHttps, WebDavUrlValidation.ValidAllowedHttp -> {
                        onTestWebDav(u, n, p, r, false)
                        onDismissConfig()
                    }
                    is WebDavUrlValidation.RequiresInsecureConfirmation -> {
                        onRequestInsecureConfirm(listOf(u, n, p, r))
                    }
                    WebDavUrlValidation.Invalid -> {
                        onDismissConfig()
                        onShowMessage(webdavInvalidUrlMsg)
                    }
                }
            },
            onDisconnect = onRequestDisconnect
        )
    }

    if (showBackupTargetDialog) {
        TargetSelectionDialog(
            title = stringResource(Res.string.dialog_title_backup_target),
            onDismiss = onDismissBackupTarget,
            onTargetSelected = { target ->
                onDismissBackupTarget()
                when (target) {
                    BackupTarget.WEBDAV -> {
                        if (state.baseUrl.isNotBlank()) onBackupWebDav()
                        else onShowMessage(webdavUnconfiguredMsg)
                    }
                    BackupTarget.LOCAL_ZIP -> onExportLocalZip()
                }
            }
        )
    }

    if (showRestoreTargetDialog) {
        TargetSelectionDialog(
            title = stringResource(Res.string.dialog_title_restore_source),
            onDismiss = onDismissRestoreTarget,
            onTargetSelected = { target ->
                onDismissRestoreTarget()
                when (target) {
                    BackupTarget.WEBDAV -> {
                        if (state.baseUrl.isNotBlank()) onSelectPendingRestore(target)
                        else onShowMessage(webdavUnconfiguredMsg)
                    }
                    BackupTarget.LOCAL_ZIP -> onSelectPendingRestore(target)
                }
            }
        )
    }

    // 恢复前的二次确认（WebDAV / 本地 Zip 共用，覆盖当前课表数据不可撤销）
    pendingRestoreTarget?.let { target ->
        AppDangerDialog(
            onDismissRequest = onDismissPendingRestore,
            title = stringResource(Res.string.dialog_title_confirm_restore),
            text = stringResource(Res.string.dialog_text_confirm_restore),
            confirmText = stringResource(Res.string.action_restore),
            onConfirm = {
                onDismissPendingRestore()
                when (target) {
                    BackupTarget.WEBDAV -> onRestoreWebDav()
                    BackupTarget.LOCAL_ZIP -> onPickLocalZip()
                }
            }
        )
    }

    // 解除 WebDAV 绑定的二次确认
    if (showDisconnectConfirm) {
        AppDangerDialog(
            onDismissRequest = onDismissDisconnectConfirm,
            title = stringResource(Res.string.dialog_title_confirm_webdav_disconnect),
            text = stringResource(Res.string.dialog_text_confirm_webdav_disconnect),
            confirmText = stringResource(Res.string.action_confirm),
            onConfirm = {
                onDisconnectWebDav()
                onDismissConfig()
                onDismissDisconnectConfirm()
            }
        )
    }

    // 明文 HTTP WebDAV 风险二次确认（默认要求 HTTPS）
    pendingInsecureConfig?.let { cfg ->
        AppDangerDialog(
            onDismissRequest = onDismissInsecureConfirm,
            title = stringResource(Res.string.backup_webdav_insecure_title),
            text = stringResource(Res.string.backup_webdav_insecure_message),
            confirmText = stringResource(Res.string.backup_webdav_allow_insecure_confirm),
            onConfirm = {
                onDismissInsecureConfirm()
                onTestWebDav(cfg[0], cfg[1], cfg[2], cfg[3], true)
            }
        )
    }
}

@Composable
fun CardGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    // 统一分区语言：AppSectionHeader + 白色 AppCard（与设置二级页 SectionCard 同构）
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppSectionHeader(title)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                // 内容 16dp 水平缩进（与 SectionCard 一致）：图标 chip / chevron 不贴卡片边缘
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = appSpacing().pageHorizontal),
                content = content
            )
        }
    }
}

@Composable
fun MenuActionItem(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: AccentTone = AccentTone.PRIMARY,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    // 行组件统一委托 SettingItem（标题 16sp SemiBold + 副标题 13sp + 语义 IconChip + chevron）
    SettingItem(
        title = title,
        subtitle = subtitle,
        leadingIcon = icon,
        accent = accent,
        onClick = if (enabled) onClick else null
    )
}

@Composable
fun TargetSelectionDialog(
    title: String,
    onDismiss: () -> Unit,
    onTargetSelected: (BackupTarget) -> Unit
) {
    var selectedTarget by remember { mutableStateOf(BackupTarget.entries.first()) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                BackupTarget.entries.forEach { target ->
                    val isSelected = target == selectedTarget
                    AppRadioRow(
                        text = stringResource(target.stringRes),
                        selected = isSelected,
                        onClick = { selectedTarget = target }
                    )
                }
            }
        },
        confirmButton = {
            // 统一操作区：取消灰字 + 确认主色胶囊（AppDialogActions）
            AppDialogActions(
                confirmText = stringResource(Res.string.action_confirm),
                onConfirm = { onTargetSelected(selectedTarget) },
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}

@Composable
fun WebDavConfigDialog(
    state: BackupUiState,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
    onDisconnect: () -> Unit
) {
    var inputUrl by remember { mutableStateOf(state.baseUrl) }
    var inputUsername by remember { mutableStateOf(state.username) }
    var inputPassword by remember { mutableStateOf("") }
    var inputRootPath by remember { mutableStateOf(state.rootPath) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.dialog_title_config_webdav)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 统一柔和填充输入框（AppTextField）
                AppTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    label = stringResource(Res.string.label_webdav_url),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AppTextField(
                    value = inputUsername,
                    onValueChange = { inputUsername = it },
                    label = stringResource(Res.string.label_webdav_account),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AppTextField(
                    value = inputPassword,
                    onValueChange = { inputPassword = it },
                    label = if (state.hasSavedPassword) stringResource(Res.string.label_webdav_pwd_saved)
                    else stringResource(Res.string.label_webdav_pwd_empty),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AppTextField(
                    value = inputRootPath,
                    onValueChange = { inputRootPath = it },
                    label = stringResource(Res.string.label_webdav_path),
                    supportingText = { Text(stringResource(Res.string.desc_webdav_path_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            // 统一操作区：确认主色胶囊；「解除绑定」为破坏性次要操作，以灰字呈现避免误触
            AppDialogActions(
                confirmText = if (state.isTesting) stringResource(Res.string.title_loading)
                else stringResource(Res.string.action_confirm),
                onConfirm = { onSave(inputUrl, inputUsername, inputPassword, inputRootPath) },
                confirmEnabled = !state.isTesting,
                dismissText = stringResource(Res.string.action_reset),
                onDismiss = {
                    onDisconnect()
                    onDismiss()
                }
            )
        },
        dismissButton = {}
    )
}
