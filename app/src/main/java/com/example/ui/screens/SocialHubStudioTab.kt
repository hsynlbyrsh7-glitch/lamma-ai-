package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SocialDesignPalette
import com.example.data.SocialStudioFormat
import com.example.data.SocialStudioSpec
import com.example.ui.SocialHubUiState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.components.LammaGradientCtaButton
import com.example.ui.components.LammaQuickSquareAction
import com.example.ui.components.LammaScreenTopBar
import com.example.ui.components.LammaSegmentedToggle
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.LammaCyanPulse
import com.example.ui.theme.LammaMagentaGlow
import com.example.ui.theme.LammaNeonPurple
import com.example.ui.theme.LammaSoftLavender
import com.example.ui.theme.LammaSuccessNeon
import com.example.ui.theme.LammaTextPrimary
import com.example.ui.theme.LammaTextSecondary
import com.example.ui.theme.LammaWarningAmber
import kotlinx.coroutines.launch

@Composable
internal fun SocialHubStudioSection(
    state: SocialHubUiState,
    onUpdateSpec: ((SocialStudioSpec) -> SocialStudioSpec) -> Unit,
    onGeneratePoster: () -> Unit,
    onGenerateVideo: () -> Unit,
    onExportFile: suspend (sourcePath: String, targetUri: Uri) -> Boolean,
    onSendToApproval: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spec = state.studioSpec

    val productPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onUpdateSpec { it.copy(productImageUri = uri.toString()) }
            onToast("تم اختيار صورة المنتج.")
        }
    }
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onUpdateSpec { it.copy(logoImageUri = uri.toString()) }
            onToast("تم اختيار الشعار (Logo).")
        }
    }
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onUpdateSpec { it.copy(musicAudioUri = uri.toString()) }
            onToast("تم اختيار ملف الصوت/الموسيقى (M4A/AAC للدمج داخل MP4).")
        }
    }
    val exportPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        if (uri != null && state.studioPosterPath.isNotBlank()) {
            scope.launch {
                val ok = onExportFile(state.studioPosterPath, uri)
                onToast(if (ok) "تم تصدير الصورة PNG بنجاح!" else "تعذر تصدير الصورة.")
            }
        }
    }
    val exportMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4"),
    ) { uri ->
        if (uri != null && state.studioVideoPath.isNotBlank()) {
            scope.launch {
                val ok = onExportFile(state.studioVideoPath, uri)
                onToast(if (ok) "تم تصدير الفيديو MP4 بنجاح!" else "تعذر تصدير الفيديو.")
            }
        }
    }

    var studioViewMode by remember { mutableIntStateOf(0) } // 0=صور, 1=فيديو, 2=قوالب جاهزة
    val isVideoMode = studioViewMode == 1

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Exact Reference Screen 3 (Design Studio) & Screen 4 (Video Studio) Header & Quick Actions
        LammaScreenTopBar(
            title = if (isVideoMode) "إنشاء الفيديو" else "استوديو التصميم",
            subtitle = if (isVideoMode) "أنتج فيديو احترافي بكل سهولة" else "صمم إعلاناتك ومنشوراتك باحترافية",
            trailingIcon = if (isVideoMode) Icons.Filled.MovieCreation else Icons.Filled.Palette,
        )

        LammaSegmentedToggle(
            options = listOf("صور", "فيديو", "قوالب جاهزة"),
            selectedIndex = studioViewMode,
            onSelect = { studioViewMode = it },
        )

        // Glowing Preview Showcase Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF280B4D), Color(0xFF0E031E), Color(0xFF1A0733))
                    )
                )
                .border(1.4.dp, LammaNeonPurple.copy(alpha = 0.85f), RoundedCornerShape(22.dp))
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isVideoMode && state.studioVideoPath.isNotBlank()) {
                LocalVideoPlayerPreview(state.studioVideoPath, state.studioAudioNoteAr)
            } else if (!isVideoMode && state.studioPosterPath.isNotBlank()) {
                LocalPosterPreview(state.studioPosterPath)
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isVideoMode) Icons.Filled.MovieCreation else Icons.Filled.Image,
                        contentDescription = null,
                        tint = LammaMagentaGlow,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = if (isVideoMode) "جاهز لإنتاج الفيديو الفعلي (MP4)" else spec.headline.ifBlank { "معاينة تصميمك" },
                        style = MaterialTheme.typography.titleMedium.copy(color = Color.White, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${spec.format.labelAr} • ${spec.format.widthPx}×${spec.format.heightPx} px",
                        style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                    )
                }
            }
        }

        // Exact Reference 3 Square Quick-Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isVideoMode) {
                LammaQuickSquareAction(
                    label = "موسيقى",
                    icon = Icons.Filled.MusicNote,
                    active = spec.musicAudioUri.isNotBlank(),
                    onClick = { audioPicker.launch("audio/*") },
                    modifier = Modifier.weight(1f),
                )
                LammaQuickSquareAction(
                    label = "إضافة نص",
                    icon = Icons.Filled.TextFields,
                    active = spec.scene1Text.isNotBlank(),
                    onClick = { onToast("عدّل نصوص المشاهد بالأسفل لإضافتها للفيديو.") },
                    modifier = Modifier.weight(1f),
                )
                LammaQuickSquareAction(
                    label = "إضافة صوت",
                    icon = Icons.Filled.Mic,
                    active = spec.includeVoiceoverTts,
                    onClick = { onUpdateSpec { it.copy(includeVoiceoverTts = !it.includeVoiceoverTts) } },
                    modifier = Modifier.weight(1f),
                )
            } else {
                LammaQuickSquareAction(
                    label = "تعديل الألوان",
                    icon = Icons.Filled.ColorLens,
                    onClick = {
                        val palettes = SocialDesignPalette.entries
                        val nextIdx = (palettes.indexOf(spec.palette) + 1) % palettes.size
                        onUpdateSpec { it.copy(palette = palettes[nextIdx]) }
                    },
                    modifier = Modifier.weight(1f),
                )
                LammaQuickSquareAction(
                    label = "إضافة شعار",
                    icon = Icons.Filled.WorkspacePremium,
                    active = spec.logoImageUri.isNotBlank(),
                    onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f),
                )
                LammaQuickSquareAction(
                    label = "إضافة نص",
                    icon = Icons.Filled.TextFields,
                    active = spec.headline.isNotBlank(),
                    onClick = { onToast("عدّل العنوان والوصف بالأسفل.") },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Exact Reference Full-Width Glowing Gradient Save / Export CTA
        LammaGradientCtaButton(
            text = if (isVideoMode) {
                if (state.studioVideoPath.isNotBlank()) "تصدير الفيديو" else "إنتاج الفيديو MP4"
            } else {
                if (state.studioPosterPath.isNotBlank()) "حفظ التصميم" else "إنتاج التصميم PNG"
            },
            icon = Icons.Filled.Download,
            enabled = !state.isRenderingStudio,
            onClick = {
                if (isVideoMode) {
                    if (state.studioVideoPath.isNotBlank()) {
                        exportMp4Launcher.launch("lamma_ad_${spec.format.platform.name.lowercase()}.mp4")
                    } else onGenerateVideo()
                } else {
                    if (state.studioPosterPath.isNotBlank()) {
                        exportPngLauncher.launch("lamma_ad_${spec.format.platform.name.lowercase()}.png")
                    } else onGeneratePoster()
                }
            },
            modifier = Modifier.testTag(if (isVideoMode) "studio_primary_video_cta" else "studio_primary_design_cta"),
        )

        NeonGlassCard(borderColor = LammaNeonPurple.copy(alpha = 0.55f), cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "إعدادات التصميم والفيديو الكاملة (PNG & MP4)",
                    style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                )
                Text(
                    "تنتج الأداة صوراً ومقاطع فيديو حقيقية محلياً على جهازك بمقاسات كل منصة، مع دعم الشعار وصورة المنتج والنصوص العربية والتعليق الصوتي TTS — بدون أذونات تخزين واسعة.",
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                )

                Text("قالب المنصة والمقاس:", style = MaterialTheme.typography.labelLarge.copy(color = LammaSoftLavender))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SocialStudioFormat.entries) { fmt ->
                        FilterChip(
                            selected = spec.format == fmt,
                            onClick = { onUpdateSpec { it.copy(format = fmt) } },
                            label = { Text(fmt.labelAr) },
                        )
                    }
                }
                Text(
                    "المقاس المختار: ${spec.format.widthPx}×${spec.format.heightPx} px (${spec.format.aspectLabel})",
                    style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                )

                Text("لوحة الألوان:", style = MaterialTheme.typography.labelLarge.copy(color = LammaSoftLavender))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SocialDesignPalette.entries) { pal ->
                        FilterChip(
                            selected = spec.palette == pal,
                            onClick = { onUpdateSpec { it.copy(palette = pal) } },
                            label = { Text(pal.labelAr) },
                        )
                    }
                }

                OutlinedTextField(
                    value = spec.headline,
                    onValueChange = { v -> onUpdateSpec { it.copy(headline = v.take(48)) } },
                    label = { Text("العنوان الرئيسي على التصميم") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_headline_input"),
                )
                OutlinedTextField(
                    value = spec.subtitle,
                    onValueChange = { v -> onUpdateSpec { it.copy(subtitle = v.take(80)) } },
                    label = { Text("الوصف الفرعي") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = spec.priceBadge,
                        onValueChange = { v -> onUpdateSpec { it.copy(priceBadge = v.take(24)) } },
                        label = { Text("شارة السعر/الخصم") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = spec.ctaText,
                        onValueChange = { v -> onUpdateSpec { it.copy(ctaText = v.take(24)) } },
                        label = { Text("زر CTA") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = spec.brandName,
                    onValueChange = { v -> onUpdateSpec { it.copy(brandName = v.take(20)) } },
                    label = { Text("اسم العلامة / المتجر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Pickers: product image, logo, optional audio
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { productPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_pick_product"),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                        Spacer(Modifier.width(4.dp))
                        Text(if (spec.productImageUri.isBlank()) "صورة المنتج" else "تغيير الصورة", color = LammaCyanPulse, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_pick_logo"),
                    ) {
                        Text(if (spec.logoImageUri.isBlank()) "إضافة شعار" else "تغيير الشعار", color = LammaSoftLavender, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { audioPicker.launch("audio/*") },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("studio_pick_audio"),
                ) {
                    Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaWarningAmber)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (spec.musicAudioUri.isBlank()) "إضافة موسيقى/صوت مسموح (M4A/AAC اختياري)"
                        else "تم إرفاق ملف صوت — اضغط للتغيير",
                        color = LammaWarningAmber,
                        maxLines = 1,
                    )
                }

                // Video scenes + TTS + duration
                OutlinedTextField(
                    value = spec.scene1Text,
                    onValueChange = { v -> onUpdateSpec { it.copy(scene1Text = v.take(48)) } },
                    label = { Text("نص المشهد 1 (البداية الجاذبة)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = spec.scene2Text,
                    onValueChange = { v -> onUpdateSpec { it.copy(scene2Text = v.take(48)) } },
                    label = { Text("نص المشهد 2 (الميزة / العرض)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = spec.scene3Text,
                    onValueChange = { v -> onUpdateSpec { it.copy(scene3Text = v.take(48)) } },
                    label = { Text("نص المشهد 3 (الدعوة للإجراء)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = spec.voiceoverScript,
                    onValueChange = { v -> onUpdateSpec { it.copy(voiceoverScript = v.take(360)) } },
                    label = { Text("نص التعليق الصوتي (TTS العربي عند عدم إرفاق صوت)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("توليد تعليق صوتي عربي تلقائياً (TTS)", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextPrimary))
                    Switch(
                        checked = spec.includeVoiceoverTts,
                        onCheckedChange = { checked -> onUpdateSpec { it.copy(includeVoiceoverTts = checked) } },
                    )
                }
                Column {
                    Text("مدة الفيديو: ${spec.durationSeconds} ثانية", style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender))
                    Slider(
                        value = spec.durationSeconds.toFloat(),
                        onValueChange = { v -> onUpdateSpec { it.copy(durationSeconds = v.toInt().coerceIn(3, 15)) } },
                        valueRange = 3f..15f,
                        steps = 11,
                    )
                }

                if (state.isRenderingStudio) {
                    LinearProgressIndicator(
                        progress = { (state.studioRenderProgressPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = LammaSuccessNeon,
                    )
                    Text("${state.statusNoteAr} (${state.studioRenderProgressPct}%)", style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse))
                } else if (state.statusNoteAr.isNotBlank()) {
                    Text(state.statusNoteAr, style = MaterialTheme.typography.labelSmall.copy(color = LammaSuccessNeon))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onGeneratePoster,
                        enabled = !state.isRenderingStudio,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple, contentColor = Color(0xFF140024)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_generate_poster"),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إنتاج صورة PNG", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onGenerateVideo,
                        enabled = !state.isRenderingStudio,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaCyanPulse, contentColor = Color(0xFF04131E)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("studio_generate_video"),
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إنتاج فيديو MP4", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Real Preview + Export + Send to Approval Queue
        if (state.studioPosterPath.isNotBlank() || state.studioVideoPath.isNotBlank()) {
            NeonGlassCard(borderColor = LammaSuccessNeon.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("المعاينة الفعلية والتصدير", style = MaterialTheme.typography.titleSmall.copy(color = LammaSuccessNeon, fontWeight = FontWeight.Bold))
                    if (state.studioVideoPath.isNotBlank()) {
                        LocalVideoPlayerPreview(state.studioVideoPath, state.studioAudioNoteAr)
                    }
                    if (state.studioPosterPath.isNotBlank()) {
                        LocalPosterPreview(state.studioPosterPath)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.studioPosterPath.isNotBlank()) {
                            OutlinedButton(
                                onClick = { exportPngLauncher.launch("lamma_ad_${spec.format.platform.name.lowercase()}.png") },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("studio_export_png"),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaSoftLavender)
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير PNG", color = LammaSoftLavender)
                            }
                        }
                        if (state.studioVideoPath.isNotBlank()) {
                            OutlinedButton(
                                onClick = { exportMp4Launcher.launch("lamma_ad_${spec.format.platform.name.lowercase()}.mp4") },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("studio_export_mp4"),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = LammaCyanPulse)
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير MP4", color = LammaCyanPulse)
                            }
                        }
                    }
                    Button(
                        onClick = onSendToApproval,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaSuccessNeon, contentColor = Color(0xFF041C14)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("studio_send_approval"),
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إرسال لقائمة الموافقة والنشر", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.socialHubStudioItems(
    state: SocialHubUiState,
    onUpdateSpec: ((SocialStudioSpec) -> SocialStudioSpec) -> Unit,
    onGeneratePoster: () -> Unit,
    onGenerateVideo: () -> Unit,
    onExportFile: suspend (sourcePath: String, targetUri: Uri) -> Boolean,
    onSendToApproval: () -> Unit,
    onToast: (String) -> Unit,
) {
    item(key = "studio_root") {
        SocialHubStudioSection(
            state = state,
            onUpdateSpec = onUpdateSpec,
            onGeneratePoster = onGeneratePoster,
            onGenerateVideo = onGenerateVideo,
            onExportFile = onExportFile,
            onSendToApproval = onSendToApproval,
            onToast = onToast,
        )
    }
}
