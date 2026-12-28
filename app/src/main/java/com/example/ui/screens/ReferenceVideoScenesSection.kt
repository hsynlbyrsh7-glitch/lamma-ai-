package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.SafeFileSharing
import com.example.data.video.DurationMode
import com.example.data.video.EditableReferenceScene
import com.example.data.video.ReferenceCameraPreset
import com.example.data.video.ReferenceExpressionPreset
import com.example.data.video.ReferenceTransitionPreset
import com.example.data.video.SmartDurationEstimate
import com.example.ui.ReferenceVideoUiState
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
internal fun ReferenceEditableSceneCard(
    index: Int,
    scene: EditableReferenceScene,
    durationEstimate: SmartDurationEstimate,
    isExpanded: Boolean,
    isGeneratingThis: Boolean,
    isAnyBusy: Boolean,
    onToggleExpand: () -> Unit,
    onEventChange: (String) -> Unit,
    onDialogueChange: (String) -> Unit,
    onCameraPreset: (ReferenceCameraPreset) -> Unit,
    onExpressionPreset: (ReferenceExpressionPreset) -> Unit,
    onDurationModeChange: (DurationMode) -> Unit,
    onDurationChange: (Float) -> Unit,
    onTransitionPreset: (ReferenceTransitionPreset) -> Unit,
    onGenerateScene: () -> Unit,
    onDeleteScene: () -> Unit,
    onExportScene: (File) -> Unit,
) {
    Surface(
        color = LammaSurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (scene.hasGeneratedVideo) 1.2.dp else 1.dp,
            color = when {
                isGeneratingThis -> LammaMagentaGlow
                scene.hasGeneratedVideo -> LammaSuccessNeon.copy(alpha = 0.7f)
                scene.lastErrorAr.isNotBlank() -> LammaErrorNeon.copy(alpha = 0.6f)
                else -> LammaSurfaceBorder.copy(alpha = 0.5f)
            },
        ),
        modifier = Modifier.fillMaxWidth().testTag("ref_scene_card_$index"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val modeShort = if (durationEstimate.mode == DurationMode.AUTO_SMART) "ذكي" else "يدوي"
                    Text(
                        "${scene.titleAr} • ${SmartDurationEstimate.formatSec(durationEstimate.selectedSeconds)} ث ($modeShort)",
                        color = LammaTextPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    val badge = when {
                        isGeneratingThis -> "جاري توليد المشهد..."
                        scene.hasGeneratedVideo -> "تم توليد MP4 فعلي (${scene.generatedResolutionLabel}) • ${scene.generatedProviderNameAr}"
                        scene.lastErrorAr.isNotBlank() -> "فشل آخر توليد"
                        else -> "لم يُولَّد بعد"
                    }
                    Text(
                        badge,
                        color = when {
                            isGeneratingThis -> LammaMagentaGlow
                            scene.hasGeneratedVideo -> LammaSuccessNeon
                            scene.lastErrorAr.isNotBlank() -> LammaErrorNeon
                            else -> LammaTextMuted
                        },
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.testTag("ref_edit_scene_$index"),
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "إعادة تعديل المشهد",
                            tint = if (isExpanded) LammaCyanPulse else LammaSoftLavender,
                        )
                    }
                    IconButton(
                        onClick = onDeleteScene,
                        enabled = !isAnyBusy,
                        modifier = Modifier.testTag("ref_delete_scene_$index"),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف المشهد", tint = LammaErrorNeon.copy(alpha = 0.85f))
                    }
                }
            }

            if (!isExpanded) {
                Text(
                    scene.userEventText.ifBlank { "(بدون وصف حدث بعد — اضغط أيقونة التعديل)" },
                    color = LammaTextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                )
                Text(
                    "الكاميرا: ${scene.cameraPreset.labelAr} • التعبير: ${scene.expressionPreset.labelAr} • الانتقال: ${scene.transitionPreset.labelAr}",
                    color = LammaSoftLavender,
                    style = MaterialTheme.typography.labelSmall,
                )
            } else {
                OutlinedTextField(
                    value = scene.userEventText,
                    onValueChange = onEventChange,
                    label = { Text("أحداث المشهد (بقلمك)") },
                    minLines = 2,
                    maxLines = 4,
                    colors = refFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("ref_scene_event_input_$index"),
                )
                OutlinedTextField(
                    value = scene.dialogueText,
                    onValueChange = onDialogueChange,
                    label = { Text("تغيير الحوار (اختياري)") },
                    minLines = 1,
                    maxLines = 3,
                    colors = refFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("ref_scene_dialogue_input_$index"),
                )

                Text("تغيير حركة الكاميرا:", color = LammaSoftLavender, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    ReferenceCameraPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = scene.cameraPreset == preset,
                            onClick = { onCameraPreset(preset) },
                            label = { Text(preset.labelAr, style = MaterialTheme.typography.labelSmall) },
                            colors = refChipColors(LammaElectricViolet),
                        )
                    }
                }

                Text("تغيير تعبيرات الشخصية:", color = LammaSoftLavender, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    ReferenceExpressionPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = scene.expressionPreset == preset,
                            onClick = { onExpressionPreset(preset) },
                            label = { Text(preset.labelAr, style = MaterialTheme.typography.labelSmall) },
                            colors = refChipColors(LammaNeonPurple),
                        )
                    }
                }

                SmartDurationControlCard(
                    estimate = durationEstimate,
                    manualSliderValue = scene.durationSec,
                    onSelectMode = onDurationModeChange,
                    onManualDurationChange = onDurationChange,
                    compact = true,
                    tagPrefix = "ref_scene_$index",
                )

                Text("تغيير الانتقالات (توجيه بصري في المشهد):", color = LammaSoftLavender, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    ReferenceTransitionPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = scene.transitionPreset == preset,
                            onClick = { onTransitionPreset(preset) },
                            label = { Text(preset.labelAr, style = MaterialTheme.typography.labelSmall) },
                            colors = refChipColors(LammaCyanPulse),
                        )
                    }
                }
            }

            if (scene.lastErrorAr.isNotBlank()) {
                Text(
                    scene.lastErrorAr,
                    color = Color(0xFFFFB5C9),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (scene.hasGeneratedVideo && File(scene.generatedVideoPath).exists()) {
                val clip = File(scene.generatedVideoPath)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.fromFile(clip))
                                setOnPreparedListener { mp -> mp.isLooping = true }
                            }
                        },
                        update = { view ->
                            if (view.tag != clip.absolutePath) {
                                view.tag = clip.absolutePath
                                view.setVideoURI(Uri.fromFile(clip))
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                OutlinedButton(
                    onClick = { onExportScene(clip) },
                    border = BorderStroke(1.dp, LammaCyanPulse.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حفظ هذا المشهد منفرداً (${SafeFileSharing.formatFileSize(clip.length())})", color = LammaCyanPulse)
                }
            }

            Button(
                onClick = onGenerateScene,
                enabled = !isAnyBusy,
                colors = ButtonDefaults.buttonColors(containerColor = if (scene.hasGeneratedVideo) LammaElectricViolet else LammaNeonPurple),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ref_gen_scene_$index"),
            ) {
                Icon(
                    if (scene.hasGeneratedVideo) Icons.Filled.Refresh else Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                val durText = SmartDurationEstimate.formatSec(durationEstimate.selectedSeconds)
                Text(
                    if (scene.hasGeneratedVideo) "إعادة توليد المشهد ($durText ث)" else "توليد المشهد ($durText ث)",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
internal fun ReferenceSequenceFooterCard(
    state: ReferenceVideoUiState,
    onGenerateAll: () -> Unit,
    onStitchScenes: () -> Unit,
    onCancel: () -> Unit,
    onExportFinal: (File) -> Unit,
    onShareFinal: (File) -> Unit,
) {
    val isBusy = state.generatingSceneId != null || state.isGeneratingSequence || state.isStitching
    val generatedCount = state.project.editableScenes.count { it.hasGeneratedVideo && File(it.generatedVideoPath).exists() }
    val finalFile = state.project.finalStitchedVideoPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }

    Surface(
        color = LammaSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "الإنتاج النهائي والمعاينة والتصدير MP4",
                color = LammaTextPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "المشاهد الجاهزة: $generatedCount / ${state.project.editableScenes.size} • ملاحظة شفافة: دمج المشاهد السريع (MediaMuxer) يستخدم قطعاً مباشراً للحفاظ على الجودة الأصلية بدون إعادة ترميز.",
                color = LammaSoftLavender,
                style = MaterialTheme.typography.labelSmall,
            )

            if (isBusy) {
                LinearProgressIndicator(
                    color = LammaMagentaGlow,
                    trackColor = LammaDeepObsidian,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                )
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, LammaErrorNeon),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = null, tint = LammaErrorNeon)
                    Spacer(Modifier.width(6.dp))
                    Text("إلغاء التوليد", color = LammaErrorNeon, fontWeight = FontWeight.Bold)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onGenerateAll,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ref_generate_all_scenes_button"),
                    ) {
                        Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("توليد الكل", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onStitchScenes,
                        enabled = generatedCount > 0,
                        border = BorderStroke(1.dp, LammaCyanPulse),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ref_stitch_scenes_button"),
                    ) {
                        Text("دمج MP4", color = LammaCyanPulse, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (state.project.stitchNoticeAr.isNotBlank()) {
                Text(
                    state.project.stitchNoticeAr,
                    color = LammaWarningAmber,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (finalFile != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.fromFile(finalFile))
                                setOnPreparedListener { mp -> mp.isLooping = true; start() }
                            }
                        },
                        update = { view ->
                            if (view.tag != finalFile.absolutePath) {
                                view.tag = finalFile.absolutePath
                                view.setVideoURI(Uri.fromFile(finalFile))
                                view.start()
                            }
                        },
                        modifier = Modifier.fillMaxSize().testTag("ref_final_video_player"),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onExportFinal(finalFile) },
                        colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ref_export_final_mp4"),
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حفظ MP4", color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { onShareFinal(finalFile) },
                        border = BorderStroke(1.dp, LammaCyanPulse),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ref_share_final_mp4"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة", color = LammaCyanPulse)
                    }
                }
            }
        }
    }
}

@Composable
internal fun refFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LammaNeonPurple,
    unfocusedBorderColor = LammaSurfaceBorder.copy(alpha = 0.45f),
    focusedTextColor = LammaTextPrimary,
    unfocusedTextColor = LammaTextPrimary,
    focusedLabelColor = LammaSoftLavender,
    unfocusedLabelColor = LammaTextMuted,
    focusedContainerColor = LammaDeepObsidian,
    unfocusedContainerColor = LammaDeepObsidian,
)

@Composable
internal fun refChipColors(activeColor: Color) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = activeColor,
    selectedLabelColor = Color.White,
    containerColor = LammaDeepObsidian,
    labelColor = LammaTextSecondary,
)
