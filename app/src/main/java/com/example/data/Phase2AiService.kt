package com.example.data

/**
 * Dedicated Phase 2 AI operations built on top of LammaAiService's single-turn
 * Firebase AI Logic runner (gemini-4-hydrogen with gemini-3.5-flash-lite fallback).
 * Strictly enforces honest grounding — never fabricates URLs, prices, or live feeds.
 */
class Phase2AiService(private val aiService: LammaAiService) {

    suspend fun analyzeUniversalSearch(
        query: String,
        scope: SearchScope,
        bundle: UniversalSearchHelper.FetchedSourceBundle,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val grounded = bundle.buildGroundedContext()
        val apiNote = UniversalSearchHelper.liveSearchApiNotice(scope)
        val prompt = buildString {
            appendLine("أنت محرك البحث الموحد داخل LAMMA AI. نطاق البحث: ${scope.labelAr}.")
            appendLine("استعلام المستخدم: $query")
            appendLine("\nتنبيه تقني إلزامي: $apiNote")
            if (grounded.isNotBlank()) {
                appendLine("\nبيانات المصادر الفعلية التي تم جلبها (اعتمد عليها فقط عند ذكر روابط أو أسعار):")
                appendLine(grounded)
            } else {
                appendLine("\nلم يتم جلب أي صفحات ويب خارجية لهذا الطلب.")
            }
            appendLine(
                """
                
                المطلوب تنظيم الإجابة بعناوين واضحة:
                1) ملخص الإجابة والتحليل (بدون اختلاق أي روابط أو أسعار غير مذكورة أعلاه)
                2) مقارنة المصادر والأسعار الموثقة (أو توضيح أن البحث الحي يحتاج مزود API خارجي)
                3) المصادر التي تم التحقق منها فعلياً
                4) كلمات بحث مقترحة وروابط/منصات عامة ينصح المستخدم بفحصها يدوياً أو تزويدها للتطبيق
                5) خطوة المتابعة المقترحة (هل يستحق جدولة متابعة دورية؟)
                """.trimIndent()
            )
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.RESEARCH, dialect, memories)
    }

    suspend fun smartSummarize(
        mode: SummarySourceMode,
        title: String,
        sourceUrl: String,
        content: String,
        focusQuestion: String,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val prompt = buildString {
            appendLine("مهمة: التلخيص الذكي (${mode.labelAr}).")
            if (title.isNotBlank()) appendLine("العنوان: $title")
            if (sourceUrl.isNotBlank()) appendLine("المصدر: $sourceUrl")
            if (focusQuestion.isNotBlank()) appendLine("سؤال التركيز: $focusQuestion")
            appendLine("\n--- المحتوى الفعلي ---")
            appendLine(content.take(12_000))
            appendLine("--- نهاية المحتوى ---")
            appendLine(
                """
                
                قدّم المخرجات بهذا التنظيم الدقيق دون إضافة معلومات خارج النص:
                1) الملخص التنفيذي (3–5 أسطر)
                2) أهم النتائج والحقائق (نقاط محددة)
                3) التوصيات العملية (ماذا نفعل الآن؟)
                4) النواقص أو النقاط التي تحتاج تحققاً إضافياً
                """.trimIndent()
            )
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.RESEARCH, dialect, memories)
    }

    suspend fun runSmartMarketing(
        mode: MarketingToolMode,
        subject: String,
        targetAudience: String,
        budgetNote: String,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val modeInstructions = when (mode) {
            MarketingToolMode.MARKET_ANALYSIS ->
                "حلل السوق المستهدف، حجم/نوع الطلب النوعي دون اختلاق إحصائيات رقمية، الشرائح الأساسية، العوائق، والفرص."
            MarketingToolMode.COMPETITORS ->
                "حلل أنماط المنافسين المتوقعة، نقاط القوة والضعف، الفجوات التسويقية، وكيف يتميز المشروع/المنتج."
            MarketingToolMode.PRODUCT ->
                "حلل المنتج: القيمة المقترحة (Value Proposition)، المزايا مقابل الفوائد، اعتراضات العملاء المحتملة والردود، وأفضل زاوية بيع."
            MarketingToolMode.CAMPAIGN ->
                "صمم خطة حملة تسويقية متكاملة: الهدف، الرسالة الرئيسية، مراحل الحملة (وعي/اهتمام/تحويل)، القنوات المناسبة، جدول محتوى أسبوعي، ومؤشرات KPI لقياس النتائج."
            MarketingToolMode.AD_COPY ->
                "اكتب 3 نصوص إعلانية مختلفة الزوايا (مشكلة/حل، عرض مباشر، قصة قصيرة) مع عنوان خاطف وCTA واضح ومقترح تصميم بصري."
            MarketingToolMode.LAMMA_STORE_PLAN ->
                "أعد خطة تسويق عملية مخصصة لـ «متجر لَمّة» (Lamma Store) تشمل: الجمهور في السوق الليبي، هوية العروض، أفكار منشورات Facebook/Instagram/TikTok، تحسين معدل التحويل والرسائل، وخطة متابعة نتائج أسبوعية. لا تدّعِ تعديل كود المتجر أو بياناته."
        }
        val prompt = buildString {
            appendLine("أنت مستشار التسويق الذكي في LAMMA AI — الوضع: ${mode.labelAr}.")
            appendLine("الموضوع / المنتج: $subject")
            if (targetAudience.isNotBlank()) appendLine("الجمهور المستهدف: $targetAudience")
            if (budgetNote.isNotBlank()) appendLine("ملاحظة الميزانية/القنوات: $budgetNote")
            appendLine("\nالمطلوب: $modeInstructions")
            appendLine("لا تختلق أرقام مبيعات أو بيانات سوق غير مزوّدة؛ قدّم معايير واضحة لقياس النتائج بعد الإطلاق.")
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.MARKETING, dialect, memories)
    }

    suspend fun runIdeaLab(
        mode: IdeaLabMode,
        ideaOrOptions: String,
        constraintsNote: String,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val instruction = when (mode) {
            IdeaLabMode.FEASIBILITY ->
                "قدّم دراسة جدوى مبدئية منظمة: (1) ملخص الفكرة، (2) القيمة والمشكلة التي تحلها، (3) الفئة المستهدفة، (4) معايير النجاح والتنفيذ، (5) الحكم الأولي (قابلة للتجربة / تحتاج تعديل / عالية المخاطر) مع السبب."
            IdeaLabMode.RISKS_COSTS ->
                "حلّل المخاطر والتكاليف: (1) بنود التكلفة الأساسية (تأسيس/تشغيل/تسويق/تقنية كنطاقات أو أولويات دون اختلاق أسعار سوقية)، (2) أهم 5 مخاطر ومستوى خطورتها، (3) خطة تخفيف عملية لكل خطر، (4) نقاط التوقف والتحقق (Go/No-Go)."
            IdeaLabMode.COMPARE_SOLUTIONS ->
                "قارن بين الحلول/البدائل المطروحة في جدول نصي واضح يغطي: (السهولة، التكلفة النسبية، الوقت، المخاطر، قابلية التوسع، وأفضل استخدام)، ثم اختر التوصية الأنسب مع التبرير."
            IdeaLabMode.ROADMAP ->
                "ابنِ خارطة طريق تنفيذية عملية مقسمة إلى مراحل (المرحلة 1 MVP -> المرحلة 2 اختبار -> المرحلة 3 إطلاق وتوسع) مع مخرجات واضحة ومؤشر تحقق لكل مرحلة."
        }
        val prompt = buildString {
            appendLine("أنت مختبر الأفكار والمشاريع في LAMMA AI — الوضع: ${mode.labelAr}.")
            appendLine("الفكرة / الخيارات:")
            appendLine(ideaOrOptions)
            if (constraintsNote.isNotBlank()) {
                appendLine("\nالقيود والميزانية/الوقت:")
                appendLine(constraintsNote)
            }
            appendLine("\n$instruction")
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.ANALYST, dialect, memories)
    }

    suspend fun translateText(
        text: String,
        sourceLang: TranslationLanguage,
        targetLang: TranslationLanguage,
        contextHint: String,
        dialect: DialectMode,
    ): String {
        val prompt = buildString {
            appendLine("أنت مترجم احترافي يحافظ على السياق والمعنى الطبيعي والأسلوب.")
            appendLine("اللغة المصدر: ${sourceLang.promptName}")
            appendLine("اللغة الهدف: ${targetLang.promptName}")
            if (contextHint.isNotBlank()) appendLine("سياق الترجمة (مجال/نبرة): $contextHint")
            appendLine("\nأعد الترجمة الدقيقة والطبيعية فقط دون مقدمات أو شروحات طويلة، إلا إذا وُجد مصطلح تقني يحتاج توضيحاً بين قوسين.")
            appendLine("\n--- النص المطلوب ترجمته ---")
            appendLine(text.take(12_000))
            appendLine("--- نهاية النص ---")
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.CREATIVE, dialect)
    }
}
