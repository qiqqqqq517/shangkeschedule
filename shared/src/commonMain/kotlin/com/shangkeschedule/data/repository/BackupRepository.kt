package com.shangkeschedule.data.repository

import com.shangkeschedule.data.api.webdav.WebDavClient
import com.shangkeschedule.data.db.main.CourseNote
import com.shangkeschedule.data.db.main.CourseTableDao
import com.shangkeschedule.data.db.main.MainAppDatabase
import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.TotalAppBackupEnvelope
import com.shangkeschedule.data.model.CourseImportExport.UserDataBackupEnvelope
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.SYSTEM
import org.jetbrains.compose.resources.getString
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.backup_err_corrupted
import shangkeschedule.shared.generated.resources.backup_err_empty
import shangkeschedule.shared.generated.resources.backup_err_missing_modules
import shangkeschedule.shared.generated.resources.backup_err_upload_failed
import shangkeschedule.shared.generated.resources.backup_err_version_too_new
import shangkeschedule.shared.generated.resources.error_webdav_unconfigured
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * 备份与恢复的中央总仓库（KMP 共享层）。
 * 职责：调度各业务模块的原子化备份与恢复、WebDAV 快照链路与互斥锁保护。
 * 模型定义在 `BackupModels.kt`，模块通道已拆至 `BackupCourseAndStyleChannel.kt`
 * 与 `BackupSettingsAndUserDataChannel.kt`。
 */
@Single
class BackupRepository(
    @Named("AppVersionCode") private val appVersionCode: Int,
    @Named("AppVersionName") private val appVersionName: String,
    private val database: MainAppDatabase,
    private val courseTableDao: CourseTableDao,
    private val courseTableRepository: CourseTableRepository,
    private val courseConversionRepository: CourseConversionRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val styleSettingsRepository: StyleSettingsRepository,
    private val apiConfigRepository: ApiConfigRepository,
    private val courseNoteRepository: CourseNoteRepository
) {
    /** P2-18：云端备份与恢复共用互斥锁，杜绝半恢复状态被并发上传覆盖。 */
    private val webDavBackupMutex = Mutex()

    private val courseAndStyleChannel = BackupCourseAndStyleChannel(
        database = database,
        courseTableDao = courseTableDao,
        courseTableRepository = courseTableRepository,
        courseConversionRepository = courseConversionRepository,
        appSettingsRepository = appSettingsRepository,
        styleSettingsRepository = styleSettingsRepository
    )

    private val settingsAndUserDataChannel = BackupSettingsAndUserDataChannel(
        database = database,
        courseTableRepository = courseTableRepository,
        appSettingsRepository = appSettingsRepository,
        courseNoteRepository = courseNoteRepository
    )

    companion object {
        /**
         * 应用设置备份规范版本（v4：学业要求 / 绩点制 / 常驻通知开关 + 可选早八扩展）。
         */
        const val APP_SETTINGS_SCHEMA_VERSION = 4
    }

    /** 构建全软件多模块统一内存备份包。 */
    suspend fun createFullSoftwareBackup(modules: List<BackupModule>): AppBackupPackage? = withContext(Dispatchers.IO) {
        try {
            val payloadMap = mutableMapOf<String, ByteArray>()
            val moduleInfos = mutableListOf<ModuleInfo>()

            modules.forEach { module ->
                when (module) {
                    BackupModule.COURSE -> {
                        val bytes = exportAllCourseTablesCbor()
                        if (bytes != null) {
                            payloadMap[module.key] = bytes
                            moduleInfos.add(ModuleInfo(module.key, CourseImportExport.COURSE_SCHEMA_VERSION))
                        } else if (courseTableRepository.getAllCourseTables().first().isNotEmpty()) {
                            return@withContext null
                        }
                    }
                    BackupModule.STYLE -> {
                        val bytes = exportAppStyleBytes() ?: return@withContext null
                        payloadMap[module.key] = bytes
                        moduleInfos.add(ModuleInfo(module.key, StyleSettingsRepository.STYLE_SCHEMA_VERSION))
                    }
                    BackupModule.APP_SETTINGS -> {
                        val bytes = exportAppSettingsBytes() ?: return@withContext null
                        payloadMap[module.key] = bytes
                        moduleInfos.add(ModuleInfo(module.key, APP_SETTINGS_SCHEMA_VERSION))
                    }
                    BackupModule.USER_DATA -> {
                        val bytes = exportUserDataBytes() ?: return@withContext null
                        payloadMap[module.key] = bytes
                        moduleInfos.add(ModuleInfo(module.key, CourseImportExport.USER_DATA_SCHEMA_VERSION))
                    }
                }
            }

            if (payloadMap.isEmpty()) return@withContext null

            AppBackupPackage(
                meta = BackupMeta(
                    backupTimestamp = Clock.System.now().toEpochMilliseconds(),
                    appVersionCode = appVersionCode,
                    appVersionName = appVersionName,
                    modules = moduleInfos
                ),
                payloadMap = payloadMap
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** 将全量应用数据上传到已配置的 WebDAV（手动备份与自动同步共用）。 */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun uploadFullBackupToWebDav(): Result<Unit> = webDavBackupMutex.withLock {
        withContext(Dispatchers.IO) {
            val client = apiConfigRepository.createWebDavClient()
                ?: return@withContext Result.failure(IllegalStateException(getString(Res.string.error_webdav_unconfigured)))
            val snapshotId = Uuid.random().toString()
            val remoteDir = "$WEBDAV_BACKUP_DIR/snapshots/$snapshotId"
            val localDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "shangke-backup-$snapshotId"
            try {
                val backupPackage = createFullSoftwareBackup(BackupModule.entries)
                    ?: error(getString(Res.string.backup_err_empty))
                FileSystem.SYSTEM.createDirectories(localDir)
                for ((key, bytes) in backupPackage.payloadMap) {
                    val local = localDir / "$key.cbor"
                    FileSystem.SYSTEM.write(local) { write(bytes) }
                    check(client.uploadFile(local, "$remoteDir/$key.cbor")) {
                        getString(Res.string.backup_err_upload_failed)
                    }
                }
                val meta = backupPackage.meta.copy(snapshotId = snapshotId)
                val metaPath = localDir / "meta.json"
                FileSystem.SYSTEM.write(metaPath) { writeUtf8(Json.encodeToString(BackupMeta.serializer(), meta)) }
                check(client.uploadFile(metaPath, "$remoteDir/manifest.json")) {
                    getString(Res.string.backup_err_upload_failed)
                }
                check(client.uploadFile(metaPath, "$remoteDir/meta.json")) {
                    getString(Res.string.backup_err_upload_failed)
                }
                check(client.moveFile("$remoteDir/meta.json", "$WEBDAV_BACKUP_DIR/meta.json")) {
                    getString(Res.string.backup_err_upload_failed)
                }
                runSuspendCatching {
                    pruneWebDavSnapshotsLocked(
                        client = client,
                        currentSnapshotId = snapshotId,
                        keepCount = DEFAULT_WEBDAV_KEEP_SNAPSHOTS,
                        minAgeMillis = DEFAULT_WEBDAV_SNAPSHOT_GRACE_MILLIS
                    )
                }.onFailure { err ->
                    AppLog.w(BACKUP_LOG_TAG, "清理过期云端快照失败（不影响本次已提交备份）", err)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(BACKUP_LOG_TAG, "云端备份上传失败，保留上一份快照", e)
                Result.failure(e)
            } finally {
                runCatching { FileSystem.SYSTEM.deleteRecursively(localDir) }
                client.close()
            }
        }
    }

    /** 读取云端 WebDAV 历史快照列表与占用统计。 */
    suspend fun listWebDavSnapshots(): Result<WebDavStorageSummary> = webDavBackupMutex.withLock {
        withContext(Dispatchers.IO) {
            val client = apiConfigRepository.createWebDavClient()
                ?: return@withContext Result.failure(IllegalStateException(getString(Res.string.error_webdav_unconfigured)))
            try {
                Result.success(readWebDavSnapshotsLocked(client, overrideCurrentSnapshotId = null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                client.close()
            }
        }
    }

    /** 按保留策略清理 WebDAV 历史快照。 */
    suspend fun pruneOldWebDavSnapshots(
        keepCount: Int = DEFAULT_WEBDAV_KEEP_SNAPSHOTS,
        minAgeMillis: Long = DEFAULT_WEBDAV_SNAPSHOT_GRACE_MILLIS
    ): Result<Int> = webDavBackupMutex.withLock {
        withContext(Dispatchers.IO) {
            val client = apiConfigRepository.createWebDavClient()
                ?: return@withContext Result.failure(IllegalStateException(getString(Res.string.error_webdav_unconfigured)))
            try {
                val summary = readWebDavSnapshotsLocked(client, overrideCurrentSnapshotId = null)
                val currentId = summary.currentSnapshotId
                    ?: return@withContext Result.success(0)
                val deleted = pruneWebDavSnapshotsLocked(client, currentId, keepCount, minAgeMillis)
                Result.success(deleted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                client.close()
            }
        }
    }

    private suspend fun readWebDavSnapshotsLocked(
        client: WebDavClient,
        overrideCurrentSnapshotId: String?
    ): WebDavStorageSummary {
        val tempDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "shangke-snap-list-${Uuid.random()}"
        FileSystem.SYSTEM.createDirectories(tempDir)
        try {
            val currentSnapshotId = overrideCurrentSnapshotId ?: run {
                val metaPath = tempDir / "meta.json"
                if (!client.downloadFile("$WEBDAV_BACKUP_DIR/meta.json", metaPath)) {
                    error(getString(Res.string.backup_err_corrupted))
                }
                val metaText = FileSystem.SYSTEM.read(metaPath) { readUtf8() }
                Json.decodeFromString(BackupMeta.serializer(), metaText).snapshotId
            }
            val dirs = client.listDirectory("$WEBDAV_BACKUP_DIR/snapshots")
                ?.filter { it.isDirectory && Regex("[a-zA-Z0-9_-]{1,80}").matches(it.name) }
                ?: return WebDavStorageSummary(emptyList(), 0L, currentSnapshotId)

            val raw = mutableListOf<WebDavSnapshotInfo>()
            for (dir in dirs) {
                val files = client.listDirectory("$WEBDAV_BACKUP_DIR/snapshots/${dir.name}") ?: continue
                val totalSize = files.filter { !it.isDirectory }.sumOf { it.contentLength }
                val hasManifest = files.any { !it.isDirectory && it.name == "manifest.json" }
                val ts = if (hasManifest) {
                    val mPath = tempDir / "manifest_${dir.name}.json"
                    if (client.downloadFile("$WEBDAV_BACKUP_DIR/snapshots/${dir.name}/manifest.json", mPath)) {
                        runCatching {
                            Json.decodeFromString(
                                BackupMeta.serializer(),
                                FileSystem.SYSTEM.read(mPath) { readUtf8() }
                            ).backupTimestamp
                        }.getOrNull()
                    } else null
                } else null
                val isCurrent = dir.name == currentSnapshotId
                raw += WebDavSnapshotInfo(
                    snapshotId = dir.name,
                    timestamp = ts,
                    sizeBytes = totalSize,
                    isCurrent = isCurrent,
                    isProtected = isCurrent || ts == null
                )
            }
            val sorted = raw.sortedWith(
                compareByDescending<WebDavSnapshotInfo> { it.isCurrent }
                    .thenByDescending { it.timestamp ?: Long.MIN_VALUE }
            )
            val protectedIds = buildSet {
                sorted.firstOrNull { it.isCurrent }?.let { add(it.snapshotId) }
                sorted.filter { !it.isCurrent && it.timestamp != null }
                    .take((DEFAULT_WEBDAV_KEEP_SNAPSHOTS - 1).coerceAtLeast(1))
                    .forEach { add(it.snapshotId) }
                sorted.filter { it.timestamp == null }.forEach { add(it.snapshotId) }
            }
            val annotated = sorted.map { it.copy(isProtected = it.snapshotId in protectedIds) }
            return WebDavStorageSummary(
                snapshots = annotated,
                totalBytes = annotated.sumOf { it.sizeBytes },
                currentSnapshotId = currentSnapshotId
            )
        } finally {
            runCatching { FileSystem.SYSTEM.deleteRecursively(tempDir) }
        }
    }

    private suspend fun pruneWebDavSnapshotsLocked(
        client: WebDavClient,
        currentSnapshotId: String,
        keepCount: Int,
        minAgeMillis: Long
    ): Int {
        val summary = readWebDavSnapshotsLocked(client, overrideCurrentSnapshotId = currentSnapshotId)
        val effectiveKeep = keepCount.coerceAtLeast(2)
        val now = Clock.System.now().toEpochMilliseconds()
        val confirmedRollback = summary.snapshots
            .filter { !it.isCurrent && it.timestamp != null }
            .sortedByDescending { it.timestamp }
        val keepRollbackIds = confirmedRollback.take(effectiveKeep - 1).map { it.snapshotId }.toSet()
        var deleted = 0
        for (snap in confirmedRollback) {
            if (snap.snapshotId in keepRollbackIds) continue
            val ts = snap.timestamp ?: continue
            if (now - ts < minAgeMillis) continue
            if (client.deleteDirectory("$WEBDAV_BACKUP_DIR/snapshots/${snap.snapshotId}")) {
                deleted++
            }
        }
        return deleted
    }

    /** 下载与恢复共用一次锁；调用方不再嵌套获取不可重入的 Mutex。 */
    suspend fun restoreFullSoftwareBackup(backupPackage: AppBackupPackage): Result<Unit> =
        restoreFullSoftwareBackup { backupPackage }

    suspend fun restoreFullSoftwareBackup(loadBackup: suspend () -> AppBackupPackage): Result<Unit> =
        webDavBackupMutex.withLock {
            try {
                restoreFullSoftwareBackupLocked(loadBackup())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun restoreFullSoftwareBackupLocked(
        backupPackage: AppBackupPackage
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            backupPackage.meta.modules.forEach { info ->
                val maxVersion = when (info.key) {
                    BackupModule.COURSE.key -> CourseImportExport.COURSE_SCHEMA_VERSION
                    BackupModule.STYLE.key -> StyleSettingsRepository.STYLE_SCHEMA_VERSION
                    BackupModule.APP_SETTINGS.key -> APP_SETTINGS_SCHEMA_VERSION
                    BackupModule.USER_DATA.key -> CourseImportExport.USER_DATA_SCHEMA_VERSION
                    else -> null
                }
                if (maxVersion != null && info.schemaVersion > maxVersion) {
                    return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_version_too_new)))
                }
            }
            val declaredKnownKeys = backupPackage.meta.modules
                .map { it.key }
                .filter { key -> BackupModule.entries.any { it.key == key } }
                .distinct()
            val missingModuleKeys = declaredKnownKeys.filter { key ->
                val data = backupPackage.payloadMap[key]
                data == null || data.isEmpty()
            }
            if (missingModuleKeys.isNotEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        getString(Res.string.backup_err_missing_modules, missingModuleKeys.joinToString(", "))
                    )
                )
            }

            val preRestoreNotes = database.courseNoteDao().getAllNotesOnce()
            val incomingUserDataBytes = backupPackage.payloadMap[BackupModule.USER_DATA.key]
            val incomingCourseBytes = backupPackage.payloadMap[BackupModule.COURSE.key]
            val userDataNeedsLegacyNoteRetain = when {
                incomingUserDataBytes == null -> incomingCourseBytes != null
                else -> {
                    val envelope = runCatching {
                        CourseImportExport.cbor.decodeFromByteArray(UserDataBackupEnvelope.serializer(), incomingUserDataBytes)
                    }.getOrNull() ?: return@withContext Result.failure(
                        IllegalStateException(getString(Res.string.backup_err_corrupted))
                    )
                    if (envelope.appVersionCode > CourseImportExport.USER_DATA_SCHEMA_VERSION) {
                        return@withContext Result.failure(
                            IllegalStateException(getString(Res.string.backup_err_version_too_new))
                        )
                    }
                    when {
                        envelope.notes == null && envelope.appVersionCode < 3 -> true
                        envelope.notes == null && envelope.appVersionCode >= 3 ->
                            return@withContext Result.failure(
                                IllegalStateException(getString(Res.string.backup_err_corrupted))
                            )
                        else -> false
                    }
                }
            }
            if (userDataNeedsLegacyNoteRetain && incomingCourseBytes != null && preRestoreNotes.isNotEmpty()) {
                val courseEnvelope = runCatching {
                    CourseImportExport.cbor.decodeFromByteArray(TotalAppBackupEnvelope.serializer(), incomingCourseBytes)
                }.getOrNull() ?: return@withContext Result.failure(
                    IllegalStateException(getString(Res.string.backup_err_corrupted))
                )
                val incomingCourseIds = courseEnvelope.allTables.flatMap { pack ->
                    pack.tableData.courses.map { it.id }
                }.toSet()
                val unmatched = preRestoreNotes.filter { it.courseId !in incomingCourseIds }
                if (unmatched.isNotEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "旧版备份缺少课堂笔记字段，且有 ${unmatched.size} 条本机笔记无法匹配备份课程，已中止恢复"
                        )
                    )
                }
            }

            val courseSnapshot = exportAllCourseTablesCbor()
            val styleSnapshot = exportAppStyleBytes()
            val appSettingsSnapshot = exportAppSettingsBytes()
            val userDataSnapshot = exportUserDataBytes()
            check(styleSnapshot != null && appSettingsSnapshot != null && userDataSnapshot != null) {
                "无法创建恢复前的完整快照，已保留本机数据"
            }

            try {
                // N21：按固定顺序分发（见 RESTORE_ORDER）。
                val presentKeys = declaredKnownKeys.toSet()
                for (module in RESTORE_ORDER) {
                    if (module.key !in presentKeys) continue
                    val data = backupPackage.payloadMap[module.key]
                        ?: throw IllegalStateException(getString(Res.string.backup_err_missing_modules, module.key))
                    val result = when (module) {
                        BackupModule.COURSE -> restoreAllCourseTablesCbor(data)
                        BackupModule.STYLE -> restoreAppStyleBytes(data)
                        BackupModule.APP_SETTINGS -> restoreAppSettingsBytes(data)
                        BackupModule.USER_DATA -> restoreUserDataBytes(
                            data,
                            preRestoreNotes = if (userDataNeedsLegacyNoteRetain) preRestoreNotes else null
                        )
                    }
                    if (result.isFailure) {
                        throw result.exceptionOrNull()
                            ?: IllegalStateException("备份模块恢复失败：${module.key}")
                    }
                }
                if (BackupModule.USER_DATA.key !in presentKeys && userDataNeedsLegacyNoteRetain && preRestoreNotes.isNotEmpty()) {
                    settingsAndUserDataChannel.restoreRetainedLocalNotes(preRestoreNotes)
                }
                Result.success(Unit)
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                // P2-12：按依赖顺序逐项回滚并记录成败，USER_DATA 必须最后恢复。
                val rollbackFailures = mutableListOf<String>()
                suspend fun rollbackStep(name: String, snapshot: ByteArray?, restore: suspend (ByteArray) -> Result<Unit>) {
                    if (snapshot == null) {
                        rollbackFailures += "$name 无快照可回滚"
                        return
                    }
                    runSuspendCatching { restore(snapshot).getOrThrow() }
                        .onFailure { rollbackFailures += "$name 回滚失败：${it.message ?: it::class.simpleName}" }
                }
                rollbackStep("课表", courseSnapshot) { restoreAllCourseTablesCbor(it) }
                rollbackStep("样式", styleSnapshot) { restoreAppStyleBytes(it) }
                rollbackStep("应用设置", appSettingsSnapshot) { restoreAppSettingsBytes(it) }
                rollbackStep("用户数据(含课堂笔记)", userDataSnapshot) { restoreUserDataBytes(it) }

                if (rollbackFailures.isEmpty()) {
                    Result.failure(e)
                } else {
                    Result.failure(
                        IllegalStateException(
                            "恢复失败且回滚不完整：" + rollbackFailures.joinToString("；"),
                            e
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportAllCourseTablesCbor(): ByteArray? = courseAndStyleChannel.exportAllCourseTablesCbor()

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreAllCourseTablesCbor(cborBytes: ByteArray): Result<Unit> =
        courseAndStyleChannel.restoreAllCourseTablesCbor(cborBytes)

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportAppStyleBytes(): ByteArray? = courseAndStyleChannel.exportAppStyleBytes()

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreAppStyleBytes(styleBytes: ByteArray): Result<Unit> =
        courseAndStyleChannel.restoreAppStyleBytes(styleBytes)

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportAppSettingsBytes(): ByteArray? = settingsAndUserDataChannel.exportAppSettingsBytes()

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreAppSettingsBytes(settingsBytes: ByteArray): Result<Unit> =
        settingsAndUserDataChannel.restoreAppSettingsBytes(settingsBytes)

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportUserDataBytes(): ByteArray? = settingsAndUserDataChannel.exportUserDataBytes()

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreUserDataBytes(
        bytes: ByteArray,
        preRestoreNotes: List<CourseNote>? = null
    ): Result<Unit> = settingsAndUserDataChannel.restoreUserDataBytes(bytes, preRestoreNotes)
}
