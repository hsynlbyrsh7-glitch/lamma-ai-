package com.example.data

/**
 * Specialized 8-agent social media automation roster & deterministic workflow planner.
 * Every campaign pauses strictly at the Owner Approval Gate before any live publish.
 */
data class SocialTeamAgentRole(
    val key: String,
    val order: Int,
    val titleAr: String,
    val responsibilityAr: String,
)

enum class SocialStepStatus(val labelAr: String) {
    PENDING("بالانتظار"),
    RUNNING("يعمل الآن"),
    DONE("مكتمل"),
    WAITING_OWNER("بانتظار موافقتك"),
    NEEDS_SETUP("يحتاج ربط خارجي"),
    FAILED("خطأ"),
}

data class SocialTeamStepResult(
    val role: SocialTeamAgentRole,
    val status: SocialStepStatus = SocialStepStatus.PENDING,
    val summaryAr: String = "",
)

data class SocialTeamPlan(
    val command: String,
    val platform: SocialPlatform,
    val isVideo: Boolean,
    val format: SocialStudioFormat,
    val requiresApprovalBeforePublish: Boolean,
    val wantsFollowUpAnalytics: Boolean,
    val spec: SocialStudioSpec,
    val caption: String,
    val hashtags: List<String>,
    val researchNotesAr: String,
)

data class SocialTeamRunState(
    val running: Boolean = false,
    val command: String = "",
    val steps: List<SocialTeamStepResult> = SocialTeamEngine.initialSteps(),
    val activePlan: SocialTeamPlan? = null,
    val producedPosterPath: String = "",
    val producedVideoPath: String = "",
    val producedAudioNote: String = "",
    val createdApprovalId: String = "",
    val finalReportAr: String = "",
    val errorMessage: String = "",
)

object SocialTeamEngine {
    const val ROLE_PLANNER = "planner"
    const val ROLE_RESEARCH = "research"
    const val ROLE_DESIGNER = "designer"
    const val ROLE_VIDEO = "video_creator"
    const val ROLE_MARKETING = "marketing"
    const val ROLE_PUBLISHER = "publisher"
    const val ROLE_ANALYTICS = "analytics"
    const val ROLE_REPORTER = "reporter"

    val eightRoles: List<SocialTeamAgentRole> = listOf(
        SocialTeamAgentRole(ROLE_PLANNER, 1, "وكيل التخطيط", "تحليل الأمر وتحديد المنصة ونوع المحتوى والمقاس والجدولة"),
        SocialTeamAgentRole(ROLE_RESEARCH, 2, "وكيل البحث", "استخلاص زوايا الجذب والجمهور وقواعد المنصة"),
        SocialTeamAgentRole(ROLE_DESIGNER, 3, "وكيل التصميم", "تصميم وإنتاج صورة/بوستر إعلاني فعلي بصيغة PNG"),
        SocialTeamAgentRole(ROLE_VIDEO, 4, "وكيل إنشاء الفيديو", "إنتاج فيديو MP4 فعلي بالمشاهد والنصوص والتعليق الصوتي"),
        SocialTeamAgentRole(ROLE_MARKETING, 5, "وكيل التسويق", "صياغة النص التسويقي والهاشتاقات والدعوة للإجراء وفحص الامتثال"),
        SocialTeamAgentRole(ROLE_PUBLISHER, 6, "وكيل النشر", "تجهيز حزمة النشر وطلب موافقتك قبل أي نشر خارجي"),
        SocialTeamAgentRole(ROLE_ANALYTICS, 7, "وكيل المتابعة والتحليل", "قراءة حالة الاتصال والإحصائيات الرسمية المتاحة فعلياً"),
        SocialTeamAgentRole(ROLE_REPORTER, 8, "وكيل التقارير", "إصدار تقرير تنفيذي دقيق بالمخرجات والخطوات القادمة"),
    )

    fun initialSteps(): List<SocialTeamStepResult> =
        eightRoles.map { SocialTeamStepResult(role = it, status = SocialStepStatus.PENDING) }

    fun detectsApprovalRequest(command: String): Boolean {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        // Always default to true for safety unless user explicitly disabled review (we still enforce UI confirmation!)
        return true || norm.contains("موافق")
    }

    fun detectsFollowUpRequest(command: String): Boolean {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return listOf("تابع", "نتائج", "تفاعل", "تحليل", "احصائيات", "متابعه", "اداء")
            .any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) }
    }

    fun buildFallbackPlan(command: String): SocialTeamPlan {
        val platform = SocialMediaTemplates.detectPlatformFromCommand(command)
        val isVideo = SocialMediaTemplates.detectIsVideoCommand(command)
        val format = SocialMediaTemplates.defaultFormatFor(platform)
        val shortTopic = command.trim().take(48).ifBlank { "عرض جديد" }
        val caption = "$shortTopic\nتواصل معنا الآن للطلب والاستفسار!"
        val tags = listOf("#${platform.labelAr.replace(" ", "_")}", "#عرض_خاص", "#تسوق")
        val spec = SocialStudioSpec(
            format = format,
            palette = when (platform) {
                SocialPlatform.TIKTOK -> SocialDesignPalette.LAMMA_NEON
                SocialPlatform.FACEBOOK -> SocialDesignPalette.OCEAN_TECH
                SocialPlatform.INSTAGRAM -> SocialDesignPalette.SUNSET_PROMO
                SocialPlatform.YOUTUBE -> SocialDesignPalette.ROYAL_GOLD
                else -> SocialDesignPalette.LAMMA_NEON
            },
            headline = shortTopic.take(36),
            subtitle = "جودة عالية وخدمة موثوقة",
            ctaText = "تواصل الآن",
            brandName = "LAMMA",
            scene1Text = shortTopic.take(36),
            scene2Text = "مزايا واضحة وتوصيل سريع",
            scene3Text = "اطلب الآن أو راسلنا",
            voiceoverScript = "$shortTopic. جودة عالية وسعر مناسب. تواصل معنا الآن للطلب!",
            durationSeconds = 6,
            includeVoiceoverTts = isVideo,
        )
        return SocialTeamPlan(
            command = command,
            platform = platform,
            isVideo = isVideo,
            format = format,
            requiresApprovalBeforePublish = detectsApprovalRequest(command),
            wantsFollowUpAnalytics = detectsFollowUpRequest(command),
            spec = spec,
            caption = caption,
            hashtags = tags,
            researchNotesAr = "تم تحديد منصة ${platform.labelAr} بمقاس ${format.widthPx}×${format.heightPx} (${format.aspectLabel}).",
        )
    }

    fun formatFinalReport(
        plan: SocialTeamPlan,
        posterPath: String,
        videoPath: String,
        audioNote: String,
        compliance: SocialComplianceReport,
        accountConnected: Boolean,
    ): String = buildString {
        appendLine("تقرير فريق السوشيال ميديا (8 وكلاء)")
        appendLine("المنصة المستهدفة: ${plan.platform.labelAr} | المقاس: ${plan.format.widthPx}×${plan.format.heightPx} (${plan.format.aspectLabel})")
        appendLine("نوع الإنتاج: ${if (plan.isVideo) "فيديو إعلاني MP4 + بوستر PNG" else "بوستر إعلاني PNG"}")
        if (posterPath.isNotBlank()) appendLine("• التصميم الفعلي: جاهز (${posterPath.substringAfterLast('/')})")
        if (videoPath.isNotBlank()) appendLine("• الفيديو الفعلي: جاهز (${videoPath.substringAfterLast('/')})")
        if (audioNote.isNotBlank()) appendLine("• الصوت: $audioNote")
        appendLine("• فحص النص التسويقي: ${compliance.charCount}/${compliance.maxChars} حرف | هاشتاقات: ${compliance.hashtagCount} | CTA: ${if (compliance.hasCta) "نعم" else "لا"}")
        if (compliance.warningsAr.isNotEmpty()) {
            compliance.warningsAr.forEach { appendLine("  - تنبيه: $it") }
        }
        appendLine("• بوابة الموافقة: أُضيف المحتوى إلى قائمة (النشر والمتابعة) بانتظار موافقتك الصريحة قبل النشر.")
        if (accountConnected) {
            appendLine("• حالة الحساب: متصل وجاهز للنشر والمتابعة بعد موافقتك.")
        } else {
            appendLine("• حالة الحساب: غير متصل بـ OAuth بعد — يمكنك التصدير/المشاركة فوراً أو ربط الحساب من تبويب (الحسابات).")
        }
    }.trim()
}
