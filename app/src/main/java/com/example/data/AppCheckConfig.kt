package com.example.data

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"
internal const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
internal const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
internal const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

enum class AppCheckProviderMode(val labelAr: String) {
    UNINITIALIZED("غير مهيأ"),
    DEBUG("Debug (هاتف تجريبي / محاكي)"),
    RECAPTCHA("Release (reCAPTCHA Enterprise)"),
    ERROR("خطأ في التهيئة"),
}

enum class AppCheckDebugTokenSource(val labelAr: String) {
    NOT_APPLICABLE("غير مطبق في Release"),
    INTENT_EXTRA("تم استلامه من مشغّل الاختبار (Intent)"),
    LOCAL_STORE_ONLY("مخزّن محلياً على الجهاز — تحقق من تسجيله في Firebase"),
    NONE("غير متوفر بعد — شغّل فحصاً لإنشاء رمز Debug الرسمي"),
}

data class AppCheckDiagnosticState(
    val providerMode: AppCheckProviderMode = AppCheckProviderMode.UNINITIALIZED,
    val initialized: Boolean = false,
    val debugTokenSource: AppCheckDebugTokenSource = AppCheckDebugTokenSource.NOT_APPLICABLE,
    val storedTokenMasked: String = "",
    val lastInitError: String = "",
    val lastTokenProbeOk: Boolean? = null,
    val lastTokenProbeError: String = "",
    val lastTokenProbeAtLabel: String = "",
)

data class AppCheckTokenProbeResult(
    val success: Boolean,
    val providerMode: AppCheckProviderMode,
    val errorDetail: String = "",
    val userMessageAr: String = "",
    val checkedAtLabel: String = "",
)

object AppCheckDiagnostics {
    @Volatile
    private var factoryInstalled: Boolean = false

    private val _state = MutableStateFlow(AppCheckDiagnosticState())
    val state: StateFlow<AppCheckDiagnosticState> = _state.asStateFlow()

    internal fun markFactoryInstalled(): Boolean {
        val already = factoryInstalled
        factoryInstalled = true
        return !already
    }

    internal fun updateState(transform: (AppCheckDiagnosticState) -> AppCheckDiagnosticState) {
        _state.update(transform)
    }

    internal fun resetForTest() {
        factoryInstalled = false
        _state.value = AppCheckDiagnosticState()
    }
}

internal fun persistDebugTokenFromIntent(
    context: Context,
    persistenceKey: String,
    intent: Intent?,
): Boolean {
    val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
    if (debugToken.isNullOrEmpty()) return false
    val prefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    // Synchronous commit ensures secret is stored before DebugAppCheckProviderFactory reads it.
    return prefs.edit()
        .putString(DEBUG_SECRET_KEY, debugToken)
        .commit()
}

internal fun readStoredDebugSecretRaw(context: Context, persistenceKey: String): String? {
    val prefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
    return prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * Debug-only helper so the owner can copy the genuine token stored by Firebase's
 * DebugAppCheckProvider on a physical device (without ADB/logcat) and register it
 * in Firebase Console -> App Check -> Manage debug tokens.
 * Never generates, invents, or hardcodes any token, and always returns null in Release.
 */
fun readAppCheckDebugSecretForOwnerCopy(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        readStoredDebugSecretRaw(context, persistenceKey)
    } catch (e: Exception) {
        Log.w(TAG, "Unable to read App Check debug secret from local store", e)
        null
    }
}

fun maskTokenForDisplay(token: String?): String {
    val clean = token?.trim().orEmpty()
    if (clean.isEmpty()) return ""
    return if (clean.length <= 10) {
        "${clean.take(2)}••••${clean.takeLast(2)}"
    } else {
        "${clean.take(6)}••••${clean.takeLast(4)}"
    }
}

fun classifyAppCheckProbeError(
    rawMessage: String,
    isDebugBuild: Boolean = BuildConfig.DEBUG,
): String {
    val lower = rawMessage.lowercase()
    return when {
        "too many attempts" in lower || "429" in lower ->
            "تجاوزت حد محاولات App Check مؤقتاً. انتظر قليلاً ثم أعد الفحص."
        "403" in lower || "app attestation failed" in lower || "attestation" in lower ||
            "permission_denied" in lower || "invalid" in lower && "token" in lower ->
            if (isDebugBuild) {
                "رفض Firebase رمز App Check الحالي (403). تأكد من تسجيل رمز Debug الظاهر في الإعدادات داخل Firebase Console → App Check → Manage debug tokens."
            } else {
                "رفض Firebase التحقق الأمني (reCAPTCHA/App Check 403). تأكد من ربط مفتاح reCAPTCHA وبصمة Release في Firebase Console."
            }
        "network" in lower || "unable to resolve" in lower || "timeout" in lower || "connection" in lower ->
            "تعذر الاتصال بخادم التحقق من App Check. تحقق من الإنترنت وحاول مجدداً."
        "not found" in lower || "disabled" in lower || "api has not been used" in lower ->
            "خدمة Firebase App Check أو AI Logic غير مفعّلة بالكامل لهذا المشروع في Firebase Console."
        rawMessage.isNotBlank() ->
            "فشل التحقق من App Check: ${rawMessage.take(180)}"
        else ->
            "تعذر الحصول على رمز App Check من Firebase."
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val wroteFromIntent = persistDebugTokenFromIntent(context, persistenceKey, intent)
            val storedSecret = readStoredDebugSecretRaw(context, persistenceKey)
            val tokenSource = when {
                wroteFromIntent -> AppCheckDebugTokenSource.INTENT_EXTRA
                !storedSecret.isNullOrEmpty() -> AppCheckDebugTokenSource.LOCAL_STORE_ONLY
                else -> AppCheckDebugTokenSource.NONE
            }

            if (wroteFromIntent) {
                Log.d(TAG, "App Check debug secret configured from launch Intent extra.")
            } else if (!storedSecret.isNullOrEmpty()) {
                Log.i(TAG, "No debug token in Intent extra; reusing existing local DebugAppCheckProvider store.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra or local store. Register the SDK debug token in Firebase Console.")
            }

            if (AppCheckDiagnostics.markFactoryInstalled()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }

            AppCheckDiagnostics.updateState { prev ->
                prev.copy(
                    providerMode = AppCheckProviderMode.DEBUG,
                    initialized = true,
                    debugTokenSource = tokenSource,
                    storedTokenMasked = maskTokenForDisplay(storedSecret),
                    lastInitError = "",
                )
            }
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    if (AppCheckDiagnostics.markFactoryInstalled()) {
                        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                        )
                        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                    }
                    AppCheckDiagnostics.updateState { prev ->
                        prev.copy(
                            providerMode = AppCheckProviderMode.RECAPTCHA,
                            initialized = true,
                            debugTokenSource = AppCheckDebugTokenSource.NOT_APPLICABLE,
                            storedTokenMasked = "",
                            lastInitError = "",
                        )
                    }
                } else {
                    val err = "recaptcha_site_key resource string is blank."
                    Log.e(TAG, err)
                    AppCheckDiagnostics.updateState { prev ->
                        prev.copy(
                            providerMode = AppCheckProviderMode.ERROR,
                            initialized = false,
                            debugTokenSource = AppCheckDebugTokenSource.NOT_APPLICABLE,
                            lastInitError = "مفتاح recaptcha_site_key فارغ في موارد التطبيق.",
                        )
                    }
                }
            } else {
                val err = "recaptcha_site_key string resource not found in package."
                Log.e(TAG, err)
                AppCheckDiagnostics.updateState { prev ->
                    prev.copy(
                        providerMode = AppCheckProviderMode.ERROR,
                        initialized = false,
                        debugTokenSource = AppCheckDebugTokenSource.NOT_APPLICABLE,
                        lastInitError = "مورد recaptcha_site_key غير موجود في التطبيق.",
                    )
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        AppCheckDiagnostics.updateState { prev ->
            prev.copy(
                providerMode = AppCheckProviderMode.ERROR,
                initialized = false,
                lastInitError = e.localizedMessage ?: "تعذر تهيئة Firebase App Check.",
            )
        }
    }
}

suspend fun probeAppCheckToken(
    context: Context,
    forceRefresh: Boolean = false,
): AppCheckTokenProbeResult {
    val checkedAt = TaskReportEvaluator.currentTimestampLabel()
    val currentMode = AppCheckDiagnostics.state.value.providerMode
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val tokenResult = FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh).await()
        val hasToken = tokenResult.token.isNotBlank()
        val refreshedSecret = if (BuildConfig.DEBUG) {
            readAppCheckDebugSecretForOwnerCopy(context)
        } else {
            null
        }
        val message = if (hasToken) {
            "تم التحقق من رمز Firebase App Check بنجاح."
        } else {
            "أرجع Firebase رمز App Check فارغاً."
        }
        AppCheckDiagnostics.updateState { prev ->
            val updatedSource = if (BuildConfig.DEBUG && prev.debugTokenSource == AppCheckDebugTokenSource.NONE && !refreshedSecret.isNullOrEmpty()) {
                AppCheckDebugTokenSource.LOCAL_STORE_ONLY
            } else {
                prev.debugTokenSource
            }
            prev.copy(
                debugTokenSource = updatedSource,
                storedTokenMasked = if (BuildConfig.DEBUG) maskTokenForDisplay(refreshedSecret) else "",
                lastTokenProbeOk = hasToken,
                lastTokenProbeError = if (hasToken) "" else message,
                lastTokenProbeAtLabel = checkedAt,
            )
        }
        AppCheckTokenProbeResult(
            success = hasToken,
            providerMode = currentMode,
            errorDetail = if (hasToken) "" else "EMPTY_TOKEN",
            userMessageAr = message,
            checkedAtLabel = checkedAt,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val raw = e.message.orEmpty().ifBlank { e.javaClass.simpleName }
        val friendly = classifyAppCheckProbeError(raw, BuildConfig.DEBUG)
        Log.e(TAG, "App Check token probe failed: $raw", e)
        val refreshedSecret = if (BuildConfig.DEBUG) {
            readAppCheckDebugSecretForOwnerCopy(context)
        } else {
            null
        }
        AppCheckDiagnostics.updateState { prev ->
            val updatedSource = if (BuildConfig.DEBUG && prev.debugTokenSource == AppCheckDebugTokenSource.NONE && !refreshedSecret.isNullOrEmpty()) {
                AppCheckDebugTokenSource.LOCAL_STORE_ONLY
            } else {
                prev.debugTokenSource
            }
            prev.copy(
                debugTokenSource = updatedSource,
                storedTokenMasked = if (BuildConfig.DEBUG) maskTokenForDisplay(refreshedSecret) else "",
                lastTokenProbeOk = false,
                lastTokenProbeError = friendly,
                lastTokenProbeAtLabel = checkedAt,
            )
        }
        AppCheckTokenProbeResult(
            success = false,
            providerMode = currentMode,
            errorDetail = raw.take(300),
            userMessageAr = friendly,
            checkedAtLabel = checkedAt,
        )
    }
}

