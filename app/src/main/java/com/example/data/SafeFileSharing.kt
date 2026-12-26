package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * Play-Policy-compliant helpers for SAF file picking filters and restricted FileProvider sharing.
 * Shares ONLY files inside app-private `lamma_backups/` and `social_studio/` folders.
 */
object SafeFileSharing {
    private val ALLOWED_PRIVATE_DIRS = setOf("lamma_backups", "social_studio")

    /**
     * Flexible SAF MIME filter so OEM file managers (Samsung, Xiaomi, etc.)
     * never hide `.json`, `.md`, `.log`, or `.zip` files labeled as `application/octet-stream`.
     * Actual file format validation runs strictly after the user picks the URI.
     */
    val JSON_PICKER_MIME_TYPES: Array<String> = arrayOf("*/*")
    val ZIP_PICKER_MIME_TYPES: Array<String> = arrayOf("*/*")

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
        }
    }

    fun isAllowedPrivateFile(context: Context, file: File): Boolean {
        val filesRoot = context.applicationContext.filesDir.canonicalFile
        val target = runCatching { file.canonicalFile }.getOrNull() ?: return false
        return ALLOWED_PRIVATE_DIRS.any { dirName ->
            val allowedDir = File(filesRoot, dirName).canonicalFile
            val allowedPrefix = allowedDir.path.trimEnd(File.separatorChar) + File.separatorChar
            target.path.startsWith(allowedPrefix)
        }
    }

    fun resolveShareableUri(context: Context, file: File): Result<Uri> = runCatching {
        require(file.exists() && file.isFile) { "الملف المطلوب غير موجود على الجهاز (${file.name})." }
        require(isAllowedPrivateFile(context, file)) { "مشاركة هذا المسار غير مسموحة لأسباب أمنية." }
        val authority = "${context.packageName}.fileprovider"
        FileProvider.getUriForFile(context, authority, file)
    }

    fun sharePrivateFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String = "مشاركة الملف",
    ): Result<Unit> = runCatching {
        val uri = resolveShareableUri(context, file).getOrThrow()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "application/octet-stream" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
