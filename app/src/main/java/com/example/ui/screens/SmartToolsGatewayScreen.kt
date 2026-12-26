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
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.GatewayProviderInfo
import com.example.data.ProviderAvailability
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
fun SmartToolsGatewayScreen(
    providers: List<GatewayProviderInfo>,
    lastProbedStatus: String,
    onBack: () -> Unit,
    onProbeUrlFetcher: () -> Unit,
    onResetCounters: () -> Unit,
) {
    BackHandler { onBack() }

    val readyCount = providers.count {
        it.effectiveAvailability in setOf(ProviderAvailability.READY, ProviderAvailability.ACTIVE_FALLBACK)
    }
    val blockedCount = providers.count {
        it.effectiveAvailability in setOf(
            ProviderAvailability.UNCONFIGURED_API,
            ProviderAvailability.REQUIRES_BILLING,
            ProviderAvailability.LOCAL_NOT_DEPLOYED,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("gateway_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Hub, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("بوابة الأدوات الذكية", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("الحالة الفعلية، الاستهلاك المرصود محلياً، الفوترة، والبدائل لكل مزود", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NeonPillBadge(text = "جاهز/احتياطي: $readyCount", accent = LammaSuccessNeon)
                        NeonPillBadge(text = "غير مهيأ/مدفوع: $blockedCount", accent = LammaWarningAmber)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onProbeUrlFetcher,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("gateway_probe_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("اختبار قارئ الروابط", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onResetCounters,
                            modifier = Modifier.height(48.dp).testTag("gateway_reset_button"),
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تصفير", color = LammaSoftLavender)
                        }
                    }
                    if (lastProbedStatus.isNotBlank()) {
                        Text(lastProbedStatus, style = MaterialTheme.typography.labelMedium.copy(color = LammaCyanPulse))
                    }
                }
            }
        }

        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber)
                    Text(
                        "العدادات المعروضة أدناه تُقاس فعلياً من الطلبات المنفَّذة داخل التطبيق على هذا الجهاز فقط (لا نعرض حصص فوترة أو فواتير سحابية وهمية).",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }

        items(providers, key = { it.id }) { info ->
            val availability = info.effectiveAvailability
            val badgeColor = when (availability) {
                ProviderAvailability.READY -> LammaSuccessNeon
                ProviderAvailability.ACTIVE_FALLBACK -> LammaCyanPulse
                ProviderAvailability.DEGRADED -> LammaErrorNeon
                ProviderAvailability.UNCONFIGURED_API,
                ProviderAvailability.REQUIRES_BILLING,
                ProviderAvailability.LOCAL_NOT_DEPLOYED -> LammaWarningAmber
            }
            val m = info.metrics
            NeonGlassCard(borderColor = badgeColor.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(info.categoryAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaMagentaGlow))
                        NeonPillBadge(text = availability.labelAr, accent = badgeColor)
                    }
                    Text(info.titleAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    Text(info.detailAr, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    Text("الاستهلاك/الفوترة: ${info.billingNoteAr}", style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender))
                    Text("البديل/التحويل: ${info.fallbackNoteAr}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                    if (m.requests > 0) {
                        val rateText = m.successRatePercent?.let { "$it%" } ?: "—"
                        Text(
                            "المرصود محلياً: ${m.requests} طلب | نجاح: ${m.successes} | أخطاء: ${m.failures} | النسبة: $rateText | متوسط الزمن: ${m.averageLatencyMs}ms",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.SemiBold),
                        )
                    }
                    if (m.lastError.isNotBlank()) {
                        Text("آخر خطأ مرصود: ${m.lastError}", style = MaterialTheme.typography.labelSmall.copy(color = LammaErrorNeon))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
