package com.shangkeschedule.tool

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

/** 桌面端单次小文件导入上限（与 Android 端保持一致，防止误选超大文件 OOM）。 */
private const val DESKTOP_MAX_IMPORT_BYTES = 32L * 1024 * 1024
private const val DESKTOP_STREAM_BUFFER_BYTES = 64 * 1024

/**
 * JVM（桌面端）文件管理实现：Swing JFileChooser 承接系统文件选择/保存对话框。
 * 回调统一经 SwingUtilities.invokeLater 派发（Compose Desktop 主线程 = EDT）。
 */
class DesktopFileManager(
    private val callbacksProvider: () -> FileManagerCallbacks
) : FileManager {

    private fun callbacks(): FileManagerCallbacks = callbacksProvider()

    private fun dispatch(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeLater(block)
    }

    private fun startDaemonIo(name: String, block: () -> Unit) {
        Thread(block, name).apply { isDaemon = true }.start()
    }

    override fun pickImage() {
        dispatch {
            val chooser = JFileChooser()
            // JDK 默认 ImageIO 不含 WebP 解码器，仅暴露可稳定解码的格式，避免选中后静默失败。
            chooser.fileFilter = FileNameExtensionFilter("Images (png/jpg/jpeg)", "png", "jpg", "jpeg")
            val result = chooser.showOpenDialog(null)
            val file = if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
            if (file == null) {
                callbacks().onImagePicked?.invoke(null)
                return@dispatch
            }
            startDaemonIo("shangke-desktop-pick-image") {
                val bitmap: ImageBitmap? = try {
                    ImageIO.read(file)?.toComposeImageBitmap()
                } catch (e: IOException) {
                    AppLog.w(TAG, "桌面端读取所选图片失败", e)
                    null
                }
                dispatch { callbacks().onImagePicked?.invoke(bitmap) }
            }
        }
    }

    override fun importFile(allowedExtensions: List<String>) {
        dispatch {
            val chooser = JFileChooser()
            if (allowedExtensions.isNotEmpty()) {
                chooser.fileFilter = FileNameExtensionFilter(
                    "Files (" + allowedExtensions.joinToString("/") { it.uppercase() } + ")",
                    *allowedExtensions.toTypedArray()
                )
                chooser.isAcceptAllFileFilterUsed = false
            }
            val result = chooser.showOpenDialog(null)
            val file = if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
            if (file == null) {
                val err = if (result != JFileChooser.APPROVE_OPTION) {
                    FileImportError.CANCELLED
                } else {
                    FileImportError.READ_FAILED
                }
                callbacks().onFileImported?.invoke(null, null)
                callbacks().onFileImportFailed?.invoke(err)
                return@dispatch
            }
            startDaemonIo("shangke-desktop-import-file") {
                val outcome = readFileBounded(file, DESKTOP_MAX_IMPORT_BYTES)
                dispatch {
                    if (outcome.bytes != null) {
                        callbacks().onFileImported?.invoke(outcome.bytes, file.name)
                    } else {
                        callbacks().onFileImported?.invoke(null, file.name)
                        callbacks().onFileImportFailed?.invoke(outcome.error ?: FileImportError.READ_FAILED)
                    }
                }
            }
        }
    }

    override fun importFileStream(allowedExtensions: List<String>, maxBytes: Long) {
        dispatch {
            val chooser = JFileChooser()
            if (allowedExtensions.isNotEmpty()) {
                chooser.fileFilter = FileNameExtensionFilter(
                    "Files (" + allowedExtensions.joinToString("/") { it.uppercase() } + ")",
                    *allowedExtensions.toTypedArray()
                )
                chooser.isAcceptAllFileFilterUsed = false
            }
            val result = chooser.showOpenDialog(null)
            val file = if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
            if (file == null) {
                val err = if (result != JFileChooser.APPROVE_OPTION) {
                    FileImportError.CANCELLED
                } else {
                    FileImportError.READ_FAILED
                }
                callbacks().onFileStreamImported?.invoke(null, null, err)
                return@dispatch
            }
            startDaemonIo("shangke-desktop-import-stream") {
                val outcome = copyToTempBounded(file, maxBytes)
                dispatch { callbacks().onFileStreamImported?.invoke(outcome.path, file.name, outcome.error) }
            }
        }
    }

    override fun exportFile(defaultFileName: String, bytes: ByteArray) {
        dispatch {
            val chooser = JFileChooser()
            chooser.selectedFile = File(defaultFileName)
            val result = chooser.showSaveDialog(null)
            val file = if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
            if (file == null) {
                val status = if (result != JFileChooser.APPROVE_OPTION) {
                    FileExportStatus.CANCELLED
                } else {
                    FileExportStatus.FAILED
                }
                callbacks().onFileExported?.invoke(false)
                callbacks().onFileExportResult?.invoke(status)
                return@dispatch
            }
            startDaemonIo("shangke-desktop-export-file") {
                val success = try {
                    file.outputStream().use {
                        it.write(bytes)
                        it.flush()
                    }
                    true
                } catch (e: IOException) {
                    AppLog.e(TAG, "桌面端写出导出文件失败", e)
                    false
                }
                dispatch {
                    callbacks().onFileExported?.invoke(success)
                    callbacks().onFileExportResult?.invoke(
                        if (success) FileExportStatus.SAVED else FileExportStatus.FAILED
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "DesktopFileManager"
    }
}

private data class DesktopReadOutcome(val bytes: ByteArray?, val error: FileImportError?)
private data class DesktopStreamOutcome(val path: String?, val error: FileImportError?)

private fun readFileBounded(file: File, maxBytes: Long): DesktopReadOutcome = try {
    if (file.length() > maxBytes) {
        DesktopReadOutcome(null, FileImportError.TOO_LARGE)
    } else {
        val bytes = file.inputStream().use { it.readAtMostBytes(maxBytes) }
        if (bytes == null) {
            DesktopReadOutcome(null, FileImportError.TOO_LARGE)
        } else {
            DesktopReadOutcome(bytes, null)
        }
    }
} catch (e: IOException) {
    AppLog.e("DesktopFileManager", "桌面端读取导入文件失败", e)
    DesktopReadOutcome(null, FileImportError.READ_FAILED)
}

private fun copyToTempBounded(file: File, maxBytes: Long): DesktopStreamOutcome {
    var tempFile: File? = null
    var path: String? = null
    var error: FileImportError? = null
    try {
        val created = File.createTempFile("shangke_import_", ".zip")
        tempFile = created
        val ok = copyStreamBounded(file, created, maxBytes)
        if (ok) {
            path = created.absolutePath
        } else {
            error = FileImportError.TOO_LARGE
        }
    } catch (e: IOException) {
        AppLog.e("DesktopFileManager", "桌面端流式读取导入文件失败", e)
        error = FileImportError.READ_FAILED
    } finally {
        if (path == null) tempFile?.delete()
    }
    return DesktopStreamOutcome(path, error)
}

private fun copyStreamBounded(source: File, target: File, maxBytes: Long): Boolean {
    val buffer = ByteArray(DESKTOP_STREAM_BUFFER_BYTES)
    var total = 0L
    source.inputStream().use { input ->
        target.outputStream().use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return false
                out.write(buffer, 0, read)
            }
            out.flush()
        }
    }
    return true
}

private fun InputStream.readAtMostBytes(maxBytes: Long): ByteArray? {
    val buffer = ByteArray(DESKTOP_STREAM_BUFFER_BYTES)
    val out = ByteArrayOutputStream()
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/**
 * 桌面端 rememberFileManager 实现。
 * rememberUpdatedState 保证重绘时始终读取最新回调（与 Android 端一致）。
 */
@Composable
actual fun rememberFileManager(callbacks: FileManagerCallbacks): FileManager {
    val currentCallbacks by rememberUpdatedState(callbacks)
    return androidx.compose.runtime.remember { DesktopFileManager { currentCallbacks } }
}
