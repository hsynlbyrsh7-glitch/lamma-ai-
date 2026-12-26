package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.LammaAgent
import com.example.data.ReportOutcomeStatus
import com.example.data.TaskReport
import com.example.data.TaskReportType
import com.example.ui.components.NeonGlassCard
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
fun PerformanceReportsScreen(
    isOwner: Boolean,
    reports: List<TaskReport>,
    onBack: () -> Unit,
    onDeleteReport: (String) -> Unit,
) {
    if (!isOwner) {
        OwnerOnlyDeniedView(onBack)
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var dateQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<TaskReportType?>(null) }
    var selectedStatus by remember { mutableStateOf<ReportOutcomeStatus?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(reports, searchQuery, dateQuery, selectedType, selectedStatus) {
        reports.filter { r ->
            val q = searchQuery.trim().lowercase()
            val matchText = q.isEmpty() ||
                r.taskName.lowercase().contains(q) ||
                r.errorsText.lowercase().contains(q) ||
                r.section.lowercase().contains(q) ||
                r.agentId.lowercase().contains(q)
            val d = dateQuery.trim()
            val matchDate = d.isEmpty() || r.dateLabel.contains(d)
            val matchType = selectedType == null || r.taskTypeEnum == selectedType
            val matchStatus = selectedStatus == null || r.statusEnum == selectedStatus
            matchText && matchDate && matchType && matchStatus
        }
    }

    val totalCount = reports.size
    val succeededCount = reports.count { it.statusEnum == ReportOutcomeStatus.DONE }
    val failedCount = reports.count { it.statusEnum == ReportOutcomeStatus.FAILED || it.statusEnum == ReportOutcomeStatus.CANCELLED }
    val avgQuality = if (totalCount > 0) reports.map { it.qualityScore }.average().toInt() else 0
    val avgDurationSec = if (totalCount > 0) reports.map { it.durationMs }.average() / 1000.0 else 0.0
    val topAgent = remember(reports) {
        reports.groupBy { it.agentId }
            .maxByOrNull { (_, list) -> list.map { it.qualityScore }.average() }
            ?.let { (id, list) -> "${LammaAgent.fromId(id).titleAr} (${list.map { it.qualityScore }.average().toInt()}%)" }
            ?: "لا توجد بيانات بعد"
    }
    val topSection = remember(reports) {
        reports.groupBy { it.section }
            .maxByOrNull { it.value.size }
            ?.let { "${it.key} (${it.value.size})" }
            ?: "لا توجد بيانات بعد"
    }
    val errorReports = remember(reports) { reports.filter { it.errorsText.isNotBlank() }.take(5) }
    val improvementNotes = remember(reports) { reports.filter { it.suggestions.isNotBlank() }.take(4) }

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
                IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("تقارير الأداء والإنجاز", style = MaterialTheme.typography.titleLarge.copy(color = LammaTextPrimary))
                    Text("تقييم حتمي مبني على حقائق التنفيذ (بدون أرقام عشوائية).", style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender))
                }
            }
        }

        // KPI Summary Cards
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiBox("الإجمالي", "$totalCount", LammaNeonPurple, Modifier.weight(1f))
                KpiBox("الناجحة", "$succeededCount", LammaSuccessNeon, Modifier.weight(1f))
                KpiBox("الفاشلة/الملغاة", "$failedCount", LammaErrorNeon, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiBox("متوسط الجودة", "$avgQuality%", LammaCyanPulse, Modifier.weight(1f))
                KpiBox("متوسط المدة", String.format("%.1f ث", avgDurationSec), LammaMagentaGlow, Modifier.weight(1f))
            }
        }
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("أكثر الوكلاء كفاءة: $topAgent", style = MaterialTheme.typography.bodySmall.copy(color = LammaSuccessNeon))
                    Text("أكثر الأقسام استخداماً: $topSection", style = MaterialTheme.typography.bodySmall.copy(color = LammaCyanPulse))
                }
            }
        }

        // Search & Filter Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        label = { Text("بحث في التقارير") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f).testTag("reports_search_input"),
                    )
                    OutlinedTextField(
                        value = dateQuery,
                        onValueChange = { dateQuery = it },
                        label = { Text("التاريخ") },
                        placeholder = { Text("2026-12") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedType == null,
                            onClick = { selectedType = null },
                            label = { Text("كل الأنواع") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LammaDeepPurpleContainer),
                        )
                    }
                    items(TaskReportType.entries) { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = if (selectedType == t) null else t },
                            label = { Text(t.labelAr) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LammaDeepPurpleContainer),
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedStatus == null,
                            onClick = { selectedStatus = null },
                            label = { Text("كل الحالات") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LammaDeepPurpleContainer),
                        )
                    }
                    items(ReportOutcomeStatus.entries) { s ->
                        FilterChip(
                            selected = selectedStatus == s,
                            onClick = { selectedStatus = if (selectedStatus == s) null else s },
                            label = { Text(s.labelAr) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LammaDeepPurpleContainer),
                        )
                    }
                }
            }
        }

        // Error log & improvement log summaries
        if (errorReports.isNotEmpty()) {
            item {
                NeonGlassCard(borderColor = LammaErrorNeon.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("سجل الأخطاء (${errorReports.size})", style = MaterialTheme.typography.titleSmall.copy(color = LammaErrorNeon, fontWeight = FontWeight.Bold))
                        errorReports.forEach { r ->
                            Text("• ${r.taskName}: ${r.errorsText.take(120)}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                        }
                    }
                }
            }
        }
        if (improvementNotes.isNotEmpty()) {
            item {
                NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("سجل التحسينات المقترحة", style = MaterialTheme.typography.titleSmall.copy(color = LammaWarningAmber, fontWeight = FontWeight.Bold))
                        improvementNotes.forEach { r ->
                            Text("• ${r.taskName}: ${r.suggestions.take(140)}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                        }
                    }
                }
            }
        }

        // Detailed Per-Task Reports
        item { Text("التقارير التفصيلية (${filtered.size})", style = MaterialTheme.typography.titleMedium) }
        if (filtered.isEmpty()) {
            item {
                Text(
                    "لا توجد تقارير مطابقة حالياً. سيتم حفظ تقرير حتمي تلقائياً بعد كل مهمة ذكية أو بحث أو تشغيل فريق.",
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted),
                )
            }
        } else {
            items(filtered, key = { it.id }) { report ->
                val expanded = expandedId == report.id
                val statusColor = when (report.statusEnum) {
                    ReportOutcomeStatus.DONE -> LammaSuccessNeon
                    ReportOutcomeStatus.PARTIAL -> LammaWarningAmber
                    ReportOutcomeStatus.FAILED, ReportOutcomeStatus.CANCELLED -> LammaErrorNeon
                }
                NeonGlassCard(
                    borderColor = statusColor.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().clickable { expandedId = if (expanded) null else report.id },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(report.taskName, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                                Text(
                                    "${report.taskTypeEnum.labelAr} • ${report.statusEnum.labelAr} • ${report.gradeEnum.labelAr} • ${report.dateLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = statusColor),
                                )
                            }
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (expanded) "طي" else "توسيع",
                                tint = LammaSoftLavender,
                            )
                            IconButton(onClick = { onDeleteReport(report.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف التقرير", tint = LammaErrorNeon)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("الجودة: ${report.qualityScore}%", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                            Text(
                                "الدقة: ${if (report.isAccuracyEvaluable) "${report.accuracyScore}%" else "غير قابل للتقييم الآلي"}",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                            )
                            Text("الإنجاز: ${report.completionScore}%", style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon))
                            Text(String.format("%.1f ث", report.durationMs / 1000.0), style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("القسم: ${report.section} | الوكيل: ${LammaAgent.fromId(report.agentId).titleAr}", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                                if (report.toolsUsedText.isNotBlank()) Text("الأدوات المستخدمة: ${report.toolsUsedText}", style = MaterialTheme.typography.bodySmall.copy(color = LammaCyanPulse))
                                if (report.sourcesText.isNotBlank()) Text("المصادر:\n${report.sourcesText}", style = MaterialTheme.typography.bodySmall.copy(color = LammaSoftLavender))
                                if (report.completedWork.isNotBlank()) Text("ما أُنجز:\n${report.completedWork}", style = MaterialTheme.typography.bodySmall.copy(color = LammaSuccessNeon))
                                if (report.incompleteWork.isNotBlank()) Text("ما لم يُنجز:\n${report.incompleteWork}", style = MaterialTheme.typography.bodySmall.copy(color = LammaWarningAmber))
                                if (report.errorsText.isNotBlank()) Text("الأخطاء:\n${report.errorsText}", style = MaterialTheme.typography.bodySmall.copy(color = LammaErrorNeon))
                                if (report.suggestions.isNotBlank()) Text("اقتراحات التحسين:\n${report.suggestions}", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary))
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun KpiBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    NeonGlassCard(borderColor = accent.copy(alpha = 0.5f), modifier = modifier) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(color = accent, fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
        }
    }
}
