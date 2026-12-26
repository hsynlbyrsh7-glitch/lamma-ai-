package com.example

import com.example.data.ExecutionFeasibility
import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.TaskStatus
import com.example.data.ToolRunOutcome
import com.example.data.UniversalStepSpec
import com.example.data.UniversalTaskEngine
import com.example.data.UniversalTaskExecutor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalTaskEngineTest {

    private fun control(id: String, enabled: Boolean) =
        id to ServiceControlRecord(serviceId = id, enabled = enabled, runtimeState = if (enabled) "WORKING" else "DISABLED_BY_OWNER")

    @Test
    fun extractFirstUrl_and_detectExternalRequirements_workCorrectly() {
        val url = UniversalTaskEngine.extractFirstUrl("لخّص هذا المقال https://example.com/news، وشكراً")
        assertEquals("https://example.com/news", url)

        assertNotNull(UniversalTaskEngine.detectExternalRequirement("دير نشر تلقائي على فيسبوك"))
        assertNotNull(UniversalTaskEngine.detectExternalRequirement("نبي بناء APK جديد"))
        assertNotNull(UniversalTaskEngine.detectExternalRequirement("سوّي توليد فيديو إعلاني"))
        assertNotNull(UniversalTaskEngine.detectExternalRequirement("نفذ نشر قواعد جديدة"))
    }

    @Test
    fun execute_runs10Stages_retriesOnceOnTransientFailure_andProducesHonestReport() = runBlocking {
        val controls = mapOf(
            control(ServiceGate.MAIN_AI, true),
            control(ServiceGate.AI_SERVICES, true),
            control(ServiceGate.LAMMA_BRAIN, true),
        )
        val specs = listOf(
            UniversalStepSpec(
                id = "s1",
                titleAr = "استرجاع الذاكرة",
                agentRoleKey = "research",
                toolName = "search_memory",
                argument = "مشروع",
                serviceId = ServiceGate.LAMMA_BRAIN,
                maxRetries = 1,
            ),
            UniversalStepSpec(
                id = "s2",
                titleAr = "تحليل الهدف",
                agentRoleKey = "analyst",
                toolName = "agent_analysis",
                argument = "خطة",
                serviceId = ServiceGate.MAIN_AI,
                requiresAi = true,
                maxRetries = 1,
            ),
        )

        val attemptsById = mutableMapOf<String, Int>()
        val fakeExecutor = object : UniversalTaskExecutor {
            override suspend fun executeStep(step: UniversalStepSpec, contextNote: String): ToolRunOutcome {
                val n = (attemptsById[step.id] ?: 0) + 1
                attemptsById[step.id] = n
                return if (step.id == "s2" && n == 1) {
                    ToolRunOutcome(step.toolName, false, "فشل مؤقت في الاتصال")
                } else {
                    ToolRunOutcome(step.toolName, true, "نتيجة فعلية من ${step.id}")
                }
            }
        }

        val stagesSeen = mutableListOf<Int>()
        val finalState = UniversalTaskEngine.execute(
            command = "حلل المشروع",
            specs = specs,
            controls = controls,
            executor = fakeExecutor,
        ) { st -> stagesSeen.add(st.stageIndex) }

        assertEquals(10, finalState.stageIndex)
        assertEquals(2, finalState.completedCount)
        assertEquals(0, finalState.failedCount)
        assertEquals(2, finalState.steps.first { it.spec.id == "s2" }.attempts)
        assertTrue(stagesSeen.containsAll(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)))
        assertTrue(finalState.finalReportAr.contains("ما تم تنفيذه فعلياً"))
    }

    @Test
    fun execute_blocksDisabledService_andFlagsExternalRequirementWithoutRunning() = runBlocking {
        val controls = mapOf(
            control(ServiceGate.RESEARCH_WEB, false),
            control(ServiceGate.AI_SERVICES, true),
        )
        val specs = UniversalTaskEngine.buildSpecsFromCommand(
            command = "لخّص https://example.com مع نشر تلقائي",
            controls = controls,
        )

        var executedCount = 0
        val fakeExecutor = object : UniversalTaskExecutor {
            override suspend fun executeStep(step: UniversalStepSpec, contextNote: String): ToolRunOutcome {
                executedCount++
                return ToolRunOutcome(step.toolName, true, "ok")
            }
        }

        val finalState = UniversalTaskEngine.execute("لخّص https://example.com مع نشر تلقائي", specs, controls, fakeExecutor) {}
        assertEquals(0, executedCount)
        assertTrue(finalState.blockedCount >= 1)
        assertTrue(finalState.externalCount >= 1)
        assertTrue(finalState.steps.any { it.spec.feasibility == ExecutionFeasibility.BLOCKED_BY_SERVICE && it.status == TaskStatus.FAILED })
        assertTrue(finalState.steps.any { it.spec.feasibility == ExecutionFeasibility.REQUIRES_EXTERNAL_APPROVAL && it.status == TaskStatus.CANCELLED })
        assertTrue(finalState.finalReportAr.contains("موقوف من مركز التحكم"))
        assertTrue(finalState.finalReportAr.contains("يتطلب صلاحية أو خدمة خارجية"))
    }
}
