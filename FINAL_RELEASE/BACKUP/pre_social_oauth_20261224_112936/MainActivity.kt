package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppCheckDiagnostics
import com.example.data.LammaAiService
import com.example.data.LammaOwnerRepository
import com.example.data.LammaPlatformRepository
import com.example.data.LammaRepository
import com.example.data.LammaTaskWorker
import com.example.data.ServiceGate
import com.example.data.ServiceRuntimeState
import com.example.data.SystemDiagnostics
import com.example.data.UiState
import com.example.data.attemptAutoSignIn
import com.example.data.configureAppCheck
import com.example.data.probeAppCheckToken
import com.example.data.signOutFromGoogle
import kotlinx.coroutines.launch
import com.example.ui.AppTab
import com.example.ui.LammaViewModel
import com.example.ui.PlatformViewModel
import com.example.ui.components.LammaCircuitBackground
import com.example.ui.screens.AgentDetailScreen
import com.example.ui.screens.AgentsScreen
import com.example.ui.screens.ApkBuilderScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ContentStudioScreen
import com.example.ui.screens.HomeHubScreen
import com.example.ui.screens.MemoriesScreen
import com.example.ui.screens.OwnerBrainScreen
import com.example.ui.screens.OwnerSettingsScreen
import com.example.ui.screens.PerformanceReportsScreen
import com.example.ui.screens.ResearchScreen
import com.example.ui.screens.ServiceControlCenterScreen
import com.example.ui.screens.SocialCenterScreen
import com.example.ui.screens.SocialPermissionsScreen
import com.example.ui.theme.LammaAiTheme
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaVoidBlack
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        // STEP 2: Full-bleed dark edge-to-edge system bars matching LAMMA AI void black theme.
        val barColor = LammaVoidBlack.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(barColor),
            navigationBarStyle = SystemBarStyle.dark(barColor),
        )

        // STEP 3: Render Compose UI.
        setContent {
            LammaAiTheme {
                LammaRootApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
    }
}

@Composable
private fun LammaRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedLammaShell(
                currentUser = user,
                credentialManager = credentialManager,
                onSignedOut = { currentUser = null },
            )
        }
    }
}

@Composable
private fun AuthenticatedLammaShell(
    currentUser: FirebaseUser,
    credentialManager: CredentialManager,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiService = remember { LammaAiService() }

    val viewModel: LammaViewModel = viewModel(
        key = "lamma_${currentUser.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                LammaViewModel(
                    repository = LammaRepository(db),
                    platformRepo = LammaPlatformRepository(db),
                    ownerRepo = LammaOwnerRepository(db),
                    aiService = aiService,
                    currentUserId = currentUser.uid,
                )
            }
        }
    )

    val platformVm: PlatformViewModel = viewModel(
        key = "platform_${currentUser.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                PlatformViewModel(
                    coreRepo = LammaRepository(db),
                    repo = LammaPlatformRepository(db),
                    ownerRepo = LammaOwnerRepository(db),
                    aiService = aiService,
                    currentUserId = currentUser.uid,
                    onToast = { msg -> viewModel.postMessage(msg) },
                )
            }
        }
    )

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val selectedAgent by viewModel.selectedAgent.collectAsStateWithLifecycle()
    val selectedDialect by viewModel.selectedDialect.collectAsStateWithLifecycle()
    val voiceEnabled by viewModel.voiceEnabled.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val activePlan by viewModel.activePlan.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val pendingPrompt by viewModel.pendingPrompt.collectAsStateWithLifecycle()
    val autoStartVoice by viewModel.autoStartVoice.collectAsStateWithLifecycle()

    val adminStatus by platformVm.adminStatus.collectAsStateWithLifecycle()
    val teams by platformVm.teams.collectAsStateWithLifecycle()
    val teamRunState by platformVm.teamRunState.collectAsStateWithLifecycle()
    val projects by platformVm.projects.collectAsStateWithLifecycle()
    val researchItems by platformVm.researchItems.collectAsStateWithLifecycle()
    val isResearchBusy by platformVm.isResearchBusy.collectAsStateWithLifecycle()
    val latestResearchOutput by platformVm.latestResearchOutput.collectAsStateWithLifecycle()
    val latestResearchUrl by platformVm.latestResearchUrl.collectAsStateWithLifecycle()
    val contentItems by platformVm.contentItems.collectAsStateWithLifecycle()
    val isContentBusy by platformVm.isContentBusy.collectAsStateWithLifecycle()
    val contentOutput by platformVm.contentOutput.collectAsStateWithLifecycle()
    val socialDrafts by platformVm.socialDrafts.collectAsStateWithLifecycle()
    val isSocialBusy by platformVm.isSocialBusy.collectAsStateWithLifecycle()
    val socialGeneratedCaption by platformVm.socialGeneratedCaption.collectAsStateWithLifecycle()
    val isProjectBusy by platformVm.isProjectBusy.collectAsStateWithLifecycle()
    val inspectedProject by platformVm.inspectedProject.collectAsStateWithLifecycle()
    val aiCodeReview by platformVm.aiCodeReview.collectAsStateWithLifecycle()
    val tasks by platformVm.tasks.collectAsStateWithLifecycle()
    val auditLogs by platformVm.auditLogs.collectAsStateWithLifecycle()
    val isOwnerBusy by platformVm.isOwnerBusy.collectAsStateWithLifecycle()
    val ownerProposal by platformVm.ownerProposal.collectAsStateWithLifecycle()
    val socialConnections by platformVm.socialConnections.collectAsStateWithLifecycle()
    val serviceControls by platformVm.serviceControls.collectAsStateWithLifecycle()
    val taskReports by platformVm.taskReports.collectAsStateWithLifecycle()
    val isDiagnosticsBusy by platformVm.isDiagnosticsBusy.collectAsStateWithLifecycle()
    val latestDiagnosticReport by platformVm.latestDiagnosticReport.collectAsStateWithLifecycle()
    val universalState by platformVm.universalState.collectAsStateWithLifecycle()
    val localBackups by platformVm.localBackups.collectAsStateWithLifecycle()
    val xGeneratedCaption by platformVm.xGeneratedCaption.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedAgentRoleKey by remember { mutableStateOf("orchestrator") }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(serviceControls) {
        viewModel.updateServiceControls(serviceControls)
    }

    if (activeTab != AppTab.HOME) {
        BackHandler {
            val target = when (activeTab) {
                AppTab.AGENT_DETAIL -> AppTab.AGENTS
                AppTab.OWNER_SOCIAL_PERMS,
                AppTab.OWNER_SERVICE_CENTER,
                AppTab.OWNER_REPORTS -> AppTab.OWNER_BRAIN
                else -> AppTab.HOME
            }
            viewModel.selectTab(target)
        }
    }

    val displayName = currentUser.displayName?.takeIf { it.isNotBlank() } ?: "مستخدم LAMMA AI"
    val photoUrl = currentUser.photoUrl?.toString()
    val memoriesList = (memoriesState as? UiState.Success)?.data.orEmpty()
    val conversationsList = (conversationsState as? UiState.Success)?.data.orEmpty()

    // 5 real LAMMA AI navigation destinations mirroring the reference dock (Home centered)
    val navItems = listOf(
        Triple(AppTab.CHAT, stringResource(R.string.nav_chat), Icons.AutoMirrored.Filled.Chat to Icons.AutoMirrored.Outlined.Chat),
        Triple(AppTab.AGENTS, stringResource(R.string.nav_agents), Icons.Filled.SmartToy to Icons.Outlined.SmartToy),
        Triple(AppTab.HOME, stringResource(R.string.nav_home), Icons.Filled.Home to Icons.Outlined.Home),
        Triple(AppTab.MEMORY, stringResource(R.string.nav_memory), Icons.Filled.Memory to Icons.Outlined.Memory),
        Triple(AppTab.SETTINGS, stringResource(R.string.nav_settings), Icons.Filled.Settings to Icons.Outlined.Settings),
    )

    LammaCircuitBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LammaVoidBlack.copy(alpha = 0.96f))
                                .border(
                                    width = 1.dp,
                                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(
                                            LammaElectricViolet.copy(alpha = 0.25f),
                                            LammaMagentaGlow.copy(alpha = 0.85f),
                                            LammaElectricViolet.copy(alpha = 0.25f),
                                        )
                                    ),
                                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                                ),
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                contentColor = LammaSoftLavender,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                navItems.forEach { (tab, label, icons) ->
                                    val selected = activeTab == tab || (tab == AppTab.AGENTS && activeTab == AppTab.AGENT_DETAIL)
                                    val isHomeCenter = tab == AppTab.HOME
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                if (selected) icons.first else icons.second,
                                                contentDescription = label,
                                                tint = if (selected && isHomeCenter) LammaMagentaGlow else if (selected) LammaSoftLavender else LammaTextMuted,
                                            )
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = if (isHomeCenter) LammaMagentaGlow else LammaSoftLavender,
                                            selectedTextColor = if (isHomeCenter) LammaMagentaGlow else LammaNeonPurple,
                                            indicatorColor = if (isHomeCenter) LammaElectricViolet.copy(alpha = 0.45f) else LammaDeepPurpleContainer,
                                            unselectedIconColor = LammaTextMuted,
                                            unselectedTextColor = LammaTextMuted,
                                        ),
                                        modifier = Modifier.testTag("nav_${tab.route}"),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = LammaDeepObsidian.copy(alpha = 0.94f),
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        ) {
                            navItems.forEach { (tab, label, icons) ->
                                val selected = activeTab == tab || (tab == AppTab.AGENTS && activeTab == AppTab.AGENT_DETAIL)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
                                    label = { Text(label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = LammaSoftLavender,
                                        selectedTextColor = LammaNeonPurple,
                                        indicatorColor = LammaDeepPurpleContainer,
                                        unselectedIconColor = LammaTextMuted,
                                        unselectedTextColor = LammaTextMuted,
                                    ),
                                    modifier = Modifier.testTag("rail_${tab.route}"),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        when (activeTab) {
                            AppTab.HOME -> HomeHubScreen(
                                displayName = displayName,
                                photoUrl = photoUrl,
                                dialectMode = selectedDialect,
                                isOwner = adminStatus.isOwner,
                                conversationsState = conversationsState,
                                memoryCount = memoriesList.size,
                                projectCount = projects.size,
                                teamCount = teams.size,
                                onOpenTab = { target ->
                                    val ownerTabs = setOf(
                                        AppTab.OWNER_BRAIN,
                                        AppTab.OWNER_SOCIAL_PERMS,
                                        AppTab.OWNER_SERVICE_CENTER,
                                        AppTab.OWNER_REPORTS,
                                    )
                                    if (target in ownerTabs && !adminStatus.isOwner) return@HomeHubScreen
                                    viewModel.selectTab(target)
                                },
                                onStartChat = { agent, prompt, startVoice ->
                                    viewModel.openChat(agent, null, prompt, startVoice)
                                },
                                onOpenConversation = { viewModel.openConversation(it) },
                                onDeleteConversation = { viewModel.deleteConversation(it) },
                                onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                serviceControls = serviceControls,
                                auditLogs = auditLogs,
                                tasks = tasks,
                                taskReports = taskReports,
                                onExecuteCommand = { cmd ->
                                    if (adminStatus.isOwner) {
                                        viewModel.selectTab(AppTab.OWNER_BRAIN)
                                        platformVm.runUniversalCommand(context, cmd, selectedDialect, memoriesList)
                                    } else {
                                        viewModel.openChat(com.example.data.LammaAgent.ORCHESTRATOR, null, cmd, false)
                                    }
                                },
                                onQuickBackup = { platformVm.saveInstantLocalBackup(context, memoriesList) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.CHAT -> ChatScreen(
                                agent = selectedAgent,
                                dialect = selectedDialect,
                                voiceEnabled = voiceEnabled,
                                messagesState = messagesState,
                                isSending = isSending,
                                streamingText = streamingText,
                                activePlan = activePlan,
                                aiError = aiError,
                                pendingPrompt = pendingPrompt,
                                autoStartVoice = autoStartVoice,
                                onConsumePendingPrompt = { viewModel.consumePendingPrompt() },
                                onConsumeAutoStartVoice = { viewModel.consumeAutoStartVoice() },
                                onSelectAgent = { viewModel.selectAgent(it) },
                                onSelectDialect = { viewModel.updateDialect(it) },
                                onNewChat = { viewModel.startNewChat(selectedAgent) },
                                onSendMessage = { text, bitmap ->
                                    viewModel.sendMessage(
                                        rawText = text,
                                        attachedImage = bitmap,
                                        existingProjects = projects.map { it.name },
                                        onScheduleBackgroundTask = { taskId, title, detail, delayMinutes ->
                                            LammaTaskWorker.schedule(
                                                context = context,
                                                userId = currentUser.uid,
                                                taskId = taskId,
                                                title = title,
                                                detail = detail,
                                                delayMinutes = delayMinutes,
                                            )
                                        },
                                    )
                                },
                                onCancelGeneration = { viewModel.cancelActiveGeneration() },
                                onRetryLast = { viewModel.retryLastMessage() },
                                onDismissPlan = { viewModel.dismissPlan() },
                                onSaveToMemory = { title, content, category ->
                                    viewModel.saveMemory(title, content, category)
                                },
                                onClearError = { viewModel.clearAiError() },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.AGENTS -> AgentsScreen(
                                selectedAgent = selectedAgent,
                                customTeams = teams,
                                teamRunState = teamRunState,
                                onLaunchAgent = { agent, prompt ->
                                    viewModel.openChat(agent, null, prompt, false)
                                },
                                onRunTeam = { name, goal, members ->
                                    platformVm.runMultiAgentGoal(name, goal, members, selectedDialect, memoriesList)
                                },
                                onCancelTeamRun = { platformVm.cancelTeamRun() },
                                onSaveTeam = { name, desc, members, editingId ->
                                    platformVm.saveCustomTeam(name, desc, members, editingId)
                                },
                                onDeleteTeam = { platformVm.deleteCustomTeam(it) },
                                onRetryStep = { idx -> platformVm.retryAgentStep(idx, selectedDialect, memoriesList) },
                                onOpenAgentDetail = { roleKey ->
                                    selectedAgentRoleKey = roleKey
                                    viewModel.selectTab(AppTab.AGENT_DETAIL)
                                },
                            )

                            AppTab.AGENT_DETAIL -> AgentDetailScreen(
                                roleKey = selectedAgentRoleKey,
                                isOwner = adminStatus.isOwner,
                                memories = memoriesList,
                                tasks = tasks,
                                taskReports = taskReports,
                                conversations = conversationsList,
                                serviceControls = serviceControls,
                                onBack = { viewModel.selectTab(AppTab.AGENTS) },
                                onStartChat = { agent, prompt ->
                                    viewModel.openChat(agent, null, prompt, false)
                                },
                                onOpenConversation = { viewModel.openConversation(it) },
                                onOpenTab = { target -> viewModel.selectTab(target) },
                                onSaveAgentMemory = { title, content, category ->
                                    viewModel.saveMemory(title, content, category)
                                },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.MEMORY -> MemoriesScreen(
                                memoriesState = memoriesState,
                                onSaveMemory = { title, content, category, editingId ->
                                    viewModel.saveMemory(title, content, category, editingId)
                                },
                                onDeleteMemory = { viewModel.deleteMemory(it) },
                                onExportJson = { mems -> platformVm.exportLammaBrainJson(mems) },
                                onImportJson = { raw -> platformVm.importLammaBrainJson(raw, memoriesList) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                                localBackups = localBackups,
                                onSaveLocalBackup = { mems -> platformVm.saveInstantLocalBackup(context, mems) },
                                onRestoreLocalBackup = { name -> platformVm.restoreLocalBackup(context, name, memoriesList) },
                                onRefreshBackups = { platformVm.refreshLocalBackups(context) },
                            )

                            AppTab.RESEARCH -> ResearchScreen(
                                isBusy = isResearchBusy,
                                latestOutput = latestResearchOutput,
                                latestUrl = latestResearchUrl,
                                savedItems = researchItems,
                                onFetchAndSummarize = { url, q -> platformVm.fetchAndSummarizeUrl(url, q, selectedDialect) },
                                onAnalyzeImage = { bmp, q -> platformVm.analyzeResearchImage(bmp, q, selectedDialect) },
                                onCompare = { a, b -> platformVm.compareResearchNotes(a, b, selectedDialect) },
                                onSaveResult = { type -> platformVm.saveResearchResult(type) },
                                onDeleteItem = { platformVm.deleteResearchItem(it) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.CONTENT -> ContentStudioScreen(
                                isBusy = isContentBusy,
                                outputText = contentOutput,
                                savedItems = contentItems,
                                onGenerate = { type, topic -> platformVm.generateContent(type, topic, selectedDialect) },
                                onSave = { title, type, body -> platformVm.saveContentToLibrary(title, type, body) },
                                onDelete = { platformVm.deleteContentItem(it) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                                onGenerateMultiPlatformPack = { topic -> platformVm.generateContentMultiPlatformPack(topic, selectedDialect) },
                            )

                            AppTab.SOCIAL -> SocialCenterScreen(
                                isBusy = isSocialBusy,
                                generatedCaption = socialGeneratedCaption,
                                drafts = socialDrafts,
                                onGenerateCaption = { p, idea -> platformVm.generateSocialCaption(p, idea, selectedDialect) },
                                onSaveDraft = { p, t, c, note, mins ->
                                    platformVm.saveSocialDraft(context, p, t, c, note, mins)
                                },
                                onMarkShared = { platformVm.markSocialDraftShared(it) },
                                onDeleteDraft = { platformVm.deleteSocialDraft(it) },
                                xGeneratedCaption = xGeneratedCaption,
                                onGenerateXCaption = { idea -> platformVm.generateXCaption(idea, selectedDialect) },
                            )

                            AppTab.APK_BUILDER -> ApkBuilderScreen(
                                isBusy = isProjectBusy,
                                inspectedProject = inspectedProject,
                                aiReview = aiCodeReview,
                                savedProjects = projects,
                                onImportZip = { uri, name -> platformVm.importProjectZip(context, uri, name) },
                                onRunAiReview = { platformVm.runAiProjectReview(selectedDialect) },
                                onDeleteProject = { platformVm.deleteProject(it) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.OWNER_BRAIN -> OwnerBrainScreen(
                                isOwner = adminStatus.isOwner,
                                isBusy = isOwnerBusy,
                                proposal = ownerProposal,
                                teamCount = teams.size,
                                memoryCount = memoriesList.size,
                                projectCount = projects.size,
                                contentCount = contentItems.size,
                                socialCount = socialDrafts.size,
                                reportCount = taskReports.size,
                                workingServicesCount = serviceControls.count { it.runtimeStateEnum == ServiceRuntimeState.WORKING },
                                totalServicesCount = SystemDiagnostics.allServiceDefinitions.size,
                                tasks = tasks,
                                auditLogs = auditLogs,
                                onOpenSocialPermissions = {
                                    if (adminStatus.isOwner) viewModel.selectTab(AppTab.OWNER_SOCIAL_PERMS)
                                },
                                onOpenServiceControl = {
                                    if (adminStatus.isOwner) viewModel.selectTab(AppTab.OWNER_SERVICE_CENTER)
                                },
                                onOpenPerformanceReports = {
                                    if (adminStatus.isOwner) viewModel.selectTab(AppTab.OWNER_REPORTS)
                                },
                                onSubmitCommand = { cmd -> platformVm.submitOwnerCommand(cmd, selectedDialect, memoriesList.size) },
                                onApproveProposal = { platformVm.approveOwnerProposal(context, memoriesList.size) },
                                onDismissProposal = { platformVm.dismissOwnerProposal() },
                                onCancelTask = { id -> platformVm.cancelTask(context, id) },
                                onScheduleTestTask = {
                                    platformVm.scheduleQuickReminder(context, "فحص صحة LAMMA AI", "مهمة فحص خلفية مجدولة من عقل المالك", 15L)
                                },
                                universalState = universalState,
                                onRunUniversalCommand = { cmd ->
                                    platformVm.runUniversalCommand(context, cmd, selectedDialect, memoriesList)
                                },
                                onCancelUniversalCommand = { platformVm.cancelUniversalCommand() },
                                onOpenAgents = { viewModel.selectTab(AppTab.AGENTS) },
                                onOpenProjects = { viewModel.selectTab(AppTab.APK_BUILDER) },
                                onOpenMemories = { viewModel.selectTab(AppTab.MEMORY) },
                                onRunMemoryAuditBg = { platformVm.scheduleMemoryAuditJob(context) },
                                onRunLocalBackupBg = { platformVm.scheduleLocalBackupJob(context) },
                                onScheduleUrlFetchBg = { url -> platformVm.scheduleUrlFetchJob(context, url) },
                            )

                            AppTab.OWNER_SOCIAL_PERMS -> SocialPermissionsScreen(
                                isOwner = adminStatus.isOwner,
                                isBusy = isDiagnosticsBusy,
                                connections = socialConnections,
                                onBack = { viewModel.selectTab(AppTab.OWNER_BRAIN) },
                                onCheckPlatform = { plat -> platformVm.checkSocialConnection(context, plat) },
                                onCheckAll = { platformVm.checkAllSocialConnections(context) },
                                onDisconnect = { plat -> platformVm.disconnectSocialConnection(plat) },
                            )

                            AppTab.OWNER_SERVICE_CENTER -> ServiceControlCenterScreen(
                                isOwner = adminStatus.isOwner,
                                isBusy = isDiagnosticsBusy,
                                serviceControls = serviceControls,
                                latestReport = latestDiagnosticReport,
                                onBack = { viewModel.selectTab(AppTab.OWNER_BRAIN) },
                                onToggleService = { id, enabled -> platformVm.toggleServiceEnabled(context, id, enabled, memoriesList.size) },
                                onTestService = { id -> platformVm.testSingleService(context, id, memoriesList.size) },
                                onRunFullDiagnostic = { platformVm.runFullSystemDiagnostic(context, memoriesList.size) },
                            )

                            AppTab.OWNER_REPORTS -> PerformanceReportsScreen(
                                isOwner = adminStatus.isOwner,
                                reports = taskReports,
                                onBack = { viewModel.selectTab(AppTab.OWNER_BRAIN) },
                                onDeleteReport = { id -> platformVm.deleteTaskReport(id) },
                            )

                            AppTab.SETTINGS -> {
                                val appCheckState by AppCheckDiagnostics.state.collectAsStateWithLifecycle()
                                var isProbingAppCheck by remember { mutableStateOf(false) }
                                OwnerSettingsScreen(
                                    displayName = displayName,
                                    email = currentUser.email,
                                    photoUrl = photoUrl,
                                    isOwner = adminStatus.isOwner,
                                    dialectMode = selectedDialect,
                                    voiceEnabled = voiceEnabled,
                                    memoryCount = memoriesList.size,
                                    appCheckState = appCheckState,
                                    isProbingAppCheck = isProbingAppCheck,
                                    onProbeAppCheck = {
                                        if (!isProbingAppCheck) {
                                            scope.launch {
                                                isProbingAppCheck = true
                                                try {
                                                    val res = probeAppCheckToken(context, forceRefresh = true)
                                                    viewModel.postMessage(res.userMessageAr)
                                                } finally {
                                                    isProbingAppCheck = false
                                                }
                                            }
                                        }
                                    },
                                    onSelectDialect = { viewModel.updateDialect(it) },
                                    onToggleVoice = { viewModel.updateVoiceEnabled(it) },
                                    onOpenTab = { target -> viewModel.selectTab(target) },
                                    onSaveBackupNow = { platformVm.saveInstantLocalBackup(context, memoriesList) },
                                    onSignOut = {
                                        signOutFromGoogle(credentialManager, scope, onSignedOut)
                                    },
                                    onShowMessage = { msg -> viewModel.postMessage(msg) },
                                )
                            }
                        }

                        val activeServiceId = when (activeTab) {
                            AppTab.CHAT -> ServiceGate.MAIN_AI
                            AppTab.AGENTS -> ServiceGate.AGENT_TEAM
                            AppTab.MEMORY -> ServiceGate.LAMMA_BRAIN
                            AppTab.RESEARCH -> ServiceGate.RESEARCH_WEB
                            AppTab.CONTENT -> ServiceGate.CONTENT_STUDIO
                            AppTab.SOCIAL -> ServiceGate.SOCIAL_MEDIA
                            AppTab.APK_BUILDER -> ServiceGate.APK_BUILDER
                            else -> null
                        }
                        val serviceWarning = ServiceGate.bannerWarningFor(activeServiceId, serviceControls)
                        if (!serviceWarning.isNullOrBlank()) {
                            androidx.compose.material3.Surface(
                                color = com.example.ui.theme.LammaErrorNeon.copy(alpha = 0.2f),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "تنبيه: $serviceWarning",
                                    color = com.example.ui.theme.LammaErrorNeon,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }

        }
    }
}
