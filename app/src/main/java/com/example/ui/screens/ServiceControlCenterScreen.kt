package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DiagnosticReport
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.ServiceRuntimeState
import com.example.data.ServiceTestState
import com.example.data.SystemDiagnostics
import com.example.ui.components.NeonGlassCard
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
fun ServiceControlCenterScreen(
    isOwner: Boolean,
    isBusy: Boolean,
    serviceControls: List<ServiceControlRecord>,
    latestReport: DiagnosticReport?,
    onBack: () -> Unit,
    onToggleService: (serviceId: String, enabled: Boolean) -> Unit,
    onTestService: (serviceId: String) -> Unit,
    onRunFullDiagnostic: () -> Unit,
) {
    if (!isOwner) {
        OwnerOnlyDeniedView(onBack)
        return
    }

    val byId = remember(serviceControls) { serviceControls.associateBy { it.serviceId } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("service_center_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("مركز الصلاحيات والتحكم", style = MaterialTheme.typography.titleLarge.copy(color = LammaTextPrimary))
                    Text("تشغيل، إيقاف، اختبار، وفحص شامل لـ 11 خدمة رئيسية.", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                }
            }
        }

        item {
            Button(
                onClick = onRunFullDiagnostic,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = LammaMagentaGlow, contentColor = Color(0xFF1A0024)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("full_system_diagnostic_button"),
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0024))
                else {
                    Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("فحص شامل للنظام", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (latestReport != null) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("تقرير آخر فحص شامل (${latestReport.checkedAtLabel})", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                        Text(latestReport.summaryText, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary))
                    }
                }
            }
        }

        items(SystemDiagnostics.allServiceDefinitions, key = { it.id }) { def ->
            val rec = byId[def.id]
            val isCoreLocked = ServiceGate.isProtectedService(def.id)
            val enabled = ServiceGate.isServiceEnabled(def.id, byId)
            val runtimeState = if (!enabled) {
                ServiceRuntimeState.STOPPED
            } else {
                rec?.runtimeStateEnum ?: ServiceRuntimeState.NEEDS_SETUP
            }
            val testState = rec?.testStateEnum ?: ServiceTestState.UNTESTED
            val effectiveNote = ServiceGate.effectiveStatusNote(def.id, byId)

            val (accent, icon) = when (runtimeState) {
                ServiceRuntimeState.WORKING -> LammaSuccessNeon to Icons.Filled.CheckCircle
                ServiceRuntimeState.STOPPED -> LammaTextMuted to Icons.Filled.PauseCircle
                ServiceRuntimeState.NEEDS_SETUP -> LammaWarningAmber to Icons.Filled.WarningAmber
                ServiceRuntimeState.TEST_FAILED -> LammaErrorNeon to Icons.Filled.ErrorOutline
                ServiceRuntimeState.UNAVAILABLE -> LammaErrorNeon to Icons.Filled.BuildCircle
            }

            NeonGlassCard(borderColor = accent.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(icon, contentDescription = runtimeState.labelAr, tint = accent, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(def.nameAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                            Text(
                                "${runtimeState.labelAr} • الاختبار: ${testState.labelAr}",
                                style = MaterialTheme.typography.labelSmall.copy(color = accent),
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onToggleService(def.id, it) },
                            enabled = !isCoreLocked,
                            colors = SwitchDefaults.colors(checkedTrackColor = LammaNeonPurple),
                            modifier = Modifier.testTag("service_switch_${def.id}"),
                        )
                    }

                    if (isCoreLocked) {
                        Text("خدمة أساسية محمية (لا يمكن إيقافها).", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                    }
                    if (!effectiveNote.isNullOrBlank()) {
                        Text(
                            effectiveNote,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (!enabled) LammaErrorNeon else LammaWarningAmber,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    if (!rec?.connectionState.isNullOrBlank()) {
                        Text("الاتصال: ${rec?.connectionState}", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    }
                    if (!rec?.permissionState.isNullOrBlank()) {
                        Text("الصلاحية: ${rec?.permissionState}", style = MaterialTheme.typography.bodySmall.copy(color = LammaSoftLavender))
                    }
                    if (!rec?.lastCheckedAtLabel.isNullOrBlank()) {
                        Text("آخر فحص: ${rec?.lastCheckedAtLabel}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                    }
                    if (!rec?.lastError.isNullOrBlank()) {
                        Text("الخطأ: ${rec?.lastError}", style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon))
                    }
                    if (!rec?.reasonNotActive.isNullOrBlank()) {
                        Text("السبب / الملاحظة: ${rec?.reasonNotActive}", style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onTestService(def.id) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("service_test_${def.id}"),
                        ) { Text("اختبار / إعادة فحص", color = LammaSoftLavender) }
                        if (!isCoreLocked) {
                            OutlinedButton(
                                onClick = { onToggleService(def.id, !enabled) },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text(if (enabled) "إيقاف" else "تشغيل", color = if (enabled) LammaErrorNeon else LammaSuccessNeon)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
