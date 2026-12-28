package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LammaAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class LammaAiService {
    private fun buildSystemInstruction(
        agent: LammaAgent,
        dialect: DialectMode,
        memories: List<MemoryItem>,
        customInstructions: String = "",
        queryHint: String = "",
    ): Content = content {
        val rankedMemories = SmartMemoryEngine.retrieveRelevant(
            query = queryHint,
            memories = memories,
            maxItems = 12,
        )
        val memoryBlock = if (rankedMemories.isNotEmpty()) {
            val formatted = rankedMemories.joinToString("\n") { mem ->
                "- [${mem.categoryEnum.labelAr}] ${mem.title}: ${mem.content}"
            }
            "\n\nالذاكرة ذات الصلة (LAMMA_BRAIN):\n$formatted"
        } else {
            ""
        }
        val extra = if (customInstructions.isNotBlank()) "\n\nتعليمات إضافية:\n$customInstructions" else ""

        text(
            """
            أنت LAMMA AI، منصة ذكاء اصطناعي عربية وليبية بشخصية العقل الرقمي البنفسجي.
            شعارك: «ذكاء اصطناعي بلا حدود... معك في كل خطوة».

            دورك الحالي (${agent.titleAr}):
            ${agent.systemRole}$extra

            توجيه اللهجة والأسلوب (${dialect.labelAr}):
            ${dialect.promptDirective}

            قواعد إلزامية:
            - افهم اللهجة الليبية والفصحى والإنجليزية التقنية بدقة.
            - كن دقيقاً وعملياً ومنظماً دون حشو.
            - لا تخترع روابط أو مصادر أو نتائج بحث ويب مباشرة لم تُزوَّد بها فعلياً.
            - لا تدّعِ تنفيذ نشر تلقائي على منصات التواصل أو بناء APK فعلياً إن لم تتوفر خدمة خادم.$memoryBlock
            """.trimIndent()
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content? = null,
        responseMimeType: String? = null,
        responseSchema: Schema? = null,
        maxOutputTokens: Int = 4096,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemInstruction,
        generationConfig = generationConfig {
            this.maxOutputTokens = maxOutputTokens
            if (responseMimeType != null) this.responseMimeType = responseMimeType
            if (responseSchema != null) this.responseSchema = responseSchema
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        val primaryStart = System.currentTimeMillis()
        try {
            val result = withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            ToolsUsageTracker.recordSuccess(ToolsUsageTracker.PROVIDER_AI_PRIMARY, System.currentTimeMillis() - primaryStart)
            return result
        } catch (e: TimeoutCancellationException) {
            ToolsUsageTracker.recordFailure(
                ToolsUsageTracker.PROVIDER_AI_PRIMARY,
                System.currentTimeMillis() - primaryStart,
                "انتهت مهلة النموذج الرئيسي (${PRIMARY_TIMEOUT_MS}ms)",
            )
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ToolsUsageTracker.recordFailure(
                ToolsUsageTracker.PROVIDER_AI_PRIMARY,
                System.currentTimeMillis() - primaryStart,
                e.localizedMessage ?: "خطأ في النموذج الرئيسي",
            )
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        val fallbackStart = System.currentTimeMillis()
        return try {
            val result = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
            ToolsUsageTracker.recordSuccess(ToolsUsageTracker.PROVIDER_AI_FALLBACK, System.currentTimeMillis() - fallbackStart)
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ToolsUsageTracker.recordFailure(
                ToolsUsageTracker.PROVIDER_AI_FALLBACK,
                System.currentTimeMillis() - fallbackStart,
                e.localizedMessage ?: "خطأ في النموذج الاحتياطي",
            )
            throw e
        }
    }

    suspend fun streamReply(
        history: List<ChatMessage>,
        userMessage: String,
        attachedImage: Bitmap?,
        agent: LammaAgent,
        dialect: DialectMode,
        memories: List<MemoryItem>,
        extraContext: String = "",
        onChunk: (String) -> Unit,
    ): String {
        val systemInstruction = buildSystemInstruction(agent, dialect, memories, extraContext, queryHint = userMessage)
        val primary by lazy { createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction) }
        val fallback by lazy { createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction) }

        val chatHistory = history.takeLast(16).map { msg ->
            content(role = if (msg.fromUser) "user" else "model") { text(msg.text) }
        }
        val userContent = content("user") {
            if (attachedImage != null) image(attachedImage)
            text(userMessage)
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateSingleTurn(
        prompt: String,
        agent: LammaAgent,
        dialect: DialectMode,
        memories: List<MemoryItem> = emptyList(),
        customInstructions: String = "",
        attachedImage: Bitmap? = null,
    ): String {
        val systemInstruction = buildSystemInstruction(agent, dialect, memories, customInstructions, queryHint = prompt)
        val primary by lazy { createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction) }
        val fallback by lazy { createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction) }
        val input = content("user") {
            if (attachedImage != null) image(attachedImage)
            text(prompt)
        }
        return runWithFallback(primary, fallback) { model ->
            model.generateContent(input).text.orEmpty()
        }
    }

    /**
     * Structured Task Planner & Tool Selector using Firebase AI Logic Schema.obj.
     * Decides whether a user request needs app tools or a direct answer.
     */
    suspend fun planTaskAndTools(
        userMessage: String,
        dialect: DialectMode,
    ): PlanResult {
        val schema = Schema.obj(
            mapOf(
                "steps" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "stepTitle" to Schema.string("Short Arabic step label"),
                            "toolName" to Schema.enumeration(
                                listOf(
                                    "direct_answer",
                                    "search_memory",
                                    "save_memory",
                                    "create_project",
                                    "list_projects",
                                    "fetch_url_summary",
                                    "create_content_item",
                                    "create_social_draft",
                                    "schedule_task",
                                    "universal_search",
                                    "smart_summary",
                                    "smart_marketing",
                                    "idea_lab",
                                    "smart_translate",
                                    "tools_gateway",
                                    "agent_workspace",
                                    "business_hub",
                                    "code_studio",
                                    "automations_hub",
                                    "executive_dashboard",
                                    "security_audit",
                                )
                            ),
                            "argument" to Schema.string("Concise argument value, URL, title, or query"),
                            "platform" to Schema.enumeration(
                                listOf("NONE", "FACEBOOK", "INSTAGRAM", "TIKTOK", "YOUTUBE", "TELEGRAM")
                            ),
                            "contentType" to Schema.enumeration(
                                listOf("NONE", "SCRIPT", "AD_COPY", "STORYBOARD", "VOICEOVER", "IMAGE_PROMPT", "VIDEO_PROMPT")
                            ),
                            "delayMinutes" to Schema.integer("Delay in minutes for schedule_task (1..1440)"),
                        )
                    )
                )
            )
        )
        val systemInstruction = content {
            text(
                """
                أنت مخطط المهام الذكي في LAMMA AI. افهم اللهجة الليبية والعربية والأوامر المركبة.
                قسّم طلب المستخدم إلى 1-3 خطوات فقط باستخدام الأدوات المتاحة:
                - search_memory: إذا سأل عما تتذكره أو احتاج الرجوع لذاكرته.
                - save_memory: إذا طلب تذكّر معلومة أو حفظ قرار/ملاحظة.
                - create_project: إذا طلب إنشاء/حفظ مشروع جديد باسم محدد.
                - list_projects: إذا سأل عن مشاريعه المحفوظة.
                - fetch_url_summary: إذا أرسل رابط https/http وطلب قراءته أو تلخيصه.
                - universal_search: لطلبات البحث الموحد أو مقارنة أسعار/مصادر أو البحث بالمنتجات.
                - smart_summary: لتلخيص نص طويل أو مستند أو تفريغ فيديو واستخلاص النتائج والتوصيات.
                - smart_marketing: لتحليل السوق/المنافسين/المنتج أو إعداد حملات وإعلانات وخطة متجر لَمّة.
                - idea_lab: لتقييم الأفكار ودراسة الجدوى والمخاطر والتكاليف ومقارنة الحلول وخارطة التنفيذ.
                - smart_translate: لترجمة النصوص بين الفصحى والليبية والإنجليزية ولغات أخرى مع حفظ السياق.
                - tools_gateway: عند السؤال عن حالة النماذج أو البوابة أو الاستهلاك أو النموذج الاحتياطي.
                - agent_workspace: عند طلب فتح أو تجهيز مساحة عمل الوكيل الكاملة.
                - business_hub: لخطط المشاريع، عروض العملاء، محاضر الاجتماعات، مؤشرات KPI، وأدلة التشغيل SOP.
                - code_studio: لكتابة الكود أو شرحه أو تشخيص Stack Trace أو تحسينه أو فحصه أمنياً محلياً.
                - automations_hub: لجدولة أو تشغيل أتمتة خلفية عبر WorkManager أو التذكيرات الدورية.
                - executive_dashboard: لعرض مؤشرات لوحة القيادة التنفيذية وإحصائيات النظام الفعلية.
                - security_audit: لفحص جاهزية الأمان وحالة App Check وسجل التدقيق المحلي.
                - create_content_item: إذا طلب حفظ سيناريو/إعلان/لوحة مشاهد/تعليق صوتي/وصف صورة أو فيديو، وحدد contentType بدقة.
                - create_social_draft: إذا طلب تجهيز مسودة منشور لـ Facebook/Instagram/TikTok/YouTube/Telegram، وحدد platform بدقة.
                - schedule_task: إذا طلب جدولة تذكير أو مهمة خلفية لاحقاً، وحدد delayMinutes بالدقائق (الافتراضي 10).
                - direct_answer: للأسئلة والنقاش والشرح العادي.
                أسلوب اللغة: ${dialect.labelAr}.
                """.trimIndent()
            )
        }
        val primary by lazy {
            createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction, "application/json", schema, 2048)
        }
        val fallback by lazy {
            createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction, "application/json", schema, 2048)
        }

        return try {
            val raw = runWithFallback(primary, fallback) { model ->
                model.generateContent(userMessage).text.orEmpty()
            }
            val json = JSONObject(raw)
            val arr = json.optJSONArray("steps")
                ?: return PlanResult(emptyList(), errorMessage = "رد المخطط الذكي لم يتضمن خطوات.")
            val steps = buildList {
                for (i in 0 until minOf(arr.length(), 4)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("stepTitle").trim()
                    val tool = o.optString("toolName").trim()
                    val arg = o.optString("argument").trim()
                    val plat = o.optString("platform").trim().takeUnless { it == "NONE" }.orEmpty()
                    val cType = o.optString("contentType").trim().takeUnless { it == "NONE" }.orEmpty()
                    val delay = o.optLong("delayMinutes", 10L).coerceIn(1L, 1440L)
                    if (title.isNotEmpty() && tool.isNotEmpty()) {
                        add(
                            PlannedStep(
                                stepTitle = title,
                                toolName = tool,
                                argument = arg,
                                platformArg = plat,
                                contentTypeArg = cType,
                                delayMinutesArg = delay,
                            )
                        )
                    }
                }
            }
            PlanResult(steps = steps)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "planTaskAndTools failed", e)
            PlanResult(
                steps = emptyList(),
                errorMessage = e.localizedMessage ?: "تعذر تخطيط خطوات الأدوات."
            )
        }
    }

    suspend fun summarizePage(
        page: FetchedPage,
        question: String,
        dialect: DialectMode,
    ): String {
        val prompt = buildString {
            appendLine("قم بتلخيص محتوى الصفحة التالية بدقة دون إضافة معلومات خارجية غير موجودة في النص.")
            appendLine("عنوان الصفحة: ${page.title}")
            appendLine("الرابط: ${page.normalizedUrl}")
            if (question.isNotBlank()) appendLine("سؤال المستخدم: $question")
            appendLine("--- بداية النص ---")
            appendLine(page.textContent.take(10_000))
            appendLine("--- نهاية النص ---")
            appendLine("قدّم: (1) ملخص مركز، (2) أهم النقاط، (3) توصية عملية أو ملاحظة.")
        }
        return generateSingleTurn(prompt, LammaAgent.RESEARCH, dialect)
    }

    suspend fun analyzeCodeProject(
        project: InspectedProject,
        dialect: DialectMode,
    ): String {
        val prompt = buildString {
            appendLine("راجع مشروع الأندرويد المستورد التالي وقدم تقريراً عملياً بالعربية:")
            appendLine(project.buildSummaryText())
            appendLine("\nمقتطفات من ملفات المشروع:")
            appendLine(project.codeContextForAi.take(10_000))
            appendLine("\nالمطلوب: (1) أهم المشاكل الحقيقية، (2) مخاطر الأمان أو Gradle، (3) خطوات إصلاح مقترحة مع أمثلة Kotlin/XML مختصرة عند الحاجة.")
        }
        return generateSingleTurn(prompt, LammaAgent.DEVELOPER, dialect)
    }

    suspend fun generateContentPiece(
        type: ContentType,
        topic: String,
        dialect: DialectMode,
    ): String {
        val prompt = when (type) {
            ContentType.SCRIPT -> "اكتب سيناريو فيديو احترافي ومتسلسل (مقدمة خاطفة، صلب الموضوع، دعوة لإجراء) حول: $topic"
            ContentType.AD_COPY -> "اكتب 3 خيارات نص إعلاني قوي ومقنع (قصير، متوسط، مع عرض) للموضوع: $topic"
            ContentType.STORYBOARD -> "أنشئ لوحة مشاهد (Storyboard) من 5 مشاهد مع وصف اللقطة، الصوت، والنص على الشاشة لـ: $topic"
            ContentType.VOICEOVER -> "اكتب نص تعليق صوتي سلس وجاهز للقراءة بصوت عالٍ (دون رموز زائدة) حول: $topic"
            ContentType.IMAGE_PROMPT -> "أنشئ 3 أوصاف احترافية (Prompts بالإنجليزية + شرح عربي مختصر) لتوليد صور مطابقة لـ: $topic"
            ContentType.VIDEO_PROMPT -> "أنشئ وصفين احترافيين لتوليد الفيديو (حركة كاميرا، إضاءة، أسلوب بصري، مدة) لـ: $topic"
        }
        return generateSingleTurn(prompt, LammaAgent.VIDEO, dialect)
    }

    suspend fun formatSocialPost(
        platform: SocialPlatform,
        idea: String,
        dialect: DialectMode,
    ): String {
        val prompt = """
            جهّز منشوراً جاهزاً للنشر على منصة ${platform.labelAr} بناءً على الفكرة التالية:
            $idea

            راعِ أسلوب المنصة، طول النص المناسب، دعوة للتفاعل، و5 هاشتاقات مناسبة فقط.
            لا تكتب مقدمات خارج نص المنشور.
        """.trimIndent()
        return generateSingleTurn(prompt, LammaAgent.MARKETING, dialect)
    }

    suspend fun formatXPost(
        idea: String,
        dialect: DialectMode,
    ): String {
        val prompt = """
            جهّز تغريدة احترافية لمنصة X (Twitter) بناءً على الفكرة التالية:
            $idea

            الشرط: قصيرة وقوية ولا تتجاوز 260 حرفاً شاملة الهاشتاقين فقط. لا تكتب مقدمات.
        """.trimIndent()
        return generateSingleTurn(prompt, LammaAgent.MARKETING, dialect)
    }

    suspend fun generateMultiPlatformPack(
        topic: String,
        dialect: DialectMode,
    ): String {
        val prompt = """
            أنشئ حزمة محتوى متكاملة مكيّفة لكل منصة حول الموضوع التالي:
            $topic

            المطلوب تنسيق مرتب بعناوين واضحة:
            1) Facebook (منشور تفاعلي متوسط الطول + CTA)
            2) Instagram (كابشن جذاب + 5 هاشتاقات)
            3) TikTok (خطاف 3 ثوانٍ + فكرة فيديو + كابشن قصير)
            4) YouTube (عنوان SEO + وصف مختصر)
            5) Telegram (رسالة قناة منظمة بالنقاط)
            6) X (منشور قصير أقل من 260 حرفاً + هاشتاقين)
        """.trimIndent()
        return generateSingleTurn(prompt, LammaAgent.CREATIVE, dialect)
    }

    suspend fun analyzeOwnerCommand(
        command: String,
        statsSummary: String,
        dialect: DialectMode,
    ): OwnerCommandProposal {
        val schema = Schema.obj(
            mapOf(
                "intentSummary" to Schema.string("Short Arabic summary of owner intent"),
                "section" to Schema.enumeration(listOf("SYSTEM", "TEAMS", "MEMORY", "PROJECTS", "TASKS", "SOCIAL", "AUDIT")),
                "requiresApproval" to Schema.boolean("True if command deletes, modifies config, or affects critical data"),
                "actionType" to Schema.enumeration(
                    listOf(
                        "ADVISORY_ONLY",
                        "RUN_SYSTEM_CHECK",
                        "DISABLE_SERVICE",
                        "ENABLE_SERVICE",
                        "DISCONNECT_SOCIAL",
                        "SCHEDULE_REMINDER",
                        "CANCEL_LATEST_TASK",
                    )
                ),
                "targetId" to Schema.string("Service ID (e.g. research_web, content_studio, social_media, apk_builder, agent_team, background_tasks), platform (FACEBOOK..TELEGRAM), or reminder minutes"),
                "suggestedAction" to Schema.string("Concrete recommended action in Arabic"),
                "explanation" to Schema.string("Detailed analysis and next steps in Arabic/Libyan dialect"),
            )
        )
        val systemInstruction = content {
            text(
                """
                أنت عقل الصانع (OWNER BRAIN) في LAMMA AI.
                تحلل أوامر الصانع باللهجة الليبية أو العربية وتنتج اقتراحاً منظماً واضحاً.
                اختر actionType بدقة من الإجراءات المدعومة فعلياً فقط:
                - RUN_SYSTEM_CHECK: إذا طلب فحص النظام أو الخدمات.
                - DISABLE_SERVICE / ENABLE_SERVICE: إذا طلب إيقاف أو تشغيل خدمة داخلية (targetId من: main_ai, agent_team, lamma_brain, research_web, content_studio, social_media, apk_builder, background_tasks).
                - DISCONNECT_SOCIAL: إذا طلب فصل منصة تواصل (targetId من: FACEBOOK, INSTAGRAM, TIKTOK, YOUTUBE, TELEGRAM).
                - SCHEDULE_REMINDER: إذا طلب جدولة تذكير في الخلفية (targetId عدد الدقائق إن وُجد).
                - CANCEL_LATEST_TASK: إذا طلب إلغاء آخر مهمة نشطة.
                - ADVISORY_ONLY: إذا كان الأمر استشارياً أو يتطلب إعداداً خارجياً (مثل OAuth أو Cloud/Blaze أو بناء APK).
                لا تدّعِ أنك ستنفذ أمراً غير مدعوم. اجعل requiresApproval = true لأي تغيير.
                حالة المنصة الحالية:
                $statsSummary
                الأسلوب: ${dialect.labelAr}.
                """.trimIndent()
            )
        }
        val primary by lazy {
            createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction, "application/json", schema, 2048)
        }
        val fallback by lazy {
            createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction, "application/json", schema, 2048)
        }
        return try {
            val raw = runWithFallback(primary, fallback) { model ->
                model.generateContent(command).text.orEmpty()
            }
            val o = JSONObject(raw)
            OwnerCommandProposal(
                intentSummary = o.optString("intentSummary").ifBlank { command.take(60) },
                section = o.optString("section").ifBlank { "SYSTEM" },
                requiresApproval = o.optBoolean("requiresApproval", true),
                suggestedAction = o.optString("suggestedAction").ifBlank { "مراجعة يدوية مطلوبة." },
                explanation = o.optString("explanation").ifBlank { raw },
                rawCommand = command,
                actionType = OwnerActionType.fromRaw(o.optString("actionType")),
                targetId = o.optString("targetId").trim(),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            OwnerCommandProposal(
                intentSummary = "تحليل غير مكتمل",
                section = "SYSTEM",
                requiresApproval = true,
                suggestedAction = "أعد المحاولة بعد التحقق من الاتصال.",
                explanation = e.localizedMessage ?: "تعذر تحليل أمر الصانع.",
                rawCommand = command,
                actionType = OwnerActionType.ADVISORY_ONLY,
            )
        }
    }
}
