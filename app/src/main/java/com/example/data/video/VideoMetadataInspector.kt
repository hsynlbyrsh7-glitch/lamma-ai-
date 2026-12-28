package com.example.data.video

import android.media.MediaMetadataRetriever
import java.io.File

data class DecodedVideoMeta(
    val width: Int,
    val height: Int,
    val durationSec: Float,
    val hasAudio: Boolean,
)

/**
 * Reads genuine encoded dimensions, duration, and audio presence directly from a downloaded MP4.
 * Falls back safely in local JVM unit tests where native MediaMetadataRetriever is unavailable.
 * Never claims upscaled or higher resolution than the real encoded stream.
 */
object VideoMetadataInspector {
    fun inspect(
        file: File,
        fallbackWidth: Int,
        fallbackHeight: Int,
        fallbackDurationSec: Float,
    ): DecodedVideoMeta = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.takeIf { it > 0 } ?: fallbackWidth
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.takeIf { it > 0 } ?: fallbackHeight
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it > 0L }
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) == true
            val durSec = durMs?.let { it / 1000f } ?: fallbackDurationSec
            DecodedVideoMeta(width = w, height = h, durationSec = durSec, hasAudio = hasAudio)
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(
        DecodedVideoMeta(
            width = fallbackWidth,
            height = fallbackHeight,
            durationSec = fallbackDurationSec,
            hasAudio = false,
        )
    )
}
