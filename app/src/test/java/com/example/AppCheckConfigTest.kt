package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppCheckDiagnostics
import com.example.data.DEBUG_SECRET_KEY
import com.example.data.DEBUG_STORE_PREFIX
import com.example.data.DEBUG_TOKEN_EXTRA
import com.example.data.classifyAppCheckProbeError
import com.example.data.maskTokenForDisplay
import com.example.data.persistDebugTokenFromIntent
import com.example.data.readStoredDebugSecretRaw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppCheckConfigTest {

    private lateinit var context: Context
    private val testPersistenceKey = "unit_test_app_key"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("$DEBUG_STORE_PREFIX$testPersistenceKey", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AppCheckDiagnostics.resetForTest()
    }

    @Test
    fun `persistDebugTokenFromIntent writes exact token synchronously to Firebase debug store`() {
        val sampleToken = "test-debug-token-12345678-abcd"
        val intent = Intent().putExtra(DEBUG_TOKEN_EXTRA, sampleToken)

        val persisted = persistDebugTokenFromIntent(context, testPersistenceKey, intent)

        assertTrue(persisted)
        val prefs = context.getSharedPreferences("$DEBUG_STORE_PREFIX$testPersistenceKey", Context.MODE_PRIVATE)
        assertEquals(sampleToken, prefs.getString(DEBUG_SECRET_KEY, null))
        assertEquals(sampleToken, readStoredDebugSecretRaw(context, testPersistenceKey))
    }

    @Test
    fun `persistDebugTokenFromIntent ignores null missing or blank extra without inventing tokens`() {
        assertFalse(persistDebugTokenFromIntent(context, testPersistenceKey, null))
        assertFalse(persistDebugTokenFromIntent(context, testPersistenceKey, Intent()))
        assertFalse(persistDebugTokenFromIntent(context, testPersistenceKey, Intent().putExtra(DEBUG_TOKEN_EXTRA, "   ")))

        assertNull(readStoredDebugSecretRaw(context, testPersistenceKey))
    }

    @Test
    fun `maskTokenForDisplay hides middle characters safely`() {
        assertEquals("", maskTokenForDisplay(null))
        assertEquals("", maskTokenForDisplay("   "))
        assertEquals("ab••••yz", maskTokenForDisplay("abcdefghyz"))
        assertEquals("123456••••wxyz", maskTokenForDisplay("1234567890-abcdef-wxyz"))
    }

    @Test
    fun `classifyAppCheckProbeError gives clear Arabic guidance per failure type`() {
        val debug403 = classifyAppCheckProbeError("HTTP 403 App attestation failed", isDebugBuild = true)
        assertTrue(debug403.contains("Manage debug tokens"))
        assertTrue(debug403.contains("403"))

        val release403 = classifyAppCheckProbeError("HTTP 403 App attestation failed", isDebugBuild = false)
        assertTrue(release403.contains("reCAPTCHA"))

        val rateLimit = classifyAppCheckProbeError("Too many attempts", isDebugBuild = true)
        assertTrue(rateLimit.contains("مؤقتاً"))

        val network = classifyAppCheckProbeError("Unable to resolve host", isDebugBuild = true)
        assertTrue(network.contains("الإنترنت"))

        val disabled = classifyAppCheckProbeError("API has not been used in project", isDebugBuild = true)
        assertTrue(disabled.contains("AI Logic"))
    }
}
