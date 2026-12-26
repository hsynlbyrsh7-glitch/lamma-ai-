package com.example

import com.example.data.GatewayProviderInfo
import com.example.data.ProviderAvailability
import com.example.data.ToolsUsageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ToolsUsageTrackerTest {

    @Before
    fun setUp() {
        ToolsUsageTracker.resetAll()
    }

    @Test
    fun recordsSuccessFailureAndLatency() {
        val id = ToolsUsageTracker.PROVIDER_AI_PRIMARY
        ToolsUsageTracker.recordSuccess(id, 120L, nowMs = 1000L)
        ToolsUsageTracker.recordSuccess(id, 280L, nowMs = 2000L)
        ToolsUsageTracker.recordFailure(id, 500L, "HTTP 503", nowMs = 3000L)

        val snap = ToolsUsageTracker.snapshotFor(id)
        assertEquals(3, snap.requests)
        assertEquals(2, snap.successes)
        assertEquals(1, snap.failures)
        assertEquals(200L, snap.averageLatencyMs)
        assertEquals(66, snap.successRatePercent)
        assertEquals("HTTP 503", snap.lastError)
    }

    @Test
    fun clearsLastErrorOnSubsequentSuccessAndResetsCleanly() {
        val id = ToolsUsageTracker.PROVIDER_URL_FETCHER
        ToolsUsageTracker.recordFailure(id, 100L, "Timeout")
        assertEquals("Timeout", ToolsUsageTracker.snapshotFor(id).lastError)

        ToolsUsageTracker.recordSuccess(id, 50L)
        assertEquals("", ToolsUsageTracker.snapshotFor(id).lastError)

        ToolsUsageTracker.resetAll()
        val empty = ToolsUsageTracker.snapshotFor(id)
        assertEquals(0, empty.requests)
        assertNull(empty.successRatePercent)
    }

    @Test
    fun gatewayProviderBecomesDegradedAfterRepeatedErrors() {
        val id = ToolsUsageTracker.PROVIDER_AI_PRIMARY
        ToolsUsageTracker.recordFailure(id, 100L, "err1")
        ToolsUsageTracker.recordFailure(id, 100L, "err2")
        val info = GatewayProviderInfo(
            id = id,
            categoryAr = "AI",
            titleAr = "Primary",
            detailAr = "Test",
            billingNoteAr = "None",
            fallbackNoteAr = "Fallback",
            baseAvailability = ProviderAvailability.READY,
            metrics = ToolsUsageTracker.snapshotFor(id),
        )
        assertEquals(ProviderAvailability.DEGRADED, info.effectiveAvailability)
    }

    @Test
    fun unconfiguredAndBillingProvidersKeepHonestStatus() {
        val info = GatewayProviderInfo(
            id = ToolsUsageTracker.PROVIDER_SEARCH_WEB_EXT,
            categoryAr = "Search",
            titleAr = "Web API",
            detailAr = "Test",
            billingNoteAr = "API key required",
            fallbackNoteAr = "Direct URL fetch",
            baseAvailability = ProviderAvailability.UNCONFIGURED_API,
        )
        assertEquals(ProviderAvailability.UNCONFIGURED_API, info.effectiveAvailability)
    }
}
