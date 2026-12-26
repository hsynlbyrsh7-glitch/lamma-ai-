package com.example.data

/**
 * AI operations powering Phase 3 (Business & Project Planner) and
 * Phase 4 (Code Studio & Security Assistant), reusing LammaAiService.
 */
class Phase3To9AiService(private val aiService: LammaAiService) {

    suspend fun runBusinessAssistant(
        mode: BusinessToolMode,
        input: String,
        extraContext: String,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val rolePrompt = when (mode) {
            BusinessToolMode.PROJECT_PLAN ->
                "حوّل المدخل إلى خطة مشروع تنفيذية منظمة: (1) الهدف والنطاق، (2) المراحل الزمنية المنطقية، (3) قائمة مهام مرتبة بالأولوية، (4) المخاطر وخطط التخفيف، (5) معيار إتمام كل مرحلة."
            BusinessToolMode.CLIENT_PROPOSAL ->
                "اكتب مقترحاً/عرضاً احترافياً جاهزاً للعميل يشمل: ملخص الفهم، نطاق العمل، المخرجات، الجدول الزمني المقترح، شروط الاعتماد والدفع (بقوالب واضحة دون اختلاق أسعار)."
            BusinessToolMode.MEETING_MINUTES ->
                "استخلص من ملاحظات الاجتماع: (1) ملخص النقاش، (2) القرارات المعتمدة، (3) جدول المهام (المهمة / المسؤول المقترح / الموعد إن ذُكر)، (4) النقاط المعلّقة."
            BusinessToolMode.KPI_FRAMEWORK ->
                "صمم إطار مؤشرات أداء (KPIs) عملياً: لكل هدف حدد المؤشر، طريقة القياس الحقيقية، وتكرار المراجعة، دون اختلاق أرقام حالية."
            BusinessToolMode.OPERATIONS_SOP ->
                "اكتب دليل إجراءات تشغيل قياسي (SOP) مرتباً بخطوات واضحة، شروط الجودة، وقائمة تحقق سريعة."
        }
        val prompt = buildString {
            appendLine("أنت مستشار الأعمال والمشاريع في LAMMA AI — الوضع: ${mode.labelAr}.")
            appendLine(rolePrompt)
            appendLine("\n--- تفاصيل الطلب ---")
            appendLine(input.take(10_000))
            if (extraContext.isNotBlank()) {
                appendLine("\nملاحظات/سياق إضافي:")
                appendLine(extraContext.take(2_000))
            }
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.ORCHESTRATOR, dialect, memories)
    }

    suspend fun runCodeAssistant(
        mode: CodeStudioMode,
        language: CodeLanguage,
        input: String,
        localFindings: List<CodeSecurityFinding>,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
    ): String {
        val findingsSummary = if (localFindings.isNotEmpty()) {
            "\nنتائج الفحص الثابت المحلي المسبق:\n" + localFindings.joinToString("\n") {
                "- سطر ${it.lineNumber} [${it.severity.labelAr}] ${it.ruleTitleAr}: ${it.detailAr}"
            }
        } else ""
        val taskInstruction = when (mode) {
            CodeStudioMode.GENERATE -> "اكتب كوداً نظيفاً وآمناً بلغة ${language.labelAr} داخل كتلة ```${language.fence} مع شرح مختصر."
            CodeStudioMode.EXPLAIN -> "اشرح هذا الكود خطوة بخطوة ووضّح التدفق والمخاطر المحتملة."
            CodeStudioMode.DEBUG -> "شخّص السبب الجذري للخطأ وقدّم الإصلاح الدقيق مع الكود المصحح."
            CodeStudioMode.REFACTOR -> "أعد هيكلة الكود لتحسين الأداء والقراءة وتقليل التعقيد مع الحفاظ على السلوك."
            CodeStudioMode.SECURITY_AUDIT -> "قدّم مراجعة أمنية عملية (الأسرار، المدخلات، الأذونات، الحقن، التشفير) واقترح إصلاحات محددة."
        }
        val prompt = buildString {
            appendLine("أنت مهندس البرمجيات والأمان في استوديو الكود داخل LAMMA AI.")
            appendLine("اللغة: ${language.labelAr} | الوضع: ${mode.labelAr}.")
            appendLine(taskInstruction)
            appendLine("لا تضع أي مفاتيح API حقيقية أو كلمات مرور في الكود المقترح.")
            if (findingsSummary.isNotBlank()) appendLine(findingsSummary)
            appendLine("\n--- الكود / الطلب ---")
            appendLine(input.take(10_000))
        }
        return aiService.generateSingleTurn(prompt, LammaAgent.DEVELOPER, dialect, memories)
    }
}
