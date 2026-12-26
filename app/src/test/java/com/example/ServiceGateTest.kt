package com.example

import com.example.data.ServiceControlRecord
import com.example.data.ServiceGate
import com.example.data.ServiceRuntimeState
import com.example.data.SystemDiagnostics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceGateTest {

    private fun control(id: String, enabled: Boolean): ServiceControlRecord = ServiceControlRecord(
        id = id,
        serviceId = id,
        serviceNameAr = ServiceGate.serviceNameAr(id),
        enabled = enabled,
        runtimeState = if (enabled) ServiceRuntimeState.WORKING.name else ServiceRuntimeState.STOPPED.name,
    )

    @Test
    fun allServiceIdsMatchSystemDiagnosticsDefinitions() {
        val definedIds = SystemDiagnostics.allServiceDefinitions.map { it.id }.toSet()
        assertEquals(11, ServiceGate.ALL_SERVICE_IDS.size)
        assertEquals(definedIds, ServiceGate.ALL_SERVICE_IDS.toSet())
    }

    @Test
    fun allElevenServicesDefaultToEnabledWhenControlsEmpty() {
        val emptyMap = emptyMap<String, ServiceControlRecord>()
        val emptyList = emptyList<ServiceControlRecord>()

        ServiceGate.ALL_SERVICE_IDS.forEach { serviceId ->
            assertTrue("Expected $serviceId enabled by default (map)", ServiceGate.isServiceEnabled(serviceId, emptyMap))
            assertTrue("Expected $serviceId enabled by default (list)", ServiceGate.isServiceEnabled(serviceId, emptyList))
            val decision = ServiceGate.checkExecution(
                serviceId = serviceId,
                controls = emptyMap,
                requiresAi = serviceId in ServiceGate.AI_DEPENDENT_SERVICE_IDS || serviceId == ServiceGate.AI_SERVICES,
            )
            assertTrue("Expected $serviceId allowed by default", decision.allowed)
            assertNull(decision.blockedByServiceId)
        }
    }

    @Test
    fun disablingEachToggleableServiceBlocksExecutionAndReenablingAllowsIt() {
        val toggleable = ServiceGate.ALL_SERVICE_IDS.filterNot { ServiceGate.isProtectedService(it) }
        assertEquals(9, toggleable.size)

        toggleable.forEach { serviceId ->
            assertTrue("Expected $serviceId allowed to toggle OFF", ServiceGate.canToggle(serviceId, false))
            assertTrue("Expected $serviceId allowed to toggle ON", ServiceGate.canToggle(serviceId, true))

            val stoppedMap = mapOf(serviceId to control(serviceId, enabled = false))
            assertFalse("Expected $serviceId disabled", ServiceGate.isServiceEnabled(serviceId, stoppedMap))
            assertFalse("Expected $serviceId disabled (list)", ServiceGate.isServiceEnabled(serviceId, stoppedMap.values.toList()))

            val blockedDecision = ServiceGate.checkExecution(serviceId, stoppedMap, requiresAi = false)
            assertFalse("Expected $serviceId blocked when stopped", blockedDecision.allowed)
            assertEquals(serviceId, blockedDecision.blockedByServiceId)
            assertTrue("Expected Arabic reason for $serviceId", blockedDecision.reasonAr.contains(ServiceGate.serviceNameAr(serviceId)))

            val reenabledMap = mapOf(serviceId to control(serviceId, enabled = true))
            assertTrue("Expected $serviceId re-enabled", ServiceGate.isServiceEnabled(serviceId, reenabledMap))
            val allowedDecision = ServiceGate.checkExecution(serviceId, reenabledMap, requiresAi = false)
            assertTrue("Expected $serviceId allowed after re-enabling", allowedDecision.allowed)
            assertNull(allowedDecision.blockedByServiceId)
        }
    }

    @Test
    fun protectedCoreServicesCannotBeDisabled() {
        assertEquals(
            setOf(ServiceGate.FIREBASE_SERVICES, ServiceGate.AUTH_SERVICES),
            ServiceGate.PROTECTED_SERVICE_IDS,
        )

        ServiceGate.PROTECTED_SERVICE_IDS.forEach { protectedId ->
            assertFalse("Protected service $protectedId must not toggle OFF", ServiceGate.canToggle(protectedId, false))
            assertTrue("Protected service $protectedId may stay ON", ServiceGate.canToggle(protectedId, true))

            // Even if a stale or tampered record says enabled = false, ServiceGate forces true.
            val forcedOff = mapOf(protectedId to control(protectedId, enabled = false))
            assertTrue("Protected service $protectedId must stay enabled (map)", ServiceGate.isServiceEnabled(protectedId, forcedOff))
            assertTrue("Protected service $protectedId must stay enabled (list)", ServiceGate.isServiceEnabled(protectedId, forcedOff.values.toList()))
            assertTrue("Protected service $protectedId must remain allowed", ServiceGate.checkExecution(protectedId, forcedOff).allowed)
            assertNull(ServiceGate.effectiveStatusNote(protectedId, forcedOff))
        }
    }

    @Test
    fun stoppingAiServicesBlocksAllAiDependentOperationsButAllowsNonAiLocalActions() {
        val aiStopped = mapOf(ServiceGate.AI_SERVICES to control(ServiceGate.AI_SERVICES, enabled = false))

        ServiceGate.AI_DEPENDENT_SERVICE_IDS.forEach { depId ->
            val aiDecision = ServiceGate.checkExecution(depId, aiStopped, requiresAi = true)
            assertFalse("Expected AI op in $depId blocked when ai_services OFF", aiDecision.allowed)
            assertEquals(ServiceGate.AI_SERVICES, aiDecision.blockedByServiceId)
            assertTrue(aiDecision.reasonAr.contains(ServiceGate.serviceNameAr(ServiceGate.AI_SERVICES)))

            val localDecision = ServiceGate.checkExecution(depId, aiStopped, requiresAi = false)
            assertTrue("Expected non-AI op in $depId allowed when only ai_services OFF", localDecision.allowed)

            val note = ServiceGate.effectiveStatusNote(depId, aiStopped)
            assertNotNull("Expected effective status note for $depId when ai_services OFF", note)
            assertTrue(note!!.contains(ServiceGate.serviceNameAr(ServiceGate.AI_SERVICES)))
        }

        // Non-AI services remain completely unaffected.
        listOf(ServiceGate.LAMMA_BRAIN, ServiceGate.BACKGROUND_TASKS).forEach { nonAiId ->
            assertTrue(ServiceGate.checkExecution(nonAiId, aiStopped, requiresAi = false).allowed)
            assertNull(ServiceGate.effectiveStatusNote(nonAiId, aiStopped))
        }

        // Re-enabling ai_services restores all dependent AI operations.
        val aiRestored = mapOf(ServiceGate.AI_SERVICES to control(ServiceGate.AI_SERVICES, enabled = true))
        ServiceGate.AI_DEPENDENT_SERVICE_IDS.forEach { depId ->
            assertTrue(ServiceGate.checkExecution(depId, aiRestored, requiresAi = true).allowed)
            assertNull(ServiceGate.effectiveStatusNote(depId, aiRestored))
        }
    }

    @Test
    fun bannerAndStatusNoteReflectDirectStopAiStopAndEnabledStates() {
        val enabledList = ServiceGate.ALL_SERVICE_IDS.map { control(it, enabled = true) }
        assertNull(ServiceGate.bannerWarningFor(null, enabledList))
        ServiceGate.ALL_SERVICE_IDS.forEach { id ->
            assertNull(ServiceGate.bannerWarningFor(id, enabledList))
            assertNull(ServiceGate.effectiveStatusNote(id, enabledList.associateBy { it.serviceId }))
        }

        val memoryStopped = listOf(control(ServiceGate.LAMMA_BRAIN, enabled = false))
        val memoryWarning = ServiceGate.bannerWarningFor(ServiceGate.LAMMA_BRAIN, memoryStopped)
        assertNotNull(memoryWarning)
        assertTrue(memoryWarning!!.contains(ServiceGate.serviceNameAr(ServiceGate.LAMMA_BRAIN)))
        assertNull(ServiceGate.bannerWarningFor(ServiceGate.CONTENT_STUDIO, memoryStopped))

        val aiStopped = listOf(control(ServiceGate.AI_SERVICES, enabled = false))
        val chatWarning = ServiceGate.bannerWarningFor(ServiceGate.MAIN_AI, aiStopped)
        assertNotNull(chatWarning)
        assertTrue(chatWarning!!.contains(ServiceGate.serviceNameAr(ServiceGate.AI_SERVICES)))
        assertNull(ServiceGate.bannerWarningFor(ServiceGate.LAMMA_BRAIN, aiStopped))

        val directNote = ServiceGate.effectiveStatusNote(
            ServiceGate.SOCIAL_MEDIA,
            mapOf(ServiceGate.SOCIAL_MEDIA to control(ServiceGate.SOCIAL_MEDIA, enabled = false)),
        )
        assertNotNull(directNote)
        assertTrue(directNote!!.contains("متوقفة"))
    }
}
