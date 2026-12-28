package com.example.data.video

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.SocialAudioMuxer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Free Modern Standard Arabic (العربية الفصحى) Text-to-Speech engine + scene-sync audio builder.
 * Primary: Neural Arabic voices on free Hugging Face CPU Space (`innoai/Edge-TTS-Text-to-Speech`).
 * Fallback: On-device Android TextToSpeech (`ar`) when offline.
 * Colloquial dialect voices are intentionally excluded.
 */
object ArabicMsaTtsService {

    const val EDGE_TTS_HOST = "https://innoai-edge-tts-text-to-speech.hf.space"
    const val EDGE_TTS_SPACE_ID = "innoai/Edge-TTS-Text-to-Speech"
    const val EDGE_TTS_ENDPOINT = "tts_interface"

    private const val TARGET_SAMPLE_RATE = 24_000
    private const val MAX_SCENE_TEXT_CHARS = 600
    private const val MAX_TOTAL_AUDIO_SECONDS = 120

    suspend fun checkCloudTtsHealth(
        httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
    ): ProviderHealth =
        GradioSseClient.checkHfSpaceHealth("edge_tts_msa_hf", EDGE_TTS_SPACE_ID, httpClient)

    /**
     * Synthesizes a single Arabic MSA clip via the free neural cloud API, falling back to Android TTS.
     */
    suspend fun synthesizeSingleClip(
        context: Context,
        text: String,
        voice: ArabicMsaVoice,
        speechRatePercent: Int,
        pitchHz: Int,
        outputDir: File,
        httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
    ): Result<AudioSynthResult> = runCatching {
        val clean = text.trim().take(MAX_SCENE_TEXT_CHARS)
        require(clean.isNotEmpty()) { "أدخل نص التعليق الصوتي بالفصحى أولاً." }
        outputDir.mkdirs()

        val t0 = System.currentTimeMillis()
        val safeRate = speechRatePercent.coerceIn(-40, 40)
        val safePitch = pitchHz.coerceIn(-15, 15)

        val cloudRes = runCatching {
            synthesizeViaEdgeTtsSpace(
                text = clean,
                voice = voice,
                ratePercent = safeRate,
                pitchHz = safePitch,
                outputDir = outputDir,
                httpClient = httpClient,
            )
        }
        if (cloudRes.isSuccess) {
            val mp3File = cloudRes.getOrThrow()
            val durationMs = queryAudioDurationMs(mp3File)
            return@runCatching AudioSynthResult(
                localAudioFile = mp3File,
                formatLabel = "MP3 Neural",
                engineNameAr = "Edge-TTS Neural (مجاني)",
                voiceLabelAr = voice.displayNameAr,
                durationMs = durationMs,
                elapsedMs = System.currentTimeMillis() - t0,
            )
        }
        val cloudErr = cloudRes.exceptionOrNull()
        if (cloudErr is CancellationException) throw cloudErr

        // Fallback to local Android TTS (Arabic)
        val localFile = synthesizeViaAndroidTts(
            context = context,
            text = clean,
            voice = voice,
            ratePercent = safeRate,
            pitchHz = safePitch,
            outputDir = outputDir,
        ).getOrElse { localErr ->
            throw IllegalStateException(
                "تعذر توليد الصوت العربي:\n• السحابي: ${cloudErr?.message ?: "فشل"}\n• المحلي: ${localErr.message ?: "فشل"}"
            )
        }
        val durationMs = queryAudioDurationMs(localFile)
        AudioSynthResult(
            localAudioFile = localFile,
            formatLabel = "WAV Local TTS",
            engineNameAr = "Android TTS (محلي احتياطي)",
            voiceLabelAr = voice.displayNameAr,
            durationMs = durationMs,
            elapsedMs = System.currentTimeMillis() - t0,
        )
    }.onFailure { ex ->
        if (ex is CancellationException) throw ex
    }

    /**
     * Synthesizes all non-empty scene segments and merges them onto a single 24kHz mono PCM WAV
     * timeline respecting each scene's `startOffsetSec` for accurate scene synchronization.
     */
    suspend fun synthesizeSyncedScenesToWav(
        context: Context,
        scenes: List<AudioSceneSegment>,
        voice: ArabicMsaVoice,
        speechRatePercent: Int,
        pitchHz: Int,
        outputDir: File,
        onStatus: (String) -> Unit = {},
        httpClient: OkHttpClient = GradioSseClient.sharedHttpClient,
    ): Result<AudioSynthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val activeScenes = scenes
                .map { it.copy(text = it.text.trim(), startOffsetSec = it.startOffsetSec.coerceIn(0f, 90f)) }
                .filter { it.text.isNotEmpty() }
                .sortedBy { it.startOffsetSec }
            require(activeScenes.isNotEmpty()) { "أضف نص مشهد واحد على الأقل للتعليق الصوتي بالفصحى." }

            outputDir.mkdirs()
            val t0 = System.currentTimeMillis()
            val placedPcmClips = mutableListOf<Triple<Int, ShortArray, String>>() // startSample, pcm, engineName
            var usedEngine = "Edge-TTS Neural (مجاني)"

            try {
                for ((idx, scene) in activeScenes.withIndex()) {
                    onStatus("جاري توليد صوت ${scene.titleAr.ifBlank { "المشهد ${idx + 1}" }} (${idx + 1}/${activeScenes.size})...")
                    val clip = synthesizeSingleClip(
                        context = context,
                        text = scene.text,
                        voice = voice,
                        speechRatePercent = speechRatePercent,
                        pitchHz = pitchHz,
                        outputDir = outputDir,
                        httpClient = httpClient,
                    ).getOrThrow()
                    usedEngine = clip.engineNameAr
                    val pcm = try {
                        decodeAudioFileToMonoPcm(clip.localAudioFile, TARGET_SAMPLE_RATE)
                    } finally {
                        runCatching { clip.localAudioFile.delete() }
                    }
                    val startSample = (scene.startOffsetSec * TARGET_SAMPLE_RATE).roundToInt().coerceAtLeast(0)
                    placedPcmClips += Triple(startSample, pcm, usedEngine)
                }

                val maxSamples = (MAX_TOTAL_AUDIO_SECONDS * TARGET_SAMPLE_RATE)
                val totalSamples = placedPcmClips
                    .maxOf { (start, pcm, _) -> start + pcm.size }
                    .coerceIn(TARGET_SAMPLE_RATE / 4, maxSamples)

                val mixed = ShortArray(totalSamples)
                for ((start, pcm, _) in placedPcmClips) {
                    val end = minOf(totalSamples, start + pcm.size)
                    for (i in start until end) {
                        val sum = mixed[i].toInt() + pcm[i - start].toInt()
                        mixed[i] = sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }

                val outWav = File(outputDir, "msa_synced_${UUID.randomUUID().toString().take(8)}.wav")
                writePcm16MonoWav(outWav, mixed, TARGET_SAMPLE_RATE)
                val durationMs = (totalSamples.toLong() * 1000L) / TARGET_SAMPLE_RATE
                AudioSynthResult(
                    localAudioFile = outWav,
                    formatLabel = "WAV 24kHz Synced",
                    engineNameAr = usedEngine,
                    voiceLabelAr = voice.displayNameAr,
                    durationMs = durationMs,
                    elapsedMs = System.currentTimeMillis() - t0,
                )
            } catch (ex: Exception) {
                if (ex is CancellationException) throw ex
                throw ex
            }
        }
    }

    /**
     * Muxes an H.264 MP4 video with an Arabic audio file (WAV or MP3/M4A) into a final MP4 with AAC audio.
     * Reuses `SocialAudioMuxer.muxVideoWithWav` for zero-reencode video preservation and AAC-LC output.
     */
    suspend fun muxVideoWithAudioToAacMp4(
        videoMp4: File,
        audioFile: File,
        outputMp4: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(videoMp4.exists() && videoMp4.length() > 1024L) { "ملف الفيديو الأصلي غير موجود أو غير صالح." }
            require(audioFile.exists() && audioFile.length() > 512L) { "ملف الصوت غير موجود أو غير صالح." }
            outputMp4.parentFile?.mkdirs()

            val isWav = audioFile.extension.equals("wav", ignoreCase = true)
            val tempWav = if (isWav) {
                audioFile
            } else {
                val pcm = decodeAudioFileToMonoPcm(audioFile, TARGET_SAMPLE_RATE)
                File(outputMp4.parentFile, "tmp_msa_${UUID.randomUUID().toString().take(6)}.wav").also {
                    writePcm16MonoWav(it, pcm, TARGET_SAMPLE_RATE)
                }
            }
            try {
                SocialAudioMuxer.muxVideoWithWav(videoMp4, tempWav, outputMp4).getOrThrow()
            } finally {
                if (!isWav) runCatching { tempWav.delete() }
            }
        }
    }

    private suspend fun synthesizeViaEdgeTtsSpace(
        text: String,
        voice: ArabicMsaVoice,
        ratePercent: Int,
        pitchHz: Int,
        outputDir: File,
        httpClient: OkHttpClient,
    ): File {
        val data = JSONArray()
            .put(text)
            .put(voice.gradioVoiceLabel)
            .put(ratePercent.toDouble())
            .put(pitchHz.toDouble())

        val completeJson = GradioSseClient.callGradioEndpoint(
            baseUrl = EDGE_TTS_HOST,
            endpointName = EDGE_TTS_ENDPOINT,
            dataArray = data,
            hfToken = null,
            providerNameAr = "Edge-TTS Neural",
            onProgress = {},
            httpClient = httpClient,
        )
        val arr = JSONArray(completeJson)
        val audioUrl = GradioSseClient.extractFileUrl(EDGE_TTS_HOST, arr.opt(0))
            ?: throw IllegalStateException("لم يُرجِع محرك الصوت رابط ملف صوتي صالحاً.")
        val destFile = File(outputDir, "msa_voice_${UUID.randomUUID().toString().take(8)}.mp3")
        return GradioSseClient.downloadFile(audioUrl, destFile, null, httpClient)
    }

    private suspend fun synthesizeViaAndroidTts(
        context: Context,
        text: String,
        voice: ArabicMsaVoice,
        ratePercent: Int,
        pitchHz: Int,
        outputDir: File,
    ): Result<File> = withContext(Dispatchers.Main) {
        val wavFile = File(outputDir, "msa_local_${UUID.randomUUID().toString().take(8)}.wav")
        val res = withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine<Result<File>> { cont ->
                var ttsRef: TextToSpeech? = null
                fun finish(out: Result<File>) {
                    runCatching { ttsRef?.stop(); ttsRef?.shutdown() }
                    if (cont.isActive) cont.resume(out)
                }
                ttsRef = TextToSpeech(context.applicationContext) { status ->
                    val tts = ttsRef
                    if (status != TextToSpeech.SUCCESS || tts == null) {
                        finish(Result.failure(IllegalStateException("محرك TTS المحلي غير متاح على الجهاز.")))
                        return@TextToSpeech
                    }
                    val langRes = tts.setLanguage(Locale.forLanguageTag("ar"))
                    if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        finish(Result.failure(IllegalStateException("حزمة الصوت العربي غير مثبّتة في إعدادات الجهاز.")))
                        return@TextToSpeech
                    }
                    // Best-effort matching male/female local voice if exposed by the TTS engine.
                    runCatching {
                        val arVoices = tts.voices.orEmpty().filter {
                            it.locale.language.equals("ar", ignoreCase = true)
                        }
                        val targetHint = if (voice.gender == ArabicVoiceGender.MALE) "male" else "female"
                        arVoices.firstOrNull { it.name.contains(targetHint, ignoreCase = true) }
                            ?.let { tts.voice = it }
                    }
                    val rateScale = (1.0f + ratePercent / 100f).coerceIn(0.6f, 1.5f)
                    val pitchScale = (1.0f + pitchHz / 40f).coerceIn(0.65f, 1.45f)
                    tts.setSpeechRate(rateScale)
                    tts.setPitch(pitchScale)

                    val uttId = "lamma_msa_${System.currentTimeMillis()}"
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == uttId) {
                                if (wavFile.exists() && wavFile.length() > 1024L) {
                                    finish(Result.success(wavFile))
                                } else {
                                    finish(Result.failure(IllegalStateException("لم ينتج محرك TTS المحلي ملفاً صالحاً.")))
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (utteranceId == uttId) {
                                finish(Result.failure(IllegalStateException("فشل توليد الصوت المحلي.")))
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (utteranceId == uttId) {
                                finish(Result.failure(IllegalStateException("خطأ TTS محلي (رمز $errorCode).")))
                            }
                        }
                    })
                    val code = tts.synthesizeToFile(text, Bundle(), wavFile, uttId)
                    if (code != TextToSpeech.SUCCESS) {
                        finish(Result.failure(IllegalStateException("رفض محرك TTS المحلي طلب التوليد.")))
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { ttsRef?.stop(); ttsRef?.shutdown() }
                }
            }
        }
        res ?: Result.failure(IllegalStateException("انتهت مهلة محرك TTS المحلي."))
    }

    /**
     * Decodes MP3/M4A/AAC/WAV into mono 16-bit PCM resampled linearly to `targetRate`.
     */
    internal fun decodeAudioFileToMonoPcm(file: File, targetRate: Int): ShortArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val audioTrack = (0 until extractor.trackCount).firstOrNull { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IllegalStateException("الملف الصوتي لا يحتوي مسار صوت صالحاً.")
            extractor.selectTrack(audioTrack)
            val format = extractor.getTrackFormat(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("تعذر معرفة ترميز الملف الصوتي.")
            var srcSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val rawBytes = pcmOut.toByteArray()
            val samplePairs = rawBytes.size / (2 * srcChannels)
            val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
            val monoSrc = ShortArray(samplePairs) {
                if (srcChannels == 2) {
                    val l = bb.short.toInt()
                    val r = bb.short.toInt()
                    ((l + r) / 2).toShort()
                } else {
                    bb.short
                }
            }
            return resampleLinear(monoSrc, srcSampleRate, targetRate)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    internal fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = srcPos - idx0
            (input[idx0] * (1.0 - frac) + input[idx1] * frac).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    internal fun writePcm16MonoWav(outFile: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2) // BlockAlign
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        FileOutputStream(outFile).use { fos ->
            fos.write(header.array())
            val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) buf.putShort(s)
            fos.write(buf.array())
        }
    }

    internal fun queryAudioDurationMs(file: File): Long = runCatching {
        val ext = MediaExtractor()
        try {
            ext.setDataSource(file.absolutePath)
            val track = (0 until ext.trackCount).firstOrNull { idx ->
                ext.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@runCatching 0L
            val fmt = ext.getTrackFormat(track)
            if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) / 1000L else 0L
        } finally {
            ext.release()
        }
    }.getOrDefault(0L)

    /**
     * Utility for validating WAV header integrity in unit tests & diagnostics.
     */
    internal fun isValidWavHeader(file: File): Boolean = runCatching {
        if (!file.exists() || file.length() < 44L) return@runCatching false
        RandomAccessFile(file, "r").use { raf ->
            val h = ByteArray(12)
            raf.readFully(h)
            String(h, 0, 4) == "RIFF" && String(h, 8, 4) == "WAVE"
        }
    }.getOrDefault(false)
}
