package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.BusinessToolMode
import com.example.data.LammaTask
import com.example.data.ProjectRecord
import com.example.data.ProjectType
import com.example.data.TaskKind
import com.example.data.TaskStatus
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun BusinessHubScreen(
    projects: List<ProjectRecord>,
    tasks: List<LammaTask>,
    isBusinessBusy: Boolean,
    businessMode: BusinessToolMode,
    businessOutput: String,
    onBack: () -> Unit,
    onCreateProject: (name: String, type: ProjectType, summary: String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onCreateTask: (title: String, detail: String, kind: TaskKind) -> Unit,
    onMarkTaskStatus: (taskId: String, status: TaskStatus) -> Unit,
    onRunBusinessAi: (mode: BusinessToolMode, input: String, extra: String) -> Unit,
    onSaveToMemory: (title: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) } // 0=المشاريع 1=المهام 2=مخطط الأعمال الذكي

    var projName by remember { mutableStateOf("") }
    var projSummary by remember { mutableStateOf("") }
    var projType by remember { mutableStateOf(ProjectType.GENERAL) }

    var taskTitle by remember { mutableStateOf("") }
    var taskDetail by remember { mutableStateOf("") }

    var aiMode by remember { mutableStateOf(businessMode) }
    var aiInput by remember { mutableStateOf("") }
    var aiExtra by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("business_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.BusinessCenter, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("إدارة الأعمال والمشاريع", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("مشاريع فعلية، مهام مرتبطة، عروض عملاء، محاضر اجتماعات، وأدلة SOP", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            val labels = listOf("المشاريع (${projects.size})", "المهام (${tasks.size})", "مخطط الأعمال الذكي")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(labels.size) { idx ->
                    FilterChip(
                        selected = tabIndex == idx,
                        onClick = { tabIndex = idx },
                        label = { Text(labels[idx]) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaCyanPulse,
                        ),
                        modifier = Modifier.testTag("business_tab_$idx"),
                    )
                }
            }
        }

        when (tabIndex) {
            0 -> {
                item {
                    NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("إضافة مشروع جديد", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                            OutlinedTextField(
                                value = projName,
                                onValueChange = { if (it.length <= 120) projName = it },
                                label = { Text("اسم المشروع") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("business_proj_name"),
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ProjectType.entries) { t ->
                                    FilterChip(
                                        selected = projType == t,
                                        onClick = { projType = t },
                                        label = { Text(t.labelAr) },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = projSummary,
                                onValueChange = { projSummary = it },
                                label = { Text("وصف مختصر وأهداف المشروع") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    onCreateProject(projName, projType, projSummary)
                                    projName = ""
                                    projSummary = ""
                                },
                                enabled = projName.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("business_proj_save"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حفظ المشروع", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (projects.isEmpty()) {
                    item { Text("لا توجد مشاريع محفوظة بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
                } else {
                    items(projects, key = { it.id }) { proj ->
                        NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(proj.name, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NeonPillBadge(text = proj.typeEnum.labelAr, accent = LammaCyanPulse)
                                            NeonPillBadge(text = proj.status, accent = LammaSuccessNeon)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteProject(proj.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف المشروع", tint = LammaErrorNeon)
                                    }
                                }
                                if (proj.summary.isNotBlank()) {
                                    Text(proj.summary, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    NeonGlassCard(borderColor = LammaMagentaGlow.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("إضافة مهمة جديدة", style = MaterialTheme.typography.titleSmall.copy(color = LammaMagentaGlow, fontWeight = FontWeight.Bold))
                            OutlinedTextField(
                                value = taskTitle,
                                onValueChange = { if (it.length <= 120) taskTitle = it },
                                label = { Text("عنوان المهمة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("business_task_title"),
                            )
                            OutlinedTextField(
                                value = taskDetail,
                                onValueChange = { taskDetail = it },
                                label = { Text("تفاصيل أو معيار إتمام المهمة") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    onCreateTask(taskTitle, taskDetail, TaskKind.AI_PLAN)
                                    taskTitle = ""
                                    taskDetail = ""
                                },
                                enabled = taskTitle.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = LammaMagentaGlow, contentColor = Color(0xFF1A0024)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("business_task_save"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("إضافة المهمة", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (tasks.isEmpty()) {
                    item { Text("لا توجد مهام مسجّلة بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
                } else {
                    items(tasks, key = { it.id }) { t ->
                        val accent = when (t.statusEnum) {
                            TaskStatus.DONE -> LammaSuccessNeon
                            TaskStatus.FAILED -> LammaErrorNeon
                            TaskStatus.RUNNING -> LammaCyanPulse
                            else -> LammaWarningAmber
                        }
                        NeonGlassCard(borderColor = accent.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                                    Text("${t.kindEnum.labelAr} • ${t.statusEnum.labelAr} (${t.progress}%)", style = MaterialTheme.typography.labelSmall.copy(color = accent))
                                    if (t.resultSummary.isNotBlank()) {
                                        Text(t.resultSummary, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary), maxLines = 2)
                                    }
                                }
                                if (t.statusEnum != TaskStatus.DONE) {
                                    IconButton(onClick = { onMarkTaskStatus(t.id, TaskStatus.DONE) }) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "تعليم كمكتمل", tint = LammaSuccessNeon)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(BusinessToolMode.entries) { m ->
                            FilterChip(
                                selected = aiMode == m,
                                onClick = { aiMode = m },
                                label = { Text(m.labelAr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaDeepPurpleContainer,
                                    selectedLabelColor = LammaSoftLavender,
                                ),
                            )
                        }
                    }
                }
                item {
                    NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(aiMode.labelAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                            Text(aiMode.descriptionAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                            OutlinedTextField(
                                value = aiInput,
                                onValueChange = { aiInput = it },
                                label = { Text("اكتب تفاصيل المشروع أو العميل أو الاجتماع") },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth().testTag("business_ai_input"),
                            )
                            OutlinedTextField(
                                value = aiExtra,
                                onValueChange = { aiExtra = it },
                                label = { Text("قيود زمنية أو مالية أو ملاحظات (اختياري)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = { onRunBusinessAi(aiMode, aiInput, aiExtra) },
                                enabled = !isBusinessBusy && aiInput.trim().length >= 6,
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("business_ai_run"),
                            ) {
                                if (isBusinessBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF140024))
                                else Text("توليد ${aiMode.labelAr}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (businessOutput.isNotBlank()) {
                    item {
                        NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(businessOutput, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("business", businessOutput))
                                        onShowMessage("تم النسخ.")
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                        Spacer(Modifier.width(4.dp))
                                        Text("نسخ", color = LammaSoftLavender)
                                    }
                                    TextButton(onClick = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, businessOutput)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "مشاركة خطة الأعمال"))
                                    }) {
                                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                        Spacer(Modifier.width(4.dp))
                                        Text("مشاركة", color = LammaCyanPulse)
                                    }
                                    TextButton(onClick = {
                                        onSaveToMemory("${aiMode.labelAr}: ${aiInput.take(40)}", businessOutput)
                                    }) {
                                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSuccessNeon)
                                        Spacer(Modifier.width(4.dp))
                                        Text("حفظ بالذاكرة", color = LammaSuccessNeon)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
