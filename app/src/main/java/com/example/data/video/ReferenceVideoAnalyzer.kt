package com.example.data.video

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.Locale

private const val REF_TAG = "ReferenceVideoAnalyzer"
private const val REF_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val REF_FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val REF_PRIMARY_TIMEOUT_MS = 25_000L
private const val REF_FALLBACK_TIMEOUT_MS = 35_000L

private val REF_TRANSIENT_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val REF_NON_TRANSIENT_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val REF_TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Real multimodal reference video analyzer powered by the project's existing Firebase AI Logic setup.
 * Strictly factual:
 * - Never returns mock/hardcoded placeholder analysis.
 * - Never writes a new script or story on behalf of the user.
 * - Analyzes inline MP4/MOV video bytes (<= 15 MB) OR real extracted keyframes when larger.
 * - Surfaces real backend/App Check/network errors honestly.
 */
object ReferenceVideoAnalyzer {

    private val analysisSchema: Schema = Schema.obj(
        properties = mapOf(
            "overallSummaryAr" to Schema.string("Concise factual Arabic summary of the visible video style and action"),
            "characters" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "nameOrRoleAr" to Schema.string("Role or label in Arabic, e.g. الشخصية الرئيسية"),
                        "visualFeaturesAr" to Schema.string("Visible appearance: hair, age range, face/build in Arabic"),
                        "clothingAndColorsAr" to Schema.string("Visible clothing items and exact colors in Arabic"),
                        "expressionsAr" to Schema.string("Observed facial expressions in Arabic"),
                        "bodyAndHandMovementsAr" to Schema.string("Observed body posture and hand gestures in Arabic"),
                    )
                ),
                description = "Visible people or main subjects in the reference video",
            ),
            "cameraStyleAr" to Schema.string("Camera movement, framing, and shooting angles in Arabic"),
            "locationsAndBackgroundsAr" to Schema.string("Settings, environments, and props in Arabic"),
            "lightingAndColorsAr" to Schema.string("Lighting setup, color grading, and visual mood in Arabic"),
            "effectsAndTransitionsAr" to Schema.string("Visible effects, pacing, cuts, and transitions in Arabic"),
            "cinematographyDirectionAr" to Schema.string("Movement rhythm and cinematic directing style in Arabic"),
            "characterConsistencyAnchorEn" to Schema.string(
                "Concise English visual anchor describing ONLY visible character appearance, clothing, colors, and lighting mood for consistency across NEW scenes. Do NOT include the original story or plot."
            ),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sceneNumber" to Schema.integer("1-based sequential scene number"),
                        "startTimeSec" to Schema.double("Scene start timestamp in seconds"),
                        "endTimeSec" to Schema.double("Scene end timestamp in seconds"),
                        "durationSec" to Schema.double("Scene duration in seconds"),
                        "visualSummaryAr" to Schema.string("Short factual visual description of this scene in Arabic"),
                        "charactersAndClothingAr" to Schema.string("Characters and outfit details visible in this scene"),
                        "bodyAndHandMovementAr" to Schema.string("Body posture and hand movement in this scene"),
                        "facialExpressionAr" to Schema.string("Facial expression observed in this scene"),
                        "cameraMovementAndAngleAr" to Schema.string("Camera angle and motion in this scene"),
                        "locationAndBackgroundAr" to Schema.string("Location and background details in this scene"),
                        "lightingAndColorsAr" to Schema.string("Lighting and colors in this scene"),
                        "effectsAndTransitionsAr" to Schema.string("Transitions or visual effects in this scene"),
                        "promptStyleGuideEn" to Schema.string(
                            "Concise English cinematography/lighting/camera/movement guide ONLY (exclude original story or dialogue)"
                        ),
                    )
                ),
                description = "Chronological breakdown of scenes in the reference video",
            ),
        )
    )

    private val systemInstruction: Content = content {
        text(
            """
            أنت محلل إخراج سينمائي وبصري دقيق داخل قسم تعديل الفيديو في LAMMA AI.
            مهمتك تحليل الفيديو المرجعي المرفق تحليلاً بصرياً حقيقياً فقط، دون تخيل أو اختلاق تفاصيل غير ظاهرة.
            إذا لم يظهر عنصر معين بوضوح (مثل تعبير وجه أو صوت)، اكتب بصراحة «غير واضح في المقطع».
            لا تكتب أي سيناريو جديد أو قصة جديدة نيابةً عن المستخدم — صف فقط ما هو مرئي في المقطع المرجعي.
            قسّم الفيديو إلى مشاهد زمنية مرتّبة، وقدّم characterConsistencyAnchorEn باللغة الإنجليزية لوصف مظهر الشخصيات والملابس والألوان والإضاءة فقط (بدون فرض أحداث أو قصة الفيديو الأصلي).
            """.trimIndent()
        )
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy { buildModel(REF_PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackModel by lazy { buildModel(REF_FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    suspend fun analyzeReferenceVideo(
        context: Context,
        sourceMeta: ReferenceSourceMeta,
        onStatus: (String) -> Unit = {},
    ): Result<ReferenceAnalysisReport> = runCatching {
        val videoFile = File(sourceMeta.localVideoPath)
        require(sourceMeta.localVideoPath.isNotBlank() && videoFile.exists()) {
            "يرجى رفع ملف فيديو محلي (MP4/MOV) أولاً قبل بدء التحليل الفعلي."
        }

        onStatus("جاري استخراج لقطات مصغّرة حقيقية للمشاهد...")
        val extractedFrames = ReferenceVideoLinkResolver.extractRealFrames(
            context = context,
            videoFile = videoFile,
            frameCount = 8,
            maxEdgePx = 640,
        )

        val useInlineVideo = videoFile.length() in 1024L..ReferenceVideoLinkResolver.MAX_INLINE_GEMINI_VIDEO_BYTES
        val modeLabel: String
        val promptContent: Content

        if (useInlineVideo) {
            onStatus("جاري إرسال الفيديو الفعلي للذكاء الاصطناعي لتحليل الحركة والمشاهد...")
            val videoBytes = withContext(Dispatchers.IO) { videoFile.readBytes() }
            modeLabel = "تحليل الفيديو الكامل مباشرةً (${formatMb(videoBytes.size.toLong())})"
            promptContent = content("user") {
                inlineData(videoBytes, sourceMeta.mimeType.ifBlank { "video/mp4" })
                text(
                    "حلّل هذا الفيديو المرجعي بالكامل (المدة التقريبية: ${String.format(Locale.US, "%.1f", sourceMeta.durationSec)} ث، الأبعاد: ${sourceMeta.resolutionLabel}) " +
                        "من حيث الشخصيات وملامحها، الملابس والألوان، حركات الجسم واليدين، تعبيرات الوجه، حركة الكاميرا وزوايا التصوير، " +
                        "ترتيب المشاهد وتوقيتها، الأماكن والخلفيات، الإضاءة والألوان، المؤثرات والانتقالات، وأسلوب الإخراج السينمائي."
                )
            }
        } else {
            require(extractedFrames.isNotEmpty()) {
                "تعذر قراءة الفيديو أو استخراج إطارات منه. تحقّق من أن الملف MP4/MOV غير تالف."
            }
            onStatus("حجم الفيديو كبير — جاري تحليل ${extractedFrames.size} لقطة مرجعية حقيقية موزّعة زمنياً...")
            modeLabel = "تحليل لقطات مرجعية مستخرجة (${extractedFrames.size} إطارات حقيقية)"
            promptContent = content("user") {
                text(
                    "الفيديو المرجعي مدته تقريباً ${String.format(Locale.US, "%.1f", sourceMeta.durationSec)} ث وأبعاده ${sourceMeta.resolutionLabel}. " +
                        "أرفقت لك ${extractedFrames.size} لقطة حقيقية مرتبة زمنياً. حلّل الشخصيات، الملابس والألوان، حركات الجسم واليدين، " +
                        "تعبيرات الوجه، زوايا التصوير، الأماكن والخلفيات، الإضاءة، المؤثرات، وتوقيت المشاهد بصدق دون اختلاق."
                )
                extractedFrames.forEachIndexed { idx, frame ->
                    text("لقطة ${idx + 1} عند الثانية ${String.format(Locale.US, "%.1f", frame.timestampSec)}:")
                    image(frame.bitmap)
                }
            }
        }

        val (rawJson, modelUsed) = executeWithFailover(promptContent, onStatus)
        require(rawJson.isNotBlank()) { "أعاد نموذج التحليل استجابة فارغة." }

        parseAnalysisJson(
            rawJson = rawJson,
            frameThumbPaths = extractedFrames.map { it.savedThumbnailPath },
            analysisModeAr = modeLabel,
            modelUsed = modelUsed,
        )
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
        Log.e(REF_TAG, "Reference video analysis failed", ex)
    }

    private suspend fun executeWithFailover(
        input: Content,
        onStatus: (String) -> Unit,
    ): Pair<String, String> {
        try {
            val out = withTimeout(REF_PRIMARY_TIMEOUT_MS) {
                streamModelText(primaryModel, input)
            }
            return out to REF_PRIMARY_MODEL
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(REF_TAG, "Primary model timed out; failing over to $REF_FALLBACK_MODEL", e)
            onStatus("النموذج الرئيسي أبطأ من المتوقع — جاري الإكمال عبر النموذج الاحتياطي السريع...")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(REF_TAG, "Primary model transient failure; failing over to $REF_FALLBACK_MODEL", e)
            onStatus("ضغط مؤقت على النموذج الرئيسي — جاري الإكمال عبر النموذج الاحتياطي...")
        }

        return try {
            val out = withTimeout(REF_FALLBACK_TIMEOUT_MS) {
                streamModelText(fallbackModel, input)
            }
            out to REF_FALLBACK_MODEL
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException("انتهت مهلة تحليل الفيديو. جرّب مقطعاً أقصر أو أعد المحاولة.")
        }
    }

    private suspend fun streamModelText(model: GenerativeModel, input: Content): String {
        val buffer = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            chunk.text?.let { if (it.isNotEmpty()) buffer.append(it) }
        }
        return buffer.toString()
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || REF_NON_TRANSIENT_STATUS_REGEX.containsMatchIn(msg)) return false
            return REF_TRANSIENT_STATUS_REGEX.containsMatchIn(msg) ||
                REF_TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    internal fun parseAnalysisJson(
        rawJson: String,
        frameThumbPaths: List<String>,
        analysisModeAr: String,
        modelUsed: String,
    ): ReferenceAnalysisReport {
        val obj = JSONObject(rawJson)
        val charsArr = obj.optJSONArray("characters")
        val characters = buildList {
            if (charsArr != null) {
                for (i in 0 until charsArr.length()) {
                    val c = charsArr.optJSONObject(i) ?: continue
                    add(
                        ReferenceCharacterInfo(
                            nameOrRoleAr = c.optString("nameOrRoleAr", "شخصية ${i + 1}").trim(),
                            visualFeaturesAr = c.optString("visualFeaturesAr", "غير واضح في المقطع").trim(),
                            clothingAndColorsAr = c.optString("clothingAndColorsAr", "غير واضح في المقطع").trim(),
                            expressionsAr = c.optString("expressionsAr", "غير واضح في المقطع").trim(),
                            bodyAndHandMovementsAr = c.optString("bodyAndHandMovementsAr", "غير واضح في المقطع").trim(),
                        )
                    )
                }
            }
        }

        val scenesArr = obj.optJSONArray("scenes")
        val scenes = buildList {
            if (scenesArr != null) {
                for (i in 0 until scenesArr.length()) {
                    val s = scenesArr.optJSONObject(i) ?: continue
                    val start = s.optDouble("startTimeSec", 0.0).toFloat().coerceAtLeast(0f)
                    val end = s.optDouble("endTimeSec", (start + 2.0f).toDouble()).toFloat().coerceAtLeast(start)
                    val dur = s.optDouble("durationSec", (end - start).coerceAtLeast(0.5f).toDouble()).toFloat()
                    val thumb = frameThumbPaths.getOrNull(
                        if (frameThumbPaths.isEmpty()) 0
                        else ((i.toFloat() / maxOf(1, scenesArr.length() - 1)) * (frameThumbPaths.size - 1)).toInt()
                            .coerceIn(0, frameThumbPaths.lastIndex)
                    ).orEmpty()
                    add(
                        ReferenceAnalyzedScene(
                            sceneNumber = s.optInt("sceneNumber", i + 1),
                            startTimeSec = start,
                            endTimeSec = end,
                            durationSec = dur,
                            visualSummaryAr = s.optString("visualSummaryAr", "غير واضح").trim(),
                            charactersAndClothingAr = s.optString("charactersAndClothingAr", "غير واضح").trim(),
                            bodyAndHandMovementAr = s.optString("bodyAndHandMovementAr", "غير واضح").trim(),
                            facialExpressionAr = s.optString("facialExpressionAr", "غير واضح").trim(),
                            cameraMovementAndAngleAr = s.optString("cameraMovementAndAngleAr", "غير واضح").trim(),
                            locationAndBackgroundAr = s.optString("locationAndBackgroundAr", "غير واضح").trim(),
                            lightingAndColorsAr = s.optString("lightingAndColorsAr", "غير واضح").trim(),
                            effectsAndTransitionsAr = s.optString("effectsAndTransitionsAr", "غير واضح").trim(),
                            promptStyleGuideEn = s.optString("promptStyleGuideEn", "").trim(),
                            thumbnailPath = thumb,
                        )
                    )
                }
            }
        }

        return ReferenceAnalysisReport(
            overallSummaryAr = obj.optString("overallSummaryAr", "").trim(),
            characters = characters,
            cameraStyleAr = obj.optString("cameraStyleAr", "غير واضح").trim(),
            locationsAndBackgroundsAr = obj.optString("locationsAndBackgroundsAr", "غير واضح").trim(),
            lightingAndColorsAr = obj.optString("lightingAndColorsAr", "غير واضح").trim(),
            effectsAndTransitionsAr = obj.optString("effectsAndTransitionsAr", "غير واضح").trim(),
            cinematographyDirectionAr = obj.optString("cinematographyDirectionAr", "غير واضح").trim(),
            characterConsistencyAnchorEn = obj.optString("characterConsistencyAnchorEn", "").trim(),
            scenes = scenes,
            analysisModeAr = analysisModeAr,
            modelUsed = modelUsed,
        )
    }

    private fun formatMb(bytes: Long): String =
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
