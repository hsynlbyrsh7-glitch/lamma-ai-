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
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ExternalConnectionCheck(
    val ok: Boolean,
    val messageAr: String,
    val resolvedBaseUrl: String = "",
    val detectedEndpoint: String = "",
    val isQuotaExhausted: Boolean = false,
)

/**
 * Real multi-protocol adapter for user-linked external video engines:
 * - REST API (HTTPS JSON POST -> MP4 binary or JSON video_url)
 * - Gradio API (HTTPS /gradio_api/info check + /gradio_api/call/{ep} SSE)
 * - Hugging Face Space (repo ID or *.hf.space -> runtime API check + Gradio SSE)
 *
 * Strictly honest: never marks connection/MP4 verified without actual HTTP/MP4 proof.
 * Never executes arbitrary commands from external URLs.
 */
class ExternalVideoProvider(
    val config: ExternalEngineConfig,
    private val apiKeyProvider: () -> String? = { null },
    private val httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
) : VideoGenerationProvider {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override val info: VideoProviderInfo = VideoProviderInfo(
        id = config.providerId,
        displayNameAr = "${config.name} (خارجي)",
        engineModel = "${config.connectionType.labelAr} • ${config.endpointUrl.take(40)}",
        baseUrl = config.endpointUrl,
        isFreeTier = true,
        supportsTextToVideo = true,
        verifiedResolutionLabel = config.displayResolutionLabel,
        notesAr = config.lastTestStatusAr,
        brandName = config.connectionType.labelAr,
        logoCode = when (config.connectionType) {
            ExternalConnectionType.REST_API -> "RST"
            ExternalConnectionType.GRADIO_API -> "GRD"
            ExternalConnectionType.HUGGING_FACE -> "HFS"
        },
        brandAccentHex = when (config.connectionType) {
            ExternalConnectionType.REST_API -> 0xFF10B981
            ExternalConnectionType.GRADIO_API -> 0xFFF59E0B
            ExternalConnectionType.HUGGING_FACE -> 0xFFFFD21E
        },
        spaceRepoId = if (config.connectionType == ExternalConnectionType.HUGGING_FACE) config.endpointUrl else "",
        maxWidth = if (config.actualWidth > 0) config.actualWidth else 1920,
        maxHeight = if (config.actualHeight > 0) config.actualHeight else 1080,
        minDurationSec = 1.0f,
        maxDurationSec = 10.0f,
        durationLabelAr = config.declaredDurationLabel.ifBlank { "1–5 ث" },
        fpsLabel = "حسب الخادم",
        supports1080pNative = config.actualWidth >= 1920 || config.actualHeight >= 1080,
        supports4kNative = config.actualWidth >= 3840 || config.actualHeight >= 2160,
        initialStatus = when {
            config.mp4Verified -> EngineVerificationStatus.VERIFIED_MP4
            config.connectionVerified -> EngineVerificationStatus.UNTESTED
            else -> EngineVerificationStatus.UNTESTED
        },
        lastTestNoteAr = config.lastTestStatusAr,
        qualityRank = if (config.mp4Verified) 85 else 40,
        familyKey = "external",
    )

    override suspend fun checkHealth(): ProviderHealth {
        val check = testConnection(apiKeyProvider())
        return ProviderHealth(
            providerId = info.id,
            ok = check.ok,
            stage = if (check.ok) "CONNECTED" else "DISCONNECTED",
            hardware = config.connectionType.labelAr,
            messageAr = check.messageAr,
            isQuotaExhausted = check.isQuotaExhausted,
            verifiedMp4 = config.mp4Verified,
        )
    }

    suspend fun testConnection(apiKey: String? = null): ExternalConnectionCheck = withContext(Dispatchers.IO) {
        val validation = ExternalEndpointValidator.validateEndpoint(config.endpointUrl, config.connectionType)
        if (!validation.valid) {
            return@withContext ExternalConnectionCheck(false, validation.errorAr)
        }
        val target = validation.normalizedTarget
        runCatching {
            when (config.connectionType) {
                ExternalConnectionType.HUGGING_FACE -> testHuggingFaceSpace(target, apiKey)
                ExternalConnectionType.GRADIO_API -> testGradioEndpoint(target, apiKey)
                ExternalConnectionType.REST_API -> testRestEndpoint(target, apiKey)
            }
        }.getOrElse { ex ->
            if (ex is CancellationException) throw ex
            ExternalConnectionCheck(false, "تعذر الاتصال: ${ex.message?.take(120) ?: "خطأ شبكة"}")
        }
    }

    private fun testHuggingFaceSpace(target: String, apiKey: String?): ExternalConnectionCheck {
        // If user entered a full *.hf.space URL, probe its Gradio API directly.
        if (target.startsWith("https://")) {
            return testGradioEndpoint(target, apiKey)
        }
        val url = "https://huggingface.co/api/spaces/$target"
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .get()
        apiKey?.trim()?.takeIf { it.isNotEmpty() }?.let {
            reqBuilder.header("Authorization", "Bearer $it")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val quota = resp.code == 429 || GradioSseClient.isQuotaError(body)
                return ExternalConnectionCheck(
                    ok = false,
                    messageAr = "رفض Hugging Face الفحص (HTTP ${resp.code}). تحقّق من اسم المستودع أو الرمز.",
                    isQuotaExhausted = quota,
                )
            }
            val json = JSONObject(body)
            val runtime = json.optJSONObject("runtime")
            val stage = runtime?.optString("stage", "UNKNOWN").orEmpty()
            val hw = runtime?.optJSONObject("hardware")?.optString("current", "none").orEmpty()
            val host = json.optString("host", "").trim()
            if (!stage.equals("RUNNING", ignoreCase = true)) {
                return ExternalConnectionCheck(
                    ok = false,
                    messageAr = "المستودع موجود لكن حالته الآن: $stage (ليس RUNNING).",
                    resolvedBaseUrl = host,
                )
            }
            if (!ExternalEndpointValidator.validateEndpoint(host, ExternalConnectionType.HUGGING_FACE).valid) {
                return ExternalConnectionCheck(
                    ok = false,
                    messageAr = "لم يُرجِع Hugging Face رابط استضافة HTTPS صالحاً.",
                )
            }
            return ExternalConnectionCheck(
                ok = true,
                resolvedBaseUrl = host,
                detectedEndpoint = config.apiEndpointName.ifBlank { "predict" },
                messageAr = "متصل فعلياً بـ HF Space ($hw). اضغط (اختبار توليد فيديو) للتحقق من MP4.",
            )
        }
    }

    private fun testGradioEndpoint(baseUrl: String, apiKey: String?): ExternalConnectionCheck {
        val clean = GradioSseClient.normalizeBaseUrl(baseUrl)
        val probePaths = listOf("/gradio_api/info", "/info")
        for (path in probePaths) {
            val reqBuilder = Request.Builder()
                .url("$clean$path")
                .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
                .get()
            apiKey?.trim()?.takeIf { it.isNotEmpty() }?.let {
                reqBuilder.header("Authorization", "Bearer $it")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                val endpoints = runCatching {
                    JSONObject(body).optJSONObject("named_endpoints")?.keys()?.asSequence()?.toList().orEmpty()
                }.getOrDefault(emptyList())
                val firstEp = endpoints.firstOrNull {
                    val lower = it.lowercase()
                    "video" in lower || "text" in lower || "gen" in lower || "run" in lower || "predict" in lower
                } ?: endpoints.firstOrNull() ?: "/predict"
                return ExternalConnectionCheck(
                    ok = true,
                    resolvedBaseUrl = clean,
                    detectedEndpoint = firstEp.trimStart('/'),
                    messageAr = "اتصال Gradio ناجح (${endpoints.size} مسار متاح، المقترح: $firstEp). اختبر توليد MP4 الآن.",
                )
            }
        }
        return ExternalConnectionCheck(
            ok = false,
            messageAr = "تعذر العثور على /gradio_api/info أو /info على الرابط المحدد.",
        )
    }

    private fun testRestEndpoint(url: String, apiKey: String?): ExternalConnectionCheck {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .get()
        apiKey?.trim()?.takeIf { it.isNotEmpty() }?.let {
            reqBuilder.header("Authorization", "Bearer $it")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val quota = resp.code == 429
            if (resp.isSuccessful) {
                return ExternalConnectionCheck(
                    ok = true,
                    resolvedBaseUrl = url,
                    messageAr = "اتصال REST ناجح (HTTP ${resp.code}). اضغط (اختبار توليد فيديو) للتحقق من MP4.",
                )
            }
            // Many POST-only REST APIs reply 405 Method Not Allowed on GET — still reachable, not yet verified!
            return ExternalConnectionCheck(
                ok = false,
                resolvedBaseUrl = url,
                isQuotaExhausted = quota,
                messageAr = when (resp.code) {
                    401, 403 -> "رفض الخادم المصادقة (HTTP ${resp.code}) — تحقّق من API Key."
                    405 -> "الخادم يستجيب (HTTP 405 على GET لأنه يقبل POST فقط) — اختبر توليد الفيديو للتحقق الفعلي."
                    429 -> "نفدت الحصة أو تم تجاوز حد الطلبات (HTTP 429)."
                    else -> "لم ينجح فحص GET (HTTP ${resp.code})."
                },
            )
        }
    }

    override suspend fun generateVideo(
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): Result<VideoGenResult> = runCatching {
        val validation = ExternalEndpointValidator.validateEndpoint(config.endpointUrl, config.connectionType)
        require(validation.valid) { validation.errorAr }
        val apiKey = apiKeyProvider()?.trim()?.takeIf { it.isNotEmpty() } ?: hfToken
        when (config.connectionType) {
            ExternalConnectionType.REST_API -> generateViaRest(validation.normalizedTarget, request, outputDir, apiKey, onProgress)
            ExternalConnectionType.GRADIO_API -> generateViaGradio(validation.normalizedTarget, request, outputDir, apiKey, onProgress)
            ExternalConnectionType.HUGGING_FACE -> generateViaHuggingFace(validation.normalizedTarget, request, outputDir, apiKey, onProgress)
        }
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
    }

    private suspend fun generateViaHuggingFace(
        target: String,
        request: VideoGenRequest,
        outputDir: File,
        apiKey: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): VideoGenResult {
        val resolvedBase = if (target.startsWith("https://")) {
            target
        } else {
            val check = testHuggingFaceSpace(target, apiKey)
            if (!check.ok || check.resolvedBaseUrl.isBlank()) {
                throw IllegalStateException(check.messageAr)
            }
            check.resolvedBaseUrl
        }
        return generateViaGradio(resolvedBase, request, outputDir, apiKey, onProgress)
    }

    private suspend fun generateViaGradio(
        baseUrl: String,
        request: VideoGenRequest,
        outputDir: File,
        apiKey: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): VideoGenResult {
        val t0 = System.currentTimeMillis()
        val endpoint = ExternalEndpointValidator.sanitizeEndpointName(config.apiEndpointName, "predict")
        val payload = JSONArray()
            .put(request.effectivePrompt())
            .put(request.negativePrompt)
            .put(request.width)
            .put(request.height)
            .put(request.durationSeconds.toDouble())
        val completeJson = GradioSseClient.callGradioEndpoint(
            baseUrl = baseUrl,
            endpointName = endpoint,
            dataArray = payload,
            hfToken = apiKey,
            providerNameAr = info.displayNameAr,
            onProgress = onProgress,
            httpClient = httpClient,
        )
        val arr = JSONArray(completeJson)
        val videoUrl = GradioSseClient.extractFileUrl(baseUrl, arr.opt(0))
            ?: throw IllegalStateException("لم يُرجِع محرك ${config.name} رابط ملف فيديو MP4 صالحاً.")
        onProgress(VideoGenProgress.Downloading(info.displayNameAr))
        outputDir.mkdirs()
        val destFile = File(outputDir, "ext_${config.id}_${UUID.randomUUID().toString().take(8)}.mp4")
        GradioSseClient.downloadFile(videoUrl, destFile, apiKey, httpClient)
        val meta = VideoMetadataInspector.inspect(destFile, request.width, request.height, request.durationSeconds)
        return VideoGenResult(
            localMp4File = destFile,
            providerId = info.id,
            providerNameAr = info.displayNameAr,
            engineModel = info.engineModel,
            width = meta.width,
            height = meta.height,
            durationSeconds = meta.durationSec,
            seedUsed = null,
            elapsedMs = System.currentTimeMillis() - t0,
            hasEmbeddedAudio = meta.hasAudio,
        )
    }

    private suspend fun generateViaRest(
        url: String,
        request: VideoGenRequest,
        outputDir: File,
        apiKey: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): VideoGenResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        onProgress(VideoGenProgress.Submitting(info.displayNameAr))
        val bodyJson = JSONObject()
            .put("prompt", request.effectivePrompt())
            .put("negative_prompt", request.negativePrompt)
            .put("width", request.width)
            .put("height", request.height)
            .put("duration", request.durationSeconds.toDouble())
            .put("style", request.stylePreset.id)
            .put("character_consistency", request.characterConsistencyNote)
            .put("seed", if (request.randomizeSeed) -1 else request.seed)
            .toString()

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("User-Agent", "LAMMA-AI-VideoStudio/1.0")
            .post(bodyJson.toRequestBody(jsonMediaType))
        apiKey?.trim()?.takeIf { it.isNotEmpty() }?.let {
            reqBuilder.header("Authorization", "Bearer $it")
        }

        val parentJob = currentCoroutineContext()[Job]
        val call = httpClient.newCall(reqBuilder.build())
        val cancelHandle = parentJob?.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        outputDir.mkdirs()
        val destFile = File(outputDir, "ext_rest_${config.id}_${UUID.randomUUID().toString().take(8)}.mp4")
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty()
                    val msg = if (resp.code == 429 || GradioSseClient.isQuotaError(errText)) {
                        "نفدت حصة المحرك الخارجي (HTTP ${resp.code})."
                    } else {
                        "فشل طلب REST (HTTP ${resp.code}): ${errText.take(140)}"
                    }
                    throw IllegalStateException(msg)
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val respBody = resp.body ?: throw IllegalStateException("استجابة فارغة من خادم REST.")
                if (contentType.startsWith("video/") || contentType == "application/octet-stream") {
                    onProgress(VideoGenProgress.Downloading(info.displayNameAr))
                    respBody.byteStream().use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output, 32 * 1024) }
                    }
                    if (!destFile.exists() || destFile.length() < 1024L) {
                        runCatching { destFile.delete() }
                        throw IllegalStateException("ملف الفيديو المنزّل صغير جداً أو تالف.")
                    }
                } else {
                    val text = respBody.string()
                    val videoUrl = extractRestVideoUrl(url, text)
                        ?: throw IllegalStateException("لم تتضمن استجابة REST رابط فيديو HTTPS صالحاً (video_url / url).")
                    val vCheck = ExternalEndpointValidator.validateEndpoint(videoUrl, ExternalConnectionType.REST_API)
                    if (!vCheck.valid) {
                        throw IllegalStateException("رابط الفيديو المُعاد غير آمن: ${vCheck.errorAr}")
                    }
                    onProgress(VideoGenProgress.Downloading(info.displayNameAr))
                    GradioSseClient.downloadFile(vCheck.normalizedTarget, destFile, apiKey, httpClient)
                }
            }
        } finally {
            cancelHandle?.dispose()
        }

        val meta = VideoMetadataInspector.inspect(destFile, request.width, request.height, request.durationSeconds)
        VideoGenResult(
            localMp4File = destFile,
            providerId = info.id,
            providerNameAr = info.displayNameAr,
            engineModel = info.engineModel,
            width = meta.width,
            height = meta.height,
            durationSeconds = meta.durationSec,
            seedUsed = null,
            elapsedMs = System.currentTimeMillis() - t0,
            hasEmbeddedAudio = meta.hasAudio,
        )
    }

    internal fun extractRestVideoUrl(baseUrl: String, rawJson: String): String? = runCatching {
        val obj = JSONObject(rawJson)
        val candidates = listOf(
            obj.opt("video_url"),
            obj.opt("url"),
            obj.opt("video"),
            obj.optJSONObject("output")?.opt("video_url"),
            obj.optJSONObject("output")?.opt("url"),
            obj.optJSONObject("output")?.opt("video"),
            obj.optJSONArray("data")?.opt(0),
        )
        candidates.firstNotNullOfOrNull { item ->
            GradioSseClient.extractFileUrl(baseUrl, item)
        }
    }.getOrNull()
}
