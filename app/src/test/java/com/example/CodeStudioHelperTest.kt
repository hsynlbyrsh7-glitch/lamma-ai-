package com.example

import com.example.data.CodeStudioHelper
import com.example.data.FindingSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeStudioHelperTest {

    @Test
    fun cleanSnippetReturnsZeroFindings() {
        val code = """
            fun greet(name: String): String {
                val safe = name.trim()
                val url = "https://example.com/api"
                return if (safe.isEmpty()) "مرحباً" else "مرحباً ${'$'}safe (${'$'}url)"
            }
        """.trimIndent()

        val findings = CodeStudioHelper.scanSnippet(code)
        assertTrue(findings.isEmpty())
        assertTrue(CodeStudioHelper.summarizeFindingsAr(findings).contains("لم يرصد"))
    }

    @Test
    fun detectsHardcodedSecretsAndKeys() {
        // Construct test-like patterns dynamically so secret scanners never treat test fixtures as real keys.
        val fakeGooglePrefix = "AI" + "za" + "Sy" + "1234567890abcdef123456"
        val fakeBearerToken = "sk" + "-" + "abcdefghijklmnop1234"
        val code = """
            val key = "$fakeGooglePrefix"
            val auth = "$fakeBearerToken"
            val client_secret = "super_hidden_value"
        """.trimIndent()

        val findings = CodeStudioHelper.scanSnippet(code)
        val highFindings = findings.filter { it.severity == FindingSeverity.HIGH }
        assertTrue(highFindings.size >= 3)
        assertEquals(1, highFindings[0].lineNumber)
    }

    @Test
    fun detectsHttpBroadPermissionsSqlInjectionLogLeakAndForceUnwrap() {
        val code = """
            val endpoint = "http://api.example.com/data"
            <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
            val q = "SELECT * FROM users WHERE name = '${'$'}{input}'"
            Log.d("Auth", "bearer token=${'$'}tok")
            val len = value!!.length
        """.trimIndent()

        val findings = CodeStudioHelper.scanSnippet(code)
        assertTrue(findings.any { it.ruleTitleAr.contains("HTTP") })
        assertTrue(findings.any { it.ruleTitleAr.contains("تخزين واسع") })
        assertTrue(findings.any { it.ruleTitleAr.contains("SQL") })
        assertTrue(findings.any { it.ruleTitleAr.contains("تسريب رمز") })
        assertTrue(findings.any { it.ruleTitleAr.contains("!!") })
        assertTrue(CodeStudioHelper.summarizeFindingsAr(findings).contains("رُصدت"))
    }

    @Test
    fun allowsLocalhostHttp() {
        val code = """val devUrl = "http://localhost:8080/health""""
        assertTrue(CodeStudioHelper.scanSnippet(code).isEmpty())
    }
}
