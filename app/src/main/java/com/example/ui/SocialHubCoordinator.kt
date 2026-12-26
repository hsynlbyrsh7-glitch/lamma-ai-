package com.example.ui

import android.content.Context
import android.net.Uri
import com.example.data.DialectMode
import com.example.data.LammaAiService
import com.example.data.LammaPlatformRepository
import com.example.data.LammaTaskWorker
import com.example.data.MemoryItem
import com.example.data.SocialApprovalItem
import com.example.data.SocialApprovalStatus
import com.example.data.SocialApprovalStore
import com.example.data.SocialComplianceHelper
import com.example.data.SocialConnectionRecord
import com.example.data.SocialConnectionStatus
import com.example.data.SocialDraftStatus
import com.example.data.SocialHubSubTab
import com.example.data.SocialMediaRenderer
import com.example.data.SocialPlatform
import com.example.data.SocialStepStatus
import com.example.data.SocialStudioSpec
import com.example.data.SocialTeamAiService
import com.example.data.SocialTeamEngine
import com.example.data.SocialTeamRunState
import com.example.data.SocialTeamStepResult
import com.example.data.TaskKind
import com.example.data.TaskReportEvaluator
import com.example.data.TaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class SocialHubUiState(
    val activeSubTab: SocialHubSubTab = SocialHubSubTab.ACCOUNTS,
    val teamRun: SocialTeamRunState = SocialTeamRunState(),
    val studioSpec: SocialStudioSpec = SocialStudioSpec(),
    val isRenderingStudio: Boolean = false,
    val studioRenderProgressPct: Int = 0,
    val studioPosterPath: String = "",
    val studioVideoPath: String = "",
    val studioAudioIncluded: Boolean = false,
    val studioAudioNoteAr: String = "",
    val approvalQueue: List<SocialApprovalItem> = emptyList(),
    val statusNoteAr: String = "",
)

/**
 * Unified coordinator for the 4-in-1 Social Management Hub:
 * Accounts, 8-Agent Automated Team, Real Design & MP4 Video Studio,
 * and Owner-Approved Publishing & Follow-up Queue.
 */
class SocialHubCoordinator(
    private val scope: CoroutineScope,
    private val platformRepo: LammaPlatformRepository,
    private val aiService: LammaAiService,
    private val currentUserId: String,
    private val onToast: (String) -> Unit,
) {
    private val teamAi = SocialTeamAiService(aiService)
    private val _uiState = MutableStateFlow(SocialHubUiState())
    val uiState: StateFlow<SocialHubUiState> = _uiState.asStateFlow()
    private var hydrated = false

    fun hydrate(context: Context) {
        if (hydrated) return
        hydrated = true
        scope.launch {
            val saved = SocialApprovalStore.load(context)
            _uiState.update { it.copy(approvalQueue = saved) }
        }
    }

    fun selectSubTab(tab: SocialHubSubTab) {
        _uiState.update { it.copy(activeSubTab = tab) }
    }

    fun updateStudioSpec(transform: (SocialStudioSpec) -> SocialStudioSpec) {
        _uiState.update { it.copy(studioSpec = transform(it.studioSpec)) }
    }

    fun generatePoster(context: Context) {
        val spec = _uiState.value.studioSpec
        scope.launch {
            _uiState.update { it.copy(isRenderingStudio = true, studioRenderProgressPct = 20, statusNoteAr = "جارٍ تصميم الصورة الإعلانية...") }
            val res = SocialMediaRenderer.renderAdPoster(context, spec)
            res.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isRenderingStudio = false,
                        studioRenderProgressPct = 100,
                        studioPosterPath = file.absolutePath,
                        statusNoteAr = "تم إنتاج الصورة PNG (${spec.format.widthPx}×${spec.format.heightPx}).",
                    )
                }
                onToast("تم تصميم وحفظ الصورة الإعلانية بنجاح!")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRenderingStudio = false,
                        studioRenderProgressPct = 0,
                        statusNoteAr = "تعذر إنشاء الصورة: ${err.localizedMessage ?: "خطأ"}",
                    )
                }
                onToast("تعذر إنشاء الصورة.")
            }
        }
    }

    fun generateVideo(context: Context) {
        val spec = _uiState.value.studioSpec
        scope.launch {
            _uiState.update {
                it.copy(
                    isRenderingStudio = true,
                    studioRenderProgressPct = 5,
                    statusNoteAr = "جارٍ إنتاج الفيديو MP4 الفعلي...",
                )
            }
            val res = SocialMediaRenderer.renderAdVideoMp4(context, spec) { pct ->
                _uiState.update { it.copy(studioRenderProgressPct = pct) }
            }
            res.onSuccess { out ->
                _uiState.update {
                    it.copy(
                        isRenderingStudio = false,
                        studioRenderProgressPct = 100,
                        studioPosterPath = out.posterFile.absolutePath,
                        studioVideoPath = out.videoFile?.absolutePath.orEmpty(),
                        studioAudioIncluded = out.audioIncluded,
                        studioAudioNoteAr = out.audioNoteAr,
                        statusNoteAr = "تم إنتاج الفيديو MP4 الفعلي — ${out.audioNoteAr}",
                    )
                }
                onToast("اكتمل إنتاج الفيديو MP4 بنجاح!")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRenderingStudio = false,
                        studioRenderProgressPct = 0,
                        statusNoteAr = "تعذر إنتاج الفيديو: ${err.localizedMessage ?: "تحقق من دعم ترميز H.264"}",
                    )
                }
                onToast("تعذر إنتاج الفيديو على هذا الجهاز.")
            }
        }
    }

    fun sendStudioToApprovalQueue(context: Context, captionOverride: String = "") {
        val st = _uiState.value
        val spec = st.studioSpec
        val isVideo = st.studioVideoPath.isNotBlank() && File(st.studioVideoPath).exists()
        val mediaPath = if (isVideo) st.studioVideoPath else st.studioPosterPath
        if (mediaPath.isBlank() || !File(mediaPath).exists()) {
            onToast("أنشئ صورة أو فيديو أولاً قبل الإرسال لقائمة الموافقة.")
            return
        }
        val caption = captionOverride.trim().ifBlank {
            "${spec.headline}\n${spec.subtitle}\n${spec.ctaText}"
        }
        val comp = SocialComplianceHelper.evaluateCaption(spec.format.platform.name, caption)
        val item = SocialApprovalItem(
            id = "ap_${UUID.randomUUID().toString().take(8)}",
            title = spec.headline.take(60),
            platform = spec.format.platform.name,
            isVideo = isVideo,
            caption = caption,
            mediaFilePath = mediaPath,
            posterPreviewPath = st.studioPosterPath,
            audioIncluded = st.studioAudioIncluded,
            audioNote = st.studioAudioNoteAr,
            status = SocialApprovalStatus.WAITING_APPROVAL.name,
            createdAtLabel = TaskReportEvaluator.currentTimestampLabel(),
            complianceSummary = "${comp.charCount}/${comp.maxChars} حرف • هاشتاق: ${comp.hashtagCount} • CTA: ${if (comp.hasCta) "نعم" else "لا"}",
        )
        scope.launch {
            prependApproval(context, item)
            // Mirror caption draft to Firestore cleanly (existing schema, zero rule changes)
            platformRepo.saveSocialDraft(
                userId = currentUserId,
                platform = spec.format.platform,
                title = item.title,
                caption = item.caption,
                mediaNote = if (isVideo) "فيديو MP4 جاهز في قائمة الموافقة" else "بوستر PNG جاهز في قائمة الموافقة",
                status = SocialDraftStatus.DRAFT,
                scheduledAtLabel = "",
            )
            _uiState.update { it.copy(activeSubTab = SocialHubSubTab.PUBLISH) }
            onToast("تم إرسال التصميم إلى قائمة الموافقة قبل النشر.")
        }
    }

    /**
     * Runs all 8 specialized social agents from ONE command:
     * Planner -> Research -> Designer (real PNG) -> Video Creator (real MP4 + TTS)
     * -> Marketing (copy + compliance) -> Publisher (approval gate) -> Analytics -> Report.
     */
    fun runTeamCampaign(
        context: Context,
        command: String,
        dialect: DialectMode,
        memories: List<MemoryItem>,
        connections: List<SocialConnectionRecord>,
    ) {
        val cleanCmd = command.trim()
        if (cleanCmd.length < 5) {
            onToast("اكتب أمر الحملة المطلوب للفريق أولاً.")
            return
        }
        scope.launch {
            val steps = SocialTeamEngine.initialSteps().toMutableList()
            fun setStep(idx: Int, status: SocialStepStatus, summary: String) {
                steps[idx] = steps[idx].copy(status = status, summaryAr = summary)
                _uiState.update { it.copy(teamRun = it.teamRun.copy(steps = steps.toList())) }
            }

            _uiState.update {
                it.copy(
                    teamRun = SocialTeamRunState(
                        running = true,
                        command = cleanCmd,
                        steps = steps.toList(),
                    )
                )
            }

            try {
                // 1) Planner
                setStep(0, SocialStepStatus.RUNNING, "تحليل الأمر وتوزيع المهام...")
                val plan = teamAi.generateCampaignPlan(cleanCmd, dialect, memories)
                setStep(0, SocialStepStatus.DONE, "${plan.platform.labelAr} • ${if (plan.isVideo) "فيديو MP4" else "صورة PNG"} (${plan.format.widthPx}×${plan.format.heightPx})")

                // 2) Research
                setStep(1, SocialStepStatus.RUNNING, "دراسة الجمهور وزاوية التسويق...")
                val compliance = SocialComplianceHelper.evaluateCaption(plan.platform.name, plan.caption)
                setStep(1, SocialStepStatus.DONE, plan.researchNotesAr)

                // Apply brief to studio automatically so owner can tweak it afterwards
                _uiState.update { it.copy(studioSpec = plan.spec) }

                // 3) Designer (REAL PNG poster!)
                setStep(2, SocialStepStatus.RUNNING, "تصميم وإنتاج صورة PNG...")
                val posterFile = SocialMediaRenderer.renderAdPoster(context, plan.spec).getOrThrow()
                setStep(2, SocialStepStatus.DONE, "تم إنتاج الصورة: ${posterFile.name}")

                // 4) Video Creator (REAL MP4 + TTS if video requested)
                var videoPath = ""
                var audioIncluded = false
                var audioNote = ""
                if (plan.isVideo) {
                    setStep(3, SocialStepStatus.RUNNING, "إنتاج فيديو MP4 وإضافة النصوص والصوت...")
                    val vidRes = SocialMediaRenderer.renderAdVideoMp4(context, plan.spec) { pct ->
                        setStep(3, SocialStepStatus.RUNNING, "جارٍ الترميز الفعلي... $pct%")
                    }.getOrThrow()
                    videoPath = vidRes.videoFile?.absolutePath.orEmpty()
                    audioIncluded = vidRes.audioIncluded
                    audioNote = vidRes.audioNoteAr
                    setStep(3, SocialStepStatus.DONE, "فيديو MP4 جاهز • $audioNote")
                } else {
                    setStep(3, SocialStepStatus.DONE, "تم تخطي الفيديو لأن الطلب منشور صورة/بوستر.")
                }

                // 5) Marketing & Compliance
                setStep(4, SocialStepStatus.RUNNING, "مراجعة النص والهاشتاقات والامتثال...")
                val compSummary = "${compliance.charCount}/${compliance.maxChars} حرف • هاشتاق: ${compliance.hashtagCount} • CTA: ${if (compliance.hasCta) "نعم" else "لا"}"
                setStep(
                    4,
                    SocialStepStatus.DONE,
                    if (compliance.warningsAr.isEmpty()) "اجتاز الفحص: $compSummary"
                    else "$compSummary — تنبيه: ${compliance.warningsAr.first()}",
                )

                // 6) Publisher -> STRICT Owner Approval Gate (NEVER auto-publish without owner approval!)
                val conn = connections.firstOrNull { SocialPlatform.fromRaw(it.platform) == plan.platform }
                val isConnected = conn?.statusEnum == SocialConnectionStatus.CONNECTED
                val approvalItem = SocialApprovalItem(
                    id = "ap_${UUID.randomUUID().toString().take(8)}",
                    title = plan.spec.headline.take(60),
                    platform = plan.platform.name,
                    isVideo = plan.isVideo && videoPath.isNotBlank(),
                    caption = plan.caption,
                    mediaFilePath = if (videoPath.isNotBlank()) videoPath else posterFile.absolutePath,
                    posterPreviewPath = posterFile.absolutePath,
                    audioIncluded = audioIncluded,
                    audioNote = audioNote,
                    status = SocialApprovalStatus.WAITING_APPROVAL.name,
                    createdAtLabel = TaskReportEvaluator.currentTimestampLabel(),
                    complianceSummary = compSummary,
                )
                prependApproval(context, approvalItem)
                platformRepo.saveSocialDraft(
                    userId = currentUserId,
                    platform = plan.platform,
                    title = approvalItem.title,
                    caption = approvalItem.caption,
                    mediaNote = if (approvalItem.isVideo) "فيديو فريق الوكلاء (MP4)" else "بوستر فريق الوكلاء (PNG)",
                    status = SocialDraftStatus.DRAFT,
                    scheduledAtLabel = "",
                )
                setStep(
                    5,
                    SocialStepStatus.WAITING_OWNER,
                    "جاهز في قائمة النشر بانتظار موافقتك الصريحة قبل النشر في ${plan.platform.labelAr}.",
                )

                // 7) Analytics & Follow-up
                setStep(
                    6,
                    if (isConnected) SocialStepStatus.DONE else SocialStepStatus.NEEDS_SETUP,
                    if (isConnected) "حساب ${plan.platform.labelAr} متصل — جاهز لجلب الإحصائيات بعد الموافقة والنشر."
                    else "حساب ${plan.platform.labelAr} غير متصل بـ OAuth بعد — المتابعة التلقائية تتطلب ربط الحساب.",
                )

                // 8) Reporter
                val report = SocialTeamEngine.formatFinalReport(
                    plan = plan,
                    posterPath = posterFile.absolutePath,
                    videoPath = videoPath,
                    audioNote = audioNote,
                    compliance = compliance,
                    accountConnected = isConnected,
                )
                setStep(7, SocialStepStatus.DONE, "صدر التقرير التنفيذي النهائي بنجاح.")

                _uiState.update {
                    it.copy(
                        studioPosterPath = posterFile.absolutePath,
                        studioVideoPath = videoPath,
                        studioAudioIncluded = audioIncluded,
                        studioAudioNoteAr = audioNote,
                        teamRun = it.teamRun.copy(
                            running = false,
                            activePlan = plan,
                            producedPosterPath = posterFile.absolutePath,
                            producedVideoPath = videoPath,
                            producedAudioNote = audioNote,
                            createdApprovalId = approvalItem.id,
                            finalReportAr = report,
                        ),
                    )
                }
                onToast("أكمل الفريق تنفيذ المهمة — المحتوى بانتظار موافقتك في (النشر والمتابعة).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "تعذر إكمال تشغيل الفريق."
                _uiState.update {
                    it.copy(teamRun = it.teamRun.copy(running = false, errorMessage = msg))
                }
                onToast(msg)
            }
        }
    }

    fun updateApprovalStatus(
        context: Context,
        itemId: String,
        newStatus: SocialApprovalStatus,
        scheduledLabel: String = "",
        publishedPostId: String = "",
    ) {
        scope.launch {
            val updated = _uiState.value.approvalQueue.map { item ->
                if (item.id == itemId) {
                    item.copy(
                        status = newStatus.name,
                        scheduledLabel = scheduledLabel.ifBlank { item.scheduledLabel },
                        publishedPostId = publishedPostId.ifBlank { item.publishedPostId },
                    )
                } else {
                    item
                }
            }
            SocialApprovalStore.save(context, updated)
            _uiState.update { it.copy(approvalQueue = updated) }
        }
    }

    fun scheduleApprovalReminder(context: Context, item: SocialApprovalItem, delayMinutes: Long) {
        val safeDelay = delayMinutes.coerceIn(1L, 1440L)
        scope.launch {
            val label = "تذكير نشر بعد $safeDelay دقيقة"
            platformRepo.createTask(
                userId = currentUserId,
                title = "نشر ${item.platformEnum.labelAr}: ${item.title.take(60)}",
                kind = TaskKind.BACKGROUND,
                status = TaskStatus.PENDING,
                progress = 0L,
                resultSummary = item.caption.take(400),
            ).onSuccess { taskId ->
                LammaTaskWorker.schedule(context, currentUserId, taskId, "تذكير نشر ${item.platformEnum.labelAr}", item.caption.take(240), safeDelay)
                updateApprovalStatus(context, item.id, SocialApprovalStatus.SCHEDULED_LOCAL, scheduledLabel = label)
                onToast("تمت جدولة تذكير النشر عبر WorkManager بعد $safeDelay دقيقة.")
            }.onFailure {
                onToast("تعذر جدولة التذكير.")
            }
        }
    }

    fun deleteApprovalItem(context: Context, itemId: String) {
        scope.launch {
            val updated = _uiState.value.approvalQueue.filterNot { it.id == itemId }
            SocialApprovalStore.save(context, updated)
            _uiState.update { it.copy(approvalQueue = updated) }
            onToast("تم حذف العنصر من قائمة النشر.")
        }
    }

    suspend fun exportFileToUri(context: Context, sourcePath: String, targetUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(sourcePath)
                if (!src.exists()) return@withContext false
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    src.inputStream().use { inp -> inp.copyTo(out) }
                } != null
            }.getOrDefault(false)
        }

    private suspend fun prependApproval(context: Context, item: SocialApprovalItem) {
        val updated = listOf(item) + _uiState.value.approvalQueue
        SocialApprovalStore.save(context, updated)
        _uiState.update { it.copy(approvalQueue = updated) }
    }
}
