package com.alisamilaytekin.spectras

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Generates and scans ISO-standard QR Recipe Cards for SpectraS looks & presets.
 * Scannable both inside SpectraS ("Scan QR Image") and by any phone's native camera / Google Lens.
 */
internal object PresetQrRecipeEngine {
    private const val TAG = "PresetQrRecipe"

    fun generateQrBitmap(
        payload: String,
        sizePx: Int,
        darkColor: Int = AndroidColor.rgb(8, 12, 18),
        lightColor: Int = AndroidColor.WHITE
    ): Bitmap? {
        return try {
            val safeSize = sizePx.coerceIn(96, 1024)
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.MARGIN, 1)
            }
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, safeSize, safeSize, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    pixels[row + x] = if (matrix.get(x, y)) darkColor else lightColor
                }
            }
            Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        } catch (oom: OutOfMemoryError) {
            SpectraLog.e(TAG, "QR generation OOM", oom)
            null
        } catch (t: Throwable) {
            SpectraLog.e(TAG, "QR generation failed", t)
            null
        }
    }

    fun decodePresetFromUri(context: Context, uri: Uri): CameraPreset? {
        // 1) Try embedded EXIF UserComment / ImageDescription first (instant if unstripped)
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val comment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT).orEmpty()
                decodePresetShareCode(comment)?.let { return it }
                val desc = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION).orEmpty()
                decodePresetShareCode(desc)?.let { return it }
            }
        } catch (_: Throwable) {}

        // 2) Decode image bitmap and scan QR code across full frame + recipe footer crops
        var bmp: Bitmap? = null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / sample > 2200) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (bmp != null) decodePresetFromBitmap(bmp) else null
        } catch (oom: OutOfMemoryError) {
            SpectraLog.w(TAG, "QR URI decode OOM", oom)
            null
        } catch (t: Throwable) {
            SpectraLog.w(TAG, "Failed to scan QR recipe from URI", t)
            null
        } finally {
            bmp?.recycle()
        }
    }

    fun decodePresetFromBitmap(bitmap: Bitmap): CameraPreset? {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 32 || h < 32) return null

        // Candidate regions:
        // 1) Bottom-right corner (where Recipe Card places QR)
        // 2) Bottom 38% footer strip
        // 3) Full image (downscaled if huge)
        val regions = listOf(
            Rect((w * 0.45f).toInt(), (h * 0.55f).toInt(), w, h),
            Rect(0, (h * 0.60f).toInt(), w, h),
            Rect(0, 0, w, h)
        )

        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.TRY_HARDER, true)
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }
        val reader = QRCodeReader()

        for (rect in regions) {
            val rw = (rect.width()).coerceAtLeast(1)
            val rh = (rect.height()).coerceAtLeast(1)
            if (rw < 32 || rh < 32) continue
            var sub: Bitmap? = null
            try {
                val cropped = Bitmap.createBitmap(bitmap, rect.left, rect.top, rw, rh)
                sub = if (max(cropped.width, cropped.height) > 1400) {
                    val s = 1400f / max(cropped.width, cropped.height)
                    val scaled = Bitmap.createScaledBitmap(
                        cropped,
                        (cropped.width * s).roundToInt().coerceAtLeast(32),
                        (cropped.height * s).roundToInt().coerceAtLeast(32),
                        true
                    )
                    if (scaled !== cropped && cropped !== bitmap) cropped.recycle()
                    scaled
                } else {
                    cropped
                }
                val sw = sub.width
                val sh = sub.height
                val px = IntArray(sw * sh)
                sub.getPixels(px, 0, sw, 0, 0, sw, sh)
                val source = RGBLuminanceSource(sw, sh, px)

                // Normal polarity
                try {
                    reader.reset()
                    val res = reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
                    decodePresetShareCode(res.text)?.let { return it }
                } catch (_: Throwable) {}

                // Inverted polarity fallback
                try {
                    reader.reset()
                    val inv = reader.decode(BinaryBitmap(HybridBinarizer(source.invert())), hints)
                    decodePresetShareCode(inv.text)?.let { return it }
                } catch (_: Throwable) {}
            } catch (_: Throwable) {
            } finally {
                if (sub != null && sub !== bitmap && !sub.isRecycled) {
                    sub.recycle()
                }
            }
        }
        return null
    }

    /**
     * Extracts 5 representative vivid/tonal color swatches from [bitmap] for the Recipe Card palette bar.
     */
    private fun extractPaletteSwatches(bitmap: Bitmap): IntArray {
        val sampleBmp = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val px = IntArray(48 * 48)
        sampleBmp.getPixels(px, 0, 48, 0, 0, 48, 48)
        if (sampleBmp !== bitmap) sampleBmp.recycle()

        val bucketCounts = IntArray(12)
        val bucketSumR = LongArray(12)
        val bucketSumG = LongArray(12)
        val bucketSumB = LongArray(12)
        val hsv = FloatArray(3)

        for (c in px) {
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            AndroidColor.RGBToHSV(r, g, b, hsv)
            val idx = if (hsv[1] < 0.10f) {
                if (hsv[2] < 0.35f) 0 else if (hsv[2] < 0.70f) 5 else 11
            } else {
                ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
            }
            val weight = if (hsv[1] > 0.25f) 3 else 1
            bucketCounts[idx] += weight
            bucketSumR[idx] += r * weight
            bucketSumG[idx] += g * weight
            bucketSumB[idx] += b * weight
        }

        val ranked = (0 until 12).sortedByDescending { bucketCounts[it] }
        val out = IntArray(5)
        var filled = 0
        for (bIdx in ranked) {
            if (filled >= 5) break
            val cnt = bucketCounts[bIdx]
            if (cnt <= 0) continue
            val ar = (bucketSumR[bIdx] / cnt).toInt().coerceIn(0, 255)
            val ag = (bucketSumG[bIdx] / cnt).toInt().coerceIn(0, 255)
            val ab = (bucketSumB[bIdx] / cnt).toInt().coerceIn(0, 255)
            out[filled++] = AndroidColor.rgb(ar, ag, ab)
        }
        while (filled < 5) {
            val v = 45 + filled * 42
            out[filled++] = AndroidColor.rgb(v, v, v)
        }
        return out
    }

    /**
     * Renders a luxury gallery-grade Visual QR Recipe Card combining the graded photo,
     * 5-swatch color palette, optical/film recipe telemetry, and a scannable ISO QR code.
     */
    fun renderQrRecipeCardBitmap(
        context: Context,
        gradedPhoto: Bitmap,
        preset: CameraPreset,
        metaCaption: String = ""
    ): Bitmap {
        val srcW = gradedPhoto.width.coerceAtLeast(64)
        val srcH = gradedPhoto.height.coerceAtLeast(64)
        val shortEdge = min(srcW, srcH)

        val pad = (shortEdge * 0.042f).roundToInt().coerceAtLeast(20)
        val footerH = (shortEdge * 0.27f).roundToInt().coerceAtLeast(156)
        val outW = srcW + pad * 2
        val outH = srcH + pad + footerH

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Deep obsidian studio card gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, outH.toFloat(),
                intArrayOf(
                    AndroidColor.rgb(12, 15, 22),
                    AndroidColor.rgb(8, 10, 15),
                    AndroidColor.rgb(5, 7, 11)
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)

        // Photo with crisp rounded corners
        val photoRect = RectF(
            pad.toFloat(),
            pad.toFloat(),
            (pad + srcW).toFloat(),
            (pad + srcH).toFloat()
        )
        val cornerR = (shortEdge * 0.024f).coerceIn(12f, 40f)
        val clipPath = Path().apply { addRoundRect(photoRect, cornerR, cornerR, Path.Direction.CW) }
        val saveCnt = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(gradedPhoto, pad.toFloat(), pad.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restoreToCount(saveCnt)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = (shortEdge * 0.0025f).coerceAtLeast(1.5f)
            color = AndroidColor.argb(60, 255, 255, 255)
        }
        canvas.drawRoundRect(photoRect, cornerR, cornerR, borderPaint)

        // Scannable QR Code on the right of the recipe footer
        val qrPayload = encodePresetShareCode(preset)
        val qrBoxSize = (footerH * 0.76f).roundToInt().coerceAtLeast(108)
        val qrBmp = generateQrBitmap(qrPayload, qrBoxSize)
        val qrRight = outW - pad.toFloat()
        val qrLeft = qrRight - qrBoxSize
        val footerTop = (pad + srcH).toFloat()
        val qrTop = footerTop + (footerH - qrBoxSize) * 0.5f
        val qrRect = RectF(qrLeft, qrTop, qrRight, qrTop + qrBoxSize)

        val qrCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            this.style = Paint.Style.FILL
        }
        val qrCorner = (qrBoxSize * 0.09f).coerceIn(8f, 20f)
        canvas.drawRoundRect(qrRect, qrCorner, qrCorner, qrCardPaint)
        if (qrBmp != null) {
            val inset = (qrBoxSize * 0.05f).roundToInt().coerceAtLeast(4)
            val dstRect = RectF(
                qrRect.left + inset,
                qrRect.top + inset,
                qrRect.right - inset,
                qrRect.bottom - inset
            )
            canvas.drawBitmap(qrBmp, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
            qrBmp.recycle()
        }

        // Left side: Recipe Title + 5 Palette Swatches + Technical Recipe Pills
        val textMaxRight = (qrLeft - pad * 0.8f).coerceAtLeast(pad + 60f)
        val sansBold = Typeface.create("sans-serif", Typeface.BOLD)
        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

        val brandSize = (footerH * 0.115f).coerceIn(13f, 34f)
        val titleSize = (footerH * 0.185f).coerceIn(18f, 54f)
        val specSize = (footerH * 0.105f).coerceIn(11f, 30f)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = brandSize
            letterSpacing = 0.14f
            color = AndroidColor.rgb(45, 212, 191) // IrTeal
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = sansBold
            textSize = titleSize
            color = AndroidColor.rgb(248, 250, 252)
        }
        val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = specSize
            color = AndroidColor.rgb(165, 180, 200)
        }

        val leftX = pad.toFloat()
        val row1Y = footerTop + footerH * 0.25f
        val scanHint = context.getString(R.string.qr_card_badge_label)
        canvas.drawText("SPECTRAS  ·  $scanHint", leftX, row1Y, brandPaint)

        val row2Y = footerTop + footerH * 0.50f
        var displayTitle = preset.name.ifBlank { "SpectraS Recipe" }
        while (displayTitle.length > 6 && titlePaint.measureText(displayTitle) > (textMaxRight - leftX)) {
            displayTitle = displayTitle.dropLast(2) + "…"
        }
        canvas.drawText(displayTitle, leftX, row2Y, titlePaint)

        // Technical recipe summary line
        val parts = ArrayList<String>()
        parts.add("${preset.kelvin.roundToInt()}K")
        if (abs(preset.tint) >= 1f) {
            parts.add(String.format(Locale.US, "T%+d", preset.tint.roundToInt()))
        }
        parts.add(String.format(Locale.US, "C%.2fx", preset.contrast))
        parts.add(String.format(Locale.US, "S%.2fx", preset.saturation))
        if (preset.channelSwap) parts.add("IR R↔B")
        if (preset.targetedColor.colorPop) parts.add("POP")
        if (preset.lookGrade.halation > 0.02f) parts.add("HAL")
        if (preset.lookGrade.grain > 0.02f) parts.add("35mm")
        if (metaCaption.isNotBlank()) parts.add(metaCaption.substringBefore("·").trim())

        val row3Y = footerTop + footerH * 0.71f
        var specLine = parts.joinToString(" · ")
        while (specLine.length > 10 && specPaint.measureText(specLine) > (textMaxRight - leftX)) {
            specLine = specLine.substringBeforeLast(" · ")
        }
        canvas.drawText(specLine, leftX, row3Y, specPaint)

        // 5 Color Palette Swatch Dots at bottom-left
        val swatches = extractPaletteSwatches(gradedPhoto)
        val dotR = (footerH * 0.068f).coerceIn(7f, 22f)
        val dotGap = dotR * 2.55f
        val dotY = footerTop + footerH * 0.87f
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
        val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = (dotR * 0.16f).coerceAtLeast(1.2f)
            color = AndroidColor.argb(145, 255, 255, 255)
        }
        for (i in swatches.indices) {
            val cx = leftX + dotR + i * dotGap
            if (cx + dotR > textMaxRight) break
            dotFill.color = swatches[i]
            canvas.drawCircle(cx, dotY, dotR, dotFill)
            canvas.drawCircle(cx, dotY, dotR, dotRing)
        }

        return out
    }

    /**
     * Generates, saves to Gallery (with embedded SPECTRAS2 EXIF backup!), and opens the Share sheet
     * for any CameraPreset directly from the Camera or Studio Presets list.
     */
    fun shareStandalonePresetQrCard(
        context: Context,
        preset: CameraPreset,
        baseBitmap: Bitmap? = null
    ): Uri? {
        var workingSrc: Bitmap? = null
        var graded: Bitmap? = null
        var card: Bitmap? = null
        return try {
            val rawBmp = baseBitmap ?: BitmapFactory.decodeResource(context.resources, R.drawable.mode_aesthetic)
                ?: return null
            val maxEdge = 1440
            val scale = (maxEdge.toFloat() / max(rawBmp.width, rawBmp.height).coerceAtLeast(1)).coerceAtMost(1f)
            workingSrc = Bitmap.createScaledBitmap(
                rawBmp,
                (rawBmp.width * scale).roundToInt().coerceAtLeast(120),
                (rawBmp.height * scale).roundToInt().coerceAtLeast(120),
                true
            )
            if (baseBitmap == null && rawBmp !== workingSrc) {
                rawBmp.recycle()
            }
            val cfg = PhotoEditConfig(
                kelvin = preset.kelvin,
                tint = preset.tint,
                contrast = preset.contrast,
                saturation = preset.saturation,
                channelSwap = preset.channelSwap,
                colorBands = preset.colorBands,
                targetedColor = preset.targetedColor,
                lookGrade = preset.lookGrade
            )
            graded = applyFullPhotoEditToBitmap(workingSrc, cfg)
            card = renderQrRecipeCardBitmap(context, graded, preset)

            var savedUri: Uri? = null
            saveOutputToGallery(
                context = context,
                rawBytes = null,
                processedBitmap = card,
                exifOrientation = ExifInterface.ORIENTATION_NORMAL,
                presetRecipeComment = encodePresetShareCode(preset)
            ) { uri ->
                savedUri = uri
            }
            val uri = savedUri
            if (uri != null) {
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, preset.name).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                } catch (t: Throwable) {
                    SpectraLog.w(TAG, "Share standalone QR card chooser failed", t)
                }
            }
            uri
        } catch (oom: OutOfMemoryError) {
            SpectraLog.e(TAG, "Standalone QR card OOM", oom)
            null
        } catch (t: Throwable) {
            SpectraLog.e(TAG, "Failed to share standalone QR recipe card", t)
            null
        } finally {
            card?.recycle()
            if (graded != null && graded !== workingSrc) graded.recycle()
            if (workingSrc != null && workingSrc !== baseBitmap) workingSrc.recycle()
        }
    }
}
