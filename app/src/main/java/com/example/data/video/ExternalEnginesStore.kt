package com.example.data.video

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ExternalConnectionType(val id: String, val labelAr: String) {
    REST_API("rest_api", "REST API"),
    GRADIO_API("gradio_api", "Gradio API"),
    HUGGING_FACE("hugging_face", "Hugging Face");

    companion object {
        fun fromId(id: String): ExternalConnectionType =
            entries.firstOrNull { it.id == id } ?: GRADIO_API
    }
}

/**
 * Metadata record for a user-linked external video engine.
 * API keys are NEVER stored in this object or in JSON; they live separately
 * inside Android Keystore AES/GCM-encrypted SharedPreferences.
 */
data class ExternalEngineConfig(
    val id: String = "ext_${UUID.randomUUID().toString().take(10)}",
    val name: String,
    val endpointUrl: String,
    val connectionType: ExternalConnectionType = ExternalConnectionType.GRADIO_API,
    val apiEndpointName: String = "predict",
    val enabled: Boolean = true,
    val declaredResolution: String = "حسب المحرك الخارجي",
    val declaredDurationLabel: String = "1–5 ث",
    val quotaNote: String = "خارجي / حسب خطتك",
    val hasApiKey: Boolean = false,
    val connectionVerified: Boolean = false,
    val mp4Verified: Boolean = false,
    val lastTestStatusAr: String = "لم يُختَبَر الاتصال بعد.",
    val lastTestedAtMs: Long = 0L,
    val actualWidth: Int = 0,
    val actualHeight: Int = 0,
    val actualDurationSec: Float = 0f,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val providerId: String get() = "external_$id"

    val displayResolutionLabel: String
        get() = if (actualWidth > 0 && actualHeight > 0) {
            "حقيقي: ${actualWidth}×${actualHeight}"
        } else {
            declaredResolution.ifBlank { "حسب المحرك الخارجي" }
        }
}

data class EndpointValidationResult(
    val valid: Boolean,
    val normalizedTarget: String = "",
    val errorAr: String = "",
)

/**
 * Strict validator for external video engine endpoints.
 * Enforces HTTPS, rejects userinfo/command characters, and blocks loopback/LAN/link-local SSRF targets.
 */
object ExternalEndpointValidator {

    private val HF_REPO_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}/[a-zA-Z0-9][a-zA-Z0-9._-]{0,95}$")
    private val SAFE_ENDPOINT_NAME_REGEX = Regex("^[a-zA-Z0-9_/-]{1,64}$")
    private val FORBIDDEN_CHARS = listOf(";", "|", "`", "$", "(", ")", "<", ">", "\n", "\r", "\\", "\"", "'")

    fun validateEndpoint(
        rawInput: String,
        connectionType: ExternalConnectionType,
    ): EndpointValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return EndpointValidationResult(false, errorAr = "أدخل رابط API Endpoint صالحاً.")
        }
        if (FORBIDDEN_CHARS.any { it in trimmed } || trimmed.any { it.isWhitespace() }) {
            return EndpointValidationResult(false, errorAr = "الرابط يحتوي رموزاً أو مسافات غير مسموح بها لأسباب أمنية.")
        }

        // Hugging Face type accepts either a clean repo ID (owner/space) or an HTTPS *.hf.space URL.
        if (connectionType == ExternalConnectionType.HUGGING_FACE && !trimmed.contains("://")) {
            return if (HF_REPO_REGEX.matches(trimmed) && ".." !in trimmed) {
                EndpointValidationResult(true, normalizedTarget = trimmed)
            } else {
                EndpointValidationResult(
                    false,
                    errorAr = "صيغة مستودع Hugging Face غير صحيحة. استخدم owner/space-name أو رابط https://*.hf.space.",
                )
            }
        }

        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return EndpointValidationResult(false, errorAr = "صيغة الرابط غير صالحة.")

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return EndpointValidationResult(false, errorAr = "يجب أن يبدأ الرابط بـ https:// فقط (اتصال مشفّر إلزامي).")
        }
        if (!uri.rawUserInfo.isNullOrEmpty()) {
            return EndpointValidationResult(false, errorAr = "غير مسموح بتضمين بيانات دخول داخل الرابط.")
        }
        val host = uri.host?.lowercase()?.trimEnd('.').orEmpty()
        if (host.isBlank() || "." !in host) {
            return EndpointValidationResult(false, errorAr = "اسم النطاق غير صالح أو غير مكتمل.")
        }
        if (isBlockedHostName(host)) {
            return EndpointValidationResult(false, errorAr = "غير مسموح بالاتصال بعناوين داخلية أو محلية (localhost / LAN).")
        }
        // Reject raw private/loopback/link-local IP literals.
        if (isPrivateOrLoopbackIpLiteral(host)) {
            return EndpointValidationResult(false, errorAr = "غير مسموح باستخدام عناوين IP داخلية أو خاصة.")
        }
        if (connectionType == ExternalConnectionType.HUGGING_FACE &&
            !host.endsWith(".hf.space") && host != "huggingface.co" && !host.endsWith(".huggingface.co")
        ) {
            return EndpointValidationResult(
                false,
                errorAr = "لنطاق Hugging Face يُقبل فقط *.hf.space أو owner/space-name. استخدم REST/Gradio للروابط الأخرى.",
            )
        }
        val normalized = trimmed.trimEnd('/')
        return EndpointValidationResult(true, normalizedTarget = normalized)
    }

    fun sanitizeEndpointName(raw: String, fallback: String = "predict"): String {
        val cleaned = raw.trim().trimStart('/').trimEnd('/')
        return if (cleaned.isNotEmpty() && SAFE_ENDPOINT_NAME_REGEX.matches(cleaned) && ".." !in cleaned) {
            cleaned
        } else {
            fallback
        }
    }

    private fun isBlockedHostName(host: String): Boolean =
        host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".lan") ||
            host == "metadata.google.internal"

    internal fun isPrivateOrLoopbackIpLiteral(host: String): Boolean {
        val isIpv4Literal = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host)
        val isIpv6Literal = ":" in host
        if (!isIpv4Literal && !isIpv6Literal) return false
        return runCatching {
            val addr = InetAddress.getByName(host.trim('[', ']'))
            if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress || addr.isMulticastAddress
            ) return@runCatching true
            when (addr) {
                is Inet4Address -> {
                    val b = addr.address
                    val first = b[0].toInt() and 0xFF
                    val second = b[1].toInt() and 0xFF
                    first == 100 && second in 64..127 // CGNAT 100.64.0.0/10
                }
                is Inet6Address -> {
                    val first = addr.address[0].toInt() and 0xFF
                    (first and 0xFE) == 0xFC // Unique Local Address fc00::/7
                }
                else -> false
            }
        }.getOrDefault(true)
    }
}

/**
 * Local-only persistence for External Engines Hub configurations and Keystore-encrypted API keys.
 * Does NOT touch Firebase, Firestore, Cloudflare Worker, Audio/TTS, or the APK.
 */
object ExternalEnginesStore {

    private const val ENGINES_FILE_NAME = "external_engines.json"
    private const val KEYS_PREFS_NAME = "lamma_external_engines_keys"
    private const val KEYSTORE_ALIAS = "lamma_ext_engines_master_key"

    private fun enginesFile(context: Context): File =
        File(VideoStudioStore.mediaDir(context), ENGINES_FILE_NAME)

    fun loadEngines(context: Context): List<ExternalEngineConfig> = runCatching {
        val file = enginesFile(context)
        if (!file.exists()) return@runCatching emptyList()
        val arr = JSONArray(file.readText(Charsets.UTF_8))
        val prefs = context.getSharedPreferences(KEYS_PREFS_NAME, Context.MODE_PRIVATE)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseConfig(obj)?.let { cfg ->
                    val storedKeyPresent = !prefs.getString(keyPrefName(cfg.id), null).isNullOrBlank()
                    add(cfg.copy(hasApiKey = storedKeyPresent))
                }
            }
        }.sortedByDescending { it.updatedAtMs }
    }.getOrDefault(emptyList())

    fun upsertEngine(context: Context, config: ExternalEngineConfig): List<ExternalEngineConfig> {
        val updated = loadEngines(context).toMutableList()
        val existingIdx = updated.indexOfFirst { it.id == config.id }
        val stamped = config.copy(updatedAtMs = System.currentTimeMillis())
        if (existingIdx >= 0) {
            updated[existingIdx] = stamped
        } else {
            updated.add(0, stamped)
        }
        persist(context, updated)
        return updated
    }

    fun deleteEngine(context: Context, engineId: String): List<ExternalEngineConfig> {
        clearApiKey(context, engineId)
        val remaining = loadEngines(context).filterNot { it.id == engineId }
        persist(context, remaining)
        return remaining
    }

    fun setEnabled(context: Context, engineId: String, enabled: Boolean): List<ExternalEngineConfig> {
        val updated = loadEngines(context).map { cfg ->
            if (cfg.id == engineId) cfg.copy(enabled = enabled, updatedAtMs = System.currentTimeMillis()) else cfg
        }
        persist(context, updated)
        return updated
    }

    fun updateVerification(
        context: Context,
        engineId: String,
        connectionVerified: Boolean? = null,
        mp4Verified: Boolean? = null,
        statusAr: String,
        actualWidth: Int? = null,
        actualHeight: Int? = null,
        actualDurationSec: Float? = null,
    ): List<ExternalEngineConfig> {
        val now = System.currentTimeMillis()
        val updated = loadEngines(context).map { cfg ->
            if (cfg.id == engineId) {
                cfg.copy(
                    connectionVerified = connectionVerified ?: cfg.connectionVerified,
                    mp4Verified = mp4Verified ?: cfg.mp4Verified,
                    lastTestStatusAr = statusAr.take(220),
                    lastTestedAtMs = now,
                    actualWidth = actualWidth ?: cfg.actualWidth,
                    actualHeight = actualHeight ?: cfg.actualHeight,
                    actualDurationSec = actualDurationSec ?: cfg.actualDurationSec,
                    updatedAtMs = now,
                )
            } else cfg
        }
        persist(context, updated)
        return updated
    }

    fun saveApiKey(context: Context, engineId: String, plainApiKey: String): Result<Unit> = runCatching {
        val prefs = context.getSharedPreferences(KEYS_PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = plainApiKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(keyPrefName(engineId)).apply()
            return@runCatching
        }
        val enc = encryptWithKeystore(trimmed)
        prefs.edit().putString(keyPrefName(engineId), enc).apply()
    }

    fun loadApiKey(context: Context, engineId: String): String? = runCatching {
        val enc = context.getSharedPreferences(KEYS_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(keyPrefName(engineId), null) ?: return@runCatching null
        decryptWithKeystore(enc)
    }.getOrNull()

    fun clearApiKey(context: Context, engineId: String) {
        context.getSharedPreferences(KEYS_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyPrefName(engineId))
            .apply()
    }

    private fun keyPrefName(engineId: String): String = "enc_key_$engineId"

    private fun persist(context: Context, list: List<ExternalEngineConfig>) {
        val arr = JSONArray()
        list.forEach { arr.put(serializeConfig(it)) }
        enginesFile(context).writeText(arr.toString(2), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encryptWithKeystore(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(payload: String): String? {
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    internal fun serializeConfig(c: ExternalEngineConfig): JSONObject = JSONObject()
        .put("id", c.id)
        .put("name", c.name)
        .put("endpointUrl", c.endpointUrl)
        .put("connectionType", c.connectionType.id)
        .put("apiEndpointName", c.apiEndpointName)
        .put("enabled", c.enabled)
        .put("declaredResolution", c.declaredResolution)
        .put("declaredDurationLabel", c.declaredDurationLabel)
        .put("quotaNote", c.quotaNote)
        .put("hasApiKey", c.hasApiKey)
        .put("connectionVerified", c.connectionVerified)
        .put("mp4Verified", c.mp4Verified)
        .put("lastTestStatusAr", c.lastTestStatusAr)
        .put("lastTestedAtMs", c.lastTestedAtMs)
        .put("actualWidth", c.actualWidth)
        .put("actualHeight", c.actualHeight)
        .put("actualDurationSec", c.actualDurationSec.toDouble())
        .put("createdAtMs", c.createdAtMs)
        .put("updatedAtMs", c.updatedAtMs)

    internal fun parseConfig(obj: JSONObject): ExternalEngineConfig? = runCatching {
        val id = obj.optString("id", "").ifBlank { return null }
        val name = obj.optString("name", "").ifBlank { return null }
        val url = obj.optString("endpointUrl", "").ifBlank { return null }
        ExternalEngineConfig(
            id = id,
            name = name,
            endpointUrl = url,
            connectionType = ExternalConnectionType.fromId(obj.optString("connectionType", "gradio_api")),
            apiEndpointName = obj.optString("apiEndpointName", "predict"),
            enabled = obj.optBoolean("enabled", true),
            declaredResolution = obj.optString("declaredResolution", "حسب المحرك الخارجي"),
            declaredDurationLabel = obj.optString("declaredDurationLabel", "1–5 ث"),
            quotaNote = obj.optString("quotaNote", "خارجي / حسب خطتك"),
            hasApiKey = obj.optBoolean("hasApiKey", false),
            connectionVerified = obj.optBoolean("connectionVerified", false),
            mp4Verified = obj.optBoolean("mp4Verified", false),
            lastTestStatusAr = obj.optString("lastTestStatusAr", "لم يُختَبَر الاتصال بعد."),
            lastTestedAtMs = obj.optLong("lastTestedAtMs", 0L),
            actualWidth = obj.optInt("actualWidth", 0),
            actualHeight = obj.optInt("actualHeight", 0),
            actualDurationSec = obj.optDouble("actualDurationSec", 0.0).toFloat(),
            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
        )
    }.getOrNull()
}
