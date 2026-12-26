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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CodeLanguage
import com.example.data.CodeSecurityFinding
import com.example.data.CodeStudioMode
import com.example.data.FindingSeverity
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.NeonPillBadge
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun CodeStudioScreen(
    isBusy: Boolean,
    activeMode: CodeStudioMode,
    activeLanguage: CodeLanguage,
    outputText: String,
    localFindings: List<CodeSecurityFinding>,
    onBack: () -> Unit,
    onRunLocalScan: (String) -> Unit,
    onRunAi: (CodeStudioMode, CodeLanguage, String) -> Unit,
    onSaveToMemory: (title: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var mode by remember { mutableStateOf(activeMode) }
    var language by remember { mutableStateOf(activeLanguage) }
    var codeInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("code_studio_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Code, contentDescription = null, tint = LammaWarningAmber, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("استوديو الكود والأمان", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("توليد • شرح • تشخيص • تحسين • فحص أمني محلي فوري", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CodeStudioMode.entries) { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaWarningAmber,
                        ),
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CodeLanguage.entries) { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { language = lang },
                        label = { Text(lang.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaCyanPulse.copy(alpha = 0.25f),
                            selectedLabelColor = LammaCyanPulse,
                        ),
                    )
                }
            }
        }

        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(mode.descriptionAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text(if (mode == CodeStudioMode.GENERATE) "صف الدالة أو الشاشة المطلوبة..." else "الصق الكود أو رسالة الخطأ...") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("code_studio_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onRunLocalScan(codeInput) },
                            enabled = codeInput.isNotBlank(),
                            modifier = Modifier.height(48.dp).testTag("code_studio_scan"),
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("فحص محلي", color = LammaCyanPulse)
                        }
                        Button(
                            onClick = { onRunAi(mode, language, codeInput) },
                            enabled = !isBusy && codeInput.trim().length >= 5,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaWarningAmber, contentColor = Color(0xFF1F1400)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("code_studio_run"),
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1F1400))
                            else Text("تنفيذ ${mode.labelAr}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (localFindings.isNotEmpty()) {
            item {
                NeonGlassCard(borderColor = LammaErrorNeon.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ملاحظات الفحص الثابت المحلي (${localFindings.size})", style = MaterialTheme.typography.titleSmall.copy(color = LammaErrorNeon, fontWeight = FontWeight.Bold))
                        localFindings.take(15).forEach { f ->
                            val c = when (f.severity) {
                                FindingSeverity.HIGH -> LammaErrorNeon
                                FindingSeverity.MEDIUM -> LammaWarningAmber
                                FindingSeverity.LOW -> LammaCyanPulse
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                NeonPillBadge(text = "س${f.lineNumber} • ${f.severity.labelAr}", accent = c)
                                Text(f.ruleTitleAr, style = MaterialTheme.typography.labelMedium.copy(color = LammaTextPrimary))
                            }
                            Text(f.detailAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                        }
                    }
                }
            }
        }

        if (outputText.isNotBlank()) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("نتيجة استوديو الكود", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                        Text(outputText, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary, fontFamily = FontFamily.Monospace))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("code", outputText))
                                onShowMessage("تم نسخ الكود/التقرير.")
                            }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ", color = LammaSoftLavender)
                            }
                            TextButton(onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, outputText)
                                }
                                context.startActivity(Intent.createChooser(intent, "مشاركة الكود"))
                            }) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", color = LammaCyanPulse)
                            }
                            TextButton(onClick = {
                                onSaveToMemory("كود (${language.labelAr}): ${codeInput.take(35)}", outputText)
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
        item { Spacer(Modifier.height(14.dp)) }
    }
}
