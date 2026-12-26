package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class ZipFileEntry(
    val path: String,
    val sizeBytes: Long,
    val snippet: String?,
    val previewUnavailableReason: String? = null,
) {
    val extension: String
        get() = path.substringAfterLast('/', path).substringAfterLast('.', "").lowercase()

    val isTextPreviewable: Boolean
        get() = snippet != null

    val isCodeFile: Boolean
        get() = extension in setOf("kt", "java", "xml", "kts", "gradle", "toml", "json", "pro", "properties")
}

data class StaticFinding(
    val severity: String, // "HIGH", "WARN", "INFO"
    val filePath: String,
    val messageAr: String,
)

data class InspectedProject(
    val archiveName: String,
    val totalEntries: Int,
    val totalBytesRead: Long,
    val files: List<ZipFileEntry>,
    val findings: List<StaticFinding>,
    val codeContextForAi: String,
    val truncatedAtLimit: Boolean = false,
) {
    fun buildSummaryText(): String {
        val high = findings.count { it.severity == "HIGH" }
        val warn = findings.count { it.severity == "WARN" }
        val info = findings.count { it.severity == "INFO" }
        return buildString {
            appendLine("الملف: $archiveName ($totalEntries عنصر)")
            appendLine("الفحص الثابت: $high حرجة • $warn تحذيرات • $info ملاحظات")
            findings.take(10).forEach { f ->
                appendLine("- [${f.severity}] ${f.filePath}: ${f.messageAr}")
            }
        }.trim()
    }
}

object ZipProjectInspector {
    private const val MAX_ENTRIES = 600
    private const val MAX_TOTAL_BYTES = 5_000_000L
    private const val MAX_SINGLE_FILE_BYTES = 180_000L

    private val inspectableExtensions = setOf("kt", "java", "xml", "kts", "gradle", "toml", "json", "md", "pro", "properties")
    private val secretPatterns = listOf(
        Regex("""AIza[0-9A-Za-z\-_]{20,}""") to "تم اكتشاف نمط يشبه مفتاح API (AIza...) داخل الملف.",
        Regex("""sk-[0-9A-Za-z]{20,}""") to "تم اكتشاف نمط يشبه مفتاح سري (sk-...) داخل الكود.",
        Regex("""(?i)password\s*=\s*"[^"]{4,}"""") to "كلمة مرور مكتوبة نصياً داخل الملف.",
    )

    suspend fun inspectZip(context: Context, uri: Uri, displayName: String): Result<InspectedProject> =
        withContext(Dispatchers.IO) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("تعذر فتح ملف المشروع."))

                val entries = mutableListOf<ZipFileEntry>()
                val findings = mutableListOf<StaticFinding>()
                val aiContext = StringBuilder()
                var totalEntries = 0
                var totalBytesRead = 0L
                var sawManifest = false
                var sawGradle = false
                var sawInternetPerm = false
                var truncatedAtLimit = false

                ZipInputStream(inputStream).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        totalEntries++
                        if (totalEntries > MAX_ENTRIES) {
                            truncatedAtLimit = true
                            findings.add(StaticFinding("INFO", displayName, "تم إيقاف الفحص عند $MAX_ENTRIES ملف للحماية من تضخم الأرشيف."))
                            break
                        }

                        val safePath = sanitizeZipPath(entry.name)
                        if (safePath == null) {
                            findings.add(StaticFinding("HIGH", entry.name, "تم تجاهل مسار غير آمن (احتمال Zip-Slip)."))
                            zis.closeEntry()
                            continue
                        }
                        if (entry.isDirectory || safePath.startsWith(".git/") || safePath.contains("/build/")) {
                            zis.closeEntry()
                            continue
                        }

                        val ext = safePath.substringAfterLast('.', "").lowercase()
                        val isTextCandidate = ext in inspectableExtensions
                        var textContent: String? = null

                        if (isTextCandidate && totalBytesRead < MAX_TOTAL_BYTES) {
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var fileBytes = 0L
                            while (fileBytes < MAX_SINGLE_FILE_BYTES && totalBytesRead < MAX_TOTAL_BYTES) {
                                val r = zis.read(buf, 0, minOf(buf.size.toLong(), MAX_SINGLE_FILE_BYTES - fileBytes).toInt())
                                if (r == -1) break
                                out.write(buf, 0, r)
                                fileBytes += r
                                totalBytesRead += r
                            }
                            textContent = out.toString(Charsets.UTF_8.name())
                        }

                        val previewReason = when {
                            textContent != null -> null
                            !isTextCandidate -> "ملف ثنائي أو بصيغة غير نصية (${ext.ifBlank { "بدون امتداد" }}) — لا تتوفر معاينة نصية مباشرة."
                            else -> "تم الوصول إلى حد القراءة الآمن (${MAX_TOTAL_BYTES / 1_000_000} MB) لهذا الأرشيف."
                        }

                        val finalSize = if (entry.size > 0) entry.size else (textContent?.length?.toLong() ?: 0L)
                        entries.add(
                            ZipFileEntry(
                                path = safePath,
                                sizeBytes = finalSize,
                                snippet = textContent?.take(8000),
                                previewUnavailableReason = previewReason,
                            )
                        )

                        if (textContent != null) {
                            // Static checks
                            if (safePath.endsWith("AndroidManifest.xml")) {
                                sawManifest = true
                                if ("android.permission.INTERNET" in textContent) sawInternetPerm = true
                                if ("usesCleartextTraffic=\"true\"" in textContent) {
                                    findings.add(StaticFinding("WARN", safePath, "تم تفعيل usesCleartextTraffic=true؛ يُفضّل HTTPS فقط."))
                                }
                                if ("READ_EXTERNAL_STORAGE" in textContent || "READ_MEDIA_IMAGES" in textContent) {
                                    findings.add(StaticFinding("WARN", safePath, "إذن تخزين واسع — يُنصح باستخدام Android Photo Picker."))
                                }
                            }
                            if (safePath.endsWith("build.gradle.kts") || safePath.endsWith("build.gradle")) {
                                sawGradle = true
                                if ("com.example" in textContent && "applicationId" in textContent) {
                                    findings.add(StaticFinding("INFO", safePath, "تأكد أن applicationId فريد وليس com.example قبل النشر."))
                                }
                            }
                            if ("signInAnonymously(" in textContent) {
                                findings.add(StaticFinding("HIGH", safePath, "تم اكتشاف استخدام تسجيل دخول مجهول (signInAnonymously)."))
                            }
                            secretPatterns.forEach { (regex, msg) ->
                                if (regex.containsMatchIn(textContent)) {
                                    findings.add(StaticFinding("HIGH", safePath, msg))
                                }
                            }
                            val lineCount = textContent.count { it == '\n' } + 1
                            if (ext == "kt" && lineCount > 550) {
                                findings.add(StaticFinding("INFO", safePath, "ملف كبير ($lineCount سطر)؛ يُفضّل تقسيمه لتحسين الصيانة."))
                            }
                            val todoCount = Regex("\\bTODO\\b").findAll(textContent).count()
                            if (todoCount >= 3) {
                                findings.add(StaticFinding("INFO", safePath, "يحتوي على $todoCount تعليق TODO غير مكتمل."))
                            }

                            if (aiContext.length < 14_000 &&
                                (safePath.endsWith("AndroidManifest.xml") ||
                                    safePath.endsWith("build.gradle.kts") ||
                                    safePath.endsWith("MainActivity.kt") ||
                                    ext == "kt")
                            ) {
                                aiContext.appendLine("=== $safePath ===")
                                aiContext.appendLine(textContent.take(1800))
                            }
                        }

                        zis.closeEntry()
                    }
                }

                if (totalEntries == 0) {
                    return@withContext Result.failure(
                        IllegalArgumentException("الملف المختار ($displayName) ليس أرشيف ZIP صالحاً أو أنه فارغ.")
                    )
                }

                if (!sawManifest) {
                    findings.add(StaticFinding("WARN", displayName, "لم يُعثر على AndroidManifest.xml داخل الأرشيف."))
                }
                if (!sawGradle) {
                    findings.add(StaticFinding("WARN", displayName, "لم يُعثر على ملف build.gradle أو build.gradle.kts."))
                }
                if (sawManifest && !sawInternetPerm) {
                    findings.add(StaticFinding("INFO", "AndroidManifest.xml", "إذن INTERNET غير مذكور في المانيفست."))
                }

                Result.success(
                    InspectedProject(
                        archiveName = displayName,
                        totalEntries = totalEntries,
                        totalBytesRead = totalBytesRead,
                        files = entries.sortedBy { it.path },
                        findings = findings,
                        codeContextForAi = aiContext.toString(),
                        truncatedAtLimit = truncatedAtLimit,
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun sanitizeZipPath(rawName: String): String? {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) return null
        if (normalized.contains("..") || normalized.startsWith("/") || normalized.contains("\u0000")) {
            return null
        }
        return normalized
    }
}
