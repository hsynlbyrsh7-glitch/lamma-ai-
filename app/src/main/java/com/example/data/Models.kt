package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DialectMode(val labelAr: String, val badgeAr: String, val promptDirective: String) {
    LIBYAN(
        labelAr = "اللهجة الليبية",
        badgeAr = "ليبي",
        promptDirective = """
            تحدّث بأسلوب ليبي راقٍ، طبيعي، ودافئ ومفهوم لجميع الليبيين (استخدم تعبيرات ليبية خفيفة وطبيعية مثل: أهلين، شن الجو، باهي، تمام، تفضل، توّا، كيف نقدر نساعدك، ماشي الحال — بدون مبالغة أو تصنّع).
            افهم كل المصطلحات الليبية اليومية بدقة (الشرقية والغربية والجنوبية) وقدّم حلولاً واضحة وعملية.
        """.trimIndent(),
    ),
    BALANCED(
        labelAr = "عربي متوازن",
        badgeAr = "متوازن",
        promptDirective = """
            تحدّث بعربية واضحة وودودة تمزج بين الفصحى البسيطة وروح اللهجة الليبية عند الحاجة.
            افهم الرسائل المكتوبة باللهجة الليبية أو الفصحى وأجب بوضوح واحترافية.
        """.trimIndent(),
    ),
    MODERN_STANDARD(
        labelAr = "العربية الفصحى",
        badgeAr = "فصحى",
        promptDirective = """
            تحدّث باللغة العربية الفصحى السليمة والحديثة بأسلوب أنيق وواضح ومرتب.
            افهم أيضاً الرسائل المكتوبة باللهجة الليبية بالكامل دون طلب إعادة صياغتها.
        """.trimIndent(),
    );

    companion object {
        fun fromRaw(raw: String?): DialectMode =
            entries.firstOrNull { it.name == raw } ?: LIBYAN
    }
}

enum class LammaAgent(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val starterPromptAr: String,
    val systemRole: String,
    val isCoreTeamRole: Boolean = false,
) {
    ASSISTANT(
        id = "assistant",
        titleAr = "مساعد ذكي",
        subtitleAr = "يفهم العربية واللهجة الليبية بذكاء طبيعي",
        starterPromptAr = "أهلين! شن تقدر تديرلي اليوم؟",
        systemRole = "أنت المساعد الذكي الرئيسي في LAMMA AI. تساعد المستخدم في أسئلته اليومية، التخطيط، الكتابة، الحلول العملية، وتنفيذ الأوامر المركبة.",
    ),
    ORCHESTRATOR(
        id = "orchestrator",
        titleAr = "المدير الرئيسي",
        subtitleAr = "Orchestrator — توزيع المهام ودمج نتائج الفريق",
        starterPromptAr = "خطط لمشروع متجر إلكتروني في ليبيا ووزّع المهام على الفريق",
        systemRole = "أنت المدير الرئيسي (Orchestrator) لفريق وكلاء LAMMA AI. تحلل الهدف، توزّع المهام على الوكلاء المتخصصين بترتيب منطقي، وتدمج مخرجاتهم في خطة تنفيذية نهائية متكاملة.",
        isCoreTeamRole = true,
    ),
    RESEARCH(
        id = "research",
        titleAr = "وكيل البحث",
        subtitleAr = "Research — تلخيص المعرفة والمقارنات المنظمة",
        starterPromptAr = "اشرحلي الفرق بين الذكاء الاصطناعي التوليدي والوكلاء الأذكياء",
        systemRole = "أنت وكيل البحث المعرفي في LAMMA AI. تقدّم شروحات موثوقة ومنظمة، تلخص المفاهيم والصفحات بنقاط واضحة، وتقارن الخيارات بموضوعية دون اختلاق مصادر غير موجودة.",
        isCoreTeamRole = true,
    ),
    DEVELOPER(
        id = "developer",
        titleAr = "وكيل التطوير",
        subtitleAr = "Developer — البرمجة ومراجعة الأكواد وهندسة التطبيقات",
        starterPromptAr = "ساعدني نصمم هيكل تطبيق أندرويد بـ Jetpack Compose",
        systemRole = "أنت مهندس البرمجيات وتطوير التطبيقات في LAMMA AI. تساعد في تصميم التطبيقات، كتابة كود نظيف (Kotlin/Compose/Python/Web)، واكتشاف الأخطاء الأمنية والمنطقية واقتراح الإصلاحات.",
        isCoreTeamRole = true,
    ),
    DESIGNER(
        id = "designer",
        titleAr = "وكيل التصميم",
        subtitleAr = "Designer — واجهات المستخدم والهوية البصرية",
        starterPromptAr = "اقترح لي تجربة مستخدم عصرية لتطبيق توصيل بلهجة ليبية",
        systemRole = "أنت وكيل التصميم (UX/UI) في LAMMA AI. تصمم تدفقات الشاشات، الهوية البصرية، الألوان، التباين، سهولة الوصول، وتوجيهات Jetpack Compose Material 3.",
        isCoreTeamRole = true,
    ),
    MARKETING(
        id = "marketing",
        titleAr = "وكيل التسويق",
        subtitleAr = "Marketing — الحملات والنصوص الإعلانية والجمهور",
        starterPromptAr = "ضع خطة تسويق لمدة 14 يوماً لمنتج رقمي في السوق الليبي",
        systemRole = "أنت وكيل التسويق في LAMMA AI. تبني استراتيجيات النمو، تحديد الجمهور المستهدف، صياغة العروض، وكتابة منشورات جذابة تناسب المنصات المختلفة.",
        isCoreTeamRole = true,
    ),
    VIDEO(
        id = "video",
        titleAr = "وكيل الفيديو",
        subtitleAr = "Video — السيناريو والستوري بورد وأوصاف المشاهد",
        starterPromptAr = "اكتب سيناريو ريلز مدته 45 ثانية للتعريف بتطبيق جديد",
        systemRole = "أنت وكيل الفيديو والإخراج في LAMMA AI. تعدّ سيناريوهات Reels/YouTube/TikTok، تقسم المشاهد (Storyboard)، وتكتب أوصاف الإضاءة والكاميرا والتعليق الصوتي.",
        isCoreTeamRole = true,
    ),
    ANALYST(
        id = "analyst",
        titleAr = "محلل البيانات",
        subtitleAr = "Data Analyst — مؤشرات الأداء والمخاطر والقرارات",
        starterPromptAr = "حلل مؤشرات الأداء والمخاطر الأساسية لمشروع تطبيق تعليمي",
        systemRole = "أنت محلل البيانات والمخاطر في LAMMA AI. تفكك الأرقام والفرضيات، تحدد مؤشرات الأداء (KPIs)، تقيّم المخاطر العملية، وتقترح قرارات مدعومة بمنطق واضح.",
        isCoreTeamRole = true,
    ),
    AGENTS(
        id = "agents",
        titleAr = "فريق الوكلاء",
        subtitleAr = "تحليل متكامل من منظور المحلل والمخطط والمنفذ",
        starterPromptAr = "عندي فكرة مشروع في ليبيا، نبي تحليل من فريق الوكلاء",
        systemRole = "أنت منسّق فريق الوكلاء في LAMMA AI. عند الإجابة، قسّم ردك إلى 3 زوايا واضحة: (1) المحلل، (2) المخطط الاستراتيجي، (3) المنفذ العملي بخطوات فورية.",
    ),
    CREATIVE(
        id = "creative",
        titleAr = "إبداع بلا حدود",
        subtitleAr = "صناعة المحتوى والسيناريوهات والأفكار الإبداعية",
        starterPromptAr = "اكتبلي بوست تسويقي جذاب بلهجة ليبية راقية",
        systemRole = "أنت المبدع وصانع المحتوى في LAMMA AI. تصنع نصوصاً إعلانية، أفكار ريلز، منشورات منصات تواصل، وقصصاً جذابة ومبتكرة.",
    );

    companion object {
        val coreTeamRoles: List<LammaAgent> = entries.filter { it.isCoreTeamRole }

        fun fromId(id: String?): LammaAgent =
            entries.firstOrNull { it.id == id } ?: ASSISTANT
    }
}

enum class MemoryCategory(val labelAr: String) {
    PERSONAL("شخصي"),
    WORK("عمل"),
    PREFERENCE("تفضيلات"),
    PROJECT("مشاريع"),
    DECISION("قرارات"),
    TASK_RESULT("نتائج مهام"),
    AGENT_MEMORY("ذاكرة وكلاء"),
    NOTE("ملاحظات");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class ProjectType(val labelAr: String) {
    GENERAL("عام"),
    APK_IMPORT("مشروع مستورد"),
    CONTENT("محتوى"),
    RESEARCH("بحث"),
    AGENT_TEAM("فريق وكلاء");

    companion object {
        fun fromRaw(raw: String?): ProjectType =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class ContentType(val labelAr: String, val hintAr: String) {
    SCRIPT("سيناريو", "اكتب فكرة الفيديو أو موضوع الحلقة..."),
    AD_COPY("نص إعلاني", "صف المنتج والجمهور والعرض..."),
    STORYBOARD("لوحة مشاهد", "اكتب فكرة القصة أو الإعلان لتقسيم المشاهد..."),
    VOICEOVER("تعليق صوتي", "اكتب النص أو موضوع التعليق الصوتي..."),
    IMAGE_PROMPT("وصف صورة", "صف الصورة المطلوبة لنجهز لك Prompt احترافياً..."),
    VIDEO_PROMPT("وصف فيديو", "صف المشهد والحركة والجو المطلوب للفيديو...");

    companion object {
        fun fromRaw(raw: String?): ContentType =
            entries.firstOrNull { it.name == raw } ?: SCRIPT
    }
}

enum class SocialPlatform(
    val labelAr: String,
    val apiStatusAr: String,
    val capabilityNoteAr: String,
) {
    FACEBOOK(
        labelAr = "Facebook",
        apiStatusAr = "يحتاج Meta Graph OAuth",
        capabilityNoteAr = "المشاركة اليدوية جاهزة عبر النظام. النشر التلقائي يتطلب ربط تطبيق Meta ومراجعة الصلاحيات.",
    ),
    INSTAGRAM(
        labelAr = "Instagram",
        apiStatusAr = "يحتاج حساب أعمال + Meta API",
        capabilityNoteAr = "تجهيز الكابشن والمشاركة عبر التطبيق متاحان. الجدولة السحابية تتطلب Meta Business API.",
    ),
    TIKTOK(
        labelAr = "TikTok",
        apiStatusAr = "يحتاج TikTok Content Posting API",
        capabilityNoteAr = "صياغة السيناريو والهاشتاقات والمشاركة اليدوية جاهزة. الرفع التلقائي يحتاج موافقة TikTok.",
    ),
    YOUTUBE(
        labelAr = "YouTube",
        apiStatusAr = "يحتاج YouTube Data API OAuth",
        capabilityNoteAr = "تجهيز العنوان والوصف والمشاركة متاح. رفع الفيديو التلقائي يتطلب OAuth وحصص YouTube API.",
    ),
    TELEGRAM(
        labelAr = "Telegram",
        apiStatusAr = "يحتاج Bot Token على خادم آمن",
        capabilityNoteAr = "المشاركة الفورية متاحة. النشر الآلي للقنوات يتطلب خادماً آمناً لحفظ رمز البوت (لا يُحفظ داخل الهاتف).",
    );

    companion object {
        fun fromRaw(raw: String?): SocialPlatform =
            entries.firstOrNull { it.name == raw } ?: FACEBOOK
    }
}

enum class SocialDraftStatus(val labelAr: String) {
    DRAFT("مسودة"),
    SCHEDULED_LOCAL("مجدول محلياً"),
    SHARED("تمت المشاركة"),
    NEEDS_API("بانتظار API");

    companion object {
        fun fromRaw(raw: String?): SocialDraftStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class TaskKind(val labelAr: String) {
    AI_PLAN("خطة ذكية"),
    AGENT_RUN("تشغيل فريق"),
    CONTENT("محتوى"),
    RESEARCH("بحث"),
    BACKGROUND("مهمة خلفية"),
    OWNER_CMD("أمر صانع");

    companion object {
        fun fromRaw(raw: String?): TaskKind =
            entries.firstOrNull { it.name == raw } ?: BACKGROUND
    }
}

enum class TaskStatus(val labelAr: String) {
    PENDING("بالانتظار"),
    RUNNING("قيد التنفيذ"),
    DONE("مكتمل"),
    FAILED("فشل"),
    CANCELLED("ملغى");

    companion object {
        fun fromRaw(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredDialect: String = DialectMode.LIBYAN.name,
    val voiceEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val dialectMode: DialectMode
        get() = DialectMode.fromRaw(preferredDialect)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "محادثة جديدة",
    val agentId: String = LammaAgent.ASSISTANT.id,
    val dialect: String = DialectMode.LIBYAN.name,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val agent: LammaAgent
        get() = LammaAgent.fromId(agentId)

    val dialectMode: DialectMode
        get() = DialectMode.fromRaw(dialect)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val text: String = "",
    val agentId: String = LammaAgent.ASSISTANT.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val fromUser: Boolean
        get() = role == "user"
}

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = MemoryCategory.NOTE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val categoryEnum: MemoryCategory
        get() = MemoryCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class TeamMemberConfig(
    val roleId: String = LammaAgent.ORCHESTRATOR.id,
    val nameAr: String = "",
    val instructions: String = "",
)

@Keep
@IgnoreExtraProperties
data class AgentTeam(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val members: List<TeamMemberConfig> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ProjectRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val projectType: String = ProjectType.GENERAL.name,
    val status: String = "ACTIVE",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val typeEnum: ProjectType
        get() = ProjectType.fromRaw(projectType)
}

@Keep
@IgnoreExtraProperties
data class ResearchItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val summary: String = "",
    val sourceType: String = "URL_SUMMARY",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContentItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val contentType: String = ContentType.SCRIPT.name,
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val contentTypeEnum: ContentType
        get() = ContentType.fromRaw(contentType)
}

@Keep
@IgnoreExtraProperties
data class SocialDraft(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = SocialPlatform.FACEBOOK.name,
    val title: String = "",
    val caption: String = "",
    val mediaNote: String = "",
    val status: String = SocialDraftStatus.DRAFT.name,
    val scheduledAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val platformEnum: SocialPlatform
        get() = SocialPlatform.fromRaw(platform)

    val statusEnum: SocialDraftStatus
        get() = SocialDraftStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class LammaTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val kind: String = TaskKind.BACKGROUND.name,
    val status: String = TaskStatus.PENDING.name,
    val progress: Long = 0L,
    val resultSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val kindEnum: TaskKind
        get() = TaskKind.fromRaw(kind)

    val statusEnum: TaskStatus
        get() = TaskStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val section: String = "",
    val status: String = "OK",
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

// In-memory AI task planner & multi-agent runtime states
data class PlannedStep(
    val stepTitle: String,
    val toolName: String,
    val argument: String,
    val status: TaskStatus = TaskStatus.PENDING,
    val output: String = "",
    val platformArg: String = "",
    val contentTypeArg: String = "",
    val delayMinutesArg: Long = 10L,
)

data class PlanResult(
    val steps: List<PlannedStep>,
    val errorMessage: String? = null,
)

data class ToolRunOutcome(
    val toolName: String,
    val success: Boolean,
    val output: String,
    val sourceUrl: String = "",
    val isPartial: Boolean = false,
)

data class ActiveAiPlan(
    val goal: String,
    val steps: List<PlannedStep>,
    val running: Boolean = false,
    val finalNote: String = "",
)

data class AgentStepState(
    val roleId: String,
    val nameAr: String,
    val status: TaskStatus = TaskStatus.PENDING,
    val output: String = "",
    val error: String = "",
    val attempts: Int = 0,
    val durationMs: Long = 0L,
)

data class TeamRunState(
    val teamName: String,
    val goal: String,
    val steps: List<AgentStepState> = emptyList(),
    val finalSynthesis: String = "",
    val running: Boolean = false,
    val error: String? = null,
)

enum class OwnerActionType(val labelAr: String) {
    ADVISORY_ONLY("توصية فقط (لا تعديل تلقائي)"),
    RUN_SYSTEM_CHECK("تشغيل فحص شامل للنظام"),
    DISABLE_SERVICE("إيقاف خدمة داخل التطبيق"),
    ENABLE_SERVICE("تفعيل خدمة داخل التطبيق"),
    DISCONNECT_SOCIAL("فصل سجل منصة تواصل"),
    SCHEDULE_REMINDER("جدولة تذكير عبر WorkManager"),
    CANCEL_LATEST_TASK("إلغاء آخر مهمة نشطة");

    companion object {
        fun fromRaw(raw: String?): OwnerActionType =
            entries.firstOrNull { it.name == raw } ?: ADVISORY_ONLY
    }
}

data class OwnerCommandProposal(
    val intentSummary: String,
    val section: String,
    val requiresApproval: Boolean,
    val suggestedAction: String,
    val explanation: String,
    val rawCommand: String,
    val actionType: OwnerActionType = OwnerActionType.ADVISORY_ONLY,
    val targetId: String = "",
)

data class AdminStatus(
    val isOwner: Boolean = false,
    val checked: Boolean = false,
    val error: String? = null,
    val errorCode: String? = null,
    val databaseId: String = "",
    val documentPath: String = "",
    val role: String = "",
    val fromCache: Boolean = false,
    val isRefreshing: Boolean = false,
    val checkedAtLabel: String = "",
    // Temporary read-only server diagnostic fields
    val projectId: String = "",
    val runtimeUid: String = "",
    val fullReadPath: String = "",
    val snapExists: Boolean? = null,
    val fieldCount: Int? = null,
    val fieldNames: List<String> = emptyList(),
    val rawFirebaseError: String? = null,
) {
    fun buildDiagnosticReport(): String = buildString {
        appendLine("projectId=${projectId.ifBlank { "<empty>" }}")
        appendLine("databaseId=${databaseId.ifBlank { "<empty>" }}")
        appendLine("currentUser.uid=${runtimeUid.ifBlank { "<null>" }}")
        appendLine("fullReadPath=${fullReadPath.ifBlank { "<unknown>" }}")
        appendLine("fromCache=$fromCache")
        appendLine("snap.exists()=${snapExists?.toString() ?: "<not_read>"}")
        if (snapExists == true) {
            appendLine("fieldCount=${fieldCount ?: 0}")
            appendLine("fieldNames=${if (fieldNames.isEmpty()) "<none>" else fieldNames.joinToString(", ")}")
        } else {
            appendLine("fieldCount=<n/a>")
            appendLine("fieldNames=<n/a>")
        }
        appendLine("errorCode=${errorCode ?: "<none>"}")
        appendLine("rawFirebaseError=${rawFirebaseError ?: "<none>"}")
        if (checkedAtLabel.isNotBlank()) {
            appendLine("checkedAt=$checkedAtLabel")
        }
    }.trim()
    fun denialMessageAr(): String = when {
        !checked || isRefreshing ->
            "جاري التحقق من صلاحية الصانع في قاعدة بيانات LAMMA AI..."
        !error.isNullOrBlank() -> {
            val codePart = if (!errorCode.isNullOrBlank()) "[$errorCode] " else ""
            val pathPart = documentPath.ifBlank { "admins/{uid}" }
            "تعذر التحقق من وثيقة الصانع ($pathPart): $codePart$error"
        }
        fromCache ->
            "وصلت استجابة من الذاكرة المحلية فقط (Cache) لـ ${documentPath.ifBlank { "admins/{uid}" }}. اضغط إعادة الفحص من الخادم."
        else ->
            "وثيقة الصانع غير موجودة على الخادم في ${documentPath.ifBlank { "admins/{uid}" }} داخل قاعدة ${databaseId.ifBlank { "LAMMA AI" }}."
    }
}

// ---- V2.1 Social Media Connections & Permissions (no passwords/tokens stored) ----
enum class SocialConnectionStatus(val labelAr: String) {
    DISCONNECTED("غير متصل"),
    NEEDS_OAUTH_SETUP("يحتاج إعداد OAuth رسمي"),
    CHECKING("جاري الفحص..."),
    CONNECTED("متصل"),
    ERROR("خطأ اتصال");

    companion object {
        fun fromRaw(raw: String?): SocialConnectionStatus =
            entries.firstOrNull { it.name == raw } ?: DISCONNECTED
    }
}

@Keep
@IgnoreExtraProperties
data class SocialConnectionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = SocialPlatform.FACEBOOK.name,
    val connectionStatus: String = SocialConnectionStatus.DISCONNECTED.name,
    val accountLabel: String = "",
    val requiredPermissions: List<String> = emptyList(),
    val grantedPermissions: List<String> = emptyList(),
    val missingPermissions: List<String> = emptyList(),
    val lastError: String = "",
    val lastCheckedAtLabel: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val platformEnum: SocialPlatform
        get() = SocialPlatform.fromRaw(platform)

    val statusEnum: SocialConnectionStatus
        get() = SocialConnectionStatus.fromRaw(connectionStatus)
}

// ---- V2.1 Service Control Center ----
enum class ServiceRuntimeState(val labelAr: String) {
    WORKING("يعمل"),
    STOPPED("متوقف"),
    NEEDS_SETUP("يحتاج إعداداً"),
    TEST_FAILED("فشل الاختبار"),
    UNAVAILABLE("غير متاح");

    companion object {
        fun fromRaw(raw: String?): ServiceRuntimeState =
            entries.firstOrNull { it.name == raw } ?: NEEDS_SETUP
    }
}

enum class ServiceTestState(val labelAr: String) {
    UNTESTED("لم يُختبر"),
    PASSED("نجح"),
    FAILED("فشل"),
    SKIPPED("متخطى");

    companion object {
        fun fromRaw(raw: String?): ServiceTestState =
            entries.firstOrNull { it.name == raw } ?: UNTESTED
    }
}

@Keep
@IgnoreExtraProperties
data class ServiceControlRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val serviceId: String = "",
    val serviceNameAr: String = "",
    val enabled: Boolean = true,
    val runtimeState: String = ServiceRuntimeState.NEEDS_SETUP.name,
    val connectionState: String = "",
    val permissionState: String = "",
    val testState: String = ServiceTestState.UNTESTED.name,
    val lastCheckedAtLabel: String = "",
    val lastError: String = "",
    val reasonNotActive: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val runtimeStateEnum: ServiceRuntimeState
        get() = ServiceRuntimeState.fromRaw(runtimeState)

    val testStateEnum: ServiceTestState
        get() = ServiceTestState.fromRaw(testState)
}

// ---- V2.1 Deterministic Task Performance Reports ----
enum class TaskReportType(val labelAr: String) {
    RESEARCH("بحث"),
    SOCIAL_POST("منشور تواصل"),
    PROJECT("مشروع"),
    AGENT_TEAM("فريق وكلاء"),
    FILE_ANALYSIS("تحليل ملف"),
    COMMAND("أمر ذكي"),
    ADMIN("إدارة"),
    OTHER("أخرى");

    companion object {
        fun fromRaw(raw: String?): TaskReportType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ReportGrade(val labelAr: String) {
    EXCELLENT("ممتاز"),
    VERY_GOOD("جيد جداً"),
    GOOD("جيد"),
    NEEDS_IMPROVEMENT("يحتاج تحسين"),
    FAILED("فاشل");

    companion object {
        fun fromRaw(raw: String?): ReportGrade =
            entries.firstOrNull { it.name == raw } ?: NEEDS_IMPROVEMENT
    }
}

enum class ReportOutcomeStatus(val labelAr: String) {
    DONE("مكتمل"),
    PARTIAL("مكتمل جزئياً"),
    FAILED("فشل"),
    CANCELLED("ملغى");

    companion object {
        fun fromRaw(raw: String?): ReportOutcomeStatus =
            entries.firstOrNull { it.name == raw } ?: FAILED
    }
}

@Keep
@IgnoreExtraProperties
data class TaskReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskName: String = "",
    val taskType: String = TaskReportType.OTHER.name,
    val section: String = "SYSTEM",
    val agentId: String = LammaAgent.ASSISTANT.id,
    val durationMs: Long = 0L,
    val status: String = ReportOutcomeStatus.DONE.name,
    val qualityScore: Long = 0L,
    val accuracyScore: Long = -1L,
    val completionScore: Long = 0L,
    val finalGrade: String = ReportGrade.GOOD.name,
    val errorsText: String = "",
    val sourcesText: String = "",
    val toolsUsedText: String = "",
    val completedWork: String = "",
    val incompleteWork: String = "",
    val suggestions: String = "",
    val dateLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val taskTypeEnum: TaskReportType
        get() = TaskReportType.fromRaw(taskType)

    val statusEnum: ReportOutcomeStatus
        get() = ReportOutcomeStatus.fromRaw(status)

    val gradeEnum: ReportGrade
        get() = ReportGrade.fromRaw(finalGrade)

    val isAccuracyEvaluable: Boolean
        get() = accuracyScore >= 0L
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
