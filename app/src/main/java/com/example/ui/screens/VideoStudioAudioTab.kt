package com.example.ui.screens

import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.data.video.ArabicMsaVoices
import com.example.data.video.ArabicVoiceGender
import com.example.ui.VideoStudioUiState
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaDeepObsidian
import com.example.ui.theme.LammaElectricViolet
import com.example.ui.theme.LammaErrorNeon
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaSurfaceBorder
import com.example.ui.theme.LammaSurfaceDark
import com.example.ui.theme.LammaSurfaceElevated
import com.example.ui.theme.LammaTextMuted
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import java.io.File
import java.util.Locale

@Composable
fun VideoStudioAudioTab(
    state: VideoStudioUiState,
    onSelectVoice: (String) -> Unit,
    onSpeechRateChange: (Int) -> Unit,
    onPitchChange: (Int) -> Unit,
    onAddScene: () -> Unit,
    onSceneTextChange: (String, String) -> Unit,
    onSceneOffsetChange: (String, Float) -> Unit,
    onRemoveScene: (String) -> Unit,
    onSynthesizeAudio: () -> Unit,
    onMergeWithVideo: () -> Unit,
) {
    var isPlayingPreview by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var selectedGenderFilter by remember { mutableStateOf<ArabicVoiceGender?>(null) }

    fun stopPreview() {
        runCatching { mediaPlayer?.stop(); mediaPlayer?.release() }
        mediaPlayer = null
        isPlayingPreview = false
    }

    DisposableEffect(state.previewAudioPath) {
        onDispose { stopPreview() }
    }

    val voices = remember(selectedGenderFilter) {
        if (selectedGenderFilter == null) ArabicMsaVoices.ALL
        else ArabicMsaVoices.ALL.filter { it.gender == selectedGenderFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("video_studio_audio_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Strict MSA Policy Badge + Cloud TTS Status
        item {
            Surface(
                color = LammaSurfaceDark,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.65f)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = LammaSuccessNeon, modifier = Modifier.size(20.dp))
                        Text(
                            "العربية الفصحى فقط (بدون عامية)",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                    }
                    Text(
                        "محرك الصوت المجاني: Edge-TTS Neural (عبر Hugging Face CPU المجاني) مع بديل احتياطي محلي (Android TTS) عند انقطاع الشبكة.",
                        style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                    )
                    val health = state.ttsHealth
                    if (health != null) {
                        Text(
                            text = if (health.ok) "حالة المحرك: متصل وجاهز مجاناً" else "حالة المحرك: ${health.messageAr}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (health.ok) LammaSuccessNeon else LammaWarningAmber
                            ),
                        )
                    }
                }
            }
        }

        // Voice Selection (Male / Female MSA)
        item {
            Surface(
                color = LammaSurfaceDark,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(20.dp))
                        Text(
                            "اختيار الصوت العربي الفصيح",
                            style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to "الكل", ArabicVoiceGender.MALE to "رجالي", ArabicVoiceGender.FEMALE to "نسائي").forEach { (g, lbl) ->
                            FilterChip(
                                selected = selectedGenderFilter == g,
                                onClick = { selectedGenderFilter = g },
                                label = { Text(lbl) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaElectricViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = LammaDeepObsidian,
                                    labelColor = LammaTextSecondary,
                                ),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        voices.forEach { voice ->
                            val isSelected = voice.id == state.selectedVoiceId
                            Surface(
                                onClick = { onSelectVoice(voice.id) },
                                color = if (isSelected) LammaSurfaceElevated else LammaDeepObsidian,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) LammaMagentaGlow else LammaSurfaceBorder.copy(alpha = 0.35f),
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("voice_chip_${voice.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            voice.displayNameAr,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = if (isSelected) Color.White else LammaSoftLavender,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                        Text(
                                            voice.styleAr,
                                            style = MaterialTheme.typography.labelSmall.copy(color = LammaTextMuted),
                                        )
                                    }
                                    Surface(
                                        color = if (voice.gender == ArabicVoiceGender.MALE) {
                                            LammaCyanPulse.copy(alpha = 0.18f)
                                        } else {
                                            LammaMagentaGlow.copy(alpha = 0.2f)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            voice.gender.labelAr,
                                            color = if (voice.gender == ArabicVoiceGender.MALE) LammaCyanPulse else LammaSoftLavender,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rate & Pitch sliders
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "سرعة النطق: ${if (state.speechRatePercent >= 0) "+" else ""}${state.speechRatePercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender),
                    )
                    Slider(
                        value = state.speechRatePercent.toFloat(),
                        onValueChange = { onSpeechRateChange(it.toInt()) },
                        valueRange = -40f..40f,
                        colors = SliderDefaults.colors(
                            thumbColor = LammaMagentaGlow,
                            activeTrackColor = LammaNeonPurple,
                            inactiveTrackColor = LammaSurfaceBorder.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.testTag("tts_rate_slider"),
                    )

                    Text(
                        "نبرة الصوت: ${if (state.pitchHz >= 0) "+" else ""}${state.pitchHz} Hz",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender),
                    )
                    Slider(
                        value = state.pitchHz.toFloat(),
                        onValueChange = { onPitchChange(it.toInt()) },
                        valueRange = -15f..15f,
                        colors = SliderDefaults.colors(
                            thumbColor = LammaCyanPulse,
                            activeTrackColor = LammaCyanPulse,
                            inactiveTrackColor = LammaSurfaceBorder.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.testTag("tts_pitch_slider"),
                    )
                }
            }
        }

        // Multi-scene Script Editor for Scene Synchronization
        item {
            Surface(
                color = LammaSurfaceDark,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = LammaNeonPurple, modifier = Modifier.size(20.dp))
                            Text(
                                "نصوص المشاهد والمزامنة",
                                style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                            )
                        }
                        OutlinedButton(
                            onClick = onAddScene,
                            border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("add_audio_scene_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مشهد", color = LammaSoftLavender)
                        }
                    }

                    state.scenes.forEachIndexed { idx, scene ->
                        Surface(
                            color = LammaDeepObsidian,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "${scene.titleAr.ifBlank { "المشهد ${idx + 1}" }} • يبدأ عند ${String.format(Locale.US, "%.1f", scene.startOffsetSec)} ث",
                                        style = MaterialTheme.typography.labelLarge.copy(color = LammaSoftLavender),
                                    )
                                    if (state.scenes.size > 1) {
                                        IconButton(onClick = { onRemoveScene(scene.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف المشهد", tint = LammaErrorNeon)
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = scene.text,
                                    onValueChange = { onSceneTextChange(scene.id, it) },
                                    placeholder = { Text("اكتب التعليق باللغة العربية الفصحى فقط...") },
                                    minLines = 2,
                                    maxLines = 4,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = LammaNeonPurple,
                                        unfocusedBorderColor = LammaSurfaceBorder.copy(alpha = 0.45f),
                                        focusedTextColor = LammaTextPrimary,
                                        unfocusedTextColor = LammaTextPrimary,
                                        focusedContainerColor = LammaSurfaceDark,
                                        unfocusedContainerColor = LammaSurfaceDark,
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("scene_text_input_$idx"),
                                )
                                Slider(
                                    value = scene.startOffsetSec,
                                    onValueChange = { onSceneOffsetChange(scene.id, it) },
                                    valueRange = 0f..15f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = LammaNeonPurple,
                                        activeTrackColor = LammaElectricViolet,
                                        inactiveTrackColor = LammaSurfaceBorder.copy(alpha = 0.35f),
                                    ),
                                )
                            }
                        }
                    }

                    // Synthesize Audio Button
                    Button(
                        onClick = onSynthesizeAudio,
                        enabled = !state.isGeneratingAudio && !state.isMuxing,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("synthesize_arabic_tts_button"),
                    ) {
                        if (state.isGeneratingAudio) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(state.audioStatusText.ifBlank { "جاري توليد الصوت..." }, color = Color.White)
                        } else {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("توليد التعليق الصوتي الفصيح", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Audio Preview & AAC MP4 Muxing Card
        if (state.previewAudioPath.isNotBlank() && File(state.previewAudioPath).exists()) {
            item {
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.2.dp, LammaSuccessNeon.copy(alpha = 0.6f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = LammaSuccessNeon)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "الصوت الفصيح جاهز للمعاينة والدمج",
                                    style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    buildString {
                                        append(state.lastAudioEngineLabel.ifBlank { "Edge-TTS Neural" })
                                        if (state.previewAudioDurationMs > 0L) {
                                            append(" • ")
                                            append(String.format(Locale.US, "%.1f ث", state.previewAudioDurationMs / 1000f))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaTextSecondary),
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    if (isPlayingPreview) {
                                        stopPreview()
                                    } else {
                                        runCatching {
                                            val mp = MediaPlayer().apply {
                                                setDataSource(state.previewAudioPath)
                                                prepare()
                                                setOnCompletionListener {
                                                    isPlayingPreview = false
                                                    runCatching { release() }
                                                    mediaPlayer = null
                                                }
                                                start()
                                            }
                                            mediaPlayer = mp
                                            isPlayingPreview = true
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, LammaCyanPulse),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("preview_audio_button"),
                            ) {
                                Icon(
                                    if (isPlayingPreview) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlayingPreview) "إيقاف المعاينة" else "معاينة الصوت",
                                    tint = LammaCyanPulse,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlayingPreview) "إيقاف" else "معاينة", color = LammaCyanPulse)
                            }

                            Button(
                                onClick = onMergeWithVideo,
                                enabled = !state.isMuxing && state.rawVideoPath.isNotBlank() && File(state.rawVideoPath).exists(),
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                                modifier = Modifier.weight(1.2f).height(48.dp).testTag("merge_audio_video_button"),
                            ) {
                                if (state.isMuxing) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Filled.MergeType, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("دمج مع الفيديو (AAC)", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (state.rawVideoPath.isBlank()) {
                            Text(
                                "ملاحظة: ولّد فيديو من تبويب (توليد الفيديو) لتفعيل زر الدمج.",
                                style = MaterialTheme.typography.labelSmall.copy(color = LammaWarningAmber),
                            )
                        }
                    }
                }
            }
        }
    }
}
