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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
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
import com.example.data.MarketingToolMode
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun SmartMarketingScreen(
    isBusy: Boolean,
    outputText: String,
    activeMode: MarketingToolMode,
    onBack: () -> Unit,
    onRun: (mode: MarketingToolMode, subject: String, audience: String, budgetNote: String) -> Unit,
    onSaveToContent: (title: String, body: String) -> Unit,
    onSaveToMemory: (title: String, body: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var selectedMode by remember { mutableStateOf(activeMode) }
    var subject by remember { mutableStateOf("") }
    var audience by remember { mutableStateOf("") }
    var budgetNote by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("marketing_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("التسويق الذكي", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("تحليل السوق والمنافسين والمنتجات + خطط متجر لَمّة", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MarketingToolMode.entries) { mode ->
                    val isStore = mode == MarketingToolMode.LAMMA_STORE_PLAN
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        label = { Text(mode.labelAr) },
                        leadingIcon = if (isStore) {
                            { Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = if (isStore) LammaWarningAmber else LammaSoftLavender,
                        ),
                        modifier = Modifier.testTag("marketing_mode_${mode.name.lowercase()}"),
                    )
                }
            }
        }

        item {
            NeonGlassCard(
                borderColor = if (selectedMode == MarketingToolMode.LAMMA_STORE_PLAN) LammaWarningAmber.copy(alpha = 0.75f) else LammaNeonPurple.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(selectedMode.labelAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                        if (selectedMode == MarketingToolMode.LAMMA_STORE_PLAN) {
                            NeonPillBadge(text = "خطط فقط • لا يمس الكود", accent = LammaSuccessNeon)
                        }
                    }
                    Text(selectedMode.descriptionAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = {
                            Text(
                                if (selectedMode == MarketingToolMode.LAMMA_STORE_PLAN)
                                    "العرض أو القسم المستهدف داخل متجر لَمّة (اختياري)"
                                else "المنتج / المشروع / الموضوع"
                            )
                        },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("marketing_subject_input"),
                    )
                    OutlinedTextField(
                        value = audience,
                        onValueChange = { audience = it },
                        label = { Text("الجمهور المستهدف (اختياري — مثال: الشباب في طرابلس وبنغازي)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = budgetNote,
                        onValueChange = { budgetNote = it },
                        label = { Text("الميزانية / القنوات / ملاحظة قياس النتائج (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onRun(selectedMode, subject, audience, budgetNote) },
                        enabled = !isBusy && (subject.isNotBlank() || selectedMode == MarketingToolMode.LAMMA_STORE_PLAN),
                        colors = ButtonDefaults.buttonColors(containerColor = LammaWarningAmber, contentColor = Color(0xFF1F1400)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("marketing_run_button"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1F1400))
                            Spacer(Modifier.width(8.dp))
                            Text("جاري إعداد التحليل...", fontWeight = FontWeight.Bold)
                        } else {
                            Text("توليد ${selectedMode.labelAr}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (outputText.isNotBlank()) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.75f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("المخرجات التسويقية", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                        Text(outputText, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("marketing", outputText))
                                    onShowMessage("تم نسخ الخطة.")
                                },
                                modifier = Modifier.testTag("marketing_copy_button"),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ", color = LammaSoftLavender)
                            }
                            TextButton(
                                onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, outputText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "مشاركة الخطة التسويقية"))
                                },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", color = LammaCyanPulse)
                            }
                            TextButton(
                                onClick = {
                                    val title = "${selectedMode.labelAr}: ${subject.ifBlank { "متجر لَمّة" }.take(50)}"
                                    onSaveToContent(title, outputText)
                                },
                                modifier = Modifier.testTag("marketing_save_content_button"),
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaMagentaGlow)
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ بالاستوديو", color = LammaMagentaGlow)
                            }
                        }
                        TextButton(
                            onClick = {
                                val title = "${selectedMode.labelAr}: ${subject.ifBlank { "متجر لَمّة" }.take(50)}"
                                onSaveToMemory(title, outputText)
                            },
                        ) {
                            Text("حفظ في ذاكرة LAMMA_BRAIN", color = LammaSuccessNeon, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            item {
                Text(
                    "ملاحظة صادقة: لا نختلق أرقام مبيعات أو إحصائيات سوقية غير مزوّدة؛ تركز الخطط على استراتيجيات قابلة للتنفيذ ومعايير KPI واضحة بعد الإطلاق.",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
