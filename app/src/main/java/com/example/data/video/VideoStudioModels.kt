package com.example.data.video

import java.io.File
import java.util.UUID

enum class EngineVerificationStatus(val labelAr: String) {
    VERIFIED_MP4("MP4 مُثبت فعلياً"),
    QUOTA_EXCEEDED("نفدت الحصة المجانية"),
    REQUIRES_IMAGE_I2V("يتطلب صورة (I2V)"),
    SERVER_ERROR("خطأ خادم / غير مستقر"),
    UNTESTED("غير مُختَبَر بعد"),
}

enum class VideoStylePreset(
    val id: String,
    val labelAr: String,
    val promptSuffix: String,
) {
    CINEMATIC(
        id = "cinematic",
        labelAr = "سينمائي واقعي",
        promptSuffix = "cinematic realistic lighting, smooth natural motion, shallow depth of field, rich filmic detail, crisp focus",
    ),
    SHORT_FILM(
        id = "short_film",
        labelAr = "فيلم قصير وقصص",
        promptSuffix = "narrative short film frame, expressive acting, consistent character features and clothing, cohesive mood and lighting",
    ),
    ANIMATION_3D(
        id = "animation_3d",
        labelAr = "3D Animation",
        promptSuffix = "high quality 3D animated movie style, smooth fluid character motion, detailed textures, volumetric lighting, consistent character design",
    ),
    DOCUMENTARY(
        id = "documentary",
        labelAr = "وثائقي طبيعي",
        promptSuffix = "natural documentary cinematography, authentic daylight, steady camera motion, realistic fine textures",
    );

    companion object {
        fun fromId(id: String): VideoStylePreset =
            entries.firstOrNull { it.id == id } ?: CINEMATIC
    }
}

/**
 * Metadata describing a registered video generation provider (Multi-Provider architecture).
 * Strictly honest: never claims 4K unless truly native, and tracks real MP4 verification state.
 */
data class VideoProviderInfo(
    val id: String,
    val displayNameAr: String,
    val engineModel: String,
    val baseUrl: String,
    val isFreeTier: Boolean,
    val supportsTextToVideo: Boolean,
    val verifiedResolutionLabel: String,
    val notesAr: String,
    val brandName: String = "",
    val logoCode: String = "VID",
    val brandAccentHex: Long = 0xFF9C4DFF,
    val spaceRepoId: String = "",
    val maxWidth: Int = 704,
    val maxHeight: Int = 512,
    val minDurationSec: Float = 1.0f,
    val maxDurationSec: Float = 5.0f,
    val durationLabelAr: String = "1–5 ث",
    val fpsLabel: String = "24–30 fps",
    val supportsNativeAudio: Boolean = false,
    val supportsNativeAutoDuration: Boolean = false,
    val requiresInputImage: Boolean = false,
    val supports1080pNative: Boolean = false,
    val supports4kNative: Boolean = false,
    val initialStatus: EngineVerificationStatus = EngineVerificationStatus.UNTESTED,
    val lastTestNoteAr: String = "",
    val qualityRank: Int = 0,
    val familyKey: String = "other",
)

enum class VideoAspectPreset(
    val id: String,
    val labelAr: String,
    val width: Int,
    val height: Int,
    val isHdOrAbove: Boolean = false,
) {
    LANDSCAPE("landscape", "أفقي سريع (704×512)", 704, 512),
    PORTRAIT("portrait", "عمودي سريع (512×704)", 512, 704),
    SQUARE("square", "مربع (512×512)", 512, 512),
    HD_720P("hd_720p", "HD 720p (1280×720)", 1280, 720, isHdOrAbove = true),
    WIDE_HD("wide_hd", "عريض LTX (1536×832)", 1536, 832, isHdOrAbove = true),
    VERTICAL_HD("vertical_hd", "عمودي LTX (832×1472)", 832, 1472, isHdOrAbove = true);

    companion object {
        fun fromDims(width: Int, height: Int): VideoAspectPreset =
            entries.firstOrNull { it.width == width && it.height == height } ?: LANDSCAPE
    }
}

data class VideoGenRequest(
    val prompt: String,
    val negativePrompt: String = DEFAULT_NEGATIVE_PROMPT,
    val width: Int = 704,
    val height: Int = 512,
    val durationSeconds: Float = 2.0f,
    val framesToUse: Int = 9,
    val seed: Long = 42L,
    val randomizeSeed: Boolean = true,
    val guidanceScale: Float = 1.0f,
    val improveTexture: Boolean = true,
    val stylePreset: VideoStylePreset = VideoStylePreset.CINEMATIC,
    val characterConsistencyNote: String = "",
    val useSmartDuration: Boolean = true,
    val durationMode: DurationMode = DurationMode.AUTO_SMART,
) {
    fun effectivePrompt(): String {
        val parts = mutableListOf<String>()
        val base = prompt.trim()
        if (base.isNotEmpty()) parts += base
        val character = characterConsistencyNote.trim()
        if (character.isNotEmpty()) {
            parts += "consistent character appearance and clothing: $character"
        }
        parts += stylePreset.promptSuffix
        return parts.joinToString(", ")
    }

    companion object {
        const val DEFAULT_NEGATIVE_PROMPT =
            "worst quality, inconsistent motion, blurry, jittery, distorted, watermark, low resolution, deformed face, flickering clothes"
    }
}

sealed interface VideoGenProgress {
    data class Submitting(val providerNameAr: String) : VideoGenProgress
    data class Queued(val providerNameAr: String, val statusTextAr: String, val elapsedSec: Int) : VideoGenProgress
    data class Generating(val providerNameAr: String, val statusTextAr: String, val elapsedSec: Int) : VideoGenProgress
    data class Downloading(val providerNameAr: String) : VideoGenProgress
}

data class VideoGenResult(
    val localMp4File: File,
    val providerId: String,
    val providerNameAr: String,
    val engineModel: String,
    val width: Int,
    val height: Int,
    val durationSeconds: Float,
    val seedUsed: Long?,
    val elapsedMs: Long,
    val hasEmbeddedAudio: Boolean = false,
) {
    val resolutionLabel: String get() = "${width}×${height}"
}

data class ProviderHealth(
    val providerId: String,
    val ok: Boolean,
    val stage: String,
    val hardware: String,
    val messageAr: String,
    val isQuotaExhausted: Boolean = false,
    val verifiedMp4: Boolean = false,
)

enum class ArabicVoiceGender(val labelAr: String) {
    MALE("رجالي"),
    FEMALE("نسائي"),
}

/**
 * Strictly Modern Standard Arabic (العربية الفصحى) neural voices.
 * Colloquial dialect voices are intentionally excluded per product policy.
 */
data class ArabicMsaVoice(
    val id: String,
    val displayNameAr: String,
    val gender: ArabicVoiceGender,
    val styleAr: String,
    val gradioVoiceLabel: String,
)

object ArabicMsaVoices {
    val ALL: List<ArabicMsaVoice> = listOf(
        ArabicMsaVoice(
            id = "ar-SA-HamedNeural",
            displayNameAr = "حامد (فصحى إذاعية)",
            gender = ArabicVoiceGender.MALE,
            styleAr = "واضح ومتزن للتقارير والشروحات",
            gradioVoiceLabel = "ar-SA-HamedNeural - ar-SA (Male)",
        ),
        ArabicMsaVoice(
            id = "ar-SA-ZariyahNeural",
            displayNameAr = "زارية (فصحى نقية)",
            gender = ArabicVoiceGender.FEMALE,
            styleAr = "نطق فصيح وواضح للإعلانات والمحتوى",
            gradioVoiceLabel = "ar-SA-ZariyahNeural - ar-SA (Female)",
        ),
        ArabicMsaVoice(
            id = "ar-JO-TaimNeural",
            displayNameAr = "تيم (فصحى سردية)",
            gender = ArabicVoiceGender.MALE,
            styleAr = "نبرة هادئة مناسبة للسرد الوثائقي",
            gradioVoiceLabel = "ar-JO-TaimNeural - ar-JO (Male)",
        ),
        ArabicMsaVoice(
            id = "ar-JO-SanaNeural",
            displayNameAr = "سناء (فصحى سلسة)",
            gender = ArabicVoiceGender.FEMALE,
            styleAr = "إلقاء سلس ومريح للاستماع",
            gradioVoiceLabel = "ar-JO-SanaNeural - ar-JO (Female)",
        ),
        ArabicMsaVoice(
            id = "ar-SY-LaithNeural",
            displayNameAr = "ليث (فصحى كلاسيكية)",
            gender = ArabicVoiceGender.MALE,
            styleAr = "مناسب للمقاطع الأدبية والتربوية",
            gradioVoiceLabel = "ar-SY-LaithNeural - ar-SY (Male)",
        ),
        ArabicMsaVoice(
            id = "ar-SY-AmanyNeural",
            displayNameAr = "أماني (فصحى رسمية)",
            gender = ArabicVoiceGender.FEMALE,
            styleAr = "واضحة للنشرات والمقدمات الرسمية",
            gradioVoiceLabel = "ar-SY-AmanyNeural - ar-SY (Female)",
        ),
    )

    val DEFAULT_MALE: ArabicMsaVoice = ALL.first()

    fun findById(id: String): ArabicMsaVoice =
        ALL.firstOrNull { it.id == id } ?: DEFAULT_MALE
}

data class AudioSceneSegment(
    val id: String = UUID.randomUUID().toString().take(8),
    val titleAr: String = "المشهد الأول",
    val text: String = "",
    val startOffsetSec: Float = 0f,
)

data class AudioSynthResult(
    val localAudioFile: File,
    val formatLabel: String,
    val engineNameAr: String,
    val voiceLabelAr: String,
    val durationMs: Long,
    val elapsedMs: Long,
)

data class VideoStudioProject(
    val id: String = UUID.randomUUID().toString().take(12),
    val title: String,
    val prompt: String,
    val negativePrompt: String = VideoGenRequest.DEFAULT_NEGATIVE_PROMPT,
    val width: Int = 704,
    val height: Int = 512,
    val durationSeconds: Float = 2.0f,
    val videoProviderId: String = "ltx_video_distilled_hf",
    val videoEngineLabel: String = "",
    val rawVideoPath: String = "",
    val voiceAudioPath: String = "",
    val finalMuxedVideoPath: String = "",
    val audioEngineLabel: String = "",
    val selectedVoiceId: String = ArabicMsaVoices.DEFAULT_MALE.id,
    val speechRatePercent: Int = 0,
    val pitchHz: Int = 0,
    val scenes: List<AudioSceneSegment> = listOf(AudioSceneSegment()),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val stylePresetId: String = VideoStylePreset.CINEMATIC.id,
    val characterNote: String = "",
    val actualWidth: Int = 0,
    val actualHeight: Int = 0,
    val actualDurationSec: Float = 0f,
    val durationModeId: String = DurationMode.AUTO_SMART.id,
) {
    val activeVideoPath: String
        get() = finalMuxedVideoPath.takeIf { it.isNotBlank() } ?: rawVideoPath

    val hasMuxedAudio: Boolean
        get() = finalMuxedVideoPath.isNotBlank()

    val displayResolutionLabel: String
        get() = if (actualWidth > 0 && actualHeight > 0) "${actualWidth}×${actualHeight}" else "${width}×${height}"
}
