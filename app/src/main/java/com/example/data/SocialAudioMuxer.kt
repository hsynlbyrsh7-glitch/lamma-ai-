package com.example.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

data class VoiceoverResult(
    val wavFile: File? = null,
    val noteAr: String = "",
)

/**
 * Real on-device audio synthesis (Android TTS -> WAV) and AAC/MP4 muxing helper.
 * Works purely offline with zero paid APIs and zero broad storage permissions.
 */
object SocialAudioMuxer {

    suspend fun synthesizeArabicVoiceover(
        context: Context,
        script: String,
        outputDir: File,
    ): VoiceoverResult = withContext(Dispatchers.Main) {
        val clean = script.trim().take(450)
        if (clean.isEmpty()) return@withContext VoiceoverResult(null, "لا يوجد نص للتعليق الصوتي.")
        outputDir.mkdirs()
        val wavFile = File(outputDir, "vo_${UUID.randomUUID().toString().take(8)}.wav")

        val result = withTimeoutOrNull(14_000L) {
            suspendCancellableCoroutine { cont ->
                var ttsRef: TextToSpeech? = null
                fun finish(res: VoiceoverResult) {
                    runCatching { ttsRef?.stop(); ttsRef?.shutdown() }
                    if (cont.isActive) cont.resume(res)
                }

                ttsRef = TextToSpeech(context.applicationContext) { initStatus ->
                    val tts = ttsRef
                    if (initStatus != TextToSpeech.SUCCESS || tts == null) {
                        finish(VoiceoverResult(null, "محرك النطق (TTS) غير متاح على هذا الجهاز."))
                        return@TextToSpeech
                    }
                    val arLocale = Locale.forLanguageTag("ar")
                    val langRes = tts.setLanguage(arLocale)
                    val chosenNote = if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        finish(VoiceoverResult(null, "حزمة الصوت العربي TTS غير مثبتة في إعدادات الجهاز — تم إنشاء الفيديو بدون تعليق صوتي."))
                        return@TextToSpeech
                    } else {
                        "تم توليد التعليق الصوتي العربي محلياً (TTS)"
                    }
                    tts.setSpeechRate(1.0f)
                    val uttId = "lamma_vo_${System.currentTimeMillis()}"
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == uttId) {
                                if (wavFile.exists() && wavFile.length() > 1024L) {
                                    finish(VoiceoverResult(wavFile, chosenNote))
                                } else {
                                    finish(VoiceoverResult(null, "لم ينتج محرك TTS ملفاً صوتياً صالحاً."))
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (utteranceId == uttId) {
                                finish(VoiceoverResult(null, "تعذر تحويل النص إلى صوت محلياً."))
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (utteranceId == uttId) {
                                finish(VoiceoverResult(null, "تعذر توليد الصوت محلياً (رمز $errorCode)."))
                            }
                        }
                    })
                    val params = Bundle()
                    val code = tts.synthesizeToFile(clean, params, wavFile, uttId)
                    if (code != TextToSpeech.SUCCESS) {
                        finish(VoiceoverResult(null, "رفض محرك TTS إنشاء الملف الصوتي."))
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { ttsRef?.stop(); ttsRef?.shutdown() }
                }
            }
        }
        result ?: VoiceoverResult(null, "انتهت مهلة توليد الصوت TTS — تم حفظ الفيديو بدون صوت.")
    }

    /**
     * Muxes an existing H.264 MP4 video with either a WAV voiceover file or a user-picked
     * M4A/AAC audio URI. Returns true when outputMp4 contains both video and audio tracks.
     */
    suspend fun muxVideoWithWav(
        videoMp4: File,
        wavFile: File,
        outputMp4: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val wavInfo = parseWavHeader(wavFile)
                ?: throw IllegalStateException("تنسيق ملف الصوت WAV غير مدعوم.")
            val aacTmp = File(outputMp4.parentFile, "tmp_vo_${UUID.randomUUID().toString().take(6)}.m4a")
            try {
                encodePcmWavToM4a(wavFile, wavInfo, aacTmp)
                muxMp4Tracks(videoMp4, aacTmp, outputMp4)
                outputMp4
            } finally {
                runCatching { aacTmp.delete() }
            }
        }
    }

    suspend fun muxVideoWithPickedAudioUri(
        context: Context,
        videoMp4: File,
        audioUri: Uri,
        outputMp4: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val tmpAudio = File(outputMp4.parentFile, "picked_aud_${UUID.randomUUID().toString().take(6)}")
            try {
                context.contentResolver.openInputStream(audioUri)?.use { input ->
                    tmpAudio.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("تعذر قراءة ملف الصوت المختار.")
                muxMp4Tracks(videoMp4, tmpAudio, outputMp4)
                outputMp4
            } finally {
                runCatching { tmpAudio.delete() }
            }
        }
    }

    private data class WavHeader(
        val sampleRate: Int,
        val channels: Int,
        val dataOffset: Long,
        val dataSize: Long,
    )

    private fun parseWavHeader(file: File): WavHeader? {
        if (!file.exists() || file.length() < 44L) return null
        RandomAccessFile(file, "r").use { raf ->
            val hdr = ByteArray(12)
            raf.readFully(hdr)
            if (String(hdr, 0, 4) != "RIFF" || String(hdr, 8, 4) != "WAVE") return null
            var sampleRate = 16000
            var channels = 1
            var dataOffset = -1L
            var dataSize = 0L
            while (raf.filePointer + 8 <= raf.length()) {
                val idBytes = ByteArray(4)
                raf.readFully(idBytes)
                val id = String(idBytes)
                val szBuf = ByteArray(4)
                raf.readFully(szBuf)
                val sz = ByteBuffer.wrap(szBuf).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                if (id == "fmt ") {
                    val fmt = ByteArray(sz.toInt().coerceAtLeast(16))
                    raf.readFully(fmt)
                    val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                    bb.short // audioFormat
                    channels = bb.short.toInt().coerceIn(1, 2)
                    sampleRate = bb.int.coerceIn(8000, 48000)
                } else if (id == "data") {
                    dataOffset = raf.filePointer
                    dataSize = sz.coerceAtMost(raf.length() - raf.filePointer)
                    break
                } else {
                    raf.seek(raf.filePointer + sz)
                }
            }
            return if (dataOffset > 0 && dataSize > 0) WavHeader(sampleRate, channels, dataOffset, dataSize) else null
        }
    }

    private fun encodePcmWavToM4a(wavFile: File, header: WavHeader, outM4a: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, header.sampleRate, header.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val bytesPerSample = 2 * header.channels
        var totalSamplesRead = 0L
        var inputDone = false
        var outputDone = false

        try {
            RandomAccessFile(wavFile, "r").use { raf ->
                raf.seek(header.dataOffset)
                var remaining = header.dataSize
                val chunk = ByteArray(4096)
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx)
                            inBuf?.clear()
                            if (remaining <= 0 || inBuf == null) {
                                val ptsUs = (totalSamplesRead * 1_000_000L) / header.sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val toRead = minOf(chunk.size.toLong(), remaining, inBuf.remaining().toLong()).toInt()
                                val read = raf.read(chunk, 0, toRead)
                                if (read <= 0) {
                                    val ptsUs = (totalSamplesRead * 1_000_000L) / header.sampleRate
                                    encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    inBuf.put(chunk, 0, read)
                                    val ptsUs = (totalSamplesRead * 1_000_000L) / header.sampleRate
                                    totalSamplesRead += read / bytesPerSample
                                    remaining -= read
                                    encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                }
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)
                            if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun muxMp4Tracks(videoFile: File, audioFile: File, outMp4: File) {
        val vExt = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
        val aExt = MediaExtractor().apply { setDataSource(audioFile.absolutePath) }
        var muxer: MediaMuxer? = null
        var started = false
        try {
            val vTrack = (0 until vExt.trackCount).firstOrNull {
                vExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: throw IllegalStateException("لا يوجد مسار فيديو في الملف.")
            val aTrack = (0 until aExt.trackCount).firstOrNull {
                val mime = aExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
                mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime.startsWith("audio/mp4a")
            } ?: throw IllegalStateException("تنسيق الصوت المختار غير مدعوم للدمج المباشر (يفضّل M4A/AAC أو تعليق TTS).")

            vExt.selectTrack(vTrack)
            aExt.selectTrack(aTrack)
            val vFormat = vExt.getTrackFormat(vTrack)
            val aFormat = aExt.getTrackFormat(aTrack)
            val videoDurationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) {
                vFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                12_000_000L
            }

            muxer = MediaMuxer(outMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outV = muxer.addTrack(vFormat)
            val outA = muxer.addTrack(aFormat)
            muxer.start()
            started = true

            val buf = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = vExt.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = vExt.sampleTime
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(outV, buf, info)
                vExt.advance()
            }
            while (true) {
                val size = aExt.readSampleData(buf, 0)
                if (size < 0) break
                val t = aExt.sampleTime
                if (t > videoDurationUs + 500_000L) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = t.coerceAtLeast(0L)
                info.flags = if ((aExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(outA, buf, info)
                aExt.advance()
            }
        } finally {
            runCatching { vExt.release() }
            runCatching { aExt.release() }
            if (started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }
}
