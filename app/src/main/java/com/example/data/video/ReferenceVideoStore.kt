package com.example.data.video

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local-only persistence for the active AI Reference Video Editing session.
 * Stored inside `filesDir/social_studio/video_studio/` for FileProvider sharing compatibility.
 * Does NOT touch Firebase, Firestore, Google Account, or Audio/TTS files.
 */
object ReferenceVideoStore {

    private const val FILE_NAME = "reference_project.json"

    private fun projectFile(context: Context): File =
        File(VideoStudioStore.mediaDir(context), FILE_NAME)

    fun save(context: Context, project: ReferenceVideoProject) {
        runCatching {
            val stamped = project.copy(updatedAtMs = System.currentTimeMillis())
            projectFile(context).writeText(serialize(stamped).toString(2), Charsets.UTF_8)
        }
    }

    fun load(context: Context): ReferenceVideoProject? = runCatching {
        val f = projectFile(context)
        if (!f.exists()) return@runCatching null
        parse(JSONObject(f.readText(Charsets.UTF_8)))
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { projectFile(context).delete() }
    }

    internal fun serialize(p: ReferenceVideoProject): JSONObject {
        val meta = JSONObject()
            .put("platform", p.sourceMeta.platform.id)
            .put("sourceUrl", p.sourceMeta.sourceUrl)
            .put("localVideoPath", p.sourceMeta.localVideoPath)
            .put("mimeType", p.sourceMeta.mimeType)
            .put("displayName", p.sourceMeta.displayName)
            .put("fileSizeBytes", p.sourceMeta.fileSizeBytes)
            .put("width", p.sourceMeta.width)
            .put("height", p.sourceMeta.height)
            .put("durationSec", p.sourceMeta.durationSec.toDouble())
            .put("hasAudio", p.sourceMeta.hasAudio)
            .put("publicTitle", p.sourceMeta.publicTitle)
            .put("publicAuthor", p.sourceMeta.publicAuthor)
            .put("publicThumbnailUrl", p.sourceMeta.publicThumbnailUrl)
            .put("downloadRestricted", p.sourceMeta.downloadRestricted)
            .put("noticeAr", p.sourceMeta.noticeAr)

        val reportObj = p.report?.let { r ->
            val charsArr = JSONArray()
            r.characters.forEach { c ->
                charsArr.put(
                    JSONObject()
                        .put("nameOrRoleAr", c.nameOrRoleAr)
                        .put("visualFeaturesAr", c.visualFeaturesAr)
                        .put("clothingAndColorsAr", c.clothingAndColorsAr)
                        .put("expressionsAr", c.expressionsAr)
                        .put("bodyAndHandMovementsAr", c.bodyAndHandMovementsAr)
                )
            }
            val scenesArr = JSONArray()
            r.scenes.forEach { s ->
                scenesArr.put(
                    JSONObject()
                        .put("sceneNumber", s.sceneNumber)
                        .put("startTimeSec", s.startTimeSec.toDouble())
                        .put("endTimeSec", s.endTimeSec.toDouble())
                        .put("durationSec", s.durationSec.toDouble())
                        .put("visualSummaryAr", s.visualSummaryAr)
                        .put("charactersAndClothingAr", s.charactersAndClothingAr)
                        .put("bodyAndHandMovementAr", s.bodyAndHandMovementAr)
                        .put("facialExpressionAr", s.facialExpressionAr)
                        .put("cameraMovementAndAngleAr", s.cameraMovementAndAngleAr)
                        .put("locationAndBackgroundAr", s.locationAndBackgroundAr)
                        .put("lightingAndColorsAr", s.lightingAndColorsAr)
                        .put("effectsAndTransitionsAr", s.effectsAndTransitionsAr)
                        .put("promptStyleGuideEn", s.promptStyleGuideEn)
                        .put("thumbnailPath", s.thumbnailPath)
                )
            }
            JSONObject()
                .put("overallSummaryAr", r.overallSummaryAr)
                .put("characters", charsArr)
                .put("cameraStyleAr", r.cameraStyleAr)
                .put("locationsAndBackgroundsAr", r.locationsAndBackgroundsAr)
                .put("lightingAndColorsAr", r.lightingAndColorsAr)
                .put("effectsAndTransitionsAr", r.effectsAndTransitionsAr)
                .put("cinematographyDirectionAr", r.cinematographyDirectionAr)
                .put("characterConsistencyAnchorEn", r.characterConsistencyAnchorEn)
                .put("scenes", scenesArr)
                .put("analysisModeAr", r.analysisModeAr)
                .put("modelUsed", r.modelUsed)
                .put("analyzedAtMs", r.analyzedAtMs)
        }

        val editScenesArr = JSONArray()
        p.editableScenes.forEach { es ->
            editScenesArr.put(
                JSONObject()
                    .put("id", es.id)
                    .put("orderIndex", es.orderIndex)
                    .put("titleAr", es.titleAr)
                    .put("userEventText", es.userEventText)
                    .put("dialogueText", es.dialogueText)
                    .put("cameraPreset", es.cameraPreset.id)
                    .put("customCameraNote", es.customCameraNote)
                    .put("expressionPreset", es.expressionPreset.id)
                    .put("customExpressionNote", es.customExpressionNote)
                    .put("durationSec", es.durationSec.toDouble())
                    .put("durationMode", es.durationMode.id)
                    .put("transitionPreset", es.transitionPreset.id)
                    .put("linkedRefSceneNumber", es.linkedRefSceneNumber ?: JSONObject.NULL)
                    .put("referenceStyleGuideEn", es.referenceStyleGuideEn)
                    .put("generatedVideoPath", es.generatedVideoPath)
                    .put("generatedProviderId", es.generatedProviderId)
                    .put("generatedProviderNameAr", es.generatedProviderNameAr)
                    .put("generatedWidth", es.generatedWidth)
                    .put("generatedHeight", es.generatedHeight)
                    .put("generatedDurationSec", es.generatedDurationSec.toDouble())
                    .put("generatedHasAudio", es.generatedHasAudio)
                    .put("lastErrorAr", es.lastErrorAr)
            )
        }

        return JSONObject()
            .put("id", p.id)
            .put("sourceMeta", meta)
            .put("report", reportObj ?: JSONObject.NULL)
            .put("newScriptText", p.newScriptText)
            .put("characterConsistencyAnchor", p.characterConsistencyAnchor)
            .put("lockSeedForConsistency", p.lockSeedForConsistency)
            .put("lockedSeed", p.lockedSeed)
            .put("editableScenes", editScenesArr)
            .put("finalStitchedVideoPath", p.finalStitchedVideoPath)
            .put("stitchNoticeAr", p.stitchNoticeAr)
            .put("updatedAtMs", p.updatedAtMs)
    }

    internal fun parse(obj: JSONObject): ReferenceVideoProject? = runCatching {
        val m = obj.optJSONObject("sourceMeta")
        val meta = if (m != null) {
            ReferenceSourceMeta(
                platform = ReferencePlatform.fromId(m.optString("platform", "local_file")),
                sourceUrl = m.optString("sourceUrl", ""),
                localVideoPath = m.optString("localVideoPath", ""),
                mimeType = m.optString("mimeType", "video/mp4"),
                displayName = m.optString("displayName", ""),
                fileSizeBytes = m.optLong("fileSizeBytes", 0L),
                width = m.optInt("width", 0),
                height = m.optInt("height", 0),
                durationSec = m.optDouble("durationSec", 0.0).toFloat(),
                hasAudio = m.optBoolean("hasAudio", false),
                publicTitle = m.optString("publicTitle", ""),
                publicAuthor = m.optString("publicAuthor", ""),
                publicThumbnailUrl = m.optString("publicThumbnailUrl", ""),
                downloadRestricted = m.optBoolean("downloadRestricted", false),
                noticeAr = m.optString("noticeAr", ""),
            )
        } else ReferenceSourceMeta()

        val r = obj.optJSONObject("report")
        val report = r?.let { ro ->
            val chars = buildList {
                val arr = ro.optJSONArray("characters") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val c = arr.optJSONObject(i) ?: continue
                    add(
                        ReferenceCharacterInfo(
                            nameOrRoleAr = c.optString("nameOrRoleAr", ""),
                            visualFeaturesAr = c.optString("visualFeaturesAr", ""),
                            clothingAndColorsAr = c.optString("clothingAndColorsAr", ""),
                            expressionsAr = c.optString("expressionsAr", ""),
                            bodyAndHandMovementsAr = c.optString("bodyAndHandMovementsAr", ""),
                        )
                    )
                }
            }
            val refScenes = buildList {
                val arr = ro.optJSONArray("scenes") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    add(
                        ReferenceAnalyzedScene(
                            sceneNumber = s.optInt("sceneNumber", i + 1),
                            startTimeSec = s.optDouble("startTimeSec", 0.0).toFloat(),
                            endTimeSec = s.optDouble("endTimeSec", 2.0).toFloat(),
                            durationSec = s.optDouble("durationSec", 2.0).toFloat(),
                            visualSummaryAr = s.optString("visualSummaryAr", ""),
                            charactersAndClothingAr = s.optString("charactersAndClothingAr", ""),
                            bodyAndHandMovementAr = s.optString("bodyAndHandMovementAr", ""),
                            facialExpressionAr = s.optString("facialExpressionAr", ""),
                            cameraMovementAndAngleAr = s.optString("cameraMovementAndAngleAr", ""),
                            locationAndBackgroundAr = s.optString("locationAndBackgroundAr", ""),
                            lightingAndColorsAr = s.optString("lightingAndColorsAr", ""),
                            effectsAndTransitionsAr = s.optString("effectsAndTransitionsAr", ""),
                            promptStyleGuideEn = s.optString("promptStyleGuideEn", ""),
                            thumbnailPath = s.optString("thumbnailPath", ""),
                        )
                    )
                }
            }
            ReferenceAnalysisReport(
                overallSummaryAr = ro.optString("overallSummaryAr", ""),
                characters = chars,
                cameraStyleAr = ro.optString("cameraStyleAr", ""),
                locationsAndBackgroundsAr = ro.optString("locationsAndBackgroundsAr", ""),
                lightingAndColorsAr = ro.optString("lightingAndColorsAr", ""),
                effectsAndTransitionsAr = ro.optString("effectsAndTransitionsAr", ""),
                cinematographyDirectionAr = ro.optString("cinematographyDirectionAr", ""),
                characterConsistencyAnchorEn = ro.optString("characterConsistencyAnchorEn", ""),
                scenes = refScenes,
                analysisModeAr = ro.optString("analysisModeAr", ""),
                modelUsed = ro.optString("modelUsed", ""),
                analyzedAtMs = ro.optLong("analyzedAtMs", 0L),
            )
        }

        val editScenes = buildList {
            val arr = obj.optJSONArray("editableScenes") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                add(
                    EditableReferenceScene(
                        id = e.optString("id", "rscene_$i"),
                        orderIndex = e.optInt("orderIndex", i + 1),
                        titleAr = e.optString("titleAr", "المشهد ${i + 1}"),
                        userEventText = e.optString("userEventText", ""),
                        dialogueText = e.optString("dialogueText", ""),
                        cameraPreset = ReferenceCameraPreset.fromId(e.optString("cameraPreset", "auto")),
                        customCameraNote = e.optString("customCameraNote", ""),
                        expressionPreset = ReferenceExpressionPreset.fromId(e.optString("expressionPreset", "auto")),
                        customExpressionNote = e.optString("customExpressionNote", ""),
                        durationSec = e.optDouble("durationSec", 2.0).toFloat(),
                        durationMode = DurationMode.fromId(e.optString("durationMode", DurationMode.AUTO_SMART.id)),
                        transitionPreset = ReferenceTransitionPreset.fromId(e.optString("transitionPreset", "cut")),
                        linkedRefSceneNumber = if (e.isNull("linkedRefSceneNumber")) null else e.optInt("linkedRefSceneNumber"),
                        referenceStyleGuideEn = e.optString("referenceStyleGuideEn", ""),
                        generatedVideoPath = e.optString("generatedVideoPath", ""),
                        generatedProviderId = e.optString("generatedProviderId", ""),
                        generatedProviderNameAr = e.optString("generatedProviderNameAr", ""),
                        generatedWidth = e.optInt("generatedWidth", 0),
                        generatedHeight = e.optInt("generatedHeight", 0),
                        generatedDurationSec = e.optDouble("generatedDurationSec", 0.0).toFloat(),
                        generatedHasAudio = e.optBoolean("generatedHasAudio", false),
                        lastErrorAr = e.optString("lastErrorAr", ""),
                    )
                )
            }
        }

        ReferenceVideoProject(
            id = obj.optString("id", "refproj_default"),
            sourceMeta = meta,
            report = report,
            newScriptText = obj.optString("newScriptText", ""),
            characterConsistencyAnchor = obj.optString("characterConsistencyAnchor", ""),
            lockSeedForConsistency = obj.optBoolean("lockSeedForConsistency", true),
            lockedSeed = obj.optLong("lockedSeed", 42077L),
            editableScenes = editScenes,
            finalStitchedVideoPath = obj.optString("finalStitchedVideoPath", ""),
            stitchNoticeAr = obj.optString("stitchNoticeAr", ""),
            updatedAtMs = obj.optLong("updatedAtMs", 0L),
        )
    }.getOrNull()
}
