package com.example.data.video

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class StitchOutcome(
    val outputFile: File? = null,
    val stitchedCount: Int = 0,
    val messageAr: String,
    val formatMismatch: Boolean = false,
)

/**
 * Lossless H.264/MP4 sequence stitcher using native Android MediaExtractor + MediaMuxer.
 * Strictly honest: concatenates compatible video tracks with continuous presentation timestamps;
 * never claims re-encoded shader transitions or hides format mismatches between different engines.
 */
object ReferenceVideoStitcher {

    suspend fun stitchSceneMp4s(
        inputFiles: List<File>,
        outputFile: File,
    ): StitchOutcome = withContext(Dispatchers.IO) {
        val valid = inputFiles.filter { it.exists() && it.length() > 1024L }
        if (valid.isEmpty()) {
            return@withContext StitchOutcome(messageAr = "لا توجد مشاهد MP4 مولّدة لدمجها.")
        }
        if (valid.size == 1) {
            runCatching { valid.first().copyTo(outputFile, overwrite = true) }
                .onFailure {
                    return@withContext StitchOutcome(messageAr = "تعذر نسخ المشهد النهائي: ${it.message}")
                }
            return@withContext StitchOutcome(
                outputFile = outputFile,
                stitchedCount = 1,
                messageAr = "تم تجهيز المشهد النهائي (مشهد واحد جاهز للمعاينة والتصدير MP4).",
            )
        }

        // Inspect video track format of all inputs before muxing.
        var refMime = ""
        var refWidth = 0
        var refHeight = 0
        for (file in valid) {
            val probe = probeVideoFormat(file)
                ?: return@withContext StitchOutcome(
                    messageAr = "تعذر قراءة مسار الفيديو في ${file.name}. احتُفظ بالمشاهد منفردة للمعاينة.",
                    formatMismatch = true,
                )
            val mime = probe.getString(MediaFormat.KEY_MIME).orEmpty()
            val w = if (probe.containsKey(MediaFormat.KEY_WIDTH)) probe.getInteger(MediaFormat.KEY_WIDTH) else 0
            val h = if (probe.containsKey(MediaFormat.KEY_HEIGHT)) probe.getInteger(MediaFormat.KEY_HEIGHT) else 0
            if (refMime.isEmpty()) {
                refMime = mime
                refWidth = w
                refHeight = h
            } else if (mime != refMime || w != refWidth || h != refHeight) {
                return@withContext StitchOutcome(
                    messageAr = "المشاهد المولّدة لها أبعاد أو ترميزات مختلفة (${refWidth}×${refHeight} مقابل ${w}×${h}) نتيجة استخدام أكثر من محرك. يمكنك معاينة كل مشهد وحفظه منفرداً، أو إعادة توليد المشهد المختلف بنفس المحرك لدمجها في ملف MP4 واحد.",
                    formatMismatch = true,
                )
            }
        }

        var muxer: MediaMuxer? = null
        val tempOut = File(outputFile.parentFile ?: File("."), "stitch_tmp_${System.currentTimeMillis()}.mp4")
        try {
            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var outTrackIndex = -1
            var maxBufferSize = 512 * 1024
            var timeOffsetUs = 0L
            var started = false

            val buffer = ByteBuffer.allocateDirect(maxBufferSize)
            val info = MediaCodec.BufferInfo()

            for (file in valid) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(file.absolutePath)
                    val trackIdx = findVideoTrack(extractor)
                    if (trackIdx < 0) continue
                    extractor.selectTrack(trackIdx)
                    val format = extractor.getTrackFormat(trackIdx)
                    val declaredMax = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                    } else 0
                    val bufToUse = if (declaredMax > maxBufferSize) {
                        maxBufferSize = declaredMax
                        ByteBuffer.allocateDirect(maxBufferSize)
                    } else buffer

                    if (!started) {
                        outTrackIndex = muxer.addTrack(format)
                        muxer.start()
                        started = true
                    }

                    var lastSampleUs = 0L
                    var lastStepUs = 33_333L
                    var prevSampleUs = -1L

                    while (true) {
                        bufToUse.clear()
                        val sampleSize = extractor.readSampleData(bufToUse, 0)
                        if (sampleSize < 0) break
                        val rawTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                        if (prevSampleUs >= 0L && rawTimeUs > prevSampleUs) {
                            lastStepUs = (rawTimeUs - prevSampleUs).coerceIn(10_000L, 100_000L)
                        }
                        prevSampleUs = rawTimeUs
                        lastSampleUs = rawTimeUs

                        info.offset = 0
                        info.size = sampleSize
                        info.presentationTimeUs = timeOffsetUs + rawTimeUs
                        info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else 0

                        muxer.writeSampleData(outTrackIndex, bufToUse, info)
                        extractor.advance()
                    }
                    timeOffsetUs += lastSampleUs + lastStepUs
                } finally {
                    runCatching { extractor.release() }
                }
            }

            if (!started) {
                runCatching { tempOut.delete() }
                return@withContext StitchOutcome(messageAr = "لم يتم العثور على مسارات فيديو قابلة للدمج.")
            }

            muxer.stop()
            muxer.release()
            muxer = null

            if (outputFile.exists()) runCatching { outputFile.delete() }
            if (!tempOut.renameTo(outputFile)) {
                tempOut.copyTo(outputFile, overwrite = true)
                runCatching { tempOut.delete() }
            }

            StitchOutcome(
                outputFile = outputFile,
                stitchedCount = valid.size,
                messageAr = "تم دمج ${valid.size} مشاهد في ملف MP4 واحد بنجاح (${refWidth}×${refHeight}). ملاحظة شفافة: الدمج السريع يطبّق قطعاً مباشراً (Hard Cut) بدون إعادة ترميز للحفاظ على الجودة.",
            )
        } catch (ex: Exception) {
            runCatching { muxer?.release() }
            runCatching { tempOut.delete() }
            StitchOutcome(
                messageAr = "تعذر دمج المشاهد برمجياً على هذا الجهاز: ${ex.message?.take(120) ?: "خطأ MediaMuxer"}. تبقى جميع المشاهد المولّدة محفوظة ويمكن معاينتها منفردة.",
                formatMismatch = true,
            )
        }
    }

    private fun findVideoTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("video/")) return i
        }
        return -1
    }

    private fun probeVideoFormat(file: File): MediaFormat? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val idx = findVideoTrack(extractor)
            if (idx >= 0) extractor.getTrackFormat(idx) else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }
}
