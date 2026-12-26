package com.example

import com.example.data.ReportGrade
import com.example.data.ReportOutcomeStatus
import com.example.data.TaskEvaluationInput
import com.example.data.TaskReportEvaluator
import com.example.data.TaskReportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskReportEvaluatorTest {

    @Test
    fun completedVerifiedResearch_scoresExcellent() {
        val report = TaskReportEvaluator.evaluate(
            TaskEvaluationInput(
                taskName = "تلخيص رابط رسمي",
                taskType = TaskReportType.RESEARCH,
                section = "RESEARCH",
                agentId = "research",
                durationMs = 4_200L,
                expectedSteps = 2,
                completedSteps = 2,
                outputLength = 420,
                sources = listOf("https://developer.android.com"),
                toolsUsed = listOf("fetch_url_summary"),
                verifiableChecksPassed = 2,
                verifiableChecksTotal = 2,
                dateLabel = "2026-12-23",
            )
        )
        assertEquals(ReportOutcomeStatus.DONE, report.status)
        assertEquals(100, report.completionScore)
        assertEquals(100, report.accuracyScore)
        assertEquals(100, report.qualityScore)
        assertEquals(ReportGrade.EXCELLENT, report.finalGrade)
    }

    @Test
    fun unverifiedTask_returnsNegativeOneAccuracyHonestly() {
        val report = TaskReportEvaluator.evaluate(
            TaskEvaluationInput(
                taskName = "صياغة بوست",
                taskType = TaskReportType.SOCIAL_POST,
                section = "SOCIAL",
                agentId = "marketing",
                durationMs = 2_000L,
                expectedSteps = 1,
                completedSteps = 1,
                outputLength = 150,
                dateLabel = "2026-12-23",
            )
        )
        assertEquals(-1, report.accuracyScore)
        assertEquals(ReportOutcomeStatus.DONE, report.status)
        assertTrue(report.suggestions.contains("لم تُقيّم آلياً"))
    }

    @Test
    fun partialFailure_marksPartialAndAppliesPenalty() {
        val report = TaskReportEvaluator.evaluate(
            TaskEvaluationInput(
                taskName = "تشغيل فريق 7 وكلاء",
                taskType = TaskReportType.AGENT_TEAM,
                section = "AGENTS",
                agentId = "orchestrator",
                durationMs = 52_000L,
                expectedSteps = 7,
                completedSteps = 5,
                outputLength = 300,
                errors = listOf("timeout on video role", "timeout on analyst role"),
                verifiableChecksPassed = 5,
                verifiableChecksTotal = 7,
                dateLabel = "2026-12-23",
            )
        )
        assertEquals(ReportOutcomeStatus.PARTIAL, report.status)
        assertEquals(71, report.completionScore)
        assertEquals(71, report.accuracyScore)
        assertTrue(report.qualityScore < 65)
        assertEquals(ReportGrade.NEEDS_IMPROVEMENT, report.finalGrade)
    }

    @Test
    fun cancelledTask_marksCancelledAndFailedGrade() {
        val report = TaskReportEvaluator.evaluate(
            TaskEvaluationInput(
                taskName = "مهمة ملغاة",
                taskType = TaskReportType.COMMAND,
                section = "CHAT",
                agentId = "assistant",
                durationMs = 1_500L,
                expectedSteps = 2,
                completedSteps = 1,
                cancelled = true,
                dateLabel = "2026-12-23",
            )
        )
        assertEquals(ReportOutcomeStatus.CANCELLED, report.status)
        assertEquals(ReportGrade.FAILED, report.finalGrade)
    }
}
