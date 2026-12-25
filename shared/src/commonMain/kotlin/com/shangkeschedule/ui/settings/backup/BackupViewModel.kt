package com.shangkeschedule.ui.settings.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shangkeschedule.data.api.webdav.WebDavConfig
import com.shangkeschedule.data.api.webdav.WebDavUrlValidation
import com.shangkeschedule.data.api.webdav.validateWebDavUrl
import com.shangkeschedule.data.repository.ApiConfigRepository
import com.shangkeschedule.data.repository.AppBackupPackage
import com.shangkeschedule.data.repository.BackupMeta
import com.shangkeschedule.data.repository.BackupModule
import com.shangkeschedule.data.repository.BackupRepository
import com.shangkeschedule.data.repository.WebDavStorageSummary
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.FileExportStatus
import com.shangkeschedule.tool.MAX_BACKUP_ZIP_BYTES
import com.shangkeschedule.tool.ZipUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import okio.buffer
import okio.openZip
import okio.use
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.KoinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.backup_err_connect_failed
import shangkeschedule.shared.generated.resources.backup_err_corrupted
import shangkeschedule.shared.generated.resources.backup_err_empty
import shangkeschedule.shared.generated.resources.backup_err_local_export_failed
import shangkeschedule.shared.generated.resources.backup_err_local_zip_too_large
import shangkeschedule.shared.generated.resources.backup_err_missing_modules
import shangkeschedule.shared.generated.resources.backup_err_restore_failed_prefix
import shangkeschedule.shared.generated.resources.backup_err_upload_failed
import shangkeschedule.shared.generated.resources.backup_warn_restore_partial
import shangkeschedule.shared.generated.resources.backup_webdav_invalid_url
import shangkeschedule.shared.generated.resources.backup_webdav_legacy_insecure_warning
import shangkeschedule.shared.generated.resources.backup_webdav_prune_done
import shangkeschedule.shared.generated.resources.error_op_failed
import shangkeschedule.shared.generated.resources.error_webdav_unconfigured
import kotlin.random.Random

/**
 * 备份与恢复界面的 UI 状态定义
 *
 * @property baseUrl WebDAV 服务器地址
 * @property username WebDAV 账号用户名
 * @property rootPath 备份文件存储的根目录路径，默认为 "ShangKeSchedule"
 * @property hasSavedPassword 是否已保存密码
 * @property isTesting 是否正在执行 WebDAV 连接测试
 * @property isBusy 是否正在执行备份或恢复等耗时异步任务
 * @property testResult 连接或操作的结果状态
 */
data class BackupUiState(
    val baseUrl: String = "",
    val username: String = "",
    val rootPath: String = "ShangKeSchedule",
    val hasSavedPassword: Boolean = false,
    val allowInsecureHttp: Boolean = false,
    val legacyInsecureWarning: Boolean = false,
    val autoSyncEnabled: Boolean = false,
    val isTesting: Boolean = false,
    val isBusy: Boolean = false,
    val snapshotSummary: WebDavStorageSummary? = null,
    val testResult: TestResult = TestResult.Idle
)

/**
 * 备份与恢复相关异步操作的结果密封接口
 */
sealed interface TestResult {
    data object Idle : TestResult
    data object Success : TestResult
    /** 操作完成但有部分缺失（如云端个别模块下载失败被跳过）：P1-15 静默降级显性化 */
    data class PartialSuccess(val message: String) : TestResult
    data class Error(val message: String) : TestResult
}

/**
 * 管理应用程序数据备份与恢复逻辑的 ViewModel
 *
 * 支持通过 WebDAV 进行云端备份/还原，以及通过 Okio 流进行本地 Zip 包的导出/导入。
 */
@KoinViewModel
class BackupViewModel(
    private val apiConfigRepository: ApiConfigRepository,
    private val backupRepository: BackupRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    private var cachedConfig: WebDavConfig? = null
    private val fixedBackupDir = "Backup"

    init {
        // 监听并同步本地存储的 WebDAV 配置变化
        viewModelScope.launch {
            combine(
                apiConfigRepository.webDavConfigFlow,
                apiConfigRepository.webDavAutoSyncEnabledFlow
            ) { config, autoSyncEnabled ->
                config to autoSyncEnabled
            }.collectLatest { (config, autoSyncEnabled) ->
                cachedConfig = config
                val needsLegacyWarning = config != null &&
                    validateWebDavUrl(config.baseUrl, config.allowInsecureHttp) is WebDavUrlValidation.RequiresInsecureConfirmation
                _uiState.update { state ->
                    state.copy(
                        baseUrl = config?.baseUrl ?: "",
                        username = config?.username ?: "",
                        rootPath = config?.rootPath ?: "ShangKeSchedule",
                        hasSavedPassword = !config?.password.isNullOrBlank(),
                        allowInsecureHttp = config?.allowInsecureHttp ?: false,
                        legacyInsecureWarning = needsLegacyWarning,
                        autoSyncEnabled = autoSyncEnabled && config != null && !needsLegacyWarning
                    )
                }
            }
        }
    }

    /**
     * 测试 WebDAV 服务器连接状况
     *
     * 连接成功后会自动持久化保存该配置。
     *
     * @param baseUrl 服务器 URL
     * @param username 用户名
     * @param pwd 密码（留空时优先使用已缓存的密码）
     * @param rootPath 备份根路径
     */
    fun testWebDavConnection(
        baseUrl: String,
        username: String,
        pwd: String,
        rootPath: String,
        allowInsecureHttp: Boolean = false
    ) {
        if (!_uiState.tryAcquireTesting()) return
        viewModelScope.launch {
            try {
                val trimmedUrl = baseUrl.trim()
                val validation = validateWebDavUrl(trimmedUrl, allowInsecureHttp)
                if (validation is WebDavUrlValidation.Invalid ||
                    validation is WebDavUrlValidation.RequiresInsecureConfirmation
                ) {
                    val msg = if (validation is WebDavUrlValidation.RequiresInsecureConfirmation) {
                        getString(Res.string.backup_webdav_legacy_insecure_warning)
                    } else {
                        getString(Res.string.backup_webdav_invalid_url)
                    }
                    _uiState.update { it.copy(testResult = TestResult.Error(msg)) }
                    return@launch
                }
                val finalPassword = if (pwd.isEmpty()) cachedConfig?.password ?: "" else pwd.trim()
                val processedRootPath = rootPath.trim().removeSuffix("/")

                val testConfig = WebDavConfig(
                    baseUrl = trimmedUrl,
                    username = username.trim(),
                    password = finalPassword,
                    rootPath = processedRootPath,
                    allowInsecureHttp = allowInsecureHttp
                )
                val testClient = apiConfigRepository.createWebDavClient(testConfig)
                val isConnected = try {
                    testClient?.ensureRootDirectoryExists() ?: false
                } finally {
                    testClient?.close()
                }

                if (isConnected) {
                    val saveResult = apiConfigRepository.saveWebDavConfig(testConfig)
                    if (saveResult.isSuccess) {
                        _uiState.update { it.copy(testResult = TestResult.Success) }
                    } else {
                        val errMsg = getString(
                            Res.string.error_op_failed,
                            saveResult.exceptionOrNull()?.message ?: "save failed"
                        )
                        _uiState.update { it.copy(testResult = TestResult.Error(errMsg)) }
                    }
                } else {
                    val errMsg = getString(Res.string.backup_err_connect_failed)
                    _uiState.update { it.copy(testResult = TestResult.Error(errMsg)) }
                }
            } finally {
                _uiState.update { it.copy(isTesting = false) }
            }
        }
    }

    /**
     * 断开并清除保存的 WebDAV 配置
     */
    fun disconnectWebDav() {
        viewModelScope.launch { apiConfigRepository.clearWebDavConfig() }
    }

    /**
     * 更新 WebDAV 自动同步开关。
     *
     * 未配置 WebDAV 时拒绝开启，避免后台任务反复失败。
     */
    fun setWebDavAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && cachedConfig == null) {
                _uiState.update {
                    it.copy(testResult = TestResult.Error(getString(Res.string.error_webdav_unconfigured)))
                }
                return@launch
            }
            apiConfigRepository.setWebDavAutoSyncEnabled(enabled)
        }
    }

    /**
     * 将全量应用数据打包并上传备份至 WebDAV 服务器
     */
    fun backupToWebDav() {
        if (!_uiState.tryAcquireBusy()) return
        viewModelScope.launch {
            try {
                val result = backupRepository.uploadFullBackupToWebDav()
                _uiState.update {
                    it.copy(
                        testResult = result.fold(
                            onSuccess = { TestResult.Success },
                            onFailure = {
                                TestResult.Error(it.message ?: getString(Res.string.backup_err_upload_failed))
                            }
                        )
                    )
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    /**
     * 从 WebDAV 服务器拉取备份数据并恢复应用数据
     */
    fun restoreFromWebDav() {
        if (!_uiState.tryAcquireBusy()) return
        viewModelScope.launch {
            var client: com.shangkeschedule.data.api.webdav.WebDavClient? = null
            // P1-15 静默降级显性化：云端个别模块下载失败被跳过的 key，完成后提示用户
            val skippedModuleKeys = mutableListOf<String>()
            try {
                val activeClient = apiConfigRepository.createWebDavClient()
                if (activeClient == null) {
                    val errMsg = getString(Res.string.error_webdav_unconfigured)
                    _uiState.update { it.copy(testResult = TestResult.Error(errMsg)) }
                    return@launch
                }
                client = activeClient
                val result = backupRepository.restoreFullSoftwareBackup {
                    withContext(Dispatchers.IO) {
                        val tempDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
                            "shangke-restore-${Random.nextLong().toULong()}"
                        FileSystem.SYSTEM.createDirectories(tempDir)
                        val tempFiles = mutableListOf<Path>()
                        try {
                            val metaPath = tempDir / "meta_restore.json"
                            tempFiles.add(metaPath)

                            val corruptedMsg = getString(Res.string.backup_err_corrupted)
                            check(activeClient.downloadFile("$fixedBackupDir/meta.json", metaPath)) { corruptedMsg }

                            val metaText = FileSystem.SYSTEM.read(metaPath) { readUtf8() }
                            val meta = Json.decodeFromString(BackupMeta.serializer(), metaText)

                            val payloadMap = mutableMapOf<String, ByteArray>()
                            for (module in meta.modules) {
                                if (BackupModule.entries.none { it.key == module.key }) {
                                    skippedModuleKeys.add(module.key)
                                    continue
                                }
                                val modulePath = tempDir / "${module.key}_restore.cbor"
                                tempFiles.add(modulePath)
                                if (activeClient.downloadFile(meta.moduleRemotePath(module.key), modulePath)) {
                                    val bytes = FileSystem.SYSTEM.read(modulePath) { readByteArray() }
                                    payloadMap[module.key] = bytes
                                } else {
                                    check(meta.snapshotId == null) { corruptedMsg }
                                    skippedModuleKeys.add(module.key)
                                }
                            }

                            check(payloadMap.isNotEmpty()) { corruptedMsg }
                            val availableModules = meta.modules.filter { payloadMap.containsKey(it.key) }
                            val safeMeta = meta.copy(modules = availableModules)
                            AppBackupPackage(safeMeta, payloadMap)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppLog.e(TAG, "云端备份恢复失败", e)
                            throw e
                        } finally {
                            tempFiles.forEach { path ->
                                try {
                                    FileSystem.SYSTEM.delete(path)
                                } catch (cleanupError: IOException) {
                                    AppLog.w(TAG, "删除临时备份文件失败: ${path.name}", cleanupError)
                                }
                            }
                            runCatching { FileSystem.SYSTEM.delete(tempDir) }
                        }
                    }
                }
                val exception = result.exceptionOrNull()
                val failPrefix = getString(Res.string.backup_err_restore_failed_prefix, exception?.message ?: "")
                val partialWarning = if (result.isSuccess && skippedModuleKeys.isNotEmpty()) {
                    getString(Res.string.backup_warn_restore_partial, skippedModuleKeys.joinToString(", "))
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        testResult = when {
                            result.isSuccess && partialWarning != null -> TestResult.PartialSuccess(partialWarning)
                            result.isSuccess -> TestResult.Success
                            else -> TestResult.Error(failPrefix)
                        }
                    )
                }
            } finally {
                skippedModuleKeys.clear()
                client?.close()
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    /** 刷新云端 WebDAV 快照列表与占用统计。 */
    fun refreshWebDavSnapshots() {
        viewModelScope.launch {
            val result = backupRepository.listWebDavSnapshots()
            result.onSuccess { summary ->
                _uiState.update { it.copy(snapshotSummary = summary) }
            }
        }
    }

    /** 按默认保留策略手动清理多余的 WebDAV 历史快照。 */
    fun pruneWebDavSnapshots() {
        if (!_uiState.tryAcquireBusy()) return
        viewModelScope.launch {
            try {
                val result = backupRepository.pruneOldWebDavSnapshots()
                val updatedSummary = backupRepository.listWebDavSnapshots().getOrNull()
                _uiState.update { state ->
                    state.copy(
                        snapshotSummary = updatedSummary ?: state.snapshotSummary,
                        testResult = result.fold(
                            onSuccess = { count ->
                                TestResult.PartialSuccess(getString(Res.string.backup_webdav_prune_done, count))
                            },
                            onFailure = {
                                TestResult.Error(it.message ?: getString(Res.string.backup_err_upload_failed))
                            }
                        )
                    )
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    /** 通知 ViewModel 本地保存对话框与实际落盘写入的最终结果。 */
    fun onLocalExportResult(status: FileExportStatus) {
        viewModelScope.launch {
            val next = when (status) {
                FileExportStatus.SAVED -> TestResult.Success
                FileExportStatus.CANCELLED -> TestResult.Idle
                FileExportStatus.FAILED -> TestResult.Error(getString(Res.string.backup_err_local_export_failed))
            }
            _uiState.update { it.copy(isBusy = false, testResult = next) }
        }
    }

    /**
     * 将软件数据全量打包至本地 Zip 压缩流（此时仅写入中间流，**不得**置为成功；
     * 实际落盘完成后由 [onLocalExportResult] 更新最终状态）。
     */
    suspend fun exportToLocalZip(sink: BufferedSink): Boolean = withContext(Dispatchers.IO) {
        _uiState.update { it.copy(isBusy = true, testResult = TestResult.Idle) }

        val backupPackage = backupRepository.createFullSoftwareBackup(BackupModule.entries)
        if (backupPackage == null) {
            val emptyMsg = getString(Res.string.backup_err_empty)
            _uiState.update { it.copy(isBusy = false, testResult = TestResult.Error(emptyMsg)) }
            return@withContext false
        }

        try {
            val entries = mutableMapOf<String, ByteArray>()
            val metaJson = Json.encodeToString(BackupMeta.serializer(), backupPackage.meta)
            entries["meta.json"] = metaJson.encodeToByteArray()

            for ((key, bytes) in backupPackage.payloadMap) {
                entries["$key.cbor"] = bytes
            }

            val zipBytes = ZipUtils.createZip(entries)
            if (zipBytes.isEmpty() || zipBytes.size.toLong() > MAX_BACKUP_ZIP_BYTES) {
                val exportFailMsg = if (zipBytes.size.toLong() > MAX_BACKUP_ZIP_BYTES) {
                    getString(Res.string.backup_err_local_zip_too_large)
                } else {
                    getString(Res.string.backup_err_local_export_failed)
                }
                _uiState.update { it.copy(isBusy = false, testResult = TestResult.Error(exportFailMsg)) }
                return@withContext false
            }

            sink.write(zipBytes)
            sink.flush()

            // 仅写入内存/中间流时保持 Idle，待目标文件实际写入并关闭成功后再标记 Success
            _uiState.update { it.copy(isBusy = false, testResult = TestResult.Idle) }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            _uiState.update { it.copy(isBusy = false) }
            throw e
        } catch (e: Exception) {
            AppLog.e(TAG, "本地导出失败", e)
            val exportFailMsg = getString(Res.string.backup_err_local_export_failed)
            _uiState.update { it.copy(isBusy = false, testResult = TestResult.Error(exportFailMsg)) }
            false
        }
    }

    /** 从本地已流式落盘的临时 ZIP 文件恢复应用数据，并在结束后始终删除该临时文件。 */
    suspend fun importFromLocalZipFile(tempZipPath: Path): Boolean = withContext(Dispatchers.IO) {
        _uiState.update { it.copy(isBusy = true, testResult = TestResult.Idle) }
        try {
            val fileSize = FileSystem.SYSTEM.metadataOrNull(tempZipPath)?.size ?: 0L
            check(fileSize > 0L) { getString(Res.string.backup_err_corrupted) }
            check(fileSize <= MAX_BACKUP_ZIP_BYTES) { getString(Res.string.backup_err_local_zip_too_large) }
            restoreFromZipFileLocked(tempZipPath)
        } catch (e: kotlinx.coroutines.CancellationException) {
            _uiState.update { it.copy(isBusy = false) }
            throw e
        } catch (e: Exception) {
            val errMsg = e.message ?: ""
            val failPrefix = getString(Res.string.backup_err_restore_failed_prefix, errMsg)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    testResult = TestResult.Error(failPrefix)
                )
            }
            false
        } finally {
            try {
                FileSystem.SYSTEM.delete(tempZipPath)
            } catch (cleanupError: IOException) {
                AppLog.w(TAG, "删除临时备份文件失败", cleanupError)
            }
        }
    }

    /**
     * 从本地 Zip 压缩流中导入并恢复应用数据
     *
     * @param source 包含备份 Zip 字节数据的输入流（BufferedSource）
     * @return 恢复成功返回 `true`，失败返回 `false`
     */
    suspend fun importFromLocalZip(source: BufferedSource): Boolean = withContext(Dispatchers.IO) {
        _uiState.update { it.copy(isBusy = true, testResult = TestResult.Idle) }

        // 临时包路径必须在 try 外声明：Kotlin 的 finally 看不到 try 块内声明的变量
        val tempZipPath = FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
            "backup_import_${Random.nextLong(100000, 999999)}.zip"

        try {
            val tooLargeMsg = getString(Res.string.backup_err_local_zip_too_large)
            // 带上限流式转存到临时文件，防止超大流写满磁盘
            FileSystem.SYSTEM.sink(tempZipPath).buffer().use { sink ->
                val buffer = okio.Buffer()
                var total = 0L
                while (true) {
                    val read = source.read(buffer, BACKUP_READ_CHUNK_BYTES)
                    if (read == -1L) break
                    total += read
                    if (total > MAX_BACKUP_ZIP_BYTES) throw IllegalStateException(tooLargeMsg)
                    sink.write(buffer, read)
                }
            }
            restoreFromZipFileLocked(tempZipPath)
        } catch (e: kotlinx.coroutines.CancellationException) {
            _uiState.update { it.copy(isBusy = false) }
            throw e
        } catch (e: Exception) {
            val errMsg = e.message ?: ""
            val failPrefix = getString(Res.string.backup_err_restore_failed_prefix, errMsg)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    testResult = TestResult.Error(failPrefix)
                )
            }
            false
        } finally {
            try {
                FileSystem.SYSTEM.delete(tempZipPath)
            } catch (cleanupError: IOException) {
                AppLog.w(TAG, "删除临时备份文件失败", cleanupError)
            }
        }
    }

    private suspend fun restoreFromZipFileLocked(tempZipPath: Path): Boolean {
        var meta: BackupMeta? = null
        val payloadMap = mutableMapOf<String, ByteArray>()
        val corruptedMsg = getString(Res.string.backup_err_corrupted)

        val zipFs = FileSystem.SYSTEM.openZip(tempZipPath)
        try {
            val filesInZip = zipFs.list("/".toPath())
            var totalPayloadBytes = 0L
            for (filePath in filesInZip) {
                val fileName = filePath.name
                when {
                    fileName == "meta.json" -> {
                        val bytes = zipFs.readBoundedZipEntry(filePath, MAX_BACKUP_META_BYTES, corruptedMsg)
                        totalPayloadBytes += bytes.size
                        check(totalPayloadBytes <= MAX_BACKUP_TOTAL_BYTES) { corruptedMsg }
                        meta = Json.decodeFromString(BackupMeta.serializer(), bytes.decodeToString())
                    }
                    fileName.endsWith(".cbor") -> {
                        val key = fileName.removeSuffix(".cbor")
                        val bytes = zipFs.readBoundedZipEntry(filePath, MAX_BACKUP_ENTRY_BYTES, corruptedMsg)
                        totalPayloadBytes += bytes.size
                        check(totalPayloadBytes <= MAX_BACKUP_TOTAL_BYTES) { corruptedMsg }
                        payloadMap[key] = bytes
                    }
                }
            }
        } finally {
            zipFs.close()
        }

        val finalMeta = meta ?: throw IllegalStateException(corruptedMsg)
        check(payloadMap.isNotEmpty()) { corruptedMsg }

        // 写入前校验清单声明的每个已知模块是否齐全，缺件即中止并列出缺失名称
        val declaredKnownKeys = finalMeta.modules
            .map { it.key }
            .filter { key -> BackupModule.entries.any { it.key == key } }
            .distinct()
        val missingKeys = declaredKnownKeys.filter { key ->
            val data = payloadMap[key]
            data == null || data.isEmpty()
        }
        if (missingKeys.isNotEmpty()) {
            throw IllegalStateException(
                getString(Res.string.backup_err_missing_modules, missingKeys.joinToString(", "))
            )
        }

        val filteredMeta = finalMeta.copy(
            modules = finalMeta.modules.filter { info -> info.key in declaredKnownKeys }
        )
        val packageObj = AppBackupPackage(filteredMeta, payloadMap)
        backupRepository.restoreFullSoftwareBackup(packageObj).getOrThrow()

        _uiState.update { it.copy(isBusy = false, testResult = TestResult.Success) }
        return true
    }
}

/** 备份清单 meta.json 允许解压的上限（防 Zip 炸弹 OOM）。 */
private const val MAX_BACKUP_META_BYTES = 1L * 1024 * 1024

/** 单条备份条目允许解压的上限。 */
private const val MAX_BACKUP_ENTRY_BYTES = 128L * 1024 * 1024

/** 一次导入允许累计解压的上限。 */
private const val MAX_BACKUP_TOTAL_BYTES = 128L * 1024 * 1024

/** 日志模块标签。 */
private const val TAG = "BackupViewModel"

/** 分块读取块大小。 */
private const val BACKUP_READ_CHUNK_BYTES = 64L * 1024

private fun MutableStateFlow<BackupUiState>.tryAcquireTesting(): Boolean {
    var acquired = false
    update { state ->
        if (state.isTesting || state.isBusy) {
            state
        } else {
            acquired = true
            state.copy(isTesting = true, testResult = TestResult.Idle)
        }
    }
    return acquired
}

private fun MutableStateFlow<BackupUiState>.tryAcquireBusy(): Boolean {
    var acquired = false
    update { state ->
        if (state.isBusy || state.isTesting) {
            state
        } else {
            acquired = true
            state.copy(isBusy = true, testResult = TestResult.Idle)
        }
    }
    return acquired
}

/** 带上限读取 ZIP 内的单个条目，防止 Zip 炸弹 OOM。 */
private fun FileSystem.readBoundedZipEntry(
    filePath: Path,
    maxBytes: Long,
    corruptedMsg: String
): ByteArray = read(filePath) {
    val chunkBuffer = okio.Buffer()
    var entryBytes = 0L
    while (true) {
        val read = read(chunkBuffer, BACKUP_READ_CHUNK_BYTES)
        if (read == -1L) break
        entryBytes += read
        check(entryBytes <= maxBytes) { corruptedMsg }
    }
    chunkBuffer.readByteArray()
}
