package com.example.data

/**
 * Deterministic Arabic/Libyan intent router connecting user commands directly
 * to all 7 Phase 2 intelligence modules inside UniversalTaskEngine & AI planning.
 */
object Phase2Router {
    data class RouteMatch(
        val toolName: String,
        val titleAr: String,
        val agentRoleKey: String,
        val serviceId: String,
        val requiresAi: Boolean,
    )

    private val TRANSLATE_KEYWORDS = listOf(
        "ترجم", "ترجمه", "translate", "translation", "بالانجليزي", "للفصحى", "لليبي",
        "بالليبي", "بالفرنسي", "بالتركي", "بالاسباني", "بالالماني", "بالايطالي",
    )
    private val SUMMARY_KEYWORDS = listOf(
        "لخص", "تلخيص", "ملخص", "خلاصه", "summarize", "summary", "تفريغ فيديو", "مستند",
    )
    private val MARKETING_KEYWORDS = listOf(
        "تسويق", "حمله", "اعلان", "منافسين", "متجر لمه", "lamma store", "خطة تسويق",
        "دراسه سوق", "تحليل سوق", "marketing", "campaign",
    )
    private val IDEA_LAB_KEYWORDS = listOf(
        "جدوى", "دراسه جدوى", "فكره مشروع", "مختبر الافكار", "مقارنه حلول",
        "مخاطر وتكاليف", "خارطه طريق", "roadmap", "feasibility", "idea lab",
    )
    private val SEARCH_KEYWORDS = listOf(
        "ابحث", "بحث موحد", "اسعار", "مقارنه اسعار", "بحث بالصور", "مصادر", "search",
    )
    private val GATEWAY_KEYWORDS = listOf(
        "بوابه الادوات", "حاله النماذج", "الاستهلاك", "البديل", "fallback", "gateway",
    )
    private val WORKSPACE_KEYWORDS = listOf(
        "مساحه العمل", "workspace", "شاشه الوكيل الكامله",
    )

    fun detectPhase2Tool(command: String): RouteMatch? {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            TRANSLATE_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "smart_translate",
                titleAr = "الترجمة الذكية مع حفظ السياق",
                agentRoleKey = "content",
                serviceId = ServiceGate.MAIN_AI,
                requiresAi = true,
            )
            IDEA_LAB_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "idea_lab",
                titleAr = "مختبر الأفكار ودراسة الجدوى",
                agentRoleKey = "analyst",
                serviceId = ServiceGate.MAIN_AI,
                requiresAi = true,
            )
            MARKETING_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "smart_marketing",
                titleAr = "التسويق الذكي وتحليل السوق/متجر لَمّة",
                agentRoleKey = "marketing",
                serviceId = ServiceGate.CONTENT_STUDIO,
                requiresAi = true,
            )
            SUMMARY_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "smart_summary",
                titleAr = "التلخيص الذكي واستخلاص النتائج",
                agentRoleKey = "research",
                serviceId = ServiceGate.RESEARCH_WEB,
                requiresAi = true,
            )
            SEARCH_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "universal_search",
                titleAr = "محرك البحث الموحد وتحليل المصادر",
                agentRoleKey = "research",
                serviceId = ServiceGate.RESEARCH_WEB,
                requiresAi = true,
            )
            GATEWAY_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "tools_gateway",
                titleAr = "فحص بوابة الأدوات الذكية والاستهلاك الفعلي",
                agentRoleKey = "analyst",
                serviceId = ServiceGate.MAIN_AI,
                requiresAi = false,
            )
            WORKSPACE_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> RouteMatch(
                toolName = "agent_workspace",
                titleAr = "تجهيز مساحة عمل الوكيل الكاملة",
                agentRoleKey = "orchestrator",
                serviceId = ServiceGate.AGENT_TEAM,
                requiresAi = false,
            )
            else -> null
        }
    }

    fun inferMarketingMode(command: String): MarketingToolMode {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            listOf("متجر لمه", "lamma store").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                MarketingToolMode.LAMMA_STORE_PLAN
            listOf("منافس").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                MarketingToolMode.COMPETITORS
            listOf("منتج").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                MarketingToolMode.PRODUCT
            listOf("اعلان", "منشور").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                MarketingToolMode.AD_COPY
            listOf("حمله").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                MarketingToolMode.CAMPAIGN
            else -> MarketingToolMode.MARKET_ANALYSIS
        }
    }

    fun inferIdeaLabMode(command: String): IdeaLabMode {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            listOf("مخاطر", "تكلف", "تكاليف", "ميزانيه").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                IdeaLabMode.RISKS_COSTS
            listOf("مقارنه", "قارن", "بدائل").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                IdeaLabMode.COMPARE_SOLUTIONS
            listOf("خارطه", "خطه تنفيذ", "مراحل", "roadmap").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                IdeaLabMode.ROADMAP
            else -> IdeaLabMode.FEASIBILITY
        }
    }
}
