package com.example.data

/**
 * Deterministic router for Phases 3–9 capabilities so Arabic/Libyan commands
 * route seamlessly inside UniversalTaskEngine and LammaAiService planning.
 */
object Phase3To9Router {
    private val BUSINESS_KEYWORDS = listOf(
        "خطه مشروع", "ميثاق مشروع", "عرض سعر", "مقترح عميل", "اجتماع", "محضر", "دليل تشغيل", "sop", "مشاريعي",
    )
    private val CODE_KEYWORDS = listOf(
        "استوديو الكود", "فحص كود", "اصلح الكود", "راجع الكود", "stack trace", "debug", "refactor", "اكتب كود", "kotlin", "typescript", "sql", "python",
    )
    private val AUTOMATION_KEYWORDS = listOf(
        "اتمته", "أتمتة", "سير عمل", "workflow", "تذكير دوري", "جدول نسخه", "تدقيق دوري", "مهام مجدوله",
    )
    private val DASHBOARD_KEYWORDS = listOf(
        "لوحه القياده", "لوحه تنفيذيه", "ملخص تنفيذي", "احصائيات النظام", "dashboard", "kpi", "مؤشرات النظام",
    )
    private val SECURITY_KEYWORDS = listOf(
        "فحص امني", "امان النظام", "جاهزيه الامان", "تقرير الامان", "security audit", "ثغره", "صلاحيات النظام",
    )

    fun detectTool(command: String): Phase2Router.RouteMatch? {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            SECURITY_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> Phase2Router.RouteMatch(
                toolName = "security_audit",
                titleAr = "فحص مركز الأمان والجاهزية",
                agentRoleKey = "analyst",
                serviceId = ServiceGate.FIREBASE_SERVICES,
                requiresAi = false,
            )
            DASHBOARD_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> Phase2Router.RouteMatch(
                toolName = "executive_dashboard",
                titleAr = "حساب مؤشرات لوحة القيادة التنفيذية",
                agentRoleKey = "analyst",
                serviceId = ServiceGate.LAMMA_BRAIN,
                requiresAi = false,
            )
            AUTOMATION_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> Phase2Router.RouteMatch(
                toolName = "automations_hub",
                titleAr = "تشغيل أو جدولة أتمتة خلفية عبر WorkManager",
                agentRoleKey = "orchestrator",
                serviceId = ServiceGate.BACKGROUND_TASKS,
                requiresAi = false,
            )
            CODE_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> Phase2Router.RouteMatch(
                toolName = "code_studio",
                titleAr = "استوديو الكود والفحص الأمني المحلي",
                agentRoleKey = "developer",
                serviceId = ServiceGate.APK_BUILDER,
                requiresAi = true,
            )
            BUSINESS_KEYWORDS.any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> Phase2Router.RouteMatch(
                toolName = "business_hub",
                titleAr = "إدارة الأعمال والمشاريع والتخطيط التنفيذي",
                agentRoleKey = "orchestrator",
                serviceId = ServiceGate.MAIN_AI,
                requiresAi = true,
            )
            else -> null
        }
    }

    fun inferBusinessMode(command: String): BusinessToolMode {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            listOf("عرض سعر", "مقترح", "عميل").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                BusinessToolMode.CLIENT_PROPOSAL
            listOf("اجتماع", "محضر").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                BusinessToolMode.MEETING_MINUTES
            listOf("kpi", "مؤشر", "موشر").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                BusinessToolMode.KPI_FRAMEWORK
            listOf("تشغيل", "sop", "دليل").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                BusinessToolMode.OPERATIONS_SOP
            else -> BusinessToolMode.PROJECT_PLAN
        }
    }

    fun inferCodeMode(command: String): CodeStudioMode {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return when {
            listOf("فحص امني", "ثغره", "security").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                CodeStudioMode.SECURITY_AUDIT
            listOf("خطا", "stack", "debug", "اصلح", "عطل").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                CodeStudioMode.DEBUG
            listOf("اشرح", "شرح", "explain").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                CodeStudioMode.EXPLAIN
            listOf("حسن", "نظم", "refactor").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } ->
                CodeStudioMode.REFACTOR
            else -> CodeStudioMode.GENERATE
        }
    }
}
