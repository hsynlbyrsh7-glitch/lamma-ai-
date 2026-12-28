package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveAiPlan
import com.example.data.ChatMessage
import com.example.data.ContentType
import com.example.data.Conversation
import com.example.data.DialectMode
import com.example.data.LammaAgent
import com.example.data.LammaAiService
import com.example.data.LammaOwnerRepository
import com.example.data.LammaPlatformRepository
import com.example.data.LammaRepository
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.PlannedStep
import com.example.data.ProjectType
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.SmartMemoryEngine
import com.example.data.SocialDraftStatus
import com.example.data.SocialPlatform
import com.example.data.TaskEvaluationInput
import com.example.data.TaskKind
import com.example.data.TaskReportEvaluator
import com.example.data.TaskReportType
import com.example.data.TaskStatus
import com.example.data.ToolRunOutcome
import com.example.data.UiState
import com.example.data.Phase2AiService
import com.example.data.Phase2Router
import com.example.data.SearchScope
import com.example.data.SummarySourceMode
import com.example.data.ToolsUsageTracker
import com.example.data.TranslationLanguage
import com.example.data.CodeLanguage
import com.example.data.CodeStudioHelper
import com.example.data.Phase3To9AiService
import com.example.data.Phase3To9Router
import com.example.data.UniversalSearchHelper
import com.example.data.UrlFetcher
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "LammaViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

enum class AppTab(val route: String) {
    HOME("home"),
    CHAT("chat"),
    AGENTS("agents"),
    AGENT_DETAIL("agent_detail"),
    MEMORY("memory"),
    RESEARCH("research"),
    CONTENT("content"),
    SOCIAL("social"),
    APK_BUILDER("apk_builder"),
    SETTINGS("settings"),
    OWNER_BRAIN("owner_brain"),
    OWNER_SOCIAL_PERMS("owner_social_perms"),
    OWNER_SERVICE_CENTER("owner_service_center"),
    OWNER_REPORTS("owner_reports"),
    MARKETING("marketing"),
    IDEA_LAB("idea_lab"),
    TRANSLATOR("translator"),
    TOOLS_GATEWAY("tools_gateway"),
    AGENT_WORKSPACE("agent_workspace"),
    BUSINESS_HUB("business_hub"),
    CODE_STUDIO("code_studio"),
    AUTOMATIONS("automations"),
    EXECUTIVE_DASHBOARD("executive_dashboard"),
    SECURITY_AUDIT("security_audit"),
    VIDEO_STUDIO("video_studio"),
}

@OptIn(ExperimentalCoroutinesApi::class)
class LammaViewModel(
    private val repository: LammaRepository,
    private val platformRepo: LammaPlatformRepository,
    private val ownerRepo: LammaOwnerRepository,
    private val aiService: LammaAiService,
    private val currentUserId: String,
) : ViewModel() {

    private val _activeTab = MutableStateFlow(AppTab.HOME)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _selectedAgent = MutableStateFlow(LammaAgent.ASSISTANT)
    val selectedAgent: StateFlow<LammaAgent> = _selectedAgent.asStateFlow()

    private val _selectedDialect = MutableStateFlow(DialectMode.LIBYAN)
    val selectedDialect: StateFlow<DialectMode> = _selectedDialect.asStateFlow()

    private val _voiceEnabled = MutableStateFlow(false)
    val voiceEnabled: StateFlow<Boolean> = _voiceEnabled.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText.asStateFlow()

    private val _activePlan = MutableStateFlow<ActiveAiPlan?>(null)
    val activePlan: StateFlow<ActiveAiPlan?> = _activePlan.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingPrompt = MutableStateFlow<String?>(null)
    val pendingPrompt: StateFlow<String?> = _pendingPrompt.asStateFlow()

    private val _autoStartVoice = MutableStateFlow(false)
    val autoStartVoice: StateFlow<Boolean> = _autoStartVoice.asStateFlow()

    private val _serviceControls = MutableStateFlow<Map<String, ServiceControlRecord>>(emptyMap())

    private var lastFailedPrompt: String? = null
    private var activeSendJob: Job? = null

    fun updateServiceControls(records: List<ServiceControlRecord>) {
        _serviceControls.value = records.associateBy { it.serviceId }
    }

    fun isServiceEnabled(serviceId: String): Boolean =
        ServiceGate.isServiceEnabled(serviceId, _serviceControls.value)

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile != null) {
                _selectedDialect.value = profile.dialectMode
                _voiceEnabled.value = profile.voiceEnabled
            }
            UiState.Success(profile)
        }
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Profile stream error", root)
            emit(UiState.Error(root.localizedMessage ?: "تعذر تحميل الملف الشخصي."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Conversations stream error", root)
                emit(UiState.Error(root.localizedMessage ?: "تعذر تحميل المحادثات."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId)
            .map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Memories stream error", root)
                emit(UiState.Error(root.localizedMessage ?: "تعذر تحميل الذاكرة الذكية."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, convId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Messages stream error", root)
                        emit(UiState.Error(root.localizedMessage ?: "تعذر تحميل الرسائل."))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId)
                .onFailure { e -> Log.w(TAG, "ensureUserProfile failed", e) }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun openChat(
        agent: LammaAgent = _selectedAgent.value,
        conversationId: String? = null,
        starterPrompt: String? = null,
        startVoice: Boolean = false,
    ) {
        _selectedAgent.value = agent
        _activeConversationId.value = conversationId
        _aiError.value = null
        _streamingText.value = null
        if (!starterPrompt.isNullOrBlank()) _pendingPrompt.value = starterPrompt
        _autoStartVoice.value = startVoice
        _activeTab.value = AppTab.CHAT
    }

    fun consumePendingPrompt(): String? {
        val value = _pendingPrompt.value
        _pendingPrompt.value = null
        return value
    }

    fun consumeAutoStartVoice(): Boolean {
        val value = _autoStartVoice.value
        _autoStartVoice.value = false
        return value
    }

    fun startNewChat(agent: LammaAgent = _selectedAgent.value) {
        _selectedAgent.value = agent
        _activeConversationId.value = null
        _aiError.value = null
        _streamingText.value = null
        _activePlan.value = null
        _activeTab.value = AppTab.CHAT
    }

    fun openConversation(conversation: Conversation) {
        _selectedAgent.value = conversation.agent
        _selectedDialect.value = conversation.dialectMode
        _activeConversationId.value = conversation.id
        _aiError.value = null
        _streamingText.value = null
        _activeTab.value = AppTab.CHAT
    }

    fun selectAgent(agent: LammaAgent) {
        _selectedAgent.value = agent
    }

    fun updateDialect(dialect: DialectMode) {
        _selectedDialect.value = dialect
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, dialect, _voiceEnabled.value)
                .onSuccess { _statusMessage.value = "تم ضبط الأسلوب: ${dialect.labelAr}" }
                .onFailure { _statusMessage.value = "تعذر حفظ الإعدادات." }
        }
    }

    fun updateVoiceEnabled(enabled: Boolean) {
        _voiceEnabled.value = enabled
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, _selectedDialect.value, enabled)
                .onFailure { _statusMessage.value = "تعذر تحديث إعداد الصوت." }
        }
    }

    fun postMessage(message: String) {
        _statusMessage.value = message
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun dismissPlan() {
        if (_activePlan.value?.running != true) _activePlan.value = null
    }

    fun cancelActiveGeneration() {
        activeSendJob?.cancel()
        activeSendJob = null
        _isSending.value = false
        _streamingText.value = null
        _activePlan.value = _activePlan.value?.copy(running = false, finalNote = "تم إلغاء التنفيذ بطلبك.")
        _statusMessage.value = "تم إلغاء الطلب."
    }

    fun retryLastMessage() {
        val retryPrompt = lastFailedPrompt ?: return
        _aiError.value = null
        sendMessage(retryPrompt)
    }

    fun sendMessage(
        rawText: String,
        attachedImage: Bitmap? = null,
        existingProjects: List<String> = emptyList(),
        onScheduleBackgroundTask: ((taskId: String, title: String, detail: String, delayMinutes: Long) -> Unit)? = null,
    ) {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty() && attachedImage == null) return
        if (_isSending.value) return

        val gate = ServiceGate.checkExecution(
            serviceId = ServiceGate.MAIN_AI,
            controls = _serviceControls.value,
            requiresAi = true,
        )
        if (!gate.allowed) {
            _aiError.value = gate.reasonAr
            _statusMessage.value = gate.reasonAr
            return
        }

        val promptToSend = if (cleanText.isEmpty()) "حلل هذه الصورة واشرحها لي بوضوح." else cleanText
        val agent = _selectedAgent.value
        val dialect = _selectedDialect.value
        val existingHistory = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
        lastFailedPrompt = promptToSend

        activeSendJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val errors = mutableListOf<String>()
            val sources = mutableListOf<String>()
            val toolsUsed = mutableListOf<String>()
            val completedItems = mutableListOf<String>()
            val incompleteItems = mutableListOf<String>()
            var expectedSteps = 1
            var completedSteps = 0
            var replyLength = 0
            var wasCancelled = false
            var verifiablePassed: Int? = null
            var verifiableTotal: Int? = null

            _isSending.value = true
            _aiError.value = null
            _streamingText.value = ""
            _activePlan.value = null

            var convId = _activeConversationId.value
            val isNewConversation = convId.isNullOrBlank()
            val conversationTitle = if (isNewConversation) {
                promptToSend.take(48)
            } else {
                (conversationsState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == convId }?.title ?: promptToSend.take(48)
            }

            try {
                if (convId.isNullOrBlank()) {
                    convId = repository.createConversation(
                        userId = currentUserId,
                        title = conversationTitle,
                        agent = agent,
                        dialect = dialect,
                    ).getOrThrow()
                    _activeConversationId.value = convId
                }

                val activeId = convId
                repository.addMessage(currentUserId, activeId, "user", promptToSend, agent).getOrThrow()

                // Real task planning + tool calling loop for text commands
                val toolNotes = StringBuilder()
                if (attachedImage == null && promptToSend.length >= 10) {
                    val planResult = aiService.planTaskAndTools(promptToSend, dialect)
                    if (planResult.errorMessage != null) {
                        val planErr = "تعذر تخطيط الأدوات تلقائياً: ${planResult.errorMessage}"
                        errors.add(planErr)
                        incompleteItems.add("فشل التخطيط التلقائي للأدوات")
                        _statusMessage.value = planErr
                    }
                    val planSteps = planResult.steps
                    if (planSteps.isNotEmpty() && planSteps.any { it.toolName != "direct_answer" }) {
                        val executableSteps = planSteps.filter { it.toolName != "direct_answer" }
                        expectedSteps = executableSteps.size + 1
                        val mutableSteps = planSteps.toMutableList()
                        _activePlan.value = ActiveAiPlan(goal = promptToSend.take(80), steps = mutableSteps.toList(), running = true)

                        var passedTools = 0
                        var totalTools = 0

                        for (i in mutableSteps.indices) {
                            val step = mutableSteps[i]
                            mutableSteps[i] = step.copy(status = TaskStatus.RUNNING)
                            _activePlan.value = ActiveAiPlan(promptToSend.take(80), mutableSteps.toList(), running = true)

                            val outcome = executeToolStep(
                                step = step,
                                userPrompt = promptToSend,
                                memories = memories,
                                existingProjects = existingProjects,
                                onScheduleBackgroundTask = onScheduleBackgroundTask,
                            )
                            val isDirect = step.toolName == "direct_answer"
                            if (!isDirect) {
                                toolsUsed.add(step.toolName)
                                totalTools++
                            }
                            if (outcome.sourceUrl.isNotBlank()) sources.add(outcome.sourceUrl)

                            val stepStatus = when {
                                isDirect -> TaskStatus.DONE
                                outcome.success -> TaskStatus.DONE
                                else -> TaskStatus.FAILED
                            }
                            mutableSteps[i] = step.copy(status = stepStatus, output = outcome.output)
                            _activePlan.value = ActiveAiPlan(promptToSend.take(80), mutableSteps.toList(), running = true)

                            if (!isDirect) {
                                if (outcome.success) {
                                    passedTools++
                                    completedSteps++
                                    completedItems.add("${step.stepTitle}: ${outcome.output.take(80)}")
                                } else {
                                    errors.add("فشل ${step.toolName}: ${outcome.output.take(120)}")
                                    incompleteItems.add("${step.stepTitle} (${outcome.output.take(80)})")
                                }
                            }
                            toolNotes.appendLine("- أداة [${step.toolName}] (${stepStatus.labelAr}): ${outcome.output}")
                        }
                        if (totalTools > 0) {
                            verifiablePassed = passedTools
                            verifiableTotal = totalTools
                        }
                        platformRepo.addAuditLog(
                            currentUserId,
                            "AI_TOOL_PLAN",
                            "AI",
                            if (errors.isEmpty()) "OK" else "WARN",
                            "نفّذ العقل الرئيسي $passedTools/$totalTools أداة بنجاح."
                        )
                    }
                }

                val replyText = aiService.streamReply(
                    history = existingHistory,
                    userMessage = promptToSend,
                    attachedImage = attachedImage,
                    agent = agent,
                    dialect = dialect,
                    memories = memories,
                    extraContext = if (toolNotes.isNotEmpty()) {
                        "نتائج الأدوات الفعلية التي تم تنفيذها قبل الرد (اذكر النجاحات والإخفاقات بدقة دون تزييف):\n$toolNotes"
                    } else "",
                    onChunk = { accumulated -> _streamingText.value = accumulated },
                )

                if (replyText.isBlank()) {
                    errors.add("لم يرجع المساعد نصاً.")
                    incompleteItems.add("توليد الرد النهائي")
                    _aiError.value = "لم يرجع المساعد رداً. حاول مرة أخرى."
                    return@launch
                }

                replyLength = replyText.length
                completedSteps++
                completedItems.add("تم توليد وحفظ الرد الرئيسي (${replyLength} حرف)")

                repository.addMessage(currentUserId, activeId, "model", replyText, agent).getOrThrow()
                repository.updateConversationMeta(
                    userId = currentUserId,
                    conversationId = activeId,
                    title = conversationTitle,
                    agent = agent,
                    dialect = dialect,
                    lastMessagePreview = replyText.replace('\n', ' ').take(180),
                    messageCount = existingHistory.size.toLong() + 2L,
                )
                lastFailedPrompt = null
                _activePlan.value = _activePlan.value?.copy(
                    running = false,
                    finalNote = if (errors.isEmpty()) "تم تنفيذ الخطة بنجاح." else "اكتملت المحاولة مع ملاحظات/أخطاء (${errors.size})."
                )
            } catch (e: TimeoutCancellationException) {
                errors.add("انتهت مهلة الاتصال بالذكاء الاصطناعي.")
                incompleteItems.add("استكمال رد النموذج قبل انتهاء المهلة")
                Log.e(TAG, "AI generation timed out", e)
                _aiError.value = "انتهت مهلة الاتصال بالذكاء الاصطناعي. تحقق من الإنترنت وحاول مجدداً."
                _activePlan.value = _activePlan.value?.copy(running = false, finalNote = "انتهت المهلة.")
            } catch (e: CancellationException) {
                wasCancelled = true
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage.orEmpty()
                errors.add(message.ifBlank { "خطأ غير معروف أثناء التنفيذ." })
                incompleteItems.add("إكمال الطلب")
                Log.e(TAG, "Failed to send message", e)
                _aiError.value = when {
                    "app check" in message.lowercase() || "403" in message ->
                        "تعذر التحقق من الأمان (App Check). تأكد من تحديث التطبيق وإعادة المحاولة."
                    message.isNotBlank() -> "حدث خطأ: $message"
                    else -> "تعذر إكمال الطلب. حاول مرة أخرى."
                }
                _activePlan.value = _activePlan.value?.copy(running = false, finalNote = "حدث خطأ أثناء التنفيذ.")
            } finally {
                val durationMs = System.currentTimeMillis() - startedAt
                val reportType = when {
                    attachedImage != null -> TaskReportType.FILE_ANALYSIS
                    toolsUsed.contains("fetch_url_summary") -> TaskReportType.RESEARCH
                    toolsUsed.contains("create_social_draft") -> TaskReportType.SOCIAL_POST
                    toolsUsed.contains("create_project") -> TaskReportType.PROJECT
                    else -> TaskReportType.COMMAND
                }
                val evaluated = TaskReportEvaluator.evaluate(
                    TaskEvaluationInput(
                        taskName = promptToSend.take(80),
                        taskType = reportType,
                        section = "CHAT",
                        agentId = agent.id,
                        durationMs = durationMs,
                        expectedSteps = expectedSteps,
                        completedSteps = completedSteps,
                        cancelled = wasCancelled,
                        outputLength = replyLength,
                        errors = errors,
                        sources = sources,
                        toolsUsed = toolsUsed,
                        completedItems = completedItems,
                        incompleteItems = incompleteItems,
                        verifiableChecksPassed = verifiablePassed,
                        verifiableChecksTotal = verifiableTotal,
                    )
                )
                viewModelScope.launch {
                    ownerRepo.saveTaskReport(currentUserId, evaluated)
                }
                _streamingText.value = null
                _isSending.value = false
                activeSendJob = null
            }
        }
    }

    private fun resolveSocialPlatform(platformArg: String, textHint: String): SocialPlatform {
        val raw = platformArg.uppercase().trim()
        SocialPlatform.entries.firstOrNull { it.name == raw }?.let { return it }
        val lower = textHint.lowercase()
        return when {
            "instagram" in lower || "إنستغرام" in lower || "انستغرام" in lower || "انستا" in lower -> SocialPlatform.INSTAGRAM
            "tiktok" in lower || "تيك توك" in lower || "تيكتوك" in lower -> SocialPlatform.TIKTOK
            "youtube" in lower || "يوتيوب" in lower -> SocialPlatform.YOUTUBE
            "telegram" in lower || "تيليغرام" in lower || "تليجرام" in lower || "تلغرام" in lower -> SocialPlatform.TELEGRAM
            else -> SocialPlatform.FACEBOOK
        }
    }

    private fun resolveContentType(typeArg: String, textHint: String): ContentType {
        val raw = typeArg.uppercase().trim()
        ContentType.entries.firstOrNull { it.name == raw }?.let { return it }
        val lower = textHint.lowercase()
        return when {
            "إعلان" in lower || "اعلان" in lower || "ad" in lower -> ContentType.AD_COPY
            "مشاهد" in lower || "ستوري" in lower || "storyboard" in lower -> ContentType.STORYBOARD
            "صوتي" in lower || "تعليق صوتي" in lower || "voice" in lower -> ContentType.VOICEOVER
            "وصف صورة" in lower || "برومبت صورة" in lower || "image" in lower -> ContentType.IMAGE_PROMPT
            "وصف فيديو" in lower || "برومبت فيديو" in lower || "video prompt" in lower -> ContentType.VIDEO_PROMPT
            else -> ContentType.SCRIPT
        }
    }

    private suspend fun executeToolStep(
        step: PlannedStep,
        userPrompt: String,
        memories: List<MemoryItem>,
        existingProjects: List<String>,
        onScheduleBackgroundTask: ((taskId: String, title: String, detail: String, delayMinutes: Long) -> Unit)?,
    ): ToolRunOutcome {
        val toolServiceId = when (step.toolName) {
            "search_memory", "save_memory" -> ServiceGate.LAMMA_BRAIN
            "fetch_url_summary", "universal_search", "smart_summary" -> ServiceGate.RESEARCH_WEB
            "create_content_item", "smart_marketing" -> ServiceGate.CONTENT_STUDIO
            "create_social_draft" -> ServiceGate.SOCIAL_MEDIA
            "schedule_task" -> ServiceGate.BACKGROUND_TASKS
            "idea_lab", "smart_translate", "tools_gateway", "business_hub" -> ServiceGate.MAIN_AI
            "agent_workspace" -> ServiceGate.AGENT_TEAM
            "code_studio" -> ServiceGate.APK_BUILDER
            "automations_hub" -> ServiceGate.BACKGROUND_TASKS
            "executive_dashboard" -> ServiceGate.LAMMA_BRAIN
            "security_audit" -> ServiceGate.FIREBASE_SERVICES
            else -> null
        }
        if (toolServiceId != null) {
            val gate = ServiceGate.checkExecution(toolServiceId, _serviceControls.value)
            if (!gate.allowed) {
                return ToolRunOutcome(step.toolName, false, gate.reasonAr)
            }
        }
        return when (step.toolName) {
            "search_memory" -> {
                val matches = SmartMemoryEngine.searchMemories(
                    query = step.argument,
                    category = null,
                    memories = memories,
                ).take(6)
                if (matches.isEmpty()) {
                    ToolRunOutcome(step.toolName, true, "لا توجد عناصر ذاكرة مطابقة لـ '${step.argument}'.")
                } else {
                    ToolRunOutcome(step.toolName, true, matches.joinToString(" | ") { "${it.title}: ${it.content.take(100)}" })
                }
            }
            "save_memory" -> {
                val content = step.argument.ifBlank { step.stepTitle }
                val res = repository.addMemory(currentUserId, step.stepTitle.take(60), content, MemoryCategory.NOTE)
                if (res.isSuccess) ToolRunOutcome(step.toolName, true, "تم الحفظ في ذاكرة LAMMA_BRAIN.")
                else ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر الحفظ في الذاكرة.")
            }
            "create_project" -> {
                val res = platformRepo.addProject(
                    currentUserId,
                    step.argument.ifBlank { step.stepTitle },
                    ProjectType.GENERAL,
                    "ACTIVE",
                    "تم إنشاؤه من العقل الرئيسي."
                )
                if (res.isSuccess) ToolRunOutcome(step.toolName, true, "تم تسجيل المشروع في قاعدة البيانات.")
                else ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر إنشاء المشروع.")
            }
            "list_projects" -> {
                val msg = if (existingProjects.isEmpty()) "لا توجد مشاريع محفوظة حالياً."
                else "المشاريع المحفوظة: ${existingProjects.take(8).joinToString("، ")}"
                ToolRunOutcome(step.toolName, true, msg)
            }
            "fetch_url_summary" -> {
                val page = UrlFetcher.fetchPage(step.argument)
                page.fold(
                    onSuccess = {
                        ToolRunOutcome(
                            toolName = step.toolName,
                            success = true,
                            output = "تم جلب '${it.title}' (${it.textContent.length} حرف): ${it.textContent.take(600)}",
                            sourceUrl = it.normalizedUrl,
                        )
                    },
                    onFailure = {
                        ToolRunOutcome(step.toolName, false, "تعذر قراءة الرابط: ${it.localizedMessage}")
                    }
                )
            }
            "create_content_item" -> {
                val resolvedType = resolveContentType(step.contentTypeArg, "$userPrompt ${step.stepTitle} ${step.argument}")
                val res = platformRepo.saveContentItem(
                    currentUserId,
                    step.stepTitle.take(80),
                    resolvedType,
                    step.argument.ifBlank { step.stepTitle }
                )
                if (res.isSuccess) {
                    ToolRunOutcome(step.toolName, true, "تم حفظ ${resolvedType.labelAr} في استوديو المحتوى.")
                } else {
                    ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر الحفظ في الاستوديو.")
                }
            }
            "create_social_draft" -> {
                val resolvedPlatform = resolveSocialPlatform(step.platformArg, "$userPrompt ${step.stepTitle} ${step.argument}")
                val res = platformRepo.saveSocialDraft(
                    currentUserId,
                    resolvedPlatform,
                    step.stepTitle.take(80),
                    step.argument.ifBlank { step.stepTitle },
                    "",
                    SocialDraftStatus.DRAFT,
                    ""
                )
                if (res.isSuccess) {
                    ToolRunOutcome(step.toolName, true, "تم إنشاء مسودة منشور لـ ${resolvedPlatform.labelAr} في مركز التواصل.")
                } else {
                    ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر إنشاء مسودة المنشور.")
                }
            }
            "schedule_task" -> {
                val delay = step.delayMinutesArg.coerceIn(1L, 1440L)
                val taskTitle = step.stepTitle.take(100)
                val taskDetail = step.argument.ifBlank { "مهمة مجدولة من العقل الرئيسي" }
                val res = platformRepo.createTask(
                    currentUserId,
                    taskTitle,
                    TaskKind.BACKGROUND,
                    TaskStatus.PENDING,
                    0L,
                    taskDetail
                )
                val taskId = res.getOrNull()
                if (taskId != null) {
                    if (onScheduleBackgroundTask != null) {
                        onScheduleBackgroundTask(taskId, taskTitle, taskDetail, delay)
                        ToolRunOutcome(step.toolName, true, "تم تسجيل المهمة وجدولتها عبر WorkManager بعد $delay دقيقة.")
                    } else {
                        ToolRunOutcome(
                            step.toolName,
                            false,
                            "تم تسجيل المهمة في Firestore فقط؛ تعذر ربط WorkManager من هذا السياق.",
                            isPartial = true,
                        )
                    }
                } else {
                    ToolRunOutcome(step.toolName, false, res.exceptionOrNull()?.localizedMessage ?: "تعذر تسجيل المهمة.")
                }
            }
            "universal_search" -> {
                val urls = UniversalSearchHelper.extractUrls(step.argument.ifBlank { userPrompt })
                val bundle = UniversalSearchHelper.fetchMultipleUrls(urls)
                val out = Phase2AiService(aiService).analyzeUniversalSearch(
                    query = step.argument.ifBlank { userPrompt },
                    scope = if (urls.isNotEmpty()) SearchScope.PRODUCTS_PRICES else SearchScope.WEB,
                    bundle = bundle,
                    dialect = _selectedDialect.value,
                    memories = memories,
                )
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700), sourceUrl = bundle.pages.firstOrNull()?.normalizedUrl.orEmpty())
            }
            "smart_summary" -> {
                val out = Phase2AiService(aiService).smartSummarize(
                    mode = SummarySourceMode.LONG_TEXT,
                    title = step.stepTitle,
                    sourceUrl = "",
                    content = step.argument.ifBlank { userPrompt },
                    focusQuestion = "",
                    dialect = _selectedDialect.value,
                    memories = memories,
                )
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700))
            }
            "smart_marketing" -> {
                val mode = Phase2Router.inferMarketingMode(userPrompt)
                val out = Phase2AiService(aiService).runSmartMarketing(mode, step.argument.ifBlank { userPrompt }, "", "", _selectedDialect.value, memories)
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700))
            }
            "idea_lab" -> {
                val mode = Phase2Router.inferIdeaLabMode(userPrompt)
                val out = Phase2AiService(aiService).runIdeaLab(mode, step.argument.ifBlank { userPrompt }, "", _selectedDialect.value, memories)
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700))
            }
            "smart_translate" -> {
                val out = Phase2AiService(aiService).translateText(
                    text = step.argument.ifBlank { userPrompt },
                    sourceLang = TranslationLanguage.ARABIC_FUSHA,
                    targetLang = TranslationLanguage.ENGLISH,
                    contextHint = "",
                    dialect = _selectedDialect.value,
                )
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700))
            }
            "tools_gateway" -> {
                val p = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_AI_PRIMARY)
                val f = ToolsUsageTracker.snapshotFor(ToolsUsageTracker.PROVIDER_AI_FALLBACK)
                ToolRunOutcome(step.toolName, true, "الرئيسي: ${p.successes} نجاح/${p.failures} فشل | الاحتياطي: ${f.successes}/${f.failures}.")
            }
            "agent_workspace" -> ToolRunOutcome(step.toolName, true, "يمكنك فتح مساحة العمل الكاملة من شاشة الوكلاء > تفاصيل الوكيل.")
            "business_hub" -> {
                val mode = Phase3To9Router.inferBusinessMode(step.argument.ifBlank { userPrompt })
                val out = Phase3To9AiService(aiService).runBusinessAssistant(mode, step.argument.ifBlank { userPrompt }, "", _selectedDialect.value, memories)
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700))
            }
            "code_studio" -> {
                val mode = Phase3To9Router.inferCodeMode(step.argument.ifBlank { userPrompt })
                val findings = CodeStudioHelper.scanSnippet(step.argument.ifBlank { userPrompt })
                val out = Phase3To9AiService(aiService).runCodeAssistant(mode, CodeLanguage.KOTLIN, step.argument.ifBlank { userPrompt }, findings, _selectedDialect.value, memories)
                ToolRunOutcome(step.toolName, out.isNotBlank(), out.take(700))
            }
            "automations_hub" -> ToolRunOutcome(step.toolName, true, "يمكنك جدولة مهام الأتمتة الخلفية مباشرة من شاشة الأتمتة وسير العمل.")
            "executive_dashboard" -> ToolRunOutcome(step.toolName, true, "المؤشرات الفعلية متاحة الآن في شاشة لوحة القيادة التنفيذية (المشاريع: ${existingProjects.size}، الذاكرة: ${memories.size}).")
            "security_audit" -> ToolRunOutcome(step.toolName, true, "افتح مركز الأمان والتدقيق من الرئيسية لعرض حالة App Check والنسخ الاحتياطية وسجل التدقيق.")
            else -> ToolRunOutcome(step.toolName, true, "تجهيز الإجابة المباشرة.")
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) _activeConversationId.value = null
            repository.deleteConversation(currentUserId, conversationId)
                .onSuccess { _statusMessage.value = "تم حذف المحادثة." }
                .onFailure { _statusMessage.value = "تعذر حذف المحادثة." }
        }
    }

    fun saveMemory(
        title: String,
        content: String,
        category: MemoryCategory,
        editingId: String? = null,
    ) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) {
            _statusMessage.value = "الرجاء إدخال العنوان والمحتوى."
            return
        }
        val gate = ServiceGate.checkExecution(ServiceGate.LAMMA_BRAIN, _serviceControls.value)
        if (!gate.allowed) {
            _statusMessage.value = gate.reasonAr
            return
        }
        val existingMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
        if (SmartMemoryEngine.isDuplicate(cleanTitle, cleanContent, existingMemories, ignoreId = editingId)) {
            _statusMessage.value = "هذه المعلومة محفوظة مسبقاً في ذاكرة LAMMA_BRAIN (تم منع التكرار)."
            return
        }
        viewModelScope.launch {
            val result = if (editingId.isNullOrBlank()) {
                repository.addMemory(currentUserId, cleanTitle, cleanContent, category)
            } else {
                repository.updateMemory(currentUserId, editingId, cleanTitle, cleanContent, category)
            }
            result
                .onSuccess {
                    _statusMessage.value = if (editingId == null) "تم حفظ المعلومة في ذاكرة LAMMA_BRAIN" else "تم تحديث الذاكرة الذكية"
                }
                .onFailure { _statusMessage.value = "تعذر حفظ الذاكرة." }
        }
    }

    fun deleteMemory(memoryId: String) {
        val gate = ServiceGate.checkExecution(ServiceGate.LAMMA_BRAIN, _serviceControls.value)
        if (!gate.allowed) {
            _statusMessage.value = gate.reasonAr
            return
        }
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, memoryId)
                .onSuccess { _statusMessage.value = "تم حذف المعلومة من الذاكرة." }
                .onFailure { _statusMessage.value = "تعذر حذف المعلومة." }
        }
    }
}
