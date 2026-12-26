package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Restores an existing persisted FirebaseAuth session first, verifies its ID token,
 * and ONLY if no FirebaseAuth session exists attempts silent Credential Manager sign-in.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    onSessionState: ((AuthSessionState) -> Unit)? = null,
) {
    val coordinator = AuthSessionCoordinator(FirebaseAuthSessionBackend(Firebase.auth))
    scope.launch {
        onSessionState?.invoke(AuthSessionState.Restoring)
        val restored = coordinator.restorePersistedSession(forceTokenRefresh = false)
        when (restored) {
            is AuthSessionState.Authenticated -> {
                onSessionState?.invoke(restored)
                onAuthSuccess()
                return@launch
            }
            is AuthSessionState.Error -> {
                Log.w(TAG, "Persisted Firebase session invalid during restore [${restored.code}]: ${restored.rawDetail}")
                onSessionState?.invoke(restored)
                onUnauthenticated()
                return@launch
            }
            else -> Unit
        }

        val activity = context.findActivity() ?: run {
            onSessionState?.invoke(AuthSessionState.Unauthenticated)
            onUnauthenticated()
            return@launch
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id).trim()
        } catch (e: Exception) {
            Log.e(TAG, "default_web_client_id missing during auto sign-in", e)
            val err = AuthSessionState.Error(
                code = "MISSING_WEB_CLIENT_ID",
                messageAr = "إعدادات Google Sign-In غير مكتملة (default_web_client_id مفقود).",
                rawDetail = e.message.orEmpty(),
            )
            onSessionState?.invoke(err)
            onUnauthenticated()
            return@launch
        }
        if (clientId.isEmpty()) {
            onSessionState?.invoke(
                AuthSessionState.Error(
                    code = "EMPTY_WEB_CLIENT_ID",
                    messageAr = "قيمة default_web_client_id فارغة في موارد التطبيق.",
                )
            )
            onUnauthenticated()
            return@launch
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                onSessionState?.invoke(AuthSessionState.SigningIn("جاري توثيق الجلسة مع Firebase Auth..."))
                val result = coordinator.completeGoogleSignIn(idToken)
                when (result) {
                    is AuthSessionState.Authenticated -> {
                        onSessionState?.invoke(result)
                        onAuthSuccess()
                    }
                    is AuthSessionState.Error -> {
                        onSessionState?.invoke(result)
                        onUnauthenticated()
                    }
                    else -> {
                        onSessionState?.invoke(AuthSessionState.Unauthenticated)
                        onUnauthenticated()
                    }
                }
            } else {
                Log.w(TAG, "Auto sign-in returned unexpected credential type: ${credential.type}")
                onSessionState?.invoke(AuthSessionState.Unauthenticated)
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.i(TAG, "No previously authorized Google credential for silent sign-in.")
            onSessionState?.invoke(AuthSessionState.Unauthenticated)
            onUnauthenticated()
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent Google Sign-In cancelled or dismissed: ${e.message}", e)
            onSessionState?.invoke(AuthSessionState.Unauthenticated)
            onUnauthenticated()
        } catch (e: Exception) {
            val mapped = AuthSessionCoordinator.mapAuthFailure(e)
            Log.w(TAG, "Silent auto sign-in failed [${mapped.code}]: ${mapped.rawDetail}", e)
            onSessionState?.invoke(mapped)
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using Credential Manager (GetSignInWithGoogleOption)
 * -> Google ID Token validation -> FirebaseAuth.signInWithCredential
 * -> live FirebaseAuth.currentUser check -> non-blank Firebase ID Token verification.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit,
    onSessionState: ((AuthSessionState) -> Unit)? = null,
) {
    val activity = context.findActivity() ?: run {
        val msg = "تعذر تشغيل تسجيل الدخول عبر Google بدون Activity context."
        onSessionState?.invoke(AuthSessionState.Error("NO_ACTIVITY", msg))
        onAuthError(msg)
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (e: Exception) {
        val msg = "إعدادات Google Sign-In غير مكتملة (default_web_client_id مفقود)."
        onSessionState?.invoke(AuthSessionState.Error("MISSING_WEB_CLIENT_ID", msg, e.message.orEmpty()))
        onAuthError(msg)
        return
    }
    if (clientId.isEmpty()) {
        val msg = "قيمة default_web_client_id فارغة في موارد التطبيق."
        onSessionState?.invoke(AuthSessionState.Error("EMPTY_WEB_CLIENT_ID", msg))
        onAuthError(msg)
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    val coordinator = AuthSessionCoordinator(FirebaseAuthSessionBackend(Firebase.auth))

    scope.launch {
        onSessionState?.invoke(AuthSessionState.SigningIn("جاري اختيار حساب Google..."))
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                onSessionState?.invoke(AuthSessionState.SigningIn("جاري المصادقة مع Firebase Auth وتأكيد الجلسة..."))
                val result = coordinator.completeGoogleSignIn(idToken)
                when (result) {
                    is AuthSessionState.Authenticated -> {
                        onSessionState?.invoke(result)
                        onAuthSuccess()
                    }
                    is AuthSessionState.Error -> {
                        onSessionState?.invoke(result)
                        onAuthError("[${result.code}] ${result.messageAr}")
                    }
                    else -> {
                        val msg = "لم تكتمل مصادقة Firebase Auth."
                        onSessionState?.invoke(AuthSessionState.Error("INCOMPLETE_AUTH", msg))
                        onAuthError(msg)
                    }
                }
            } else {
                val msg = "نوع بيانات الدخول غير مدعوم (${credential.type})."
                onSessionState?.invoke(AuthSessionState.Error("UNSUPPORTED_CREDENTIAL_TYPE", msg))
                onAuthError(msg)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onSessionState?.invoke(AuthSessionState.Unauthenticated)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available: ${e.message}", e)
            val err = AuthSessionCoordinator.mapAuthFailure(e)
            onSessionState?.invoke(err)
            onAuthError("[${err.code}] ${err.messageAr}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            val err = AuthSessionCoordinator.mapAuthFailure(e)
            onSessionState?.invoke(err)
            val detailSuffix = err.rawDetail.takeIf { it.isNotBlank() && !err.messageAr.contains(it) }?.let { " — $it" }.orEmpty()
            onAuthError("[${err.code}] ${err.messageAr}$detailSuffix")
        }
    }
}

fun signOutFromGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeSignOut: () -> Unit = {},
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            onBeforeSignOut()
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
