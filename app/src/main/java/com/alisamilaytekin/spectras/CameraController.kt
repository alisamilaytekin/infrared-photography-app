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
import android.graphics.RectF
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

// Ölçüm kutusu boyutu için tek seçimli (radio) değerler
internal enum class MeteringBoxSize(val norm: Float) {
    KUCUK(0.18f),
    ORTA(0.32f),
    BUYUK(0.55f)
}

internal enum class ExposureMeteringMode { FULL_SCREEN, BOX_SPOT }

internal class CameraHolder {
    var activeCameraId: String? = null
    var device: CameraDevice? = null
    var session: CameraCaptureSession? = null
    var previewBuilder: CaptureRequest.Builder? = null
    var imageReader: ImageReader? = null
    var activeSurface: Surface? = null
    @Volatile var activeSurfaceTexture: SurfaceTexture? = null
    var isOpening: Boolean = false
    var isDisposed: Boolean = false

    @Volatile var useFrontCamera: Boolean = false
    @Volatile var mirrorFrontCamera: Boolean = false
    @Volatile var hasFlash: Boolean = false
    @Volatile var flashMode: FlashMode = FlashMode.OFF
    @Volatile var availableAeModes: IntArray = intArrayOf()
    @Volatile var lastAeState: Int = CaptureResult.CONTROL_AE_STATE_INACTIVE
    @Volatile var flashPrecaptureActive: Boolean = false
    @Volatile var flashPrecaptureSawActiveState: Boolean = false
    @Volatile var flashPrecaptureStartMs: Long = 0L
    @Volatile var pendingFlashCaptureRunner: (() -> Unit)? = null
    @Volatile var pendingTorchFallbackActive: Boolean = false

    @Volatile var selectedResolution: Size? = null
    @Volatile var sortedJpegSizes: List<Size> = emptyList()
    @Volatile var hardwareLevel: Int = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED
    @Volatile var preferredFpsRange: Range<Int>? = null
    @Volatile var availableFpsRanges: Array<Range<Int>> = emptyArray()
    @Volatile var supportsOis: Boolean = false
    @Volatile var supportsVideoEis: Boolean = false
    @Volatile var stabilizationEnabled: Boolean = true
    @Volatile var deviceOrientationDegrees: Int = -1
    @Volatile var displayRotationDeg: Int = 0
    @Volatile var cameraErrorRetryCount: Int = 0
    @Volatile var activePreviewSize: Size? = null
    @Volatile var activeSensorOrientation: Int = 90
    @Volatile var activeSensorArray: Rect? = null
    @Volatile var maxAeRegions: Int = 0
    @Volatile var previewFallbackLevel: Int = 0
    @Volatile var isTakingPhoto: Boolean = false
    @Volatile var isVideoMode: Boolean = false
    @Volatile var videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P
    @Volatile var videoCodec: VideoCodecOption = VideoCodecOption.H264
    @Volatile var videoFps: VideoFpsOption = VideoFpsOption.FPS_30
    @Volatile var supportedVideoFpsOptions: List<VideoFpsOption> = listOf(VideoFpsOption.FPS_30)
    @Volatile var supports4kVideo: Boolean = false
    @Volatile var isClosingDevice: Boolean = false
    var pendingReopenSurfaceTexture: SurfaceTexture? = null
    var cameraGeneration: Int = 0

    @Volatile var lastHardwareGains: RggbChannelVector = RggbChannelVector(1.5f, 1.0f, 1.0f, 1.5f)
    @Volatile var hasRealHardwareGains: Boolean = false
    @Volatile var lastAwbState: Int = CaptureResult.CONTROL_AWB_STATE_INACTIVE
    @Volatile var lastAutoColorTransform: ColorSpaceTransform? = null
    @Volatile var hasRealAutoTransform: Boolean = false
    @Volatile var lastNativeTonemapCurve: TonemapCurve? = null
    @Volatile var lastTelemetryUpdateMs: Long = 0L
    @Volatile var supportedTonemapModes: IntArray = intArrayOf()
    @Volatile var availableAfModes: IntArray = intArrayOf()
    @Volatile var availableEdgeModes: IntArray = intArrayOf()
    @Volatile var availableNoiseReductionModes: IntArray = intArrayOf()
    @Volatile var availableHotPixelModes: IntArray = intArrayOf()
    @Volatile var availableSceneModes: IntArray = intArrayOf()
    @Volatile var processZeroEnabled: Boolean = false
    @Volatile var maxTonemapCurvePoints: Int = 33
    @Volatile var aeCompensationRange: Range<Int> = Range(0, 0)
    @Volatile var aeCompensationStep: Float = 0.5f

    // Synchronized snapshot of current user settings for async Camera2 callbacks
    @Volatile var currentAutoMode: Boolean = true
    @Volatile var currentKelvin: Float = 5500f
    @Volatile var currentTint: Float = 0f
    @Volatile var currentContrast: Float = DEFAULT_CONTRAST
    @Volatile var currentSaturation: Float = DEFAULT_SATURATION
    @Volatile var currentExposureEv: Int = 0
    @Volatile var currentMeteringMode: ExposureMeteringMode = ExposureMeteringMode.FULL_SCREEN
    @Volatile var currentExposureBoxNorm: Offset = Offset(0.5f, 0.5f)
    @Volatile var currentExposureBoxSizeNorm: Float = 0.32f
    @Volatile var currentTargetedColor: TargetedColorConfig = TargetedColorConfig()
    @Volatile var currentColorBands: ColorBandsConfig = ColorBandsConfig()
    @Volatile var currentLookGrade: LookGradeParams = LookGradeParams()
    @Volatile var currentExperienceMode: ExperienceMode = ExperienceMode.COLOR_SWAP
    @Volatile var currentChannelSwap: Boolean = false
    @Volatile var currentAeLock: Boolean = false

    // Mercek / yakınlaştırma, manuel odak ve RAW/DNG durumu
    @Volatile var zoomRange: Range<Float> = Range(1f, 1f)
    @Volatile var currentZoomRatio: Float = 1f
    @Volatile var supportsManualFocus: Boolean = false
    @Volatile var minFocusDistance: Float = 0f
    @Volatile var focusDistanceCalibrated: Boolean = false
    @Volatile var manualFocusActive: Boolean = false
    @Volatile var manualFocusDiopters: Float = 0f
    @Volatile var supportsRaw: Boolean = false
    @Volatile var rawSize: Size? = null
    @Volatile var rawCaptureEnabled: Boolean = false
    var rawImageReader: ImageReader? = null
    @Volatile var lastStillCaptureResult: TotalCaptureResult? = null

    // Hardware Manual Sensor (ISO & Shutter Speed / Long Exposure) + 3D .cube LUT state
    @Volatile var supportsManualSensor: Boolean = false
    @Volatile var isoRange: Range<Int> = Range(100, 3200)
    @Volatile var shutterRangeNs: Range<Long> = Range(250_000L, 1_000_000_000L)
    @Volatile var maxFrameDurationNs: Long = 1_000_000_000L
    @Volatile var manualExposureActive: Boolean = false
    @Volatile var manualIso: Int = 100
    @Volatile var manualShutterNs: Long = 8_000_000L
    @Volatile var currentActiveLut: CubeLutData? = null
    @Volatile var currentLutIntensity: Float = 1f
}

internal fun formatMegapixels(size: Size): String {
    val mp = (size.width.toLong() * size.height.toLong()) / 1_000_000.0
    return when {
        mp >= 9.95 -> "${mp.roundToInt()}MP"
        mp >= 1.0 -> "${"%.1f".format(Locale.US, mp)}MP"
        else -> "${"%.2f".format(Locale.US, mp)}MP"
    }
}

internal tailrec fun gcdInt(a: Int, b: Int): Int = if (b == 0) a else gcdInt(b, a % b)

internal fun formatAspectRatioTag(size: Size): String {
    if (size.height <= 0) return ""
    val r = size.width.toFloat() / size.height.toFloat()
    return when {
        abs(r - 4f / 3f) < 0.035f -> "4:3"
        abs(r - 16f / 9f) < 0.04f -> "16:9"
        abs(r - 1f) < 0.035f -> "1:1"
        abs(r - 3f / 2f) < 0.035f -> "3:2"
        abs(r - 5f / 4f) < 0.035f -> "5:4"
        abs(r - 18f / 9f) < 0.06f -> "18:9"
        abs(r - 20f / 9f) < 0.06f -> "20:9"
        abs(r - 21f / 9f) < 0.06f -> "21:9"
        else -> {
            val g = gcdInt(size.width, size.height).coerceAtLeast(1)
            val rw = size.width / g
            val rh = size.height / g
            if (rw <= 25 && rh <= 25) "$rw:$rh" else "${"%.2f".format(Locale.US, r)}:1"
        }
    }
}

internal fun collectJpegOutputSizes(map: StreamConfigurationMap): List<Size> {
    val standard = try {
        map.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
    } catch (_: Throwable) {
        emptyList()
    }
    val highRes = try {
        map.getHighResolutionOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
    } catch (_: Throwable) {
        emptyList()
    }
    return (standard + highRes).distinctBy { it.width to it.height }
}

internal fun choosePreviewSize(
    previewSizes: Array<Size>,
    targetJpeg: Size,
    fallbackTier: Int
): Size {
    val targetRatio = targetJpeg.width.toFloat() / targetJpeg.height.coerceAtLeast(1).toFloat()
    val matching = previewSizes.filter {
        it.height > 0 && abs((it.width.toFloat() / it.height.toFloat()) - targetRatio) <= 0.03f
    }
    val candidates = matching.ifEmpty { previewSizes.toList() }

    // Android 13+: keep full 1920x1088 crisp preview.
    // Android 12 and below (GLES2 shader path): cap tier 0 to 1280x960 (~56% less GPU fill-rate = 2x+ FPS)
    // while still capturing full-resolution JPEG/RAW photos.
    val preTiramisu = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    val (maxLong, maxPixels) = when (fallbackTier) {
        0 -> if (preTiramisu) 1280 to (1280L * 960L) else 1920 to (1920L * 1088L)
        1 -> if (preTiramisu) 960 to (960L * 720L) else 1280 to (1280L * 960L)
        else -> 800 to (800L * 600L)
    }

    return candidates
        .filter { maxOf(it.width, it.height) <= maxLong && (it.width.toLong() * it.height.toLong()) <= maxPixels }
        .maxByOrNull { it.width.toLong() * it.height.toLong() }
        ?: candidates.minByOrNull { it.width.toLong() * it.height.toLong() }
        ?: previewSizes.minByOrNull { it.width.toLong() * it.height.toLong() }
        ?: targetJpeg
}

internal fun cameraSupports4kStream(previewSizes: Array<Size>): Boolean {
    return previewSizes.any { maxOf(it.width, it.height) >= 3840 && minOf(it.width, it.height) >= 2160 }
}

internal fun chooseVideoPreviewSize(
    previewSizes: Array<Size>,
    quality: VideoQualityOption,
    fallbackTier: Int
): Size {
    val target16x9 = 16f / 9f
    val matching16x9 = previewSizes.filter {
        it.height > 0 && abs((it.width.toFloat() / it.height.toFloat()) - target16x9) <= 0.04f
    }
    val pool = matching16x9.ifEmpty { previewSizes.toList() }

    val (maxLong, maxShort) = when {
        quality == VideoQualityOption.UHD_4K && fallbackTier == 0 -> 3840 to 2160
        quality == VideoQualityOption.UHD_4K && fallbackTier == 1 -> 2560 to 1440
        fallbackTier == 0 -> 1920 to 1080
        fallbackTier == 1 -> 1280 to 720
        else -> 960 to 540
    }

    val exactTarget = pool.firstOrNull {
        maxOf(it.width, it.height) == maxLong && minOf(it.width, it.height) == maxShort
    }
    if (exactTarget != null) return exactTarget

    return pool
        .filter { maxOf(it.width, it.height) <= maxLong && minOf(it.width, it.height) <= maxShort }
        .maxByOrNull { it.width.toLong() * it.height.toLong() }
        ?: pool.minByOrNull { it.width.toLong() * it.height.toLong() }
        ?: previewSizes.first()
}

internal fun displayRotationToDegrees(surfaceRotation: Int): Int {
    return when (surfaceRotation) {
        1 -> 90   // Surface.ROTATION_90
        2 -> 180  // Surface.ROTATION_180
        3 -> 270  // Surface.ROTATION_270
        else -> 0 // Surface.ROTATION_0
    }
}

internal fun computeEffectivePreviewAspectRatio(
    previewWidth: Int,
    previewHeight: Int,
    sensorOrientation: Int,
    displayRotationDeg: Int
): Float {
    val normSensor = ((sensorOrientation % 360) + 360) % 360
    val normDisp = ((displayRotationDeg % 360) + 360) % 360
    val sensorSwapped = (normSensor == 90 || normSensor == 270)
    val displaySwapped = (normDisp == 90 || normDisp == 270)
    val totalSwapped = sensorSwapped != displaySwapped
    val effW = (if (totalSwapped) previewHeight else previewWidth).coerceAtLeast(1).toFloat()
    val effH = (if (totalSwapped) previewWidth else previewHeight).coerceAtLeast(1).toFloat()
    return (effW / effH).coerceIn(0.4f, 2.5f)
}

internal fun computeCaptureJpegOrientation(
    sensorOrientation: Int,
    deviceOrientationDeg: Int,
    displayRotationDeg: Int,
    isFrontCamera: Boolean
): Int {
    val normSensor = ((sensorOrientation % 360) + 360) % 360
    return if (deviceOrientationDeg >= 0) {
        val normDev = ((deviceOrientationDeg % 360) + 360) % 360
        if (isFrontCamera) {
            (normSensor - normDev + 360) % 360
        } else {
            (normSensor + normDev) % 360
        }
    } else {
        val normDisp = ((displayRotationDeg % 360) + 360) % 360
        if (isFrontCamera) {
            (normSensor + normDisp) % 360
        } else {
            (normSensor - normDisp + 360) % 360
        }
    }
}

internal fun applyPreviewTransform(
    view: TextureView,
    previewSize: Size?,
    sensorOrientation: Int,
    displayRotationDeg: Int = 0
) {
    if (previewSize == null || view.width <= 0 || view.height <= 0 || previewSize.height <= 0 || previewSize.width <= 0) {
        view.setTransform(null)
        return
    }
    val normDisp = ((displayRotationDeg % 360) + 360) % 360
    val normSensor = ((sensorOrientation % 360) + 360) % 360
    val swapped = (normSensor == 90 || normSensor == 270)
    val naturalW = (if (swapped) previewSize.height else previewSize.width).toFloat()
    val naturalH = (if (swapped) previewSize.width else previewSize.height).toFloat()
    if (naturalW <= 0f || naturalH <= 0f) {
        view.setTransform(null)
        return
    }
    val viewW = view.width.toFloat()
    val viewH = view.height.toFloat()
    val cx = viewW / 2f
    val cy = viewH / 2f
    val matrix = Matrix()
    if (normDisp == 90 || normDisp == 270) {
        val viewRect = RectF(0f, 0f, viewW, viewH)
        val bufferRect = RectF(0f, 0f, naturalW, naturalH)
        bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(viewH / naturalW, viewW / naturalH)
        matrix.postScale(scale, scale, cx, cy)
        matrix.postRotate(if (normDisp == 90) -90f else 90f, cx, cy)
        view.setTransform(matrix)
    } else {
        val viewRatio = viewW / viewH
        val bufRatio = naturalW / naturalH
        if (abs(viewRatio - bufRatio) > 0.015f) {
            val (scaleX, scaleY) = if (viewRatio < bufRatio) {
                (bufRatio / viewRatio) to 1f
            } else {
                1f to (viewRatio / bufRatio)
            }
            matrix.setScale(scaleX, scaleY, cx, cy)
        }
        if (normDisp == 180) {
            matrix.postRotate(180f, cx, cy)
        }
        if (matrix.isIdentity) {
            view.setTransform(null)
        } else {
            view.setTransform(matrix)
        }
    }
}

internal fun readExifOrientation(bytes: ByteArray, cacheDir: File): Int {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        try {
            return ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
        }
    }
    var tempFile: File? = null
    return try {
        tempFile = File.createTempFile("kameras_in_", ".jpg", cacheDir)
        FileOutputStream(tempFile).use { it.write(bytes) }
        ExifInterface(tempFile.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    } finally {
        try { tempFile?.delete() } catch (_: Exception) {}
    }
}

internal fun jpegDegreesToExifOrientation(degrees: Int): Int {
    return when (((degrees % 360) + 360) % 360) {
        90 -> ExifInterface.ORIENTATION_ROTATE_90
        180 -> ExifInterface.ORIENTATION_ROTATE_180
        270 -> ExifInterface.ORIENTATION_ROTATE_270
        else -> ExifInterface.ORIENTATION_NORMAL
    }
}

internal val PRESERVED_EXIF_TAGS = arrayOf(
    "Make",
    "Model",
    "DateTime",
    "DateTimeOriginal",
    "DateTimeDigitized",
    "ExposureTime",
    "FNumber",
    "ISOSpeedRatings",
    "FocalLength",
    "WhiteBalance",
    "Flash",
    "ApertureValue",
    "ShutterSpeedValue",
    "ExposureBiasValue",
    "GPSLatitude",
    "GPSLatitudeRef",
    "GPSLongitude",
    "GPSLongitudeRef",
    "GPSAltitude",
    "GPSAltitudeRef",
    "GPSTimeStamp",
    "GPSDateStamp"
)

internal fun writeExifToFile(
    destFile: File,
    exifOrientation: Int,
    sourceExifBytes: ByteArray?,
    presetRecipeComment: String? = null
) {
    try {
        val dst = ExifInterface(destFile.absolutePath)
        var changed = false
        if (sourceExifBytes != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                val src = ExifInterface(sourceExifBytes.inputStream())
                for (tag in PRESERVED_EXIF_TAGS) {
                    val v = src.getAttribute(tag)
                    if (v != null) {
                        dst.setAttribute(tag, v)
                        changed = true
                    }
                }
            } catch (_: Exception) {}
        }
        if (exifOrientation != ExifInterface.ORIENTATION_NORMAL) {
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString())
            changed = true
        }
        if (!presetRecipeComment.isNullOrBlank()) {
            dst.setAttribute(ExifInterface.TAG_USER_COMMENT, presetRecipeComment)
            dst.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, presetRecipeComment)
            changed = true
        }
        if (changed) {
            dst.saveAttributes()
        }
    } catch (_: Exception) {}
}

internal fun saveOutputToGallery(
    context: Context,
    rawBytes: ByteArray?,
    processedBitmap: Bitmap?,
    exifOrientation: Int,
    presetRecipeComment: String? = null,
    onSavedUri: ((Uri) -> Unit)? = null
): Boolean = saveOutputToGalleryWithExif(
    context = context,
    rawBytes = rawBytes,
    processedBitmap = processedBitmap,
    exifOrientation = exifOrientation,
    sourceExifBytes = null,
    presetRecipeComment = presetRecipeComment,
    onSavedUri = onSavedUri
)

internal fun saveOutputToGalleryWithExif(
    context: Context,
    rawBytes: ByteArray?,
    processedBitmap: Bitmap?,
    exifOrientation: Int,
    sourceExifBytes: ByteArray? = null,
    presetRecipeComment: String? = null,
    onSavedUri: ((Uri) -> Unit)? = null
): Boolean {
    var tempOut: File? = null
    var uri: Uri? = null
    return try {
        val timestamp = System.currentTimeMillis()
        val displayName = "SpectraS_$timestamp.jpg"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_TAKEN, timestamp)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/SpectraS")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val targetUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: return false
            uri = targetUri

            if (processedBitmap != null) {
                val outTemp = File.createTempFile("spectras_out_", ".jpg", context.cacheDir)
                tempOut = outTemp
                FileOutputStream(outTemp).use { fos ->
                    processedBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                    fos.flush()
                }
                writeExifToFile(outTemp, exifOrientation, sourceExifBytes, presetRecipeComment)
                val outStream = resolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("openOutputStream returned null")
                outStream.use { out ->
                    FileInputStream(outTemp).use { inp -> inp.copyTo(out) }
                    out.flush()
                }
            } else if (rawBytes != null) {
                val outStream = resolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("openOutputStream returned null")
                outStream.use { out ->
                    out.write(rawBytes)
                    out.flush()
                }
            } else {
                throw IllegalStateException("No image data to save")
            }

            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(targetUri, done, null, null)
            onSavedUri?.invoke(targetUri)
            true
        } else {
            // Android 5–9 (API 21–28): DCIM/SpectraS klasörüne doğrudan yazıp MediaScanner ile galeriye anında kaydet
            @Suppress("DEPRECATION")
            val dcimDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "SpectraS")
            if (!dcimDir.exists()) dcimDir.mkdirs()
            val outFile = File(dcimDir, displayName)

            if (processedBitmap != null) {
                FileOutputStream(outFile).use { fos ->
                    processedBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                    fos.flush()
                }
                writeExifToFile(outFile, exifOrientation, sourceExifBytes, presetRecipeComment)
            } else if (rawBytes != null) {
                FileOutputStream(outFile).use { fos ->
                    fos.write(rawBytes)
                    fos.flush()
                }
            } else {
                return false
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf("image/jpeg")
            ) { _, scannedUri ->
                if (scannedUri != null) {
                    onSavedUri?.invoke(scannedUri)
                }
            }
            true
        }
    } catch (e: Exception) {
        SpectraLog.e("CameraController", "Failed to save image to gallery", e)
        if (uri != null) {
            try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
        }
        false
    } finally {
        try { tempOut?.delete() } catch (_: Exception) {}
    }
}

/**
 * Evrensel RAW/DNG kayıt motoru (Android 5–15, Samsung / Xiaomi / Pixel / OnePlus / OPPO / Huawei uyumlu):
 * - DngCreator'a doğru EXIF yönünü işler (dikey fotoğraflar yan dönmez)
 * - API 29+ cihazlarda önce Images.Media, OEM reddederse Files.getContentUri("external") yedeğini kullanır
 * - API 21–28 cihazlarda DCIM/Kameras altına yazıp MediaScanner ile galeriye bildirir
 */
internal fun saveRawDngToGallery(
    context: Context,
    characteristics: CameraCharacteristics,
    result: TotalCaptureResult,
    rawImage: android.media.Image,
    jpegOrientationDegrees: Int
): Boolean {
    var uri: Uri? = null
    val timestamp = System.currentTimeMillis()
    val displayName = "RAW_$timestamp.dng"
    val exifOrientation = jpegDegreesToExifOrientation(jpegOrientationDegrees)

    fun writeDngToStream(out: java.io.OutputStream) {
        val dngCreator = DngCreator(characteristics, result)
        try {
            try {
                dngCreator.setOrientation(exifOrientation)
            } catch (_: Exception) {}
            try {
                dngCreator.setDescription("SpectraS Infrared RAW")
            } catch (_: Exception) {}
            dngCreator.writeImage(out, rawImage)
            out.flush()
        } finally {
            try { dngCreator.close() } catch (_: Exception) {}
        }
    }

    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val imgValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                put(MediaStore.Images.Media.DATE_TAKEN, timestamp)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/SpectraS")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            // Bazı OEM'ler DNG'yi Images.Media yerine Files koleksiyonunda kabul eder
            uri = try {
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imgValues)
            } catch (_: Exception) {
                null
            }
            if (uri == null) {
                val fileValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/SpectraS")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                uri = resolver.insert(MediaStore.Files.getContentUri("external"), fileValues)
            }
            val targetUri = uri ?: return false
            val outStream = resolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("openOutputStream returned null for DNG")
            outStream.use { out ->
                writeDngToStream(out)
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(targetUri, done, null, null)
            true
        } else {
            @Suppress("DEPRECATION")
            val dcimDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "SpectraS")
            if (!dcimDir.exists()) dcimDir.mkdirs()
            val outFile = File(dcimDir, displayName)
            FileOutputStream(outFile).use { fos ->
                writeDngToStream(fos)
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf("image/x-adobe-dng"),
                null
            )
            true
        }
    } catch (e: Exception) {
        SpectraLog.e("CameraController", "RAW/DNG save failed", e)
        if (uri != null) {
            try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
        }
        false
    }
}

// JPEG baytlarından EXIF yönü düzeltilmiş düşük bellekli küçük önizleme resmi üretir
internal fun decodeThumbnailFromBytes(bytes: ByteArray, cacheDir: File): Bitmap? {
    var raw: Bitmap? = null
    return try {
        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
        raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val orientation = readExifOrientation(bytes, cacheDir)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) {
            raw
        } else {
            val matrix = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated !== raw) raw.recycle()
            rotated
        }
    } catch (oom: OutOfMemoryError) {
        if (raw != null && !raw.isRecycled) raw.recycle()
        SpectraLog.w("CameraController", "Thumbnail decode OOM", oom)
        null
    } catch (t: Throwable) {
        if (raw != null && !raw.isRecycled) raw.recycle()
        SpectraLog.w("CameraController", "Thumbnail decode failed", t)
        null
    }
}

// Tüm üreticilerin (Samsung, Xiaomi, Pixel, OnePlus/OPPO, Huawei vb.) Galeri uygulamalarını 4 kademeli yedekle açar
internal fun openGallerySafely(context: Context, lastUri: Uri?): Boolean {
    val isVideoUri = lastUri != null && (
        lastUri.toString().contains("/video", ignoreCase = true) ||
            lastUri.toString().endsWith(".mp4", ignoreCase = true) ||
            (try { context.contentResolver.getType(lastUri)?.startsWith("video/") == true } catch (_: Throwable) { false })
        )
    val candidates = buildList<Intent> {
        if (lastUri != null) {
            add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(lastUri, if (isVideoUri) "video/*" else "image/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
        }
        add(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
            }
        )
        add(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
        add(
            Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
        )
    }
    for (intent in candidates) {
        try {
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        } catch (_: Exception) {
        }
    }
    return false
}

