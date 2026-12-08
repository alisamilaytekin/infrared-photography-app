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

internal fun lookGradeToJson(lg: LookGradeParams): JSONObject = JSONObject().apply {
    fun putIfNonZero(key: String, v: Float, eps: Float = 0.003f) {
        if (abs(v) > eps) put(key, ((v * 1000f).roundToInt()) / 1000.0)
    }
    putIfNonZero("ts", lg.tempShift)
    putIfNonZero("ti", lg.tintShift)
    putIfNonZero("ev", lg.exposureEv)
    putIfNonZero("co", lg.contrast)
    putIfNonZero("hi", lg.highlights)
    putIfNonZero("sh", lg.shadows)
    putIfNonZero("wh", lg.whites)
    putIfNonZero("bl", lg.blacks)
    putIfNonZero("cl", lg.clarity)
    putIfNonZero("dh", lg.dehaze)
    if (lg.toneCurve.isModified) put("tc", toneCurveToJson(lg.toneCurve))
    putIfNonZero("vb", lg.vibrance)
    putIfNonZero("sa", lg.saturation)
    putIfNonZero("sp", lg.sharpness)
    if (lg.shadowSat > 0.003f) {
        put("shH", lg.shadowHue.roundToInt())
        putIfNonZero("shS", lg.shadowSat)
    }
    if (lg.midtoneSat > 0.003f) {
        put("mdH", lg.midtoneHue.roundToInt())
        putIfNonZero("mdS", lg.midtoneSat)
    }
    if (lg.highlightSat > 0.003f) {
        put("hiH", lg.highlightHue.roundToInt())
        putIfNonZero("hiS", lg.highlightSat)
    }
    if (lg.monochromeMix > 0.004f) {
        putIfNonZero("mm", lg.monochromeMix)
        putIfNonZero("bR", lg.bwWeightR)
        putIfNonZero("bG", lg.bwWeightG)
        putIfNonZero("bB", lg.bwWeightB)
    }
    putIfNonZero("hal", lg.halation)
    putIfNonZero("grn", lg.grain)
    putIfNonZero("vig", lg.vignette)
    if (lg.dateStampEnabled) put("dt", true)
}

internal fun jsonToLookGrade(obj: JSONObject?): LookGradeParams {
    if (obj == null) return LookGradeParams()
    return LookGradeParams(
        tempShift = obj.optDouble("ts", 0.0).toFloat().coerceIn(-1f, 1f),
        tintShift = obj.optDouble("ti", 0.0).toFloat().coerceIn(-1f, 1f),
        exposureEv = obj.optDouble("ev", 0.0).toFloat().coerceIn(-1.5f, 1.5f),
        contrast = obj.optDouble("co", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
        highlights = obj.optDouble("hi", 0.0).toFloat().coerceIn(-1f, 1f),
        shadows = obj.optDouble("sh", 0.0).toFloat().coerceIn(-1f, 1f),
        whites = obj.optDouble("wh", 0.0).toFloat().coerceIn(-1f, 1f),
        blacks = obj.optDouble("bl", 0.0).toFloat().coerceIn(-1f, 1f),
        clarity = obj.optDouble("cl", 0.0).toFloat().coerceIn(-1f, 1f),
        dehaze = obj.optDouble("dh", 0.0).toFloat().coerceIn(-1f, 1f),
        toneCurve = jsonToToneCurve(obj.optJSONObject("tc")),
        vibrance = obj.optDouble("vb", 0.0).toFloat().coerceIn(-1f, 1f),
        saturation = obj.optDouble("sa", 0.0).toFloat().coerceIn(-1f, 1f),
        sharpness = obj.optDouble("sp", 0.0).toFloat().coerceIn(0f, 0.8f),
        shadowHue = obj.optDouble("shH", 0.0).toFloat().coerceIn(0f, 360f),
        shadowSat = obj.optDouble("shS", 0.0).toFloat().coerceIn(0f, 0.5f),
        midtoneHue = obj.optDouble("mdH", 0.0).toFloat().coerceIn(0f, 360f),
        midtoneSat = obj.optDouble("mdS", 0.0).toFloat().coerceIn(0f, 0.5f),
        highlightHue = obj.optDouble("hiH", 0.0).toFloat().coerceIn(0f, 360f),
        highlightSat = obj.optDouble("hiS", 0.0).toFloat().coerceIn(0f, 0.5f),
        monochromeMix = obj.optDouble("mm", 0.0).toFloat().coerceIn(0f, 1f),
        bwWeightR = obj.optDouble("bR", 0.34).toFloat().coerceIn(0f, 1f),
        bwWeightG = obj.optDouble("bG", 0.56).toFloat().coerceIn(0f, 1f),
        bwWeightB = obj.optDouble("bB", 0.10).toFloat().coerceIn(0f, 1f),
        halation = obj.optDouble("hal", 0.0).toFloat().coerceIn(0f, 1f),
        grain = obj.optDouble("grn", 0.0).toFloat().coerceIn(0f, 1f),
        vignette = obj.optDouble("vig", 0.0).toFloat().coerceIn(0f, 1f),
        dateStampEnabled = obj.optBoolean("dt", false)
    )
}

internal fun targetedColorToJson(tc: TargetedColorConfig): JSONObject = JSONObject().apply {
    put("th", ((tc.targetHue * 10f).roundToInt()) / 10.0)
    put("ts", ((tc.targetSat * 100f).roundToInt()) / 100.0)
    put("tl", ((tc.targetLum * 100f).roundToInt()) / 100.0)
    put("dh", ((tc.deltaHue * 10f).roundToInt()) / 10.0)
    put("ds", ((tc.deltaSat * 100f).roundToInt()) / 100.0)
    put("dl", ((tc.deltaLum * 100f).roundToInt()) / 100.0)
    put("hw", tc.hueWidth.roundToInt())
    put("hf", tc.hueFeather.roundToInt())
    if (tc.hueWidthLow >= 0f) put("hwl", tc.hueWidthLow.roundToInt())
    if (tc.hueWidthHigh >= 0f) put("hwh", tc.hueWidthHigh.roundToInt())
    if (tc.hueFeatherLow >= 0f) put("hfl", tc.hueFeatherLow.roundToInt())
    if (tc.hueFeatherHigh >= 0f) put("hfh", tc.hueFeatherHigh.roundToInt())
    if (tc.hasCustomSatGate) {
        put("smin", ((tc.satMin * 100f).roundToInt()) / 100.0)
        put("smax", ((tc.satMax * 100f).roundToInt()) / 100.0)
        put("sf", ((tc.satFeather * 100f).roundToInt()) / 100.0)
    }
    if (tc.hasCustomLumGate) {
        put("lmin", ((tc.lumMin * 100f).roundToInt()) / 100.0)
        put("lmax", ((tc.lumMax * 100f).roundToInt()) / 100.0)
        put("lf", ((tc.lumFeather * 100f).roundToInt()) / 100.0)
    }
    if (tc.colorPop) put("pop", true)
    if (tc.invertMask) put("inv", true)
    if (tc.skinProtect) put("skp", true)
    if (tc.uniformity > 0.01f) put("uni", ((tc.uniformity * 100f).roundToInt()) / 100.0)
    if (tc.perceptualMode) put("ok", true)
    if (tc.spatialEnabled) {
        put("sp", JSONArray().apply {
            put((tc.spatialCenterX * 1000f).roundToInt() / 1000.0)
            put((tc.spatialCenterY * 1000f).roundToInt() / 1000.0)
            put((tc.spatialRadius * 1000f).roundToInt() / 1000.0)
            put((tc.spatialFeather * 1000f).roundToInt() / 1000.0)
            put(if (tc.spatialInvert) 1 else 0)
        })
    }
    if (tc.extraSlots.isNotEmpty()) {
        put("slots", JSONArray().apply {
            for (slot in tc.extraSlots.take(3)) {
                put(targetedColorToJson(slot.copy(extraSlots = emptyList())))
            }
        })
    }
    put("col", tc.previewColorInt)
}

internal fun jsonToTargetedColor(obj: JSONObject?): TargetedColorConfig {
    if (obj == null) return TargetedColorConfig()
    val th = obj.optDouble("th", 0.0).toFloat().coerceIn(0f, 360f)
    val preview = if (obj.has("col")) obj.optInt("col") else hsvToArgbInt(th, 0.85f, 0.9f)
    val hw = obj.optDouble("hw", 22.0).toFloat().coerceIn(2f, 90f)
    val hf = obj.optDouble("hf", 18.0).toFloat().coerceIn(1f, 90f)
    val spArr = obj.optJSONArray("sp")
    val spEnabled = spArr != null && spArr.length() >= 4
    val slotsArr = obj.optJSONArray("slots")
    val extras = if (slotsArr != null && slotsArr.length() > 0) {
        (0 until slotsArr.length().coerceAtMost(3)).mapNotNull { idx ->
            slotsArr.optJSONObject(idx)?.let { jsonToTargetedColor(it).copy(extraSlots = emptyList()) }
        }
    } else emptyList()
    return TargetedColorConfig(
        targetHue = th,
        targetSat = obj.optDouble("ts", 0.85).toFloat().coerceIn(0f, 1f),
        targetLum = obj.optDouble("tl", 0.50).toFloat().coerceIn(0f, 1f),
        deltaHue = obj.optDouble("dh", 0.0).toFloat().coerceIn(-180f, 180f),
        deltaSat = obj.optDouble("ds", 0.0).toFloat().coerceIn(-1f, 1f),
        deltaLum = obj.optDouble("dl", 0.0).toFloat().coerceIn(-1f, 1f),
        hueWidth = hw,
        hueFeather = hf,
        hueWidthLow = if (obj.has("hwl")) obj.optDouble("hwl", hw.toDouble()).toFloat().coerceIn(2f, 90f) else -1f,
        hueWidthHigh = if (obj.has("hwh")) obj.optDouble("hwh", hw.toDouble()).toFloat().coerceIn(2f, 90f) else -1f,
        hueFeatherLow = if (obj.has("hfl")) obj.optDouble("hfl", hf.toDouble()).toFloat().coerceIn(1f, 90f) else -1f,
        hueFeatherHigh = if (obj.has("hfh")) obj.optDouble("hfh", hf.toDouble()).toFloat().coerceIn(1f, 90f) else -1f,
        satMin = obj.optDouble("smin", 0.06).toFloat().coerceIn(0f, 0.96f),
        satMax = obj.optDouble("smax", 1.00).toFloat().coerceIn(0.04f, 1f),
        satFeather = obj.optDouble("sf", 0.14).toFloat().coerceIn(0.02f, 0.40f),
        lumMin = obj.optDouble("lmin", 0.04).toFloat().coerceIn(0f, 0.96f),
        lumMax = obj.optDouble("lmax", 0.99).toFloat().coerceIn(0.04f, 1f),
        lumFeather = obj.optDouble("lf", 0.10).toFloat().coerceIn(0.02f, 0.40f),
        invertMask = obj.optBoolean("inv", false),
        skinProtect = obj.optBoolean("skp", false),
        uniformity = obj.optDouble("uni", 0.0).toFloat().coerceIn(0f, 1f),
        perceptualMode = obj.optBoolean("ok", false),
        spatialEnabled = spEnabled,
        spatialCenterX = if (spEnabled) spArr!!.optDouble(0, 0.5).toFloat().coerceIn(0.05f, 0.95f) else 0.5f,
        spatialCenterY = if (spEnabled) spArr!!.optDouble(1, 0.5).toFloat().coerceIn(0.05f, 0.95f) else 0.5f,
        spatialRadius = if (spEnabled) spArr!!.optDouble(2, 0.30).toFloat().coerceIn(0.06f, 0.80f) else 0.30f,
        spatialFeather = if (spEnabled) spArr!!.optDouble(3, 0.15).toFloat().coerceIn(0.02f, 0.45f) else 0.15f,
        spatialInvert = if (spEnabled && spArr!!.length() >= 5) spArr.optInt(4, 0) != 0 else false,
        extraSlots = extras,
        isActive = true,
        previewColorInt = preview,
        colorPop = obj.optBoolean("pop", false)
    )
}

internal fun colorBandsToJsonArray(colorBands: ColorBandsConfig): JSONArray {
    val arr = JSONArray()
    colorBands.bands.forEach { b ->
        arr.put(JSONObject().apply {
            if (abs(b.deltaHue) > 0.4f) put("h", b.deltaHue.roundToInt())
            if (abs(b.deltaSat) > 0.008f) put("s", ((b.deltaSat * 100f).roundToInt()) / 100.0)
            if (abs(b.deltaLum) > 0.008f) put("l", ((b.deltaLum * 100f).roundToInt()) / 100.0)
        })
    }
    return arr
}

internal fun jsonArrayToColorBands(bandsArr: JSONArray?, cz: ColorZonesConfig): ColorBandsConfig {
    return if (bandsArr != null && bandsArr.length() == 12) {
        ColorBandsConfig(
            bands = List(12) { idx ->
                val bObj = bandsArr.optJSONObject(idx)
                BandHslAdjustment(
                    deltaHue = (bObj?.optDouble("h", 0.0) ?: 0.0).toFloat().coerceIn(-180f, 180f),
                    deltaSat = (bObj?.optDouble("s", 0.0) ?: 0.0).toFloat().coerceIn(-1f, 1f),
                    deltaLum = (bObj?.optDouble("l", 0.0) ?: 0.0).toFloat().coerceIn(-1f, 1f)
                )
            },
            colorZones = cz
        )
    } else {
        ColorBandsConfig(colorZones = cz)
    }
}

internal fun presetToJson(preset: CameraPreset): JSONObject = JSONObject().apply {
    put("n", preset.name.take(24))
    put("k", preset.kelvin.roundToInt())
    if (abs(preset.tint) >= 0.5f) put("t", ((preset.tint * 10f).roundToInt()) / 10.0)
    if (abs(preset.contrast - DEFAULT_CONTRAST) >= 0.005f) put("c", ((preset.contrast * 100f).roundToInt()) / 100.0)
    if (abs(preset.saturation - DEFAULT_SATURATION) >= 0.005f) put("s", ((preset.saturation * 100f).roundToInt()) / 100.0)
    if (preset.channelSwap) put("sw", true)
    if (preset.colorBands.hasBandModification) {
        put("b", colorBandsToJsonArray(preset.colorBands))
    }
    if (preset.colorBands.colorZones.isModified) {
        put("cz", colorZonesToJson(preset.colorBands.colorZones))
    }
    if (preset.lookGrade.isActive || preset.lookGrade.dateStampEnabled) {
        put("lg", lookGradeToJson(preset.lookGrade))
    }
    if (preset.targetedColor.hasEffect) {
        put("tc", targetedColorToJson(preset.targetedColor))
    }
}

internal fun jsonToPreset(obj: JSONObject): CameraPreset {
    val name = (obj.optString("n").ifBlank { obj.optString("name") }).trim().ifBlank { "Imported" }.take(24)
    val kelvin = (if (obj.has("k")) obj.optDouble("k", 5500.0) else obj.optDouble("kelvin", 5500.0)).toFloat().coerceIn(KELVIN_MIN, KELVIN_MAX)
    val tint = (if (obj.has("t")) obj.optDouble("t", 0.0) else obj.optDouble("tint", 0.0)).toFloat().coerceIn(-100f, 100f)
    val contrast = (if (obj.has("c")) obj.optDouble("c", DEFAULT_CONTRAST.toDouble()) else obj.optDouble("contrast", DEFAULT_CONTRAST.toDouble())).toFloat().coerceIn(0.5f, 2.0f)
    val sat = (if (obj.has("s")) obj.optDouble("s", DEFAULT_SATURATION.toDouble()) else obj.optDouble("saturation", DEFAULT_SATURATION.toDouble())).toFloat().coerceIn(0f, 2.2f)
    val swap = if (obj.has("sw")) obj.optBoolean("sw", false) else obj.optBoolean("channelSwap", false)
    val bandsArr = obj.optJSONArray("b") ?: obj.optJSONArray("colorBands")
    val cz = jsonToColorZones(obj.optJSONObject("cz"))
    val bands = jsonArrayToColorBands(bandsArr, cz)
    val lg = jsonToLookGrade(obj.optJSONObject("lg"))
    val tc = jsonToTargetedColor(obj.optJSONObject("tc"))
    return CameraPreset(
        name = name,
        kelvin = kelvin,
        tint = tint,
        contrast = contrast,
        saturation = sat,
        channelSwap = swap,
        colorBands = bands,
        lookGrade = lg,
        targetedColor = tc
    )
}

internal fun encodePresetShareCode(preset: CameraPreset): String {
    val obj = presetToJson(preset)
    val b64 = Base64.encodeToString(obj.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    return "SPECTRAS2:$b64"
}

internal fun decodePresetShareCode(raw: String): CameraPreset? {
    return try {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val tokenRegex = Regex("SPECTRAS[12]:([A-Za-z0-9+/=_-]+)", RegexOption.IGNORE_CASE)
        val match = tokenRegex.find(trimmed)
        val jsonStr = when {
            match != null -> {
                val b64Part = match.groupValues[1].trim()
                String(Base64.decode(b64Part, Base64.DEFAULT), Charsets.UTF_8)
            }
            trimmed.startsWith("{") -> trimmed
            else -> return null
        }
        jsonToPreset(JSONObject(jsonStr))
    } catch (_: Throwable) {
        null
    }
}

/**
 * Pro-grade Lightroom/Filmic Look Parameters executed in 60fps AGSL GPU Shader & full-res CPU capture.
 * Runs ON TOP of Camera2 Hardware Auto-HDR + AWB so portraits stay razor-sharp with zero ISP downgrade.
 */
internal data class LookGradeParams(
    val tempShift: Float = 0f,       // Relative warmth (-1..+1)
    val tintShift: Float = 0f,       // Relative rosy/magenta (+) vs green (-) (-1..+1)
    val exposureEv: Float = 0f,      // Soft-shoulder radiance lift (-1..+1 EV)
    val contrast: Float = 0f,        // Midpoint-anchored crisp S-curve (-0.5..+0.5)
    val highlights: Float = 0f,      // Highlight roll-off recovery (-1..+1)
    val shadows: Float = 0f,         // Shadow detail lift anchored above pure black (-1..+1)
    val whites: Float = 0f,          // Crisp white-point punch (-1..+1)
    val blacks: Float = 0f,          // Deep black anchor (-1..+1, negative deepens blacks)
    val clarity: Float = 0f,         // Midtone local structure/contrast (-1..+1)
    val dehaze: Float = 0f,          // Atmospheric dark-channel dehaze (-1..+1)
    val toneCurve: ToneCurveConfig = ToneCurveConfig(), // Photoshop RGB + Master monotone cubic spline curve
    val vibrance: Float = 0f,        // Skin-protecting smart vibrance (-1..+1)
    val saturation: Float = 0f,      // Relative global saturation delta (-1..+1)
    val sharpness: Float = 0f,       // Edge-guarded luminance unsharp mask (0..0.6)
    val shadowHue: Float = 0f,       // 3-Way Color Grading: Shadows hue (0..360°)
    val shadowSat: Float = 0f,       // Shadows tint strength (0..0.35)
    val midtoneHue: Float = 0f,      // Midtones hue (0..360°)
    val midtoneSat: Float = 0f,      // Midtones tint strength (0..0.35)
    val highlightHue: Float = 0f,    // Highlights hue (0..360°)
    val highlightSat: Float = 0f,    // Highlights tint strength (0..0.35)
    val monochromeMix: Float = 0f,   // 0..1 smooth blend into true channel-mixed B&W
    val bwWeightR: Float = 0.34f,
    val bwWeightG: Float = 0.56f,
    val bwWeightB: Float = 0.10f,
    val halation: Float = 0f,        // 0..1 Cinestill 800T / Aerochrome warm highlight bloom
    val grain: Float = 0f,           // 0..1 35mm silver-halide organic film grain
    val vignette: Float = 0f,        // 0..1 smooth optical lens falloff
    val dateStampEnabled: Boolean = false // '98 retro quartz date stamp
) {
    val hasSplitToning: Boolean
        get() = shadowSat > 0.003f || midtoneSat > 0.003f || highlightSat > 0.003f

    val hasFilmFx: Boolean
        get() = halation > 0.004f || grain > 0.004f || vignette > 0.004f || dateStampEnabled

    val isActive: Boolean
        get() = monochromeMix > 0.004f ||
            sharpness > 0.004f ||
            halation > 0.004f ||
            grain > 0.004f ||
            vignette > 0.004f ||
            hasSplitToning ||
            toneCurve.isModified ||
            abs(clarity) > 0.004f || abs(dehaze) > 0.004f ||
            abs(tempShift) > 0.004f || abs(tintShift) > 0.004f ||
            abs(exposureEv) > 0.004f || abs(contrast) > 0.004f ||
            abs(highlights) > 0.004f || abs(shadows) > 0.004f ||
            abs(whites) > 0.004f || abs(blacks) > 0.004f ||
            abs(vibrance) > 0.004f || abs(saturation) > 0.004f
}

internal fun scaleLookGrade(grade: LookGradeParams, strength: Float): LookGradeParams {
    val s = strength.coerceIn(0f, 1f)
    if (s <= 0.005f || !grade.isActive) return LookGradeParams(dateStampEnabled = grade.dateStampEnabled)
    if (s >= 0.995f) return grade
    return grade.copy(
        tempShift = grade.tempShift * s,
        tintShift = grade.tintShift * s,
        exposureEv = grade.exposureEv * s,
        contrast = grade.contrast * s,
        highlights = grade.highlights * s,
        shadows = grade.shadows * s,
        whites = grade.whites * s,
        blacks = grade.blacks * s,
        clarity = grade.clarity * s,
        dehaze = grade.dehaze * s,
        toneCurve = scaleToneCurve(grade.toneCurve, s),
        vibrance = grade.vibrance * s,
        saturation = grade.saturation * s,
        sharpness = grade.sharpness * s,
        shadowSat = grade.shadowSat * s,
        midtoneSat = grade.midtoneSat * s,
        highlightSat = grade.highlightSat * s,
        monochromeMix = grade.monochromeMix * s,
        halation = grade.halation * s,
        grain = grade.grain * s,
        vignette = grade.vignette * s
    )
}

internal fun computeLookWbGains(tempShift: Float, tintShift: Float): Triple<Float, Float, Float> {
    val t = tempShift.coerceIn(-1f, 1f)
    val ti = tintShift.coerceIn(-1f, 1f)
    val rRaw = (1.0f + t * 0.34f + ti * 0.14f).coerceAtLeast(0.45f)
    val gRaw = (1.0f - ti * 0.24f).coerceAtLeast(0.45f)
    val bRaw = (1.0f - t * 0.34f + ti * 0.14f).coerceAtLeast(0.45f)
    val lum = (0.2126f * rRaw + 0.7152f * gRaw + 0.0722f * bRaw).coerceAtLeast(0.01f)
    return Triple(rRaw / lum, gRaw / lum, bRaw / lum)
}

internal fun hsvToRgb01(hueDeg: Float, sat: Float, value: Float, outRgb: FloatArray) {
    val h = (((hueDeg % 360f) + 360f) % 360f) / 60f
    val s = sat.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs(h % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 1f -> Triple(c, x, 0f)
        h < 2f -> Triple(x, c, 0f)
        h < 3f -> Triple(0f, c, x)
        h < 4f -> Triple(0f, x, c)
        h < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    outRgb[0] = (r1 + m).coerceIn(0f, 1f)
    outRgb[1] = (g1 + m).coerceIn(0f, 1f)
    outRgb[2] = (b1 + m).coerceIn(0f, 1f)
}

internal fun hsvToArgbInt(hueDeg: Float, sat: Float, value: Float): Int {
    val rgb = FloatArray(3)
    hsvToRgb01(hueDeg, sat, value, rgb)
    val ri = (rgb[0] * 255f).roundToInt().coerceIn(0, 255)
    val gi = (rgb[1] * 255f).roundToInt().coerceIn(0, 255)
    val bi = (rgb[2] * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
}

internal fun computeSplitWheelTint(hueDeg: Float, sat: Float): Triple<Float, Float, Float> {
    if (sat <= 0.001f) return Triple(0f, 0f, 0f)
    val h = ((hueDeg % 360f) + 360f) % 360f
    val rgb = FloatArray(3)
    hslToRgb01(h, 1f, 0.5f, rgb)
    val r = rgb[0]
    val g = rgb[1]
    val b = rgb[2]
    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
    return Triple((r - l) * sat, (g - l) * sat, (b - l) * sat)
}

internal data class CameraPreset(
    val name: String,
    val kelvin: Float,
    val tint: Float,
    val contrast: Float = DEFAULT_CONTRAST,
    val saturation: Float = DEFAULT_SATURATION,
    val channelSwap: Boolean = false,
    val colorBands: ColorBandsConfig = ColorBandsConfig(),
    val lookGrade: LookGradeParams = LookGradeParams(),
    val targetedColor: TargetedColorConfig = TargetedColorConfig(),
    val accentHex: Long = 0xFFF5A623L,
    val isBuiltIn: Boolean = false
)

internal const val KELVIN_MIN = 1f
internal const val KELVIN_MAX = 10000f
internal const val DEFAULT_CONTRAST = 1.0f
internal const val DEFAULT_SATURATION = 1.0f

internal fun buildBandPreset(vararg entries: Pair<ColorBand, BandHslAdjustment>): ColorBandsConfig {
    val list = MutableList(ColorBand.entries.size) { BandHslAdjustment() }
    val explicitlySet = HashSet<ColorBand>()
    entries.forEach { (band, adj) ->
        list[band.index] = adj
        explicitlySet.add(band)
    }
    val bridges = listOf(
        Triple(ColorBand.LIME, ColorBand.YELLOW, ColorBand.GREEN),
        Triple(ColorBand.EMERALD, ColorBand.GREEN, ColorBand.CYAN),
        Triple(ColorBand.AZURE, ColorBand.CYAN, ColorBand.BLUE),
        Triple(ColorBand.ROSE, ColorBand.MAGENTA, ColorBand.RED)
    )
    for ((mid, prev, next) in bridges) {
        if (mid !in explicitlySet && prev in explicitlySet && next in explicitlySet) {
            val a = list[prev.index]
            val b = list[next.index]
            list[mid.index] = BandHslAdjustment(
                deltaHue = (a.deltaHue + b.deltaHue) * 0.5f,
                deltaSat = (a.deltaSat + b.deltaSat) * 0.5f,
                deltaLum = (a.deltaLum + b.deltaLum) * 0.5f
            )
        }
    }
    return ColorBandsConfig(list)
}

internal fun scaleColorBands(bands: ColorBandsConfig, strength: Float): ColorBandsConfig {
    val s = strength.coerceIn(0f, 1f)
    if (s >= 0.995f) return bands
    if (s <= 0.005f) return ColorBandsConfig()
    return ColorBandsConfig(
        bands = bands.bands.map { adj ->
            BandHslAdjustment(
                deltaHue = adj.deltaHue * s,
                deltaSat = adj.deltaSat * s,
                deltaLum = adj.deltaLum * s
            )
        },
        colorZones = scaleColorZones(bands.colorZones, s)
    )
}

// Calibrated from MIT-licensed Lightroom XMP film & portrait recipes (peva3/EmulsionPresets)
// with crisp anchored blacks, edge-guarded optical clarity, 3-way split toning & skin-safe HSL.
internal val AESTHETIC_PRESETS: List<CameraPreset> = listOf(
    CameraPreset(
        name = "Natural",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = ColorBandsConfig(),
        lookGrade = LookGradeParams(),
        accentHex = 0xFF94A3B8L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Natural Skin",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = 2f, deltaSat = -0.08f, deltaLum = 0.06f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.10f, deltaLum = 0.14f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = 4f, deltaSat = -0.12f, deltaLum = 0.0f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.03f,
            tintShift = 0.03f,
            exposureEv = 0.10f,
            contrast = 0.08f,
            highlights = -0.25f,
            shadows = 0.24f,
            whites = 0.10f,
            blacks = -0.03f,
            vibrance = 0.08f,
            saturation = 0.0f,
            sharpness = 0.28f,
            highlightHue = 40f,
            highlightSat = 0.04f
        ),
        accentHex = 0xFFFDA4AFL,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Portra 400",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -3f, deltaSat = -0.05f, deltaLum = 0.15f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -8f, deltaSat = -0.04f, deltaLum = 0.04f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -15f, deltaSat = -0.22f, deltaLum = 0.0f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.10f, deltaLum = 0.0f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -5f, deltaSat = -0.15f, deltaLum = -0.10f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.07f,
            tintShift = 0.03f,
            exposureEv = 0.16f,
            contrast = 0.05f,
            highlights = -0.45f,
            shadows = 0.28f,
            whites = 0.05f,
            blacks = -0.02f,
            vibrance = 0.07f,
            saturation = 0.0f,
            sharpness = 0.26f,
            shadowHue = 210f,
            shadowSat = 0.09f,
            highlightHue = 45f,
            highlightSat = 0.13f
        ),
        accentHex = 0xFFFB923CL,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Kodak Gold",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = 7f, deltaSat = 0.10f, deltaLum = 0.02f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -2f, deltaSat = 0.12f, deltaLum = 0.14f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -12f, deltaSat = 0.18f, deltaLum = 0.09f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -22f, deltaSat = -0.16f, deltaLum = -0.07f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = -12f, deltaSat = -0.05f, deltaLum = 0.0f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -10f, deltaSat = -0.15f, deltaLum = -0.10f),
            ColorBand.PURPLE to BandHslAdjustment(deltaHue = -15f, deltaSat = -0.20f, deltaLum = 0.0f),
            ColorBand.MAGENTA to BandHslAdjustment(deltaHue = -15f, deltaSat = -0.20f, deltaLum = 0.0f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.14f,
            tintShift = 0.03f,
            exposureEv = 0.09f,
            contrast = 0.09f,
            highlights = -0.42f,
            shadows = 0.22f,
            whites = -0.03f,
            blacks = -0.04f,
            vibrance = 0.10f,
            saturation = 0.02f,
            sharpness = 0.28f,
            shadowHue = 208f,
            shadowSat = 0.15f,
            highlightHue = 50f,
            highlightSat = 0.16f
        ),
        accentHex = 0xFFFBBF24L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Beige Cream",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -2f, deltaSat = -0.06f, deltaLum = 0.10f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -10f, deltaSat = -0.18f, deltaLum = 0.04f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -15f, deltaSat = -0.28f, deltaLum = -0.04f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -6f, deltaSat = -0.18f, deltaLum = -0.04f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.08f,
            tintShift = 0.01f,
            exposureEv = 0.11f,
            contrast = 0.15f,
            highlights = -0.22f,
            shadows = 0.19f,
            whites = 0.11f,
            blacks = -0.04f,
            vibrance = 0.06f,
            saturation = -0.05f,
            sharpness = 0.34f,
            shadowHue = 220f,
            shadowSat = 0.08f,
            highlightHue = 42f,
            highlightSat = 0.10f
        ),
        accentHex = 0xFFD6C5B3L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Rose Gold",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = -4f, deltaSat = 0.06f, deltaLum = 0.06f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -3f, deltaSat = -0.08f, deltaLum = 0.12f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = 10f, deltaSat = -0.25f, deltaLum = 0.0f),
            ColorBand.PURPLE to BandHslAdjustment(deltaHue = 0f, deltaSat = 0.10f, deltaLum = 0.04f),
            ColorBand.MAGENTA to BandHslAdjustment(deltaHue = 0f, deltaSat = 0.16f, deltaLum = 0.08f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.04f,
            tintShift = 0.15f,
            exposureEv = 0.14f,
            contrast = 0.08f,
            highlights = -0.35f,
            shadows = 0.24f,
            whites = 0.12f,
            blacks = -0.03f,
            vibrance = 0.08f,
            saturation = -0.02f,
            sharpness = 0.28f,
            shadowHue = 215f,
            shadowSat = 0.06f,
            highlightHue = 338f,
            highlightSat = 0.11f
        ),
        accentHex = 0xFFF472B6L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Riviera",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = 2f, deltaSat = 0.10f, deltaLum = 0.05f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -2f, deltaSat = 0.10f, deltaLum = 0.10f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -4f, deltaSat = 0.10f, deltaLum = 0.04f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = 15f, deltaSat = -0.15f, deltaLum = 0.0f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = 0f, deltaSat = 0.15f, deltaLum = 0.08f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -4f, deltaSat = 0.16f, deltaLum = 0.04f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.11f,
            tintShift = 0.02f,
            exposureEv = 0.12f,
            contrast = 0.15f,
            highlights = -0.40f,
            shadows = 0.24f,
            whites = 0.14f,
            blacks = -0.05f,
            vibrance = 0.12f,
            saturation = 0.05f,
            sharpness = 0.32f,
            shadowHue = 35f,
            shadowSat = 0.08f,
            highlightHue = 40f,
            highlightSat = 0.12f
        ),
        accentHex = 0xFF38BDF8L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Classic Cuban",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = 5f, deltaSat = 0.10f, deltaLum = -0.12f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -5f, deltaSat = 0.05f, deltaLum = 0.06f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -10f, deltaSat = 0.15f, deltaLum = 0.10f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = 25f, deltaSat = -0.40f, deltaLum = -0.14f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = -15f, deltaSat = 0.10f, deltaLum = -0.10f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -20f, deltaSat = 0.05f, deltaLum = -0.22f),
            ColorBand.PURPLE to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.15f, deltaLum = 0.0f),
            ColorBand.MAGENTA to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.15f, deltaLum = 0.0f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.10f,
            tintShift = -0.02f,
            exposureEv = 0.10f,
            contrast = 0.16f,
            highlights = -0.45f,
            shadows = -0.06f,
            whites = -0.05f,
            blacks = -0.08f,
            vibrance = 0.28f,
            saturation = 0.04f,
            sharpness = 0.32f,
            shadowHue = 210f,
            shadowSat = 0.11f,
            midtoneHue = 45f,
            midtoneSat = 0.10f,
            highlightHue = 45f,
            highlightSat = 0.15f
        ),
        accentHex = 0xFFEA580CL,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "K-Drama",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.04f, deltaLum = 0.05f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.06f, deltaLum = 0.12f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -42f, deltaSat = -0.35f, deltaLum = 0.0f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -5f, deltaSat = -0.15f, deltaLum = -0.04f)
        ),
        lookGrade = LookGradeParams(
            tempShift = -0.02f,
            tintShift = 0.02f,
            exposureEv = 0.06f,
            contrast = 0.18f,
            highlights = -0.38f,
            shadows = 0.22f,
            whites = 0.10f,
            blacks = -0.08f,
            vibrance = 0.06f,
            saturation = 0.0f,
            sharpness = 0.34f,
            shadowHue = 210f,
            shadowSat = 0.12f,
            midtoneHue = 35f,
            midtoneSat = 0.05f,
            highlightHue = 40f,
            highlightSat = 0.10f
        ),
        accentHex = 0xFF2DD4BFL,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Fuji Chrome",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.20f, deltaLum = -0.12f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = 3f, deltaSat = -0.14f, deltaLum = -0.06f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.08f, deltaLum = -0.06f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -20f, deltaSat = -0.30f, deltaLum = -0.18f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = 10f, deltaSat = -0.20f, deltaLum = -0.10f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -8f, deltaSat = -0.24f, deltaLum = -0.16f),
            ColorBand.PURPLE to BandHslAdjustment(deltaHue = -15f, deltaSat = -0.22f, deltaLum = -0.08f),
            ColorBand.MAGENTA to BandHslAdjustment(deltaHue = 0f, deltaSat = -0.20f, deltaLum = -0.12f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.02f,
            tintShift = 0.0f,
            exposureEv = 0.04f,
            contrast = 0.20f,
            highlights = -0.45f,
            shadows = -0.12f,
            whites = 0.06f,
            blacks = -0.12f,
            vibrance = -0.04f,
            saturation = -0.08f,
            sharpness = 0.34f,
            shadowHue = 212f,
            shadowSat = 0.09f,
            highlightHue = 50f,
            highlightSat = 0.06f
        ),
        accentHex = 0xFF60A5FAL,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Espresso",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = -2f, deltaSat = 0.06f, deltaLum = 0.10f),
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -16f, deltaSat = -0.16f, deltaLum = 0.02f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -25f, deltaSat = -0.35f, deltaLum = -0.10f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -8f, deltaSat = -0.30f, deltaLum = -0.06f)
        ),
        lookGrade = LookGradeParams(
            tempShift = 0.12f,
            tintShift = 0.04f,
            exposureEv = 0.06f,
            contrast = 0.15f,
            highlights = -0.24f,
            shadows = 0.16f,
            whites = 0.08f,
            blacks = -0.05f,
            vibrance = -0.05f,
            saturation = -0.08f,
            sharpness = 0.30f,
            shadowHue = 35f,
            shadowSat = 0.13f,
            midtoneHue = 38f,
            midtoneSat = 0.07f,
            highlightHue = 42f,
            highlightSat = 0.11f
        ),
        accentHex = 0xFFA16207L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Acros B&W",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(0f, 0f, 0.20f),
            ColorBand.ORANGE to BandHslAdjustment(0f, 0f, 0.14f),
            ColorBand.YELLOW to BandHslAdjustment(0f, 0f, 0.06f),
            ColorBand.GREEN to BandHslAdjustment(0f, 0f, 0.10f),
            ColorBand.CYAN to BandHslAdjustment(0f, 0f, -0.06f),
            ColorBand.BLUE to BandHslAdjustment(0f, 0f, -0.18f),
            ColorBand.MAGENTA to BandHslAdjustment(0f, 0f, -0.05f)
        ),
        lookGrade = LookGradeParams(
            exposureEv = 0.06f,
            contrast = 0.20f,
            highlights = -0.28f,
            shadows = 0.18f,
            whites = 0.14f,
            blacks = -0.16f,
            sharpness = 0.36f,
            monochromeMix = 1.0f,
            bwWeightR = 0.34f,
            bwWeightG = 0.54f,
            bwWeightB = 0.12f
        ),
        accentHex = 0xFFE2E8F0L,
        isBuiltIn = true
    )
)

internal val IR_LAB_PRESETS: List<CameraPreset> = listOf(
    CameraPreset(
        name = "Aerochrome IR",
        kelvin = 5200f,
        tint = 8f,
        contrast = 1.14f,
        saturation = 1.20f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -55f, deltaSat = 0.35f, deltaLum = 0.05f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -130f, deltaSat = 0.55f, deltaLum = 0.10f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = 20f, deltaSat = 0.25f, deltaLum = -0.12f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -6f, deltaSat = 0.35f, deltaLum = -0.20f)
        ),
        accentHex = 0xFFEF4444L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "590nm Gold (R↔B)",
        kelvin = 2800f,
        tint = 5f,
        contrast = 1.12f,
        saturation = 1.25f,
        channelSwap = true,
        colorBands = buildBandPreset(
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = 12f, deltaSat = 0.25f, deltaLum = 0.08f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -8f, deltaSat = 0.30f, deltaLum = -0.10f)
        ),
        accentHex = 0xFFF5A623L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "665nm False Color",
        kelvin = 2400f,
        tint = 0f,
        contrast = 1.16f,
        saturation = 1.10f,
        channelSwap = true,
        colorBands = buildBandPreset(
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = 8f, deltaSat = -0.35f, deltaLum = 0.32f),
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = 14f, deltaSat = -0.25f, deltaLum = 0.25f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -6f, deltaSat = 0.40f, deltaLum = -0.18f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = 10f, deltaSat = 0.30f, deltaLum = -0.10f)
        ),
        accentHex = 0xFF38BDF8L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "720nm B&W IR",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.26f,
        saturation = 0.50f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(0f, -1.0f, 0.05f),
            ColorBand.ORANGE to BandHslAdjustment(0f, -1.0f, 0.15f),
            ColorBand.YELLOW to BandHslAdjustment(0f, -1.0f, 0.45f),
            ColorBand.GREEN to BandHslAdjustment(0f, -1.0f, 0.55f),
            ColorBand.CYAN to BandHslAdjustment(0f, -1.0f, -0.40f),
            ColorBand.BLUE to BandHslAdjustment(0f, -1.0f, -0.55f),
            ColorBand.PURPLE to BandHslAdjustment(0f, -1.0f, -0.20f),
            ColorBand.MAGENTA to BandHslAdjustment(0f, -1.0f, 0.0f)
        ),
        accentHex = 0xFFE2E8F0L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "850nm Deep B&W",
        kelvin = 1800f,
        tint = 0f,
        contrast = 1.38f,
        saturation = 0.50f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(0f, -1.0f, 0.10f),
            ColorBand.ORANGE to BandHslAdjustment(0f, -1.0f, 0.20f),
            ColorBand.YELLOW to BandHslAdjustment(0f, -1.0f, 0.60f),
            ColorBand.GREEN to BandHslAdjustment(0f, -1.0f, 0.70f),
            ColorBand.CYAN to BandHslAdjustment(0f, -1.0f, -0.55f),
            ColorBand.BLUE to BandHslAdjustment(0f, -1.0f, -0.75f),
            ColorBand.PURPLE to BandHslAdjustment(0f, -1.0f, -0.35f),
            ColorBand.MAGENTA to BandHslAdjustment(0f, -1.0f, -0.10f)
        ),
        accentHex = 0xFF94A3B8L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "IRChrome Natural",
        kelvin = 3350f,
        tint = 12f,
        contrast = 1.06f,
        saturation = 1.15f,
        channelSwap = false,
        colorBands = ColorBandsConfig(),
        accentHex = 0xFFF97316L,
        isBuiltIn = true
    )
)

internal fun getAllBuiltInPresetsForMode(mode: ExperienceMode): List<CameraPreset> {
    val ordered = when (mode) {
        ExperienceMode.COLOR_SWAP -> AESTHETIC_PRESETS + BUILT_IN_SIGNATURE_PRESETS + IR_LAB_PRESETS
        ExperienceMode.AESTHETIC -> AESTHETIC_PRESETS + BUILT_IN_SIGNATURE_PRESETS + IR_LAB_PRESETS
        ExperienceMode.PRO -> BUILT_IN_SIGNATURE_PRESETS + IR_LAB_PRESETS + AESTHETIC_PRESETS
    }
    return ordered.distinctBy { it.name }
}

internal val BUILT_IN_SIGNATURE_PRESETS: List<CameraPreset> = listOf(
    CameraPreset(
        name = "Aerochrome IR",
        kelvin = 5200f,
        tint = 8f,
        contrast = 1.14f,
        saturation = 1.20f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.YELLOW to BandHslAdjustment(deltaHue = -55f, deltaSat = 0.35f, deltaLum = 0.05f),
            ColorBand.GREEN to BandHslAdjustment(deltaHue = -130f, deltaSat = 0.55f, deltaLum = 0.10f),
            ColorBand.CYAN to BandHslAdjustment(deltaHue = 20f, deltaSat = 0.25f, deltaLum = -0.12f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -6f, deltaSat = 0.35f, deltaLum = -0.20f)
        ),
        accentHex = 0xFFEF4444L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "IR 590nm Gold (R↔B)",
        kelvin = 2800f,
        tint = 5f,
        contrast = 1.12f,
        saturation = 1.25f,
        channelSwap = true,
        colorBands = buildBandPreset(
            ColorBand.ORANGE to BandHslAdjustment(deltaHue = 12f, deltaSat = 0.25f, deltaLum = 0.08f),
            ColorBand.BLUE to BandHslAdjustment(deltaHue = -8f, deltaSat = 0.30f, deltaLum = -0.10f)
        ),
        accentHex = 0xFFF5A623L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "720nm B&W IR",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.26f,
        saturation = 0.50f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(0f, -1.0f, 0.05f),
            ColorBand.ORANGE to BandHslAdjustment(0f, -1.0f, 0.15f),
            ColorBand.YELLOW to BandHslAdjustment(0f, -1.0f, 0.45f),
            ColorBand.GREEN to BandHslAdjustment(0f, -1.0f, 0.55f),
            ColorBand.CYAN to BandHslAdjustment(0f, -1.0f, -0.40f),
            ColorBand.BLUE to BandHslAdjustment(0f, -1.0f, -0.55f),
            ColorBand.PURPLE to BandHslAdjustment(0f, -1.0f, -0.20f),
            ColorBand.MAGENTA to BandHslAdjustment(0f, -1.0f, 0.0f)
        ),
        accentHex = 0xFFE2E8F0L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Teal & Orange",
        kelvin = 5600f,
        tint = -4f,
        contrast = 1.12f,
        saturation = 1.10f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(10f, 0.15f, 0f),
            ColorBand.ORANGE to BandHslAdjustment(-4f, 0.25f, 0.08f),
            ColorBand.YELLOW to BandHslAdjustment(-22f, 0.10f, 0f),
            ColorBand.GREEN to BandHslAdjustment(45f, -0.25f, -0.12f),
            ColorBand.CYAN to BandHslAdjustment(5f, 0.25f, -0.05f),
            ColorBand.BLUE to BandHslAdjustment(-22f, 0.25f, -0.15f)
        ),
        accentHex = 0xFF2DD4BFL,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Cyberpunk Neon",
        kelvin = 4400f,
        tint = 28f,
        contrast = 1.18f,
        saturation = 1.25f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(-25f, 0.35f, 0.05f),
            ColorBand.GREEN to BandHslAdjustment(55f, 0.20f, -0.10f),
            ColorBand.BLUE to BandHslAdjustment(-30f, 0.45f, 0.05f),
            ColorBand.PURPLE to BandHslAdjustment(22f, 0.50f, 0.10f),
            ColorBand.MAGENTA to BandHslAdjustment(10f, 0.45f, 0.12f)
        ),
        accentHex = 0xFFE84393L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Sin City Crimson",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.24f,
        saturation = 1.05f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.RED to BandHslAdjustment(0f, 0.55f, 0.05f),
            ColorBand.ORANGE to BandHslAdjustment(0f, -1.0f, 0f),
            ColorBand.YELLOW to BandHslAdjustment(0f, -1.0f, 0f),
            ColorBand.GREEN to BandHslAdjustment(0f, -1.0f, 0f),
            ColorBand.CYAN to BandHslAdjustment(0f, -1.0f, 0f),
            ColorBand.BLUE to BandHslAdjustment(0f, -1.0f, -0.10f),
            ColorBand.PURPLE to BandHslAdjustment(0f, -1.0f, 0f),
            ColorBand.MAGENTA to BandHslAdjustment(0f, -1.0f, 0f)
        ),
        accentHex = 0xFFDC2626L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Golden Hour Film",
        kelvin = 6600f,
        tint = 6f,
        contrast = 1.06f,
        saturation = 1.12f,
        channelSwap = false,
        colorBands = buildBandPreset(
            ColorBand.ORANGE to BandHslAdjustment(4f, 0.25f, 0.10f),
            ColorBand.YELLOW to BandHslAdjustment(-12f, 0.20f, 0.08f),
            ColorBand.GREEN to BandHslAdjustment(-25f, -0.15f, -0.05f),
            ColorBand.BLUE to BandHslAdjustment(-10f, -0.15f, -0.05f)
        ),
        accentHex = 0xFFF97316L,
        isBuiltIn = true
    ),
    CameraPreset(
        name = "Natural / Neutral",
        kelvin = 5500f,
        tint = 0f,
        contrast = 1.00f,
        saturation = 1.00f,
        channelSwap = false,
        colorBands = ColorBandsConfig(),
        accentHex = 0xFF22C55EL,
        isBuiltIn = true
    )
)

