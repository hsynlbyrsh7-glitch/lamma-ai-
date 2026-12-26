package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.InMemoryAesGcmCipher
import com.example.data.SecureTokenStore
import com.example.data.SocialPlatform
import com.example.data.StoredOAuthSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecureTokenStoreTest {

    private fun createStore(): Pair<SecureTokenStore, android.content.SharedPreferences> {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("test_secure_oauth_${System.nanoTime()}", Context.MODE_PRIVATE)
        return SecureTokenStore(prefs, InMemoryAesGcmCipher()) to prefs
    }

    @Test
    fun saveAndReadSession_encryptsAtRestWithUniqueIv() {
        val (store, prefs) = createStore()
        val secretToken = "ya29.test_access_token_never_plaintext"
        val session = StoredOAuthSession(
            platform = SocialPlatform.YOUTUBE,
            accessToken = secretToken,
            grantedScopes = listOf("https://www.googleapis.com/auth/youtube.readonly"),
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L,
            accountId = "UC123",
            accountLabel = "LAMMA Channel",
        )

        val res = store.saveSession(session)
        assertTrue(res.isSuccess)

        val rawStored = prefs.getString("oauth_session_YOUTUBE", "").orEmpty()
        assertTrue(rawStored.contains(":"))
        assertFalse("Token must never be stored in plaintext", rawStored.contains(secretToken))

        val loaded = store.readSession(SocialPlatform.YOUTUBE)
        assertNotNull(loaded)
        assertEquals(secretToken, loaded?.accessToken)
        assertEquals("LAMMA Channel", loaded?.accountLabel)
        assertEquals(1, loaded?.grantedScopes?.size)

        // Saving again must produce a different IV/ciphertext.
        store.saveSession(session)
        val rawStoredSecond = prefs.getString("oauth_session_YOUTUBE", "").orEmpty()
        assertNotEquals(rawStored, rawStoredSecond)
    }

    @Test
    fun corruptedCiphertext_returnsNullAndCleansEntry() {
        val (store, prefs) = createStore()
        prefs.edit().putString("oauth_session_YOUTUBE", "invalid:payload").commit()

        assertNull(store.readSession(SocialPlatform.YOUTUBE))
        assertNull(prefs.getString("oauth_session_YOUTUBE", null))
    }

    @Test
    fun clearSessionAndClearAll_removeEncryptedRecords() {
        val (store, _) = createStore()
        store.saveSession(
            StoredOAuthSession(
                platform = SocialPlatform.YOUTUBE,
                accessToken = "tok1",
                grantedScopes = listOf("youtube.readonly"),
            ),
        )
        store.saveSession(
            StoredOAuthSession(
                platform = SocialPlatform.FACEBOOK,
                accessToken = "tok2",
                grantedScopes = listOf("pages_show_list"),
            ),
        )
        assertTrue(store.hasSession(SocialPlatform.YOUTUBE))
        assertTrue(store.hasSession(SocialPlatform.FACEBOOK))

        store.clearSession(SocialPlatform.YOUTUBE)
        assertFalse(store.hasSession(SocialPlatform.YOUTUBE))
        assertTrue(store.hasSession(SocialPlatform.FACEBOOK))

        store.clearAll()
        assertFalse(store.hasSession(SocialPlatform.FACEBOOK))
    }

    @Test
    fun validateBrokerBaseUrl_acceptsOnlySafePublicHttps() {
        assertEquals(
            "https://lamma-oauth.example.workers.dev",
            SecureTokenStore.validateBrokerBaseUrl("https://lamma-oauth.example.workers.dev/").getOrNull(),
        )
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("http://lamma-oauth.example.workers.dev").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://localhost:8787").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://127.0.0.1").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://10.0.0.5").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://192.168.1.10").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://169.254.169.254").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://user:pass@example.com").isFailure)
        assertTrue(SecureTokenStore.validateBrokerBaseUrl("https://example.com?token=abc").isFailure)
    }
}
