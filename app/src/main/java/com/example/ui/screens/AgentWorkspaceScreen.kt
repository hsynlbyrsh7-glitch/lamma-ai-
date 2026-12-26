package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentRoster
import com.example.data.AgentWorkspaceState
import com.example.data.TaskStatus
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary

@Composable
fun AgentWorkspaceScreen(
    state: AgentWorkspaceState,
    onBack: () -> Unit,
    onSelectAgent: (String) -> Unit,
    onAdjustFontSize: (Float) -> Unit,
    onRunTask: (roleKey: String, prompt: String) -> Unit,
    onSaveEntryToMemory: (title: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val activeRole = remember(state.roleKey) { AgentRoster.resolve(state.roleKey) }
    var promptInput by remember(state.roleKey) { mutableStateOf("") }
    val roleEntries = remember(state.entries, activeRole.roleKey) {
        state.entries.filter { it.roleKey == activeRole.roleKey }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 920.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top Header + Font Size Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("workspace_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Workspaces, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("مساحة عمل الوكيل", style = MaterialTheme.typography.titleLarge.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(activeRole.titleAr, style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse))
                }
                IconButton(
                    onClick = { onAdjustFontSize(-2f) },
                    modifier = Modifier.testTag("workspace_font_minus"),
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "تصغير الخط", tint = LammaSoftLavender)
                }
                Text("${state.fontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary))
                IconButton(
                    onClick = { onAdjustFontSize(+2f) },
                    modifier = Modifier.testTag("workspace_font_plus"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "تكبير الخط", tint = LammaCyanPulse)
                }
            }
        }

        // Agent Switcher (All 9 roles)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AgentRoster.nineRoles, key = { it.roleKey }) { role ->
                    FilterChip(
                        selected = activeRole.roleKey == role.roleKey,
                        onClick = { onSelectAgent(role.roleKey) },
                        label = { Text(role.titleAr.substringBefore(" (")) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaMagentaGlow,
                        ),
                        modifier = Modifier.testTag("workspace_agent_${role.roleKey}"),
                    )
                }
            }
        }

        // Live Status & Task Input Canvas
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NeonPillBadge(
                            text = if (state.isRunning) "قيد التنفيذ المباشر" else "جاهز لاستقبال مهمة",
                            accent = if (state.isRunning) LammaCyanPulse else LammaSuccessNeon,
                        )
                        Text(activeRole.capabilitiesAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    }
                    if (state.currentStage.isNotBlank()) {
                        Text(state.currentStage, style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse))
                    }
                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        label = { Text("اكتب مهمة طويلة أو تفصيلية لـ ${activeRole.titleAr}") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("workspace_task_input"),
                    )
                    Button(
                        onClick = {
                            val cmd = promptInput
                            promptInput = ""
                            onRunTask(activeRole.roleKey, cmd)
                        },
                        enabled = !state.isRunning && promptInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = LammaMagentaGlow, contentColor = Color(0xFF1A0024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("workspace_run_button"),
                    ) {
                        if (state.isRunning) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0024))
                            Spacer(Modifier.width(8.dp))
                            Text("جاري تنفيذ المهمة...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تنفيذ في مساحة العمل", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Large Readable Output Canvas
        if (roleEntries.isEmpty()) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "مساحة القراءة الكاملة فارغة حالياً لـ ${activeRole.titleAr}.",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary),
                        )
                        Text(
                            "نفّذ أي مهمة بالأعلى لعرض المخرجات الطويلة بخط قابل للتكبير/التصغير مع خيارات النسخ والمشاركة والحفظ في ذاكرة LAMMA_BRAIN.",
                            style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                        )
                    }
                }
            }
        } else {
            items(roleEntries, key = { it.id }) { entry ->
                val accent = if (entry.status == TaskStatus.FAILED) LammaErrorNeon else LammaCyanPulse
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LammaDeepObsidian.copy(alpha = 0.94f), RoundedCornerShape(18.dp))
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(entry.title, style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                            NeonPillBadge(text = entry.stageLabel, accent = accent)
                        }
                        Text(
                            text = entry.content,
                            color = LammaTextPrimary,
                            fontSize = state.fontSizeSp.sp,
                            lineHeight = (state.fontSizeSp * 1.55f).sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText(entry.title, entry.content))
                                    onShowMessage("تم نسخ مخرج الوكيل.")
                                },
                                modifier = Modifier.testTag("workspace_copy_button"),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ", color = LammaSoftLavender)
                            }
                            TextButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${entry.title}\n\n${entry.content}")
                                    }
                                    context.startActivity(Intent.createChooser(intent, "مشاركة مخرج الوكيل"))
                                },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", color = LammaCyanPulse)
                            }
                            TextButton(
                                onClick = { onSaveEntryToMemory("[${entry.roleKey}] ${entry.title}", entry.content) },
                                modifier = Modifier.testTag("workspace_save_button"),
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSuccessNeon)
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ بالذاكرة", color = LammaSuccessNeon)
                            }
                        }
                    }
                }
            }
        }

        // Work Log Panel
        if (state.workLog.isNotEmpty()) {
            item {
                NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(18.dp))
                            Text("سجل عمل مساحة الوكلاء", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                        }
                        state.workLog.take(8).forEach { logLine ->
                            Text(logLine, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
