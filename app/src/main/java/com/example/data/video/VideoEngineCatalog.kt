package com.example.data.video

import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Reusable adapter for a real, public Hugging Face ZeroGPU Gradio video engine.
 * Enforces complete honesty:
 * - I2V-only engines refuse pure Text-to-Video calls clearly instead of faking success.
 * - Never labels upscaled or lower-resolution output as 1080p or 4K.
 */
class HfSpaceGradioVideoProvider(
    override val info: VideoProviderInfo,
    private val endpointName: String,
    private val outputIndex: Int = 0,
    private val payloadBuilder: (VideoGenRequest) -> JSONArray,
    private val httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
) : VideoGenerationProvider {

    override suspend fun checkHealth(): ProviderHealth {
        val baseHealth = GradioSseClient.checkHfSpaceHealth(info.id, info.spaceRepoId, httpClient)
        if (!baseHealth.ok) return baseHealth
        return when {
            info.requiresInputImage -> baseHealth.copy(
                messageAr = "متصل (${baseHealth.hardware}) — لكنه يتطلب صورة مرجعية (I2V).",
            )
            info.initialStatus == EngineVerificationStatus.VERIFIED_MP4 -> baseHealth.copy(
                verifiedMp4 = true,
                messageAr = "متصل وجاهز (${baseHealth.hardware}) • تم إثبات MP4 فعلياً.",
            )
            info.initialStatus == EngineVerificationStatus.QUOTA_EXCEEDED -> baseHealth.copy(
                isQuotaExhausted = true,
                messageAr = "متصل (${baseHealth.hardware}) • نفدت حصة ZeroGPU أثناء الفحص الأخير.",
            )
            info.initialStatus == EngineVerificationStatus.SERVER_ERROR -> baseHealth.copy(
                messageAr = "متصل (${baseHealth.hardware}) • أعاد خطأ خادم في الفحص الأخير.",
            )
            else -> baseHealth
        }
    }

    override suspend fun generateVideo(
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String?,
        onProgress: (VideoGenProgress) -> Unit,
    ): Result<VideoGenResult> = runCatching {
        if (info.requiresInputImage || !info.supportsTextToVideo) {
            throw IllegalStateException(
                "محرك ${info.displayNameAr} يعمل بنمط صورة←فيديو (I2V) ويتطلب صورة مرجعية؛ اختر محرك نص←فيديو (T2V) مثل LTX-2.5 أو LTX-Video Distilled."
            )
        }
        require(request.prompt.trim().isNotEmpty()) { "أدخل وصف المشهد أولاً لتوليد الفيديو." }
        val safeW = request.width.coerceIn(256, info.maxWidth.coerceAtLeast(256))
        val safeH = request.height.coerceIn(256, info.maxHeight.coerceAtLeast(256))
        val safeDuration = request.durationSeconds.coerceIn(info.minDurationSec, info.maxDurationSec)
        val clampedReq = request.copy(width = safeW, height = safeH, durationSeconds = safeDuration)

        val t0 = System.currentTimeMillis()
        val completeJson = GradioSseClient.callGradioEndpoint(
            baseUrl = info.baseUrl,
            endpointName = endpointName,
            dataArray = payloadBuilder(clampedReq),
            hfToken = hfToken,
            providerNameAr = info.displayNameAr,
            onProgress = onProgress,
            httpClient = httpClient,
        )

        val arr = JSONArray(completeJson)
        val videoUrl = GradioSseClient.extractFileUrl(info.baseUrl, arr.opt(outputIndex))
            ?: throw IllegalStateException("لم يُرجِع محرك ${info.displayNameAr} رابط ملف MP4 صالحاً.")

        onProgress(VideoGenProgress.Downloading(info.displayNameAr))
        outputDir.mkdirs()
        val safePrefix = info.id.take(14).replace(Regex("[^a-zA-Z0-9_]"), "_")
        val destFile = File(outputDir, "${safePrefix}_${UUID.randomUUID().toString().take(8)}.mp4")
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
            seedUsed = null,
            elapsedMs = System.currentTimeMillis() - t0,
            hasEmbeddedAudio = meta.hasAudio,
        )
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
    }
}

/**
 * Exact 20 REAL, live-discovered Hugging Face ZeroGPU video engine slots.
 * ZERO invented or placeholder engines — every repo ID and Gradio schema was queried live.
 * Ordered: Quality-first VERIFIED T2V → Other T2V engines → Wan/Upsampler I2V engines.
 */
object VideoEngineCatalog {

    const val TOTAL_SLOTS = 20

    fun buildAll20Providers(
        httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
    ): List<VideoGenerationProvider> = listOf(
        // 1. VERIFIED MP4 #1 — Highest quality & native stereo AAC audio!
        Ltx25ZeroGpuProvider(httpClient),

        // 2. VERIFIED MP4 #2 — Fast 30fps official Lightricks distilled T2V
        LtxDistilledZeroGpuProvider(httpClient),

        // 3. Lightricks LTX-2.3 (Official, supports optional image = T2V up to 1536×1024)
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "ltx_2_3_hf",
                displayNameAr = "LTX-2.3",
                engineModel = "Lightricks/LTX-2-3",
                baseUrl = "https://lightricks-ltx-2-3.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "حتى 1536×1024 (غير مُثبت بعد)",
                notesAr = "إصدار رسمي من Lightricks يدعم النص←فيديو حتى 1536×1024.",
                brandName = "Lightricks",
                logoCode = "L23",
                brandAccentHex = 0xFFA855F7,
                spaceRepoId = "Lightricks/LTX-2-3",
                maxWidth = 1536,
                maxHeight = 1024,
                minDurationSec = 1.0f,
                maxDurationSec = 5.0f,
                durationLabelAr = "1–5 ث",
                fpsLabel = "24 fps",
                initialStatus = EngineVerificationStatus.SERVER_ERROR,
                lastTestNoteAr = "أعاد خطأ خادم (null) بعد 60.4 ث في الفحص الحي؛ يُعاد اختباره تلقائياً عند توفره.",
                qualityRank = 90,
                familyKey = "ltx",
            ),
            endpointName = "generate_video",
            payloadBuilder = { req ->
                JSONArray()
                    .put(JSONObject.NULL)
                    .put(req.effectivePrompt())
                    .put(req.durationSeconds.toDouble())
                    .put(false)
                    .put(req.seed)
                    .put(req.randomizeSeed)
                    .put(req.height.coerceIn(512, 1024))
                    .put(req.width.coerceIn(512, 1536))
            },
            httpClient = httpClient,
        ),

        // 4. LTX-2 TURBO (Community ZeroGPU, Camera LoRAs)
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "alexnasa_ltx2_turbo",
                displayNameAr = "LTX-2 Turbo",
                engineModel = "alexnasa/ltx-2-TURBO",
                baseUrl = "https://alexnasa-ltx-2-turbo.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "768×512 (LoRA كاميرا)",
                notesAr = "يدعم Text-to-Video مع Camera LoRA وحركة سريعة.",
                brandName = "LTX Community",
                logoCode = "LT2",
                brandAccentHex = 0xFF8B5CF6,
                spaceRepoId = "alexnasa/ltx-2-TURBO",
                maxWidth = 768,
                maxHeight = 512,
                minDurationSec = 1.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "2–4 ث",
                fpsLabel = "24 fps",
                initialStatus = EngineVerificationStatus.QUOTA_EXCEEDED,
                lastTestNoteAr = "وصل للخادم الفعلي ثم أوقف بـ ZeroGPU quota exceeded.",
                qualityRank = 82,
                familyKey = "ltx",
            ),
            endpointName = "generate_video",
            payloadBuilder = { req ->
                JSONArray()
                    .put(JSONObject.NULL)
                    .put(JSONObject.NULL)
                    .put(req.effectivePrompt())
                    .put(JSONObject.NULL)
                    .put("Text-to-Video")
                    .put(false)
                    .put(req.seed.toDouble())
                    .put(req.randomizeSeed)
                    .put(req.height.coerceIn(256, 768))
                    .put(req.width.coerceIn(256, 768))
                    .put("No LoRA")
                    .put(JSONObject.NULL)
            },
            httpClient = httpClient,
        ),

        // 5. DeepRat LTX-Video ZeroGPU Optimized
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "deeprat_ltx_opt",
                displayNameAr = "LTX-Video Opt",
                engineModel = "DeepRat/LTX-Video-ZeroGPU-Optimized",
                baseUrl = "https://deeprat-ltx-video-zerogpu-optimized.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "512–1280px (غير مُثبت بعد)",
                notesAr = "نسخة مجتمعية محسّنة من LTX-Video على ZeroGPU.",
                brandName = "DeepRat",
                logoCode = "DRL",
                brandAccentHex = 0xFF38BDF8,
                spaceRepoId = "DeepRat/LTX-Video-ZeroGPU-Optimized",
                maxWidth = 1280,
                maxHeight = 720,
                minDurationSec = 1.0f,
                maxDurationSec = 5.0f,
                durationLabelAr = "1–5 ث",
                fpsLabel = "24–30 fps",
                initialStatus = EngineVerificationStatus.SERVER_ERROR,
                lastTestNoteAr = "أعاد خطأ خادم (null) في الفحص الحي السريع.",
                qualityRank = 76,
                familyKey = "ltx",
            ),
            endpointName = "text_to_video",
            payloadBuilder = { req ->
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(req.negativePrompt.ifBlank { VideoGenRequest.DEFAULT_NEGATIVE_PROMPT })
                    .put(JSONObject.NULL)
                    .put(JSONObject.NULL)
                    .put(req.height.coerceIn(256, 1280))
                    .put(req.width.coerceIn(256, 1280))
                    .put("text-to-video")
                    .put(req.durationSeconds.toDouble())
                    .put(req.framesToUse.coerceIn(9, 121))
                    .put(req.seed)
                    .put(req.randomizeSeed)
                    .put(req.guidanceScale.toDouble())
                    .put(req.improveTexture)
                    .put(false)
            },
            httpClient = httpClient,
        ),

        // 6. LTX-2.3 Sync (Community, Audio-Video sync capable)
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "linoyts_ltx23_sync",
                displayNameAr = "LTX-2.3 Sync",
                engineModel = "linoyts/LTX-2-3-sync",
                baseUrl = "https://linoyts-ltx-2-3-sync.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "768×512 (غير مُثبت بعد)",
                notesAr = "واجهة LTX-2.3 بمزامنة مرئية/صوتية عبر ZeroGPU.",
                brandName = "LTX Community",
                logoCode = "LSY",
                brandAccentHex = 0xFFC084FC,
                spaceRepoId = "linoyts/LTX-2-3-sync",
                maxWidth = 768,
                maxHeight = 512,
                minDurationSec = 1.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "1–4 ث",
                fpsLabel = "24 fps",
                supportsNativeAudio = true,
                initialStatus = EngineVerificationStatus.UNTESTED,
                lastTestNoteAr = "قيد الانتظار — توقّف الاختبار بسبب نفاد حصة IP على ZeroGPU.",
                qualityRank = 75,
                familyKey = "ltx",
            ),
            endpointName = "generate_video",
            payloadBuilder = { req ->
                JSONArray()
                    .put(JSONObject.NULL)
                    .put(JSONObject.NULL)
                    .put(req.effectivePrompt())
                    .put(req.durationSeconds.toDouble())
                    .put(0.85)
                    .put(true)
                    .put(false)
                    .put(req.seed)
                    .put(req.randomizeSeed)
                    .put(req.height.coerceIn(256, 768))
                    .put(req.width.coerceIn(256, 768))
                    .put(JSONObject.NULL)
            },
            httpClient = httpClient,
        ),

        // 7. Tencent HunyuanVideo 1.5
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "hunyuan_video_1_5",
                displayNameAr = "HunyuanVideo 1.5",
                engineModel = "multimodalart/Hunyuan-Video-1-5",
                baseUrl = "https://multimodalart-hunyuan-video-1-5.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "61 إطاراً سينمائياً (غير مُثبت بعد)",
                notesAr = "محرك Tencent المفتوح — مميز في الإضاءة والحركة السينمائية.",
                brandName = "Tencent",
                logoCode = "HYV",
                brandAccentHex = 0xFF22D3EE,
                spaceRepoId = "multimodalart/Hunyuan-Video-1-5",
                maxWidth = 848,
                maxHeight = 480,
                minDurationSec = 1.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "2–4 ث",
                fpsLabel = "24 fps",
                initialStatus = EngineVerificationStatus.SERVER_ERROR,
                lastTestNoteAr = "أعاد خطأ خادم (null) أثناء الفحص الحي.",
                qualityRank = 88,
                familyKey = "hunyuan",
            ),
            endpointName = "generate",
            payloadBuilder = { req ->
                val frames = (req.durationSeconds * 24).toInt().coerceIn(25, 61)
                JSONArray()
                    .put(JSONObject.NULL)
                    .put(req.effectivePrompt())
                    .put(frames)
                    .put(4)
                    .put(5.0)
                    .put(if (req.randomizeSeed) -1 else req.seed)
                    .put(req.guidanceScale.toDouble())
                    .put(true)
            },
            httpClient = httpClient,
        ),

        // 8. ZhipuAI CogVideoX-2B
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "cogvideox_2b",
                displayNameAr = "CogVideoX-2B",
                engineModel = "zai-org/CogVideoX-2B-Space",
                baseUrl = "https://zai-org-cogvideox-2b-space.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "720×480 (غير مُثبت بعد)",
                notesAr = "محرك ZhipuAI الرسمي للنص←فيديو عبر ZeroGPU.",
                brandName = "ZhipuAI",
                logoCode = "COG",
                brandAccentHex = 0xFF60A5FA,
                spaceRepoId = "zai-org/CogVideoX-2B-Space",
                maxWidth = 720,
                maxHeight = 480,
                minDurationSec = 2.0f,
                maxDurationSec = 6.0f,
                durationLabelAr = "2–6 ث",
                fpsLabel = "8 fps",
                initialStatus = EngineVerificationStatus.SERVER_ERROR,
                lastTestNoteAr = "أعاد خطأ خادم (null) أثناء الفحص الحي.",
                qualityRank = 74,
                familyKey = "cog",
            ),
            endpointName = "generate",
            payloadBuilder = { req ->
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(30)
                    .put(req.guidanceScale.coerceIn(1.0f, 10.0f).toDouble())
            },
            httpClient = httpClient,
        ),

        // 9. Pyramid Flow
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "pyramid_flow",
                displayNameAr = "Pyramid Flow",
                engineModel = "Pyramid-Flow/pyramid-flow",
                baseUrl = "https://pyramid-flow-pyramid-flow.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "384p–768p • 8fps (غير مُثبت)",
                notesAr = "محرك Flow Matching مفتوح المصدر لتوليد القصص القصيرة.",
                brandName = "Pyramid AI",
                logoCode = "PYR",
                brandAccentHex = 0xFFF59E0B,
                spaceRepoId = "Pyramid-Flow/pyramid-flow",
                maxWidth = 1280,
                maxHeight = 768,
                minDurationSec = 1.0f,
                maxDurationSec = 5.0f,
                durationLabelAr = "1–5 ث",
                fpsLabel = "8–24 fps",
                initialStatus = EngineVerificationStatus.SERVER_ERROR,
                lastTestNoteAr = "أعاد خطأ خادم (null) أثناء الفحص الحي.",
                qualityRank = 72,
                familyKey = "other",
            ),
            endpointName = "generate_video",
            payloadBuilder = { req ->
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(JSONObject.NULL)
                    .put(req.durationSeconds.toInt().coerceIn(1, 5))
                    .put(9)
                    .put(5)
                    .put(8)
            },
            httpClient = httpClient,
        ),

        // 10. ZeroScope v2 (Fixed min num_frames = 24!)
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "zeroscope_v2",
                displayNameAr = "ZeroScope v2",
                engineModel = "hysts/zeroscope-v2",
                baseUrl = "https://hysts-zeroscope-v2.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "576×320 • 24+ إطاراً",
                notesAr = "محرك T2V كلاسيكي خفيف (دقة متواضعة، مناسب للتجارب السريعة).",
                brandName = "Cerspense",
                logoCode = "ZSV",
                brandAccentHex = 0xFF34D399,
                spaceRepoId = "hysts/zeroscope-v2",
                maxWidth = 576,
                maxHeight = 320,
                minDurationSec = 2.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "2–4 ث",
                fpsLabel = "8 fps",
                initialStatus = EngineVerificationStatus.UNTESTED,
                lastTestNoteAr = "اتصل فعلياً وطلب الحد الأدنى num_frames=24 (تم التصحيح في الكود؛ بانتظار تجدد الحصة).",
                qualityRank = 50,
                familyKey = "other",
            ),
            endpointName = "run",
            payloadBuilder = { req ->
                val frames = (req.durationSeconds * 8).toInt().coerceIn(24, 36)
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(req.seed)
                    .put(frames)
                    .put(25)
            },
            httpClient = httpClient,
        ),

        // 11. ModelScope T2V (Alibaba)
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "modelscope_t2v",
                displayNameAr = "ModelScope T2V",
                engineModel = "mediasynthesismuseum/modelscope-text-to-video",
                baseUrl = "https://mediasynthesismuseum-modelscope-text-to-video.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "256×256 • 24 إطاراً",
                notesAr = "محرك Alibaba الأساسي القديم (دقة منخفضة، للتجربة الاحتياطية فقط).",
                brandName = "Alibaba",
                logoCode = "MSV",
                brandAccentHex = 0xFFFB923C,
                spaceRepoId = "mediasynthesismuseum/modelscope-text-to-video",
                maxWidth = 256,
                maxHeight = 256,
                minDurationSec = 2.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "2–3 ث",
                fpsLabel = "8 fps",
                initialStatus = EngineVerificationStatus.QUOTA_EXCEEDED,
                lastTestNoteAr = "وصل للخادم الفعلي ثم أوقف بـ ZeroGPU quota (90s requested vs 0s left).",
                qualityRank = 42,
                familyKey = "other",
            ),
            endpointName = "generate",
            payloadBuilder = { req ->
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(if (req.randomizeSeed) -1 else req.seed)
                    .put(24)
                    .put(25)
            },
            httpClient = httpClient,
        ),

        // 12. AnyFlow2 Few-Step Video
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "anyflow2_video",
                displayNameAr = "AnyFlow2 Fast",
                engineModel = "hugging-apps/anyflow2-few-step-video",
                baseUrl = "https://hugging-apps-anyflow2-few-step-video.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "Few-Step سريع (غير مُثبت)",
                notesAr = "نموذج توليد فيديو بخطوات قليلة عبر ZeroGPU.",
                brandName = "AnyFlow",
                logoCode = "AF2",
                brandAccentHex = 0xFF14B8A6,
                spaceRepoId = "hugging-apps/anyflow2-few-step-video",
                maxWidth = 768,
                maxHeight = 512,
                minDurationSec = 1.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "2–4 ث",
                fpsLabel = "16–24 fps",
                initialStatus = EngineVerificationStatus.QUOTA_EXCEEDED,
                lastTestNoteAr = "وصل للخادم الفعلي ثم أوقف بـ ZeroGPU runs limit.",
                qualityRank = 64,
                familyKey = "other",
            ),
            endpointName = "generate",
            payloadBuilder = { req ->
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(req.seed)
                    .put(req.randomizeSeed)
            },
            httpClient = httpClient,
        ),

        // 13. Kandinsky 6 Lite Video
        HfSpaceGradioVideoProvider(
            info = VideoProviderInfo(
                id = "kandinsky6_lite",
                displayNameAr = "Kandinsky 6 Lite",
                engineModel = "Cyberkazmi/kandinsky-6-lite-video-demo",
                baseUrl = "https://cyberkazmi-kandinsky-6-lite-video-demo.hf.space",
                isFreeTier = true,
                supportsTextToVideo = true,
                verifiedResolutionLabel = "Lite سريع (غير مُثبت)",
                notesAr = "يدعم النص←فيديو مع خيار صوت تجريبي.",
                brandName = "Kandinsky",
                logoCode = "K6L",
                brandAccentHex = 0xFFF43F5E,
                spaceRepoId = "Cyberkazmi/kandinsky-6-lite-video-demo",
                maxWidth = 768,
                maxHeight = 512,
                minDurationSec = 1.0f,
                maxDurationSec = 4.0f,
                durationLabelAr = "2–4 ث",
                fpsLabel = "24 fps",
                supportsNativeAudio = true,
                initialStatus = EngineVerificationStatus.QUOTA_EXCEEDED,
                lastTestNoteAr = "وصل للخادم الفعلي ثم أوقف بـ ZeroGPU runs limit.",
                qualityRank = 68,
                familyKey = "other",
            ),
            endpointName = "generate",
            payloadBuilder = { req ->
                JSONArray()
                    .put(req.effectivePrompt())
                    .put(JSONObject.NULL)
                    .put(20)
                    .put(req.seed)
                    .put(true)
                    .put(false)
            },
            httpClient = httpClient,
        ),

        // 14. Upsampler LTX-Video (I2V)
        i2vOnlyProvider(
            id = "upsampler_ltx_video",
            displayNameAr = "Upsampler LTX (I2V)",
            repoId = "Upsampler/ltx-video",
            baseUrl = "https://upsampler-ltx-video.hf.space",
            brandName = "Upsampler",
            logoCode = "UPX",
            accentHex = 0xFF818CF8,
            resLabel = "حتى 1536×1024 (I2V)",
            maxW = 1536,
            maxH = 1024,
            durLabel = "3 ث",
            family = "ltx",
            note = "نسخة تحريك صورة←فيديو (I2V). تحتاج صورة مرجعية ولا تقبل نصاً وحده.",
        ),

        // 15. Wan 2.2 FP8DA AOTI Faster (Alibaba — I2V)
        i2vOnlyProvider(
            id = "wan_2_2_aoti_faster",
            displayNameAr = "Wan 2.2 FP8 AOTI",
            repoId = "zerogpu-aoti/wan2-2-fp8da-aoti-faster",
            baseUrl = "https://zerogpu-aoti-wan2-2-fp8da-aoti-faster.hf.space",
            brandName = "Alibaba Wan",
            logoCode = "W22",
            accentHex = 0xFF6366F1,
            resLabel = "480p–720p • I2V فقط",
            maxW = 1280,
            maxH = 720,
            durLabel = "3.5 ث",
            family = "wan",
            note = "أشهر Space لـ Wan 2.2 (4,092 إعجاب). يطلب input_image — يتطلب دعماً مستقبلياً لإدخال صورة.",
        ),

        // 16. Wan 2.2 Preview (I2V)
        i2vOnlyProvider(
            id = "wan_2_2_preview",
            displayNameAr = "Wan 2.2 Preview",
            repoId = "r3gm/wan2-2-fp8da-aoti-preview",
            baseUrl = "https://r3gm-wan2-2-fp8da-aoti-preview.hf.space",
            brandName = "Alibaba Wan",
            logoCode = "W2P",
            accentHex = 0xFF7C3AED,
            resLabel = "480p–720p • I2V فقط",
            maxW = 1280,
            maxH = 720,
            durLabel = "3.5 ث",
            family = "wan",
            note = "يدعم إطار بداية ونهاية (First/Last Frame I2V) فقط حالياً.",
        ),

        // 17. Wan 2.2 Preview 2 (I2V)
        i2vOnlyProvider(
            id = "wan_2_2_preview2",
            displayNameAr = "Wan 2.2 Preview 2",
            repoId = "r3gm/wan2-2-fp8da-aoti-preview2",
            baseUrl = "https://r3gm-wan2-2-fp8da-aoti-preview2.hf.space",
            brandName = "Alibaba Wan",
            logoCode = "WP2",
            accentHex = 0xFF9333EA,
            resLabel = "480p–720p • I2V فقط",
            maxW = 1280,
            maxH = 720,
            durLabel = "3.5 ث",
            family = "wan",
            note = "نسخة مطوّرة من Wan 2.2 مع مُكبّر خارجي اختياري؛ تتطلب صورة مرجعية.",
        ),

        // 18. Wan 2.1 Fast (I2V)
        i2vOnlyProvider(
            id = "wan_2_1_fast",
            displayNameAr = "Wan 2.1 Fast",
            repoId = "multimodalart/wan2-1-fast",
            baseUrl = "https://multimodalart-wan2-1-fast.hf.space",
            brandName = "Alibaba Wan",
            logoCode = "W21",
            accentHex = 0xFF0EA5E9,
            resLabel = "896×512 • I2V فقط",
            maxW = 896,
            maxH = 512,
            durLabel = "2 ث",
            family = "wan",
            note = "نسخة Wan 2.1 السريعة لتحريك الصور (I2V) عبر ZeroGPU.",
        ),

        // 19. Wan 2.1 Fast Mirror (ysharma — I2V)
        i2vOnlyProvider(
            id = "wan_2_1_ysharma",
            displayNameAr = "Wan 2.1 Mirror",
            repoId = "ysharma/wan2-1-fast",
            baseUrl = "https://ysharma-wan2-1-fast.hf.space",
            brandName = "Alibaba Wan",
            logoCode = "W2M",
            accentHex = 0xFF06B6D4,
            resLabel = "896×512 • I2V فقط",
            maxW = 896,
            maxH = 512,
            durLabel = "2 ث",
            family = "wan",
            note = "مرآة احتياطية لـ Wan 2.1 Fast (I2V فقط).",
        ),

        // 20. Wan 2.1 VACE Fast (Reference / I2V)
        i2vOnlyProvider(
            id = "wan_2_1_vace_fast",
            displayNameAr = "Wan 2.1 VACE",
            repoId = "linoyts/wan2-1-VACE-fast",
            baseUrl = "https://linoyts-wan2-1-vace-fast.hf.space",
            brandName = "Alibaba Wan",
            logoCode = "VAC",
            accentHex = 0xFFEC4899,
            resLabel = "896×512 • مرجع/I2V",
            maxW = 896,
            maxH = 512,
            durLabel = "2.3 ث",
            family = "wan",
            note = "يدعم ثبات الشخصية عبر صور مرجعية (Reference Gallery I2V).",
        ),
    )

    private fun i2vOnlyProvider(
        id: String,
        displayNameAr: String,
        repoId: String,
        baseUrl: String,
        brandName: String,
        logoCode: String,
        accentHex: Long,
        resLabel: String,
        maxW: Int,
        maxH: Int,
        durLabel: String,
        family: String,
        note: String,
    ): VideoGenerationProvider = HfSpaceGradioVideoProvider(
        info = VideoProviderInfo(
            id = id,
            displayNameAr = displayNameAr,
            engineModel = repoId,
            baseUrl = baseUrl,
            isFreeTier = true,
            supportsTextToVideo = false,
            verifiedResolutionLabel = resLabel,
            notesAr = note,
            brandName = brandName,
            logoCode = logoCode,
            brandAccentHex = accentHex,
            spaceRepoId = repoId,
            maxWidth = maxW,
            maxHeight = maxH,
            minDurationSec = 1.0f,
            maxDurationSec = 4.0f,
            durationLabelAr = durLabel,
            fpsLabel = "16–24 fps",
            requiresInputImage = true,
            supports1080pNative = false,
            supports4kNative = false,
            initialStatus = EngineVerificationStatus.REQUIRES_IMAGE_I2V,
            lastTestNoteAr = "تم فحص المخطط الفعلي (/gradio_api/info): يتطلب إدخال صورة (I2V)، ولا يعمل كنص فقط.",
            qualityRank = 0,
            familyKey = family,
        ),
        endpointName = "generate_video",
        payloadBuilder = { JSONArray() },
    )
}
