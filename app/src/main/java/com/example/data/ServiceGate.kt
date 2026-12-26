package com.example.data

/**
 * Result of checking whether a platform service operation is permitted to execute.
 */
data class ServiceGateDecision(
    val allowed: Boolean,
    val serviceId: String,
    val blockedByServiceId: String? = null,
    val reasonAr: String = "",
)

/**
 * Pure Kotlin enforcement layer for the 11 services managed in OWNER BRAIN -> Service Control Center.
 *
 * Guarantees:
 * - Core cloud/auth services (`firebase_services`, `auth_services`) cannot be disabled by client toggles.
 * - Any explicitly stopped service blocks execution of its operations cleanly with an Arabic explanation.
 * - Stopping `ai_services` blocks all AI-powered operations while leaving non-AI local actions and
 *   Service Control Center controls usable so the owner can always re-enable it.
 */
object ServiceGate {
    const val MAIN_AI = "main_ai"
    const val AGENT_TEAM = "agent_team"
    const val LAMMA_BRAIN = "lamma_brain"
    const val RESEARCH_WEB = "research_web"
    const val CONTENT_STUDIO = "content_studio"
    const val SOCIAL_MEDIA = "social_media"
    const val APK_BUILDER = "apk_builder"
    const val BACKGROUND_TASKS = "background_tasks"
    const val FIREBASE_SERVICES = "firebase_services"
    const val AUTH_SERVICES = "auth_services"
    const val AI_SERVICES = "ai_services"

    val ALL_SERVICE_IDS: List<String> = listOf(
        MAIN_AI,
        AGENT_TEAM,
        LAMMA_BRAIN,
        RESEARCH_WEB,
        CONTENT_STUDIO,
        SOCIAL_MEDIA,
        APK_BUILDER,
        BACKGROUND_TASKS,
        FIREBASE_SERVICES,
        AUTH_SERVICES,
        AI_SERVICES,
    )

    val PROTECTED_SERVICE_IDS: Set<String> = setOf(
        FIREBASE_SERVICES,
        AUTH_SERVICES,
    )

    val AI_DEPENDENT_SERVICE_IDS: Set<String> = setOf(
        MAIN_AI,
        AGENT_TEAM,
        RESEARCH_WEB,
        CONTENT_STUDIO,
        SOCIAL_MEDIA,
        APK_BUILDER,
    )

    private val SERVICE_NAMES_AR: Map<String, String> = mapOf(
        MAIN_AI to "العقل الرئيسي AI",
        AGENT_TEAM to "فريق الوكلاء",
        LAMMA_BRAIN to "الذاكرة LAMMA_BRAIN",
        RESEARCH_WEB to "البحث والإنترنت",
        CONTENT_STUDIO to "استوديو المحتوى",
        SOCIAL_MEDIA to "منصات التواصل",
        APK_BUILDER to "بناء التطبيقات (ZIP)",
        BACKGROUND_TASKS to "المهام في الخلفية",
        FIREBASE_SERVICES to "خدمات Firebase",
        AUTH_SERVICES to "خدمات تسجيل الدخول",
        AI_SERVICES to "خدمات الذكاء الاصطناعي (Gemini)",
    )

    fun serviceNameAr(serviceId: String): String =
        SERVICE_NAMES_AR[serviceId] ?: serviceId

    fun isProtectedService(serviceId: String): Boolean =
        serviceId in PROTECTED_SERVICE_IDS

    fun canToggle(serviceId: String, targetEnabled: Boolean): Boolean =
        targetEnabled || !isProtectedService(serviceId)

    fun isServiceEnabled(
        serviceId: String,
        controls: Map<String, ServiceControlRecord>,
    ): Boolean {
        if (isProtectedService(serviceId)) return true
        return controls[serviceId]?.enabled ?: true
    }

    fun isServiceEnabled(
        serviceId: String,
        controls: List<ServiceControlRecord>,
    ): Boolean {
        if (isProtectedService(serviceId)) return true
        return controls.firstOrNull { it.serviceId == serviceId }?.enabled ?: true
    }

    fun checkExecution(
        serviceId: String,
        controls: Map<String, ServiceControlRecord>,
        requiresAi: Boolean = false,
    ): ServiceGateDecision {
        if (!isServiceEnabled(serviceId, controls)) {
            return ServiceGateDecision(
                allowed = false,
                serviceId = serviceId,
                blockedByServiceId = serviceId,
                reasonAr = "تم إيقاف خدمة «${serviceNameAr(serviceId)}» من مركز الصلاحيات والتحكم. أعد تشغيلها للمتابعة.",
            )
        }
        if (requiresAi && serviceId != AI_SERVICES && !isServiceEnabled(AI_SERVICES, controls)) {
            return ServiceGateDecision(
                allowed = false,
                serviceId = serviceId,
                blockedByServiceId = AI_SERVICES,
                reasonAr = "تم إيقاف «${serviceNameAr(AI_SERVICES)}» من مركز الصلاحيات والتحكم؛ هذه العملية متوقفة مؤقتاً حتى إعادة تشغيلها.",
            )
        }
        return ServiceGateDecision(allowed = true, serviceId = serviceId)
    }

    fun bannerWarningFor(
        activeServiceId: String?,
        controls: List<ServiceControlRecord>,
    ): String? {
        if (activeServiceId == null) return null
        val map = controls.associateBy { it.serviceId }
        val decision = checkExecution(
            serviceId = activeServiceId,
            controls = map,
            requiresAi = activeServiceId in AI_DEPENDENT_SERVICE_IDS,
        )
        return if (decision.allowed) null else decision.reasonAr
    }

    fun effectiveStatusNote(
        serviceId: String,
        controls: Map<String, ServiceControlRecord>,
    ): String? {
        if (!isServiceEnabled(serviceId, controls)) {
            return "متوقفة بقرار المالك — جميع عمليات هذا القسم ممنوعة حالياً."
        }
        if (serviceId in AI_DEPENDENT_SERVICE_IDS && !isServiceEnabled(AI_SERVICES, controls)) {
            return "العمليات الذكية متوقفة مؤقتاً لأن «${serviceNameAr(AI_SERVICES)}» مغلقة."
        }
        return null
    }
}
