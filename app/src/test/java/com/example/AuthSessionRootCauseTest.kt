package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.AdminStatus
import com.example.data.AppCheckDiagnosticState
import com.example.data.AuthFailureException
import com.example.data.AuthSessionBackend
import com.example.data.AuthSessionCoordinator
import com.example.data.AuthSessionState
import com.example.data.AuthUserSnapshot
import com.example.data.DialectMode
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.OwnerSettingsScreen
import com.example.ui.theme.LammaAiTheme
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class AuthSessionRootCauseTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeAuthBackend(
        var persistedUser: AuthUserSnapshot? = null,
        var signInResultUser: AuthUserSnapshot? = null,
        var signInError: Throwable? = null,
        var tokenResult: String = "valid-firebase-id-token",
        var tokenError: Throwable? = null,
        var liveAfterSignIn: AuthUserSnapshot? = null,
    ) : AuthSessionBackend {
        var signInCalls = 0
        var lastTokenForceRefresh: Boolean? = null
        var tokenCalls = 0
        var signOutCalls = 0

        override fun currentUserSnapshot(idTokenVerified: Boolean): AuthUserSnapshot? =
            (liveAfterSignIn ?: persistedUser)?.copy(idTokenVerified = idTokenVerified)

        override suspend fun awaitInitialAuthState(timeoutMs: Long): AuthUserSnapshot? =
            persistedUser

        override suspend fun signInWithGoogleIdToken(googleIdToken: String): AuthUserSnapshot {
            signInCalls++
            if (googleIdToken.isBlank()) {
                throw AuthFailureException("EMPTY_GOOGLE_ID_TOKEN", "Google ID Token فارغ.")
            }
            signInError?.let { throw it }
            val user = signInResultUser
                ?: throw AuthFailureException("SESSION_NOT_PERSISTED", "لم تُحفظ الجلسة.")
            if (liveAfterSignIn == null) {
                liveAfterSignIn = user
            }
            return user
        }

        override suspend fun fetchIdToken(forceRefresh: Boolean): String {
            tokenCalls++
            lastTokenForceRefresh = forceRefresh
            tokenError?.let { throw it }
            if (tokenResult.isBlank()) {
                throw AuthFailureException("EMPTY_FIREBASE_ID_TOKEN", "ID Token فارغ.")
            }
            return tokenResult
        }

        override fun signOut() {
            signOutCalls++
            persistedUser = null
            liveAfterSignIn = null
        }
    }

    private fun sampleUser(uid: String = "realOwnerUid_001") = AuthUserSnapshot(
        uid = uid,
        email = "zoberlberah06@gmail.com",
        displayName = "Zober",
        photoUrl = null,
        idTokenVerified = false,
        authProviderIds = listOf("google.com"),
    )

    @Test
    fun `completeGoogleSignIn authenticates via credential and verifies forced ID token before returning Authenticated`() = runTest {
        val backend = FakeAuthBackend(signInResultUser = sampleUser())
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.completeGoogleSignIn("google-id-token-xyz")
        assertTrue(state is AuthSessionState.Authenticated)
        val authed = state as AuthSessionState.Authenticated
        assertEquals("realOwnerUid_001", authed.user.uid)
        assertTrue(authed.user.idTokenVerified)
        assertEquals(1, backend.signInCalls)
        assertEquals(1, backend.tokenCalls)
        assertEquals(true, backend.lastTokenForceRefresh)
    }

    @Test
    fun `completeGoogleSignIn rejects blank Google ID token without entering Authenticated`() = runTest {
        val backend = FakeAuthBackend(signInResultUser = sampleUser())
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.completeGoogleSignIn("   ")
        assertTrue(state is AuthSessionState.Error)
        assertEquals("EMPTY_GOOGLE_ID_TOKEN", (state as AuthSessionState.Error).code)
        assertEquals(0, backend.tokenCalls)
    }

    @Test
    fun `completeGoogleSignIn fails explicitly when FirebaseAuth currentUser UID mismatches after token verify`() = runTest {
        val backend = FakeAuthBackend(
            signInResultUser = sampleUser("uid_from_signin"),
            liveAfterSignIn = sampleUser("different_live_uid"),
        )
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.completeGoogleSignIn("valid-google-token")
        assertTrue(state is AuthSessionState.Error)
        assertEquals("UID_MISMATCH_AFTER_TOKEN", (state as AuthSessionState.Error).code)
    }

    @Test
    fun `completeGoogleSignIn surfaces real error when Firebase ID token fetch fails`() = runTest {
        val backend = FakeAuthBackend(
            signInResultUser = sampleUser(),
            tokenError = AuthFailureException("EMPTY_FIREBASE_ID_TOKEN", "ID Token فارغ."),
        )
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.completeGoogleSignIn("valid-google-token")
        assertTrue(state is AuthSessionState.Error)
        assertEquals("EMPTY_FIREBASE_ID_TOKEN", (state as AuthSessionState.Error).code)
    }

    @Test
    fun `restorePersistedSession on reopen verifies token and keeps exact persisted UID`() = runTest {
        val backend = FakeAuthBackend(persistedUser = sampleUser("persisted_owner_42"))
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.restorePersistedSession(forceTokenRefresh = false)
        assertTrue(state is AuthSessionState.Authenticated)
        val user = (state as AuthSessionState.Authenticated).user
        assertEquals("persisted_owner_42", user.uid)
        assertTrue(user.idTokenVerified)
        assertEquals(1, backend.tokenCalls)
    }

    @Test
    fun `restorePersistedSession returns Unauthenticated when no Firebase session exists`() = runTest {
        val backend = FakeAuthBackend(persistedUser = null)
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.restorePersistedSession()
        assertEquals(AuthSessionState.Unauthenticated, state)
        assertEquals(0, backend.tokenCalls)
    }

    @Test
    fun `restorePersistedSession rejects revoked Firebase session with real error instead of stale login`() = runTest {
        val backend = FakeAuthBackend(
            persistedUser = sampleUser(),
            tokenError = FirebaseAuthInvalidUserException("ERROR_USER_TOKEN_EXPIRED", "User token expired."),
        )
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.restorePersistedSession()
        assertTrue(state is AuthSessionState.Error)
        assertEquals("ERROR_USER_TOKEN_EXPIRED", (state as AuthSessionState.Error).code)
    }

    @Test
    fun `restorePersistedSession marks idTokenVerified false on transient offline error`() = runTest {
        val backend = FakeAuthBackend(
            persistedUser = sampleUser("offline_uid"),
            tokenError = FirebaseNetworkException("Network unreachable"),
        )
        val coordinator = AuthSessionCoordinator(backend)

        val state = coordinator.restorePersistedSession()
        assertTrue(state is AuthSessionState.Authenticated)
        val user = (state as AuthSessionState.Authenticated).user
        assertEquals("offline_uid", user.uid)
        assertFalse(user.idTokenVerified)
    }

    @Test
    fun `mapAuthFailure preserves GoogleIdTokenParsingException code`() {
        val err = AuthSessionCoordinator.mapAuthFailure(GoogleIdTokenParsingException(IllegalArgumentException("malformed jwt")))
        assertEquals("INVALID_GOOGLE_ID_TOKEN", err.code)
        assertTrue(err.rawDetail.contains("malformed jwt"))
    }

    @Test
    fun `AuthScreen displays real external auth error and invokes root-managed sign-in callback`() {
        var signInClicked = false
        composeRule.setContent {
            LammaAiTheme {
                AuthScreen(
                    onAuthSuccess = {},
                    externalLoading = false,
                    externalError = "[ERROR_INVALID_CREDENTIAL] رفض Firebase Auth رمز Google ID Token",
                    onSignInClick = { signInClicked = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("[ERROR_INVALID_CREDENTIAL] رفض Firebase Auth رمز Google ID Token").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performClick()
        assertTrue(signInClicked)
    }

    @Test
    fun `OwnerSettingsScreen distinguishes verified ID token vs unverified restored session`() {
        composeRule.setContent {
            LammaAiTheme {
                OwnerSettingsScreen(
                    displayName = "Zober",
                    email = "zoberlberah06@gmail.com",
                    photoUrl = null,
                    isOwner = false,
                    adminStatus = AdminStatus(
                        isOwner = false,
                        checked = true,
                        errorCode = "NO_AUTH_SESSION",
                        error = "لا توجد جلسة FirebaseAuth.currentUser نشطة.",
                        databaseId = "ai-studio-android-lammaai-90b1af2b-986e-47c7-99c4-da894957ee4e",
                        documentPath = "admins/{uid}",
                    ),
                    currentUserUid = "owner_1",
                    authTokenVerified = false,
                    dialectMode = DialectMode.LIBYAN,
                    voiceEnabled = false,
                    memoryCount = 0,
                    appCheckState = AppCheckDiagnosticState(),
                    isProbingAppCheck = false,
                    onProbeAppCheck = {},
                    onSelectDialect = {},
                    onToggleVoice = {},
                    onOpenTab = {},
                    onSaveBackupNow = {},
                    onSignOut = {},
                    onShowMessage = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("جلسة Firebase Auth: مستعادة محلياً • بانتظار تجديد ID Token").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_auth_session_status").assertIsDisplayed()
    }
}
