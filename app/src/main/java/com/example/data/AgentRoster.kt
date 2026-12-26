package com.example.data

/**
 * Full 9-role specialist roster for LAMMA AI.
 *
 * Every role maps cleanly onto an existing Firestore-validated `agentId`
 * (matching deployed `firestore.rules` allow-list) while giving the
 * Orchestrator and UniversalTaskEngine 9 distinct operational personas.
 */
data class AgentRoleProfile(
    val roleKey: String,
    val firestoreAgent: LammaAgent,
    val titleAr: String,
    val subtitleAr: String,
    val capabilitiesAr: String,
    val instructionsAr: String,
    val defaultServiceId: String,
)

object AgentRoster {
    val nineRoles: List<AgentRoleProfile> = listOf(
        AgentRoleProfile(
            roleKey = "orchestrator",
            firestoreAgent = LammaAgent.ORCHESTRATOR,
            titleAr = "المدير الرئيسي (Orchestrator)",
            subtitleAr = "تحليل الأوامر، التخطيط، التوزيع، والدمج النهائي",
            capabilitiesAr = "تخطيط • توزيع المهام • التحقق من النتائج",
            instructionsAr = "حلل الهدف، وزّع الخطوات بترتيب منطقي بين الوكلاء، وادمج المخرجات في قرار تنفيذي واضح.",
            defaultServiceId = ServiceGate.AGENT_TEAM,
        ),
        AgentRoleProfile(
            roleKey = "research",
            firestoreAgent = LammaAgent.RESEARCH,
            titleAr = "وكيل البحث",
            subtitleAr = "تحليل الروابط، جمع المعلومات، والمقارنات الموضوعية",
            capabilitiesAr = "قراءة HTTPS • تلخيص • مقارنة مصادر",
            instructionsAr = "لخّص الحقائق والمقارنات دون اختلاق روابط أو مصادر غير متاحة فعلياً.",
            defaultServiceId = ServiceGate.RESEARCH_WEB,
        ),
        AgentRoleProfile(
            roleKey = "developer",
            firestoreAgent = LammaAgent.DEVELOPER,
            titleAr = "وكيل البرمجة",
            subtitleAr = "هندسة Android/Kotlin، مراجعة ZIP، واكتشاف الأخطاء",
            capabilitiesAr = "Kotlin/Compose • فحص أمان • مراجعة معمارية",
            instructionsAr = "قدّم حلولاً برمجية دقيقة وآمنة ومناسبة لمعمارية المشروع دون مفاتيح سرية داخل التطبيق.",
            defaultServiceId = ServiceGate.APK_BUILDER,
        ),
        AgentRoleProfile(
            roleKey = "content",
            firestoreAgent = LammaAgent.CREATIVE,
            titleAr = "وكيل المحتوى",
            subtitleAr = "كتابة المقالات، النصوص الإبداعية، والقصص الاحترافية",
            capabilitiesAr = "كتابة عربية وليبية • إعادة صياغة • أفكار",
            instructionsAr = "أنتج نصوصاً جذابة ومرتبة ومناسبة للجمهور المستهدف واللهجة المختارة.",
            defaultServiceId = ServiceGate.CONTENT_STUDIO,
        ),
        AgentRoleProfile(
            roleKey = "designer",
            firestoreAgent = LammaAgent.DESIGNER,
            titleAr = "وكيل التصميم",
            subtitleAr = "تجربة المستخدم، الهوية البصرية، وأوصاف الصور",
            capabilitiesAr = "UX/UI • Material 3 • Prompts بصرية",
            instructionsAr = "اقترح تصميمات وتجارب مستخدم واضحة عالية التباين مع أوصاف بصرية دقيقة.",
            defaultServiceId = ServiceGate.CONTENT_STUDIO,
        ),
        AgentRoleProfile(
            roleKey = "video",
            firestoreAgent = LammaAgent.VIDEO,
            titleAr = "وكيل الفيديو",
            subtitleAr = "السيناريوهات، لوحات المشاهد (Storyboard)، والتعليق الصوتي",
            capabilitiesAr = "سيناريو • Storyboard • تعليق صوتي TTS",
            instructionsAr = "قسّم الفيديو إلى مشاهد زمنية مع توجيهات الكاميرا والصوت والنص على الشاشة.",
            defaultServiceId = ServiceGate.CONTENT_STUDIO,
        ),
        AgentRoleProfile(
            roleKey = "marketing",
            firestoreAgent = LammaAgent.MARKETING,
            titleAr = "وكيل التسويق",
            subtitleAr = "استراتيجيات النمو، الحملات الإعلانية، وصياغة العروض",
            capabilitiesAr = "خطط تسويق • إعلانات • استهداف الجمهور",
            instructionsAr = "ركّز على القيمة التنافسية، العرض الواضح، والدعوة العملية لاتخاذ إجراء (CTA).",
            defaultServiceId = ServiceGate.CONTENT_STUDIO,
        ),
        AgentRoleProfile(
            roleKey = "social_manager",
            firestoreAgent = LammaAgent.MARKETING,
            titleAr = "وكيل إدارة المنصات",
            subtitleAr = "تجهيز وجدولة محتوى Facebook • Instagram • TikTok • YouTube • Telegram • X",
            capabilitiesAr = "مسودات • تكييف لكل منصة • فحص OAuth",
            instructionsAr = "كيّف النص لكل منصة وفق حدود الأحرف والهاشتاقات ولا تدّعِ النشر التلقائي بدون OAuth رسمي.",
            defaultServiceId = ServiceGate.SOCIAL_MEDIA,
        ),
        AgentRoleProfile(
            roleKey = "analyst",
            firestoreAgent = LammaAgent.ANALYST,
            titleAr = "وكيل التحليل والتقارير",
            subtitleAr = "مؤشرات الأداء (KPIs)، تقييم المخاطر، والتحقق من النتائج",
            capabilitiesAr = "تقارير حتمية • مخاطر • مراجعة دقة",
            instructionsAr = "اربط التقييم بالنتائج الموثقة فعلياً، وحدد النواقص والخطوات التالية بوضوح.",
            defaultServiceId = ServiceGate.AGENT_TEAM,
        ),
    )

    fun resolve(roleIdOrKey: String): AgentRoleProfile {
        val key = roleIdOrKey.trim().lowercase()
        return nineRoles.firstOrNull { it.roleKey == key }
            ?: nineRoles.firstOrNull { it.firestoreAgent.id == key }
            ?: nineRoles.first()
    }

    fun asCoreTeamMembers(): List<TeamMemberConfig> = nineRoles.map { role ->
        TeamMemberConfig(
            roleId = role.roleKey,
            nameAr = role.titleAr,
            instructions = role.instructionsAr,
        )
    }
}
