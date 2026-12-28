package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.video.DurationMode
import com.example.data.video.EditableReferenceScene
import com.example.data.video.ExternalEnginesStore
import com.example.data.video.ExternalVideoProvider
import com.example.data.video.Ltx25ZeroGpuProvider
import com.example.data.video.ReferenceCameraPreset
import com.example.data.video.ReferenceExpressionPreset
import com.example.data.video.ReferenceScriptSplitter
import com.example.data.video.ReferenceTransitionPreset
import com.example.data.video.ReferenceVideoAnalyzer
import com.example.data.video.ReferenceVideoLinkResolver
import com.example.data.video.ReferenceVideoProject
import com.example.data.video.ReferenceVideoStitcher
import com.example.data.video.ReferenceVideoStore
import com.example.data.video.SmartDurationEstimate
import com.example.data.video.SmartDurationResolver
import com.example.data.video.VideoGenProgress
import com.example.data.video.VideoGenRequest
import com.example.data.video.VideoProviderInfo
import com.example.data.video.VideoProviderRegistry
import com.example.data.video.VideoStudioStore
import com.example.data.video.VideoStylePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ReferenceVideoUiState(
    val project: ReferenceVideoProject = ReferenceVideoProject(),
    val socialUrlInput: String = "",
    val isImportingSource: Boolean = false,
    val isAnalyzing: Boolean = false,
    val analysisStatusAr: String = "",
    val generatingSceneId: String? = null,
    val isGeneratingSequence: Boolean = false,
    val isStitching: Boolean = false,
    val activeProgress: VideoGenProgress? = null,
    val selectedProviderId: String = Ltx25ZeroGpuProvider.PROVIDER_ID,
    val selectedProviderInfo: VideoProviderInfo? = null,
    val enableFallback: Boolean = true,
    val targetWidth: Int = 704,
    val targetHeight: Int = 512,
    val expandedEditSceneId: String? = null,
    val errorAr: String? = null,
    val noticeAr: String? = null,
)

class ReferenceVideoViewModel(
    private val registry: VideoProviderRegistry = VideoProviderRegistry(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReferenceVideoUiState())
    val uiState: StateFlow<ReferenceVideoUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var hydrated = false

    fun hydrate(context: Context, preferredProviderId: String? = null) {
        if (!hydrated) {
            hydrated = true
            val saved = ReferenceVideoStore.load(context)
            if (saved != null) {
                _uiState.update { it.copy(project = saved, socialUrlInput = saved.sourceMeta.sourceUrl) }
            }
        }
        syncExternalProviders(context)
        val targetId = if (!preferredProviderId.isNullOrBlank()) preferredProviderId else _uiState.value.selectedProviderId
        val info = registry.findById(targetId)?.info
        _uiState.update { it.copy(selectedProviderId = targetId, selectedProviderInfo = info) }
    }

    fun syncExternalProviders(context: Context) {
        val enabled = ExternalEnginesStore.loadEngines(context).filter { it.enabled }
        val activeIds = enabled.map { it.providerId }.toSet()
        registry.all().map { it.info.id }
            .filter { it.startsWith("external_") && it !in activeIds }
            .forEach { registry.unregister(it) }
        enabled.forEach { cfg ->
            registry.register(
                ExternalVideoProvider(
                    config = cfg,
                    apiKeyProvider = { ExternalEnginesStore.loadApiKey(context, cfg.id) },
                )
            )
        }
    }

    fun clearError() = _uiState.update { it.copy(errorAr = null) }
    fun clearNotice() = _uiState.update { it.copy(noticeAr = null) }
    fun updateSocialUrl(url: String) = _uiState.update { it.copy(socialUrlInput = url.take(400), errorAr = null) }
    fun toggleSceneEditor(sceneId: String) = _uiState.update {
        it.copy(expandedEditSceneId = if (it.expandedEditSceneId == sceneId) null else sceneId)
    }

    fun resetSession(context: Context) {
        activeJob?.cancel()
        ReferenceVideoStore.clear(context)
        _uiState.update {
            ReferenceVideoUiState(
                selectedProviderId = it.selectedProviderId,
                noticeAr = "تم بدء جلسة تحليل فيديو مرجعي جديدة.",
            )
        }
    }

    fun checkSocialLink(context: Context) {
        val raw = _uiState.value.socialUrlInput.trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(errorAr = "أدخل رابط فيديو من TikTok أو Facebook أولاً.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingSource = true, errorAr = null, noticeAr = null) }
            val res = ReferenceVideoLinkResolver.inspectPublicSocialLink(raw)
            res.onSuccess { meta ->
                _uiState.update { st ->
                    val updatedProject = st.project.copy(
                        sourceMeta = meta,
                        report = null,
                        finalStitchedVideoPath = "",
                    )
                    ReferenceVideoStore.save(context, updatedProject)
                    st.copy(
                        isImportingSource = false,
                        project = updatedProject,
                        noticeAr = meta.noticeAr,
                    )
                }
            }.onFailure { ex ->
                _uiState.update {
                    it.copy(
                        isImportingSource = false,
                        errorAr = ex.message ?: "تعذر فحص الرابط.",
                    )
                }
            }
        }
    }

    fun importLocalVideo(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingSource = true, errorAr = null, noticeAr = null) }
            val res = ReferenceVideoLinkResolver.importLocalVideo(context, uri)
            res.onSuccess { meta ->
                _uiState.update { st ->
                    val updatedProject = st.project.copy(
                        sourceMeta = meta,
                        report = null,
                        finalStitchedVideoPath = "",
                    )
                    ReferenceVideoStore.save(context, updatedProject)
                    st.copy(
                        isImportingSource = false,
                        project = updatedProject,
                        noticeAr = "تم رفع الفيديو بنجاح (${meta.resolutionLabel}). اضغط الآن «بدء التحليل الحقيقي».",
                    )
                }
            }.onFailure { ex ->
                _uiState.update {
                    it.copy(
                        isImportingSource = false,
                        errorAr = ex.message ?: "تعذر استيراد ملف الفيديو.",
                    )
                }
            }
        }
    }

    fun analyzeCurrentVideo(context: Context) {
        val snap = _uiState.value
        if (snap.isAnalyzing) return
        if (!snap.project.sourceMeta.hasLocalVideo) {
            _uiState.update {
                it.copy(errorAr = "يرجى رفع ملف فيديو MP4/MOV من هاتفك أولاً ليتم تحليله بصرياً بشكل حقيقي.")
            }
            return
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    errorAr = null,
                    analysisStatusAr = "جاري تجهيز الفيديو للتحليل البصري...",
                )
            }
            try {
                val res = ReferenceVideoAnalyzer.analyzeReferenceVideo(
                    context = context,
                    sourceMeta = snap.project.sourceMeta,
                    onStatus = { status -> _uiState.update { it.copy(analysisStatusAr = status) } },
                )
                res.onSuccess { report ->
                    _uiState.update { st ->
                        val anchor = st.characterAnchorFallback(report.characterConsistencyAnchorEn)
                        val updatedProject = st.project.copy(
                            report = report,
                            characterConsistencyAnchor = anchor,
                        )
                        ReferenceVideoStore.save(context, updatedProject)
                        st.copy(
                            isAnalyzing = false,
                            analysisStatusAr = "",
                            project = updatedProject,
                            noticeAr = "اكتمل التحليل البصري الحقيقي (${report.scenes.size} مشاهد). اكتب الآن السيناريو الجديد بنفسك.",
                        )
                    }
                }.onFailure { ex ->
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            analysisStatusAr = "",
                            errorAr = "تعذر إكمال التحليل الحقيقي: ${ex.message ?: "خطأ غير معروف"}",
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isAnalyzing = false, analysisStatusAr = "", noticeAr = "تم إلغاء تحليل الفيديو.") }
            }
        }
    }

    private fun ReferenceVideoUiState.characterAnchorFallback(fromReport: String): String =
        project.characterConsistencyAnchor.ifBlank { fromReport }

    fun updateNewScriptText(context: Context, text: String) {
        updateAndPersist(context) { it.copy(newScriptText = text.take(4000)) }
    }

    fun updateCharacterAnchor(context: Context, anchor: String) {
        updateAndPersist(context) { it.copy(characterConsistencyAnchor = anchor.take(600)) }
    }

    fun toggleLockSeed(context: Context, locked: Boolean) {
        updateAndPersist(context) { it.copy(lockSeedForConsistency = locked) }
    }

    fun splitUserScriptIntoScenes(context: Context) {
        val snap = _uiState.value
        if (snap.project.newScriptText.isBlank()) {
            _uiState.update { it.copy(errorAr = "اكتب السيناريو الجديد أولاً داخل خانة «اكتب السيناريو الجديد».") }
            return
        }
        val scenes = ReferenceScriptSplitter.splitUserScriptToScenes(
            rawScript = snap.project.newScriptText,
            referenceScenes = snap.project.report?.scenes.orEmpty(),
            provider = registry.findById(snap.selectedProviderId)?.info,
        )
        if (scenes.isEmpty()) {
            _uiState.update { it.copy(errorAr = "لم يتم العثور على أسطر صالحة لتقسيمها إلى مشاهد.") }
            return
        }
        updateAndPersist(context) {
            it.copy(editableScenes = scenes, finalStitchedVideoPath = "", stitchNoticeAr = "")
        }
        _uiState.update {
            it.copy(
                errorAr = null,
                expandedEditSceneId = scenes.first().id,
                noticeAr = "تم تقسيم نصك كما كتبته تماماً إلى ${scenes.size} مشاهد قابلة للتعديل والتوليد.",
            )
        }
    }

    fun addEmptyScene(context: Context) {
        val nextIdx = _uiState.value.project.editableScenes.size + 1
        if (nextIdx > 12) {
            _uiState.update { it.copy(errorAr = "الحد الأقصى 12 مشهداً لكل مشروع مرجعي.") }
            return
        }
        val newScene = EditableReferenceScene(
            orderIndex = nextIdx,
            titleAr = "المشهد $nextIdx",
            linkedRefSceneNumber = _uiState.value.project.report?.scenes?.getOrNull(nextIdx - 1)?.sceneNumber,
            referenceStyleGuideEn = _uiState.value.project.report?.scenes?.getOrNull(nextIdx - 1)?.promptStyleGuideEn.orEmpty(),
        )
        updateAndPersist(context) { it.copy(editableScenes = it.editableScenes + newScene) }
        _uiState.update { it.copy(expandedEditSceneId = newScene.id) }
    }

    fun updateScene(context: Context, sceneId: String, transform: (EditableReferenceScene) -> EditableReferenceScene) {
        updateAndPersist(context) { proj ->
            proj.copy(
                editableScenes = proj.editableScenes.map { if (it.id == sceneId) transform(it) else it }
            )
        }
    }

    fun updateSceneCamera(context: Context, sceneId: String, preset: ReferenceCameraPreset) =
        updateScene(context, sceneId) { it.copy(cameraPreset = preset) }

    fun updateSceneExpression(context: Context, sceneId: String, preset: ReferenceExpressionPreset) =
        updateScene(context, sceneId) { it.copy(expressionPreset = preset) }

    fun updateSceneTransition(context: Context, sceneId: String, preset: ReferenceTransitionPreset) =
        updateScene(context, sceneId) { it.copy(transitionPreset = preset) }

    fun updateSceneDurationMode(context: Context, sceneId: String, mode: DurationMode) {
        val snap = _uiState.value
        val providerInfo = registry.findById(snap.selectedProviderId)?.info
        updateScene(context, sceneId) { sc ->
            if (mode == DurationMode.MANUAL) {
                val est = SmartDurationResolver.resolve(
                    prompt = sc.userEventText,
                    provider = providerInfo,
                    mode = DurationMode.AUTO_SMART,
                    dialogueText = sc.dialogueText,
                    characterConsistencyNote = snap.project.characterConsistencyAnchor,
                    cameraPreset = sc.cameraPreset,
                    transitionPreset = sc.transitionPreset,
                )
                sc.copy(durationMode = DurationMode.MANUAL, durationSec = est.selectedSeconds)
            } else {
                sc.copy(durationMode = DurationMode.AUTO_SMART)
            }
        }
    }

    fun estimateSceneDuration(scene: EditableReferenceScene): SmartDurationEstimate {
        val st = _uiState.value
        val info = st.selectedProviderInfo ?: registry.findById(st.selectedProviderId)?.info
        return SmartDurationResolver.resolve(
            prompt = scene.userEventText,
            provider = info,
            mode = scene.durationMode,
            manualDurationSec = scene.durationSec,
            dialogueText = scene.dialogueText,
            characterConsistencyNote = st.project.characterConsistencyAnchor,
            cameraPreset = scene.cameraPreset,
            transitionPreset = scene.transitionPreset,
        )
    }

    fun removeScene(context: Context, sceneId: String) {
        updateAndPersist(context) { proj ->
            val kept = proj.editableScenes.filterNot { it.id == sceneId }
                .mapIndexed { idx, s -> s.copy(orderIndex = idx + 1, titleAr = "المشهد ${idx + 1}") }
            proj.copy(editableScenes = kept, finalStitchedVideoPath = "")
        }
    }

    fun generateSingleScene(context: Context, sceneId: String) {
        val snap = _uiState.value
        if (snap.generatingSceneId != null || snap.isGeneratingSequence) return
        val target = snap.project.editableScenes.firstOrNull { it.id == sceneId } ?: return
        if (target.userEventText.isBlank()) {
            _uiState.update { it.copy(errorAr = "اكتب وصف الحدث داخل «${target.titleAr}» قبل التوليد.") }
            return
        }
        syncExternalProviders(context)
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update { it.copy(generatingSceneId = sceneId, errorAr = null, noticeAr = null) }
            try {
                runSceneGenerationInternal(context, target)
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(generatingSceneId = null, activeProgress = null, noticeAr = "تم إلغاء توليد المشهد.")
                }
            }
        }
    }

    fun generateAllScenes(context: Context) {
        val snap = _uiState.value
        if (snap.generatingSceneId != null || snap.isGeneratingSequence) return
        val runnable = snap.project.editableScenes.filter { it.userEventText.isNotBlank() }
        if (runnable.isEmpty()) {
            _uiState.update { it.copy(errorAr = "أضف مشهداً واحداً على الأقل يحتوي على نص السيناريو الجديد.") }
            return
        }
        syncExternalProviders(context)
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingSequence = true, errorAr = null, noticeAr = null) }
            var successCount = 0
            try {
                for (scene in runnable) {
                    val ok = runSceneGenerationInternal(context, scene)
                    if (ok) successCount++
                }
                _uiState.update { it.copy(isGeneratingSequence = false, generatingSceneId = null, activeProgress = null) }
                if (successCount > 0) {
                    stitchGeneratedScenes(context)
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isGeneratingSequence = false,
                        generatingSceneId = null,
                        activeProgress = null,
                        noticeAr = "تم إلغاء توليد تسلسل المشاهد.",
                    )
                }
            }
        }
    }

    private suspend fun runSceneGenerationInternal(context: Context, scene: EditableReferenceScene): Boolean {
        val st = _uiState.value
        val fullPrompt = ReferenceScriptSplitter.buildScenePrompt(
            scene = scene,
            characterAnchor = st.project.characterConsistencyAnchor,
            report = st.project.report,
        )
        val providerInfo = registry.findById(st.selectedProviderId)?.info
        val durationEstimate = SmartDurationResolver.resolve(
            prompt = scene.userEventText,
            provider = providerInfo,
            mode = scene.durationMode,
            manualDurationSec = scene.durationSec,
            dialogueText = scene.dialogueText,
            characterConsistencyNote = st.project.characterConsistencyAnchor,
            cameraPreset = scene.cameraPreset,
            transitionPreset = scene.transitionPreset,
        )
        val req = VideoGenRequest(
            prompt = fullPrompt,
            width = st.targetWidth,
            height = st.targetHeight,
            durationSeconds = durationEstimate.selectedSeconds,
            seed = st.project.lockedSeed,
            randomizeSeed = !st.project.lockSeedForConsistency,
            stylePreset = VideoStylePreset.CINEMATIC,
            characterConsistencyNote = st.project.characterConsistencyAnchor,
            useSmartDuration = durationEstimate.usesNativeApiAutoDuration,
            durationMode = scene.durationMode,
        )
        val hfToken = VideoStudioStore.loadOptionalHfToken(context)
        val outDir = File(VideoStudioStore.mediaDir(context), "ref_scenes").apply { mkdirs() }
        _uiState.update {
            it.copy(
                generatingSceneId = scene.id,
                activeProgress = VideoGenProgress.Submitting(scene.titleAr),
            )
        }
        val res = registry.generateWithFallback(
            preferredProviderId = st.selectedProviderId,
            request = req,
            outputDir = outDir,
            hfToken = hfToken,
            enableFallback = st.enableFallback,
            onProgress = { progress -> _uiState.update { it.copy(activeProgress = progress) } },
        )
        return res.fold(
            onSuccess = { generated ->
                updateScene(context, scene.id) {
                    it.copy(
                        generatedVideoPath = generated.localMp4File.absolutePath,
                        generatedProviderId = generated.providerId,
                        generatedProviderNameAr = generated.providerNameAr,
                        generatedWidth = generated.width,
                        generatedHeight = generated.height,
                        generatedDurationSec = generated.durationSeconds,
                        generatedHasAudio = generated.hasEmbeddedAudio,
                        lastErrorAr = "",
                    )
                }
                _uiState.update {
                    it.copy(
                        generatingSceneId = null,
                        activeProgress = null,
                        selectedProviderId = generated.providerId,
                        noticeAr = "تم توليد ${scene.titleAr} فعلياً (${generated.resolutionLabel}) عبر ${generated.providerNameAr}.",
                    )
                }
                true
            },
            onFailure = { ex ->
                if (ex is CancellationException) throw ex
                val msg = ex.message ?: "تعذر توليد المشهد."
                updateScene(context, scene.id) { it.copy(lastErrorAr = msg.take(220)) }
                _uiState.update {
                    it.copy(
                        generatingSceneId = null,
                        activeProgress = null,
                        errorAr = "فشل توليد ${scene.titleAr}: $msg",
                    )
                }
                false
            }
        )
    }

    fun stitchGeneratedScenes(context: Context) {
        val snap = _uiState.value
        val files = snap.project.editableScenes
            .filter { it.hasGeneratedVideo }
            .map { File(it.generatedVideoPath) }
            .filter { it.exists() }
        if (files.isEmpty()) {
            _uiState.update { it.copy(errorAr = "ولّد مشهداً واحداً على الأقل قبل الدمج والمعاينة النهائية.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isStitching = true, errorAr = null) }
            val outFile = File(VideoStudioStore.mediaDir(context), "lamma_ref_final_${UUID.randomUUID().toString().take(8)}.mp4")
            val outcome = ReferenceVideoStitcher.stitchSceneMp4s(files, outFile)
            updateAndPersist(context) { proj ->
                proj.copy(
                    finalStitchedVideoPath = outcome.outputFile?.absolutePath.orEmpty(),
                    stitchNoticeAr = outcome.messageAr,
                )
            }
            _uiState.update {
                it.copy(
                    isStitching = false,
                    noticeAr = if (!outcome.formatMismatch) outcome.messageAr else null,
                    errorAr = if (outcome.formatMismatch) outcome.messageAr else null,
                )
            }
        }
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update {
            it.copy(
                isAnalyzing = false,
                analysisStatusAr = "",
                generatingSceneId = null,
                isGeneratingSequence = false,
                activeProgress = null,
                noticeAr = "تم إلغاء العملية الحالية.",
            )
        }
    }

    private fun updateAndPersist(context: Context, transform: (ReferenceVideoProject) -> ReferenceVideoProject) {
        _uiState.update { st ->
            val updated = transform(st.project)
            ReferenceVideoStore.save(context, updated)
            st.copy(project = updated)
        }
    }

    override fun onCleared() {
        activeJob?.cancel()
        super.onCleared()
    }
}
