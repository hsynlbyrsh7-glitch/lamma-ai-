package com.example.data

/**
 * Pure Kotlin validator for social post compliance, limits, hashtags, CTA,
 * and real content-calendar aggregation. Never invents external engagement stats.
 */
object SocialComplianceHelper {
    private val HASHTAG_REGEX = Regex("""#[\p{L}\p{N}_]+""")
    private val CTA_KEYWORDS = listOf(
        "اطلب", "تواصل", "اشترك", "شارك", "اضغط", "رابط", "رساله", "رسالة",
        "اكتب", "تعليق", "تابع", "احجز", "جرب", "لمزيد", "cta", "link", "comment", "follow", "dm", "subscribe",
    )

    fun maxCharsFor(platformName: String): Int = when (platformName.uppercase()) {
        "X", "TWITTER" -> 280
        "INSTAGRAM" -> 2200
        "TIKTOK" -> 4000
        "TELEGRAM" -> 4096
        "YOUTUBE" -> 5000
        "FACEBOOK" -> 5000
        else -> 2200
    }

    fun evaluateCaption(platformName: String, caption: String): SocialComplianceReport {
        val clean = caption.trim()
        val maxChars = maxCharsFor(platformName)
        val charCount = clean.length
        val withinLimit = charCount <= maxChars
        val hashtagCount = HASHTAG_REGEX.findAll(clean).count()
        val norm = SmartMemoryEngine.normalizeArabic(clean)
        val hasCta = CTA_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) }

        val warnings = mutableListOf<String>()
        if (clean.isEmpty()) warnings.add("النص فارغ.")
        if (!withinLimit) warnings.add("تجاوز الحد المسموح لمنصة $platformName ($charCount / $maxChars حرف).")
        if (hashtagCount > 8) warnings.add("عدد الهاشتاقات مرتفع ($hashtagCount) — يفضّل 3 إلى 5 هاشتاقات مركزة.")
        if (clean.isNotEmpty() && !hasCta) warnings.add("لا توجد دعوة واضحة لاتخاذ إجراء (CTA) مثل: اطلب الآن / تواصل / تابع.")

        return SocialComplianceReport(
            platformName = platformName,
            charCount = charCount,
            maxChars = maxChars,
            withinLimit = withinLimit,
            hashtagCount = hashtagCount,
            hasCta = hasCta,
            warningsAr = warnings,
        )
    }

    fun summarizeCalendarCounts(drafts: List<SocialDraft>): Map<SocialDraftStatus, Int> =
        SocialDraftStatus.entries.associateWith { status ->
            drafts.count { it.statusEnum == status }
        }
}
