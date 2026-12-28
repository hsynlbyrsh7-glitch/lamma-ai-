package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SafeFileSharing
import com.example.data.video.ReferenceAnalysisReport
import com.example.ui.ReferenceVideoViewModel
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
import com.example.ui.theme.LammaVoidBlack
import com.example.ui.theme.LammaWarningAmber
import java.io.File
import java.util.Locale

@Composable
fun VideoStudioReferenceTab(
    refVm: ReferenceVideoViewModel,
    preferredProviderId: String,
    onBack: () -> Unit,
    onExportFile: (File) -> Unit,
    onShareFile: (File) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by refVm.uiState.collectAsStateWithLifecycle()
    val project = state.project

    BackHandler { onBack() }

    LaunchedEffect(preferredProviderId) {
        refVm.hydrate(context, preferredProviderId)
    }

    LaunchedEffect(state.noticeAr) {
        state.noticeAr?.let { msg ->
            onShowMessage(msg)
            refVm.clearNotice()
        }
    }

    // Play-Policy compliant zero-permission Android Photo Picker for MP4/MOV
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) refVm.importLocalVideo(context, uri)
    }

    // SAF OpenDocument fallback so MOV/MP4 files in Downloads/Files are always reachable
    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) refVm.importLocalVideo(context, uri)
    }

    val isAnyBusy = state.isImportingSource || state.isAnalyzing ||
        state.generatingSceneId != null || state.isGeneratingSequence || state.isStitching

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF100422), LammaVoidBlack))),
    ) {
        // Header
        Surface(
            color = LammaDeepObsidian.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ref_video_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع للاستوديو", tint = LammaSoftLavender)
                    }
                    Column {
                        Text(
                            "تحليل فيديو مرجعي",
                            style = MaterialTheme.typography.titleMedium.copy(color = LammaTextPrimary, fontWeight = FontWeight.ExtraBold),
                        )
                        Text(
                            "AI Reference Video Editing • تحليل حقيقي + سيناريو بقلمك",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                        )
                    }
                }
                IconButton(
                    onClick = { refVm.resetSession(context) },
                    enabled = !isAnyBusy,
                    modifier = Modifier.testTag("ref_reset_session_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "جلسة جديدة", tint = LammaSoftLavender)
                }
            }
        }

        if (!state.errorAr.isNullOrBlank()) {
            Surface(
                color = LammaErrorNeon.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, LammaErrorNeon.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).testTag("ref_error_banner"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        state.errorAr.orEmpty(),
                        color = Color(0xFFFFB5C9),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = refVm::clearError) {
                        Icon(Icons.Filled.Cancel, contentDescription = "إغلاق التنبيه", tint = LammaErrorNeon)
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("ref_editor_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Source Picker (TikTok/Facebook Link + Device MP4/MOV Upload)
            item {
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.6f)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.VideoLibrary, contentDescription = null, tint = LammaMagentaGlow)
                            Text(
                                "1) الفيديو المرجعي (رابط أو رفع من الهاتف)",
                                color = LammaTextPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        OutlinedTextField(
                            value = state.socialUrlInput,
                            onValueChange = refVm::updateSocialUrl,
                            label = { Text("رابط فيديو من TikTok أو Facebook (اختياري)") },
                            placeholder = { Text("https://www.tiktok.com/... أو https://www.facebook.com/...") },
                            singleLine = true,
                            colors = refFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("ref_social_url_input"),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { refVm.checkSocialLink(context) },
                                enabled = !isAnyBusy,
                                border = BorderStroke(1.dp, LammaCyanPulse),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ref_check_link_button"),
                            ) {
                                Icon(Icons.Filled.Link, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("فحص الرابط", color = LammaCyanPulse)
                            }
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                enabled = !isAnyBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ref_pick_video_button"),
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("رفع فيديو", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = { openDocLauncher.launch(arrayOf("video/mp4", "video/quicktime", "video/*")) },
                            enabled = !isAnyBusy,
                            border = BorderStroke(1.dp, LammaSoftLavender.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ref_open_doc_button"),
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("اختيار MP4 / MOV من مدير الملفات", color = LammaSoftLavender)
                        }

                        Text(
                            "حفاظاً على حقوق أصحاب الفيديوهات وخصوصيتهم، لا نتجاوز قيود التنزيل أو الحماية في TikTok وFacebook. إذا تعذر جلب الفيديو مباشرة، ارفع الملف من هاتفك.",
                            color = LammaTextMuted,
                            style = MaterialTheme.typography.labelSmall,
                        )

                        if (project.sourceMeta.noticeAr.isNotBlank()) {
                            Surface(
                                color = if (project.sourceMeta.downloadRestricted) LammaWarningAmber.copy(alpha = 0.14f) else LammaSuccessNeon.copy(alpha = 0.12f),
                                border = BorderStroke(
                                    1.dp,
                                    if (project.sourceMeta.downloadRestricted) LammaWarningAmber.copy(alpha = 0.6f) else LammaSuccessNeon.copy(alpha = 0.5f),
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (project.sourceMeta.publicTitle.isNotBlank()) {
                                        Text(
                                            "عنوان عام: ${project.sourceMeta.publicTitle}" +
                                                if (project.sourceMeta.publicAuthor.isNotBlank()) " — ${project.sourceMeta.publicAuthor}" else "",
                                            color = LammaTextPrimary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        project.sourceMeta.noticeAr,
                                        color = if (project.sourceMeta.downloadRestricted) LammaWarningAmber else LammaSuccessNeon,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        if (project.sourceMeta.hasLocalVideo && File(project.sourceMeta.localVideoPath).exists()) {
                            val srcFile = File(project.sourceMeta.localVideoPath)
                            Text(
                                "الملف المرفوع: ${project.sourceMeta.displayName} • ${project.sourceMeta.resolutionLabel} • " +
                                    "${String.format(Locale.US, "%.1f", project.sourceMeta.durationSec)} ث • ${SafeFileSharing.formatFileSize(project.sourceMeta.fileSizeBytes)}",
                                color = LammaCyanPulse,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black),
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            val controller = MediaController(ctx)
                                            controller.setAnchorView(this)
                                            setMediaController(controller)
                                            setVideoURI(Uri.fromFile(srcFile))
                                        }
                                    },
                                    update = { view ->
                                        if (view.tag != srcFile.absolutePath) {
                                            view.tag = srcFile.absolutePath
                                            view.setVideoURI(Uri.fromFile(srcFile))
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        if (state.isAnalyzing) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(color = LammaMagentaGlow, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    Text(state.analysisStatusAr.ifBlank { "جاري تحليل الفيديو الفعلي..." }, color = LammaSoftLavender, style = MaterialTheme.typography.bodySmall)
                                }
                                LinearProgressIndicator(
                                    color = LammaMagentaGlow,
                                    trackColor = LammaDeepObsidian,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                                )
                                OutlinedButton(
                                    onClick = refVm::cancelActiveTask,
                                    border = BorderStroke(1.dp, LammaErrorNeon),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) {
                                    Text("إلغاء التحليل", color = LammaErrorNeon)
                                }
                            }
                        } else {
                            Button(
                                onClick = { refVm.analyzeCurrentVideo(context) },
                                enabled = project.sourceMeta.hasLocalVideo && !isAnyBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ref_analyze_video_button"),
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("بدء التحليل الحقيقي بالذكاء الاصطناعي", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 2. Structured Reference Analysis Report (shown ONLY after real analysis)
            project.report?.let { report ->
                item { ReferenceReportCard(report) }
            }

            // 3. User-Authored New Script Box (NEVER auto-written by AI)
            item {
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.2.dp, LammaNeonPurple.copy(alpha = 0.65f)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "2) اكتب السيناريو الجديد",
                            color = LammaTextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "أنت من يكتب القصة والحوار والأحداث الجديدة بالكامل (لا يفرض الذكاء السيناريو الأصلي ولا يكتبه عنك). اكتب كل مشهد في سطر منفصل ثم اضغط تقسيم.",
                            color = LammaSoftLavender,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        OutlinedTextField(
                            value = project.newScriptText,
                            onValueChange = { refVm.updateNewScriptText(context, it) },
                            label = { Text("اكتب السيناريو الجديد") },
                            placeholder = { Text("المشهد 1: ...\nالمشهد 2: ...") },
                            minLines = 5,
                            maxLines = 10,
                            colors = refFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("ref_new_script_input"),
                        )

                        OutlinedTextField(
                            value = project.characterConsistencyAnchor,
                            onValueChange = { refVm.updateCharacterAnchor(context, it) },
                            label = { Text("بطاقة ثبات الشخصيات والملابس بين المشاهد") },
                            placeholder = { Text("تُملأ تلقائياً من التحليل البصري (أو عدّلها بحرية)") },
                            minLines = 2,
                            maxLines = 4,
                            colors = refFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("ref_character_anchor_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                                Text("قفل البذرة (Seed) لثبات المظهر", color = LammaTextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(
                                checked = project.lockSeedForConsistency,
                                onCheckedChange = { refVm.toggleLockSeed(context, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = LammaElectricViolet),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { refVm.splitUserScriptIntoScenes(context) },
                                enabled = !isAnyBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ref_split_script_button"),
                            ) {
                                Text("تقسيم لمشاهد", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { refVm.addEmptyScene(context) },
                                enabled = !isAnyBusy,
                                border = BorderStroke(1.dp, LammaCyanPulse),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ref_add_scene_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشهد يدوي", color = LammaCyanPulse)
                            }
                        }
                    }
                }
            }

            // 4. Editable Per-Scene Production Cards
            if (project.editableScenes.isNotEmpty()) {
                itemsIndexed(project.editableScenes, key = { _, s -> s.id }) { idx, scene ->
                    val sceneEstimate = refVm.estimateSceneDuration(scene)
                    ReferenceEditableSceneCard(
                        index = idx,
                        scene = scene,
                        durationEstimate = sceneEstimate,
                        isExpanded = state.expandedEditSceneId == scene.id,
                        isGeneratingThis = state.generatingSceneId == scene.id,
                        isAnyBusy = isAnyBusy,
                        onToggleExpand = { refVm.toggleSceneEditor(scene.id) },
                        onEventChange = { txt -> refVm.updateScene(context, scene.id) { it.copy(userEventText = txt.take(600)) } },
                        onDialogueChange = { txt -> refVm.updateScene(context, scene.id) { it.copy(dialogueText = txt.take(300)) } },
                        onCameraPreset = { preset -> refVm.updateSceneCamera(context, scene.id, preset) },
                        onExpressionPreset = { preset -> refVm.updateSceneExpression(context, scene.id, preset) },
                        onDurationModeChange = { mode -> refVm.updateSceneDurationMode(context, scene.id, mode) },
                        onDurationChange = { dur -> refVm.updateScene(context, scene.id) { it.copy(durationSec = dur, durationMode = com.example.data.video.DurationMode.MANUAL) } },
                        onTransitionPreset = { tr -> refVm.updateSceneTransition(context, scene.id, tr) },
                        onGenerateScene = { refVm.generateSingleScene(context, scene.id) },
                        onDeleteScene = { refVm.removeScene(context, scene.id) },
                        onExportScene = onExportFile,
                    )
                }

                // 5. Sequence Generation, Stitch, Preview & Export MP4
                item {
                    ReferenceSequenceFooterCard(
                        state = state,
                        onGenerateAll = { refVm.generateAllScenes(context) },
                        onStitchScenes = { refVm.stitchGeneratedScenes(context) },
                        onCancel = refVm::cancelActiveTask,
                        onExportFinal = onExportFile,
                        onShareFinal = onShareFile,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceReportCard(report: ReferenceAnalysisReport) {
    Surface(
        color = LammaSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, LammaSuccessNeon.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().testTag("ref_analysis_report_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("تقرير تحليل الفيديو المرجعي (حقيقي)", color = LammaSuccessNeon, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${report.analysisModeAr} • النموذج: ${report.modelUsed}", color = LammaCyanPulse, style = MaterialTheme.typography.labelSmall)
            if (report.overallSummaryAr.isNotBlank()) {
                Text(report.overallSummaryAr, color = LammaTextPrimary, style = MaterialTheme.typography.bodySmall)
            }
            ReportRow("حركة الكاميرا والزوايا:", report.cameraStyleAr)
            ReportRow("الأماكن والخلفيات:", report.locationsAndBackgroundsAr)
            ReportRow("الإضاءة والألوان:", report.lightingAndColorsAr)
            ReportRow("المؤثرات والانتقالات:", report.effectsAndTransitionsAr)
            ReportRow("الإخراج السينمائي:", report.cinematographyDirectionAr)

            if (report.characters.isNotEmpty()) {
                Text("الشخصيات المرصودة:", color = LammaSoftLavender, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                report.characters.forEach { c ->
                    Surface(
                        color = LammaDeepObsidian,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(c.nameOrRoleAr, color = LammaMagentaGlow, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text("الملامح: ${c.visualFeaturesAr}", color = LammaTextSecondary, style = MaterialTheme.typography.labelSmall)
                            Text("الملابس والألوان: ${c.clothingAndColorsAr}", color = LammaTextSecondary, style = MaterialTheme.typography.labelSmall)
                            Text("الحركة واليدين: ${c.bodyAndHandMovementsAr}", color = LammaTextSecondary, style = MaterialTheme.typography.labelSmall)
                            Text("تعبيرات الوجه: ${c.expressionsAr}", color = LammaTextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (report.scenes.isNotEmpty()) {
                Text("تقسيم المشاهد (${report.scenes.size}):", color = LammaSoftLavender, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                report.scenes.forEach { s ->
                    val thumbBitmap = remember(s.thumbnailPath) {
                        if (s.thumbnailPath.isNotBlank() && File(s.thumbnailPath).exists()) {
                            runCatching { BitmapFactory.decodeFile(s.thumbnailPath)?.asImageBitmap() }.getOrNull()
                        } else null
                    }
                    Surface(
                        color = LammaDeepObsidian,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LammaNeonPurple.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (thumbBitmap != null) {
                                Image(
                                    bitmap = thumbBitmap,
                                    contentDescription = "لقطة المشهد ${s.sceneNumber}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(68.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "مشهد ${s.sceneNumber} (${String.format(Locale.US, "%.1f", s.startTimeSec)}–${String.format(Locale.US, "%.1f", s.endTimeSec)} ث)",
                                    color = LammaCyanPulse,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(s.visualSummaryAr, color = LammaTextPrimary, style = MaterialTheme.typography.labelSmall)
                                Text("الكاميرا: ${s.cameraMovementAndAngleAr} • الإضاءة: ${s.lightingAndColorsAr}", color = LammaTextMuted, style = MaterialTheme.typography.labelSmall)
                                Text("الحركة: ${s.bodyAndHandMovementAr} • التعبير: ${s.facialExpressionAr}", color = LammaTextMuted, style = MaterialTheme.typography.labelSmall)
                                Text("الانتقال: ${s.effectsAndTransitionsAr}", color = LammaTextMuted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    if (value.isBlank()) return
    Text("$label $value", color = LammaTextSecondary, style = MaterialTheme.typography.bodySmall)
}
