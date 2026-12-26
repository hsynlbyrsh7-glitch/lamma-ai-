package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.LammaTask
import com.example.data.LammaTaskWorker
import com.example.data.TaskStatus
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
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
fun AutomationHubScreen(
    tasks: List<LammaTask>,
    onBack: () -> Unit,
    onScheduleWorkflow: (title: String, detail: String, mode: String, delayMinutes: Long, url: String) -> Unit,
    onRunSystemDiagnostic: () -> Unit,
    onCancelTask: (String) -> Unit,
) {
    BackHandler { onBack() }
    var reminderTitle by remember { mutableStateOf("") }
    var watchUrl by remember { mutableStateOf("") }

    val runningCount = tasks.count { it.statusEnum == TaskStatus.RUNNING }
    val pendingCount = tasks.count { it.statusEnum == TaskStatus.PENDING }
    val doneCount = tasks.count { it.statusEnum == TaskStatus.DONE }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("automations_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.AutoMode, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("الأتمتة وسير العمل", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("مهام خلفية حقيقية مدعومة بـ Android WorkManager", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonPillBadge(text = "قيد التنفيذ: $runningCount", accent = LammaCyanPulse)
                NeonPillBadge(text = "مجدول: $pendingCount", accent = LammaWarningAmber)
                NeonPillBadge(text = "مكتمل: $doneCount", accent = LammaSuccessNeon)
            }
        }

        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber)
                    Text(
                        "تعمل جميع الأتمتات أدناه محلياً عبر WorkManager دون خادم خارجي. قد يؤجل نظام Android وقت التنفيذ قليلاً لتوفير البطارية.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }

        // Quick 1-Tap Automations
        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تشغيل سريع بضغطة واحدة", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                    Button(
                        onClick = {
                            onScheduleWorkflow(
                                "تدقيق ذاكرة LAMMA_BRAIN",
                                "فحص التكرارات وتصنيف السجلات في الخلفية",
                                LammaTaskWorker.MODE_MEMORY_AUDIT,
                                0L,
                                "",
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_memory_audit"),
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تدقيق الذاكرة في الخلفية", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onScheduleWorkflow(
                                "نسخة احتياطية آمنة محلية",
                                "تصدير وحفظ لقطة JSON مشفّرة داخل تخزين التطبيق",
                                LammaTaskWorker.MODE_LOCAL_BACKUP,
                                0L,
                                "",
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_local_backup"),
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("جدولة نسخة احتياطية الآن", color = LammaSuccessNeon)
                    }
                    OutlinedButton(
                        onClick = onRunSystemDiagnostic,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_system_diag"),
                    ) {
                        Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فحص صحة خدمات النظام الـ11", color = LammaMagentaGlow)
                    }
                }
            }
        }

        // Scheduled Custom Reminder / URL Watch
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("جدولة تذكير أو مراقبة رابط (بعد 30 دقيقة)", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    OutlinedTextField(
                        value = reminderTitle,
                        onValueChange = { reminderTitle = it },
                        label = { Text("عنوان التذكير أو المتابعة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = watchUrl,
                        onValueChange = { watchUrl = it },
                        label = { Text("رابط HTTPS لمراقبته (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val mode = if (watchUrl.isNotBlank()) LammaTaskWorker.MODE_URL_FETCH else LammaTaskWorker.MODE_REMINDER
                            onScheduleWorkflow(
                                reminderTitle.ifBlank { "متابعة مجدولة" },
                                if (watchUrl.isNotBlank()) "جلب وتحديث الرابط: $watchUrl" else reminderTitle,
                                mode,
                                30L,
                                watchUrl,
                            )
                            reminderTitle = ""
                            watchUrl = ""
                        },
                        enabled = reminderTitle.isNotBlank() || watchUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auto_schedule_custom"),
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("جدولة بعد 30 دقيقة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item { Text("سجل المهام والأتمتة (${tasks.size})", style = MaterialTheme.typography.titleMedium) }
        if (tasks.isEmpty()) {
            item { Text("لا توجد مهام خلفية مجدولة بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(tasks.take(25), key = { it.id }) { task ->
                val accent = when (task.statusEnum) {
                    TaskStatus.DONE -> LammaSuccessNeon
                    TaskStatus.FAILED -> LammaErrorNeon
                    TaskStatus.RUNNING -> LammaCyanPulse
                    else -> LammaWarningAmber
                }
                NeonGlassCard(borderColor = accent.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(task.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                            Text("${task.statusEnum.labelAr} (${task.progress}%)", style = MaterialTheme.typography.labelSmall.copy(color = accent))
                            if (task.resultSummary.isNotBlank()) {
                                Text(task.resultSummary, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary), maxLines = 2)
                            }
                        }
                        if (task.statusEnum in setOf(TaskStatus.PENDING, TaskStatus.RUNNING)) {
                            IconButton(onClick = { onCancelTask(task.id) }) {
                                Icon(Icons.Filled.Cancel, contentDescription = "إلغاء المهمة", tint = LammaErrorNeon)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
