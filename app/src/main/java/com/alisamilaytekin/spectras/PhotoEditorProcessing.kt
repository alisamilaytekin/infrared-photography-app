@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.graphics.get
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun applyFullPhotoEditToBitmap(
    source: Bitmap,
    config: PhotoEditConfig,
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    bakeDateStamp: Boolean = true,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0
): Bitmap {
    val work = source.copy(Bitmap.Config.ARGB_8888, true)
    val hasLut = activeLut != null && lutIntensity > 0.004f
    val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config.targetedColor, maskPreviewSlotIndex) else config.targetedColor
    val activeMaskPreview = activeMaskSlot.isActive && maskPreview
    if (!config.hasAnyEdit && !hasLut && !config.lookGrade.dateStampEnabled && !activeMaskPreview) return work

    val (rG, gG, bG) = computeEditorWbGains(config.kelvin, config.tint)
    val evScale = 2.0f.pow(config.exposureEv)
    val rMul = rG * evScale
    val gMul = gG * evScale
    val bMul = bG * evScale
    val doWbExp = abs(rMul - 1f) > 0.004f || abs(gMul - 1f) > 0.004f || abs(bMul - 1f) > 0.004f
    val doContrast = abs(config.contrast - 1f) > 0.005f
    val doSat = abs(config.saturation - 1f) > 0.005f

    // Precompute fast 256-entry perceptual S-curve LUT for crisp export speed
    val contrastLut = if (doContrast) {
        IntArray(256) { idx ->
            val x = idx / 255f
            val y = if (x <= 0.5f) {
                0.5f * (2f * x).coerceAtLeast(0.00001f).pow(config.contrast)
            } else {
                1.0f - 0.5f * (2f * (1f - x)).coerceAtLeast(0.00001f).pow(config.contrast)
            }
            (y * 255f).roundToInt().coerceIn(0, 255)
        }
    } else null

    val w = work.width
    val h = work.height
    val stripHeight = 256.coerceAtMost(h)
    val rowBuf = IntArray(w * stripHeight)

    if (doWbExp || doContrast || doSat) {
        var y = 0
        while (y < h) {
            val rows = minOf(stripHeight, h - y)
            work.getPixels(rowBuf, 0, w, 0, y, w, rows)
            val count = w * rows
            for (i in 0 until count) {
                val px = rowBuf[i]
                val a = px and -0x1000000
                var r = (px ushr 16) and 0xFF
                var g = (px ushr 8) and 0xFF
                var b = px and 0xFF

                if (doWbExp) {
                    r = (r * rMul).roundToInt().coerceIn(0, 255)
                    g = (g * gMul).roundToInt().coerceIn(0, 255)
                    b = (b * bMul).roundToInt().coerceIn(0, 255)
                }
                if (contrastLut != null) {
                    r = contrastLut[r]
                    g = contrastLut[g]
                    b = contrastLut[b]
                }
                if (doSat) {
                    val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    r = (luma + (r - luma) * config.saturation).roundToInt().coerceIn(0, 255)
                    g = (luma + (g - luma) * config.saturation).roundToInt().coerceIn(0, 255)
                    b = (luma + (b - luma) * config.saturation).roundToInt().coerceIn(0, 255)
                }
                rowBuf[i] = a or (r shl 16) or (g shl 8) or b
            }
            work.setPixels(rowBuf, 0, w, 0, y, w, rows)
            y += rows
        }
    }

    return applyTargetedHslToBitmap(
        bitmap = work,
        config = config.targetedColor,
        colorBands = config.colorBands,
        channelSwap = config.channelSwap,
        lookGrade = config.lookGrade,
        activeLut = activeLut,
        lutIntensity = lutIntensity,
        bakeDateStamp = bakeDateStamp,
        maskPreview = activeMaskPreview,
        maskPreviewSlotIndex = maskPreviewSlotIndex
    )
}

internal fun decodeUprightBitmapFromUri(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
    fun decodeAtEdge(edgeLimit: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        while (longEdge / (sample * 2) >= edgeLimit) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var decoded: Bitmap? = null
        return try {
            decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val orientation = try {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
                else -> return decoded
            }
            val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (transformed !== decoded) decoded.recycle()
            transformed
        } catch (oom: OutOfMemoryError) {
            if (decoded != null && !decoded.isRecycled) decoded.recycle()
            throw oom
        }
    }

    return try {
        decodeAtEdge(maxEdge)
    } catch (oom: OutOfMemoryError) {
        SpectraLog.w("PhotoEditor", "Decode OOM at maxEdge=$maxEdge for $uri, retrying at half size", oom)
        System.gc()
        try {
            decodeAtEdge((maxEdge / 2).coerceAtLeast(1024))
        } catch (oom2: OutOfMemoryError) {
            SpectraLog.e("PhotoEditor", "Decode OOM even after half-edge retry for $uri", oom2)
            null
        } catch (t2: Throwable) {
            SpectraLog.e("PhotoEditor", "Decode retry failed for $uri", t2)
            null
        }
    } catch (e: Throwable) {
        SpectraLog.e("PhotoEditor", "Failed to decode URI: $uri", e)
        null
    }
}

internal fun readShortExifCaption(context: Context, uri: Uri, peakNm: Int, w: Int, h: Int): String {
    val parts = mutableListOf<String>()
    try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            exif.getAttribute("FNumber")?.toDoubleOrNull()?.let { f ->
                if (f > 0.0) parts.add("f/${String.format(Locale.US, "%.1f", f)}")
            }
            exif.getAttribute("ExposureTime")?.toDoubleOrNull()?.let { exp ->
                if (exp > 0.0) {
                    val s = if (exp >= 1.0) "${String.format(Locale.US, "%.1f", exp)}s"
                    else "1/${(1.0 / exp).roundToInt().coerceAtLeast(1)}s"
                    parts.add(s)
                }
            }
            exif.getAttribute("ISOSpeedRatings")?.trim()?.takeIf { it.isNotEmpty() }?.let { iso ->
                parts.add("ISO $iso")
            }
        }
    } catch (_: Throwable) {}
    if (parts.isEmpty()) {
        parts.add("${w}×${h}")
    }
    parts.add("λ ${peakNm}nm")
    return parts.joinToString("  ·  ")
}

private fun buildExportRightLabel(
    context: Context,
    config: PhotoEditConfig,
    activePresetName: String?,
    fallbackMeta: String
): String {
    val tc = config.targetedColor
    return when {
        tc.hasEffect -> {
            val shiftedHue = normalizedHue(tc.targetHue + tc.deltaHue)
            val hasHueShift = abs(tc.deltaHue) > 1.5f
            val isDesat = tc.deltaSat <= -0.85f
            when {
                tc.colorPop && hasHueShift && !isDesat ->
                    "${context.getString(R.string.color_pop_label)} · ${getHueName(context, shiftedHue)}"
                tc.colorPop ->
                    "${context.getString(R.string.color_pop_label)} · ${getHueName(context, tc.targetHue)}"
                isDesat ->
                    "${getHueName(context, tc.targetHue)} → ${context.getString(R.string.color_table_desaturate)}"
                hasHueShift ->
                    "${getHueName(context, tc.targetHue)} → ${getHueName(context, shiftedHue)}"
                else -> fallbackMeta
            }
        }
        !activePresetName.isNullOrBlank() -> activePresetName
        else -> fallbackMeta
    }
}

private fun drawTransformationDots(
    canvas: AndroidCanvas,
    tc: TargetedColorConfig,
    rightX: Float,
    centerY: Float,
    radius: Float,
    lightBackground: Boolean
): Float {
    if (!tc.hasEffect) return rightX
    val hasShift = abs(tc.deltaHue) > 1.5f || tc.deltaSat <= -0.85f
    val strokeColor = if (lightBackground) AndroidColor.rgb(220, 224, 232) else AndroidColor.argb(215, 255, 255, 255)
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (radius * 0.22f).coerceAtLeast(1.2f)
        color = strokeColor
    }

    var cursorX = rightX
    if (hasShift) {
        val targetColorInt = if (tc.deltaSat <= -0.85f) {
            AndroidColor.rgb(185, 194, 208)
        } else {
            val shiftedHue = normalizedHue(tc.targetHue + tc.deltaHue)
            val lum = (0.50f + tc.deltaLum * 0.45f).coerceIn(0.24f, 0.80f)
            hslToArgbInt(shiftedHue, 0.92f, lum)
        }
        cursorX -= radius
        dotPaint.color = targetColorInt
        canvas.drawCircle(cursorX, centerY, radius, dotPaint)
        canvas.drawCircle(cursorX, centerY, radius, ringPaint)

        // Small connector line between source and target dots
        val gap = radius * 0.95f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lightBackground) AndroidColor.rgb(130, 136, 148) else AndroidColor.argb(175, 255, 255, 255)
            strokeWidth = (radius * 0.22f).coerceAtLeast(1.2f)
            strokeCap = Paint.Cap.ROUND
        }
        val lineEndX = cursorX - radius - radius * 0.35f
        val lineStartX = lineEndX - gap
        canvas.drawLine(lineStartX, centerY, lineEndX, centerY, linePaint)

        cursorX = lineStartX - radius * 0.35f - radius
        dotPaint.color = tc.previewColorInt
        canvas.drawCircle(cursorX, centerY, radius, dotPaint)
        canvas.drawCircle(cursorX, centerY, radius, ringPaint)
        cursorX -= radius + radius * 1.15f
    } else {
        // Color Pop on original hue: single vibrant dot with outer accent halo
        cursorX -= radius
        dotPaint.color = tc.previewColorInt
        canvas.drawCircle(cursorX, centerY, radius, dotPaint)
        canvas.drawCircle(cursorX, centerY, radius, ringPaint)
        cursorX -= radius + radius * 1.15f
    }
    return cursorX
}

private fun drawCornerBadgePill(
    canvas: AndroidCanvas,
    text: String,
    anchorX: Float,
    anchorY: Float,
    alignRight: Boolean,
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
    val padV = textSizePx * 0.44f
    val pillW = textW + padH * 2f
    val pillH = textSizePx + padV * 2f
    val left = if (alignRight) anchorX - pillW else anchorX
    val rect = RectF(left, anchorY, left + pillW, anchorY + pillH)
    val corner = pillH * 0.5f

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = (textSizePx * 0.08f).coerceAtLeast(1.2f)
    }
    canvas.drawRoundRect(rect, corner, corner, bgPaint)
    canvas.drawRoundRect(rect, corner, corner, strokePaint)

    val fm = txtPaint.fontMetrics
    val textY = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
    canvas.drawText(text, rect.left + padH, textY, txtPaint)
}

private fun drawBitmapRounded(
    canvas: AndroidCanvas,
    bmp: Bitmap,
    dst: RectF,
    cornerRadius: Float,
    borderColor: Int
) {
    val path = Path().apply { addRoundRect(dst, cornerRadius, cornerRadius, Path.Direction.CW) }
    val saveCount = canvas.save()
    canvas.clipPath(path)
    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(bmp, null, dst, bmpPaint)
    canvas.restoreToCount(saveCount)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = (cornerRadius * 0.07f).coerceIn(1.2f, 3.0f)
    }
    canvas.drawRoundRect(dst, cornerRadius, cornerRadius, borderPaint)
}

private fun applyGalleryFilmFrame(
    source: Bitmap,
    metaRight: String,
    lookLabel: String? = null,
    targetedColor: TargetedColorConfig = TargetedColorConfig()
): Bitmap {
    val shortEdge = minOf(source.width, source.height).coerceAtLeast(100)
    val padSide = (shortEdge * 0.036f).roundToInt().coerceAtLeast(14)
    val padBottom = (shortEdge * 0.118f).roundToInt().coerceAtLeast(44)
    val outW = source.width + padSide * 2
    val outH = source.height + padSide + padBottom
    val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(framed)
    canvas.drawColor(AndroidColor.rgb(248, 248, 246))

    // Subtle crisp inner hairline around photo
    val photoRect = RectF(
        padSide.toFloat(),
        padSide.toFloat(),
        (padSide + source.width).toFloat(),
        (padSide + source.height).toFloat()
    )
    canvas.drawBitmap(source, null, photoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(26, 15, 23, 42)
        style = Paint.Style.STROKE
        strokeWidth = (shortEdge * 0.0018f).coerceAtLeast(1f)
    }
    canvas.drawRect(photoRect, hairlinePaint)

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(22, 24, 30)
        textSize = (padBottom * 0.27f).coerceIn(12f, 66f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.16f
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(92, 99, 112)
        textSize = (padBottom * 0.20f).coerceIn(10f, 48f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(108, 114, 126)
        textSize = (padBottom * 0.19f).coerceIn(9.5f, 46f)
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
    }

    val footerCenterY = (source.height + padSide) + padBottom * 0.52f
    val fmBrand = brandPaint.fontMetrics
    val brandY = footerCenterY - (fmBrand.ascent + fmBrand.descent) * 0.5f
    canvas.drawText("SPECTRAS", padSide.toFloat(), brandY, brandPaint)

    val brandWidth = brandPaint.measureText("SPECTRAS")
    if (!lookLabel.isNullOrBlank()) {
        val fmSub = subPaint.fontMetrics
        val subY = footerCenterY - (fmSub.ascent + fmSub.descent) * 0.5f
        canvas.drawText("  ·  $lookLabel", padSide + brandWidth, subY, subPaint)
    }

    val fmMeta = metaPaint.fontMetrics
    val metaY = footerCenterY - (fmMeta.ascent + fmMeta.descent) * 0.5f
    val rightEdge = (outW - padSide).toFloat()
    val dotRadius = (padBottom * 0.11f).coerceIn(5f, 20f)
    if (targetedColor.hasEffect) {
        val metaW = metaPaint.measureText(metaRight)
        canvas.drawText(metaRight, rightEdge, metaY, metaPaint)
        val dotAnchor = rightEdge - metaW - dotRadius * 1.5f
        if (dotAnchor > padSide + brandWidth + dotRadius * 4f) {
            drawTransformationDots(canvas, targetedColor, dotAnchor, footerCenterY, dotRadius, lightBackground = true)
        }
    } else {
        canvas.drawText(metaRight, rightEdge, metaY, metaPaint)
    }
    return framed
}

private fun applyBeforeAfterSplitCard(
    original: Bitmap,
    graded: Bitmap,
    beforeLabel: String,
    afterLabel: String,
    rightCaption: String,
    targetedColor: TargetedColorConfig
): Bitmap {
    val w = graded.width
    val h = graded.height
    val shortEdge = minOf(w, h).coerceAtLeast(100)
    val pad = (shortEdge * 0.026f).roundToInt().coerceAtLeast(10)
    val footerH = (shortEdge * 0.105f).roundToInt().coerceAtLeast(40)
    val outW = w + pad * 2
    val outH = h + pad + footerH
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(AndroidColor.rgb(11, 14, 20))

    val photoRect = RectF(pad.toFloat(), pad.toFloat(), (pad + w).toFloat(), (pad + h).toFloat())
    val cornerR = (shortEdge * 0.024f).coerceIn(8f, 38f)
    val splitX = photoRect.centerX()
    val clipPath = Path().apply { addRoundRect(photoRect, cornerR, cornerR, Path.Direction.CW) }
    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Left 50%: Original
    val saveL = canvas.save()
    canvas.clipPath(clipPath)
    canvas.clipRect(photoRect.left, photoRect.top, splitX, photoRect.bottom)
    canvas.drawBitmap(original, null, photoRect, bmpPaint)
    canvas.restoreToCount(saveL)

    // Right 50%: SpectraS Graded
    val saveR = canvas.save()
    canvas.clipPath(clipPath)
    canvas.clipRect(splitX, photoRect.top, photoRect.right, photoRect.bottom)
    canvas.drawBitmap(graded, null, photoRect, bmpPaint)
    canvas.restoreToCount(saveR)

    // Subtle outer border around photo
    val frameBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(60, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = (shortEdge * 0.002f).coerceIn(1.2f, 3.0f)
    }
    canvas.drawRoundRect(photoRect, cornerR, cornerR, frameBorder)

    // Crisp center split line + handle badge
    val lineStroke = (shortEdge * 0.0038f).coerceIn(2f, 6f)
    val shadowLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(125, 0, 0, 0)
        strokeWidth = lineStroke * 2.1f
    }
    val whiteLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        strokeWidth = lineStroke
    }
    canvas.drawLine(splitX, photoRect.top, splitX, photoRect.bottom, shadowLine)
    canvas.drawLine(splitX, photoRect.top, splitX, photoRect.bottom, whiteLine)

    val handleR = (shortEdge * 0.029f).coerceIn(12f, 44f)
    val handleCy = photoRect.centerY()
    canvas.drawCircle(
        splitX,
        handleCy,
        handleR,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(210, 11, 14, 20) }
    )
    canvas.drawCircle(
        splitX,
        handleCy,
        handleR,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = (lineStroke * 0.85f).coerceAtLeast(1.8f)
        }
    )
    val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = (handleR * 0.14f).coerceAtLeast(1.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val ch = handleR * 0.28f
    val co = handleR * 0.24f
    val leftArrow = Path().apply {
        moveTo(splitX - co, handleCy - ch)
        lineTo(splitX - co - ch * 0.85f, handleCy)
        lineTo(splitX - co, handleCy + ch)
    }
    val rightArrow = Path().apply {
        moveTo(splitX + co, handleCy - ch)
        lineTo(splitX + co + ch * 0.85f, handleCy)
        lineTo(splitX + co, handleCy + ch)
    }
    canvas.drawPath(leftArrow, chevronPaint)
    canvas.drawPath(rightArrow, chevronPaint)

    // BEFORE & AFTER corner pills
    val badgeInset = (shortEdge * 0.026f).coerceIn(10f, 38f)
    val badgeTextSize = (shortEdge * 0.026f).coerceIn(11f, 36f)
    drawCornerBadgePill(
        canvas = canvas,
        text = beforeLabel.uppercase(Locale.getDefault()),
        anchorX = photoRect.left + badgeInset,
        anchorY = photoRect.top + badgeInset,
        alignRight = false,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(185, 8, 11, 17),
        textColor = AndroidColor.rgb(226, 232, 240),
        borderColor = AndroidColor.argb(95, 255, 255, 255)
    )
    drawCornerBadgePill(
        canvas = canvas,
        text = afterLabel.uppercase(Locale.getDefault()),
        anchorX = photoRect.right - badgeInset,
        anchorY = photoRect.top + badgeInset,
        alignRight = true,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(225, 45, 212, 191),
        textColor = AndroidColor.rgb(7, 14, 18),
        borderColor = AndroidColor.argb(220, 255, 255, 255)
    )

    // Footer bar: SPECTRAS + Color Swap dots / Caption
    val footerCy = photoRect.bottom + footerH * 0.52f
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = (footerH * 0.29f).coerceIn(12f, 54f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.15f
    }
    val fmBrand = brandPaint.fontMetrics
    canvas.drawText("SPECTRAS", pad.toFloat(), footerCy - (fmBrand.ascent + fmBrand.descent) * 0.5f, brandPaint)

    val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(190, 204, 222)
        textSize = (footerH * 0.24f).coerceIn(10.5f, 44f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    val fmCap = capPaint.fontMetrics
    val capRight = (outW - pad).toFloat()
    canvas.drawText(rightCaption, capRight, footerCy - (fmCap.ascent + fmCap.descent) * 0.5f, capPaint)
    val dotR = (footerH * 0.12f).coerceIn(5f, 18f)
    val dotAnchor = capRight - capPaint.measureText(rightCaption) - dotR * 1.4f
    if (targetedColor.hasEffect && dotAnchor > pad + brandPaint.measureText("SPECTRAS") + dotR * 4f) {
        drawTransformationDots(canvas, targetedColor, dotAnchor, footerCy, dotR, lightBackground = false)
    }

    return out
}

private fun applyBeforeAfterCollageCard(
    original: Bitmap,
    graded: Bitmap,
    beforeLabel: String,
    afterLabel: String,
    rightCaption: String,
    targetedColor: TargetedColorConfig
): Bitmap {
    val w = graded.width
    val h = graded.height
    val stackVertical = w > h * 1.15f
    val shortEdge = minOf(w, h).coerceAtLeast(100)
    val pad = (shortEdge * 0.032f).roundToInt().coerceAtLeast(10)
    val gap = (shortEdge * 0.024f).roundToInt().coerceAtLeast(8)
    val footerH = (shortEdge * 0.115f).roundToInt().coerceAtLeast(42)

    val outW = if (stackVertical) w + pad * 2 else w * 2 + pad * 2 + gap
    val outH = if (stackVertical) h * 2 + pad + gap + footerH else h + pad + footerH
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(AndroidColor.rgb(11, 14, 20))

    val rectBefore = RectF(pad.toFloat(), pad.toFloat(), (pad + w).toFloat(), (pad + h).toFloat())
    val rectAfter = if (stackVertical) {
        RectF(pad.toFloat(), (pad + h + gap).toFloat(), (pad + w).toFloat(), (pad + h * 2 + gap).toFloat())
    } else {
        RectF((pad + w + gap).toFloat(), pad.toFloat(), (pad + w * 2 + gap).toFloat(), (pad + h).toFloat())
    }
    val cornerR = (shortEdge * 0.026f).coerceIn(8f, 36f)
    val borderColor = AndroidColor.argb(55, 255, 255, 255)
    drawBitmapRounded(canvas, original, rectBefore, cornerR, borderColor)
    drawBitmapRounded(canvas, graded, rectAfter, cornerR, AndroidColor.argb(120, 45, 212, 191))

    val badgeInset = (shortEdge * 0.026f).coerceIn(8f, 34f)
    val badgeTextSize = (shortEdge * 0.030f).coerceIn(10f, 34f)
    drawCornerBadgePill(
        canvas = canvas,
        text = beforeLabel.uppercase(Locale.getDefault()),
        anchorX = rectBefore.left + badgeInset,
        anchorY = rectBefore.top + badgeInset,
        alignRight = false,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(190, 8, 11, 17),
        textColor = AndroidColor.rgb(226, 232, 240),
        borderColor = AndroidColor.argb(95, 255, 255, 255)
    )
    drawCornerBadgePill(
        canvas = canvas,
        text = afterLabel.uppercase(Locale.getDefault()),
        anchorX = rectAfter.left + badgeInset,
        anchorY = rectAfter.top + badgeInset,
        alignRight = false,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(230, 45, 212, 191),
        textColor = AndroidColor.rgb(7, 14, 18),
        borderColor = AndroidColor.argb(220, 255, 255, 255)
    )

    // Footer bar
    val footerTop = rectAfter.bottom
    val footerCy = footerTop + footerH * 0.52f
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = (footerH * 0.30f).coerceIn(12f, 56f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.16f
    }
    val fmBrand = brandPaint.fontMetrics
    canvas.drawText("SPECTRAS", pad.toFloat(), footerCy - (fmBrand.ascent + fmBrand.descent) * 0.5f, brandPaint)

    val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(190, 204, 222)
        textSize = (footerH * 0.25f).coerceIn(10.5f, 46f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    val fmCap = capPaint.fontMetrics
    val capRight = (outW - pad).toFloat()
    canvas.drawText(rightCaption, capRight, footerCy - (fmCap.ascent + fmCap.descent) * 0.5f, capPaint)
    val dotR = (footerH * 0.12f).coerceIn(5f, 18f)
    val dotAnchor = capRight - capPaint.measureText(rightCaption) - dotR * 1.4f
    if (targetedColor.hasEffect && dotAnchor > pad + brandPaint.measureText("SPECTRAS") + dotR * 4f) {
        drawTransformationDots(canvas, targetedColor, dotAnchor, footerCy, dotR, lightBackground = false)
    }

    return out
}

internal fun buildExportStyleBitmap(
    context: Context,
    original: Bitmap,
    graded: Bitmap,
    style: ExportLayoutStyle,
    config: PhotoEditConfig,
    activePresetName: String?,
    metaCaption: String
): Bitmap {
    val beforeLabel = context.getString(R.string.export_badge_before)
    val afterLabel = context.getString(R.string.export_badge_after)
    val rightLabel = buildExportRightLabel(context, config, activePresetName, metaCaption)
    return when (style) {
        ExportLayoutStyle.ORIGINAL -> graded
        ExportLayoutStyle.FILM_FRAME -> applyGalleryFilmFrame(
            source = graded,
            metaRight = metaCaption,
            lookLabel = if (config.targetedColor.hasEffect) rightLabel else activePresetName,
            targetedColor = config.targetedColor
        )
        ExportLayoutStyle.BEFORE_AFTER -> applyBeforeAfterSplitCard(
            original = original,
            graded = graded,
            beforeLabel = beforeLabel,
            afterLabel = afterLabel,
            rightCaption = rightLabel,
            targetedColor = config.targetedColor
        )
        ExportLayoutStyle.SIDE_BY_SIDE -> applyBeforeAfterCollageCard(
            original = original,
            graded = graded,
            beforeLabel = beforeLabel,
            afterLabel = afterLabel,
            rightCaption = rightLabel,
            targetedColor = config.targetedColor
        )
        ExportLayoutStyle.QR_RECIPE_CARD -> PresetQrRecipeEngine.renderQrRecipeCardBitmap(
            context = context,
            gradedPhoto = graded,
            preset = CameraPreset(
                name = activePresetName ?: "SpectraS",
                kelvin = config.kelvin,
                tint = config.tint,
                contrast = config.contrast,
                saturation = config.saturation,
                channelSwap = config.channelSwap,
                colorBands = config.colorBands,
                lookGrade = config.lookGrade,
                targetedColor = config.targetedColor
            ),
            metaCaption = metaCaption
        )
    }
}

internal fun computePhotoSpotWb(bitmap: Bitmap, cx: Int, cy: Int): Pair<Float, Float> {
    var sumR = 0.0
    var sumG = 0.0
    var sumB = 0.0
    var count = 0
    val radius = 10
    val x0 = (cx - radius).coerceIn(0, bitmap.width - 1)
    val x1 = (cx + radius).coerceIn(0, bitmap.width - 1)
    val y0 = (cy - radius).coerceIn(0, bitmap.height - 1)
    val y1 = (cy + radius).coerceIn(0, bitmap.height - 1)
    for (y in y0..y1) {
        for (x in x0..x1) {
            val c = bitmap[x, y]
            sumR += AndroidColor.red(c)
            sumG += AndroidColor.green(c)
            sumB += AndroidColor.blue(c)
            count++
        }
    }
    if (count == 0) return 5500f to 0f
    val mr = (sumR / count).toFloat().coerceAtLeast(8f)
    val mg = (sumG / count).toFloat().coerceAtLeast(8f)
    val mb = (sumB / count).toFloat().coerceAtLeast(8f)

    // Solve temp such that mr*(1 + 0.42*temp) ~= mb*(1 - 0.42*temp)
    val temp = (((mb - mr) / (mr + mb).coerceAtLeast(1f)) / 0.42f).coerceIn(-0.85f, 0.95f)
    val kelvin = (5500f + temp * 4500f).coerceIn(1500f, 10000f)

    val rbAvg = (mr * (1f + temp * 0.42f) + mb * (1f - temp * 0.42f)) * 0.5f
    val tintRatio = ((mg - rbAvg) / (mg + rbAvg).coerceAtLeast(1f)) / 0.30f
    val tint = (tintRatio * 100f).coerceIn(-100f, 100f)
    return kelvin to tint
}

internal fun computePhotoAutoWb(bitmap: Bitmap): Pair<Float, Float> {
    var sumR = 0.0
    var sumG = 0.0
    var sumB = 0.0
    var count = 0
    val stepX = maxOf(1, bitmap.width / 32)
    val stepY = maxOf(1, bitmap.height / 32)
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val c = bitmap[x, y]
            val r = AndroidColor.red(c)
            val g = AndroidColor.green(c)
            val b = AndroidColor.blue(c)
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            if (luma in 35f..235f) {
                sumR += r
                sumG += g
                sumB += b
                count++
            }
            x += stepX
        }
        y += stepY
    }
    if (count == 0) return 5500f to 0f
    val mr = (sumR / count).toFloat().coerceAtLeast(8f)
    val mg = (sumG / count).toFloat().coerceAtLeast(8f)
    val mb = (sumB / count).toFloat().coerceAtLeast(8f)
    val temp = ((((mb - mr) / (mr + mb).coerceAtLeast(1f)) / 0.42f) * 0.72f).coerceIn(-0.65f, 0.65f)
    val kelvin = (5500f + temp * 4500f).coerceIn(2200f, 9200f)
    val rbAvg = (mr * (1f + temp * 0.42f) + mb * (1f - temp * 0.42f)) * 0.5f
    val tint = ((((mg - rbAvg) / (mg + rbAvg).coerceAtLeast(1f)) / 0.30f) * 70f).coerceIn(-60f, 60f)
    return kelvin to tint
}

internal fun computePhotoAutoContrast(bitmap: Bitmap): Float {
    val hist = IntArray(256)
    var total = 0
    val stepX = maxOf(1, bitmap.width / 36)
    val stepY = maxOf(1, bitmap.height / 36)
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val c = bitmap[x, y]
            val luma = (0.299f * AndroidColor.red(c) + 0.587f * AndroidColor.green(c) + 0.114f * AndroidColor.blue(c)).roundToInt()
            hist[luma.coerceIn(0, 255)]++
            total++
            x += stepX
        }
        y += stepY
    }
    if (total == 0) return 1.0f
    val lowCut = (total * 0.008f).roundToInt()
    val highCut = (total * 0.992f).roundToInt()
    var acc = 0
    var pLow = 0
    var pHigh = 255
    for (i in 0 until 256) {
        acc += hist[i]
        if (acc >= lowCut && pLow == 0) pLow = i
        if (acc >= highCut) {
            pHigh = i
            break
        }
    }
    val span = (pHigh - pLow).coerceAtLeast(20)
    return when {
        span < 110 -> 1.24f
        span < 150 -> 1.15f
        span < 185 -> 1.08f
        span > 230 -> 0.95f
        else -> 1.02f
    }
}

