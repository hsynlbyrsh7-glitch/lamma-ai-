package com.example.ui.screens

import android.speech.tts.TextToSpeech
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MovieCreation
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
import com.example.data.ContentItem
import com.example.data.ContentType
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaDeepPurpleContainer
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import java.util.Locale

@Composable
fun ContentStudioScreen(
    isBusy: Boolean,
    outputText: String,
    savedItems: List<ContentItem>,
    onGenerate: (ContentType, String) -> Unit,
    onSave: (title: String, type: ContentType, body: String) -> Unit,
    onDelete: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onGenerateMultiPlatformPack: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var selectedType by remember { mutableStateOf(ContentType.SCRIPT) }
    var topicInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.forLanguageTag("ar-LY")
                ttsReady = true
            }
        }
        engine
    }
    DisposableEffect(Unit) {
        onDispose {
            tts?.stop()
            tts?.shutdown()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(32.dp))
                Column {
                    Text("استوديو صناعة المحتوى", style = MaterialTheme.typography.headlineSmall.copy(color = LammaTextPrimary))
                    Text("سيناريوهات، إعلانات، لوحات مشاهد، تعليق صوتي (TTS)، وأوصاف صور/فيديو.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                }
            }
        }

        // Honest billing disclosure for AI image/video rendering
        item {
            NeonGlassCard(borderColor = LammaWarningAmber.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = LammaWarningAmber)
                    Text(
                        text = "كتابة النصوص والسيناريوهات والـ Prompts ومعاينة التعليق الصوتي المحلي (Android TTS) تعمل مجاناً. التوليد الفعلي للصور والفيديو بالذكاء الاصطناعي (مثل Imagen/Nano Banana) يتطلب خطة Firebase Blaze المدفوعة أو API خارجي — لم يتم تفعيل أي فوترة.",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ContentType.entries) { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.labelAr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LammaDeepPurpleContainer,
                            selectedLabelColor = LammaSoftLavender,
                        ),
                    )
                }
            }
        }

        item {
            NeonGlassCard(borderColor = Color(0xFFF472B6).copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { if (it.length <= 140) titleInput = it },
                        label = { Text("عنوان العمل (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        label = { Text(selectedType.hintAr) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("content_topic_input"),
                    )
                    Button(
                        onClick = { onGenerate(selectedType, topicInput) },
                        enabled = topicInput.isNotBlank() && !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF472B6), contentColor = Color(0xFF1A0014)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("content_generate_button"),
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF1A0014))
                        else Text("توليد ${selectedType.labelAr}", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onGenerateMultiPlatformPack(topicInput) },
                        enabled = topicInput.isNotBlank() && !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("content_multi_platform_button"),
                    ) {
                        Text("توليد حزمة 6 منصات (FB/IG/TT/YT/TG/X)", color = LammaSoftLavender)
                    }
                }
            }
        }

        if (outputText.isNotBlank()) {
            item {
                NeonGlassCard(borderColor = LammaNeonPurple, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("المحتوى المولّد", style = MaterialTheme.typography.titleSmall.copy(color = LammaNeonPurple, fontWeight = FontWeight.Bold))
                        Text(outputText, style = MaterialTheme.typography.bodyMedium.copy(color = LammaTextPrimary))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSave(titleInput.ifBlank { topicInput.take(40) }, selectedType, outputText) },
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حفظ للمكتبة", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (ttsReady) tts?.speak(outputText.take(900), TextToSpeech.QUEUE_FLUSH, null, "studio_vo")
                                    else onShowMessage("محرك النطق غير جاهز بعد.")
                                },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "معاينة صوتية", tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("استماع", color = LammaSoftLavender)
                            }
                            TextButton(
                                onClick = { tts?.stop() },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("إيقاف", color = LammaTextMuted)
                            }
                        }
                    }
                }
            }
        }

        item { Text("مكتبة الاستوديو (${savedItems.size})", style = MaterialTheme.typography.titleMedium) }
        if (savedItems.isEmpty()) {
            item { Text("لا توجد أعمال محفوظة بعد.", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextMuted)) }
        } else {
            items(savedItems, key = { it.id }) { item ->
                NeonGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary))
                                Text(item.contentTypeEnum.labelAr, style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFF472B6)))
                            }
                            IconButton(onClick = {
                                if (ttsReady) tts?.speak(item.body.take(900), TextToSpeech.QUEUE_FLUSH, null, item.id)
                            }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "استماع", tint = LammaSoftLavender) }
                            IconButton(onClick = { onDelete(item.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LammaErrorNeon)
                            }
                        }
                        Text(item.body, style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}
