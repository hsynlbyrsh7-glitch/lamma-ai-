package com.example.data

enum class BusinessToolMode(val labelAr: String, val descriptionAr: String) {
    PROJECT_PLAN("خطة مشروع", "تحويل فكرة إلى ميثاق مشروع، مراحل تنفيذ، مهام، ومخاطر"),
    CLIENT_PROPOSAL("عرض سعر / مقترح", "صياغة عرض احترافي للعميل بالنطاق والمخرجات والشروط"),
    MEETING_MINUTES("تحليل اجتماع", "تحويل ملاحظات الاجتماع إلى قرارات ومهام بمسؤوليات واضحة"),
    KPI_FRAMEWORK("مؤشرات أداء KPI", "تصميم أهداف ومؤشرات قياس واقعية دون أرقام مختلقة"),
    OPERATIONS_SOP("دليل تشغيل SOP", "خطوات عمل قياسية قابلة للتكرار للفريق أو المتجر"),
}

enum class CodeStudioMode(val labelAr: String, val descriptionAr: String) {
    GENERATE("توليد كود", "كتابة دالة أو مكون نظيف وآمن وجاهز للاستخدام"),
    EXPLAIN("شرح الكود", "شرح تفصيلي للبنية والمنطق والنقاط الحساسة"),
    DEBUG("تشخيص خطأ", "تحليل Stack Trace أو عطل واقتراح سبب جذري وإصلاح"),
    REFACTOR("تحسين وتنظيم", "رفع قابلية القراءة والأداء وتقليل التعقيد"),
    SECURITY_AUDIT("فحص أمني", "مراجعة ثغرات المفاتيح والمدخلات والصلاحيات"),
}

enum class CodeLanguage(val labelAr: String, val fence: String) {
    KOTLIN("Kotlin / Compose", "kotlin"),
    TYPESCRIPT("TypeScript", "typescript"),
    PYTHON("Python", "python"),
    SQL("SQL", "sql"),
    XML("XML / Manifest", "xml"),
    BASH("Bash", "bash"),
}

enum class FindingSeverity(val labelAr: String) {
    HIGH("عالي"),
    MEDIUM("متوسط"),
    LOW("منخفض"),
}

data class CodeSecurityFinding(
    val severity: FindingSeverity,
    val ruleTitleAr: String,
    val detailAr: String,
    val lineNumber: Int,
)

data class SocialComplianceReport(
    val platformName: String,
    val charCount: Int,
    val maxChars: Int,
    val withinLimit: Boolean,
    val hashtagCount: Int,
    val hasCta: Boolean,
    val warningsAr: List<String>,
)

data class ExecutiveMetricsSnapshot(
    val totalProjects: Int,
    val activeProjects: Int,
    val reviewedProjects: Int,
    val archivedProjects: Int,
    val totalTasks: Int,
    val completedTasks: Int,
    val runningTasks: Int,
    val pendingTasks: Int,
    val failedTasks: Int,
    val taskCompletionPercent: Int?,
    val memoryCount: Int,
    val memoryByCategory: Map<MemoryCategory, Int>,
    val researchCount: Int,
    val contentCount: Int,
    val socialDraftCount: Int,
    val draftsByPlatform: Map<SocialPlatform, Int>,
    val reportsCount: Int,
    val averageReportQuality: Int?,
    val workingServices: Int,
    val totalServices: Int,
    val aiPrimaryRequests: Int,
    val aiPrimarySuccesses: Int,
    val aiPrimaryFailures: Int,
    val aiPrimaryAvgLatencyMs: Long,
    val aiFallbackSuccesses: Int,
)

enum class SecurityCheckStatus(val labelAr: String) {
    PASS("سليم"),
    WARN("تنبيه"),
    BLOCKED("خارجي/يتطلب إعداد"),
}

data class SecurityCheckItem(
    val id: String,
    val titleAr: String,
    val status: SecurityCheckStatus,
    val detailAr: String,
)

data class Phase3To9UiState(
    val isBusinessBusy: Boolean = false,
    val businessMode: BusinessToolMode = BusinessToolMode.PROJECT_PLAN,
    val businessOutput: String = "",
    val isCodeBusy: Boolean = false,
    val codeMode: CodeStudioMode = CodeStudioMode.GENERATE,
    val codeLanguage: CodeLanguage = CodeLanguage.KOTLIN,
    val codeOutput: String = "",
    val localCodeFindings: List<CodeSecurityFinding> = emptyList(),
    val securityScanFindings: List<CodeSecurityFinding> = emptyList(),
)
