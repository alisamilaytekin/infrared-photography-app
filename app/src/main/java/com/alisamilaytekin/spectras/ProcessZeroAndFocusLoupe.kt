package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.TonemapCurve
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Process Zero — Halide-inspired natural sensor ISP bypass & filmic highlight rolloff.
 *
 * Pure JVM math helpers live here so unit tests run without Android runtime dependencies.
 * When disabled (the default), the existing Camera2 pipeline is untouched.
 */
object ProcessZeroEngine {
    // CameraMetadata / CaptureRequest integer constants kept explicit for pure JVM testability
    const val EDGE_OFF = 0               // CaptureRequest.EDGE_MODE_OFF
    const val EDGE_FAST = 1              // CaptureRequest.EDGE_MODE_FAST
    const val EDGE_ZSL = 3               // CaptureRequest.EDGE_MODE_ZERO_SHUTTER_LAG

    const val NR_OFF = 0                 // CaptureRequest.NOISE_REDUCTION_MODE_OFF
    const val NR_FAST = 1                // CaptureRequest.NOISE_REDUCTION_MODE_FAST
    const val NR_MINIMAL = 3             // CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL

    /**
     * Picks the least intrusive hardware edge-sharpening mode supported by the sensor.
     * Prefers OFF (zero artificial haloing), falling back to ZSL or FAST.
     */
    fun resolveEdgeMode(availableEdgeModes: IntArray): Int {
        if (availableEdgeModes.contains(EDGE_OFF)) return EDGE_OFF
        if (availableEdgeModes.contains(EDGE_ZSL)) return EDGE_ZSL
        return EDGE_FAST
    }

    /**
     * Picks the least intrusive hardware noise-reduction mode that still suppresses ugly
     * chroma (color) noise while preserving natural micro-texture & fine luminance grain:
     * Prefers MINIMAL, then FAST (avoids NR_OFF which leaves heavy magenta/green color speckles
     * in indoor/low-light shots, and avoids HIGH_QUALITY which creates watercolor smoothing).
     */
    fun resolveNoiseReductionMode(availableNrModes: IntArray): Int {
        if (availableNrModes.contains(NR_MINIMAL)) return NR_MINIMAL
        if (availableNrModes.contains(NR_FAST)) return NR_FAST
        if (availableNrModes.contains(NR_OFF)) return NR_OFF
        return NR_FAST
    }

    /**
     * Universal Process Zero Filmic Develop profile — applied identically across all Android
     * devices (Samsung, Xiaomi, Pixel, MediaTek, including non-RAW & LEGACY phones) via
     * SpectraS's triple GPU (AGSL/GLES2) + CPU color pipeline when P0 is active and no
     * explicit preset look is overriding it.
     */
    internal val FILMIC_DEVELOP_LOOK: LookGradeParams = LookGradeParams(
        contrast = 0.08f,
        highlights = -0.14f,
        shadows = -0.05f,
        blacks = -0.04f,
        vibrance = 0.08f,
        clarity = 0.09f,
        grain = 0.04f
    )

    /**
     * Resolves the active [LookGradeParams] for live preview and still/video capture.
     * - When Process Zero is off, returns [userLookGrade] untouched.
     * - When Process Zero is on and the user hasn't picked a custom look/preset, returns
     *   [FILMIC_DEVELOP_LOOK] for consistent, filmic dynamic range on every phone.
     * - When the user has an active preset/look, keeps [userLookGrade] so presets never double-stack.
     */
    internal fun resolveEffectiveLookGrade(
        userLookGrade: LookGradeParams,
        processZeroEnabled: Boolean
    ): LookGradeParams {
        if (!processZeroEnabled) return userLookGrade
        if (userLookGrade.isActive) return userLookGrade
        return FILMIC_DEVELOP_LOOK
    }

    /**
     * Builds a pure, monotonic natural filmic tone-mapping curve for Process Zero:
     * - Linear-to-sRGB base transfer (faithful shadow detail, zero artificial crushed blacks)
     * - Soft highlight shoulder rolloff above 0.62 perceptual luminance
     * - Normalized strictly to (0, 0) -> (1, 1) with monotonically increasing x and y.
     */
    fun buildProcessZeroCurvePoints(pointCount: Int): FloatArray {
        val count = pointCount.coerceIn(2, 64)
        val pts = FloatArray(count * 2)

        // Precompute shoulder normalization so f(1.0) == 1.0 cleanly
        fun filmicRolloff(srgbY: Float): Float {
            val shoulderStart = 0.64f
            if (srgbY <= shoulderStart) return srgbY
            val excess = (srgbY - shoulderStart) / (1f - shoulderStart)
            // Smooth rational filmic knee: y_k(e) = e / (1 + k * e), normalized so y_k(1) = 1
            val k = 0.42f
            val compressed = (excess / (1f + k * excess)) * (1f + k)
            return (shoulderStart + compressed * (1f - shoulderStart)).coerceIn(0f, 1f)
        }

        fun linearToSrgbLocal(linear: Float): Float {
            val v = linear.coerceIn(0f, 1f)
            return if (v <= 0.0031308f) {
                (12.92f * v).coerceIn(0f, 1f)
            } else {
                (1.055f * v.toDouble().pow(1.0 / 2.4).toFloat() - 0.055f).coerceIn(0f, 1f)
            }
        }

        var prevX = 0f
        var prevY = 0f
        val minStep = 1e-5f
        for (i in 0 until count) {
            val x = when (i) {
                0 -> 0f
                count - 1 -> 1f
                else -> {
                    val t = i.toDouble() / (count - 1).toDouble()
                    val upperBound = (1f - minStep * (count - 1 - i)).coerceAtLeast(prevX + minStep)
                    t.pow(2.2).toFloat().coerceIn(prevX + minStep, upperBound)
                }
            }
            val y = when (i) {
                0 -> 0f
                count - 1 -> 1f
                else -> {
                    val base = linearToSrgbLocal(x)
                    val rolled = filmicRolloff(base)
                    maxOf(rolled, prevY).coerceIn(0f, 1f)
                }
            }
            pts[i * 2] = x
            pts[i * 2 + 1] = y
            prevX = x
            prevY = y
        }
        return pts
    }

    /**
     * Wraps [buildProcessZeroCurvePoints] in an Android Camera2 [TonemapCurve].
     */
    fun buildProcessZeroTonemapCurve(maxCurvePoints: Int): TonemapCurve {
        val count = minOf(64, maxCurvePoints).coerceIn(2, 64)
        val mono = buildProcessZeroCurvePoints(count)
        return TonemapCurve(mono, mono, mono)
    }

    /**
     * Applies Process Zero ISP bypass keys safely to a Camera2 [CaptureRequest.Builder].
     *
     * Key design notes from real-device Android ISP testing:
     * - Disables artificial edge oversharpening (EDGE_MODE_OFF).
     * - Uses MINIMAL/FAST noise reduction so chroma speckles are cleaned without watercolor smoothing.
     * - Disables vendor AI scene/extended-scene/effect post-processing.
     * - Keeps TONEMAP_MODE_FAST (instead of overriding with a raw CONTRAST_CURVE) so the ISP
     *   retains calibrated black pedestal and full 0..255 white dynamic range without washed-out
     *   low-contrast haze, while skipping heavy local-HDR haloing.
     */
    fun applyCamera2Overrides(
        builder: CaptureRequest.Builder,
        availableEdgeModes: IntArray,
        availableNrModes: IntArray,
        availableHotPixelModes: IntArray,
        availableSceneModes: IntArray,
        supportedTonemapModes: IntArray,
        maxTonemapCurvePoints: Int,
        allowCustomTonemapCurve: Boolean
    ) {
        try {
            builder.set(CaptureRequest.EDGE_MODE, resolveEdgeMode(availableEdgeModes))
        } catch (_: Exception) {
        }
        try {
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE, resolveNoiseReductionMode(availableNrModes))
        } catch (_: Exception) {
        }
        try {
            if (availableHotPixelModes.contains(CaptureRequest.HOT_PIXEL_MODE_FAST)) {
                builder.set(CaptureRequest.HOT_PIXEL_MODE, CaptureRequest.HOT_PIXEL_MODE_FAST)
            }
        } catch (_: Exception) {
        }
        try {
            if (availableSceneModes.contains(CaptureRequest.CONTROL_SCENE_MODE_DISABLED)) {
                builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_DISABLED)
            }
        } catch (_: Exception) {
        }
        try {
            builder.set(CaptureRequest.CONTROL_EFFECT_MODE, CaptureRequest.CONTROL_EFFECT_MODE_OFF)
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                builder.set(
                    CaptureRequest.CONTROL_EXTENDED_SCENE_MODE,
                    CaptureRequest.CONTROL_EXTENDED_SCENE_MODE_DISABLED
                )
            } catch (_: Exception) {
            }
        }
        if (allowCustomTonemapCurve &&
            supportedTonemapModes.contains(CaptureRequest.TONEMAP_MODE_FAST)
        ) {
            try {
                builder.set(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_FAST)
            } catch (_: Exception) {
            }
        }
    }
}

/**
 * Pure JVM geometry and edge-sharpness math for the optical Focus Loupe.
 */
object FocusLoupeMath {
    data class LoupeCropBounds(
        val left: Int,
        val top: Int,
        val size: Int
    )

    /**
     * Computes a square crop rectangle inside [srcWidth] x [srcHeight] centered around
     * normalized coordinates ([targetNormX], [targetNormY]) for the requested [zoomFactor] (e.g. 2x / 4x).
     */
    fun computeLoupeCropRect(
        srcWidth: Int,
        srcHeight: Int,
        targetNormX: Float,
        targetNormY: Float,
        zoomFactor: Float
    ): LoupeCropBounds {
        val w = srcWidth.coerceAtLeast(1)
        val h = srcHeight.coerceAtLeast(1)
        val z = zoomFactor.coerceIn(1.5f, 8f)
        val minDim = min(w, h)
        val cropSize = (minDim / z).roundToInt().coerceIn(8.coerceAtMost(minDim), minDim)
        val cx = (targetNormX.coerceIn(0f, 1f) * w).roundToInt()
        val cy = (targetNormY.coerceIn(0f, 1f) * h).roundToInt()
        val left = (cx - cropSize / 2).coerceIn(0, (w - cropSize).coerceAtLeast(0))
        val top = (cy - cropSize / 2).coerceIn(0, (h - cropSize).coerceAtLeast(0))
        return LoupeCropBounds(left = left, top = top, size = cropSize)
    }

    /**
     * Computes a 0..100 optical focus sharpness score from a Rec.709 luminance grid using
     * mean 2D gradient magnitude (Tenengrad-inspired edge energy).
     */
    fun computeFocusSharpnessScore(
        lumaSamples: FloatArray,
        width: Int,
        height: Int
    ): Float {
        if (width < 3 || height < 3 || lumaSamples.size < width * height) return 0f
        var accum = 0.0
        var count = 0
        for (y in 1 until height - 1) {
            val row = y * width
            val prevRow = (y - 1) * width
            val nextRow = (y + 1) * width
            for (x in 1 until width - 1) {
                val gx = lumaSamples[row + x + 1] - lumaSamples[row + x - 1]
                val gy = lumaSamples[nextRow + x] - lumaSamples[prevRow + x]
                val lap = abs(
                    4f * lumaSamples[row + x] -
                        lumaSamples[row + x - 1] -
                        lumaSamples[row + x + 1] -
                        lumaSamples[prevRow + x] -
                        lumaSamples[nextRow + x]
                )
                val edge = abs(gx) + abs(gy) + 0.65f * lap
                accum += edge
                count++
            }
        }
        if (count == 0) return 0f
        val meanEnergy = (accum / count.toDouble()).toFloat()
        // Calibrated perceptual curve: maps typical camera preview textures smoothly into 0..100
        return (meanEnergy * 260f).coerceIn(0f, 100f)
    }

    /**
     * Crops the target focus patch from [srcBitmap] and computes its live Rec.709 sharpness score.
     * Caller owns the returned Bitmap (distinct copy from [srcBitmap]).
     */
    fun extractLoupeSample(
        srcBitmap: Bitmap,
        targetNormX: Float,
        targetNormY: Float,
        zoomFactor: Float
    ): Pair<Bitmap, Float>? {
        if (srcBitmap.width < 16 || srcBitmap.height < 16) return null
        val bounds = computeLoupeCropRect(
            srcWidth = srcBitmap.width,
            srcHeight = srcBitmap.height,
            targetNormX = targetNormX,
            targetNormY = targetNormY,
            zoomFactor = zoomFactor
        )
        if (bounds.size < 4) return null
        val cropped = try {
            Bitmap.createBitmap(srcBitmap, bounds.left, bounds.top, bounds.size, bounds.size)
        } catch (_: Exception) {
            return null
        }

        // Subsample 32x32 Rec.709 luminance for fast sharpness telemetry
        val grid = 32
        val luma = FloatArray(grid * grid)
        val cw = cropped.width
        val ch = cropped.height
        val stepX = (cw.toFloat() / grid).coerceAtLeast(1f)
        val stepY = (ch.toFloat() / grid).coerceAtLeast(1f)
        for (gy in 0 until grid) {
            val py = (gy * stepY).toInt().coerceIn(0, ch - 1)
            for (gx in 0 until grid) {
                val px = (gx * stepX).toInt().coerceIn(0, cw - 1)
                val c = cropped.getPixel(px, py)
                val r = AndroidColor.red(c) / 255f
                val g = AndroidColor.green(c) / 255f
                val b = AndroidColor.blue(c) / 255f
                luma[gy * grid + gx] = 0.2126f * r + 0.7152f * g + 0.0722f * b
            }
        }
        val score = computeFocusSharpnessScore(luma, grid, grid)
        return cropped to score
    }
}

/**
 * Optical Focus Loupe overlay drawn inside the viewfinder BoxWithConstraints:
 * 1) Draggable target reticle showing the exact focus-sampling zone.
 * 2) Floating 2x/4x optical magnifier lens with crosshair, magnification toggle,
 *    and live sharpness meter bar.
 */
@Composable
internal fun BoxScope.FocusLoupeOverlay(
    visible: Boolean,
    loupeBitmap: ImageBitmap?,
    targetNorm: Offset,
    zoomFactor: Float,
    sharpnessScore: Float,
    focusBadge: String,
    viewfinderWidth: Dp,
    viewfinderHeight: Dp,
    onTargetNormChange: (Offset) -> Unit,
    onToggleZoom: () -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    val vfWidthPx = with(density) { viewfinderWidth.toPx() }.coerceAtLeast(1f)
    val vfHeightPx = with(density) { viewfinderHeight.toPx() }.coerceAtLeast(1f)
    val latestTarget by rememberUpdatedState(targetNorm)
    val latestOnTargetChange by rememberUpdatedState(onTargetNormChange)

    val isPeakSharp = sharpnessScore >= 42f
    val accentColor = if (isPeakSharp) Color(0xFF34D399) else LiquidGlassTokens.AccentCrystal

    // 1) Draggable target reticle on the viewfinder
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(130)),
        exit = fadeOut(tween(130)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val reticleSizeDp = 46.dp
            val reticleHalfPx = with(density) { (reticleSizeDp / 2).toPx() }
            val rx = (targetNorm.x.coerceIn(0.08f, 0.92f) * vfWidthPx - reticleHalfPx).roundToInt()
            val ry = (targetNorm.y.coerceIn(0.08f, 0.92f) * vfHeightPx - reticleHalfPx).roundToInt()

            Box(
                modifier = Modifier
                    .offset { IntOffset(rx, ry) }
                    .size(reticleSizeDp)
                    .pointerInput(vfWidthPx, vfHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val nx = (latestTarget.x + dragAmount.x / vfWidthPx).coerceIn(0.08f, 0.92f)
                            val ny = (latestTarget.y + dragAmount.y / vfHeightPx).coerceIn(0.08f, 0.92f)
                            latestOnTargetChange(Offset(nx, ny))
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val corner = w * 0.26f
                    val stroke = 1.8.dp.toPx()
                    val pad = 4.dp.toPx()
                    // Corner brackets
                    drawLine(accentColor, Offset(pad, pad), Offset(pad + corner, pad), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(pad, pad), Offset(pad, pad + corner), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(w - pad, pad), Offset(w - pad - corner, pad), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(w - pad, pad), Offset(w - pad, pad + corner), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(pad, h - pad), Offset(pad + corner, h - pad), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(pad, h - pad), Offset(pad, h - pad - corner), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(w - pad, h - pad), Offset(w - pad - corner, h - pad), stroke, StrokeCap.Round)
                    drawLine(accentColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - corner), stroke, StrokeCap.Round)
                    // Center precision dot
                    drawCircle(
                        color = accentColor.copy(alpha = 0.9f),
                        radius = 2.2.dp.toPx(),
                        center = Offset(w / 2f, h / 2f)
                    )
                }
            }
        }
    }

    // 2) Floating optical magnifier window (top-start, below telemetry bar so it never collides with histogram or thumb controls)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.88f, animationSpec = tween(140)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.90f, animationSpec = tween(140)),
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 10.dp, top = 46.dp)
    ) {
        val loupeShape = RoundedCornerShape(20.dp)
        Box(
            modifier = Modifier
                .size(134.dp)
                .shadow(12.dp, loupeShape)
                .liquidGlassPanel(
                    cornerRadius = 20.dp,
                    tintColor = Color(0xFF090D16),
                    tintAlpha = 0.88f,
                    elevated = true,
                    shape = loupeShape
                )
                .border(1.2.dp, accentColor.copy(alpha = 0.65f), loupeShape)
                .clickable { onToggleZoom() }
        ) {
            if (loupeBitmap != null) {
                Image(
                    bitmap = loupeBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(loupeShape)
                )
            }

            // Optical reticle crosshair inside the loupe
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val gap = 7.dp.toPx()
                val arm = 16.dp.toPx()
                val stroke = 1.dp.toPx()
                val guide = accentColor.copy(alpha = 0.72f)
                drawLine(guide, Offset(cx - arm, cy), Offset(cx - gap, cy), stroke)
                drawLine(guide, Offset(cx + gap, cy), Offset(cx + arm, cy), stroke)
                drawLine(guide, Offset(cx, cy - arm), Offset(cx, cy - gap), stroke)
                drawLine(guide, Offset(cx, cy + gap), Offset(cx, cy + arm), stroke)
                drawCircle(
                    color = accentColor.copy(alpha = 0.35f),
                    radius = gap,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke)
                )
            }

            // Top bar inside loupe: magnification badge (2x / 4x) + close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .liquidGlassPanel(
                            cornerRadius = 50.dp,
                            tintColor = Color(0xFF0A0E16),
                            tintAlpha = 0.56f,
                            elevated = true
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${zoomFactor.roundToInt()}×",
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                LiquidGlassIconButton(
                    onClick = onClose,
                    size = 24.dp,
                    contentDescription = stringResource(R.string.cd_close)
                ) {
                    LrCloseXIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(10.dp))
                }
            }

            // Bottom focus sharpness meter + focus distance badge
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color(0xBB070A10))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = focusBadge,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "${sharpnessScore.roundToInt()}%",
                        color = accentColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = (sharpnessScore / 100f).coerceIn(0.04f, 1f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accentColor)
                    )
                }
            }
        }
    }
}
