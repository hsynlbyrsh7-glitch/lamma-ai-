package com.example.data

import android.util.Log
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val AUTH_SESSION_TAG = "AuthSession"
private const val INITIAL_AUTH_RESTORE_TIMEOUT_MS = 3_000L

/**
 * Snapshot representing the verified live FirebaseAuth.currentUser session.
 * All privileged checks (including AdminStatus) MUST read UID from FirebaseAuth.currentUser,
 * never from a cached Google profile or stale Compose state.
 */
data class AuthUserSnapshot(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    val idTokenVerified: Boolean,
    val authProviderIds: List<String> = emptyList(),
)

/**
 * Deterministic state machine for the app's root authentication gate.
 * Prevents AuthenticatedLammaShell and AdminStatus checks from launching before
 * FirebaseAuth finishes restoring or completing Google credential sign-in.
 */
sealed interface AuthSessionState {
    data object Restoring : AuthSessionState
    data object Unauthenticated : AuthSessionState
    data class SigningIn(
        val stepLabelAr: String = "جاري التحقق من جلسة Google وFirebase...",
    ) : AuthSessionState

    data class Authenticated(
        val user: AuthUserSnapshot,
    ) : AuthSessionState

    data class Error(
        val code: String,
        val messageAr: String,
        val rawDetail: String = "",
    ) : AuthSessionState
}

/**
 * Thin, injectable boundary around FirebaseAuth so sign-in, cold-start restoration,
 * ID token verification, and sign-out can be unit-tested deterministically.
 */
interface AuthSessionBackend {
    fun currentUserSnapshot(idTokenVerified: Boolean): AuthUserSnapshot?
    suspend fun awaitInitialAuthState(timeoutMs: Long = INITIAL_AUTH_RESTORE_TIMEOUT_MS): AuthUserSnapshot?
    suspend fun signInWithGoogleIdToken(googleIdToken: String): AuthUserSnapshot
    suspend fun fetchIdToken(forceRefresh: Boolean): String
    fun signOut()
}

class FirebaseAuthSessionBackend(
    private val auth: FirebaseAuth,
) : AuthSessionBackend {

    override fun currentUserSnapshot(idTokenVerified: Boolean): AuthUserSnapshot? {
        val user = auth.currentUser ?: return null
        val uid = user.uid.trim()
        if (uid.isEmpty()) return null
        return AuthUserSnapshot(
            uid = uid,
            email = user.email,
            displayName = user.displayName,
            photoUrl = user.photoUrl?.toString(),
            idTokenVerified = idTokenVerified,
            authProviderIds = user.providerData.map { it.providerId },
        )
    }

    override suspend fun awaitInitialAuthState(timeoutMs: Long): AuthUserSnapshot? {
        val immediate = currentUserSnapshot(idTokenVerified = false)
        if (immediate != null) return immediate
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                var settled = false
                lateinit var listener: FirebaseAuth.AuthStateListener
                listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    if (!settled) {
                        settled = true
                        firebaseAuth.removeAuthStateListener(listener)
                        val u = firebaseAuth.currentUser
                        val snap = if (u != null && u.uid.isNotBlank()) {
                            AuthUserSnapshot(
                                uid = u.uid.trim(),
                                email = u.email,
                                displayName = u.displayName,
                                photoUrl = u.photoUrl?.toString(),
                                idTokenVerified = false,
                                authProviderIds = u.providerData.map { it.providerId },
                            )
                        } else {
                            null
                        }
                        if (cont.isActive) cont.resume(snap)
                    }
                }
                auth.addAuthStateListener(listener)
                cont.invokeOnCancellation {
                    auth.removeAuthStateListener(listener)
                }
            }
        }
    }

    override suspend fun signInWithGoogleIdToken(googleIdToken: String): AuthUserSnapshot {
        val cleanToken = googleIdToken.trim()
        if (cleanToken.isEmpty()) {
            throw AuthFailureException(
                code = "EMPTY_GOOGLE_ID_TOKEN",
                messageAr = "لم يرجع Google رمز ID Token صالحاً لإكمال المصادقة مع Firebase.",
            )
        }
        val credential = GoogleAuthProvider.getCredential(cleanToken, null)
        val result = auth.signInWithCredential(credential).await()
        val resultUser = result.user
            ?: throw AuthFailureException(
                code = "NULL_FIREBASE_USER",
                messageAr = "نجح الطلب ظاهرياً لكن Firebase Auth لم يُرجع مستخدماً موثقاً.",
            )
        val liveUser = auth.currentUser
            ?: throw AuthFailureException(
                code = "SESSION_NOT_PERSISTED",
                messageAr = "لم تُحفظ جلسة FirebaseAuth.currentUser بعد signInWithCredential.",
            )
        if (liveUser.uid != resultUser.uid || liveUser.uid.isBlank()) {
            throw AuthFailureException(
                code = "UID_MISMATCH_AFTER_SIGN_IN",
                messageAr = "عدم تطابق UID بين نتيجة signInWithCredential وFirebaseAuth.currentUser.",
            )
        }
        return AuthUserSnapshot(
            uid = liveUser.uid,
            email = liveUser.email,
            displayName = liveUser.displayName,
            photoUrl = liveUser.photoUrl?.toString(),
            idTokenVerified = false,
            authProviderIds = liveUser.providerData.map { it.providerId },
        )
    }

    override suspend fun fetchIdToken(forceRefresh: Boolean): String {
        val user = auth.currentUser
            ?: throw AuthFailureException(
                code = "NO_AUTH_SESSION",
                messageAr = "لا توجد جلسة FirebaseAuth.currentUser نشطة لقراءة رمز التحقق.",
            )
        val token = user.getIdToken(forceRefresh).await().token.orEmpty().trim()
        if (token.isEmpty()) {
            throw AuthFailureException(
                code = "EMPTY_FIREBASE_ID_TOKEN",
                messageAr = "أرجع Firebase Auth رمز ID Token فارغاً للحساب الحالي.",
            )
        }
        return token
    }

    override fun signOut() {
        auth.signOut()
    }
}

class AuthFailureException(
    val code: String,
    val messageAr: String,
    cause: Throwable? = null,
) : Exception(messageAr, cause)

/**
 * Coordinates Google ID Token -> FirebaseAuth.signInWithCredential -> ID Token verification
 * and cold-start persisted session restoration with honest, real error propagation.
 */
class AuthSessionCoordinator(
    private val backend: AuthSessionBackend,
) {
    /**
     * Step 1 on cold start / app reopen:
     * Wait for Firebase Auth's persisted session first (never assume signed-out before restoration),
     * then verify the persisted user actually yields a valid Firebase Auth ID token.
     */
    suspend fun restorePersistedSession(forceTokenRefresh: Boolean = false): AuthSessionState {
        val restored = try {
            backend.awaitInitialAuthState()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_SESSION_TAG, "Failed awaiting initial Firebase Auth state", e)
            return mapAuthFailure(e)
        } ?: return AuthSessionState.Unauthenticated

        return try {
            backend.fetchIdToken(forceRefresh = forceTokenRefresh)
            val confirmed = backend.currentUserSnapshot(idTokenVerified = true)
                ?: return AuthSessionState.Error(
                    code = "SESSION_LOST_DURING_RESTORE",
                    messageAr = "فُقدت جلسة FirebaseAuth.currentUser أثناء التحقق من الرمز عند فتح التطبيق.",
                )
            if (confirmed.uid != restored.uid) {
                return AuthSessionState.Error(
                    code = "UID_CHANGED_DURING_RESTORE",
                    messageAr = "تغيّر UID الجلسة أثناء الاستعادة؛ أعد تسجيل الدخول عبر Google.",
                )
            }
            AuthSessionState.Authenticated(confirmed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = mapAuthFailure(e)
            if (isInvalidSessionError(e, mapped.code)) {
                Log.w(AUTH_SESSION_TAG, "Persisted Firebase session is invalid (${mapped.code}): ${mapped.rawDetail}")
                mapped
            } else {
                // Keep the real persisted FirebaseAuth.currentUser ONLY when failure is transient (e.g. offline),
                // and mark idTokenVerified = false so Owner/Admin checks report honestly until token refreshes.
                Log.w(AUTH_SESSION_TAG, "Transient token verification failure on reopen (${mapped.code}): ${mapped.rawDetail}")
                val live = backend.currentUserSnapshot(idTokenVerified = false)
                if (live != null && live.uid == restored.uid) {
                    AuthSessionState.Authenticated(live)
                } else {
                    mapped
                }
            }
        }
    }

    /**
     * Completes Firebase sign-in using the Google ID Token returned by Credential Manager,
     * verifies FirebaseAuth.currentUser matches, and fetches a non-blank Firebase ID Token
     * BEFORE allowing the app to enter the authenticated shell or run AdminStatus checks.
     */
    suspend fun completeGoogleSignIn(googleIdToken: String): AuthSessionState {
        return try {
            val signedIn = backend.signInWithGoogleIdToken(googleIdToken)
            backend.fetchIdToken(forceRefresh = true)
            val confirmed = backend.currentUserSnapshot(idTokenVerified = true)
                ?: return AuthSessionState.Error(
                    code = "SESSION_MISSING_AFTER_TOKEN",
                    messageAr = "تعذر العثور على جلسة FirebaseAuth.currentUser بعد التحقق من الرمز.",
                )
            if (confirmed.uid != signedIn.uid) {
                return AuthSessionState.Error(
                    code = "UID_MISMATCH_AFTER_TOKEN",
                    messageAr = "تعارض معرّف UID بعد تجديد رمز الجلسة؛ أعد المحاولة.",
                )
            }
            AuthSessionState.Authenticated(confirmed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = mapAuthFailure(e)
            Log.e(AUTH_SESSION_TAG, "Google -> Firebase signInWithCredential failed [${mapped.code}]: ${mapped.rawDetail}", e)
            mapped
        }
    }

    fun isInvalidSessionError(error: Throwable, code: String): Boolean {
        if (error is FirebaseAuthInvalidUserException) return true
        return code in setOf(
            "ERROR_USER_DISABLED",
            "ERROR_USER_NOT_FOUND",
            "ERROR_USER_TOKEN_EXPIRED",
            "ERROR_INVALID_USER_TOKEN",
            "ERROR_INVALID_CREDENTIAL",
            "NO_AUTH_SESSION",
            "EMPTY_FIREBASE_ID_TOKEN",
            "SESSION_NOT_PERSISTED",
            "UID_MISMATCH_AFTER_SIGN_IN",
        )
    }

    companion object {
        fun mapAuthFailure(error: Throwable): AuthSessionState.Error {
            val root = generateSequence(error) { it.cause }
                .firstOrNull {
                    it is AuthFailureException ||
                        it is FirebaseAuthException ||
                        it is FirebaseNetworkException ||
                        it is GoogleIdTokenParsingException ||
                        it is GetCredentialException
                } ?: error

            return when (root) {
                is AuthFailureException -> AuthSessionState.Error(
                    code = root.code,
                    messageAr = root.messageAr,
                    rawDetail = root.cause?.message.orEmpty().ifBlank { root.message.orEmpty() },
                )
                is GoogleIdTokenParsingException -> AuthSessionState.Error(
                    code = "INVALID_GOOGLE_ID_TOKEN",
                    messageAr = "تعذر تحليل رمز Google ID Token الصادر من Credential Manager.",
                    rawDetail = root.message.orEmpty(),
                )
                is NoCredentialException -> AuthSessionState.Error(
                    code = "NO_CREDENTIAL",
                    messageAr = "لم يتم العثور على حساب Google متاح على الجهاز. أضف حساباً ثم حاول مجدداً.",
                    rawDetail = root.message.orEmpty(),
                )
                is GetCredentialException -> AuthSessionState.Error(
                    code = root.type.substringAfterLast('.').ifBlank { "CREDENTIAL_ERROR" },
                    messageAr = "فشل الحصول على بيانات دخول Google من Credential Manager: ${root.errorMessage ?: root.message ?: root.type}",
                    rawDetail = root.message.orEmpty(),
                )
                is FirebaseAuthInvalidCredentialsException -> AuthSessionState.Error(
                    code = root.errorCode,
                    messageAr = "رفض Firebase Auth رمز Google ID Token (تحقق من تطابق SHA-1 وdefault_web_client_id في Firebase Console).",
                    rawDetail = root.message.orEmpty(),
                )
                is FirebaseAuthInvalidUserException -> AuthSessionState.Error(
                    code = root.errorCode,
                    messageAr = "جلسة حساب Google في Firebase لم تعد صالحة أو تم تعطيل الحساب/إلغاء رموزه. أعد تسجيل الدخول.",
                    rawDetail = root.message.orEmpty(),
                )
                is FirebaseAuthException -> AuthSessionState.Error(
                    code = root.errorCode,
                    messageAr = "فشلت المصادقة في Firebase Auth (${root.errorCode}): ${root.message ?: "خطأ غير معروف"}",
                    rawDetail = root.message.orEmpty(),
                )
                is FirebaseNetworkException -> AuthSessionState.Error(
                    code = "NETWORK_ERROR",
                    messageAr = "تعذر الاتصال بخوادم Google/Firebase لإكمال تسجيل الدخول. تحقق من الإنترنت.",
                    rawDetail = root.message.orEmpty(),
                )
                else -> AuthSessionState.Error(
                    code = root.javaClass.simpleName.ifBlank { "AUTH_ERROR" },
                    messageAr = "فشل تسجيل الدخول عبر Google/Firebase: ${root.localizedMessage ?: root.javaClass.simpleName}",
                    rawDetail = root.message.orEmpty(),
                )
            }
        }
    }
}
