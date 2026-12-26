package com.example

import com.example.data.ContentItem
import com.example.data.ExecutiveMetricsCalculator
import com.example.data.LammaTask
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ProjectRecord
import com.example.data.ProviderMetricSnapshot
import com.example.data.ResearchItem
import com.example.data.ServiceControlRecord
import com.example.data.ServiceRuntimeState
import com.example.data.SocialDraft
import com.example.data.SocialPlatform
import com.example.data.TaskReport
import com.example.data.TaskStatus
import com.example.data.ToolsUsageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecutiveMetricsCalculatorTest {

    @Test
    fun emptyCollectionsReturnNullPercentagesInsteadOfFakeZeros() {
        val snap = ExecutiveMetricsCalculator.calculate(
            projects = emptyList(),
            tasks = emptyList(),
            memories = emptyList(),
            research = emptyList(),
            content = emptyList(),
            socialDrafts = emptyList(),
            reports = emptyList(),
            serviceControls = emptyList(),
            totalServicesCount = 11,
            toolMetrics = emptyMap(),
        )
        assertEquals(0, snap.totalProjects)
        assertNull(snap.taskCompletionPercent)
        assertNull(snap.averageReportQuality)
        assertEquals(11, snap.totalServices)
        val report = ExecutiveMetricsCalculator.formatExecutiveReportAr(snap)
        assertTrue(report.contains("لا توجد مهام مكتملة بعد"))
    }

    @Test
    fun computesRealMetricsAndDistributionsAccurately() {
        val projects = listOf(
            ProjectRecord(id = "p1", status = "ACTIVE"),
            ProjectRecord(id = "p2", status = "REVIEWED"),
            ProjectRecord(id = "p3", status = "ARCHIVED"),
        )
        val tasks = listOf(
            LammaTask(id = "t1", status = TaskStatus.DONE.name),
            LammaTask(id = "t2", status = TaskStatus.DONE.name),
            LammaTask(id = "t3", status = TaskStatus.DONE.name),
            LammaTask(id = "t4", status = TaskStatus.FAILED.name),
            LammaTask(id = "t5", status = TaskStatus.RUNNING.name),
            LammaTask(id = "t6", status = TaskStatus.PENDING.name),
        )
        val memories = listOf(
            MemoryItem(id = "m1", category = MemoryCategory.DECISION.name),
            MemoryItem(id = "m2", category = MemoryCategory.DECISION.name),
            MemoryItem(id = "m3", category = MemoryCategory.NOTE.name),
        )
        val research = listOf(ResearchItem(id = "r1"), ResearchItem(id = "r2"))
        val content = listOf(ContentItem(id = "c1"))
        val drafts = listOf(
            SocialDraft(id = "d1", platform = SocialPlatform.YOUTUBE.name),
            SocialDraft(id = "d2", platform = SocialPlatform.YOUTUBE.name),
            SocialDraft(id = "d3", platform = SocialPlatform.INSTAGRAM.name),
        )
        val reports = listOf(
            TaskReport(id = "rep1", qualityScore = 80L),
            TaskReport(id = "rep2", qualityScore = 100L),
        )
        val controls = listOf(
            ServiceControlRecord(serviceId = "main_ai", runtimeState = ServiceRuntimeState.WORKING.name),
            ServiceControlRecord(serviceId = "lamma_brain", runtimeState = ServiceRuntimeState.WORKING.name),
            ServiceControlRecord(serviceId = "social_media", runtimeState = ServiceRuntimeState.NEEDS_SETUP.name),
        )
        val toolMetrics = mapOf(
            ToolsUsageTracker.PROVIDER_AI_PRIMARY to ProviderMetricSnapshot(
                providerId = ToolsUsageTracker.PROVIDER_AI_PRIMARY,
                requests = 10,
                successes = 9,
                failures = 1,
                totalLatencyMs = 9000L,
            ),
            ToolsUsageTracker.PROVIDER_AI_FALLBACK to ProviderMetricSnapshot(
                providerId = ToolsUsageTracker.PROVIDER_AI_FALLBACK,
                requests = 1,
                successes = 1,
                failures = 0,
                totalLatencyMs = 1200L,
            ),
        )

        val snap = ExecutiveMetricsCalculator.calculate(
            projects = projects,
            tasks = tasks,
            memories = memories,
            research = research,
            content = content,
            socialDrafts = drafts,
            reports = reports,
            serviceControls = controls,
            totalServicesCount = 11,
            toolMetrics = toolMetrics,
        )

        assertEquals(3, snap.totalProjects)
        assertEquals(1, snap.activeProjects)
        assertEquals(1, snap.reviewedProjects)
        assertEquals(1, snap.archivedProjects)
        assertEquals(75, snap.taskCompletionPercent)
        assertEquals(90, snap.averageReportQuality)
        assertEquals(2, snap.workingServices)
        assertEquals(2, snap.draftsByPlatform[SocialPlatform.YOUTUBE])
        assertEquals(1, snap.draftsByPlatform[SocialPlatform.INSTAGRAM])
        assertEquals(2, snap.memoryByCategory[MemoryCategory.DECISION])
        assertEquals(1000L, snap.aiPrimaryAvgLatencyMs)
        assertEquals(1, snap.aiFallbackSuccesses)
    }
}
