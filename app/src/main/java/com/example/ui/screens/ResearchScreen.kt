package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ResearchItem
import com.example.data.UrlFetcher
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import com.example.ui.components.LammaGradientCtaButton
import com.example.ui.components.LammaScreenTopBar
import com.example.ui.components.LammaSegmentedToggle
import com.example.data.SearchScope
import com.example.data.SummarySourceMode
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaWarningAmber

@Composable
fun ResearchScreen(
    isBusy: Boolean,
    latestOutput: String?,
    latestUrl: String,
    savedItems: List<ResearchItem>,
    onFetchAndSummarize: (url: String, question: String) -> Unit,
    onAnalyzeImage: (Bitmap, String) -> Unit,
    onCompare: (String, String) -> Unit,
    onSaveResult: (sourceType: String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    // Phase 2 extensions (with safe defaults)
    isSearchBusy: Boolean = false,
    searchOutput: String = "",
    searchSources: List<String> = emptyList(),
    onRunUniversalSearch: (query: String, urlsRaw: String, scope: SearchScope) -> Unit = { _, _, _ -> },
    onScheduleSearchFollowUp: (title: String, url: String, delayMinutes: Long) -> Unit = { _, _, _ -> },
    isSummaryBusy: Boolean = false,
    summaryOutput: String = "",
    summarySourceLabel: String = "",
    onRunSmartSummary: (mode: SummarySourceMode, title: String, url: String, rawText: String, question: String) -> Unit = { _, _, _, _, _ -> },
    onSaveCustomResearch: (title: String, url: String, content: String, sourceType: String) -> Unit = { _, _, _, _ -> },
) {
    val context = LocalContext.current
    var activeMode by remember { mutableIntStateOf(0) } // 0=البحث الموحد, 1=التلخيص الذكي, 2=روابط/صور/مقارنة
    var urlInput by remember { mutableStateOf("") }
    var questionInput by remember { mutableStateOf("") }
    var compareA by remember { mutableStateOf("") }
    var compareB by remember { mutableStateOf("") }
    var lastSourceType by remember { mutableStateOf("URL_SUMMARY") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = runCatching {
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, _, _ ->
                        d.isMutableRequired = false
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                val ratio = 1024f / maxOf(raw.width, raw.height).coerceAtLeast(1)
                if (ratio < 1f) Bitmap.createScaledBitmap(raw, (raw.width * ratio).toInt(), (raw.height * ratio).toInt(), true) else raw
            }.getOrNull()
            if (bmp != null) {
                lastSourceType = "IMAGE_ANALYSIS"
                onAnalyzeImage(bmp, questionInput)
            } else {
                onShowMessage("تعذر قراءة الصورة.")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            LammaScreenTopBar(
                title = "البحث الشامل",
                subtitle = "ابحث في الإنترنت عن أي شيء",
                trailingIcon = Icons.Filled.Public,
            )
        }

        // Exact Reference Segmented Pill Toggle (ويب | صور | فيديوهات mapped cleanly to existing real search/summary modes)
        item {
            LammaSegmentedToggle(
                options = listOf("ويب", "التلخيص", "روابط وصور"),
                selectedIndex = activeMode,
                onSelect = { activeMode = it },
            )
        }

        if (activeMode == 0) {
            item {
                UniversalSearchPanel(
                    isBusy = isSearchBusy,
                    outputText = searchOutput,
                    verifiedSources = searchSources,
                    onRunSearch = onRunUniversalSearch,
                    onScheduleFollowUp = onScheduleSearchFollowUp,
                    onSaveReport = onSaveCustomResearch,
                    onShowMessage = onShowMessage,
                )
            }
        } else if (activeMode == 1) {
            item {
                SmartSummaryPanel(
                    isBusy = isSummaryBusy,
                    outputText = summaryOutput,
                    sourceLabel = summarySourceLabel,
                    onRunSummary = onRunSmartSummary,
                    onSaveReport = onSaveCustomResearch,
                    onShowMessage = onShowMessage,
                )
            }
        }

        if (activeMode == 2) {
        // Honest API limitation banner
        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber)
                    Text(
                        text = "قراءة الروابط (HTTP/HTTPS) وتلخيصها وتحليل الصور تعمل فعلياً. البحث الحي على الويب والبحث العكسي بالصور يحتاجان مفتاح API خارجي (مثل Google Custom Search) لم يُفعّل بعد — لا نعرض نتائج وهمية.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }

        // URL Reader & Summarizer
        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تلخيص صفحة ويب فعلية", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold))
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("الرابط (مثال: https://example.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("research_url_input"),
                    )
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        label = { Text("سؤال اختياري للتركيز عليه") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                lastSourceType = "URL_SUMMARY"
                                onFetchAndSummarize(urlInput, questionInput)
                            },
                            enabled = urlInput.isNotBlank() && !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("research_fetch_button"),
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF04131E))
                            else Text("قراءة وتلخيص", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val valid = UrlFetcher.normalizeAndValidateUrl(urlInput)
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(valid)))
                                }.onFailure { onShowMessage("الرابط غير صالح.") }
                            },
                            enabled = urlInput.isNotBlank(),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = "فتح الرابط", tint = LammaCyanPulse)
                        }
                    }
                    OutlinedButton(
                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("research_image_button"),
                    ) {
                        Icon(Icons.Filled.ImageSearch, contentDescription = null, tint = LammaSoftLavender)
                        Spacer(Modifier.width(6.dp))
                        Text("تحليل صورة بالذكاء الاصطناعي", color = LammaSoftLavender)
                    }
                }
            }
        }

        // Comparison tool
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = LammaNeonPurple)
                        Text("مقارنة مصدرين أو نصّين", style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                    }
                    OutlinedTextField(value = compareA, onValueChange = { compareA = it }, label = { Text("المعلومة / النص الأول") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = compareB, onValueChange = { compareB = it }, label = { Text("المعلومة / النص الثاني") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            lastSourceType = "COMPARISON"
                            onCompare(compareA, compareB)
                        },
                        enabled = compareA.isNotBlank() && compareB.isNotBlank() && !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("مقارنة الآن", fontWeight = FontWeight.Bold) }
                }
            }
        }

        // Latest Output
        if (!latestOutput.isNullOrBlank()) {
            item {
                NeonGlassCard(borderColor = LammaCyanPulse, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("نتيجة التحليل", style = MaterialTheme.typography.titleSmall.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                        if (latestUrl.isNotBlank()) {
                            Text(latestUrl, style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender))
                        }
                        Text(latestOutput, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary))
                        TextButton(onClick = { onSaveResult(lastSourceType) }) {
                            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, tint = LammaNeonPurple)
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ في سجل البحث", color = LammaNeonPurple, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }

        // Saved research items
        item { Text("الأبحاث المحفوظة (${savedItems.size})", style = MaterialTheme.typography.titleMedium) }
        if (savedItems.isEmpty()) {
            item { Text("لا توجد أبحاث محفوظة بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(savedItems, key = { it.id }) { item ->
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                                if (item.url.isNotBlank()) Text(item.url, style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                            }
                            IconButton(onClick = { onDeleteItem(item.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LammaErrorNeon)
                            }
                        }
                        Text(item.summary, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
