package com.example.ui

import android.content.Context
import com.example.data.AgentRoster
import com.example.data.AgentWorkspaceEntry
import com.example.data.AgentWorkspaceState
import com.example.data.ContentType
import com.example.data.DialectMode
import com.example.data.GatewayProviderInfo
import com.example.data.IdeaLabMode
import com.example.data.LammaAiService
import com.example.data.LammaPlatformRepository
import com.example.data.LammaRepository
import com.example.data.LammaTaskWorker
import com.example.data.MarketingToolMode
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.Phase2AiService
import com.example.data.Phase2UiState
import com.example.data.ProviderAvailability
import com.example.data.ProviderMetricSnapshot
import com.example.data.SearchScope
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.SummarySourceMode
import com.example.data.TaskKind
import com.example.data.TaskStatus
import com.example.data.ToolsUsageTracker
import com.example.data.TranslationLanguage
import com.example.data.UniversalSearchHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Modular state & execution coordinator for all Phase 2 LAMMA AI capabilities.
 * Keeps PlatformViewModel slim while reusing existing Firestore collections and ServiceGate.
 */
class Phase2Coordinator(
    private val scope: CoroutineScope,
    private val coreRepo: LammaRepository,
    private val platformRepo: LammaPlatformRepository,
    private val aiService: LammaAiService,
    private val currentUserId: String,
    private val controlsProvider: () -> Map<String, ServiceControlRecord>,
    private val onToast: (String) -> Unit,
) {
    private val phase2Ai = Phase2AiService(aiService)

    private val _uiState = MutableStateFlow(Phase2UiState())
    val uiState: StateFlow<Phase2UiState> = _uiState.asStateFlow()

    fun attachTracker(context: Context) {
        ToolsUsageTracker.attachContext(context)
    }

    fun runUniversalSearch(
        query: String,
        urlsRaw: String,
        searchScope: SearchScope,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        val cleanQuery = query.trim()
        val urls = UniversalSearchHelper.extractUrls("$urlsRaw\n$cleanQuery")
        if (cleanQuery.isEmpty() && urls.isEmpty()) {
            onToast("أدخل سؤال البحث أو رابطاً عاماً (HTTPS) على الأقل.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.RESEARCH_WEB, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            _uiState.update { it.copy(isSearchBusy = true, searchOutput = "", searchSources = emptyList()) }
            try {
                val bundle = if (urls.isNotEmpty()) UniversalSearchHelper.fetchMultipleUrls(urls)
                else UniversalSearchHelper.FetchedSourceBundle(emptyList(), emptyList(), emptyMap())
                val out = phase2Ai.analyzeUniversalSearch(
                    query = cleanQuery.ifBlank { "تحليل ومقارنة الروابط المزوّدة" },
                    scope = searchScope,
                    bundle = bundle,
                    dialect = dialect,
                    memories = memories,
                )
                val verifiedUrls = bundle.pages.map { it.normalizedUrl }
                _uiState.update {
                    it.copy(
                        isSearchBusy = false,
                        searchOutput = out,
                        searchSources = verifiedUrls,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSearchBusy = false, searchOutput = "تعذر إكمال البحث: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذر إكمال البحث.")
            }
        }
    }

    fun schedulePeriodicSearchFollowUp(
        context: Context,
        title: String,
        url: String,
        delayMinutes: Long,
    ) {
        val cleanUrl = url.trim()
        val cleanTitle = title.trim().ifBlank { "متابعة بحث دورية" }
        val gate = ServiceGate.checkExecution(ServiceGate.BACKGROUND_TASKS, controlsProvider())
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            val safeDelay = delayMinutes.coerceIn(15L, 1440L)
            val taskId = platformRepo.createTask(
                currentUserId,
                cleanTitle.take(100),
                TaskKind.BACKGROUND,
                TaskStatus.PENDING,
                0L,
                "متابعة بحث: ${cleanUrl.ifBlank { cleanTitle }}",
            ).getOrNull()
            if (taskId == null) {
                onToast("تعذر تسجيل مهمة المتابعة.")
                return@launch
            }
            if (cleanUrl.isNotBlank()) {
                LammaTaskWorker.scheduleBackgroundJob(
                    context = context,
                    userId = currentUserId,
                    taskId = taskId,
                    title = cleanTitle,
                    detail = "فحص وتلخيص الرابط في الخلفية",
                    mode = LammaTaskWorker.MODE_URL_FETCH,
                    delayMinutes = safeDelay,
                    targetUrl = cleanUrl,
                )
            } else {
                LammaTaskWorker.schedule(
                    context = context,
                    userId = currentUserId,
                    taskId = taskId,
                    title = cleanTitle,
                    detail = "تذكير بمتابعة البحث (يتطلب مزود بحث حي لجلب نتائج جديدة تلقائياً)",
                    delayMinutes = safeDelay,
                )
            }
            onToast("تمت جدولة متابعة البحث بعد $safeDelay دقيقة عبر WorkManager.")
        }
    }

    fun runSmartSummary(
        mode: SummarySourceMode,
        title: String,
        sourceUrl: String,
        rawText: String,
        focusQuestion: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        val cleanText = rawText.trim()
        val cleanUrl = sourceUrl.trim()
        if (mode == SummarySourceMode.URL && cleanUrl.isEmpty()) {
            onToast("أدخل رابطاً صالحاً للتلخيص.")
            return
        }
        if (mode != SummarySourceMode.URL && cleanText.length < 10) {
            onToast("أدخل نصاً أو اختر مستنداً نصياً أولاً.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.RESEARCH_WEB, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            _uiState.update { it.copy(isSummaryBusy = true, summaryOutput = "", summarySourceLabel = "") }
            try {
                val (resolvedTitle, resolvedUrl, resolvedContent) = if (mode == SummarySourceMode.URL) {
                    val bundle = UniversalSearchHelper.fetchMultipleUrls(listOf(cleanUrl))
                    val page = bundle.pages.firstOrNull()
                        ?: throw IllegalStateException(bundle.failedUrls.firstOrNull()?.second ?: "تعذر قراءة الرابط.")
                    Triple(page.title.ifBlank { title.ifBlank { page.normalizedUrl } }, page.normalizedUrl, page.textContent)
                } else {
                    Triple(title.ifBlank { mode.labelAr }, cleanUrl, cleanText)
                }
                val out = phase2Ai.smartSummarize(
                    mode = mode,
                    title = resolvedTitle,
                    sourceUrl = resolvedUrl,
                    content = resolvedContent,
                    focusQuestion = focusQuestion.trim(),
                    dialect = dialect,
                    memories = memories,
                )
                _uiState.update {
                    it.copy(
                        isSummaryBusy = false,
                        summaryOutput = out,
                        summarySourceLabel = resolvedUrl.ifBlank { resolvedTitle },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSummaryBusy = false, summaryOutput = "تعذر التلخيص: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذر التلخيص.")
            }
        }
    }

    fun runSmartMarketing(
        mode: MarketingToolMode,
        subject: String,
        targetAudience: String,
        budgetNote: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        val cleanSubject = subject.trim().ifBlank {
            if (mode == MarketingToolMode.LAMMA_STORE_PLAN) "متجر لَمّة (Lamma Store) — خطة نمو ومبيعات" else ""
        }
        if (cleanSubject.isBlank()) {
            onToast("أدخل اسم المنتج أو الفكرة أو الحملة أولاً.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.CONTENT_STUDIO, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            _uiState.update { it.copy(isMarketingBusy = true, marketingMode = mode, marketingOutput = "") }
            try {
                val out = phase2Ai.runSmartMarketing(mode, cleanSubject, targetAudience.trim(), budgetNote.trim(), dialect, memories)
                _uiState.update { it.copy(isMarketingBusy = false, marketingOutput = out) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isMarketingBusy = false, marketingOutput = "تعذر تنفيذ التحليل التسويقي: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذر تنفيذ التحليل التسويقي.")
            }
        }
    }

    fun runIdeaLab(
        mode: IdeaLabMode,
        ideaOrOptions: String,
        constraintsNote: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        if (ideaOrOptions.trim().length < 8) {
            onToast("اشرح الفكرة أو البدائل بوضوح (8 أحرف على الأقل).")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.MAIN_AI, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            _uiState.update { it.copy(isIdeaLabBusy = true, ideaLabMode = mode, ideaLabOutput = "") }
            try {
                val out = phase2Ai.runIdeaLab(mode, ideaOrOptions.trim(), constraintsNote.trim(), dialect, memories)
                _uiState.update { it.copy(isIdeaLabBusy = false, ideaLabOutput = out) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isIdeaLabBusy = false, ideaLabOutput = "تعذر تحليل الفكرة: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذر تحليل الفكرة.")
            }
        }
    }

    fun runTranslation(
        text: String,
        sourceLang: TranslationLanguage,
        targetLang: TranslationLanguage,
        contextHint: String,
        dialect: DialectMode,
    ) {
        if (text.isBlank()) {
            onToast("أدخل النص أو حمّل مستنداً نصياً للترجمة.")
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.MAIN_AI, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        scope.launch {
            _uiState.update { it.copy(isTranslateBusy = true, translatedOutput = "") }
            try {
                val out = phase2Ai.translateText(text.trim(), sourceLang, targetLang, contextHint.trim(), dialect)
                _uiState.update { it.copy(isTranslateBusy = false, translatedOutput = out) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isTranslateBusy = false, translatedOutput = "تعذرت الترجمة: ${e.localizedMessage.orEmpty()}") }
                onToast(e.localizedMessage ?: "تعذرت الترجمة.")
            }
        }
    }

    fun saveResearchReport(title: String, url: String, content: String, sourceType: String) {
        if (content.isBlank()) return
        scope.launch {
            platformRepo.addResearch(currentUserId, title.take(140), url.trim(), content.take(10_000), sourceType)
                .onSuccess { onToast("تم حفظ التقرير في سجل الأبحاث.") }
                .onFailure { onToast("تعذر حفظ التقرير.") }
        }
    }

    fun saveMarketingContent(title: String, content: String) {
        if (content.isBlank()) return
        scope.launch {
            platformRepo.saveContentItem(currentUserId, title.take(120), ContentType.AD_COPY, content.take(10_000))
                .onSuccess { onToast("تم حفظ الخطة في استوديو المحتوى.") }
                .onFailure { onToast("تعذر حفظ المحتوى.") }
        }
    }

    fun saveToBrainMemory(title: String, content: String, category: MemoryCategory = MemoryCategory.TASK_RESULT) {
        if (content.isBlank()) return
        scope.launch {
            coreRepo.addMemory(currentUserId, title.take(90), content.take(4000), category)
                .onSuccess { onToast("تم الحفظ في ذاكرة LAMMA_BRAIN.") }
                .onFailure { onToast("تعذر الحفظ في الذاكرة.") }
        }
    }

    // ---- Agent Workspace Full-Screen Controls ----
    fun selectWorkspaceAgent(roleKey: String) {
        val resolved = AgentRoster.resolve(roleKey).roleKey
        _uiState.update { st ->
            st.copy(workspace = st.workspace.copy(roleKey = resolved))
        }
    }

    fun adjustWorkspaceFontSize(deltaSp: Float) {
        _uiState.update { st ->
            st.copy(workspace = st.workspace.withClampedFontSize(st.workspace.fontSizeSp + deltaSp))
        }
    }

    fun setWorkspaceFontSize(fontSizeSp: Float) {
        _uiState.update { st ->
            st.copy(workspace = st.workspace.withClampedFontSize(fontSizeSp))
        }
    }

    fun runWorkspaceTask(
        roleKey: String,
        taskPrompt: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        val clean = taskPrompt.trim()
        if (clean.isEmpty() || _uiState.value.workspace.isRunning) return
        val role = AgentRoster.resolve(roleKey)
        val gate = ServiceGate.checkExecution(role.defaultServiceId, controlsProvider(), requiresAi = true)
        if (!gate.allowed) {
            onToast(gate.reasonAr)
            return
        }
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        scope.launch {
            _uiState.update { st ->
                st.copy(
                    workspace = st.workspace.copy(
                        roleKey = role.roleKey,
                        isRunning = true,
                        currentStage = "جاري تحليل المهمة وتنفيذها عبر ${role.titleAr}...",
                        workLog = listOf("[$ts] بدء مهمة: ${clean.take(70)}") + st.workspace.workLog.take(30),
                    )
                )
            }
            try {
                val out = aiService.generateSingleTurn(
                    prompt = clean,
                    agent = role.firestoreAgent,
                    dialect = dialect,
                    memories = memories,
                    customInstructions = "${role.instructionsAr}\nقدّم مخرجاً منظماً بعناوين واضحة ومناسباً للقراءة المطولة داخل مساحة عمل الوكيل.",
                )
                val doneTs = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                val entry = AgentWorkspaceEntry(
                    id = UUID.randomUUID().toString(),
                    roleKey = role.roleKey,
                    stageLabel = "مكتمل • $doneTs",
                    title = clean.take(80),
                    content = out,
                    status = TaskStatus.DONE,
                )
                _uiState.update { st ->
                    st.copy(
                        workspace = st.workspace.copy(
                            isRunning = false,
                            currentStage = "اكتملت المهمة بنجاح ($doneTs).",
                            entries = listOf(entry) + st.workspace.entries.take(19),
                            workLog = listOf("[$doneTs] اكتملت المهمة (${out.length} حرف)") + st.workspace.workLog.take(30),
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failTs = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                val errMsg = e.localizedMessage ?: "خطأ غير متوقع."
                val entry = AgentWorkspaceEntry(
                    id = UUID.randomUUID().toString(),
                    roleKey = role.roleKey,
                    stageLabel = "فشل • $failTs",
                    title = clean.take(80),
                    content = "تعذر إكمال المهمة: $errMsg",
                    status = TaskStatus.FAILED,
                )
                _uiState.update { st ->
                    st.copy(
                        workspace = st.workspace.copy(
                            isRunning = false,
                            currentStage = "فشلت المهمة: $errMsg",
                            entries = listOf(entry) + st.workspace.entries.take(19),
                            workLog = listOf("[$failTs] خطأ: $errMsg") + st.workspace.workLog.take(30),
                        )
                    )
                }
            }
        }
    }

    fun buildGatewayProviders(metrics: Map<String, ProviderMetricSnapshot>, brokerUrlConfigured: Boolean): List<GatewayProviderInfo> {
        fun m(id: String) = metrics[id] ?: ProviderMetricSnapshot(id)
        return listOf(
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_AI_PRIMARY,
                categoryAr = "الذكاء الاصطناعي",
                titleAr = "Gemini 4 Hydrogen (النموذج الرئيسي)",
                detailAr = "المحادثة، التخطيط، التلخيص، التسويق، مختبر الأفكار، والترجمة.",
                billingNoteAr = "Firebase AI Logic • لا يحتاج API Key داخل APK.",
                fallbackNoteAr = "يتحول تلقائياً إلى gemini-3.5-flash-lite عند 429/503/timeout (25s).",
                baseAvailability = ProviderAvailability.READY,
                metrics = m(ToolsUsageTracker.PROVIDER_AI_PRIMARY),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_AI_FALLBACK,
                categoryAr = "الذكاء الاصطناعي",
                titleAr = "Gemini 3.5 Flash Lite (الاحتياطي)",
                detailAr = "نموذج استمرارية سريع يُستدعى تلقائياً عند تعثر النموذج الرئيسي.",
                billingNoteAr = "Firebase AI Logic • مهلة 35 ثانية.",
                fallbackNoteAr = "مستوى تفكير MINIMAL لاستجابة أسرع.",
                baseAvailability = ProviderAvailability.ACTIVE_FALLBACK,
                metrics = m(ToolsUsageTracker.PROVIDER_AI_FALLBACK),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_URL_FETCHER,
                categoryAr = "البحث والقراءة",
                titleAr = "قارئ الروابط الآمن (UrlFetcher)",
                detailAr = "قراءة صفحات HTTP/HTTPS العامة مع حماية SSRF واستخراج النصوص والأسعار.",
                billingNoteAr = "مجاني محلياً داخل التطبيق.",
                fallbackNoteAr = "يرفض الروابط المحلية أو الشبكات الخاصة لحماية الجهاز.",
                baseAvailability = ProviderAvailability.READY,
                metrics = m(ToolsUsageTracker.PROVIDER_URL_FETCHER),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_DOCUMENT_READER,
                categoryAr = "المستندات",
                titleAr = "قارئ المستندات الآمن (SAF)",
                detailAr = "قراءة ملفات TXT, MD, CSV, JSON, HTML, XML بدون أذونات تخزين واسعة.",
                billingNoteAr = "مجاني محلياً • حد آمن 100KB / 12,000 حرف.",
                fallbackNoteAr = "ملفات PDF/DOCX تحتاج محللاً خارجياً أو نسخ النص.",
                baseAvailability = ProviderAvailability.READY,
                metrics = m(ToolsUsageTracker.PROVIDER_DOCUMENT_READER),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_TTS_LOCAL,
                categoryAr = "الصوت",
                titleAr = "النطق الصوتي المحلي (Android TTS)",
                detailAr = "تشغيل النصوص والترجمات صوتياً عبر محرك الجهاز بدون استهلاك سحابي.",
                billingNoteAr = "مجاني محلياً على الجهاز.",
                fallbackNoteAr = "يعتمد على حزم اللغات المثبتة في الهاتف.",
                baseAvailability = ProviderAvailability.READY,
                metrics = m(ToolsUsageTracker.PROVIDER_TTS_LOCAL),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_SEARCH_WEB_EXT,
                categoryAr = "البحث الخارجي",
                titleAr = "البحث الحي في الويب (Web Search API)",
                detailAr = "استرجاع نتائج حية من Google Custom Search أو SerpAPI أو Bing.",
                billingNoteAr = "يتطلب مفتاح API خارجي (لم يُضبط داخل المشروع).",
                fallbackNoteAr = "البديل الحالي: قراءة ومقارنة الروابط المباشرة التي يزوّدها الصانع.",
                baseAvailability = ProviderAvailability.UNCONFIGURED_API,
                metrics = m(ToolsUsageTracker.PROVIDER_SEARCH_WEB_EXT),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_VISUAL_SEARCH_EXT,
                categoryAr = "البحث البصري",
                titleAr = "البحث العكسي بالصور (Visual Search API)",
                detailAr = "مطابقة المنتجات والصور المشابهة عبر الويب (Cloud Vision / Lens API).",
                billingNoteAr = "يتطلب حساب فوترة خارجي ومفتاح API.",
                fallbackNoteAr = "البديل الحالي: التحليل البصري للمنتج داخل التطبيق عبر Gemini.",
                baseAvailability = ProviderAvailability.REQUIRES_BILLING,
                metrics = m(ToolsUsageTracker.PROVIDER_VISUAL_SEARCH_EXT),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_IMAGE_GEN_CLOUD,
                categoryAr = "الصور والفيديو",
                titleAr = "توليد الصور السحابي (Imagen / Nano Banana)",
                detailAr = "إنشاء صور عالية الدقة مباشرة من داخل التطبيق.",
                billingNoteAr = "يتطلب ترقية Firebase إلى خطة Blaze المدفوعة.",
                fallbackNoteAr = "البديل الحالي: توليد أوصاف Prompts احترافية جاهزة من الاستوديو.",
                baseAvailability = ProviderAvailability.REQUIRES_BILLING,
                metrics = m(ToolsUsageTracker.PROVIDER_IMAGE_GEN_CLOUD),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_VIDEO_GEN_CLOUD,
                categoryAr = "الصور والفيديو",
                titleAr = "توليد الفيديو السحابي (Veo / Video API)",
                detailAr = "إنتاج مقاطع فيديو بالذكاء الاصطناعي من النص أو الصور.",
                billingNoteAr = "يتطلب خدمة خارجية مدفوعة بموافقة الصانع.",
                fallbackNoteAr = "البديل الحالي: كتابة سيناريو ولوحة مشاهد Storyboard وتعليق صوتي.",
                baseAvailability = ProviderAvailability.REQUIRES_BILLING,
                metrics = m(ToolsUsageTracker.PROVIDER_VIDEO_GEN_CLOUD),
            ),
            GatewayProviderInfo(
                id = ToolsUsageTracker.PROVIDER_SOCIAL_BROKER,
                categoryAr = "المنصات الاجتماعية",
                titleAr = "وسيط OAuth للمنصات (Cloudflare Worker)",
                detailAr = "يدير ربط Facebook وInstagram وTikTok بأمان دون وضع الأسرار داخل APK.",
                billingNoteAr = "مُعد محلياً داخل oauth-broker/ — غير منشور حالياً.",
                fallbackNoteAr = if (brokerUrlConfigured) "تم حفظ عنوان وسيط محلي/مخصص." else "يلزم نشر الخادم وتهيئة تطبيقات Meta/TikTok بموافقة الصانع.",
                baseAvailability = ProviderAvailability.LOCAL_NOT_DEPLOYED,
                metrics = m(ToolsUsageTracker.PROVIDER_SOCIAL_BROKER),
            ),
        )
    }

    fun probeUrlFetcherHealth() {
        scope.launch {
            _uiState.update { it.copy(lastProbedStatus = "جاري اختبار قارئ الروابط الآمن...") }
            val bundle = UniversalSearchHelper.fetchMultipleUrls(listOf("https://example.com"))
            val msg = if (bundle.pages.isNotEmpty()) {
                "نجح فحص قارئ الروابط الآمن: «${bundle.pages.first().title}» (${bundle.pages.first().textContent.length} حرف)."
            } else {
                "تعذر فحص قارئ الروابط: ${bundle.failedUrls.firstOrNull()?.second ?: "تحقق من الاتصال."}"
            }
            _uiState.update { it.copy(lastProbedStatus = msg) }
            onToast(msg)
        }
    }

    fun resetGatewayCounters() {
        ToolsUsageTracker.resetAll()
        onToast("تم تصفير عدادات الاستخدام المحلية.")
    }
}
