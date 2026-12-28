package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminStatus
import com.example.data.AgentTeam
import com.example.data.AuditLogEntry
import com.example.data.ContentItem
import com.example.data.ContentType
import com.example.data.DiagnosticReport
import com.example.data.DialectMode
import com.example.data.InspectedProject
import com.example.data.LammaAgent
import com.example.data.LammaAiService
import com.example.data.LammaBrainTransfer
import com.example.data.LammaOwnerRepository
import com.example.data.LammaPlatformRepository
import com.example.data.LammaRepository
import com.example.data.LammaTask
import com.example.data.LammaTaskWorker
import com.example.data.LocalBackupInfo
import com.example.data.LocalBackupStore
import com.example.data.MemoryItem
import com.example.data.MultiAgentEngine
import com.example.data.OwnerActionType
import com.example.data.OwnerCommandProposal
import com.example.data.ProjectRecord
import com.example.data.ProjectType
import com.example.data.ResearchItem
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.ServiceGateDecision
import com.example.data.ServiceRuntimeState
import com.example.data.ServiceTestState
import com.example.data.SmartMemoryEngine
import com.example.data.SocialConnectionRecord
import com.example.data.SocialConnectionStatus
import com.example.data.SocialDraft
import com.example.data.SocialDraftStatus
import com.example.data.SocialPlatform
import com.example.data.SystemDiagnostics
import com.example.data.TaskEvaluationInput
import com.example.data.TaskKind
import com.example.data.TaskReport
import com.example.data.TaskReportEvaluator
import com.example.data.TaskReportType
import com.example.data.TaskStatus
import com.example.data.TeamMemberConfig
import com.example.data.TeamRunState
import com.example.data.UniversalExecutionState
import com.example.data.UniversalTaskEngine
import com.example.data.BrokerPublishRequest
import com.example.data.UrlFetcher
import com.example.data.ZipProjectInspector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

private const val PLATFORM_STOP_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class PlatformViewModel(
    private val coreRepo: LammaRepository,
    private val repo: LammaPlatformRepository,
    private val ownerRepo: LammaOwnerRepository,
    private val aiService: LammaAiService,
    private val currentUserId: String,
    private val onToast: (String) -> Unit,
    private val auth: FirebaseAuth = Firebase.auth,
) : ViewModel() {

    private val teamEngine = MultiAgentEngine(aiService)
    private var teamJob: Job? = null
    private var lastTeamMembers: List<TeamMemberConfig> = emptyList()
    private var universalJob: Job? = null

    val phase2: Phase2Coordinator by lazy {
        Phase2Coordinator(
            scope = viewModelScope,
            coreRepo = coreRepo,
            platformRepo = repo,
            aiService = aiService,
            currentUserId = currentUserId,
            controlsProvider = { controlsMap() },
            onToast = onToast,
        )
    }

    val phase3To9: Phase3To9Coordinator by lazy {
        Phase3To9Coordinator(
            scope = viewModelScope,
            coreRepo = coreRepo,
            platformRepo = repo,
            aiService = aiService,
            currentUserId = currentUserId,
            controlsProvider = { controlsMap() },
            onToast = onToast,
        )
    }

    val socialHub: SocialHubCoordinator by lazy {
        SocialHubCoordinator(
            scope = viewModelScope,
            platformRepo = repo,
            aiService = aiService,
            currentUserId = currentUserId,
            onToast = onToast,
        )
    }

    private var adminObserverJob: Job? = null
    private var adminCheckJob: Job? = null

    private val _adminStatus = MutableStateFlow(
        AdminStatus(
            isOwner = false,
            checked = false,
            databaseId = repo.databaseId,
            documentPath = "admins/$currentUserId",
            isRefreshing = true,
        )
    )
    val adminStatus: StateFlow<AdminStatus> = _adminStatus.asStateFlow()

    private val adminAuthListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val liveUid = firebaseAuth.currentUser?.uid?.takeIf { it.isNotBlank() }
        when {
            liveUid == null -> {
                adminObserverJob?.cancel()
                adminCheckJob?.cancel()
                _adminStatus.value = AdminStatus(
                    isOwner = false,
                    checked = true,
                    error = "لا توجد جلسة FirebaseAuth.currentUser نشطة حالياً.",
                    errorCode = "NO_AUTH_SESSION",
                    databaseId = repo.databaseId,
                    documentPath = "admins/{uid}",
                    isRefreshing = false,
                    checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                )
            }
            liveUid != currentUserId -> {
                adminObserverJob?.cancel()
                adminCheckJob?.cancel()
                _adminStatus.value = AdminStatus(
                    isOwner = false,
                    checked = true,
                    error = "تعارض UID بين واجهة التطبيق وجلسة FirebaseAuth.currentUser الحالية.",
                    errorCode = "UID_MISMATCH",
                    databaseId = repo.databaseId,
                    documentPath = "admins/$liveUid",
                    isRefreshing = false,
                    checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                )
            }
            _adminStatus.value.errorCode == "NO_AUTH_SESSION" || !_adminStatus.value.checked -> {
                // Auth session just became ready matching currentUserId: trigger sequential verified check.
                refreshAdminStatus(forceTokenRefresh = false, userInitiated = false)
            }
        }
    }

    init {
        auth.addAuthStateListener(adminAuthListener)
        val initialLiveUid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        if (initialLiveUid == null) {
            _adminStatus.value = AdminStatus(
                isOwner = false,
                checked = true,
                error = "بانتظار اكتمال تسجيل الدخول إلى FirebaseAuth.currentUser قبل فحص الصانع.",
                errorCode = "NO_AUTH_SESSION",
                databaseId = repo.databaseId,
                documentPath = "admins/{uid}",
                isRefreshing = false,
                checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
            )
        } else if (initialLiveUid != currentUserId) {
            _adminStatus.value = AdminStatus(
                isOwner = false,
                checked = true,
                error = "تعارض UID بين واجهة التطبيق وجلسة FirebaseAuth.currentUser الحالية.",
                errorCode = "UID_MISMATCH",
                databaseId = repo.databaseId,
                documentPath = "admins/$initialLiveUid",
                isRefreshing = false,
                checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
            )
        } else {
            // Sequential: run ID-token-verified server check FIRST, then start live listener.
            refreshAdminStatus(forceTokenRefresh = false, userInitiated = false)
        }
    }

    override fun onCleared() {
        auth.removeAuthStateListener(adminAuthListener)
        adminObserverJob?.cancel()
        adminCheckJob?.cancel()
        super.onCleared()
    }

    private fun startAdminObserver(verifiedUid: String) {
        adminObserverJob?.cancel()
        adminObserverJob = viewModelScope.launch {
            repo.observeAdminStatus(verifiedUid).collect { next ->
                val current = _adminStatus.value
                // Never let a stale negative offline-cache snapshot overwrite a verified server owner result
                // or hide an explicit server error captured by fetchAdminStatusFromServer.
                if (next.fromCache && !next.isOwner && current.checked && !current.fromCache && (current.isOwner || !current.error.isNullOrBlank())) {
                    return@collect
                }
                _adminStatus.value = next.copy(isRefreshing = adminCheckJob?.isActive == true)
            }
        }
    }

    /**
     * Forces a fresh check against the Firestore server (bypassing stale local cache),
     * always deriving the target UID strictly from live FirebaseAuth.currentUser and
     * verifying its ID token BEFORE querying Firestore or starting the live listener.
     */
    fun refreshAdminStatus(
        forceTokenRefresh: Boolean = true,
        userInitiated: Boolean = true,
    ) {
        val liveUid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        if (liveUid == null) {
            adminObserverJob?.cancel()
            adminCheckJob?.cancel()
            val blocked = AdminStatus(
                isOwner = false,
                checked = true,
                error = "لا توجد جلسة FirebaseAuth.currentUser نشطة؛ تم منع فحص الصانع قبل اكتمال المصادقة.",
                errorCode = "NO_AUTH_SESSION",
                databaseId = repo.databaseId,
                documentPath = "admins/{uid}",
                isRefreshing = false,
                checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                runtimeUid = "",
                fullReadPath = "databases/${repo.databaseId.ifBlank { "(default)" }}/documents/admins/{uid}",
                snapExists = null,
                rawFirebaseError = "FirebaseAuth.currentUser is null or blank",
            )
            _adminStatus.value = blocked
            if (userInitiated) onToast(blocked.denialMessageAr())
            return
        }
        if (liveUid != currentUserId) {
            adminObserverJob?.cancel()
            adminCheckJob?.cancel()
            val mismatch = AdminStatus(
                isOwner = false,
                checked = true,
                error = "تعارض UID بين واجهة التطبيق وجلسة FirebaseAuth.currentUser الحالية.",
                errorCode = "UID_MISMATCH",
                databaseId = repo.databaseId,
                documentPath = "admins/$liveUid",
                isRefreshing = false,
                checkedAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                runtimeUid = liveUid,
                fullReadPath = "databases/${repo.databaseId.ifBlank { "(default)" }}/documents/admins/$liveUid",
                snapExists = null,
                rawFirebaseError = "Expected=$currentUserId, live=$liveUid",
            )
            _adminStatus.value = mismatch
            if (userInitiated) onToast(mismatch.denialMessageAr())
            return
        }

        adminCheckJob?.cancel()
        adminCheckJob = viewModelScope.launch {
            _adminStatus.update {
                it.copy(
                    isRefreshing = true,
                    databaseId = repo.databaseId,
                    documentPath = "admins/$liveUid",
                    runtimeUid = liveUid,
                )
            }
            var serverResult = repo.fetchAdminStatusFromServer(
                userId = liveUid,
                forceTokenRefresh = forceTokenRefresh,
            )
            // On cold start/reopen, retry once with a forced ID token refresh if rejected.
            if (
                !forceTokenRefresh &&
                !serverResult.isOwner &&
                serverResult.errorCode in setOf("UNAUTHENTICATED", "PERMISSION_DENIED", "TOKEN_VERIFY_FAILED")
            ) {
                serverResult = repo.fetchAdminStatusFromServer(
                    userId = liveUid,
                    forceTokenRefresh = true,
                )
            }
            _adminStatus.value = serverResult.copy(isRefreshing = false)
            // Only attach the live listener when FirebaseAuth.currentUser is still valid & matches.
            if (auth.currentUser?.uid == liveUid && serverResult.errorCode !in setOf("NO_AUTH_SESSION", "UID_MISMATCH", "INVALID_UID_FORMAT")) {
                startAdminObserver(liveUid)
            }
            if (userInitiated) {
                if (serverResult.isOwner) {
                    val roleSuffix = serverResult.role.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    onToast("تم التحقق من صلاحية الصانع بنجاح$roleSuffix.")
                } else {
                    onToast(serverResult.denialMessageAr())
                }
            }
        }
    }

    val teams: StateFlow<List<AgentTeam>> = repo.observeTeams(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val projects: StateFlow<List<ProjectRecord>> = repo.observeProjects(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val researchItems: StateFlow<List<ResearchItem>> = repo.observeResearch(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val contentItems: StateFlow<List<ContentItem>> = repo.observeContentItems(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val socialDrafts: StateFlow<List<SocialDraft>> = repo.observeSocialDrafts(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val tasks: StateFlow<List<LammaTask>> = repo.observeTasks(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntry>> = repo.observeAuditLogs(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    // V2.1: Owner-only social connections & service controls (subscribe only when verified admin)
    val socialConnections: StateFlow<List<SocialConnectionRecord>> = adminStatus
        .flatMapLatest { status ->
            if (status.isOwner) ownerRepo.observeSocialConnections(currentUserId).catch { emit(emptyList()) }
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    val serviceControls: StateFlow<List<ServiceControlRecord>> = adminStatus
        .flatMapLatest { status ->
            if (status.isOwner) ownerRepo.observeServiceControls(currentUserId).catch { emit(emptyList()) }
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    // V2.1: Deterministic task performance reports
    val taskReports: StateFlow<List<TaskReport>> = ownerRepo.observeTaskReports(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PLATFORM_STOP_MS), emptyList())

    // Multi-Agent Runner State
    private val _teamRunState = MutableStateFlow<TeamRunState?>(null)
    val teamRunState: StateFlow<TeamRunState?> = _teamRunState.asStateFlow()

    // Research State
    private val _isResearchBusy = MutableStateFlow(false)
    val isResearchBusy: StateFlow<Boolean> = _isResearchBusy.asStateFlow()
    private val _latestResearchOutput = MutableStateFlow<String?>(null)
    val latestResearchOutput: StateFlow<String?> = _latestResearchOutput.asStateFlow()
    private val _latestResearchUrl = MutableStateFlow("")
    val latestResearchUrl: StateFlow<String> = _latestResearchUrl.asStateFlow()
    private val _latestResearchTitle = MutableStateFlow("")
    val latestResearchTitle: StateFlow<String> = _latestResearchTitle.asStateFlow()

    // Content Studio State
    private val _isContentBusy = MutableStateFlow(false)
    val isContentBusy: StateFlow<Boolean> = _isContentBusy.asStateFlow()
    private val _contentOutput = MutableStateFlow("")
    val contentOutput: StateFlow<String> = _contentOutput.asStateFlow()

    // Social Center State
    private val _isSocialBusy = MutableStateFlow(false)
    val isSocialBusy: StateFlow<Boolean> = _isSocialBusy.asStateFlow()
    private val _socialGeneratedCaption = MutableStateFlow("")
    val socialGeneratedCaption: StateFlow<String> = _socialGeneratedCaption.asStateFlow()

    // APK Builder / Import State
    private val _isProjectBusy = MutableStateFlow(false)
    val isProjectBusy: StateFlow<Boolean> = _isProjectBusy.asStateFlow()
    private val _inspectedProject = MutableStateFlow<InspectedProject?>(null)
    val inspectedProject: StateFlow<InspectedProject?> = _inspectedProject.asStateFlow()
    private val _aiCodeReview = MutableStateFlow("")
    val aiCodeReview: StateFlow<String> = _aiCodeReview.asStateFlow()

    // Owner Brain & Diagnostics State
    private val _isOwnerBusy = MutableStateFlow(false)
    val isOwnerBusy: StateFlow<Boolean> = _isOwnerBusy.asStateFlow()
    private val _ownerProposal = MutableStateFlow<OwnerCommandProposal?>(null)
    val ownerProposal: StateFlow<OwnerCommandProposal?> = _ownerProposal.asStateFlow()
    private val _isDiagnosticsBusy = MutableStateFlow(false)
    val isDiagnosticsBusy: StateFlow<Boolean> = _isDiagnosticsBusy.asStateFlow()
    private val _latestDiagnosticReport = MutableStateFlow<DiagnosticReport?>(null)
    val latestDiagnosticReport: StateFlow<DiagnosticReport?> = _latestDiagnosticReport.asStateFlow()

    // V2.2: Universal Task Execution & Safe Rotating Local Backups
    private val _universalState = MutableStateFlow<UniversalExecutionState?>(null)
    val universalState: StateFlow<UniversalExecutionState?> = _universalState.asStateFlow()
    private val _localBackups = MutableStateFlow<List<LocalBackupInfo>>(emptyList())
    val localBackups: StateFlow<List<LocalBackupInfo>> = _localBackups.asStateFlow()
    private val _xGeneratedCaption = MutableStateFlow("")
    val xGeneratedCaption: StateFlow<String> = _xGeneratedCaption.asStateFlow()

    // V2.3: Real Social OAuth & Encrypted Token State (delegated to SocialOAuthCoordinator)
    private val socialCoordinator = SocialOAuthCoordinator(
        scope = viewModelScope,
        repo = repo,
        ownerRepo = ownerRepo,
        currentUserId = currentUserId,
        isOwnerProvider = { adminStatus.value.isOwner },
        serviceControlsProvider = { controlsMap() },
        onCheckPlatform = { ctx, plat -> checkSocialConnection(ctx, plat) },
        onToast = onToast,
    )
    val socialOAuthState: StateFlow<SocialOAuthUiState> = socialCoordinator.state

    private fun recordReport(input: TaskEvaluationInput) {
        val evaluated = TaskReportEvaluator.evaluate(input)
        viewModelScope.launch {
            ownerRepo.saveTaskReport(currentUserId, evaluated)
        }
    }

    private fun controlsMap(): Map<String, ServiceControlRecord> =
        serviceControls.value.associateBy { it.serviceId }

    fun isServiceEnabled(serviceId: String): Boolean =
        ServiceGate.isServiceEnabled(serviceId, controlsMap())

    private fun requireService(serviceId: String, requiresAi: Boolean = false): ServiceGateDecision {
        val decision = ServiceGate.checkExecution(
            serviceId = serviceId,
            controls = controlsMap(),
            requiresAi = requiresAi,
        )
        if (!decision.allowed) {
            onToast(decision.reasonAr)
        }
        return decision
    }

    // ---- Multi-Agent Teams ----
    fun runMultiAgentGoal(
        teamName: String,
        goal: String,
        members: List<TeamMemberConfig>,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        if (goal.isBlank() || _teamRunState.value?.running == true) return
        if (!requireService(ServiceGate.AGENT_TEAM, requiresAi = true).allowed) return
        lastTeamMembers = members
        teamJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val taskId = repo.createTask(
                currentUserId,
                "فريق $teamName: ${goal.take(50)}",
                TaskKind.AGENT_RUN,
                TaskStatus.RUNNING,
                10L,
                "بدأ تشغيل الفريق..."
            ).getOrNull()

            var wasCancelled = false
            var finalState: TeamRunState? = null
            try {
                finalState = teamEngine.runTeam(teamName, goal, members, dialect, memories) { st ->
                    _teamRunState.value = st
                }
                val ok = finalState.error == null
                if (taskId != null) {
                    repo.updateTaskStatus(
                        currentUserId,
                        taskId,
                        if (ok) TaskStatus.DONE else TaskStatus.FAILED,
                        100L,
                        finalState.finalSynthesis.ifBlank { finalState.error ?: "انتهى التشغيل." }.take(4000),
                    )
                }
                repo.addAuditLog(currentUserId, "AGENT_TEAM_RUN", "AGENTS", if (ok) "OK" else "WARN", "تشغيل $teamName.")
            } catch (e: CancellationException) {
                wasCancelled = true
                if (taskId != null) repo.updateTaskStatus(currentUserId, taskId, TaskStatus.CANCELLED, 0L, "تم الإلغاء.")
                throw e
            } finally {
                val st = finalState ?: _teamRunState.value
                val totalSteps = maxOf(members.size, st?.steps?.size ?: 1)
                val doneSteps = st?.steps?.count { it.status == TaskStatus.DONE } ?: 0
                val stepErrors = st?.steps?.mapNotNull { it.error.takeIf(String::isNotBlank) }.orEmpty()
                val doneItems = st?.steps?.filter { it.status == TaskStatus.DONE }?.map { "وكيل ${it.nameAr}" }.orEmpty()
                val missingItems = st?.steps?.filter { it.status != TaskStatus.DONE }?.map { "وكيل ${it.nameAr}" }.orEmpty()
                recordReport(
                    TaskEvaluationInput(
                        taskName = "فريق $teamName: ${goal.take(55)}",
                        taskType = TaskReportType.AGENT_TEAM,
                        section = "AGENTS",
                        agentId = LammaAgent.ORCHESTRATOR.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = totalSteps,
                        completedSteps = doneSteps,
                        cancelled = wasCancelled,
                        outputLength = st?.finalSynthesis?.length ?: 0,
                        errors = stepErrors + listOfNotNull(st?.error?.takeIf(String::isNotBlank)),
                        toolsUsed = members.map { it.roleId },
                        completedItems = doneItems,
                        incompleteItems = missingItems,
                        verifiableChecksPassed = doneSteps,
                        verifiableChecksTotal = totalSteps,
                    )
                )
            }
        }
    }

    fun cancelTeamRun() {
        teamJob?.cancel()
        teamJob = null
        _teamRunState.value = _teamRunState.value?.copy(running = false, error = "تم إلغاء التشغيل.")
    }

    fun retryAgentStep(stepIndex: Int, dialect: DialectMode, memories: List<MemoryItem>) {
        val current = _teamRunState.value ?: return
        if (current.running || stepIndex !in current.steps.indices) return
        if (!requireService(ServiceGate.AGENT_TEAM, requiresAi = true).allowed) return
        val member = lastTeamMembers.getOrNull(stepIndex)
            ?: TeamMemberConfig(current.steps[stepIndex].roleId, current.steps[stepIndex].nameAr, "")
        teamJob = viewModelScope.launch {
            teamEngine.retrySingleStep(current, stepIndex, member, dialect, memories) { updated ->
                _teamRunState.value = updated
            }
        }
    }

    fun saveCustomTeam(name: String, description: String, members: List<TeamMemberConfig>, editingId: String? = null) {
        if (!requireService(ServiceGate.AGENT_TEAM).allowed) return
        viewModelScope.launch {
            repo.saveTeam(currentUserId, name, description, members, editingId)
                .onSuccess {
                    onToast(if (editingId == null) "تم حفظ الفريق الجديد." else "تم تحديث الفريق بنجاح.")
                    repo.addAuditLog(currentUserId, if (editingId == null) "CREATE_TEAM" else "UPDATE_TEAM", "AGENTS", "OK", name)
                }
                .onFailure { onToast(it.localizedMessage ?: "تعذر حفظ الفريق.") }
        }
    }

    fun deleteCustomTeam(teamId: String) {
        if (!requireService(ServiceGate.AGENT_TEAM).allowed) return
        viewModelScope.launch {
            repo.deleteTeam(currentUserId, teamId)
                .onSuccess { onToast("تم حذف الفريق.") }
                .onFailure { onToast("تعذر حذف الفريق.") }
        }
    }

    // ---- Research & Internet ----
    fun fetchAndSummarizeUrl(url: String, question: String, dialect: DialectMode) {
        if (url.isBlank() || _isResearchBusy.value) return
        if (!requireService(ServiceGate.RESEARCH_WEB, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var fetchedUrl = ""
            var outputLen = 0
            var fetchOk = false
            _isResearchBusy.value = true
            _latestResearchOutput.value = null
            try {
                val page = UrlFetcher.fetchPage(url).getOrThrow()
                fetchOk = true
                fetchedUrl = page.normalizedUrl
                _latestResearchUrl.value = page.normalizedUrl
                _latestResearchTitle.value = page.title
                val summary = aiService.summarizePage(page, question, dialect)
                outputLen = summary.length
                _latestResearchOutput.value = summary
                repo.addAuditLog(currentUserId, "URL_SUMMARY", "RESEARCH", "OK", page.normalizedUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذر قراءة الرابط."
                _latestResearchOutput.value = "تعذر قراءة أو تلخيص الرابط: $errorMsg"
            } finally {
                _isResearchBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "تلخيص رابط: ${url.take(60)}",
                        taskType = TaskReportType.RESEARCH,
                        section = "RESEARCH",
                        agentId = LammaAgent.RESEARCH.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 2,
                        completedSteps = (if (fetchOk) 1 else 0) + (if (outputLen > 0) 1 else 0),
                        outputLength = outputLen,
                        errors = listOfNotNull(errorMsg),
                        sources = listOfNotNull(fetchedUrl.takeIf(String::isNotBlank)),
                        toolsUsed = listOf("fetch_url_summary"),
                        completedItems = buildList {
                            if (fetchOk) add("جلب صفحة HTTPS بنجاح")
                            if (outputLen > 0) add("تلخيص المحتوى")
                        },
                        incompleteItems = buildList {
                            if (!fetchOk) add("فشل جلب الرابط")
                            if (outputLen == 0) add("فشل التلخيص")
                        },
                        verifiableChecksPassed = (if (fetchOk) 1 else 0) + (if (outputLen > 0) 1 else 0),
                        verifiableChecksTotal = 2,
                    )
                )
            }
        }
    }

    fun analyzeResearchImage(bitmap: Bitmap, question: String, dialect: DialectMode) {
        if (_isResearchBusy.value) return
        if (!requireService(ServiceGate.RESEARCH_WEB, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var outputLen = 0
            _isResearchBusy.value = true
            _latestResearchTitle.value = "تحليل صورة"
            _latestResearchUrl.value = ""
            try {
                val prompt = question.ifBlank { "حلل هذه الصورة بالتفصيل واستخرج أهم المعلومات منها." }
                val res = aiService.generateSingleTurn(prompt, LammaAgent.RESEARCH, dialect, attachedImage = bitmap)
                outputLen = res.length
                _latestResearchOutput.value = res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذر تحليل الصورة."
                _latestResearchOutput.value = "تعذر تحليل الصورة: $errorMsg"
            } finally {
                _isResearchBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "تحليل صورة بحثية",
                        taskType = TaskReportType.FILE_ANALYSIS,
                        section = "RESEARCH",
                        agentId = LammaAgent.RESEARCH.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (outputLen > 0) 1 else 0,
                        outputLength = outputLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("vision_analysis"),
                    )
                )
            }
        }
    }

    fun compareResearchNotes(first: String, second: String, dialect: DialectMode) {
        if (first.isBlank() || second.isBlank() || _isResearchBusy.value) return
        if (!requireService(ServiceGate.RESEARCH_WEB, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var outputLen = 0
            _isResearchBusy.value = true
            _latestResearchTitle.value = "مقارنة معلومات"
            _latestResearchUrl.value = ""
            try {
                val prompt = "قارن بين المعلومتين/المصدرين التاليين في نقاط واضحة (التشابه، الاختلاف، الخلاصة):\n(1): $first\n(2): $second"
                val res = aiService.generateSingleTurn(prompt, LammaAgent.RESEARCH, dialect)
                outputLen = res.length
                _latestResearchOutput.value = res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذرت المقارنة."
                _latestResearchOutput.value = "تعذرت المقارنة: $errorMsg"
            } finally {
                _isResearchBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "مقارنة معلومات/مصادر",
                        taskType = TaskReportType.RESEARCH,
                        section = "RESEARCH",
                        agentId = LammaAgent.RESEARCH.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (outputLen > 0) 1 else 0,
                        outputLength = outputLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("compare_notes"),
                    )
                )
            }
        }
    }

    fun saveResearchResult(sourceType: String) {
        val summary = _latestResearchOutput.value?.trim().orEmpty()
        if (summary.isEmpty()) return
        if (!requireService(ServiceGate.RESEARCH_WEB).allowed) return
        viewModelScope.launch {
            repo.addResearch(
                currentUserId,
                _latestResearchTitle.value.ifBlank { "ملخص بحث" },
                _latestResearchUrl.value,
                summary,
                sourceType
            ).onSuccess { onToast("تم حفظ البحث في قاعدة البيانات.") }
                .onFailure { onToast("تعذر حفظ البحث.") }
        }
    }

    fun deleteResearchItem(id: String) {
        if (!requireService(ServiceGate.RESEARCH_WEB).allowed) return
        viewModelScope.launch { repo.deleteResearch(currentUserId, id) }
    }

    // ---- Content Studio ----
    fun generateContent(type: ContentType, topic: String, dialect: DialectMode) {
        if (topic.isBlank() || _isContentBusy.value) return
        if (!requireService(ServiceGate.CONTENT_STUDIO, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var outputLen = 0
            _isContentBusy.value = true
            try {
                val result = aiService.generateContentPiece(type, topic, dialect)
                outputLen = result.length
                _contentOutput.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذر توليد المحتوى."
                onToast("تعذر توليد المحتوى: $errorMsg")
            } finally {
                _isContentBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "${type.labelAr}: ${topic.take(50)}",
                        taskType = TaskReportType.OTHER,
                        section = "CONTENT",
                        agentId = LammaAgent.VIDEO.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (outputLen > 0) 1 else 0,
                        outputLength = outputLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("content_studio_${type.name.lowercase()}"),
                    )
                )
            }
        }
    }

    fun saveContentToLibrary(title: String, type: ContentType, body: String) {
        if (body.isBlank()) return
        if (!requireService(ServiceGate.CONTENT_STUDIO).allowed) return
        viewModelScope.launch {
            repo.saveContentItem(currentUserId, title.ifBlank { type.labelAr }, type, body)
                .onSuccess { onToast("تم الحفظ في مكتبة الاستوديو.") }
                .onFailure { onToast("تعذر حفظ المحتوى.") }
        }
    }

    fun deleteContentItem(id: String) {
        if (!requireService(ServiceGate.CONTENT_STUDIO).allowed) return
        viewModelScope.launch { repo.deleteContentItem(currentUserId, id) }
    }

    // ---- Social Center ----
    fun generateSocialCaption(platform: SocialPlatform, idea: String, dialect: DialectMode) {
        if (idea.isBlank() || _isSocialBusy.value) return
        if (!requireService(ServiceGate.SOCIAL_MEDIA, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var outputLen = 0
            _isSocialBusy.value = true
            try {
                val result = aiService.formatSocialPost(platform, idea, dialect)
                outputLen = result.length
                _socialGeneratedCaption.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذر صياغة المنشور."
                onToast("تعذر صياغة المنشور: $errorMsg")
            } finally {
                _isSocialBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "منشور ${platform.labelAr}: ${idea.take(45)}",
                        taskType = TaskReportType.SOCIAL_POST,
                        section = "SOCIAL",
                        agentId = LammaAgent.MARKETING.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (outputLen > 0) 1 else 0,
                        outputLength = outputLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("social_format_${platform.name.lowercase()}"),
                    )
                )
            }
        }
    }

    fun saveSocialDraft(
        context: Context,
        platform: SocialPlatform,
        title: String,
        caption: String,
        mediaNote: String,
        scheduleMinutes: Long,
    ) {
        if (caption.isBlank()) {
            onToast("اكتب نص المنشور أولاً.")
            return
        }
        if (!requireService(ServiceGate.SOCIAL_MEDIA).allowed) return
        if (scheduleMinutes > 0 && !requireService(ServiceGate.BACKGROUND_TASKS).allowed) return
        viewModelScope.launch {
            val status = if (scheduleMinutes > 0) SocialDraftStatus.SCHEDULED_LOCAL else SocialDraftStatus.DRAFT
            val label = if (scheduleMinutes > 0) "تذكير محلي بعد $scheduleMinutes د" else ""
            repo.saveSocialDraft(currentUserId, platform, title, caption, mediaNote, status, label)
                .onSuccess {
                    if (scheduleMinutes > 0) {
                        val taskId = repo.createTask(
                            currentUserId,
                            "تذكير نشر ${platform.labelAr}: ${title.take(40)}",
                            TaskKind.BACKGROUND,
                            TaskStatus.PENDING,
                            0L,
                            caption.take(300)
                        ).getOrNull()
                        if (taskId != null) {
                            LammaTaskWorker.schedule(
                                context,
                                currentUserId,
                                taskId,
                                "موعد نشر على ${platform.labelAr}",
                                title.ifBlank { caption.take(80) },
                                scheduleMinutes
                            )
                        }
                    }
                    repo.addAuditLog(currentUserId, "SOCIAL_DRAFT", "SOCIAL", "OK", "${platform.labelAr}: $title")
                    onToast(if (scheduleMinutes > 0) "تمت الجدولة المحلية بنجاح." else "تم حفظ المسودة.")
                }
                .onFailure { onToast("تعذر حفظ المسودة.") }
        }
    }

    fun markSocialDraftShared(draftId: String) {
        if (!requireService(ServiceGate.SOCIAL_MEDIA).allowed) return
        viewModelScope.launch {
            repo.updateSocialDraftStatus(currentUserId, draftId, SocialDraftStatus.SHARED)
            repo.addAuditLog(currentUserId, "SOCIAL_SHARE_HANDOFF", "SOCIAL", "OK", draftId)
        }
    }

    fun deleteSocialDraft(draftId: String) {
        if (!requireService(ServiceGate.SOCIAL_MEDIA).allowed) return
        viewModelScope.launch { repo.deleteSocialDraft(currentUserId, draftId) }
    }

    // ---- APK Builder (Import Existing Project ZIP Only) ----
    fun importProjectZip(context: Context, uri: Uri, displayName: String) {
        if (_isProjectBusy.value) return
        if (!requireService(ServiceGate.APK_BUILDER).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var ok = false
            var summaryLen = 0
            _isProjectBusy.value = true
            _aiCodeReview.value = ""
            try {
                val inspected = ZipProjectInspector.inspectZip(context, uri, displayName).getOrThrow()
                _inspectedProject.value = inspected
                val summary = inspected.buildSummaryText()
                summaryLen = summary.length
                ok = true
                repo.addProject(currentUserId, displayName, ProjectType.APK_IMPORT, "REVIEWED", summary)
                repo.addAuditLog(currentUserId, "APK_ZIP_IMPORT", "APK_BUILDER", "OK", displayName)
                onToast("تم فحص المشروع المستورد بنجاح.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذر فحص الأرشيف."
                onToast("تعذر فحص الأرشيف: $errorMsg")
            } finally {
                _isProjectBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "استيراد وفحص مشروع ZIP: ${displayName.take(40)}",
                        taskType = TaskReportType.FILE_ANALYSIS,
                        section = "APK_BUILDER",
                        agentId = LammaAgent.DEVELOPER.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (ok) 1 else 0,
                        outputLength = summaryLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("zip_project_inspector"),
                        verifiableChecksPassed = if (ok) 1 else 0,
                        verifiableChecksTotal = 1,
                    )
                )
            }
        }
    }

    fun runAiProjectReview(dialect: DialectMode) {
        val project = _inspectedProject.value ?: return
        if (_isProjectBusy.value) return
        if (!requireService(ServiceGate.APK_BUILDER, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var outLen = 0
            _isProjectBusy.value = true
            try {
                val review = aiService.analyzeCodeProject(project, dialect)
                outLen = review.length
                _aiCodeReview.value = review
                repo.addAuditLog(currentUserId, "APK_AI_REVIEW", "APK_BUILDER", "OK", project.archiveName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذرت مراجعة الذكاء الاصطناعي."
                onToast("تعذرت مراجعة الذكاء الاصطناعي: $errorMsg")
            } finally {
                _isProjectBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "مراجعة كود AI: ${project.archiveName.take(45)}",
                        taskType = TaskReportType.PROJECT,
                        section = "APK_BUILDER",
                        agentId = LammaAgent.DEVELOPER.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (outLen > 0) 1 else 0,
                        outputLength = outLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("ai_code_review"),
                    )
                )
            }
        }
    }

    fun deleteProject(id: String) {
        if (!requireService(ServiceGate.APK_BUILDER).allowed) return
        viewModelScope.launch { repo.deleteProject(currentUserId, id) }
    }

    // ---- LAMMA_BRAIN Export / Import (with real deduplication) ----
    fun exportLammaBrainJson(memories: List<MemoryItem>): String {
        if (!requireService(ServiceGate.LAMMA_BRAIN).allowed) return ""
        return LammaBrainTransfer.exportToJson(
            memories = memories,
            teams = teams.value,
            projects = projects.value,
            contentItems = contentItems.value,
            socialDrafts = socialDrafts.value,
            researchItems = researchItems.value,
        )
    }

    fun importLammaBrainJson(rawJson: String, existingMemories: List<MemoryItem> = emptyList()) {
        if (!requireService(ServiceGate.LAMMA_BRAIN).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val bundle = LammaBrainTransfer.parseFromJson(rawJson)
                .getOrElse {
                    onToast("فشل استيراد الملف: ${it.localizedMessage}")
                    return@launch
                }

            val seenMemories = existingMemories.map { SmartMemoryEngine.dedupeKey(it.title, it.content) }.toMutableSet()
            val seenTeams = teams.value.map { SmartMemoryEngine.normalizeArabic(it.name) }.toMutableSet()
            val seenProjects = projects.value.map { "${SmartMemoryEngine.normalizeArabic(it.name)}|${it.projectType}" }.toMutableSet()
            val seenContent = contentItems.value.map { "${SmartMemoryEngine.normalizeArabic(it.title)}|${it.contentType}|${SmartMemoryEngine.normalizeArabic(it.body.take(80))}" }.toMutableSet()
            val seenSocial = socialDrafts.value.map { "${it.platform}|${SmartMemoryEngine.normalizeArabic(it.title)}|${SmartMemoryEngine.normalizeArabic(it.caption.take(80))}" }.toMutableSet()
            val seenResearch = researchItems.value.map { "${SmartMemoryEngine.normalizeArabic(it.title)}|${it.url.trim().lowercase()}" }.toMutableSet()

            var added = 0
            var skipped = 0
            var failed = 0

            bundle.memories.forEach { m ->
                val key = SmartMemoryEngine.dedupeKey(m.title, m.content)
                if (!seenMemories.add(key)) skipped++
                else if (coreRepo.addMemory(currentUserId, m.title, m.content, m.category).isSuccess) added++
                else failed++
            }
            bundle.teams.forEach { t ->
                val key = t.name.trim().lowercase()
                if (!seenTeams.add(key)) skipped++
                else if (repo.saveTeam(currentUserId, t.name, t.description, t.members).isSuccess) added++
                else failed++
            }
            bundle.projects.forEach { p ->
                val key = "${p.name.trim().lowercase()}|${p.projectType}"
                if (!seenProjects.add(key)) skipped++
                else if (repo.addProject(currentUserId, p.name, ProjectType.fromRaw(p.projectType), p.status, p.summary).isSuccess) added++
                else failed++
            }
            bundle.contentItems.forEach { c ->
                val key = "${c.title.trim().lowercase()}|${c.contentType}|${c.body.take(80).trim().lowercase()}"
                if (!seenContent.add(key)) skipped++
                else if (repo.saveContentItem(currentUserId, c.title, ContentType.fromRaw(c.contentType), c.body).isSuccess) added++
                else failed++
            }
            bundle.socialDrafts.forEach { s ->
                val key = "${s.platform}|${s.title.trim().lowercase()}|${s.caption.take(80).trim().lowercase()}"
                if (!seenSocial.add(key)) skipped++
                else if (repo.saveSocialDraft(
                        currentUserId,
                        SocialPlatform.fromRaw(s.platform),
                        s.title,
                        s.caption,
                        s.mediaNote,
                        SocialDraftStatus.fromRaw(s.status),
                        s.scheduledAtLabel
                    ).isSuccess
                ) added++
                else failed++
            }
            bundle.researchItems.forEach { r ->
                val key = "${r.title.trim().lowercase()}|${r.url.trim().lowercase()}"
                if (!seenResearch.add(key)) skipped++
                else if (repo.addResearch(currentUserId, r.title, r.url, r.summary, r.sourceType).isSuccess) added++
                else failed++
            }

            val summary = "أُضيف: $added | تم تخطي مكرر: $skipped | فشل: $failed"
            repo.addAuditLog(currentUserId, "LAMMA_BRAIN_IMPORT", "MEMORY", if (failed == 0) "OK" else "WARN", summary)
            onToast("استيراد LAMMA_BRAIN: $summary")
            recordReport(
                TaskEvaluationInput(
                    taskName = "استيراد نسخة LAMMA_BRAIN",
                    taskType = TaskReportType.ADMIN,
                    section = "MEMORY",
                    agentId = LammaAgent.ASSISTANT.id,
                    durationMs = System.currentTimeMillis() - startedAt,
                    expectedSteps = maxOf(1, added + failed),
                    completedSteps = added,
                    outputLength = summary.length,
                    errors = if (failed > 0) listOf("فشل حفظ $failed عنصر.") else emptyList(),
                    toolsUsed = listOf("lamma_brain_import"),
                    completedItems = listOf("إضافة $added سجل جديد", "منع تكرار $skipped سجل"),
                    verifiableChecksPassed = added + skipped,
                    verifiableChecksTotal = maxOf(1, added + skipped + failed),
                )
            )
        }
    }

    // ---- Background Tasks (Real WorkManager Engine) ----
    fun scheduleQuickReminder(context: Context, title: String, detail: String, minutes: Long) {
        if (!requireService(ServiceGate.BACKGROUND_TASKS).allowed) return
        viewModelScope.launch {
            val taskId = repo.createTask(currentUserId, title, TaskKind.BACKGROUND, TaskStatus.PENDING, 0L, detail)
                .getOrNull() ?: return@launch
            LammaTaskWorker.schedule(context, currentUserId, taskId, title, detail, minutes)
            onToast("تمت جدولة المهمة في الخلفية بعد $minutes دقيقة.")
        }
    }

    fun scheduleMemoryAuditJob(context: Context) {
        if (!requireService(ServiceGate.BACKGROUND_TASKS).allowed) return
        if (!requireService(ServiceGate.LAMMA_BRAIN).allowed) return
        viewModelScope.launch {
            val taskId = repo.createTask(
                currentUserId,
                "تدقيق ذاكرة LAMMA_BRAIN في الخلفية",
                TaskKind.BACKGROUND,
                TaskStatus.PENDING,
                0L,
                "فحص التكرارات والفئات بدون حذف أي سجل.",
            ).getOrNull() ?: return@launch
            LammaTaskWorker.scheduleBackgroundJob(
                context = context,
                userId = currentUserId,
                taskId = taskId,
                title = "تدقيق ذاكرة LAMMA_BRAIN",
                detail = "فحص التكرارات والفئات",
                mode = LammaTaskWorker.MODE_MEMORY_AUDIT,
            )
            repo.addAuditLog(currentUserId, "BG_MEMORY_AUDIT", "MEMORY", "OK", taskId)
            onToast("تم إطلاق تدقيق الذاكرة في الخلفية (WorkManager).")
        }
    }

    fun scheduleLocalBackupJob(context: Context) {
        if (!requireService(ServiceGate.BACKGROUND_TASKS).allowed) return
        if (!requireService(ServiceGate.LAMMA_BRAIN).allowed) return
        viewModelScope.launch {
            val taskId = repo.createTask(
                currentUserId,
                "نسخة احتياطية محلية آمنة لـ LAMMA_BRAIN",
                TaskKind.BACKGROUND,
                TaskStatus.PENDING,
                0L,
                "حفظ نسخة JSON دوّارة في تخزين التطبيق الخاص.",
            ).getOrNull() ?: return@launch
            LammaTaskWorker.scheduleBackgroundJob(
                context = context,
                userId = currentUserId,
                taskId = taskId,
                title = "نسخة احتياطية لـ LAMMA_BRAIN",
                detail = "حفظ نسخة محلية آمنة",
                mode = LammaTaskWorker.MODE_LOCAL_BACKUP,
            )
            repo.addAuditLog(currentUserId, "BG_LOCAL_BACKUP", "MEMORY", "OK", taskId)
            onToast("تم إطلاق النسخ الاحتياطي الآمن في الخلفية.")
        }
    }

    fun scheduleUrlFetchJob(context: Context, url: String) {
        val clean = url.trim()
        if (clean.isBlank()) {
            onToast("أدخل رابط HTTPS أولاً.")
            return
        }
        if (!requireService(ServiceGate.BACKGROUND_TASKS).allowed) return
        if (!requireService(ServiceGate.RESEARCH_WEB).allowed) return
        viewModelScope.launch {
            val taskId = repo.createTask(
                currentUserId,
                "جلب رابط في الخلفية: ${clean.take(45)}",
                TaskKind.BACKGROUND,
                TaskStatus.PENDING,
                0L,
                clean,
            ).getOrNull() ?: return@launch
            LammaTaskWorker.scheduleBackgroundJob(
                context = context,
                userId = currentUserId,
                taskId = taskId,
                title = "جلب رابط في الخلفية",
                detail = clean,
                mode = LammaTaskWorker.MODE_URL_FETCH,
                targetUrl = clean,
            )
            repo.addAuditLog(currentUserId, "BG_URL_FETCH", "RESEARCH", "OK", clean.take(120))
            onToast("تمت جدولة جلب الرابط في الخلفية.")
        }
    }

    fun refreshLocalBackups(context: Context) {
        _localBackups.value = LocalBackupStore.listBackups(context)
    }

    fun saveInstantLocalBackup(context: Context, memories: List<MemoryItem>) {
        if (!requireService(ServiceGate.LAMMA_BRAIN).allowed) return
        val json = exportLammaBrainJson(memories)
        if (json.isBlank()) return
        LocalBackupStore.saveRotatingBackup(context, json)
            .onSuccess { info ->
                _localBackups.value = LocalBackupStore.listBackups(context)
                onToast("حُفظت نسخة آمنة: ${info.fileName}")
            }
            .onFailure { onToast("تعذر حفظ النسخة المحلية: ${it.localizedMessage}") }
    }

    fun restoreLocalBackup(context: Context, fileName: String, existingMemories: List<MemoryItem>) {
        if (!requireService(ServiceGate.LAMMA_BRAIN).allowed) return
        LocalBackupStore.readBackup(context, fileName)
            .onSuccess { raw -> importLammaBrainJson(raw, existingMemories) }
            .onFailure { onToast("تعذر قراءة النسخة: ${it.localizedMessage}") }
    }

    fun generateContentMultiPlatformPack(topic: String, dialect: DialectMode) {
        if (topic.isBlank() || _isContentBusy.value) return
        if (!requireService(ServiceGate.CONTENT_STUDIO, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var errorMsg: String? = null
            var outputLen = 0
            _isContentBusy.value = true
            try {
                val pack = aiService.generateMultiPlatformPack(topic, dialect)
                outputLen = pack.length
                _contentOutput.value = pack
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage ?: "تعذر توليد الحزمة."
                onToast("تعذر توليد حزمة المنصات: $errorMsg")
            } finally {
                _isContentBusy.value = false
                recordReport(
                    TaskEvaluationInput(
                        taskName = "حزمة محتوى 6 منصات: ${topic.take(40)}",
                        taskType = TaskReportType.SOCIAL_POST,
                        section = "CONTENT",
                        agentId = LammaAgent.CREATIVE.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = if (outputLen > 0) 1 else 0,
                        outputLength = outputLen,
                        errors = listOfNotNull(errorMsg),
                        toolsUsed = listOf("multi_platform_pack"),
                    )
                )
            }
        }
    }

    fun generateXCaption(idea: String, dialect: DialectMode) {
        if (idea.isBlank() || _isSocialBusy.value) return
        if (!requireService(ServiceGate.SOCIAL_MEDIA, requiresAi = true).allowed) return
        viewModelScope.launch {
            _isSocialBusy.value = true
            try {
                _xGeneratedCaption.value = aiService.formatXPost(idea, dialect)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onToast("تعذر صياغة منشور X: ${e.localizedMessage}")
            } finally {
                _isSocialBusy.value = false
            }
        }
    }

    // ---- V2.2 Universal 10-Stage Task Execution (OWNER BRAIN) ----
    fun runUniversalCommand(
        context: Context,
        command: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
    ) {
        if (command.isBlank() || _universalState.value?.running == true) return
        if (!adminStatus.value.isOwner) {
            onToast(adminStatus.value.denialMessageAr())
            return
        }
        universalJob = viewModelScope.launch {
            val controls = controlsMap()
            val aiSteps = if (ServiceGate.checkExecution(ServiceGate.AI_SERVICES, controls, requiresAi = true).allowed) {
                aiService.planTaskAndTools(command, dialect).steps
            } else {
                emptyList()
            }
            val specs = UniversalTaskEngine.buildSpecsFromCommand(command, controls, aiSteps)
            val taskId = repo.createTask(
                currentUserId,
                "تنفيذ موحد: ${command.take(55)}",
                TaskKind.OWNER_CMD,
                TaskStatus.RUNNING,
                10L,
                "بدأ تشغيل محرك التنفيذ الموحد (${specs.size} خطوة)...",
            ).getOrNull()

            val runner = OwnerUniversalRunner(
                context = context,
                userId = currentUserId,
                coreRepo = coreRepo,
                repo = repo,
                aiService = aiService,
                dialect = dialect,
                memories = memories,
                existingProjects = projects.value.map { it.name },
                onRunSystemCheck = { runFullSystemDiagnostic(context, memories.size) },
            )
            try {
                val finalState = UniversalTaskEngine.execute(command, specs, controls, runner) { st ->
                    _universalState.value = st
                }
                if (taskId != null) {
                    val status = when {
                        finalState.completedCount > 0 && finalState.failedCount == 0 -> TaskStatus.DONE
                        finalState.completedCount > 0 -> TaskStatus.DONE
                        else -> TaskStatus.FAILED
                    }
                    repo.updateTaskStatus(currentUserId, taskId, status, 100L, finalState.finalReportAr.take(5000))
                }
                repo.addAuditLog(
                    currentUserId,
                    "UNIVERSAL_EXEC",
                    "OWNER_BRAIN",
                    if (finalState.failedCount == 0) "OK" else "WARN",
                    finalState.verificationSummary,
                )
                recordReport(
                    TaskEvaluationInput(
                        taskName = "تنفيذ موحد: ${command.take(50)}",
                        taskType = TaskReportType.COMMAND,
                        section = "OWNER_BRAIN",
                        agentId = LammaAgent.ORCHESTRATOR.id,
                        durationMs = finalState.totalDurationMs,
                        expectedSteps = maxOf(1, finalState.steps.size),
                        completedSteps = finalState.completedCount,
                        outputLength = finalState.finalReportAr.length,
                        errors = finalState.steps.filter { it.status == TaskStatus.FAILED }.map { it.error },
                        toolsUsed = finalState.steps.map { it.spec.toolName },
                        completedItems = finalState.steps.filter { it.status == TaskStatus.DONE }.map { it.spec.titleAr },
                        incompleteItems = finalState.steps.filter { it.status != TaskStatus.DONE }.map { "${it.spec.titleAr}: ${it.error}" },
                        verifiableChecksPassed = finalState.completedCount,
                        verifiableChecksTotal = maxOf(1, finalState.steps.size),
                    )
                )
            } catch (e: CancellationException) {
                if (taskId != null) repo.updateTaskStatus(currentUserId, taskId, TaskStatus.CANCELLED, 0L, "تم إلغاء التنفيذ الموحد.")
                throw e
            }
        }
    }

    fun cancelUniversalCommand() {
        universalJob?.cancel()
        universalJob = null
        _universalState.value = _universalState.value?.copy(running = false, stageLabelAr = "تم إلغاء التنفيذ.")
    }

    fun cancelTask(context: Context, taskId: String) {
        LammaTaskWorker.cancel(context, taskId)
        viewModelScope.launch {
            repo.updateTaskStatus(currentUserId, taskId, TaskStatus.CANCELLED, 0L, "تم الإلغاء من الصانع/المستخدم.")
        }
    }

    // ---- V2.1 Owner-Only Social Connections & Permissions ----
    fun checkSocialConnection(context: Context, platform: SocialPlatform) {
        if (!adminStatus.value.isOwner) return
        viewModelScope.launch {
            val record = SystemDiagnostics.inspectSocialPlatform(context, currentUserId, platform)
            ownerRepo.upsertSocialConnection(currentUserId, record)
                .onSuccess {
                    repo.addAuditLog(
                        currentUserId,
                        "SOCIAL_CHECK_${platform.name}",
                        "SOCIAL",
                        if (record.statusEnum == SocialConnectionStatus.CONNECTED) "OK" else "WARN",
                        record.lastError.ifBlank { record.statusEnum.labelAr }
                    )
                    onToast("فُحصت منصة ${platform.labelAr}: ${record.statusEnum.labelAr}")
                }
                .onFailure { onToast("تعذر حفظ نتيجة فحص ${platform.labelAr}.") }
        }
    }

    fun checkAllSocialConnections(context: Context) {
        if (!adminStatus.value.isOwner || _isDiagnosticsBusy.value) return
        viewModelScope.launch {
            _isDiagnosticsBusy.value = true
            try {
                SocialPlatform.entries.forEach { platform ->
                    val record = SystemDiagnostics.inspectSocialPlatform(context, currentUserId, platform)
                    ownerRepo.upsertSocialConnection(currentUserId, record)
                }
                repo.addAuditLog(currentUserId, "SOCIAL_CHECK_ALL", "SOCIAL", "OK", "تم فحص المنصات الخمس الرسمية.")
                onToast("اكتمل فحص المنصات الخمس بصدق (بدون ربط وهمي).")
            } finally {
                _isDiagnosticsBusy.value = false
            }
        }
    }

    // ---- V2.3 Real Social OAuth (Delegated to SocialOAuthCoordinator) ----
    fun hydrateSocialOAuthState(context: Context) = socialCoordinator.hydrate(context)

    fun saveBrokerBaseUrl(context: Context, rawUrl: String) =
        socialCoordinator.saveBrokerBaseUrl(context, rawUrl)

    fun clearBrokerBaseUrl(context: Context) = socialCoordinator.clearBrokerBaseUrl(context)

    fun onYouTubeAuthorized(
        context: Context,
        accessToken: String,
        grantedScopes: List<String>,
    ) = socialCoordinator.onYouTubeAuthorized(context, accessToken, grantedScopes)

    fun onYouTubeAuthError(message: String) = socialCoordinator.onYouTubeAuthError(message)

    fun refreshYouTubeData(context: Context) = socialCoordinator.refreshYouTube(context)

    fun uploadYouTubeVideo(
        context: Context,
        videoUri: Uri,
        title: String,
        description: String,
        privacyStatus: String,
        ownerApproved: Boolean,
    ) = socialCoordinator.uploadYouTubeVideo(
        context = context,
        videoUri = videoUri,
        title = title,
        description = description,
        privacyStatus = privacyStatus,
        ownerApproved = ownerApproved,
    )

    fun startBrokerOAuth(
        context: Context,
        platform: SocialPlatform,
        onOpenAuthorizeUrl: (String) -> Unit,
    ) = socialCoordinator.startBrokerOAuth(context, platform, onOpenAuthorizeUrl)

    fun fetchBrokerInsights(context: Context, platform: SocialPlatform) =
        socialCoordinator.fetchBrokerDetails(context, platform)

    fun selectBrokerAccount(context: Context, platform: SocialPlatform, accountId: String) =
        socialCoordinator.selectBrokerAccount(context, platform, accountId)

    fun publishViaBroker(
        context: Context,
        platform: SocialPlatform,
        request: BrokerPublishRequest,
        ownerApproved: Boolean,
    ) = socialCoordinator.publishViaBroker(context, platform, request, ownerApproved)

    fun handleOAuthCallbackUri(context: Context, uri: Uri?) =
        socialCoordinator.handleCallbackUri(context, uri)

    fun disconnectSocialConnection(platform: SocialPlatform, context: Context? = null) =
        socialCoordinator.disconnectAndRevoke(platform, context)

    // ---- V2.1 Owner-Only Service Control Center ----
    fun toggleServiceEnabled(context: Context, serviceId: String, enabled: Boolean, memoryCount: Int) {
        if (!adminStatus.value.isOwner) return
        if (!ServiceGate.canToggle(serviceId, enabled)) {
            onToast("لا يمكن إيقاف خدمات Firebase أو تسجيل الدخول الأساسية لحماية الحساب.")
            return
        }
        viewModelScope.launch {
            val updated = SystemDiagnostics.checkSingleService(
                context = context,
                userId = currentUserId,
                serviceId = serviceId,
                enabledOverride = enabled,
                memoryCount = memoryCount,
                socialRecords = socialConnections.value,
            )
            ownerRepo.upsertServiceControl(currentUserId, updated)
                .onSuccess {
                    repo.addAuditLog(
                        currentUserId,
                        if (enabled) "SERVICE_ENABLE" else "SERVICE_DISABLE",
                        "SYSTEM",
                        "OK",
                        "${updated.serviceNameAr}: ${updated.runtimeStateEnum.labelAr}"
                    )
                    onToast("${updated.serviceNameAr}: ${updated.runtimeStateEnum.labelAr}")
                }
                .onFailure { onToast("تعذر تحديث حالة الخدمة.") }
        }
    }

    fun testSingleService(context: Context, serviceId: String, memoryCount: Int) {
        if (!adminStatus.value.isOwner) return
        viewModelScope.launch {
            val enabled = isServiceEnabled(serviceId)
            val result = SystemDiagnostics.checkSingleService(
                context = context,
                userId = currentUserId,
                serviceId = serviceId,
                enabledOverride = enabled,
                memoryCount = memoryCount,
                socialRecords = socialConnections.value,
            )
            ownerRepo.upsertServiceControl(currentUserId, result)
            repo.addAuditLog(
                currentUserId,
                "SERVICE_TEST",
                "SYSTEM",
                if (result.testStateEnum == ServiceTestState.PASSED) "OK" else "WARN",
                "${result.serviceNameAr} -> ${result.testStateEnum.labelAr}"
            )
            onToast("اختبار ${result.serviceNameAr}: ${result.runtimeStateEnum.labelAr}")
        }
    }

    fun runFullSystemDiagnostic(context: Context, memoryCount: Int) {
        if (!adminStatus.value.isOwner || _isDiagnosticsBusy.value) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _isDiagnosticsBusy.value = true
            try {
                val map = serviceControls.value.associateBy { it.serviceId }
                val report = SystemDiagnostics.runFullDiagnostic(
                    context = context,
                    userId = currentUserId,
                    currentControls = map,
                    memoryCount = memoryCount,
                    socialRecords = socialConnections.value,
                )
                _latestDiagnosticReport.value = report
                report.results.forEach { rec ->
                    ownerRepo.upsertServiceControl(currentUserId, rec)
                }
                repo.addAuditLog(
                    currentUserId,
                    "FULL_SYSTEM_DIAGNOSTIC",
                    "SYSTEM",
                    if (report.failedCount == 0) "OK" else "WARN",
                    "يعمل ${report.workingCount}/${report.totalServices} | يحتاج إعداد ${report.needsSetupCount} | فشل ${report.failedCount}"
                )
                recordReport(
                    TaskEvaluationInput(
                        taskName = "فحص شامل للنظام (${report.totalServices} خدمة)",
                        taskType = TaskReportType.ADMIN,
                        section = "SYSTEM",
                        agentId = LammaAgent.ANALYST.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = report.totalServices,
                        completedSteps = report.workingCount + report.stoppedCount + report.needsSetupCount,
                        outputLength = report.summaryText.length,
                        errors = report.results.filter { it.runtimeStateEnum == ServiceRuntimeState.TEST_FAILED }
                            .map { "${it.serviceNameAr}: ${it.lastError}" },
                        toolsUsed = listOf("system_diagnostics"),
                        completedItems = listOf("فحص ${report.totalServices} خدمة فعلية"),
                        incompleteItems = report.results.filter { it.runtimeStateEnum != ServiceRuntimeState.WORKING }
                            .map { "${it.serviceNameAr}: ${it.runtimeStateEnum.labelAr}" },
                        verifiableChecksPassed = report.workingCount,
                        verifiableChecksTotal = report.totalServices,
                    )
                )
                onToast("اكتمل الفحص الشامل: ${report.workingCount}/${report.totalServices} خدمة تعمل.")
            } finally {
                _isDiagnosticsBusy.value = false
            }
        }
    }

    // ---- Owner Brain Commands (real execution only for supported actions) ----
    fun submitOwnerCommand(command: String, dialect: DialectMode, memoryCount: Int) {
        if (command.isBlank() || _isOwnerBusy.value) return
        if (!adminStatus.value.isOwner) {
            onToast(adminStatus.value.denialMessageAr())
            return
        }
        if (!requireService(ServiceGate.AI_SERVICES, requiresAi = true).allowed) return
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            _isOwnerBusy.value = true
            try {
                val stats = "فرق: ${teams.value.size} | ذاكرة: $memoryCount | مشاريع: ${projects.value.size} | محتوى: ${contentItems.value.size} | مسودات: ${socialDrafts.value.size} | مهام: ${tasks.value.size} | تقارير: ${taskReports.value.size}"
                val proposal = aiService.analyzeOwnerCommand(command, stats, dialect)
                _ownerProposal.value = proposal
                repo.addAuditLog(
                    currentUserId,
                    "OWNER_COMMAND",
                    proposal.section,
                    if (proposal.requiresApproval) "PENDING_APPROVAL" else "OK",
                    proposal.intentSummary
                )
                recordReport(
                    TaskEvaluationInput(
                        taskName = "تحليل أمر الصانع: ${proposal.intentSummary.take(45)}",
                        taskType = TaskReportType.ADMIN,
                        section = "OWNER_BRAIN",
                        agentId = LammaAgent.ORCHESTRATOR.id,
                        durationMs = System.currentTimeMillis() - startedAt,
                        expectedSteps = 1,
                        completedSteps = 1,
                        outputLength = proposal.explanation.length,
                        toolsUsed = listOf("analyze_owner_command"),
                    )
                )
            } finally {
                _isOwnerBusy.value = false
            }
        }
    }

    fun approveOwnerProposal(context: Context, memoryCount: Int) {
        val p = _ownerProposal.value ?: return
        if (!adminStatus.value.isOwner) return
        viewModelScope.launch {
            val executedDetail = when (p.actionType) {
                OwnerActionType.RUN_SYSTEM_CHECK -> {
                    runFullSystemDiagnostic(context, memoryCount)
                    "تم إطلاق الفحص الشامل للنظام فعلياً."
                }
                OwnerActionType.DISABLE_SERVICE -> {
                    val target = p.targetId.trim()
                    if (SystemDiagnostics.allServiceDefinitions.any { it.id == target }) {
                        toggleServiceEnabled(context, target, false, memoryCount)
                        "تم إيقاف الخدمة ($target) وتحديث حالتها في مركز التحكم."
                    } else {
                        "لم يُعرف معرف الخدمة ($target) — سُجلت كتوصية فقط."
                    }
                }
                OwnerActionType.ENABLE_SERVICE -> {
                    val target = p.targetId.trim()
                    if (SystemDiagnostics.allServiceDefinitions.any { it.id == target }) {
                        toggleServiceEnabled(context, target, true, memoryCount)
                        "تم تفعيل الخدمة ($target) وإعادة فحصها."
                    } else {
                        "لم يُعرف معرف الخدمة ($target) — سُجلت كتوصية فقط."
                    }
                }
                OwnerActionType.DISCONNECT_SOCIAL -> {
                    val plat = SocialPlatform.entries.firstOrNull { it.name.equals(p.targetId.trim(), ignoreCase = true) }
                    if (plat != null) {
                        disconnectSocialConnection(plat)
                        "تم فصل سجل منصة ${plat.labelAr}."
                    } else {
                        "لم تُعرف المنصة (${p.targetId}) — سُجلت كتوصية فقط."
                    }
                }
                OwnerActionType.SCHEDULE_REMINDER -> {
                    val gate = ServiceGate.checkExecution(ServiceGate.BACKGROUND_TASKS, controlsMap())
                    if (!gate.allowed) {
                        gate.reasonAr
                    } else {
                        val mins = p.targetId.toLongOrNull()?.coerceIn(1L, 1440L) ?: 10L
                        scheduleQuickReminder(context, "تذكير الصانع: ${p.intentSummary.take(40)}", p.suggestedAction, mins)
                        "تمت جدولة التذكير عبر WorkManager بعد $mins دقيقة."
                    }
                }
                OwnerActionType.CANCEL_LATEST_TASK -> {
                    val active = tasks.value.firstOrNull { it.statusEnum == TaskStatus.PENDING || it.statusEnum == TaskStatus.RUNNING }
                    if (active != null) {
                        cancelTask(context, active.id)
                        "تم إلغاء المهمة: ${active.title}."
                    } else {
                        "لا توجد مهام نشطة لإلغائها."
                    }
                }
                OwnerActionType.ADVISORY_ONLY -> {
                    "سُجلت كتوصية للصانع فقط — لم يُنفذ تعديل تلقائي لأن الإجراء خارجي أو غير مدعوم آلياً."
                }
            }
            val auditStatus = if (p.actionType == OwnerActionType.ADVISORY_ONLY) "WARN" else "OK"
            repo.addAuditLog(currentUserId, "OWNER_${p.actionType.name}", p.section, auditStatus, executedDetail)
            _ownerProposal.value = null
            onToast(executedDetail)
        }
    }

    fun dismissOwnerProposal() {
        _ownerProposal.value = null
    }

    fun deleteTaskReport(reportId: String) {
        viewModelScope.launch { ownerRepo.deleteTaskReport(currentUserId, reportId) }
    }
}
