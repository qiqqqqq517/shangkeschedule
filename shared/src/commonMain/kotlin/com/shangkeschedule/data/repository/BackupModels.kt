package com.shangkeschedule.data.repository

import kotlinx.serialization.Serializable

/** 模块化备份定义。 */
enum class BackupModule(val key: String) {
    COURSE("course"),
    STYLE("style"),
    APP_SETTINGS("app_settings"),
    /** 全局用户数据（待办 + 日程 + 成绩 + 笔记 + 培养方案）。 */
    USER_DATA("user_data")
}

/** 各模块的物理隔离载体。 */
data class AppBackupPackage(
    val meta: BackupMeta,
    val payloadMap: Map<String, ByteArray>
)

@Serializable
data class BackupMeta(
    val backupTimestamp: Long,
    val appVersionCode: Int,
    val appVersionName: String,
    val modules: List<ModuleInfo>,
    // 旧备份没有此字段，仍从 Backup/<key>.cbor 读取。
    val snapshotId: String? = null
) {
    fun moduleRemotePath(key: String): String {
        require(BackupModule.entries.any { it.key == key }) { "未知备份模块" }
        val snapshot = snapshotId ?: return "Backup/$key.cbor"
        require(Regex("[a-zA-Z0-9_-]{1,80}").matches(snapshot)) { "备份快照路径非法" }
        return "Backup/snapshots/$snapshot/$key.cbor"
    }
}

@Serializable
data class ModuleInfo(
    val key: String,
    val schemaVersion: Int
)

internal const val WEBDAV_BACKUP_DIR = "Backup"
internal const val DEFAULT_WEBDAV_KEEP_SNAPSHOTS = 5
internal const val DEFAULT_WEBDAV_SNAPSHOT_GRACE_MILLIS = 60 * 60 * 1000L

data class WebDavSnapshotInfo(
    val snapshotId: String,
    val timestamp: Long?,
    val sizeBytes: Long,
    val isCurrent: Boolean,
    val isProtected: Boolean
)

data class WebDavStorageSummary(
    val snapshots: List<WebDavSnapshotInfo>,
    val totalBytes: Long,
    val currentSnapshotId: String?
)

/**
 * R1-003：样式备份的版本闸门与迁移分派（顶层函数，便于不依赖 DataStore 即可回归测试）。
 * 显式分派 + fail closed：高于当前版本、非法版本、未知版本均拒绝。
 */
internal fun migrateStyleProtoBytes(
    appVersionCode: Int,
    currentVersion: Int,
    protoBytes: ByteArray
): Result<ByteArray> {
    if (appVersionCode > currentVersion) {
        return Result.failure(IllegalArgumentException("STYLE_TOO_NEW:$appVersionCode"))
    }
    if (appVersionCode <= 0) {
        return Result.failure(IllegalArgumentException("STYLE_VERSION_INVALID:$appVersionCode"))
    }
    return when (appVersionCode) {
        // v1 是目前唯一发布过的版本，proto 格式与当前一致 ⇒ 迁移为空操作。
        1 -> Result.success(protoBytes)
        else -> Result.failure(IllegalArgumentException("STYLE_VERSION_UNSUPPORTED:$appVersionCode"))
    }
}

/**
 * N21：备份模块的恢复顺序是硬约束，不得依赖备份文件里 `meta.modules` 的排列。
 * 因 `CourseNote.courseId → Course.id ON DELETE CASCADE`，USER_DATA 必须在 COURSE 之后。
 */
internal val RESTORE_ORDER: List<BackupModule> = listOf(
    BackupModule.COURSE,
    BackupModule.STYLE,
    BackupModule.USER_DATA,
    BackupModule.APP_SETTINGS,
)

/** 日志模块标签（P2-15：备份链路的异常不再静默吞掉）。 */
internal const val BACKUP_LOG_TAG = "BackupRepository"

internal const val MAX_NOTE_IMAGE_BYTES = 16 * 1024 * 1024
internal const val MAX_NOTE_IMAGES_BYTES = 96L * 1024 * 1024
