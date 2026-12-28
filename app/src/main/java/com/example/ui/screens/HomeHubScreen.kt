package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.AgentRoster
import com.example.data.AuditLogEntry
import com.example.data.Conversation
import com.example.data.DialectMode
import com.example.data.LammaAgent
import com.example.data.LammaTask
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.TaskReport
import com.example.data.TaskStatus
import com.example.data.UiState
import com.example.ui.AppTab
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.example.ui.components.CreatorVerifiedBadge
import com.example.ui.components.LammaCrownIcon
import com.example.ui.components.LammaGlowingBrainCore
import com.example.ui.components.LammaHomeFeatureTile
import com.example.ui.components.NeonCommandModuleCard
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonKpiTile
import com.example.ui.components.NeonPillBadge
import com.example.ui.components.NeonStatusDotRow
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaVoidBlack
import com.example.ui.theme.LammaWarningAmber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class CommandModuleItem(
    val titleAr: String,
    val subtitleAr: String,
    val icon: ImageVector,
    val accent: Color,
    val tag: String,
    val badge: String? = null,
    val action: () -> Unit,
)

@Composable
fun HomeHubScreen(
    displayName: String,
    photoUrl: String?,
    dialectMode: DialectMode,
    isOwner: Boolean,
    conversationsState: UiState<List<Conversation>>,
    memoryCount: Int,
    projectCount: Int,
    teamCount: Int,
    onOpenTab: (AppTab) -> Unit,
    onStartChat: (LammaAgent, String?, Boolean) -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onOpenSettings: () -> Unit,
    serviceControls: List<ServiceControlRecord> = emptyList(),
    auditLogs: List<AuditLogEntry> = emptyList(),
    tasks: List<LammaTask> = emptyList(),
    taskReports: List<TaskReport> = emptyList(),
    onExecuteCommand: (String) -> Unit = { cmd -> onStartChat(LammaAgent.ORCHESTRATOR, cmd, false) },
    onQuickBackup: () -> Unit = { onOpenTab(AppTab.MEMORY) },
    onShowMessage: (String) -> Unit = {},
) {
    var quickCommand by remember { mutableStateOf("") }

    // Real service statuses derived strictly from ServiceGate & serviceControls
    val aiEnabled = remember(serviceControls) {
        ServiceGate.isServiceEnabled(ServiceGate.AI_SERVICES, serviceControls) &&
            ServiceGate.isServiceEnabled(ServiceGate.MAIN_AI, serviceControls)
    }
    val firebaseEnabled = remember(serviceControls) {
        ServiceGate.isServiceEnabled(ServiceGate.FIREBASE_SERVICES, serviceControls)
    }
    val memoryEnabled = remember(serviceControls) {
        ServiceGate.isServiceEnabled(ServiceGate.LAMMA_BRAIN, serviceControls)
    }
    val agentsEnabled = remember(serviceControls) {
        ServiceGate.isServiceEnabled(ServiceGate.AGENT_TEAM, serviceControls)
    }

    // Real KPI calculations (no hardcoded fake percentages or fake counts)
    val todayTasksCount = remember(tasks) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startOfDay = cal.timeInMillis
        tasks.count { (it.createdAt?.toDate()?.time ?: 0L) >= startOfDay }
    }
    val successRateText = remember(tasks, taskReports) {
        val doneTasks = tasks.count { it.statusEnum == TaskStatus.DONE }
        val finishedTasks = tasks.count { it.statusEnum == TaskStatus.DONE || it.statusEnum == TaskStatus.FAILED }
        if (finishedTasks > 0) {
            "${(doneTasks * 100) / finishedTasks}%"
        } else {
            val doneReports = taskReports.count { it.status == "DONE" }
            if (taskReports.isNotEmpty()) "${(doneReports * 100) / taskReports.size}%" else "—"
        }
    }
    val lastUpdatedLabel = remember(tasks, auditLogs) {
        val latestMs = maxOf(
            auditLogs.firstOrNull()?.createdAt?.toDate()?.time ?: 0L,
            tasks.firstOrNull()?.updatedAt?.toDate()?.time ?: 0L,
        )
        if (latestMs > 0L) {
            SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(latestMs))
        } else {
            "نشط الآن"
        }
    }

    // 9 glossy Command Modules matching the attached LAMMA AI reference design
    val modules = listOf(
        CommandModuleItem(
            titleAr = "المساعد الذكي",
            subtitleAr = "محادثة، صوت وتنفيذ الأوامر",
            icon = Icons.Filled.SmartToy,
            accent = LammaNeonPurple,
            tag = "hub_ai",
            action = { onOpenTab(AppTab.CHAT) },
        ),
        CommandModuleItem(
            titleAr = "ذاكرة العقل",
            subtitleAr = "إدارة وحفظ واسترجاع المعرفة",
            icon = Icons.Filled.Memory,
            accent = LammaCyanPulse,
            tag = "hub_memory",
            badge = "$memoryCount سجل",
            action = { onOpenTab(AppTab.MEMORY) },
        ),
        CommandModuleItem(
            titleAr = "فريق الوكلاء",
            subtitleAr = "صفحة مستقلة ومهام لكل وكيل",
            icon = Icons.Filled.AutoAwesome,
            accent = LammaMagentaGlow,
            tag = "hub_agents",
            badge = "${AgentRoster.nineRoles.size} وكلاء",
            action = { onOpenTab(AppTab.AGENTS) },
        ),
        CommandModuleItem(
            titleAr = "أدوات المشروع",
            subtitleAr = "فحص ZIP ومراجعة أخطاء APK",
            icon = Icons.Filled.Code,
            accent = LammaWarningAmber,
            tag = "hub_apk",
            badge = if (projectCount > 0) "$projectCount مشاريع" else null,
            action = { onOpenTab(AppTab.APK_BUILDER) },
        ),
        CommandModuleItem(
            titleAr = "منصات التواصل",
            subtitleAr = "مسودات وجدولة 6 منصات",
            icon = Icons.Filled.Share,
            accent = LammaSuccessNeon,
            tag = "hub_social",
            action = { onOpenTab(AppTab.SOCIAL) },
        ),
        CommandModuleItem(
            titleAr = "صناعة المحتوى",
            subtitleAr = "نصوص • صور/فيديو Prompt • صوت",
            icon = Icons.Filled.MovieCreation,
            accent = Color(0xFFF472B6),
            tag = "hub_content",
            action = { onOpenTab(AppTab.CONTENT) },
        ),
        CommandModuleItem(
            titleAr = "النسخ الاحتياطية",
            subtitleAr = "حفظ واستعادة LAMMA_BRAIN",
            icon = Icons.Filled.Backup,
            accent = LammaCyanPulse,
            tag = "hub_backups",
            action = {
                onQuickBackup()
                onOpenTab(AppTab.MEMORY)
            },
        ),
        CommandModuleItem(
            titleAr = "التقارير والتحليلات",
            subtitleAr = "المهام والنتائج والأخطاء",
            icon = Icons.Filled.BarChart,
            accent = LammaElectricViolet,
            tag = "hub_reports",
            badge = if (isOwner) "${taskReports.size} تقرير" else "للصانع",
            action = {
                if (isOwner) onOpenTab(AppTab.OWNER_REPORTS)
                else onShowMessage("تقارير النظام مخصصة لحساب الصانع المعتمد في admins/{uid}.")
            },
        ),
        CommandModuleItem(
            titleAr = "الإعدادات المتقدمة",
            subtitleAr = "صلاحيات • تخصيص • أمان",
            icon = Icons.Filled.Settings,
            accent = LammaSoftLavender,
            tag = "hub_settings",
            action = onOpenSettings,
        ),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 920.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Exact Reference Top Brand Hero: Crown + LAMMA AI + Tagline + Settings/Avatar
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OwnerIdentityChip(isOwner = isOwner, displayName = displayName)
                    BrandTagAndAvatar(
                        dialectMode = dialectMode,
                        photoUrl = photoUrl,
                        onOpenSettings = onOpenSettings,
                    )
                }
                LammaCrownIcon(size = 42.dp, modifier = Modifier.padding(top = 2.dp))
                Text(
                    text = "LAMMA AI",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = LammaTextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 30.sp,
                        letterSpacing = 1.2.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "ذكاء اصطناعي .. بإبداع لا محدود",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = LammaSoftLavender,
                        fontWeight = FontWeight.Medium,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        }

        // 2. Exact Reference Hero Row: Glass Welcome Bubble (Right/RTL Start) + Robot Hero (Left/RTL End)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.15f)
                        .shadow(14.dp, RoundedCornerShape(20.dp), ambientColor = LammaElectricViolet, spotColor = LammaMagentaGlow)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1F0C3A).copy(alpha = 0.92f), Color(0xFF0E0420).copy(alpha = 0.95f))
                            )
                        )
                        .border(
                            1.3.dp,
                            Brush.linearGradient(listOf(LammaSoftLavender.copy(alpha = 0.7f), LammaNeonPurple.copy(alpha = 0.5f))),
                            RoundedCornerShape(20.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Welcome to LAMMA AI",
                                style = MaterialTheme.typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.Bold),
                            )
                        }
                        Text(
                            text = "كيف يمكنني مساعدتك اليوم؟",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaSoftLavender.copy(alpha = 0.92f)),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(142.dp)
                        .clip(RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.lamma_robot_hero),
                        contentDescription = "LAMMA AI",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // 3. Exact Reference Prompt Bar (Neon Violet Rounded Bar + Wand + Glowing Send Button)
        item {
            ReferencePromptBar(
                command = quickCommand,
                onCommandChange = { quickCommand = it },
                onExecute = {
                    if (quickCommand.isNotBlank()) {
                        val cmd = quickCommand.trim()
                        quickCommand = ""
                        onExecuteCommand(cmd)
                    }
                },
                onVoiceClick = { onStartChat(LammaAgent.ASSISTANT, null, true) },
            )
        }

        // 4. Exact Reference 3x2 Feature Grid (Row 1 RTL: Design Studio | Social Mgmt HIGHLIGHTED | Universal Search)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LammaHomeFeatureTile(
                        title = "استوديو\nالتصميم",
                        icon = Icons.Filled.AutoFixHigh,
                        highlighted = false,
                        onClick = { onOpenTab(AppTab.SOCIAL) },
                        modifier = Modifier.weight(1f),
                        testTag = "home_tile_design_studio",
                    )
                    LammaHomeFeatureTile(
                        title = "إدارة السوشيال\nميديا",
                        icon = Icons.Filled.Share,
                        highlighted = true,
                        onClick = { onOpenTab(AppTab.SOCIAL) },
                        modifier = Modifier.weight(1f),
                        testTag = "home_tile_social_mgmt",
                    )
                    LammaHomeFeatureTile(
                        title = "البحث\nالشامل",
                        icon = Icons.Filled.Public,
                        highlighted = false,
                        onClick = { onOpenTab(AppTab.RESEARCH) },
                        modifier = Modifier.weight(1f),
                        testTag = "home_tile_universal_search",
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LammaHomeFeatureTile(
                        title = "إدارة\nالمهام",
                        icon = Icons.Filled.Assignment,
                        highlighted = false,
                        onClick = { onOpenTab(AppTab.BUSINESS_HUB) },
                        modifier = Modifier.weight(1f),
                        testTag = "home_tile_tasks",
                    )
                    LammaHomeFeatureTile(
                        title = "المساعد\nالذكي",
                        icon = Icons.Filled.AutoAwesome,
                        highlighted = false,
                        onClick = { onOpenTab(AppTab.CHAT) },
                        modifier = Modifier.weight(1f),
                        testTag = "home_tile_assistant",
                    )
                    LammaHomeFeatureTile(
                        title = "AI Video\nStudio",
                        icon = Icons.Filled.MovieCreation,
                        highlighted = false,
                        onClick = { onOpenTab(AppTab.VIDEO_STUDIO) },
                        modifier = Modifier.weight(1f),
                        testTag = "home_tile_video_studio",
                    )
                }
            }
        }

        // System Status Telemetry (real live states)
        item {
            SystemStatusCard(
                aiEnabled = aiEnabled,
                firebaseEnabled = firebaseEnabled,
                memoryEnabled = memoryEnabled,
                memoryCount = memoryCount,
                agentsEnabled = agentsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Quick Owner Brain + Research Access Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isOwner) {
                    NeonGlassCard(
                        onClick = { onOpenTab(AppTab.OWNER_BRAIN) },
                        borderColor = LammaMagentaGlow,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("hub_owner_brain"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            LammaElectricViolet.copy(alpha = 0.35f),
                                            LammaMagentaGlow.copy(alpha = 0.16f),
                                        )
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("عقل الصانع • OWNER BRAIN", style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("التنفيذ الموحد (10 مراحل) والخدمات", style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                NeonGlassCard(
                    onClick = { onOpenTab(AppTab.RESEARCH) },
                    borderColor = LammaCyanPulse.copy(alpha = 0.7f),
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hub_research"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("البحث والإنترنت", style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold), maxLines = 1)
                            Text("روابط وصور ومقارنات", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary), maxLines = 1)
                        }
                    }
                }
            }
        }

        // Phase 2 Quick Intelligence Strip
        item {
            val phase2Cards = listOf(
                CommandModuleItem("التسويق الذكي", "السوق • متجر لَمّة", Icons.Filled.Campaign, LammaWarningAmber, "hub_marketing") {
                    onOpenTab(AppTab.MARKETING)
                },
                CommandModuleItem("مختبر الأفكار", "جدوى • مخاطر • خطط", Icons.Filled.Lightbulb, LammaMagentaGlow, "hub_idea_lab") {
                    onOpenTab(AppTab.IDEA_LAB)
                },
                CommandModuleItem("المترجم الذكي", "فصحى • ليبي • عالمي", Icons.Filled.Translate, LammaCyanPulse, "hub_translator") {
                    onOpenTab(AppTab.TRANSLATOR)
                },
                CommandModuleItem("بوابة الأدوات", "النماذج • الاستهلاك", Icons.Filled.Hub, LammaSuccessNeon, "hub_tools_gateway") {
                    onOpenTab(AppTab.TOOLS_GATEWAY)
                },
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(phase2Cards, key = { it.tag }) { card ->
                    NeonGlassCard(
                        onClick = card.action,
                        borderColor = card.accent.copy(alpha = 0.65f),
                        cornerRadius = 14.dp,
                        modifier = Modifier.testTag(card.tag),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(card.icon, contentDescription = null, tint = card.accent, modifier = Modifier.size(20.dp))
                            Column {
                                Text(card.titleAr, style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold), maxLines = 1)
                                Text(card.subtitleAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Phase 3-9 Operations & Command Strip
        item {
            val opsCards = listOf(
                CommandModuleItem("إدارة الأعمال", "مشاريع • مهام • عروض", Icons.Filled.BusinessCenter, LammaCyanPulse, "hub_business") {
                    onOpenTab(AppTab.BUSINESS_HUB)
                },
                CommandModuleItem("استوديو الكود", "توليد • فحص أمني", Icons.Filled.Code, LammaNeonPurple, "hub_code_studio") {
                    onOpenTab(AppTab.CODE_STUDIO)
                },
                CommandModuleItem("الأتمتة", "سير العمل • جدولة", Icons.Filled.AutoMode, LammaMagentaGlow, "hub_automations") {
                    onOpenTab(AppTab.AUTOMATIONS)
                },
                CommandModuleItem("لوحة القيادة", "مؤشرات • رسوم فعلية", Icons.Filled.Analytics, LammaSuccessNeon, "hub_exec_dashboard") {
                    onOpenTab(AppTab.EXECUTIVE_DASHBOARD)
                },
                CommandModuleItem("مركز الأمان", "تدقيق • نسخ • فحص", Icons.Filled.Security, LammaWarningAmber, "hub_security_audit") {
                    onOpenTab(AppTab.SECURITY_AUDIT)
                },
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(opsCards, key = { it.tag }) { card ->
                    NeonGlassCard(
                        onClick = card.action,
                        borderColor = card.accent.copy(alpha = 0.65f),
                        cornerRadius = 14.dp,
                        modifier = Modifier.testTag(card.tag),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(card.icon, contentDescription = null, tint = card.accent, modifier = Modifier.size(20.dp))
                            Column {
                                Text(card.titleAr, style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold), maxLines = 1)
                                Text(card.subtitleAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // 3. 9-Card Adaptive Command Modules Grid (3 cols on >= 600.dp, 2 cols on phones)
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 600.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    modules.chunked(cols).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { item ->
                                NeonCommandModuleCard(
                                    titleAr = item.titleAr,
                                    subtitleAr = item.subtitleAr,
                                    icon = item.icon,
                                    accent = item.accent,
                                    tag = item.tag,
                                    badgeText = item.badge,
                                    onClick = item.action,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(cols - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 4. Bottom Telemetry Strip: Execution Log + Quick Stats + System Info (100% real data)
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val wideFooter = maxWidth >= 640.dp
                if (wideFooter) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ExecutionLogCard(auditLogs = auditLogs, tasks = tasks, modifier = Modifier.weight(1.2f))
                        QuickStatsCard(
                            agentCount = AgentRoster.nineRoles.size,
                            successRateText = successRateText,
                            todayTasksCount = todayTasksCount,
                            totalTeams = teamCount,
                            modifier = Modifier.weight(1f),
                        )
                        SystemInfoCard(
                            isOwner = isOwner,
                            lastUpdatedLabel = lastUpdatedLabel,
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickStatsCard(
                            agentCount = AgentRoster.nineRoles.size,
                            successRateText = successRateText,
                            todayTasksCount = todayTasksCount,
                            totalTeams = teamCount,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ExecutionLogCard(auditLogs = auditLogs, tasks = tasks, modifier = Modifier.fillMaxWidth())
                        SystemInfoCard(
                            isOwner = isOwner,
                            lastUpdatedLabel = lastUpdatedLabel,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 5. Recent Conversations (keeps quick continuation access intact)
        item {
            Text(
                text = "آخر المحادثات",
                style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
            )
        }
        when (conversationsState) {
            is UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LammaNeonPurple, modifier = Modifier.size(26.dp))
                }
            }
            is UiState.Error -> item {
                Text(conversationsState.message, style = MaterialTheme.typography.bodySmall.copy(color = LammaErrorNeon))
            }
            is UiState.Success -> {
                val recents = conversationsState.data.take(4)
                if (recents.isEmpty()) {
                    item {
                        Text(
                            "لا توجد محادثات سابقة بعد — اكتب أمراً بالأعلى أو افتح المساعد الذكي.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted),
                        )
                    }
                } else {
                    items(recents, key = { it.id }) { conv ->
                        NeonGlassCard(
                            onClick = { onOpenConversation(conv) },
                            borderColor = LammaNeonPurple.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = conv.lastMessagePreview.ifBlank { conv.agent.titleAr },
                                        style = MaterialTheme.typography.labelMedium.copy(color = LammaTextSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onDeleteConversation(conv.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف المحادثة", tint = LammaErrorNeon)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun OwnerIdentityChip(
    isOwner: Boolean,
    displayName: String,
    modifier: Modifier = Modifier,
) {
    NeonGlassCard(
        borderColor = (if (isOwner) LammaNeonPurple else LammaNeonPurple.copy(alpha = 0.7f)).copy(alpha = if (isOwner) 0.85f else 0.7f),
        cornerRadius = 18.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(LammaNeonPurple.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isOwner) Icons.Filled.Verified else Icons.Filled.Security,
                    contentDescription = null,
                    tint = if (isOwner) LammaNeonPurple else LammaSoftLavender,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column {
                if (isOwner) {
                    CreatorVerifiedBadge(
                        compact = true,
                        showContainer = false,
                        modifier = Modifier.testTag("hub_creator_verified_badge"),
                    )
                } else {
                    Text(
                        text = displayName.substringBefore(" "),
                        style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(LammaSuccessNeon))
                    Text(
                        text = if (isOwner) "مركز القيادة • متصل" else "حساب Google • متصل",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterBrandHeader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        LammaDeepObsidian.copy(alpha = 0.9f),
                        LammaElectricViolet.copy(alpha = 0.25f),
                        LammaDeepObsidian.copy(alpha = 0.9f),
                    )
                )
            )
            .border(1.dp, LammaMagentaGlow.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "LAMMA AI",
            style = MaterialTheme.typography.titleMedium.copy(
                color = LammaMagentaGlow,
                fontWeight = FontWeight.ExtraBold,
            ),
            textAlign = TextAlign.Center,
        )
        Text(
            text = "عقل الصانع • مركز التحكم الذكي الشامل",
            style = MaterialTheme.typography.labelSmall.copy(
                color = LammaTextPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BrandTagAndAvatar(
    dialectMode: DialectMode,
    photoUrl: String?,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        NeonPillBadge(text = dialectMode.badgeAr, accent = LammaNeonPurple)
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("home_settings_button"),
        ) {
            if (!photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = stringResource(id = R.string.cd_user_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, LammaMagentaGlow, CircleShape),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(id = R.string.cd_open_settings),
                    tint = LammaSoftLavender,
                )
            }
        }
    }
}

@Composable
private fun SystemStatusCard(
    aiEnabled: Boolean,
    firebaseEnabled: Boolean,
    memoryEnabled: Boolean,
    memoryCount: Int,
    agentsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val allGood = aiEnabled && firebaseEnabled && memoryEnabled && agentsEnabled
    NeonGlassCard(
        borderColor = (if (allGood) LammaSuccessNeon else LammaWarningAmber).copy(alpha = 0.65f),
        cornerRadius = 18.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "حالة النظام",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = LammaTextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (allGood) LammaSuccessNeon else LammaWarningAmber,
                    modifier = Modifier.size(18.dp),
                )
            }
            NeonStatusDotRow(
                label = "Gemini AI",
                valueText = if (aiEnabled) "يعمل" else "موقوف",
                dotColor = if (aiEnabled) LammaSuccessNeon else LammaErrorNeon,
                icon = Icons.Filled.AutoAwesome,
            )
            NeonStatusDotRow(
                label = "Firebase",
                valueText = if (firebaseEnabled) "يعمل" else "موقوف",
                dotColor = if (firebaseEnabled) LammaSuccessNeon else LammaErrorNeon,
                icon = Icons.Filled.Storage,
            )
            NeonStatusDotRow(
                label = "الذاكرة",
                valueText = if (memoryEnabled) "مفعلة ($memoryCount)" else "موقوفة",
                dotColor = if (memoryEnabled) LammaSuccessNeon else LammaErrorNeon,
                icon = Icons.Filled.Memory,
            )
            NeonStatusDotRow(
                label = "الوكلاء",
                valueText = if (agentsEnabled) "نشط (${AgentRoster.nineRoles.size})" else "موقوف",
                dotColor = if (agentsEnabled) LammaSuccessNeon else LammaErrorNeon,
                icon = Icons.Filled.SmartToy,
            )
        }
    }
}

@Composable
private fun ReferencePromptBar(
    command: String,
    onCommandChange: (String) -> Unit,
    onExecute: () -> Unit,
    onVoiceClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .testTag("home_prompt_welcome_label"),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = LammaMagentaGlow,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(id = R.string.home_prompt_welcome_greeting),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = LammaSoftLavender,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(20.dp), ambientColor = LammaElectricViolet, spotColor = LammaMagentaGlow)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF1A0A33).copy(alpha = 0.94f), Color(0xFF110624).copy(alpha = 0.96f))
                    )
                )
                .border(
                    1.4.dp,
                    Brush.horizontalGradient(listOf(LammaNeonPurple.copy(alpha = 0.9f), LammaMagentaGlow.copy(alpha = 0.85f), LammaElectricViolet)),
                    RoundedCornerShape(20.dp),
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onVoiceClick,
                modifier = Modifier.testTag("home_voice_button"),
            ) {
                Icon(
                    Icons.Filled.AutoFixHigh,
                    contentDescription = stringResource(id = R.string.cd_voice_input),
                    tint = LammaSoftLavender,
                    modifier = Modifier.size(22.dp),
                )
            }
            OutlinedTextField(
                value = command,
                onValueChange = onCommandChange,
                placeholder = { Text("اكتب طلبك هنا...", color = LammaSoftLavender.copy(alpha = 0.65f), maxLines = 1) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = LammaMagentaGlow,
                ),
                modifier = Modifier.weight(1f).testTag("home_command_input"),
            )
            Surface(
                onClick = { if (command.isNotBlank()) onExecute() },
                enabled = command.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .size(48.dp)
                    .shadow(
                        elevation = if (command.isNotBlank()) 12.dp else 0.dp,
                        shape = RoundedCornerShape(14.dp),
                        ambientColor = LammaMagentaGlow,
                        spotColor = LammaNeonPurple,
                    )
                    .background(
                        Brush.linearGradient(
                            if (command.isNotBlank()) listOf(Color(0xFFA855F7), Color(0xFF7C3AED))
                            else listOf(Color(0xFF3E1F63), Color(0xFF281344))
                        ),
                        shape = RoundedCornerShape(14.dp),
                    )
                    .testTag("home_command_submit"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال الأمر",
                        tint = Color.White.copy(alpha = if (command.isNotBlank()) 1f else 0.55f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExecutionLogCard(
    auditLogs: List<AuditLogEntry>,
    tasks: List<LammaTask>,
    modifier: Modifier = Modifier,
) {
    NeonGlassCard(
        borderColor = LammaNeonPurple.copy(alpha = 0.55f),
        cornerRadius = 18.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.History, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(18.dp))
                Text("سجل التنفيذ", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
            }
            if (auditLogs.isNotEmpty()) {
                auditLogs.take(3).forEach { log ->
                    val tint = when (log.status) {
                        "ERROR" -> LammaErrorNeon
                        "WARN", "PENDING_APPROVAL" -> LammaWarningAmber
                        else -> LammaSuccessNeon
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (log.status == "ERROR") Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "${log.section}: ${log.detail.ifBlank { log.action }}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else if (tasks.isNotEmpty()) {
                tasks.take(3).forEach { task ->
                    val tint = when (task.statusEnum) {
                        TaskStatus.FAILED -> LammaErrorNeon
                        TaskStatus.DONE -> LammaSuccessNeon
                        else -> LammaCyanPulse
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                        Text(
                            text = "${task.title} (${task.statusEnum.labelAr})",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Text(
                    "لا توجد عمليات منفذة مسجلة بعد.",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                )
            }
        }
    }
}

@Composable
private fun QuickStatsCard(
    agentCount: Int,
    successRateText: String,
    todayTasksCount: Int,
    totalTeams: Int,
    modifier: Modifier = Modifier,
) {
    NeonGlassCard(
        borderColor = LammaElectricViolet.copy(alpha = 0.6f),
        cornerRadius = 18.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.BarChart, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                Text("إحصائيات سريعة", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonKpiTile(
                    value = "$agentCount",
                    label = "الوكلاء",
                    icon = Icons.Filled.Star,
                    accent = LammaWarningAmber,
                    modifier = Modifier.weight(1f),
                )
                NeonKpiTile(
                    value = successRateText,
                    label = "معدل النجاح",
                    icon = Icons.Filled.CheckCircle,
                    accent = LammaSuccessNeon,
                    modifier = Modifier.weight(1f),
                )
                NeonKpiTile(
                    value = if (todayTasksCount > 0) "$todayTasksCount" else "$totalTeams",
                    label = if (todayTasksCount > 0) "مهام اليوم" else "الفرق",
                    icon = Icons.Filled.Bolt,
                    accent = LammaMagentaGlow,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SystemInfoCard(
    isOwner: Boolean,
    lastUpdatedLabel: String,
    modifier: Modifier = Modifier,
) {
    NeonGlassCard(
        borderColor = LammaCyanPulse.copy(alpha = 0.45f),
        cornerRadius = 18.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                Text("معلومات النظام", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
            }
            Text("الإصدار: ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
            Text("البنية: LAMMA AI • Spark", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
            Text("آخر نشاط: $lastUpdatedLabel", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
            if (isOwner) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "الصلاحية:",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                    )
                    CreatorVerifiedBadge(compact = true, showContainer = false)
                }
                Text(
                    "(admins/{uid})",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                )
            } else {
                Text(
                    "الصلاحية: مستخدم Google",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                )
            }
        }
    }
}
