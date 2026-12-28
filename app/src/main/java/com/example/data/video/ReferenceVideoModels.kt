package com.example.data.video

import java.util.UUID

enum class ReferencePlatform(val id: String, val labelAr: String) {
    LOCAL_FILE("local_file", "ملف من الهاتف"),
    TIKTOK("tiktok", "TikTok"),
    FACEBOOK("facebook", "Facebook");

    companion object {
        fun fromId(id: String): ReferencePlatform =
            entries.firstOrNull { it.id == id } ?: LOCAL_FILE
    }
}

enum class ReferenceCameraPreset(
    val id: String,
    val labelAr: String,
    val promptEn: String,
) {
    AUTO("auto", "حسب الفيديو المرجعي", ""),
    STATIC("static", "كاميرا ثابتة", "static steady tripod camera framing"),
    TRACKING("tracking", "تتبّع الحركة", "smooth tracking shot following the subject"),
    SLOW_ZOOM_IN("slow_zoom_in", "زوم بطيء للداخل", "slow cinematic zoom in toward subject"),
    PAN("pan", "بانورامي أفقي", "smooth horizontal camera pan"),
    LOW_ANGLE("low_angle", "زاوية منخفضة", "dramatic low angle shot looking slightly upward"),
    HANDHELD("handheld", "محمولة طبيعية", "natural subtle handheld documentary camera movement"),
    ORBIT("orbit", "التفاف سينمائي", "gentle cinematic arc orbit around the subject");

    companion object {
        fun fromId(id: String): ReferenceCameraPreset =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ReferenceExpressionPreset(
    val id: String,
    val labelAr: String,
    val promptEn: String,
) {
    AUTO("auto", "طبيعي / حسب السيناريو", "natural believable facial expression"),
    HAPPY("happy", "سعيد ومبتسم", "warm happy smiling facial expression"),
    EXCITED("excited", "متحمس ومنطلق", "excited energetic facial expression"),
    THOUGHTFUL("thoughtful", "متأمل وهادئ", "calm thoughtful contemplative expression"),
    SURPRISED("surprised", "مندهش", "surprised wide-eyed expression"),
    DETERMINED("determined", "حازم وواثق", "confident determined focused expression"),
    DRAMATIC("dramatic", "درامي ومؤثر", "deep emotional dramatic facial expression");

    companion object {
        fun fromId(id: String): ReferenceExpressionPreset =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ReferenceTransitionPreset(
    val id: String,
    val labelAr: String,
    val promptEn: String,
) {
    CUT("cut", "قطع مباشر", "clean direct cut"),
    FADE("fade", "تلاشي ناعم", "soft fade transition cue"),
    DISSOLVE("dissolve", "مزج سينمائي", "smooth dissolve transition cue"),
    WIPE("wipe", "تمرير جانبي", "smooth horizontal whip transition cue"),
    ZOOM("zoom", "انتقال زوم", "dynamic zoom transition cue");

    companion object {
        fun fromId(id: String): ReferenceTransitionPreset =
            entries.firstOrNull { it.id == id } ?: CUT
    }
}

data class ReferenceCharacterInfo(
    val nameOrRoleAr: String,
    val visualFeaturesAr: String,
    val clothingAndColorsAr: String,
    val expressionsAr: String,
    val bodyAndHandMovementsAr: String,
)

data class ReferenceAnalyzedScene(
    val sceneNumber: Int,
    val startTimeSec: Float,
    val endTimeSec: Float,
    val durationSec: Float,
    val visualSummaryAr: String,
    val charactersAndClothingAr: String,
    val bodyAndHandMovementAr: String,
    val facialExpressionAr: String,
    val cameraMovementAndAngleAr: String,
    val locationAndBackgroundAr: String,
    val lightingAndColorsAr: String,
    val effectsAndTransitionsAr: String,
    val promptStyleGuideEn: String = "",
    val thumbnailPath: String = "",
)

data class ReferenceAnalysisReport(
    val overallSummaryAr: String,
    val characters: List<ReferenceCharacterInfo>,
    val cameraStyleAr: String,
    val locationsAndBackgroundsAr: String,
    val lightingAndColorsAr: String,
    val effectsAndTransitionsAr: String,
    val cinematographyDirectionAr: String,
    val characterConsistencyAnchorEn: String,
    val scenes: List<ReferenceAnalyzedScene>,
    val analysisModeAr: String,
    val modelUsed: String,
    val analyzedAtMs: Long = System.currentTimeMillis(),
)

data class ReferenceSourceMeta(
    val platform: ReferencePlatform = ReferencePlatform.LOCAL_FILE,
    val sourceUrl: String = "",
    val localVideoPath: String = "",
    val mimeType: String = "video/mp4",
    val displayName: String = "",
    val fileSizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val durationSec: Float = 0f,
    val hasAudio: Boolean = false,
    val publicTitle: String = "",
    val publicAuthor: String = "",
    val publicThumbnailUrl: String = "",
    val downloadRestricted: Boolean = false,
    val noticeAr: String = "",
) {
    val hasLocalVideo: Boolean
        get() = localVideoPath.isNotBlank()

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "غير معروفة"
}

data class EditableReferenceScene(
    val id: String = "rscene_${UUID.randomUUID().toString().take(8)}",
    val orderIndex: Int = 1,
    val titleAr: String = "مشهد جديد",
    val userEventText: String = "",
    val dialogueText: String = "",
    val cameraPreset: ReferenceCameraPreset = ReferenceCameraPreset.AUTO,
    val customCameraNote: String = "",
    val expressionPreset: ReferenceExpressionPreset = ReferenceExpressionPreset.AUTO,
    val customExpressionNote: String = "",
    val durationSec: Float = 2.0f,
    val durationMode: DurationMode = DurationMode.AUTO_SMART,
    val transitionPreset: ReferenceTransitionPreset = ReferenceTransitionPreset.CUT,
    val linkedRefSceneNumber: Int? = null,
    val referenceStyleGuideEn: String = "",
    val generatedVideoPath: String = "",
    val generatedProviderId: String = "",
    val generatedProviderNameAr: String = "",
    val generatedWidth: Int = 0,
    val generatedHeight: Int = 0,
    val generatedDurationSec: Float = 0f,
    val generatedHasAudio: Boolean = false,
    val lastErrorAr: String = "",
) {
    val hasGeneratedVideo: Boolean
        get() = generatedVideoPath.isNotBlank()

    val generatedResolutionLabel: String
        get() = if (generatedWidth > 0 && generatedHeight > 0) "${generatedWidth}×${generatedHeight}" else ""
}

data class ReferenceVideoProject(
    val id: String = "refproj_${UUID.randomUUID().toString().take(8)}",
    val sourceMeta: ReferenceSourceMeta = ReferenceSourceMeta(),
    val report: ReferenceAnalysisReport? = null,
    val newScriptText: String = "",
    val characterConsistencyAnchor: String = "",
    val lockSeedForConsistency: Boolean = true,
    val lockedSeed: Long = 42077L,
    val editableScenes: List<EditableReferenceScene> = emptyList(),
    val finalStitchedVideoPath: String = "",
    val stitchNoticeAr: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Pure deterministic splitter for user-authored scenarios.
 * Strictly preserves the user's own words and NEVER invents or rewrites a script.
 */
object ReferenceScriptSplitter {
    fun splitUserScriptToScenes(
        rawScript: String,
        referenceScenes: List<ReferenceAnalyzedScene> = emptyList(),
        provider: VideoProviderInfo? = null,
    ): List<EditableReferenceScene> {
        val cleanedBlocks = rawScript
            .replace("\r\n", "\n")
            .split(Regex("\n\\s*\n|\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return cleanedBlocks.mapIndexed { idx, line ->
            val refScene = referenceScenes.getOrNull(idx)
            val estimate = SmartDurationResolver.resolve(
                prompt = line,
                provider = provider,
                mode = DurationMode.AUTO_SMART,
            )
            val minBound = provider?.minDurationSec ?: 1.0f
            val maxBound = provider?.maxDurationSec ?: 8.5f
            val suggestedDur = if (refScene != null && refScene.durationSec > 0f) {
                minOf(estimate.selectedSeconds, refScene.durationSec).coerceIn(minBound, maxBound)
            } else {
                estimate.selectedSeconds
            }
            EditableReferenceScene(
                orderIndex = idx + 1,
                titleAr = "المشهد ${idx + 1}",
                userEventText = line,
                durationSec = suggestedDur,
                durationMode = DurationMode.AUTO_SMART,
                linkedRefSceneNumber = refScene?.sceneNumber,
                referenceStyleGuideEn = refScene?.promptStyleGuideEn.orEmpty(),
            )
        }
    }

    /**
     * Builds the real generation prompt strictly from:
     * 1) the user's own scene event & dialogue direction,
     * 2) optional locked visual character/outfit anchor from the reference analysis,
     * 3) camera movement, facial expression, and lighting/style cues.
     *
     * Never forces the reference video's original story or plot onto the new scene.
     */
    fun buildScenePrompt(
        scene: EditableReferenceScene,
        characterAnchor: String,
        report: ReferenceAnalysisReport?,
    ): String {
        val parts = mutableListOf<String>()
        val event = scene.userEventText.trim()
        if (event.isNotEmpty()) parts += event

        val anchor = characterAnchor.trim()
        if (anchor.isNotEmpty()) {
            parts += "consistent character appearance and clothing across scenes: $anchor"
        }

        val cameraCue = scene.customCameraNote.trim().ifBlank { scene.cameraPreset.promptEn }
        if (cameraCue.isNotEmpty()) parts += cameraCue

        val exprCue = scene.customExpressionNote.trim().ifBlank { scene.expressionPreset.promptEn }
        if (exprCue.isNotEmpty()) parts += exprCue

        val dialogue = scene.dialogueText.trim()
        if (dialogue.isNotEmpty()) {
            parts += "character speaking expressively matching dialogue mood: \"$dialogue\""
        }

        val refStyle = scene.referenceStyleGuideEn.trim()
        if (refStyle.isNotEmpty()) {
            parts += "visual cinematography style reference only (not original plot): $refStyle"
        } else if (report != null) {
            val lighting = report.lightingAndColorsAr.take(140).trim()
            if (lighting.isNotEmpty()) {
                parts += "lighting and color atmosphere inspired by reference"
            }
        }

        if (scene.transitionPreset != ReferenceTransitionPreset.CUT) {
            parts += scene.transitionPreset.promptEn
        }

        parts += "smooth natural motion, sharp cinematic framing, stable facial identity"
        return parts.joinToString(", ")
    }
}
