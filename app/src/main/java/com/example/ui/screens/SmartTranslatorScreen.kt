package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.runtime.DisposableEffect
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
import com.example.data.ToolsUsageTracker
import com.example.data.TranslationLanguage
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary

@Composable
fun SmartTranslatorScreen(
    isBusy: Boolean,
    translatedOutput: String,
    onBack: () -> Unit,
    onTranslate: (text: String, source: TranslationLanguage, target: TranslationLanguage, contextHint: String) -> Unit,
    onSaveTranslation: (title: String, content: String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var sourceLang by remember { mutableStateOf(TranslationLanguage.ARABIC_LIBYAN) }
    var targetLang by remember { mutableStateOf(TranslationLanguage.ENGLISH) }
    var inputText by remember { mutableStateOf("") }
    var contextHint by remember { mutableStateOf("") }
    var loadedFileName by remember { mutableStateOf("") }
    var ttsReady by remember { mutableStateOf(false) }

    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
        instance
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            DocumentTextReader.readFromUri(context, uri).fold(
                onSuccess = { doc ->
                    inputText = doc.text
                    loadedFileName = doc.displayName
                    onShowMessage(
                        if (doc.truncated) "تم تحميل «${doc.displayName}» (تم اختصار الجزء الأول بأمان)."
                        else "تم تحميل «${doc.displayName}» بنجاح."
                    )
                },
                onFailure = { err ->
                    onShowMessage(err.localizedMessage ?: "تعذر قراءة الملف.")
                },
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("translator_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                }
                Icon(Icons.Filled.Translate, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("المترجم الذكي", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("فصحى • ليبي • إنجليزي ولغات عالمية مع حفظ السياق والنطق المحلي", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        // Language Selection Row
        item {
            NeonGlassCard(borderColor = LammaCyanPulse.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("من: ${sourceLang.labelAr}", style = MaterialTheme.typography.labelLarge.copy(color = LammaSoftLavender, fontWeight = FontWeight.Bold))
                        IconButton(
                            onClick = {
                                val old = sourceLang
                                sourceLang = targetLang
                                targetLang = old
                            },
                            modifier = Modifier.testTag("translator_swap_button"),
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = "تبديل اللغتين", tint = LammaCyanPulse)
                        }
                        Text("إلى: ${targetLang.labelAr}", style = MaterialTheme.typography.labelLarge.copy(color = LammaCyanPulse, fontWeight = FontWeight.Bold))
                    }
                    Text("اختر لغة المصدر:", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TranslationLanguage.entries) { lang ->
                            FilterChip(
                                selected = sourceLang == lang,
                                onClick = { sourceLang = lang },
                                label = { Text(lang.labelAr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaDeepPurpleContainer,
                                    selectedLabelColor = LammaSoftLavender,
                                ),
                            )
                        }
                    }
                    Text("اختر اللغة الهدف:", style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TranslationLanguage.entries) { lang ->
                            FilterChip(
                                selected = targetLang == lang,
                                onClick = { targetLang = lang },
                                label = { Text(lang.labelAr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaCyanPulse.copy(alpha = 0.25f),
                                    selectedLabelColor = LammaCyanPulse,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Input Card
        item {
            NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = {
                            Text(if (loadedFileName.isNotBlank()) "نص المستند ($loadedFileName)" else "اكتب النص المطلوب ترجمته")
                        },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("translator_input"),
                    )
                    OutlinedTextField(
                        value = contextHint,
                        onValueChange = { contextHint = it },
                        label = { Text("السياق أو النبرة (رسمي / تسويقي / تقني / يومي) — اختياري") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { documentPicker.launch(DocumentTextReader.PICKER_MIME_TYPES) },
                            modifier = Modifier.height(48.dp).testTag("translator_load_doc"),
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تحميل ملف", color = LammaSoftLavender)
                        }
                        Button(
                            onClick = { onTranslate(inputText, sourceLang, targetLang, contextHint) },
                            enabled = !isBusy && inputText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("translator_run_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF04131E))
                                Spacer(Modifier.width(8.dp))
                                Text("جاري الترجمة...", fontWeight = FontWeight.Bold)
                            } else {
                                Text("ترجم الآن", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (translatedOutput.isNotBlank()) {
            item {
                NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("الترجمة (${targetLang.labelAr})", style = MaterialTheme.typography.titleSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold))
                        Text(translatedOutput, style = MaterialTheme.typography.bodyLarge.copy(color = LammaTextPrimary))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    if (!ttsReady) {
                                        onShowMessage("محرك النطق المحلي (TTS) غير جاهز بعد.")
                                        return@OutlinedButton
                                    }
                                    val started = System.currentTimeMillis()
                                    tts.language = targetLang.toTtsLocale()
                                    val res = tts.speak(translatedOutput, TextToSpeech.QUEUE_FLUSH, null, "lamma_translate_tts")
                                    if (res == TextToSpeech.SUCCESS) {
                                        ToolsUsageTracker.recordSuccess(ToolsUsageTracker.PROVIDER_TTS_LOCAL, System.currentTimeMillis() - started)
                                    } else {
                                        ToolsUsageTracker.recordFailure(ToolsUsageTracker.PROVIDER_TTS_LOCAL, System.currentTimeMillis() - started, "فشل تشغيل TTS")
                                        onShowMessage("تعذر نطق اللغة المختارة على الجهاز.")
                                    }
                                },
                                modifier = Modifier.height(48.dp).testTag("translator_tts_play"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "نطق الترجمة", tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("استمع", color = LammaCyanPulse)
                            }
                            IconButton(
                                onClick = { runCatching { tts.stop() } },
                                modifier = Modifier.testTag("translator_tts_stop"),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "إيقاف الصوت", tint = LammaSoftLavender)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("translation", translatedOutput))
                                    onShowMessage("تم نسخ الترجمة.")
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
                                        putExtra(Intent.EXTRA_TEXT, translatedOutput)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "مشاركة الترجمة"))
                                },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", color = LammaCyanPulse)
                            }
                            TextButton(
                                onClick = {
                                    onSaveTranslation("ترجمة (${sourceLang.labelAr} -> ${targetLang.labelAr})", translatedOutput)
                                },
                                modifier = Modifier.testTag("translator_save_button"),
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaNeonPurple)
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ", color = LammaNeonPurple)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}
