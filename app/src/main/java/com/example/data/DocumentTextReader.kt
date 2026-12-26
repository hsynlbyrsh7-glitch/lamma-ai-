package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

data class LoadedDocumentText(
    val displayName: String,
    val mimeType: String,
    val text: String,
    val originalBytes: Int,
    val truncated: Boolean,
)

/**
 * Play-Policy-compliant document text loader using Android SAF (OpenDocument).
 * Requires ZERO broad storage permissions. Supports UTF-8 text-based formats safely
 * and returns honest Arabic errors for binary PDF/DOCX files without a native parser.
 */
object DocumentTextReader {
    const val MAX_BYTES = 100 * 1024
    const val MAX_CHARS = 12_000

    val SUPPORTED_MIME_TYPES = arrayOf(
        "text/plain",
        "text/markdown",
        "text/csv",
        "text/html",
        "application/json",
        "application/xml",
        "text/xml",
        "application/octet-stream",
    )

    /**
     * Passed to Android SAF OpenDocument so OEM file managers never hide `.md`, `.log`,
     * `.json`, or UTF-8 text files when MIME detection is missing. Validation happens strictly
     * inside [isSupportedMimeOrName] and [decodeStream].
     */
    val PICKER_MIME_TYPES = arrayOf("*/*")

    private val BLOCKED_BINARY_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "rar", "png", "jpg", "jpeg", "mp4")
    private val SCRIPT_STYLE_REGEX = Regex("<(script|style)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val TAG_REGEX = Regex("<[^>]+>")
    private val WHITESPACE_REGEX = Regex("[ \\t\\x0B\\f\\r]+")
    private val MULTI_NEWLINE_REGEX = Regex("\\n{3,}")

    fun isSupportedMimeOrName(mimeType: String?, fileName: String?): Boolean {
        val cleanMime = mimeType?.lowercase()?.trim().orEmpty()
        val ext = fileName?.substringAfterLast('.', "")?.lowercase()?.trim().orEmpty()
        if (ext in BLOCKED_BINARY_EXTENSIONS) return false
        if (cleanMime.startsWith("text/")) return true
        if (cleanMime in setOf("application/json", "application/xml", "application/javascript")) return true
        return ext in setOf("txt", "md", "csv", "json", "html", "htm", "xml", "log")
    }

    fun decodeStream(
        inputStream: InputStream,
        displayName: String,
        mimeType: String,
        maxBytes: Int = MAX_BYTES,
        maxChars: Int = MAX_CHARS,
    ): Result<LoadedDocumentText> = runCatching {
        if (!isSupportedMimeOrName(mimeType, displayName)) {
            throw IllegalArgumentException(
                "صيغة الملف غير مدعومة للقراءة المحلية المباشرة ($displayName). يدعم التطبيق حالياً: TXT, MD, CSV, JSON, HTML, XML (ملفات PDF/DOCX تحتاج محللاً خارجياً أو نسخ النص مباشرة)."
            )
        }
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
        var totalRead = 0
        var truncated = false
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            val remaining = maxBytes - totalRead
            if (read > remaining) {
                if (remaining > 0) out.write(buffer, 0, remaining)
                totalRead += remaining
                truncated = true
                break
            }
            out.write(buffer, 0, read)
            totalRead += read
        }
        val rawText = String(out.toByteArray(), StandardCharsets.UTF_8)
        val cleaned = if (mimeType.contains("html", ignoreCase = true) || displayName.endsWith(".html", true) || displayName.endsWith(".htm", true)) {
            stripHtmlTags(rawText)
        } else {
            rawText.replace("\r\n", "\n").trim()
        }
        if (cleaned.isBlank()) {
            throw IllegalStateException("الملف فارغ أو لا يحتوي على نص مقروء.")
        }
        val finalTruncated = truncated || cleaned.length > maxChars
        LoadedDocumentText(
            displayName = displayName.ifBlank { "مستند نصي" },
            mimeType = mimeType.ifBlank { "text/plain" },
            text = cleaned.take(maxChars),
            originalBytes = totalRead,
            truncated = finalTruncated,
        )
    }

    fun stripHtmlTags(html: String): String {
        val noScripts = SCRIPT_STYLE_REGEX.replace(html, " ")
        val withBreaks = noScripts
            .replace(Regex("</?(p|div|br|li|h[1-6]|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
        val noTags = TAG_REGEX.replace(withBreaks, " ")
        val decoded = noTags
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        val collapsedSpaces = WHITESPACE_REGEX.replace(decoded, " ")
        return MULTI_NEWLINE_REGEX.replace(collapsedSpaces, "\n\n").trim()
    }

    fun readFromUri(context: Context, uri: Uri): Result<LoadedDocumentText> {
        val startedAt = System.currentTimeMillis()
        val mimeType = context.contentResolver.getType(uri).orEmpty()
        val displayName = resolveDisplayName(context, uri)
        val result = runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("تعذر فتح الملف المختار.")
            stream.use { decodeStream(it, displayName, mimeType).getOrThrow() }
        }
        val latency = System.currentTimeMillis() - startedAt
        result.fold(
            onSuccess = { ToolsUsageTracker.recordSuccess(ToolsUsageTracker.PROVIDER_DOCUMENT_READER, latency) },
            onFailure = { ToolsUsageTracker.recordFailure(ToolsUsageTracker.PROVIDER_DOCUMENT_READER, latency, it.localizedMessage.orEmpty()) },
        )
        return result
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty().ifBlank { "document.txt" } }
    }
}
