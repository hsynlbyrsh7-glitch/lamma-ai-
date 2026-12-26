package com.example.data

import androidx.annotation.Keep

enum class SocialHubSubTab(val labelAr: String) {
    ACCOUNTS("الحسابات"),
    TEAM("فريق الوكلاء"),
    STUDIO("التصميم والفيديو"),
    PUBLISH("النشر والمتابعة"),
}

enum class SocialStudioFormat(
    val labelAr: String,
    val platform: SocialPlatform,
    val widthPx: Int,
    val heightPx: Int,
    val aspectLabel: String,
    val isVertical: Boolean,
) {
    TIKTOK_VIDEO("TikTok / Reels (9:16)", SocialPlatform.TIKTOK, 720, 1280, "9:16", true),
    INSTAGRAM_SQUARE("Instagram مربع (1:1)", SocialPlatform.INSTAGRAM, 1080, 1080, "1:1", false),
    INSTAGRAM_STORY("Instagram ستوري (9:16)", SocialPlatform.INSTAGRAM, 720, 1280, "9:16", true),
    FACEBOOK_POST("Facebook منشور (16:9)", SocialPlatform.FACEBOOK, 1200, 675, "16:9", false),
    YOUTUBE_SHORT("YouTube Shorts (9:16)", SocialPlatform.YOUTUBE, 720, 1280, "9:16", true),
    YOUTUBE_LANDSCAPE("YouTube فيديو (16:9)", SocialPlatform.YOUTUBE, 1280, 720, "16:9", false),
}

enum class SocialDesignPalette(
    val labelAr: String,
    val bgStartHex: Long,
    val bgEndHex: Long,
    val accentHex: Long,
    val textHex: Long,
    val badgeBgHex: Long,
) {
    LAMMA_NEON("لَمّة نيون", 0xFF0E0521, 0xFF2B0E54, 0xFFD946EF, 0xFFFFFFFF, 0xFF22D3EE),
    EMERALD_LUX("زمردي فاخر", 0xFF041C16, 0xFF0B3B2E, 0xFF34D399, 0xFFF8FAFC, 0xFFFBBF24),
    OCEAN_TECH("أزرق تقني", 0xFF051326, 0xFF0D2E57, 0xFF38BDF8, 0xFFFFFFFF, 0xFFA855F7),
    SUNSET_PROMO("غروب إعلاني", 0xFF260A15, 0xFF541826, 0xFFFB7185, 0xFFFFFFFF, 0xFFFDE047),
    ROYAL_GOLD("ملكي ذهبي", 0xFF14110B, 0xFF2C2314, 0xFFF59E0B, 0xFFFEFCE8, 0xFF10B981),
}

data class SocialStudioSpec(
    val format: SocialStudioFormat = SocialStudioFormat.TIKTOK_VIDEO,
    val palette: SocialDesignPalette = SocialDesignPalette.LAMMA_NEON,
    val headline: String = "عرض خاص لفترة محدودة",
    val subtitle: String = "جودة عالية وتوصيل سريع لجميع المدن",
    val priceBadge: String = "",
    val ctaText: String = "اطلب الآن",
    val brandName: String = "LAMMA",
    val scene1Text: String = "اكتشف العرض الأقوى اليوم",
    val scene2Text: String = "مواصفات عالية وسعر منافس",
    val scene3Text: String = "اطلب الآن قبل نفاد الكمية",
    val voiceoverScript: String = "",
    val durationSeconds: Int = 6,
    val includeVoiceoverTts: Boolean = true,
    val productImageUri: String = "",
    val logoImageUri: String = "",
    val musicAudioUri: String = "",
)

@Keep
enum class SocialApprovalStatus(val labelAr: String) {
    WAITING_APPROVAL("بانتظار موافقتك"),
    APPROVED_READY("موافق — جاهز للنشر"),
    SCHEDULED_LOCAL("مجدول للتذكير"),
    PUBLISHED("تم النشر فعلياً"),
    NEEDS_CONNECTION("محفوظ — يحتاج ربط OAuth"),
    REJECTED("مرفوض"),
}

@Keep
data class SocialApprovalItem(
    val id: String,
    val title: String,
    val platform: String,
    val isVideo: Boolean,
    val caption: String,
    val mediaFilePath: String = "",
    val posterPreviewPath: String = "",
    val audioIncluded: Boolean = false,
    val audioNote: String = "",
    val status: String = SocialApprovalStatus.WAITING_APPROVAL.name,
    val scheduledLabel: String = "",
    val publishedPostId: String = "",
    val createdAtLabel: String = "",
    val complianceSummary: String = "",
) {
    val platformEnum: SocialPlatform
        get() = SocialPlatform.fromRaw(platform)

    val statusEnum: SocialApprovalStatus
        get() = SocialApprovalStatus.entries.firstOrNull { it.name == status }
            ?: SocialApprovalStatus.WAITING_APPROVAL
}

object SocialMediaTemplates {
    fun formatsFor(platform: SocialPlatform): List<SocialStudioFormat> =
        SocialStudioFormat.entries.filter { it.platform == platform }
            .ifEmpty { listOf(SocialStudioFormat.INSTAGRAM_SQUARE) }

    fun defaultFormatFor(platform: SocialPlatform): SocialStudioFormat = when (platform) {
        SocialPlatform.TIKTOK -> SocialStudioFormat.TIKTOK_VIDEO
        SocialPlatform.INSTAGRAM -> SocialStudioFormat.INSTAGRAM_SQUARE
        SocialPlatform.FACEBOOK -> SocialStudioFormat.FACEBOOK_POST
        SocialPlatform.YOUTUBE -> SocialStudioFormat.YOUTUBE_SHORT
        else -> SocialStudioFormat.INSTAGRAM_SQUARE
    }

    fun clampDurationSec(seconds: Int): Int = seconds.coerceIn(3, 15)

    fun detectPlatformFromCommand(command: String): SocialPlatform {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            listOf("tiktok", "تيك", "تيكتوك").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> SocialPlatform.TIKTOK
            listOf("youtube", "يوتيوب", "shorts", "شورتس").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> SocialPlatform.YOUTUBE
            listOf("instagram", "انستا", "انستقرام", "reels", "ريلز", "ستوري").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> SocialPlatform.INSTAGRAM
            listOf("facebook", "فيس", "فيسبوك", "fb").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> SocialPlatform.FACEBOOK
            else -> SocialPlatform.FACEBOOK
        }
    }

    fun detectIsVideoCommand(command: String): Boolean {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return listOf("فيديو", "video", "ريلز", "reels", "شورتس", "shorts", "تيك", "tiktok", "صوت", "مقطع", "اعلان مرئي")
            .any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) }
    }
}
