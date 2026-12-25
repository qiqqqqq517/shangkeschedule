package com.shangkeschedule.ui.components

import android.content.Intent
import androidx.core.content.FileProvider
import okio.Path.Companion.toPath
import org.koin.core.context.GlobalContext

actual val isShareDialogSupported: Boolean = true

actual fun platformShareFile(filePath: String, mimeType: String, chooserTitle: String) {
    shareFile(filePath = filePath, mimeType = mimeType, text = null, subject = null, chooserTitle = chooserTitle)
}

actual fun platformShareTextWithFile(
    subject: String,
    text: String,
    filePath: String,
    mimeType: String,
    chooserTitle: String
) {
    shareFile(filePath = filePath, mimeType = mimeType, text = text, subject = subject, chooserTitle = chooserTitle)
}

/** [platformShareFile] / [platformShareTextWithFile] 的公共实现（有 text 时即「文本 + 附件」分享）。 */
private fun shareFile(
    filePath: String,
    mimeType: String,
    text: String?,
    subject: String?,
    chooserTitle: String
) {
    val context = GlobalContext.get().get<android.content.Context>()

    val file = filePath.toPath().toFile()
    if (!file.exists()) return

    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    val shareIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_STREAM, uri)
        type = mimeType
        if (text != null) putExtra(Intent.EXTRA_TEXT, text)
        if (subject != null) putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
