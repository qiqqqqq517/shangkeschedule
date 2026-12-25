package com.shangkeschedule.tool

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.shangkeschedule.ui.components.ToastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.toast_file_picker_open_failed
import shangkeschedule.shared.generated.resources.toast_image_picker_open_failed
import shangkeschedule.shared.generated.resources.toast_save_dialog_open_failed
import shangkeschedule.shared.generated.resources.toast_save_file_failed
import shangkeschedule.shared.generated.resources.toast_saved_to
import android.webkit.MimeTypeMap

private const val TAG = "FileManager"

/**
 * 单次导入可读取的文件大小上限。
 *
 * 课表导入文件（xlsx / ics / json / 文本）正常在数 MB 以内；上限用于挡住误选超大文件
 * （视频、安装包、磁盘镜像）时 `readBytes()` 整包读入堆导致的 OOM。超限与「未选择文件」
 * 同样回调 null，界面走既有的失败提示，并额外记录一条日志便于定位。
 */
private const val MAX_IMPORT_BYTES = 32L * 1024 * 1024

class AndroidFileManager(
    private val onPickImage: () -> Unit,
    private val onImportFile: (List<String>) -> Unit,
    private val onImportFileStream: (List<String>, Long) -> Unit,
    private val onExportFile: (String, ByteArray) -> Unit
) : FileManager {
    override fun pickImage() = onPickImage()
    override fun importFile(allowedExtensions: List<String>) = onImportFile(allowedExtensions)
    override fun importFileStream(allowedExtensions: List<String>, maxBytes: Long) =
        onImportFileStream(allowedExtensions, maxBytes)
    override fun exportFile(defaultFileName: String, bytes: ByteArray) = onExportFile(defaultFileName, bytes)
}

/** 将输入流按上限 [maxBytes] 流式拷贝到目标文件，返回 null 表示超限。 */
private fun copyStreamAtMostToFile(
    input: java.io.InputStream,
    target: java.io.File,
    maxBytes: Long
): Long? {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    java.io.FileOutputStream(target).use { out ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        out.flush()
    }
    return total
}

/** 查询 SAF Uri 的显示文件名（含扩展名），失败时退回 uri.lastPathSegment */
private fun queryDisplayName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
    } ?: uri.lastPathSegment
} catch (_: Exception) {
    uri.lastPathSegment
}

/**
 * 构建文件导入 Intent。
 *
 * 背景（本类多次踩坑后的结论，勿轻易改动）：
 * - 标准设备的最佳路径是 ACTION_OPEN_DOCUMENT（直接进 DocumentsUI，支持多 MIME 过滤）。
 * - 但部分 ROM（实测 MIUI/Android 14）把 Google DocumentsUI 禁用了，OPEN_DOCUMENT / CREATE_DOCUMENT
 *   解析不到任何 Activity；而 ACTION_GET_CONTENT 的最高优先级处理者却是媒体库的
 *   PhotoPickerGetContentActivity，它会把请求转发给（已禁用的）DocumentsUI 后立即取消——
 *   表现为「选择器一闪而过/打不开」，旧版还会因 ActivityNotFoundException 直接闪退。
 * - 因此这里按优先级动态选路：
 *   ① OPEN_DOCUMENT 可解析 → 用它；
 *   ② 否则 GET_CONTENT，但把解析到的「媒体库/相册/联系人/播放器」等非文件管理处理者排除，
 *      强制路由到真正的文件管理器（如 MIUI 文件管理的 FileActivity）；
 *   ③ 都没有 → 原样 GET_CONTENT，交给系统解析。
 */
private fun buildImportIntent(context: Context): Intent {
    val pm = context.packageManager

    val openDocument = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
    }
    if (pm.resolveActivity(openDocument, PackageManager.MATCH_DEFAULT_ONLY) != null) {
        return openDocument
    }

    val getContent = Intent(Intent.ACTION_GET_CONTENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
    }
    val handlers = runCatching {
        pm.queryIntentActivities(getContent, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrDefault(emptyList())

    // 排除会把请求带走/转发的非文件管理器处理者
    val excludedPrefixes = listOf(
        "com.android.providers.media",
        "com.google.android.documentsui", // 被禁用时不会出现在列表，防御性排除
        "com.android.contacts",
        "com.miui.gallery",
        "com.miui.player"
    )
    val candidates = handlers.filter { info ->
        val pkg = info.activityInfo.packageName
        !excludedPrefixes.any { pkg.startsWith(it) }
    }
    // 优先选择通用文件入口（避免视频/音频/PDF 等专用筛选器）
    val generic = candidates.firstOrNull {
        it.activityInfo.name.endsWith(".FileActivity") || it.activityInfo.name.endsWith(".FilesActivity")
    } ?: candidates.firstOrNull()

    return when {
        generic != null -> getContent.apply {
            setClassName(generic.activityInfo.packageName, generic.activityInfo.name)
        }
        else -> getContent
    }
}

/** 设备上是否存在可用的 ACTION_CREATE_DOCUMENT 处理者 */
private fun canCreateDocument(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
    }
    return runCatching {
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
    }.getOrDefault(false)
}

private fun mimeForFileName(fileName: String): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(
        fileName.substringAfterLast('.', "").lowercase()
    ) ?: "application/octet-stream"

/**
 * 无 CREATE_DOCUMENT 处理者时的导出兜底：经 MediaStore 写入「下载/ShangKe」目录。
 * 返回成功时的展示路径。
 */
private fun saveToPublicDownloads(context: Context, fileName: String, bytes: ByteArray): Result<String> = try {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeForFileName(fileName))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ShangKe")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
    }
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Downloads.EXTERNAL_CONTENT_URI
    } else {
        // Android 8/9：Downloads 集合不可用，退回应用私有目录（无需存储权限）
        context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { dir ->
            val out = java.io.File(dir, fileName)
            out.outputStream().use { it.write(bytes) }
            return Result.success(out.absolutePath)
        } ?: return Result.failure(IllegalStateException("外部存储不可用"))
    }
    val uri = resolver.insert(collection, values)
        ?: return Result.failure(IllegalStateException("无法创建下载文件"))
    try {
        val output = resolver.openOutputStream(uri)
            ?: throw IllegalStateException("无法写入下载文件")
        output.use {
            it.write(bytes)
            it.flush()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        }
    } catch (e: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw e
    }
    Result.success("下载/ShangKe/$fileName")
} catch (e: Exception) {
    Result.failure(e)
}

@Composable
actual fun rememberFileManager(callbacks: FileManagerCallbacks): FileManager {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 使用 rememberUpdatedState 保证在重绘时始终能拿到最新的回调
    val currentCallbacks by rememberUpdatedState(callbacks)

    // 1. 图片选择器 (PickVisualMedia)
    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) {
            currentCallbacks.onImagePicked?.invoke(null)
            return@rememberLauncherForActivityResult
        }
        scope.launch(Dispatchers.IO) {
            val bitmap = runSuspendCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.onFailure { e ->
                AppLog.e(TAG, "解码所选图片失败", e)
            }.getOrNull()
            withContext(Dispatchers.Main) {
                currentCallbacks.onImagePicked?.invoke(bitmap)
            }
        }
    }

    // 2. 文件导入器：动态选路（见 buildImportIntent 注释）
    val importLauncher = rememberLauncherForActivityResult(
        contract = object : ActivityResultContracts.GetContent() {
            override fun createIntent(context: Context, input: String): Intent =
                buildImportIntent(context)
        }
    ) { uri ->
        if (uri == null) {
            currentCallbacks.onFileImported?.invoke(null, null)
            currentCallbacks.onFileImportFailed?.invoke(FileImportError.CANCELLED)
            return@rememberLauncherForActivityResult
        }
        scope.launch(Dispatchers.IO) {
            var importError: FileImportError? = null
            val bytes = runSuspendCatching {
                val stream = context.contentResolver.openInputStream(uri)
                if (stream == null) {
                    importError = FileImportError.READ_FAILED
                    null
                } else {
                    stream.use { s ->
                        val read = s.readAtMostBytes(MAX_IMPORT_BYTES)
                        if (read == null) {
                            AppLog.w(TAG, "导入文件超过上限 ${MAX_IMPORT_BYTES} 字节，已放弃读取")
                            importError = FileImportError.TOO_LARGE
                        }
                        read
                    }
                }
            }.onFailure { e ->
                AppLog.e(TAG, "读取导入文件失败", e)
                importError = FileImportError.READ_FAILED
            }.getOrNull()
            val fileName = queryDisplayName(context, uri)
            val failedReason = importError
            withContext(Dispatchers.Main) {
                currentCallbacks.onFileImported?.invoke(bytes, fileName)
                if (bytes == null && failedReason != null) {
                    currentCallbacks.onFileImportFailed?.invoke(failedReason)
                }
            }
        }
    }

    // 2b. 大文件流式导入器（备份 ZIP 专用）：直接流式落盘到缓存临时文件，不整包进堆内存
    var pendingStreamMaxBytes by remember { mutableStateOf(MAX_BACKUP_ZIP_BYTES) }
    val streamImportLauncher = rememberLauncherForActivityResult(
        contract = object : ActivityResultContracts.GetContent() {
            override fun createIntent(context: Context, input: String): Intent =
                buildImportIntent(context)
        }
    ) { uri ->
        if (uri == null) {
            currentCallbacks.onFileStreamImported?.invoke(null, null, FileImportError.CANCELLED)
            return@rememberLauncherForActivityResult
        }
        val maxBytes = pendingStreamMaxBytes
        scope.launch(Dispatchers.IO) {
            val fileName = queryDisplayName(context, uri)
            var tempFile: java.io.File? = null
            var resultPath: String? = null
            var error: FileImportError? = null
            runSuspendCatching {
                val created = java.io.File.createTempFile("shangke_import_", ".zip", context.cacheDir)
                tempFile = created
                val stream = context.contentResolver.openInputStream(uri)
                if (stream == null) {
                    error = FileImportError.READ_FAILED
                } else {
                    val copied = stream.use { copyStreamAtMostToFile(it, created, maxBytes) }
                    if (copied == null) {
                        AppLog.w(TAG, "流式导入文件超过上限 $maxBytes 字节，已中止读取")
                        error = FileImportError.TOO_LARGE
                    } else {
                        resultPath = created.absolutePath
                    }
                }
            }.onFailure { e ->
                AppLog.e(TAG, "流式读取导入文件失败", e)
                error = FileImportError.READ_FAILED
            }
            if (resultPath == null) {
                tempFile?.let { f -> runCatching { f.delete() } }
            }
            withContext(Dispatchers.Main) {
                currentCallbacks.onFileStreamImported?.invoke(resultPath, fileName, error)
            }
        }
    }

    // 3. 文件导出器 (CreateDocument)
    // 将待导出字节暂存到 cacheDir 临时文件并用 rememberSaveable 持有路径，
    // 防止打开系统文件选择器期间 Activity 重建导致内存 ByteArray 丢失。
    var pendingExportTempPath by rememberSaveable { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val tempPath = pendingExportTempPath
        pendingExportTempPath = null
        val tempFile = tempPath?.let { java.io.File(it) }
        if (uri == null || tempFile == null || !tempFile.isFile) {
            tempFile?.let { runCatching { it.delete() } }
            val status = if (uri == null) FileExportStatus.CANCELLED else FileExportStatus.FAILED
            currentCallbacks.onFileExported?.invoke(false)
            currentCallbacks.onFileExportResult?.invoke(status)
            return@rememberLauncherForActivityResult
        }
        scope.launch(Dispatchers.IO) {
            val success = try {
                runSuspendCatching {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("输出流为空")
                    tempFile.inputStream().use { input ->
                        output.use { stream ->
                            input.copyTo(stream)
                            stream.flush()
                        }
                    }
                    true
                }.onFailure { e ->
                    AppLog.e(TAG, "写出导出文件失败", e)
                }.getOrDefault(false)
            } finally {
                runCatching { tempFile.delete() }
            }
            withContext(Dispatchers.Main) {
                currentCallbacks.onFileExported?.invoke(success)
                currentCallbacks.onFileExportResult?.invoke(
                    if (success) FileExportStatus.SAVED else FileExportStatus.FAILED
                )
            }
        }
    }

    // i18n：用 rememberUpdatedState 保证应用内切换语言后提示文案实时跟随。
    val msgImagePickerOpenFailed by rememberUpdatedState(stringResource(Res.string.toast_image_picker_open_failed))
    val msgFilePickerOpenFailed by rememberUpdatedState(stringResource(Res.string.toast_file_picker_open_failed))
    val msgSaveDialogOpenFailed by rememberUpdatedState(stringResource(Res.string.toast_save_dialog_open_failed))
    val msgSavedTo by rememberUpdatedState(stringResource(Res.string.toast_saved_to))
    val msgSaveFileFailed by rememberUpdatedState(stringResource(Res.string.toast_save_file_failed))
    return remember {
        AndroidFileManager(
            onPickImage = {
                try {
                    imageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (e: Exception) {
                    ToastManager.show(msgImagePickerOpenFailed.format(e.message ?: ""))
                }
            },
            onImportFile = { _ ->
                try {
                    importLauncher.launch("*/*")
                } catch (e: Exception) {
                    // 兜底：选择器拉起失败不再导致闪退，仅提示用户
                    ToastManager.show(msgFilePickerOpenFailed.format(e.message ?: ""))
                    currentCallbacks.onFileImported?.invoke(null, null)
                    currentCallbacks.onFileImportFailed?.invoke(FileImportError.READ_FAILED)
                }
            },
            onImportFileStream = { _, maxBytes ->
                pendingStreamMaxBytes = maxBytes
                try {
                    streamImportLauncher.launch("*/*")
                } catch (e: Exception) {
                    ToastManager.show(msgFilePickerOpenFailed.format(e.message ?: ""))
                    currentCallbacks.onFileStreamImported?.invoke(null, null, FileImportError.READ_FAILED)
                }
            },
            onExportFile = { fileName, bytes ->
                if (canCreateDocument(context)) {
                    scope.launch(Dispatchers.IO) {
                        var staging: java.io.File? = null
                        val stagedFile = runSuspendCatching {
                            val file = java.io.File.createTempFile("shangke_export_", ".tmp", context.cacheDir)
                            staging = file
                            file.outputStream().use { out ->
                                out.write(bytes)
                                out.flush()
                            }
                            file
                        }.onFailure { e ->
                            staging?.let { runCatching { it.delete() } }
                            AppLog.e(TAG, "暂存导出文件失败", e)
                        }.getOrNull()
                        withContext(Dispatchers.Main) {
                            if (stagedFile == null) {
                                ToastManager.show(msgSaveFileFailed.format("cache write failed"))
                                currentCallbacks.onFileExported?.invoke(false)
                                currentCallbacks.onFileExportResult?.invoke(FileExportStatus.FAILED)
                                return@withContext
                            }
                            pendingExportTempPath?.let { old -> runCatching { java.io.File(old).delete() } }
                            pendingExportTempPath = stagedFile.absolutePath
                            try {
                                exportLauncher.launch(fileName)
                            } catch (e: Exception) {
                                pendingExportTempPath = null
                                runCatching { stagedFile.delete() }
                                ToastManager.show(msgSaveDialogOpenFailed.format(e.message ?: ""))
                                currentCallbacks.onFileExported?.invoke(false)
                                currentCallbacks.onFileExportResult?.invoke(FileExportStatus.FAILED)
                            }
                        }
                    }
                } else {
                    // 本机无 SAF 保存入口（如 MIUI 禁用 DocumentsUI）：直接写入公共下载目录
                    scope.launch(Dispatchers.IO) {
                        val result = saveToPublicDownloads(context, fileName, bytes)
                        withContext(Dispatchers.Main) {
                            result.fold(
                                onSuccess = { path ->
                                    ToastManager.show(msgSavedTo.format(path))
                                    currentCallbacks.onFileExported?.invoke(true)
                                    currentCallbacks.onFileExportResult?.invoke(FileExportStatus.SAVED)
                                },
                                onFailure = { e ->
                                    ToastManager.show(msgSaveFileFailed.format(e.message ?: ""))
                                    currentCallbacks.onFileExported?.invoke(false)
                                    currentCallbacks.onFileExportResult?.invoke(FileExportStatus.FAILED)
                                }
                            )
                        }
                    }
                }
            }
        )
    }
}
