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
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import com.example.data.AuditLogEntry
import com.example.data.CodeSecurityFinding
import com.example.data.SecurityCheckItem
import com.example.data.SecurityCheckStatus
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun SecurityAuditScreen(
    checks: List<SecurityCheckItem>,
    auditLogs: List<AuditLogEntry>,
    scanFindings: List<CodeSecurityFinding>,
    onBack: () -> Unit,
    onRunConfigScan: (String) -> Unit,
    onSaveInstantBackup: () -> Unit,
    onProbeAppCheck: () -> Unit,
) {
    BackHandler { onBack() }
    var textToScan by remember { mutableStateOf("") }
    var logFilter by remember { mutableStateOf("ALL") }

    val filteredLogs = remember(auditLogs, logFilter) {
        if (logFilter == "ALL") auditLogs.take(25)
        else auditLogs.filter { it.status.equals(logFilter, ignoreCase = true) }.take(25)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("security_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Security, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("مركز الأمان والتدقيق", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("حالة الحماية، سلامة القواعد، فحص الإعدادات، وسجل التدقيق الفعلي", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onProbeAppCheck,
                    colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("security_probe_appcheck"),
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تحديث App Check", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSaveInstantBackup,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("security_backup_now"),
                ) {
                    Icon(Icons.Filled.Backup, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("نسخة احتياطية فورية", color = LammaSuccessNeon)
                }
            }
        }

        items(checks, key = { it.id }) { item ->
            val accent = when (item.status) {
                SecurityCheckStatus.PASS -> LammaSuccessNeon
                SecurityCheckStatus.WARN -> LammaWarningAmber
                SecurityCheckStatus.BLOCKED -> LammaCyanPulse
            }
            NeonGlassCard(borderColor = accent.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.titleAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                        NeonPillBadge(text = item.status.labelAr, accent = accent)
                    }
                    Text(item.detailAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                }
            }
        }

        // Quick Config / Snippet Scanner
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("فاحص الأسرار والروابط المحلي (بدون إرسال للإنترنت)", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    OutlinedTextField(
                        value = textToScan,
                        onValueChange = { textToScan = it },
                        label = { Text("الصق ملف إعدادات أو كوداً لفحصه محلياً...") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("security_scan_input"),
                    )
                    Button(
                        onClick = { onRunConfigScan(textToScan) },
                        enabled = textToScan.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("security_scan_button"),
                    ) {
                        Text("فحص محلي آمن", fontWeight = FontWeight.Bold)
                    }
                    if (scanFindings.isNotEmpty()) {
                        scanFindings.take(10).forEach { f ->
                            Text("• سطر ${f.lineNumber} [${f.severity.labelAr}] ${f.ruleTitleAr}", style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon))
                        }
                    }
                }
            }
        }

        // Live Audit Logs Viewer
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("سجل التدقيق (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to "الكل", "OK" to "سليم", "WARN" to "تحذير", "ERROR" to "خطأ").forEach { (key, label) ->
                        FilterChip(
                            selected = logFilter == key,
                            onClick = { logFilter = key },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
        if (filteredLogs.isEmpty()) {
            item { Text("لا توجد سجلات مطابقة لهذا الفلتر.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                val clr = when (log.status.uppercase()) {
                    "ERROR" -> LammaErrorNeon
                    "WARN", "PENDING_APPROVAL" -> LammaWarningAmber
                    else -> LammaSuccessNeon
                }
                NeonGlassCard(borderColor = clr.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${log.section} • ${log.action} (${log.status})", style = MaterialTheme.typography.labelLarge.copy(color = clr, fontWeight = FontWeight.Bold))
                        if (log.detail.isNotBlank()) Text(log.detail, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
