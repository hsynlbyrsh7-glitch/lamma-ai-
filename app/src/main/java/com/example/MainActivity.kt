package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.AuthSessionState
import com.example.data.AuthUserSnapshot
import com.example.data.attemptAutoSignIn
import com.example.data.configureAppCheck
import com.example.data.onGoogleSignInClicked
import com.example.data.probeAppCheckToken
import com.example.data.signOutFromGoogle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import com.example.data.ExecutiveMetricsCalculator
import com.example.data.SecurityPostureEvaluator
import com.example.data.ToolsUsageTracker
import com.example.ui.screens.AgentWorkspaceScreen
import com.example.ui.screens.AutomationHubScreen
import com.example.ui.screens.BusinessHubScreen
import com.example.ui.screens.CodeStudioScreen
import com.example.ui.screens.ExecutiveDashboardScreen
import com.example.ui.screens.IdeaLabScreen
import com.example.ui.screens.SecurityAuditScreen
import com.example.ui.screens.SmartMarketingScreen
import com.example.ui.screens.SmartToolsGatewayScreen
import com.example.ui.screens.SmartTranslatorScreen
import com.example.ui.screens.SocialPermissionsScreen
import com.example.ui.screens.LammaIntroExperience
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.VideoStudioViewModel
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
    private val _pendingOAuthCallback = MutableStateFlow<Uri?>(null)
    val pendingOAuthCallback = _pendingOAuthCallback.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)
        captureOAuthCallback(intent)

        // STEP 2: Full-bleed dark edge-to-edge system bars matching LAMMA AI void black theme.
        val barColor = LammaVoidBlack.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(barColor),
            navigationBarStyle = SystemBarStyle.dark(barColor),
        )

        // STEP 3: Render Compose UI.
        setContent {
            LammaAiTheme {
                val callbackUri by pendingOAuthCallback.collectAsStateWithLifecycle()
                LammaRootApp(
                    pendingOAuthCallback = callbackUri,
                    onConsumeOAuthCallback = { _pendingOAuthCallback.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        captureOAuthCallback(intent)
    }

    private fun captureOAuthCallback(intent: Intent?) {
        val data = intent?.data ?: return
        val path = data.path.orEmpty()
        if (data.scheme == "lammaai" && data.host == "oauth" && (path.isEmpty() || path.startsWith("/callback"))) {
            _pendingOAuthCallback.value = data
        }
    }
}

@Composable
private fun LammaRootApp(
    pendingOAuthCallback: Uri? = null,
    onConsumeOAuthCallback: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var authState by remember { mutableStateOf<AuthSessionState>(AuthSessionState.Restoring) }
    var showIntro by rememberSaveable { mutableStateOf(true) }

    // Keep root auth state synced strictly with live FirebaseAuth.currentUser after sign-in/restore completes.
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val liveUser = auth.currentUser
            val current = authState
            when (current) {
                is AuthSessionState.Authenticated -> {
                    if (liveUser == null || liveUser.uid.isBlank()) {
                        authState = AuthSessionState.Unauthenticated
                    } else if (liveUser.uid != current.user.uid) {
                        // Account switched unexpectedly: re-verify persisted session & ID token before entering shell.
                        authState = AuthSessionState.Restoring
                        attemptAutoSignIn(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = {},
                            onUnauthenticated = {},
                            onSessionState = { next -> authState = next },
                        )
                    }
                }
                else -> Unit // Never bypass restorePersistedSession/completeGoogleSignIn ID token verification.
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {},
            onUnauthenticated = {},
            onSessionState = { next -> authState = next },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = authState) {
        AuthSessionState.Restoring -> {
            AuthSessionLoadingGate(label = "جاري استعادة جلسة Firebase Auth بأمان...")
        }
        is AuthSessionState.SigningIn -> {
            AuthScreen(
                onAuthSuccess = {},
                externalLoading = true,
                loadingLabel = state.stepLabelAr,
                externalError = null,
                onSignInClick = {},
            )
        }
        AuthSessionState.Unauthenticated -> {
            AuthScreen(
                onAuthSuccess = {},
                externalLoading = false,
                externalError = null,
                onSignInClick = {
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {},
                        onAuthError = {},
                        onAuthCancelled = {},
                        onSessionState = { next -> authState = next },
                    )
                },
            )
        }
        is AuthSessionState.Error -> {
            val formattedError = buildString {
                append("[${state.code}] ${state.messageAr}")
                if (state.rawDetail.isNotBlank() && !state.messageAr.contains(state.rawDetail)) {
                    append("\n${state.rawDetail.take(220)}")
                }
            }
            AuthScreen(
                onAuthSuccess = {},
                externalLoading = false,
                externalError = formattedError,
                onSignInClick = {
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {},
                        onAuthError = {},
                        onAuthCancelled = {},
                        onSessionState = { next -> authState = next },
                    )
                },
            )
        }
        is AuthSessionState.Authenticated -> {
            val liveFirebaseUser = Firebase.auth.currentUser
            if (liveFirebaseUser == null || liveFirebaseUser.uid != state.user.uid) {
                LaunchedEffect(state.user.uid) {
                    authState = AuthSessionState.Restoring
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {},
                        onUnauthenticated = {},
                        onSessionState = { next -> authState = next },
                    )
                }
                AuthSessionLoadingGate(label = "جاري التحقق من مطابقة FirebaseAuth.currentUser...")
            } else {
                key(liveFirebaseUser.uid) {
                    AuthenticatedLammaShell(
                        currentUser = liveFirebaseUser,
                        authSnapshot = state.user,
                        credentialManager = credentialManager,
                        pendingOAuthCallback = pendingOAuthCallback,
                        onConsumeOAuthCallback = onConsumeOAuthCallback,
                        onSignedOut = { authState = AuthSessionState.Unauthenticated },
                    )
                }
            }
        }
        }

        AnimatedVisibility(
            visible = showIntro,
            exit = fadeOut(animationSpec = tween(durationMillis = 420)) +
                scaleOut(animationSpec = tween(durationMillis = 420), targetScale = 1.06f),
            modifier = Modifier.fillMaxSize(),
        ) {
            LammaIntroExperience(onFinished = { showIntro = false })
        }
    }
}

@Composable
private fun AuthSessionLoadingGate(label: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LammaVoidBlack),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            androidx.compose.material3.CircularProgressIndicator(
                color = LammaNeonPurple,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = label,
                color = LammaSoftLavender,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AuthenticatedLammaShell(
    currentUser: FirebaseUser,
    authSnapshot: AuthUserSnapshot,
    credentialManager: CredentialManager,
    pendingOAuthCallback: Uri? = null,
    onConsumeOAuthCallback: () -> Unit = {},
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
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                LammaViewModel(
                    repository = LammaRepository(db),
                    platformRepo = LammaPlatformRepository(db, databaseId = dbId),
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
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                PlatformViewModel(
                    coreRepo = LammaRepository(db),
                    repo = LammaPlatformRepository(db, databaseId = dbId),
                    ownerRepo = LammaOwnerRepository(db),
                    aiService = aiService,
                    currentUserId = currentUser.uid,
                    onToast = { msg -> viewModel.postMessage(msg) },
                    auth = Firebase.auth,
                )
            }
        }
    )

    val videoStudioVm: VideoStudioViewModel = viewModel(
        key = "video_studio_${currentUser.uid}",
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
    val socialOAuthState by platformVm.socialOAuthState.collectAsStateWithLifecycle()
    val phase2State by platformVm.phase2.uiState.collectAsStateWithLifecycle()
    val phase3To9State by platformVm.phase3To9.uiState.collectAsStateWithLifecycle()
    val socialHubState by platformVm.socialHub.uiState.collectAsStateWithLifecycle()
    val appCheckState by AppCheckDiagnostics.state.collectAsStateWithLifecycle()
    val toolMetrics by ToolsUsageTracker.snapshots.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedAgentRoleKey by remember { mutableStateOf("orchestrator") }

    LaunchedEffect(Unit) {
        platformVm.phase2.attachTracker(context)
    }

    LaunchedEffect(pendingOAuthCallback, adminStatus.isOwner) {
        if (pendingOAuthCallback != null && adminStatus.isOwner) {
            viewModel.selectTab(AppTab.OWNER_SOCIAL_PERMS)
            platformVm.handleOAuthCallbackUri(context, pendingOAuthCallback)
            onConsumeOAuthCallback()
        }
    }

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
                AppTab.AGENT_WORKSPACE -> AppTab.AGENT_DETAIL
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
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(Color(0xFF120526).copy(alpha = 0.96f), LammaVoidBlack)
                                    ),
                                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                )
                                .border(
                                    width = 1.3.dp,
                                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(
                                            LammaElectricViolet.copy(alpha = 0.35f),
                                            LammaMagentaGlow.copy(alpha = 0.95f),
                                            LammaNeonPurple,
                                            LammaElectricViolet.copy(alpha = 0.35f),
                                        )
                                    ),
                                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                ),
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                contentColor = LammaSoftLavender,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                navItems.forEach { (tab, label, icons) ->
                                    val selected = activeTab == tab || (tab == AppTab.AGENTS && activeTab in setOf(AppTab.AGENT_DETAIL, AppTab.AGENT_WORKSPACE))
                                    val isHomeCenter = tab == AppTab.HOME
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                if (selected) icons.first else icons.second,
                                                contentDescription = label,
                                                tint = if (selected) Color.White else LammaSoftLavender.copy(alpha = 0.65f),
                                            )
                                        },
                                        label = {
                                            Text(
                                                label,
                                                maxLines = 1,
                                                color = if (selected) Color.White else LammaSoftLavender.copy(alpha = 0.65f),
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.White,
                                            selectedTextColor = Color.White,
                                            indicatorColor = if (isHomeCenter) LammaNeonPurple.copy(alpha = 0.72f) else LammaElectricViolet.copy(alpha = 0.55f),
                                            unselectedIconColor = LammaSoftLavender.copy(alpha = 0.65f),
                                            unselectedTextColor = LammaSoftLavender.copy(alpha = 0.65f),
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
                                val selected = activeTab == tab || (tab == AppTab.AGENTS && activeTab in setOf(AppTab.AGENT_DETAIL, AppTab.AGENT_WORKSPACE))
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
                                    if (target in ownerTabs && !adminStatus.isOwner) {
                                        viewModel.postMessage(adminStatus.denialMessageAr())
                                        return@HomeHubScreen
                                    }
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
                                onOpenWorkspace = { roleKey ->
                                    selectedAgentRoleKey = roleKey
                                    platformVm.phase2.selectWorkspaceAgent(roleKey)
                                    viewModel.selectTab(AppTab.AGENT_WORKSPACE)
                                },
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
                                isSearchBusy = phase2State.isSearchBusy,
                                searchOutput = phase2State.searchOutput,
                                searchSources = phase2State.searchSources,
                                onRunUniversalSearch = { query, urlsRaw, scope ->
                                    platformVm.phase2.runUniversalSearch(query, urlsRaw, scope, selectedDialect, memoriesList)
                                },
                                onScheduleSearchFollowUp = { title, url, delayMinutes ->
                                    platformVm.phase2.schedulePeriodicSearchFollowUp(context, title, url, delayMinutes)
                                },
                                isSummaryBusy = phase2State.isSummaryBusy,
                                summaryOutput = phase2State.summaryOutput,
                                summarySourceLabel = phase2State.summarySourceLabel,
                                onRunSmartSummary = { mode, title, url, rawText, question ->
                                    platformVm.phase2.runSmartSummary(mode, title, url, rawText, question, selectedDialect, memoriesList)
                                },
                                onSaveCustomResearch = { title, url, content, sourceType ->
                                    platformVm.phase2.saveResearchReport(title, url, content, sourceType)
                                },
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
                                isOwner = adminStatus.isOwner,
                                onOpenAccountsManager = {
                                    platformVm.socialHub.selectSubTab(com.example.data.SocialHubSubTab.ACCOUNTS)
                                },
                                hubState = socialHubState,
                                connections = socialConnections,
                                oauthState = socialOAuthState,
                                isOAuthBusy = isDiagnosticsBusy,
                                onHydrateHub = { platformVm.socialHub.hydrate(context) },
                                onSelectSubTab = { tab -> platformVm.socialHub.selectSubTab(tab) },
                                onRunTeamCommand = { cmd ->
                                    platformVm.socialHub.runTeamCampaign(context, cmd, selectedDialect, memoriesList, socialConnections)
                                },
                                onUpdateStudioSpec = { fn -> platformVm.socialHub.updateStudioSpec(fn) },
                                onGeneratePoster = { platformVm.socialHub.generatePoster(context) },
                                onGenerateVideo = { platformVm.socialHub.generateVideo(context) },
                                onExportMediaFile = { src, uri -> platformVm.socialHub.exportFileToUri(context, src, uri) },
                                onSendStudioToApproval = { platformVm.socialHub.sendStudioToApprovalQueue(context) },
                                onApproveAndPublish = { item ->
                                    val conn = socialConnections.firstOrNull {
                                        com.example.data.SocialPlatform.fromRaw(it.platform) == item.platformEnum
                                    }
                                    val isConnected = conn?.statusEnum == com.example.data.SocialConnectionStatus.CONNECTED
                                    if (!isConnected) {
                                        platformVm.socialHub.updateApprovalStatus(
                                            context, item.id, com.example.data.SocialApprovalStatus.NEEDS_CONNECTION,
                                        )
                                        viewModel.postMessage("تم اعتماد المحتوى وحفظه. اربط حساب ${item.platformEnum.labelAr} من تبويب (الحسابات) للنشر الفعلي أو استخدم التصدير/المشاركة.")
                                    } else if (item.platformEnum == com.example.data.SocialPlatform.YOUTUBE && item.isVideo && item.mediaFilePath.isNotBlank()) {
                                        val file = java.io.File(item.mediaFilePath)
                                        if (file.exists()) {
                                            platformVm.uploadYouTubeVideo(
                                                context, Uri.fromFile(file), item.title, item.caption, "unlisted", ownerApproved = true,
                                            )
                                            platformVm.socialHub.updateApprovalStatus(
                                                context, item.id, com.example.data.SocialApprovalStatus.APPROVED_READY,
                                            )
                                            viewModel.postMessage("بدأت عملية الرفع الرسمي إلى YouTube بعد موافقتك — راجع التقدم في تبويب (الحسابات).")
                                        } else {
                                            viewModel.postMessage("ملف الفيديو غير موجود على الجهاز؛ أعد إنتاجه من الاستوديو.")
                                        }
                                    } else {
                                        platformVm.socialHub.updateApprovalStatus(
                                            context, item.id, com.example.data.SocialApprovalStatus.APPROVED_READY,
                                        )
                                        platformVm.socialHub.selectSubTab(com.example.data.SocialHubSubTab.ACCOUNTS)
                                        viewModel.postMessage("تم اعتماد المحتوى — أكمل نشره من بطاقة ${item.platformEnum.labelAr} في تبويب (الحسابات) (الوسائط لـ FB/IG/TikTok تحتاج رابط HTTPS عام أو تصدير الملف).")
                                    }
                                },
                                onScheduleApproval = { item, mins ->
                                    platformVm.socialHub.scheduleApprovalReminder(context, item, mins)
                                },
                                onRejectApproval = { item ->
                                    platformVm.socialHub.updateApprovalStatus(context, item.id, com.example.data.SocialApprovalStatus.REJECTED)
                                    viewModel.postMessage("تم رفض المحتوى وإيقاف نشره.")
                                },
                                onDeleteApproval = { item ->
                                    platformVm.socialHub.deleteApprovalItem(context, item.id)
                                },
                                onToast = { msg -> viewModel.postMessage(msg) },
                                onHydrateOAuth = { platformVm.hydrateSocialOAuthState(context) },
                                onYouTubeAuthorized = { token, scopes -> platformVm.onYouTubeAuthorized(context, token, scopes) },
                                onYouTubeAuthError = { msg -> platformVm.onYouTubeAuthError(msg) },
                                onRefreshYouTube = { platformVm.refreshYouTubeData(context) },
                                onUploadYouTubeVideo = { uri, title, desc, privacy ->
                                    platformVm.uploadYouTubeVideo(context, uri, title, desc, privacy, ownerApproved = true)
                                },
                                onSaveBrokerUrl = { url -> platformVm.saveBrokerBaseUrl(context, url) },
                                onClearBrokerUrl = { platformVm.clearBrokerBaseUrl(context) },
                                onStartBrokerOAuth = { plat, openUrl -> platformVm.startBrokerOAuth(context, plat, openUrl) },
                                onFetchBrokerInsights = { plat -> platformVm.fetchBrokerInsights(context, plat) },
                                onSelectBrokerAccount = { plat, accId -> platformVm.selectBrokerAccount(context, plat, accId) },
                                onPublishViaBroker = { plat, req ->
                                    platformVm.publishViaBroker(context, plat, req, ownerApproved = true)
                                },
                                onCheckPlatform = { plat -> platformVm.checkSocialConnection(context, plat) },
                                onCheckAllPlatforms = { platformVm.checkAllSocialConnections(context) },
                                onDisconnectPlatform = { plat -> platformVm.disconnectSocialConnection(plat, context) },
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
                                adminStatus = adminStatus,
                                onRefreshAdminStatus = { platformVm.refreshAdminStatus(forceTokenRefresh = true) },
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
                                    if (adminStatus.isOwner) {
                                        viewModel.selectTab(AppTab.OWNER_SOCIAL_PERMS)
                                    } else {
                                        viewModel.postMessage(adminStatus.denialMessageAr())
                                    }
                                },
                                onOpenServiceControl = {
                                    if (adminStatus.isOwner) {
                                        viewModel.selectTab(AppTab.OWNER_SERVICE_CENTER)
                                    } else {
                                        viewModel.postMessage(adminStatus.denialMessageAr())
                                    }
                                },
                                onOpenPerformanceReports = {
                                    if (adminStatus.isOwner) {
                                        viewModel.selectTab(AppTab.OWNER_REPORTS)
                                    } else {
                                        viewModel.postMessage(adminStatus.denialMessageAr())
                                    }
                                },
                                onSubmitCommand = { cmd -> platformVm.submitOwnerCommand(cmd, selectedDialect, memoriesList.size) },
                                onApproveProposal = { platformVm.approveOwnerProposal(context, memoriesList.size) },
                                onDismissProposal = { platformVm.dismissOwnerProposal() },
                                onCancelTask = { id -> platformVm.cancelTask(context, id) },
                                onScheduleTestTask = {
                                    platformVm.scheduleQuickReminder(context, "فحص صحة LAMMA AI", "مهمة فحص خلفية مجدولة من عقل الصانع", 15L)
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
                                oauthState = socialOAuthState,
                                onBack = { viewModel.selectTab(AppTab.OWNER_BRAIN) },
                                onHydrateOAuth = { platformVm.hydrateSocialOAuthState(context) },
                                onYouTubeAuthorized = { token, scopes ->
                                    platformVm.onYouTubeAuthorized(context, token, scopes)
                                },
                                onYouTubeAuthError = { msg -> platformVm.onYouTubeAuthError(msg) },
                                onRefreshYouTube = { platformVm.refreshYouTubeData(context) },
                                onUploadYouTubeVideo = { uri, title, desc, privacy ->
                                    platformVm.uploadYouTubeVideo(context, uri, title, desc, privacy, ownerApproved = true)
                                },
                                onSaveBrokerUrl = { url -> platformVm.saveBrokerBaseUrl(context, url) },
                                onClearBrokerUrl = { platformVm.clearBrokerBaseUrl(context) },
                                onStartBrokerOAuth = { plat, openUrl ->
                                    platformVm.startBrokerOAuth(context, plat, openUrl)
                                },
                                onFetchBrokerInsights = { plat -> platformVm.fetchBrokerInsights(context, plat) },
                                onSelectBrokerAccount = { plat, accId ->
                                    platformVm.selectBrokerAccount(context, plat, accId)
                                },
                                onPublishViaBroker = { plat, req ->
                                    platformVm.publishViaBroker(context, plat, req, ownerApproved = true)
                                },
                                onCheckPlatform = { plat -> platformVm.checkSocialConnection(context, plat) },
                                onCheckAll = { platformVm.checkAllSocialConnections(context) },
                                onDisconnect = { plat -> platformVm.disconnectSocialConnection(plat, context) },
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

                            AppTab.MARKETING -> SmartMarketingScreen(
                                isBusy = phase2State.isMarketingBusy,
                                outputText = phase2State.marketingOutput,
                                activeMode = phase2State.marketingMode,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onRun = { mode, subject, audience, budget ->
                                    platformVm.phase2.runSmartMarketing(mode, subject, audience, budget, selectedDialect, memoriesList)
                                },
                                onSaveToContent = { title, body -> platformVm.phase2.saveMarketingContent(title, body) },
                                onSaveToMemory = { title, body -> platformVm.phase2.saveToBrainMemory(title, body) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.IDEA_LAB -> IdeaLabScreen(
                                isBusy = phase2State.isIdeaLabBusy,
                                outputText = phase2State.ideaLabOutput,
                                activeMode = phase2State.ideaLabMode,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onRun = { mode, idea, constraints ->
                                    platformVm.phase2.runIdeaLab(mode, idea, constraints, selectedDialect, memoriesList)
                                },
                                onSaveReport = { title, body -> platformVm.phase2.saveResearchReport(title, "", body, "IDEA_LAB") },
                                onSaveMemory = { title, body -> platformVm.phase2.saveToBrainMemory(title, body) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.TRANSLATOR -> SmartTranslatorScreen(
                                isBusy = phase2State.isTranslateBusy,
                                translatedOutput = phase2State.translatedOutput,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onTranslate = { text, src, dst, hint ->
                                    platformVm.phase2.runTranslation(text, src, dst, hint, selectedDialect)
                                },
                                onSaveTranslation = { title, body ->
                                    platformVm.phase2.saveResearchReport(title, "", body, "TRANSLATION")
                                },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.TOOLS_GATEWAY -> {
                                val providers = remember(toolMetrics, socialOAuthState.brokerBaseUrl) {
                                    platformVm.phase2.buildGatewayProviders(toolMetrics, socialOAuthState.brokerBaseUrl.isNotBlank())
                                }
                                SmartToolsGatewayScreen(
                                    providers = providers,
                                    lastProbedStatus = phase2State.lastProbedStatus,
                                    onBack = { viewModel.selectTab(AppTab.HOME) },
                                    onProbeUrlFetcher = { platformVm.phase2.probeUrlFetcherHealth() },
                                    onResetCounters = { platformVm.phase2.resetGatewayCounters() },
                                )
                            }

                            AppTab.AGENT_WORKSPACE -> AgentWorkspaceScreen(
                                state = phase2State.workspace,
                                onBack = { viewModel.selectTab(AppTab.AGENT_DETAIL) },
                                onSelectAgent = { roleKey ->
                                    selectedAgentRoleKey = roleKey
                                    platformVm.phase2.selectWorkspaceAgent(roleKey)
                                },
                                onAdjustFontSize = { delta -> platformVm.phase2.adjustWorkspaceFontSize(delta) },
                                onRunTask = { roleKey, prompt ->
                                    platformVm.phase2.runWorkspaceTask(roleKey, prompt, selectedDialect, memoriesList)
                                },
                                onSaveEntryToMemory = { title, body ->
                                    platformVm.phase2.saveToBrainMemory(title, body, com.example.data.MemoryCategory.AGENT_MEMORY)
                                },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.BUSINESS_HUB -> BusinessHubScreen(
                                projects = projects,
                                tasks = tasks,
                                isBusinessBusy = phase3To9State.isBusinessBusy,
                                businessMode = phase3To9State.businessMode,
                                businessOutput = phase3To9State.businessOutput,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onCreateProject = { name, type, summary ->
                                    platformVm.phase3To9.createProject(name, type, summary)
                                },
                                onDeleteProject = { id -> platformVm.phase3To9.deleteProject(id) },
                                onCreateTask = { title, detail, kind ->
                                    platformVm.phase3To9.createManualTask(title, detail, kind)
                                },
                                onMarkTaskStatus = { id, status ->
                                    platformVm.phase3To9.markTaskStatus(id, status)
                                },
                                onRunBusinessAi = { mode, input, extra ->
                                    platformVm.phase3To9.runBusinessAssistant(mode, input, extra, selectedDialect, memoriesList)
                                },
                                onSaveToMemory = { title, body ->
                                    platformVm.phase3To9.saveToMemory(title, body)
                                },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.CODE_STUDIO -> CodeStudioScreen(
                                isBusy = phase3To9State.isCodeBusy,
                                activeMode = phase3To9State.codeMode,
                                activeLanguage = phase3To9State.codeLanguage,
                                outputText = phase3To9State.codeOutput,
                                localFindings = phase3To9State.localCodeFindings,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onRunLocalScan = { code -> platformVm.phase3To9.runLocalCodeScan(code) },
                                onRunAi = { mode, lang, input ->
                                    platformVm.phase3To9.runCodeAssistant(mode, lang, input, selectedDialect, memoriesList)
                                },
                                onSaveToMemory = { title, body ->
                                    platformVm.phase3To9.saveToMemory(title, body)
                                },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.AUTOMATIONS -> AutomationHubScreen(
                                tasks = tasks,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onScheduleWorkflow = { title, detail, mode, delayMins, url ->
                                    platformVm.phase3To9.scheduleWorkflow(context, title, detail, mode, delayMins, url)
                                },
                                onRunSystemDiagnostic = {
                                    platformVm.runFullSystemDiagnostic(context, memoriesList.size)
                                },
                                onCancelTask = { id -> platformVm.cancelTask(context, id) },
                            )

                            AppTab.EXECUTIVE_DASHBOARD -> {
                                val metrics = remember(
                                    projects, tasks, memoriesList, researchItems, contentItems,
                                    socialDrafts, taskReports, serviceControls, toolMetrics
                                ) {
                                    ExecutiveMetricsCalculator.calculate(
                                        projects = projects,
                                        tasks = tasks,
                                        memories = memoriesList,
                                        research = researchItems,
                                        content = contentItems,
                                        socialDrafts = socialDrafts,
                                        reports = taskReports,
                                        serviceControls = serviceControls,
                                        totalServicesCount = ServiceGate.ALL_SERVICE_IDS.size,
                                        toolMetrics = toolMetrics,
                                    )
                                }
                                ExecutiveDashboardScreen(
                                    metrics = metrics,
                                    onBack = { viewModel.selectTab(AppTab.HOME) },
                                    onSaveReportToMemory = { title, body ->
                                        platformVm.phase3To9.saveToMemory(title, body)
                                    },
                                    onShowMessage = { msg -> viewModel.postMessage(msg) },
                                )
                            }

                            AppTab.SECURITY_AUDIT -> {
                                val checks = remember(
                                    adminStatus.isOwner, appCheckState, localBackups.size,
                                    auditLogs, socialOAuthState.brokerBaseUrl
                                ) {
                                    val errorCount = auditLogs.count { it.status.equals("ERROR", ignoreCase = true) }
                                    val appCheckOk = appCheckState.lastTokenProbeOk == true
                                    val appCheckMsg = appCheckState.lastTokenProbeError.ifBlank {
                                        if (appCheckOk) "رمز App Check نشط وموثّق (${appCheckState.providerMode.labelAr})."
                                        else appCheckState.lastInitError.ifBlank { "الوضع: ${appCheckState.providerMode.labelAr} — اضغط تحديث للتحقق الحي." }
                                    }
                                    SecurityPostureEvaluator.evaluate(
                                        isOwner = adminStatus.isOwner,
                                        appCheckReady = appCheckOk,
                                        appCheckDetail = appCheckMsg,
                                        localBackupCount = localBackups.size,
                                        recentErrorLogsCount = errorCount,
                                        brokerConfigured = socialOAuthState.brokerBaseUrl.isNotBlank(),
                                    )
                                }
                                SecurityAuditScreen(
                                    checks = checks,
                                    auditLogs = auditLogs,
                                    scanFindings = phase3To9State.securityScanFindings,
                                    onBack = { viewModel.selectTab(AppTab.HOME) },
                                    onRunConfigScan = { text -> platformVm.phase3To9.runSecurityConfigScan(text) },
                                    onSaveInstantBackup = { platformVm.saveInstantLocalBackup(context, memoriesList) },
                                    onProbeAppCheck = {
                                        scope.launch {
                                            val res = probeAppCheckToken(context, forceRefresh = true)
                                            viewModel.postMessage(res.userMessageAr)
                                        }
                                    },
                                )
                            }

                            AppTab.VIDEO_STUDIO -> VideoStudioScreen(
                                vm = videoStudioVm,
                                onBack = { viewModel.selectTab(AppTab.HOME) },
                                onShowMessage = { msg -> viewModel.postMessage(msg) },
                            )

                            AppTab.SETTINGS -> {
                                var isProbingAppCheck by remember { mutableStateOf(false) }
                                OwnerSettingsScreen(
                                    displayName = displayName,
                                    email = currentUser.email,
                                    photoUrl = photoUrl,
                                    isOwner = adminStatus.isOwner,
                                    adminStatus = adminStatus,
                                    currentUserUid = currentUser.uid,
                                    authTokenVerified = authSnapshot.idTokenVerified,
                                    onRefreshAdminStatus = { platformVm.refreshAdminStatus(forceTokenRefresh = true) },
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
                                        signOutFromGoogle(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onBeforeSignOut = {},
                                            onSignOutComplete = onSignedOut,
                                        )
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
                            AppTab.CONTENT, AppTab.MARKETING -> ServiceGate.CONTENT_STUDIO
                            AppTab.SOCIAL -> ServiceGate.SOCIAL_MEDIA
                            AppTab.APK_BUILDER, AppTab.CODE_STUDIO -> ServiceGate.APK_BUILDER
                            AppTab.IDEA_LAB, AppTab.TRANSLATOR, AppTab.TOOLS_GATEWAY, AppTab.BUSINESS_HUB -> ServiceGate.MAIN_AI
                            AppTab.AGENT_WORKSPACE -> ServiceGate.AGENT_TEAM
                            AppTab.AUTOMATIONS -> ServiceGate.BACKGROUND_TASKS
                            AppTab.EXECUTIVE_DASHBOARD -> ServiceGate.LAMMA_BRAIN
                            AppTab.SECURITY_AUDIT -> ServiceGate.FIREBASE_SERVICES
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
