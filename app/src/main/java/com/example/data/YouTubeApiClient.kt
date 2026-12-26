package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class YouTubeChannelSummary(
    val channelId: String,
    val title: String,
    val customUrl: String,
    val subscriberCount: Long,
    val viewCount: Long,
    val videoCount: Long,
    val uploadsPlaylistId: String,
    val thumbnailUrl: String,
)

data class YouTubeVideoSummary(
    val videoId: String,
    val title: String,
    val publishedAt: String,
    val privacyStatus: String,
    val viewCount: Long,
    val likeCount: Long,
    val commentCount: Long,
)

data class YouTubeUploadResult(
    val videoId: String,
    val watchUrl: String,
    val title: String,
    val privacyStatus: String,
)

data class YouTubeApiException(
    val httpCode: Int,
    val reason: String,
    override val message: String,
) : Exception(message)

/**
 * Real YouTube Data API v3 client using official Google REST endpoints
 * and resumable video upload. Contains zero API secrets or client secrets.
 */
object YouTubeApiClient {

    const val SCOPE_YOUTUBE_READONLY = "https://www.googleapis.com/auth/youtube.readonly"
    const val SCOPE_YOUTUBE_UPLOAD = "https://www.googleapis.com/auth/youtube.upload"
    val REQUIRED_SCOPES: List<String> = listOf(SCOPE_YOUTUBE_READONLY, SCOPE_YOUTUBE_UPLOAD)
    val ALLOWED_PRIVACY_STATUSES = setOf("private", "unlisted", "public")

    private const val API_BASE = "https://www.googleapis.com/youtube/v3"
    private const val UPLOAD_BASE = "https://www.googleapis.com/upload/youtube/v3/videos"
    private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"
    private const val CHUNK_SIZE_BYTES = 256 * 1024 * 4 // 1 MiB (multiple of 256 KiB)
    private const val MAX_VIDEO_BYTES = 512L * 1024L * 1024L // 512 MiB mobile safeguard

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    suspend fun fetchMyChannel(accessToken: String): Result<YouTubeChannelSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(accessToken.isNotBlank()) { "رمز الوصول غير متاح." }
                val req = Request.Builder()
                    .url("$API_BASE/channels?part=snippet,statistics,contentDetails&mine=true")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw parseGoogleApiError(resp.code, body)
                    }
                    parseChannelResponse(body)
                }
            }
        }

    suspend fun fetchMyVideos(
        accessToken: String,
        uploadsPlaylistId: String,
        maxResults: Int = 10,
    ): Result<List<YouTubeVideoSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "رمز الوصول غير متاح." }
            if (uploadsPlaylistId.isBlank()) return@runCatching emptyList()
            val safeMax = maxResults.coerceIn(1, 25)
            val encodedPlaylist = URLEncoder.encode(uploadsPlaylistId.trim(), "UTF-8")
            val plReq = Request.Builder()
                .url("$API_BASE/playlistItems?part=contentDetails&playlistId=$encodedPlaylist&maxResults=$safeMax")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val videoIds = httpClient.newCall(plReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw parseGoogleApiError(resp.code, body)
                parsePlaylistVideoIds(body)
            }
            if (videoIds.isEmpty()) return@runCatching emptyList()
            val idsParam = URLEncoder.encode(videoIds.joinToString(","), "UTF-8")
            val videosReq = Request.Builder()
                .url("$API_BASE/videos?part=snippet,statistics,status&id=$idsParam")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(videosReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw parseGoogleApiError(resp.code, body)
                parseVideoDetailsResponse(body)
            }
        }
    }

    suspend fun fetchVideoComments(
        accessToken: String,
        videoId: String,
        maxResults: Int = 10,
    ): Result<List<BrokerCommentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "رمز الوصول غير متاح." }
            if (videoId.isBlank()) return@runCatching emptyList()
            val safeMax = maxResults.coerceIn(1, 20)
            val encodedVideoId = URLEncoder.encode(videoId.trim(), "UTF-8")
            val req = Request.Builder()
                .url("$API_BASE/commentThreads?part=snippet&videoId=$encodedVideoId&maxResults=$safeMax&textFormat=plainText")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw parseGoogleApiError(resp.code, body)
                parseCommentThreadsResponse(body)
            }
        }
    }

    /**
     * Real YouTube resumable upload. Must only be invoked after explicit owner approval.
     */
    suspend fun uploadVideoResumable(
        context: Context,
        accessToken: String,
        videoUri: Uri,
        title: String,
        description: String,
        privacyStatus: String,
        onProgress: (Int) -> Unit = {},
    ): Result<YouTubeUploadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "رمز الوصول غير متاح. أعد ربط YouTube." }
            val cleanTitle = title.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "أدخل عنوان الفيديو قبل الرفع." }
            val cleanDesc = description.trim().take(5000)
            val safePrivacy = privacyStatus.lowercase().takeIf { it in ALLOWED_PRIVACY_STATUSES } ?: "private"

            val resolver = context.contentResolver
            val mimeType = resolver.getType(videoUri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"
            val totalSize = queryFileSize(context, videoUri)
            require(totalSize > 0L) { "تعذر تحديد حجم الفيديو المختار." }
            require(totalSize <= MAX_VIDEO_BYTES) { "حجم الفيديو يتجاوز الحد الآمن للرفع من الهاتف (512 MB)." }

            val metadataJson = JSONObject().apply {
                put(
                    "snippet",
                    JSONObject().apply {
                        put("title", cleanTitle)
                        put("description", cleanDesc)
                    },
                )
                put(
                    "status",
                    JSONObject().apply {
                        put("privacyStatus", safePrivacy)
                        put("selfDeclaredMadeForKids", false)
                    },
                )
            }.toString()

            val initReq = Request.Builder()
                .url("$UPLOAD_BASE?uploadType=resumable&part=snippet,status")
                .header("Authorization", "Bearer $accessToken")
                .header("X-Upload-Content-Length", totalSize.toString())
                .header("X-Upload-Content-Type", mimeType)
                .post(metadataJson.toRequestBody(jsonMediaType))
                .build()

            val uploadUrl = httpClient.newCall(initReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw parseGoogleApiError(resp.code, body)
                val loc = resp.header("Location")?.trim().orEmpty()
                validateUploadLocation(loc)
            }

            onProgress(5)
            var uploadedBytes = 0L
            var finalBody = ""
            resolver.openInputStream(videoUri)?.use { input ->
                val buffer = ByteArray(CHUNK_SIZE_BYTES)
                while (uploadedBytes < totalSize) {
                    val toRead = minOf(buffer.size.toLong(), totalSize - uploadedBytes).toInt()
                    var filled = 0
                    while (filled < toRead) {
                        val read = input.read(buffer, filled, toRead - filled)
                        if (read == -1) break
                        filled += read
                    }
                    if (filled <= 0) break

                    val chunkStart = uploadedBytes
                    val chunkEnd = uploadedBytes + filled - 1
                    val chunkBytes = buffer.copyOf(filled)
                    val chunkMediaType = mimeType.toMediaType()
                    val body = object : RequestBody() {
                        override fun contentType() = chunkMediaType
                        override fun contentLength() = chunkBytes.size.toLong()
                        override fun writeTo(sink: BufferedSink) {
                            sink.write(chunkBytes)
                        }
                    }

                    val putReq = Request.Builder()
                        .url(uploadUrl)
                        .header("Authorization", "Bearer $accessToken")
                        .header("Content-Range", "bytes $chunkStart-$chunkEnd/$totalSize")
                        .put(body)
                        .build()

                    val code = httpClient.newCall(putReq).execute().use { resp ->
                        val respText = resp.body?.string().orEmpty()
                        if (resp.code == 308) {
                            308
                        } else if (resp.isSuccessful) {
                            finalBody = respText
                            resp.code
                        } else {
                            throw parseGoogleApiError(resp.code, respText)
                        }
                    }
                    uploadedBytes += filled
                    val pct = (5 + (uploadedBytes * 90L / totalSize).toInt()).coerceIn(5, 95)
                    onProgress(pct)
                    if (code in 200..299 && finalBody.isNotBlank()) break
                }
            } ?: throw IOException("تعذر قراءة ملف الفيديو المختار.")

            val parsed = parseUploadResponse(finalBody, cleanTitle, safePrivacy)
            onProgress(100)
            parsed
        }
    }

    /**
     * Revokes the OAuth access token directly at Google's official revocation endpoint.
     */
    suspend fun revokeToken(accessToken: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (accessToken.isBlank()) return@runCatching true
            val form = FormBody.Builder()
                .add("token", accessToken)
                .build()
            val req = Request.Builder()
                .url(REVOKE_URL)
                .post(form)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when {
                    resp.isSuccessful -> true
                    resp.code == 400 && body.contains("invalid_token", ignoreCase = true) -> true
                    else -> throw IOException("تعذر سحب التفويض من Google (HTTP ${resp.code}).")
                }
            }
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !c.isNull(idx)) {
                    val s = c.getLong(idx)
                    if (s > 0L) return s
                }
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }

    internal fun validateUploadLocation(rawUrl: String): String {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull()
            ?: throw IOException("لم يُعد YouTube رابط رفع آمن.")
        val host = uri.host?.lowercase().orEmpty()
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.rawUserInfo.isNullOrEmpty() ||
            !(host == "googleapis.com" || host.endsWith(".googleapis.com"))
        ) {
            throw IOException("تم رفض رابط رفع خارج نطاق خوادم Google الرسمية.")
        }
        return rawUrl.trim()
    }

    internal fun parseChannelResponse(json: String): YouTubeChannelSummary {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: JSONArray()
        if (items.length() == 0) {
            throw YouTubeApiException(
                httpCode = 404,
                reason = "channelNotFound",
                message = "لم يُعثر على قناة YouTube مرتبطة بحساب Google هذا.",
            )
        }
        val item = items.getJSONObject(0)
        val snippet = item.optJSONObject("snippet") ?: JSONObject()
        val stats = item.optJSONObject("statistics") ?: JSONObject()
        val contentDetails = item.optJSONObject("contentDetails") ?: JSONObject()
        val relatedPlaylists = contentDetails.optJSONObject("relatedPlaylists") ?: JSONObject()
        val thumbs = snippet.optJSONObject("thumbnails") ?: JSONObject()
        val thumbUrl = thumbs.optJSONObject("medium")?.optString("url")
            ?.ifBlank { thumbs.optJSONObject("default")?.optString("url").orEmpty() }
            .orEmpty()
        return YouTubeChannelSummary(
            channelId = item.optString("id", ""),
            title = snippet.optString("title", "قناة YouTube"),
            customUrl = snippet.optString("customUrl", ""),
            subscriberCount = stats.optString("subscriberCount", "0").toLongOrNull() ?: 0L,
            viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
            videoCount = stats.optString("videoCount", "0").toLongOrNull() ?: 0L,
            uploadsPlaylistId = relatedPlaylists.optString("uploads", ""),
            thumbnailUrl = thumbUrl,
        )
    }

    internal fun parsePlaylistVideoIds(json: String): List<String> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val id = items.optJSONObject(i)
                    ?.optJSONObject("contentDetails")
                    ?.optString("videoId")
                    ?.trim()
                    .orEmpty()
                if (id.isNotEmpty()) add(id)
            }
        }
    }

    internal fun parseVideoDetailsResponse(json: String): List<YouTubeVideoSummary> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val snippet = item.optJSONObject("snippet") ?: JSONObject()
                val stats = item.optJSONObject("statistics") ?: JSONObject()
                val status = item.optJSONObject("status") ?: JSONObject()
                add(
                    YouTubeVideoSummary(
                        videoId = item.optString("id", ""),
                        title = snippet.optString("title", ""),
                        publishedAt = snippet.optString("publishedAt", "").take(10),
                        privacyStatus = status.optString("privacyStatus", "private"),
                        viewCount = stats.optString("viewCount", "0").toLongOrNull() ?: 0L,
                        likeCount = stats.optString("likeCount", "0").toLongOrNull() ?: 0L,
                        commentCount = stats.optString("commentCount", "0").toLongOrNull() ?: 0L,
                    ),
                )
            }
        }
    }

    internal fun parseCommentThreadsResponse(json: String): List<BrokerCommentItem> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val top = item.optJSONObject("snippet")
                    ?.optJSONObject("topLevelComment")
                    ?.optJSONObject("snippet")
                    ?: continue
                val text = top.optString("textDisplay", "").trim()
                if (text.isEmpty()) continue
                add(
                    BrokerCommentItem(
                        id = item.optString("id", "$i"),
                        author = top.optString("authorDisplayName", "مستخدم").ifBlank { "مستخدم" },
                        text = text,
                        createdAt = top.optString("publishedAt", "").take(10),
                    ),
                )
            }
        }
    }

    internal fun parseUploadResponse(
        json: String,
        fallbackTitle: String,
        fallbackPrivacy: String,
    ): YouTubeUploadResult {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: JSONObject()
        val videoId = obj.optString("id", "")
        if (videoId.isBlank()) {
            throw IOException("اكتمل الإرسال لكن لم يُرجع YouTube معرّف الفيديو.")
        }
        val title = obj.optJSONObject("snippet")?.optString("title").orEmpty().ifBlank { fallbackTitle }
        val privacy = obj.optJSONObject("status")?.optString("privacyStatus").orEmpty().ifBlank { fallbackPrivacy }
        return YouTubeUploadResult(
            videoId = videoId,
            watchUrl = "https://www.youtube.com/watch?v=$videoId",
            title = title,
            privacyStatus = privacy,
        )
    }

    internal fun parseGoogleApiError(httpCode: Int, rawBody: String): YouTubeApiException {
        val errorObj = runCatching { JSONObject(rawBody).optJSONObject("error") }.getOrNull()
        val serverMessage = errorObj?.optString("message").orEmpty()
        val firstReason = errorObj?.optJSONArray("errors")
            ?.optJSONObject(0)
            ?.optString("reason")
            .orEmpty()
        val detailReason = errorObj?.optJSONArray("details")
            ?.optJSONObject(0)
            ?.optString("reason")
            .orEmpty()
        val reason = firstReason.ifBlank { detailReason }.ifBlank { "http_$httpCode" }

        val msg = when {
            reason.equals("accessNotConfigured", ignoreCase = true) ||
                reason.equals("SERVICE_DISABLED", ignoreCase = true) ||
                serverMessage.contains("YouTube Data API v3 has not been used", ignoreCase = true) ->
                "لم يتم تفعيل YouTube Data API v3 بعد في مشروع Google Cloud. يرجى تفعيله من Google Cloud Console ثم إعادة المحاولة."
            reason.equals("quotaExceeded", ignoreCase = true) ||
                reason.equals("dailyLimitExceeded", ignoreCase = true) ->
                "تم بلوغ الحصة اليومية المجانية لـ YouTube Data API v3. حاول غداً."
            reason.equals("insufficientPermissions", ignoreCase = true) ->
                "صلاحيات OAuth الممنوحة غير كافية. أعد ربط YouTube ووافق على الصلاحيات المطلوبة."
            httpCode == 401 ->
                "انتهت صلاحية جلسة YouTube أو تم سحبها. يرجى إعادة ربط الحساب."
            httpCode == 403 ->
                "رفض YouTube الطلب (HTTP 403): ${serverMessage.ifBlank { reason }}"
            else ->
                "خطأ YouTube API (HTTP $httpCode): ${serverMessage.ifBlank { reason }}"
        }
        return YouTubeApiException(httpCode = httpCode, reason = reason, message = msg)
    }
}
