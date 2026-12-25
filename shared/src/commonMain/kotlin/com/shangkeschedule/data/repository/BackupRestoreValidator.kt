@file:OptIn(ExperimentalSerializationApi::class)

package com.shangkeschedule.data.repository

import com.shangkeschedule.data.db.main.CourseNote
import com.shangkeschedule.data.model.CourseImportExport
import com.shangkeschedule.data.model.CourseImportExport.TotalAppBackupEnvelope
import com.shangkeschedule.data.model.CourseImportExport.UserDataBackupEnvelope
import kotlinx.serialization.ExperimentalSerializationApi
import org.jetbrains.compose.resources.getString
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.backup_err_corrupted
import shangkeschedule.shared.generated.resources.backup_err_missing_modules
import shangkeschedule.shared.generated.resources.backup_err_version_too_new

private const val USER_DATA_NOTES_INTRODUCED_SCHEMA = 3

internal data class ValidatedBackupRestorePlan(
    val presentKeys: Set<String>,
    val retainLegacyNotes: Boolean
)

internal data class RestoreSnapshotStep(
    val name: String,
    val snapshot: ByteArray?,
    val restore: suspend (ByteArray) -> Result<Unit>
)

/** 备份恢复前置校验器：校验模块 schema 上限、声明完整性与旧版无笔记备份兼容性。 */
internal object BackupRestoreValidator {

    suspend fun validate(
        backupPackage: AppBackupPackage,
        preRestoreNotes: List<CourseNote>,
        appSettingsMaxSchema: Int
    ): Result<ValidatedBackupRestorePlan> {
        val versionError = checkSchemaVersions(backupPackage, appSettingsMaxSchema)
        if (versionError != null) return Result.failure(versionError)

        val declaredKnownKeys = backupPackage.meta.modules
            .map { it.key }
            .filter { key -> BackupModule.entries.any { it.key == key } }
            .distinct()
        val missingKeys = declaredKnownKeys.filter { key ->
            val data = backupPackage.payloadMap[key]
            data == null || data.isEmpty()
        }
        val missingError = if (missingKeys.isNotEmpty()) {
            IllegalStateException(
                getString(Res.string.backup_err_missing_modules, missingKeys.joinToString(", "))
            )
        } else {
            null
        }
        return if (missingError != null) {
            Result.failure(missingError)
        } else {
            validateLegacyNoteRetention(backupPackage, declaredKnownKeys.toSet(), preRestoreNotes)
        }
    }

    private suspend fun checkSchemaVersions(
        backupPackage: AppBackupPackage,
        appSettingsMaxSchema: Int
    ): IllegalStateException? {
        val tooNew = backupPackage.meta.modules.any { info ->
            val maxVersion = when (info.key) {
                BackupModule.COURSE.key -> CourseImportExport.COURSE_SCHEMA_VERSION
                BackupModule.STYLE.key -> StyleSettingsRepository.STYLE_SCHEMA_VERSION
                BackupModule.APP_SETTINGS.key -> appSettingsMaxSchema
                BackupModule.USER_DATA.key -> CourseImportExport.USER_DATA_SCHEMA_VERSION
                else -> null
            }
            maxVersion != null && info.schemaVersion > maxVersion
        }
        return if (tooNew) IllegalStateException(getString(Res.string.backup_err_version_too_new)) else null
    }

    private suspend fun validateLegacyNoteRetention(
        backupPackage: AppBackupPackage,
        presentKeys: Set<String>,
        preRestoreNotes: List<CourseNote>
    ): Result<ValidatedBackupRestorePlan> {
        val incomingUserDataBytes = backupPackage.payloadMap[BackupModule.USER_DATA.key]
        val incomingCourseBytes = backupPackage.payloadMap[BackupModule.COURSE.key]
        val retainResult = resolveLegacyNoteRetain(incomingUserDataBytes, incomingCourseBytes)
        val retainLegacyNotes = retainResult.getOrElse { return Result.failure(it) }
        val unmatchedError = if (retainLegacyNotes && incomingCourseBytes != null && preRestoreNotes.isNotEmpty()) {
            verifyLegacyNotesMatched(incomingCourseBytes, preRestoreNotes)
        } else {
            null
        }
        return if (unmatchedError != null) {
            Result.failure(unmatchedError)
        } else {
            Result.success(ValidatedBackupRestorePlan(presentKeys, retainLegacyNotes))
        }
    }

    private suspend fun resolveLegacyNoteRetain(
        incomingUserDataBytes: ByteArray?,
        incomingCourseBytes: ByteArray?
    ): Result<Boolean> {
        if (incomingUserDataBytes == null) return Result.success(incomingCourseBytes != null)
        val envelope = runCatching {
            CourseImportExport.cbor.decodeFromByteArray(UserDataBackupEnvelope.serializer(), incomingUserDataBytes)
        }.getOrNull()
        return when {
            envelope == null -> Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            envelope.appVersionCode > CourseImportExport.USER_DATA_SCHEMA_VERSION ->
                Result.failure(IllegalStateException(getString(Res.string.backup_err_version_too_new)))
            envelope.notes == null && envelope.appVersionCode < USER_DATA_NOTES_INTRODUCED_SCHEMA ->
                Result.success(true)
            envelope.notes == null ->
                Result.failure(IllegalStateException(getString(Res.string.backup_err_corrupted)))
            else -> Result.success(false)
        }
    }

    private suspend fun verifyLegacyNotesMatched(
        incomingCourseBytes: ByteArray,
        preRestoreNotes: List<CourseNote>
    ): IllegalStateException? {
        val courseEnvelope = runCatching {
            CourseImportExport.cbor.decodeFromByteArray(TotalAppBackupEnvelope.serializer(), incomingCourseBytes)
        }.getOrNull() ?: return IllegalStateException(getString(Res.string.backup_err_corrupted))
        val incomingCourseIds = courseEnvelope.allTables.flatMap { pack ->
            pack.tableData.courses.map { it.id }
        }.toSet()
        val unmatchedCount = preRestoreNotes.count { it.courseId !in incomingCourseIds }
        return if (unmatchedCount > 0) {
            IllegalStateException(
                "旧版备份缺少课堂笔记字段，且有 $unmatchedCount 条本机笔记无法匹配备份课程，已中止恢复"
            )
        } else {
            null
        }
    }
}
