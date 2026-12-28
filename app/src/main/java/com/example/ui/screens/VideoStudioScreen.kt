package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.SafeFileSharing
import com.example.data.video.VideoAspectPreset
import com.example.data.video.VideoGenProgress
import com.example.data.video.VideoStylePreset
import com.example.ui.ReferenceVideoViewModel
import com.example.ui.VideoEngineFilter
import com.example.ui.VideoStudioSubTab
import com.example.ui.VideoStudioUiState
import com.example.ui.VideoStudioViewModel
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
fun VideoStudioScreen(
    vm: VideoStudioViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val refVm: ReferenceVideoViewModel = viewModel()
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showReferenceEditor by remember { mutableStateOf(false) }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        vm.hydrate(context)
    }

    LaunchedEffect(state.statusNoticeAr) {
        state.statusNoticeAr?.let { msg ->
            onShowMessage(msg)
            vm.clearNotice()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        val src = pendingExportFile
        pendingExportFile = null
        if (uri != null && src != null) {
            vm.exportVideoToUri(context, src, uri)
        }
    }

    fun launchExport(file: File) {
        pendingExportFile = file
        exportLauncher.launch("lamma_video_${System.currentTimeMillis()}.mp4")
    }

    fun shareMp4(file: File) {
        SafeFileSharing.sharePrivateFile(
            context = context,
            file = file,
            mimeType = "video/mp4",
            chooserTitle = "مشاركة فيديو AI Video Studio",
        ).onFailure { onShowMessage(it.message ?: "تعذر مشاركة الفيديو.") }
    }

    if (showReferenceEditor) {
        VideoStudioReferenceTab(
            refVm = refVm,
            preferredProviderId = state.selectedProviderId,
            onBack = { showReferenceEditor = false },
            onExportFile = ::launchExport,
            onShareFile = ::shareMp4,
            onShowMessage = onShowMessage,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E031E), LammaVoidBlack)
                )
            )
            .widthIn(max = 920.dp),
    ) {
        // Neon Purple Top Header
        Surface(
            color = LammaDeepObsidian.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, LammaSurfaceBorder.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("video_studio_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = LammaSoftLavender)
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = LammaMagentaGlow, modifier = Modifier.size(20.dp))
                            Text(
                                "AI Video Studio",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = LammaTextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                            )
                        }
                        Text(
                            "20 خانة فيديو حقيقية • جودة أولاً • مجاني بدون 4K وهمي",
                            style = MaterialTheme.typography.labelSmall.copy(color = LammaSoftLavender),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { vm.checkAllProvidersHealth() },
                        enabled = !state.isCheckingHealth,
                        modifier = Modifier.testTag("video_studio_health_refresh"),
                    ) {
                        if (state.isCheckingHealth) {
                            CircularProgressIndicator(color = LammaCyanPulse, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = "فحص اتصال المحركات", tint = LammaCyanPulse)
                        }
                    }
                    IconButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.testTag("video_studio_settings_button"),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "إعدادات المحركات", tint = LammaSoftLavender)
                    }
                }
            }
        }

        // Sub-Tabs: Generate | Arabic MSA Audio | Local Projects
        PrimaryTabRow(
            selectedTabIndex = state.activeSubTab.ordinal,
            containerColor = LammaDeepObsidian,
            contentColor = LammaMagentaGlow,
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(state.activeSubTab.ordinal),
                    color = LammaMagentaGlow,
                )
            },
        ) {
            VideoStudioSubTab.entries.forEach { tab ->
                Tab(
                    selected = state.activeSubTab == tab,
                    onClick = { vm.selectSubTab(tab) },
                    text = {
                        Text(
                            tab.labelAr,
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.activeSubTab == tab) Color.White else LammaTextMuted,
                            fontWeight = if (state.activeSubTab == tab) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    modifier = Modifier.testTag("video_subtab_${tab.name.lowercase()}"),
                )
            }
        }

        // Error Banner (always honest & dismissible)
        if (!state.lastErrorAr.isNullOrBlank()) {
            Surface(
                color = LammaErrorNeon.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, LammaErrorNeon.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).testTag("video_studio_error_banner"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        state.lastErrorAr.orEmpty(),
                        color = Color(0xFFFFB5C9),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { vm.clearError() }) {
                        Icon(Icons.Filled.Cancel, contentDescription = "إغلاق التنبيه", tint = LammaErrorNeon)
                    }
                }
            }
        }

        // Active Tab Content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (state.activeSubTab) {
                VideoStudioSubTab.GENERATE -> VideoStudioGenerateTab(
                    state = state,
                    onTitleChange = vm::updateProjectTitle,
                    onPromptChange = vm::updatePrompt,
                    onNegativePromptChange = vm::updateNegativePrompt,
                    onSelectPreset = vm::selectPreset,
                    onSelectStylePreset = vm::selectStylePreset,
                    onCharacterNoteChange = vm::updateCharacterNote,
                    onSelectFilter = vm::selectEngineFilter,
                    onSearchQueryChange = vm::updateEngineSearchQuery,
                    onSwitchToAvailable = vm::selectNextAvailableT2vEngine,
                    onDurationChange = vm::updateDuration,
                    onGuidanceChange = vm::updateGuidance,
                    onToggleImproveTexture = vm::toggleImproveTexture,
                    onToggleRandomizeSeed = vm::toggleRandomizeSeed,
                    onSeedChange = vm::updateSeedText,
                    onToggleFallback = vm::toggleFallback,
                    onSelectProvider = vm::selectProvider,
                    onGenerate = { vm.generateVideo(context) },
                    onCancel = vm::cancelVideoGeneration,
                    onExportVideo = ::launchExport,
                    onShareVideo = ::shareMp4,
                    onOpenAudioTab = { vm.selectSubTab(VideoStudioSubTab.AUDIO) },
                    onOpenReferenceEditor = { showReferenceEditor = true },
                )

                VideoStudioSubTab.EXTERNAL_HUB -> VideoStudioExternalHubTab(
                    engines = state.externalEngines,
                    busyEngineId = state.busyExternalEngineId,
                    onSaveEngine = { cfg, key -> vm.saveExternalEngine(context, cfg, key) },
                    onTestConnection = { cfg -> vm.testExternalEngineConnection(context, cfg) },
                    onTestGenerateVideo = { cfg -> vm.testExternalEngineVideoGeneration(context, cfg) },
                    onSetEnabled = { id, en -> vm.setExternalEngineEnabled(context, id, en) },
                    onDeleteEngine = { id -> vm.deleteExternalEngine(context, id) },
                    onUseEngineInStudio = vm::useExternalEngineInStudio,
                )

                VideoStudioSubTab.AUDIO -> VideoStudioAudioTab(
                    state = state,
                    onSelectVoice = vm::selectVoice,
                    onSpeechRateChange = vm::updateSpeechRate,
                    onPitchChange = vm::updatePitch,
                    onAddScene = vm::addScene,
                    onSceneTextChange = vm::updateSceneText,
                    onSceneOffsetChange = vm::updateSceneOffset,
                    onRemoveScene = vm::removeScene,
                    onSynthesizeAudio = { vm.synthesizeArabicAudio(context) },
                    onMergeWithVideo = { vm.mergeAudioWithVideo(context) },
                )

                VideoStudioSubTab.PROJECTS -> VideoStudioProjectsTab(
                    projects = state.savedProjects,
                    onNewProject = vm::startNewProject,
                    onOpenProject = vm::loadProjectIntoStudio,
                    onShareVideo = ::shareMp4,
                    onExportVideo = ::launchExport,
                    onDeleteProject = { id -> vm.deleteProject(context, id) },
                )
            }
        }
    }

    if (showSettingsDialog) {
        VideoStudioSettingsDialog(
            hasHfToken = state.hasHfToken,
            initialCustomUrl = state.customProviderUrl,
            onDismiss = { showSettingsDialog = false },
            onSaveToken = { token -> vm.saveOptionalHfToken(context, token) },
            onSaveCustomUrl = { url -> vm.saveCustomProviderUrl(context, url) },
        )
    }
}

@Composable
private fun VideoStudioGenerateTab(
    state: VideoStudioUiState,
    onTitleChange: (String) -> Unit,
    onPromptChange: (String) -> Unit,
    onNegativePromptChange: (String) -> Unit,
    onSelectPreset: (VideoAspectPreset) -> Unit,
    onSelectStylePreset: (VideoStylePreset) -> Unit,
    onCharacterNoteChange: (String) -> Unit,
    onSelectFilter: (VideoEngineFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSwitchToAvailable: () -> Unit,
    onDurationChange: (Float) -> Unit,
    onGuidanceChange: (Float) -> Unit,
    onToggleImproveTexture: (Boolean) -> Unit,
    onToggleRandomizeSeed: (Boolean) -> Unit,
    onSeedChange: (String) -> Unit,
    onToggleFallback: (Boolean) -> Unit,
    onSelectProvider: (String) -> Unit,
    onGenerate: () -> Unit,
    onCancel: () -> Unit,
    onExportVideo: (File) -> Unit,
    onShareVideo: (File) -> Unit,
    onOpenAudioTab: () -> Unit,
    onOpenReferenceEditor: () -> Unit,
) {
    val activeProviderInfo = state.providers.firstOrNull { it.id == state.selectedProviderId }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("video_studio_generate_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // AI Reference Video Editing Entry Button
        item {
            Surface(
                color = LammaSurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.2.dp, LammaMagentaGlow.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "تحليل فيديو مرجعي (AI Reference Video Editing)",
                        color = LammaTextPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "ارفع فيديو MP4/MOV أو افحص رابط TikTok/Facebook لفهم أسلوب التصوير والشخصيات، ثم اكتب سيناريوك الجديد بالكامل.",
                        color = LammaSoftLavender,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Button(
                        onClick = onOpenReferenceEditor,
                        colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_reference_video_editor_button"),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تحليل فيديو مرجعي", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 20-Slot Real Video Engine Catalog + Linked External Engines
        item {
            VideoEnginesCatalogCard(
                state = state,
                onSearchQueryChange = onSearchQueryChange,
                onSelectFilter = onSelectFilter,
                onSelectProvider = onSelectProvider,
                onSwitchToAvailable = onSwitchToAvailable,
                onToggleFallback = onToggleFallback,
            )
        }

        // Scene Prompt & Video Settings Card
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
                    OutlinedTextField(
                        value = state.projectTitle,
                        onValueChange = onTitleChange,
                        label = { Text("اسم المشروع") },
                        singleLine = true,
                        colors = videoFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("video_project_title_input"),
                    )

                    OutlinedTextField(
                        value = state.prompt,
                        onValueChange = onPromptChange,
                        label = { Text("وصف المشهد (Text-to-Video)") },
                        placeholder = { Text("مثال: Cinematic golden sunset over calm ocean waves, realistic lighting...") },
                        minLines = 3,
                        maxLines = 5,
                        colors = videoFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("video_prompt_input"),
                    )

                    OutlinedTextField(
                        value = state.characterConsistencyNote,
                        onValueChange = onCharacterNoteChange,
                        label = { Text("ثبات الشخصية والملابس بين المشاهد (اختياري)") },
                        placeholder = { Text("مثال: young woman in dark blue coat, curly black hair, consistent face") },
                        minLines = 1,
                        maxLines = 3,
                        colors = videoFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("video_character_note_input"),
                    )

                    Text(
                        "نمط الإخراج (قصص / سينمائي / 3D Animation):",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        VideoStylePreset.entries.forEach { style ->
                            FilterChip(
                                selected = state.selectedStylePreset == style,
                                onClick = { onSelectStylePreset(style) },
                                label = { Text(style.labelAr, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaNeonPurple,
                                    selectedLabelColor = Color.White,
                                    containerColor = LammaDeepObsidian,
                                    labelColor = LammaTextSecondary,
                                ),
                                modifier = Modifier.testTag("video_style_${style.id}"),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.negativePrompt,
                        onValueChange = onNegativePromptChange,
                        label = { Text("عناصر مستبعدة (Negative Prompt)") },
                        minLines = 2,
                        maxLines = 3,
                        colors = videoFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        "الدقة المطلوبة (شفافية: لا يوجد 4K مجاني حقيقي حالياً — المحرك يطبّق أقصى دقة أصلية يدعمها):",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        VideoAspectPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.selectedPreset == preset,
                                onClick = { onSelectPreset(preset) },
                                label = { Text(preset.labelAr, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LammaElectricViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = LammaDeepObsidian,
                                    labelColor = LammaTextSecondary,
                                ),
                                modifier = Modifier.testTag("video_preset_${preset.id}"),
                            )
                        }
                    }

                    val maxDur = activeProviderInfo?.maxDurationSec?.coerceIn(2.0f, 8.5f) ?: 5.0f
                    val minDur = activeProviderInfo?.minDurationSec?.coerceIn(0.5f, 2.0f) ?: 1.0f
                    val displayDur = state.durationSeconds.coerceIn(minDur, maxDur)
                    Text(
                        "المدة المطلوبة: ${String.format(Locale.US, "%.1f", displayDur)} ث (الحد الأقصى للمحرك المحدّد: ${activeProviderInfo?.durationLabelAr ?: "1–5 ث"})",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender),
                    )
                    Slider(
                        value = displayDur,
                        onValueChange = onDurationChange,
                        valueRange = minDur..maxDur,
                        colors = SliderDefaults.colors(
                            thumbColor = LammaMagentaGlow,
                            activeTrackColor = LammaNeonPurple,
                            inactiveTrackColor = LammaSurfaceBorder.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.testTag("video_duration_slider"),
                    )

                    Text(
                        "درجة الالتزام بالوصف (Guidance): ${String.format(Locale.US, "%.1f", state.guidanceScale)}",
                        style = MaterialTheme.typography.labelMedium.copy(color = LammaSoftLavender),
                    )
                    Slider(
                        value = state.guidanceScale,
                        onValueChange = onGuidanceChange,
                        valueRange = 1.0f..5.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = LammaCyanPulse,
                            activeTrackColor = LammaCyanPulse,
                            inactiveTrackColor = LammaSurfaceBorder.copy(alpha = 0.35f),
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("تحسين وضوح التفاصيل", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                        Switch(
                            checked = state.improveTexture,
                            onCheckedChange = onToggleImproveTexture,
                            colors = SwitchDefaults.colors(checkedTrackColor = LammaElectricViolet),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("بذرة عشوائية (Random Seed)", style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary))
                        Switch(
                            checked = state.randomizeSeed,
                            onCheckedChange = onToggleRandomizeSeed,
                            colors = SwitchDefaults.colors(checkedTrackColor = LammaElectricViolet),
                        )
                    }

                    if (!state.randomizeSeed) {
                        OutlinedTextField(
                            value = state.seedText,
                            onValueChange = onSeedChange,
                            label = { Text("رقم البذرة (Seed)") },
                            singleLine = true,
                            colors = videoFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Primary Generate / Cancel Action
                    if (state.isGeneratingVideo) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProgressStatusCard(state.videoProgress)
                            OutlinedButton(
                                onClick = onCancel,
                                border = BorderStroke(1.dp, LammaErrorNeon),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cancel_video_generation_button"),
                            ) {
                                Icon(Icons.Filled.Cancel, contentDescription = null, tint = LammaErrorNeon)
                                Spacer(Modifier.width(6.dp))
                                Text("إلغاء الطلب", color = LammaErrorNeon, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Button(
                            onClick = onGenerate,
                            colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("generate_video_button"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("توليد الفيديو الآن (مجاني)", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // In-App Real Video Player & Export Card
        val playablePath = state.activePlayableVideoPath
        if (playablePath.isNotBlank()) {
            item {
                val videoFile = File(playablePath)
                val isMuxed = state.finalMuxedVideoPath == playablePath
                Surface(
                    color = LammaSurfaceDark,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.3.dp, LammaSuccessNeon.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("video_preview_card"),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (isMuxed) "الفيديو النهائي (مع صوت فصيح AAC)" else "الفيديو المولّد (بدون تعليق صوتي بعد)",
                                    style = MaterialTheme.typography.titleSmall.copy(color = LammaTextPrimary, fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    buildString {
                                        if (state.lastVideoEngineLabel.isNotBlank()) append("المحرك: ${state.lastVideoEngineLabel} • ")
                                        if (state.lastVideoResolutionLabel.isNotBlank()) append("${state.lastVideoResolutionLabel} • ")
                                        append(SafeFileSharing.formatFileSize(videoFile.length()))
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(color = LammaCyanPulse),
                                )
                            }
                            if (isMuxed) {
                                Icon(Icons.Filled.VolumeUp, contentDescription = "يحتوي صوتاً", tint = LammaSuccessNeon)
                            }
                        }

                        // Real Android VideoView player with native media controls
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(230.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center,
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setVideoURI(Uri.fromFile(videoFile))
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            start()
                                        }
                                    }
                                },
                                update = { view ->
                                    if (view.tag != playablePath) {
                                        view.tag = playablePath
                                        view.setVideoURI(Uri.fromFile(videoFile))
                                        view.start()
                                    }
                                },
                                modifier = Modifier.fillMaxSize().testTag("video_player_view"),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onExportVideo(videoFile) },
                                colors = ButtonDefaults.buttonColors(containerColor = LammaElectricViolet),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_mp4_button"),
                            ) {
                                Icon(Icons.Filled.FileDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ MP4", color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { onShareVideo(videoFile) },
                                border = BorderStroke(1.dp, LammaCyanPulse),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("share_mp4_button"),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, tint = LammaCyanPulse, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة", color = LammaCyanPulse)
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenAudioTab,
                            border = BorderStroke(1.dp, LammaMagentaGlow.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = LammaSoftLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة أو تعديل التعليق الصوتي الفصيح", color = LammaSoftLavender)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressStatusCard(progress: VideoGenProgress?) {
    val (title, subtitle) = when (progress) {
        is VideoGenProgress.Submitting -> progress.providerNameAr to "جاري إرسال طلب التوليد..."
        is VideoGenProgress.Queued -> progress.providerNameAr to "${progress.statusTextAr} (${progress.elapsedSec} ث)"
        is VideoGenProgress.Generating -> progress.providerNameAr to "${progress.statusTextAr} (${progress.elapsedSec} ث)"
        is VideoGenProgress.Downloading -> progress.providerNameAr to "جاري تنزيل ملف MP4 إلى الجهاز..."
        null -> "جاري المعالجة" to "يرجى الانتظار..."
    }
    Surface(
        color = LammaSurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LammaNeonPurple),
        modifier = Modifier.fillMaxWidth().testTag("video_progress_card"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, color = LammaSoftLavender, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(
                color = LammaMagentaGlow,
                trackColor = LammaDeepObsidian,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
            )
        }
    }
}

@Composable
private fun VideoStudioSettingsDialog(
    hasHfToken: Boolean,
    initialCustomUrl: String,
    onDismiss: () -> Unit,
    onSaveToken: (String) -> Unit,
    onSaveCustomUrl: (String) -> Unit,
) {
    var tokenInput by remember { mutableStateOf("") }
    var customUrlInput by remember { mutableStateOf(initialCustomUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LammaSurfaceDark,
        title = { Text("إعدادات محركات الفيديو (اختيارية)", color = LammaTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "المحركات تعمل مجاناً بدون أي مفتاح أو Billing. يمكنك اختيارياً إضافة رمز Hugging Face مجاني لرفع حصة ZeroGPU من ~2 دقيقة إلى ~5 دقائق يومياً (يُحفظ مشفّراً محلياً بـ Keystore ولا يُدمج داخل APK).",
                    style = MaterialTheme.typography.bodySmall.copy(color = LammaTextSecondary),
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(if (hasHfToken) "تحديث/استبدال HF Token (محفوظ حالياً)" else "HF Token مجاني (اختياري)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    colors = videoFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customUrlInput,
                    onValueChange = { customUrlInput = it },
                    label = { Text("رابط محرك خارجي مخصّص (مثل Wan 2.2 Tunnel)") },
                    placeholder = { Text("https://example.trycloudflare.com") },
                    singleLine = true,
                    colors = videoFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tokenInput.isNotBlank()) onSaveToken(tokenInput)
                    onSaveCustomUrl(customUrlInput)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = LammaNeonPurple),
            ) {
                Text("حفظ", color = Color.White)
            }
        },
        dismissButton = {
            Row {
                if (hasHfToken) {
                    TextButton(onClick = { onSaveToken(""); onDismiss() }) {
                        Text("مسح الرمز", color = LammaErrorNeon)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("إغلاق", color = LammaSoftLavender)
                }
            }
        },
    )
}

@Composable
private fun videoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LammaNeonPurple,
    unfocusedBorderColor = LammaSurfaceBorder.copy(alpha = 0.45f),
    focusedTextColor = LammaTextPrimary,
    unfocusedTextColor = LammaTextPrimary,
    focusedLabelColor = LammaSoftLavender,
    unfocusedLabelColor = LammaTextMuted,
    focusedContainerColor = LammaDeepObsidian,
    unfocusedContainerColor = LammaDeepObsidian,
)
