package com.example

import com.example.data.SecurityCheckStatus
import com.example.data.SecurityPostureEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityPostureEvaluatorTest {

    @Test
    fun reportsHonestPassWarnAndBlockedStates() {
        val checks = SecurityPostureEvaluator.evaluate(
            isOwner = true,
            appCheckReady = true,
            appCheckDetail = "نشط ومفحوص",
            localBackupCount = 2,
            recentErrorLogsCount = 0,
            brokerConfigured = false,
        )
        val byId = checks.associateBy { it.id }
        assertEquals(SecurityCheckStatus.PASS, byId["owner_gate"]?.status)
        assertEquals(SecurityCheckStatus.PASS, byId["app_check"]?.status)
        assertEquals(SecurityCheckStatus.PASS, byId["local_backups"]?.status)
        assertEquals(SecurityCheckStatus.PASS, byId["audit_errors"]?.status)
        assertEquals(SecurityCheckStatus.BLOCKED, byId["oauth_broker"]?.status)
    }

    @Test
    fun warnsWhenNonOwnerOrNoBackupsOrAuditErrorsPresent() {
        val checks = SecurityPostureEvaluator.evaluate(
            isOwner = false,
            appCheckReady = false,
            appCheckDetail = "",
            localBackupCount = 0,
            recentErrorLogsCount = 3,
            brokerConfigured = true,
        )
        val byId = checks.associateBy { it.id }
        assertEquals(SecurityCheckStatus.WARN, byId["owner_gate"]?.status)
        assertEquals(SecurityCheckStatus.WARN, byId["app_check"]?.status)
        assertEquals(SecurityCheckStatus.WARN, byId["local_backups"]?.status)
        assertEquals(SecurityCheckStatus.WARN, byId["audit_errors"]?.status)
        // Broker remains BLOCKED honestly even if a custom URL is saved until owner completes external approvals.
        assertEquals(SecurityCheckStatus.BLOCKED, byId["oauth_broker"]?.status)
        assertTrue(byId["audit_errors"]?.detailAr?.contains("3") == true)
    }
}
