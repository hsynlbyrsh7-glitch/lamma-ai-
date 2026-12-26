package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

data class RenderedMediaResult(
    val posterFile: File,
    val videoFile: File? = null,
    val audioIncluded: Boolean = false,
    val audioNoteAr: String = "",
)

/**
 * Real on-device ad poster (PNG) and animated ad video (H.264 MP4) renderer.
 * Supports product images, brand logo overlays, Arabic RTL typography,
 * platform-exact aspect ratios, and optional TTS/user audio muxing.
 */
object SocialMediaRenderer {

    private fun mediaDir(context: Context): File =
        File(context.filesDir, "social_studio").apply { mkdirs() }

    private fun loadScaledBitmap(context: Context, uriString: String, maxSide: Int): Bitmap? {
        if (uriString.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
            var sample = 1
            while (maxDim / sample > maxSide) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        }.getOrNull()
    }

    suspend fun renderAdPoster(
        context: Context,
        spec: SocialStudioSpec,
    ): Result<File> = withContext(Dispatchers.Default) {
        runCatching {
            val w = spec.format.widthPx
            val h = spec.format.heightPx
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val productBmp = loadScaledBitmap(context, spec.productImageUri, max(w, h))
            val logoBmp = loadScaledBitmap(context, spec.logoImageUri, 320)
            try {
                drawSceneFrame(
                    canvas = canvas,
                    width = w,
                    height = h,
                    spec = spec,
                    productBmp = productBmp,
                    logoBmp = logoBmp,
                    sceneIndex = 0,
                    sceneProgress = 1f,
                    globalProgress = 1f,
                    headlineOverride = spec.headline,
                    subOverride = spec.subtitle,
                )
                val outFile = File(mediaDir(context), "poster_${spec.format.platform.name.lowercase()}_${UUID.randomUUID().toString().take(8)}.png")
                FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 95, fos) }
                outFile
            } finally {
                bmp.recycle()
                productBmp?.recycle()
                logoBmp?.recycle()
            }
        }
    }

    suspend fun renderAdVideoMp4(
        context: Context,
        spec: SocialStudioSpec,
        onProgress: (Int) -> Unit = {},
    ): Result<RenderedMediaResult> = withContext(Dispatchers.Default) {
        runCatching {
            val dir = mediaDir(context)
            val poster = renderAdPoster(context, spec).getOrThrow()

            // Snap to multiple of 16 for universal H.264 encoder compatibility
            val encW = (spec.format.widthPx / 16) * 16
            val encH = (spec.format.heightPx / 16) * 16
            val durationSec = SocialMediaTemplates.clampDurationSec(spec.durationSeconds)
            val fps = 12
            val totalFrames = durationSec * fps
            val frameUs = 1_000_000L / fps

            val rawVideoFile = File(dir, "raw_vid_${UUID.randomUUID().toString().take(8)}.mp4")
            val finalVideoFile = File(dir, "ad_${spec.format.platform.name.lowercase()}_${UUID.randomUUID().toString().take(8)}.mp4")
            val productBmp = loadScaledBitmap(context, spec.productImageUri, max(encW, encH))
            val logoBmp = loadScaledBitmap(context, spec.logoImageUri, 260)

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (encW * encH > 800_000) 2_500_000 else 1_800_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val muxer = MediaMuxer(rawVideoFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            var lastWrittenPtsUs = -1L

            fun drain(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                var tries = 0
                while (true) {
                    val status = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream || ++tries > 40) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        status >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(status)
                            if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                // Enforce strictly monotonic PTS across vendors
                                if (bufferInfo.presentationTimeUs <= lastWrittenPtsUs) {
                                    bufferInfo.presentationTimeUs = lastWrittenPtsUs + frameUs
                                }
                                lastWrittenPtsUs = bufferInfo.presentationTimeUs
                                muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(status, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            try {
                for (i in 0 until totalFrames) {
                    val globalProg = i.toFloat() / max(1, totalFrames - 1)
                    val sceneIdx = min(2, (globalProg * 3f).toInt())
                    val sceneStart = sceneIdx / 3f
                    val sceneProg = ((globalProg - sceneStart) * 3f).coerceIn(0f, 1f)
                    val sceneHeadline = when (sceneIdx) {
                        0 -> spec.scene1Text.ifBlank { spec.headline }
                        1 -> spec.scene2Text.ifBlank { spec.subtitle }
                        else -> spec.scene3Text.ifBlank { spec.ctaText }
                    }
                    val sceneSub = when (sceneIdx) {
                        0 -> spec.brandName.ifBlank { "LAMMA AI" }
                        1 -> spec.priceBadge.ifBlank { spec.subtitle }
                        else -> spec.headline
                    }

                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawSceneFrame(
                            canvas = canvas,
                            width = encW,
                            height = encH,
                            spec = spec,
                            productBmp = productBmp,
                            logoBmp = logoBmp,
                            sceneIndex = sceneIdx,
                            sceneProgress = sceneProg,
                            globalProgress = globalProg,
                            headlineOverride = sceneHeadline,
                            subOverride = sceneSub,
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drain(endOfStream = false)
                    // Pace surface slightly so codec timestamps advance cleanly on Surface.lockCanvas encoders
                    Thread.sleep(28L)
                    onProgress(((i + 1) * 75) / totalFrames)
                }
                drain(endOfStream = true)
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
                runCatching { inputSurface.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
                productBmp?.recycle()
                logoBmp?.recycle()
            }

            onProgress(82)
            // Optional real audio muxing (user-picked audio first, else offline Arabic TTS)
            var audioIncluded = false
            var audioNote = "فيديو صامت (لم يُفعّل الصوت)"
            var finalFile = rawVideoFile

            if (spec.musicAudioUri.isNotBlank()) {
                val muxRes = SocialAudioMuxer.muxVideoWithPickedAudioUri(
                    context = context,
                    videoMp4 = rawVideoFile,
                    audioUri = Uri.parse(spec.musicAudioUri),
                    outputMp4 = finalVideoFile,
                )
                if (muxRes.isSuccess) {
                    finalFile = finalVideoFile
                    audioIncluded = true
                    audioNote = "تم دمج المسار الصوتي المختار داخل MP4"
                    runCatching { rawVideoFile.delete() }
                } else {
                    audioNote = "تعذر دمج ملف الصوت (${muxRes.exceptionOrNull()?.localizedMessage ?: "تنسيق غير مدعوم"}) — حُفظ الفيديو بنجاح."
                }
            } else if (spec.includeVoiceoverTts) {
                val voScript = spec.voiceoverScript.ifBlank {
                    "${spec.scene1Text}. ${spec.scene2Text}. ${spec.scene3Text}."
                }
                val vo = SocialAudioMuxer.synthesizeArabicVoiceover(context, voScript, dir)
                val wav = vo.wavFile
                if (wav != null && wav.exists()) {
                    val muxRes = SocialAudioMuxer.muxVideoWithWav(rawVideoFile, wav, finalVideoFile)
                    runCatching { wav.delete() }
                    if (muxRes.isSuccess) {
                        finalFile = finalVideoFile
                        audioIncluded = true
                        audioNote = "تم دمج التعليق الصوتي العربي (TTS) داخل MP4"
                        runCatching { rawVideoFile.delete() }
                    } else {
                        audioNote = "تم إنشاء الفيديو، لكن تعذر دمج الصوت (${muxRes.exceptionOrNull()?.localizedMessage ?: "خطأ"})."
                    }
                } else {
                    audioNote = vo.noteAr
                }
            }

            onProgress(100)
            RenderedMediaResult(
                posterFile = poster,
                videoFile = finalFile,
                audioIncluded = audioIncluded,
                audioNoteAr = audioNote,
            )
        }
    }

    private fun drawSceneFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        spec: SocialStudioSpec,
        productBmp: Bitmap?,
        logoBmp: Bitmap?,
        sceneIndex: Int,
        sceneProgress: Float,
        globalProgress: Float,
        headlineOverride: String,
        subOverride: String,
    ) {
        val wF = width.toFloat()
        val hF = height.toFloat()
        val bgStart = spec.palette.bgStartHex.toInt()
        val bgEnd = spec.palette.bgEndHex.toInt()
        val accent = spec.palette.accentHex.toInt()
        val textCol = spec.palette.textHex.toInt()
        val badgeBg = spec.palette.badgeBgHex.toInt()

        // 1. Rich Gradient Backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, wF, hF, bgStart, bgEnd, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, wF, hF, bgPaint)

        // 2. Subtle Animated Glow Orbs
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = 46
        }
        val drift = (globalProgress - 0.5f) * (wF * 0.14f)
        canvas.drawCircle(wF * 0.2f + drift, hF * 0.18f, min(wF, hF) * 0.36f, orbPaint)
        orbPaint.color = badgeBg
        orbPaint.alpha = 34
        canvas.drawCircle(wF * 0.85f - drift, hF * 0.82f, min(wF, hF) * 0.42f, orbPaint)

        // 3. Optional Product Photo with Ken Burns Zoom & Readability Scrim
        if (productBmp != null) {
            val scaleBase = max(wF / productBmp.width, hF / productBmp.height)
            val zoom = 1f + (globalProgress * 0.08f)
            val drawW = productBmp.width * scaleBase * zoom
            val drawH = productBmp.height * scaleBase * zoom
            val left = (wF - drawW) / 2f
            val top = (hF - drawH) / 2f
            canvas.drawBitmap(productBmp, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))

            val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, hF,
                    intArrayOf(Color.argb(170, 8, 6, 20), Color.argb(115, 8, 6, 20), Color.argb(220, 8, 6, 20)),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, wF, hF, scrim)
        }

        // 4. Outer Neon Frame Accent
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            alpha = 110
            strokeWidth = max(3f, min(wF, hF) * 0.008f)
        }
        val pad = min(wF, hF) * 0.04f
        canvas.drawRoundRect(RectF(pad, pad, wF - pad, hF - pad), pad * 0.9f, pad * 0.9f, framePaint)

        // 5. Header Bar: Logo / Brand Pill + Platform Tag
        val logoSize = min(wF, hF) * 0.12f
        val topY = pad * 1.9f
        if (logoBmp != null) {
            val lRect = RectF(pad * 1.8f, topY, pad * 1.8f + logoSize, topY + logoSize)
            val cardP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(165, 255, 255, 255) }
            canvas.drawRoundRect(lRect, logoSize * 0.25f, logoSize * 0.25f, cardP)
            val inset = logoSize * 0.1f
            canvas.drawBitmap(
                logoBmp,
                null,
                RectF(lRect.left + inset, lRect.top + inset, lRect.right - inset, lRect.bottom - inset),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textCol
            textSize = min(wF, hF) * 0.044f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(spec.brandName.ifBlank { "LAMMA" }, wF - pad * 1.9f, topY + min(wF, hF) * 0.06f, brandPaint)

        // 6. Optional Price / Offer Badge
        if (spec.priceBadge.isNotBlank()) {
            val bText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0A14")
                textSize = min(wF, hF) * 0.04f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val bw = min(wF * 0.65f, max(wF * 0.28f, bText.measureText(spec.priceBadge) + 64f))
            val bh = min(wF, hF) * 0.088f
            val bx = (wF - bw) / 2f
            val by = hF * 0.27f
            canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), bh / 2f, bh / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeBg })
            canvas.drawText(spec.priceBadge, wF / 2f, by + bh * 0.66f, bText)
        }

        // 7. Animated Slide-In Arabic RTL Headline + Subtitle
        val slideOffset = (1f - min(1f, sceneProgress * 2.4f)) * (hF * 0.045f)
        val contentWidth = (wF * 0.80f).toInt().coerceAtLeast(100)
        val headPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textCol
            textSize = min(wF, hF) * (if (spec.format.isVertical) 0.082f else 0.095f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headLayout = StaticLayout.Builder.obtain(headlineOverride, 0, headlineOverride.length, headPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(3)
            .setLineSpacing(6f, 1.08f)
            .build()
        val headY = hF * (if (spec.priceBadge.isNotBlank()) 0.40f else 0.36f) + slideOffset
        canvas.save()
        canvas.translate((wF - contentWidth) / 2f, headY)
        headLayout.draw(canvas)
        canvas.restore()

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 236, 234, 248)
            textSize = min(wF, hF) * (if (spec.format.isVertical) 0.046f else 0.052f)
        }
        val subLayout = StaticLayout.Builder.obtain(subOverride, 0, subOverride.length, subPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .setLineSpacing(4f, 1.06f)
            .build()
        canvas.save()
        canvas.translate((wF - contentWidth) / 2f, headY + headLayout.height + min(wF, hF) * 0.04f)
        subLayout.draw(canvas)
        canvas.restore()

        // 8. CTA Button Pill
        val ctaLabel = spec.ctaText.ifBlank { "اطلب الآن" }
        val ctaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = min(wF, hF) * 0.048f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val ctaW = min(wF * 0.72f, max(wF * 0.4f, ctaPaint.measureText(ctaLabel) + 96f))
        val ctaH = min(wF, hF) * 0.105f
        val ctaTop = hF * 0.78f
        val ctaRect = RectF((wF - ctaW) / 2f, ctaTop, (wF + ctaW) / 2f, ctaTop + ctaH)
        canvas.drawRoundRect(ctaRect, ctaH / 2f, ctaH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
        canvas.drawText(ctaLabel, wF / 2f, ctaTop + ctaH * 0.65f, ctaPaint)

        // 9. Scene / Progress Bar Footer (subtle visual polish for video)
        val barH = max(6f, hF * 0.008f)
        val barTop = hF - pad - barH * 2f
        val barLeft = pad * 2f
        val barRight = wF - pad * 2f
        canvas.drawRoundRect(RectF(barLeft, barTop, barRight, barTop + barH), barH, barH, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(75, 255, 255, 255) })
        val progRight = barLeft + (barRight - barLeft) * globalProgress.coerceIn(0f, 1f)
        canvas.drawRoundRect(RectF(barLeft, barTop, max(barLeft + barH, progRight), barTop + barH), barH, barH, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeBg })
    }
}
