package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.video.ArabicMsaTtsService
import com.example.data.video.ArabicMsaVoices
import com.example.data.video.AudioSceneSegment
import com.example.data.video.CustomGradioVideoProvider
import com.example.data.video.DurationMode
import com.example.data.video.EngineVerificationStatus
import com.example.data.video.ExternalEndpointValidator
import com.example.data.video.ExternalEngineConfig
import com.example.data.video.ExternalEnginesStore
import com.example.data.video.ExternalVideoProvider
import com.example.data.video.GradioSseClient
import com.example.data.video.Ltx25ZeroGpuProvider
import com.example.data.video.LtxDistilledZeroGpuProvider
import com.example.data.video.ProviderHealth
import com.example.data.video.SmartDurationEstimate
import com.example.data.video.SmartDurationResolver
import com.example.data.video.VideoAspectPreset
import com.example.data.video.VideoGenProgress
import com.example.data.video.VideoGenRequest
import com.example.data.video.VideoProviderInfo
import com.example.data.video.VideoProviderRegistry
import com.example.data.video.VideoStudioProject
import com.example.data.video.VideoStudioStore
import com.example.data.video.VideoStylePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.UUID

enum class VideoStudioSubTab(val labelAr: String) {
    GENERATE("توليد الفيديو"),
    EXTERNAL_HUB("ربط خارجي"),
    AUDIO("الصوت الفصيح"),
    PROJECTS("المشاريع"),
}

enum class VideoEngineFilter(val labelAr: String) {
    ALL("الكل"),
    VERIFIED("مُثبتة MP4"),
    TEXT_TO_VIDEO("نص←فيديو (T2V)"),
    LTX("عائلة LTX"),
    WAN_I2V("Wan (I2V)"),
    EXTERNAL("خارجية"),
}

data class VideoStudioUiState(
    val activeSubTab: VideoStudioSubTab = VideoStudioSubTab.GENERATE,
    val activeProjectId: String = UUID.randomUUID().toString().take(12),
    val projectTitle: String = "مشروع فيديو جديد",
    val prompt: String = "",
    val negativePrompt: String = VideoGenRequest.DEFAULT_NEGATIVE_PROMPT,
    val selectedPreset: VideoAspectPreset = VideoAspectPreset.LANDSCAPE,
    val selectedStylePreset: VideoStylePreset = VideoStylePreset.CINEMATIC,
    val characterConsistencyNote: String = "",
    val engineFilter: VideoEngineFilter = VideoEngineFilter.ALL,
    val engineSearchQuery: String = "",
    val externalEngines: List<ExternalEngineConfig> = emptyList(),
    val busyExternalEngineId: String? = null,
    val durationMode: DurationMode = DurationMode.AUTO_SMART,
    val durationSeconds: Float = 2.0f,
    val guidanceScale: Float = 1.0f,
    val improveTexture: Boolean = true,
    val randomizeSeed: Boolean = true,
    val seedText: String = "42",
    val enableFallback: Boolean = true,
    val selectedProviderId: String = Ltx25ZeroGpuProvider.PROVIDER_ID,
    val providers: List<VideoProviderInfo> = emptyList(),
    val providerHealth: Map<String, ProviderHealth> = emptyMap(),
    val verifiedProviderIds: Set<String> = setOf(
        Ltx25ZeroGpuProvider.PROVIDER_ID,
        LtxDistilledZeroGpuProvider.PROVIDER_ID,
    ),
    val quotaExhaustedProviderIds: Set<String> = setOf(
        "alexnasa_ltx2_turbo",
        "modelscope_t2v",
        "anyflow2_video",
        "kandinsky6_lite",
    ),
    val lastProviderFailureNotes: Map<String, String> = emptyMap(),
    val ttsHealth: ProviderHealth? = null,
    val isCheckingHealth: Boolean = false,
    val isGeneratingVideo: Boolean = false,
    val videoProgress: VideoGenProgress? = null,
    val lastVideoEngineLabel: String = "",
    val lastVideoResolutionLabel: String = "",
    val lastDecodedWidth: Int = 0,
    val lastDecodedHeight: Int = 0,
    val lastDecodedDurationSec: Float = 0f,
    val lastVideoElapsedSec: Int = 0,
    val rawVideoPath: String = "",
    val finalMuxedVideoPath: String = "",
    // Arabic MSA Audio state
    val selectedVoiceId: String = ArabicMsaVoices.DEFAULT_MALE.id,
    val speechRatePercent: Int = 0,
    val pitchHz: Int = 0,
    val scenes: List<AudioSceneSegment> = listOf(
        AudioSceneSegment(
            titleAr = "المشهد الأول",
            text = "",
            startOffsetSec = 0f,
        )
    ),
    val isGeneratingAudio: Boolean = false,
    val isMuxing: Boolean = false,
    val audioStatusText: String = "",
    val lastAudioEngineLabel: String = "",
    val previewAudioPath: String = "",
    val previewAudioDurationMs: Long = 0L,
    // Saved projects & settings
    val savedProjects: List<VideoStudioProject> = emptyList(),
    val hasHfToken: Boolean = false,
    val customProviderUrl: String = "",
    val lastErrorAr: String? = null,
    val statusNoticeAr: String? = null,
) {
    val activePlayableVideoPath: String
        get() = finalMuxedVideoPath.takeIf { it.isNotBlank() && File(it).exists() }
            ?: rawVideoPath.takeIf { it.isNotBlank() && File(it).exists() }
            ?: ""

    val activeProviderInfo: VideoProviderInfo?
        get() = providers.firstOrNull { it.id == selectedProviderId }

    val smartDurationEstimate: SmartDurationEstimate
        get() = SmartDurationResolver.resolve(
            prompt = prompt,
            provider = activeProviderInfo,
            mode = durationMode,
            manualDurationSec = durationSeconds,
            characterConsistencyNote = characterConsistencyNote,
            stylePreset = selectedStylePreset,
        )
}

class VideoStudioViewModel(
    private val registry: VideoProviderRegistry = VideoProviderRegistry(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VideoStudioUiState(providers = registry.all().map { it.info })
    )
    val uiState: StateFlow<VideoStudioUiState> = _uiState.asStateFlow()

    private var videoJob: Job? = null
    private var audioJob: Job? = null
    private var hydrated = false

    fun hydrate(context: Context) {
        if (hydrated) return
        hydrated = true
        val saved = VideoStudioStore.loadProjects(context)
        val hasToken = VideoStudioStore.hasHfToken(context)
        val customUrl = VideoStudioStore.loadCustomProviderUrl(context)
        if (GradioSseClient.isSafeHttpsUrl(customUrl)) {
            registerCustomTunnel(customUrl)
        }
        val externalList = ExternalEnginesStore.loadEngines(context)
        syncExternalProvidersIntoRegistry(context, externalList)
        val verifiedFromExt = externalList.filter { it.enabled && it.mp4Verified }.map { it.providerId }.toSet()
        _uiState.update { st ->
            st.copy(
                providers = registry.all().map { p -> p.info },
                externalEngines = externalList,
                verifiedProviderIds = st.verifiedProviderIds + verifiedFromExt,
                savedProjects = saved,
                hasHfToken = hasToken,
                customProviderUrl = customUrl,
            )
        }
        checkAllProvidersHealth()
    }

    fun selectSubTab(tab: VideoStudioSubTab) = _uiState.update { it.copy(activeSubTab = tab) }
    fun updateProjectTitle(v: String) = _uiState.update { it.copy(projectTitle = v.take(60)) }
    fun updatePrompt(v: String) = _uiState.update { it.copy(prompt = v.take(800), lastErrorAr = null) }
    fun updateNegativePrompt(v: String) = _uiState.update { it.copy(negativePrompt = v.take(400)) }
    fun selectPreset(preset: VideoAspectPreset) = _uiState.update { it.copy(selectedPreset = preset) }
    fun selectStylePreset(style: VideoStylePreset) = _uiState.update { it.copy(selectedStylePreset = style) }
    fun updateCharacterNote(v: String) = _uiState.update { it.copy(characterConsistencyNote = v.take(260)) }
    fun selectEngineFilter(filter: VideoEngineFilter) = _uiState.update { it.copy(engineFilter = filter) }
    fun updateEngineSearchQuery(q: String) = _uiState.update { it.copy(engineSearchQuery = q.take(60)) }
    fun selectDurationMode(mode: DurationMode) = _uiState.update { state ->
        val syncedDuration = if (mode == DurationMode.MANUAL) {
            state.smartDurationEstimate.selectedSeconds
        } else {
            state.durationSeconds
        }
        state.copy(durationMode = mode, durationSeconds = syncedDuration)
    }
    fun updateDuration(sec: Float) = _uiState.update { state ->
        val minBound = state.activeProviderInfo?.minDurationSec ?: 0.5f
        val maxBound = state.activeProviderInfo?.maxDurationSec ?: 10.0f
        state.copy(
            durationMode = DurationMode.MANUAL,
            durationSeconds = sec.coerceIn(minBound, maxBound.coerceAtLeast(minBound)),
        )
    }
    fun updateGuidance(v: Float) = _uiState.update { it.copy(guidanceScale = v.coerceIn(1.0f, 5.0f)) }
    fun toggleImproveTexture(v: Boolean) = _uiState.update { it.copy(improveTexture = v) }
    fun toggleRandomizeSeed(v: Boolean) = _uiState.update { it.copy(randomizeSeed = v) }
    fun updateSeedText(v: String) = _uiState.update { it.copy(seedText = v.filter { ch -> ch.isDigit() }.take(12)) }
    fun toggleFallback(v: Boolean) = _uiState.update { it.copy(enableFallback = v) }
    fun selectProvider(id: String) = _uiState.update { state ->
        val chosen = state.providers.firstOrNull { it.id == id }
        val notice = when {
            chosen == null -> null
            chosen.requiresInputImage -> "ملاحظة: محرك ${chosen.displayNameAr} يعمل بنمط I2V ويتطلب صورة مرجعية، ولا ينفّذ نص←فيديو مباشرة."
            id in state.quotaExhaustedProviderIds -> "ملاحظة: نفدت حصة ${chosen.displayNameAr} سابقاً. يمكنك إضافة HF Token مجاني أو اختيار محرك متاح."
            else -> "تم اختيار المحرك: ${chosen.displayNameAr}"
        }
        state.copy(selectedProviderId = id, statusNoticeAr = notice)
    }

    fun selectNextAvailableT2vEngine() {
        _uiState.update { state ->
            val currentId = state.selectedProviderId
            val candidate = state.providers.firstOrNull {
                it.id != currentId &&
                    it.supportsTextToVideo &&
                    !it.requiresInputImage &&
                    it.id in state.verifiedProviderIds &&
                    it.id !in state.quotaExhaustedProviderIds
            } ?: state.providers.firstOrNull {
                it.id != currentId &&
                    it.supportsTextToVideo &&
                    !it.requiresInputImage &&
                    it.id !in state.quotaExhaustedProviderIds
            }
            if (candidate != null) {
                state.copy(
                    selectedProviderId = candidate.id,
                    statusNoticeAr = "تم التبديل إلى المحرك المتاح: ${candidate.displayNameAr}",
                )
            } else {
                state.copy(statusNoticeAr = "جميع محركات T2V المجانية مستهلكة حالياً؛ انتظر تجدد حصة ZeroGPU أو أضف HF Token مجانياً.")
            }
        }
    }

    fun selectVoice(id: String) = _uiState.update { it.copy(selectedVoiceId = id) }
    fun updateSpeechRate(v: Int) = _uiState.update { it.copy(speechRatePercent = v.coerceIn(-40, 40)) }
    fun updatePitch(v: Int) = _uiState.update { it.copy(pitchHz = v.coerceIn(-15, 15)) }
    fun clearError() = _uiState.update { it.copy(lastErrorAr = null) }
    fun clearNotice() = _uiState.update { it.copy(statusNoticeAr = null) }

    fun addScene() {
        _uiState.update { state ->
            if (state.scenes.size >= 8) return@update state.copy(statusNoticeAr = "الحد الأقصى 8 مشاهد لكل مشروع.")
            val nextIdx = state.scenes.size + 1
            val suggestedOffset = (state.scenes.lastOrNull()?.startOffsetSec ?: 0f) + 2f
            state.copy(
                scenes = state.scenes + AudioSceneSegment(
                    titleAr = "المشهد $nextIdx",
                    text = "",
                    startOffsetSec = suggestedOffset.coerceAtMost(90f),
                )
            )
        }
    }

    fun updateSceneText(id: String, text: String) {
        _uiState.update { state ->
            state.copy(scenes = state.scenes.map { if (it.id == id) it.copy(text = text.take(500)) else it })
        }
    }

    fun updateSceneOffset(id: String, offsetSec: Float) {
        _uiState.update { state ->
            state.copy(
                scenes = state.scenes.map {
                    if (it.id == id) it.copy(startOffsetSec = offsetSec.coerceIn(0f, 90f)) else it
                }
            )
        }
    }

    fun removeScene(id: String) {
        _uiState.update { state ->
            if (state.scenes.size <= 1) return@update state
            state.copy(scenes = state.scenes.filterNot { it.id == id })
        }
    }

    fun checkAllProvidersHealth() {
        if (_uiState.value.isCheckingHealth) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingHealth = true) }
            val allProviders = registry.all()
            val results = mutableMapOf<String, ProviderHealth>()
            // Probe in gentle parallel batches of 5 so all 20 spaces respond swiftly.
            for (chunk in allProviders.chunked(5)) {
                val batchResults = coroutineScope {
                    chunk.map { provider ->
                        async { provider.info.id to provider.checkHealth() }
                    }.awaitAll()
                }
                batchResults.forEach { (id, health) -> results[id] = health }
            }
            val ttsHealth = ArabicMsaTtsService.checkCloudTtsHealth()
            _uiState.update {
                it.copy(
                    isCheckingHealth = false,
                    providerHealth = results,
                    ttsHealth = ttsHealth,
                )
            }
        }
    }

    fun generateVideo(context: Context) {
        val snap = _uiState.value
        if (snap.isGeneratingVideo) return
        if (snap.prompt.isBlank()) {
            _uiState.update { it.copy(lastErrorAr = "يرجى إدخال وصف المشهد باللغة الإنجليزية أو العربية أولاً.") }
            return
        }
        val parsedSeed = snap.seedText.toLongOrNull() ?: 42L
        val durationEstimate = snap.smartDurationEstimate
        val req = VideoGenRequest(
            prompt = snap.prompt.trim(),
            negativePrompt = snap.negativePrompt.trim(),
            width = snap.selectedPreset.width,
            height = snap.selectedPreset.height,
            durationSeconds = durationEstimate.selectedSeconds,
            seed = parsedSeed,
            randomizeSeed = snap.randomizeSeed,
            guidanceScale = snap.guidanceScale,
            improveTexture = snap.improveTexture,
            stylePreset = snap.selectedStylePreset,
            characterConsistencyNote = snap.characterConsistencyNote,
            useSmartDuration = durationEstimate.usesNativeApiAutoDuration,
            durationMode = snap.durationMode,
        )
        val hfToken = VideoStudioStore.loadOptionalHfToken(context)
        val outDir = VideoStudioStore.mediaDir(context)

        videoJob?.cancel()
        videoJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingVideo = true,
                    lastErrorAr = null,
                    statusNoticeAr = null,
                    videoProgress = VideoGenProgress.Submitting(
                        registry.findById(snap.selectedProviderId)?.info?.displayNameAr ?: "LTX-2.5"
                    ),
                )
            }
            try {
                val res = registry.generateWithFallback(
                    preferredProviderId = snap.selectedProviderId,
                    request = req,
                    outputDir = outDir,
                    hfToken = hfToken,
                    enableFallback = snap.enableFallback,
                    onProgress = { progress ->
                        _uiState.update { it.copy(videoProgress = progress) }
                    },
                    onEngineFailed = { failedId, isQuota, reason ->
                        _uiState.update { st ->
                            st.copy(
                                quotaExhaustedProviderIds = if (isQuota) st.quotaExhaustedProviderIds + failedId else st.quotaExhaustedProviderIds,
                                lastProviderFailureNotes = st.lastProviderFailureNotes + (failedId to reason.take(140)),
                            )
                        }
                    },
                )
                res.onSuccess { generated ->
                    _uiState.update { state ->
                        val audioTag = if (generated.hasEmbeddedAudio) " + صوت مدمج" else ""
                        state.copy(
                            isGeneratingVideo = false,
                            videoProgress = null,
                            rawVideoPath = generated.localMp4File.absolutePath,
                            finalMuxedVideoPath = "", // reset stale muxed file when new video is generated
                            lastVideoEngineLabel = generated.providerNameAr,
                            lastVideoResolutionLabel = generated.resolutionLabel,
                            lastDecodedWidth = generated.width,
                            lastDecodedHeight = generated.height,
                            lastDecodedDurationSec = generated.durationSeconds,
                            lastVideoElapsedSec = (generated.elapsedMs / 1000L).toInt(),
                            selectedProviderId = generated.providerId,
                            verifiedProviderIds = state.verifiedProviderIds + generated.providerId,
                            quotaExhaustedProviderIds = state.quotaExhaustedProviderIds - generated.providerId,
                            lastProviderFailureNotes = state.lastProviderFailureNotes - generated.providerId,
                            statusNoticeAr = "تم توليد الفيديو فعلياً عبر ${generated.providerNameAr} (${generated.resolutionLabel}$audioTag).",
                        )
                    }
                    persistCurrentProject(context)
                }.onFailure { ex ->
                    _uiState.update {
                        it.copy(
                            isGeneratingVideo = false,
                            videoProgress = null,
                            lastErrorAr = ex.message ?: "تعذر توليد الفيديو.",
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isGeneratingVideo = false,
                        videoProgress = null,
                        statusNoticeAr = "تم إلغاء طلب توليد الفيديو.",
                    )
                }
            }
        }
    }

    fun cancelVideoGeneration() {
        videoJob?.cancel()
        videoJob = null
        _uiState.update {
            it.copy(
                isGeneratingVideo = false,
                videoProgress = null,
                statusNoticeAr = "تم إلغاء توليد الفيديو.",
            )
        }
    }

    fun synthesizeArabicAudio(context: Context) {
        val snap = _uiState.value
        if (snap.isGeneratingAudio || snap.isMuxing) return
        val hasText = snap.scenes.any { it.text.isNotBlank() }
        if (!hasText) {
            _uiState.update { it.copy(lastErrorAr = "أدخل نص التعليق الصوتي باللغة العربية الفصحى في مشهد واحد على الأقل.") }
            return
        }
        val voice = ArabicMsaVoices.findById(snap.selectedVoiceId)
        val outDir = VideoStudioStore.mediaDir(context)

        audioJob?.cancel()
        audioJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingAudio = true,
                    lastErrorAr = null,
                    audioStatusText = "جاري تحضير الصوت الفصيح (${voice.displayNameAr})...",
                )
            }
            try {
                val res = if (snap.scenes.count { it.text.isNotBlank() } == 1) {
                    val only = snap.scenes.first { it.text.isNotBlank() }
                    ArabicMsaTtsService.synthesizeSingleClip(
                        context = context,
                        text = only.text,
                        voice = voice,
                        speechRatePercent = snap.speechRatePercent,
                        pitchHz = snap.pitchHz,
                        outputDir = outDir,
                    )
                } else {
                    ArabicMsaTtsService.synthesizeSyncedScenesToWav(
                        context = context,
                        scenes = snap.scenes,
                        voice = voice,
                        speechRatePercent = snap.speechRatePercent,
                        pitchHz = snap.pitchHz,
                        outputDir = outDir,
                        onStatus = { status -> _uiState.update { it.copy(audioStatusText = status) } },
                    )
                }
                res.onSuccess { audio ->
                    _uiState.update {
                        it.copy(
                            isGeneratingAudio = false,
                            audioStatusText = "",
                            previewAudioPath = audio.localAudioFile.absolutePath,
                            previewAudioDurationMs = audio.durationMs,
                            lastAudioEngineLabel = "${audio.engineNameAr} • ${audio.voiceLabelAr}",
                            statusNoticeAr = "تم توليد التعليق الصوتي الفصيح بنجاح (${audio.formatLabel}). اضغط معاينة أو دمج مع الفيديو.",
                        )
                    }
                    persistCurrentProject(context)
                }.onFailure { ex ->
                    _uiState.update {
                        it.copy(
                            isGeneratingAudio = false,
                            audioStatusText = "",
                            lastErrorAr = ex.message ?: "تعذر توليد الصوت العربي الفصيح.",
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isGeneratingAudio = false,
                        audioStatusText = "",
                        statusNoticeAr = "تم إلغاء توليد الصوت.",
                    )
                }
            }
        }
    }

    fun mergeAudioWithVideo(context: Context) {
        val snap = _uiState.value
        if (snap.isMuxing || snap.isGeneratingAudio) return
        val rawFile = File(snap.rawVideoPath)
        if (snap.rawVideoPath.isBlank() || !rawFile.exists()) {
            _uiState.update { it.copy(lastErrorAr = "ولّد فيديو أولاً من تبويب (توليد الفيديو) قبل الدمج الصوتي.") }
            return
        }
        val audioFile = File(snap.previewAudioPath)
        if (snap.previewAudioPath.isBlank() || !audioFile.exists()) {
            _uiState.update { it.copy(lastErrorAr = "ولّد التعليق الصوتي الفصيح أولاً ثم اضغط دمج.") }
            return
        }
        val outFile = File(VideoStudioStore.mediaDir(context), "lamma_final_${UUID.randomUUID().toString().take(8)}.mp4")
        viewModelScope.launch {
            _uiState.update { it.copy(isMuxing = true, lastErrorAr = null, audioStatusText = "جاري دمج الصوت الفصيح بصيغة AAC مع MP4...") }
            val res = ArabicMsaTtsService.muxVideoWithAudioToAacMp4(rawFile, audioFile, outFile)
            res.onSuccess { muxed ->
                _uiState.update {
                    it.copy(
                        isMuxing = false,
                        audioStatusText = "",
                        finalMuxedVideoPath = muxed.absolutePath,
                        statusNoticeAr = "تم دمج الصوت الفصيح (AAC) مع الفيديو MP4 بنجاح! يمكنك تشغيله أو تصديره الآن.",
                    )
                }
                persistCurrentProject(context)
            }.onFailure { ex ->
                _uiState.update {
                    it.copy(
                        isMuxing = false,
                        audioStatusText = "",
                        lastErrorAr = "تعذر دمج الصوت مع الفيديو: ${ex.message ?: "خطأ غير معروف"}",
                    )
                }
            }
        }
    }

    fun persistCurrentProject(context: Context) {
        val snap = _uiState.value
        val project = VideoStudioProject(
            id = snap.activeProjectId,
            title = snap.projectTitle.ifBlank { "مشروع فيديو جديد" },
            prompt = snap.prompt,
            negativePrompt = snap.negativePrompt,
            width = snap.selectedPreset.width,
            height = snap.selectedPreset.height,
            durationSeconds = snap.durationSeconds,
            videoProviderId = snap.selectedProviderId,
            videoEngineLabel = snap.lastVideoEngineLabel,
            rawVideoPath = snap.rawVideoPath,
            voiceAudioPath = snap.previewAudioPath,
            finalMuxedVideoPath = snap.finalMuxedVideoPath,
            audioEngineLabel = snap.lastAudioEngineLabel,
            selectedVoiceId = snap.selectedVoiceId,
            speechRatePercent = snap.speechRatePercent,
            pitchHz = snap.pitchHz,
            scenes = snap.scenes,
            stylePresetId = snap.selectedStylePreset.id,
            characterNote = snap.characterConsistencyNote,
            actualWidth = snap.lastDecodedWidth,
            actualHeight = snap.lastDecodedHeight,
            actualDurationSec = snap.lastDecodedDurationSec,
            durationModeId = snap.durationMode.id,
        )
        val updated = VideoStudioStore.saveProject(context, project)
        _uiState.update { it.copy(savedProjects = updated) }
    }

    fun loadProjectIntoStudio(project: VideoStudioProject) {
        _uiState.update {
            it.copy(
                activeSubTab = VideoStudioSubTab.GENERATE,
                activeProjectId = project.id,
                projectTitle = project.title,
                prompt = project.prompt,
                negativePrompt = project.negativePrompt,
                selectedPreset = VideoAspectPreset.fromDims(project.width, project.height),
                selectedStylePreset = VideoStylePreset.fromId(project.stylePresetId),
                characterConsistencyNote = project.characterNote,
                durationMode = DurationMode.fromId(project.durationModeId),
                durationSeconds = project.durationSeconds,
                selectedProviderId = project.videoProviderId,
                lastVideoEngineLabel = project.videoEngineLabel,
                lastVideoResolutionLabel = project.displayResolutionLabel,
                lastDecodedWidth = project.actualWidth,
                lastDecodedHeight = project.actualHeight,
                lastDecodedDurationSec = project.actualDurationSec,
                rawVideoPath = project.rawVideoPath,
                previewAudioPath = project.voiceAudioPath,
                finalMuxedVideoPath = project.finalMuxedVideoPath,
                lastAudioEngineLabel = project.audioEngineLabel,
                selectedVoiceId = project.selectedVoiceId,
                speechRatePercent = project.speechRatePercent,
                pitchHz = project.pitchHz,
                scenes = project.scenes.ifEmpty { listOf(AudioSceneSegment()) },
                statusNoticeAr = "تم فتح المشروع: ${project.title}",
            )
        }
    }

    fun startNewProject() {
        _uiState.update { state ->
            VideoStudioUiState(
                providers = state.providers,
                providerHealth = state.providerHealth,
                verifiedProviderIds = state.verifiedProviderIds,
                quotaExhaustedProviderIds = state.quotaExhaustedProviderIds,
                lastProviderFailureNotes = state.lastProviderFailureNotes,
                externalEngines = state.externalEngines,
                ttsHealth = state.ttsHealth,
                savedProjects = state.savedProjects,
                hasHfToken = state.hasHfToken,
                customProviderUrl = state.customProviderUrl,
                statusNoticeAr = "تم إنشاء مشروع فيديو جديد.",
            )
        }
    }

    fun deleteProject(context: Context, projectId: String) {
        val remaining = VideoStudioStore.deleteProject(context, projectId)
        _uiState.update { state ->
            val cleared = if (state.activeProjectId == projectId) {
                state.copy(rawVideoPath = "", finalMuxedVideoPath = "", previewAudioPath = "", activeProjectId = UUID.randomUUID().toString().take(12))
            } else {
                state
            }
            cleared.copy(savedProjects = remaining, statusNoticeAr = "تم حذف المشروع وملفاته المحلية.")
        }
    }

    fun exportVideoToUri(context: Context, srcFile: File, targetUri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    require(srcFile.exists()) { "ملف الفيديو غير موجود." }
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        srcFile.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("تعذر فتح وجهة الحفظ المختارة.")
                }
            }
            res.onSuccess {
                _uiState.update { it.copy(statusNoticeAr = "تم تصدير الفيديو MP4 بنجاح إلى الموقع الذي اخترته.") }
            }.onFailure { ex ->
                _uiState.update { it.copy(lastErrorAr = "تعذر التصدير: ${ex.message ?: "خطأ"}") }
            }
        }
    }

    fun saveOptionalHfToken(context: Context, token: String) {
        VideoStudioStore.saveOptionalHfToken(context, token)
            .onSuccess {
                val has = token.trim().isNotEmpty()
                _uiState.update {
                    it.copy(
                        hasHfToken = has,
                        statusNoticeAr = if (has) "تم حفظ رمز HF محلياً بأمان (Keystore)." else "تم حذف رمز HF المحلي.",
                    )
                }
            }
            .onFailure { ex ->
                _uiState.update { it.copy(lastErrorAr = "تعذر حفظ الرمز بأمان: ${ex.message}") }
            }
    }

    fun saveCustomProviderUrl(context: Context, rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isNotEmpty() && !GradioSseClient.isSafeHttpsUrl(trimmed)) {
            _uiState.update { it.copy(lastErrorAr = "رابط المحرك المخصّص يجب أن يبدأ بـ https://") }
            return
        }
        VideoStudioStore.saveCustomProviderUrl(context, trimmed)
        if (trimmed.isNotEmpty()) {
            registerCustomTunnel(trimmed)
        }
        _uiState.update {
            it.copy(
                customProviderUrl = trimmed,
                providers = registry.all().map { p -> p.info },
                statusNoticeAr = if (trimmed.isNotEmpty()) "تم تسجيل المحرك المخصّص في نظام Multi-Provider." else "تم مسح رابط المحرك المخصّص.",
            )
        }
    }

    private fun registerCustomTunnel(url: String) {
        registry.register(
            CustomGradioVideoProvider(
                id = "custom_wan_or_gradio",
                displayNameAr = "محرك خارجي مخصّص (Wan/Gradio)",
                engineModel = "custom-https-gradio",
                customBaseUrl = url,
                endpointName = "predict",
                payloadBuilder = { req ->
                    JSONArray()
                        .put(req.prompt)
                        .put(req.negativePrompt)
                        .put(req.width)
                        .put(req.height)
                        .put(req.durationSeconds.toDouble())
                },
            )
        )
    }

    fun saveExternalEngine(context: Context, config: ExternalEngineConfig, plainApiKey: String?) {
        if (config.name.isBlank()) {
            _uiState.update { it.copy(lastErrorAr = "أدخل اسم المحرك الخارجي أولاً.") }
            return
        }
        val validation = ExternalEndpointValidator.validateEndpoint(config.endpointUrl, config.connectionType)
        if (!validation.valid) {
            _uiState.update { it.copy(lastErrorAr = validation.errorAr) }
            return
        }
        if (!plainApiKey.isNullOrBlank()) {
            ExternalEnginesStore.saveApiKey(context, config.id, plainApiKey)
                .onFailure { ex ->
                    _uiState.update { it.copy(lastErrorAr = "تعذر تشفير المفتاح محلياً: ${ex.message}") }
                    return
                }
        }
        val normalized = config.copy(
            endpointUrl = validation.normalizedTarget,
            apiEndpointName = ExternalEndpointValidator.sanitizeEndpointName(config.apiEndpointName, "predict"),
            hasApiKey = config.hasApiKey || !plainApiKey.isNullOrBlank(),
        )
        val updated = ExternalEnginesStore.upsertEngine(context, normalized)
        syncExternalProvidersIntoRegistry(context, updated)
        _uiState.update {
            it.copy(
                externalEngines = updated,
                providers = registry.all().map { p -> p.info },
                lastErrorAr = null,
                statusNoticeAr = "تم حفظ المحرك الخارجي «${normalized.name}». اضغط (اختبار الاتصال) للتحقق الفعلي.",
            )
        }
    }

    fun setExternalEngineEnabled(context: Context, engineId: String, enabled: Boolean) {
        val updated = ExternalEnginesStore.setEnabled(context, engineId, enabled)
        syncExternalProvidersIntoRegistry(context, updated)
        _uiState.update {
            it.copy(
                externalEngines = updated,
                providers = registry.all().map { p -> p.info },
                statusNoticeAr = if (enabled) "تم تفعيل المحرك الخارجي وإدراجه في الكتالوج." else "تم إيقاف المحرك الخارجي.",
            )
        }
    }

    fun deleteExternalEngine(context: Context, engineId: String) {
        val providerId = "external_$engineId"
        val updated = ExternalEnginesStore.deleteEngine(context, engineId)
        syncExternalProvidersIntoRegistry(context, updated)
        _uiState.update { st ->
            st.copy(
                externalEngines = updated,
                providers = registry.all().map { p -> p.info },
                verifiedProviderIds = st.verifiedProviderIds - providerId,
                quotaExhaustedProviderIds = st.quotaExhaustedProviderIds - providerId,
                selectedProviderId = if (st.selectedProviderId == providerId) Ltx25ZeroGpuProvider.PROVIDER_ID else st.selectedProviderId,
                statusNoticeAr = "تم حذف ربط المحرك الخارجي ومفتاحه المشفّر.",
            )
        }
    }

    fun useExternalEngineInStudio(config: ExternalEngineConfig) {
        _uiState.update {
            it.copy(
                selectedProviderId = config.providerId,
                activeSubTab = VideoStudioSubTab.GENERATE,
                statusNoticeAr = "تم اختيار المحرك الخارجي «${config.name}» للاستخدام في الاستوديو.",
            )
        }
    }

    fun testExternalEngineConnection(context: Context, config: ExternalEngineConfig) {
        if (_uiState.value.busyExternalEngineId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyExternalEngineId = config.id, lastErrorAr = null) }
            val provider = ExternalVideoProvider(
                config = config,
                apiKeyProvider = { ExternalEnginesStore.loadApiKey(context, config.id) },
            )
            val check = provider.testConnection(ExternalEnginesStore.loadApiKey(context, config.id))
            val updated = ExternalEnginesStore.updateVerification(
                context = context,
                engineId = config.id,
                connectionVerified = check.ok,
                statusAr = check.messageAr,
            )
            syncExternalProvidersIntoRegistry(context, updated)
            _uiState.update { st ->
                st.copy(
                    busyExternalEngineId = null,
                    externalEngines = updated,
                    providers = registry.all().map { p -> p.info },
                    quotaExhaustedProviderIds = if (check.isQuotaExhausted) {
                        st.quotaExhaustedProviderIds + config.providerId
                    } else {
                        st.quotaExhaustedProviderIds - config.providerId
                    },
                    statusNoticeAr = if (check.ok) check.messageAr else null,
                    lastErrorAr = if (!check.ok) check.messageAr else null,
                )
            }
        }
    }

    fun testExternalEngineVideoGeneration(context: Context, config: ExternalEngineConfig) {
        if (_uiState.value.busyExternalEngineId != null || _uiState.value.isGeneratingVideo) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    busyExternalEngineId = config.id,
                    lastErrorAr = null,
                    statusNoticeAr = "جاري اختبار توليد MP4 فعلي عبر «${config.name}»...",
                )
            }
            val provider = ExternalVideoProvider(
                config = config,
                apiKeyProvider = { ExternalEnginesStore.loadApiKey(context, config.id) },
            )
            val res = provider.generateVideo(
                request = VideoGenRequest(
                    prompt = "Cinematic golden sunset over calm ocean waves, smooth natural motion",
                    width = 704,
                    height = 512,
                    durationSeconds = 2.0f,
                ),
                outputDir = VideoStudioStore.mediaDir(context),
                hfToken = ExternalEnginesStore.loadApiKey(context, config.id),
            )
            res.onSuccess { generated ->
                val note = "MP4 مُثبت فعلياً (${generated.resolutionLabel}, ${String.format(java.util.Locale.US, "%.1f", generated.durationSeconds)} ث)."
                val updated = ExternalEnginesStore.updateVerification(
                    context = context,
                    engineId = config.id,
                    connectionVerified = true,
                    mp4Verified = true,
                    statusAr = note,
                    actualWidth = generated.width,
                    actualHeight = generated.height,
                    actualDurationSec = generated.durationSeconds,
                )
                syncExternalProvidersIntoRegistry(context, updated)
                _uiState.update { st ->
                    st.copy(
                        busyExternalEngineId = null,
                        externalEngines = updated,
                        providers = registry.all().map { p -> p.info },
                        verifiedProviderIds = st.verifiedProviderIds + config.providerId,
                        quotaExhaustedProviderIds = st.quotaExhaustedProviderIds - config.providerId,
                        rawVideoPath = generated.localMp4File.absolutePath,
                        finalMuxedVideoPath = "",
                        lastVideoEngineLabel = generated.providerNameAr,
                        lastVideoResolutionLabel = generated.resolutionLabel,
                        lastDecodedWidth = generated.width,
                        lastDecodedHeight = generated.height,
                        lastDecodedDurationSec = generated.durationSeconds,
                        statusNoticeAr = "نجح اختبار توليد MP4 عبر «${config.name}» (${generated.resolutionLabel})!",
                    )
                }
            }.onFailure { ex ->
                val msg = ex.message ?: "فشل اختبار توليد الفيديو."
                val isQuota = GradioSseClient.isQuotaError(msg)
                val updated = ExternalEnginesStore.updateVerification(
                    context = context,
                    engineId = config.id,
                    mp4Verified = false,
                    statusAr = msg,
                )
                syncExternalProvidersIntoRegistry(context, updated)
                _uiState.update { st ->
                    st.copy(
                        busyExternalEngineId = null,
                        externalEngines = updated,
                        providers = registry.all().map { p -> p.info },
                        quotaExhaustedProviderIds = if (isQuota) st.quotaExhaustedProviderIds + config.providerId else st.quotaExhaustedProviderIds,
                        lastErrorAr = msg,
                    )
                }
            }
        }
    }

    private fun syncExternalProvidersIntoRegistry(
        context: Context,
        list: List<ExternalEngineConfig>,
    ) {
        val enabled = list.filter { it.enabled }
        val activeExternalIds = enabled.map { it.providerId }.toSet()
        registry.all()
            .map { it.info.id }
            .filter { it.startsWith("external_") && it !in activeExternalIds }
            .forEach { staleId -> registry.unregister(staleId) }
        enabled.forEach { cfg ->
            registry.register(
                ExternalVideoProvider(
                    config = cfg,
                    apiKeyProvider = { ExternalEnginesStore.loadApiKey(context, cfg.id) },
                )
            )
        }
    }

    override fun onCleared() {
        videoJob?.cancel()
        audioJob?.cancel()
        super.onCleared()
    }
}
