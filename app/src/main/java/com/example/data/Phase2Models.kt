package com.example.data

import java.util.Locale

enum class SearchScope(val labelAr: String, val hintAr: String) {
    WEB("الويب والمواقع", "تحليل وقراءة الروابط العامة واستخلاص الحقائق"),
    SOCIAL("المنصات الاجتماعية", "تحليل توجهات المحتوى والمنصات (دون اختلاق منشورات حية)"),
    MARKET("الأسواق والمنافسون", "تحليل السوق والمنافسة من المصادر المزوّدة"),
    PRODUCTS_PRICES("المنتجات والأسعار", "مقارنة الأسعار المستخرجة فعلياً من الصفحات المجلوبة فقط"),
    VISUAL("البحث بالصور", "تحليل بصري بالذكاء الاصطناعي للمنتج ووصفاته"),
}

enum class SummarySourceMode(val labelAr: String) {
    URL("رابط ويب"),
    DOCUMENT("ملف نصي (SAF)"),
    LONG_TEXT("نص طويل"),
    VIDEO_TEXT("نص / تفريغ فيديو"),
}

enum class MarketingToolMode(val labelAr: String, val descriptionAr: String) {
    MARKET_ANALYSIS("تحليل السوق", "دراسة شرائح الجمهور والفرص والطلب في السوق المستهدف"),
    COMPETITORS("تحليل المنافسين", "نقاط القوة والضعف والفجوات التنافسية"),
    PRODUCT("تحليل المنتج", "المزايا، القيمة المقترحة، الاعتراضات الشائعة"),
    CAMPAIGN("خطة حملة", "أهداف، مراحل، قنوات، جدول محتوى، ومؤشرات KPI"),
    AD_COPY("إعلانات ومنشورات", "3 صيغ إعلانية + CTA + زوايا بيع"),
    LAMMA_STORE_PLAN("خطة متجر لَمّة", "خطة تسويق مخصصة لمتجر لَمّة (نسخ وخطط فقط دون لمس الكود)"),
}

enum class IdeaLabMode(val labelAr: String, val descriptionAr: String) {
    FEASIBILITY("دراسة الجدوى", "تقييم قابلية التنفيذ والقيمة والسوق المستهدف"),
    RISKS_COSTS("المخاطر والتكاليف", "تقدير بنود التكلفة والمخاطر وخطط التخفيف"),
    COMPARE_SOLUTIONS("مقارنة الحلول", "مقارنة موضوعية بين البدائل حسب التكلفة والسرعة والأثر"),
    ROADMAP("خارطة التنفيذ", "مراحل تنفيذية مرتبة بأهداف واضحة ومؤشرات نجاح"),
}

enum class TranslationLanguage(
    val code: String,
    val labelAr: String,
    val promptName: String,
    val ttsLocaleTag: String,
) {
    ARABIC_FUSHA("ar-SA", "العربية (فصحى)", "Modern Standard Arabic (الفصحى)", "ar"),
    ARABIC_LIBYAN("ar-LY", "العربية (ليبي)", "Natural Libyan Arabic (اللهجة الليبية الواضحة)", "ar"),
    ENGLISH("en-US", "الإنجليزية", "English", "en-US"),
    FRENCH("fr-FR", "الفرنسية", "French", "fr-FR"),
    TURKISH("tr-TR", "التركية", "Turkish", "tr-TR"),
    SPANISH("es-ES", "الإسبانية", "Spanish", "es-ES"),
    GERMAN("de-DE", "الألمانية", "German", "de-DE"),
    ITALIAN("it-IT", "الإيطالية", "Italian", "it-IT");

    fun toTtsLocale(): Locale = Locale.forLanguageTag(ttsLocaleTag)
}

data class GatewayProviderInfo(
    val id: String,
    val categoryAr: String,
    val titleAr: String,
    val detailAr: String,
    val billingNoteAr: String,
    val fallbackNoteAr: String,
    val baseAvailability: ProviderAvailability,
    val metrics: ProviderMetricSnapshot = ProviderMetricSnapshot(id),
) {
    val effectiveAvailability: ProviderAvailability
        get() = when {
            baseAvailability in setOf(
                ProviderAvailability.UNCONFIGURED_API,
                ProviderAvailability.REQUIRES_BILLING,
                ProviderAvailability.LOCAL_NOT_DEPLOYED,
            ) -> baseAvailability
            metrics.failures >= 2 && (metrics.successes == 0 || metrics.lastError.isNotBlank()) ->
                ProviderAvailability.DEGRADED
            else -> baseAvailability
        }
}

data class AgentWorkspaceEntry(
    val id: String,
    val roleKey: String,
    val stageLabel: String,
    val title: String,
    val content: String,
    val status: TaskStatus,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class AgentWorkspaceState(
    val roleKey: String = "orchestrator",
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val isRunning: Boolean = false,
    val currentStage: String = "",
    val entries: List<AgentWorkspaceEntry> = emptyList(),
    val workLog: List<String> = emptyList(),
) {
    fun withClampedFontSize(nextSp: Float): AgentWorkspaceState =
        copy(fontSizeSp = nextSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP))

    companion object {
        const val MIN_FONT_SIZE_SP = 12f
        const val MAX_FONT_SIZE_SP = 28f
        const val DEFAULT_FONT_SIZE_SP = 16f
    }
}

data class Phase2UiState(
    val isSearchBusy: Boolean = false,
    val searchOutput: String = "",
    val searchSources: List<String> = emptyList(),
    val isSummaryBusy: Boolean = false,
    val summaryOutput: String = "",
    val summarySourceLabel: String = "",
    val isMarketingBusy: Boolean = false,
    val marketingOutput: String = "",
    val marketingMode: MarketingToolMode = MarketingToolMode.MARKET_ANALYSIS,
    val isIdeaLabBusy: Boolean = false,
    val ideaLabOutput: String = "",
    val ideaLabMode: IdeaLabMode = IdeaLabMode.FEASIBILITY,
    val isTranslateBusy: Boolean = false,
    val translatedOutput: String = "",
    val workspace: AgentWorkspaceState = AgentWorkspaceState(),
    val lastProbedStatus: String = "",
)
