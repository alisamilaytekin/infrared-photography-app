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
import android.hardware.display.DisplayManager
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
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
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
import androidx.lifecycle.viewmodel.compose.viewModel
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

internal data class CameraAdjustSnapshot(
    val kelvinValue: Float,
    val tintValue: Float,
    val exposureEvIndex: Int,
    val manualExposureActive: Boolean,
    val manualIso: Int,
    val manualShutterNs: Long,
    val aeLockEnabled: Boolean,
    val saturationValue: Float,
    val contrastValue: Float,
    val channelSwapEnabled: Boolean,
    val targetedColorConfig: TargetedColorConfig,
    val colorBandsConfig: ColorBandsConfig,
    val activeLookGrade: LookGradeParams,
    val selectedAestheticPreset: CameraPreset,
    val aestheticFilterStrength: Float,
    val activeLut: CubeLutData?,
    val lutIntensity: Float,
    val meteringMode: ExposureMeteringMode
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraScreen(
    hasCameraPermission: Boolean,
    incomingEditUri: Uri? = null,
    incomingEditNonce: Int = 0,
    onRegisterVolumeShutter: ((() -> Unit)?) -> Unit = {},
    onRequestCameraPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val cameraManager = remember { context.getSystemService<CameraManager>()!! }
    val holder = remember { CameraHolder() }
    val cameraThread = remember { HandlerThread("CameraThread").also { it.start() } }
    val cameraHandler = remember { Handler(cameraThread.looper) }
    val coroutineScope = rememberCoroutineScope()
    val appLocale = remember { Locale.getDefault() }
    var shownPreTiramisuHslNotice by remember { mutableStateOf(false) }

    val hasFrontCamera = remember {
        try {
            val ids = cameraManager.cameraIdList
            val hasBack = ids.any {
                try {
                    cameraManager.getCameraCharacteristics(it)
                        .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } catch (_: Exception) { false }
            }
            val hasFront = ids.any {
                try {
                    cameraManager.getCameraCharacteristics(it)
                        .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                } catch (_: Exception) { false }
            }
            hasBack && hasFront
        } catch (_: Exception) {
            false
        }
    }

    val sharedPrefs = remember { context.getSharedPreferences("CameraPresetsPrefs", Context.MODE_PRIVATE) }
    val studioSessionVm: StudioSessionViewModel = viewModel()
    val hasSavedCameraState = remember { sharedPrefs.getBoolean("camera_manual_state_saved_v1", false) }
    var experienceMode by remember {
        mutableStateOf(ExperienceMode.fromKey(sharedPrefs.getString("experience_mode", null)))
    }
    var cameraReady by remember { mutableStateOf(false) }
    var isStudioMode by remember { mutableStateOf(incomingEditUri != null || studioSessionVm.session.isActive) }
    val currentIsStudioMode by rememberUpdatedState(isStudioMode)
    var studioPhotoUri by remember { mutableStateOf<Uri?>(incomingEditUri) }
    var studioPhotoNonce by remember { mutableIntStateOf(incomingEditNonce) }
    var studioOpenPickerOnStart by remember { mutableStateOf(false) }
    var isAutoMode by remember {
        mutableStateOf(if (hasSavedCameraState) sharedPrefs.getBoolean("cam_is_auto_mode", true) else true)
    }
    var pendingProAutoSeed by remember { mutableStateOf(experienceMode == ExperienceMode.PRO && !hasSavedCameraState) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var mirrorFrontCamera by remember {
        mutableStateOf(sharedPrefs.getBoolean("mirror_front_camera", false))
    }
    var hasFlash by remember { mutableStateOf(false) }
    var flashMode by remember { mutableStateOf(FlashMode.OFF) }
    var channelSwapEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean("cam_channel_swap", false))
    }
    var aeLockEnabled by remember { mutableStateOf(false) }
    var kelvinValue by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("cam_kelvin", 5500f).coerceIn(KELVIN_MIN, KELVIN_MAX))
    }
    var tintValue by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("cam_tint", 0f).coerceIn(-100f, 100f))
    }
    var contrastValue by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("cam_contrast", DEFAULT_CONTRAST).coerceIn(0.5f, 2.0f))
    }
    var saturationValue by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("cam_saturation", DEFAULT_SATURATION).coerceIn(0f, 2.2f))
    }
    var exposureEvIndex by remember {
        mutableIntStateOf(sharedPrefs.getInt("cam_ev_index", 0))
    }
    var aeRange by remember { mutableStateOf(Range(0, 0)) }
    var aeStep by remember { mutableFloatStateOf(0.5f) }

    var liveAutoKelvin by remember { mutableFloatStateOf(5500f) }
    var liveAutoTint by remember { mutableFloatStateOf(0f) }

    var activeTab by remember { mutableStateOf(ControlTab.BD) }
    var activeWbSubSlider by remember { mutableStateOf(WbSubSlider.KELVIN) }
    var colorPanelMode by remember { mutableStateOf(ColorPanelMode.GENEL) }
    var activeColorSubSlider by remember { mutableStateOf(ColorSubSlider.DOYGUNLUK) }
    var activePointColorSubSlider by remember { mutableStateOf(PointColorSubSlider.TON) }
    var pipetteControlStyle by remember { mutableStateOf(PipetteControlStyle.TABLE) }
    var selectedColorBands by remember { mutableStateOf(setOf(ColorBand.RED)) }
    var isMultiBandMode by remember { mutableStateOf(false) }
    var activeBandSubSlider by remember { mutableStateOf(PointColorSubSlider.TON) }
    var colorBandsConfig by remember {
        val raw = sharedPrefs.getString("cam_color_bands_json", null)
        val restored = if (!raw.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(raw)
                val cz = jsonToColorZones(obj.optJSONObject("cz"))
                jsonArrayToColorBands(obj.optJSONArray("b"), cz)
            }.getOrNull()
        } else null
        mutableStateOf(restored ?: ColorBandsConfig())
    }
    var isDeckCollapsed by remember { mutableStateOf(true) }
    var isColorSubPanelOpen by remember { mutableStateOf(false) }
    var showCameraHistogram by remember { mutableStateOf(false) }
    var showQuickToolsDrawer by remember { mutableStateOf(false) }
    var showBottomToolsDeck by remember { mutableStateOf(false) }
    var isAnySliderDragging by remember { mutableStateOf(false) }
    var gridGuideMode by remember {
        mutableStateOf(GridGuideMode.fromKey(sharedPrefs.getString("grid_guide_mode", null)))
    }
    var focusPeakingEnabled by remember { mutableStateOf(true) }
    var focusLoupeEnabled by remember { mutableStateOf(false) }
    var focusLoupeZoom by remember { mutableFloatStateOf(2f) }
    var focusLoupeTargetNorm by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var focusLoupeBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var focusLoupeSharpness by remember { mutableFloatStateOf(0f) }
    var processZeroEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean("process_zero_enabled", false))
    }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showPresetsListDialog by remember { mutableStateOf(false) }
    var showResolutionDialog by remember { mutableStateOf(false) }
    var showResetAllDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    var highlightProtectionEnabled by remember { mutableStateOf(true) }
    var meteringMode by remember { mutableStateOf(ExposureMeteringMode.FULL_SCREEN) }
    var isExposureBoxPicking by remember { mutableStateOf(false) }
    var exposureBoxNorm by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var exposureBoxSizeNorm by remember { mutableFloatStateOf(MeteringBoxSize.ORTA.norm) }
    var measuredRegionBrightness by remember { mutableIntStateOf(128) }
    var liveHistogram by remember { mutableStateOf(ProHistogramData()) }
    var histogramDisplayMode by remember {
        mutableStateOf(HistogramDisplayMode.fromKey(sharedPrefs.getString("histogram_display_mode", null)))
    }

    // Ek özellik durumları: OTO karşılaştırma, zebra, su terazisi, zamanlayıcı ve ilk açılış rehberi
    var isComparingAuto by remember { mutableStateOf(false) }
    var showZebra by remember { mutableStateOf(false) }
    var zebraGrid by remember { mutableStateOf(BooleanArray(32 * 32)) }
    var showLevel by remember { mutableStateOf(false) }
    var levelAngleDeg by remember { mutableFloatStateOf(0f) }
    var timerSeconds by remember { mutableIntStateOf(0) }
    var timerCountdown by remember { mutableIntStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var availableZoomOptions by remember { mutableStateOf(listOf(1f)) }
    var supportsRaw by remember { mutableStateOf(false) }
    var rawEnabled by remember { mutableStateOf(false) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }
    var lastCapturedThumb by remember { mutableStateOf<ImageBitmap?>(null) }

    // Yalnızca kullanıcı bir ayarı değiştirdiğinde kısa süre gösterilen bildirim metni
    var statusBannerText by remember { mutableStateOf<String?>(null) }
    var statusBannerNonce by remember { mutableIntStateOf(0) }

    val availableResolutions = remember { mutableStateListOf<Size>() }
    var selectedResolution by remember { mutableStateOf<Size?>(null) }
    var cameraDiagSummary by remember { mutableStateOf("") }
    var supportsManualFocus by remember { mutableStateOf(false) }
    var minFocusDistance by remember { mutableFloatStateOf(0f) }
    var focusDistanceCalibrated by remember { mutableStateOf(false) }
    var manualFocusUiEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean("manual_focus_ui_enabled", false))
    }
    var manualFocusActive by remember { mutableStateOf(false) }
    var manualFocusSlider by remember { mutableFloatStateOf(1f) } // 0f = Macro, 1f = Infinity

    var isPickerActive by remember { mutableStateOf(false) }
    var isColorPipetteActive by remember { mutableStateOf(false) }
    var targetedColorConfig by remember {
        val raw = sharedPrefs.getString("cam_targeted_color_json", null)
        val restored = if (!raw.isNullOrBlank()) {
            runCatching { jsonToTargetedColor(JSONObject(raw)) }.getOrNull()
        } else null
        mutableStateOf(restored ?: TargetedColorConfig())
    }
    var pickedMarkerPos by remember { mutableStateOf<Offset?>(null) }

    var showColorSwapShowcase by remember {
        mutableStateOf(
            incomingEditUri == null &&
                !studioSessionVm.session.isActive &&
                !sharedPrefs.getBoolean("color_showcase_seen_v2", false)
        )
    }
    var showExperienceWelcome by remember {
        mutableStateOf(false)
    }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    val activeLanguage = remember { getSavedAppLanguage(context) }
    var selectedAestheticPreset by remember {
        val savedName = sharedPrefs.getString("cam_aesthetic_preset_name", null)
        val matched = if (!savedName.isNullOrBlank()) {
            AESTHETIC_PRESETS.firstOrNull { it.name == savedName }
        } else null
        mutableStateOf(matched ?: AESTHETIC_PRESETS.first())
    }
    var activeLookGrade by remember {
        val raw = sharedPrefs.getString("cam_look_grade_json", null)
        val restored = if (!raw.isNullOrBlank()) {
            runCatching { jsonToLookGrade(JSONObject(raw)) }.getOrNull()
        } else null
        mutableStateOf(restored ?: LookGradeParams())
    }
    var aestheticFilterStrength by remember {
        mutableFloatStateOf(sharedPrefs.getFloat("cam_aesthetic_strength", 1.0f).coerceIn(0f, 1.5f))
    }
    var aestheticSubSlider by remember { mutableStateOf(AestheticSubSlider.STRENGTH) }
    var focusBoxVisible by remember { mutableStateOf(false) }
    var focusBoxTriggerNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        isAutoMode,
        channelSwapEnabled,
        kelvinValue,
        tintValue,
        contrastValue,
        saturationValue,
        exposureEvIndex,
        colorBandsConfig,
        targetedColorConfig,
        selectedAestheticPreset,
        activeLookGrade,
        aestheticFilterStrength
    ) {
        delay(350L)
        sharedPrefs.edit {
            putBoolean("camera_manual_state_saved_v1", true)
            putBoolean("cam_is_auto_mode", isAutoMode)
            putBoolean("cam_channel_swap", channelSwapEnabled)
            putFloat("cam_kelvin", kelvinValue)
            putFloat("cam_tint", tintValue)
            putFloat("cam_contrast", contrastValue)
            putFloat("cam_saturation", saturationValue)
            putInt("cam_ev_index", exposureEvIndex)
            putFloat("cam_aesthetic_strength", aestheticFilterStrength)
            putString("cam_aesthetic_preset_name", selectedAestheticPreset.name)
            val bandsObj = JSONObject().apply {
                put("b", colorBandsToJsonArray(colorBandsConfig))
                if (colorBandsConfig.colorZones.isModified) {
                    put("cz", colorZonesToJson(colorBandsConfig.colorZones))
                }
            }
            putString("cam_color_bands_json", bandsObj.toString())
            putString("cam_targeted_color_json", targetedColorToJson(targetedColorConfig).toString())
            putString("cam_look_grade_json", lookGradeToJson(activeLookGrade).toString())
        }
    }

    fun readDisplayRotationDeg(): Int {
        val rot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            (context as? Activity)?.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService<WindowManager>())?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
        return displayRotationToDegrees(rot)
    }

    var displayRotationDeg by remember { mutableIntStateOf(readDisplayRotationDeg()) }
    val currentDisplayRotationDeg by rememberUpdatedState(displayRotationDeg)

    // Su terazisi açıkken cihazın eğimini ivmeölçerden düşük güçle okur
    DisposableEffect(showLevel) {
        if (!showLevel) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService<SensorManager>()
            val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            var smoothedAngle = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val (dx, dy) = when (currentDisplayRotationDeg) {
                        90 -> (-ay) to ax
                        180 -> (-ax) to (-ay)
                        270 -> ay to (-ax)
                        else -> ax to ay
                    }
                    val rawDeg = Math.toDegrees(atan2(dx.toDouble(), dy.toDouble())).toFloat()
                    smoothedAngle = smoothedAngle * 0.82f + rawDeg * 0.18f
                    levelAngleDeg = smoothedAngle.coerceIn(-45f, 45f)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            if (accel != null) {
                sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            }
            onDispose {
                sensorManager?.unregisterListener(listener)
            }
        }
    }
    val initialRatio = remember {
        val w = sharedPrefs.getInt("selected_res_w", -1)
        val h = sharedPrefs.getInt("selected_res_h", -1)
        if (w > 0 && h > 0) {
            computeEffectivePreviewAspectRatio(
                previewWidth = maxOf(w, h),
                previewHeight = minOf(w, h),
                sensorOrientation = 90,
                displayRotationDeg = displayRotationDeg
            )
        } else {
            if (displayRotationDeg == 90 || displayRotationDeg == 270) 4f / 3f else 3f / 4f
        }
    }
    var textureViewInstance by remember { mutableStateOf<TextureView?>(null) }
    val preTiramisuGlRenderer = remember { PreTiramisuGlPreviewRenderer() }
    val liveVideoRecorder = remember(preTiramisuGlRenderer) { LiveVideoRecorder(context, preTiramisuGlRenderer) }
    var isVideoMode by remember { mutableStateOf(false) }
    var videoQuality by remember {
        mutableStateOf(VideoQualityOption.fromKey(sharedPrefs.getString("video_quality", null)))
    }
    var videoCodec by remember {
        mutableStateOf(VideoCodecOption.fromKey(sharedPrefs.getString("video_codec", null)))
    }
    var videoFps by remember {
        mutableStateOf(VideoFpsOption.fromKey(sharedPrefs.getString("video_fps", null)))
    }
    var supportedVideoFpsOptions by remember { mutableStateOf(listOf(VideoFpsOption.FPS_30)) }
    var supportsOis by remember { mutableStateOf(false) }
    var supportsVideoEis by remember { mutableStateOf(false) }
    var stabilizationEnabled by remember {
        mutableStateOf(sharedPrefs.getBoolean("stabilization_enabled", true))
    }
    var supports4kVideo by remember { mutableStateOf(false) }
    val supportsHevcVideo = remember { isHevcEncoderSupported() }
    var isRecordingVideo by remember { mutableStateOf(false) }
    var isFinalizingVideo by remember { mutableStateOf(false) }
    var videoRecordSeconds by remember { mutableIntStateOf(0) }
    var videoMicEnabled by remember { mutableStateOf(true) }
    var lastCapturedIsVideo by remember { mutableStateOf(false) }
    var previewAspectRatio by remember { mutableFloatStateOf(initialRatio) }
    var surfaceGeneration by remember { mutableIntStateOf(0) }

    val configuration = LocalConfiguration.current
    fun syncDisplayRotationTransform() {
        val nextRot = readDisplayRotationDeg()
        displayRotationDeg = nextRot
        holder.displayRotationDeg = nextRot
        holder.activePreviewSize?.let { p ->
            val targetBase = if (!holder.isVideoMode && holder.selectedResolution != null) holder.selectedResolution!! else p
            previewAspectRatio = computeEffectivePreviewAspectRatio(
                previewWidth = targetBase.width,
                previewHeight = targetBase.height,
                sensorOrientation = holder.activeSensorOrientation,
                displayRotationDeg = nextRot
            )
        }
        textureViewInstance?.let { tv ->
            applyPreviewTransform(tv, holder.activePreviewSize, holder.activeSensorOrientation, nextRot)
        }
    }
    LaunchedEffect(configuration, displayRotationDeg) {
        syncDisplayRotationTransform()
    }
    DisposableEffect(context) {
        val dm = context.getSystemService<DisplayManager>()
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                mainHandler.post { syncDisplayRotationTransform() }
            }
        }
        dm?.registerDisplayListener(listener, mainHandler)
        onDispose {
            dm?.unregisterDisplayListener(listener)
        }
    }

    val shutterFlashAlpha = remember { Animatable(0f) }
    var isShutterPressed by remember { mutableStateOf(false) }

    val savedPresets = remember { mutableStateListOf<CameraPreset>() }
    var presetReloadNonce by remember { mutableIntStateOf(0) }
    val savedLuts = remember { mutableStateListOf<CubeLutData>() }
    var activeLut by remember { mutableStateOf<CubeLutData?>(null) }
    var lutIntensity by remember { mutableFloatStateOf(1f) }

    var splitWipeActive by remember { mutableStateOf(false) }
    var splitWipePos by remember { mutableFloatStateOf(0.50f) }

    var supportsManualSensor by remember { mutableStateOf(false) }
    var isoRange by remember { mutableStateOf(Range(100, 3200)) }
    var shutterRangeNs by remember { mutableStateOf(Range(250_000L, 1_000_000_000L)) }
    var exposureSubMode by remember { mutableStateOf(ExposureControlSubMode.AUTO_EV) }
    var manualExposureActive by remember { mutableStateOf(false) }
    var manualIso by remember { mutableIntStateOf(100) }
    var manualShutterNs by remember { mutableLongStateOf(8_000_000L) }
    var liveSensorIso by remember { mutableIntStateOf(100) }
    var liveSensorShutterNs by remember { mutableLongStateOf(8_000_000L) }

    fun showStatus(message: String) {
        Log.d("CameraScreen", message)
        statusBannerText = message
        statusBannerNonce++
    }

    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val imported = withContext(Dispatchers.IO) {
                    CubeLutEngine.importCubeFromUri(context, uri)
                }
                if (imported != null) {
                    savedLuts.add(0, imported)
                    activeLut = imported
                    lutIntensity = 1f
                    showStatus(resources.getString(R.string.status_lut_imported, imported.name))
                } else {
                    showStatus(resources.getString(R.string.status_lut_failed))
                }
            }
        }
    }

    val qrScanImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val scanned = withContext(Dispatchers.Default) {
                    PresetQrRecipeEngine.decodePresetFromUri(context, uri)
                }
                if (scanned != null) {
                    savedPresets.removeAll { it.name.equals(scanned.name, ignoreCase = true) }
                    savedPresets.add(0, scanned)
                    val arr = JSONArray()
                    savedPresets.forEach { p ->
                        arr.put(JSONObject().apply {
                            put("code", encodePresetShareCode(p))
                        })
                    }
                    sharedPrefs.edit { putString("presets_list_v2", arr.toString()) }
                    isAutoMode = false
                    kelvinValue = scanned.kelvin
                    tintValue = scanned.tint
                    contrastValue = scanned.contrast
                    saturationValue = scanned.saturation
                    channelSwapEnabled = scanned.channelSwap
                    colorBandsConfig = scanned.colorBands
                    activeLookGrade = scanned.lookGrade
                    targetedColorConfig = scanned.targetedColor
                    presetReloadNonce++
                    showPresetsListDialog = false
                    showStatus(resources.getString(R.string.status_qr_recipe_loaded, scanned.name))
                } else {
                    showStatus(resources.getString(R.string.status_qr_recipe_not_found))
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val loadedLuts = withContext(Dispatchers.IO) { CubeLutEngine.loadSavedLuts(context) }
        savedLuts.clear()
        savedLuts.addAll(loadedLuts)
    }

    LaunchedEffect(statusBannerNonce) {
        if (statusBannerText != null) {
            delay(1700)
            statusBannerText = null
        }
    }

    LaunchedEffect(pickedMarkerPos, isPickerActive, isColorPipetteActive) {
        if (pickedMarkerPos != null && !isPickerActive && !isColorPipetteActive) {
            delay(1600)
            pickedMarkerPos = null
        }
    }

    LaunchedEffect(isRecordingVideo) {
        if (!isRecordingVideo) {
            videoRecordSeconds = 0
            return@LaunchedEffect
        }
        videoRecordSeconds = 0
        while (isRecordingVideo) {
            delay(1000L)
            if (isRecordingVideo) videoRecordSeconds++
        }
    }

    LaunchedEffect(incomingEditNonce) {
        if (incomingEditUri != null) {
            studioPhotoUri = incomingEditUri
            studioPhotoNonce++
            isStudioMode = true
        }
    }

    var isMaskPreviewActive by remember { mutableStateOf(false) }
    var isProFineRangeExpanded by remember { mutableStateOf(false) }
    var activeColorSlotIndex by remember { mutableStateOf(0) }
    var smartPipetteMode by remember { mutableStateOf(SmartPipetteMode.PICK) }

    LaunchedEffect(targetedColorConfig.isActive, isStudioMode) {
        if (!targetedColorConfig.isActive || isStudioMode) {
            isMaskPreviewActive = false
            isProFineRangeExpanded = false
            activeColorSlotIndex = 0
            smartPipetteMode = SmartPipetteMode.PICK
        }
    }

    var textureSizeNonce by remember { mutableIntStateOf(0) }
    val cameraBackdropState = rememberLiveGlassBackdropState()

    LaunchedEffect(
        targetedColorConfig,
        colorBandsConfig,
        channelSwapEnabled,
        activeLookGrade,
        activeLut,
        lutIntensity,
        splitWipeActive,
        splitWipePos,
        experienceMode,
        isAutoMode,
        isComparingAuto,
        textureViewInstance,
        displayRotationDeg,
        textureSizeNonce,
        manualFocusUiEnabled,
        supportsManualFocus,
        manualFocusActive,
        focusPeakingEnabled,
        isVideoMode,
        videoQuality,
        videoCodec,
        videoFps,
        stabilizationEnabled,
        processZeroEnabled,
        isMaskPreviewActive,
        activeColorSlotIndex
    ) {
        val effectiveLookGrade = ProcessZeroEngine.resolveEffectiveLookGrade(activeLookGrade, processZeroEnabled)
        holder.currentTargetedColor = targetedColorConfig
        holder.currentColorBands = colorBandsConfig
        holder.currentChannelSwap = channelSwapEnabled
        holder.currentLookGrade = effectiveLookGrade
        holder.currentActiveLut = activeLut
        holder.currentLutIntensity = lutIntensity
        holder.currentExperienceMode = experienceMode
        holder.isVideoMode = isVideoMode
        holder.videoQuality = videoQuality
        holder.videoCodec = videoCodec
        holder.videoFps = videoFps
        holder.stabilizationEnabled = stabilizationEnabled
        val applyShaderInAuto = (experienceMode == ExperienceMode.AESTHETIC) ||
            (experienceMode == ExperienceMode.COLOR_SWAP) ||
            effectiveLookGrade.isActive ||
            activeLut != null
        val bypassShader = isComparingAuto || (isAutoMode && !applyShaderInAuto)
        val livePeaking = manualFocusUiEnabled && supportsManualFocus && manualFocusActive && focusPeakingEnabled
        updateTextureViewShader(
            view = textureViewInstance,
            config = targetedColorConfig,
            colorBands = colorBandsConfig,
            channelSwap = channelSwapEnabled,
            lookGrade = effectiveLookGrade,
            bypass = bypassShader,
            preTiramisuGlRenderer = preTiramisuGlRenderer,
            focusPeaking = livePeaking,
            forceGlPipeline = isVideoMode,
            activeLut = activeLut,
            lutIntensity = lutIntensity,
            splitWipePos = if (splitWipeActive) splitWipePos else -1f,
            maskPreview = isMaskPreviewActive,
            maskPreviewSlotIndex = activeColorSlotIndex,
            onBackdropRenderEffectUpdated = { cameraBackdropState.publishPreviewEffect(it) }
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && preTiramisuGlRenderer.isFailed && !shownPreTiramisuHslNotice && (!isAutoMode || applyShaderInAuto)) {
            val hasGrading = effectiveLookGrade.isActive || channelSwapEnabled || colorBandsConfig.hasAnyModification ||
                targetedColorConfig.hasEffect || activeLut != null
            if (hasGrading) {
                shownPreTiramisuHslNotice = true
                showStatus(resources.getString(R.string.status_pre_tiramisu_hsl))
            }
        }
    }

    KeepScreenOn(
        enabled = isRecordingVideo ||
            (hasCameraPermission && !isStudioMode && !showColorSwapShowcase && !showExperienceWelcome && !showSettingsDialog)
    )

    val liveFocusLoupeVisible = manualFocusUiEnabled &&
        supportsManualFocus &&
        manualFocusActive &&
        focusLoupeEnabled &&
        cameraReady &&
        !isStudioMode

    LaunchedEffect(liveFocusLoupeVisible, textureViewInstance) {
        if (!liveFocusLoupeVisible) {
            focusLoupeBitmap = null
            focusLoupeSharpness = 0f
            return@LaunchedEffect
        }
        while (true) {
            val view = textureViewInstance
            if (view != null && view.isAvailable && !holder.isTakingPhoto && view.width > 0 && view.height > 0) {
                val sampleW = (view.width / 2).coerceIn(240, 480)
                val sampleH = (view.height / 2).coerceIn(240, 640)
                val fullBmp = try {
                    view.getBitmap(sampleW, sampleH)
                } catch (_: Exception) {
                    null
                }
                if (fullBmp != null) {
                    val target = focusLoupeTargetNorm
                    val zoom = focusLoupeZoom
                    val sampled = withContext(Dispatchers.Default) {
                        try {
                            FocusLoupeMath.extractLoupeSample(
                                srcBitmap = fullBmp,
                                targetNormX = target.x,
                                targetNormY = target.y,
                                zoomFactor = zoom
                            )
                        } finally {
                            fullBmp.recycle()
                        }
                    }
                    if (sampled != null) {
                        val (croppedBmp, score) = sampled
                        focusLoupeBitmap = croppedBmp.asImageBitmap()
                        focusLoupeSharpness = score
                    }
                }
            }
            delay(60L)
        }
    }

    fun savePresetsToStorage() {
        val jsonArray = JSONArray()
        savedPresets.forEach { preset ->
            jsonArray.put(JSONObject().apply {
                put("name", preset.name)
                put("kelvin", preset.kelvin.toDouble())
                put("tint", preset.tint.toDouble())
                put("contrast", preset.contrast.toDouble())
                put("saturation", preset.saturation.toDouble())
                put("channelSwap", preset.channelSwap)
                if (preset.colorBands.hasAnyModification) {
                    val bandsArr = JSONArray()
                    preset.colorBands.bands.forEach { adj ->
                        bandsArr.put(JSONObject().apply {
                            put("h", adj.deltaHue.toDouble())
                            put("s", adj.deltaSat.toDouble())
                            put("l", adj.deltaLum.toDouble())
                        })
                    }
                    put("bands", bandsArr)
                }
                if (preset.lookGrade.isActive || preset.lookGrade.dateStampEnabled) {
                    put("lg", lookGradeToJson(preset.lookGrade))
                }
                if (preset.targetedColor.hasEffect) {
                    put("tc", targetedColorToJson(preset.targetedColor))
                }
            })
        }
        sharedPrefs.edit {
            putString("presets_list", jsonArray.toString())
            remove("presets_list_v2")
        }
    }

    fun loadPresets() {
        savedPresets.clear()
        val v2Str = sharedPrefs.getString("presets_list_v2", null)
        if (!v2Str.isNullOrBlank()) {
            try {
                val arr = JSONArray(v2Str)
                for (i in 0 until arr.length()) {
                    val code = arr.optJSONObject(i)?.optString("code").orEmpty()
                    decodePresetShareCode(code)?.let { savedPresets.add(it) }
                }
            } catch (_: Exception) {}
        }
        val jsonString = sharedPrefs.getString("presets_list", "[]") ?: "[]"
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val name = obj.getString("name")
                if (savedPresets.any { it.name.equals(name, ignoreCase = true) }) continue
                val bandsArr = obj.optJSONArray("bands")
                val bandsConfig = if (bandsArr != null && bandsArr.length() == 12) {
                    ColorBandsConfig(
                        List(12) { idx ->
                            val bObj = bandsArr.optJSONObject(idx)
                            BandHslAdjustment(
                                deltaHue = bObj?.optDouble("h", 0.0)?.toFloat() ?: 0f,
                                deltaSat = bObj?.optDouble("s", 0.0)?.toFloat() ?: 0f,
                                deltaLum = bObj?.optDouble("l", 0.0)?.toFloat() ?: 0f
                            )
                        }
                    )
                } else if (bandsArr != null && bandsArr.length() == 8) {
                    val legacyTargets = listOf(
                        ColorBand.RED, ColorBand.ORANGE, ColorBand.YELLOW, ColorBand.GREEN,
                        ColorBand.CYAN, ColorBand.BLUE, ColorBand.PURPLE, ColorBand.MAGENTA
                    )
                    val mapped = MutableList(12) { BandHslAdjustment() }
                    legacyTargets.forEachIndexed { legacyIdx, band ->
                        val bObj = bandsArr.optJSONObject(legacyIdx)
                        mapped[band.index] = BandHslAdjustment(
                            deltaHue = bObj?.optDouble("h", 0.0)?.toFloat() ?: 0f,
                            deltaSat = bObj?.optDouble("s", 0.0)?.toFloat() ?: 0f,
                            deltaLum = bObj?.optDouble("l", 0.0)?.toFloat() ?: 0f
                        )
                    }
                    val bridges = listOf(
                        Triple(ColorBand.LIME, ColorBand.YELLOW, ColorBand.GREEN),
                        Triple(ColorBand.EMERALD, ColorBand.GREEN, ColorBand.CYAN),
                        Triple(ColorBand.AZURE, ColorBand.CYAN, ColorBand.BLUE),
                        Triple(ColorBand.ROSE, ColorBand.MAGENTA, ColorBand.RED)
                    )
                    for ((mid, prev, next) in bridges) {
                        val a = mapped[prev.index]
                        val b = mapped[next.index]
                        if (a.isModified || b.isModified) {
                            mapped[mid.index] = BandHslAdjustment(
                                deltaHue = (a.deltaHue + b.deltaHue) * 0.5f,
                                deltaSat = (a.deltaSat + b.deltaSat) * 0.5f,
                                deltaLum = (a.deltaLum + b.deltaLum) * 0.5f
                            )
                        }
                    }
                    ColorBandsConfig(mapped)
                } else {
                    ColorBandsConfig()
                }
                savedPresets.add(
                    CameraPreset(
                        name = name,
                        kelvin = obj.getDouble("kelvin").toFloat(),
                        tint = obj.getDouble("tint").toFloat(),
                        contrast = obj.optDouble("contrast", DEFAULT_CONTRAST.toDouble()).toFloat(),
                        saturation = obj.optDouble("saturation", DEFAULT_SATURATION.toDouble()).toFloat(),
                        channelSwap = obj.optBoolean("channelSwap", false),
                        colorBands = bandsConfig,
                        lookGrade = jsonToLookGrade(obj.optJSONObject("lg")),
                        targetedColor = jsonToTargetedColor(obj.optJSONObject("tc"))
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(Unit) { loadPresets() }

    fun syncHolderSettings() {
        holder.currentAutoMode = isAutoMode
        holder.currentKelvin = kelvinValue
        holder.currentTint = tintValue
        holder.currentContrast = contrastValue
        holder.currentSaturation = saturationValue
        holder.currentExposureEv = exposureEvIndex
        holder.currentMeteringMode = meteringMode
        holder.currentExposureBoxNorm = exposureBoxNorm
        holder.currentExposureBoxSizeNorm = exposureBoxSizeNorm
        holder.currentTargetedColor = targetedColorConfig
        holder.currentColorBands = colorBandsConfig
        holder.currentLookGrade = ProcessZeroEngine.resolveEffectiveLookGrade(activeLookGrade, processZeroEnabled)
        holder.currentActiveLut = activeLut
        holder.currentLutIntensity = lutIntensity
        holder.currentExperienceMode = experienceMode
        holder.currentChannelSwap = channelSwapEnabled
        holder.currentAeLock = aeLockEnabled
        holder.currentZoomRatio = zoomRatio
        holder.stabilizationEnabled = stabilizationEnabled
        holder.videoFps = videoFps
        holder.manualExposureActive = !isAutoMode && supportsManualSensor && manualExposureActive
        holder.manualIso = manualIso
        holder.manualShutterNs = manualShutterNs
        holder.manualFocusActive = manualFocusUiEnabled && supportsManualFocus && manualFocusActive
        holder.manualFocusDiopters = if (minFocusDistance > 0f) {
            (minFocusDistance * (1f - manualFocusSlider).coerceIn(0f, 1f).pow(2f))
                .coerceIn(0f, minFocusDistance)
        } else 0f
        holder.rawCaptureEnabled = rawEnabled
        holder.processZeroEnabled = processZeroEnabled
        holder.flashMode = flashMode
        holder.useFrontCamera = useFrontCamera
        holder.mirrorFrontCamera = mirrorFrontCamera
    }

    fun applyCamera2Settings(
        builder: CaptureRequest.Builder,
        auto: Boolean,
        kVal: Float,
        tVal: Float,
        contrastVal: Float,
        saturationVal: Float,
        exposureEv: Int,
        meteringModeVal: ExposureMeteringMode,
        boxNorm: Offset,
        boxSizeNorm: Float,
        isStillCapture: Boolean = false,
        compatibilityFallback: Boolean = false
    ) {
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        val desiredFlash = if (holder.hasFlash) holder.flashMode else FlashMode.OFF
        val useManualSensor = !auto &&
            holder.manualExposureActive &&
            holder.supportsManualSensor &&
            !compatibilityFallback &&
            !(isStillCapture && (desiredFlash == FlashMode.ON || desiredFlash == FlashMode.AUTO))

        if (useManualSensor) {
            try {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                builder.set(
                    CaptureRequest.FLASH_MODE,
                    if (desiredFlash == FlashMode.TORCH) CaptureRequest.FLASH_MODE_TORCH
                    else CaptureRequest.FLASH_MODE_OFF
                )
                val clampedIso = holder.manualIso.coerceIn(holder.isoRange.lower, holder.isoRange.upper)
                val fullShutterNs = holder.manualShutterNs.coerceIn(holder.shutterRangeNs.lower, holder.shutterRangeNs.upper)
                // Keep viewfinder responsive up to 1/3s while giving full sensor exposure (1s–4s light trails) on still capture!
                val effectiveShutterNs = if (isStillCapture) {
                    fullShutterNs
                } else {
                    fullShutterNs.coerceAtMost(333_333_333L).coerceIn(holder.shutterRangeNs.lower, holder.shutterRangeNs.upper)
                }
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, clampedIso)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, effectiveShutterNs)
                val frameDur = effectiveShutterNs.coerceAtMost(holder.maxFrameDurationNs)
                if (frameDur > 0L) {
                    builder.set(CaptureRequest.SENSOR_FRAME_DURATION, frameDur)
                }
            } catch (_: Exception) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }
        } else {
            when (desiredFlash) {
                FlashMode.TORCH -> {
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                }
                FlashMode.AUTO -> {
                    if (holder.availableAeModes.contains(CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)) {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
                        builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                    } else {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                        builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                    }
                }
                FlashMode.ON -> {
                    if (holder.availableAeModes.contains(CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)) {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                        builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                    } else {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                        builder.set(
                            CaptureRequest.FLASH_MODE,
                            if (holder.pendingTorchFallbackActive) CaptureRequest.FLASH_MODE_TORCH
                            else CaptureRequest.FLASH_MODE_OFF
                        )
                    }
                }
                FlashMode.OFF -> {
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
            }
        }
        if (isStillCapture && !useManualSensor && (desiredFlash == FlashMode.ON || desiredFlash == FlashMode.AUTO)) {
            try {
                builder.set(
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE
                )
            } catch (_: Exception) {
            }
        }
        if (holder.manualFocusActive && holder.supportsManualFocus && !compatibilityFallback) {
            try {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    holder.manualFocusDiopters.coerceIn(0f, holder.minFocusDistance)
                )
            } catch (_: Exception) {
                when {
                    holder.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) -> {
                        builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    }
                    holder.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) -> {
                        builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                    }
                }
            }
        } else {
            when {
                holder.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) -> {
                    builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                }
                holder.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) -> {
                    builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                }
            }
        }
        if (!useManualSensor && holder.aeCompensationRange.upper > holder.aeCompensationRange.lower) {
            val clampedEv = exposureEv.coerceIn(holder.aeCompensationRange.lower, holder.aeCompensationRange.upper)
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, clampedEv)
        }
        try {
            val allowAeLock = !useManualSensor && !(isStillCapture && (desiredFlash == FlashMode.ON || desiredFlash == FlashMode.AUTO))
            builder.set(CaptureRequest.CONTROL_AE_LOCK, if (allowAeLock) holder.currentAeLock else false)
        } catch (_: Exception) {
        }
        // Keep optical ISP edge clarity & noise reduction active on both preview & still capture
        try {
            builder.set(
                CaptureRequest.EDGE_MODE,
                if (isStillCapture) CaptureRequest.EDGE_MODE_HIGH_QUALITY
                else CaptureRequest.EDGE_MODE_FAST
            )
            builder.set(
                CaptureRequest.NOISE_REDUCTION_MODE,
                if (isStillCapture) CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                else CaptureRequest.NOISE_REDUCTION_MODE_FAST
            )
        } catch (_: Exception) {
        }
        if (holder.maxAeRegions > 0 && !compatibilityFallback) {
            try {
                buildAeMeteringRegion(
                    activeArray = holder.activeSensorArray,
                    sensorOrientation = holder.activeSensorOrientation,
                    mode = meteringModeVal,
                    boxNorm = boxNorm,
                    boxSizeNorm = boxSizeNorm,
                    displayRotationDeg = holder.displayRotationDeg,
                    isFrontCamera = holder.useFrontCamera
                )?.let { rects ->
                    builder.set(CaptureRequest.CONTROL_AE_REGIONS, rects)
                }
            } catch (_: Exception) {
            }
        }
        // Mercek / yakınlaştırma oranı (Android 11+ CONTROL_ZOOM_RATIO + güvenli SCALER_CROP_REGION yedeği)
        val clampedZoom = holder.currentZoomRatio.coerceIn(holder.zoomRange.lower, holder.zoomRange.upper)
        var appliedZoomRatio = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, clampedZoom)
                appliedZoomRatio = true
            } catch (_: Exception) {
                appliedZoomRatio = false
            }
        }
        if (!appliedZoomRatio && clampedZoom > 1.01f) {
            holder.activeSensorArray?.let { active ->
                val cropW = (active.width() / clampedZoom).roundToInt().coerceAtLeast(1)
                val cropH = (active.height() / clampedZoom).roundToInt().coerceAtLeast(1)
                val dx = (active.width() - cropW) / 2
                val dy = (active.height() - cropH) / 2
                try {
                    builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(dx, dy, dx + cropW, dy + cropH))
                } catch (_: Exception) {
                }
            }
        }

        try {
            if (holder.stabilizationEnabled) {
                if (holder.isVideoMode && holder.supportsVideoEis) {
                    builder.set(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    )
                } else if (holder.supportsVideoEis) {
                    builder.set(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                    )
                }
                if (holder.supportsOis) {
                    builder.set(
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                    )
                }
            } else {
                if (holder.supportsVideoEis) {
                    builder.set(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                    )
                }
                if (holder.supportsOis) {
                    builder.set(
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
                    )
                }
            }
        } catch (_: Exception) {
        }

        if (!isStillCapture && !useManualSensor) {
            val targetFpsRange = if (holder.isVideoMode) {
                val wantFps = holder.videoFps.fps
                holder.availableFpsRanges.firstOrNull { r -> r.lower == wantFps && r.upper == wantFps }
                    ?: holder.availableFpsRanges.filter { r -> r.upper == wantFps }
                        .minByOrNull { r -> r.upper - r.lower }
                    ?: holder.availableFpsRanges.firstOrNull { r -> r.lower <= wantFps && r.upper >= wantFps }
                    ?: holder.preferredFpsRange
            } else {
                holder.preferredFpsRange
            }
            targetFpsRange?.let { fps ->
                try {
                    builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps)
                } catch (_: Exception) {
                }
            }
        }
        val effectiveCompatFallback = compatibilityFallback ||
            (holder.hardwareLevel == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY)

        if (auto) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            builder.set(
                CaptureRequest.COLOR_CORRECTION_MODE,
                if (isStillCapture) CaptureRequest.COLOR_CORRECTION_MODE_HIGH_QUALITY
                else CaptureRequest.COLOR_CORRECTION_MODE_FAST
            )
            builder.set(
                CaptureRequest.TONEMAP_MODE,
                if (isStillCapture) CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                else CaptureRequest.TONEMAP_MODE_FAST
            )
        } else if (effectiveCompatFallback) {
            // Safe legacy/LIMITED fallback if a HAL rejects manual transform matrix or tonemap curve
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_FAST)
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, kelvinToGains(kVal, tVal))
            builder.set(
                CaptureRequest.TONEMAP_MODE,
                if (isStillCapture) CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                else CaptureRequest.TONEMAP_MODE_FAST
            )
        } else {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(
                CaptureRequest.COLOR_CORRECTION_MODE,
                CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
            )
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, kelvinToGains(kVal, tVal))
            builder.set(
                CaptureRequest.COLOR_CORRECTION_TRANSFORM,
                buildColorTransform(holder.lastAutoColorTransform, saturationVal)
            )

            // When contrast is standard (~1.0), use HIGH_QUALITY hardware tone mapping so
            // the camera ISP's native dynamic range engine prevents whites from blowing out!
            if (contrastVal in 0.98f..1.02f) {
                builder.set(
                    CaptureRequest.TONEMAP_MODE,
                    if (isStillCapture) CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                    else CaptureRequest.TONEMAP_MODE_FAST
                )
            } else {
                val supportsContrastCurve =
                    holder.supportedTonemapModes.contains(CaptureRequest.TONEMAP_MODE_CONTRAST_CURVE) &&
                        holder.maxTonemapCurvePoints >= 2

                if (supportsContrastCurve) {
                    builder.set(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_CONTRAST_CURVE)
                    builder.set(
                        CaptureRequest.TONEMAP_CURVE,
                        buildContrastTonemapCurve(
                            contrast = contrastVal,
                            maxCurvePoints = holder.maxTonemapCurvePoints,
                            nativeCurve = holder.lastNativeTonemapCurve
                        )
                    )
                } else {
                    builder.set(
                        CaptureRequest.TONEMAP_MODE,
                        if (isStillCapture) CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                        else CaptureRequest.TONEMAP_MODE_FAST
                    )
                }
            }
        }

        if (holder.processZeroEnabled && !compatibilityFallback) {
            ProcessZeroEngine.applyCamera2Overrides(
                builder = builder,
                availableEdgeModes = holder.availableEdgeModes,
                availableNrModes = holder.availableNoiseReductionModes,
                availableHotPixelModes = holder.availableHotPixelModes,
                availableSceneModes = holder.availableSceneModes,
                supportedTonemapModes = holder.supportedTonemapModes,
                maxTonemapCurvePoints = holder.maxTonemapCurvePoints,
                allowCustomTonemapCurve = auto || (contrastVal in 0.98f..1.02f)
            )
        }
    }

    val captureCallback = remember {
        object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                s: CameraCaptureSession,
                r: CaptureRequest,
                result: TotalCaptureResult
            ) {
                val aeState = result[CaptureResult.CONTROL_AE_STATE]
                if (aeState != null) {
                    holder.lastAeState = aeState
                }
                if (holder.flashPrecaptureActive) {
                    val elapsed = System.currentTimeMillis() - holder.flashPrecaptureStartMs
                    if (aeState == CaptureResult.CONTROL_AE_STATE_PRECAPTURE ||
                        aeState == CaptureResult.CONTROL_AE_STATE_SEARCHING
                    ) {
                        holder.flashPrecaptureSawActiveState = true
                    }
                    val precaptureSettled =
                        (holder.flashPrecaptureSawActiveState &&
                            aeState != null &&
                            aeState != CaptureResult.CONTROL_AE_STATE_PRECAPTURE &&
                            aeState != CaptureResult.CONTROL_AE_STATE_SEARCHING) ||
                            (!holder.flashPrecaptureSawActiveState &&
                                elapsed >= 280L &&
                                (aeState == CaptureResult.CONTROL_AE_STATE_CONVERGED ||
                                    aeState == CaptureResult.CONTROL_AE_STATE_LOCKED)) ||
                            elapsed >= 1350L
                    if (precaptureSettled) {
                        val runner = synchronized(holder) {
                            if (holder.flashPrecaptureActive) {
                                holder.flashPrecaptureActive = false
                                holder.flashPrecaptureSawActiveState = false
                                val cb = holder.pendingFlashCaptureRunner
                                holder.pendingFlashCaptureRunner = null
                                cb
                            } else null
                        }
                        runner?.invoke()
                    }
                }
                result[CaptureResult.CONTROL_AWB_STATE]?.let { awbState ->
                    holder.lastAwbState = awbState
                }
                result[CaptureResult.COLOR_CORRECTION_GAINS]?.let { gains ->
                    if (gains.red.isFinite() && gains.blue.isFinite() && gains.red > 0.05f && gains.blue > 0.05f) {
                        holder.lastHardwareGains = gains
                        holder.hasRealHardwareGains = true
                    }
                    if (holder.currentAutoMode) {
                        val now = System.currentTimeMillis()
                        if (now - holder.lastTelemetryUpdateMs >= 250L) {
                            holder.lastTelemetryUpdateMs = now
                            val (estK, estT) = gainsToKelvinTint(gains)
                            mainHandler.post {
                                if (abs(liveAutoKelvin - estK) >= 15f) liveAutoKelvin = estK
                                if (abs(liveAutoTint - estT) >= 1f) liveAutoTint = estT
                            }
                        }
                    }
                }
                if (holder.currentAutoMode) {
                    result[CaptureResult.COLOR_CORRECTION_TRANSFORM]?.let { transform ->
                        holder.lastAutoColorTransform = transform
                        holder.hasRealAutoTransform = true
                    }
                } else if (holder.lastAutoColorTransform == null) {
                    result[CaptureResult.COLOR_CORRECTION_TRANSFORM]?.let { transform ->
                        holder.lastAutoColorTransform = transform
                    }
                }
                if (holder.currentAutoMode || holder.currentContrast in 0.98f..1.02f || holder.lastNativeTonemapCurve == null) {
                    result[CaptureResult.TONEMAP_CURVE]?.let { nativeCurve ->
                        if (isValidNativeTonemapCurve(nativeCurve)) {
                            holder.lastNativeTonemapCurve = nativeCurve
                        }
                    }
                }
                if (!holder.manualExposureActive) {
                    val sens = result[CaptureResult.SENSOR_SENSITIVITY]
                    val expNs = result[CaptureResult.SENSOR_EXPOSURE_TIME]
                    if (sens != null || expNs != null) {
                        mainHandler.post {
                            if (sens != null && sens > 0) liveSensorIso = sens
                            if (expNs != null && expNs > 0L) liveSensorShutterNs = expNs
                        }
                    }
                }
            }
        }
    }

    fun submitRepeatingRequest(session: CameraCaptureSession, builder: CaptureRequest.Builder): Boolean {
        return try {
            session.setRepeatingRequest(builder.build(), captureCallback, cameraHandler)
            true
        } catch (e: Exception) {
            SpectraLog.w("CameraScreen", "Primary repeating request failed, trying compatibility fallback", e)
            if (!holder.currentAutoMode) {
                try {
                    applyCamera2Settings(
                        builder = builder,
                        auto = false,
                        kVal = holder.currentKelvin,
                        tVal = holder.currentTint,
                        contrastVal = holder.currentContrast,
                        saturationVal = holder.currentSaturation,
                        exposureEv = holder.currentExposureEv,
                        meteringModeVal = holder.currentMeteringMode,
                        boxNorm = holder.currentExposureBoxNorm,
                        boxSizeNorm = holder.currentExposureBoxSizeNorm,
                        isStillCapture = false,
                        compatibilityFallback = true
                    )
                    session.setRepeatingRequest(builder.build(), captureCallback, cameraHandler)
                    return true
                } catch (e2: Exception) {
                    SpectraLog.e("CameraScreen", "Compatibility repeating request failed", e2)
                }
            }
            false
        }
    }

    fun updatePreviewSettings() {
        syncHolderSettings()
        val builder = holder.previewBuilder ?: return
        val session = holder.session ?: return
        applyCamera2Settings(
            builder = builder,
            auto = holder.currentAutoMode || isComparingAuto,
            kVal = holder.currentKelvin,
            tVal = holder.currentTint,
            contrastVal = holder.currentContrast,
            saturationVal = holder.currentSaturation,
            exposureEv = holder.currentExposureEv,
            meteringModeVal = holder.currentMeteringMode,
            boxNorm = holder.currentExposureBoxNorm,
            boxSizeNorm = holder.currentExposureBoxSizeNorm,
            isStillCapture = false
        )
        submitRepeatingRequest(session, builder)
    }

    LaunchedEffect(presetReloadNonce) {
        if (presetReloadNonce > 0) {
            updatePreviewSettings()
        }
    }

    fun measureAndApplyExposureMetering(applyEvAdjust: Boolean) {
        val view = textureViewInstance ?: return
        if (!view.isAvailable || view.width <= 0 || view.height <= 0) return
        val bmp = try { view.getBitmap(96, 96) } catch (_: Exception) { null } ?: return
        val captureZebra = showZebra
        coroutineScope.launch(Dispatchers.Default) {
            try {
                val stats = measureRegionLuminance(bmp, meteringMode, exposureBoxNorm, exposureBoxSizeNorm)
                val hist = computeProHistogramData(bmp, 48)
                val zGrid = if (captureZebra) computeZebraGrid(bmp, 32, 32) else null
                withContext(Dispatchers.Main) {
                    measuredRegionBrightness = stats.avgLuma.roundToInt()
                    liveHistogram = hist
                    if (zGrid != null) zebraGrid = zGrid

                    if (applyEvAdjust) {
                        // Donanımsal AE ölçüm bölgesi (CONTROL_AE_REGIONS) doğal pozlamayı yönetir.
                        // Karanlık/siyah nesneye dokunulduğunda yazılımsal EV sıçraması yapılmaz;
                        // yalnızca vurgu koruması açıkken gerçek yanma varsa yumuşak (-1 adım) koruma uygulanır.
                        if (highlightProtectionEnabled && aeRange.upper > aeRange.lower) {
                            if (stats.highlightRatio > 0.08f && stats.maxLuma > 242f && exposureEvIndex > aeRange.lower) {
                                exposureEvIndex = (exposureEvIndex - 1).coerceIn(aeRange.lower, aeRange.upper)
                            }
                        }
                        updatePreviewSettings()
                    }
                }
            } finally {
                bmp.recycle()
            }
        }
    }

    var isAutoCalibrating by remember { mutableStateOf(false) }

    fun runAutoCalibrate() {
        if (isAutoCalibrating || !cameraReady) return
        isAutoCalibrating = true
        coroutineScope.launch(Dispatchers.Main) {
            try {
                if (!holder.currentAutoMode) {
                    holder.lastAwbState = CaptureResult.CONTROL_AWB_STATE_INACTIVE
                    holder.hasRealHardwareGains = false
                    cameraHandler.post {
                        val builder = holder.previewBuilder ?: return@post
                        val session = holder.session ?: return@post
                        applyCamera2Settings(
                            builder = builder,
                            auto = true,
                            kVal = holder.currentKelvin,
                            tVal = holder.currentTint,
                            contrastVal = DEFAULT_CONTRAST,
                            saturationVal = DEFAULT_SATURATION,
                            exposureEv = holder.currentExposureEv,
                            meteringModeVal = holder.currentMeteringMode,
                            boxNorm = holder.currentExposureBoxNorm,
                            boxSizeNorm = holder.currentExposureBoxSizeNorm,
                            isStillCapture = false
                        )
                        submitRepeatingRequest(session, builder)
                    }
                }
                delay(180)
                for (attempt in 0 until 10) {
                    if (holder.lastAwbState == CaptureResult.CONTROL_AWB_STATE_CONVERGED ||
                        holder.lastAwbState == CaptureResult.CONTROL_AWB_STATE_LOCKED
                    ) {
                        break
                    }
                    delay(45)
                }

                val (finalK, finalT) = if (holder.hasRealHardwareGains) {
                    val (hwK, hwT) = gainsToKelvinTint(holder.lastHardwareGains)
                    hwK.coerceIn(KELVIN_MIN, KELVIN_MAX) to hwT.coerceIn(-100f, 100f)
                } else {
                    val view = textureViewInstance
                    val bmp = if (view != null && view.isAvailable && view.width > 0 && view.height > 0) {
                        try { view.getBitmap(240, 240) } catch (_: Exception) { null }
                    } else null
                    if (bmp != null) {
                        try {
                            val cal = withContext(Dispatchers.Default) {
                                autoCalibrateSceneFromPreview(bmp, kelvinToGains(kelvinValue, tintValue))
                            }
                            cal.kelvin to cal.tint
                        } finally {
                            bmp.recycle()
                        }
                    } else {
                        kelvinValue to tintValue
                    }
                }

                isPickerActive = false
                isExposureBoxPicking = false
                isAutoMode = false
                kelvinValue = finalK
                tintValue = finalT
                contrastValue = DEFAULT_CONTRAST
                saturationValue = DEFAULT_SATURATION
                updatePreviewSettings()
                measureAndApplyExposureMetering(applyEvAdjust = true)
                showStatus(resources.getString(R.string.status_auto_cal_fmt, finalK.toInt(), formatSigned(finalT)))
            } finally {
                isAutoCalibrating = false
            }
        }
    }

    fun runAutoContrast() {
        val view = textureViewInstance ?: return
        if (!view.isAvailable || view.width <= 0 || view.height <= 0) return
        val bmp = try { view.getBitmap(96, 96) } catch (_: Exception) { null } ?: return
        coroutineScope.launch(Dispatchers.Default) {
            try {
                val res = calculateAutoContrastFromPreview(bmp, aeStep, exposureEvIndex, aeRange)
                withContext(Dispatchers.Main) {
                    isAutoMode = false
                    activeColorSubSlider = ColorSubSlider.KONTRAST
                    contrastValue = res.recommendedContrast
                    if (res.recommendedEvIndexDelta != 0 && aeRange.upper > aeRange.lower) {
                        exposureEvIndex = (exposureEvIndex + res.recommendedEvIndexDelta).coerceIn(aeRange.lower, aeRange.upper)
                    }
                    updatePreviewSettings()
                    val formatted = String.format(appLocale, "%.2f", res.recommendedContrast)
                    showStatus(resources.getString(R.string.status_auto_contrast_fmt, formatted))
                }
            } finally {
                bmp.recycle()
            }
        }
    }

    var startCameraRef: ((SurfaceTexture) -> Unit)? = null

    /** Returns true when no open CameraDevice existed (so caller can reopen immediately without waiting for onClosed). */
    fun closeCameraInternal(releaseReader: Boolean = true, pendingReopen: SurfaceTexture? = null): Boolean {
        var closedWithoutActiveDevice = false
        var closeGenSnapshot = 0
        var hadDevice = false
        synchronized(holder) {
            holder.cameraGeneration += 1
            closeGenSnapshot = holder.cameraGeneration
            holder.isOpening = false
            holder.isTakingPhoto = false
            holder.flashPrecaptureActive = false
            holder.flashPrecaptureSawActiveState = false
            holder.pendingFlashCaptureRunner = null
            holder.pendingTorchFallbackActive = false
            if (pendingReopen != null) {
                holder.pendingReopenSurfaceTexture = pendingReopen
            }
            hadDevice = holder.device != null
            if (hadDevice) {
                holder.isClosingDevice = true
            } else {
                holder.isClosingDevice = false
            }
            try { holder.session?.close() } catch (_: Exception) {}
            holder.session = null
            try { holder.device?.close() } catch (_: Exception) {}
            holder.device = null
            holder.previewBuilder = null
            try { holder.activeSurface?.release() } catch (_: Exception) {}
            holder.activeSurface = null
            holder.activeSurfaceTexture = null
            if (releaseReader) {
                try { holder.imageReader?.close() } catch (_: Exception) {}
                holder.imageReader = null
                try { holder.rawImageReader?.close() } catch (_: Exception) {}
                holder.rawImageReader = null
            }
            if (!hadDevice && pendingReopen != null && !holder.isDisposed) {
                holder.pendingReopenSurfaceTexture = null
                closedWithoutActiveDevice = true
            }
        }
        if (hadDevice) {
            // Güvenlik zaman aşımı: bazı cihaz HAL'ları onClosed çağrısını geciktirir veya atlar;
            // 550 ms içinde onClosed gelmezse isClosingDevice kilidini açıp bekleyen yüzeyi başlat.
            cameraHandler.postDelayed({
                val pending = synchronized(holder) {
                    if (holder.isClosingDevice && holder.cameraGeneration == closeGenSnapshot) {
                        holder.isClosingDevice = false
                        val st = holder.pendingReopenSurfaceTexture
                        holder.pendingReopenSurfaceTexture = null
                        st
                    } else {
                        null
                    }
                }
                if (pending != null && !holder.isDisposed && !currentIsStudioMode) {
                    startCameraRef?.invoke(pending)
                }
            }, 550L)
        }
        mainHandler.post { cameraReady = false }
        return closedWithoutActiveDevice
    }

    @SuppressLint("MissingPermission")
    fun startCameraInternal(surfaceTexture: SurfaceTexture) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && surfaceTexture.isReleased) {
            return
        }
        val openGen = synchronized(holder) {
            if (holder.isDisposed || currentIsStudioMode) return
            if (holder.isClosingDevice || holder.isOpening) {
                // Açılış veya kapanış sürerken gelen yeni yüzeyi ASLA düşürme, kuyruğa al!
                holder.pendingReopenSurfaceTexture = surfaceTexture
                return
            }
            if (holder.device != null) return
            holder.isOpening = true
            holder.cameraGeneration += 1
            holder.cameraGeneration
        }

        try {
            val cameraIdList = cameraManager.cameraIdList
            if (cameraIdList.isEmpty()) {
                synchronized(holder) { holder.isOpening = false }
                return
            }
            val desiredFacing = if (holder.useFrontCamera) {
                CameraCharacteristics.LENS_FACING_FRONT
            } else {
                CameraCharacteristics.LENS_FACING_BACK
            }
            val preferredId = if (desiredFacing == CameraCharacteristics.LENS_FACING_BACK) "0" else "1"
            val matchingIds = cameraIdList.filter { id ->
                try {
                    val c = cameraManager.getCameraCharacteristics(id)
                    if (c.get(CameraCharacteristics.LENS_FACING) != desiredFacing) {
                        false
                    } else {
                        val cCaps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                        val backwardCompatible = cCaps == null || cCaps.contains(
                            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE
                        )
                        val cMap = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                        backwardCompatible && cMap != null && collectJpegOutputSizes(cMap).isNotEmpty()
                    }
                } catch (_: Exception) {
                    false
                }
            }
            val cameraId = if (matchingIds.size <= 1) {
                matchingIds.firstOrNull() ?: cameraIdList.firstOrNull { id ->
                    try {
                        cameraManager.getCameraCharacteristics(id)
                            .get(CameraCharacteristics.LENS_FACING) == desiredFacing
                    } catch (_: Exception) {
                        false
                    }
                } ?: cameraIdList[0]
            } else {
                val scored = matchingIds.map { id ->
                    val c = cameraManager.getCameraCharacteristics(id)
                    val cMap = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    val maxPx = cMap?.let { m ->
                        collectJpegOutputSizes(m).maxOfOrNull { it.width.toLong() * it.height.toLong() }
                    } ?: 0L
                    val hasFlashCam = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    Triple(id, maxPx, hasFlashCam)
                }
                val bestPx = scored.maxOf { it.second }
                scored.filter { it.second >= (bestPx * 95L) / 100L }
                    .sortedWith(
                        compareByDescending<Triple<String, Long, Boolean>> { it.first == preferredId }
                            .thenByDescending { it.third }
                            .thenByDescending { it.second }
                    )
                    .first().first
            }
            holder.activeCameraId = cameraId

            val chars = cameraManager.getCameraCharacteristics(cameraId)
            val flashAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val aeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES) ?: intArrayOf()
            holder.hasFlash = flashAvailable
            holder.availableAeModes = aeModes
            if (!flashAvailable) {
                holder.flashMode = FlashMode.OFF
            }
            mainHandler.post {
                hasFlash = flashAvailable
                if (!flashAvailable) flashMode = FlashMode.OFF
            }
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (map == null) {
                synchronized(holder) { holder.isOpening = false }
                return
            }

            val rawOutputSizes = collectJpegOutputSizes(map)
            if (rawOutputSizes.isEmpty()) {
                synchronized(holder) { holder.isOpening = false }
                return
            }

            val filteredRes = rawOutputSizes.filter { it.width >= 640 && it.height >= 480 }
            val sortedSizes = (filteredRes.ifEmpty { rawOutputSizes })
                .distinctBy { it.width to it.height }
                .sortedByDescending { it.width.toLong() * it.height.toLong() }

            val savedW = sharedPrefs.getInt("selected_res_w", -1)
            val savedH = sharedPrefs.getInt("selected_res_h", -1)
            val chosenJpeg = holder.selectedResolution?.let { sel ->
                sortedSizes.firstOrNull { it.width == sel.width && it.height == sel.height }
            } ?: sortedSizes.firstOrNull { it.width == savedW && it.height == savedH }
                ?: sortedSizes.first()

            holder.sortedJpegSizes = sortedSizes
            holder.selectedResolution = chosenJpeg
            val hwLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                ?: CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED
            holder.hardwareLevel = hwLevel
            val fpsRanges: Array<Range<Int>>? = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            val fpsRangeArray = fpsRanges ?: emptyArray()
            holder.availableFpsRanges = fpsRangeArray
            holder.preferredFpsRange = fpsRanges
                ?.filter { r -> r.upper == 30 && r.lower in 5..24 }
                ?.minByOrNull { r -> r.lower }
            val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            val canOis = oisModes?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
            val eisModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
            val canEis = eisModes?.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON) == true
            holder.supportsOis = canOis
            holder.supportsVideoEis = canEis
            val has24 = fpsRangeArray.any { r -> r.upper == 24 }
            val has60 = fpsRangeArray.any { r -> r.upper >= 60 }
            val fpsOptions = buildList {
                if (has24) add(VideoFpsOption.FPS_24)
                add(VideoFpsOption.FPS_30)
                if (has60) add(VideoFpsOption.FPS_60)
            }
            holder.supportedVideoFpsOptions = fpsOptions
            if (holder.videoFps !in fpsOptions) {
                holder.videoFps = VideoFpsOption.FPS_30
            }
            val hwLabel = when (hwLevel) {
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    hwLevel == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL
                ) "EXTERNAL" else "LVL_$hwLevel"
            }
            val useGlPipeline = (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) || holder.isVideoMode
            val renderLabel = if (!useGlPipeline) {
                "AGSL"
            } else if (preTiramisuGlRenderer.isFailed) {
                "CPU-fallback"
            } else if (holder.isVideoMode) {
                "GLES2-VID"
            } else {
                "GLES2"
            }
            val diagText = "Cam:$cameraId | $hwLabel | ${formatMegapixels(chosenJpeg)} (${chosenJpeg.width}x${chosenJpeg.height}, ${sortedSizes.size} modes) | API ${Build.VERSION.SDK_INT} | $renderLabel"
            mainHandler.post {
                availableResolutions.clear()
                availableResolutions.addAll(sortedSizes)
                selectedResolution = chosenJpeg
                cameraDiagSummary = diagText
            }

            val previewSizes = map.getOutputSizes(SurfaceTexture::class.java) ?: arrayOf(chosenJpeg)
            val can4k = cameraSupports4kStream(previewSizes) && is4kVideoEncoderSupported(holder.videoCodec)
            holder.supports4kVideo = can4k
            val effectiveVideoQuality = if (holder.videoQuality == VideoQualityOption.UHD_4K && can4k) {
                VideoQualityOption.UHD_4K
            } else {
                VideoQualityOption.FHD_1080P
            }
            val chosenPreview = if (holder.isVideoMode) {
                chooseVideoPreviewSize(previewSizes, effectiveVideoQuality, holder.previewFallbackLevel)
            } else {
                choosePreviewSize(previewSizes, chosenJpeg, holder.previewFallbackLevel)
            }
            val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            holder.activePreviewSize = chosenPreview
            holder.activeSensorOrientation = sensorOrientation
            holder.activeSensorArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            holder.maxAeRegions = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0

            surfaceTexture.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
            val ratioBase = if (holder.isVideoMode) chosenPreview else chosenJpeg
            val ratio = computeEffectivePreviewAspectRatio(
                previewWidth = ratioBase.width,
                previewHeight = ratioBase.height,
                sensorOrientation = sensorOrientation,
                displayRotationDeg = holder.displayRotationDeg
            )
            mainHandler.post {
                supports4kVideo = can4k
                previewAspectRatio = ratio
                textureViewInstance?.let { tv ->
                    tv.surfaceTexture?.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
                    applyPreviewTransform(tv, chosenPreview, sensorOrientation, holder.displayRotationDeg)
                }
            }

            val surfaceTargetSt = if (useGlPipeline) {
                preTiramisuGlRenderer.getOrAttachInputSurface(surfaceTexture) ?: surfaceTexture
            } else {
                surfaceTexture
            }
            surfaceTargetSt.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
            val surface = Surface(surfaceTargetSt)

            holder.supportedTonemapModes =
                chars.get(CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES) ?: intArrayOf()
            holder.availableAfModes =
                chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
            holder.availableEdgeModes =
                chars.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES) ?: intArrayOf()
            holder.availableNoiseReductionModes =
                chars.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: intArrayOf()
            holder.availableHotPixelModes =
                chars.get(CameraCharacteristics.HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES) ?: intArrayOf()
            holder.availableSceneModes =
                chars.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES) ?: intArrayOf()
            val minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val focusCalib = chars.get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION)
                ?: CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED
            val canManualFocus = minFocusDist > 0.01f &&
                holder.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_OFF) &&
                hwLevel != CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY
            holder.supportsManualFocus = canManualFocus
            holder.minFocusDistance = if (canManualFocus) minFocusDist else 0f
            holder.focusDistanceCalibrated = focusCalib != CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED
            if (!canManualFocus) {
                holder.manualFocusActive = false
            }
            holder.maxTonemapCurvePoints =
                chars.get(CameraCharacteristics.TONEMAP_MAX_CURVE_POINTS) ?: 33
            val range = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE) ?: Range(0, 0)
            val step = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0.5f
            holder.aeCompensationRange = range
            holder.aeCompensationStep = step

            // Desteklenen yakınlaştırma / mercek aralığı (0.5x veya 0.6x geniş açı / 1x / 2x)
            val zRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) ?: Range(1f, 1f)
                } catch (_: Exception) {
                    Range(1f, (chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f).coerceAtLeast(1f))
                }
            } else {
                val maxDigital = (chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f).coerceAtLeast(1f)
                Range(1f, maxDigital)
            }
            holder.zoomRange = zRange
            val zoomOpts = buildList {
                if (zRange.lower <= 0.70f) {
                    add(if (zRange.lower > 0.55f) 0.6f else 0.5f)
                }
                add(1f)
                if (zRange.upper >= 2.0f) add(2f)
            }

            // RAW/DNG + Manuel ISO/Enstantane sensör desteği kontrolü
            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
            val sensRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val expTimeRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val maxFrameDur = chars.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION) ?: 1_000_000_000L
            val canManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) &&
                sensRange != null &&
                expTimeRange != null &&
                hwLevel != CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY
            holder.supportsManualSensor = canManualSensor
            if (sensRange != null) holder.isoRange = sensRange
            if (expTimeRange != null) {
                holder.shutterRangeNs = Range(
                    expTimeRange.lower.coerceAtLeast(50_000L),
                    expTimeRange.upper.coerceAtMost(8_000_000_000L)
                )
            }
            holder.maxFrameDurationNs = maxFrameDur.coerceAtLeast(100_000_000L)
            if (!canManualSensor) {
                holder.manualExposureActive = false
            }

            val hasCfa = chars.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT) != null
            val hasActiveArr = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) != null
            val rawSizes = if (
                caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) &&
                hasCfa &&
                hasActiveArr
            ) {
                map.getOutputSizes(ImageFormat.RAW_SENSOR)
            } else null
            val chosenRaw = rawSizes?.maxByOrNull { it.width.toLong() * it.height.toLong() }
            holder.supportsRaw = chosenRaw != null
            holder.rawSize = chosenRaw

            mainHandler.post {
                aeRange = range
                aeStep = step
                availableZoomOptions = zoomOpts
                supportsRaw = chosenRaw != null
                supportsOis = canOis
                supportsVideoEis = canEis
                supportedVideoFpsOptions = fpsOptions
                if (videoFps !in fpsOptions) {
                    videoFps = VideoFpsOption.FPS_30
                    holder.videoFps = VideoFpsOption.FPS_30
                    sharedPrefs.edit { putString("video_fps", VideoFpsOption.FPS_30.prefKey) }
                }
                supportsManualSensor = canManualSensor
                if (sensRange != null) isoRange = sensRange
                if (expTimeRange != null) shutterRangeNs = holder.shutterRangeNs
                if (!canManualSensor && manualExposureActive) {
                    manualExposureActive = false
                    exposureSubMode = ExposureControlSubMode.AUTO_EV
                }
                supportsManualFocus = canManualFocus
                minFocusDistance = if (canManualFocus) minFocusDist else 0f
                focusDistanceCalibrated = holder.focusDistanceCalibrated
                if (!canManualFocus && manualFocusActive) {
                    manualFocusActive = false
                }
                if (chosenRaw == null && rawEnabled) {
                    rawEnabled = false
                    holder.rawCaptureEnabled = false
                }
            }

            synchronized(holder) {
                holder.imageReader?.close()
                holder.imageReader = ImageReader.newInstance(chosenJpeg.width, chosenJpeg.height, ImageFormat.JPEG, 2)
                holder.rawImageReader?.close()
                holder.rawImageReader = if (holder.rawCaptureEnabled && chosenRaw != null) {
                    ImageReader.newInstance(chosenRaw.width, chosenRaw.height, ImageFormat.RAW_SENSOR, 2)
                } else {
                    null
                }
                try { holder.activeSurface?.release() } catch (_: Exception) {}
                holder.activeSurface = surface
                holder.activeSurfaceTexture = surfaceTexture
            }

            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    val surfaceDead = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && surfaceTexture.isReleased
                    var stalePending: SurfaceTexture? = null
                    val shouldAbort = synchronized(holder) {
                        holder.isOpening = false
                        if (holder.isDisposed || currentIsStudioMode || holder.cameraGeneration != openGen || surfaceDead) {
                            stalePending = holder.pendingReopenSurfaceTexture
                            holder.pendingReopenSurfaceTexture = null
                            if (holder.activeSurface === surface) {
                                holder.activeSurface = null
                                holder.activeSurfaceTexture = null
                            }
                            true
                        } else {
                            holder.device = camera
                            false
                        }
                    }
                    if (shouldAbort) {
                        try { camera.close() } catch (_: Exception) {}
                        try { surface.release() } catch (_: Exception) {}
                        val nextSt = stalePending
                        if (nextSt != null && !holder.isDisposed && !currentIsStudioMode) {
                            cameraHandler.post { startCameraInternal(nextSt) }
                        }
                        return
                    }
                    val readerSurface = holder.imageReader?.surface
                    if (readerSurface == null) {
                        closeCameraInternal(releaseReader = true)
                        return
                    }
                    try {
                        val reqTemplate = if (holder.isVideoMode) {
                            CameraDevice.TEMPLATE_RECORD
                        } else {
                            CameraDevice.TEMPLATE_PREVIEW
                        }
                        val builder = try {
                            camera.createCaptureRequest(reqTemplate)
                        } catch (_: Exception) {
                            camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                        }.apply {
                            addTarget(surface)
                            applyCamera2Settings(
                                builder = this,
                                auto = holder.currentAutoMode,
                                kVal = holder.currentKelvin,
                                tVal = holder.currentTint,
                                contrastVal = holder.currentContrast,
                                saturationVal = holder.currentSaturation,
                                exposureEv = holder.currentExposureEv,
                                meteringModeVal = holder.currentMeteringMode,
                                boxNorm = holder.currentExposureBoxNorm,
                                boxSizeNorm = holder.currentExposureBoxSizeNorm,
                                isStillCapture = false
                            )
                        }
                        holder.previewBuilder = builder
                        val sessionSurfaces = buildList {
                            add(surface)
                            if (!holder.isVideoMode) {
                                add(readerSurface)
                                holder.rawImageReader?.surface?.let { add(it) }
                            }
                        }
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(
                            sessionSurfaces,
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    if (holder.isDisposed || holder.device !== camera) {
                                        try { session.close() } catch (_: Exception) {}
                                        return
                                    }
                                    holder.session = session
                                    holder.cameraErrorRetryCount = 0
                                    val started = submitRepeatingRequest(session, builder)
                                    mainHandler.post {
                                        cameraReady = started
                                        textureViewInstance?.let { tv ->
                                            tv.surfaceTexture?.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
                                            applyPreviewTransform(tv, chosenPreview, sensorOrientation, holder.displayRotationDeg)
                                        }
                                    }
                                }

                                override fun onConfigureFailed(s: CameraCaptureSession) {
                                    Log.w("CameraScreen", "Session config failed at tier=${holder.previewFallbackLevel}, raw=${holder.rawCaptureEnabled}")
                                    if (!holder.isDisposed && holder.previewFallbackLevel < 2) {
                                        holder.previewFallbackLevel += 1
                                        if (closeCameraInternal(releaseReader = true, pendingReopen = surfaceTexture)) {
                                            cameraHandler.post { startCameraInternal(surfaceTexture) }
                                        }
                                    } else if (!holder.isDisposed && holder.rawCaptureEnabled) {
                                        // Bazı cihazlar yüksek çözünürlüklü JPEG + RAW + Preview 3'lü oturumunu desteklemez:
                                        // güvenli şekilde JPEG moduna dönüp kamerayı kesintisiz yeniden açar.
                                        holder.rawCaptureEnabled = false
                                        holder.previewFallbackLevel = 0
                                        mainHandler.post {
                                            rawEnabled = false
                                            showStatus(resources.getString(R.string.status_raw_unsupported_res))
                                        }
                                        if (closeCameraInternal(releaseReader = true, pendingReopen = surfaceTexture)) {
                                            cameraHandler.post { startCameraInternal(surfaceTexture) }
                                        }
                                    } else {
                                        val currentPx = chosenJpeg.width.toLong() * chosenJpeg.height.toLong()
                                        val nextSmaller = holder.sortedJpegSizes.firstOrNull {
                                            it.width.toLong() * it.height.toLong() < currentPx
                                        }
                                        if (!holder.isDisposed && nextSmaller != null) {
                                            Log.w("CameraScreen", "Stepping down JPEG resolution from ${chosenJpeg.width}x${chosenJpeg.height} to ${nextSmaller.width}x${nextSmaller.height}")
                                            holder.selectedResolution = nextSmaller
                                            holder.previewFallbackLevel = 0
                                            mainHandler.post {
                                                selectedResolution = nextSmaller
                                                showStatus("${formatMegapixels(nextSmaller)} (${formatAspectRatioTag(nextSmaller)})")
                                            }
                                            if (closeCameraInternal(releaseReader = true, pendingReopen = surfaceTexture)) {
                                                cameraHandler.post { startCameraInternal(surfaceTexture) }
                                            }
                                        } else {
                                            closeCameraInternal(releaseReader = true)
                                            mainHandler.post {
                                                cameraReady = false
                                                showStatus(resources.getString(R.string.status_res_unsupported))
                                            }
                                        }
                                    }
                                }
                            },
                            cameraHandler
                        )
                    } catch (e: Exception) {
                        SpectraLog.e("CameraScreen", "Failed to create capture session", e)
                        closeCameraInternal(releaseReader = true)
                    }
                }

                override fun onDisconnected(c: CameraDevice) {
                    SpectraLog.w("CameraScreen", "CameraDevice.onDisconnected id=${c.id}")
                    closeCameraInternal(releaseReader = true)
                    try { c.close() } catch (_: Exception) {}
                }

                override fun onError(c: CameraDevice, e: Int) {
                    SpectraLog.e("CameraScreen", "CameraDevice.onError code=$e retry=${holder.cameraErrorRetryCount}")
                    closeCameraInternal(releaseReader = true)
                    try { c.close() } catch (_: Exception) {}
                    if (!holder.isDisposed && !currentIsStudioMode && holder.cameraErrorRetryCount < 2) {
                        holder.cameraErrorRetryCount += 1
                        mainHandler.post { showStatus(resources.getString(R.string.status_camera_error)) }
                        cameraHandler.postDelayed({
                            if (!holder.isDisposed && !currentIsStudioMode && holder.device == null) {
                                val tv = textureViewInstance
                                val st = tv?.surfaceTexture
                                val valid = tv != null && tv.isAvailable && st != null &&
                                    (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                                if (valid && st != null) {
                                    synchronized(holder) {
                                        holder.isOpening = false
                                        holder.isClosingDevice = false
                                    }
                                    startCameraInternal(st)
                                }
                            }
                        }, 650L)
                    } else if (!holder.isDisposed && !currentIsStudioMode) {
                        mainHandler.post { showStatus(resources.getString(R.string.status_camera_error)) }
                    }
                }

                override fun onClosed(c: CameraDevice) {
                    val pending = synchronized(holder) {
                        holder.isClosingDevice = false
                        val st = holder.pendingReopenSurfaceTexture
                        holder.pendingReopenSurfaceTexture = null
                        st
                    }
                    if (pending != null && !holder.isDisposed && !currentIsStudioMode) {
                        cameraHandler.post { startCameraInternal(pending) }
                    }
                }
            }, cameraHandler)
        } catch (e: Exception) {
            synchronized(holder) {
                holder.isOpening = false
                holder.isClosingDevice = false
            }
            SpectraLog.e("CameraScreen", "Failed to open camera", e)
            mainHandler.post { showStatus(resources.getString(R.string.status_camera_error)) }
        }
    }

    startCameraRef = { st -> startCameraInternal(st) }

    fun startCamera(surfaceTexture: SurfaceTexture) {
        cameraHandler.post { startCameraInternal(surfaceTexture) }
    }

    fun restartForResolution(res: Size) {
        previewAspectRatio = computeEffectivePreviewAspectRatio(
            previewWidth = res.width,
            previewHeight = res.height,
            sensorOrientation = holder.activeSensorOrientation,
            displayRotationDeg = holder.displayRotationDeg
        )
        cameraHandler.post { closeCameraInternal(releaseReader = true) }
        surfaceGeneration += 1
    }

    fun takePhoto() {
        if (holder.isTakingPhoto) return
        syncHolderSettings()
        val camera = holder.device ?: return
        val session = holder.session ?: return
        val reader = holder.imageReader ?: return

        val cameraId = holder.activeCameraId ?: cameraManager.cameraIdList.firstOrNull() ?: return
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        val displayRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            (context as? Activity)?.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
        }

        val rotationCompensation = displayRotationToDegrees(displayRotation)
        val lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
        val jpegOrientation = computeCaptureJpegOrientation(
            sensorOrientation = sensorOrientation,
            deviceOrientationDeg = holder.deviceOrientationDegrees,
            displayRotationDeg = rotationCompensation,
            isFrontCamera = lensFacing == CameraCharacteristics.LENS_FACING_FRONT
        )

        val snapAuto = holder.currentAutoMode
        val snapKelvin = holder.currentKelvin
        val snapTint = holder.currentTint
        val snapContrast = holder.currentContrast
        val snapSat = holder.currentSaturation
        val snapEv = holder.currentExposureEv
        val snapMetering = holder.currentMeteringMode
        val snapBoxNorm = holder.currentExposureBoxNorm
        val snapBoxSize = holder.currentExposureBoxSizeNorm

        holder.isTakingPhoto = true
        fun playShutterFeedback() {
            coroutineScope.launch {
                isShutterPressed = true
                shutterFlashAlpha.snapTo(0.45f)
                shutterFlashAlpha.animateTo(0f, animationSpec = tween(220))
                isShutterPressed = false
            }
        }
        coroutineScope.launch {
            val timeoutMs = maxOf(7500L, (holder.manualShutterNs / 1_000_000L) + 5500L)
            delay(timeoutMs)
            if (holder.isTakingPhoto) {
                holder.isTakingPhoto = false
                holder.flashPrecaptureActive = false
                holder.pendingFlashCaptureRunner = null
                holder.pendingTorchFallbackActive = false
            }
        }

        reader.setOnImageAvailableListener({ imageReader ->
            val image = try { imageReader.acquireLatestImage() } catch (_: Exception) { null }
            if (image == null) {
                holder.isTakingPhoto = false
                return@setOnImageAvailableListener
            }
            val bytes = try {
                val buffer = image.planes[0].buffer
                ByteArray(buffer.remaining()).also { buffer.get(it) }
            } catch (oom: OutOfMemoryError) {
                SpectraLog.e("CameraScreen", "JPEG buffer allocation OOM", oom)
                holder.isTakingPhoto = false
                mainHandler.post { showStatus(resources.getString(R.string.status_out_of_memory)) }
                return@setOnImageAvailableListener
            } finally {
                image.close()
            }

            val snapTargetedColor = holder.currentTargetedColor
            val snapColorBands = holder.currentColorBands
            val snapChannelSwap = holder.currentChannelSwap
            val snapLookGrade = holder.currentLookGrade
            val snapActiveLut = holder.currentActiveLut
            val snapLutIntensity = holder.currentLutIntensity
            val snapExpMode = holder.currentExperienceMode
            val snapApplyColorGrading = !snapAuto || snapLookGrade.isActive || snapLookGrade.dateStampEnabled ||
                snapActiveLut != null ||
                snapExpMode == ExperienceMode.AESTHETIC || snapExpMode == ExperienceMode.COLOR_SWAP
            coroutineScope.launch(Dispatchers.Default) {
                val hasSelectiveHsl = snapApplyColorGrading && (
                    snapLookGrade.isActive ||
                        snapLookGrade.dateStampEnabled ||
                        (snapActiveLut != null && snapLutIntensity > 0.004f) ||
                        snapChannelSwap ||
                        snapTargetedColor.hasEffect ||
                        snapColorBands.hasAnyModification
                    )

                val onSaved: (Uri) -> Unit = { savedUri ->
                    mainHandler.post {
                        lastCapturedUri = savedUri
                        lastCapturedIsVideo = false
                    }
                }
                val thumbBmp = decodeThumbnailFromBytes(bytes, context.cacheDir)
                if (thumbBmp != null) {
                    try {
                        val displayThumb = if (hasSelectiveHsl) {
                            applyTargetedHslToBitmap(
                                bitmap = thumbBmp,
                                config = snapTargetedColor,
                                colorBands = snapColorBands,
                                channelSwap = snapChannelSwap,
                                lookGrade = snapLookGrade,
                                activeLut = snapActiveLut,
                                lutIntensity = snapLutIntensity,
                                bakeDateStamp = false
                            )
                        } else {
                            thumbBmp
                        }
                        val imgBmp = displayThumb.asImageBitmap()
                        withContext(Dispatchers.Main) { lastCapturedThumb = imgBmp }
                    } catch (oom: OutOfMemoryError) {
                        SpectraLog.w("CameraScreen", "Thumbnail grading OOM", oom)
                    }
                }

                val snapMirrorFront = (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) && holder.mirrorFrontCamera
                val ok = withContext(Dispatchers.IO) {
                    if (hasSelectiveHsl || snapMirrorFront) {
                        var decoded: Bitmap? = null
                        var graded: Bitmap? = null
                        var mirrored: Bitmap? = null
                        var uprightStamped: Bitmap? = null
                        try {
                            val orientation = readExifOrientation(bytes, context.cacheDir)
                            val opts = BitmapFactory.Options().apply {
                                inMutable = true
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                            }
                            decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                            if (decoded != null) {
                                graded = if (hasSelectiveHsl) {
                                    applyTargetedHslToBitmap(
                                        bitmap = decoded,
                                        config = snapTargetedColor,
                                        colorBands = snapColorBands,
                                        channelSwap = snapChannelSwap,
                                        lookGrade = snapLookGrade,
                                        activeLut = snapActiveLut,
                                        lutIntensity = snapLutIntensity,
                                        bakeDateStamp = false
                                    )
                                } else {
                                    decoded
                                }
                                val afterMirror = if (snapMirrorFront) {
                                    val m = Matrix()
                                    if (orientation == ExifInterface.ORIENTATION_ROTATE_90 || orientation == ExifInterface.ORIENTATION_ROTATE_270) {
                                        m.postScale(1f, -1f)
                                    } else {
                                        m.postScale(-1f, 1f)
                                    }
                                    mirrored = Bitmap.createBitmap(graded, 0, 0, graded.width, graded.height, m, true)
                                    mirrored
                                } else {
                                    graded
                                }
                                var saveOrientation = orientation
                                val finalBmp = if (snapLookGrade.dateStampEnabled) {
                                    val rotDeg = when (orientation) {
                                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                        else -> 0f
                                    }
                                    val up = if (rotDeg != 0f) {
                                        val rm = Matrix().apply { postRotate(rotDeg) }
                                        Bitmap.createBitmap(afterMirror, 0, 0, afterMirror.width, afterMirror.height, rm, true)
                                    } else if (afterMirror.isMutable) {
                                        afterMirror
                                    } else {
                                        afterMirror.copy(Bitmap.Config.ARGB_8888, true)
                                    }
                                    uprightStamped = up
                                    saveOrientation = ExifInterface.ORIENTATION_NORMAL
                                    FilmOpticsAndDateStamp.drawRetroQuartzDateStamp(
                                        android.graphics.Canvas(up),
                                        up.width,
                                        up.height
                                    )
                                    up
                                } else {
                                    afterMirror
                                }
                                saveOutputToGalleryWithExif(context, null, finalBmp, saveOrientation, sourceExifBytes = bytes, onSavedUri = onSaved)
                            } else {
                                saveOutputToGallery(context, bytes, null, ExifInterface.ORIENTATION_NORMAL, onSavedUri = onSaved)
                            }
                        } catch (oom: OutOfMemoryError) {
                            SpectraLog.e("CameraScreen", "Post-processing OOM; falling back to ungraded JPEG", oom)
                            System.gc()
                            saveOutputToGallery(context, bytes, null, ExifInterface.ORIENTATION_NORMAL, onSavedUri = onSaved)
                        } catch (e: Throwable) {
                            SpectraLog.e("CameraScreen", "Post-processing failed", e)
                            saveOutputToGallery(context, bytes, null, ExifInterface.ORIENTATION_NORMAL, onSavedUri = onSaved)
                        } finally {
                            if (uprightStamped != null && uprightStamped !== mirrored && uprightStamped !== graded && uprightStamped !== decoded) {
                                uprightStamped.recycle()
                            }
                            if (mirrored != null && mirrored !== graded && mirrored !== decoded) mirrored.recycle()
                            if (graded != null && graded !== decoded) graded.recycle()
                            decoded?.recycle()
                        }
                    } else {
                        saveOutputToGallery(context, bytes, null, ExifInterface.ORIENTATION_NORMAL, onSavedUri = onSaved)
                    }
                }

                holder.isTakingPhoto = false
                if (ok) {
                    InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = false)
                } else {
                    SpectraLog.e("CameraScreen", "Failed to save captured JPEG to gallery")
                    mainHandler.post { showStatus(resources.getString(R.string.status_capture_failed)) }
                }
            }
        }, cameraHandler)

        val activeRawReader = if (holder.rawCaptureEnabled) holder.rawImageReader else null
        val shotResultDeferred = CompletableDeferred<TotalCaptureResult?>()
        holder.lastStillCaptureResult = null
        activeRawReader?.setOnImageAvailableListener({ rawImgReader ->
            val rawImg = try { rawImgReader.acquireLatestImage() } catch (_: Exception) { null } ?: return@setOnImageAvailableListener
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val capRes = withTimeoutOrNull(5000L) { shotResultDeferred.await() }
                        ?: holder.lastStillCaptureResult
                    if (capRes != null) {
                        val savedRaw = saveRawDngToGallery(
                            context = context,
                            characteristics = characteristics,
                            result = capRes,
                            rawImage = rawImg,
                            jpegOrientationDegrees = jpegOrientation
                        )
                        withContext(Dispatchers.Main) {
                            if (savedRaw) {
                                showStatus(resources.getString(R.string.status_raw_saved))
                            } else {
                                showStatus(resources.getString(R.string.status_raw_failed_jpeg_ok))
                            }
                        }
                    }
                } finally {
                    try { rawImg.close() } catch (_: Exception) {}
                }
            }
        }, cameraHandler)

        fun buildStillCaptureRequest(includeRaw: Boolean, fallbackMode: Boolean): CaptureRequest {
            return camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                if (includeRaw) {
                    activeRawReader?.surface?.let { addTarget(it) }
                }
                applyCamera2Settings(
                    builder = this,
                    auto = snapAuto,
                    kVal = snapKelvin,
                    tVal = snapTint,
                    contrastVal = snapContrast,
                    saturationVal = snapSat,
                    exposureEv = snapEv,
                    meteringModeVal = snapMetering,
                    boxNorm = snapBoxNorm,
                    boxSizeNorm = snapBoxSize,
                    isStillCapture = true,
                    compatibilityFallback = fallbackMode
                )
                set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation)
            }.build()
        }

        val desiredFlash = if (holder.hasFlash) holder.flashMode else FlashMode.OFF
        val supportsAlwaysFlash = holder.availableAeModes.contains(CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
        val supportsAutoFlash = holder.availableAeModes.contains(CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
        val needsAePrecapture =
            (desiredFlash == FlashMode.ON && supportsAlwaysFlash) ||
                (desiredFlash == FlashMode.AUTO && supportsAutoFlash &&
                    holder.lastAeState != CaptureResult.CONTROL_AE_STATE_CONVERGED)
        val needsTorchFallback = (desiredFlash == FlashMode.ON && !supportsAlwaysFlash)
        val usedFlashSync = needsAePrecapture || needsTorchFallback

        fun unlockAfterFlashCapture() {
            if (!usedFlashSync) return
            cameraHandler.post {
                val activeDev = holder.device
                val activeSess = holder.session
                val previewSurf = holder.activeSurface
                synchronized(holder) {
                    holder.flashPrecaptureActive = false
                    holder.flashPrecaptureSawActiveState = false
                    holder.pendingFlashCaptureRunner = null
                    holder.pendingTorchFallbackActive = false
                }
                if (activeDev != null && activeSess != null && previewSurf != null && previewSurf.isValid) {
                    try {
                        val unlockReq = activeDev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(previewSurf)
                            applyCamera2Settings(
                                builder = this,
                                auto = snapAuto,
                                kVal = snapKelvin,
                                tVal = snapTint,
                                contrastVal = snapContrast,
                                saturationVal = snapSat,
                                exposureEv = snapEv,
                                meteringModeVal = snapMetering,
                                boxNorm = snapBoxNorm,
                                boxSizeNorm = snapBoxSize,
                                isStillCapture = false
                            )
                            if (holder.availableAfModes.isNotEmpty()) {
                                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                set(
                                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_CANCEL
                                )
                            }
                        }.build()
                        activeSess.capture(unlockReq, null, cameraHandler)
                    } catch (_: Exception) {
                    }
                    holder.previewBuilder?.let { pb ->
                        applyCamera2Settings(
                            builder = pb,
                            auto = holder.currentAutoMode,
                            kVal = holder.currentKelvin,
                            tVal = holder.currentTint,
                            contrastVal = holder.currentContrast,
                            saturationVal = holder.currentSaturation,
                            exposureEv = holder.currentExposureEv,
                            meteringModeVal = holder.currentMeteringMode,
                            boxNorm = holder.currentExposureBoxNorm,
                            boxSizeNorm = holder.currentExposureBoxSizeNorm,
                            isStillCapture = false
                        )
                        submitRepeatingRequest(activeSess, pb)
                    }
                }
            }
        }

        val stillCallback = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                s: CameraCaptureSession,
                r: CaptureRequest,
                result: TotalCaptureResult
            ) {
                holder.lastStillCaptureResult = result
                shotResultDeferred.complete(result)
                unlockAfterFlashCapture()
            }

            override fun onCaptureFailed(
                s: CameraCaptureSession,
                r: CaptureRequest,
                failure: CaptureFailure
            ) {
                shotResultDeferred.complete(null)
                holder.isTakingPhoto = false
                unlockAfterFlashCapture()
            }
        }

        fun executeStillCaptureNow() {
            val activeSess = holder.session
            if (activeSess == null || holder.device == null) {
                holder.isTakingPhoto = false
                unlockAfterFlashCapture()
                return
            }
            try {
                playShutterFeedback()
                activeSess.capture(
                    buildStillCaptureRequest(includeRaw = activeRawReader != null, fallbackMode = false),
                    stillCallback,
                    cameraHandler
                )
            } catch (e: Exception) {
                SpectraLog.w("CameraScreen", "Primary still capture failed, trying compatibility fallback", e)
                try {
                    activeSess.capture(
                        buildStillCaptureRequest(includeRaw = false, fallbackMode = true),
                        stillCallback,
                        cameraHandler
                    )
                } catch (e2: Exception) {
                    shotResultDeferred.complete(null)
                    holder.isTakingPhoto = false
                    unlockAfterFlashCapture()
                    SpectraLog.e("CameraScreen", "Failed to capture photo even with fallback", e2)
                    mainHandler.post { showStatus(resources.getString(R.string.status_capture_failed)) }
                }
            }
        }

        if (needsAePrecapture) {
            cameraHandler.post {
                val previewSurf = holder.activeSurface
                val activeDev = holder.device
                val activeSess = holder.session
                if (previewSurf == null || !previewSurf.isValid || activeDev == null || activeSess == null) {
                    executeStillCaptureNow()
                    return@post
                }
                val startMs = System.currentTimeMillis()
                synchronized(holder) {
                    holder.flashPrecaptureActive = true
                    holder.flashPrecaptureSawActiveState = false
                    holder.flashPrecaptureStartMs = startMs
                    holder.pendingFlashCaptureRunner = { executeStillCaptureNow() }
                }
                try {
                    val precaptureReq = activeDev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(previewSurf)
                        applyCamera2Settings(
                            builder = this,
                            auto = snapAuto,
                            kVal = snapKelvin,
                            tVal = snapTint,
                            contrastVal = snapContrast,
                            saturationVal = snapSat,
                            exposureEv = snapEv,
                            meteringModeVal = snapMetering,
                            boxNorm = snapBoxNorm,
                            boxSizeNorm = snapBoxSize,
                            isStillCapture = false
                        )
                        // Ensure AE lock doesn't block pre-flash metering
                        set(CaptureRequest.CONTROL_AE_LOCK, false)
                        set(
                            CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                            CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START
                        )
                        if (holder.availableAfModes.isNotEmpty() && !holder.manualFocusActive) {
                            set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
                        }
                    }.build()
                    activeSess.capture(precaptureReq, captureCallback, cameraHandler)
                    // Safety watchdog: if a HAL stops delivering repeating frames during precapture, fire cleanly after 1450ms
                    cameraHandler.postDelayed({
                        val timedOutRunner = synchronized(holder) {
                            if (holder.flashPrecaptureActive && holder.flashPrecaptureStartMs == startMs) {
                                holder.flashPrecaptureActive = false
                                holder.flashPrecaptureSawActiveState = false
                                val cb = holder.pendingFlashCaptureRunner
                                holder.pendingFlashCaptureRunner = null
                                cb
                            } else null
                        }
                        timedOutRunner?.invoke()
                    }, 1450L)
                } catch (e: Exception) {
                    Log.w("CameraScreen", "AE precapture trigger failed, shooting directly", e)
                    synchronized(holder) {
                        holder.flashPrecaptureActive = false
                        holder.pendingFlashCaptureRunner = null
                    }
                    executeStillCaptureNow()
                }
            }
        } else if (needsTorchFallback) {
            // Fallback for rare devices without ON_ALWAYS_FLASH: synchronized 360ms pre-flash torch metering
            cameraHandler.post {
                holder.pendingTorchFallbackActive = true
                val activeSess = holder.session
                val pb = holder.previewBuilder
                if (activeSess != null && pb != null) {
                    applyCamera2Settings(
                        builder = pb,
                        auto = snapAuto,
                        kVal = snapKelvin,
                        tVal = snapTint,
                        contrastVal = snapContrast,
                        saturationVal = snapSat,
                        exposureEv = snapEv,
                        meteringModeVal = snapMetering,
                        boxNorm = snapBoxNorm,
                        boxSizeNorm = snapBoxSize,
                        isStillCapture = false
                    )
                    submitRepeatingRequest(activeSess, pb)
                }
                cameraHandler.postDelayed({ executeStillCaptureNow() }, 360L)
            }
        } else {
            executeStillCaptureNow()
        }
    }

    // Note: currentIsStudioMode declared near top of CameraScreen so closeCameraInternal/startCameraInternal can read it safely
    var prevStudioMode by remember { mutableStateOf(isStudioMode) }

    val hasCameraBackTarget = !isStudioMode && (
        showLanguageDialog ||
            showSettingsDialog ||
            showResolutionDialog ||
            showPresetsListDialog ||
            showSaveDialog ||
            showResetAllDialog ||
            showExperienceWelcome ||
            showColorSwapShowcase ||
            showQuickToolsDrawer ||
            isPickerActive ||
            isColorPipetteActive ||
            isExposureBoxPicking ||
            focusLoupeEnabled ||
            splitWipeActive ||
            showBottomToolsDeck ||
            (experienceMode == ExperienceMode.PRO && !isAutoMode && (!isDeckCollapsed || isColorSubPanelOpen))
        )

    BackHandler(enabled = hasCameraBackTarget) {
        when {
            showLanguageDialog -> showLanguageDialog = false
            showSettingsDialog -> showSettingsDialog = false
            showResolutionDialog -> showResolutionDialog = false
            showPresetsListDialog -> showPresetsListDialog = false
            showSaveDialog -> showSaveDialog = false
            showResetAllDialog -> showResetAllDialog = false
            showExperienceWelcome -> {
                showExperienceWelcome = false
                sharedPrefs.edit { putBoolean("color_showcase_seen_v2", true) }
            }
            showColorSwapShowcase -> {
                showColorSwapShowcase = false
                sharedPrefs.edit { putBoolean("color_showcase_seen_v2", true) }
            }
            showQuickToolsDrawer -> showQuickToolsDrawer = false
            isPickerActive || isColorPipetteActive || isExposureBoxPicking -> {
                isPickerActive = false
                isColorPipetteActive = false
                isExposureBoxPicking = false
            }
            focusLoupeEnabled -> focusLoupeEnabled = false
            splitWipeActive -> splitWipeActive = false
            experienceMode == ExperienceMode.PRO && !isAutoMode && activeTab == ControlTab.RENK && isColorSubPanelOpen -> {
                isColorSubPanelOpen = false
                isColorPipetteActive = false
            }
            experienceMode == ExperienceMode.PRO && !isAutoMode && !isDeckCollapsed -> {
                isDeckCollapsed = true
                isPickerActive = false
                isColorPipetteActive = false
                isExposureBoxPicking = false
            }
            else -> {
                showBottomToolsDeck = false
                isDeckCollapsed = true
                isColorSubPanelOpen = false
                isPickerActive = false
                isColorPipetteActive = false
                isExposureBoxPicking = false
            }
        }
    }

    LaunchedEffect(isStudioMode) {
        if (isStudioMode) {
            if (liveVideoRecorder.isRecording) {
                isRecordingVideo = false
                withContext(Dispatchers.IO) { liveVideoRecorder.stopAndSave() }
            }
            prevStudioMode = true
            isPickerActive = false
            isColorPipetteActive = false
            isExposureBoxPicking = false
            textureViewInstance = null
            cameraHandler.post {
                synchronized(holder) { holder.pendingReopenSurfaceTexture = null }
                closeCameraInternal(releaseReader = true)
            }
        } else if (prevStudioMode) {
            // Stüdyo'dan kameraya dönüşte yeni TextureView zaten sıfırdan oluşturuluyor;
            // surfaceGeneration'ı artırma (yoksa yeni TextureView açılırken iptal olur!).
            prevStudioMode = false
            holder.previewFallbackLevel = 0
        }
    }

    LaunchedEffect(hasCameraPermission, textureViewInstance, surfaceGeneration, isStudioMode) {
        if (!isStudioMode && hasCameraPermission) {
            textureViewInstance?.let { tv ->
                if (tv.isAvailable) {
                    tv.surfaceTexture?.let { startCamera(it) }
                }
            }
        }
    }

    // Kendi kendini onaran kamera bekçisi: herhangi bir HAL gecikmesinde siyah ekran kalmasını önler
    LaunchedEffect(isStudioMode, hasCameraPermission, cameraReady, textureViewInstance, surfaceGeneration) {
        if (!isStudioMode && hasCameraPermission && !cameraReady) {
            repeat(3) {
                delay(900)
                if (currentIsStudioMode || cameraReady) return@LaunchedEffect
                val tv = textureViewInstance
                val st = tv?.surfaceTexture
                val valid = tv != null && tv.isAvailable && st != null &&
                    (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                if (valid && st != null) {
                    cameraHandler.post {
                        if (!holder.isDisposed && !currentIsStudioMode && holder.device == null) {
                            synchronized(holder) {
                                holder.isOpening = false
                                holder.isClosingDevice = false
                            }
                            startCameraInternal(st)
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(context) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val snapped = when {
                    orientation >= 330 || orientation < 30 -> 0
                    orientation in 60..120 -> 90
                    orientation in 150..210 -> 180
                    orientation in 240..300 -> 270
                    else -> holder.deviceOrientationDegrees
                }
                if (snapped >= 0) {
                    holder.deviceOrientationDegrees = snapped
                }
            }
        }
        try {
            if (orientationListener.canDetectOrientation()) {
                orientationListener.enable()
            }
        } catch (_: Throwable) {}
        onDispose {
            try { orientationListener.disable() } catch (_: Throwable) {}
        }
    }

    DisposableEffect(cameraManager) {
        val availCallback = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                cameraHandler.post {
                    if (!holder.isDisposed && !currentIsStudioMode && holder.device == null && !holder.isOpening && !holder.isClosingDevice) {
                        val expectedId = holder.activeCameraId
                        if (expectedId == null || expectedId == cameraId) {
                            val tv = textureViewInstance
                            val st = tv?.surfaceTexture
                            val valid = tv != null && tv.isAvailable && st != null &&
                                (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                            if (valid && st != null) {
                                startCameraInternal(st)
                            }
                        }
                    }
                }
            }
        }
        try {
            cameraManager.registerAvailabilityCallback(availCallback, cameraHandler)
        } catch (_: Throwable) {}
        onDispose {
            try { cameraManager.unregisterAvailabilityCallback(availCallback) } catch (_: Throwable) {}
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                holder.previewFallbackLevel = 0
                cameraHandler.post {
                    if (!currentIsStudioMode && !holder.isDisposed && holder.device == null) {
                        val tv = textureViewInstance
                        val st = tv?.surfaceTexture
                        val valid = tv != null && tv.isAvailable && st != null &&
                            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                        if (valid && st != null) {
                            startCameraInternal(st)
                        }
                    }
                }
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                if (liveVideoRecorder.isRecording) {
                    isRecordingVideo = false
                    coroutineScope.launch(Dispatchers.IO) {
                        val saved = liveVideoRecorder.stopAndSave()
                        if (saved != null) {
                            withContext(Dispatchers.Main) {
                                lastCapturedUri = saved
                                lastCapturedIsVideo = true
                            }
                        }
                    }
                }
                cameraHandler.post {
                    synchronized(holder) { holder.pendingReopenSurfaceTexture = null }
                    closeCameraInternal(releaseReader = true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            holder.isDisposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (liveVideoRecorder.isRecording) {
                try { liveVideoRecorder.abortAndCleanup() } catch (_: Throwable) {}
            }
            cameraHandler.post {
                closeCameraInternal(releaseReader = true)
                preTiramisuGlRenderer.release()
                cameraThread.quitSafely()
            }
        }
    }

    LaunchedEffect(cameraReady, pendingProAutoSeed, isStudioMode, experienceMode) {
        if (!pendingProAutoSeed || isStudioMode || !cameraReady || experienceMode != ExperienceMode.PRO) {
            return@LaunchedEffect
        }
        val startMs = System.currentTimeMillis()
        while (pendingProAutoSeed && experienceMode == ExperienceMode.PRO && !currentIsStudioMode && cameraReady) {
            if (!isAutoMode) {
                pendingProAutoSeed = false
                return@LaunchedEffect
            }
            val elapsed = System.currentTimeMillis() - startMs
            val awbSettled = holder.lastAwbState == CaptureResult.CONTROL_AWB_STATE_CONVERGED ||
                holder.lastAwbState == CaptureResult.CONTROL_AWB_STATE_LOCKED
            val readyWithRealWb = holder.hasRealHardwareGains &&
                holder.hasRealAutoTransform &&
                (awbSettled || elapsed >= 450L)
            if (readyWithRealWb || elapsed >= 1200L) {
                if (holder.hasRealHardwareGains) {
                    val (seedK, seedT) = gainsToKelvinTint(holder.lastHardwareGains)
                    val clampedK = seedK.coerceIn(KELVIN_MIN, KELVIN_MAX)
                    val clampedT = seedT.coerceIn(-100f, 100f)
                    liveAutoKelvin = clampedK
                    liveAutoTint = clampedT
                    kelvinValue = clampedK
                    tintValue = clampedT
                }
                pendingProAutoSeed = false
                isAutoMode = false
                updatePreviewSettings()
                return@LaunchedEffect
            }
            delay(65)
        }
    }

    LaunchedEffect(
        cameraReady,
        isStudioMode,
        experienceMode,
        histogramDisplayMode,
        showZebra,
        meteringMode,
        exposureBoxNorm,
        exposureBoxSizeNorm,
        surfaceGeneration
    ) {
        val pollMs = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) 750L else 450L
        while (cameraReady && !isStudioMode) {
            val needTelemetryReadback = experienceMode != ExperienceMode.AESTHETIC &&
                experienceMode != ExperienceMode.COLOR_SWAP &&
                (histogramDisplayMode != HistogramDisplayMode.ICON || showZebra || meteringMode == ExposureMeteringMode.BOX_SPOT)
            if (needTelemetryReadback && !holder.isTakingPhoto && !isAnySliderDragging) {
                measureAndApplyExposureMetering(applyEvAdjust = false)
            }
            delay(pollMs)
        }
    }

    val displayKelvin = if (isAutoMode) liveAutoKelvin else kelvinValue
    val displayTint = if (isAutoMode) liveAutoTint else tintValue
    val evDisplayVal = exposureEvIndex * aeStep
    val haptic = LocalHapticFeedback.current

    // Her ayar kategorisinde varsayılan dışına çıkılıp çıkılmadığını gösteren durumlar
    val isWbModified = !isAutoMode && (abs(kelvinValue - liveAutoKelvin) > 120f || abs(tintValue - liveAutoTint) > 3f)
    val isEvModified = exposureEvIndex != 0 || aeLockEnabled || manualExposureActive
    val isColorModified = abs(saturationValue - DEFAULT_SATURATION) > 0.02f ||
        abs(contrastValue - DEFAULT_CONTRAST) > 0.02f ||
        channelSwapEnabled ||
        targetedColorConfig.isActive ||
        colorBandsConfig.hasAnyModification ||
        activeLookGrade.hasFilmFx ||
        activeLut != null
    val isMeteringModified = meteringMode == ExposureMeteringMode.BOX_SPOT
    val hasAnyManualChange = isWbModified || isEvModified || isColorModified || isMeteringModified

    // Arayüz metin kaynakları
    val strModeAuto = stringResource(R.string.mode_auto)
    val strModePro = stringResource(R.string.mode_pro)
    val strModeStudio = stringResource(R.string.mode_studio)
    val strModeCameraShort = stringResource(R.string.mode_camera_short)
    val strSettingsCd = stringResource(R.string.cd_settings)
    val strBadgeAeLock = stringResource(R.string.badge_ae_lock)
    val strWbShort = stringResource(R.string.label_wb_short)
    val strTintShort = stringResource(R.string.label_tint)
    val strEvShort = stringResource(R.string.label_ev_short)
    val strResFallback = stringResource(R.string.label_res_fallback)
    val strGridCd = stringResource(R.string.cd_grid_toggle)
    val strPanelCd = stringResource(R.string.cd_panel_toggle)
    val strFlipCameraCd = stringResource(R.string.cd_flip_camera)
    val strAllReset = stringResource(R.string.status_all_reset)
    val strHighlightOn = stringResource(R.string.status_highlight_on)
    val strHighlightOff = stringResource(R.string.status_highlight_off)
    val strTapColor = stringResource(R.string.status_tap_color)
    val strTapWb = stringResource(R.string.status_tap_wb)
    val strEnterName = stringResource(R.string.status_enter_name)
    val strBoxCentered = stringResource(R.string.status_box_centered)
    val strZebraOn = stringResource(R.string.status_zebra_on)
    val strZebraOff = stringResource(R.string.status_zebra_off)
    val strLevelOn = stringResource(R.string.status_level_on)
    val strLevelOff = stringResource(R.string.status_level_off)
    val strTimerOff = stringResource(R.string.timer_off)
    val strTimer3s = stringResource(R.string.timer_3s)
    val strTimer10s = stringResource(R.string.timer_10s)
    val strCompare = stringResource(R.string.action_compare)
    val strCompareBanner = stringResource(R.string.banner_compare_auto)
    val strRaw = stringResource(R.string.action_raw)
    val strRawOn = stringResource(R.string.status_raw_on)
    val strRawOff = stringResource(R.string.status_raw_off)
    val strGalleryCd = stringResource(R.string.cd_gallery)
    val strLevelCd = stringResource(R.string.cd_level_toggle)
    val strTimerCd = stringResource(R.string.cd_timer_toggle)
    val strResetAllCd = stringResource(R.string.cd_reset_all)
    val strCancelPick = stringResource(R.string.action_cancel_pick)
    val strBadgeZebra = stringResource(R.string.badge_zebra)
    val strBadgeBox = stringResource(R.string.badge_box)
    val strBadgeSwap = stringResource(R.string.badge_channel_swap)

    fun startVideoRecordingInternal(withAudio: Boolean) {
        if (!cameraReady || isRecordingVideo || isFinalizingVideo || liveVideoRecorder.isRecording) return
        val preview = holder.activePreviewSize ?: Size(1920, 1080)
        val sensorOri = holder.activeSensorOrientation
        val swapped = sensorOri == 90 || sensorOri == 270
        val uprightW = if (swapped) preview.height else preview.width
        val uprightH = if (swapped) preview.width else preview.height
        val orientationHint = holder.deviceOrientationDegrees.takeIf { it >= 0 } ?: 0
        val effectiveQuality = if (videoQuality == VideoQualityOption.UHD_4K && supports4kVideo) {
            VideoQualityOption.UHD_4K
        } else {
            VideoQualityOption.FHD_1080P
        }
        val activeCodec = if (videoCodec == VideoCodecOption.HEVC && supportsHevcVideo) {
            VideoCodecOption.HEVC
        } else {
            VideoCodecOption.H264
        }

        coroutineScope.launch {
            val started = withContext(Dispatchers.IO) {
                liveVideoRecorder.start(
                    desiredWidth = uprightW,
                    desiredHeight = uprightH,
                    orientationHintDegrees = orientationHint,
                    recordAudio = withAudio,
                    quality = effectiveQuality,
                    preferredCodec = activeCodec,
                    targetFps = videoFps.fps
                )
            }
            if (started) {
                isRecordingVideo = true
                showStatus(resources.getString(R.string.status_video_rec_started))
            } else {
                showStatus(resources.getString(R.string.status_video_rec_failed))
            }
        }
    }

    fun stopVideoRecordingAndSave() {
        if (!isRecordingVideo || isFinalizingVideo) return
        isRecordingVideo = false
        isFinalizingVideo = true
        val quickThumb = try {
            textureViewInstance?.getBitmap(160, 160)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
        coroutineScope.launch {
            val savedUri = withContext(Dispatchers.IO) {
                liveVideoRecorder.stopAndSave()
            }
            isFinalizingVideo = false
            if (savedUri != null) {
                lastCapturedUri = savedUri
                lastCapturedIsVideo = true
                if (quickThumb != null) lastCapturedThumb = quickThumb
                showStatus(resources.getString(R.string.status_video_saved))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = false)
            } else {
                showStatus(resources.getString(R.string.status_video_rec_failed))
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            videoMicEnabled = false
        }
        startVideoRecordingInternal(withAudio = granted && videoMicEnabled)
    }

    fun toggleVideoRecording() {
        if (isFinalizingVideo) return
        if (isRecordingVideo) {
            stopVideoRecordingAndSave()
            return
        }
        if (videoMicEnabled) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                startVideoRecordingInternal(withAudio = true)
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            startVideoRecordingInternal(withAudio = false)
        }
    }

    fun switchCaptureMode(wantVideo: Boolean) {
        if (wantVideo == isVideoMode || isRecordingVideo || isFinalizingVideo) return
        isVideoMode = wantVideo
        holder.isVideoMode = wantVideo
        holder.previewFallbackLevel = 0
        if (wantVideo && timerCountdown > 0) {
            timerJob?.cancel()
            timerJob = null
            timerCountdown = 0
        }
        // Reconfigure camera session for crisp 1080p/4K 16:9 video stream (or full photo mode)
        cameraHandler.post { closeCameraInternal(releaseReader = true) }
        surfaceGeneration += 1
        showStatus(
            resources.getString(
                if (wantVideo) R.string.status_mode_video else R.string.status_mode_photo
            )
        )
    }

    fun toggleVideoQuality() {
        if (isRecordingVideo || isFinalizingVideo || !supports4kVideo) return
        val next = if (videoQuality == VideoQualityOption.UHD_4K) {
            VideoQualityOption.FHD_1080P
        } else {
            VideoQualityOption.UHD_4K
        }
        videoQuality = next
        holder.videoQuality = next
        holder.previewFallbackLevel = 0
        sharedPrefs.edit { putString("video_quality", next.prefKey) }
        cameraHandler.post { closeCameraInternal(releaseReader = true) }
        surfaceGeneration += 1
        showStatus(
            resources.getString(
                if (next == VideoQualityOption.UHD_4K) R.string.status_video_quality_4k
                else R.string.status_video_quality_1080p
            )
        )
    }

    fun toggleVideoCodec() {
        if (isRecordingVideo || isFinalizingVideo || !supportsHevcVideo) return
        val next = if (videoCodec == VideoCodecOption.HEVC) {
            VideoCodecOption.H264
        } else {
            VideoCodecOption.HEVC
        }
        videoCodec = next
        holder.videoCodec = next
        sharedPrefs.edit { putString("video_codec", next.prefKey) }
        showStatus(
            resources.getString(
                if (next == VideoCodecOption.HEVC) R.string.status_video_codec_hevc
                else R.string.status_video_codec_h264
            )
        )
    }

    fun toggleVideoFps() {
        if (isRecordingVideo || isFinalizingVideo || supportedVideoFpsOptions.size <= 1) return
        val currentIndex = supportedVideoFpsOptions.indexOf(videoFps)
        val next = supportedVideoFpsOptions[(currentIndex + 1) % supportedVideoFpsOptions.size]
        videoFps = next
        holder.videoFps = next
        sharedPrefs.edit { putString("video_fps", next.prefKey) }
        updatePreviewSettings()
        showStatus(resources.getString(R.string.status_video_fps_fmt, next.fps))
    }

    fun triggerCaptureWithTimer() {
        if (isVideoMode) {
            toggleVideoRecording()
            return
        }
        if (timerCountdown > 0) {
            timerJob?.cancel()
            timerJob = null
            timerCountdown = 0
            return
        }
        if (timerSeconds <= 0) {
            takePhoto()
        } else {
            timerJob?.cancel()
            timerJob = coroutineScope.launch {
                for (sec in timerSeconds downTo 1) {
                    timerCountdown = sec
                    delay(1000)
                }
                timerCountdown = 0
                takePhoto()
            }
        }
    }

    DisposableEffect(cameraReady, isStudioMode, isVideoMode, isRecordingVideo) {
        onRegisterVolumeShutter(if (cameraReady && !isStudioMode) { { triggerCaptureWithTimer() } } else null)
        onDispose { onRegisterVolumeShutter(null) }
    }

    fun openProControl(tab: ControlTab) {
        isPickerActive = false
        isColorPipetteActive = false
        isExposureBoxPicking = false
        if (isAutoMode) {
            kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
            tintValue = liveAutoTint.coerceIn(-100f, 100f)
            isAutoMode = false
            updatePreviewSettings()
        }
        activeTab = tab
        isColorSubPanelOpen = false
        showQuickToolsDrawer = false
        showBottomToolsDeck = true
        isDeckCollapsed = false
    }

    fun applyAestheticPreset(preset: CameraPreset, strength: Float) {
        selectedAestheticPreset = preset
        val s = strength.coerceIn(0f, 1f)
        aestheticFilterStrength = s
        isPickerActive = false
        isColorPipetteActive = false
        isExposureBoxPicking = false
        val prevHal = activeLookGrade.halation
        val prevGrn = activeLookGrade.grain
        val prevVig = activeLookGrade.vignette
        val prevDate = activeLookGrade.dateStampEnabled
        // ALWAYS keep Camera2 in hardware Auto-HDR + AWB_AUTO so preview & photos stay razor-sharp!
        isAutoMode = true
        kelvinValue = 5500f
        tintValue = 0f
        contrastValue = DEFAULT_CONTRAST
        saturationValue = DEFAULT_SATURATION
        if (preset.name == "Natural" || s <= 0.01f) {
            activeLookGrade = LookGradeParams(
                halation = prevHal,
                grain = prevGrn,
                vignette = prevVig,
                dateStampEnabled = prevDate
            )
            channelSwapEnabled = false
            colorBandsConfig = ColorBandsConfig()
            targetedColorConfig = TargetedColorConfig()
        } else {
            val scaled = scaleLookGrade(preset.lookGrade, s)
            activeLookGrade = scaled.copy(
                halation = maxOf(scaled.halation, prevHal),
                grain = maxOf(scaled.grain, prevGrn),
                vignette = maxOf(scaled.vignette, prevVig),
                dateStampEnabled = prevDate || scaled.dateStampEnabled
            )
            channelSwapEnabled = preset.channelSwap && s >= 0.5f
            colorBandsConfig = scaleColorBands(preset.colorBands, s)
            targetedColorConfig = TargetedColorConfig()
        }
        updatePreviewSettings()
    }

    fun applyPresetDirect(preset: CameraPreset, announce: Boolean = true) {
        isPickerActive = false
        isColorPipetteActive = false
        isExposureBoxPicking = false
        val isPureShaderLook = preset.lookGrade.isActive &&
            !preset.targetedColor.hasEffect &&
            abs(preset.kelvin - 5500f) < 1f &&
            abs(preset.tint) < 0.5f &&
            abs(preset.contrast - DEFAULT_CONTRAST) < 0.01f &&
            abs(preset.saturation - DEFAULT_SATURATION) < 0.01f
        isAutoMode = isPureShaderLook
        kelvinValue = preset.kelvin
        tintValue = preset.tint
        contrastValue = preset.contrast
        saturationValue = preset.saturation
        channelSwapEnabled = preset.channelSwap
        colorBandsConfig = preset.colorBands
        activeLookGrade = preset.lookGrade
        targetedColorConfig = preset.targetedColor
        updatePreviewSettings()
        if (announce) {
            showStatus(resources.getString(R.string.status_preset_applied, preset.name))
        }
    }

    fun switchExperienceMode(newMode: ExperienceMode, announce: Boolean = true) {
        experienceMode = newMode
        sharedPrefs.edit {
            putString("experience_mode", newMode.prefKey)
            putBoolean("experience_mode_chosen_v1", true)
            putBoolean("color_showcase_seen_v2", true)
        }
        isPickerActive = false
        isColorPipetteActive = false
        isExposureBoxPicking = false
        isColorSubPanelOpen = false
        showQuickToolsDrawer = false
        showBottomToolsDeck = false
        isDeckCollapsed = (newMode == ExperienceMode.PRO)
        when (newMode) {
            ExperienceMode.COLOR_SWAP -> {
                pendingProAutoSeed = false
                showZebra = false
                aeLockEnabled = false
                activeLookGrade = LookGradeParams()
                channelSwapEnabled = false
                colorBandsConfig = ColorBandsConfig()
                contrastValue = DEFAULT_CONTRAST
                saturationValue = DEFAULT_SATURATION
                isAutoMode = true
                activeTab = ControlTab.RENK
                colorPanelMode = ColorPanelMode.PIPET
                isDeckCollapsed = false
                updatePreviewSettings()
            }
            ExperienceMode.AESTHETIC -> {
                pendingProAutoSeed = false
                showZebra = false
                aeLockEnabled = false
                applyAestheticPreset(selectedAestheticPreset, aestheticFilterStrength)
            }
            ExperienceMode.PRO -> {
                activeLookGrade = LookGradeParams()
                if (isAutoMode) {
                    if (holder.hasRealHardwareGains && holder.hasRealAutoTransform) {
                        val (seedK, seedT) = gainsToKelvinTint(holder.lastHardwareGains)
                        val clampedK = seedK.coerceIn(KELVIN_MIN, KELVIN_MAX)
                        val clampedT = seedT.coerceIn(-100f, 100f)
                        liveAutoKelvin = clampedK
                        liveAutoTint = clampedT
                        kelvinValue = clampedK
                        tintValue = clampedT
                        pendingProAutoSeed = false
                        isAutoMode = false
                    } else {
                        pendingProAutoSeed = true
                    }
                } else {
                    pendingProAutoSeed = false
                }
                updatePreviewSettings()
            }
        }
        if (announce) {
            val modeTitle = when (newMode) {
                ExperienceMode.COLOR_SWAP -> resources.getString(R.string.exp_color_swap_title)
                ExperienceMode.AESTHETIC -> resources.getString(R.string.exp_aesthetic_title)
                ExperienceMode.PRO -> resources.getString(R.string.exp_pro_title)
            }
            showStatus(resources.getString(R.string.status_exp_mode_changed, modeTitle))
        }
    }

    val cameraScrubController = rememberSliderScrubController()
    val isEffectivelyScrubbing = isAnySliderDragging || cameraScrubController.isScrubbing
    val latestScrubbing by rememberUpdatedState(isEffectivelyScrubbing)

    // Canlı Kamera 30 adımlı Geri Al / İleri Al geçmişi (slider sürüklemesi bitince tek adım kaydeder)
    val cameraUndoHistory = remember { mutableStateListOf<CameraAdjustSnapshot>() }
    var cameraHistoryIdx by remember { mutableIntStateOf(-1) }
    var skipNextCameraHistoryPush by remember { mutableStateOf(false) }

    val currentCameraSnapshot = remember(
        kelvinValue, tintValue, exposureEvIndex, manualExposureActive, manualIso, manualShutterNs,
        aeLockEnabled, saturationValue, contrastValue, channelSwapEnabled, targetedColorConfig,
        colorBandsConfig, activeLookGrade, selectedAestheticPreset, aestheticFilterStrength,
        activeLut, lutIntensity, meteringMode
    ) {
        CameraAdjustSnapshot(
            kelvinValue = kelvinValue,
            tintValue = tintValue,
            exposureEvIndex = exposureEvIndex,
            manualExposureActive = manualExposureActive,
            manualIso = manualIso,
            manualShutterNs = manualShutterNs,
            aeLockEnabled = aeLockEnabled,
            saturationValue = saturationValue,
            contrastValue = contrastValue,
            channelSwapEnabled = channelSwapEnabled,
            targetedColorConfig = targetedColorConfig,
            colorBandsConfig = colorBandsConfig,
            activeLookGrade = activeLookGrade,
            selectedAestheticPreset = selectedAestheticPreset,
            aestheticFilterStrength = aestheticFilterStrength,
            activeLut = activeLut,
            lutIntensity = lutIntensity,
            meteringMode = meteringMode
        )
    }

    LaunchedEffect(experienceMode) {
        cameraUndoHistory.clear()
        cameraUndoHistory.add(currentCameraSnapshot)
        cameraHistoryIdx = 0
        skipNextCameraHistoryPush = false
    }

    LaunchedEffect(currentCameraSnapshot, isEffectivelyScrubbing) {
        if (isEffectivelyScrubbing) return@LaunchedEffect
        delay(120L)
        if (skipNextCameraHistoryPush) {
            skipNextCameraHistoryPush = false
            return@LaunchedEffect
        }
        val cur = cameraUndoHistory.getOrNull(cameraHistoryIdx)
        if (cur == currentCameraSnapshot) return@LaunchedEffect
        while (cameraUndoHistory.size > cameraHistoryIdx + 1) {
            cameraUndoHistory.removeAt(cameraUndoHistory.lastIndex)
        }
        cameraUndoHistory.add(currentCameraSnapshot)
        if (cameraUndoHistory.size > 30) {
            cameraUndoHistory.removeAt(0)
        }
        cameraHistoryIdx = cameraUndoHistory.lastIndex
    }

    fun applyCameraSnapshot(snap: CameraAdjustSnapshot) {
        skipNextCameraHistoryPush = true
        kelvinValue = snap.kelvinValue
        tintValue = snap.tintValue
        exposureEvIndex = snap.exposureEvIndex
        manualExposureActive = snap.manualExposureActive
        manualIso = snap.manualIso
        manualShutterNs = snap.manualShutterNs
        aeLockEnabled = snap.aeLockEnabled
        saturationValue = snap.saturationValue
        contrastValue = snap.contrastValue
        channelSwapEnabled = snap.channelSwapEnabled
        targetedColorConfig = snap.targetedColorConfig
        colorBandsConfig = snap.colorBandsConfig
        activeLookGrade = snap.activeLookGrade
        selectedAestheticPreset = snap.selectedAestheticPreset
        aestheticFilterStrength = snap.aestheticFilterStrength
        activeLut = snap.activeLut
        lutIntensity = snap.lutIntensity
        meteringMode = snap.meteringMode
        updatePreviewSettings()
    }

    fun performCameraResetAll() {
        kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
        tintValue = liveAutoTint.coerceIn(-100f, 100f)
        exposureEvIndex = 0
        saturationValue = DEFAULT_SATURATION
        contrastValue = DEFAULT_CONTRAST
        channelSwapEnabled = false
        aeLockEnabled = false
        selectedAestheticPreset = AESTHETIC_PRESETS.first()
        activeLookGrade = LookGradeParams()
        aestheticFilterStrength = 1.0f
        targetedColorConfig = TargetedColorConfig()
        colorBandsConfig = ColorBandsConfig()
        activeLut = null
        lutIntensity = 1f
        splitWipeActive = false
        splitWipePos = 0.50f
        manualExposureActive = false
        exposureSubMode = ExposureControlSubMode.AUTO_EV
        aestheticSubSlider = AestheticSubSlider.STRENGTH
        isPickerActive = false
        isColorPipetteActive = false
        exposureBoxNorm = Offset(0.5f, 0.5f)
        exposureBoxSizeNorm = MeteringBoxSize.ORTA.norm
        meteringMode = ExposureMeteringMode.FULL_SCREEN
        sharedPrefs.edit {
            remove("camera_manual_state_saved_v1")
            remove("cam_is_auto_mode")
            remove("cam_channel_swap")
            remove("cam_kelvin")
            remove("cam_tint")
            remove("cam_contrast")
            remove("cam_saturation")
            remove("cam_ev_index")
            remove("cam_aesthetic_strength")
            remove("cam_aesthetic_preset_name")
            remove("cam_color_bands_json")
            remove("cam_targeted_color_json")
            remove("cam_look_grade_json")
        }
        updatePreviewSettings()
        showStatus(strAllReset)
    }

    val cameraCanUndo = cameraHistoryIdx > 0
    val cameraCanRedo = cameraHistoryIdx >= 0 && cameraHistoryIdx < cameraUndoHistory.lastIndex
    val cameraCanResetNow = hasAnyManualChange ||
        (experienceMode == ExperienceMode.AESTHETIC && (selectedAestheticPreset.name != "Natural" || activeLookGrade.hasFilmFx || activeLut != null)) ||
        (experienceMode == ExperienceMode.COLOR_SWAP && (targetedColorConfig.isActive || colorBandsConfig.hasAnyModification))

    LaunchedEffect(cameraReady, isStudioMode, textureViewInstance, showExperienceWelcome, showColorSwapShowcase) {
        if (!cameraReady || isStudioMode || showExperienceWelcome || showColorSwapShowcase) {
            cameraBackdropState.publishFrame(null)
            return@LaunchedEffect
        }
        var bufA: Bitmap? = null
        var bufB: Bitmap? = null
        var curW = 0
        var curH = 0
        var toggle = false
        try {
            while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) {
                val view = textureViewInstance
                if (view != null && view.isAvailable && !latestScrubbing && view.width > 16 && view.height > 16) {
                    val maxW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 720 else 420
                    val minW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 480 else 300
                    val scaleNum = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 2 else 1
                    val scaleDen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 3 else 2
                    val targetW = ((view.width * scaleNum) / scaleDen).coerceIn(minW, maxW)
                    val targetH = ((targetW.toFloat() * view.height.toFloat()) / view.width.toFloat())
                        .roundToInt()
                        .coerceIn(minW, 1280)
                    if (bufA == null || bufB == null || curW != targetW || curH != targetH) {
                        val oldA = bufA
                        val oldB = bufB
                        val newA = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        val newB = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bufA = newA
                        bufB = newB
                        curW = targetW
                        curH = targetH
                        try {
                            view.getBitmap(newA)
                            cameraBackdropState.publishFrame(newA)
                            toggle = false
                        } catch (_: Throwable) {}
                        if (oldA != null && !oldA.isRecycled) oldA.recycle()
                        if (oldB != null && !oldB.isRecycled) oldB.recycle()
                    } else {
                        val dst = if (toggle) bufA else bufB
                        toggle = !toggle
                        if (dst != null && !dst.isRecycled) {
                            try {
                                view.getBitmap(dst)
                                cameraBackdropState.publishFrame(dst)
                            } catch (_: Throwable) {}
                        }
                    }
                }
                delay(33L)
            }
        } finally {
            cameraBackdropState.publishFrame(null)
            bufA?.let { if (!it.isRecycled) it.recycle() }
            bufB?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    val deckBgAlpha by animateFloatAsState(
        targetValue = if (isEffectivelyScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isEffectivelyScrubbing) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "deckBgAlpha"
    )
    val ghostChromeAlpha by animateFloatAsState(
        targetValue = if (isEffectivelyScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isEffectivelyScrubbing) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "ghostChromeAlpha"
    )

    if (isStudioMode) {
        PhotoEditorScreen(
            initialUri = studioPhotoUri ?: lastCapturedUri,
            photoNonce = studioPhotoNonce,
            lastCapturedUri = lastCapturedUri,
            experienceMode = experienceMode,
            openPickerOnStart = studioOpenPickerOnStart,
            onPickerStartConsumed = { studioOpenPickerOnStart = false },
            savedPresets = savedPresets.toList(),
            savedLuts = savedLuts.toList(),
            onLutImported = { lut ->
                savedLuts.removeAll { it.id == lut.id }
                savedLuts.add(0, lut)
            },
            onLutDeleted = { lut ->
                if (activeLut?.id == lut.id) activeLut = null
                savedLuts.remove(lut)
                CubeLutEngine.deleteSavedLut(context, lut.id)
            },
            onSaveCustomPreset = { preset ->
                savedPresets.removeAll { it.name.equals(preset.name, ignoreCase = true) }
                savedPresets.add(preset)
                savePresetsToStorage()
            },
            onDeleteCustomPreset = { preset ->
                savedPresets.remove(preset)
                savePresetsToStorage()
            },
            onSwitchToCamera = { wantPro ->
                if (experienceMode != ExperienceMode.AESTHETIC && experienceMode != ExperienceMode.COLOR_SWAP) {
                    isAutoMode = !wantPro
                }
                studioSessionVm.clearSession(context.filesDir)
                studioOpenPickerOnStart = false
                isStudioMode = false
            },
            onPhotoSaved = { savedUri ->
                lastCapturedIsVideo = false
                lastCapturedUri = savedUri
            },
            onVideoSaved = { savedUri ->
                lastCapturedIsVideo = true
                lastCapturedUri = savedUri
            },
            sessionViewModel = studioSessionVm
        )
        return
    }

    // Ana dikey yerleşim + canlı kamera Liquid Glass backdrop + tam saydam slider scrub sağlayıcısı
    CompositionLocalProvider(
        LocalSliderScrubController provides cameraScrubController,
        LocalLiveGlassBackdrop provides cameraBackdropState
    ) {
    Box(modifier = Modifier.fillMaxSize().background(LightroomTokens.CanvasBlack)) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (showExperienceWelcome || showColorSwapShowcase) 0f else 1f)
            .background(LightroomTokens.CanvasBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1) SAF iOS 26 LIQUID GLASS ÜST ÇUBUK: Sol [Stüdyo] · Orta (sadece aktif rozetler) · Sağ [⚡ · ⌃ · ⚙]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LightroomTokens.CanvasBlack)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Sol: Tek sade Stüdyo kapsülü (Auto|Pro tekrarı kaldırıldı — ⌃ çekmecesinde korunur)
            Row(
                modifier = Modifier
                    .height(LiquidGlassSizes.TopBarHeight)
                    .liquidGlassPanel(
                        cornerRadius = 50.dp,
                        tintColor = Color(0xFF0A0C10),
                        tintAlpha = 0.16f,
                        elevated = true,
                        blurRadius = 3.dp,
                        refractStrength = 28.dp
                    )
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeSegmentItem(
                    text = strModeStudio,
                    selected = false,
                    activeColor = Color.White,
                    enabled = true,
                    onClick = { isStudioMode = true }
                )
            }

            // Orta: Yalnızca aktif edilmiş teknik durumlar sessiz mikro rozet olarak görünür (boşken %100 temiz!)
            val armedChips = buildList<String> {
                if (experienceMode == ExperienceMode.PRO && isAutoMode) add(strModeAuto)
                if (experienceMode == ExperienceMode.PRO && rawEnabled && supportsRaw) add(strRaw)
                if (experienceMode == ExperienceMode.PRO && processZeroEnabled) add(stringResource(R.string.badge_process_zero))
                if (timerSeconds > 0) add("${timerSeconds}s")
            }
            if (armedChips.isNotEmpty() && !showQuickToolsDrawer) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showQuickToolsDrawer = true }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    armedChips.forEach { badge ->
                        Text(
                            text = badge,
                            color = LightroomTokens.ModifiedDot,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                }
            }

            // Sağ: Yalnızca 3 temel ikonluk kristal kapsül [⚡ Flaş · ⌃ Hızlı Araçlar · ⚙ Ayarlar]
            val hasAnyQuickToolActive = (experienceMode == ExperienceMode.PRO && (rawEnabled || processZeroEnabled || isAutoMode)) ||
                timerSeconds > 0 ||
                showCameraHistogram ||
                gridGuideMode != GridGuideMode.OFF
            val toolsChevronRot by animateFloatAsState(
                targetValue = if (showQuickToolsDrawer) 0f else 180f,
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                label = "quickToolsChevronRot"
            )
            Row(
                modifier = Modifier
                    .height(LiquidGlassSizes.TopBarHeight)
                    .liquidGlassPanel(
                        cornerRadius = 50.dp,
                        tintColor = Color(0xFF0A0C10),
                        tintAlpha = 0.16f,
                        elevated = true,
                        blurRadius = 3.dp,
                        refractStrength = 28.dp
                    )
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (hasFlash) {
                    val flashModeText = when (flashMode) {
                        FlashMode.OFF -> stringResource(R.string.flash_off)
                        FlashMode.AUTO -> stringResource(R.string.flash_auto)
                        FlashMode.ON -> stringResource(R.string.flash_on)
                        FlashMode.TORCH -> stringResource(R.string.flash_torch)
                    }
                    TopIconButton(
                        active = flashMode != FlashMode.OFF,
                        accentColor = LightroomTokens.AccentBlue,
                        contentDesc = stringResource(R.string.cd_flash_mode_fmt, flashModeText),
                        onClick = {
                            flashMode = when (flashMode) {
                                FlashMode.OFF -> FlashMode.AUTO
                                FlashMode.AUTO -> FlashMode.ON
                                FlashMode.ON -> FlashMode.TORCH
                                FlashMode.TORCH -> FlashMode.OFF
                            }
                            updatePreviewSettings()
                            val flashLabel = when (flashMode) {
                                FlashMode.OFF -> resources.getString(R.string.flash_off)
                                FlashMode.AUTO -> resources.getString(R.string.flash_auto)
                                FlashMode.ON -> resources.getString(R.string.flash_on)
                                FlashMode.TORCH -> resources.getString(R.string.flash_torch)
                            }
                            showStatus(resources.getString(R.string.status_flash_set, flashLabel))
                        }
                    ) { tint ->
                        FlashIcon(mode = flashMode, tint = tint, modifier = Modifier.size(16.dp))
                    }
                }

                Box(contentAlignment = Alignment.Center) {
                    TopIconButton(
                        active = showQuickToolsDrawer,
                        accentColor = LightroomTokens.AccentBlue,
                        contentDesc = stringResource(R.string.cd_quick_tools),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showQuickToolsDrawer = !showQuickToolsDrawer
                        }
                    ) { tint ->
                        ChevronIcon(
                            tint = tint,
                            modifier = Modifier
                                .size(14.dp)
                                .rotate(toolsChevronRot)
                        )
                    }
                    if (hasAnyQuickToolActive && !showQuickToolsDrawer) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(LightroomTokens.ModifiedDot)
                        )
                    }
                }

                TopIconButton(
                    active = showSettingsDialog,
                    accentColor = LightroomTokens.AccentBlue,
                    contentDesc = strSettingsCd,
                    onClick = {
                        showQuickToolsDrawer = false
                        showSettingsDialog = true
                    }
                ) { tint ->
                    SettingsGearIcon(tint = tint, modifier = Modifier.size(16.dp))
                }
            }
        }

        // 2) ADAPTİF ÖNİZLEME + KONTROL ALANI (Telefon: dikey Column · >=600dp Yatay Tablet: yan yana Row + sağ ray)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isExpandedLandscape = maxWidth >= 600.dp && maxWidth > maxHeight
            val cameraViewfinderArea: @Composable (Modifier) -> Unit = { areaMod ->
                BoxWithConstraints(
                    modifier = areaMod.background(LightroomTokens.CanvasBlack),
                    contentAlignment = if (isExpandedLandscape) Alignment.Center else Alignment.TopCenter
                ) {
            val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 0.75f
            val viewfinderModifier = if (!isExpandedLandscape) {
                // Dikey telefon modunda görüntü genişliği her zaman ekrana tam oturur (sağ-sol siyah şerit yok!)
                val desiredH = maxWidth / previewAspectRatio.coerceAtLeast(0.4f)
                if (desiredH <= maxHeight) {
                    Modifier.fillMaxWidth().height(desiredH)
                } else {
                    Modifier.fillMaxSize()
                }
            } else if (containerRatio > previewAspectRatio) {
                Modifier.fillMaxHeight().aspectRatio(previewAspectRatio)
            } else {
                Modifier.fillMaxWidth().aspectRatio(previewAspectRatio)
            }

            BoxWithConstraints(
                modifier = viewfinderModifier
                    .clip(RoundedCornerShape(14.dp))
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                var isDraggingExposureBox by remember { mutableStateOf(false) }
                val keepFocusBoxPinned = experienceMode == ExperienceMode.PRO &&
                    !isAutoMode &&
                    activeTab == ControlTab.OLCUM &&
                    !isDeckCollapsed
                LaunchedEffect(focusBoxTriggerNonce, isDraggingExposureBox, keepFocusBoxPinned) {
                    if (isDraggingExposureBox || keepFocusBoxPinned) {
                        focusBoxVisible = true
                    } else if (focusBoxVisible) {
                        delay(500)
                        focusBoxVisible = false
                    }
                }
                val focusBoxAlpha by animateFloatAsState(
                    targetValue = if (focusBoxVisible) 1f else 0f,
                    animationSpec = tween(if (focusBoxVisible) 75 else 240),
                    label = "focusBoxAlpha"
                )

                key(surfaceGeneration) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { cameraBackdropState.updateBounds(it) }
                            // Tek dokunma: Noktasal BD, Renk Pipeti veya Ölçüm Kutusu taşıma
                            .pointerInput(isPickerActive, isColorPipetteActive, isExposureBoxPicking, meteringMode, experienceMode, targetedColorConfig.isActive) {
                                detectTapGestures(onTap = { offset ->
                                    val view = textureViewInstance ?: return@detectTapGestures
                                    val directColorSwapPick = experienceMode == ExperienceMode.COLOR_SWAP && !targetedColorConfig.isActive
                                    if (isPickerActive) {
                                        val sw = (view.width / 2).coerceIn(180, 480)
                                        val sh = (view.height / 2).coerceIn(180, 480)
                                        val bitmap = try { view.getBitmap(sw, sh) } catch (_: Exception) { null }
                                        if (bitmap != null) {
                                            try {
                                                val x = (offset.x * bitmap.width / view.width.coerceAtLeast(1)).toInt()
                                                val y = (offset.y * bitmap.height / view.height.coerceAtLeast(1)).toInt()
                                                val (newK, newT) = calculateSpotWhiteBalance(
                                                    bitmap = bitmap,
                                                    x = x,
                                                    y = y,
                                                    currentGains = if (holder.hasRealHardwareGains) holder.lastHardwareGains else kelvinToGains(kelvinValue, tintValue)
                                                )
                                                pickedMarkerPos = offset
                                                kelvinValue = newK
                                                tintValue = newT
                                                isAutoMode = false
                                                isPickerActive = false
                                                updatePreviewSettings()
                                                showStatus("$strWbShort ${newK.toInt()}K · $strTintShort ${formatSigned(newT)}")
                                            } finally {
                                                bitmap.recycle()
                                            }
                                        }
                                    } else if (isColorPipetteActive || directColorSwapPick) {
                                        val sw = (view.width / 2).coerceIn(180, 480)
                                        val sh = (view.height / 2).coerceIn(180, 480)
                                        val bitmap = try { view.getBitmap(sw, sh) } catch (_: Exception) { null }
                                        if (bitmap != null) {
                                            try {
                                                val x = (offset.x * bitmap.width / view.width.coerceAtLeast(1)).toInt().coerceIn(0, bitmap.width - 1)
                                                val y = (offset.y * bitmap.height / view.height.coerceAtLeast(1)).toInt().coerceIn(0, bitmap.height - 1)
                                                val pixel = bitmap[x, y]
                                                val r01 = AndroidColor.red(pixel) / 255f
                                                val g01 = AndroidColor.green(pixel) / 255f
                                                val b01 = AndroidColor.blue(pixel) / 255f
                                                val hslSample = FloatArray(3)
                                                rgbToHsl01(r01, g01, b01, hslSample)
                                                val slotIdx = activeColorSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(targetedColorConfig) - 1).coerceAtLeast(0))
                                                val curSlot = MultiSlotColorHelper.getSlot(targetedColorConfig, slotIdx)
                                                val nextSlot = when {
                                                    smartPipetteMode == SmartPipetteMode.ADD && curSlot.isActive ->
                                                        SmartPipetteEngine.expandMaskToInclude(curSlot, hslSample[0], hslSample[1], hslSample[2])
                                                    smartPipetteMode == SmartPipetteMode.EXCLUDE && curSlot.isActive ->
                                                        SmartPipetteEngine.shrinkMaskToExclude(curSlot, hslSample[0], hslSample[1], hslSample[2])
                                                    else -> curSlot.copy(
                                                        targetHue = hslSample[0],
                                                        targetSat = hslSample[1],
                                                        targetLum = hslSample[2],
                                                        isActive = true,
                                                        previewColorInt = pixel
                                                    )
                                                }
                                                targetedColorConfig = MultiSlotColorHelper.updateSlot(targetedColorConfig, slotIdx, nextSlot)
                                                isColorPipetteActive = false
                                                colorPanelMode = ColorPanelMode.PIPET
                                                pickedMarkerPos = offset
                                                if (experienceMode == ExperienceMode.COLOR_SWAP) {
                                                    showQuickToolsDrawer = false
                                                    showBottomToolsDeck = true
                                                    isDeckCollapsed = false
                                                }
                                                syncHolderSettings()
                                                updateTextureViewShader(
                                                    view = view,
                                                    config = targetedColorConfig,
                                                    colorBands = colorBandsConfig,
                                                    channelSwap = channelSwapEnabled,
                                                    lookGrade = activeLookGrade,
                                                    bypass = isComparingAuto || (isAutoMode && experienceMode != ExperienceMode.AESTHETIC && experienceMode != ExperienceMode.COLOR_SWAP && !activeLookGrade.isActive && activeLut == null),
                                                    preTiramisuGlRenderer = preTiramisuGlRenderer,
                                                    forceGlPipeline = isVideoMode,
                                                    activeLut = activeLut,
                                                    lutIntensity = lutIntensity,
                                                    splitWipePos = if (splitWipeActive) splitWipePos else -1f,
                                                    maskPreview = isMaskPreviewActive,
                                                    maskPreviewSlotIndex = slotIdx,
                                                    onBackdropRenderEffectUpdated = { cameraBackdropState.publishPreviewEffect(it) }
                                                )
                                                showStatus(resources.getString(R.string.status_color_picked, getHueName(context, hslSample[0])))
                                            } finally {
                                                bitmap.recycle()
                                            }
                                        }
                                    } else {
                                        if (showQuickToolsDrawer) {
                                            showQuickToolsDrawer = false
                                        }
                                        val nx = (offset.x / view.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                        val ny = (offset.y / view.height.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                        exposureBoxNorm = Offset(nx, ny)
                                        meteringMode = ExposureMeteringMode.BOX_SPOT
                                        isExposureBoxPicking = false
                                        focusBoxVisible = true
                                        focusBoxTriggerNonce++
                                        updatePreviewSettings()
                                        measureAndApplyExposureMetering(applyEvAdjust = false)
                                    }
                                })
                            }
                            // Sürükleme: Ölçüm kutusunu akıcı taşıma
                            .pointerInput(meteringMode, exposureBoxSizeNorm, isPickerActive, isColorPipetteActive) {
                                if (meteringMode == ExposureMeteringMode.BOX_SPOT && !isPickerActive && !isColorPipetteActive) {
                                    detectDragGestures(
                                        onDragStart = { startOffset ->
                                            val boxCenterX = exposureBoxNorm.x * size.width
                                            val boxCenterY = exposureBoxNorm.y * size.height
                                            val halfSide = (minOf(size.width, size.height) * exposureBoxSizeNorm * 0.5f) + 56f
                                            isDraggingExposureBox = isExposureBoxPicking ||
                                                (abs(startOffset.x - boxCenterX) <= halfSide &&
                                                    abs(startOffset.y - boxCenterY) <= halfSide)
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (isDraggingExposureBox) {
                                                change.consume()
                                                val nx = (exposureBoxNorm.x + dragAmount.x / size.width.coerceAtLeast(1))
                                                    .coerceIn(0.08f, 0.92f)
                                                val ny = (exposureBoxNorm.y + dragAmount.y / size.height.coerceAtLeast(1))
                                                    .coerceIn(0.08f, 0.92f)
                                                exposureBoxNorm = Offset(nx, ny)
                                            }
                                        },
                                        onDragEnd = {
                                            if (isDraggingExposureBox) {
                                                isDraggingExposureBox = false
                                                isExposureBoxPicking = false
                                                focusBoxVisible = true
                                                focusBoxTriggerNonce++
                                                updatePreviewSettings()
                                                measureAndApplyExposureMetering(applyEvAdjust = false)
                                            }
                                        },
                                        onDragCancel = {
                                            isDraggingExposureBox = false
                                        }
                                    )
                                }
                            }
                            // İki parmakla boyutlandırma: kutu seçiliyse ölçüm kutusu, aksi halde akıcı kamera zoom
                            .pointerInput(isPickerActive, isColorPipetteActive, isExposureBoxPicking) {
                                if (!isPickerActive && !isColorPipetteActive) {
                                    detectTransformGestures { _, _, zoom, _ ->
                                        if (isExposureBoxPicking) {
                                            if (abs(zoom - 1f) > 0.015f) {
                                                meteringMode = ExposureMeteringMode.BOX_SPOT
                                                exposureBoxSizeNorm = (exposureBoxSizeNorm * zoom).coerceIn(0.14f, 0.62f)
                                                focusBoxVisible = true
                                                focusBoxTriggerNonce++
                                                updatePreviewSettings()
                                            }
                                        } else if (abs(zoom - 1f) > 0.005f) {
                                            val minZ = holder.zoomRange.lower
                                            val maxZ = holder.zoomRange.upper
                                            zoomRatio = (zoomRatio * zoom).coerceIn(minZ, maxZ)
                                            holder.currentZoomRatio = zoomRatio
                                            updatePreviewSettings()
                                        }
                                    }
                                }
                            },
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                textureViewInstance = this
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                        holder.activePreviewSize?.let { preview ->
                                            st.setDefaultBufferSize(preview.width, preview.height)
                                        }
                                        applyPreviewTransform(this@apply, holder.activePreviewSize, holder.activeSensorOrientation, holder.displayRotationDeg)
                                        textureSizeNonce++
                                        startCamera(st)
                                    }

                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                                        holder.activePreviewSize?.let { preview ->
                                            st.setDefaultBufferSize(preview.width, preview.height)
                                        }
                                        applyPreviewTransform(this@apply, holder.activePreviewSize, holder.activeSensorOrientation, holder.displayRotationDeg)
                                        textureSizeNonce++
                                    }

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        preTiramisuGlRenderer.detachOutputSurface(st)
                                        if (textureViewInstance?.surfaceTexture === st) {
                                            textureViewInstance = null
                                        }
                                        cameraHandler.post {
                                            val shouldClose = synchronized(holder) {
                                                if (holder.pendingReopenSurfaceTexture === st) {
                                                    holder.pendingReopenSurfaceTexture = null
                                                }
                                                holder.activeSurfaceTexture === st
                                            }
                                            if (shouldClose) {
                                                closeCameraInternal(releaseReader = true)
                                            }
                                        }
                                        return true
                                    }
                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                                }
                            }
                        },
                        update = { view ->
                            if (textureViewInstance !== view) {
                                textureViewInstance = view
                            }
                            val activeDispRot = displayRotationDeg
                            holder.displayRotationDeg = activeDispRot
                            holder.activePreviewSize?.let { preview ->
                                view.surfaceTexture?.setDefaultBufferSize(preview.width, preview.height)
                            }
                            applyPreviewTransform(view, holder.activePreviewSize, holder.activeSensorOrientation, activeDispRot)
                        },
                        onRelease = { view ->
                            if (textureViewInstance === view) {
                                textureViewInstance = null
                            }
                        }
                    )
                }

                // Izgara / kompozisyon kılavuzu, zebra, su terazisi, ölçüm kutusu ve seçici işareti
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.24f)
                    val stroke = 1.dp.toPx()
                    when (gridGuideMode) {
                        GridGuideMode.OFF -> Unit
                        GridGuideMode.THIRDS -> {
                            val thirdW = size.width / 3f
                            val thirdH = size.height / 3f
                            drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = stroke)
                            drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = stroke)
                            drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = stroke)
                            drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = stroke)
                        }
                        GridGuideMode.GOLDEN -> {
                            // Altın Oran (Phi Grid: 0.382 / 0.618)
                            val x1 = size.width * 0.381966f
                            val x2 = size.width * 0.618034f
                            val y1 = size.height * 0.381966f
                            val y2 = size.height * 0.618034f
                            val phiColor = IrPalette.IrAmber.copy(alpha = 0.34f)
                            drawLine(phiColor, Offset(x1, 0f), Offset(x1, size.height), strokeWidth = stroke)
                            drawLine(phiColor, Offset(x2, 0f), Offset(x2, size.height), strokeWidth = stroke)
                            drawLine(phiColor, Offset(0f, y1), Offset(size.width, y1), strokeWidth = stroke)
                            drawLine(phiColor, Offset(0f, y2), Offset(size.width, y2), strokeWidth = stroke)
                        }
                        GridGuideMode.DIAGONAL -> {
                            val diagColor = Color.White.copy(alpha = 0.22f)
                            drawLine(diagColor, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = stroke)
                            drawLine(diagColor, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = stroke)
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val arm = 12.dp.toPx()
                            drawLine(Color.White.copy(alpha = 0.48f), Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 1.2.dp.toPx())
                            drawLine(Color.White.copy(alpha = 0.48f), Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 1.2.dp.toPx())
                        }
                        GridGuideMode.CINEMA_239 -> {
                            // Sinematik 2.39:1 anamorfik çerçeve maskesi (dikey vizörde yatay sinema bandı)
                            val targetH = (size.width / 2.39f).coerceAtMost(size.height * 0.9f)
                            val barH = ((size.height - targetH) * 0.5f).coerceAtLeast(0f)
                            val maskColor = Color.Black.copy(alpha = 0.50f)
                            if (barH > 1f) {
                                drawRect(maskColor, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, barH))
                                drawRect(maskColor, topLeft = Offset(0f, size.height - barH), size = androidx.compose.ui.geometry.Size(size.width, barH))
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, barH), Offset(size.width, barH), strokeWidth = 0.9.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, size.height - barH), Offset(size.width, size.height - barH), strokeWidth = 0.9.dp.toPx())
                            }
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val arm = 8.dp.toPx()
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 1.dp.toPx())
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 1.dp.toPx())
                        }
                    }

                    // Parlak alan uyarısı (zebra çizgileri)
                    if (showZebra && zebraGrid.size == 32 * 32) {
                        val cellW = size.width / 32f
                        val cellH = size.height / 32f
                        val zebraColor = Color(0xCCFF3B30)
                        val zStroke = 1.3.dp.toPx()
                        for (r in 0 until 32) {
                            for (c in 0 until 32) {
                                if (zebraGrid[r * 32 + c]) {
                                    val x0 = c * cellW
                                    val y0 = r * cellH
                                    drawLine(zebraColor, Offset(x0, y0 + cellH), Offset(x0 + cellW, y0), strokeWidth = zStroke)
                                }
                            }
                        }
                    }

                    // Su terazisi (ufuk çizgisi): ±1,5° içinde yeşil yanar
                    if (showLevel) {
                        val isFlat = abs(levelAngleDeg) <= 1.5f
                        val levelColor = if (isFlat) IrPalette.IrEmerald else Color.White.copy(alpha = 0.85f)
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val halfLen = minOf(size.width, size.height) * 0.20f
                        val rad = Math.toRadians(levelAngleDeg.toDouble())
                        val dx = (cos(rad) * halfLen).toFloat()
                        val dy = (sin(rad) * halfLen).toFloat()
                        val strokeW = if (isFlat) 2.2.dp.toPx() else 1.5.dp.toPx()
                        drawLine(
                            Color.White.copy(alpha = 0.35f),
                            Offset(cx - halfLen - 16.dp.toPx(), cy),
                            Offset(cx - halfLen - 6.dp.toPx(), cy),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            Color.White.copy(alpha = 0.35f),
                            Offset(cx + halfLen + 6.dp.toPx(), cy),
                            Offset(cx + halfLen + 16.dp.toPx(), cy),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = levelColor,
                            start = Offset(cx - dx, cy - dy),
                            end = Offset(cx + dx, cy + dy),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }

                    if (isPickerActive || isExposureBoxPicking || isColorPipetteActive) {
                        val borderStroke = 2.dp.toPx()
                        drawRect(
                            color = when {
                                isColorPipetteActive -> IrPalette.IrTeal.copy(alpha = 0.80f)
                                isPickerActive -> IrPalette.IrAmber.copy(alpha = 0.80f)
                                else -> IrPalette.IrAmber.copy(alpha = 0.70f)
                            },
                            style = Stroke(width = borderStroke)
                        )
                    }

                    // Ekrana dokununca çıkan turuncu odak/ölçüm kutusu: 0,5 saniye sonra yumuşakça silinir
                    if (meteringMode == ExposureMeteringMode.BOX_SPOT && focusBoxAlpha > 0.01f) {
                        val boxSide = minOf(size.width, size.height) * exposureBoxSizeNorm
                        val half = boxSide * 0.5f
                        val cx = (exposureBoxNorm.x * size.width).coerceIn(half, (size.width - half).coerceAtLeast(half))
                        val cy = (exposureBoxNorm.y * size.height).coerceIn(half, (size.height - half).coerceAtLeast(half))
                        val left = cx - half
                        val top = cy - half
                        val right = cx + half
                        val bottom = cy + half
                        val corner = boxSide * 0.24f
                        val baseColor = if (isExposureBoxPicking) IrPalette.IrCoral else IrPalette.IrAmber
                        val boxColor = baseColor.copy(alpha = focusBoxAlpha)
                        val strokeW = 2.2.dp.toPx()

                        drawRect(
                            color = baseColor.copy(alpha = 0.07f * focusBoxAlpha),
                            topLeft = Offset(left, top),
                            size = androidx.compose.ui.geometry.Size(boxSide, boxSide)
                        )
                        drawLine(boxColor, Offset(left, top), Offset(left + corner, top), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(left, top), Offset(left, top + corner), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(right, top), Offset(right - corner, top), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(right, top), Offset(right, top + corner), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(left, bottom), Offset(left + corner, bottom), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(left, bottom), Offset(left, bottom - corner), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(right, bottom), Offset(right - corner, bottom), strokeW, cap = StrokeCap.Round)
                        drawLine(boxColor, Offset(right, bottom), Offset(right, bottom - corner), strokeW, cap = StrokeCap.Round)
                        drawCircle(
                            color = baseColor.copy(alpha = 0.90f * focusBoxAlpha),
                            radius = 3.5.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }

                    pickedMarkerPos?.let { pos ->
                        val outerR = 22.dp.toPx()
                        val innerR = 4.dp.toPx()
                        drawCircle(
                            color = IrPalette.IrAmber,
                            radius = outerR,
                            center = pos,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White,
                            radius = innerR,
                            center = pos
                        )
                    }
                }

                if (activeLookGrade.dateStampEnabled && !isComparingAuto && !isVideoMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Text(
                        text = FilmOpticsAndDateStamp.formatRetroQuartzDate(),
                        color = Color(0xFFFFA634),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 52.dp)
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }

                if (splitWipeActive) {
                    LiveSplitWipeOverlay(
                        splitPos = splitWipePos,
                        onSplitPosChange = { splitWipePos = it },
                        drawDividerLineInCompose = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Önizleme üst HUD alanı: Dinlenme hâlinde %100 TEMİZ vizör!
                // ⌃ çekmecesi açıldığında tüm ikincil teknik araçlar tek bir kristal Liquid Glass kapsülde belirir.
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // A) iOS 26 YÜZER HIZLI ÇEKİM ARAÇLARI ÇEKMECESİ (⌃ ile açılır/kapanır — HİÇBİR ÖZELLİK SİLİNMEDİ!)
                    AnimatedVisibility(
                        visible = showQuickToolsDrawer,
                        enter = expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = SpectraMotion.panelSizeSpring()
                        ) + fadeIn(tween(SpectraMotion.PanelFadeInMs)),
                        exit = shrinkVertically(
                            shrinkTowards = Alignment.Top,
                            animationSpec = SpectraMotion.fastEaseTween(140)
                        ) + fadeOut(tween(SpectraMotion.PanelFadeOutMs))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassPanel(
                                    cornerRadius = 24.dp,
                                    tintColor = Color(0xFF0A0C10),
                                    tintAlpha = 0.18f,
                                    elevated = true,
                                    blurRadius = 3.dp,
                                    refractStrength = 28.dp
                                )
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (experienceMode == ExperienceMode.PRO) {
                                // Auto / Pro geçişi (Pro mod içi tam korundu)
                                TopBadgeButton(
                                    text = if (isAutoMode) strModeAuto else strModePro,
                                    active = !isAutoMode,
                                    accentColor = LightroomTokens.AccentBlue,
                                    enabled = cameraReady,
                                    onClick = {
                                        if (!isAutoMode) {
                                            isPickerActive = false
                                            isColorPipetteActive = false
                                            isExposureBoxPicking = false
                                            pendingProAutoSeed = false
                                            activeLookGrade = LookGradeParams()
                                            isAutoMode = true
                                            isDeckCollapsed = true
                                            isColorSubPanelOpen = false
                                            showBottomToolsDeck = false
                                            updatePreviewSettings()
                                        } else {
                                            isPickerActive = false
                                            isColorPipetteActive = false
                                            isExposureBoxPicking = false
                                            pendingProAutoSeed = false
                                            kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
                                            tintValue = liveAutoTint.coerceIn(-100f, 100f)
                                            isAutoMode = false
                                            updatePreviewSettings()
                                        }
                                    }
                                )

                                val activeRes = selectedResolution
                                val resLabel = if (activeRes != null) formatMegapixels(activeRes) else strResFallback
                                TopBadgeButton(
                                    text = resLabel,
                                    active = false,
                                    accentColor = LightroomTokens.AccentBlue,
                                    enabled = availableResolutions.isNotEmpty(),
                                    onClick = {
                                        showQuickToolsDrawer = false
                                        showResolutionDialog = true
                                    }
                                )

                                if (supportsRaw) {
                                    TopBadgeButton(
                                        text = strRaw,
                                        active = rawEnabled,
                                        accentColor = LightroomTokens.AccentBlue,
                                        enabled = cameraReady,
                                        onClick = {
                                            rawEnabled = !rawEnabled
                                            holder.rawCaptureEnabled = rawEnabled
                                            showStatus(if (rawEnabled) strRawOn else strRawOff)
                                            cameraHandler.post { closeCameraInternal(releaseReader = true) }
                                            surfaceGeneration += 1
                                        }
                                    )
                                }

                                TopBadgeButton(
                                    text = stringResource(R.string.badge_process_zero),
                                    active = processZeroEnabled,
                                    accentColor = LightroomTokens.AccentBlue,
                                    enabled = cameraReady,
                                    onClick = {
                                        processZeroEnabled = !processZeroEnabled
                                        sharedPrefs.edit { putBoolean("process_zero_enabled", processZeroEnabled) }
                                        updatePreviewSettings()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showStatus(
                                            resources.getString(
                                                if (processZeroEnabled) R.string.status_process_zero_on
                                                else R.string.status_process_zero_off
                                            )
                                        )
                                    }
                                )
                            }

                            // Zamanlayıcı (tüm modlarda)
                            TopIconButton(
                                active = timerSeconds > 0,
                                accentColor = LightroomTokens.AccentBlue,
                                contentDesc = strTimerCd,
                                onClick = {
                                    timerSeconds = when (timerSeconds) {
                                        0 -> 3
                                        3 -> 10
                                        else -> 0
                                    }
                                    val lbl = when (timerSeconds) {
                                        3 -> strTimer3s
                                        10 -> strTimer10s
                                        else -> strTimerOff
                                    }
                                    showStatus(resources.getString(R.string.status_timer_set, lbl))
                                }
                            ) { tint ->
                                if (timerSeconds > 0) {
                                    Text(
                                        text = "${timerSeconds}s",
                                        color = tint,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                } else {
                                    TimerIcon(tint = tint, modifier = Modifier.size(15.dp))
                                }
                            }

                            // Izgara (tüm modlarda)
                            TopIconButton(
                                active = gridGuideMode != GridGuideMode.OFF,
                                accentColor = LightroomTokens.AccentBlue,
                                contentDesc = strGridCd,
                                onClick = {
                                    val next = gridGuideMode.next()
                                    gridGuideMode = next
                                    sharedPrefs.edit { putString("grid_guide_mode", next.prefKey) }
                                    showStatus("${resources.getString(R.string.settings_grid)}: ${next.badgeLabel}")
                                }
                            ) { tint ->
                                GridIcon(tint = tint, modifier = Modifier.size(15.dp))
                            }

                            // Canlı RGB Histogram (tüm modlarda)
                            TopIconButton(
                                active = showCameraHistogram,
                                accentColor = LightroomTokens.AccentBlue,
                                contentDesc = stringResource(R.string.lr_menu_histogram),
                                onClick = {
                                    showCameraHistogram = !showCameraHistogram
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            ) { tint ->
                                Canvas(modifier = Modifier.size(14.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    val barW = w / 5f
                                    val heights = floatArrayOf(0.45f, 0.85f, 0.65f, 1.0f)
                                    heights.forEachIndexed { idx, frac ->
                                        val x = idx * (barW * 1.25f)
                                        val bh = h * frac
                                        drawRoundRect(
                                            color = tint,
                                            topLeft = Offset(x, h - bh),
                                            size = androidx.compose.ui.geometry.Size(barW * 0.9f, bh),
                                            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                        )
                                    }
                                }
                            }

                            // Renk Değiştir İnteraktif Demo (Color Swap modunda korundu)
                            if (experienceMode == ExperienceMode.COLOR_SWAP) {
                                TopIconButton(
                                    active = showColorSwapShowcase,
                                    accentColor = LightroomTokens.AccentBlue,
                                    contentDesc = stringResource(R.string.cd_color_showcase),
                                    onClick = {
                                        showQuickToolsDrawer = false
                                        showColorSwapShowcase = true
                                    }
                                ) { tint ->
                                    SparkleAutoIcon(tint = tint, modifier = Modifier.size(16.dp))
                                }
                            }

                            // Filtreler & Ön Ayarlar (Pro & Color Swap için 1 dokunuş)
                            if (experienceMode != ExperienceMode.AESTHETIC) {
                                TopIconButton(
                                    active = showPresetsListDialog,
                                    accentColor = LightroomTokens.AccentBlue,
                                    contentDesc = stringResource(R.string.action_presets),
                                    onClick = {
                                        showQuickToolsDrawer = false
                                        showPresetsListDialog = true
                                    }
                                ) { tint ->
                                    PresetStarIcon(tint = tint, modifier = Modifier.size(15.dp))
                                }
                            }

                            // Tüm Ayarları Sıfırla (aktif değişiklik varsa vurgulu)
                            if (!isAutoMode || hasAnyManualChange || (experienceMode == ExperienceMode.COLOR_SWAP && targetedColorConfig.isActive)) {
                                TopIconButton(
                                    active = hasAnyManualChange,
                                    accentColor = LightroomTokens.AccentBlue,
                                    contentDesc = strResetAllCd,
                                    onClick = {
                                        showQuickToolsDrawer = false
                                        showResetAllDialog = true
                                    }
                                ) { tint ->
                                    ResetIcon(tint = tint, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }

                    // B) BAĞLAMSAL TELEMETRİ & AKTİF HİSTOGRAM (dinlenme hâlinde %100 GİZLİ — kadraj tertemiz!)
                    val showContextualTelemetry = !showQuickToolsDrawer &&
                        experienceMode == ExperienceMode.PRO &&
                        !isAutoMode &&
                        (showBottomToolsDeck || hasAnyManualChange || isExposureBoxPicking)
                    val showLiveHistogramNow = !showQuickToolsDrawer && cameraReady && showCameraHistogram
                    if (showContextualTelemetry || showLiveHistogramNow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(contentAlignment = Alignment.TopStart) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showContextualTelemetry,
                                    enter = fadeIn(tween(170)),
                                    exit = fadeOut(tween(130))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .height(LiquidGlassSizes.CompactPillHeight)
                                            .liquidGlassPanel(
                                                cornerRadius = 50.dp,
                                                tintColor = Color(0xFF0A0C10),
                                                tintAlpha = 0.14f,
                                                elevated = true,
                                                blurRadius = 2.dp,
                                                refractStrength = 26.dp
                                            )
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusTelemetryChip(
                                            text = "${displayKelvin.toInt()}K",
                                            accentColor = if (!isAutoMode && activeTab == ControlTab.BD && !isDeckCollapsed) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
                                            enabled = cameraReady,
                                            onClick = {
                                                activeWbSubSlider = WbSubSlider.KELVIN
                                                openProControl(ControlTab.BD)
                                            }
                                        )
                                        if (!isAutoMode) {
                                            Text(
                                                text = "·",
                                                color = LightroomTokens.TextMuted,
                                                fontSize = 10.sp
                                            )
                                            StatusTelemetryChip(
                                                text = "$strTintShort ${formatSigned(displayTint)}",
                                                accentColor = if (activeTab == ControlTab.BD && activeWbSubSlider == WbSubSlider.TINT && !isDeckCollapsed) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
                                                enabled = cameraReady,
                                                onClick = {
                                                    activeWbSubSlider = WbSubSlider.TINT
                                                    openProControl(ControlTab.BD)
                                                }
                                            )
                                        }
                                        if (supportsManualSensor && manualExposureActive && !isAutoMode) {
                                            Text(
                                                text = "·",
                                                color = LightroomTokens.TextMuted,
                                                fontSize = 10.sp
                                            )
                                            StatusTelemetryChip(
                                                text = "ISO $manualIso · ${formatShutterSpeed(manualShutterNs)}",
                                                accentColor = if (activeTab == ControlTab.POZ && !isDeckCollapsed) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
                                                enabled = cameraReady,
                                                onClick = {
                                                    openProControl(ControlTab.POZ)
                                                }
                                            )
                                        } else if (aeRange.upper > aeRange.lower) {
                                            Text(
                                                text = "·",
                                                color = LightroomTokens.TextMuted,
                                                fontSize = 10.sp
                                            )
                                            val evFormatted = formatSignedDecimal(evDisplayVal, appLocale)
                                            StatusTelemetryChip(
                                                text = "$strEvShort $evFormatted",
                                                accentColor = if ((!isAutoMode && activeTab == ControlTab.POZ && !isDeckCollapsed) || isEvModified) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
                                                enabled = cameraReady,
                                                onClick = {
                                                    openProControl(ControlTab.POZ)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (showLiveHistogramNow) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    LiveHistogramOverlay(
                                        data = liveHistogram,
                                        mode = histogramDisplayMode,
                                        modifier = Modifier.combinedClickable(
                                            enabled = cameraReady,
                                            onClick = {
                                                val nextMode = histogramDisplayMode.next()
                                                histogramDisplayMode = nextMode
                                                sharedPrefs.edit { putString("histogram_display_mode", nextMode.prefKey) }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            },
                                            onLongClick = {
                                                showCameraHistogram = false
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        )
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x99000000))
                                            .clickable { showCameraHistogram = false },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LrCloseXIcon(tint = LightroomTokens.TextSecondary, modifier = Modifier.size(10.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Canlı Video Kayıt Sayacı (● 00:05 · REC)
                    AnimatedVisibility(
                        visible = isRecordingVideo || isFinalizingVideo,
                        enter = fadeIn(tween(140)),
                        exit = fadeOut(tween(180))
                    ) {
                        val recMin = videoRecordSeconds / 60
                        val recSec = videoRecordSeconds % 60
                        val recClock = String.format(Locale.US, "%02d:%02d", recMin, recSec)
                        val dotAlpha = if (videoRecordSeconds % 2 == 0) 1f else 0.35f
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xDD1A080C))
                                .border(1.1.dp, Color(0xFFEF4444).copy(alpha = 0.85f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .alpha(if (isFinalizingVideo) 0.5f else dotAlpha)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                            Text(
                                text = if (isFinalizingVideo) stringResource(R.string.editor_saving) else recClock,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Aktif seçici (Noktasal BD / Renk Pipeti) yönlendirme şeridi + tek dokunuşla İptal
                    val activeToolPrompt = when {
                        isPickerActive -> strTapWb
                        isColorPipetteActive -> strTapColor
                        else -> null
                    }
                    AnimatedVisibility(
                        visible = activeToolPrompt != null,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(180))
                    ) {
                        activeToolPrompt?.let { prompt ->
                            val toolAccent = if (isColorPipetteActive) IrPalette.IrTeal else IrPalette.IrAmber
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(IrPalette.HudScrim)
                                    .border(1.dp, toolAccent.copy(alpha = 0.85f), RoundedCornerShape(50))
                                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(toolAccent)
                                )
                                Text(
                                    text = prompt,
                                    color = IrPalette.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strCancelPick,
                                    color = Color.Black,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(toolAccent)
                                        .clickable {
                                            isPickerActive = false
                                            isColorPipetteActive = false
                                        }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Geçici işlem bildirimi veya Karşılaştırma rozeti
                    val topBannerMsg = if (isComparingAuto) strCompareBanner else if (activeToolPrompt == null) statusBannerText else null
                    AnimatedVisibility(
                        visible = topBannerMsg != null,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(220))
                    ) {
                        topBannerMsg?.let { msg ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (isComparingAuto) IrPalette.IrEmerald.copy(alpha = 0.94f)
                                        else IrPalette.HudScrim
                                    )
                                    .border(
                                        1.dp,
                                        if (isComparingAuto) IrPalette.IrEmerald else IrPalette.BorderBright,
                                        RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = msg,
                                    color = if (isComparingAuto) Color.Black else IrPalette.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Optik Odak Büyüteci (Focus Loupe — 2x / 4x + canlı keskinlik ölçer)
                run {
                    val loupeDiopters = (minFocusDistance * (1f - manualFocusSlider).coerceIn(0f, 1f).pow(2f))
                        .coerceIn(0f, minFocusDistance)
                    val loupeMacroShort = stringResource(R.string.focus_macro_short)
                    val loupeFocusBadge = when {
                        !manualFocusActive -> "AF"
                        loupeDiopters <= 0.05f || manualFocusSlider >= 0.985f -> "∞"
                        manualFocusSlider <= 0.02f -> loupeMacroShort
                        focusDistanceCalibrated -> {
                            val meters = 1f / loupeDiopters.coerceAtLeast(0.05f)
                            if (meters >= 1.0f) String.format(appLocale, "%.1fm", meters)
                            else "${(meters * 100f).roundToInt()}cm"
                        }
                        else -> "${(manualFocusSlider * 100f).roundToInt()}%"
                    }
                    FocusLoupeOverlay(
                        visible = liveFocusLoupeVisible,
                        loupeBitmap = focusLoupeBitmap,
                        targetNorm = focusLoupeTargetNorm,
                        zoomFactor = focusLoupeZoom,
                        sharpnessScore = focusLoupeSharpness,
                        focusBadge = loupeFocusBadge,
                        viewfinderWidth = maxWidth,
                        viewfinderHeight = maxHeight,
                        onTargetNormChange = { next -> focusLoupeTargetNorm = next },
                        onToggleZoom = {
                            focusLoupeZoom = if (focusLoupeZoom < 3f) 4f else 2f
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showStatus(
                                resources.getString(
                                    R.string.status_focus_loupe_zoom_fmt,
                                    focusLoupeZoom.roundToInt()
                                )
                            )
                        },
                        onClose = {
                            focusLoupeEnabled = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }

                // Color Swap moduna geçildiğinde henüz renk seçilmediyse etkileşime teşvik eden dokunma işareti + yazı
                val showColorSwapTapPrompt = cameraReady &&
                    !isStudioMode &&
                    !showExperienceWelcome &&
                    !showColorSwapShowcase &&
                    experienceMode == ExperienceMode.COLOR_SWAP &&
                    !targetedColorConfig.isActive &&
                    !isRecordingVideo &&
                    !isPickerActive &&
                    !isExposureBoxPicking &&
                    !showSettingsDialog &&
                    !showPresetsListDialog &&
                    !showQuickToolsDrawer &&
                    timerCountdown == 0
                ColorSwapTapPromptOverlay(
                    visible = showColorSwapTapPrompt,
                    modifier = Modifier.align(Alignment.Center)
                )

                // Zamanlayıcı geri sayım göstergesi
                if (timerCountdown > 0) {
                    Box(
                        modifier = Modifier
                            .size(94.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(2.dp, IrPalette.IrAmber, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$timerCountdown",
                            color = Color.White,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Deklanşör çekim flaş efekti
                if (shutterFlashAlpha.value > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = shutterFlashAlpha.value))
                    )
                }

                // Kamera izni reddedildiğinde siyah ekran yerine açıklayıcı kart göster
                if (!hasCameraPermission && !showExperienceWelcome && !showColorSwapShowcase) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(IrPalette.VoidBlack.copy(alpha = 0.88f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 360.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(IrPalette.HudCard)
                                .border(1.dp, IrPalette.BorderBright, RoundedCornerShape(18.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.permission_camera_title),
                                color = IrPalette.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.permission_camera_body),
                                color = IrPalette.TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onRequestCameraPermission,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = IrPalette.IrAmber,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.permission_camera_grant),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.BorderBright),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IrPalette.TextPrimary)
                            ) {
                                Text(
                                    text = stringResource(R.string.permission_open_settings),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                            TextButton(onClick = { isStudioMode = true }) {
                                Text(
                                    text = stringResource(R.string.permission_use_studio),
                                    color = IrPalette.IrCyan,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            }

            // YÜZEN ALT KATMAN: Tam genişlikte HUD satırı + Yarı saydam Pro kontrol paneli
            // Vizör asla küçülmez; pipet/BD seçicisinde panel otomatik gizlenir; slider sürüklerken Hayalet Mod açılır
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Alt HUD satırı: [Karşılaştır (yalnızca değişiklik varken)] · [0.6x | 1x | 2x] · [Tek Araç Damlası]
                if (cameraReady) {
                    val hasVisibleLookChange = when (experienceMode) {
                        ExperienceMode.AESTHETIC ->
                            selectedAestheticPreset.name != "Natural" || activeLookGrade.hasFilmFx || activeLut != null
                        ExperienceMode.COLOR_SWAP ->
                            targetedColorConfig.isActive && (
                                targetedColorConfig.colorPop ||
                                    abs(targetedColorConfig.deltaHue) > 0.5f ||
                                    abs(targetedColorConfig.deltaSat) > 0.02f ||
                                    abs(targetedColorConfig.deltaLum) > 0.02f
                                )
                        ExperienceMode.PRO ->
                            !isAutoMode && (
                                hasAnyManualChange ||
                                    processZeroEnabled ||
                                    activeLookGrade.isActive ||
                                    colorBandsConfig.hasAnyModification ||
                                    channelSwapEnabled ||
                                    activeLut != null
                                )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(ghostChromeAlpha)
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Sol slot: Yalnızca aktif değişiklik/filtre varken beliren 👁 Karşılaştır + ◧ Bölünmüş damlaları
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = hasVisibleLookChange,
                                enter = fadeIn(tween(160)),
                                exit = fadeOut(tween(120))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(LiquidGlassSizes.FloatingControlSize)
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = isComparingAuto,
                                                accentColor = LightroomTokens.AccentBlue,
                                                tintColor = Color(0xFF0A0C10),
                                                tintAlpha = if (isComparingAuto) 0.65f else 0.12f,
                                                shape = CircleShape
                                            )
                                            .pointerInput(cameraReady, isAutoMode) {
                                                detectTapGestures(
                                                    onPress = {
                                                        isComparingAuto = true
                                                        if (!isAutoMode) updatePreviewSettings()
                                                        tryAwaitRelease()
                                                        isComparingAuto = false
                                                        if (!isAutoMode) updatePreviewSettings()
                                                    }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CompareEyeIcon(
                                            tint = Color.White,
                                            modifier = Modifier.size(LiquidGlassSizes.StandardIconSize)
                                        )
                                    }

                                    val splitInteraction = rememberLiquidInteractionSource()
                                    Box(
                                        modifier = Modifier
                                            .size(LiquidGlassSizes.FloatingControlSize)
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = splitWipeActive,
                                                accentColor = LightroomTokens.AccentBlue,
                                                tintColor = Color(0xFF0A0C10),
                                                tintAlpha = if (splitWipeActive) 0.65f else 0.12f,
                                                interactionSource = splitInteraction,
                                                shape = CircleShape
                                            )
                                            .clickable(
                                                interactionSource = splitInteraction,
                                                indication = null
                                            ) { splitWipeActive = !splitWipeActive },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Canvas(modifier = Modifier.size(14.dp)) {
                                            val w = size.width
                                            val h = size.height
                                            drawRoundRect(
                                                color = Color.White,
                                                topLeft = Offset(1f, 1f),
                                                size = androidx.compose.ui.geometry.Size(w - 2f, h - 2f),
                                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                                                style = Stroke(1.3.dp.toPx())
                                            )
                                            drawRect(
                                                color = Color.White.copy(alpha = 0.78f),
                                                topLeft = Offset(1f, 1f),
                                                size = androidx.compose.ui.geometry.Size((w - 2f) * 0.5f, h - 2f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Orta slot: iPhone iOS 26 Liquid Glass mercek seçici (0.6x · 1x · 2x) — yan butonlarla birebir 38dp yükseklik
                        if (availableZoomOptions.size > 1) {
                            Row(
                                modifier = Modifier
                                    .height(LiquidGlassSizes.FloatingControlSize)
                                    .liquidGlassPanel(
                                        cornerRadius = 50.dp,
                                        tintColor = Color(0xFF0A0C10),
                                        tintAlpha = 0.14f,
                                        elevated = true,
                                        blurRadius = 2.dp,
                                        refractStrength = 26.dp
                                    )
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                availableZoomOptions.forEach { z ->
                                    val isSelected = abs(zoomRatio - z) < 0.08f
                                    val zLabel = if (z < 0.99f) String.format(appLocale, "%.1fx", z) else "${z.toInt()}x"
                                    val chipBg by animateColorAsState(
                                        targetValue = if (isSelected) Color.White else Color.Transparent,
                                        animationSpec = tween(150),
                                        label = "zoomChipBg"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(chipBg)
                                            .clickable {
                                                zoomRatio = z
                                                updatePreviewSettings()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = zLabel,
                                            color = if (isSelected) Color.Black else LightroomTokens.TextPrimary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Sağ slot: Standart 38dp kristal Mod Araçları damlası (+ açıkken 38dp ★ Filtreler)
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Pro / Color Swap paneli açıkken 1 dokunuş ★ Filtreler damlası (Estetik modda zaten filtre paneli açılır)
                            if (showBottomToolsDeck && experienceMode != ExperienceMode.AESTHETIC) {
                                val presetDropInteraction = rememberLiquidInteractionSource()
                                val strPresetsDropCd = stringResource(R.string.action_presets)
                                Box(
                                    modifier = Modifier
                                        .size(LiquidGlassSizes.FloatingControlSize)
                                        .semantics { contentDescription = strPresetsDropCd }
                                        .liquidGlassButton(
                                            cornerRadius = 50.dp,
                                            selected = showPresetsListDialog,
                                            accentColor = LightroomTokens.AccentBlue,
                                            tintColor = Color(0xFF0A0C10),
                                            tintAlpha = if (showPresetsListDialog) 0.65f else 0.14f,
                                            interactionSource = presetDropInteraction,
                                            shape = CircleShape
                                        )
                                        .clickable(
                                            interactionSource = presetDropInteraction,
                                            indication = null
                                        ) { showPresetsListDialog = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    PresetStarIcon(tint = Color.White, modifier = Modifier.size(LiquidGlassSizes.StandardIconSize))
                                }
                            }

                            // Aktif teknik rozet (yalnızca panel kapalıyken ve R↔B / AE-L / ZEBRA aktifse)
                            val badgeInfo: Pair<String, Color>? = when {
                                showBottomToolsDeck -> null
                                experienceMode == ExperienceMode.AESTHETIC || experienceMode == ExperienceMode.COLOR_SWAP -> null
                                !isAutoMode && channelSwapEnabled -> strBadgeSwap to LightroomTokens.AccentBlue
                                aeLockEnabled -> strBadgeAeLock to LightroomTokens.ModifiedDot
                                showZebra -> strBadgeZebra to LightroomTokens.Destructive
                                else -> null
                            }
                            if (badgeInfo != null) {
                                val (tag, color) = badgeInfo
                                Box(
                                    modifier = Modifier
                                        .height(LiquidGlassSizes.CompactPillHeight)
                                        .liquidGlassPanel(
                                            cornerRadius = 50.dp,
                                            tintColor = Color(0xFF0A0C10),
                                            tintAlpha = 0.14f,
                                            elevated = true,
                                            blurRadius = 2.dp,
                                            refractStrength = 26.dp
                                        )
                                        .padding(horizontal = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tag,
                                        color = color,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            // Ana Mod Araçları Su Damlası (PRO: 🎚 · CAMERA: ★ · COLOR SWAP: 🎨)
                            val modeToolsInteraction = rememberLiquidInteractionSource()
                            val strModeToolsCd = stringResource(R.string.settings_tools_section)
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(LiquidGlassSizes.FloatingControlSize)
                                        .semantics { contentDescription = strModeToolsCd }
                                        .liquidGlassButton(
                                            cornerRadius = 50.dp,
                                            selected = showBottomToolsDeck,
                                            accentColor = LightroomTokens.AccentBlue,
                                            tintColor = Color(0xFF0A0C10),
                                            tintAlpha = if (showBottomToolsDeck) 0.65f else 0.12f,
                                            interactionSource = modeToolsInteraction,
                                            shape = CircleShape
                                        )
                                        .clickable(
                                            interactionSource = modeToolsInteraction,
                                            indication = null
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showQuickToolsDrawer = false
                                            if (showBottomToolsDeck) {
                                                showBottomToolsDeck = false
                                                isDeckCollapsed = true
                                                isColorSubPanelOpen = false
                                            } else {
                                                if (experienceMode == ExperienceMode.PRO && isAutoMode) {
                                                    kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
                                                    tintValue = liveAutoTint.coerceIn(-100f, 100f)
                                                    isAutoMode = false
                                                    updatePreviewSettings()
                                                }
                                                showBottomToolsDeck = true
                                                isDeckCollapsed = (experienceMode == ExperienceMode.PRO)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (experienceMode) {
                                        ExperienceMode.PRO -> LrSlidersEditIcon(tint = Color.White, modifier = Modifier.size(LiquidGlassSizes.StandardIconSize))
                                        ExperienceMode.AESTHETIC -> PresetStarIcon(tint = Color.White, modifier = Modifier.size(LiquidGlassSizes.StandardIconSize))
                                        ExperienceMode.COLOR_SWAP -> LrColorSwapIcon(tint = Color.White, modifier = Modifier.size(LiquidGlassSizes.StandardIconSize))
                                    }
                                }
                                if (hasVisibleLookChange && !showBottomToolsDeck) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 3.dp, end = 3.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(LightroomTokens.ModifiedDot)
                                    )
                                }
                            }
                        }
                    }
                }

                // 0) MANUEL ODAK ÇUBUĞU (Yalnızca destekleyen cihazda ve Ayarlardan aktif edildiğinde görünür)
                AnimatedVisibility(
                    visible = manualFocusUiEnabled && supportsManualFocus && !isPickerActive && !isColorPipetteActive,
                    enter = expandVertically(
                        expandFrom = Alignment.Bottom,
                        animationSpec = SpectraMotion.panelSizeSpring()
                    ) + fadeIn(tween(SpectraMotion.PanelFadeInMs)),
                    exit = shrinkVertically(
                        shrinkTowards = Alignment.Bottom,
                        animationSpec = SpectraMotion.fastEaseTween(150)
                    ) + fadeOut(tween(SpectraMotion.PanelFadeOutMs))
                ) {
                    val currentDiopters = (minFocusDistance * (1f - manualFocusSlider).coerceIn(0f, 1f).pow(2f))
                        .coerceIn(0f, minFocusDistance)
                    val macroShort = stringResource(R.string.focus_macro_short)
                    val focusBadge = when {
                        !manualFocusActive -> "AF"
                        currentDiopters <= 0.05f || manualFocusSlider >= 0.985f -> "∞"
                        manualFocusSlider <= 0.02f -> macroShort
                        focusDistanceCalibrated -> {
                            val meters = 1f / currentDiopters.coerceAtLeast(0.05f)
                            if (meters >= 1.0f) String.format(appLocale, "%.1fm", meters)
                            else "${(meters * 100f).roundToInt()}cm"
                        }
                        else -> "${(manualFocusSlider * 100f).roundToInt()}%"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassPanel(
                                cornerRadius = 22.dp,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = 0.18f,
                                visibility = deckBgAlpha,
                                elevated = true,
                                blurRadius = 3.5.dp,
                                refractStrength = 30.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .alpha(ghostChromeAlpha)
                                .liquidGlassButton(
                                    cornerRadius = 50.dp,
                                    selected = manualFocusActive,
                                    accentColor = LightroomTokens.AccentBlue,
                                    tintAlpha = if (manualFocusActive) 0.62f else 0.22f
                                )
                                .clickable(enabled = cameraReady) {
                                    manualFocusActive = !manualFocusActive
                                    updatePreviewSettings()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (manualFocusActive) "MF" else "AF",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        if (manualFocusActive) {
                            Box(
                                modifier = Modifier
                                    .alpha(ghostChromeAlpha)
                                    .liquidGlassButton(
                                        cornerRadius = 50.dp,
                                        selected = focusPeakingEnabled,
                                        accentColor = LightroomTokens.ModifiedDot,
                                        tintAlpha = if (focusPeakingEnabled) 0.60f else 0.22f
                                    )
                                    .clickable(enabled = cameraReady) {
                                        focusPeakingEnabled = !focusPeakingEnabled
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .padding(horizontal = 7.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "PK",
                                    color = if (focusPeakingEnabled) Color.White else LightroomTokens.TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .alpha(ghostChromeAlpha)
                                    .liquidGlassButton(
                                        cornerRadius = 50.dp,
                                        selected = focusLoupeEnabled,
                                        accentColor = LightroomTokens.AccentBlue,
                                        tintAlpha = if (focusLoupeEnabled) 0.62f else 0.22f
                                    )
                                    .clickable(enabled = cameraReady) {
                                        focusLoupeEnabled = !focusLoupeEnabled
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showStatus(
                                            resources.getString(
                                                if (focusLoupeEnabled) R.string.status_focus_loupe_on
                                                else R.string.status_focus_loupe_off
                                            )
                                        )
                                    }
                                    .padding(horizontal = 7.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${focusLoupeZoom.roundToInt()}×",
                                    color = if (focusLoupeEnabled) Color.White else LightroomTokens.TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Text(
                            text = macroShort,
                            color = LightroomTokens.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.alpha(ghostChromeAlpha)
                        )

                        Slider(
                            value = manualFocusSlider,
                            onValueChange = { next ->
                                isAnySliderDragging = true
                                manualFocusSlider = next.coerceIn(0f, 1f)
                                if (!manualFocusActive) {
                                    manualFocusActive = true
                                }
                                updatePreviewSettings()
                            },
                            onValueChangeFinished = {
                                isAnySliderDragging = false
                            },
                            enabled = cameraReady,
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = if (manualFocusActive) LightroomTokens.AccentBlue else Color.White.copy(alpha = 0.45f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                            )
                        )

                        Text(
                            text = "∞",
                            color = LightroomTokens.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.alpha(ghostChromeAlpha)
                        )

                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.08f * deckBgAlpha))
                                .clickable(enabled = cameraReady && manualFocusActive) {
                                    manualFocusActive = false
                                    updatePreviewSettings()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = focusBadge,
                                color = if (manualFocusActive) Color.White else LightroomTokens.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Tek birleşik Liquid Glass kontrol paneli (tüm modlarda varsayılan kapalı — 1 dokunuşla açılır!)
                val activeDeckKind = when {
                    isPickerActive || isColorPipetteActive || !showBottomToolsDeck -> CameraDeckKind.NONE
                    experienceMode == ExperienceMode.COLOR_SWAP -> CameraDeckKind.COLOR_SWAP
                    experienceMode == ExperienceMode.AESTHETIC -> CameraDeckKind.AESTHETIC
                    experienceMode == ExperienceMode.PRO && !isAutoMode -> CameraDeckKind.PRO
                    else -> CameraDeckKind.NONE
                }
                AnimatedContent(
                    targetState = activeDeckKind,
                    transitionSpec = {
                        when {
                            initialState == CameraDeckKind.NONE -> {
                                (slideInVertically(animationSpec = SpectraMotion.panelSlideSpring()) { it / 3 } +
                                    fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                                    fadeOut(tween(90))
                            }
                            targetState == CameraDeckKind.NONE -> {
                                fadeIn(tween(90)) togetherWith
                                    (slideOutVertically(animationSpec = SpectraMotion.fastEaseTween(150)) { it / 3 } +
                                        fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                            }
                            else -> {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(185)) { dir * it / 6 } +
                                    fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                                    (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(135)) { -dir * it / 8 } +
                                        fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                            }
                        } using SizeTransform(clip = false) { _, _ -> SpectraMotion.panelSizeSpring() }
                    },
                    label = "cameraActiveDeck"
                ) { deckKind ->
                    when (deckKind) {
                        CameraDeckKind.NONE -> {
                            Spacer(modifier = Modifier.height(0.dp))
                        }

                        CameraDeckKind.COLOR_SWAP -> {
                            ColorSwapCameraDeck(
                                targetedColor = targetedColorConfig,
                                colorZones = colorBandsConfig.colorZones,
                                hueBins = liveHistogram.hueBins,
                                activeSlotIndex = activeColorSlotIndex,
                                smartPipetteMode = smartPipetteMode,
                                isColorPipetteActive = isColorPipetteActive,
                                isMaskPreviewActive = isMaskPreviewActive,
                                isDeckCollapsed = isDeckCollapsed,
                                deckBgAlpha = deckBgAlpha,
                                ghostChromeAlpha = ghostChromeAlpha,
                                cameraReady = cameraReady,
                                onToggleCollapse = { isDeckCollapsed = !isDeckCollapsed },
                                onActivatePipette = {
                                    isColorPipetteActive = !isColorPipetteActive
                                    if (isColorPipetteActive) {
                                        isPickerActive = false
                                        isExposureBoxPicking = false
                                        showStatus(strTapColor)
                                    }
                                },
                                onQuickSelectSource = { src ->
                                    targetedColorConfig = TargetedColorConfig(
                                        targetHue = src.hue,
                                        targetSat = 0.85f,
                                        targetLum = 0.50f,
                                        deltaHue = 0f,
                                        deltaSat = 0f,
                                        deltaLum = 0f,
                                        hueWidth = 22f,
                                        hueFeather = 18f,
                                        isActive = true,
                                        previewColorInt = src.previewColorInt
                                    )
                                    isColorPipetteActive = false
                                    isDeckCollapsed = false
                                    showStatus(resources.getString(R.string.status_color_picked, resources.getString(src.labelRes)))
                                },
                                onUpdateTargetedColor = { updated ->
                                    targetedColorConfig = updated
                                },
                                onUpdateColorZones = { zones ->
                                    colorBandsConfig = colorBandsConfig.copy(colorZones = zones)
                                },
                                onSelectSlot = { activeColorSlotIndex = it },
                                onSelectPipetteMode = { smartPipetteMode = it },
                                onMaskPreviewChange = { isMaskPreviewActive = it },
                                onDraggingChange = { isAnySliderDragging = it }
                            )
                        }

                        CameraDeckKind.AESTHETIC -> {
                            LiquidGlassBackdropScope(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassPanel(
                                        cornerRadius = 22.dp,
                                        tintColor = Color(0xFF0A0C10),
                                        tintAlpha = 0.18f,
                                        visibility = deckBgAlpha,
                                        elevated = true,
                                        blurRadius = 3.5.dp,
                                        refractStrength = 32.dp
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val hasActiveFilter = selectedAestheticPreset.name != "Natural"
                                val hasAeRange = aeRange.upper > aeRange.lower
                                AnimatedVisibility(
                                    visible = !isDeckCollapsed && (hasActiveFilter || hasAeRange || aestheticSubSlider == AestheticSubSlider.FILM_FX),
                                    enter = expandVertically(
                                        expandFrom = Alignment.Bottom,
                                        animationSpec = SpectraMotion.panelSizeSpring()
                                    ) + fadeIn(tween(SpectraMotion.PanelFadeInMs)),
                                    exit = shrinkVertically(
                                        shrinkTowards = Alignment.Bottom,
                                        animationSpec = SpectraMotion.fastEaseTween(150)
                                    ) + fadeOut(tween(SpectraMotion.PanelFadeOutMs))
                                ) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                val aesOptions = buildList {
                                    if (hasActiveFilter) {
                                        add(AestheticSubSlider.STRENGTH to "${stringResource(R.string.slider_filter_strength)} · ${(aestheticFilterStrength * 100f).roundToInt()}%")
                                    }
                                    if (hasAeRange) {
                                        add(AestheticSubSlider.BRIGHTNESS to "${stringResource(R.string.slider_soft_light)} · ${formatSignedDecimal(evDisplayVal, appLocale)}")
                                    }
                                    add(AestheticSubSlider.FILM_FX to if (activeLookGrade.hasFilmFx || activeLut != null) "Film·LUT •" else "Film·LUT")
                                }
                                if (aesOptions.size > 1) {
                                    LightroomUnderlineTabBar(
                                        items = aesOptions.map { (k, lbl) ->
                                            Triple(
                                                k,
                                                lbl.removeSuffix(" •"),
                                                k == AestheticSubSlider.FILM_FX && (activeLookGrade.hasFilmFx || activeLut != null)
                                            )
                                        },
                                        selected = if (aestheticSubSlider == AestheticSubSlider.STRENGTH && !hasActiveFilter && hasAeRange) AestheticSubSlider.BRIGHTNESS else aestheticSubSlider,
                                        enabled = cameraReady,
                                        onSelect = { aestheticSubSlider = it }
                                    )
                                }
                                when (aestheticSubSlider) {
                                    AestheticSubSlider.FILM_FX -> {
                                        FilmFxAndLutDeckSection(
                                            lookGrade = activeLookGrade,
                                            onUpdateLookGrade = { activeLookGrade = it },
                                            savedLuts = savedLuts,
                                            activeLut = activeLut,
                                            lutIntensity = lutIntensity,
                                            onSelectLut = { activeLut = it },
                                            onLutIntensityChange = { lutIntensity = it },
                                            onImportCubeClick = { cubePickerLauncher.launch("*/*") },
                                            onExportCubeClick = {
                                                val cfg = PhotoEditConfig(
                                                    kelvin = kelvinValue,
                                                    tint = tintValue,
                                                    contrast = contrastValue,
                                                    saturation = saturationValue,
                                                    channelSwap = channelSwapEnabled,
                                                    colorBands = colorBandsConfig,
                                                    targetedColor = targetedColorConfig,
                                                    lookGrade = activeLookGrade
                                                )
                                                coroutineScope.launch(Dispatchers.IO) {
                                                    CubeLutEngine.exportGradeAsCube(
                                                        context = context,
                                                        title = "SpectraS_${selectedAestheticPreset.name}_${System.currentTimeMillis() / 1000L}",
                                                        config = cfg,
                                                        activeLut = activeLut,
                                                        lutIntensity = lutIntensity,
                                                        shareAfterSave = true
                                                    )
                                                }
                                            },
                                            onDeleteLut = { lut ->
                                                if (activeLut?.id == lut.id) activeLut = null
                                                savedLuts.remove(lut)
                                                CubeLutEngine.deleteSavedLut(context, lut.id)
                                            },
                                            enabled = cameraReady,
                                            ghostAlpha = ghostChromeAlpha,
                                            onDraggingChange = { isAnySliderDragging = it }
                                        )
                                    }

                                    AestheticSubSlider.STRENGTH -> {
                                        if (hasActiveFilter) {
                                            LightroomSlider(
                                                label = "${selectedAestheticPreset.name} · ${stringResource(R.string.slider_filter_strength)}",
                                                valueText = "${(aestheticFilterStrength * 100f).roundToInt()}%",
                                                value = aestheticFilterStrength,
                                                defaultValue = 1.0f,
                                                valueRange = 0f..1f,
                                                enabled = cameraReady,
                                                isModified = aestheticFilterStrength < 0.98f,
                                                snapTolerance = 0.04f,
                                                onDraggingChange = { isAnySliderDragging = it },
                                                onReset = { applyAestheticPreset(selectedAestheticPreset, 1.0f) },
                                                onValueChange = { applyAestheticPreset(selectedAestheticPreset, it) }
                                            )
                                        } else if (hasAeRange) {
                                            LightroomSlider(
                                                label = stringResource(R.string.slider_soft_light),
                                                valueText = formatSignedDecimal(evDisplayVal, appLocale),
                                                value = exposureEvIndex.toFloat(),
                                                defaultValue = 0f,
                                                valueRange = aeRange.lower.toFloat()..aeRange.upper.toFloat(),
                                                enabled = cameraReady,
                                                isModified = exposureEvIndex != 0,
                                                snapTolerance = 0.45f,
                                                onDraggingChange = { isAnySliderDragging = it },
                                                onReset = {
                                                    exposureEvIndex = 0
                                                    updatePreviewSettings()
                                                },
                                                onValueChange = {
                                                    exposureEvIndex = it.roundToInt().coerceIn(aeRange.lower, aeRange.upper)
                                                    updatePreviewSettings()
                                                }
                                            )
                                        }
                                    }

                                    AestheticSubSlider.BRIGHTNESS -> {
                                        if (hasAeRange) {
                                            LightroomSlider(
                                                label = stringResource(R.string.slider_soft_light),
                                                valueText = formatSignedDecimal(evDisplayVal, appLocale),
                                                value = exposureEvIndex.toFloat(),
                                                defaultValue = 0f,
                                                valueRange = aeRange.lower.toFloat()..aeRange.upper.toFloat(),
                                                enabled = cameraReady,
                                                isModified = exposureEvIndex != 0,
                                                snapTolerance = 0.45f,
                                                onDraggingChange = { isAnySliderDragging = it },
                                                onReset = {
                                                    exposureEvIndex = 0
                                                    updatePreviewSettings()
                                                },
                                                onValueChange = {
                                                    exposureEvIndex = it.roundToInt().coerceIn(aeRange.lower, aeRange.upper)
                                                    updatePreviewSettings()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(ghostChromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(AESTHETIC_PRESETS, key = { "aes_${it.name}" }) { preset ->
                                    val isSel = selectedAestheticPreset.name == preset.name
                                    val accent = Color(preset.accentHex)
                                    val chipInteraction = rememberLiquidInteractionSource()
                                    Row(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = isSel,
                                                accentColor = LightroomTokens.AccentBlue,
                                                tintColor = Color(0xFF141B28),
                                                tintAlpha = if (isSel) 0.62f else 0.22f,
                                                interactionSource = chipInteraction
                                            )
                                            .clickable(
                                                enabled = cameraReady,
                                                interactionSource = chipInteraction,
                                                indication = null
                                            ) {
                                                val nextStr = if (isSel) aestheticFilterStrength else 1.0f
                                                aestheticSubSlider = AestheticSubSlider.STRENGTH
                                                applyAestheticPreset(preset, nextStr)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Text(
                                            text = preset.name,
                                            color = if (isSel) Color.White else LightroomTokens.TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            val aesChevRot by animateFloatAsState(
                                targetValue = if (isDeckCollapsed) 180f else 0f,
                                animationSpec = SpectraMotion.fastEaseTween(200),
                                label = "aesChevRot"
                            )
                            val aesToggleInteraction = rememberLiquidInteractionSource()
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .liquidGlassButton(
                                        cornerRadius = 50.dp,
                                        selected = !isDeckCollapsed,
                                        accentColor = LightroomTokens.AccentBlue,
                                        tintColor = Color(0xFF141B28),
                                        tintAlpha = if (!isDeckCollapsed) 0.60f else 0.22f,
                                        interactionSource = aesToggleInteraction,
                                        shape = CircleShape
                                    )
                                    .clickable(
                                        interactionSource = aesToggleInteraction,
                                        indication = null
                                    ) { isDeckCollapsed = !isDeckCollapsed },
                                contentAlignment = Alignment.Center
                            ) {
                                ChevronIcon(
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp).rotate(aesChevRot)
                                )
                            }
                        }
                    }
                            }
                }

                        CameraDeckKind.PRO -> {
                            // B) PRO & IR LAB iOS 26 Liquid Glass Kontrol Paneli (Canlı Mercek Kırılması + Slider Sürüklerken %100 Saydam!)
                            val proDeckRoute = remember(isDeckCollapsed, activeTab, isColorSubPanelOpen, colorPanelMode) {
                                val depth = when {
                                    isDeckCollapsed -> 0
                                    activeTab == ControlTab.RENK && isColorSubPanelOpen -> 2
                                    else -> 1
                                }
                                ProDeckRoute(depth = depth, tab = activeTab, colorMode = colorPanelMode)
                            }
                            LiquidGlassBackdropScope(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassPanel(
                                        cornerRadius = if (isDeckCollapsed) 26.dp else 22.dp,
                                        tintColor = Color(0xFF0A0C10),
                                        tintAlpha = 0.18f,
                                        visibility = deckBgAlpha,
                                        elevated = true,
                                        blurRadius = 3.5.dp,
                                        refractStrength = 32.dp
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AnimatedContent(
                                    targetState = proDeckRoute,
                                    transitionSpec = {
                                        when {
                                            targetState.depth > initialState.depth -> {
                                                // İleri drill-down: sağdan sola akıcı geçiş
                                                (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(185)) { it / 5 } +
                                                    fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                                                    (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(130)) { -it / 7 } +
                                                        fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                                            }
                                            targetState.depth < initialState.depth -> {
                                                // Geri dönüş (← veya Back): soldan sağa doğal dönüş
                                                (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(185)) { -it / 5 } +
                                                    fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                                                    (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(130)) { it / 7 } +
                                                        fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                                            }
                                            else -> {
                                                fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                                            }
                                        } using SizeTransform(clip = true) { _, _ -> SpectraMotion.panelSizeSpring() }
                                    },
                                    label = "proDeckDrillDown"
                                ) { route ->
                                    val routeInColorChooser = route.depth == 1 && route.tab == ControlTab.RENK
                                    val activeSubMenuTitle = when (route.tab) {
                                        ControlTab.BD -> stringResource(R.string.chip_wb)
                                        ControlTab.POZ -> stringResource(R.string.chip_exposure)
                                        ControlTab.OLCUM -> stringResource(R.string.chip_metering)
                                        ControlTab.RENK -> when (route.colorMode) {
                                            ColorPanelMode.GENEL -> stringResource(R.string.color_mode_general)
                                            ColorPanelMode.BANTLAR -> stringResource(R.string.color_mode_bands)
                                            ColorPanelMode.PIPET -> stringResource(R.string.color_mode_pipette)
                                            ColorPanelMode.FILM_LUT -> "Film·LUT"
                                        }
                                    }

                                    // Tek seviye alt menü içeriği (ana menü çubuğu bu sırada tamamen gizlenir!)
                                    if (route.depth > 0) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                        if (!routeInColorChooser) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .alpha(ghostChromeAlpha),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                val backInteraction = rememberLiquidInteractionSource()
                                                Row(
                                                    modifier = Modifier
                                                        .height(26.dp)
                                                        .liquidGlassButton(
                                                            cornerRadius = 50.dp,
                                                            selected = false,
                                                            tintColor = Color(0xFF141B28),
                                                            tintAlpha = 0.22f,
                                                            interactionSource = backInteraction
                                                        )
                                                        .clickable(
                                                            interactionSource = backInteraction,
                                                            indication = null
                                                        ) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            if (route.tab == ControlTab.RENK && route.depth == 2) {
                                                                isColorSubPanelOpen = false
                                                                isColorPipetteActive = false
                                                            } else {
                                                                isDeckCollapsed = true
                                                                isPickerActive = false
                                                                isColorPipetteActive = false
                                                                isExposureBoxPicking = false
                                                            }
                                                        }
                                                        .padding(horizontal = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    LrBackIcon(tint = LightroomTokens.TextPrimary, modifier = Modifier.size(13.dp))
                                                    Text(
                                                        text = activeSubMenuTitle,
                                                        color = LightroomTokens.TextPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                                if (route.tab == ControlTab.RENK && route.depth == 2) {
                                                    val doneInteraction = rememberLiquidInteractionSource()
                                                    Box(
                                                        modifier = Modifier
                                                            .height(26.dp)
                                                            .liquidGlassButton(
                                                                cornerRadius = 50.dp,
                                                                selected = true,
                                                                accentColor = LightroomTokens.AccentBlue,
                                                                tintAlpha = 0.62f,
                                                                interactionSource = doneInteraction
                                                            )
                                                            .clickable(
                                                                interactionSource = doneInteraction,
                                                                indication = null
                                                            ) {
                                                                isColorSubPanelOpen = false
                                                                isDeckCollapsed = true
                                                                isColorPipetteActive = false
                                                            }
                                                            .padding(horizontal = 10.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.lr_action_done),
                                                            color = Color.White,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        when (route.tab) {
                                ControlTab.BD -> {
                                    LightroomSlimSlider(
                                        label = stringResource(R.string.slider_kelvin),
                                        valueText = "${kelvinValue.toInt()} K",
                                        value = kelvinValue,
                                        defaultValue = 5500f,
                                        valueRange = KELVIN_MIN..KELVIN_MAX,
                                        gradient = Brush.horizontalGradient(
                                            colors = listOf(Color(0xFFFF6B2B), Color(0xFFFFF4E6), IrPalette.IrCyan)
                                        ),
                                        enabled = cameraReady,
                                        isModified = abs(kelvinValue - liveAutoKelvin) > 120f,
                                        snapTolerance = 140f,
                                        accentColor = IrPalette.IrAmber,
                                        onDraggingChange = { isAnySliderDragging = it },
                                        onReset = {
                                            kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
                                            updatePreviewSettings()
                                        },
                                        onValueChange = {
                                            kelvinValue = it
                                            updatePreviewSettings()
                                        }
                                    )

                                    LightroomSlimSlider(
                                        label = stringResource(R.string.slider_tint),
                                        valueText = formatSigned(tintValue),
                                        value = tintValue,
                                        defaultValue = 0f,
                                        valueRange = -100f..100f,
                                        gradient = Brush.horizontalGradient(
                                            colors = listOf(IrPalette.IrEmerald, Color(0xFFE2E8F0), IrPalette.IrMagenta)
                                        ),
                                        enabled = cameraReady,
                                        isModified = abs(tintValue - liveAutoTint) > 3f,
                                        snapTolerance = 4f,
                                        accentColor = IrPalette.IrAmber,
                                        onDraggingChange = { isAnySliderDragging = it },
                                        onReset = {
                                            tintValue = liveAutoTint.coerceIn(-100f, 100f)
                                            updatePreviewSettings()
                                        },
                                        onValueChange = {
                                            tintValue = it
                                            updatePreviewSettings()
                                        }
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(ghostChromeAlpha),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ActionPillButton(
                                            label = stringResource(R.string.action_auto_calibrate),
                                            selected = false,
                                            accentColor = IrPalette.IrAmber,
                                            enabled = cameraReady,
                                            modifier = Modifier.weight(1f),
                                            leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                                            onClick = { runAutoCalibrate() }
                                        )
                                        ActionPillButton(
                                            label = if (isPickerActive) stringResource(R.string.action_spot_wb_active) else stringResource(R.string.action_spot_wb),
                                            selected = isPickerActive,
                                            accentColor = IrPalette.IrAmber,
                                            enabled = cameraReady,
                                            modifier = Modifier.weight(1f),
                                            leadingIcon = { tint -> TargetCrosshairIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                                            onClick = {
                                                isPickerActive = !isPickerActive
                                                if (isPickerActive) {
                                                    isColorPipetteActive = false
                                                    showStatus(strTapWb)
                                                }
                                            }
                                        )
                                    }
                                }

                                ControlTab.POZ -> {
                                    val evSliderBlock: @Composable () -> Unit = {
                                        if (aeRange.upper > aeRange.lower) {
                                            val minEv = aeRange.lower.toFloat()
                                            val maxEv = aeRange.upper.toFloat()
                                            val evBadge = "${formatSignedDecimal(evDisplayVal, appLocale)} $strEvShort"
                                            ProGradientSliderRow(
                                                label = stringResource(R.string.slider_exposure),
                                                valueBadge = evBadge,
                                                isModified = exposureEvIndex != 0,
                                                value = exposureEvIndex.toFloat(),
                                                defaultValue = 0f,
                                                snapTolerance = 0.45f,
                                                valueRange = minEv..maxEv,
                                                enabled = cameraReady,
                                                gradient = Brush.horizontalGradient(
                                                    colors = listOf(Color(0xFF1E293B), Color(0xFF94A3B8), Color(0xFFFEF08A))
                                                ),
                                                onDraggingChange = { isAnySliderDragging = it },
                                                onStepMinus = {
                                                    exposureEvIndex = (exposureEvIndex - 1).coerceIn(aeRange.lower, aeRange.upper)
                                                    updatePreviewSettings()
                                                },
                                                onStepPlus = {
                                                    exposureEvIndex = (exposureEvIndex + 1).coerceIn(aeRange.lower, aeRange.upper)
                                                    updatePreviewSettings()
                                                },
                                                onReset = {
                                                    exposureEvIndex = 0
                                                    updatePreviewSettings()
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onValueChange = {
                                                    exposureEvIndex = it.roundToInt().coerceIn(aeRange.lower, aeRange.upper)
                                                    updatePreviewSettings()
                                                }
                                            )
                                        }
                                    }

                                    if (supportsManualSensor) {
                                        val manualMeterEv = (
                                            kotlin.math.ln(
                                                (measuredRegionBrightness.coerceIn(4, 252) / 118.0f).toDouble()
                                            ) / kotlin.math.ln(2.0)
                                        ).toFloat().coerceIn(-3f, 3f)
                                        ManualIsoShutterControls(
                                            subMode = exposureSubMode,
                                            onSubModeChange = { nextMode ->
                                                exposureSubMode = nextMode
                                                if (nextMode == ExposureControlSubMode.AUTO_EV) {
                                                    if (manualExposureActive) {
                                                        manualExposureActive = false
                                                        updatePreviewSettings()
                                                    }
                                                } else if (!manualExposureActive) {
                                                    manualIso = liveSensorIso.coerceIn(isoRange.lower, isoRange.upper)
                                                    manualShutterNs = liveSensorShutterNs.coerceIn(shutterRangeNs.lower, shutterRangeNs.upper)
                                                    manualExposureActive = true
                                                    updatePreviewSettings()
                                                }
                                            },
                                            manualExposureActive = manualExposureActive,
                                            manualMeterEv = manualMeterEv,
                                            isoValue = manualIso,
                                            isoRange = isoRange,
                                            shutterNs = manualShutterNs,
                                            shutterRangeNs = shutterRangeNs,
                                            onUpdateIso = { newIso ->
                                                manualIso = newIso.coerceIn(isoRange.lower, isoRange.upper)
                                                manualExposureActive = true
                                                updatePreviewSettings()
                                            },
                                            onUpdateShutterNs = { newNs ->
                                                manualShutterNs = newNs.coerceIn(shutterRangeNs.lower, shutterRangeNs.upper)
                                                manualExposureActive = true
                                                updatePreviewSettings()
                                            },
                                            onSwitchToAutoEv = {
                                                manualExposureActive = false
                                                exposureSubMode = ExposureControlSubMode.AUTO_EV
                                                updatePreviewSettings()
                                            },
                                            enabled = cameraReady,
                                            ghostAlpha = ghostChromeAlpha,
                                            onDraggingChange = { isAnySliderDragging = it },
                                            autoEvContent = evSliderBlock
                                        )
                                    } else {
                                        evSliderBlock()
                                    }

                                    // Dengeli 3'lü pozlama araç satırı: Vurgu koruma + AE Kilit + Zebra uyarısı
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(ghostChromeAlpha),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ActionPillButton(
                                            label = stringResource(R.string.action_highlight_guard),
                                            selected = highlightProtectionEnabled,
                                            accentColor = IrPalette.IrTeal,
                                            enabled = cameraReady,
                                            modifier = Modifier.weight(1.1f),
                                            leadingIcon = { tint -> ShieldIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                            onClick = {
                                                highlightProtectionEnabled = !highlightProtectionEnabled
                                                measureAndApplyExposureMetering(applyEvAdjust = highlightProtectionEnabled)
                                                showStatus(if (highlightProtectionEnabled) strHighlightOn else strHighlightOff)
                                            }
                                        )
                                        ActionPillButton(
                                            label = stringResource(R.string.action_ae_lock),
                                            selected = aeLockEnabled,
                                            accentColor = IrPalette.IrAmber,
                                            enabled = cameraReady,
                                            modifier = Modifier.weight(0.95f),
                                            leadingIcon = { tint -> LockIcon(locked = aeLockEnabled, tint = tint, modifier = Modifier.size(12.dp)) },
                                            onClick = {
                                                aeLockEnabled = !aeLockEnabled
                                                updatePreviewSettings()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                showStatus(
                                                    resources.getString(
                                                        if (aeLockEnabled) R.string.status_ae_lock_on
                                                        else R.string.status_ae_lock_off
                                                    )
                                                )
                                            }
                                        )
                                        ActionPillButton(
                                            label = stringResource(R.string.action_zebra),
                                            selected = showZebra,
                                            accentColor = IrPalette.IrCoral,
                                            enabled = cameraReady,
                                            modifier = Modifier.weight(0.85f),
                                            leadingIcon = { tint -> ZebraIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                            onClick = {
                                                showZebra = !showZebra
                                                showStatus(if (showZebra) strZebraOn else strZebraOff)
                                            }
                                        )
                                    }
                                }

                                ControlTab.RENK -> {
                                    if (route.depth == 1) {
                                        // Seviye 1: Sadece Liquid Glass [←] + 4 kompakt Renk alt menü seçeneği (tek satır!)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .alpha(ghostChromeAlpha),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val colorBackInteraction = rememberLiquidInteractionSource()
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .liquidGlassButton(
                                                        cornerRadius = 50.dp,
                                                        selected = false,
                                                        tintColor = Color(0xFF141B28),
                                                        tintAlpha = 0.22f,
                                                        interactionSource = colorBackInteraction,
                                                        shape = CircleShape
                                                    )
                                                    .clickable(
                                                        interactionSource = colorBackInteraction,
                                                        indication = null
                                                    ) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        isDeckCollapsed = true
                                                        isColorPipetteActive = false
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LrBackIcon(tint = LightroomTokens.TextPrimary, modifier = Modifier.size(15.dp))
                                            }

                                            val colorEntries = listOf(
                                                Triple(ColorPanelMode.GENEL, stringResource(R.string.color_mode_general), abs(saturationValue - DEFAULT_SATURATION) > 0.02f || abs(contrastValue - DEFAULT_CONTRAST) > 0.02f),
                                                Triple(ColorPanelMode.BANTLAR, stringResource(R.string.color_mode_bands), colorBandsConfig.hasAnyModification),
                                                Triple(ColorPanelMode.PIPET, stringResource(R.string.color_mode_pipette), targetedColorConfig.isActive),
                                                Triple(ColorPanelMode.FILM_LUT, "Film·LUT", activeLookGrade.hasFilmFx || activeLut != null)
                                            )
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                colorEntries.forEach { (mode, lbl, mod) ->
                                                    val entryInteraction = rememberLiquidInteractionSource()
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(30.dp)
                                                            .liquidGlassButton(
                                                                cornerRadius = 50.dp,
                                                                selected = false,
                                                                tintColor = Color(0xFF141B28),
                                                                tintAlpha = 0.22f,
                                                                interactionSource = entryInteraction
                                                            )
                                                            .clickable(
                                                                enabled = cameraReady,
                                                                interactionSource = entryInteraction,
                                                                indication = null
                                                            ) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                colorPanelMode = mode
                                                                isColorSubPanelOpen = true
                                                                if (mode != ColorPanelMode.PIPET) {
                                                                    isColorPipetteActive = false
                                                                }
                                                            }
                                                            .padding(horizontal = 4.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = lbl,
                                                            color = LightroomTokens.TextPrimary,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (mod) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.TopEnd)
                                                                    .padding(top = 4.dp, end = 4.dp)
                                                                    .size(4.5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(LightroomTokens.ModifiedDot)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                    when (route.colorMode) {
                                        ColorPanelMode.GENEL -> {
                                            val satStr = String.format(appLocale, "%.2f", saturationValue)
                                            val conStr = String.format(appLocale, "%.2f", contrastValue)
                                            SegmentedChoiceRow(
                                                options = listOf(
                                                    ColorSubSlider.DOYGUNLUK to "${stringResource(R.string.slider_saturation)} · ${satStr}x",
                                                    ColorSubSlider.KONTRAST to "${stringResource(R.string.slider_contrast)} · ${conStr}x"
                                                ),
                                                selected = activeColorSubSlider,
                                                enabled = cameraReady,
                                                modifier = Modifier.alpha(ghostChromeAlpha),
                                                onSelect = { activeColorSubSlider = it }
                                            )

                                            if (activeColorSubSlider == ColorSubSlider.DOYGUNLUK) {
                                                ProGradientSliderRow(
                                                    label = stringResource(R.string.slider_saturation),
                                                    valueBadge = "${satStr}x",
                                                    isModified = abs(saturationValue - DEFAULT_SATURATION) > 0.02f,
                                                    value = saturationValue,
                                                    defaultValue = DEFAULT_SATURATION,
                                                    snapTolerance = 0.04f,
                                                    valueRange = 0.50f..2.00f,
                                                    enabled = cameraReady,
                                                    gradient = Brush.horizontalGradient(
                                                        colors = listOf(
                                                            Color(0xFF64748B),
                                                            Color(0xFF94A3B8),
                                                            Color(0xFF22C55E),
                                                            Color(0xFFF59E0B),
                                                            Color(0xFFEF4444)
                                                        )
                                                    ),
                                                    onDraggingChange = { isAnySliderDragging = it },
                                                    onStepMinus = {
                                                        saturationValue = (saturationValue - 0.05f).coerceIn(0.50f, 2.00f)
                                                        updatePreviewSettings()
                                                    },
                                                    onStepPlus = {
                                                        saturationValue = (saturationValue + 0.05f).coerceIn(0.50f, 2.00f)
                                                        updatePreviewSettings()
                                                    },
                                                    onReset = {
                                                        saturationValue = DEFAULT_SATURATION
                                                        updatePreviewSettings()
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onValueChange = {
                                                        saturationValue = it
                                                        updatePreviewSettings()
                                                    }
                                                )
                                            } else {
                                                ProGradientSliderRow(
                                                    label = stringResource(R.string.slider_contrast),
                                                    valueBadge = "${conStr}x",
                                                    isModified = abs(contrastValue - DEFAULT_CONTRAST) > 0.02f,
                                                    value = contrastValue,
                                                    defaultValue = DEFAULT_CONTRAST,
                                                    snapTolerance = 0.04f,
                                                    valueRange = 0.60f..1.80f,
                                                    enabled = cameraReady,
                                                    gradient = Brush.horizontalGradient(
                                                        colors = listOf(Color(0xFF475569), Color(0xFFCBD5E1), Color.White)
                                                    ),
                                                    onDraggingChange = { isAnySliderDragging = it },
                                                    onStepMinus = {
                                                        contrastValue = (contrastValue - 0.05f).coerceIn(0.60f, 1.80f)
                                                        updatePreviewSettings()
                                                    },
                                                    onStepPlus = {
                                                        contrastValue = (contrastValue + 0.05f).coerceIn(0.60f, 1.80f)
                                                        updatePreviewSettings()
                                                    },
                                                    onReset = {
                                                        contrastValue = DEFAULT_CONTRAST
                                                        updatePreviewSettings()
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onValueChange = {
                                                        contrastValue = it
                                                        updatePreviewSettings()
                                                    }
                                                )
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .alpha(ghostChromeAlpha),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                ActionPillButton(
                                                    label = stringResource(R.string.action_auto_contrast),
                                                    selected = false,
                                                    accentColor = IrPalette.IrAmber,
                                                    enabled = cameraReady,
                                                    modifier = Modifier.weight(1f),
                                                    leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                                    onClick = { runAutoContrast() }
                                                )
                                                ActionPillButton(
                                                    label = stringResource(R.string.action_channel_swap),
                                                    selected = channelSwapEnabled,
                                                    accentColor = IrPalette.IrCyan,
                                                    enabled = cameraReady,
                                                    modifier = Modifier.weight(1f),
                                                    leadingIcon = { tint -> SwapChannelIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                                    onClick = {
                                                        channelSwapEnabled = !channelSwapEnabled
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        showStatus(
                                                            resources.getString(
                                                                if (channelSwapEnabled) R.string.status_channel_swap_on
                                                                else R.string.status_channel_swap_off
                                                            )
                                                        )
                                                    }
                                                )
                                                ActionPillButton(
                                                    label = stringResource(R.string.action_color_pipette),
                                                    selected = isColorPipetteActive,
                                                    accentColor = IrPalette.IrTeal,
                                                    enabled = cameraReady,
                                                    modifier = Modifier.weight(0.85f),
                                                    leadingIcon = { tint -> PipetteIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                                    onClick = {
                                                        colorPanelMode = ColorPanelMode.PIPET
                                                        isColorPipetteActive = true
                                                        isPickerActive = false
                                                        isExposureBoxPicking = false
                                                        showStatus(strTapColor)
                                                    }
                                                )
                                            }
                                        }

                                        ColorPanelMode.BANTLAR -> {
                                            val activeBands = selectedColorBands.ifEmpty { setOf(ColorBand.RED) }
                                            val orderedSelected = ColorBand.entries.filter { it in activeBands }
                                            val primaryBand = orderedSelected.first()
                                            val isMultiSelection = orderedSelected.size > 1
                                            val avgHue = orderedSelected.sumOf { colorBandsConfig.get(it).deltaHue.toDouble() }.toFloat() / orderedSelected.size
                                            val avgSat = orderedSelected.sumOf { colorBandsConfig.get(it).deltaSat.toDouble() }.toFloat() / orderedSelected.size
                                            val avgLum = orderedSelected.sumOf { colorBandsConfig.get(it).deltaLum.toDouble() }.toFloat() / orderedSelected.size
                                            val bandLabel = if (isMultiSelection) {
                                                stringResource(R.string.bands_selected_count, orderedSelected.size)
                                            } else {
                                                stringResource(primaryBand.labelRes)
                                            }
                                            val bandShiftedHue = (((primaryBand.centerHue + avgHue) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
                                            val bandHasHueShift = !isMultiSelection && abs(avgHue) > 1f
                                            val selectedModified = orderedSelected.any { colorBandsConfig.get(it).isModified }
                                            val satGradColors = if (isMultiSelection) {
                                                listOf(Color(0xFF475569)) + orderedSelected.map { it.swatchColor }
                                            } else {
                                                listOf(Color(0xFF475569), primaryBand.swatchColor)
                                            }
                                            val lumGradColors = if (isMultiSelection) {
                                                listOf(Color(0xFF1E293B)) + orderedSelected.map { it.swatchColor } + listOf(Color.White)
                                            } else {
                                                listOf(Color(0xFF1E293B), primaryBand.swatchColor, Color.White)
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .alpha(ghostChromeAlpha),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.weight(1f, fill = false)
                                                ) {
                                                    if (isMultiSelection) {
                                                        orderedSelected.take(4).forEach { selBand ->
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(11.dp)
                                                                    .clip(CircleShape)
                                                                    .background(selBand.swatchColor)
                                                                    .border(0.9.dp, Color.White.copy(alpha = 0.78f), CircleShape)
                                                            )
                                                        }
                                                        if (orderedSelected.size > 4) {
                                                            Text(
                                                                text = "+${orderedSelected.size - 4}",
                                                                color = IrPalette.TextSecondary,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    } else {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(13.dp)
                                                                .clip(CircleShape)
                                                                .background(primaryBand.swatchColor)
                                                                .border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                                                        )
                                                        if (bandHasHueShift) {
                                                            val shiftedBandColor = Color.hsv(
                                                                hue = bandShiftedHue,
                                                                saturation = (0.85f * (1f + avgSat * 0.5f)).coerceIn(0.25f, 1f),
                                                                value = (0.94f + avgLum * 0.35f).coerceIn(0.30f, 1f)
                                                            )
                                                            Text(
                                                                text = "→",
                                                                color = IrPalette.TextSecondary,
                                                                fontSize = 10.sp
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(13.dp)
                                                                    .clip(CircleShape)
                                                                    .background(shiftedBandColor)
                                                                    .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = if (bandHasHueShift) {
                                                            "$bandLabel → ${getHueName(context, bandShiftedHue)}"
                                                        } else {
                                                            bandLabel
                                                        },
                                                        color = IrPalette.TextPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.action_multi_select),
                                                        color = if (isMultiBandMode) IrPalette.IrAmber else IrPalette.TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (isMultiBandMode) FontWeight.Bold else FontWeight.SemiBold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(
                                                                if (isMultiBandMode) IrPalette.IrAmber.copy(alpha = 0.20f)
                                                                else Color.White.copy(alpha = 0.07f)
                                                            )
                                                            .border(
                                                                0.8.dp,
                                                                if (isMultiBandMode) IrPalette.IrAmber.copy(alpha = 0.78f)
                                                                else IrPalette.BorderSubtle,
                                                                RoundedCornerShape(6.dp)
                                                            )
                                                            .clickable(enabled = cameraReady) {
                                                                isMultiBandMode = !isMultiBandMode
                                                                if (!isMultiBandMode) {
                                                                    selectedColorBands = setOf(primaryBand)
                                                                }
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                    if (isMultiBandMode) {
                                                        val allSelected = activeBands.size == ColorBand.entries.size
                                                        Text(
                                                            text = stringResource(R.string.action_select_all_bands),
                                                            color = if (allSelected) IrPalette.IrCyan else IrPalette.TextSecondary,
                                                            fontSize = 10.sp,
                                                            fontWeight = if (allSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(
                                                                    if (allSelected) IrPalette.IrCyan.copy(alpha = 0.18f)
                                                                    else Color.White.copy(alpha = 0.07f)
                                                                )
                                                                .border(
                                                                    0.8.dp,
                                                                    if (allSelected) IrPalette.IrCyan.copy(alpha = 0.75f)
                                                                    else IrPalette.BorderSubtle,
                                                                    RoundedCornerShape(6.dp)
                                                                )
                                                                .clickable(enabled = cameraReady) {
                                                                    selectedColorBands = if (allSelected) {
                                                                        setOf(primaryBand)
                                                                    } else {
                                                                        ColorBand.entries.toSet()
                                                                    }
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                }
                                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                    if (selectedModified) {
                                                        Text(
                                                            text = stringResource(R.string.action_reset_band),
                                                            color = IrPalette.IrAmber,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(IrPalette.IrAmber.copy(alpha = 0.14f))
                                                                .clickable(enabled = cameraReady) {
                                                                    colorBandsConfig = colorBandsConfig.updateAll(activeBands) { BandHslAdjustment() }
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                }
                                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    } else if (colorBandsConfig.hasAnyModification) {
                                                        Text(
                                                            text = stringResource(R.string.action_reset_all_bands),
                                                            color = IrPalette.IrCoral,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(IrPalette.IrCoral.copy(alpha = 0.14f))
                                                                .clickable(enabled = cameraReady) {
                                                                    colorBandsConfig = ColorBandsConfig()
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                }
                                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            ColorHistogramBandPicker(
                                                hueBins = liveHistogram.hueBins,
                                                selectedBands = activeBands,
                                                multiSelectMode = isMultiBandMode,
                                                config = colorBandsConfig,
                                                enabled = cameraReady,
                                                modifier = Modifier.alpha(ghostChromeAlpha),
                                                onSelectBand = { band ->
                                                    if (isMultiBandMode) {
                                                        selectedColorBands = if (band in activeBands && activeBands.size > 1) {
                                                            activeBands - band
                                                        } else {
                                                            activeBands + band
                                                        }
                                                    } else {
                                                        selectedColorBands = setOf(band)
                                                    }
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                },
                                                onSelectBandRange = { range ->
                                                    selectedColorBands = range.ifEmpty { setOf(ColorBand.RED) }
                                                },
                                                onLongPressBand = { band ->
                                                    isMultiBandMode = true
                                                    selectedColorBands = activeBands + band
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                            )

                                            SegmentedChoiceRow(
                                                options = listOf(
                                                    PointColorSubSlider.TON to "${stringResource(R.string.sub_tint)} · ${formatSigned(avgHue)}°",
                                                    PointColorSubSlider.DOYGUNLUK to "${stringResource(R.string.sub_sat_short)} · ${formatSigned(avgSat * 100f)}%",
                                                    PointColorSubSlider.PARLAKLIK to "${stringResource(R.string.sub_lum_short)} · ${formatSigned(avgLum * 100f)}%"
                                                ),
                                                selected = activeBandSubSlider,
                                                enabled = cameraReady,
                                                modifier = Modifier.alpha(ghostChromeAlpha),
                                                onSelect = { activeBandSubSlider = it }
                                            )

                                            when (activeBandSubSlider) {
                                                PointColorSubSlider.TON -> {
                                                    val bandSpectrum = remember(primaryBand) {
                                                        val base = primaryBand.centerHue
                                                        List(9) { idx ->
                                                            val offset = -180f + idx * 45f
                                                            val h = (((base + offset) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
                                                            Color.hsv(h, 0.88f, 0.96f)
                                                        }
                                                    }
                                                    ProGradientSliderRow(
                                                        label = "$bandLabel · ${stringResource(R.string.sub_tint)}",
                                                        valueBadge = "${formatSigned(avgHue)}°",
                                                        isModified = orderedSelected.any { abs(colorBandsConfig.get(it).deltaHue) > 0.5f },
                                                        value = avgHue,
                                                        defaultValue = 0f,
                                                        snapTolerance = 5f,
                                                        valueRange = -180f..180f,
                                                        enabled = cameraReady,
                                                        gradient = Brush.horizontalGradient(bandSpectrum),
                                                        onDraggingChange = { isAnySliderDragging = it },
                                                        onStepMinus = {
                                                            colorBandsConfig = colorBandsConfig.updateAll(activeBands) {
                                                                it.copy(deltaHue = (it.deltaHue - 10f).coerceIn(-180f, 180f))
                                                            }
                                                        },
                                                        onStepPlus = {
                                                            colorBandsConfig = colorBandsConfig.updateAll(activeBands) {
                                                                it.copy(deltaHue = (it.deltaHue + 10f).coerceIn(-180f, 180f))
                                                            }
                                                        },
                                                        onReset = {
                                                            colorBandsConfig = colorBandsConfig.updateAll(activeBands) { it.copy(deltaHue = 0f) }
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onValueChange = { newVal ->
                                                            colorBandsConfig = if (activeBands.size == 1) {
                                                                colorBandsConfig.update(primaryBand) { it.copy(deltaHue = newVal) }
                                                            } else {
                                                                val liveAvg = activeBands.sumOf { colorBandsConfig.get(it).deltaHue.toDouble() }.toFloat() / activeBands.size
                                                                val delta = newVal - liveAvg
                                                                colorBandsConfig.updateAll(activeBands) {
                                                                    it.copy(deltaHue = (it.deltaHue + delta).coerceIn(-180f, 180f))
                                                                }
                                                            }
                                                        }
                                                    )
                                                }

                                                PointColorSubSlider.DOYGUNLUK -> ProGradientSliderRow(
                                                    label = "$bandLabel · ${stringResource(R.string.slider_saturation)}",
                                                    valueBadge = "${formatSigned(avgSat * 100f)}%",
                                                    isModified = orderedSelected.any { abs(colorBandsConfig.get(it).deltaSat) > 0.02f },
                                                    value = avgSat,
                                                    defaultValue = 0f,
                                                    snapTolerance = 0.05f,
                                                    valueRange = -1.0f..1.0f,
                                                    enabled = cameraReady,
                                                    gradient = Brush.horizontalGradient(satGradColors),
                                                    onDraggingChange = { isAnySliderDragging = it },
                                                    onStepMinus = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) {
                                                            it.copy(deltaSat = (it.deltaSat - 0.05f).coerceIn(-1.0f, 1.0f))
                                                        }
                                                    },
                                                    onStepPlus = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) {
                                                            it.copy(deltaSat = (it.deltaSat + 0.05f).coerceIn(-1.0f, 1.0f))
                                                        }
                                                    },
                                                    onReset = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) { it.copy(deltaSat = 0f) }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onValueChange = { newVal ->
                                                        colorBandsConfig = if (activeBands.size == 1) {
                                                            colorBandsConfig.update(primaryBand) { it.copy(deltaSat = newVal) }
                                                        } else {
                                                            val liveAvg = activeBands.sumOf { colorBandsConfig.get(it).deltaSat.toDouble() }.toFloat() / activeBands.size
                                                            val delta = newVal - liveAvg
                                                            colorBandsConfig.updateAll(activeBands) {
                                                                it.copy(deltaSat = (it.deltaSat + delta).coerceIn(-1.0f, 1.0f))
                                                            }
                                                        }
                                                    }
                                                )

                                                PointColorSubSlider.PARLAKLIK -> ProGradientSliderRow(
                                                    label = "$bandLabel · ${stringResource(R.string.sub_lum_short)}",
                                                    valueBadge = "${formatSigned(avgLum * 100f)}%",
                                                    isModified = orderedSelected.any { abs(colorBandsConfig.get(it).deltaLum) > 0.02f },
                                                    value = avgLum,
                                                    defaultValue = 0f,
                                                    snapTolerance = 0.05f,
                                                    valueRange = -1.0f..1.0f,
                                                    enabled = cameraReady,
                                                    gradient = Brush.horizontalGradient(lumGradColors),
                                                    onDraggingChange = { isAnySliderDragging = it },
                                                    onStepMinus = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) {
                                                            it.copy(deltaLum = (it.deltaLum - 0.05f).coerceIn(-1.0f, 1.0f))
                                                        }
                                                    },
                                                    onStepPlus = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) {
                                                            it.copy(deltaLum = (it.deltaLum + 0.05f).coerceIn(-1.0f, 1.0f))
                                                        }
                                                    },
                                                    onReset = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) { it.copy(deltaLum = 0f) }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onValueChange = { newVal ->
                                                        colorBandsConfig = if (activeBands.size == 1) {
                                                            colorBandsConfig.update(primaryBand) { it.copy(deltaLum = newVal) }
                                                        } else {
                                                            val liveAvg = activeBands.sumOf { colorBandsConfig.get(it).deltaLum.toDouble() }.toFloat() / activeBands.size
                                                            val delta = newVal - liveAvg
                                                            colorBandsConfig.updateAll(activeBands) {
                                                                it.copy(deltaLum = (it.deltaLum + delta).coerceIn(-1.0f, 1.0f))
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        ColorPanelMode.PIPET -> {
                                            LightroomColorSwapWorkbench(
                                                targetedColor = targetedColorConfig,
                                                colorZones = colorBandsConfig.colorZones,
                                                hueBins = liveHistogram.hueBins,
                                                activeSlotIndex = activeColorSlotIndex,
                                                smartPipetteMode = smartPipetteMode,
                                                isPipetteActive = isColorPipetteActive,
                                                isMaskPreviewActive = isMaskPreviewActive,
                                                isProEnabled = true,
                                                onProEnabledChange = {},
                                                showSpatialMask = false,
                                                allowProToggle = false,
                                                showCollapseButton = false,
                                                enabled = cameraReady,
                                                accentColor = IrPalette.IrAmber,
                                                ghostChromeAlpha = ghostChromeAlpha,
                                                emptyPromptText = stringResource(R.string.pipette_empty_hint),
                                                onActivatePipette = {
                                                    isColorPipetteActive = !isColorPipetteActive
                                                    if (isColorPipetteActive) {
                                                        isPickerActive = false
                                                        isExposureBoxPicking = false
                                                        showStatus(strTapColor)
                                                    }
                                                },
                                                onQuickSelectSource = { src ->
                                                    targetedColorConfig = TargetedColorConfig(
                                                        targetHue = src.hue,
                                                        targetSat = 0.85f,
                                                        targetLum = 0.50f,
                                                        hueWidth = 22f,
                                                        hueFeather = 18f,
                                                        isActive = true,
                                                        previewColorInt = src.previewColorInt
                                                    )
                                                    isColorPipetteActive = false
                                                    showStatus(resources.getString(R.string.status_color_picked, resources.getString(src.labelRes)))
                                                },
                                                onUpdateTargetedColor = { updated ->
                                                    targetedColorConfig = updated
                                                },
                                                onUpdateColorZones = { zones ->
                                                    colorBandsConfig = colorBandsConfig.copy(colorZones = zones)
                                                },
                                                onSelectSlot = { activeColorSlotIndex = it },
                                                onSelectPipetteMode = { smartPipetteMode = it },
                                                onMaskPreviewChange = { isMaskPreviewActive = it },
                                                onDraggingChange = { isAnySliderDragging = it },
                                                onStatusMessage = { showStatus(it) }
                                            )
                                        }

                                        ColorPanelMode.FILM_LUT -> {
                                            FilmFxAndLutDeckSection(
                                                lookGrade = activeLookGrade,
                                                onUpdateLookGrade = { activeLookGrade = it },
                                                savedLuts = savedLuts,
                                                activeLut = activeLut,
                                                lutIntensity = lutIntensity,
                                                onSelectLut = { activeLut = it },
                                                onLutIntensityChange = { lutIntensity = it },
                                                onImportCubeClick = { cubePickerLauncher.launch("*/*") },
                                                onExportCubeClick = {
                                                    val cfg = PhotoEditConfig(
                                                        kelvin = kelvinValue,
                                                        tint = tintValue,
                                                        contrast = contrastValue,
                                                        saturation = saturationValue,
                                                        channelSwap = channelSwapEnabled,
                                                        colorBands = colorBandsConfig,
                                                        targetedColor = targetedColorConfig,
                                                        lookGrade = activeLookGrade
                                                    )
                                                    coroutineScope.launch(Dispatchers.IO) {
                                                        CubeLutEngine.exportGradeAsCube(
                                                            context = context,
                                                            title = "SpectraS_Cam_${System.currentTimeMillis() / 1000L}",
                                                            config = cfg,
                                                            activeLut = activeLut,
                                                            lutIntensity = lutIntensity,
                                                            shareAfterSave = true
                                                        )
                                                    }
                                                },
                                                onDeleteLut = { lut ->
                                                    if (activeLut?.id == lut.id) activeLut = null
                                                    savedLuts.remove(lut)
                                                    CubeLutEngine.deleteSavedLut(context, lut.id)
                                                },
                                                enabled = cameraReady,
                                                ghostAlpha = ghostChromeAlpha,
                                                onDraggingChange = { isAnySliderDragging = it }
                                            )
                                        }
                                    }
                                    }
                                }

                                ControlTab.OLCUM -> {
                                    SegmentedChoiceRow(
                                        options = listOf(
                                            ExposureMeteringMode.FULL_SCREEN to stringResource(R.string.metering_full),
                                            ExposureMeteringMode.BOX_SPOT to stringResource(R.string.metering_box)
                                        ),
                                        selected = meteringMode,
                                        enabled = cameraReady,
                                        onSelect = { mode ->
                                            isExposureBoxPicking = false
                                            meteringMode = mode
                                            updatePreviewSettings()
                                            measureAndApplyExposureMetering(applyEvAdjust = false)
                                        }
                                    )

                                    if (meteringMode == ExposureMeteringMode.BOX_SPOT) {
                                        val selectedBoxSize = MeteringBoxSize.entries.minByOrNull {
                                            abs(exposureBoxSizeNorm - it.norm)
                                        } ?: MeteringBoxSize.ORTA

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SegmentedChoiceRow(
                                                options = listOf(
                                                    MeteringBoxSize.KUCUK to stringResource(R.string.metering_size_small),
                                                    MeteringBoxSize.ORTA to stringResource(R.string.metering_size_medium),
                                                    MeteringBoxSize.BUYUK to stringResource(R.string.metering_size_large)
                                                ),
                                                selected = selectedBoxSize,
                                                enabled = cameraReady,
                                                modifier = Modifier.weight(1.65f),
                                                onSelect = { sizeEnum ->
                                                    exposureBoxSizeNorm = sizeEnum.norm
                                                    updatePreviewSettings()
                                                    measureAndApplyExposureMetering(applyEvAdjust = false)
                                                }
                                            )
                                            ActionPillButton(
                                                label = stringResource(R.string.action_center_box),
                                                selected = false,
                                                accentColor = IrPalette.IrCyan,
                                                enabled = cameraReady,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    exposureBoxNorm = Offset(0.5f, 0.5f)
                                                    updatePreviewSettings()
                                                    measureAndApplyExposureMetering(applyEvAdjust = false)
                                                    showStatus(strBoxCentered)
                                                }
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.metering_pinch_hint),
                                            color = IrPalette.TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.metering_full_hint),
                                            color = IrPalette.TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                        } else {
                            // Ana Menü (Seviye 0): Sadece tek satır 4 kompakt araç — herhangi birine tıklanınca bu satır gizlenir ve yalnızca o alt menü açılır!
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(ghostChromeAlpha),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val chips = listOf(
                                    Triple(ControlTab.BD, stringResource(R.string.chip_wb), isWbModified),
                                    Triple(ControlTab.POZ, stringResource(R.string.chip_exposure), isEvModified),
                                    Triple(ControlTab.RENK, stringResource(R.string.chip_color), isColorModified),
                                    Triple(ControlTab.OLCUM, stringResource(R.string.chip_metering), isMeteringModified)
                                )
                                chips.forEach { (tab, title, modified) ->
                                    TabChip(
                                        title = title,
                                        selected = false,
                                        hasActiveIndicator = modified,
                                        modifier = Modifier.weight(1f),
                                        icon = { tint ->
                                            when (tab) {
                                                ControlTab.BD -> WhiteBalanceIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                ControlTab.POZ -> ExposureIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                ControlTab.RENK -> ColorWheelIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                ControlTab.OLCUM -> MeteringFrameIcon(tint = tint, modifier = Modifier.size(13.dp))
                                            }
                                        },
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            activeTab = tab
                                            isColorSubPanelOpen = false
                                            isDeckCollapsed = false
                                        }
                                    )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
            }
            }
            }

            val showShutterAdjustButtons = (showBottomToolsDeck || cameraCanUndo || cameraCanResetNow) &&
                !isRecordingVideo && !isFinalizingVideo
            val strUndoCd = stringResource(R.string.action_undo)
            val is4kActive = videoQuality == VideoQualityOption.UHD_4K && supports4kVideo
            val isHevcActive = videoCodec == VideoCodecOption.HEVC && supportsHevcVideo

            val strShutterCaptureCd = stringResource(R.string.cd_shutter_capture)
            val strShutterStartRecCd = stringResource(R.string.cd_shutter_record_start)
            val strShutterStopRecCd = stringResource(R.string.cd_shutter_record_stop)
            val strShutterDynamicCd = when {
                isRecordingVideo -> strShutterStopRecCd
                isVideoMode -> strShutterStartRecCd
                else -> strShutterCaptureCd
            }
            val renderShutterButton: @Composable () -> Unit = {
                val innerSize by animateDpAsState(
                    targetValue = when {
                        isRecordingVideo -> 24.dp
                        isShutterPressed -> 42.dp
                        else -> 48.dp
                    },
                    animationSpec = tween(140),
                    label = "shutterSize"
                )
                val innerCorner by animateDpAsState(
                    targetValue = if (isRecordingVideo) 6.dp else 24.dp,
                    animationSpec = tween(140),
                    label = "shutterCorner"
                )
                val shutterInnerColor by animateColorAsState(
                    targetValue = when {
                        !cameraReady || isFinalizingVideo -> Color(0xFF45454C)
                        isVideoMode -> LightroomTokens.Destructive
                        timerCountdown > 0 -> LightroomTokens.Destructive
                        else -> Color.White
                    },
                    animationSpec = tween(140),
                    label = "shutterInnerColor"
                )
                val shutterBorderColor = when {
                    !cameraReady -> Color.White.copy(alpha = 0.28f)
                    isRecordingVideo -> LightroomTokens.Destructive
                    timerCountdown > 0 -> LightroomTokens.Destructive.copy(alpha = 0.90f)
                    else -> Color.White.copy(alpha = 0.95f)
                }
                Box(
                    modifier = Modifier
                        .size(LiquidGlassSizes.ShutterPrimarySize)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = strShutterDynamicCd
                        }
                        .clip(CircleShape)
                        .border(2.5.dp, shutterBorderColor, CircleShape)
                        .clickable(
                            enabled = cameraReady && !isFinalizingVideo,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button
                        ) {
                            triggerCaptureWithTimer()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .clip(RoundedCornerShape(innerCorner))
                            .background(shutterInnerColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (timerCountdown > 0 && !isVideoMode) {
                            LrCloseXIcon(
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            val renderGalleryButton: @Composable () -> Unit = {
                val galleryInteraction = rememberLiquidInteractionSource()
                Box(
                    modifier = Modifier
                        .size(LiquidGlassSizes.ShutterOuterButtonSize)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = strGalleryCd
                        }
                        .liquidGlassButton(
                            cornerRadius = 50.dp,
                            selected = false,
                            tintColor = Color(0xFF0A0C10),
                            tintAlpha = 0.16f,
                            interactionSource = galleryInteraction,
                            shape = CircleShape
                        )
                        .combinedClickable(
                            enabled = !isRecordingVideo && !isFinalizingVideo,
                            interactionSource = galleryInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                if (lastCapturedIsVideo && lastCapturedUri != null) {
                                    if (!openGallerySafely(context, lastCapturedUri)) {
                                        showStatus(resources.getString(R.string.status_gallery_open_failed))
                                    }
                                } else {
                                    studioPhotoUri = lastCapturedUri
                                    studioPhotoNonce++
                                    isStudioMode = true
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!openGallerySafely(context, lastCapturedUri)) {
                                    showStatus(resources.getString(R.string.status_gallery_open_failed))
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = lastCapturedThumb
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                        if (lastCapturedIsVideo) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xAA000000)),
                                contentAlignment = Alignment.Center
                            ) {
                                LrPlayPauseIcon(
                                    isPlaying = false,
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    } else {
                        GalleryIcon(tint = LightroomTokens.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            val renderUndoButton: @Composable () -> Unit = {
                val undoInteraction = rememberLiquidInteractionSource()
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = strUndoCd
                        }
                        .alpha(if (cameraCanUndo) 1f else 0.36f)
                        .liquidGlassButton(
                            cornerRadius = 50.dp,
                            selected = false,
                            tintColor = Color(0xFF0A0C10),
                            tintAlpha = if (cameraCanUndo) 0.22f else 0.12f,
                            interactionSource = undoInteraction,
                            shape = CircleShape
                        )
                        .combinedClickable(
                            enabled = cameraCanUndo || cameraCanRedo,
                            interactionSource = undoInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                if (cameraHistoryIdx > 0) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    cameraHistoryIdx -= 1
                                    cameraUndoHistory.getOrNull(cameraHistoryIdx)?.let { snap ->
                                        applyCameraSnapshot(snap)
                                        showStatus(resources.getString(R.string.status_undone))
                                    }
                                }
                            },
                            onLongClick = {
                                if (cameraHistoryIdx >= 0 && cameraHistoryIdx < cameraUndoHistory.lastIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    cameraHistoryIdx += 1
                                    cameraUndoHistory.getOrNull(cameraHistoryIdx)?.let { snap ->
                                        applyCameraSnapshot(snap)
                                        showStatus(resources.getString(R.string.status_redone))
                                    }
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    LrUndoIcon(tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            val renderResetButton: @Composable () -> Unit = {
                val resetInteraction = rememberLiquidInteractionSource()
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = strResetAllCd
                        }
                        .alpha(if (cameraCanResetNow) 1f else 0.36f)
                        .liquidGlassButton(
                            cornerRadius = 50.dp,
                            selected = cameraCanResetNow,
                            accentColor = LightroomTokens.Destructive,
                            tintColor = Color(0xFF0A0C10),
                            tintAlpha = if (cameraCanResetNow) 0.42f else 0.12f,
                            interactionSource = resetInteraction,
                            shape = CircleShape
                        )
                        .clickable(
                            enabled = cameraCanResetNow,
                            interactionSource = resetInteraction,
                            indication = null,
                            role = Role.Button
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            performCameraResetAll()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ResetIcon(
                        tint = if (cameraCanResetNow) Color.White else LightroomTokens.TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            val renderFlipCameraButton: @Composable () -> Unit = {
                if (hasFrontCamera) {
                    val flipInteraction = rememberLiquidInteractionSource()
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = strFlipCameraCd
                            }
                            .liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = useFrontCamera,
                                accentColor = LightroomTokens.AccentBlue,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = if (useFrontCamera) 0.65f else 0.16f,
                                interactionSource = flipInteraction,
                                shape = CircleShape
                            )
                            .clickable(
                                enabled = cameraReady && !isRecordingVideo && !isFinalizingVideo,
                                interactionSource = flipInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                useFrontCamera = !useFrontCamera
                                holder.useFrontCamera = useFrontCamera
                                holder.hasRealAutoTransform = false
                                holder.lastAutoColorTransform = null
                                holder.hasRealHardwareGains = false
                                holder.lastAwbState = CaptureResult.CONTROL_AWB_STATE_INACTIVE
                                if (experienceMode == ExperienceMode.PRO && !isAutoMode) {
                                    isAutoMode = true
                                    pendingProAutoSeed = true
                                }
                                manualFocusActive = false
                                holder.manualFocusActive = false
                                holder.selectedResolution = null
                                holder.previewFallbackLevel = 0
                                zoomRatio = 1f
                                holder.currentZoomRatio = 1f
                                if (useFrontCamera && flashMode != FlashMode.OFF) {
                                    flashMode = FlashMode.OFF
                                    holder.flashMode = FlashMode.OFF
                                }
                                showStatus(
                                    resources.getString(
                                        if (useFrontCamera) R.string.status_camera_front
                                        else R.string.status_camera_back
                                    )
                                )
                                cameraHandler.post { closeCameraInternal(releaseReader = true) }
                                surfaceGeneration += 1
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        FlipCameraIcon(
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(44.dp))
                }
            }

            val renderVideoToggleChip: @Composable () -> Unit = {
                val videoBtnInteraction = rememberLiquidInteractionSource()
                Row(
                    modifier = Modifier
                        .height(LiquidGlassSizes.CompactPillHeight)
                        .liquidGlassButton(
                            cornerRadius = 50.dp,
                            selected = isVideoMode,
                            accentColor = LightroomTokens.Destructive,
                            tintColor = Color(0xFF141B28),
                            tintAlpha = if (isVideoMode) 0.72f else 0.24f,
                            interactionSource = videoBtnInteraction
                        )
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            selected = isVideoMode
                        }
                        .clickable(
                            enabled = !isRecordingVideo && !isFinalizingVideo,
                            interactionSource = videoBtnInteraction,
                            indication = null,
                            role = Role.Button
                        ) {
                            switchCaptureMode(wantVideo = !isVideoMode)
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (isVideoMode) Color.White else LightroomTokens.Destructive)
                    )
                    Text(
                        text = stringResource(R.string.capture_mode_video).uppercase(appLocale),
                        color = if (isVideoMode) Color.White else LightroomTokens.TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                        maxLines = 1
                    )
                }
            }

            val renderModeItem: @Composable (ExperienceMode, String) -> Unit = { mode, label ->
                val isSel = experienceMode == mode
                val indicatorWidth by animateDpAsState(
                    targetValue = if (isSel) 18.dp else 0.dp,
                    animationSpec = SpectraMotion.panelSizeSpring(),
                    label = "modeIndW"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            selected = isSel
                        }
                        .clickable(enabled = !isRecordingVideo && !isFinalizingVideo, role = Role.Tab) {
                            if (experienceMode != mode) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isDeckCollapsed = true
                                isColorSubPanelOpen = false
                                switchExperienceMode(mode, announce = true)
                            }
                        }
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = label.uppercase(appLocale),
                        color = if (isSel) Color.White else LightroomTokens.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.5.sp,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .width(indicatorWidth)
                            .height(1.8.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (isSel) LightroomTokens.AccentBlue else Color.Transparent)
                    )
                }
            }

            if (isExpandedLandscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    cameraViewfinderArea(Modifier.weight(1f).fillMaxHeight())
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(LightroomTokens.Hairline)
                    )
                    Column(
                        modifier = Modifier
                            .width(116.dp)
                            .fillMaxHeight()
                            .background(LightroomTokens.CanvasBlack)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isRecordingVideo && !isFinalizingVideo) {
                                renderModeItem(ExperienceMode.COLOR_SWAP, stringResource(R.string.mode_color_swap_short))
                                renderModeItem(ExperienceMode.AESTHETIC, strModeCameraShort)
                                renderModeItem(ExperienceMode.PRO, strModePro)
                                renderVideoToggleChip()
                            }
                            if (isVideoMode) {
                                val resInteraction = rememberLiquidInteractionSource()
                                Box(
                                    modifier = Modifier
                                        .liquidGlassButton(
                                            cornerRadius = 50.dp,
                                            selected = is4kActive,
                                            accentColor = LightroomTokens.AccentBlue,
                                            tintAlpha = if (is4kActive) 0.62f else 0.24f,
                                            interactionSource = resInteraction
                                        )
                                        .clickable(
                                            enabled = supports4kVideo && !isRecordingVideo && !isFinalizingVideo,
                                            interactionSource = resInteraction,
                                            indication = null
                                        ) { toggleVideoQuality() }
                                        .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                ) {
                                    Text(
                                        text = if (is4kActive) "4K" else "1080p",
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (supportsHevcVideo) {
                                    val codecInteraction = rememberLiquidInteractionSource()
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = isHevcActive,
                                                accentColor = LightroomTokens.AccentBlue,
                                                tintAlpha = if (isHevcActive) 0.62f else 0.24f,
                                                interactionSource = codecInteraction
                                            )
                                            .clickable(
                                                enabled = !isRecordingVideo && !isFinalizingVideo,
                                                interactionSource = codecInteraction,
                                                indication = null
                                            ) { toggleVideoCodec() }
                                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                    ) {
                                        Text(
                                            text = if (isHevcActive) "HEVC" else "H.264",
                                            color = if (isHevcActive) Color.White else LightroomTokens.TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            renderFlipCameraButton()
                            renderShutterButton()
                            if (showShutterAdjustButtons) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    renderUndoButton()
                                    renderResetButton()
                                }
                            }
                            renderGalleryButton()
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    cameraViewfinderArea(Modifier.weight(1f).fillMaxWidth())

                    // 3) ULTRA-KOMPAKT ALT DEKLANŞÖR DOCK: Tek satır [Modlar │ Video] + Kompakt Deklanşör
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LightroomTokens.CanvasBlack)
                            .padding(top = 2.dp, bottom = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Video teknik micro-şeridi: YALNIZCA Video modundayken yumuşak animasyonla açılır (Foto modunda 0dp!)
                        AnimatedVisibility(
                            visible = isVideoMode,
                            enter = expandVertically(
                                expandFrom = Alignment.Bottom,
                                animationSpec = SpectraMotion.panelSizeSpring()
                            ) + fadeIn(tween(SpectraMotion.PanelFadeInMs)),
                            exit = shrinkVertically(
                                shrinkTowards = Alignment.Bottom,
                                animationSpec = SpectraMotion.fastEaseTween(140)
                            ) + fadeOut(tween(SpectraMotion.PanelFadeOutMs))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val resInteraction = rememberLiquidInteractionSource()
                                Box(
                                    modifier = Modifier
                                        .liquidGlassButton(
                                            cornerRadius = 50.dp,
                                            selected = is4kActive,
                                            accentColor = LightroomTokens.AccentBlue,
                                            tintAlpha = if (is4kActive) 0.62f else 0.24f,
                                            interactionSource = resInteraction
                                        )
                                        .clickable(
                                            enabled = supports4kVideo && !isRecordingVideo && !isFinalizingVideo,
                                            interactionSource = resInteraction,
                                            indication = null
                                        ) {
                                            toggleVideoQuality()
                                        }
                                        .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                ) {
                                    Text(
                                        text = if (is4kActive) "4K" else "1080p",
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (supportsHevcVideo) {
                                    val codecInteraction = rememberLiquidInteractionSource()
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = isHevcActive,
                                                accentColor = LightroomTokens.AccentBlue,
                                                tintAlpha = if (isHevcActive) 0.62f else 0.24f,
                                                interactionSource = codecInteraction
                                            )
                                            .clickable(
                                                enabled = !isRecordingVideo && !isFinalizingVideo,
                                                interactionSource = codecInteraction,
                                                indication = null
                                            ) {
                                                toggleVideoCodec()
                                            }
                                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                    ) {
                                        Text(
                                            text = if (isHevcActive) "HEVC" else "H.264",
                                            color = if (isHevcActive) Color.White else LightroomTokens.TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (supportedVideoFpsOptions.size > 1) {
                                    val isNonDefaultFps = videoFps != VideoFpsOption.FPS_30
                                    val fpsInteraction = rememberLiquidInteractionSource()
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = isNonDefaultFps,
                                                accentColor = LightroomTokens.AccentBlue,
                                                tintAlpha = if (isNonDefaultFps) 0.62f else 0.24f,
                                                interactionSource = fpsInteraction
                                            )
                                            .clickable(
                                                enabled = !isRecordingVideo && !isFinalizingVideo,
                                                interactionSource = fpsInteraction,
                                                indication = null
                                            ) {
                                                toggleVideoFps()
                                            }
                                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                    ) {
                                        Text(
                                            text = videoFps.label,
                                            color = if (isNonDefaultFps) Color.White else LightroomTokens.TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                val micInteraction = rememberLiquidInteractionSource()
                                Box(
                                    modifier = Modifier
                                        .liquidGlassButton(
                                            cornerRadius = 50.dp,
                                            selected = videoMicEnabled,
                                            accentColor = LightroomTokens.AccentBlue,
                                            tintAlpha = if (videoMicEnabled) 0.62f else 0.24f,
                                            interactionSource = micInteraction
                                        )
                                        .clickable(
                                            enabled = !isRecordingVideo && !isFinalizingVideo,
                                            interactionSource = micInteraction,
                                            indication = null
                                        ) {
                                            videoMicEnabled = !videoMicEnabled
                                            showStatus(
                                                resources.getString(
                                                    if (videoMicEnabled) R.string.status_video_mic_on else R.string.status_video_mic_off
                                                )
                                            )
                                        }
                                        .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                ) {
                                    Text(
                                        text = stringResource(if (videoMicEnabled) R.string.video_mic_on else R.string.video_mic_off),
                                        color = if (videoMicEnabled) Color.White else LightroomTokens.TextSecondary,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // TEK SATIRLI KOMPAKT MOD + FOTO/VİDEO ŞERİDİ (ayrı Foto/Video satırı tamamen kaldırıldı!)
                        if (!isRecordingVideo && !isFinalizingVideo) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                renderModeItem(ExperienceMode.COLOR_SWAP, stringResource(R.string.mode_color_swap_short))
                                renderModeItem(ExperienceMode.AESTHETIC, strModeCameraShort)
                                renderModeItem(ExperienceMode.PRO, strModePro)

                                // İnce dikey ayırıcı
                                Box(
                                    modifier = Modifier
                                        .width(0.8.dp)
                                        .height(12.dp)
                                        .background(LightroomTokens.Hairline)
                                )

                                // Kompakt iOS 26 Liquid Glass tek tuş Video / Foto geçişi
                                renderVideoToggleChip()
                            }
                        }

                        // DEKLANŞÖR SATIRI: Sol [ (🖼 Galeri) · (↶ Geri Al) ] · Orta (( ● Deklanşör )) · Sağ [ (↺ Sıfırla) · (🔄 Kamera) ]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Sol bölge: Dışta 44dp Galeri/Stüdyo + Deklanşörün hemen solunda 38dp Liquid Glass Geri Al (↶)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                renderGalleryButton()

                                Spacer(modifier = Modifier.weight(1f))

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showShutterAdjustButtons,
                                    enter = fadeIn(tween(150)),
                                    exit = fadeOut(tween(120))
                                ) {
                                    renderUndoButton()
                                }
                            }

                            // Orta: Profesyonel çift halkalı deklanşör / Kırmızı Video Kayıt düğmesi (62dp)
                            renderShutterButton()

                            // Sağ bölge: Deklanşörün hemen sağında 38dp Liquid Glass Sıfırla (↺) + Dışta 44dp Ön/Arka Kamera
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showShutterAdjustButtons,
                                    enter = fadeIn(tween(150)),
                                    exit = fadeOut(tween(120))
                                ) {
                                    renderResetButton()
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                renderFlipCameraButton()
                            }
                        }
                    }
                }
            }
        }
    }

    // İLK AÇILIŞ İNTERAKTİF RENK DEĞİŞTİRME TEŞVİK & DEMO SAYFASI
    AnimatedVisibility(
        visible = showColorSwapShowcase,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(220))
    ) {
        ColorSwapShowcaseScreen(
            activeLanguage = activeLanguage,
            onOpenLanguageDialog = { showLanguageDialog = true },
            onStartLiveCamera = {
                showColorSwapShowcase = false
                showExperienceWelcome = false
                switchExperienceMode(ExperienceMode.COLOR_SWAP, announce = true)
            },
            onStartPickPhoto = {
                showColorSwapShowcase = false
                showExperienceWelcome = false
                switchExperienceMode(ExperienceMode.COLOR_SWAP, announce = false)
                studioOpenPickerOnStart = true
                isStudioMode = true
            },
            onOpenAllModes = {
                showColorSwapShowcase = false
                showExperienceWelcome = true
            }
        )
    }


    val defaultWelcomeMode = remember(showExperienceWelcome) {
        if (sharedPrefs.getBoolean("experience_mode_chosen_v1", false)) experienceMode else ExperienceMode.COLOR_SWAP
    }
    ExperienceWelcomeOverlay(
        visible = showExperienceWelcome,
        activeLanguage = activeLanguage,
        defaultWelcomeMode = defaultWelcomeMode,
        onOpenLanguageDialog = { showLanguageDialog = true },
        onStartSelectedMode = { pickedWelcomeMode ->
            showExperienceWelcome = false
            switchExperienceMode(pickedWelcomeMode, announce = true)
        }
    )
    }

    ResetAllConfirmDialog(
        visible = showResetAllDialog,
        onDismiss = { showResetAllDialog = false },
        onConfirmReset = {
            performCameraResetAll()
            showResetAllDialog = false
        }
    )

    CameraPresetsDialog(
        visible = showPresetsListDialog,
        experienceMode = experienceMode,
        savedPresets = savedPresets.toList(),
        isAutoMode = isAutoMode,
        kelvinValue = kelvinValue,
        tintValue = tintValue,
        channelSwapEnabled = channelSwapEnabled,
        colorBandsConfig = colorBandsConfig,
        strWbShort = strWbShort,
        strTintShort = strTintShort,
        strBadgeSwap = strBadgeSwap,
        appLocale = appLocale,
        onDismiss = { showPresetsListDialog = false },
        onApplyPreset = { preset ->
            applyPresetDirect(preset, announce = true)
            showPresetsListDialog = false
        },
        onScanQrClick = {
            qrScanImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onNewPresetClick = {
            showPresetsListDialog = false
            showSaveDialog = true
        },
        onImportPreset = { imported ->
            savedPresets.removeAll { it.name == imported.name }
            savedPresets.add(0, imported)
            savePresetsToStorage()
            applyPresetDirect(imported, announce = true)
            showPresetsListDialog = false
        },
        onDeletePreset = { preset ->
            savedPresets.remove(preset)
            savePresetsToStorage()
            showStatus(resources.getString(R.string.status_preset_deleted, preset.name))
        },
        onShowStatus = { showStatus(it) }
    )

    val saveKPreview = if (isAutoMode) liveAutoKelvin else kelvinValue
    val saveTPreview = if (isAutoMode) liveAutoTint else tintValue
    SavePresetDialog(
        visible = showSaveDialog,
        presetNameInput = presetNameInput,
        onPresetNameChange = { presetNameInput = it },
        summaryText = "$strWbShort ${saveKPreview.toInt()}K · $strTintShort ${formatSigned(saveTPreview)} · C ${String.format(appLocale, "%.2f", contrastValue)}x · S ${String.format(appLocale, "%.2f", saturationValue)}x${if (channelSwapEnabled) " · $strBadgeSwap" else ""}",
        onDismiss = { showSaveDialog = false },
        onConfirmSave = {
            val trimmed = presetNameInput.trim()
            if (trimmed.isNotEmpty()) {
                val saveK = if (isAutoMode) liveAutoKelvin else kelvinValue
                val saveT = if (isAutoMode) liveAutoTint else tintValue
                savedPresets.removeAll { it.name.equals(trimmed, ignoreCase = true) }
                savedPresets.add(
                    CameraPreset(
                        name = trimmed,
                        kelvin = saveK,
                        tint = saveT,
                        contrast = contrastValue,
                        saturation = saturationValue,
                        channelSwap = channelSwapEnabled,
                        colorBands = colorBandsConfig,
                        lookGrade = activeLookGrade,
                        targetedColor = targetedColorConfig
                    )
                )
                savePresetsToStorage()
                presetNameInput = ""
                showSaveDialog = false
                showStatus(resources.getString(R.string.status_preset_saved, trimmed))
            } else {
                showStatus(strEnterName)
            }
        }
    )

    // Oran Öncelikli Çözünürlük Seçici Diyalogu (4:3 · 16:9 · 1:1 · 20:9 + Gelişmiş)
    if (showResolutionDialog) {
        ResolutionSelectorDialog(
            availableResolutions = availableResolutions.toList(),
            selectedResolution = selectedResolution,
            onSelect = { res ->
                sharedPrefs.edit {
                    putInt("selected_res_w", res.width)
                    putInt("selected_res_h", res.height)
                }
                selectedResolution = res
                holder.selectedResolution = res
                holder.previewFallbackLevel = 0
                holder.activePreviewSize = null
                showResolutionDialog = false
                showStatus(resources.getString(R.string.status_res_fmt, formatMegapixels(res), formatAspectRatioTag(res)))
                restartForResolution(res)
            },
            onDismiss = { showResolutionDialog = false }
        )
    }

    CameraSettingsDialog(
        visible = showSettingsDialog,
        experienceMode = experienceMode,
        activeLanguage = activeLanguage,
        gridGuideMode = gridGuideMode,
        showLevel = showLevel,
        supportsRaw = supportsRaw,
        rawEnabled = rawEnabled,
        processZeroEnabled = processZeroEnabled,
        supportsOis = supportsOis,
        supportsVideoEis = supportsVideoEis,
        stabilizationEnabled = stabilizationEnabled,
        hasFrontCamera = hasFrontCamera,
        mirrorFrontCamera = mirrorFrontCamera,
        supportsManualFocus = supportsManualFocus,
        manualFocusUiEnabled = manualFocusUiEnabled,
        hasAvailableResolutions = availableResolutions.isNotEmpty(),
        selectedResolution = selectedResolution,
        cameraDiagSummary = cameraDiagSummary,
        strResFallback = strResFallback,
        onDismiss = { showSettingsDialog = false },
        onSwitchExperienceMode = { mode ->
            showSettingsDialog = false
            switchExperienceMode(mode, announce = true)
        },
        onOpenColorSwapShowcase = {
            showSettingsDialog = false
            showColorSwapShowcase = true
        },
        onOpenLanguageDialog = {
            showSettingsDialog = false
            showLanguageDialog = true
        },
        onCycleGridGuide = {
            val next = gridGuideMode.next()
            gridGuideMode = next
            sharedPrefs.edit { putString("grid_guide_mode", next.prefKey) }
        },
        onToggleLevel = {
            showLevel = !showLevel
            showStatus(if (showLevel) strLevelOn else strLevelOff)
        },
        onToggleRaw = {
            rawEnabled = !rawEnabled
            holder.rawCaptureEnabled = rawEnabled
            showStatus(if (rawEnabled) strRawOn else strRawOff)
            cameraHandler.post { closeCameraInternal(releaseReader = true) }
            surfaceGeneration += 1
        },
        onToggleProcessZero = {
            processZeroEnabled = !processZeroEnabled
            sharedPrefs.edit { putBoolean("process_zero_enabled", processZeroEnabled) }
            updatePreviewSettings()
            showStatus(
                resources.getString(
                    if (processZeroEnabled) R.string.status_process_zero_on
                    else R.string.status_process_zero_off
                )
            )
        },
        onToggleStabilization = {
            stabilizationEnabled = !stabilizationEnabled
            sharedPrefs.edit { putBoolean("stabilization_enabled", stabilizationEnabled) }
            updatePreviewSettings()
            showStatus(
                resources.getString(
                    if (stabilizationEnabled) R.string.status_stabilization_on
                    else R.string.status_stabilization_off
                )
            )
        },
        onToggleMirrorFront = {
            mirrorFrontCamera = !mirrorFrontCamera
            holder.mirrorFrontCamera = mirrorFrontCamera
            sharedPrefs.edit { putBoolean("mirror_front_camera", mirrorFrontCamera) }
        },
        onToggleManualFocus = {
            manualFocusUiEnabled = !manualFocusUiEnabled
            sharedPrefs.edit { putBoolean("manual_focus_ui_enabled", manualFocusUiEnabled) }
            if (!manualFocusUiEnabled && manualFocusActive) {
                manualFocusActive = false
                holder.manualFocusActive = false
                updatePreviewSettings()
            }
            showStatus(
                resources.getString(
                    if (manualFocusUiEnabled) R.string.status_manual_focus_on
                    else R.string.status_manual_focus_off
                )
            )
        },
        onOpenResolutionDialog = {
            showSettingsDialog = false
            showResolutionDialog = true
        },
        onShowStatus = { showStatus(it) }
    )

    LanguageSelectorDialog(
        visible = showLanguageDialog,
        activeLanguage = activeLanguage,
        onDismiss = { showLanguageDialog = false },
        onSelectLanguage = { lang -> saveAppLanguageAndRecreate(context, lang) }
    )
    }
}
