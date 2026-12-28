package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class ExtractedReferenceFrame(
    val timestampSec: Float,
    val bitmap: Bitmap,
    val savedThumbnailPath: String,
)

/**
 * Handles local MP4/MOV video import (zero-permission SAF/PhotoPicker URIs),
 * compliant public metadata checks for TikTok/Facebook links (NO DRM/download bypass),
 * and real video frame/metadata extraction via MediaMetadataRetriever.
 */
object ReferenceVideoLinkResolver {

    const val MAX_LOCAL_VIDEO_BYTES = 100L * 1024L * 1024L // 100 MB safety ceiling
    const val MAX_INLINE_GEMINI_VIDEO_BYTES = 15L * 1024L * 1024L // Keep well under 20 MB inline limit

    private val ALLOWED_TIKTOK_HOSTS = setOf(
        "tiktok.com", "www.tiktok.com", "m.tiktok.com", "vm.tiktok.com", "vt.tiktok.com"
    )
    private val ALLOWED_FACEBOOK_HOSTS = setOf(
        "facebook.com", "www.facebook.com", "m.facebook.com", "web.facebook.com", "fb.watch"
    )
    private val FORBIDDEN_CHARS = listOf(";", "|", "`", "$", "<", ">", "\n", "\r", "\\", "\"", "'")

    private val metadataHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun referencesDir(context: Context): File =
        File(VideoStudioStore.mediaDir(context), "references").apply { mkdirs() }

    fun detectPlatform(rawUrl: String): ReferencePlatform? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || FORBIDDEN_CHARS.any { it in trimmed } || trimmed.any { it.isWhitespace() }) {
            return null
        }
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (!uri.rawUserInfo.isNullOrEmpty()) return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        if (ExternalEndpointValidator.isPrivateOrLoopbackIpLiteral(host)) return null
        return when {
            host in ALLOWED_TIKTOK_HOSTS -> ReferencePlatform.TIKTOK
            host in ALLOWED_FACEBOOK_HOSTS -> ReferencePlatform.FACEBOOK
            else -> null
        }
    }

    /**
     * Checks public oEmbed/OpenGraph metadata only.
     * Strictly respects platform protections: NEVER bypasses login walls, watermarks, or download blocks.
     * When direct video access is restricted (typical for TikTok/Facebook), instructs the user
     * to upload the MP4/MOV file from their device.
     */
    suspend fun inspectPublicSocialLink(rawUrl: String): Result<ReferenceSourceMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawUrl.trim()
            val platform = detectPlatform(trimmed)
                ?: throw IllegalArgumentException("أدخل رابط https:// صالحاً من TikTok أو Facebook فقط.")

            when (platform) {
                ReferencePlatform.TIKTOK -> fetchTikTokPublicOembed(trimmed)
                ReferencePlatform.FACEBOOK -> fetchFacebookPublicMeta(trimmed)
                ReferencePlatform.LOCAL_FILE -> throw IllegalArgumentException("استخدم زر رفع الفيديو من الهاتف للملفات المحلية.")
            }
        }
    }

    private fun fetchTikTokPublicOembed(url: String): ReferenceSourceMeta {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val oembedUrl = "https://www.tiktok.com/oembed?url=$encoded"
        val req = Request.Builder()
            .url(oembedUrl)
            .header("User-Agent", "LAMMA-AI-VideoEditor/1.0")
            .get()
            .build()

        var title = ""
        var author = ""
        var thumb = ""
        val fetched = runCatching {
            metadataHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body?.string().orEmpty()
                val obj = JSONObject(body)
                title = obj.optString("title", "").trim()
                author = obj.optString("author_name", "").trim()
                thumb = obj.optString("thumbnail_url", "").trim().takeIf { it.startsWith("https://") }.orEmpty()
                true
            }
        }.getOrDefault(false)

        val notice = if (fetched && (title.isNotEmpty() || author.isNotEmpty())) {
            "تم جلب البيانات العامة للفيديو من TikTok فقط، لكن المنصة تمنع تنزيل ملف الفيديو مباشرةً احتراماً لحقوق الصانع وقيود TikTok. يرجى رفع ملف الفيديو (MP4/MOV) من هاتفك لتحليله بصرياً بالكامل."
        } else {
            "تعذر جلب الفيديو من رابط TikTok بسبب قيود المنصة أو خصوصية المقطع. حفاظاً على حقوق أصحاب المحتوى لا نتجاوز قيود التنزيل — يرجى رفع ملف MP4 أو MOV من هاتفك مباشرة."
        }

        return ReferenceSourceMeta(
            platform = ReferencePlatform.TIKTOK,
            sourceUrl = url,
            displayName = title.ifBlank { "رابط TikTok" }.take(80),
            publicTitle = title,
            publicAuthor = author,
            publicThumbnailUrl = thumb,
            downloadRestricted = true,
            noticeAr = notice,
        )
    }

    private fun fetchFacebookPublicMeta(url: String): ReferenceSourceMeta {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "LAMMA-AI-VideoEditor/1.0")
            .header("Accept", "text/html")
            .get()
            .build()

        var title = ""
        var thumb = ""
        val fetched = runCatching {
            metadataHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val html = resp.body?.string().orEmpty().take(120_000)
                title = extractMetaContent(html, "og:title")
                thumb = extractMetaContent(html, "og:image").takeIf { it.startsWith("https://") }.orEmpty()
                true
            }
        }.getOrDefault(false)

        val notice = if (fetched && title.isNotEmpty()) {
            "تم التحقق من بيانات رابط Facebook العامة فقط، لكن Facebook يمنع الوصول المباشر لملف الفيديو بدون تسجيل أو قيود تنزيل. احتراماً للحقوق والخصوصية لا نتجاوز هذه القيود — يرجى رفع ملف MP4/MOV من هاتفك لتحليله بالكامل."
        } else {
            "تعذر جلب الفيديو من رابط Facebook بسبب قيود الخصوصية أو تسجيل الدخول في المنصة. يرجى رفع ملف الفيديو (MP4/MOV) من هاتفك مباشرة لتحليله."
        }

        return ReferenceSourceMeta(
            platform = ReferencePlatform.FACEBOOK,
            sourceUrl = url,
            displayName = title.ifBlank { "رابط Facebook" }.take(80),
            publicTitle = title,
            publicThumbnailUrl = thumb,
            downloadRestricted = true,
            noticeAr = notice,
        )
    }

    internal fun extractMetaContent(html: String, propertyName: String): String {
        val regex = Regex(
            """<meta[^>]+property=["']${Regex.escape(propertyName)}["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
        val altRegex = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+property=["']${Regex.escape(propertyName)}["']""",
            RegexOption.IGNORE_CASE,
        )
        return (regex.find(html)?.groupValues?.getOrNull(1)
            ?: altRegex.find(html)?.groupValues?.getOrNull(1))
            ?.replace("&amp;", "&")
            ?.replace("&quot;", "\"")
            ?.trim()
            .orEmpty()
    }

    suspend fun importLocalVideo(context: Context, uri: Uri): Result<ReferenceSourceMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val detectedMime = cr.getType(uri).orEmpty().lowercase()
            val displayName = resolveDisplayName(context, uri)
            val ext = when {
                detectedMime.contains("quicktime") || displayName.endsWith(".mov", ignoreCase = true) -> "mov"
                detectedMime.contains("mp4") || displayName.endsWith(".mp4", ignoreCase = true) -> "mp4"
                displayName.endsWith(".m4v", ignoreCase = true) -> "mp4"
                detectedMime.startsWith("video/") -> "mp4"
                else -> throw IllegalArgumentException("يرجى اختيار ملف فيديو بصيغة MP4 أو MOV صالحة.")
            }
            val finalMime = if (ext == "mov") "video/quicktime" else "video/mp4"
            val targetFile = File(referencesDir(context), "ref_${UUID.randomUUID().toString().take(8)}.$ext")
            var totalBytes = 0L
            cr.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_LOCAL_VIDEO_BYTES) {
                            output.close()
                            runCatching { targetFile.delete() }
                            throw IllegalArgumentException("حجم الفيديو يتجاوز الحد المسموح به للتحليل المحلي (100 MB). اختر مقطعاً أقصر أو مضغوطاً.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: throw IllegalStateException("تعذر قراءة ملف الفيديو المختار.")

            if (totalBytes < 1024L) {
                runCatching { targetFile.delete() }
                throw IllegalArgumentException("ملف الفيديو فارغ أو غير صالح.")
            }

            val meta = VideoMetadataInspector.inspect(
                file = targetFile,
                fallbackWidth = 0,
                fallbackHeight = 0,
                fallbackDurationSec = 0f,
            )

            ReferenceSourceMeta(
                platform = ReferencePlatform.LOCAL_FILE,
                localVideoPath = targetFile.absolutePath,
                mimeType = finalMime,
                displayName = displayName.ifBlank { targetFile.name },
                fileSizeBytes = totalBytes,
                width = meta.width,
                height = meta.height,
                durationSec = meta.durationSec,
                hasAudio = meta.hasAudio,
                downloadRestricted = false,
                noticeAr = if (totalBytes <= MAX_INLINE_GEMINI_VIDEO_BYTES) {
                    "جاهز للتحليل المباشر للفيديو الكامل بالذكاء الاصطناعي."
                } else {
                    "الفيديو أكبر من 15 MB — سيتم استخراج لقطات مرجعية حقيقية موزعة على زمن المقطع وتحليلها بالذكاء الاصطناعي."
                },
            )
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("")

    /**
     * Extracts real evenly spaced frames from the local reference video using MediaMetadataRetriever.
     * Saves compact JPEG thumbnails inside app-private `references/frames_*` for scene cards & AI fallback.
     */
    suspend fun extractRealFrames(
        context: Context,
        videoFile: File,
        frameCount: Int = 8,
        maxEdgePx: Int = 640,
    ): List<ExtractedReferenceFrame> = withContext(Dispatchers.IO) {
        if (!videoFile.exists()) return@withContext emptyList()
        val framesDir = File(referencesDir(context), "frames_${videoFile.nameWithoutExtension}").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val retriever = MediaMetadataRetriever()
        val extracted = mutableListOf<ExtractedReferenceFrame>()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 2000L
            val count = frameCount.coerceIn(2, 10)
            for (i in 0 until count) {
                val frac = if (count == 1) 0f else i.toFloat() / (count - 1).toFloat()
                val timeUs = (durationMs * frac * 1000L).toLong().coerceIn(0L, durationMs * 1000L)
                val rawBmp = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs)
                    ?: continue
                val scaled = scaleBitmapDown(rawBmp, maxEdgePx)
                val thumbFile = File(framesDir, "frame_${i + 1}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                }
                extracted += ExtractedReferenceFrame(
                    timestampSec = (timeUs / 1_000_000f),
                    bitmap = scaled,
                    savedThumbnailPath = thumbFile.absolutePath,
                )
            }
        } catch (_: Exception) {
            // Returns whatever frames were genuinely extracted (empty in local JVM unit tests).
        } finally {
            runCatching { retriever.release() }
        }
        extracted
    }

    internal fun scaleBitmapDown(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = maxOf(w, h)
        if (longest <= maxEdge || longest <= 0) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }
}
