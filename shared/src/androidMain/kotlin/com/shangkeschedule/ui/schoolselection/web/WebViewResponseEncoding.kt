package com.shangkeschedule.ui.schoolselection.web

import android.webkit.WebResourceResponse
import com.shangkeschedule.tool.AppLog
import io.ktor.http.parseHeaderValue
import io.ktor.http.parsing.ParseException
import java.net.URI

private const val INTERCEPT_ENCODING_TAG = "WebViewInterceptor"
internal const val HTTP_OK_STATUS = 200

private const val UTF8_ASCII_MAX = 0x7F
private const val UTF8_CONT_MIN = 0x80
private const val UTF8_CONT_MAX = 0xBF
private const val UTF8_2BYTE_MIN = 0xC2
private const val UTF8_2BYTE_MAX = 0xDF
private const val UTF8_3BYTE_MIN = 0xE0
private const val UTF8_3BYTE_MAX = 0xEF
private const val UTF8_3BYTE_E0_MIN = 0xA0
private const val UTF8_3BYTE_ED = 0xED
private const val UTF8_3BYTE_ED_MAX = 0x9F
private const val UTF8_4BYTE_MIN = 0xF0
private const val UTF8_4BYTE_MAX = 0xF4
private const val UTF8_4BYTE_F0_MIN = 0x90
private const val UTF8_4BYTE_F4_MAX = 0x8F
private const val BYTE_MASK = 0xFF
private const val UTF8_LEN_2 = 2
private const val UTF8_LEN_3 = 3
private const val UTF8_LEN_4 = 4
private const val UTF8_BOM_LENGTH = 3
private const val UTF8_BOM_B0 = 0xEF.toByte()
private const val UTF8_BOM_B1 = 0xBB.toByte()
private const val UTF8_BOM_B2 = 0xBF.toByte()

internal fun containsUtf8Charset(charset: String): Boolean {
    val normalized = charset.lowercase().replace("_", "")
    return normalized.contains("utf8") || normalized.contains("utf-8")
}

internal fun parseMimeAndEncoding(contentTypeHeader: String?): Pair<String, String> {
    if (contentTypeHeader.isNullOrBlank()) return "text/html" to "UTF-8"
    var mimeType = "text/html"
    var encoding = "UTF-8"
    try {
        val parsedHeader = parseHeaderValue(contentTypeHeader)
        if (parsedHeader.isNotEmpty()) {
            mimeType = parsedHeader[0].value.substringBefore(";")
            val charsetParam = parsedHeader[0].params.find { it.name.equals("charset", ignoreCase = true) }
            if (charsetParam != null) {
                encoding = charsetParam.value
            }
        }
    } catch (_: ParseException) {
        mimeType = contentTypeHeader.substringBefore(";")
        if (contentTypeHeader.contains("charset=")) {
            encoding = contentTypeHeader.substringAfter("charset=").substringBefore(";")
        }
    }
    return mimeType to encoding
}

internal fun detectEffectiveEncoding(rawBytes: ByteArray, declaredEncoding: String, isMainFrame: Boolean): String {
    if (containsUtf8Charset(declaredEncoding)) return declaredEncoding
    val validUtf8 = isValidUtf8Bytes(rawBytes)
    val verboseLog = isMainFrame || declaredEncoding.equals("ISO-8859-1", ignoreCase = true)
    if (verboseLog) {
        val resultLabel = if (validUtf8) "UTF-8" else "keep"
        AppLog.i(INTERCEPT_ENCODING_TAG, "ENC-CHECK declared=$declaredEncoding validUtf8=$validUtf8 -> $resultLabel")
    }
    return if (validUtf8) "UTF-8" else declaredEncoding
}

private fun isValidUtf8Bytes(bytes: ByteArray): Boolean {
    var i = 0
    while (i < bytes.size) {
        val step = utf8SequenceLengthAt(bytes, i) ?: return false
        i += step
    }
    return true
}

private fun utf8SequenceLengthAt(bytes: ByteArray, index: Int): Int? {
    val lead = bytes[index].toInt() and BYTE_MASK
    val length = when (lead) {
        in 0..UTF8_ASCII_MAX -> 1
        in UTF8_2BYTE_MIN..UTF8_2BYTE_MAX -> UTF8_LEN_2
        in UTF8_3BYTE_MIN..UTF8_3BYTE_MAX -> UTF8_LEN_3
        in UTF8_4BYTE_MIN..UTF8_4BYTE_MAX -> UTF8_LEN_4
        else -> return null
    }
    val valid = index + length <= bytes.size &&
        hasValidContinuationBytes(bytes, index, length) &&
        isValidUtf8Boundary(lead, if (length > 1) bytes[index + 1].toInt() and BYTE_MASK else 0, length)
    return if (valid) length else null
}

private fun hasValidContinuationBytes(bytes: ByteArray, index: Int, length: Int): Boolean =
    (1 until length).all { offset ->
        val cb = bytes[index + offset].toInt() and BYTE_MASK
        cb in UTF8_CONT_MIN..UTF8_CONT_MAX
    }

private fun isValidUtf8Boundary(lead: Int, next: Int, length: Int): Boolean = when (length) {
    UTF8_LEN_3 -> !(lead == UTF8_3BYTE_MIN && next < UTF8_3BYTE_E0_MIN) &&
        !(lead == UTF8_3BYTE_ED && next > UTF8_3BYTE_ED_MAX)
    UTF8_LEN_4 -> !(lead == UTF8_4BYTE_MIN && next < UTF8_4BYTE_F0_MIN) &&
        !(lead == UTF8_4BYTE_MAX && next > UTF8_4BYTE_F4_MAX)
    else -> true
}

internal fun resolveAbsoluteUrl(baseUrl: String, location: String): String =
    runCatching { URI(baseUrl).resolve(location).toString() }.getOrDefault(location)

/** 将字符串安全地转义为嵌在 HTML <script> 单引号字面量中的 JS 字符串。 */
internal fun escapeJsStringForHtml(input: String): String = buildString {
    for (c in input) {
        when (c) {
            '\\' -> append("\\\\")
            '\'' -> append("\\'")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '<' -> append("\\u003C")
            '>' -> append("\\u003E")
            else -> append(c)
        }
    }
}

/** 剥离 HTML 响应开头可能重复出现的 UTF-8 BOM（EF BB BF）。 */
internal fun stripLeadingUtf8Bom(rawBytes: ByteArray): ByteArray {
    var i = 0
    while (isUtf8BomAt(rawBytes, i)) i += UTF8_BOM_LENGTH
    return if (i > 0) rawBytes.copyOfRange(i, rawBytes.size) else rawBytes
}

private fun isUtf8BomAt(bytes: ByteArray, index: Int): Boolean =
    index + 2 < bytes.size &&
        bytes[index] == UTF8_BOM_B0 &&
        bytes[index + 1] == UTF8_BOM_B1 &&
        bytes[index + 2] == UTF8_BOM_B2
