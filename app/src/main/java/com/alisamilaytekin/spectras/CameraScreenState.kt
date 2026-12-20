@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.app.Activity
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

import android.content.SharedPreferences
import android.content.res.Resources
import androidx.compose.runtime.Immutable

@Immutable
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

@Immutable
internal data class CameraUiStrings(
    val strModeAuto: String,
    val strModePro: String,
    val strModeStudio: String,
    val strModeCameraShort: String,
    val strSettingsCd: String,
    val strBadgeAeLock: String,
    val strWbShort: String,
    val strTintShort: String,
    val strEvShort: String,
    val strResFallback: String,
    val strGridCd: String,
    val strPanelCd: String,
    val strFlipCameraCd: String,
    val strAllReset: String,
    val strHighlightOn: String,
    val strHighlightOff: String,
    val strTapColor: String,
    val strTapWb: String,
    val strEnterName: String,
    val strBoxCentered: String,
    val strZebraOn: String,
    val strZebraOff: String,
    val strLevelOn: String,
    val strLevelOff: String,
    val strTimerOff: String,
    val strTimer3s: String,
    val strTimer10s: String,
    val strCompare: String,
    val strCompareBanner: String,
    val strRaw: String,
    val strRawOn: String,
    val strRawOff: String,
    val strGalleryCd: String,
    val strLevelCd: String,
    val strTimerCd: String,
    val strResetAllCd: String,
    val strCancelPick: String,
    val strBadgeZebra: String,
    val strBadgeBox: String,
    val strBadgeSwap: String
)

@Composable
internal fun rememberCameraUiStrings(): CameraUiStrings {
    return CameraUiStrings(
        strModeAuto = stringResource(R.string.mode_auto),
        strModePro = stringResource(R.string.mode_pro),
        strModeStudio = stringResource(R.string.mode_studio),
        strModeCameraShort = stringResource(R.string.mode_camera_short),
        strSettingsCd = stringResource(R.string.cd_settings),
        strBadgeAeLock = stringResource(R.string.badge_ae_lock),
        strWbShort = stringResource(R.string.label_wb_short),
        strTintShort = stringResource(R.string.label_tint),
        strEvShort = stringResource(R.string.label_ev_short),
        strResFallback = stringResource(R.string.label_res_fallback),
        strGridCd = stringResource(R.string.cd_grid_toggle),
        strPanelCd = stringResource(R.string.cd_panel_toggle),
        strFlipCameraCd = stringResource(R.string.cd_flip_camera),
        strAllReset = stringResource(R.string.status_all_reset),
        strHighlightOn = stringResource(R.string.status_highlight_on),
        strHighlightOff = stringResource(R.string.status_highlight_off),
        strTapColor = stringResource(R.string.status_tap_color),
        strTapWb = stringResource(R.string.status_tap_wb),
        strEnterName = stringResource(R.string.status_enter_name),
        strBoxCentered = stringResource(R.string.status_box_centered),
        strZebraOn = stringResource(R.string.status_zebra_on),
        strZebraOff = stringResource(R.string.status_zebra_off),
        strLevelOn = stringResource(R.string.status_level_on),
        strLevelOff = stringResource(R.string.status_level_off),
        strTimerOff = stringResource(R.string.timer_off),
        strTimer3s = stringResource(R.string.timer_3s),
        strTimer10s = stringResource(R.string.timer_10s),
        strCompare = stringResource(R.string.action_compare),
        strCompareBanner = stringResource(R.string.banner_compare_auto),
        strRaw = stringResource(R.string.action_raw),
        strRawOn = stringResource(R.string.status_raw_on),
        strRawOff = stringResource(R.string.status_raw_off),
        strGalleryCd = stringResource(R.string.cd_gallery),
        strLevelCd = stringResource(R.string.cd_level_toggle),
        strTimerCd = stringResource(R.string.cd_timer_toggle),
        strResetAllCd = stringResource(R.string.cd_reset_all),
        strCancelPick = stringResource(R.string.action_cancel_pick),
        strBadgeZebra = stringResource(R.string.badge_zebra),
        strBadgeBox = stringResource(R.string.badge_box),
        strBadgeSwap = stringResource(R.string.badge_channel_swap)
    )
}

@Stable
internal class CameraSessionState(
    val context: Context,
    initialResources: Resources,
    val mainHandler: Handler,
    val cameraManager: CameraManager?,
    val holder: CameraHolder,
    val cameraThread: HandlerThread,
    val cameraHandler: Handler,
    val coroutineScope: CoroutineScope,
    val appLocale: Locale,
    val sharedPrefs: SharedPreferences,
    val studioSessionVm: StudioSessionViewModel,
    val preTiramisuGlRenderer: PreTiramisuGlPreviewRenderer,
    val liveVideoRecorder: LiveVideoRecorder,
    val cameraBackdropState: LiveGlassBackdropState,
    val cameraScrubController: SliderScrubController,
    initialIncomingEditUri: Uri?,
    initialIncomingEditNonce: Int,
    initialHasCameraPermission: Boolean,
    initialHighRefreshRateEnabled: Boolean,
    initialDisplayCapabilities: DisplayRefreshCapabilities
) {
    var resources: Resources = initialResources
    var hasCameraPermission by mutableStateOf(initialHasCameraPermission)
    var highRefreshRateEnabled by mutableStateOf(initialHighRefreshRateEnabled)
    var displayCapabilities by mutableStateOf(initialDisplayCapabilities)
    var onToggleHighRefreshRate: (Boolean) -> Unit = {}
    var onRegisterVolumeShutter: ((() -> Unit)?) -> Unit = {}
    var onRequestCameraPermission: () -> Unit = {}
    var onOpenAppSettings: () -> Unit = {}
    var onLaunchCubePicker: () -> Unit = {}
    var onLaunchQrScanner: () -> Unit = {}
    var onRequestAudioPermission: () -> Unit = {}

    var shownPreTiramisuHslNotice by mutableStateOf(false)

    val hasFrontCamera = run {
        try {
            val ids = cameraManager?.cameraIdList ?: emptyArray()
            val hasBack = ids.any {
                try {
                    cameraManager?.getCameraCharacteristics(it)
                        ?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } catch (_: Exception) { false }
            }
            val hasFront = ids.any {
                try {
                    cameraManager?.getCameraCharacteristics(it)
                        ?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
                } catch (_: Exception) { false }
            }
            hasBack && hasFront
        } catch (_: Exception) {
            false
        }
    }

    val hasSavedCameraState = sharedPrefs.getBoolean("camera_manual_state_saved_v1", false)
    var experienceMode by mutableStateOf(ExperienceMode.fromKey(sharedPrefs.getString("experience_mode", null)))
    var cameraReady by mutableStateOf(false)
    private val initialStudioMode = initialIncomingEditUri != null || studioSessionVm.session.isActive
    @Volatile var currentIsStudioMode: Boolean = initialStudioMode
    private var _isStudioMode by mutableStateOf(initialStudioMode)
    var isStudioMode: Boolean
        get() = _isStudioMode
        set(value) {
            _isStudioMode = value
            currentIsStudioMode = value
        }
    var studioPhotoUri by mutableStateOf<Uri?>(initialIncomingEditUri)
    var studioPhotoNonce by mutableIntStateOf(initialIncomingEditNonce)
    var studioOpenPickerOnStart by mutableStateOf(false)
    var isAutoMode by mutableStateOf(if (hasSavedCameraState) sharedPrefs.getBoolean("cam_is_auto_mode", true) else true)
    var pendingProAutoSeed by mutableStateOf(experienceMode == ExperienceMode.PRO && !hasSavedCameraState)
    var useFrontCamera by mutableStateOf(false)
    var mirrorFrontCamera by mutableStateOf(sharedPrefs.getBoolean("mirror_front_camera", false))
    var hasFlash by mutableStateOf(false)
    var flashMode by mutableStateOf(FlashMode.OFF)
    var channelSwapEnabled by mutableStateOf(sharedPrefs.getBoolean("cam_channel_swap", false))
    var aeLockEnabled by mutableStateOf(false)
    var kelvinValue by mutableFloatStateOf(sharedPrefs.getFloat("cam_kelvin", 5500f).coerceIn(KELVIN_MIN, KELVIN_MAX))
    var tintValue by mutableFloatStateOf(sharedPrefs.getFloat("cam_tint", 0f).coerceIn(-100f, 100f))
    var contrastValue by mutableFloatStateOf(sharedPrefs.getFloat("cam_contrast", DEFAULT_CONTRAST).coerceIn(0.5f, 2.0f))
    var saturationValue by mutableFloatStateOf(sharedPrefs.getFloat("cam_saturation", DEFAULT_SATURATION).coerceIn(0f, 2.2f))
    var exposureEvIndex by mutableIntStateOf(sharedPrefs.getInt("cam_ev_index", 0))
    var aeRange by mutableStateOf(Range(0, 0))
    var aeStep by mutableFloatStateOf(0.5f)

    var liveAutoKelvin by mutableFloatStateOf(5500f)
    var liveAutoTint by mutableFloatStateOf(0f)

    var activeTab by mutableStateOf(ControlTab.BD)
    var activeWbSubSlider by mutableStateOf(WbSubSlider.KELVIN)
    var colorPanelMode by mutableStateOf(ColorPanelMode.GENEL)
    var activeColorSubSlider by mutableStateOf(ColorSubSlider.DOYGUNLUK)
    var activePointColorSubSlider by mutableStateOf(PointColorSubSlider.TON)
    var pipetteControlStyle by mutableStateOf(PipetteControlStyle.TABLE)
    var selectedColorBands by mutableStateOf(setOf(ColorBand.RED))
    var isMultiBandMode by mutableStateOf(false)
    var activeBandSubSlider by mutableStateOf(PointColorSubSlider.TON)
    var colorBandsConfig by run {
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
    var isDeckCollapsed by mutableStateOf(true)
    var isColorSubPanelOpen by mutableStateOf(false)
    var showCameraHistogram by mutableStateOf(false)
    var showQuickToolsDrawer by mutableStateOf(false)
    var showBottomToolsDeck by mutableStateOf(false)
    var isAnySliderDragging by mutableStateOf(false)
    var gridGuideMode by mutableStateOf(GridGuideMode.fromKey(sharedPrefs.getString("grid_guide_mode", null)))
    var focusPeakingEnabled by mutableStateOf(true)
    var focusLoupeEnabled by mutableStateOf(false)
    var focusLoupeZoom by mutableFloatStateOf(2f)
    var focusLoupeTargetNorm by mutableStateOf(Offset(0.5f, 0.5f))
    var focusLoupeBitmap by mutableStateOf<ImageBitmap?>(null)
    var focusLoupeSharpness by mutableFloatStateOf(0f)
    var processZeroEnabled by mutableStateOf(sharedPrefs.getBoolean("process_zero_enabled", false))
    var showSaveDialog by mutableStateOf(false)
    var showPresetsListDialog by mutableStateOf(false)
    var showResolutionDialog by mutableStateOf(false)
    var showResetAllDialog by mutableStateOf(false)
    var presetNameInput by mutableStateOf("")

    var highlightProtectionEnabled by mutableStateOf(true)
    var meteringMode by mutableStateOf(ExposureMeteringMode.FULL_SCREEN)
    var isExposureBoxPicking by mutableStateOf(false)
    var exposureBoxNorm by mutableStateOf(Offset(0.5f, 0.5f))
    var exposureBoxSizeNorm by mutableFloatStateOf(MeteringBoxSize.ORTA.norm)
    var measuredRegionBrightness by mutableIntStateOf(128)
    var liveHistogram by mutableStateOf(ProHistogramData())
    var histogramDisplayMode by mutableStateOf(HistogramDisplayMode.fromKey(sharedPrefs.getString("histogram_display_mode", null)))

    // Ek özellik durumları: OTO karşılaştırma, zebra, su terazisi, zamanlayıcı ve ilk açılış rehberi
    var isComparingAuto by mutableStateOf(false)
    var showZebra by mutableStateOf(false)
    var zebraGrid by mutableStateOf(BooleanArray(32 * 32))
    var showLevel by mutableStateOf(false)
    var levelAngleDeg by mutableFloatStateOf(0f)
    var timerSeconds by mutableIntStateOf(0)
    var timerCountdown by mutableIntStateOf(0)
    var timerJob by mutableStateOf<Job?>(null)
    var zoomRatio by mutableFloatStateOf(1f)
    var availableZoomOptions by mutableStateOf(listOf(1f))
    var supportsRaw by mutableStateOf(false)
    var rawEnabled by mutableStateOf(false)
    var lastCapturedUri by mutableStateOf<Uri?>(null)
    var lastCapturedThumb by mutableStateOf<ImageBitmap?>(null)

    // Yalnızca kullanıcı bir ayarı değiştirdiğinde kısa süre gösterilen bildirim metni
    var statusBannerText by mutableStateOf<String?>(null)
    var statusBannerNonce by mutableIntStateOf(0)

    val availableResolutions = mutableStateListOf<Size>()
    var selectedResolution by mutableStateOf<Size?>(null)
    var cameraDiagSummary by mutableStateOf("")
    var supportsManualFocus by mutableStateOf(false)
    var minFocusDistance by mutableFloatStateOf(0f)
    var focusDistanceCalibrated by mutableStateOf(false)
    var manualFocusUiEnabled by mutableStateOf(sharedPrefs.getBoolean("manual_focus_ui_enabled", false))
    var manualFocusActive by mutableStateOf(false)
    var manualFocusSlider by mutableFloatStateOf(1f) // 0f = Macro, 1f = Infinity

    var isPickerActive by mutableStateOf(false)
    var isColorPipetteActive by mutableStateOf(false)
    var targetedColorConfig by run {
        val raw = sharedPrefs.getString("cam_targeted_color_json", null)
        val restored = if (!raw.isNullOrBlank()) {
            runCatching { jsonToTargetedColor(JSONObject(raw)) }.getOrNull()
        } else null
        mutableStateOf(sanitizeRestoredTargetedColor(restored))
    }
    var colorSwapEntryPromptPending by mutableStateOf(experienceMode == ExperienceMode.COLOR_SWAP)
    var pickedMarkerPos by mutableStateOf<Offset?>(null)

    var showColorSwapShowcase by run {
        mutableStateOf(
            initialIncomingEditUri == null &&
                !studioSessionVm.session.isActive &&
                !sharedPrefs.getBoolean("color_showcase_seen_v2", false)
        )
    }
    var showExperienceWelcome by mutableStateOf(false)
    var showSettingsDialog by mutableStateOf(false)
    var showLanguageDialog by mutableStateOf(false)
    val activeLanguage = getSavedAppLanguage(context)
    var selectedAestheticPreset by run {
        val savedName = sharedPrefs.getString("cam_aesthetic_preset_name", null)
        val matched = if (!savedName.isNullOrBlank()) {
            AESTHETIC_PRESETS.firstOrNull { it.name == savedName }
        } else null
        mutableStateOf(matched ?: AESTHETIC_PRESETS.first())
    }
    var activeLookGrade by run {
        val raw = sharedPrefs.getString("cam_look_grade_json", null)
        val restored = if (!raw.isNullOrBlank()) {
            runCatching { jsonToLookGrade(JSONObject(raw)) }.getOrNull()
        } else null
        mutableStateOf(restored ?: LookGradeParams())
    }
    var aestheticFilterStrength by mutableFloatStateOf(sharedPrefs.getFloat("cam_aesthetic_strength", 1.0f).coerceIn(0f, 1.5f))
    var aestheticSubSlider by mutableStateOf(AestheticSubSlider.STRENGTH)
    var focusBoxVisible by mutableStateOf(false)
    var focusBoxTriggerNonce by mutableIntStateOf(0)

    fun readDisplayRotationDeg(): Int {
        val rot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            (context as? Activity)?.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService<WindowManager>())?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
        return displayRotationToDegrees(rot)
    }

    private val initialDisplayRot = readDisplayRotationDeg()
    @Volatile var currentDisplayRotationDeg: Int = initialDisplayRot
    private var _displayRotationDeg by mutableIntStateOf(initialDisplayRot)
    var displayRotationDeg: Int
        get() = _displayRotationDeg
        set(value) {
            _displayRotationDeg = value
            currentDisplayRotationDeg = value
        }

    val initialRatio = run {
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
    var textureViewInstance by mutableStateOf<TextureView?>(null)
    var isVideoMode by mutableStateOf(false)
    var videoQuality by mutableStateOf(VideoQualityOption.fromKey(sharedPrefs.getString("video_quality", null)))
    var videoCodec by mutableStateOf(VideoCodecOption.fromKey(sharedPrefs.getString("video_codec", null)))
    var videoFps by mutableStateOf(VideoFpsOption.fromKey(sharedPrefs.getString("video_fps", null)))
    var supportedVideoFpsOptions by mutableStateOf(listOf(VideoFpsOption.FPS_30))
    var supportsOis by mutableStateOf(false)
    var supportsVideoEis by mutableStateOf(false)
    var stabilizationEnabled by mutableStateOf(sharedPrefs.getBoolean("stabilization_enabled", true))
    var supports4kVideo by mutableStateOf(false)
    val supportsHevcVideo = isHevcEncoderSupported()
    var isRecordingVideo by mutableStateOf(false)
    var isFinalizingVideo by mutableStateOf(false)
    var videoRecordSeconds by mutableIntStateOf(0)
    var videoMicEnabled by mutableStateOf(true)
    var lastCapturedIsVideo by mutableStateOf(false)
    var previewAspectRatio by mutableFloatStateOf(initialRatio)
    var surfaceGeneration by mutableIntStateOf(0)

    val shutterFlashAlpha = Animatable(0f)
    var isShutterPressed by mutableStateOf(false)

    val savedPresets = mutableStateListOf<CameraPreset>()
    var presetReloadNonce by mutableIntStateOf(0)
    val savedLuts = mutableStateListOf<CubeLutData>()
    var activeLut by mutableStateOf<CubeLutData?>(null)
    var lutIntensity by mutableFloatStateOf(1f)

    var splitWipeActive by mutableStateOf(false)
    var splitWipePos by mutableFloatStateOf(0.50f)

    var supportsManualSensor by mutableStateOf(false)
    var isoRange by mutableStateOf(Range(100, 3200))
    var shutterRangeNs by mutableStateOf(Range(250_000L, 1_000_000_000L))
    var exposureSubMode by mutableStateOf(ExposureControlSubMode.AUTO_EV)
    var manualExposureActive by mutableStateOf(false)
    var manualIso by mutableIntStateOf(100)
    var manualShutterNs by mutableLongStateOf(8_000_000L)
    var liveSensorIso by mutableIntStateOf(100)
    var liveSensorShutterNs by mutableLongStateOf(8_000_000L)

    var isMaskPreviewActive by mutableStateOf(false)
    var isProFineRangeExpanded by mutableStateOf(false)
    var activeColorSlotIndex by mutableIntStateOf(0)
    var smartPipetteMode by mutableStateOf(SmartPipetteMode.PICK)

    var textureSizeNonce by mutableIntStateOf(0)

    var isAutoCalibrating by mutableStateOf(false)

    var startCameraRef: ((SurfaceTexture) -> Unit)? = null

    var prevStudioMode by mutableStateOf(isStudioMode)

    val cameraUndoHistory = mutableStateListOf<CameraAdjustSnapshot>()
    var cameraHistoryIdx by mutableIntStateOf(-1)
    var skipNextCameraHistoryPush by mutableStateOf(false)

    @Volatile var latestScrubbing: Boolean = false

    val captureCallback: CameraCaptureSession.CaptureCallback by lazy { createCaptureCallback() }

    val displayKelvin: Float
        get() = if (isAutoMode) liveAutoKelvin else kelvinValue
    val displayTint: Float
        get() = if (isAutoMode) liveAutoTint else tintValue
    val evDisplayVal: Float
        get() = exposureEvIndex * aeStep

    var isCustomMeteringSelected by mutableStateOf(false)

    val isWbModified: Boolean
        get() = !isAutoMode && (abs(kelvinValue - liveAutoKelvin) > 180f || abs(tintValue - liveAutoTint) > 5f)
    val isEvModified: Boolean
        get() = exposureEvIndex != 0 || aeLockEnabled || manualExposureActive
    val isColorModified: Boolean
        get() = abs(saturationValue - DEFAULT_SATURATION) > 0.02f ||
            abs(contrastValue - DEFAULT_CONTRAST) > 0.02f ||
            channelSwapEnabled ||
            targetedColorConfig.isActive ||
            colorBandsConfig.hasAnyModification ||
            activeLookGrade.hasFilmFx ||
            activeLut != null
    val isMeteringModified: Boolean
        get() = meteringMode == ExposureMeteringMode.BOX_SPOT && isCustomMeteringSelected
    val hasAnyManualChange: Boolean
        get() = isWbModified || isEvModified || isColorModified || isMeteringModified

    val liveFocusLoupeVisible: Boolean
        get() = manualFocusUiEnabled &&
            supportsManualFocus &&
            manualFocusActive &&
            focusLoupeEnabled &&
            cameraReady &&
            !isStudioMode

    val hasCameraBackTarget: Boolean
        get() = !isStudioMode && (
            showLanguageDialog ||
                showSettingsDialog ||
                showResolutionDialog ||
                showPresetsListDialog ||
                showSaveDialog ||
                showResetAllDialog ||
                showExperienceWelcome ||
                showColorSwapShowcase ||
                showQuickToolsDrawer ||
                timerCountdown > 0 ||
                isRecordingVideo ||
                isPickerActive ||
                isColorPipetteActive ||
                isExposureBoxPicking ||
                focusLoupeEnabled ||
                splitWipeActive ||
                showBottomToolsDeck ||
                (experienceMode == ExperienceMode.PRO && !isAutoMode && (!isDeckCollapsed || isColorSubPanelOpen))
            )

    val allowVolumeShutter: Boolean
        get() = cameraReady &&
            !isStudioMode &&
            !showColorSwapShowcase &&
            !showExperienceWelcome &&
            !showSettingsDialog &&
            !showPresetsListDialog &&
            !showSaveDialog &&
            !showResolutionDialog &&
            !showLanguageDialog &&
            !showResetAllDialog

    val isEffectivelyScrubbing: Boolean
        get() = isAnySliderDragging || cameraScrubController.isScrubbing

    val cameraCanUndo: Boolean
        get() = cameraHistoryIdx > 0
    val cameraCanRedo: Boolean
        get() = cameraHistoryIdx >= 0 && cameraHistoryIdx < cameraUndoHistory.lastIndex
    val cameraCanResetNow: Boolean
        get() = hasAnyManualChange ||
            (experienceMode == ExperienceMode.AESTHETIC && (selectedAestheticPreset.name != "Natural" || activeLookGrade.hasFilmFx || activeLut != null)) ||
            (experienceMode == ExperienceMode.COLOR_SWAP && (targetedColorConfig.isActive || colorBandsConfig.hasAnyModification))

    val activeDeckKind: CameraDeckKind
        get() = when {
            isPickerActive || isColorPipetteActive || !showBottomToolsDeck -> CameraDeckKind.NONE
            experienceMode == ExperienceMode.COLOR_SWAP -> CameraDeckKind.COLOR_SWAP
            experienceMode == ExperienceMode.AESTHETIC -> CameraDeckKind.AESTHETIC
            experienceMode == ExperienceMode.PRO && !isAutoMode -> CameraDeckKind.PRO
            else -> CameraDeckKind.NONE
        }

    fun buildAdjustSnapshot(): CameraAdjustSnapshot = CameraAdjustSnapshot(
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

    fun showStatus(message: String) {
        Log.d("CameraScreen", message)
        statusBannerText = message
        statusBannerNonce++
    }

    var pendingResumeTransformSync: Boolean = false

    fun syncDisplayRotationTransform() {
        val nextRot = readDisplayRotationDeg()
        displayRotationDeg = nextRot
        holder.displayRotationDeg = nextRot
        val preview = holder.activePreviewSize
        if (preview != null) {
            val targetBase = if (!holder.isVideoMode) (holder.selectedResolution ?: preview) else preview
            previewAspectRatio = computeEffectivePreviewAspectRatio(
                previewWidth = targetBase.width,
                previewHeight = targetBase.height,
                sensorOrientation = holder.activeSensorOrientation,
                displayRotationDeg = nextRot
            )
        }
        textureViewInstance?.let { tv ->
            val applyNow = {
                val activePreview = holder.activePreviewSize
                if (activePreview != null) {
                    tv.surfaceTexture?.setDefaultBufferSize(activePreview.width, activePreview.height)
                }
                applyPreviewTransform(tv, activePreview, holder.activeSensorOrientation, holder.displayRotationDeg)
            }
            applyNow()
            tv.post {
                if (textureViewInstance === tv && tv.isAvailable) {
                    applyNow()
                    textureSizeNonce++
                }
            }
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
        isAnySliderDragging = false
        cameraScrubController.clear()
        isComparingAuto = false
        isMaskPreviewActive = false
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
                isCustomMeteringSelected = false
                meteringMode = ExposureMeteringMode.FULL_SCREEN
                activeLookGrade = LookGradeParams()
                channelSwapEnabled = false
                colorBandsConfig = ColorBandsConfig()
                if (!targetedColorConfig.hasEffect) {
                    targetedColorConfig = TargetedColorConfig()
                }
                colorSwapEntryPromptPending = true
                contrastValue = DEFAULT_CONTRAST
                saturationValue = DEFAULT_SATURATION
                isAutoMode = true
                activeTab = ControlTab.RENK
                colorPanelMode = ColorPanelMode.PIPET
                isDeckCollapsed = false
                updatePreviewSettings()
            }
            ExperienceMode.AESTHETIC -> {
                colorSwapEntryPromptPending = false
                pendingProAutoSeed = false
                showZebra = false
                aeLockEnabled = false
                isCustomMeteringSelected = false
                meteringMode = ExposureMeteringMode.FULL_SCREEN
                applyAestheticPreset(selectedAestheticPreset, aestheticFilterStrength)
            }
            ExperienceMode.PRO -> {
                colorSwapEntryPromptPending = false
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
        if (snap.meteringMode == ExposureMeteringMode.FULL_SCREEN) {
            isCustomMeteringSelected = false
        }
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
        isMaskPreviewActive = false
        if (experienceMode == ExperienceMode.COLOR_SWAP) {
            showBottomToolsDeck = false
            colorSwapEntryPromptPending = true
        }
        exposureBoxNorm = Offset(0.5f, 0.5f)
        exposureBoxSizeNorm = MeteringBoxSize.ORTA.norm
        isCustomMeteringSelected = false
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
        showStatus(resources.getString(R.string.status_all_reset))
    }
}
