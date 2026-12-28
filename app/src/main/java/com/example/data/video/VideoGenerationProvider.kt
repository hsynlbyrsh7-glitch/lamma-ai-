package com.example.data.video

import java.io.File

/**
 * Unified Multi-Provider contract for video generation engines.
 * New engines (e.g., future free Wan 2.2 tunnel or third-party API) plug in by implementing this interface.
 */
interface VideoGenerationProvider {
    val info: VideoProviderInfo

    suspend fun checkHealth(): ProviderHealth

    suspend fun generateVideo(
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String? = null,
        onProgress: (VideoGenProgress) -> Unit = {},
    ): Result<VideoGenResult>
}

/**
 * Manages registered video providers and optional automatic fallback across free engines.
 */
class VideoProviderRegistry(
    providers: List<VideoGenerationProvider> = defaultProviders(),
) {
    private val mutableProviders = providers.toMutableList()

    fun all(): List<VideoGenerationProvider> = mutableProviders.toList()

    fun findById(id: String): VideoGenerationProvider? =
        mutableProviders.firstOrNull { it.info.id == id }

    fun register(provider: VideoGenerationProvider) {
        mutableProviders.removeAll { it.info.id == provider.info.id }
        mutableProviders.add(provider)
    }

    fun unregister(id: String) {
        mutableProviders.removeAll { it.info.id == id }
    }

    /**
     * Generates using the preferred provider first. When `enableFallback` is true and the
     * primary fails (e.g., quota exhausted or space busy), tries remaining T2V-capable providers in order.
     * Reports every failed provider cleanly via `onEngineFailed` so UI can mark quota exhaustion accurately.
     */
    suspend fun generateWithFallback(
        preferredProviderId: String,
        request: VideoGenRequest,
        outputDir: File,
        hfToken: String? = null,
        enableFallback: Boolean = true,
        onProgress: (VideoGenProgress) -> Unit = {},
        onEngineFailed: (providerId: String, isQuotaExhausted: Boolean, reasonAr: String) -> Unit = { _, _, _ -> },
    ): Result<VideoGenResult> {
        val preferred = findById(preferredProviderId)
        val ordered = buildList {
            if (preferred != null) add(preferred)
            if (enableFallback) {
                mutableProviders
                    .filter {
                        it.info.id != preferredProviderId &&
                            it.info.supportsTextToVideo &&
                            !it.info.requiresInputImage
                    }
                    .forEach { add(it) }
            }
        }
        if (ordered.isEmpty()) {
            return Result.failure(IllegalStateException("لا يوجد أي محرك فيديو مسجّل حالياً."))
        }

        val errors = mutableListOf<String>()
        for (provider in ordered) {
            val estimate = SmartDurationResolver.resolve(
                prompt = request.prompt,
                provider = provider.info,
                mode = request.durationMode,
                manualDurationSec = request.durationSeconds,
                characterConsistencyNote = request.characterConsistencyNote,
                stylePreset = request.stylePreset,
            )
            val providerRequest = request.copy(
                durationSeconds = estimate.selectedSeconds,
                useSmartDuration = estimate.usesNativeApiAutoDuration,
            )
            val res = provider.generateVideo(
                request = providerRequest,
                outputDir = outputDir,
                hfToken = hfToken,
                onProgress = onProgress,
            )
            if (res.isSuccess) return res
            val ex = res.exceptionOrNull()
            // Never silently mask user cancellation.
            if (ex is kotlinx.coroutines.CancellationException) {
                return res
            }
            val msg = ex?.message ?: "خطأ غير معروف"
            val isQuota = GradioSseClient.isQuotaError(msg)
            onEngineFailed(provider.info.id, isQuota, msg)
            errors += "${provider.info.displayNameAr}: $msg"
        }
        return Result.failure(
            IllegalStateException(
                "تعذر توليد الفيديو عبر المحركات المتاحة:\n" + errors.take(5).joinToString("\n• ", prefix = "• ") +
                    if (errors.size > 5) "\n(ومحركات أخرى: ${errors.size - 5})" else ""
            )
        )
    }

    companion object {
        fun defaultProviders(): List<VideoGenerationProvider> =
            VideoEngineCatalog.buildAll20Providers()
    }
}
