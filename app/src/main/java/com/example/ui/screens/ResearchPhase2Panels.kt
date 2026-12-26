package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DocumentTextReader
import com.example.data.SearchScope
import com.example.data.SummarySourceMode
import com.example.data.UniversalSearchHelper
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber

@Composable
fun UniversalSearchPanel(
    isBusy: Boolean,
    outputText: String,
    verifiedSources: List<String>,
    onRunSearch: (query: String, urlsRaw: String, scope: SearchScope) -> Unit,
    onScheduleFollowUp: (title: String, url: String, delayMinutes: Long) -> Unit,
    onSaveReport: (title: String, url: String, content: String, sourceType: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var scope by remember { mutableStateOf(SearchScope.WEB) }
    var query by remember { mutableStateOf("") }
    var urlsInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SearchScope.entries) { itemScope ->
                FilterChip(
                    selected = scope == itemScope,
                    onClick = { scope = itemScope },
                    label = { Text(itemScope.labelAr) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LammaDeepPurpleContainer,
                        selectedLabelColor = LammaCyanPulse,
                    ),
                    modifier = Modifier.testTag("search_scope_${itemScope.name.lowercase()}"),
                )
            }
        }

        NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber)
                Text(
                    UniversalSearchHelper.liveSearchApiNotice(scope),
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                )
            }
        }

        NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(scope.labelAr, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                Text(scope.hintAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("ماذا تريد أن تبحث عنه أو تقارن؟") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("universal_search_query"),
                )
                OutlinedTextField(
                    value = urlsInput,
                    onValueChange = { urlsInput = it },
                    label = { Text("روابط عامة للفحص والمقارنة (سطر لكل رابط، حد أقصى 4)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("universal_search_urls"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRunSearch(query, urlsInput, scope) },
                        enabled = !isBusy && (query.isNotBlank() || urlsInput.isNotBlank()),
                        colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("universal_search_run"),
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF04131E))
                        else {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تحليل وبحث", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val firstUrl = UniversalSearchHelper.extractUrls("$urlsInput\n$query").firstOrNull().orEmpty()
                            onScheduleFollowUp("متابعة بحث: ${query.ifBlank { firstUrl }.take(40)}", firstUrl, 60L)
                        },
                        enabled = query.isNotBlank() || urlsInput.isNotBlank(),
                        modifier = Modifier.height(48.dp).testTag("universal_search_schedule"),
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = "جدولة متابعة", tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (outputText.isNotBlank()) {
            ResultActionCard(
                title = "نتيجة البحث الموحد",
                sources = verifiedSources,
                content = outputText,
                onSave = {
                    val primaryUrl = verifiedSources.firstOrNull().orEmpty()
                    onSaveReport("بحث موحد: ${query.ifBlank { "مقارنة روابط" }.take(50)}", primaryUrl, outputText, "WEB_SEARCH")
                },
                onShowMessage = onShowMessage,
                context = context,
            )
        }
    }
}

@Composable
fun SmartSummaryPanel(
    isBusy: Boolean,
    outputText: String,
    sourceLabel: String,
    onRunSummary: (mode: SummarySourceMode, title: String, url: String, rawText: String, question: String) -> Unit,
    onSaveReport: (title: String, url: String, content: String, sourceType: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(SummarySourceMode.URL) }
    var title by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var textInput by remember { mutableStateOf("") }
    var focusQuestion by remember { mutableStateOf("") }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            DocumentTextReader.readFromUri(context, uri).fold(
                onSuccess = { doc ->
                    title = doc.displayName
                    textInput = doc.text
                    onShowMessage(
                        if (doc.truncated) "تم تحميل «${doc.displayName}» (مختصر إلى الحد الآمن)."
                        else "تم تحميل «${doc.displayName}» بنجاح."
                    )
                },
                onFailure = { onShowMessage(it.localizedMessage ?: "تعذر قراءة الملف.") },
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SummarySourceMode.entries) { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(m.labelAr) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LammaDeepPurpleContainer,
                        selectedLabelColor = LammaMagentaGlow,
                    ),
                    modifier = Modifier.testTag("summary_mode_${m.name.lowercase()}"),
                )
            }
        }

        NeonGlassCard(borderColor = LammaMagentaGlow.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("التلخيص الذكي (${mode.labelAr})", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                if (mode == SummarySourceMode.URL) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("رابط الصفحة أو المقال (HTTPS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("summary_url_input"),
                    )
                } else {
                    if (mode == SummarySourceMode.DOCUMENT) {
                        OutlinedButton(
                            onClick = { docPicker.launch(DocumentTextReader.PICKER_MIME_TYPES) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("summary_load_doc"),
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("اختر ملفاً نصياً (TXT / MD / CSV / JSON / HTML)", color = LammaSoftLavender)
                        }
                    }
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = {
                            Text(
                                when (mode) {
                                    SummarySourceMode.VIDEO_TEXT -> "الصق نص/تفريغ الفيديو أو الملاحظات"
                                    SummarySourceMode.DOCUMENT -> "محتوى المستند (أو الصقه مباشرة)"
                                    else -> "الصق النص الطويل للتلخيص"
                                }
                            )
                        },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("summary_text_input"),
                    )
                }
                OutlinedTextField(
                    value = focusQuestion,
                    onValueChange = { focusQuestion = it },
                    label = { Text("تركيز خاص أو سؤال (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onRunSummary(mode, title, urlInput, textInput, focusQuestion) },
                    enabled = !isBusy && (if (mode == SummarySourceMode.URL) urlInput.isNotBlank() else textInput.length >= 10),
                    colors = ButtonDefaults.buttonColors(containerColor = LammaMagentaGlow, contentColor = Color(0xFF1A0024)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("summary_run_button"),
                ) {
                    if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0024))
                    else {
                        Icon(Icons.Filled.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("استخلاص الملخص والنتائج", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (outputText.isNotBlank()) {
            val typeTag = if (mode == SummarySourceMode.VIDEO_TEXT) "VIDEO_SUMMARY" else "DOC_SUMMARY"
            ResultActionCard(
                title = "الملخص الذكي",
                sources = if (sourceLabel.isNotBlank()) listOf(sourceLabel) else emptyList(),
                content = outputText,
                onSave = {
                    onSaveReport("ملخص (${mode.labelAr}): ${title.ifBlank { sourceLabel.ifBlank { "محتوى" } }.take(45)}", urlInput, outputText, typeTag)
                },
                onShowMessage = onShowMessage,
                context = context,
            )
        }
    }
}

@Composable
private fun ResultActionCard(
    title: String,
    sources: List<String>,
    content: String,
    onSave: () -> Unit,
    onShowMessage: (String) -> Unit,
    context: Context,
) {
    NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold))
            if (sources.isNotEmpty()) {
                Text("المصادر الموثقة: ${sources.joinToString(" | ")}", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
            }
            Text(content, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(title, content))
                        onShowMessage("تم النسخ.")
                    },
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                    Spacer(Modifier.width(4.dp))
                    Text("نسخ", color = LammaSoftLavender)
                }
                TextButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, content)
                        }
                        context.startActivity(Intent.createChooser(intent, "مشاركة النتيجة"))
                    },
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                    Spacer(Modifier.width(4.dp))
                    Text("مشاركة", color = LammaCyanPulse)
                }
                TextButton(onClick = onSave) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaNeonPurple)
                    Spacer(Modifier.width(4.dp))
                    Text("حفظ", color = LammaNeonPurple)
                }
            }
        }
    }
}
