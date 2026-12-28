package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentRoster
import com.example.data.Conversation
import com.example.data.LammaAgent
import com.example.data.LammaTask
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.SmartMemoryEngine
import com.example.data.TaskReport
import com.example.data.TaskStatus
import com.example.ui.AppTab
import com.example.ui.components.NeonCommandModuleCard
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

private data class AgentToolAction(
    val titleAr: String,
    val subtitleAr: String,
    val icon: ImageVector,
    val accent: Color,
    val action: () -> Unit,
)

@Composable
fun AgentDetailScreen(
    roleKey: String,
    isOwner: Boolean,
    memories: List<MemoryItem>,
    tasks: List<LammaTask>,
    taskReports: List<TaskReport>,
    conversations: List<Conversation>,
    serviceControls: List<ServiceControlRecord>,
    onBack: () -> Unit,
    onStartChat: (LammaAgent, String?) -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onOpenTab: (AppTab) -> Unit,
    onSaveAgentMemory: (title: String, content: String, category: MemoryCategory) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenWorkspace: (roleKey: String) -> Unit = {},
) {
    val role = remember(roleKey) { AgentRoster.resolve(roleKey) }
    val (roleIcon, roleAccent) = when (role.roleKey) {
        "orchestrator" -> Icons.Filled.Hub to LammaMagentaGlow
        "research" -> Icons.Filled.Public to LammaCyanPulse
        "developer" -> Icons.Filled.Build to LammaElectricViolet
        "content" -> Icons.Filled.Edit to LammaSoftLavender
        "designer" -> Icons.Filled.DesignServices to Color(0xFFF472B6)
        "video" -> Icons.Filled.Videocam to LammaNeonPurple
        "marketing" -> Icons.Filled.Campaign to LammaWarningAmber
        "social_manager" -> Icons.Filled.Share to LammaSuccessNeon
        "analyst" -> Icons.Filled.Analytics to LammaSuccessNeon
        else -> Icons.Filled.Hub to LammaNeonPurple
    }

    val serviceEnabled = remember(serviceControls, role.defaultServiceId) {
        ServiceGate.isServiceEnabled(role.defaultServiceId, serviceControls)
    }

    var selectedSection by remember(roleKey) { mutableIntStateOf(0) } // 0=المهام 1=الأدوات 2=الذاكرة 3=المحادثات
    var taskInput by remember(roleKey) { mutableStateOf("") }
    var memTitleInput by remember(roleKey) { mutableStateOf("") }
    var memContentInput by remember(roleKey) { mutableStateOf("") }

    // Real agent-scoped data (zero fake/placeholder records)
    val agentReports = remember(taskReports, role.firestoreAgent.id) {
        taskReports.filter { it.agentId == role.firestoreAgent.id }
    }
    val agentConversations = remember(conversations, role.firestoreAgent.id) {
        conversations.filter { it.agentId == role.firestoreAgent.id }
    }
    val agentMemories = remember(memories, role.roleKey, role.titleAr) {
        val tag = "[${role.roleKey}]"
        val direct = memories.filter {
            it.title.contains(tag, ignoreCase = true) ||
                it.content.contains(tag, ignoreCase = true) ||
                it.title.contains(role.titleAr, ignoreCase = true)
        }
        val related = SmartMemoryEngine.searchMemories("${role.titleAr} ${role.subtitleAr}", null, memories)
        (direct + related).distinctBy { it.id }.take(20)
    }

    val agentTools = remember(role.roleKey, isOwner) {
        val list = mutableListOf<AgentToolAction>()
        list.add(
            AgentToolAction(
                titleAr = "محادثة مباشرة مع الوكيل",
                subtitleAr = "ابدأ جلسة مخصصة بتعليمات ${role.titleAr}",
                icon = Icons.AutoMirrored.Filled.Chat,
                accent = roleAccent,
                action = { onStartChat(role.firestoreAgent, role.instructionsAr) },
            )
        )
        when (role.roleKey) {
            "research" -> list.add(
                AgentToolAction("البحث وتلخيص الروابط", "جلب HTTPS وتحليل الصور والمقارنة", Icons.Filled.Public, LammaCyanPulse) {
                    onOpenTab(AppTab.RESEARCH)
                }
            )
            "developer" -> list.add(
                AgentToolAction("أدوات المشروع وAPK", "استيراد ZIP ومراجعة الأخطاء البرمجية", Icons.Filled.Build, LammaWarningAmber) {
                    onOpenTab(AppTab.APK_BUILDER)
                }
            )
            "content", "designer", "video" -> list.add(
                AgentToolAction("استوديو صناعة المحتوى", "سيناريو، أوصاف صور/فيديو، وتعليق صوتي", Icons.Filled.MovieCreation, Color(0xFFF472B6)) {
                    onOpenTab(AppTab.CONTENT)
                }
            )
            "marketing", "social_manager" -> {
                list.add(
                    AgentToolAction("مركز منصات التواصل", "مسودات وجدولة 6 منصات (FB/IG/TT/YT/TG/X)", Icons.Filled.Share, LammaSuccessNeon) {
                        onOpenTab(AppTab.SOCIAL)
                    }
                )
                list.add(
                    AgentToolAction("حزمة محتوى 6 منصات", "تكييف نفس الفكرة لكل منصة من الاستوديو", Icons.Filled.Campaign, LammaWarningAmber) {
                        onOpenTab(AppTab.CONTENT)
                    }
                )
            }
            "analyst" -> list.add(
                AgentToolAction("تقارير الأداء والنتائج", "مؤشرات الجودة والأخطاء والتنفيذ", Icons.Filled.Analytics, LammaSuccessNeon) {
                    if (isOwner) onOpenTab(AppTab.OWNER_REPORTS)
                    else onShowMessage("تقارير النظام مخصصة لحساب الصانع المعتمد.")
                }
            )
            "orchestrator" -> list.add(
                AgentToolAction("عقل الصانع • المحرك الموحد", "تشغيل خطط 10 مراحل وتوزيع المهام", Icons.Filled.Hub, LammaMagentaGlow) {
                    if (isOwner) onOpenTab(AppTab.OWNER_BRAIN)
                    else onShowMessage("مركز عقل الصانع مخصص لحساب الصانع المعتمد.")
                }
            )
        }
        list.add(
            AgentToolAction("ذاكرة LAMMA_BRAIN الكاملة", "البحث، النسخ الاحتياطي، والاستيراد", Icons.Filled.Memory, LammaCyanPulse) {
                onOpenTab(AppTab.MEMORY)
            }
        )
        list
    }

    val sectionLabels = listOf(
        "المهام (${agentReports.size})",
        "الأدوات (${agentTools.size})",
        "الذاكرة (${agentMemories.size})",
        "المحادثات (${agentConversations.size})",
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header with Back + Agent Neon Profile
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("agent_detail_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(roleAccent.copy(alpha = 0.2f))
                        .border(1.5.dp, roleAccent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(roleIcon, contentDescription = role.titleAr, tint = roleAccent, modifier = Modifier.size(26.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(role.titleAr, style = MaterialTheme.typography.titleLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(role.subtitleAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Capabilities & live status strip
        item {
            NeonGlassCard(borderColor = roleAccent.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NeonPillBadge(
                            text = if (serviceEnabled) "الخدمة نشطة" else "موقوفة من التحكم",
                            accent = if (serviceEnabled) LammaSuccessNeon else LammaErrorNeon,
                        )
                        NeonPillBadge(text = "agentId: ${role.firestoreAgent.id}", accent = roleAccent)
                    }
                    Text(role.capabilitiesAr, style = MaterialTheme.typography.labelLarge.copy(color = roleAccent))
                    Text(role.instructionsAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    Button(
                        onClick = { onStartChat(role.firestoreAgent, role.instructionsAr) },
                        colors = ButtonDefaults.buttonColors(containerColor = roleAccent, contentColor = Color(0xFF0E0418)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("agent_detail_chat_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ابدأ محادثة مع ${role.titleAr}", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onOpenWorkspace(role.roleKey) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("agent_detail_workspace_button"),
                    ) {
                        Icon(Icons.Filled.Workspaces, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فتح مساحة العمل الكاملة (قراءة • خط • سجل)", color = LammaCyanPulse, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Sub-section selector chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sectionLabels.size) { index ->
                    FilterChip(
                        selected = selectedSection == index,
                        onClick = { selectedSection = index },
                        label = { Text(sectionLabels[index]) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaSoftLavender,
                        ),
                        modifier = Modifier.testTag("agent_detail_tab_$index"),
                    )
                }
            }
        }

        // Section Content
        when (selectedSection) {
            0 -> {
                // Dedicated task launch box
                item {
                    NeonGlassCard(borderColor = LammaMagentaGlow.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("تكليف ${role.titleAr} بمهمة جديدة", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                            OutlinedTextField(
                                value = taskInput,
                                onValueChange = { taskInput = it },
                                label = { Text("اكتب وصف المهمة...") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth().testTag("agent_detail_task_input"),
                            )
                            Button(
                                onClick = {
                                    val prompt = "بصفتك ${role.titleAr}: ${taskInput.trim()}"
                                    taskInput = ""
                                    onStartChat(role.firestoreAgent, prompt)
                                },
                                enabled = taskInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("agent_detail_task_submit"),
                            ) {
                                Text("إرسال المهمة وتنفيذها", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (agentReports.isEmpty()) {
                    item {
                        val relatedTasks = tasks.take(3)
                        if (relatedTasks.isEmpty()) {
                            Text("لا توجد تقارير مهام خاصة بهذا الوكيل بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted))
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("آخر مهام النظام العامة:", style = MaterialTheme.typography.labelLarge.copy(color = LammaSoftLavender))
                                relatedTasks.forEach { t ->
                                    NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (t.statusEnum == TaskStatus.FAILED) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = if (t.statusEnum == TaskStatus.FAILED) LammaErrorNeon else LammaCyanPulse,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(t.title, style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary))
                                                Text("${t.statusEnum.labelAr} (${t.progress}%)", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(agentReports, key = { it.id }) { report ->
                        NeonGlassCard(borderColor = roleAccent.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(report.taskName, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                                Text(
                                    "الحالة: ${report.status} • الجودة: ${report.qualityScore}% • المدة: ${report.durationMs}ms",
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                items(agentTools) { tool ->
                    NeonCommandModuleCard(
                        titleAr = tool.titleAr,
                        subtitleAr = tool.subtitleAr,
                        icon = tool.icon,
                        accent = tool.accent,
                        tag = "agent_tool_${tool.titleAr.hashCode()}",
                        onClick = tool.action,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            2 -> {
                item {
                    NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("حفظ ذاكرة مخصصة لـ ${role.titleAr}", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                            OutlinedTextField(
                                value = memTitleInput,
                                onValueChange = { if (it.length <= 80) memTitleInput = it },
                                label = { Text("عنوان المعلومة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("agent_memory_title_input"),
                            )
                            OutlinedTextField(
                                value = memContentInput,
                                onValueChange = { if (it.length <= 2000) memContentInput = it },
                                label = { Text("التفاصيل أو القاعدة التي تريد أن يتذكرها الوكيل") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth().testTag("agent_memory_content_input"),
                            )
                            Button(
                                onClick = {
                                    val taggedTitle = "[${role.roleKey}] ${memTitleInput.trim()}".take(100)
                                    onSaveAgentMemory(taggedTitle, memContentInput.trim(), MemoryCategory.AGENT_MEMORY)
                                    memTitleInput = ""
                                    memContentInput = ""
                                },
                                enabled = memTitleInput.isNotBlank() && memContentInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF041A20)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("agent_memory_save_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حفظ في ذاكرة الوكيل", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (agentMemories.isEmpty()) {
                    item { Text("لا توجد ذكريات مرتبطة بهذا الوكيل بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
                } else {
                    items(agentMemories, key = { it.id }) { mem ->
                        NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(mem.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                                Text(mem.content, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary), maxLines = 4, overflow = TextOverflow.Ellipsis)
                                Text(mem.categoryEnum.labelAr, style = MaterialTheme.typography.labelSmall.copy(color = roleAccent))
                            }
                        }
                    }
                }
            }

            3 -> {
                if (agentConversations.isEmpty()) {
                    item {
                        Text("لا توجد محادثات محفوظة مع ${role.titleAr} بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted))
                    }
                } else {
                    items(agentConversations, key = { it.id }) { conv ->
                        NeonGlassCard(
                            borderColor = roleAccent.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenConversation(conv) },
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(conv.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(conv.lastMessagePreview.ifBlank { "اضغط للمتابعة" }, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
