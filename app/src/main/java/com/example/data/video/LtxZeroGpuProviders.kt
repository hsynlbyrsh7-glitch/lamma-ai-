package com.example.data.video

import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import org.json.JSONArray
import java.io.File
import java.util.UUID

/**
 * Primary verified FREE Text-to-Video provider:
 * Official Lightricks `ltx-video-distilled` Space running on Hugging Face ZeroGPU.
 * Live-verified schema: 13 parameters on `/text_to_video`, outputs H.264 MP4 (e.g. 704x512 @ 30fps).
 */
class LtxDistilledZeroGpuProvider(
    private val httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
) : VideoGenerationProvider {

    override val info = VideoProviderInfo(
        id = PROVIDER_ID,
        displayNameAr = "LTX-Video Distilled",
        engineModel = "Lightricks/ltx-video-distilled",
        baseUrl = BASE_URL,
        isFreeTier = true,
        supportsTextToVideo = true,
        verifiedResolutionLabel = "حقيقي: 256–1280px (أُثبِت 704×512 @ 30fps)",
        notesAr = "محرك Lightricks الرسمي السريع على ZeroGPU — حصة مجانية (~2 د IP / ~5 د مع HF Token).",
        brandName = "Lightricks",
        logoCode = "LTX",
        brandAccentHex = 0xFF00E5FF,
        spaceRepoId = SPACE_REPO_ID,
        maxWidth = 1280,
        maxHeight = 720,
        minDurationSec = 0.3f,
        maxDurationSec = 8.5f,
        durationLabelAr = "0.3–8.5 ث",
        fpsLabel = "30 fps",
        supportsNativeAudio = false,
        requiresInputImage = false,
        supports1080pNative = false,
        supports4kNative = false,
        initialStatus = EngineVerificationStatus.VERIFIED_MP4,
        lastTestNoteAr = "أُثبِت فعلياً: MP4 H.264 بدقة 704×512 @ 30fps (1.9 ث، 194 KB، 57 إطاراً) خلال 5.7 ث.",
        qualityRank = 92,
        familyKey = "ltx",
    )

    override suspend fun checkHealth(): ProviderHealth =
        GradioSseClient.checkHfSpaceHealth(info.id, SPACE_REPO_ID, httpClient)

    override suspend fun generateVideo(
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): Result<VideoGenResult> = runCatching {
        val cleanPrompt = request.effectivePrompt()
        require(cleanPrompt.isNotEmpty()) { "أدخل وصف المشهد أولاً لتوليد الفيديو." }
        val safeW = request.width.coerceIn(256, 1280)
        val safeH = request.height.coerceIn(256, 1280)
        val safeDuration = request.durationSeconds.coerceIn(0.3f, 8.5f)
        val safeFrames = request.framesToUse.coerceIn(9, 257)
        val safeGuidance = request.guidanceScale.coerceIn(1.0f, 5.0f)

        val t0 = System.currentTimeMillis()
        // Exact verified 13-parameter order from /gradio_api/info:
        val dataArray = JSONArray()
            .put(cleanPrompt)
            .put(request.negativePrompt.trim().ifBlank { VideoGenRequest.DEFAULT_NEGATIVE_PROMPT })
            .put(org.json.JSONObject.NULL) // input_image_filepath (T2V only)
            .put(org.json.JSONObject.NULL) // input_video_filepath (T2V only)
            .put(safeH)
            .put(safeW)
            .put("text-to-video")
            .put(safeDuration.toDouble())
            .put(safeFrames)
            .put(request.seed)
            .put(request.randomizeSeed)
            .put(safeGuidance.toDouble())
            .put(request.improveTexture)

        val completeJson = GradioSseClient.callGradioEndpoint(
            baseUrl = BASE_URL,
            endpointName = "text_to_video",
            dataArray = dataArray,
            hfToken = hfToken,
            providerNameAr = info.displayNameAr,
            onProgress = onProgress,
            httpClient = httpClient,
        )

        val arr = JSONArray(completeJson)
        val videoUrl = GradioSseClient.extractFileUrl(BASE_URL, arr.opt(0))
            ?: throw IllegalStateException("لم يُرجِع محرك LTX-Video رابط ملف MP4 صالحاً.")
        val seedUsed = if (arr.length() > 1 && !arr.isNull(1)) arr.optLong(1) else null

        onProgress(VideoGenProgress.Downloading(info.displayNameAr))
        outputDir.mkdirs()
        val destFile = File(outputDir, "ltx_distilled_${UUID.randomUUID().toString().take(8)}.mp4")
        GradioSseClient.downloadFile(videoUrl, destFile, hfToken, httpClient)
        val meta = VideoMetadataInspector.inspect(destFile, safeW, safeH, safeDuration)

        VideoGenResult(
            localMp4File = destFile,
            providerId = info.id,
            providerNameAr = info.displayNameAr,
            engineModel = info.engineModel,
            width = meta.width,
            height = meta.height,
            durationSeconds = meta.durationSec,
            seedUsed = seedUsed,
            elapsedMs = System.currentTimeMillis() - t0,
            hasEmbeddedAudio = meta.hasAudio,
        )
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
    }

    companion object {
        const val PROVIDER_ID = "ltx_video_distilled_hf"
        const val SPACE_REPO_ID = "Lightricks/ltx-video-distilled"
        const val BASE_URL = "https://lightricks-ltx-video-distilled.hf.space"
    }
}

/**
 * Top-quality verified FREE Text-to-Video provider:
 * Official Lightricks `LTX-2.5` Space running on Hugging Face ZeroGPU.
 * Live-verified schema: 10 parameters on `/run`, width/height 512..1536, duration 1.0..5.0s.
 * Live-verified MP4: H.264 768x512 @ 24fps + native stereo AAC 48kHz audio (354 KB, 4.6s).
 */
class Ltx25ZeroGpuProvider(
    private val httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
) : VideoGenerationProvider {

    override val info = VideoProviderInfo(
        id = PROVIDER_ID,
        displayNameAr = "LTX-2.5 (الأعلى جودة مُثبتة)",
        engineModel = "Lightricks/LTX-2.5",
        baseUrl = BASE_URL,
        isFreeTier = true,
        supportsTextToVideo = true,
        verifiedResolutionLabel = "حقيقي: 512–1536px (أُثبِت 768×512 + صوت)",
        notesAr = "أحدث محرك رسمي من Lightricks — يولّد فيديو H.264 مع إضاءة واقعية وصوت ستيريو مدمج.",
        brandName = "Lightricks",
        logoCode = "L25",
        brandAccentHex = 0xFFD946EF,
        spaceRepoId = SPACE_REPO_ID,
        maxWidth = 1536,
        maxHeight = 1472,
        minDurationSec = 1.0f,
        maxDurationSec = 5.0f,
        durationLabelAr = "1–5 ث",
        fpsLabel = "24 fps",
        supportsNativeAudio = true,
        supportsNativeAutoDuration = true,
        requiresInputImage = false,
        supports1080pNative = false,
        supports4kNative = false,
        initialStatus = EngineVerificationStatus.VERIFIED_MP4,
        lastTestNoteAr = "أُثبِت فعلياً: MP4 H.264 بدقة 768×512 @ 24fps + AAC ستيريو (2.04 ث، 354 KB، 49 إطاراً) خلال 4.6 ث • يدعم auto_len الرسمي.",
        qualityRank = 98,
        familyKey = "ltx",
    )

    override suspend fun checkHealth(): ProviderHealth =
        GradioSseClient.checkHfSpaceHealth(info.id, SPACE_REPO_ID, httpClient)

    override suspend fun generateVideo(
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): Result<VideoGenResult> = runCatching {
        val cleanPrompt = request.effectivePrompt()
        require(cleanPrompt.isNotEmpty()) { "أدخل وصف المشهد أولاً لتوليد الفيديو." }
        val safeW = request.width.coerceIn(512, 1536)
        val safeH = request.height.coerceIn(512, 1536)
        val safeDuration = request.durationSeconds.coerceIn(info.minDurationSec, info.maxDurationSec)

        val t0 = System.currentTimeMillis()
        // Exact verified 10-parameter order from /gradio_api/info:
        // [prompt, image_path, height, width, duration_s, seed, decoder, auto_len, randomize_seed, do_enhance]
        val dataArray = buildPayload(
            cleanPrompt = cleanPrompt,
            width = safeW,
            height = safeH,
            durationSeconds = safeDuration,
            seed = request.seed,
            useAutoLength = request.useSmartDuration && request.durationMode == DurationMode.AUTO_SMART,
            randomizeSeed = request.randomizeSeed,
        )

        val completeJson = GradioSseClient.callGradioEndpoint(
            baseUrl = BASE_URL,
            endpointName = "run",
            dataArray = dataArray,
            hfToken = hfToken,
            providerNameAr = info.displayNameAr,
            onProgress = onProgress,
            httpClient = httpClient,
        )

        val arr = JSONArray(completeJson)
        val videoUrl = GradioSseClient.extractFileUrl(BASE_URL, arr.opt(0))
            ?: throw IllegalStateException("لم يُرجِع محرك LTX-2.5 رابط ملف فيديو صالحاً.")
        val seedUsed = if (arr.length() > 2 && !arr.isNull(2)) arr.optDouble(2).toLong() else null

        onProgress(VideoGenProgress.Downloading(info.displayNameAr))
        outputDir.mkdirs()
        val destFile = File(outputDir, "ltx25_${UUID.randomUUID().toString().take(8)}.mp4")
        GradioSseClient.downloadFile(videoUrl, destFile, hfToken, httpClient)
        val meta = VideoMetadataInspector.inspect(destFile, safeW, safeH, safeDuration)

        VideoGenResult(
            localMp4File = destFile,
            providerId = info.id,
            providerNameAr = info.displayNameAr,
            engineModel = info.engineModel,
            width = meta.width,
            height = meta.height,
            durationSeconds = meta.durationSec,
            seedUsed = seedUsed,
            elapsedMs = System.currentTimeMillis() - t0,
            hasEmbeddedAudio = meta.hasAudio,
        )
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
    }

    internal fun buildPayload(
        cleanPrompt: String,
        width: Int,
        height: Int,
        durationSeconds: Float,
        seed: Long,
        useAutoLength: Boolean,
        randomizeSeed: Boolean,
    ): JSONArray = JSONArray()
        .put(cleanPrompt)
        .put(org.json.JSONObject.NULL) // pure T2V
        .put(height.coerceIn(512, 1536).toDouble())
        .put(width.coerceIn(512, 1536).toDouble())
        .put(durationSeconds.coerceIn(info.minDurationSec, info.maxDurationSec).toDouble())
        .put(seed.toDouble())
        .put("conv")
        .put(useAutoLength) // official LTX-2.5 Smart Duration (auto_len)
        .put(randomizeSeed)
        .put(true)

    companion object {
        const val PROVIDER_ID = "ltx_2_5_hf"
        const val SPACE_REPO_ID = "Lightricks/LTX-2.5"
        const val BASE_URL = "https://lightricks-ltx-2-5.hf.space"
    }
}

/**
 * Extensibility adapter for connecting future free engines (e.g., self-hosted Wan 2.2 on Kaggle/Colab
 * via HTTPS tunnel or any compatible Gradio Space) without changing core UI or ViewModel code.
 */
class CustomGradioVideoProvider(
    id: String,
    displayNameAr: String,
    engineModel: String,
    private val customBaseUrl: String,
    private val endpointName: String,
    private val payloadBuilder: (VideoGenRequest) -> JSONArray,
    private val httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
) : VideoGenerationProvider {

    override val info = VideoProviderInfo(
        id = id,
        displayNameAr = displayNameAr,
        engineModel = engineModel,
        baseUrl = GradioSseClient.normalizeBaseUrl(customBaseUrl),
        isFreeTier = true,
        supportsTextToVideo = true,
        verifiedResolutionLabel = "حسب إعدادات المحرك المخصّص",
        notesAr = "محرك خارجي مخصّص مضاف عبر نظام Multi-Provider.",
    )

    override suspend fun checkHealth(): ProviderHealth {
        val ok = GradioSseClient.isSafeHttpsUrl(customBaseUrl)
        return ProviderHealth(
            providerId = info.id,
            ok = ok,
            stage = if (ok) "CUSTOM_READY" else "INVALID_URL",
            hardware = "custom",
            messageAr = if (ok) "رابط المحرك المخصّص صالح (HTTPS)." else "رابط المحرك المخصّص غير صالح.",
        )
    }

    override suspend fun generateVideo(
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): Result<VideoGenResult> = runCatching {
        val t0 = System.currentTimeMillis()
        val completeJson = GradioSseClient.callGradioEndpoint(
            baseUrl = customBaseUrl,
            endpointName = endpointName,
            dataArray = payloadBuilder(request),
            hfToken = hfToken,
            providerNameAr = info.displayNameAr,
            onProgress = onProgress,
            httpClient = httpClient,
        )
        val arr = JSONArray(completeJson)
        val videoUrl = GradioSseClient.extractFileUrl(customBaseUrl, arr.opt(0))
            ?: throw IllegalStateException("لم يُرجِع المحرك المخصّص ملف فيديو صالحاً.")
        onProgress(VideoGenProgress.Downloading(info.displayNameAr))
        outputDir.mkdirs()
        val destFile = File(outputDir, "custom_${UUID.randomUUID().toString().take(8)}.mp4")
        GradioSseClient.downloadFile(videoUrl, destFile, hfToken, httpClient)
        VideoGenResult(
            localMp4File = destFile,
            providerId = info.id,
            providerNameAr = info.displayNameAr,
            engineModel = info.engineModel,
            width = request.width,
            height = request.height,
            durationSeconds = request.durationSeconds,
            seedUsed = null,
            elapsedMs = System.currentTimeMillis() - t0,
        )
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
    }
}
