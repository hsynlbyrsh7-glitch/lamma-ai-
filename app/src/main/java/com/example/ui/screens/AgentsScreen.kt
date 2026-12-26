package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AgentRoster
import com.example.data.AgentTeam
import com.example.data.LammaAgent
import com.example.data.TaskStatus
import com.example.data.TeamMemberConfig
import com.example.data.TeamRunState
import com.example.ui.components.LammaBrainAvatar
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun AgentsScreen(
    selectedAgent: LammaAgent,
    customTeams: List<AgentTeam>,
    teamRunState: TeamRunState?,
    onLaunchAgent: (LammaAgent, String?) -> Unit,
    onRunTeam: (teamName: String, goal: String, members: List<TeamMemberConfig>) -> Unit,
    onCancelTeamRun: () -> Unit,
    onSaveTeam: (name: String, description: String, members: List<TeamMemberConfig>, editingId: String?) -> Unit,
    onDeleteTeam: (String) -> Unit,
    onRetryStep: (Int) -> Unit = {},
    onOpenAgentDetail: (String) -> Unit = {},
) {
    var goalInput by remember { mutableStateOf("") }
    var showTeamDialog by remember { mutableStateOf(false) }
    var editingTeam by remember { mutableStateOf<AgentTeam?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LammaBrainAvatar(size = 52.dp, pulsing = teamRunState?.running == true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "فريق الوكلاء الحقيقي",
                        style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary),
                    )
                    Text(
                        text = "9 أدوار متخصصة تتبادل النتائج بالتسلسل مع إعادة محاولة تلقائية.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                }
                IconButton(
                    onClick = {
                        editingTeam = null
                        showTeamDialog = true
                    },
                    modifier = Modifier.testTag("create_team_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إنشاء فريق مخصص", tint = LammaNeonPurple)
                }
            }
        }

        // Live Multi-Agent Team Runner
        item {
            NeonGlassCard(borderColor = LammaMagentaGlow.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "تشغيل الفريق الأساسي (Orchestrator → الوكلاء → الخلاصة)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = LammaTextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        placeholder = { Text("اكتب هدف المشروع بالليبي أو العربي...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("team_goal_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onRunTeam("الفريق الأساسي (9 وكلاء)", goalInput, AgentRoster.asCoreTeamMembers())
                            },
                            enabled = goalInput.isNotBlank() && teamRunState?.running != true,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LammaNeonPurple,
                                contentColor = Color(0xFF140024),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_core_team_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تشغيل الفريق", fontWeight = FontWeight.Bold)
                        }
                        if (teamRunState?.running == true) {
                            OutlinedButton(
                                onClick = onCancelTeamRun,
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "إلغاء", tint = LammaErrorNeon)
                                Text("إلغاء", color = LammaErrorNeon)
                            }
                        }
                    }
                }
            }
        }

        // Live execution progress & handoff outputs
        if (teamRunState != null) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "حالة تنفيذ: ${teamRunState.teamName}",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold),
                        )
                        teamRunState.steps.forEachIndexed { stepIndex, step ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.35f),
                                border = BorderStroke(0.8.dp, LammaNeonPurple.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        when (step.status) {
                                            TaskStatus.RUNNING -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LammaNeonPurple)
                                            TaskStatus.DONE -> Icon(Icons.Filled.CheckCircle, null, tint = LammaSuccessNeon, modifier = Modifier.size(18.dp))
                                            TaskStatus.FAILED -> Icon(Icons.Filled.ErrorOutline, null, tint = LammaErrorNeon, modifier = Modifier.size(18.dp))
                                            else -> Icon(Icons.Filled.Hub, null, tint = LammaTextMuted, modifier = Modifier.size(16.dp))
                                        }
                                        Text(step.nameAr, style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary))
                                        Spacer(Modifier.weight(1f))
                                        val meta = buildString {
                                            append(step.status.labelAr)
                                            if (step.attempts > 0) append(" • م${step.attempts}")
                                            if (step.durationMs > 0) append(" • ${step.durationMs / 1000.0}ث")
                                        }
                                        Text(meta, style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender))
                                    }
                                    if (step.output.isNotBlank()) {
                                        Text(step.output, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                                    }
                                    if (step.error.isNotBlank()) {
                                        Text(step.error, style = MaterialTheme.typography.bodySmall.copy(color = LammaErrorNeon))
                                    }
                                    if (step.status == TaskStatus.FAILED && !teamRunState.running) {
                                        TextButton(onClick = { onRetryStep(stepIndex) }) {
                                            Text("إعادة محاولة الوكيل", color = LammaCyanPulse)
                                        }
                                    }
                                }
                            }
                        }
                        if (teamRunState.finalSynthesis.isNotBlank()) {
                            Text(
                                text = "الخلاصة التنفيذية (Orchestrator):",
                                style = MaterialTheme.typography.titleSmall.copy(color = LammaMagentaGlow, fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = teamRunState.finalSynthesis,
                                style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary),
                            )
                        }
                    }
                }
            }
        }

        // Saved Custom Teams from Firestore
        if (customTeams.isNotEmpty()) {
            item {
                Text("الفرق المخصصة المحفوظة", style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary))
            }
            items(customTeams, key = { it.id }) { team ->
                NeonGlassCard(borderColor = LammaElectricViolet.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(team.name, style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary))
                                Text(
                                    team.description.ifBlank { "${team.members.size} أعضاء" },
                                    style = MaterialTheme.typography.labelMedium.copy(color = LammaTextSecondary),
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingTeam = team
                                    showTeamDialog = true
                                },
                                modifier = Modifier.testTag("edit_team_button_${team.id}"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "تعديل الفريق", tint = LammaSoftLavender)
                            }
                            IconButton(onClick = { onDeleteTeam(team.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف الفريق", tint = LammaErrorNeon)
                            }
                        }
                        Text(
                            team.members.joinToString(" ← ") { it.nameAr },
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                        )
                        Button(
                            onClick = {
                                val g = goalInput.ifBlank { "نفّذوا تحليلاً شاملاً لفكرة المشروع التالي: ${team.description}" }
                                onRunTeam(team.name, g, team.members)
                            },
                            enabled = teamRunState?.running != true,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("تشغيل هذا الفريق")
                        }
                    }
                }
            }
        }

        // 9 Core Agent Roles Grid
        item {
            Text("الوكلاء المتخصصون (9 أدوار)", style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary))
        }
        items(AgentRoster.nineRoles, key = { it.roleKey }) { role ->
            val agent = role.firestoreAgent
            val (icon, accent) = when (role.roleKey) {
                "orchestrator" -> Icons.Filled.Hub to LammaMagentaGlow
                "research" -> Icons.Filled.Public to LammaCyanPulse
                "developer" -> Icons.Filled.Build to LammaElectricViolet
                "content" -> Icons.Filled.Edit to LammaSoftLavender
                "designer" -> Icons.Filled.DesignServices to Color(0xFFF472B6)
                "video" -> Icons.Filled.Videocam to LammaNeonPurple
                "marketing" -> Icons.Filled.Campaign to LammaWarningAmber
                "social_manager" -> Icons.Filled.Public to LammaSuccessNeon
                "analyst" -> Icons.Filled.Analytics to LammaSuccessNeon
                else -> Icons.Filled.Hub to LammaNeonPurple
            }
            NeonGlassCard(
                onClick = { onOpenAgentDetail(role.roleKey) },
                borderColor = if (agent == selectedAgent) accent else accent.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_card_${role.roleKey}"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = role.titleAr, tint = accent)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(role.titleAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                        Text(role.subtitleAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                        Text(role.capabilitiesAr, style = MaterialTheme.typography.labelSmall.copy(color = accent))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { onOpenAgentDetail(role.roleKey) }) {
                            Text("فتح", color = accent, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { onLaunchAgent(agent, role.instructionsAr) }) {
                            Text("محادثة", color = LammaSoftLavender)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    if (showTeamDialog) {
        TeamEditorDialog(
            initialTeam = editingTeam,
            onDismiss = {
                showTeamDialog = false
                editingTeam = null
            },
            onSave = { name, desc, members ->
                onSaveTeam(name, desc, members, editingTeam?.id)
                showTeamDialog = false
                editingTeam = null
            },
        )
    }
}

@Composable
private fun TeamEditorDialog(
    initialTeam: AgentTeam?,
    onDismiss: () -> Unit,
    onSave: (String, String, List<TeamMemberConfig>) -> Unit,
) {
    val isEditing = initialTeam != null
    var name by remember(initialTeam) { mutableStateOf(initialTeam?.name.orEmpty()) }
    var desc by remember(initialTeam) { mutableStateOf(initialTeam?.description.orEmpty()) }
    val memberList = remember(initialTeam) {
        mutableStateListOf<TeamMemberConfig>().apply {
            if (initialTeam != null && initialTeam.members.isNotEmpty()) {
                addAll(initialTeam.members)
            } else {
                add(TeamMemberConfig(LammaAgent.ORCHESTRATOR.id, LammaAgent.ORCHESTRATOR.titleAr, LammaAgent.ORCHESTRATOR.systemRole))
                add(TeamMemberConfig(LammaAgent.DEVELOPER.id, LammaAgent.DEVELOPER.titleAr, LammaAgent.DEVELOPER.systemRole))
                add(TeamMemberConfig(LammaAgent.MARKETING.id, LammaAgent.MARKETING.titleAr, LammaAgent.MARKETING.systemRole))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LammaSurfaceElevated,
        title = { Text(if (isEditing) "تعديل الفريق المخصص" else "إنشاء فريق وكلاء مخصص") },
        text = {
            LazyColumn(
                modifier = Modifier.height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 100) name = it },
                        label = { Text("اسم الفريق") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("team_editor_name_input"),
                    )
                }
                item {
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { if (it.length <= 500) desc = it },
                        label = { Text("وصف المهمة / التخصص") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("team_editor_desc_input"),
                    )
                }
                item {
                    Text("إضافة / إزالة أدوار:", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LammaAgent.coreTeamRoles) { role ->
                            val existingIndex = memberList.indexOfFirst { it.roleId == role.id }
                            val active = existingIndex >= 0
                            FilterChip(
                                selected = active,
                                onClick = {
                                    if (active && memberList.size > 1) memberList.removeAt(existingIndex)
                                    else if (!active) memberList.add(TeamMemberConfig(role.id, role.titleAr, role.systemRole))
                                },
                                label = { Text(role.titleAr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaDeepPurpleContainer,
                                    selectedLabelColor = LammaSoftLavender,
                                ),
                            )
                        }
                    }
                }
                item {
                    Text("تخصيص أسماء وتعليمات الأعضاء (${memberList.size}):", style = MaterialTheme.typography.labelMedium, color = LammaSoftLavender)
                }
                items(memberList.size) { index ->
                    val member = memberList[index]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.25f),
                        border = BorderStroke(0.8.dp, LammaNeonPurple.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = member.nameAr,
                                onValueChange = { newName ->
                                    if (newName.length <= 60) memberList[index] = member.copy(nameAr = newName)
                                },
                                label = { Text("اسم العضو (${LammaAgent.fromId(member.roleId).titleAr})") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = member.instructions,
                                onValueChange = { newInst ->
                                    if (newInst.length <= 600) memberList[index] = member.copy(instructions = newInst)
                                },
                                label = { Text("تعليمات الدور") },
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), desc.trim(), memberList.toList()) },
                enabled = name.isNotBlank() && memberList.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                modifier = Modifier.testTag("team_editor_save_button"),
            ) {
                Text(if (isEditing) "حفظ التعديلات" else "حفظ الفريق", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = LammaTextSecondary) }
        },
    )
}
