package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

enum class ExecutionFeasibility(val labelAr: String) {
    EXECUTABLE_NOW("قابل للتنفيذ الآن"),
    BLOCKED_BY_SERVICE("موقوف من التحكم"),
    REQUIRES_EXTERNAL_APPROVAL("يحتاج صلاحية/خدمة خارجية"),
}

data class UniversalStepSpec(
    val id: String,
    val titleAr: String,
    val agentRoleKey: String,
    val toolName: String,
    val argument: String,
    val serviceId: String,
    val requiresAi: Boolean = false,
    val feasibility: ExecutionFeasibility = ExecutionFeasibility.EXECUTABLE_NOW,
    val externalRequirementAr: String = "",
    val maxRetries: Int = 1,
    val delayMinutes: Long = 10L,
    val platformHint: String = "",
    val contentTypeHint: String = "",
)

data class UniversalStepResult(
    val spec: UniversalStepSpec,
    val status: TaskStatus = TaskStatus.PENDING,
    val attempts: Int = 0,
    val durationMs: Long = 0L,
    val output: String = "",
    val error: String = "",
)

data class UniversalExecutionState(
    val command: String = "",
    val intentSummary: String = "",
    val stageIndex: Int = 0,
    val stageLabelAr: String = "",
    val running: Boolean = false,
    val steps: List<UniversalStepResult> = emptyList(),
    val verificationSummary: String = "",
    val finalReportAr: String = "",
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val blockedCount: Int = 0,
    val externalCount: Int = 0,
    val totalDurationMs: Long = 0L,
)

/**
 * Callback interface executed by UniversalTaskEngine so both real ViewModels
 * and pure JVM unit tests can drive the full 10-stage pipeline deterministically.
 */
interface UniversalTaskExecutor {
    suspend fun executeStep(step: UniversalStepSpec, contextNote: String): ToolRunOutcome
}

/**
 * 10-Stage Universal Task Execution Engine for LAMMA AI & OWNER BRAIN:
 * 1. Understand command
 * 2. Analyze feasibility (now vs stopped vs external service)
 * 3. Decompose into ordered steps
 * 4. Select specialist agents from the 9-role roster
 * 5. Identify required tools & services (checked via ServiceGate)
 * 6. Execute available steps
 * 7. Track live progress
 * 8. Retry transient failures safely (bounded)
 * 9. Verify actual results
 * 10. Produce honest Arabic final report
 */
object UniversalTaskEngine {
    private val URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

    private val EXTERNAL_KEYWORDS = mapOf(
        "نشر تلقائي" to "يتطلب تهيئة OAuth الرسمي لكل منصة وخادم خلفي لحفظ الرموز.",
        "auto post" to "يتطلب تهيئة OAuth الرسمي لكل منصة وخادم خلفي لحفظ الرموز.",
        "بناء apk" to "يتطلب خادم CI/CD خارجي (Gradle/JDK)؛ التطبيق يفحص ملفات ZIP فقط.",
        "firebase storage" to "يتطلب تفعيل خطة Firebase Blaze المدفوعة بموافقة المالك.",
        "cloud function" to "يتطلب تفعيل خطة Firebase Blaze المدفوعة ونشر دوال خادم.",
        "توليد فيديو" to "يتطلب خدمة توليد فيديو خارجية مدفوعة بموافقة المالك.",
        "توليد صورة" to "توليد الصور السحابي (Imagen/Nano Banana) يتطلب خطة Firebase Blaze بموافقة المالك.",
        "حذف كل" to "عملية حذف حساسة — تتطلب تأكيداً صريحاً ومباشراً من المالك.",
        "تغيير صلاحيات المالك" to "محظور على الوكلاء — تعديل مستند /admins/{uid} يتم يدوياً من Console فقط.",
        "نشر قواعد" to "نشر firestore.rules يتطلب موافقة صريحة من المالك.",
    )

    fun extractFirstUrl(text: String): String? =
        URL_REGEX.find(text)?.value?.trimEnd('.', ',', ')', '»', '،')

    fun detectExternalRequirement(command: String): String? {
        val norm = SmartMemoryEngine.normalizeArabic(command)
        return EXTERNAL_KEYWORDS.entries.firstOrNull { (k, _) ->
            norm.contains(SmartMemoryEngine.normalizeArabic(k))
        }?.value
    }

    /**
     * Classifies feasibility honestly against both external dependencies and ServiceGate.
     */
    fun classifyFeasibility(
        serviceId: String,
        requiresAi: Boolean,
        controls: Map<String, ServiceControlRecord>,
        externalRequirement: String = "",
    ): Pair<ExecutionFeasibility, String> {
        if (externalRequirement.isNotBlank()) {
            return ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL to externalRequirement
        }
        val gate = ServiceGate.checkExecution(serviceId, controls, requiresAi = requiresAi)
        return if (gate.allowed) {
            ExecutionFeasibility.EXECUTABLE_NOW to ""
        } else {
            ExecutionFeasibility.BLOCKED_BY_SERVICE to gate.reasonAr
        }
    }

    /**
     * Converts either AI-planned steps or raw Arabic/Libyan owner command into
     * an ordered, feasibility-checked list of UniversalStepSpec items.
     */
    fun buildSpecsFromCommand(
        command: String,
        controls: Map<String, ServiceControlRecord>,
        aiPlannedSteps: List<PlannedStep> = emptyList(),
    ): List<UniversalStepSpec> {
        val specs = mutableListOf<UniversalStepSpec>()
        val externalNote = detectExternalRequirement(command).orEmpty()
        val norm = SmartMemoryEngine.normalizeArabic(command)

        // 1. Always check relevant memory if the command asks about history/projects/preferences
        val needsMemory = aiPlannedSteps.any { it.toolName == "search_memory" } ||
            listOf("ذاكر", "تتذكر", "مشروع", "مشاريع", "تفضيل", "سابق").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) }
        if (needsMemory) {
            val (feas, note) = classifyFeasibility(ServiceGate.LAMMA_BRAIN, requiresAi = false, controls = controls)
            specs.add(
                UniversalStepSpec(
                    id = "step_mem_search",
                    titleAr = "استرجاع السياق ذي الصلة من LAMMA_BRAIN",
                    agentRoleKey = "research",
                    toolName = "search_memory",
                    argument = command,
                    serviceId = ServiceGate.LAMMA_BRAIN,
                    feasibility = feas,
                    externalRequirementAr = note,
                )
            )
        }

        // 2. Map AI-planned tool steps first when available
        aiPlannedSteps.filter { it.toolName != "direct_answer" && it.toolName != "search_memory" }.forEachIndexed { idx, p ->
            val (serviceId, roleKey, reqAi) = when (p.toolName) {
                "save_memory" -> Triple(ServiceGate.LAMMA_BRAIN, "orchestrator", false)
                "fetch_url_summary" -> Triple(ServiceGate.RESEARCH_WEB, "research", true)
                "create_content_item" -> Triple(ServiceGate.CONTENT_STUDIO, "content", true)
                "create_social_draft" -> Triple(ServiceGate.SOCIAL_MEDIA, "social_manager", false)
                "schedule_task" -> Triple(ServiceGate.BACKGROUND_TASKS, "orchestrator", false)
                "create_project", "list_projects" -> Triple(ServiceGate.LAMMA_BRAIN, "developer", false)
                "universal_search", "smart_summary" -> Triple(ServiceGate.RESEARCH_WEB, "research", true)
                "smart_marketing" -> Triple(ServiceGate.CONTENT_STUDIO, "marketing", true)
                "idea_lab" -> Triple(ServiceGate.MAIN_AI, "analyst", true)
                "smart_translate" -> Triple(ServiceGate.MAIN_AI, "content", true)
                "tools_gateway" -> Triple(ServiceGate.MAIN_AI, "analyst", false)
                "agent_workspace" -> Triple(ServiceGate.AGENT_TEAM, "orchestrator", false)
                "business_hub" -> Triple(ServiceGate.MAIN_AI, "orchestrator", true)
                "code_studio" -> Triple(ServiceGate.APK_BUILDER, "developer", true)
                "automations_hub" -> Triple(ServiceGate.BACKGROUND_TASKS, "orchestrator", false)
                "executive_dashboard" -> Triple(ServiceGate.LAMMA_BRAIN, "analyst", false)
                "security_audit" -> Triple(ServiceGate.FIREBASE_SERVICES, "analyst", false)
                else -> Triple(ServiceGate.MAIN_AI, "orchestrator", true)
            }
            val (feas, note) = classifyFeasibility(serviceId, requiresAi = reqAi, controls = controls)
            specs.add(
                UniversalStepSpec(
                    id = "step_ai_$idx",
                    titleAr = p.stepTitle.ifBlank { p.toolName },
                    agentRoleKey = roleKey,
                    toolName = p.toolName,
                    argument = p.argument.ifBlank { command },
                    serviceId = serviceId,
                    requiresAi = reqAi,
                    feasibility = feas,
                    externalRequirementAr = note,
                    delayMinutes = p.delayMinutesArg,
                    platformHint = p.platformArg,
                    contentTypeHint = p.contentTypeArg,
                )
            )
        }

        // 3. Deterministic intent augmentation so commands work even without AI planner output
        val url = extractFirstUrl(command)
        if (url != null && specs.none { it.toolName == "fetch_url_summary" }) {
            val (feas, note) = classifyFeasibility(ServiceGate.RESEARCH_WEB, requiresAi = true, controls = controls)
            specs.add(
                UniversalStepSpec(
                    id = "step_url_fetch",
                    titleAr = "جلب وتلخيص الرابط ($url)",
                    agentRoleKey = "research",
                    toolName = "fetch_url_summary",
                    argument = url,
                    serviceId = ServiceGate.RESEARCH_WEB,
                    requiresAi = true,
                    feasibility = feas,
                    externalRequirementAr = note,
                )
            )
        }

        if (listOf("فحص النظام", "شخص", "اختبر الخدمات", "فحص شامل", "صحه النظام").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } &&
            specs.none { it.toolName == "run_system_check" }
        ) {
            specs.add(
                UniversalStepSpec(
                    id = "step_sys_diag",
                    titleAr = "تشغيل الفحص الشامل للنظام (11 خدمة)",
                    agentRoleKey = "analyst",
                    toolName = "run_system_check",
                    argument = "",
                    serviceId = ServiceGate.FIREBASE_SERVICES,
                    feasibility = ExecutionFeasibility.EXECUTABLE_NOW,
                )
            )
        }

        if (listOf("نسخه احتياطيه", "باك اب", "backup").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } &&
            specs.none { it.toolName == "local_backup" }
        ) {
            val (feas, note) = classifyFeasibility(ServiceGate.BACKGROUND_TASKS, requiresAi = false, controls = controls)
            specs.add(
                UniversalStepSpec(
                    id = "step_local_backup",
                    titleAr = "جدولة نسخة احتياطية محلية آمنة لـ LAMMA_BRAIN",
                    agentRoleKey = "analyst",
                    toolName = "local_backup",
                    argument = "",
                    serviceId = ServiceGate.BACKGROUND_TASKS,
                    feasibility = feas,
                    externalRequirementAr = note,
                )
            )
        }

        if (listOf("فحص الذاكره", "مكرر", "تدقيق الذاكره").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } &&
            specs.none { it.toolName == "memory_audit" }
        ) {
            val (feas, note) = classifyFeasibility(ServiceGate.LAMMA_BRAIN, requiresAi = false, controls = controls)
            specs.add(
                UniversalStepSpec(
                    id = "step_mem_audit",
                    titleAr = "تدقيق ذاكرة LAMMA_BRAIN وفحص التكرارات",
                    agentRoleKey = "analyst",
                    toolName = "memory_audit",
                    argument = "",
                    serviceId = ServiceGate.LAMMA_BRAIN,
                    feasibility = feas,
                    externalRequirementAr = note,
                )
            )
        }

        // Phase 2 deterministic intent routing (Universal Search, Smart Summary, Marketing, Idea Lab, Translator, Gateway, Workspace)
        Phase2Router.detectPhase2Tool(command)?.let { match ->
            if (specs.none { it.toolName == match.toolName } && !(match.toolName == "smart_summary" && url != null)) {
                val (feas, note) = classifyFeasibility(match.serviceId, requiresAi = match.requiresAi, controls = controls)
                specs.add(
                    UniversalStepSpec(
                        id = "step_phase2_${match.toolName}",
                        titleAr = match.titleAr,
                        agentRoleKey = match.agentRoleKey,
                        toolName = match.toolName,
                        argument = command,
                        serviceId = match.serviceId,
                        requiresAi = match.requiresAi,
                        feasibility = feas,
                        externalRequirementAr = note,
                    )
                )
            }
        }

        // Phase 3-9 deterministic intent routing (Business, Code Studio, Automations, Executive Dashboard, Security Audit)
        Phase3To9Router.detectTool(command)?.let { match ->
            if (specs.none { it.toolName == match.toolName }) {
                val (feas, note) = classifyFeasibility(match.serviceId, requiresAi = match.requiresAi, controls = controls)
                specs.add(
                    UniversalStepSpec(
                        id = "step_phase3to9_${match.toolName}",
                        titleAr = match.titleAr,
                        agentRoleKey = match.agentRoleKey,
                        toolName = match.toolName,
                        argument = command,
                        serviceId = match.serviceId,
                        requiresAi = match.requiresAi,
                        feasibility = feas,
                        externalRequirementAr = note,
                    )
                )
            }
        }

        if (externalNote.isNotBlank()) {
            specs.add(
                UniversalStepSpec(
                    id = "step_external_gate",
                    titleAr = "بند يتطلب صلاحية أو خدمة خارجية",
                    agentRoleKey = "orchestrator",
                    toolName = "external_requirement",
                    argument = command,
                    serviceId = ServiceGate.FIREBASE_SERVICES,
                    feasibility = ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL,
                    externalRequirementAr = externalNote,
                )
            )
        }

        // 4. Fallback analysis step using AI if no specific tool step was emitted
        if (specs.isEmpty()) {
            val roleKey = when {
                listOf("كود", "برمج", "kotlin", "تطبيق", "apk").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "developer"
                listOf("تصميم", "شاشه", "الوان", "واجهه", "ux", "ui").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "designer"
                listOf("فيديو", "ريلز", "سيناريو", "صوت", "ستوري").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "video"
                listOf("تسويق", "اعلان", "حمله", "مبيعات").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "marketing"
                listOf("منشور", "فيس", "انستا", "تيك", "يوتيوب", "تيلي", "x ").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "social_manager"
                listOf("تحليل", "تقرير", "مخاطر", "اداء", "موشر").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "analyst"
                listOf("بحث", "مقارنه", "لخص").any { norm.contains(SmartMemoryEngine.normalizeArabic(it)) } -> "research"
                else -> "orchestrator"
            }
            val (feas, note) = classifyFeasibility(ServiceGate.MAIN_AI, requiresAi = true, controls = controls)
            specs.add(
                UniversalStepSpec(
                    id = "step_agent_exec",
                    titleAr = "تنفيذ التحليل عبر ${AgentRoster.resolve(roleKey).titleAr}",
                    agentRoleKey = roleKey,
                    toolName = "agent_analysis",
                    argument = command,
                    serviceId = ServiceGate.MAIN_AI,
                    requiresAi = true,
                    feasibility = feas,
                    externalRequirementAr = note,
                )
            )
        }

        return specs
    }

    suspend fun execute(
        command: String,
        specs: List<UniversalStepSpec>,
        controls: Map<String, ServiceControlRecord>,
        executor: UniversalTaskExecutor,
        onUpdate: (UniversalExecutionState) -> Unit,
    ): UniversalExecutionState {
        val startedAt = System.currentTimeMillis()
        val intentSummary = command.trim().take(90)

        val initialResults = specs.map { UniversalStepResult(spec = it, status = TaskStatus.PENDING) }.toMutableList()

        fun emit(stageIndex: Int, stageLabel: String, running: Boolean, verification: String = "", report: String = "") {
            val done = initialResults.count { it.status == TaskStatus.DONE }
            val failed = initialResults.count { it.status == TaskStatus.FAILED }
            val blocked = initialResults.count { it.spec.feasibility == ExecutionFeasibility.BLOCKED_BY_SERVICE }
            val external = initialResults.count { it.spec.feasibility == ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL }
            onUpdate(
                UniversalExecutionState(
                    command = command,
                    intentSummary = intentSummary,
                    stageIndex = stageIndex,
                    stageLabelAr = stageLabel,
                    running = running,
                    steps = initialResults.toList(),
                    verificationSummary = verification,
                    finalReportAr = report,
                    completedCount = done,
                    failedCount = failed,
                    blockedCount = blocked,
                    externalCount = external,
                    totalDurationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
                )
            )
        }

        emit(1, "1/10 فهم الأمر وتحديد النية", true)
        emit(2, "2/10 تحليل الجدوى والصلاحيات", true)
        emit(3, "3/10 تقسيم المهمة إلى ${specs.size} خطوة", true)
        emit(4, "4/10 اختيار الوكلاء المتخصصين", true)
        emit(5, "5/10 التحقق من الأدوات وحالة الخدمات", true)

        val contextBuilder = StringBuilder()

        for (i in specs.indices) {
            currentCoroutineContext().ensureActive()
            val spec = specs[i]
            val stepStart = System.currentTimeMillis()

            // Re-check live feasibility right before execution
            if (spec.feasibility == ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL) {
                initialResults[i] = UniversalStepResult(
                    spec = spec,
                    status = TaskStatus.CANCELLED,
                    attempts = 0,
                    durationMs = 0L,
                    error = spec.externalRequirementAr,
                )
                emit(6, "6/10 تخطي خطوة تتطلب إعداداً خارجياً (${i + 1}/${specs.size})", true)
                continue
            }

            if (spec.toolName != "run_system_check") {
                val gate = ServiceGate.checkExecution(spec.serviceId, controls, requiresAi = spec.requiresAi)
                if (!gate.allowed) {
                    initialResults[i] = UniversalStepResult(
                        spec = spec.copy(feasibility = ExecutionFeasibility.BLOCKED_BY_SERVICE, externalRequirementAr = gate.reasonAr),
                        status = TaskStatus.FAILED,
                        attempts = 0,
                        durationMs = 0L,
                        error = gate.reasonAr,
                    )
                    emit(6, "6/10 خطوة موقوفة من مركز التحكم (${i + 1}/${specs.size})", true)
                    continue
                }
            }

            var attempt = 0
            var outcome: ToolRunOutcome? = null
            var lastError = ""
            val maxAttempts = 1 + spec.maxRetries.coerceIn(0, 2)

            while (attempt < maxAttempts) {
                attempt++
                initialResults[i] = UniversalStepResult(spec = spec, status = TaskStatus.RUNNING, attempts = attempt)
                emit(
                    if (attempt == 1) 6 else 8,
                    if (attempt == 1) "6/10 تنفيذ: ${spec.titleAr}" else "8/10 إعادة محاولة ($attempt/$maxAttempts): ${spec.titleAr}",
                    true,
                )
                try {
                    val res = executor.executeStep(spec, contextBuilder.toString().take(4000))
                    outcome = res
                    if (res.success) {
                        lastError = ""
                        break
                    } else {
                        lastError = res.output
                    }
                } catch (e: CancellationException) {
                    initialResults[i] = UniversalStepResult(
                        spec = spec,
                        status = TaskStatus.CANCELLED,
                        attempts = attempt,
                        durationMs = System.currentTimeMillis() - stepStart,
                        error = "تم الإلغاء.",
                    )
                    emit(7, "تم إلغاء التنفيذ", false)
                    throw e
                } catch (e: Exception) {
                    lastError = e.localizedMessage ?: "خطأ غير متوقع."
                }
            }

            val elapsed = (System.currentTimeMillis() - stepStart).coerceAtLeast(0L)
            if (outcome?.success == true) {
                initialResults[i] = UniversalStepResult(
                    spec = spec,
                    status = TaskStatus.DONE,
                    attempts = attempt,
                    durationMs = elapsed,
                    output = outcome.output,
                )
                contextBuilder.appendLine("- [${AgentRoster.resolve(spec.agentRoleKey).titleAr}] ${spec.titleAr}: ${outcome.output.take(800)}")
            } else {
                initialResults[i] = UniversalStepResult(
                    spec = spec,
                    status = TaskStatus.FAILED,
                    attempts = attempt,
                    durationMs = elapsed,
                    output = outcome?.output.orEmpty(),
                    error = lastError.ifBlank { "تعذر إكمال الخطوة." },
                )
            }
            emit(7, "7/10 متابعة التقدم (${i + 1}/${specs.size})", true)
        }

        // Stage 9: Verify outputs
        val doneSteps = initialResults.filter { it.status == TaskStatus.DONE }
        val nonEmptyDone = doneSteps.count { it.output.isNotBlank() }
        val failedSteps = initialResults.filter { it.status == TaskStatus.FAILED }
        val externalSteps = initialResults.filter { it.spec.feasibility == ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL }
        val blockedSteps = initialResults.filter { it.spec.feasibility == ExecutionFeasibility.BLOCKED_BY_SERVICE }

        val verification = "تم التحقق: $nonEmptyDone/${doneSteps.size} خطوة مكتملة بمخرج فعلي | فاشلة/موقوفة: ${failedSteps.size} | تحتاج خدمة خارجية: ${externalSteps.size}"
        emit(9, "9/10 التحقق من النتائج", true, verification = verification)

        // Stage 10: Final Report
        val finalReport = buildString {
            appendLine("التقرير النهائي لمحرك التنفيذ الموحد:")
            appendLine("الأمر: $intentSummary")
            appendLine("النتيجة: $verification")
            if (doneSteps.isNotEmpty()) {
                appendLine("\n✔ ما تم تنفيذه فعلياً:")
                doneSteps.forEach { r ->
                    appendLine("• ${r.spec.titleAr} (${AgentRoster.resolve(r.spec.agentRoleKey).titleAr}، محاولات: ${r.attempts}): ${r.output.take(260)}")
                }
            }
            if (blockedSteps.isNotEmpty()) {
                appendLine("\n⏸ موقوف من مركز التحكم:")
                blockedSteps.forEach { r ->
                    appendLine("• ${r.spec.titleAr}: ${r.error}")
                }
            }
            if (externalSteps.isNotEmpty()) {
                appendLine("\n🔒 يتطلب صلاحية أو خدمة خارجية / موافقة المالك:")
                externalSteps.forEach { r ->
                    appendLine("• ${r.spec.titleAr}: ${r.spec.externalRequirementAr}")
                }
            }
            val runtimeErrors = failedSteps.filter { it.spec.feasibility != ExecutionFeasibility.BLOCKED_BY_SERVICE }
            if (runtimeErrors.isNotEmpty()) {
                appendLine("\n✖ أخطاء تنفيذ:")
                runtimeErrors.forEach { r ->
                    appendLine("• ${r.spec.titleAr}: ${r.error}")
                }
            }
        }.trim()

        emit(10, "10/10 اكتمل التقرير النهائي", false, verification = verification, report = finalReport)
        return UniversalExecutionState(
            command = command,
            intentSummary = intentSummary,
            stageIndex = 10,
            stageLabelAr = "10/10 اكتمل التقرير النهائي",
            running = false,
            steps = initialResults.toList(),
            verificationSummary = verification,
            finalReportAr = finalReport,
            completedCount = doneSteps.size,
            failedCount = failedSteps.size,
            blockedCount = blockedSteps.size,
            externalCount = externalSteps.size,
            totalDurationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L),
        )
    }
}
