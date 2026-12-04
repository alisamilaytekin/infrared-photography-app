package com.alisamilaytekin.spectras

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

internal enum class StudioReelStyle {
    WIPE_REVEAL,
    COLOR_CYCLE,
    COLOR_POP_REVEAL
}

/**
 * Fast, zero-dependency 30fps H.264 MP4 transformation Reel exporter for Photo Studio.
 * Generates Instagram Reels / TikTok / Shorts ready MP4 videos in ~1.5–3 seconds using
 * hardware MediaCodec + Surface Canvas and precomputed targeted-hue pixel masks.
 */
internal object StudioReelVideoExporter {
    private const val TAG = "StudioReelExporter"
    private const val FPS = 30
    private const val FRAME_DURATION_US = 1_000_000L / FPS

    private class MaskedHueCache(
        val width: Int,
        val height: Int,
        val basePixels: IntArray,
        val monoPixels: IntArray,
        val affectedIdx: IntArray,
        val affectedH: FloatArray,
        val affectedS: FloatArray,
        val affectedL: FloatArray,
        val affectedW: FloatArray
    )

    fun exportReelMp4(
        context: Context,
        sourceBitmap: Bitmap,
        config: PhotoEditConfig,
        style: StudioReelStyle,
        activePresetName: String?,
        activeLut: CubeLutData? = null,
        lutIntensity: Float = 1f,
        onProgress: (Float) -> Unit
    ): Uri? {
        val tempFile = File(context.cacheDir, "spectras_reel_${System.currentTimeMillis()}.mp4")
        var codec: MediaCodec? = null
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        var scaledOrig: Bitmap? = null
        var scaledGraded: Bitmap? = null
        var workFrameBmp: Bitmap? = null

        try {
            onProgress(0.04f)
            // Compute crisp Full HD 1080p social-ready video dimensions (1080x1920 / 1080x1440 / 1920x1080)
            val aspect = sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1).toFloat()
            val desiredW: Int
            val desiredH: Int
            if (aspect >= 1f) {
                desiredH = 1080
                desiredW = (1080f * aspect).roundToInt().coerceIn(1080, 1920)
            } else {
                desiredW = 1080
                desiredH = (1080f / aspect).roundToInt().coerceIn(1080, 1920)
            }
            val spec = chooseBestVideoEncodeSpec(
                desiredWidth = desiredW,
                desiredHeight = desiredH,
                maxShortEdge = 1080,
                preferredCodec = VideoCodecOption.H264
            )
            val encW = spec.encoderWidth
            val encH = spec.encoderHeight
            val rotateCanvasForLandscape = spec.rotate90CcwForLandscape
            val logicalW = if (rotateCanvasForLandscape) encH else encW
            val logicalH = if (rotateCanvasForLandscape) encW else encH

            // Fit photo into frame with sleek dark gallery framing + footer bar
            val shortEdge = minOf(logicalW, logicalH)
            val pad = (shortEdge * 0.025f).roundToInt().coerceAtLeast(16)
            val footerH = (shortEdge * 0.095f).roundToInt().coerceAtLeast(64)
            val availW = (logicalW - pad * 2).coerceAtLeast(64)
            val availH = (logicalH - pad - footerH).coerceAtLeast(64)

            val scaleFit = minOf(
                availW.toFloat() / sourceBitmap.width.coerceAtLeast(1),
                availH.toFloat() / sourceBitmap.height.coerceAtLeast(1)
            )
            val drawW = (sourceBitmap.width * scaleFit).roundToInt().coerceAtLeast(32)
            val drawH = (sourceBitmap.height * scaleFit).roundToInt().coerceAtLeast(32)
            val photoLeft = ((logicalW - drawW) * 0.5f)
            val photoTop = pad + ((availH - drawH) * 0.5f)
            val photoRect = RectF(photoLeft, photoTop, photoLeft + drawW, photoTop + drawH)
            val cornerR = (shortEdge * 0.024f).coerceIn(12f, 32f)
            val photoClipPath = Path().apply { addRoundRect(photoRect, cornerR, cornerR, Path.Direction.CW) }

            scaledOrig = Bitmap.createScaledBitmap(sourceBitmap, drawW, drawH, true)
            scaledGraded = applyFullPhotoEditToBitmap(
                source = scaledOrig,
                config = config,
                activeLut = activeLut,
                lutIntensity = lutIntensity
            )

            // Prepare fast pixel cache for animated Color Cycle or Color Pop Reveal
            val tc = config.targetedColor
            val effectiveTarget = if (tc.isActive) {
                tc
            } else {
                // Default fallback target for cycle/pop if user didn't pick a specific hue
                TargetedColorConfig(
                    targetHue = 354f,
                    targetSat = 0.85f,
                    targetLum = 0.45f,
                    deltaHue = 0f,
                    deltaSat = 0.10f,
                    deltaLum = 0f,
                    hueWidth = 22f,
                    hueFeather = 18f,
                    isActive = false,
                    previewColorInt = 0xFFE11D48.toInt()
                )
            }
            val maskCache = when (style) {
                StudioReelStyle.COLOR_CYCLE -> if (tc.isActive) buildMaskedHueCache(scaledOrig, tc) else null
                StudioReelStyle.COLOR_POP_REVEAL -> if (tc.isActive) buildMaskedHueCache(scaledOrig, tc) else null
                StudioReelStyle.WIPE_REVEAL -> null
            }
            if (maskCache != null) {
                workFrameBmp = Bitmap.createBitmap(drawW, drawH, Bitmap.Config.ARGB_8888)
            }
            val workPixels = if (maskCache != null) IntArray(drawW * drawH) else null

            val totalFrames = when (style) {
                StudioReelStyle.WIPE_REVEAL -> 120       // 4.0s
                StudioReelStyle.COLOR_CYCLE -> 135       // 4.5s
                StudioReelStyle.COLOR_POP_REVEAL -> 114  // 3.8s
            }

            // Configure hardware Full HD H.264 High Profile encoder
            val (enc, _) = createConfiguredVideoEncoder(spec, fps = FPS)
            val surf = enc.createInputSurface()
            enc.start()
            codec = enc
            inputSurface = surf

            val m = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (rotateCanvasForLandscape) {
                m.setOrientationHint(90)
            }
            muxer = m
            var videoTrackIndex = -1
            var writtenFrames = 0L
            val bufInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                val timeoutUs = if (endOfStream) 10_000L else 0L
                var safety = 0
                while (safety < 64) {
                    safety++
                    val outIdx = enc.dequeueOutputBuffer(bufInfo, timeoutUs)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (videoTrackIndex < 0) {
                                videoTrackIndex = m.addTrack(enc.outputFormat)
                                m.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val data: ByteBuffer? = enc.getOutputBuffer(outIdx)
                            if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufInfo.size = 0
                            }
                            if (bufInfo.size > 0 && data != null && muxerStarted && videoTrackIndex >= 0) {
                                data.position(bufInfo.offset)
                                data.limit(bufInfo.offset + bufInfo.size)
                                bufInfo.presentationTimeUs = writtenFrames * FRAME_DURATION_US
                                m.writeSampleData(videoTrackIndex, data, bufInfo)
                                writtenFrames++
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                        else -> break
                    }
                }
            }

            val beforeLabel = context.getString(R.string.export_badge_before).uppercase(Locale.getDefault())
            val afterLabel = context.getString(R.string.export_badge_after).uppercase(Locale.getDefault())
            val colorPopLabel = context.getString(R.string.color_pop_label)
            val defaultRightText = when {
                !activePresetName.isNullOrBlank() -> activePresetName
                tc.hasEffect -> {
                    val shHue = normalizedHue(tc.targetHue + tc.deltaHue)
                    if (tc.colorPop) "$colorPopLabel · ${getHueName(context, shHue)}"
                    else "${getHueName(context, tc.targetHue)} → ${getHueName(context, shHue)}"
                }
                else -> "SpectraS Studio"
            }

            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(65, 255, 255, 255)
                this.style = Paint.Style.STROKE
                strokeWidth = (shortEdge * 0.0025f).coerceIn(2f, 3.5f)
            }
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                textSize = (footerH * 0.34f).coerceIn(22f, 44f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                letterSpacing = 0.16f
            }
            val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(195, 210, 228)
                textSize = (footerH * 0.28f).coerceIn(18f, 36f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val footerCy = photoRect.bottom + ((logicalH - photoRect.bottom) * 0.52f)
            val fmBrand = brandPaint.fontMetrics
            val brandY = footerCy - (fmBrand.ascent + fmBrand.descent) * 0.5f
            val fmRight = rightPaint.fontMetrics
            val rightY = footerCy - (fmRight.ascent + fmRight.descent) * 0.5f
            val badgeSize = (shortEdge * 0.030f).coerceIn(18f, 34f)
            val badgeInset = (shortEdge * 0.028f).coerceIn(16f, 32f)

            // Key hue stops for 360° Color Cycle
            val cycleStops = listOf(
                effectiveTarget.targetHue,
                282f, // Purple
                224f, // Cobalt Blue
                184f, // Turquoise
                146f, // Emerald
                44f,  // Gold
                332f, // Hot Pink
                normalizedHue(effectiveTarget.targetHue + effectiveTarget.deltaHue)
            )

            for (frameIdx in 0 until totalFrames) {
                val canvas: Canvas = try {
                    surf.lockCanvas(null)
                } catch (t: Throwable) {
                    Log.e(TAG, "lockCanvas failed at frame $frameIdx", t)
                    break
                }
                try {
                    if (rotateCanvasForLandscape) {
                        canvas.translate(0f, encH.toFloat())
                        canvas.rotate(-90f)
                    }
                    canvas.drawColor(AndroidColor.rgb(11, 14, 20))
                    var footerRightLabel = defaultRightText
                    var dotColorTargetInt: Int? = null
                    var showSourceTargetDots = false

                    when (style) {
                        StudioReelStyle.WIPE_REVEAL -> {
                            val wipeProgress = when {
                                frameIdx < 15 -> 0f
                                frameIdx < 78 -> easeInOut((frameIdx - 15f) / 63f)
                                else -> 1f
                            }
                            val splitX = photoRect.left + photoRect.width() * wipeProgress

                            // Graded on the left (already revealed) and Original on the right (waiting)
                            val saveL = canvas.save()
                            canvas.clipPath(photoClipPath)
                            canvas.clipRect(photoRect.left, photoRect.top, splitX, photoRect.bottom)
                            canvas.drawBitmap(scaledGraded, null, photoRect, bmpPaint)
                            canvas.restoreToCount(saveL)

                            val saveR = canvas.save()
                            canvas.clipPath(photoClipPath)
                            canvas.clipRect(splitX, photoRect.top, photoRect.right, photoRect.bottom)
                            canvas.drawBitmap(scaledOrig, null, photoRect, bmpPaint)
                            canvas.restoreToCount(saveR)

                            canvas.drawRoundRect(photoRect, cornerR, cornerR, borderPaint)

                            // Glowing animated wipe bar while sweeping
                            if (wipeProgress in 0.01f..0.99f) {
                                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = AndroidColor.argb(120, 45, 212, 191)
                                    strokeWidth = 10f
                                }
                                val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = AndroidColor.WHITE
                                    strokeWidth = 3.5f
                                }
                                canvas.drawLine(splitX, photoRect.top, splitX, photoRect.bottom, glowPaint)
                                canvas.drawLine(splitX, photoRect.top, splitX, photoRect.bottom, corePaint)
                            }

                            val activeBadgeText = if (wipeProgress < 0.45f) beforeLabel else afterLabel
                            val isAfterBadge = wipeProgress >= 0.45f
                            drawReelBadge(
                                canvas = canvas,
                                text = activeBadgeText,
                                x = photoRect.left + badgeInset,
                                y = photoRect.top + badgeInset,
                                textSizePx = badgeSize,
                                bgColor = if (isAfterBadge) AndroidColor.argb(228, 45, 212, 191) else AndroidColor.argb(190, 8, 11, 17),
                                textColor = if (isAfterBadge) AndroidColor.rgb(7, 14, 18) else AndroidColor.rgb(226, 232, 240),
                                borderColor = if (isAfterBadge) AndroidColor.argb(220, 255, 255, 255) else AndroidColor.argb(95, 255, 255, 255)
                            )
                            if (tc.hasEffect) {
                                showSourceTargetDots = true
                                val shHue = normalizedHue(tc.targetHue + tc.deltaHue)
                                dotColorTargetInt = if (tc.deltaSat <= -0.85f) {
                                    AndroidColor.rgb(185, 194, 208)
                                } else {
                                    hslToArgbInt(shHue, 0.92f, (0.50f + tc.deltaLum * 0.45f).coerceIn(0.24f, 0.80f))
                                }
                            }
                        }

                        StudioReelStyle.COLOR_CYCLE -> {
                            if (maskCache != null && workFrameBmp != null && workPixels != null) {
                                val segCount = cycleStops.size - 1
                                val animT = ((frameIdx - 10f) / (totalFrames - 24f)).coerceIn(0f, 1f)
                                val scaledPos = animT * segCount
                                val segIdx = scaledPos.toInt().coerceIn(0, segCount - 1)
                                val localT = easeInOut((scaledPos - segIdx).coerceIn(0f, 1f))
                                val h0 = cycleStops[segIdx]
                                val h1 = cycleStops[segIdx + 1]
                                val curTargetHue = normalizedHue(h0 + shortestHueDelta(h0, h1) * localT)
                                val curDeltaHue = shortestHueDelta(tc.targetHue, curTargetHue)

                                renderAnimatedMaskedFrame(
                                    cache = maskCache,
                                    outPixels = workPixels,
                                    deltaHue = curDeltaHue,
                                    deltaSat = if (tc.deltaSat <= -0.80f) 0.10f else tc.deltaSat.coerceAtLeast(0.08f),
                                    deltaLum = tc.deltaLum,
                                    bgDesatAmount = if (tc.colorPop) 1f else 0f
                                )
                                workFrameBmp.setPixels(workPixels, 0, drawW, 0, 0, drawW, drawH)

                                val save = canvas.save()
                                canvas.clipPath(photoClipPath)
                                canvas.drawBitmap(workFrameBmp, null, photoRect, bmpPaint)
                                canvas.restoreToCount(save)
                                canvas.drawRoundRect(photoRect, cornerR, cornerR, borderPaint)

                                val curHueName = getHueName(context, curTargetHue)
                                footerRightLabel = if (tc.colorPop) "$colorPopLabel · $curHueName" else curHueName
                                showSourceTargetDots = true
                                dotColorTargetInt = hslToArgbInt(curTargetHue, 0.94f, 0.54f)

                                drawReelBadge(
                                    canvas = canvas,
                                    text = curHueName.uppercase(Locale.getDefault()),
                                    x = photoRect.left + badgeInset,
                                    y = photoRect.top + badgeInset,
                                    textSizePx = badgeSize,
                                    bgColor = AndroidColor.argb(215, 8, 11, 17),
                                    textColor = AndroidColor.WHITE,
                                    borderColor = dotColorTargetInt
                                )
                            } else {
                                // Smooth crossfade + gentle zoom when no pipette target is active
                                val t = easeInOut(((frameIdx - 12f) / (totalFrames - 36f)).coerceIn(0f, 1f))
                                val zoom = 1f + 0.045f * t
                                val cx = photoRect.centerX()
                                val cy = photoRect.centerY()
                                val save = canvas.save()
                                canvas.clipPath(photoClipPath)
                                canvas.scale(zoom, zoom, cx, cy)
                                canvas.drawBitmap(scaledOrig, null, photoRect, bmpPaint)
                                val fadePaint = Paint(bmpPaint).apply { alpha = (t * 255f).roundToInt().coerceIn(0, 255) }
                                canvas.drawBitmap(scaledGraded, null, photoRect, fadePaint)
                                canvas.restoreToCount(save)
                                canvas.drawRoundRect(photoRect, cornerR, cornerR, borderPaint)
                            }
                        }

                        StudioReelStyle.COLOR_POP_REVEAL -> {
                            val popT = when {
                                frameIdx < 15 -> 0f
                                frameIdx < 72 -> easeInOut((frameIdx - 15f) / 57f)
                                else -> 1f
                            }
                            if (maskCache != null && workFrameBmp != null && workPixels != null) {
                                renderAnimatedMaskedFrame(
                                    cache = maskCache,
                                    outPixels = workPixels,
                                    deltaHue = tc.deltaHue * popT,
                                    deltaSat = (if (tc.deltaSat <= -0.80f) 0.12f else tc.deltaSat) * popT,
                                    deltaLum = tc.deltaLum * popT,
                                    bgDesatAmount = popT
                                )
                                workFrameBmp.setPixels(workPixels, 0, drawW, 0, 0, drawW, drawH)

                                val save = canvas.save()
                                canvas.clipPath(photoClipPath)
                                canvas.drawBitmap(workFrameBmp, null, photoRect, bmpPaint)
                                canvas.restoreToCount(save)
                                canvas.drawRoundRect(photoRect, cornerR, cornerR, borderPaint)

                                val shHue = normalizedHue(tc.targetHue + tc.deltaHue * popT)
                                footerRightLabel = "$colorPopLabel · ${getHueName(context, shHue)}"
                                showSourceTargetDots = true
                                dotColorTargetInt = hslToArgbInt(shHue, 0.94f, 0.54f)
                            } else {
                                // Smooth crossfade to graded look when no pipette target is selected
                                val save = canvas.save()
                                canvas.clipPath(photoClipPath)
                                canvas.drawBitmap(scaledOrig, null, photoRect, bmpPaint)
                                val fadePaint = Paint(bmpPaint).apply { alpha = (popT * 255f).roundToInt().coerceIn(0, 255) }
                                canvas.drawBitmap(scaledGraded, null, photoRect, fadePaint)
                                canvas.restoreToCount(save)
                                canvas.drawRoundRect(photoRect, cornerR, cornerR, borderPaint)
                            }

                            val isPopped = popT > 0.45f
                            drawReelBadge(
                                canvas = canvas,
                                text = if (isPopped) colorPopLabel.uppercase(Locale.getDefault()) else beforeLabel,
                                x = photoRect.left + badgeInset,
                                y = photoRect.top + badgeInset,
                                textSizePx = badgeSize,
                                bgColor = if (isPopped) AndroidColor.argb(228, 45, 212, 191) else AndroidColor.argb(190, 8, 11, 17),
                                textColor = if (isPopped) AndroidColor.rgb(7, 14, 18) else AndroidColor.rgb(226, 232, 240),
                                borderColor = if (isPopped) AndroidColor.WHITE else AndroidColor.argb(95, 255, 255, 255)
                            )
                        }
                    }

                    // Bottom SPECTRAS footer bar
                    canvas.drawText("SPECTRAS", photoRect.left, brandY, brandPaint)
                    val rightEdge = photoRect.right
                    canvas.drawText(footerRightLabel, rightEdge, rightY, rightPaint)

                    if (showSourceTargetDots && dotColorTargetInt != null) {
                        val dotR = (footerH * 0.14f).coerceIn(7f, 13f)
                        val dotRightX = rightEdge - rightPaint.measureText(footerRightLabel) - dotR * 1.5f
                        if (dotRightX > photoRect.left + brandPaint.measureText("SPECTRAS") + dotR * 4.5f) {
                            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                this.style = Paint.Style.STROKE
                                color = AndroidColor.argb(220, 255, 255, 255)
                                strokeWidth = 2f
                            }
                            dotPaint.color = dotColorTargetInt
                            canvas.drawCircle(dotRightX - dotR, footerCy, dotR, dotPaint)
                            canvas.drawCircle(dotRightX - dotR, footerCy, dotR, ringPaint)

                            val srcX = dotRightX - dotR * 3.8f
                            dotPaint.color = tc.previewColorInt
                            canvas.drawCircle(srcX, footerCy, dotR, dotPaint)
                            canvas.drawCircle(srcX, footerCy, dotR, ringPaint)
                        }
                    }
                } finally {
                    surf.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)
                onProgress(0.08f + 0.84f * ((frameIdx + 1).toFloat() / totalFrames.toFloat()))
            }

            enc.signalEndOfInputStream()
            drainEncoder(endOfStream = true)
            onProgress(0.95f)

            val savedOk = muxerStarted && writtenFrames >= 10L
            try { enc.stop() } catch (_: Throwable) {}
            try { enc.release() } catch (_: Throwable) {}
            codec = null
            try { surf.release() } catch (_: Throwable) {}
            inputSurface = null
            if (muxerStarted) {
                try { m.stop() } catch (_: Throwable) {}
                muxerStarted = false
            }
            try { m.release() } catch (_: Throwable) {}
            muxer = null

            if (!savedOk) {
                try { tempFile.delete() } catch (_: Throwable) {}
                return null
            }

            val savedUri = saveVideoFileToGallery(context, tempFile, filePrefix = "SpectraS_REEL")
            try { tempFile.delete() } catch (_: Throwable) {}
            onProgress(1f)
            return savedUri
        } catch (t: Throwable) {
            Log.e(TAG, "exportReelMp4 failed", t)
            return null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { inputSurface?.release() } catch (_: Throwable) {}
            if (muxerStarted) {
                try { muxer?.stop() } catch (_: Throwable) {}
            }
            try { muxer?.release() } catch (_: Throwable) {}
            try { tempFile.delete() } catch (_: Throwable) {}
            if (workFrameBmp != null && !workFrameBmp.isRecycled) workFrameBmp.recycle()
            if (scaledGraded != null && scaledGraded !== scaledOrig && !scaledGraded.isRecycled) scaledGraded.recycle()
            if (scaledOrig != null && !scaledOrig.isRecycled) scaledOrig.recycle()
        }
    }

    private fun easeInOut(tIn: Float): Float {
        val t = tIn.coerceIn(0f, 1f)
        return 0.5f - 0.5f * cos(t * Math.PI).toFloat()
    }

    private fun drawReelBadge(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        textSizePx: Float,
        bgColor: Int,
        textColor: Int,
        borderColor: Int
    ) {
        val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val textW = txtPaint.measureText(text)
        val padH = textSizePx * 0.85f
        val padV = textSizePx * 0.42f
        val rect = RectF(x, y, x + textW + padH * 2f, y + textSizePx + padV * 2f)
        val corner = rect.height() * 0.5f

        canvas.drawRoundRect(rect, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        canvas.drawRoundRect(
            rect,
            corner,
            corner,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColor
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
        )
        val fm = txtPaint.fontMetrics
        canvas.drawText(text, rect.left + padH, rect.centerY() - (fm.ascent + fm.descent) * 0.5f, txtPaint)
    }

    private fun buildMaskedHueCache(source: Bitmap, tc: TargetedColorConfig): MaskedHueCache {
        val w = source.width
        val h = source.height
        val total = w * h
        val basePixels = IntArray(total)
        val monoPixels = IntArray(total)
        source.getPixels(basePixels, 0, w, 0, 0, w, h)

        val targetHue = tc.targetHue
        val hueWidth = tc.hueWidth.coerceAtLeast(4f)
        val hueFeather = tc.hueFeather.coerceAtLeast(4f)
        val inv255 = 1f / 255f

        // First pass: count affected pixels & precompute mono image
        val weights = FloatArray(total)
        val hs = FloatArray(total)
        val ss = FloatArray(total)
        val ls = FloatArray(total)
        var affectedCount = 0

        for (i in 0 until total) {
            val px = basePixels[i]
            val r = ((px ushr 16) and 0xFF) * inv255
            val g = ((px ushr 8) and 0xFF) * inv255
            val b = (px and 0xFF) * inv255

            val lumaInt = ((0.2126f * r + 0.7152f * g + 0.0722f * b) * 255f).roundToInt().coerceIn(0, 255)
            monoPixels[i] = (0xFF shl 24) or (lumaInt shl 16) or (lumaInt shl 8) or lumaInt

            val cMin = minOf(r, g, b)
            val cMax = maxOf(r, g, b)
            val delta = cMax - cMin
            val l = (cMax + cMin) * 0.5f
            if (delta > 0.001f) {
                val s = if (l < 0.5f) delta / (cMax + cMin) else delta / (2.0f - cMax - cMin)
                val hDeg = when {
                    r >= cMax -> (g - b) / delta + (if (g < b) 6.0f else 0.0f)
                    g >= cMax -> (b - r) / delta + 2.0f
                    else -> (r - g) / delta + 4.0f
                } * 60.0f

                var dH = abs(hDeg - targetHue)
                if (dH > 180f) dH = 360f - dH
                val wH = when {
                    dH <= hueWidth -> 1.0f
                    dH <= hueWidth + hueFeather -> {
                        val t = (dH - hueWidth) / hueFeather
                        1.0f - t * t * (3.0f - 2.0f * t)
                    }
                    else -> 0.0f
                }
                if (wH > 0.001f) {
                    val satW = ((s - 0.06f) / 0.14f).coerceIn(0f, 1f)
                    val wS = satW * satW * (3f - 2f * satW)
                    val lumLow = ((l - 0.04f) / 0.10f).coerceIn(0f, 1f)
                    val lumHigh = 1.0f - ((l - 0.92f) / 0.07f).coerceIn(0f, 1f)
                    val weight = wH * wS * lumLow * lumHigh
                    if (weight > 0.002f) {
                        weights[i] = weight
                        hs[i] = hDeg
                        ss[i] = s
                        ls[i] = l
                        affectedCount++
                    }
                }
            }
        }

        val affIdx = IntArray(affectedCount)
        val affH = FloatArray(affectedCount)
        val affS = FloatArray(affectedCount)
        val affL = FloatArray(affectedCount)
        val affW = FloatArray(affectedCount)
        var k = 0
        for (i in 0 until total) {
            val wt = weights[i]
            if (wt > 0.002f) {
                affIdx[k] = i
                affH[k] = hs[i]
                affS[k] = ss[i]
                affL[k] = ls[i]
                affW[k] = wt
                k++
            }
        }

        return MaskedHueCache(
            width = w,
            height = h,
            basePixels = basePixels,
            monoPixels = monoPixels,
            affectedIdx = affIdx,
            affectedH = affH,
            affectedS = affS,
            affectedL = affL,
            affectedW = affW
        )
    }

    private fun renderAnimatedMaskedFrame(
        cache: MaskedHueCache,
        outPixels: IntArray,
        deltaHue: Float,
        deltaSat: Float,
        deltaLum: Float,
        bgDesatAmount: Float
    ) {
        val total = outPixels.size
        when {
            bgDesatAmount <= 0.002f -> {
                System.arraycopy(cache.basePixels, 0, outPixels, 0, total)
            }
            bgDesatAmount >= 0.998f -> {
                System.arraycopy(cache.monoPixels, 0, outPixels, 0, total)
            }
            else -> {
                val inv = 1f - bgDesatAmount
                for (i in 0 until total) {
                    val bp = cache.basePixels[i]
                    val mp = cache.monoPixels[i]
                    val br = (bp ushr 16) and 0xFF
                    val bg = (bp ushr 8) and 0xFF
                    val bb = bp and 0xFF
                    val ml = mp and 0xFF
                    val rr = (br * inv + ml * bgDesatAmount).roundToInt().coerceIn(0, 255)
                    val rg = (bg * inv + ml * bgDesatAmount).roundToInt().coerceIn(0, 255)
                    val rb = (bb * inv + ml * bgDesatAmount).roundToInt().coerceIn(0, 255)
                    outPixels[i] = (0xFF shl 24) or (rr shl 16) or (rg shl 8) or rb
                }
            }
        }

        val count = cache.affectedIdx.size
        val inv255 = 1f / 255f
        for (k in 0 until count) {
            val idx = cache.affectedIdx[k]
            val weight = cache.affectedW[k]
            val hVal = cache.affectedH[k]
            val sVal = cache.affectedS[k]
            val lVal = cache.affectedL[k]

            var newH = (hVal + deltaHue) % 360f
            if (newH < 0f) newH += 360f
            val newS = (sVal * (1f + deltaSat)).coerceIn(0f, 1f)
            val lumBell = 4f * lVal * (1f - lVal)
            val newL = (lVal + deltaLum * 0.42f * lumBell).coerceIn(0f, 1f)
            val shiftedInt = hslToArgbInt(newH, newS, newL)

            val bp = cache.basePixels[idx]
            val origR = ((bp ushr 16) and 0xFF) * inv255
            val origG = ((bp ushr 8) and 0xFF) * inv255
            val origB = (bp and 0xFF) * inv255
            val shR = ((shiftedInt ushr 16) and 0xFF) * inv255
            val shG = ((shiftedInt ushr 8) and 0xFF) * inv255
            val shB = (shiftedInt and 0xFF) * inv255

            var rf = origR + (shR - origR) * weight
            var gf = origG + (shG - origG) * weight
            var bf = origB + (shB - origB) * weight

            if (bgDesatAmount > 0.002f) {
                val luma = 0.2126f * origR + 0.7152f * origG + 0.0722f * origB
                val bgMix = bgDesatAmount * (1f - weight)
                rf += (luma - rf) * bgMix
                gf += (luma - gf) * bgMix
                bf += (luma - bf) * bgMix
            }

            val ri = (rf * 255f).roundToInt().coerceIn(0, 255)
            val gi = (gf * 255f).roundToInt().coerceIn(0, 255)
            val bi = (bf * 255f).roundToInt().coerceIn(0, 255)
            outPixels[idx] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
        }
    }
}
