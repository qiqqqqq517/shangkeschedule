package com.shangkeschedule.tool

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * iOS 端文件管理器降级桩：暂未接入 UIDocumentPicker / PHPicker，
 * 立即通过失败/空结果回调通知上层，避免调用方无限等待或误报成功。
 */
private class IosFileManager(
    private val callbacksProvider: () -> FileManagerCallbacks
) : FileManager {

    private fun callbacks(): FileManagerCallbacks = callbacksProvider()

    override fun pickImage() {
        callbacks().onImagePicked?.invoke(null)
    }

    override fun importFile(allowedExtensions: List<String>) {
        callbacks().onFileImported?.invoke(null, null)
        callbacks().onFileImportFailed?.invoke(FileImportError.READ_FAILED)
    }

    override fun importFileStream(allowedExtensions: List<String>, maxBytes: Long) {
        callbacks().onFileStreamImported?.invoke(null, null, FileImportError.READ_FAILED)
    }

    override fun exportFile(defaultFileName: String, bytes: ByteArray) {
        callbacks().onFileExported?.invoke(false)
        callbacks().onFileExportResult?.invoke(FileExportStatus.FAILED)
    }
}

@Composable
actual fun rememberFileManager(callbacks: FileManagerCallbacks): FileManager {
    val currentCallbacks by rememberUpdatedState(callbacks)
    return remember {
        IosFileManager { currentCallbacks }
    }
}
