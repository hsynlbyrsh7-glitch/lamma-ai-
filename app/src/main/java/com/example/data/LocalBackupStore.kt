package com.example.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalBackupInfo(
    val fileName: String,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val path: String,
)

/**
 * Manages safe rotating JSON backups of LAMMA_BRAIN inside app-private storage (`filesDir`).
 * Requires zero runtime storage permissions and never touches external or shared folders.
 */
object LocalBackupStore {
    private const val BACKUP_DIR_NAME = "lamma_backups"
    private const val MAX_BACKUPS = 5

    private fun backupDir(context: Context): File =
        File(context.applicationContext.filesDir, BACKUP_DIR_NAME).apply { mkdirs() }

    fun saveRotatingBackup(context: Context, jsonContent: String): Result<LocalBackupInfo> = runCatching {
        require(jsonContent.isNotBlank()) { "محتوى النسخة الاحتياطية فارغ." }
        val dir = backupDir(context)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val file = File(dir, "lamma_brain_backup_$stamp.json")
        file.writeText(jsonContent, Charsets.UTF_8)

        // Keep only latest MAX_BACKUPS files to avoid unbounded disk usage
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        files.drop(MAX_BACKUPS).forEach { old -> old.delete() }

        LocalBackupInfo(
            fileName = file.name,
            sizeBytes = file.length(),
            createdAtMillis = file.lastModified(),
            path = file.absolutePath,
        )
    }

    fun listBackups(context: Context): List<LocalBackupInfo> {
        val dir = backupDir(context)
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                LocalBackupInfo(
                    fileName = f.name,
                    sizeBytes = f.length(),
                    createdAtMillis = f.lastModified(),
                    path = f.absolutePath,
                )
            }
            .orEmpty()
    }

    fun readBackup(context: Context, fileName: String): Result<String> = runCatching {
        require(!fileName.contains("..") && !fileName.contains("/") && !fileName.contains("\\")) {
            "اسم ملف غير صالح."
        }
        val file = File(backupDir(context), fileName)
        require(file.exists() && file.isFile) { "ملف النسخة الاحتياطية غير موجود." }
        file.readText(Charsets.UTF_8)
    }
}
