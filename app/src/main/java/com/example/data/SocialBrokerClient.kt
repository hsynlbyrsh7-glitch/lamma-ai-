package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

data class ManagedAccountOption(
    val accountId: String,
    val label: String,
)

data class BrokerPlatformStatus(
    val platform: SocialPlatform,
    val connected: Boolean,
    val accountId: String = "",
    val accountLabel: String,
    val grantedScopes: List<String>,
    val availableAccounts: List<ManagedAccountOption> = emptyList(),
    val note: String,
    val expiresAtLabel: String,
)

data class BrokerInsightsResult(
    val platform: SocialPlatform,
    val summary: String,
    val metrics: Map<String, String>,
)

data class BrokerCommentItem(
    val id: String,
    val author: String,
    val text: String,
    val createdAt: String,
)

data class BrokerLogEntry(
    val id: String,
    val platform: SocialPlatform,
    val action: String,
    val status: String,
    val detail: String,
    val postId: String,
    val timestampIso: String,
)

data class BrokerPublishRequest(
    val caption: String,
    val mediaHttpsUrl: String = "",
    val title: String = "",
    val mediaKind: String = "text", // FB: text|photo|video, IG: image|reels, TikTok: draft|direct
    val tiktokPrivacy: String = "SELF_ONLY",
)

data class BrokerPublishResult(
    val platform: SocialPlatform,
    val postId: String,
    val statusText: String,
)

/**
 * Client for the owner's self-hosted Cloudflare Workers OAuth Broker.
 * Used for Facebook, Instagram, and TikTok so app_secret/client_secret never enter the APK.
 */
object SocialBrokerClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val allowedAuthorizeHosts: Map<SocialPlatform, Set<String>> = mapOf(
        SocialPlatform.FACEBOOK to setOf("www.facebook.com", "m.facebook.com"),
        SocialPlatform.INSTAGRAM to setOf("www.instagram.com", "api.instagram.com", "www.facebook.com"),
        SocialPlatform.TIKTOK to setOf("www.tiktok.com"),
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    fun platformSlug(platform: SocialPlatform): String? = when (platform) {
        SocialPlatform.FACEBOOK -> "facebook"
        SocialPlatform.INSTAGRAM -> "instagram"
        SocialPlatform.TIKTOK -> "tiktok"
        else -> null
    }

    fun validateAuthorizeUrl(platform: SocialPlatform, rawUrl: String): Result<String> {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrElse {
            return Result.failure(IllegalArgumentException("رابط التفويض المُعاد غير صالح."))
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("رابط التفويض يجب أن يكون HTTPS."))
        }
        val host = uri.host?.lowercase().orEmpty()
        val allowed = allowedAuthorizeHosts[platform].orEmpty()
        if (host !in allowed) {
            return Result.failure(IllegalArgumentException("مضيف رابط التفويض غير موثوق لمنصة ${platform.labelAr}."))
        }
        return Result.success(rawUrl.trim())
    }

    suspend fun checkHealth(brokerBaseUrl: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val base = SecureTokenStore.validateBrokerBaseUrl(brokerBaseUrl).getOrThrow()
            val req = Request.Builder().url("$base/health").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("خادم OAuth Broker لم يستجب بنجاح (HTTP ${resp.code}).")
                true
            }
        }
    }

    suspend fun initOAuth(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = SecureTokenStore.validateBrokerBaseUrl(brokerBaseUrl).getOrThrow()
            val slug = platformSlug(platform)
                ?: throw IllegalArgumentException("منصة ${platform.labelAr} لا تستخدم OAuth Broker.")
            require(firebaseIdToken.isNotBlank()) { "جلسة الصانع غير صالحة." }
            val req = Request.Builder()
                .url("$base/auth/$slug/init")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                val url = JSONObject(body).optString("authorizeUrl", "")
                validateAuthorizeUrl(platform, url).getOrThrow()
            }
        }
    }

    suspend fun getStatus(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Result<BrokerPlatformStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            val req = Request.Builder()
                .url("$base/social/$slug/status")
                .header("Authorization", "Bearer $firebaseIdToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                parseStatusJson(platform, body)
            }
        }
    }

    suspend fun selectAccount(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
        accountId: String,
    ): Result<ManagedAccountOption> = withContext(Dispatchers.IO) {
        runCatching {
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            require(accountId.isNotBlank()) { "معرّف الحساب فارغ." }
            val payload = JSONObject().put("accountId", accountId.trim()).toString()
            val req = Request.Builder()
                .url("$base/social/$slug/select-account")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                val obj = JSONObject(body)
                ManagedAccountOption(
                    accountId = obj.optString("accountId", accountId),
                    label = obj.optString("accountLabel", accountId),
                )
            }
        }
    }

    suspend fun getInsights(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Result<BrokerInsightsResult> = withContext(Dispatchers.IO) {
        runCatching {
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            val req = Request.Builder()
                .url("$base/social/$slug/insights")
                .header("Authorization", "Bearer $firebaseIdToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                parseInsightsJson(platform, body)
            }
        }
    }

    suspend fun getComments(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Result<List<BrokerCommentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            val req = Request.Builder()
                .url("$base/social/$slug/comments")
                .header("Authorization", "Bearer $firebaseIdToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                parseCommentsJson(body)
            }
        }
    }

    suspend fun getLogs(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Result<List<BrokerLogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            val req = Request.Builder()
                .url("$base/social/$slug/logs")
                .header("Authorization", "Bearer $firebaseIdToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                parseLogsJson(platform, body)
            }
        }
    }

    suspend fun publishPost(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
        request: BrokerPublishRequest,
        ownerApproved: Boolean,
    ): Result<BrokerPublishResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(ownerApproved) { "يجب تأكيد موافقة الصانع الصريحة قبل النشر." }
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            val payload = buildPublishPayload(platform, request, ownerApproved = true)
            val req = Request.Builder()
                .url("$base/social/$slug/publish")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                val obj = JSONObject(body)
                BrokerPublishResult(
                    platform = platform,
                    postId = obj.optString("postId", ""),
                    statusText = obj.optString("status", "تم إرسال الطلب إلى المنصة الرسمية."),
                )
            }
        }
    }

    suspend fun revokePlatform(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val (base, slug) = validatedTarget(brokerBaseUrl, firebaseIdToken, platform)
            val req = Request.Builder()
                .url("$base/social/$slug/revoke")
                .header("Authorization", "Bearer $firebaseIdToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException(extractError(resp.code, body))
                true
            }
        }
    }

    private fun validatedTarget(
        brokerBaseUrl: String,
        firebaseIdToken: String,
        platform: SocialPlatform,
    ): Pair<String, String> {
        val base = SecureTokenStore.validateBrokerBaseUrl(brokerBaseUrl).getOrThrow()
        val slug = platformSlug(platform)
            ?: throw IllegalArgumentException("منصة غير مدعومة عبر Broker.")
        require(firebaseIdToken.isNotBlank()) { "جلسة الصانع غير صالحة." }
        return base to slug
    }

    internal fun validatePublicMediaUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("رابط الوسائط غير صالح.")
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IllegalArgumentException("رابط الوسائط يجب أن يستخدم بروتوكول HTTPS.")
        }
        if (!uri.rawUserInfo.isNullOrEmpty()) {
            throw IllegalArgumentException("يُمنع تضمين بيانات دخول داخل رابط الوسائط.")
        }
        val host = uri.host?.lowercase()?.trim().orEmpty()
        if (host.isBlank() || SecureTokenStore.isDisallowedHost(host)) {
            throw IllegalArgumentException("رابط الوسائط يشير إلى مضيف محلي أو غير مسموح به.")
        }
        return trimmed
    }

    internal fun buildPublishPayload(
        platform: SocialPlatform,
        request: BrokerPublishRequest,
        ownerApproved: Boolean,
    ): JSONObject {
        require(ownerApproved) { "موافقة الصانع مطلوبة." }
        val cleanCaption = request.caption.trim()
        val rawMediaUrl = request.mediaHttpsUrl.trim()
        val kind = request.mediaKind.trim().lowercase().ifBlank { "text" }

        val safeMediaUrl = when (platform) {
            SocialPlatform.INSTAGRAM, SocialPlatform.TIKTOK -> {
                if (rawMediaUrl.isEmpty()) {
                    throw IllegalArgumentException("النشر يتطلب رابط وسائط HTTPS عام.")
                }
                validatePublicMediaUrl(rawMediaUrl)
            }
            SocialPlatform.FACEBOOK -> {
                if (kind in setOf("photo", "video")) {
                    if (rawMediaUrl.isEmpty()) {
                        throw IllegalArgumentException("نشر صورة أو فيديو على Facebook يتطلب رابط HTTPS عام.")
                    }
                    validatePublicMediaUrl(rawMediaUrl)
                } else {
                    if (cleanCaption.isEmpty()) throw IllegalArgumentException("أدخل نص المنشور.")
                    if (rawMediaUrl.isNotEmpty()) validatePublicMediaUrl(rawMediaUrl) else ""
                }
            }
            else -> throw IllegalArgumentException("منصة غير مدعومة.")
        }

        return JSONObject().apply {
            put("ownerApproved", true)
            put("caption", cleanCaption.take(2200))
            put("title", request.title.trim().take(150))
            put("mediaKind", kind)
            if (safeMediaUrl.isNotEmpty()) put("mediaUrl", safeMediaUrl)
            if (platform == SocialPlatform.TIKTOK) {
                put("privacyLevel", "SELF_ONLY")
            }
        }
    }

    internal fun parseStatusJson(platform: SocialPlatform, raw: String): BrokerPlatformStatus {
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("grantedScopes") ?: JSONArray()
        val scopes = buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
        val accArr = obj.optJSONArray("availableAccounts") ?: JSONArray()
        val accounts = buildList {
            for (i in 0 until accArr.length()) {
                val o = accArr.optJSONObject(i) ?: continue
                val id = o.optString("accountId").trim()
                if (id.isNotEmpty()) {
                    add(ManagedAccountOption(id, o.optString("label", id)))
                }
            }
        }
        return BrokerPlatformStatus(
            platform = platform,
            connected = obj.optBoolean("connected", false),
            accountId = obj.optString("accountId", ""),
            accountLabel = obj.optString("accountLabel", ""),
            grantedScopes = scopes,
            availableAccounts = accounts,
            note = obj.optString("note", ""),
            expiresAtLabel = obj.optString("expiresAtLabel", ""),
        )
    }

    internal fun parseInsightsJson(platform: SocialPlatform, raw: String): BrokerInsightsResult {
        val obj = JSONObject(raw)
        val metricsObj = obj.optJSONObject("metrics") ?: JSONObject()
        val metrics = linkedMapOf<String, String>()
        val keys = metricsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            metrics[k] = metricsObj.optString(k, "")
        }
        return BrokerInsightsResult(
            platform = platform,
            summary = obj.optString("summary", ""),
            metrics = metrics,
        )
    }

    internal fun parseCommentsJson(raw: String): List<BrokerCommentItem> {
        val arr = JSONObject(raw).optJSONArray("comments") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    BrokerCommentItem(
                        id = o.optString("id", "$i"),
                        author = o.optString("author", "مستخدم"),
                        text = o.optString("text", ""),
                        createdAt = o.optString("createdAt", ""),
                    ),
                )
            }
        }
    }

    internal fun parseLogsJson(platform: SocialPlatform, raw: String): List<BrokerLogEntry> {
        val arr = JSONObject(raw).optJSONArray("logs") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    BrokerLogEntry(
                        id = o.optString("id", "$i"),
                        platform = platform,
                        action = o.optString("action", ""),
                        status = o.optString("status", ""),
                        detail = o.optString("detail", ""),
                        postId = o.optString("postId", ""),
                        timestampIso = o.optString("timestampIso", ""),
                    ),
                )
            }
        }
    }

    private fun extractError(code: Int, rawBody: String): String {
        val parsed = runCatching { JSONObject(rawBody).optString("error", "") }.getOrNull().orEmpty()
        return if (parsed.isNotBlank()) parsed else "خطأ من خادم OAuth Broker (HTTP $code)."
    }
}
