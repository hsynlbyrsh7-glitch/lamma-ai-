package com.example.data.video

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp client helpers for Gradio 5 queue-based REST + SSE APIs on Hugging Face Spaces.
 * Supports cancellation, heartbeat tracking, strict HTTPS validation, and optional user HF token.
 */
object GradioSseClient {

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun normalizeBaseUrl(rawUrl: String): String =
        rawUrl.trim().trimEnd('/')

    /**
     * Checks Hugging Face Space runtime metadata without consuming any GPU quota.
     */
    suspend fun checkHfSpaceHealth(
        providerId: String,
        spaceRepoId: String,
        httpClient: OkHttpClient = sharedHttpClient,
    ): ProviderHealth = withContext(Dispatchers.IO) {
        val url = "https://huggingface.co/api/spaces/$spaceRepoId"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .get()
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ProviderHealth(
                        providerId = providerId,
                        ok = false,
                        stage = "HTTP_${resp.code}",
                        hardware = "unknown",
                        messageAr = "تعذر فحص حالة المحرك (HTTP ${resp.code}).",
                    )
                }
                val json = JSONObject(body)
                val runtime = json.optJSONObject("runtime")
                val stage = runtime?.optString("stage", "UNKNOWN").orEmpty().ifBlank { "UNKNOWN" }
                val hardware = runtime?.optJSONObject("hardware")?.optString("current", "none").orEmpty()
                val ok = stage.equals("RUNNING", ignoreCase = true)
                val msg = if (ok) {
                    "متصل وجاهز (${hardware.ifBlank { "cloud" }})."
                } else {
                    "المحرك غير متاح حالياً (الحالة: $stage)."
                }
                ProviderHealth(
                    providerId = providerId,
                    ok = ok,
                    stage = stage,
                    hardware = hardware,
                    messageAr = msg,
                )
            }
        }.getOrElse { ex ->
            if (ex is CancellationException) throw ex
            ProviderHealth(
                providerId = providerId,
                ok = false,
                stage = "NETWORK_ERROR",
                hardware = "none",
                messageAr = "تعذر الاتصال بخادم Hugging Face: ${ex.message?.take(100) ?: "خطأ شبكة"}",
            )
        }
    }

    /**
     * Submits a job to `/gradio_api/call/{endpoint}` and streams SSE events until `complete` or `error`.
     * Returns the parsed JSON payload string of the `complete` event.
     */
    suspend fun callGradioEndpoint(
        baseUrl: String,
        endpointName: String,
        dataArray: JSONArray,
        hfToken: String?,
        providerNameAr: String,
        onProgress: (VideoGenProgress) -> Unit = {},
        httpClient: OkHttpClient = sharedHttpClient,
    ): String = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        require(isSafeHttpsUrl(cleanBase)) { "رابط المحرك يجب أن يكون HTTPS صالحاً." }
        val cleanEndpoint = endpointName.trim().trimStart('/')
        val submitUrl = "$cleanBase/gradio_api/call/$cleanEndpoint"

        onProgress(VideoGenProgress.Submitting(providerNameAr))
        val payload = JSONObject().put("data", dataArray).toString()
        val postBuilder = Request.Builder()
            .url(submitUrl)
            .header("Content-Type", "application/json")
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))

        // Only send optional user HF token to trusted *.hf.space domains over HTTPS.
        val token = hfToken?.trim().orEmpty()
        if (token.isNotEmpty() && isTrustedHfHost(cleanBase)) {
            postBuilder.header("Authorization", "Bearer $token")
        }

        val parentJob = currentCoroutineContext()[Job]
        val submitCall = httpClient.newCall(postBuilder.build())
        val submitCancelHandle = parentJob?.invokeOnCompletion { cause ->
            if (cause is CancellationException) submitCall.cancel()
        }
        val eventId = try {
            submitCall.execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(classifyHttpError(resp.code, body))
                }
                val parsed = runCatching { JSONObject(body).optString("event_id", "") }.getOrDefault("")
                if (parsed.isBlank()) {
                    throw IllegalStateException("لم يُرجِع المحرك معرّف المهمة (event_id).")
                }
                parsed
            }
        } finally {
            submitCancelHandle?.dispose()
        }

        val sseUrl = "$cleanBase/gradio_api/call/$cleanEndpoint/$eventId"
        val getBuilder = Request.Builder()
            .url(sseUrl)
            .header("Accept", "text/event-stream")
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .get()
        if (token.isNotEmpty() && isTrustedHfHost(cleanBase)) {
            getBuilder.header("Authorization", "Bearer $token")
        }

        val startMs = System.currentTimeMillis()
        val sseCall = httpClient.newCall(getBuilder.build())
        val sseCancelHandle = parentJob?.invokeOnCompletion { cause ->
            if (cause is CancellationException) sseCall.cancel()
        }
        val resultData = try {
            sseCall.execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IllegalStateException(classifyHttpError(resp.code, errBody))
            }
            val stream = resp.body?.byteStream()
                ?: throw IllegalStateException("استجابة فارغة من بث SSE للمحرك.")
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                var currentEvent = ""
                var lastData = ""
                while (true) {
                    val line = reader.readLine() ?: break
                    val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                    when {
                        line.startsWith("event:") -> {
                            currentEvent = line.removePrefix("event:").trim()
                        }
                        line.startsWith("data:") -> {
                            lastData = line.removePrefix("data:").trim()
                            when (currentEvent) {
                                "heartbeat" -> {
                                    onProgress(
                                        VideoGenProgress.Generating(
                                            providerNameAr = providerNameAr,
                                            statusTextAr = "جاري المعالجة على ZeroGPU...",
                                            elapsedSec = elapsedSec,
                                        )
                                    )
                                }
                                "status" -> {
                                    onProgress(
                                        VideoGenProgress.Queued(
                                            providerNameAr = providerNameAr,
                                            statusTextAr = formatStatusText(lastData),
                                            elapsedSec = elapsedSec,
                                        )
                                    )
                                }
                                "complete" -> {
                                    return@use lastData
                                }
                                "error" -> {
                                    throw IllegalStateException(classifyGradioError(lastData))
                                }
                            }
                        }
                    }
                }
                throw IllegalStateException("انقطع الاتصال بالمحرك قبل اكتمال النتيجة.")
            }
        }
        } finally {
            sseCancelHandle?.dispose()
        }
        resultData
    }

    suspend fun downloadFile(
        fileUrl: String,
        destFile: File,
        hfToken: String? = null,
        httpClient: OkHttpClient = sharedHttpClient,
    ): File = withContext(Dispatchers.IO) {
        require(isSafeHttpsUrl(fileUrl)) { "رابط تنزيل الملف غير آمن أو غير صالح." }
        destFile.parentFile?.mkdirs()
        val reqBuilder = Request.Builder()
            .url(fileUrl)
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .get()
        val token = hfToken?.trim().orEmpty()
        if (token.isNotEmpty() && isTrustedHfHost(fileUrl)) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("تعذر تنزيل الملف الناتج (HTTP ${resp.code}).")
            }
            val body = resp.body ?: throw IllegalStateException("الملف التنزيلي فارغ.")
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
        }
        if (!destFile.exists() || destFile.length() < 1024L) {
            runCatching { destFile.delete() }
            throw IllegalStateException("الملف المنزّل صغير جداً أو تالف.")
        }
        destFile
    }

    /**
     * Resolves a Gradio FileData object or nested `{"video": {"url": ...}}` into a safe HTTPS URL.
     */
    fun extractFileUrl(baseUrl: String, item: Any?): String? {
        val cleanBase = normalizeBaseUrl(baseUrl)
        return when (item) {
            is JSONObject -> {
                val directUrl = item.optString("url", "").trim()
                if (isSafeHttpsUrl(directUrl)) return directUrl
                val nestedVideo = item.optJSONObject("video")
                if (nestedVideo != null) {
                    val vUrl = nestedVideo.optString("url", "").trim()
                    if (isSafeHttpsUrl(vUrl)) return vUrl
                    val vPath = nestedVideo.optString("path", "").trim()
                    if (vPath.isNotEmpty()) return "$cleanBase/gradio_api/file=$vPath"
                }
                val path = item.optString("path", "").trim()
                if (path.isNotEmpty()) "$cleanBase/gradio_api/file=$path" else null
            }
            is String -> {
                val trimmed = item.trim()
                when {
                    isSafeHttpsUrl(trimmed) -> trimmed
                    trimmed.startsWith("/") -> "$cleanBase/gradio_api/file=$trimmed"
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun isTrustedHfHost(url: String): Boolean = runCatching {
        val host = URI(url).host?.lowercase().orEmpty()
        host.endsWith(".hf.space") || host == "huggingface.co" || host.endsWith(".huggingface.co")
    }.getOrDefault(false)

    private fun formatStatusText(raw: String): String {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return "في انتظار دور المعالجة..."
        val rank = if (obj.has("rank")) obj.optInt("rank", -1) else -1
        val msg = obj.optString("msg", "")
        return when {
            rank >= 0 -> "الترتيب في الطابور: ${rank + 1}"
            msg.contains("generat", ignoreCase = true) -> "جاري توليد الإطارات..."
            else -> "في انتظار تخصيص ZeroGPU..."
        }
    }

    private fun classifyHttpError(code: Int, body: String): String = when (code) {
        401, 403 -> "رفض المحرك الطلب ($code) — تحقّق من صلاحية رمز HF أو حالة المحرك."
        404 -> "واجهة المحرك غير موجودة (404) — ربما تغيّر اسم المسار."
        429 -> "تم تجاوز حد الطلبات المؤقت (429) — انتظر قليلاً أو استخدم رمز HF مجاني."
        503 -> "المحرك مشغول أو قيد إعادة التشغيل (503)."
        else -> "فشل الاتصال بالمحرك (HTTP $code): ${body.take(120)}"
    }

    internal fun isQuotaError(raw: String): Boolean {
        val lower = raw.lowercase()
        return ("zerogpu" in lower && ("quota" in lower || "limit" in lower || "exceeded" in lower)) ||
            "quota exceeded" in lower ||
            "runs limit" in lower ||
            "0s left" in lower ||
            "http 429" in lower ||
            "تم تجاوز حد الطلبات" in raw ||
            "نفدت حصة" in raw ||
            "الحد اليومي المجاني" in raw
    }

    internal fun classifyGradioError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            isQuotaError(raw) ->
                "نفدت حصة ZeroGPU اليومية المجانية. يمكنك اختيار محرك آخر متاح أو إضافة رمز HF مجاني من الإعدادات."
            "queue" in lower && "full" in lower ->
                "طابور المحرك ممتلئ حالياً، حاول بعد لحظات أو بدّل إلى محرك آخر."
            "null" == lower.trim() || raw.isBlank() ->
                "توقف المحرك بخطأ غير محدد من الخادم."
            else -> "خطأ من محرك الفيديو: ${raw.take(180)}"
        }
    }
}
