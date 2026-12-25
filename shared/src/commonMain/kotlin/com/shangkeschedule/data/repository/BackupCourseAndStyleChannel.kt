package com.shangkeschedule.data.repository

import androidx.room3.withWriteTransaction
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.data.db.main.CourseTableDao
import com.shangkeschedule.data.db.main.MainAppDatabase
import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.CourseConfigJsonModel
import com.shangkeschedule.data.model.CourseImportExport.CourseTableExportModel
import com.shangkeschedule.data.model.CourseImportExport.CourseTableImportModel
import com.shangkeschedule.data.model.CourseImportExport.ExportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.ImportCourseJsonModel
import com.shangkeschedule.data.model.CourseImportExport.SingleTablePack
import com.shangkeschedule.data.model.CourseImportExport.TotalAppBackupEnvelope
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.runSuspendCatching
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import org.jetbrains.compose.resources.getString
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.backup_err_corrupted
import shangkeschedule.shared.generated.resources.backup_err_empty
import shangkeschedule.shared.generated.resources.backup_err_version_too_new

/**
 * 课表与个性化样式模块的备份/恢复通道（自 `BackupRepository` 拆分）。
 */
internal class BackupCourseAndStyleChannel(
    private val database: MainAppDatabase,
    private val courseTableDao: CourseTableDao,
    private val courseTableRepository: CourseTableRepository,
    private val courseConversionRepository: CourseConversionRepository,
    private val appSettingsRepository: AppSettingsRepository,
    private val styleSettingsRepository: StyleSettingsRepository
) {
    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportAllCourseTablesCbor(): ByteArray? = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val allTablesFromDb = courseTableRepository.getAllCourseTables().first()
            if (allTablesFromDb.isEmpty()) return@runSuspendCatching null
            val appSettings = appSettingsRepository.getAppSettingsOnce()

            // P2-14：空课表同样以空内容包进入备份，避免被 mapNotNull 静默丢弃。
            val skipped = mutableListOf<String>()
            val tablePacks = allTablesFromDb.map { table ->
                val exportModel = courseConversionRepository.exportCourseTableToJson(table.id)
                val tableData = if (exportModel == null) {
                    skipped += table.name
                    emptyCourseTableExportModel()
                } else {
                    exportModel
                }
                SingleTablePack(
                    tableId = table.id,
                    tableName = table.name,
                    createdAt = table.createdAt,
                    tableData = tableData,
                    isCouple = table.isCouple,
                    pairedCourseTableId = table.pairedCourseTableId
                )
            }
            if (skipped.isNotEmpty()) {
                AppLog.w(
                    BACKUP_LOG_TAG,
                    "${skipped.size} 张空课表（无课程且无配置）将以空内容一并备份：${skipped.joinToString("、")}"
                )
            }

            val envelope = TotalAppBackupEnvelope(
                backupTimestamp = Clock.System.now().toEpochMilliseconds(),
                appVersionCode = CourseImportExport.COURSE_SCHEMA_VERSION,
                currentCourseTableId = appSettings.currentCourseTableId,
                allTables = tablePacks
            )

            CourseImportExport.cbor.encodeToByteArray(TotalAppBackupEnvelope.serializer(), envelope)
        }.getOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreAllCourseTablesCbor(cborBytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val envelope = decodeAndValidateTotalBackup(cborBytes).getOrElse { return@withContext Result.failure(it) }
            val currentTables = courseTableRepository.getAllCourseTables().first()
            val backupSnapshot = snapshotCurrentTables(currentTables)
            val backupCurrentTableId = appSettingsRepository.getAppSettingsOnce().currentCourseTableId
            val finalTableId = resolveTargetTableId(envelope)

            applyTotalBackupTransaction(currentTables, envelope, finalTableId).recoverCatching { cause ->
                rollbackTotalBackup(currentTables, backupSnapshot, backupCurrentTableId, cause)
                throw cause
            }.getOrThrow()
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportAppStyleBytes(): ByteArray? = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val rawProtoBytes = styleSettingsRepository.exportRawStyleBytes()
            val envelope = StyleBackupEnvelope(
                backupTimestamp = Clock.System.now().toEpochMilliseconds(),
                appVersionCode = StyleSettingsRepository.STYLE_SCHEMA_VERSION,
                styleProtoBytes = rawProtoBytes
            )
            CourseImportExport.cbor.encodeToByteArray(StyleBackupEnvelope.serializer(), envelope)
        }.getOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun restoreAppStyleBytes(styleBytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            if (styleBytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException(getString(Res.string.backup_err_empty)))
            }

            val envelope = try {
                CourseImportExport.cbor.decodeFromByteArray(StyleBackupEnvelope.serializer(), styleBytes)
            } catch (_: SerializationException) {
                return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            } catch (_: IllegalArgumentException) {
                return@withContext Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            }

            // R1-003：版本闸门与迁移交由 migrateStyleProtoBytes（显式分派 + fail closed）。
            val migratedProtoBytes = migrateStyleProtoBytes(
                envelope.appVersionCode,
                StyleSettingsRepository.STYLE_SCHEMA_VERSION,
                envelope.styleProtoBytes
            ).getOrElse { err ->
                AppLog.w(BACKUP_LOG_TAG, "样式备份版本闸门拒绝: ${err.message}")
                return@withContext Result.failure(
                    IllegalStateException(getString(Res.string.backup_err_version_too_new))
                )
            }
            styleSettingsRepository.restoreRawStyleBytes(migratedProtoBytes).getOrThrow()
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun decodeAndValidateTotalBackup(cborBytes: ByteArray): Result<TotalAppBackupEnvelope> =
        if (cborBytes.isEmpty()) {
            Result.failure(IllegalArgumentException(getString(Res.string.backup_err_empty)))
        } else {
            val envelope = runCatching {
                CourseImportExport.cbor.decodeFromByteArray(TotalAppBackupEnvelope.serializer(), cborBytes)
            }.recoverCatching { err ->
                if (err is SerializationException || err is IllegalArgumentException) {
                    throw IllegalStateException(getString(Res.string.backup_err_corrupted))
                }
                throw err
            }.getOrElse { return Result.failure(it) }
            when {
                envelope.appVersionCode > CourseImportExport.COURSE_SCHEMA_VERSION ->
                    Result.failure(IllegalStateException(getString(Res.string.backup_err_version_too_new)))
                envelope.allTables.isEmpty() ->
                    Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
                else -> Result.success(envelope)
            }
        }

    // P2-14：空课表同样进回滚快照，保证恢复失败后能完整还原。
    private suspend fun snapshotCurrentTables(
        currentTables: List<CourseTable>
    ): Map<Triple<String, String, Long>, CourseTableExportModel> = currentTables.associate { table ->
        val exportModel = courseConversionRepository.exportCourseTableToJson(table.id)
            ?: emptyCourseTableExportModel()
        Triple(table.id, table.name, table.createdAt) to exportModel
    }

    private suspend fun applyTotalBackupTransaction(
        currentTables: List<CourseTable>,
        envelope: TotalAppBackupEnvelope,
        finalTableId: String
    ): Result<Unit> = runSuspendCatching {
        database.withWriteTransaction {
            currentTables.forEach { courseTableDao.delete(it) }
            envelope.allTables.forEach { pack ->
                courseTableDao.insert(
                    CourseTable(
                        pack.tableId,
                        pack.tableName,
                        pack.createdAt,
                        pack.isCouple,
                        pack.pairedCourseTableId
                    )
                )
                courseConversionRepository.importCourseTableFromJson(
                    pack.tableId,
                    pack.tableData.toImportModel(),
                    restoreMode = true
                )
            }
        }
        // 恢复「当前课表」指向（DataStore 写入不在 Room 事务范围内）
        val currentSettings = appSettingsRepository.getAppSettingsOnce()
        appSettingsRepository.insertOrUpdateAppSettings(
            currentSettings.copy(currentCourseTableId = finalTableId)
        )
    }

    private suspend fun rollbackTotalBackup(
        currentTables: List<CourseTable>,
        backupSnapshot: Map<Triple<String, String, Long>, CourseTableExportModel>,
        backupCurrentTableId: String,
        originalError: Throwable
    ) {
        runSuspendCatching {
            backupSnapshot.forEach { (tableInfo, exportModel) ->
                // P2-13 / R40-04：回滚时查库判断是否仍存在，避免撞主键或漏插父表行。
                val alreadyExists = courseTableDao.getCourseTableById(tableInfo.first) != null
                if (!alreadyExists) {
                    val original = currentTables.firstOrNull { it.id == tableInfo.first }
                    courseTableDao.insert(
                        CourseTable(
                            tableInfo.first,
                            tableInfo.second,
                            tableInfo.third,
                            original?.isCouple ?: false,
                            original?.pairedCourseTableId
                        )
                    )
                }
                courseConversionRepository.importCourseTableFromJson(
                    tableInfo.first,
                    exportModel.toImportModel(),
                    restoreMode = true
                )
            }
            val settings = appSettingsRepository.getAppSettingsOnce()
            appSettingsRepository.insertOrUpdateAppSettings(
                settings.copy(currentCourseTableId = backupCurrentTableId)
            )
        }.onFailure { rollbackError ->
            // P2-13：回滚失败不静默，把原始异常作为 cause 一并上报。
            throw IllegalStateException(
                (rollbackError.message ?: rollbackError::class.simpleName ?: "") + "（回滚失败）",
                originalError
            )
        }
    }
}

private fun resolveTargetTableId(envelope: TotalAppBackupEnvelope): String {
    val backupTargetTableId = envelope.currentCourseTableId
    return if (envelope.allTables.any { it.tableId == backupTargetTableId }) {
        backupTargetTableId
    } else {
        envelope.allTables.firstOrNull()?.tableId ?: ""
    }
}

private fun emptyCourseTableExportModel() = CourseTableExportModel(
    courses = emptyList(),
    timeSlots = emptyList(),
    config = CourseConfigJsonModel(),
    timeSlotSchemes = emptyList()
)

private fun CourseTableExportModel.toImportModel() = CourseTableImportModel(
    timeSlotSchemes = timeSlotSchemes,
    courses = courses.map { it.toImportCourse() },
    timeSlots = timeSlots,
    config = config
)

private fun ExportCourseJsonModel.toImportCourse() = ImportCourseJsonModel(
    id = id,
    name = name,
    teacher = teacher,
    position = position,
    day = day,
    startSection = startSection,
    endSection = endSection,
    weeks = weeks,
    isCustomTime = isCustomTime,
    customStartTime = customStartTime,
    customEndTime = customEndTime,
    color = color,
    remark = remark,
    credit = credit,
    assessmentMethod = assessmentMethod,
    isLab = isLab
)
