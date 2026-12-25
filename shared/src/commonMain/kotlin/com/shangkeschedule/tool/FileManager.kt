package com.shangkeschedule.tool

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * 导入文件失败原因（用于区分取消、超限与读取失败，避免静默吞掉）。
 */
enum class FileImportError {
    CANCELLED,
    TOO_LARGE,
    READ_FAILED
}

/**
 * 导出文件结果（用于区分实际保存成功、用户取消与写入失败）。
 */
enum class FileExportStatus {
    SAVED,
    CANCELLED,
    FAILED
}

/** 备份 ZIP 文件统一的流式读取与导出容量上限（128 MiB，与解压及 WebDAV 下载上限对齐）。 */
const val MAX_BACKUP_ZIP_BYTES: Long = 128L * 1024 * 1024

/**
 * 全局统一文件与平台资源管理器接口
 * 负责解耦底层 OS 文件系统，提供简洁的原生风格 API
 */
interface FileManager {
    /**
     * 唤起系统图片选择器
     */
    fun pickImage()

    /**
     * 唤起系统文件导入器（如导入课程表 .json / .ics 备份）
     * @param allowedExtensions 允许的文件后缀名（如 "json", "ics"）
     */
    fun importFile(allowedExtensions: List<String> = emptyList())

    /**
     * 唤起系统文件导入器，以带容量上限的流式方式将大文件（如完整备份 ZIP）落盘到临时路径，
     * 避免整包读入堆内存，同时保留常规导入的大小保护。
     */
    fun importFileStream(allowedExtensions: List<String> = emptyList(), maxBytes: Long = MAX_BACKUP_ZIP_BYTES) =
        importFile(allowedExtensions)

    /**
     * 唤起系统文件导出/保存器（如导出备份文件）
     * @param defaultFileName 默认文件名（如 "schedule_backup.json"）
     * @param bytes 要保存的文件二进制数据
     */
    fun exportFile(defaultFileName: String, bytes: ByteArray)
}

/**
 * 平台文件/资源回调监听器
 */
data class FileManagerCallbacks(
    val onImagePicked: ((ImageBitmap?) -> Unit)? = null,
    val onFileImported: ((bytes: ByteArray?, fileName: String?) -> Unit)? = null,
    val onFileImportFailed: ((error: FileImportError) -> Unit)? = null,
    val onFileStreamImported: ((tempPath: String?, fileName: String?, error: FileImportError?) -> Unit)? = null,
    val onFileExported: ((success: Boolean) -> Unit)? = null,
    val onFileExportResult: ((status: FileExportStatus) -> Unit)? = null
)

/**
 * 在 Composable 中remember 并获取全局 FileManager 实例
 * 业务页面只需调用此函数，传入需要的回调即可
 */
@Composable
expect fun rememberFileManager(callbacks: FileManagerCallbacks): FileManager
