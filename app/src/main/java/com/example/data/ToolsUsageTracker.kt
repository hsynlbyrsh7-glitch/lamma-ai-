package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/**
 * Honest runtime status classification for every provider shown in Smart Tools Gateway.
 * Never invents fake quotas or fake billing figures.
 */
enum class ProviderAvailability(val labelAr: String) {
    READY("متاح محلياً / عبر التطبيق"),
    ACTIVE_FALLBACK("نموذج احتياطي جاهز"),
    UNCONFIGURED_API("غير مهيأ — يحتاج مفتاح API"),
    REQUIRES_BILLING("يتطلب خطة مدفوعة / Blaze"),
    LOCAL_NOT_DEPLOYED("محلي — غير منشور على خادم"),
    DEGRADED("أخطاء حديثة — راجع السجل"),
}

data class ProviderMetricSnapshot(
    val providerId: String,
    val requests: Int = 0,
    val successes: Int = 0,
    val failures: Int = 0,
    val totalLatencyMs: Long = 0L,
    val lastLatencyMs: Long = 0L,
    val lastError: String = "",
    val lastUsedAtMs: Long = 0L,
) {
    val averageLatencyMs: Long
        get() = if (successes > 0) totalLatencyMs / successes else 0L

    val successRatePercent: Int?
        get() = if (requests > 0) ((successes * 100) / requests).coerceIn(0, 100) else null
}

/**
 * Tracks real, observed calls to AI models, URL fetching, local TTS, and external gateways.
 * Safe for pure JVM unit tests (persistence is optional and only attached on Android).
 */
object ToolsUsageTracker {
    const val PROVIDER_AI_PRIMARY = "ai_primary"
    const val PROVIDER_AI_FALLBACK = "ai_fallback"
    const val PROVIDER_URL_FETCHER = "url_fetcher"
    const val PROVIDER_DOCUMENT_READER = "document_reader"
    const val PROVIDER_TTS_LOCAL = "tts_local"
    const val PROVIDER_SEARCH_WEB_EXT = "search_web_external"
    const val PROVIDER_VISUAL_SEARCH_EXT = "visual_search_external"
    const val PROVIDER_IMAGE_GEN_CLOUD = "image_gen_cloud"
    const val PROVIDER_VIDEO_GEN_CLOUD = "video_gen_cloud"
    const val PROVIDER_SOCIAL_BROKER = "social_oauth_broker"

    private const val PREFS_NAME = "lamma_tools_usage_tracker"
    private const val PREFS_KEY = "metrics_json"

    private val lock = Any()
    private val _snapshots = MutableStateFlow<Map<String, ProviderMetricSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<String, ProviderMetricSnapshot>> = _snapshots.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun attachContext(context: Context) {
        val ctx = context.applicationContext
        if (appContext != null) return
        synchronized(lock) {
            if (appContext != null) return
            appContext = ctx
            loadFromPrefsLocked(ctx)
        }
    }

    fun recordSuccess(providerId: String, latencyMs: Long, nowMs: Long = System.currentTimeMillis()) {
        val safeLatency = latencyMs.coerceAtLeast(0L)
        synchronized(lock) {
            _snapshots.update { current ->
                val prev = current[providerId] ?: ProviderMetricSnapshot(providerId)
                val updated = prev.copy(
                    requests = prev.requests + 1,
                    successes = prev.successes + 1,
                    totalLatencyMs = prev.totalLatencyMs + safeLatency,
                    lastLatencyMs = safeLatency,
                    lastError = "",
                    lastUsedAtMs = nowMs,
                )
                val next = current + (providerId to updated)
                saveToPrefsLocked(next)
                next
            }
        }
    }

    fun recordFailure(
        providerId: String,
        latencyMs: Long,
        errorMessage: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val safeLatency = latencyMs.coerceAtLeast(0L)
        val cleanError = errorMessage.trim().take(240)
        synchronized(lock) {
            _snapshots.update { current ->
                val prev = current[providerId] ?: ProviderMetricSnapshot(providerId)
                val updated = prev.copy(
                    requests = prev.requests + 1,
                    failures = prev.failures + 1,
                    lastLatencyMs = safeLatency,
                    lastError = cleanError,
                    lastUsedAtMs = nowMs,
                )
                val next = current + (providerId to updated)
                saveToPrefsLocked(next)
                next
            }
        }
    }

    fun snapshotFor(providerId: String): ProviderMetricSnapshot =
        _snapshots.value[providerId] ?: ProviderMetricSnapshot(providerId)

    fun resetAll() {
        synchronized(lock) {
            _snapshots.value = emptyMap()
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.remove(PREFS_KEY)
                ?.apply()
        }
    }

    private fun loadFromPrefsLocked(context: Context) {
        runCatching {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREFS_KEY, null) ?: return
            val root = JSONObject(raw)
            val parsed = mutableMapOf<String, ProviderMetricSnapshot>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                parsed[id] = ProviderMetricSnapshot(
                    providerId = id,
                    requests = obj.optInt("requests", 0),
                    successes = obj.optInt("successes", 0),
                    failures = obj.optInt("failures", 0),
                    totalLatencyMs = obj.optLong("totalLatencyMs", 0L),
                    lastLatencyMs = obj.optLong("lastLatencyMs", 0L),
                    lastError = obj.optString("lastError", ""),
                    lastUsedAtMs = obj.optLong("lastUsedAtMs", 0L),
                )
            }
            _snapshots.value = parsed
        }
    }

    private fun saveToPrefsLocked(data: Map<String, ProviderMetricSnapshot>) {
        val ctx = appContext ?: return
        runCatching {
            val root = JSONObject()
            data.forEach { (id, m) ->
                val obj = JSONObject()
                    .put("requests", m.requests)
                    .put("successes", m.successes)
                    .put("failures", m.failures)
                    .put("totalLatencyMs", m.totalLatencyMs)
                    .put("lastLatencyMs", m.lastLatencyMs)
                    .put("lastError", m.lastError)
                    .put("lastUsedAtMs", m.lastUsedAtMs)
                root.put(id, obj)
            }
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREFS_KEY, root.toString())
                .apply()
        }
    }
}
