package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted OAuth session persisted locally on device.
 * Never holds account passwords, client_secret, or app_secret.
 */
data class StoredOAuthSession(
    val platform: SocialPlatform,
    val accessToken: String,
    val grantedScopes: List<String>,
    val expiresAtEpochMs: Long = 0L,
    val accountId: String = "",
    val accountLabel: String = "",
    val savedAtEpochMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs > 0L && nowMs >= (expiresAtEpochMs - 60_000L)
}

interface TokenCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(payload: String): String?
}

/**
 * Hardware-backed Android Keystore AES/GCM/NoPadding cipher with a unique
 * random 12-byte IV per encrypted record.
 */
class AndroidKeystoreTokenCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : TokenCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null)
        if (existing is SecretKey) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER,
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    override fun decrypt(payload: String): String? = runCatching {
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        if (iv.size != 12 || ciphertext.isEmpty()) return null

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "lamma_oauth_aes_gcm_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}

/**
 * Software AES-GCM cipher strictly for local JVM/Robolectric unit tests
 * where AndroidKeyStore is unavailable.
 */
internal class InMemoryAesGcmCipher(
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey(),
) : TokenCipher {
    private val random = SecureRandom()

    override fun encrypt(plaintext: String): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(ciphertext, Base64.NO_WRAP)}"
    }

    override fun decrypt(payload: String): String? = runCatching {
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()
}

/**
 * Stores OAuth tokens encrypted via Android Keystore and the non-secret HTTPS
 * URL of the owner's Cloudflare Workers OAuth Broker.
 * Excluded from Android Auto Backup and device-to-device transfers.
 */
class SecureTokenStore(
    private val prefs: SharedPreferences,
    private val cipher: TokenCipher,
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        cipher = AndroidKeystoreTokenCipher(),
    )

    fun saveSession(session: StoredOAuthSession): Result<Unit> = runCatching {
        require(session.accessToken.isNotBlank()) { "رمز الوصول فارغ." }
        val json = JSONObject().apply {
            put("platform", session.platform.name)
            put("accessToken", session.accessToken)
            put("grantedScopes", JSONArray(session.grantedScopes))
            put("expiresAtEpochMs", session.expiresAtEpochMs)
            put("accountId", session.accountId)
            put("accountLabel", session.accountLabel)
            put("savedAtEpochMs", session.savedAtEpochMs)
        }.toString()
        val encrypted = cipher.encrypt(json)
        val ok = prefs.edit().putString(sessionKey(session.platform), encrypted).commit()
        if (!ok) error("تعذر حفظ الجلسة المشفرة محلياً.")
    }

    fun readSession(platform: SocialPlatform): StoredOAuthSession? {
        val key = sessionKey(platform)
        val payload = prefs.getString(key, null) ?: return null
        val decrypted = cipher.decrypt(payload)
        if (decrypted == null) {
            // Wipe unreadable/corrupted entry safely.
            prefs.edit().remove(key).apply()
            return null
        }
        return runCatching {
            val obj = JSONObject(decrypted)
            val scopesArr = obj.optJSONArray("grantedScopes") ?: JSONArray()
            val scopes = buildList {
                for (i in 0 until scopesArr.length()) {
                    val s = scopesArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
            StoredOAuthSession(
                platform = SocialPlatform.fromRaw(obj.optString("platform", platform.name)),
                accessToken = obj.getString("accessToken"),
                grantedScopes = scopes,
                expiresAtEpochMs = obj.optLong("expiresAtEpochMs", 0L),
                accountId = obj.optString("accountId", ""),
                accountLabel = obj.optString("accountLabel", ""),
                savedAtEpochMs = obj.optLong("savedAtEpochMs", 0L),
            )
        }.getOrNull()
    }

    fun hasSession(platform: SocialPlatform): Boolean = readSession(platform) != null

    fun clearSession(platform: SocialPlatform) {
        prefs.edit().remove(sessionKey(platform)).commit()
    }

    fun clearAll() {
        val editor = prefs.edit()
        SocialPlatform.entries.forEach { editor.remove(sessionKey(it)) }
        editor.commit()
    }

    fun saveBrokerBaseUrl(rawUrl: String): Result<String> =
        validateBrokerBaseUrl(rawUrl).onSuccess { normalized ->
            prefs.edit().putString(KEY_BROKER_BASE_URL, normalized).commit()
        }

    fun getBrokerBaseUrl(): String =
        prefs.getString(KEY_BROKER_BASE_URL, null).orEmpty()

    fun clearBrokerBaseUrl() {
        prefs.edit().remove(KEY_BROKER_BASE_URL).commit()
    }

    private fun sessionKey(platform: SocialPlatform): String = "oauth_session_${platform.name}"

    companion object {
        const val PREFS_NAME = "lamma_secure_oauth_tokens"
        private const val KEY_BROKER_BASE_URL = "oauth_broker_base_url"

        /**
         * Validates that the OAuth Broker URL is strictly HTTPS, has no embedded
         * credentials/query/fragment, and does not target localhost or private IPs.
         */
        fun validateBrokerBaseUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("أدخل رابط خادم OAuth Broker بصيغة HTTPS."))
            }
            val uri = runCatching { URI(trimmed) }.getOrElse {
                return Result.failure(IllegalArgumentException("صيغة الرابط غير صالحة."))
            }
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("يُشترط استخدام بروتوكول HTTPS الآمن فقط."))
            }
            if (!uri.rawUserInfo.isNullOrEmpty()) {
                return Result.failure(IllegalArgumentException("يُمنع تضمين بيانات دخول داخل الرابط."))
            }
            if (!uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) {
                return Result.failure(IllegalArgumentException("يجب إدخال عنوان الخادم الأساسي فقط بدون استعلامات."))
            }
            val host = uri.host?.lowercase()?.trim()
            if (host.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("اسم المضيف غير موجود في الرابط."))
            }
            if (isDisallowedHost(host)) {
                return Result.failure(IllegalArgumentException("لا يُسمح باستخدام عناوين محلية أو شبكات خاصة لخادم OAuth."))
            }
            val normalizedPath = uri.rawPath?.trimEnd('/').orEmpty()
            val portSuffix = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
            return Result.success("https://$host$portSuffix$normalizedPath")
        }

        internal fun isDisallowedHost(host: String): Boolean {
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
            if (host == "0.0.0.0" || host == "::1" || host == "[::1]") return true
            val literal = host.removePrefix("[").removeSuffix("]")
            val looksLikeIp = literal.matches(Regex("^[0-9.]+$")) || literal.contains(":")
            if (!looksLikeIp) return false
            val addr = runCatching { InetAddress.getByName(literal) }.getOrNull() ?: return true
            if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress) {
                return true
            }
            if (addr is Inet4Address) {
                val b = addr.address
                val o0 = b[0].toInt() and 0xFF
                val o1 = b[1].toInt() and 0xFF
                if (o0 == 100 && o1 in 64..127) return true // CGNAT
                if (o0 == 169 && o1 == 254) return true // Link-local / cloud metadata
            }
            if (addr is Inet6Address) {
                val b0 = addr.address[0].toInt() and 0xFF
                if (b0 and 0xFE == 0xFC) return true // ULA fc00::/7
            }
            return false
        }
    }
}
