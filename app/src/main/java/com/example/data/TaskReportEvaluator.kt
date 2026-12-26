package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TaskEvaluationInput(
    val taskName: String,
    val taskType: TaskReportType,
    val section: String,
    val agentId: String,
    val durationMs: Long,
    val expectedSteps: Int,
    val completedSteps: Int,
    val cancelled: Boolean = false,
    val outputLength: Int = 0,
    val errors: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    val toolsUsed: List<String> = emptyList(),
    val completedItems: List<String> = emptyList(),
    val incompleteItems: List<String> = emptyList(),
    val verifiableChecksPassed: Int? = null,
    val verifiableChecksTotal: Int? = null,
    val dateLabel: String = TaskReportEvaluator.currentIsoDate(),
)

data class EvaluatedTaskReport(
    val taskName: String,
    val taskType: TaskReportType,
    val section: String,
    val agentId: String,
    val durationMs: Long,
    val status: ReportOutcomeStatus,
    val qualityScore: Int,
    val accuracyScore: Int,
    val completionScore: Int,
    val finalGrade: ReportGrade,
    val errorsText: String,
    val sourcesText: String,
    val toolsUsedText: String,
    val completedWork: String,
    val incompleteWork: String,
    val suggestions: String,
    val dateLabel: String,
)

/**
 * Pure deterministic task evaluator.
 * Scores are strictly derived from real execution facts (step counts, errors,
 * output length, duration, cancellation, and explicit verifiable checks).
 * Zero randomness and zero LLM self-grading.
 */
object TaskReportEvaluator {

    fun currentIsoDate(nowMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

    fun currentTimestampLabel(nowMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(nowMillis))

    fun evaluate(input: TaskEvaluationInput): EvaluatedTaskReport {
        val safeDuration = input.durationMs.coerceIn(0L, 3_600_000L)
        val safeExpected = input.expectedSteps.coerceAtLeast(1)
        val safeCompleted = input.completedSteps.coerceIn(0, safeExpected)
        val cleanErrors = input.errors.map { it.trim() }.filter { it.isNotEmpty() }
        val cleanSources = input.sources.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanTools = input.toolsUsed.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        val status = when {
            input.cancelled -> ReportOutcomeStatus.CANCELLED
            safeCompleted == 0 && cleanErrors.isNotEmpty() -> ReportOutcomeStatus.FAILED
            safeCompleted == 0 -> ReportOutcomeStatus.FAILED
            safeCompleted < safeExpected || cleanErrors.isNotEmpty() -> ReportOutcomeStatus.PARTIAL
            else -> ReportOutcomeStatus.DONE
        }

        val completionScore = when {
            status == ReportOutcomeStatus.CANCELLED -> ((safeCompleted * 100) / safeExpected).coerceIn(0, 99)
            else -> ((safeCompleted * 100) / safeExpected).coerceIn(0, 100)
        }

        // Accuracy is only scored when real objective checks were performed.
        // Otherwise returns -1 to honestly indicate "not objectively evaluable".
        val accuracyScore = if (
            input.verifiableChecksTotal != null &&
            input.verifiableChecksTotal > 0 &&
            input.verifiableChecksPassed != null
        ) {
            val passed = input.verifiableChecksPassed.coerceIn(0, input.verifiableChecksTotal)
            ((passed * 100) / input.verifiableChecksTotal).coerceIn(0, 100)
        } else {
            -1
        }

        val qualityScore = computeDeterministicQuality(
            status = status,
            completionScore = completionScore,
            accuracyScore = accuracyScore,
            errorCount = cleanErrors.size,
            outputLength = input.outputLength,
            hasSources = cleanSources.isNotEmpty(),
            taskType = input.taskType,
            durationMs = safeDuration,
        )

        val finalGrade = when {
            status == ReportOutcomeStatus.FAILED || status == ReportOutcomeStatus.CANCELLED -> ReportGrade.FAILED
            status == ReportOutcomeStatus.PARTIAL && qualityScore < 60 -> ReportGrade.NEEDS_IMPROVEMENT
            qualityScore >= 90 && completionScore == 100 && cleanErrors.isEmpty() -> ReportGrade.EXCELLENT
            qualityScore >= 80 && completionScore >= 85 -> ReportGrade.VERY_GOOD
            qualityScore >= 65 -> ReportGrade.GOOD
            else -> ReportGrade.NEEDS_IMPROVEMENT
        }

        val suggestions = buildSuggestions(
            status = status,
            cleanErrors = cleanErrors,
            cleanSources = cleanSources,
            accuracyScore = accuracyScore,
            durationMs = safeDuration,
            outputLength = input.outputLength,
            taskType = input.taskType,
        )

        val completedText = input.completedItems
            .map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString("\n• ", prefix = if (input.completedItems.any { it.isNotBlank() }) "• " else "")
            .ifBlank {
                if (safeCompleted > 0) "أُنجزت $safeCompleted من $safeExpected خطوة."
                else "لم تكتمل أي خطوة."
            }

        val incompleteText = input.incompleteItems
            .map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString("\n• ", prefix = if (input.incompleteItems.any { it.isNotBlank() }) "• " else "")
            .ifBlank {
                when {
                    status == ReportOutcomeStatus.CANCELLED -> "توقفت المهمة بسبب الإلغاء قبل إكمال المتبقي."
                    safeCompleted < safeExpected -> "لم تكتمل ${safeExpected - safeCompleted} خطوة من أصل $safeExpected."
                    else -> "لا توجد خطوات متبقية."
                }
            }

        return EvaluatedTaskReport(
            taskName = input.taskName.trim().ifBlank { "مهمة بدون اسم" }.take(160),
            taskType = input.taskType,
            section = input.section.trim().ifBlank { "SYSTEM" }.take(60),
            agentId = input.agentId.trim().ifBlank { LammaAgent.ASSISTANT.id }.take(40),
            durationMs = safeDuration,
            status = status,
            qualityScore = qualityScore,
            accuracyScore = accuracyScore,
            completionScore = completionScore,
            finalGrade = finalGrade,
            errorsText = cleanErrors.joinToString("\n• ", prefix = if (cleanErrors.isNotEmpty()) "• " else "").take(2000),
            sourcesText = cleanSources.joinToString("\n").take(2000),
            toolsUsedText = cleanTools.joinToString("، ").take(1000),
            completedWork = completedText.take(2000),
            incompleteWork = incompleteText.take(2000),
            suggestions = suggestions.take(1500),
            dateLabel = input.dateLabel.take(40),
        )
    }

    private fun computeDeterministicQuality(
        status: ReportOutcomeStatus,
        completionScore: Int,
        accuracyScore: Int,
        errorCount: Int,
        outputLength: Int,
        hasSources: Boolean,
        taskType: TaskReportType,
        durationMs: Long,
    ): Int {
        if (status == ReportOutcomeStatus.FAILED) return (completionScore / 4).coerceIn(0, 25)
        if (status == ReportOutcomeStatus.CANCELLED) return (completionScore / 2).coerceIn(0, 50)

        // Base starts from actual completion ratio (max 65 points)
        var score = (completionScore * 0.65).toInt()

        // Substance / output completeness (max 20 points)
        score += when {
            outputLength >= 250 -> 20
            outputLength >= 80 -> 15
            outputLength >= 20 -> 10
            outputLength > 0 -> 5
            else -> 0
        }

        // Objective accuracy or source grounding bonus (max 15 points)
        score += if (accuracyScore >= 0) {
            (accuracyScore * 0.15).toInt()
        } else if (taskType == TaskReportType.RESEARCH && hasSources) {
            12
        } else if (taskType == TaskReportType.ADMIN || taskType == TaskReportType.FILE_ANALYSIS) {
            10
        } else {
            // Honest neutral baseline when no objective oracle exists
            8
        }

        // Real error penalties
        score -= (errorCount * 15)

        // Latency penalty only when abnormally slow (> 45s)
        if (durationMs > 45_000L) score -= 5
        if (durationMs > 90_000L) score -= 5

        return score.coerceIn(0, 100)
    }

    private fun buildSuggestions(
        status: ReportOutcomeStatus,
        cleanErrors: List<String>,
        cleanSources: List<String>,
        accuracyScore: Int,
        durationMs: Long,
        outputLength: Int,
        taskType: TaskReportType,
    ): String {
        val tips = mutableListOf<String>()
        if (status == ReportOutcomeStatus.CANCELLED) {
            tips.add("أعد تشغيل المهمة عند التفرغ أو قسّم الهدف إلى خطوات أصغر.")
        }
        if (cleanErrors.isNotEmpty()) {
            tips.add("عالج سبب الخطأ المسجل (${cleanErrors.first().take(80)}) ثم أعد التنفيذ.")
        }
        if (taskType == TaskReportType.RESEARCH && cleanSources.isEmpty()) {
            tips.add("أرفق رابط مصدر رسمي (HTTPS) لرفع موثوقية وتوثيق البحث.")
        }
        if (accuracyScore < 0) {
            tips.add("الدقة لم تُقيّم آلياً لعدم وجود مرجع تحقق موضوعي؛ يُنصح بمراجعة بشرية سريعة.")
        } else if (accuracyScore < 80) {
            tips.add("بعض فحوصات التحقق الموضوعية لم تنجح؛ راجع المدخلات والاتصال.")
        }
        if (durationMs > 45_000L) {
            tips.add("استغرقت المهمة وقتاً أطول من المعتاد؛ حاول تقليص طول المدخلات أو عدد الوكلاء.")
        }
        if (outputLength < 40 && status == ReportOutcomeStatus.DONE) {
            tips.add("الناتج مختصر جداً؛ أضف تفاصيل أكثر في الطلب للحصول على مخرج أشمل.")
        }
        if (tips.isEmpty()) {
            tips.add("الأداء سليم وفق معايير التنفيذ المسجلة.")
        }
        return tips.joinToString("\n• ", prefix = "• ")
    }
}
