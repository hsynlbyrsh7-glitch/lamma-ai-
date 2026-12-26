package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import com.example.data.ExecutiveMetricsCalculator
import com.example.data.ExecutiveMetricsSnapshot
import com.example.ui.components.LammaGradientCtaButton
import com.example.ui.components.LammaScreenTopBar
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonKpiTile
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
fun ExecutiveDashboardScreen(
    metrics: ExecutiveMetricsSnapshot,
    onBack: () -> Unit,
    onSaveReportToMemory: (title: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val summaryText = remember(metrics) { ExecutiveMetricsCalculator.formatExecutiveReportAr(metrics) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 860.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            LammaScreenTopBar(
                title = "متابعة وتحليل الأداء",
                subtitle = "تابع نتائج منشوراتك وحملاتك الفعلية",
                trailingIcon = Icons.Filled.BarChart,
                onBack = onBack,
                backTestTag = "dashboard_back",
            )
        }

        // Exact Reference 3 Tall Dark-Glass REAL KPI Tiles (zero fake numbers!)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TallReferenceKpiTile(
                    value = "${metrics.totalProjects}",
                    label = "المشاريع",
                    subLabel = "فعلي",
                    icon = Icons.Filled.Layers,
                    accent = LammaNeonPurple,
                    modifier = Modifier.weight(1f),
                )
                TallReferenceKpiTile(
                    value = metrics.taskCompletionPercent?.let { "$it%" } ?: "—",
                    label = "إنجاز المهام",
                    subLabel = "${metrics.completedTasks}/${metrics.totalTasks}",
                    icon = Icons.Filled.TaskAlt,
                    accent = LammaMagentaGlow,
                    modifier = Modifier.weight(1f),
                )
                TallReferenceKpiTile(
                    value = "${metrics.workingServices}/${metrics.totalServices}",
                    label = "الخدمات",
                    subLabel = "نشط الآن",
                    icon = Icons.Filled.Insights,
                    accent = LammaSuccessNeon,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Exact Reference Glowing Neon-Purple Area/Line Chart (derived from real asset counts)
        item {
            val realSeries = listOf(
                "الذاكرة" to metrics.memoryCount,
                "الأبحاث" to metrics.researchCount,
                "المحتوى" to metrics.contentCount,
                "التواصل" to metrics.socialDraftCount,
                "التقارير" to metrics.reportsCount,
            )
            RealNeonLineChartCard(titleAr = "ملخص البيانات الفعلية", series = realSeries)
        }

        item {
            LammaGradientCtaButton(
                text = "عرض التقرير الكامل ومشاركته",
                icon = Icons.Filled.BarChart,
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, summaryText)
                    }
                    context.startActivity(Intent.createChooser(intent, "مشاركة التقرير الكامل"))
                },
                modifier = Modifier.testTag("dashboard_full_report_cta"),
            )
        }

        // Real Canvas Bar Chart: Platform Assets & Records
        item {
            val bars = listOf(
                Triple("الذاكرة", metrics.memoryCount, LammaCyanPulse),
                Triple("الأبحاث", metrics.researchCount, LammaNeonPurple),
                Triple("المحتوى", metrics.contentCount, Color(0xFFF472B6)),
                Triple("التواصل", metrics.socialDraftCount, LammaSuccessNeon),
                Triple("التقارير", metrics.reportsCount, LammaWarningAmber),
            )
            RealBarChartCard(titleAr = "توزيع الأصول والسجلات الفعلية", bars = bars)
        }

        // Real Canvas Bar Chart: Tasks Breakdown
        item {
            val taskBars = listOf(
                Triple("مكتمل", metrics.completedTasks, LammaSuccessNeon),
                Triple("نشط", metrics.runningTasks, LammaCyanPulse),
                Triple("بالانتظار", metrics.pendingTasks, LammaWarningAmber),
                Triple("فشل", metrics.failedTasks, LammaErrorNeon),
            )
            RealBarChartCard(titleAr = "حالة المهام (${metrics.totalTasks})", bars = taskBars)
        }

        // AI Observed Metrics Card
        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("أداء الذكاء الاصطناعي المرصود محلياً", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                    Text(
                        "النموذج الرئيسي: ${metrics.aiPrimaryRequests} طلب | ${metrics.aiPrimarySuccesses} نجاح | ${metrics.aiPrimaryFailures} خطأ | متوسط الزمن: ${metrics.aiPrimaryAvgLatencyMs}ms",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary),
                    )
                    Text(
                        "النموذج الاحتياطي: ${metrics.aiFallbackSuccesses} عملية ناجحة",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                    )
                    Text(
                        "متوسط جودة تقارير الأداء: ${metrics.averageReportQuality?.let { "$it%" } ?: "لا توجد تقارير بعد"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon),
                    )
                }
            }
        }

        // Executive Text Report + Export
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الملخص التنفيذي القابل للتصدير", style = MaterialTheme.typography.titleSmall.copy(color = LammaNeonPurple, fontWeight = FontWeight.Bold))
                    Text(summaryText, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("executive_report", summaryText))
                            onShowMessage("تم نسخ التقرير التنفيذي.")
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                            Spacer(Modifier.width(4.dp))
                            Text("نسخ", color = LammaSoftLavender)
                        }
                        TextButton(onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summaryText)
                            }
                            context.startActivity(Intent.createChooser(intent, "مشاركة التقرير التنفيذي"))
                        }) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة", color = LammaCyanPulse)
                        }
                        TextButton(onClick = {
                            onSaveReportToMemory("تقرير تنفيذي — لوحة القيادة", summaryText)
                        }) {
                            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSuccessNeon)
                            Spacer(Modifier.width(4.dp))
                            Text("حفظ بالذاكرة", color = LammaSuccessNeon)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun RealBarChartCard(
    titleAr: String,
    bars: List<Triple<String, Int, Color>>,
) {
    val maxValue = (bars.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(titleAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
            ) {
                val barCount = bars.size.coerceAtLeast(1)
                val slotWidth = size.width / barCount
                val barWidth = slotWidth * 0.56f
                bars.forEachIndexed { idx, (_, value, color) ->
                    val ratio = (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)
                    val barHeight = (size.height - 14f) * ratio
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = size.height - barHeight
                    // Track
                    drawRoundRect(
                        color = color.copy(alpha = 0.14f),
                        topLeft = Offset(x, 6f),
                        size = Size(barWidth, size.height - 6f),
                        cornerRadius = CornerRadius(12f, 12f),
                    )
                    if (value > 0) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(12f, 12f),
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                bars.forEach { (label, value, color) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$value", style = MaterialTheme.typography.labelLarge.copy(color = color, fontWeight = FontWeight.Bold))
                        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                    }
                }
            }
        }
    }
}

@Composable
private fun TallReferenceKpiTile(
    value: String,
    label: String,
    subLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(124.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1D0A36).copy(alpha = 0.92f), Color(0xFF0C031A))))
            .border(1.2.dp, accent.copy(alpha = 0.65f), shape)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize(),
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(26.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(color = Color.White, fontWeight = FontWeight.ExtraBold),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RealNeonLineChartCard(
    titleAr: String,
    series: List<Pair<String, Int>>,
) {
    val maxVal = (series.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.65f), cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(titleAr, style = MaterialTheme.typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.Bold))
                Text(
                    "بيانات فعلية",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(LammaNeonPurple.copy(alpha = 0.25f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
                val w = size.width
                val h = size.height
                val padX = 18f
                val padTop = 18f
                val padBot = 14f
                val usableW = (w - padX * 2).coerceAtLeast(1f)
                val usableH = (h - padTop - padBot).coerceAtLeast(1f)

                // Faint horizontal grid lines
                for (i in 0..3) {
                    val gy = padTop + usableH * (i / 3f)
                    drawLine(
                        color = LammaNeonPurple.copy(alpha = 0.14f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1f,
                    )
                }

                if (series.isEmpty()) return@Canvas
                val stepX = if (series.size > 1) usableW / (series.size - 1) else 0f
                val pts = series.mapIndexed { idx, (_, v) ->
                    val ratio = (v.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    Offset(padX + idx * stepX, padTop + usableH * (1f - ratio))
                }

                val fillPath = Path().apply {
                    moveTo(pts.first().x, h - padBot)
                    pts.forEach { lineTo(it.x, it.y) }
                    lineTo(pts.last().x, h - padBot)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(LammaMagentaGlow.copy(alpha = 0.34f), Color.Transparent)
                    ),
                )

                val linePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(listOf(LammaNeonPurple, LammaMagentaGlow, LammaSoftLavender)),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round),
                )

                pts.forEach { pt ->
                    drawCircle(LammaMagentaGlow.copy(alpha = 0.38f), radius = 11f, center = pt)
                    drawCircle(Color.White, radius = 5.5f, center = pt)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                series.forEach { (label, value) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$value", style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.Bold))
                        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted))
                    }
                }
            }
        }
    }
}

