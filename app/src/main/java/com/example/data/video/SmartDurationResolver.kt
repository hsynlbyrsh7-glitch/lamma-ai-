package com.example.data.video

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Duration control mode exposed in AI Video Studio and Reference Video Editor.
 */
enum class DurationMode(val id: String, val labelAr: String) {
    AUTO_SMART("auto_smart", "مدة تلقائية ذكية"),
    MANUAL("manual", "تحديد المدة يدوياً");

    companion object {
        fun fromId(id: String): DurationMode =
            entries.firstOrNull { it.id == id } ?: AUTO_SMART
    }
}

/**
 * Result of analyzing a user's scene prompt (and optional dialogue/camera/transition cues)
 * and matching it to the selected video provider's real duration capabilities.
 */
data class SmartDurationEstimate(
    val mode: DurationMode,
    val selectedSeconds: Float,
    val rawIdealSeconds: Float,
    val providerMinSec: Float,
    val providerMaxSec: Float,
    val complexityLabelAr: String,
    val sourceLabelAr: String,
    val reasonAr: String,
    val usesNativeApiAutoDuration: Boolean,
    val wasClampedToProviderBounds: Boolean,
    val sceneSignals: List<String> = emptyList(),
) {
    val providerRangeLabelAr: String
        get() = "${formatSec(providerMinSec)}–${formatSec(providerMaxSec)} ث"

    companion object {
        fun formatSec(value: Float): String =
            if (abs(value - value.roundToInt()) < 0.05f) {
                value.roundToInt().toString()
            } else {
                String.format(Locale.US, "%.1f", value)
            }
    }
}

/**
 * 100% local, zero-cost, bilingual (Arabic + English) Smart Duration analyzer.
 *
 * Design principles:
 * - Picks the SHORTEST duration that genuinely fits the scene (never defaults blindly to 5s).
 * - Respects each provider's real `[minDurationSec, maxDurationSec]` bounds.
 * - Flags `usesNativeApiAutoDuration = true` when the selected engine officially supports
 *   server-side auto duration (e.g., Lightricks LTX-2.5 `auto_len` parameter).
 * - Never calls paid APIs or external LLMs.
 */
object SmartDurationResolver {

    private const val FALLBACK_MIN_SEC = 1.0f
    private const val FALLBACK_MAX_SEC = 8.5f

    private val EXPLICIT_DURATION_REGEX = Regex(
        """(?<!\d)(\d+(?:[.,]\d+)?)\s*(?:s|sec|secs|second|seconds|ث|ثانية|ثوان|ثواني|ثوانٍ)(?!\p{L})""",
        RegexOption.IGNORE_CASE,
    )

    private val QUICK_STATIC_TERMS = listOf(
        "quick", "flash", "brief", "instant", "blink", "snap", "static", "still",
        "logo", "icon", "portrait", "headshot", "freeze", "pause", "minimal",
        "لقطة سريعة", "سريع", "خاطف", "ومضة", "ثابت", "شعار", "أيقونة", "بورتريه", "توقف", "قصير جداً",
    )

    private val SEQUENCE_CONNECTORS = listOf(
        "then", "after that", "next", "meanwhile", "while", "finally", "gradually",
        "transforms into", "turns into", "transitions to", "followed by", "before",
        "ثم", "بعد ذلك", "وبعدها", "أثناء", "بينما", "في النهاية", "تدريجياً",
        "يتحول إلى", "ينتقل إلى", "تتابع", "قبل أن",
    )

    private val DYNAMIC_ACTION_TERMS = listOf(
        "run", "runs", "running", "walk", "walks", "walking", "fly", "flies", "flying",
        "jump", "jumps", "dance", "dances", "drive", "drives", "explode", "explodes",
        "explosion", "open", "opens", "enter", "enters", "exit", "leaves", "fall", "falls",
        "fight", "fights", "chase", "chases", "wave", "waves", "swim", "swims", "pour",
        "cook", "build", "builds", "grow", "grows", "rise", "rises", "crash", "spin",
        "يركض", "يجري", "يمشي", "يسير", "يطير", "يقفز", "يرقص", "يقود", "ينفجر",
        "انفجار", "يفتح", "يدخل", "يخرج", "يغادر", "يسقط", "يقع", "يتحرك", "يتسابق",
        "يطارد", "يلوح", "يسبح", "يسكب", "يطبخ", "ينمو", "يصعد", "ينزل", "يصطدم", "يدور",
    )

    private val CAMERA_MOTION_TERMS = listOf(
        "pan", "zoom", "dolly", "tracking", "track", "orbit", "crane", "drone",
        "aerial", "flyover", "handheld", "push in", "pull out", "camera reveal",
        "slow reveal", "reveals", "tilt",
        "بانوراما", "بانورامي", "زووم", "تقريب", "تبعيد", "تتبع", "تتبّع", "دوران",
        "التفاف", "درون", "جوي", "تصوير جوي", "كاميرا محمولة", "حركة كاميرا", "استعراض",
    )

    private val SLOW_PACE_TERMS = listOf(
        "slow motion", "slow-mo", "timelapse", "time-lapse", "hyper-lapse",
        "cinematic sweep", "long take", "establishing shot",
        "تصوير بطيء", "بطيء", "تايم لابس", "لقطة تأسيسية", "مشهد طويل", "لقطة ممتدة",
    )

    private val MULTI_SUBJECT_TERMS = listOf(
        "crowd", "people", "group", "army", "traffic", "cityscape", "storm",
        "waves", "battle", "conversation", "dialogue", "arguing", "talking",
        "حشد", "أشخاص", "مجموعة", "زحام", "حركة مرور", "عاصفة", "أمواج",
        "حوار", "يتحدث", "يتحدثان", "محادثة", "جدال", "معركة", "اجتماع",
    )

    fun resolve(
        prompt: String,
        provider: VideoProviderInfo?,
        mode: DurationMode = DurationMode.AUTO_SMART,
        manualDurationSec: Float = 2.0f,
        dialogueText: String = "",
        characterConsistencyNote: String = "",
        stylePreset: VideoStylePreset = VideoStylePreset.CINEMATIC,
        cameraPreset: ReferenceCameraPreset? = null,
        transitionPreset: ReferenceTransitionPreset? = null,
    ): SmartDurationEstimate {
        val rawMin = (provider?.minDurationSec ?: FALLBACK_MIN_SEC).coerceAtLeast(0.3f)
        val rawMax = max(rawMin, provider?.maxDurationSec ?: FALLBACK_MAX_SEC)
        val nativeAutoSupported = provider?.supportsNativeAutoDuration == true

        if (mode == DurationMode.MANUAL) {
            val clamped = roundToStep(manualDurationSec, rawMin, rawMax)
            val wasClamped = abs(clamped - manualDurationSec) > 0.06f
            val engineLabel = provider?.displayNameAr ?: "المحرك"
            return SmartDurationEstimate(
                mode = DurationMode.MANUAL,
                selectedSeconds = clamped,
                rawIdealSeconds = manualDurationSec,
                providerMinSec = rawMin,
                providerMaxSec = rawMax,
                complexityLabelAr = "تحكم يدوي",
                sourceLabelAr = "تحديد يدوي",
                reasonAr = if (wasClamped) {
                    "تم ضبط المدة إلى ${SmartDurationEstimate.formatSec(clamped)} ث لاحترام حدود $engineLabel (${SmartDurationEstimate.formatSec(rawMin)}–${SmartDurationEstimate.formatSec(rawMax)} ث)."
                } else {
                    "تم اختيار المدة يدوياً ضمن حدود $engineLabel (${SmartDurationEstimate.formatSec(rawMin)}–${SmartDurationEstimate.formatSec(rawMax)} ث)."
                },
                usesNativeApiAutoDuration = false,
                wasClampedToProviderBounds = wasClamped,
                sceneSignals = listOf("تحديد يدوي"),
            )
        }

        val combined = buildString {
            append(prompt.trim())
            if (characterConsistencyNote.isNotBlank()) {
                append(' ')
                append(characterConsistencyNote.trim())
            }
        }
        val cleanPrompt = prompt.trim()
        val cleanDialogue = dialogueText.trim()

        // Empty scene -> choose the shortest comfortable duration within engine bounds.
        if (cleanPrompt.isEmpty() && cleanDialogue.isEmpty()) {
            val shortest = roundToStep(1.5f, rawMin, rawMax)
            val useNative = nativeAutoSupported
            return SmartDurationEstimate(
                mode = DurationMode.AUTO_SMART,
                selectedSeconds = shortest,
                rawIdealSeconds = 1.5f,
                providerMinSec = rawMin,
                providerMaxSec = rawMax,
                complexityLabelAr = "بانتظار الوصف",
                sourceLabelAr = if (useNative) "تلقائي رسمي (API auto_len) + تقدير محلي" else "حساب محلي ذكي",
                reasonAr = "أدخل وصف المشهد ليحلّله التطبيق ويختار أقصر مدة مناسبة تلقائياً.",
                usesNativeApiAutoDuration = useNative,
                wasClampedToProviderBounds = abs(shortest - 1.5f) > 0.06f,
                sceneSignals = emptyList(),
            )
        }

        val lower = combined.lowercase(Locale.ROOT)
        val promptWords = countWords(cleanPrompt)
        val signals = mutableListOf<String>()

        // Check explicit user-requested duration inside prompt first (e.g. "3s", "4 ثوانٍ").
        val explicitSec = extractExplicitDuration(cleanPrompt)

        // Start lean — choose shortest suitable duration, never assume 5s.
        var ideal = 1.5f
        val reasons = mutableListOf<String>()

        val quickHits = countMatches(lower, QUICK_STATIC_TERMS)
        val seqHits = countMatches(lower, SEQUENCE_CONNECTORS)
        val actionHits = countMatches(lower, DYNAMIC_ACTION_TERMS)
        val camHits = countMatches(lower, CAMERA_MOTION_TERMS)
        val slowHits = countMatches(lower, SLOW_PACE_TERMS)
        val multiHits = countMatches(lower, MULTI_SUBJECT_TERMS)

        if (quickHits > 0 && seqHits == 0 && actionHits <= 1 && cleanDialogue.isEmpty()) {
            ideal = 1.0f
            signals += "لقطة خاطفة/ثابتة"
            reasons += "لقطة سريعة أو ثابتة"
        } else {
            // Word density (only based on user's actual scene prompt, not appended style boilerplate).
            when {
                promptWords <= 5 -> {
                    signals += "وصف موجز"
                }
                promptWords <= 12 -> {
                    ideal += 0.5f
                    signals += "وصف متوسط"
                }
                promptWords <= 24 -> {
                    ideal += 1.0f
                    signals += "وصف مفصّل"
                }
                else -> {
                    ideal += 1.5f
                    signals += "وصف غني"
                }
            }
        }

        // Dynamic actions
        if (actionHits in 1..2) {
            ideal += 0.5f
            signals += "حركة"
            reasons += "حركة فعلية"
        } else if (actionHits >= 3) {
            ideal += 1.0f
            signals += "أفعال متعددة"
            reasons += "تعدّد الأفعال الحركية"
        }

        // Sequential beats ("then", "ثم"...)
        if (seqHits > 0) {
            val bump = (seqHits * 0.5f).coerceAtMost(1.5f)
            ideal += bump
            signals += "تتابع أحداث"
            reasons += "انتقال بين أكثر من حدث"
        }

        // Camera movement from prompt or ReferenceCameraPreset
        val hasPresetCam = cameraPreset != null &&
            cameraPreset != ReferenceCameraPreset.AUTO &&
            cameraPreset != ReferenceCameraPreset.STATIC
        if (camHits > 0 || hasPresetCam) {
            val camBump = if (
                cameraPreset == ReferenceCameraPreset.ORBIT ||
                cameraPreset == ReferenceCameraPreset.SLOW_ZOOM_IN
            ) 0.5f else 0.5f
            ideal += camBump
            signals += "حركة كاميرا"
            reasons += "حركة كاميرا"
        }

        // Slow pacing / timelapse
        if (slowHits > 0) {
            ideal += 1.0f
            signals += "إيقاع بطيء/ممتد"
            reasons += "تصوير بطيء أو لقطة تأسيسية"
        }

        // Multi-subject / crowd / conversation cue
        if (multiHits > 0) {
            ideal += 0.5f
            signals += "تفاصيل متعددة"
            reasons += "تفاعل أو عناصر متعددة"
        }

        // Transition cue
        if (transitionPreset != null && transitionPreset != ReferenceTransitionPreset.CUT) {
            ideal += 0.5f
            signals += "انتقال بصري"
        }

        // Narrative short-film pacing gently needs slightly more breathing room when not brief
        if (stylePreset == VideoStylePreset.SHORT_FILM && promptWords >= 6 && quickHits == 0) {
            ideal += 0.5f
            signals += "إيقاع قصصي"
        }

        // Dialogue speaking-rate check (approx 2.6 words/sec + 0.4s lead/tail)
        if (cleanDialogue.isNotEmpty()) {
            val dialogueWords = countWords(cleanDialogue)
            val neededForSpeech = ceil(((dialogueWords / 2.6f) + 0.4f) * 2f) / 2f
            if (neededForSpeech > ideal) {
                ideal = neededForSpeech
            }
            signals += "حوار ($dialogueWords ك)"
            reasons += "تغطية مدة الحوار"
        }

        // Explicit user timing cue in prompt overrides heuristic estimate (still respects API bounds!)
        if (explicitSec != null) {
            ideal = explicitSec
            signals.add(0, "طلب صريح: ${SmartDurationEstimate.formatSec(explicitSec)} ث")
            reasons.clear()
            reasons += "المدة المذكورة في وصفك"
        }

        val roundedIdeal = ((ideal * 2f).roundToInt() / 2f).coerceAtLeast(0.5f)
        val clamped = roundToStep(roundedIdeal, rawMin, rawMax)
        val wasClamped = abs(clamped - roundedIdeal) > 0.06f

        val complexity = when {
            clamped <= 1.5f -> "لقطة سريعة"
            clamped <= 2.5f -> "حركة خفيفة"
            clamped <= 4.0f -> "مشهد متوسط"
            clamped <= 6.0f -> "مشهد مفصّل"
            else -> "مشهد ممتد"
        }

        val sourceLabel = if (nativeAutoSupported) {
            "تلقائي رسمي (API auto_len) + تقدير محلي"
        } else {
            "حساب محلي ذكي"
        }

        val reasonText = buildString {
            val mainReason = if (reasons.isNotEmpty()) {
                reasons.distinct().take(2).joinToString(" و ")
            } else {
                "اختيار أقصر مدة مناسبة لوضوح الوصف"
            }
            append("تم اختيار ")
            append(SmartDurationEstimate.formatSec(clamped))
            append(" ث بناءً على: ")
            append(mainReason)
            append('.')
            if (nativeAutoSupported) {
                append(" كما سيُفعّل خيار auto_len الرسمي في ${provider?.displayNameAr}.")
            }
            if (wasClamped) {
                append(" (حُدّت ضمن نطاق ${provider?.displayNameAr ?: "المحرك"}: ${SmartDurationEstimate.formatSec(rawMin)}–${SmartDurationEstimate.formatSec(rawMax)} ث)")
            }
        }

        return SmartDurationEstimate(
            mode = DurationMode.AUTO_SMART,
            selectedSeconds = clamped,
            rawIdealSeconds = roundedIdeal,
            providerMinSec = rawMin,
            providerMaxSec = rawMax,
            complexityLabelAr = complexity,
            sourceLabelAr = sourceLabel,
            reasonAr = reasonText,
            usesNativeApiAutoDuration = nativeAutoSupported,
            wasClampedToProviderBounds = wasClamped,
            sceneSignals = signals.distinct().take(4),
        )
    }

    internal fun extractExplicitDuration(text: String): Float? {
        val match = EXPLICIT_DURATION_REGEX.find(text) ?: return null
        val normalized = match.groupValues[1].replace(',', '.')
        val value = normalized.toFloatOrNull() ?: return null
        return value.takeIf { it in 0.5f..30.0f }
    }

    private fun countWords(text: String): Int =
        text.split(Regex("\\s+")).count { it.isNotBlank() }

    private fun countMatches(lowerText: String, terms: List<String>): Int =
        terms.count { term -> lowerText.contains(term) }

    private fun roundToStep(value: Float, minVal: Float, maxVal: Float): Float {
        val clamped = value.coerceIn(minVal, maxVal)
        val stepped = (clamped * 2f).roundToInt() / 2f
        return stepped.coerceIn(minVal, maxVal)
    }
}
