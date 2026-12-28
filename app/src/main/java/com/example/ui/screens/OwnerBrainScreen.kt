package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.filled.Refresh
import com.example.data.AdminStatus
import com.example.data.AgentRoster
import com.example.data.AuditLogEntry
import com.example.data.ExecutionFeasibility
import com.example.data.LammaTask
import com.example.data.OwnerActionType
import com.example.data.OwnerCommandProposal
import com.example.data.TaskStatus
import com.example.data.UniversalExecutionState
import com.example.ui.components.CreatorVerifiedBadge
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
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
fun OwnerBrainScreen(
    isOwner: Boolean,
    isBusy: Boolean,
    proposal: OwnerCommandProposal?,
    teamCount: Int,
    memoryCount: Int,
    projectCount: Int,
    contentCount: Int,
    socialCount: Int,
    reportCount: Int,
    workingServicesCount: Int,
    totalServicesCount: Int,
    tasks: List<LammaTask>,
    auditLogs: List<AuditLogEntry>,
    onOpenSocialPermissions: () -> Unit,
    onOpenServiceControl: () -> Unit,
    onOpenPerformanceReports: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onApproveProposal: () -> Unit,
    onDismissProposal: () -> Unit,
    onCancelTask: (String) -> Unit,
    onScheduleTestTask: () -> Unit,
    universalState: UniversalExecutionState? = null,
    onRunUniversalCommand: (String) -> Unit = {},
    onCancelUniversalCommand: () -> Unit = {},
    onOpenAgents: () -> Unit = {},
    onOpenProjects: () -> Unit = {},
    onOpenMemories: () -> Unit = {},
    onRunMemoryAuditBg: () -> Unit = {},
    onRunLocalBackupBg: () -> Unit = {},
    onScheduleUrlFetchBg: (String) -> Unit = {},
    adminStatus: AdminStatus = AdminStatus(isOwner = isOwner, checked = true),
    onRefreshAdminStatus: () -> Unit = {},
) {
    if (!isOwner) {
        val hasError = !adminStatus.error.isNullOrBlank()
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Filled.Security,
                contentDescription = null,
                tint = if (hasError) LammaErrorNeon else LammaWarningAmber,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (hasError) "تعذر التحقق من صلاحية الصانع (${adminStatus.errorCode ?: "ERROR"})"
                else if (!adminStatus.checked || adminStatus.isRefreshing) "جاري التحقق من صلاحية الصانع..."
                else "منطقة محظورة — حساب الصانع المعتمد فقط",
                style = MaterialTheme.typography.titleLarge.copy(color = if (hasError) LammaErrorNeon else LammaWarningAmber),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                adminStatus.denialMessageAr(),
                style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary),
            )
            if (adminStatus.databaseId.isNotBlank() || adminStatus.documentPath.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "القاعدة: ${adminStatus.databaseId.ifBlank { "—" }}\nالمسار: ${adminStatus.documentPath.ifBlank { "admins/{uid}" }}",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onRefreshAdminStatus,
                enabled = !adminStatus.isRefreshing,
                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                modifier = Modifier.height(48.dp).testTag("owner_brain_retry_button"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (adminStatus.isRefreshing) "جاري الفحص..." else "إعادة الفحص من الخادم", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    val context = LocalContext.current
    var commandInput by remember { mutableStateOf("") }
    var bgUrlInput by remember { mutableStateOf("") }
    var showErrorsOnly by remember { mutableStateOf(false) }
    var notifNotice by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifNotice = if (granted) null else "تم رفض إذن الإشعارات؛ ستُجدول المهمة في الخلفية دون إشعار مرئي."
        onScheduleTestTask()
    }

    val filteredAuditLogs = remember(auditLogs, showErrorsOnly) {
        if (showErrorsOnly) {
            auditLogs.filter { it.status in setOf("ERROR", "WARN", "PENDING_APPROVAL") }
        } else {
            auditLogs
        }
    }

    val failedTasksCount = remember(tasks) { tasks.count { it.statusEnum == TaskStatus.FAILED } }
    val errorLogsCount = remember(auditLogs) { auditLogs.count { it.status == "ERROR" || it.status == "WARN" } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(34.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("عقل الصانع", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                        CreatorVerifiedBadge(compact = true)
                    }
                    Text("المركز الرئيسي للتحكم والتنفيذ الموحد V2.2 (محمي بـ admins/{uid}).", style = MaterialTheme.typography.bodySmall.copy(color = LammaSoftLavender))
                }
            }
        }

        // Quick Hub Navigation Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OwnerQuickHubButton(
                    label = "الوكلاء (9)",
                    icon = Icons.Filled.SmartToy,
                    accent = LammaNeonPurple,
                    tag = "owner_quick_agents",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenAgents,
                )
                OwnerQuickHubButton(
                    label = "المشاريع ($projectCount)",
                    icon = Icons.Filled.Folder,
                    accent = LammaCyanPulse,
                    tag = "owner_quick_projects",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProjects,
                )
                OwnerQuickHubButton(
                    label = "الذاكرة ($memoryCount)",
                    icon = Icons.Filled.Memory,
                    accent = LammaSuccessNeon,
                    tag = "owner_quick_memories",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenMemories,
                )
            }
        }

        // Owner Navigation Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OwnerNavCard(
                    title = "إدارة منصات التواصل والصلاحيات",
                    subtitle = "Facebook • Instagram • TikTok • YouTube • Telegram • X (OAuth رسمي بدون كلمات مرور)",
                    icon = Icons.Filled.Share,
                    accent = LammaSuccessNeon,
                    tag = "owner_nav_social_perms",
                    onClick = onOpenSocialPermissions,
                )
                OwnerNavCard(
                    title = "مركز الصلاحيات والتحكم",
                    subtitle = if (totalServicesCount > 0) {
                        "يعمل $workingServicesCount من $totalServicesCount خدمة — تحكم وفحص شامل للنظام"
                    } else {
                        "مراقبة والتحكم في 11 خدمة رئيسية مع فحص شامل"
                    },
                    icon = Icons.Filled.Tune,
                    accent = LammaCyanPulse,
                    tag = "owner_nav_service_center",
                    onClick = onOpenServiceControl,
                )
                OwnerNavCard(
                    title = "تقارير الأداء والإنجاز",
                    subtitle = "$reportCount تقرير حتمي محفوظ — مهام فاشلة: $failedTasksCount • تحذيرات: $errorLogsCount",
                    icon = Icons.Filled.Assessment,
                    accent = LammaNeonPurple,
                    tag = "owner_nav_reports",
                    onClick = onOpenPerformanceReports,
                )
            }
        }

        // System Status Overview
        item {
            NeonGlassCard(borderColor = LammaMagentaGlow.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("حالة النظام والخدمات والاتصالات", style = MaterialTheme.typography.titleSmall.copy(color = LammaMagentaGlow, fontWeight = FontWeight.Bold))
                    Text("• Firebase Auth (Google) + App Check: نشط", style = MaterialTheme.typography.bodySmall.copy(color = LammaSuccessNeon))
                    Text("• Firestore Zero-Trust Rules: اعتماد الصانع عبر admins/{uid} فقط (دون تعديل القواعد)", style = MaterialTheme.typography.bodySmall.copy(color = LammaSuccessNeon))
                    Text("• Firebase AI Logic (Gemini): نشط (بدون مفاتيح في APK)", style = MaterialTheme.typography.bodySmall.copy(color = LammaSuccessNeon))
                    Text("• محرك التنفيذ الموحد (10 مراحل) + فريق 9 وكلاء + WorkManager: جاهز", style = MaterialTheme.typography.bodySmall.copy(color = LammaCyanPulse))
                    Text("• Storage / Cloud Functions / توليد الصور والفيديو / OAuth خارجي: غير مفعّل (يتطلب Blaze/إعداد خارجي)", style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber))
                    Text(
                        "الإحصائيات: $memoryCount ذاكرة • $teamCount فرق • $projectCount مشاريع • $contentCount محتوى • $socialCount مسودات • $reportCount تقارير",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse),
                    )
                }
            }
        }

        // Owner Command Console + Universal 10-Stage Execution Engine
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("وحدة أوامر الصانع ومحرك التنفيذ الموحد", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(
                        "اختر «تحليل الأمر» لإجراءات التحكم المحددة باعتماد، أو «المحرك الموحد (10 مراحل)» للتخطيط وتوزيع الأدوار والتنفيذ والتحقق.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                    )
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        label = { Text("اكتب أمرك أو طلب تحليل/إدارة (عربي / ليبي)...") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("owner_command_input"),
                    )
                    Button(
                        onClick = { onSubmitCommand(commandInput) },
                        enabled = commandInput.isNotBlank() && !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaMagentaGlow, contentColor = Color(0xFF1A0024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_command_submit"),
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0024))
                        else Text("تحليل الأمر وطلب الاعتماد", fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onRunUniversalCommand(commandInput) },
                            enabled = commandInput.isNotBlank() && universalState?.running != true,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF061A20)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_universal_run"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("المحرك الموحد (10 مراحل)", fontWeight = FontWeight.Bold)
                        }
                        if (universalState?.running == true) {
                            OutlinedButton(
                                onClick = onCancelUniversalCommand,
                                modifier = Modifier.height(48.dp).testTag("owner_universal_cancel"),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "إيقاف", tint = LammaErrorNeon)
                            }
                        }
                    }
                    if (notifNotice != null) {
                        Text(notifNotice.orEmpty(), style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                    }
                }
            }
        }

        // Live Universal Execution Progress Card
        if (universalState != null) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.75f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "مراقبة التنفيذ الموحد (${universalState.stageIndex}/10)",
                                style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold),
                            )
                            Text(
                                "${universalState.totalDurationMs}ms",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                            )
                        }
                        Text(universalState.stageLabelAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaSoftLavender))
                        LinearProgressIndicator(
                            progress = { (universalState.stageIndex.coerceIn(0, 10) / 10f) },
                            color = if (universalState.failedCount > 0) LammaWarningAmber else LammaCyanPulse,
                            trackColor = LammaDeepPurpleContainer,
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                        )
                        Text(
                            "مكتمل: ${universalState.completedCount} • فاشل: ${universalState.failedCount} • موقوف: ${universalState.blockedCount} • خارجي: ${universalState.externalCount}",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                        )
                        universalState.steps.forEach { step ->
                            val roleTitle = AgentRoster.resolve(step.spec.agentRoleKey).titleAr
                            val badgeColor = when (step.spec.feasibility) {
                                ExecutionFeasibility.EXECUTABLE_NOW -> when (step.status) {
                                    TaskStatus.DONE -> LammaSuccessNeon
                                    TaskStatus.FAILED -> LammaErrorNeon
                                    TaskStatus.RUNNING -> LammaCyanPulse
                                    else -> LammaSoftLavender
                                }
                                ExecutionFeasibility.BLOCKED_BY_SERVICE -> LammaErrorNeon
                                ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL -> LammaWarningAmber
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(step.spec.titleAr, style = MaterialTheme.typography.labelLarge.copy(color = LammaTextPrimary))
                                    Text(
                                        "$roleTitle • ${step.spec.feasibility.labelAr} • ${step.status.labelAr} (محاولات: ${step.attempts})",
                                        style = MaterialTheme.typography.labelSmall.copy(color = badgeColor),
                                    )
                                    if (step.output.isNotBlank()) {
                                        Text(step.output.take(220), style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                                    }
                                    if (step.error.isNotBlank()) {
                                        Text(step.error, style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                                    }
                                }
                            }
                        }
                        if (universalState.finalReportAr.isNotBlank()) {
                            HorizontalDivider(color = LammaCyanPulse.copy(alpha = 0.25f))
                            Text("التقرير النهائي:", style = MaterialTheme.typography.labelLarge.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold))
                            Text(universalState.finalReportAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary))
                        }
                    }
                }
            }
        }

        // Real WorkManager Background Jobs Card
        item {
            NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("مهام الخلفية الحقيقية (WorkManager)", style = MaterialTheme.typography.titleSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRunMemoryAuditBg,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_bg_memory_audit"),
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                            Spacer(Modifier.size(4.dp))
                            Text("تدقيق الذاكرة", color = LammaCyanPulse)
                        }
                        OutlinedButton(
                            onClick = onRunLocalBackupBg,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_bg_local_backup"),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSuccessNeon)
                            Spacer(Modifier.size(4.dp))
                            Text("نسخة احتياطية", color = LammaSuccessNeon)
                        }
                    }
                    OutlinedTextField(
                        value = bgUrlInput,
                        onValueChange = { bgUrlInput = it },
                        label = { Text("رابط HTTPS لجلب ملخصه في الخلفية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_bg_url_input"),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (bgUrlInput.isNotBlank()) {
                                    onScheduleUrlFetchBg(bgUrlInput.trim())
                                    bgUrlInput = ""
                                }
                            },
                            enabled = bgUrlInput.trim().startsWith("https://"),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_bg_url_submit"),
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                            Spacer(Modifier.size(4.dp))
                            Text("جلب رابط", color = LammaSoftLavender)
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@OutlinedButton
                                    }
                                }
                                onScheduleTestTask()
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("owner_bg_reminder"),
                        ) {
                            Text("تذكير 15 د", color = LammaSoftLavender)
                        }
                    }
                }
            }
        }

        // Background Tasks
        item { Text("مهام الخلفية (${tasks.size})", style = MaterialTheme.typography.titleMedium) }
        if (tasks.isEmpty()) {
            item { Text("لا توجد مهام مسجّلة حالياً.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(tasks.take(10), key = { it.id }) { task ->
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                            Text("${task.kindEnum.labelAr} • ${task.statusEnum.labelAr} (${task.progress}%)", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                            if (task.resultSummary.isNotBlank()) Text(task.resultSummary.take(180), style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                        }
                        if (task.statusEnum == TaskStatus.PENDING || task.statusEnum == TaskStatus.RUNNING) {
                            TextButton(onClick = { onCancelTask(task.id) }) { Text("إلغاء", color = LammaErrorNeon) }
                        }
                    }
                }
            }
        }

        // Immutable Audit Logs with Error/Warning Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("سجل التدقيق والعمليات والأخطاء (${filteredAuditLogs.size})", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showErrorsOnly,
                        onClick = { showErrorsOnly = false },
                        label = { Text("الكل (${auditLogs.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaSoftLavender,
                        ),
                        modifier = Modifier.testTag("owner_audit_filter_all"),
                    )
                    FilterChip(
                        selected = showErrorsOnly,
                        onClick = { showErrorsOnly = true },
                        label = { Text("الأخطاء والتحذيرات ($errorLogsCount)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaErrorNeon.copy(alpha = 0.25f),
                            selectedLabelColor = LammaErrorNeon,
                        ),
                        modifier = Modifier.testTag("owner_audit_filter_errors"),
                    )
                }
            }
        }
        items(filteredAuditLogs.take(20), key = { it.id }) { log ->
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.25f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = when (log.status) {
                            "PENDING_APPROVAL", "WARN" -> LammaWarningAmber
                            "ERROR" -> LammaErrorNeon
                            else -> LammaSuccessNeon
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text("${log.section} • ${log.action} [${log.status}]", style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary))
                        Text(log.detail, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }

    if (proposal != null) {
        val isAdvisory = proposal.actionType == OwnerActionType.ADVISORY_ONLY
        AlertDialog(
            onDismissRequest = onDismissProposal,
            containerColor = LammaSurfaceElevated,
            title = {
                Text(if (isAdvisory) "توصية استشارية فقط" else "تأكيد تنفيذ إجراء الصانع")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الملخص: ${proposal.intentSummary}", fontWeight = FontWeight.Bold)
                    Text("القسم: ${proposal.section}")
                    Text(
                        "نوع التنفيذ: ${proposal.actionType.labelAr}" + if (proposal.targetId.isNotBlank()) " (${proposal.targetId})" else "",
                        color = if (isAdvisory) LammaWarningAmber else LammaCyanPulse,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text("الإجراء المقترح: ${proposal.suggestedAction}", color = LammaSoftLavender)
                    Text(proposal.explanation, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = onApproveProposal,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAdvisory) LammaWarningAmber else LammaMagentaGlow,
                        contentColor = Color(0xFF1A0024),
                    ),
                ) {
                    Text(if (isAdvisory) "توثيق كتوصية" else "اعتماد وتنفيذ فعلي", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = onDismissProposal) { Text("رفض / إغلاق") } },
        )
    }
}

@Composable
private fun OwnerNavCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
) {
    NeonGlassCard(
        borderColor = accent.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "فتح", tint = accent)
        }
    }
}

@Composable
private fun OwnerQuickHubButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    NeonGlassCard(
        borderColor = accent.copy(alpha = 0.55f),
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(3.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
            )
        }
    }
}

