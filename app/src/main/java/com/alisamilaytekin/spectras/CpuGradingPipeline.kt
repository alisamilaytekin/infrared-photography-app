@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.*
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.params.StreamConfigurationMap
import android.hardware.camera2.params.TonemapCurve
import android.media.ExifInterface
import android.media.ImageReader
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.util.Range
import android.util.Rational
import android.util.Size
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal val DEFAULT_SRGB_CCM = floatArrayOf(
    1.65f, -0.50f, -0.15f,
    -0.20f, 1.45f, -0.25f,
    -0.05f, -0.55f, 1.60f
)

internal fun kelvinToRawTriple(kVal: Float, tVal: Float): Triple<Float, Float, Float> {
    val kRatio = ((kVal - 1000f) / (10000f - 1000f)).coerceIn(0f, 1f)
    val r = (4.0f - (kRatio * 3.0f)).coerceIn(1.0f, 4.0f)
    val b = (1.0f + (kRatio * 3.0f)).coerceIn(1.0f, 4.0f)
    val tRatio = (tVal / 100f).coerceIn(-1f, 1f)
    // Allow g down to 0.5 before normalization so negative Tint (-100..-34) takes effect cleanly
    val g = (1.5f + tRatio * 1.5f).coerceIn(0.5f, 4.0f)
    return Triple(r, g, b)
}

/**
 * Normalizes RGGB gains so the weakest channel is 1.0f.
 * This preserves exact R:G:B color balance while eliminating unnecessary digital overexposure
 * and highlight clipping that previously washed out contrast and saturation in Manual mode.
 */
internal fun kelvinToGains(kVal: Float, tVal: Float): RggbChannelVector {
    val (rRaw, gRaw, bRaw) = kelvinToRawTriple(kVal, tVal)
    val minChannel = minOf(rRaw, gRaw, bRaw).coerceAtLeast(0.01f)
    val r = (rRaw / minChannel).coerceAtLeast(1.0f)
    val g = (gRaw / minChannel).coerceAtLeast(1.0f)
    val b = (bRaw / minChannel).coerceAtLeast(1.0f)
    return RggbChannelVector(r, g, g, b)
}

internal fun gainsToKelvinTint(gains: RggbChannelVector): Pair<Float, Float> {
    val r = gains.red.coerceAtLeast(0.01f)
    val g = ((gains.greenEven + gains.greenOdd) * 0.5f).coerceAtLeast(0.01f)
    val b = gains.blue.coerceAtLeast(0.01f)
    val scale = 5.0f / (r + b).coerceAtLeast(0.01f)
    val rScaled = r * scale
    val bScaled = b * scale
    val gScaled = g * scale

    val kRatioR = (4.0f - rScaled) / 3.0f
    val kRatioB = (bScaled - 1.0f) / 3.0f
    val kRatio = ((kRatioR + kRatioB) * 0.5f).coerceIn(0.0f, 1.0f)
    val kelvin = 1000f + kRatio * 9000f
    val tint = (100f * (gScaled - 1.5f) / 1.5f).coerceIn(-100f, 100f)
    return Pair(kelvin, tint)
}

/**
 * Derives Kelvin and Tint from a 25x25 spot sample on the live preview (closed-loop inverse model).
 */
internal fun calculateSpotWhiteBalance(
    bitmap: Bitmap,
    x: Int,
    y: Int,
    currentGains: RggbChannelVector
): Pair<Float, Float> {
    val sampleSize = 25.coerceAtMost(minOf(bitmap.width, bitmap.height))
    if (sampleSize <= 0) return Pair(5500f, 0f)
    val startX = (x - sampleSize / 2).coerceIn(0, (bitmap.width - sampleSize).coerceAtLeast(0))
    val startY = (y - sampleSize / 2).coerceIn(0, (bitmap.height - sampleSize).coerceAtLeast(0))

    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0

    for (i in 0 until sampleSize) {
        for (j in 0 until sampleSize) {
            val pixel = bitmap[startX + i, startY + j]
            rSum += AndroidColor.red(pixel)
            gSum += AndroidColor.green(pixel)
            bSum += AndroidColor.blue(pixel)
        }
    }

    val count = (sampleSize * sampleSize).toDouble()
    val rAvg = (rSum / count).coerceAtLeast(1.0).toFloat()
    val gAvg = (gSum / count).coerceAtLeast(1.0).toFloat()
    val bAvg = (bSum / count).coerceAtLeast(1.0).toFloat()

    return inverseRgbToKelvinTint(rAvg, gAvg, bAvg, currentGains)
}

internal fun inverseRgbToKelvinTint(
    rAvg: Float,
    gAvg: Float,
    bAvg: Float,
    currentGains: RggbChannelVector
): Pair<Float, Float> {
    val rGain = currentGains.red.coerceAtLeast(0.01f)
    val gGain = ((currentGains.greenEven + currentGains.greenOdd) * 0.5f).coerceAtLeast(0.01f)
    val bGain = currentGains.blue.coerceAtLeast(0.01f)

    val rS = rAvg.coerceAtLeast(1f)
    val gS = gAvg.coerceAtLeast(1f)
    val bS = bAvg.coerceAtLeast(1f)

    // 2.5% neutral deadband in sRGB: keeps repeated taps on an already-balanced white wall rock-steady
    val maxC = maxOf(rS, maxOf(gS, bS))
    val minC = minOf(rS, minOf(gS, bS)).coerceAtLeast(1f)
    if (maxC / minC < 1.025f) {
        return gainsToKelvinTint(currentGains)
    }

    val rRawInverse = rGain / rS
    val bRawInverse = bGain / bS
    val gRawInverse = gGain / gS

    val scaleFactor = 5.0f / (rRawInverse + bRawInverse).coerceAtLeast(1e-6f)
    val rTarget = rRawInverse * scaleFactor
    val bTarget = bRawInverse * scaleFactor
    val gTarget = gRawInverse * scaleFactor

    val kRatioR = (4.0f - rTarget) / 3.0f
    val kRatioB = (bTarget - 1.0f) / 3.0f
    val kRatio = ((kRatioR + kRatioB) / 2.0f).coerceIn(0.0f, 1.0f)
    val kelvin = 1000f + kRatio * 9000f
    val tint = (100f * (gTarget - 1.5f) / 1.5f).coerceIn(-100f, 100f)

    return Pair(kelvin, tint)
}

/**
 * Builds a 3x3 hardware ColorSpaceTransform with luminance-preserving saturation.
 * Uses the camera sensor's native matrix (or default sRGB matrix) without synthetic distortion.
 */
internal fun buildColorTransform(
    baseTransform: ColorSpaceTransform?,
    saturation: Float
): ColorSpaceTransform {
    val base = FloatArray(9)
    var validBase = false
    if (baseTransform != null) {
        try {
            val elements = Array(9) { Rational(0, 1) }
            baseTransform.copyElements(elements, 0)
            for (i in 0 until 9) {
                val rat = elements[i]
                if (rat.denominator == 0) {
                    validBase = false
                    break
                }
                val v = rat.toFloat()
                if (!v.isFinite()) {
                    validBase = false
                    break
                }
                base[i] = v
                validBase = true
            }
            if (validBase && (abs(base[0]) < 0.1f || abs(base[4]) < 0.1f || abs(base[8]) < 0.1f)) {
                validBase = false
            }
        } catch (_: Exception) {
            validBase = false
        }
    }
    if (!validBase) {
        DEFAULT_SRGB_CCM.copyInto(base)
    }

    val s = saturation.coerceIn(0.0f, 2.5f)
    val lr = 0.299f
    val lg = 0.587f
    val lb = 0.114f
    val satMat = floatArrayOf(
        (1f - s) * lr + s, (1f - s) * lg,     (1f - s) * lb,
        (1f - s) * lr,     (1f - s) * lg + s, (1f - s) * lb,
        (1f - s) * lr,     (1f - s) * lg,     (1f - s) * lb + s
    )

    val outRationals = Array(9) { idx ->
        val row = idx / 3
        val col = idx % 3
        val value =
            satMat[row * 3] * base[col] +
                satMat[row * 3 + 1] * base[3 + col] +
                satMat[row * 3 + 2] * base[6 + col]
        Rational((value * 1000f).roundToInt().coerceIn(-10000, 10000), 1000)
    }
    return ColorSpaceTransform(outRationals)
}

/**
 * Standard sRGB OETF (linear sensor light [0..1] -> gamma-encoded sRGB [0..1]).
 * Camera2 TONEMAP_CURVE maps linear RGB to gamma-encoded sRGB; applying an S-curve
 * directly to linear x without sRGB gamma collapses midtones (~0.46 -> ~0.18).
 */
internal fun linearToSrgb(x: Float): Float {
    val clamped = x.coerceIn(0f, 1f)
    return if (clamped <= 0.0031308f) {
        (12.92f * clamped).coerceIn(0f, 1f)
    } else {
        (1.055 * clamped.toDouble().pow(1.0 / 2.4) - 0.055).toFloat().coerceIn(0f, 1f)
    }
}

internal fun sampleTonemapChannel(curve: TonemapCurve, channel: Int, x: Float): Float {
    val count = curve.getPointCount(channel)
    if (count < 2) return linearToSrgb(x)
    val clampedX = x.coerceIn(0f, 1f)
    val first = curve.getPoint(channel, 0)
    if (clampedX <= first.x) return first.y.coerceIn(0f, 1f)
    val last = curve.getPoint(channel, count - 1)
    if (clampedX >= last.x) return last.y.coerceIn(0f, 1f)

    var low = 0
    var high = count - 1
    while (high - low > 1) {
        val mid = (low + high) ushr 1
        if (curve.getPoint(channel, mid).x <= clampedX) {
            low = mid
        } else {
            high = mid
        }
    }
    val p0 = curve.getPoint(channel, low)
    val p1 = curve.getPoint(channel, high)
    val dx = (p1.x - p0.x).coerceAtLeast(1e-6f)
    val t = ((clampedX - p0.x) / dx).coerceIn(0f, 1f)
    return (p0.y + (p1.y - p0.y) * t).coerceIn(0f, 1f)
}

internal fun isValidNativeTonemapCurve(curve: TonemapCurve?): Boolean {
    if (curve == null) return false
    return try {
        val countG = curve.getPointCount(TonemapCurve.CHANNEL_GREEN)
        if (countG < 8) return false
        val y0 = sampleTonemapChannel(curve, TonemapCurve.CHANNEL_GREEN, 0.0f)
        val yMid = sampleTonemapChannel(curve, TonemapCurve.CHANNEL_GREEN, 0.18f)
        val yHalf = sampleTonemapChannel(curve, TonemapCurve.CHANNEL_GREEN, 0.50f)
        val y1 = sampleTonemapChannel(curve, TonemapCurve.CHANNEL_GREEN, 1.0f)
        // Confirm real gamma-encoded ISP curve (not a linear dummy)
        y0 <= 0.12f && yMid in 0.30f..0.74f && yHalf in 0.55f..0.96f && y1 >= 0.90f && yHalf >= yMid
    } catch (_: Exception) {
        false
    }
}

/**
 * Generates a perceptually calibrated Camera2 TonemapCurve by layering a midpoint-anchored
 * sRGB S-curve on top of the camera ISP's native gamma curve (or exact sRGB OETF fallback).
 * Guarantees zero sudden brightness drop when moving away from 1.00x contrast.
 */
internal fun buildContrastTonemapCurve(
    contrast: Float,
    maxCurvePoints: Int,
    nativeCurve: TonemapCurve? = null
): TonemapCurve {
    val count = minOf(64, maxCurvePoints).coerceIn(2, 64)
    val c = contrast.coerceIn(0.60f, 1.80f)
    // Smooth, photographic S-curve strength around perceptual 0.50 midpoint:
    // c = 1.00 -> gammaS = 1.00 (exact identity), c > 1.0 -> crisp contrast without darkening midtones
    val gammaS = (1.0 + (c - 1.0) * 0.78).coerceIn(0.55, 1.85)
    val useNative = isValidNativeTonemapCurve(nativeCurve)

    fun buildChannel(channel: Int): FloatArray {
        val pts = FloatArray(count * 2)
        var prevX = 0f
        var prevY = 0f
        val minStep = 1e-5f
        for (i in 0 until count) {
            val x = when (i) {
                0 -> 0f
                count - 1 -> 1f
                else -> {
                    // Perceptually spaced linear x (dense in shadows where sRGB slope is steepest)
                    val t = i.toDouble() / (count - 1).toDouble()
                    val upperBound = (1f - minStep * (count - 1 - i)).coerceAtLeast(prevX + minStep)
                    t.pow(2.2).toFloat().coerceIn(prevX + minStep, upperBound)
                }
            }
            val y = when (i) {
                0 -> 0f
                count - 1 -> 1f
                else -> {
                    val baseY = if (useNative && nativeCurve != null) {
                        sampleTonemapChannel(nativeCurve, channel, x)
                    } else {
                        linearToSrgb(x)
                    }.coerceIn(0f, 1f)

                    val shaped = if (abs(gammaS - 1.0) < 0.002) {
                        baseY
                    } else if (baseY < 0.5f) {
                        0.5f * (baseY / 0.5f).coerceIn(0f, 1f).toDouble().pow(gammaS).toFloat()
                    } else {
                        1.0f - 0.5f * ((1.0f - baseY) / 0.5f).coerceIn(0f, 1f).toDouble().pow(gammaS).toFloat()
                    }
                    maxOf(shaped.coerceIn(0f, 1f), prevY)
                }
            }
            pts[i * 2] = x
            pts[i * 2 + 1] = y
            prevX = x
            prevY = y
        }
        return pts
    }

    return if (useNative) {
        TonemapCurve(
            buildChannel(TonemapCurve.CHANNEL_RED),
            buildChannel(TonemapCurve.CHANNEL_GREEN),
            buildChannel(TonemapCurve.CHANNEL_BLUE)
        )
    } else {
        val mono = buildChannel(TonemapCurve.CHANNEL_GREEN)
        TonemapCurve(mono, mono, mono)
    }
}

data class TargetedColorConfig(
    val targetHue: Float = 0f,
    val targetSat: Float = 0f,
    val targetLum: Float = 0f,
    val deltaHue: Float = 0f,
    val deltaSat: Float = 0f,
    val deltaLum: Float = 0f,
    val hueWidth: Float = 22f,
    val hueFeather: Float = 24f,
    val hueWidthLow: Float = -1f,
    val hueWidthHigh: Float = -1f,
    val hueFeatherLow: Float = -1f,
    val hueFeatherHigh: Float = -1f,
    val satMin: Float = 0.06f,
    val satMax: Float = 1.00f,
    val satFeather: Float = 0.14f,
    val lumMin: Float = 0.04f,
    val lumMax: Float = 0.99f,
    val lumFeather: Float = 0.10f,
    val invertMask: Boolean = false,
    val skinProtect: Boolean = false,
    val uniformity: Float = 0f,
    val perceptualMode: Boolean = false,
    val spatialEnabled: Boolean = false,
    val spatialCenterX: Float = 0.5f,
    val spatialCenterY: Float = 0.5f,
    val spatialRadius: Float = 0.30f,
    val spatialFeather: Float = 0.15f,
    val spatialInvert: Boolean = false,
    val extraSlots: List<TargetedColorConfig> = emptyList(),
    val isActive: Boolean = false,
    val previewColorInt: Int = 0,
    val colorPop: Boolean = false
) {
    val effectiveHueWidthLow: Float
        get() = (if (hueWidthLow >= 0f) hueWidthLow else hueWidth).coerceIn(2f, 90f)

    val effectiveHueWidthHigh: Float
        get() = (if (hueWidthHigh >= 0f) hueWidthHigh else hueWidth).coerceIn(2f, 90f)

    val effectiveHueFeatherLow: Float
        get() = (if (hueFeatherLow >= 0f) hueFeatherLow else hueFeather).coerceIn(1f, 90f)

    val effectiveHueFeatherHigh: Float
        get() = (if (hueFeatherHigh >= 0f) hueFeatherHigh else hueFeather).coerceIn(1f, 90f)

    val hasCustomSatGate: Boolean
        get() = abs(satMin - 0.06f) > 0.01f || abs(satMax - 1.00f) > 0.01f || abs(satFeather - 0.14f) > 0.01f

    val hasCustomLumGate: Boolean
        get() = abs(lumMin - 0.04f) > 0.01f || abs(lumMax - 0.99f) > 0.01f || abs(lumFeather - 0.10f) > 0.01f

    val hasCustomHueTrapezoid: Boolean
        get() = abs(effectiveHueWidthLow - effectiveHueWidthHigh) > 0.5f ||
            abs(effectiveHueFeatherLow - effectiveHueFeatherHigh) > 0.5f ||
            (abs(hueWidth - 14f) > 0.5f && abs(hueWidth - 22f) > 0.5f && abs(hueWidth - 36f) > 0.5f)

    val hasCustomMask: Boolean
        get() = hasCustomHueTrapezoid || hasCustomSatGate || hasCustomLumGate

    val hasProModifiers: Boolean
        get() = invertMask || skinProtect || uniformity > 0.01f || perceptualMode || spatialEnabled || extraSlots.isNotEmpty()

    fun withSymmetricHuePreset(width: Float, feather: Float): TargetedColorConfig = copy(
        hueWidth = width,
        hueFeather = feather,
        hueWidthLow = -1f,
        hueWidthHigh = -1f,
        hueFeatherLow = -1f,
        hueFeatherHigh = -1f
    )

    fun withDefaultMask(): TargetedColorConfig = copy(
        hueWidth = 22f,
        hueFeather = 18f,
        hueWidthLow = -1f,
        hueWidthHigh = -1f,
        hueFeatherLow = -1f,
        hueFeatherHigh = -1f,
        satMin = 0.06f,
        satMax = 1.00f,
        satFeather = 0.14f,
        lumMin = 0.04f,
        lumMax = 0.99f,
        lumFeather = 0.10f
    )

    val hasSingleSlotEffect: Boolean
        get() = isActive && (
            colorPop ||
                deltaHue != 0f ||
                deltaSat != 0f ||
                deltaLum != 0f ||
                uniformity > 0.01f
            )

    val hasEffect: Boolean
        get() = hasSingleSlotEffect || extraSlots.any { it.hasSingleSlotEffect }
}

internal fun getHueName(context: Context, hue: Float): String {
    val h = (hue % 360f + 360f) % 360f
    val resId = when (h) {
        in 0f..15f -> R.string.hue_red
        in 16f..45f -> R.string.hue_orange
        in 46f..70f -> R.string.hue_yellow
        in 71f..150f -> R.string.hue_green
        in 151f..195f -> R.string.hue_cyan
        in 196f..260f -> R.string.hue_blue
        in 261f..315f -> R.string.hue_purple
        in 316f..345f -> R.string.hue_magenta
        else -> R.string.hue_red
    }
    return context.getString(resId)
}

internal fun smoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun rgbToHsl01(r: Float, g: Float, b: Float, out: FloatArray) {
    val cMin = minOf(r, g, b)
    val cMax = maxOf(r, g, b)
    val delta = cMax - cMin
    val l = (cMax + cMin) * 0.5f
    var s = 0f
    var h = 0f
    if (delta > 0.001f) {
        s = if (l < 0.5f) delta / (cMax + cMin) else delta / (2.0f - cMax - cMin)
        h = when {
            r >= cMax -> (g - b) / delta + (if (g < b) 6.0f else 0.0f)
            g >= cMax -> (b - r) / delta + 2.0f
            else -> (r - g) / delta + 4.0f
        } * 60.0f
    }
    out[0] = h
    out[1] = s
    out[2] = l
}

internal fun hue2Rgb01(p: Float, q: Float, tIn: Float): Float {
    var t = tIn
    if (t < 0f) t += 1f
    if (t > 1f) t -= 1f
    return when {
        t < 0.1666667f -> p + (q - p) * 6.0f * t
        t < 0.5f -> q
        t < 0.6666667f -> p + (q - p) * (0.6666667f - t) * 6.0f
        else -> p
    }
}

internal fun hslToRgb01(hDeg: Float, s: Float, l: Float, out: FloatArray) {
    if (s <= 0.001f) {
        out[0] = l
        out[1] = l
        out[2] = l
        return
    }
    val h = hDeg / 360.0f
    val q = if (l < 0.5f) l * (1.0f + s) else l + s - l * s
    val p = 2.0f * l - q
    out[0] = hue2Rgb01(p, q, h + 0.3333333f)
    out[1] = hue2Rgb01(p, q, h)
    out[2] = hue2Rgb01(p, q, h - 0.3333333f)
}

/**
 * Unified Pro Color-Grading Engine (CPU bit-exact mirror of AGSL GPU Shader):
 * Edge-Guarded Unsharp Mask + WB/Soft-Shoulder Exposure + Photographic Tone Zones +
 * Skin-Safe Smart Vibrance + Lightroom 3-Way Split Toning + R↔B Channel Swap +
 * Bell-Curve 12-Band HSL + Point Pipette + True B&W Channel Mixer.
 */
internal fun gradeArgbBuffer(
    pixels: IntArray,
    w: Int,
    h: Int,
    config: TargetedColorConfig = TargetedColorConfig(),
    colorBands: ColorBandsConfig = ColorBandsConfig(),
    channelSwap: Boolean = false,
    lookGrade: LookGradeParams = LookGradeParams(),
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0
): IntArray {
    if (pixels.isEmpty() || w <= 0 || h <= 0) return pixels
    val out = pixels.copyOf()
    val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config, maskPreviewSlotIndex) else config
    val hasPoint = config.hasEffect || (activeMaskSlot.isActive && maskPreview)
    val hasBandMod = colorBands.hasBandModification
    val hasZones = colorBands.colorZones.isModified
    val hasBands = hasBandMod || hasZones
    val hasLook = lookGrade.isActive
    val doLut = activeLut != null && lutIntensity > 0.004f
    if (!hasLook && !channelSwap && !hasPoint && !hasBands && !doLut) {
        return out
    }
    gradeArgbStrips(
        w = w,
        h = h,
        config = config,
        colorBands = colorBands,
        channelSwap = channelSwap,
        lookGrade = lookGrade,
        activeLut = activeLut,
        lutIntensity = lutIntensity,
        maskPreview = maskPreview,
        maskPreviewSlotIndex = maskPreviewSlotIndex,
        halationField = null,
        readStrip = { dst, startY, rowCount ->
            System.arraycopy(pixels, startY * w, dst, 0, rowCount * w)
        },
        writeStrip = { src, startY, rowCount ->
            System.arraycopy(src, 0, out, startY * w, rowCount * w)
        }
    )
    return out
}

internal fun applyTargetedHslToBitmap(
    bitmap: Bitmap,
    config: TargetedColorConfig,
    colorBands: ColorBandsConfig = ColorBandsConfig(),
    channelSwap: Boolean = false,
    lookGrade: LookGradeParams = LookGradeParams(),
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    bakeDateStamp: Boolean = false,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0
): Bitmap {
    val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config, maskPreviewSlotIndex) else config
    val hasPoint = config.hasEffect || (activeMaskSlot.isActive && maskPreview)
    val hasBandMod = colorBands.hasBandModification
    val hasZones = colorBands.colorZones.isModified
    val hasBands = hasBandMod || hasZones
    val hasLook = lookGrade.isActive
    val doLut = activeLut != null && lutIntensity > 0.004f
    val doDate = bakeDateStamp && lookGrade.dateStampEnabled
    if (!hasLook && !channelSwap && !hasPoint && !hasBands && !doLut && !doDate) {
        return bitmap
    }
    val work = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
    val w = work.width
    val h = work.height
    if (w <= 0 || h <= 0) return work

    val halationField = if (hasLook && lookGrade.halation > 0.004f) {
        HalationBlurField.fromBitmap(work, lookGrade.halation)
    } else null

    gradeArgbStrips(
        w = w,
        h = h,
        config = config,
        colorBands = colorBands,
        channelSwap = channelSwap,
        lookGrade = lookGrade,
        activeLut = activeLut,
        lutIntensity = lutIntensity,
        maskPreview = maskPreview,
        maskPreviewSlotIndex = maskPreviewSlotIndex,
        halationField = halationField,
        readStrip = { dst, startY, rowCount ->
            work.getPixels(dst, 0, w, 0, startY, w, rowCount)
        },
        writeStrip = { src, startY, rowCount ->
            work.setPixels(src, 0, w, 0, startY, w, rowCount)
        }
    )
    if (doDate) {
        FilmOpticsAndDateStamp.drawRetroQuartzDateStamp(android.graphics.Canvas(work), w, h)
    }
    return work
}

private inline fun gradeArgbStrips(
    w: Int,
    h: Int,
    config: TargetedColorConfig,
    colorBands: ColorBandsConfig,
    channelSwap: Boolean,
    lookGrade: LookGradeParams,
    activeLut: CubeLutData?,
    lutIntensity: Float,
    maskPreview: Boolean,
    maskPreviewSlotIndex: Int,
    halationField: HalationBlurField?,
    readStrip: (dst: IntArray, startY: Int, rowCount: Int) -> Unit,
    writeStrip: (src: IntArray, startY: Int, rowCount: Int) -> Unit
) {
    val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config, maskPreviewSlotIndex) else config
    val hasPoint = config.hasEffect || (activeMaskSlot.isActive && maskPreview)
    val isColorPop = config.colorPop
    val hasBandMod = colorBands.hasBandModification
    val hasZones = colorBands.colorZones.isModified
    val hasBands = hasBandMod || hasZones
    val hasLook = lookGrade.isActive
    val doLut = activeLut != null && lutIntensity > 0.004f

    val doHalation = halationField != null
    val doVignette = hasLook && lookGrade.vignette > 0.004f
    val doGrain = hasLook && lookGrade.grain > 0.004f

    val doSharp = hasLook && lookGrade.sharpness > 0.004f && w >= 3 && h >= 3
    val sharpAmt = lookGrade.sharpness * 1.35f
    val doClarity = hasLook && abs(lookGrade.clarity) > 0.004f && w >= 7 && h >= 7
    val clarityAmt = lookGrade.clarity
    val doDehaze = hasLook && abs(lookGrade.dehaze) > 0.004f
    val dehazeAmt = lookGrade.dehaze
    val curveTables = if (hasLook && lookGrade.toneCurve.isModified) buildCurveLutTables(lookGrade.toneCurve) else null
    val (wbR, wbG, wbB) = if (hasLook) computeLookWbGains(lookGrade.tempShift, lookGrade.tintShift) else Triple(1f, 1f, 1f)
    val expScale = if (hasLook) 2.0f.pow(lookGrade.exposureEv) else 1f
    val mulR = wbR * expScale
    val mulG = wbG * expScale
    val mulB = wbB * expScale
    val doWbExp = hasLook && (abs(mulR - 1f) > 0.003f || abs(mulG - 1f) > 0.003f || abs(mulB - 1f) > 0.003f)
    val doZones = hasLook && (
        abs(lookGrade.shadows) > 0.003f || abs(lookGrade.highlights) > 0.003f ||
            abs(lookGrade.blacks) > 0.003f || abs(lookGrade.whites) > 0.003f ||
            abs(lookGrade.contrast) > 0.004f
        )
    val contrastK = (1.0f + lookGrade.contrast * 0.85f).coerceIn(0.70f, 1.55f)
    val doContrastK = hasLook && abs(lookGrade.contrast) > 0.004f
    val doVibSat = hasLook && (abs(lookGrade.vibrance) > 0.004f || abs(lookGrade.saturation) > 0.004f)
    val hasSplit = hasLook && lookGrade.hasSplitToning
    val (shR, shG, shB) = if (hasSplit) computeSplitWheelTint(lookGrade.shadowHue, lookGrade.shadowSat) else Triple(0f, 0f, 0f)
    val (midR, midG, midB) = if (hasSplit) computeSplitWheelTint(lookGrade.midtoneHue, lookGrade.midtoneSat) else Triple(0f, 0f, 0f)
    val (hiR, hiG, hiB) = if (hasSplit) computeSplitWheelTint(lookGrade.highlightHue, lookGrade.highlightSat) else Triple(0f, 0f, 0f)
    val doMono = hasLook && lookGrade.monochromeMix > 0.004f
    val monoMix = lookGrade.monochromeMix.coerceIn(0f, 1f)
    val bwR = lookGrade.bwWeightR
    val bwG = lookGrade.bwWeightG
    val bwB = lookGrade.bwWeightB

    val dH = config.deltaHue
    val dS = config.deltaSat
    val dL = config.deltaLum

    val bandDH = FloatArray(12) { colorBands.bands.getOrNull(it)?.deltaHue ?: 0f }
    val bandDS = FloatArray(12) { colorBands.bands.getOrNull(it)?.deltaSat ?: 0f }
    val bandDL = FloatArray(12) { colorBands.bands.getOrNull(it)?.deltaLum ?: 0f }
    val bandActive = BooleanArray(12) { colorBands.bands.getOrNull(it)?.isModified == true }
    val zonesTables = if (hasZones) buildColorZonesLutTables(colorBands.colorZones) else null

    val stripHeight = 128.coerceAtMost(h)
    val padRadius = if (doClarity) 3 else if (doSharp) 1 else 0
    val needLumaPad = padRadius > 0
    val padBuf = IntArray(w * (stripHeight + padRadius * 2))
    val outBuf = IntArray(w * stripHeight)
    val lumaPad = if (needLumaPad) FloatArray(w * (stripHeight + padRadius * 2)) else FloatArray(0)
    val hsl = FloatArray(3)
    val rgbTmp = FloatArray(3)
    val inv255 = 1.0f / 255.0f

    var y = 0
    while (y < h) {
        val rows = minOf(stripHeight, h - y)
        val topPad = minOf(padRadius, y)
        val botPad = minOf(padRadius, h - (y + rows))
        val totalPadRows = rows + topPad + botPad
        readStrip(padBuf, y - topPad, totalPadRows)

        if (needLumaPad) {
            val totalPx = w * totalPadRows
            for (k in 0 until totalPx) {
                val px = padBuf[k]
                val pr = ((px ushr 16) and 0xFF) * inv255
                val pg = ((px ushr 8) and 0xFF) * inv255
                val pb = (px and 0xFF) * inv255
                lumaPad[k] = 0.2126f * pr + 0.7152f * pg + 0.0722f * pb
            }
        }

        for (ry in 0 until rows) {
            val padRow = ry + topPad
            val padRowOff = padRow * w
            val outRowOff = ry * w
            val rowN = (padRow - 1).coerceAtLeast(0) * w
            val rowS = (padRow + 1).coerceAtMost(totalPadRows - 1) * w
            val rowUp3 = (padRow - 3).coerceAtLeast(0) * w
            val rowDn3 = (padRow + 3).coerceAtMost(totalPadRows - 1) * w

            for (rx in 0 until w) {
                val pIdx = padRowOff + rx
                val px = padBuf[pIdx]
                val a = px and -0x1000000
                var rf = ((px ushr 16) and 0xFF) * inv255
                var gf = ((px ushr 8) and 0xFF) * inv255
                var bf = (px and 0xFF) * inv255

                // Stage A: Edge-guarded luminance-only unsharp mask (keeps skin smooth & eyes/details crisp)
                if (doSharp) {
                    val xW = if (rx > 0) rx - 1 else 0
                    val xE = if (rx + 1 < w) rx + 1 else w - 1
                    val lumC = lumaPad[pIdx]
                    val lumAvg = (lumaPad[rowN + rx] + lumaPad[rowS + rx] + lumaPad[padRowOff + xW] + lumaPad[padRowOff + xE]) * 0.25f
                    val detail = lumC - lumAvg
                    val absD = abs(detail)
                    if (absD > 0.006f) {
                        val noiseGate = smoothstep01(0.006f, 0.025f, absD)
                        val haloGuard = 1.0f - smoothstep01(0.18f, 0.45f, absD)
                        val boost = detail * sharpAmt * noiseGate * haloGuard
                        rf = (rf + boost).coerceIn(0f, 1f)
                        gf = (gf + boost).coerceIn(0f, 1f)
                        bf = (bf + boost).coerceIn(0f, 1f)
                    }
                }

                // Stage A.5: Camera Raw midtone local contrast (Clarity)
                if (doClarity) {
                    val xL3 = (rx - 3).coerceAtLeast(0)
                    val xR3 = (rx + 3).coerceAtMost(w - 1)
                    val lumC = lumaPad[pIdx]
                    val lumMed = (
                        lumaPad[rowUp3 + xL3] + lumaPad[rowUp3 + xR3] +
                            lumaPad[rowDn3 + xL3] + lumaPad[rowDn3 + xR3]
                        ) * 0.25f
                    val midBell = 4.0f * lumC * (1.0f - lumC)
                    val cDelta = ((lumC - lumMed) * clarityAmt * 1.15f * midBell).coerceIn(-0.22f, 0.22f)
                    rf = (rf + cDelta).coerceIn(0f, 1f)
                    gf = (gf + cDelta).coerceIn(0f, 1f)
                    bf = (bf + cDelta).coerceIn(0f, 1f)
                }

                // Stage B: Relative White Balance + Filmic Soft-Shoulder Exposure
                if (doWbExp) {
                    rf *= mulR
                    gf *= mulG
                    bf *= mulB
                    if (rf > 0.88f) rf /= (1.0f + (rf - 0.88f) * 0.55f)
                    if (gf > 0.88f) gf /= (1.0f + (gf - 0.88f) * 0.55f)
                    if (bf > 0.88f) bf /= (1.0f + (bf - 0.88f) * 0.55f)
                    rf = rf.coerceIn(0f, 1f)
                    gf = gf.coerceIn(0f, 1f)
                    bf = bf.coerceIn(0f, 1f)
                }

                // Stage C: Photographic Tone Zones (anchored above true black!) + Midpoint S-Curve
                if (doZones) {
                    val l = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                    val oml = 1.0f - l
                    val shMask = oml * oml * smoothstep01(0.0f, 0.08f, l)
                    val hiMask = l * l * (1.0f - smoothstep01(0.96f, 1.0f, l) * 0.25f)
                    val blkMask = oml * oml * oml
                    val whtMask = l * l * l
                    var targetL = (
                        l +
                            lookGrade.shadows * 0.24f * shMask +
                            lookGrade.highlights * 0.22f * hiMask +
                            lookGrade.blacks * 0.10f * blkMask +
                            lookGrade.whites * 0.12f * whtMask
                        ).coerceIn(0f, 1f)
                    if (doContrastK) {
                        targetL = if (targetL <= 0.5f) {
                            0.5f * (2.0f * targetL).coerceAtLeast(0.00001f).pow(contrastK)
                        } else {
                            1.0f - 0.5f * (2.0f * (1.0f - targetL)).coerceAtLeast(0.00001f).pow(contrastK)
                        }
                    }
                    val lRatio = targetL / l.coerceAtLeast(0.001f)
                    val scale = 1.0f + (lRatio - 1.0f) * 0.92f
                    val lift = (targetL - l) * 0.08f
                    rf = (rf * scale + lift).coerceIn(0f, 1f)
                    gf = (gf * scale + lift).coerceIn(0f, 1f)
                    bf = (bf * scale + lift).coerceIn(0f, 1f)
                }

                // Stage C.5: Dark-Channel Atmospheric Dehaze + Chroma Restore
                if (doDehaze) {
                    if (dehazeAmt > 0f) {
                        val darkCh = minOf(rf, minOf(gf, bf))
                        val trans = (1.0f - dehazeAmt * 0.62f * darkCh).coerceAtLeast(0.28f)
                        val invTrans = 1.0f / trans
                        val veil = 0.92f * (1.0f - trans)
                        rf = ((rf - veil) * invTrans).coerceIn(0f, 1f)
                        gf = ((gf - veil) * invTrans).coerceIn(0f, 1f)
                        bf = ((bf - veil) * invTrans).coerceIn(0f, 1f)
                        val dhLum = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                        val satRest = 1.0f + dehazeAmt * 0.22f
                        rf = (dhLum + (rf - dhLum) * satRest).coerceIn(0f, 1f)
                        gf = (dhLum + (gf - dhLum) * satRest).coerceIn(0f, 1f)
                        bf = (dhLum + (bf - dhLum) * satRest).coerceIn(0f, 1f)
                    } else {
                        val dhLum = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                        val veilW = (-dehazeAmt) * 0.32f * (0.4f + 0.6f * dhLum)
                        rf = (rf + (0.88f - rf) * veilW).coerceIn(0f, 1f)
                        gf = (gf + (0.88f - gf) * veilW).coerceIn(0f, 1f)
                        bf = (bf + (0.88f - bf) * veilW).coerceIn(0f, 1f)
                    }
                }

                // Stage C.8: Photoshop Master + RGB Monotone Cubic Tone Curve
                if (curveTables != null) {
                    val mr = sampleCurveLut1D(curveTables.master, rf)
                    val mg = sampleCurveLut1D(curveTables.master, gf)
                    val mb = sampleCurveLut1D(curveTables.master, bf)
                    rf = sampleCurveLut1D(curveTables.red, mr)
                    gf = sampleCurveLut1D(curveTables.green, mg)
                    bf = sampleCurveLut1D(curveTables.blue, mb)
                }

                // Stage D: Skin-Protecting Smart Vibrance + Global Saturation
                if (doVibSat) {
                    val luma = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                    val maxC = maxOf(rf, gf, bf)
                    val minC = minOf(rf, gf, bf)
                    val curSat = maxC - minC
                    val skinMask = ((rf - gf) * 3.0f).coerceIn(0f, 1f) * ((gf - bf) * 3.0f).coerceIn(0f, 1f)
                    val vibBoost = lookGrade.vibrance * (1.0f - curSat) * (1.0f - skinMask * 0.65f)
                    val satFactor = (1.0f + lookGrade.saturation + vibBoost).coerceIn(0f, 2.0f)
                    rf = (luma + (rf - luma) * satFactor).coerceIn(0f, 1f)
                    gf = (luma + (gf - luma) * satFactor).coerceIn(0f, 1f)
                    bf = (luma + (bf - luma) * satFactor).coerceIn(0f, 1f)
                }

                // Stage E: Lightroom 3-Way Color Grading (Shadows / Midtones / Highlights Split Toning)
                if (hasSplit) {
                    val l = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                    val oml = 1.0f - l
                    val wSh = oml * oml * smoothstep01(0.0f, 0.10f, l)
                    val wHi = l * l * (1.0f - smoothstep01(0.92f, 1.0f, l) * 0.70f)
                    val wMid = 4.0f * l * oml
                    rf = (rf + (shR * wSh + midR * wMid + hiR * wHi) * 0.42f).coerceIn(0f, 1f)
                    gf = (gf + (shG * wSh + midG * wMid + hiG * wHi) * 0.42f).coerceIn(0f, 1f)
                    bf = (bf + (shB * wSh + midB * wMid + hiB * wHi) * 0.42f).coerceIn(0f, 1f)
                }

                // 0) Gerçek Kızılötesi R↔B Kanal Takası (Channel Swap)
                if (channelSwap) {
                    val tmp = rf
                    rf = bf
                    bf = tmp
                }

                // 1) 8-Bantlı Renk Histogramı Mikseri (çan-eğrisi parlaklık korumasıyla pürüzsüz geçiş)
                if (hasBands) {
                    rgbToHsl01(rf, gf, bf, hsl)
                    val hVal = hsl[0]
                    val sVal = hsl[1]
                    val lVal = hsl[2]

                    val satW = ((sVal - 0.05f) / 0.14f).coerceIn(0f, 1f)
                    val wS = satW * satW * (3f - 2f * satW)
                    val lumLow = ((lVal - 0.04f) / 0.10f).coerceIn(0f, 1f)
                    val lumHigh = 1.0f - ((lVal - 0.93f) / 0.06f).coerceIn(0f, 1f)
                    val mask = wS * lumLow * lumHigh

                    if (mask > 0.001f) {
                        val scaled = (((hVal % 360f) + 360f) % 360f) / 30f
                        val idxA = scaled.toInt().coerceIn(0, 11)
                        val idxB = (idxA + 1) % 12
                        val t = (scaled - idxA).coerceIn(0f, 1f)
                        val s = t * t * (3f - 2f * t)
                        val wA = if (bandActive[idxA]) (1f - s) * mask else 0f
                        val wB = if (bandActive[idxB]) s * mask else 0f
                        val wTotal = (wA + wB).coerceIn(0f, 1f)
                        if (wTotal > 0.001f) {
                            val lumBell = 4.0f * lVal * (1.0f - lVal)
                            var accR = rf * (1f - wTotal)
                            var accG = gf * (1f - wTotal)
                            var accB = bf * (1f - wTotal)
                            if (wA > 0.001f) {
                                var nh = (hVal + bandDH[idxA]) % 360f
                                if (nh < 0f) nh += 360f
                                val ns = (sVal * (1f + bandDS[idxA])).coerceIn(0f, 1f)
                                val nl = (lVal + bandDL[idxA] * 0.42f * lumBell).coerceIn(0f, 1f)
                                hslToRgb01(nh, ns, nl, rgbTmp)
                                accR += rgbTmp[0] * wA
                                accG += rgbTmp[1] * wA
                                accB += rgbTmp[2] * wA
                            }
                            if (wB > 0.001f) {
                                var nh = (hVal + bandDH[idxB]) % 360f
                                if (nh < 0f) nh += 360f
                                val ns = (sVal * (1f + bandDS[idxB])).coerceIn(0f, 1f)
                                val nl = (lVal + bandDL[idxB] * 0.42f * lumBell).coerceIn(0f, 1f)
                                hslToRgb01(nh, ns, nl, rgbTmp)
                                accR += rgbTmp[0] * wB
                                accG += rgbTmp[1] * wB
                                accB += rgbTmp[2] * wB
                            }
                            rf = accR.coerceIn(0f, 1f)
                            gf = accG.coerceIn(0f, 1f)
                            bf = accB.coerceIn(0f, 1f)
                        }
                    }
                }

                // 1b) Darktable Color Zones 360° Spline LUT (Hue vs Hue / Sat / Lum)
                if (zonesTables != null) {
                    rgbToHsl01(rf, gf, bf, hsl)
                    val hVal = hsl[0]
                    val sVal = hsl[1]
                    val lVal = hsl[2]
                    val satClamp = ((sVal - 0.05f) / 0.14f).coerceIn(0f, 1f)
                    val wS = satClamp * satClamp * (3f - 2f * satClamp)
                    val lumLow = ((lVal - 0.04f) / 0.10f).coerceIn(0f, 1f)
                    val lumHigh = 1.0f - ((lVal - 0.93f) / 0.06f).coerceIn(0f, 1f)
                    val zMask = wS * lumLow * lumHigh
                    if (zMask > 0.001f) {
                        val zDH = samplePeriodicLut256(zonesTables.hueNorm, hVal) * 180f
                        val zDS = samplePeriodicLut256(zonesTables.satNorm, hVal)
                        val zDL = samplePeriodicLut256(zonesTables.lumNorm, hVal)
                        if (abs(zDH) > 0.4f || abs(zDS) > 0.008f || abs(zDL) > 0.008f) {
                            val lumBell = 4.0f * lVal * (1.0f - lVal)
                            var nh = (hVal + zDH) % 360f
                            if (nh < 0f) nh += 360f
                            val ns = (sVal * (1.0f + zDS)).coerceIn(0f, 1f)
                            val nl = (lVal + zDL * 0.42f * lumBell).coerceIn(0f, 1f)
                            hslToRgb01(nh, ns, nl, rgbTmp)
                            rf = (rf + (rgbTmp[0] - rf) * zMask).coerceIn(0f, 1f)
                            gf = (gf + (rgbTmp[1] - gf) * zMask).coerceIn(0f, 1f)
                            bf = (bf + (rgbTmp[2] - bf) * zMask).coerceIn(0f, 1f)
                        }
                    }
                }

                // 2) Noktasal Renk Pipeti (4-slot çoklu renk + OKLCH algısal mod + Bölgesel Radyal Maske + Invert/Skin/Uniformity + Color Pop)
                if (hasPoint) {
                    val spatialW = if (config.spatialEnabled) {
                        SpatialMaskMath.computeRadialWeight(
                            u = rx.toFloat() / w.coerceAtLeast(1).toFloat(),
                            v = (y + ry).toFloat() / h.coerceAtLeast(1).toFloat(),
                            aspectRatio = w.toFloat() / h.coerceAtLeast(1).toFloat(),
                            centerX = config.spatialCenterX,
                            centerY = config.spatialCenterY,
                            radius = config.spatialRadius,
                            feather = config.spatialFeather,
                            invert = config.spatialInvert
                        )
                    } else 1.0f

                    // Slot 0
                    rgbToHsl01(rf, gf, bf, hsl)
                    val hVal = hsl[0]
                    val sVal = hsl[1]
                    val lVal = hsl[2]

                    val origR = rf
                    val origG = gf
                    val origB = bf
                    val weight = ParametricMaskMath.computeEffectiveMaskWeight(hVal, sVal, lVal, activeMaskSlot) * spatialW

                    if (maskPreview) {
                        val mLuma = (0.2126f * origR + 0.7152f * origG + 0.0722f * origB).coerceIn(0f, 1f)
                        val bg = mLuma * 0.32f
                        val fgR = origR + (0.18f - origR) * 0.18f
                        val fgG = origG + (0.92f - origG) * 0.18f
                        val fgB = origB + (0.82f - origB) * 0.18f
                        rf = (bg + (fgR - bg) * weight).coerceIn(0f, 1f)
                        gf = (bg + (fgG - bg) * weight).coerceIn(0f, 1f)
                        bf = (bg + (fgB - bg) * weight).coerceIn(0f, 1f)
                    } else {
                        if (config.isActive && weight > 0.001f && (dH != 0f || dS != 0f || dL != 0f || config.uniformity > 0.01f)) {
                            if (config.perceptualMode) {
                                OklchColorMath.applyOklchShift(
                                    r = rf, g = gf, b = bf,
                                    pixelHueDeg = hVal,
                                    targetHueDeg = config.targetHue,
                                    deltaHueDeg = dH,
                                    deltaSat = dS,
                                    deltaLum = dL,
                                    uniformity = config.uniformity,
                                    invertMask = config.invertMask,
                                    outRgb = rgbTmp
                                )
                            } else {
                                val newH = ParametricMaskMath.computeShiftedHue(
                                    pixelHue = hVal,
                                    targetHue = config.targetHue,
                                    deltaHue = dH,
                                    uniformity = config.uniformity,
                                    invertMask = config.invertMask
                                )
                                val newS = (sVal * (1.0f + dS)).coerceIn(0f, 1f)
                                val lumBell = 4.0f * lVal * (1.0f - lVal)
                                val newL = (lVal + dL * 0.42f * lumBell).coerceIn(0f, 1f)
                                hslToRgb01(newH, newS, newL, rgbTmp)
                            }
                            rf = (rf + (rgbTmp[0] - rf) * weight).coerceIn(0f, 1f)
                            gf = (gf + (rgbTmp[1] - gf) * weight).coerceIn(0f, 1f)
                            bf = (bf + (rgbTmp[2] - bf) * weight).coerceIn(0f, 1f)
                        }
                        if (isColorPop) {
                            val popLuma = (0.2126f * origR + 0.7152f * origG + 0.0722f * origB).coerceIn(0f, 1f)
                            rf = (popLuma + (rf - popLuma) * weight).coerceIn(0f, 1f)
                            gf = (popLuma + (gf - popLuma) * weight).coerceIn(0f, 1f)
                            bf = (popLuma + (bf - popLuma) * weight).coerceIn(0f, 1f)
                        }

                        // Extra Slots 1..3
                        val extras = config.extraSlots
                        if (extras.isNotEmpty()) {
                            for (sIdx in extras.indices) {
                                val slot = extras[sIdx]
                                if (!slot.hasSingleSlotEffect) continue
                                rgbToHsl01(rf, gf, bf, hsl)
                                val shVal = hsl[0]
                                val ssVal = hsl[1]
                                val slVal = hsl[2]
                                val sWeight = ParametricMaskMath.computeEffectiveMaskWeight(shVal, ssVal, slVal, slot) * spatialW
                                if (sWeight > 0.001f) {
                                    if (slot.perceptualMode) {
                                        OklchColorMath.applyOklchShift(
                                            r = rf, g = gf, b = bf,
                                            pixelHueDeg = shVal,
                                            targetHueDeg = slot.targetHue,
                                            deltaHueDeg = slot.deltaHue,
                                            deltaSat = slot.deltaSat,
                                            deltaLum = slot.deltaLum,
                                            uniformity = slot.uniformity,
                                            invertMask = slot.invertMask,
                                            outRgb = rgbTmp
                                        )
                                    } else {
                                        val newH = ParametricMaskMath.computeShiftedHue(
                                            pixelHue = shVal,
                                            targetHue = slot.targetHue,
                                            deltaHue = slot.deltaHue,
                                            uniformity = slot.uniformity,
                                            invertMask = slot.invertMask
                                        )
                                        val newS = (ssVal * (1.0f + slot.deltaSat)).coerceIn(0f, 1f)
                                        val lumBell = 4.0f * slVal * (1.0f - slVal)
                                        val newL = (slVal + slot.deltaLum * 0.42f * lumBell).coerceIn(0f, 1f)
                                        hslToRgb01(newH, newS, newL, rgbTmp)
                                    }
                                    rf = (rf + (rgbTmp[0] - rf) * sWeight).coerceIn(0f, 1f)
                                    gf = (gf + (rgbTmp[1] - gf) * sWeight).coerceIn(0f, 1f)
                                    bf = (bf + (rgbTmp[2] - bf) * sWeight).coerceIn(0f, 1f)
                                }
                            }
                        }
                    }
                }

                // Stage F: True Channel-Mixed Monochrome (e.g. Fujifilm Acros B&W)
                if (doMono) {
                    val mono = (rf * bwR + gf * bwG + bf * bwB).coerceIn(0f, 1f)
                    rf += (mono - rf) * monoMix
                    gf += (mono - gf) * monoMix
                    bf += (mono - bf) * monoMix
                }

                // Stage G: 3D .cube LUT trilinear lookup
                if (doLut && activeLut != null) {
                    CubeLutEngine.sampleTrilinearCpu(activeLut, rf, gf, bf, lutIntensity, rgbTmp)
                    rf = rgbTmp[0]
                    gf = rgbTmp[1]
                    bf = rgbTmp[2]
                }

                // Stage H: Cinestill 800T / Aerochrome Optical Halation + Vignette + 35mm Film Grain
                if (doHalation || doVignette || doGrain) {
                    val gy = y + ry
                    val normX = rx.toFloat() / (w - 1).coerceAtLeast(1).toFloat()
                    val normY = gy.toFloat() / (h - 1).coerceAtLeast(1).toFloat()

                    if (doHalation && halationField != null) {
                        val bloom = (halationField.sample(normX, normY) * lookGrade.halation * 0.88f).coerceIn(0f, 0.92f)
                        if (bloom > 0.002f) {
                            rf = 1f - (1f - rf) * (1f - 1.0f * bloom)
                            gf = 1f - (1f - gf) * (1f - 0.25f * bloom)
                            bf = 1f - (1f - bf) * (1f - 0.06f * bloom)
                        }
                    }

                    if (doVignette) {
                        val vig = FilmOpticsAndDateStamp.computeOpticalVignetteFactor(normX, normY, lookGrade.vignette)
                        rf = (rf * vig).coerceIn(0f, 1f)
                        gf = (gf * vig).coerceIn(0f, 1f)
                        bf = (bf * vig).coerceIn(0f, 1f)
                    }

                    if (doGrain) {
                        val gl = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                        val gDelta = FilmOpticsAndDateStamp.computeFilmGrainDelta(rx, gy, w, h, gl, lookGrade.grain)
                        rf = (rf + gDelta).coerceIn(0f, 1f)
                        gf = (gf + gDelta).coerceIn(0f, 1f)
                        bf = (bf + gDelta).coerceIn(0f, 1f)
                    }
                }

                val ri = (rf * 255.0f).roundToInt().coerceIn(0, 255)
                val gi = (gf * 255.0f).roundToInt().coerceIn(0, 255)
                val bi = (bf * 255.0f).roundToInt().coerceIn(0, 255)
                outBuf[outRowOff + rx] = a or (ri shl 16) or (gi shl 8) or bi
            }
        }
        writeStrip(outBuf, y, rows)
        y += rows
    }
}

internal data class AutoContrastResult(
    val recommendedContrast: Float,
    val recommendedEvIndexDelta: Int,
    val blackPointPercentile: Float,
    val whitePointPercentile: Float
)

/**
 * Robust non-AI Auto Contrast & Color Levels using 0.8% - 99.2% cumulative histogram percentile clipping.
 */
internal fun calculateAutoContrastFromPreview(
    bitmap: Bitmap,
    aeStep: Float,
    currentEv: Int,
    aeRange: Range<Int>
): AutoContrastResult {
    val w = bitmap.width
    val h = bitmap.height
    val hist = IntArray(256)
    var total = 0

    val stepX = maxOf(1, w / 20)
    val stepY = maxOf(1, h / 20)
    var y = h / 10
    while (y < (h * 9) / 10) {
        var x = w / 10
        while (x < (w * 9) / 10) {
            val c = bitmap[x, y]
            val luma = (0.299f * AndroidColor.red(c) + 0.587f * AndroidColor.green(c) + 0.114f * AndroidColor.blue(c)).roundToInt()
            hist[luma.coerceIn(0, 255)]++
            total++
            x += stepX
        }
        y += stepY
    }

    if (total == 0) return AutoContrastResult(1.0f, 0, 0f, 255f)

    val shadowCut = (total * 0.008f).roundToInt()
    val highlightCut = (total * 0.992f).roundToInt()

    var accum = 0
    var pLow = 0
    var pHigh = 255
    for (i in 0 until 256) {
        accum += hist[i]
        if (accum >= shadowCut && pLow == 0) {
            pLow = i
        }
        if (accum >= highlightCut) {
            pHigh = i
            break
        }
    }

    val dynamicRange = (pHigh - pLow).coerceAtLeast(20)
    // Algısal sRGB S-eğrisi ile uyumlu, orta ton parlaklığını koruyan dengeli kontrast önerisi
    val idealContrast = when {
        dynamicRange < 110 -> 1.22f
        dynamicRange < 145 -> 1.14f
        dynamicRange < 180 -> 1.08f
        dynamicRange > 225 -> 0.94f
        else -> 1.00f
    }

    return AutoContrastResult(
        recommendedContrast = idealContrast,
        recommendedEvIndexDelta = 0,
        blackPointPercentile = pLow.toFloat(),
        whitePointPercentile = pHigh.toFloat()
    )
}

internal data class MeteringStats(
    val avgLuma: Float,
    val maxLuma: Float,
    val highlightRatio: Float
)

/**
 * Measures average luminance and highlight saturation (0..255) inside the selected
 * Exposure Box or across the full frame. Used for intelligent highlight preservation.
 */
internal fun measureRegionLuminance(
    bitmap: Bitmap,
    mode: ExposureMeteringMode,
    boxNorm: Offset,
    boxSizeNorm: Float
): MeteringStats {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return MeteringStats(128f, 128f, 0f)

    val (x0, x1, y0, y1) = if (mode == ExposureMeteringMode.BOX_SPOT) {
        val boxW = (minOf(w, h) * boxSizeNorm).roundToInt().coerceAtLeast(12)
        val cx = (boxNorm.x * w).roundToInt()
        val cy = (boxNorm.y * h).roundToInt()
        val left = (cx - boxW / 2).coerceIn(0, (w - boxW).coerceAtLeast(0))
        val top = (cy - boxW / 2).coerceIn(0, (h - boxW).coerceAtLeast(0))
        listOf(left, (left + boxW).coerceAtMost(w), top, (top + boxW).coerceAtMost(h))
    } else {
        listOf((w * 0.05f).roundToInt(), (w * 0.95f).roundToInt(), (h * 0.05f).roundToInt(), (h * 0.95f).roundToInt())
    }

    val stepX = maxOf(1, (x1 - x0) / 28)
    val stepY = maxOf(1, (y1 - y0) / 28)
    var lumaSum = 0.0
    var sampleCount = 0
    var maxLuma = 0.0
    var highlightCount = 0

    var py = y0
    while (py < y1) {
        var px = x0
        while (px < x1) {
            val c = bitmap[px, py]
            val luma = 0.299 * AndroidColor.red(c) + 0.587 * AndroidColor.green(c) + 0.114 * AndroidColor.blue(c)
            lumaSum += luma
            sampleCount++
            if (luma > maxLuma) maxLuma = luma
            if (luma > 220.0) highlightCount++
            px += stepX
        }
        py += stepY
    }
    val avg = if (sampleCount > 0) (lumaSum / sampleCount).toFloat().coerceIn(0f, 255f) else 128f
    val ratio = if (sampleCount > 0) highlightCount.toFloat() / sampleCount.toFloat() else 0f
    return MeteringStats(avg, maxLuma.toFloat(), ratio)
}

// 12 uniform 30° renk bandı sınırları (Kırmızı 0° tam 0. sütunun ortasında, 345°..15°, her bant 30°)
internal fun hueToPerceptualBandPos(hueDeg: Float): Float {
    val shifted = ((hueDeg + 15f) % 360f + 360f) % 360f
    return (shifted / 30f).coerceIn(0f, 11.9999f)
}

internal fun perceptualBandPosToHue(pos: Float): Float {
    val clamped = pos.coerceIn(0f, 11.9999f)
    return ((clamped * 30f - 15f) % 360f + 360f) % 360f
}

internal const val SPECTRUM_LAMBDA_MIN = 360f
internal const val SPECTRUM_LAMBDA_MAX = 700f
internal const val SPECTRUM_LAMBDA_SPAN = SPECTRUM_LAMBDA_MAX - SPECTRUM_LAMBDA_MIN
internal const val SPECTRUM_BINS = 48

internal fun buildSpectralGaussianBasis(centerNm: Float, sigmaNm: Float, weight: Float = 1f): FloatArray {
    return FloatArray(SPECTRUM_BINS) { i ->
        val lambda = SPECTRUM_LAMBDA_MIN + (i.toFloat() / (SPECTRUM_BINS - 1)) * SPECTRUM_LAMBDA_SPAN
        val d = (lambda - centerNm) / sigmaNm
        (weight * exp(-0.5 * d * d)).toFloat()
    }
}

internal val SPEC_BASIS_UV_V = buildSpectralGaussianBasis(centerNm = 395f, sigmaNm = 22f, weight = 0.42f)
internal val SPEC_BASIS_BLUE = buildSpectralGaussianBasis(centerNm = 455f, sigmaNm = 30f, weight = 1.0f)
internal val SPEC_BASIS_GREEN = buildSpectralGaussianBasis(centerNm = 535f, sigmaNm = 36f, weight = 1.0f)
internal val SPEC_BASIS_RED = buildSpectralGaussianBasis(centerNm = 620f, sigmaNm = 38f, weight = 1.0f)
internal val SPEC_BASIS_FAR_RED = buildSpectralGaussianBasis(centerNm = 675f, sigmaNm = 22f, weight = 0.34f)

internal fun wavelengthToSpectralColor(lambdaNm: Float): Color {
    val l = lambdaNm.coerceIn(SPECTRUM_LAMBDA_MIN, SPECTRUM_LAMBDA_MAX)
    return when {
        l < 405f -> lerp(Color(0xFF5B21B6), Color(0xFF7C3AED), (l - 360f) / 45f)
        l < 455f -> lerp(Color(0xFF7C3AED), Color(0xFF2563EB), (l - 405f) / 50f)
        l < 495f -> lerp(Color(0xFF2563EB), Color(0xFF06B6D4), (l - 455f) / 40f)
        l < 535f -> lerp(Color(0xFF06B6D4), Color(0xFF22C55E), (l - 495f) / 40f)
        l < 575f -> lerp(Color(0xFF22C55E), Color(0xFFEAB308), (l - 535f) / 40f)
        l < 610f -> lerp(Color(0xFFEAB308), Color(0xFFF97316), (l - 575f) / 35f)
        l < 655f -> lerp(Color(0xFFF97316), Color(0xFFEF4444), (l - 610f) / 45f)
        else -> lerp(Color(0xFFEF4444), Color(0xFF991B1B), (l - 655f) / 45f)
    }
}

internal fun addSpectralPeak(target: FloatArray, lambdaNm: Float, energy: Float) {
    if (energy <= 0f) return
    val pos = ((lambdaNm - SPECTRUM_LAMBDA_MIN) / SPECTRUM_LAMBDA_SPAN) * (target.size - 1)
    val idx = pos.roundToInt().coerceIn(0, target.size - 1)
    target[idx] += energy * 0.56f
    if (idx > 0) target[idx - 1] += energy * 0.22f
    if (idx + 1 < target.size) target[idx + 1] += energy * 0.22f
}

// Önizleme görüntüsünden 48 sütunlu profesyonel RGB + Parlaklık + 360-700nm Görünür Spektrum + Renk Tonu (Hue) histogramı üretir
internal fun computeProHistogramData(bitmap: Bitmap, bins: Int = 48): ProHistogramData {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return ProHistogramData()

    val stepX = maxOf(1, w / 48)
    val stepY = maxOf(1, h / 48)
    val rCounts = FloatArray(bins)
    val gCounts = FloatArray(bins)
    val bCounts = FloatArray(bins)
    val lCounts = FloatArray(bins)
    val hueWeights = FloatArray(bins)
    val chromaSpec = FloatArray(SPECTRUM_BINS)
    val hsv = FloatArray(3)
    var broadR = 0.0
    var broadG = 0.0
    var broadB = 0.0
    var totalPixels = 0
    var shadowClipped = 0
    var highlightClipped = 0

    var py = 0
    while (py < h) {
        var px = 0
        while (px < w) {
            val c = bitmap[px, py]
            val r = AndroidColor.red(c)
            val g = AndroidColor.green(c)
            val b = AndroidColor.blue(c)
            val luma = 0.299f * r + 0.587f * g + 0.114f * b

            rCounts[((r / 256f) * bins).toInt().coerceIn(0, bins - 1)] += 1f
            gCounts[((g / 256f) * bins).toInt().coerceIn(0, bins - 1)] += 1f
            bCounts[((b / 256f) * bins).toInt().coerceIn(0, bins - 1)] += 1f
            lCounts[((luma / 256f) * bins).toInt().coerceIn(0, bins - 1)] += 1f

            if (luma <= 5f) shadowClipped++
            if (luma >= 250f) highlightClipped++
            totalPixels++

            // Doygunluk ağırlıklı renk tonu (Hue) + 360–700nm görünür ışık spektrumu (radyometrik enerji)
            AndroidColor.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val lum = hsv[2]
            val rLin = (r / 255f) * (r / 255f)
            val gLin = (g / 255f) * (g / 255f)
            val bLin = (b / 255f) * (b / 255f)
            val broadWeight = (1f - 0.55f * sat).coerceIn(0.35f, 1f)
            broadR += rLin * broadWeight
            broadG += gLin * broadWeight
            broadB += bLin * broadWeight

            if (sat > 0.08f && lum > 0.05f) {
                val energy = (0.2126f * rLin + 0.7152f * gLin + 0.0722f * bLin) * sat * 0.9f
                val hueDeg = hsv[0]
                if (hueDeg <= 280f) {
                    val lambdaNm = when {
                        hueDeg <= 30f -> 650f - (hueDeg / 30f) * 45f
                        hueDeg <= 60f -> 605f - ((hueDeg - 30f) / 30f) * 30f
                        hueDeg <= 120f -> 575f - ((hueDeg - 60f) / 60f) * 45f
                        hueDeg <= 180f -> 530f - ((hueDeg - 120f) / 60f) * 40f
                        hueDeg <= 240f -> 490f - ((hueDeg - 180f) / 60f) * 35f
                        else -> 455f - ((hueDeg - 240f) / 40f) * 65f
                    }
                    addSpectralPeak(chromaSpec, lambdaNm, energy)
                } else {
                    // Mor / Macenta spektral olmayan karışımdır: 400nm (mor) + 650nm (kırmızı) çift tepe
                    val t = ((hueDeg - 280f) / 80f).coerceIn(0f, 1f)
                    addSpectralPeak(chromaSpec, 400f, energy * (1f - t))
                    addSpectralPeak(chromaSpec, 650f, energy * t)
                }
            }

            if (sat > 0.10f && lum > 0.06f && lum < 0.96f) {
                val bandPos = hueToPerceptualBandPos(hsv[0])
                val hueBin = ((bandPos / 12f) * bins).toInt().coerceIn(0, bins - 1)
                hueWeights[hueBin] += sat * sat
            }
            px += stepX
        }
        py += stepY
    }

    fun smoothAndNormalize(arr: FloatArray, globalMax: Float, circular: Boolean = false): FloatArray {
        val out = FloatArray(arr.size)
        val denom = globalMax.coerceAtLeast(1e-5f)
        for (i in arr.indices) {
            val prev = if (i > 0) arr[i - 1] else if (circular) arr[arr.size - 1] else arr[0]
            val next = if (i < arr.size - 1) arr[i + 1] else if (circular) arr[0] else arr[arr.size - 1]
            val smoothed = (prev * 0.25f + arr[i] * 0.50f + next * 0.25f)
            val ratio = (smoothed / denom).coerceIn(0f, 1f)
            out[i] = ratio.toDouble().pow(0.75).toFloat().coerceIn(0f, 1f)
        }
        return out
    }

    // 360–700nm sürekli optik spektrum eğrisi (geniş bant RGB sensör tabanı + dar bant kromatik enerji)
    val rawSpec = FloatArray(SPECTRUM_BINS)
    val bF = broadB.toFloat()
    val gF = broadG.toFloat()
    val rF = broadR.toFloat()
    val uvWeight = bF * 0.55f + minOf(rF, bF) * 0.45f
    for (i in 0 until SPECTRUM_BINS) {
        val broad = bF * SPEC_BASIS_BLUE[i] +
            gF * SPEC_BASIS_GREEN[i] +
            rF * (SPEC_BASIS_RED[i] + SPEC_BASIS_FAR_RED[i]) +
            uvWeight * SPEC_BASIS_UV_V[i]
        rawSpec[i] = broad + chromaSpec[i] * 2.2f
    }
    // İkinci hafif yumuşatma (optik spektrometre FWHM profili)
    val smoothSpec = FloatArray(SPECTRUM_BINS)
    var specPeak = 1e-4f
    var peakIdx = SPECTRUM_BINS / 2
    for (i in 0 until SPECTRUM_BINS) {
        val p = if (i > 0) rawSpec[i - 1] else rawSpec[0]
        val n = if (i < SPECTRUM_BINS - 1) rawSpec[i + 1] else rawSpec[SPECTRUM_BINS - 1]
        val v = p * 0.25f + rawSpec[i] * 0.50f + n * 0.25f
        smoothSpec[i] = v
        if (v > specPeak) {
            specPeak = v
            peakIdx = i
        }
    }
    val normSpectrum = FloatArray(SPECTRUM_BINS) { i ->
        (smoothSpec[i] / specPeak).coerceIn(0f, 1f)
    }
    val peakLambdaNm = (SPECTRUM_LAMBDA_MIN + (peakIdx.toFloat() / (SPECTRUM_BINS - 1)) * SPECTRUM_LAMBDA_SPAN)
        .roundToInt()
        .coerceIn(360, 700)

    var rgbPeak = 1f
    for (i in 0 until bins) {
        if (rCounts[i] > rgbPeak) rgbPeak = rCounts[i]
        if (gCounts[i] > rgbPeak) rgbPeak = gCounts[i]
        if (bCounts[i] > rgbPeak) rgbPeak = bCounts[i]
        if (lCounts[i] > rgbPeak) rgbPeak = lCounts[i]
    }
    var huePeak = 0.01f
    for (i in 0 until bins) {
        if (hueWeights[i] > huePeak) huePeak = hueWeights[i]
    }

    val denomTotal = totalPixels.coerceAtLeast(1).toFloat()
    return ProHistogramData(
        r = smoothAndNormalize(rCounts, rgbPeak),
        g = smoothAndNormalize(gCounts, rgbPeak),
        b = smoothAndNormalize(bCounts, rgbPeak),
        luma = smoothAndNormalize(lCounts, rgbPeak),
        hueBins = smoothAndNormalize(hueWeights, huePeak, circular = true),
        spectrum = normSpectrum,
        peakWavelengthNm = peakLambdaNm,
        shadowClip = (shadowClipped / denomTotal) > 0.015f,
        highlightClip = (highlightClipped / denomTotal) > 0.015f
    )
}

// Önizleme görüntüsünde aşırı parlak (yanık) bölgeleri 32x32 ızgara olarak işaretler (zebra uyarısı)
internal fun computeZebraGrid(bitmap: Bitmap, cols: Int = 32, rows: Int = 32, threshold: Float = 240f): BooleanArray {
    val grid = BooleanArray(cols * rows)
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return grid

    for (r in 0 until rows) {
        val py = ((r + 0.5f) * h / rows).toInt().coerceIn(0, h - 1)
        for (c in 0 until cols) {
            val px = ((c + 0.5f) * w / cols).toInt().coerceIn(0, w - 1)
            val color = bitmap[px, py]
            val luma = 0.299f * AndroidColor.red(color) + 0.587f * AndroidColor.green(color) + 0.114f * AndroidColor.blue(color)
            grid[r * cols + c] = luma >= threshold
        }
    }
    return grid
}

/**
 * Maps normalized portrait viewfinder exposure box coordinates onto the camera sensor active array.
 */
internal fun buildAeMeteringRegion(
    activeArray: Rect?,
    sensorOrientation: Int,
    mode: ExposureMeteringMode,
    boxNorm: Offset,
    boxSizeNorm: Float,
    displayRotationDeg: Int = 0,
    isFrontCamera: Boolean = false
): Array<MeteringRectangle>? {
    if (activeArray == null || activeArray.width() <= 0 || activeArray.height() <= 0) return null
    if (mode == ExposureMeteringMode.FULL_SCREEN) {
        return arrayOf(
            MeteringRectangle(
                activeArray.left,
                activeArray.top,
                activeArray.width(),
                activeArray.height(),
                MeteringRectangle.METERING_WEIGHT_MAX
            )
        )
    }

    val nxRaw = boxNorm.x.coerceIn(0.05f, 0.95f)
    val nx = if (isFrontCamera) (1f - nxRaw) else nxRaw
    val ny = boxNorm.y.coerceIn(0.05f, 0.95f)
    val relOrientation = if (isFrontCamera) {
        ((sensorOrientation + displayRotationDeg) % 360 + 360) % 360
    } else {
        ((sensorOrientation - displayRotationDeg) % 360 + 360) % 360
    }
    val (sx, sy) = when (relOrientation) {
        90 -> ny to (1f - nx)
        270 -> (1f - ny) to nx
        180 -> (1f - nx) to (1f - ny)
        else -> nx to ny
    }

    val halfW = (activeArray.width() * boxSizeNorm * 0.5f).roundToInt().coerceAtLeast(16)
    val halfH = (activeArray.height() * boxSizeNorm * 0.5f).roundToInt().coerceAtLeast(16)
    val cx = activeArray.left + (sx * activeArray.width()).roundToInt()
    val cy = activeArray.top + (sy * activeArray.height()).roundToInt()
    val left = (cx - halfW).coerceIn(activeArray.left, (activeArray.right - 20).coerceAtLeast(activeArray.left))
    val top = (cy - halfH).coerceIn(activeArray.top, (activeArray.bottom - 20).coerceAtLeast(activeArray.top))
    val width = minOf(halfW * 2, activeArray.right - left).coerceAtLeast(16)
    val height = minOf(halfH * 2, activeArray.bottom - top).coerceAtLeast(16)

    return arrayOf(MeteringRectangle(left, top, width, height, MeteringRectangle.METERING_WEIGHT_MAX))
}

internal data class AutoCalibrateResult(
    val kelvin: Float,
    val tint: Float,
    val avgLuma: Float,
    val foundNeutralCount: Int
)

/**
 * Analyzes preview pixels across a 24x24 grid, filters out IR foliage (R >> G ~ B),
 * and derives balanced Kelvin/Tint + brightness telemetry from neutral scene surfaces.
 */
internal fun autoCalibrateSceneFromPreview(
    bitmap: Bitmap,
    currentGains: RggbChannelVector
): AutoCalibrateResult {
    val w = bitmap.width
    val h = bitmap.height
    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var neutCount = 0
    var lumaSum = 0.0
    var totalCount = 0

    val stepX = maxOf(1, w / 24)
    val stepY = maxOf(1, h / 24)

    var py = h / 12
    while (py < (h * 11) / 12) {
        var px = w / 12
        while (px < (w * 11) / 12) {
            val c = bitmap[px, py]
            val r = AndroidColor.red(c)
            val g = AndroidColor.green(c)
            val b = AndroidColor.blue(c)
            lumaSum += 0.299 * r + 0.587 * g + 0.114 * b
            totalCount++

            val maxC = maxOf(r, maxOf(g, b))
            val minC = minOf(r, minOf(g, b))
            val isLikelyFoliage = r > g * 1.18f && abs(g - b) < (r - g) * 0.45f
            if (maxC in 48..226 && !isLikelyFoliage && (maxC - minC) < maxC * 0.42f) {
                rSum += r
                gSum += g
                bSum += b
                neutCount++
            }
            px += stepX
        }
        py += stepY
    }

    val avgLuma = (lumaSum / totalCount.coerceAtLeast(1)).toFloat()
    if (neutCount < 6) {
        // Fallback: Gray-World average across midtones (35..240) instead of hard-coded yellow 3348K
        var allR = 0.0
        var allG = 0.0
        var allB = 0.0
        var allCnt = 0
        var y2 = h / 8
        while (y2 < (h * 7) / 8) {
            var x2 = w / 8
            while (x2 < (w * 7) / 8) {
                val c = bitmap[x2, y2]
                val rr = AndroidColor.red(c)
                val gg = AndroidColor.green(c)
                val bb = AndroidColor.blue(c)
                val mx = maxOf(rr, maxOf(gg, bb))
                if (mx in 35..240) {
                    allR += rr
                    allG += gg
                    allB += bb
                    allCnt++
                }
                x2 += stepX
            }
            y2 += stepY
        }
        if (allCnt < 4) {
            val (curK, curT) = gainsToKelvinTint(currentGains)
            return AutoCalibrateResult(
                kelvin = curK.coerceIn(KELVIN_MIN, KELVIN_MAX),
                tint = curT.coerceIn(-60f, 60f),
                avgLuma = avgLuma,
                foundNeutralCount = 0
            )
        }
        val (gwK, gwT) = inverseRgbToKelvinTint(
            rAvg = (allR / allCnt).toFloat(),
            gAvg = (allG / allCnt).toFloat(),
            bAvg = (allB / allCnt).toFloat(),
            currentGains = currentGains
        )
        return AutoCalibrateResult(
            kelvin = gwK.coerceIn(KELVIN_MIN, KELVIN_MAX),
            tint = gwT.coerceIn(-60f, 60f),
            avgLuma = avgLuma,
            foundNeutralCount = allCnt
        )
    }

    val (estK, estT) = inverseRgbToKelvinTint(
        rAvg = (rSum / neutCount).toFloat(),
        gAvg = (gSum / neutCount).toFloat(),
        bAvg = (bSum / neutCount).toFloat(),
        currentGains = currentGains
    )
    return AutoCalibrateResult(
        kelvin = estK.coerceIn(KELVIN_MIN, KELVIN_MAX),
        tint = estT.coerceIn(-60f, 60f),
        avgLuma = avgLuma,
        foundNeutralCount = neutCount
    )
}

