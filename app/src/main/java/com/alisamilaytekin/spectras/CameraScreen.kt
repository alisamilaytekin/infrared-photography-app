@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.*
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.OrientationEventListener
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader as AndroidShader
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraScreen(
    hasCameraPermission: Boolean,
    incomingEditUri: Uri? = null,
    incomingEditNonce: Int = 0,
    highRefreshRateEnabled: Boolean = true,
    displayCapabilities: DisplayRefreshCapabilities = DisplayRefreshCapabilities(),
    onToggleHighRefreshRate: (Boolean) -> Unit = {},
    onRegisterVolumeShutter: ((() -> Unit)?) -> Unit = {},
    onRequestCameraPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val cameraManager = remember { context.getSystemService<CameraManager>() }
    val holder = remember { CameraHolder() }
    val cameraThread = remember { HandlerThread("CameraThread").also { it.start() } }
    val cameraHandler = remember { Handler(cameraThread.looper) }
    val coroutineScope = rememberCoroutineScope()
    val appLocale = remember { Locale.getDefault() }
    val sharedPrefs = remember { context.getSharedPreferences("CameraPresetsPrefs", Context.MODE_PRIVATE) }
    val studioSessionVm: StudioSessionViewModel = viewModel()
    val preTiramisuGlRenderer = remember { PreTiramisuGlPreviewRenderer() }
    val liveVideoRecorder = remember(preTiramisuGlRenderer) { LiveVideoRecorder(context, preTiramisuGlRenderer) }
    val cameraBackdropState = rememberLiveGlassBackdropState()
    val cameraScrubController = rememberSliderScrubController()

    val state = remember {
        CameraSessionState(
            context = context,
            initialResources = resources,
            mainHandler = mainHandler,
            cameraManager = cameraManager,
            holder = holder,
            cameraThread = cameraThread,
            cameraHandler = cameraHandler,
            coroutineScope = coroutineScope,
            appLocale = appLocale,
            sharedPrefs = sharedPrefs,
            studioSessionVm = studioSessionVm,
            preTiramisuGlRenderer = preTiramisuGlRenderer,
            liveVideoRecorder = liveVideoRecorder,
            cameraBackdropState = cameraBackdropState,
            cameraScrubController = cameraScrubController,
            initialIncomingEditUri = incomingEditUri,
            initialIncomingEditNonce = incomingEditNonce,
            initialHasCameraPermission = hasCameraPermission,
            initialHighRefreshRateEnabled = highRefreshRateEnabled,
            initialDisplayCapabilities = displayCapabilities
        ).also { s ->
            s.startCameraRef = { st -> s.startCameraInternal(st) }
        }
    }

    state.resources = resources
    state.hasCameraPermission = hasCameraPermission
    state.highRefreshRateEnabled = highRefreshRateEnabled
    state.displayCapabilities = displayCapabilities
    state.onToggleHighRefreshRate = onToggleHighRefreshRate
    state.onRegisterVolumeShutter = onRegisterVolumeShutter
    state.onRequestCameraPermission = onRequestCameraPermission
    state.onOpenAppSettings = onOpenAppSettings

    with(state) {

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
                        isAutoMode = false
                        kelvinValue = scanned.kelvin
                        tintValue = scanned.tint
                        contrastValue = scanned.contrast
                        saturationValue = scanned.saturation
                        channelSwapEnabled = scanned.channelSwap
                        colorBandsConfig = scanned.colorBands
                        activeLookGrade = scanned.lookGrade
                        targetedColorConfig = scanned.targetedColor
                        if (scanned.targetedColor.isActive) {
                            colorSwapEntryPromptPending = false
                        }
                        presetReloadNonce++
                        showPresetsListDialog = false
                        showStatus(resources.getString(R.string.status_qr_recipe_loaded, scanned.name))
                    } else {
                        showStatus(resources.getString(R.string.status_qr_recipe_not_found))
                    }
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

        onLaunchCubePicker = { cubePickerLauncher.launch("*/*") }
        onLaunchQrScanner = { qrScanImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        onRequestAudioPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }

        SideEffect {
            latestScrubbing = isEffectivelyScrubbing
        }

        val snapNow = remember(
            kelvinValue, tintValue, exposureEvIndex, manualExposureActive, manualIso, manualShutterNs,
            aeLockEnabled, saturationValue, contrastValue, channelSwapEnabled, targetedColorConfig,
            colorBandsConfig, activeLookGrade, selectedAestheticPreset, aestheticFilterStrength,
            activeLut, lutIntensity, meteringMode
        ) { buildAdjustSnapshot() }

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
                if (targetedColorConfig.isActive) {
                    putString("cam_targeted_color_json", targetedColorToJson(targetedColorConfig).toString())
                } else {
                    remove("cam_targeted_color_json")
                }
                putString("cam_look_grade_json", lookGradeToJson(activeLookGrade).toString())
            }
        }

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

        LaunchedEffect(targetedColorConfig.isActive, isStudioMode) {
            if (!targetedColorConfig.isActive || isStudioMode) {
                isMaskPreviewActive = false
                isProFineRangeExpanded = false
                activeColorSlotIndex = 0
                smartPipetteMode = SmartPipetteMode.PICK
            }
        }

        LaunchedEffect(showBottomToolsDeck, isDeckCollapsed, experienceMode) {
            if (!showBottomToolsDeck || isDeckCollapsed || experienceMode == ExperienceMode.AESTHETIC) {
                isMaskPreviewActive = false
            }
        }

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

        LaunchedEffect(Unit) { loadPresets() }

        LaunchedEffect(presetReloadNonce) {
            if (presetReloadNonce > 0) {
                savePresetsToStorage()
                updatePreviewSettings()
            }
        }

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
                    if (experienceMode == ExperienceMode.COLOR_SWAP && !showBottomToolsDeck) {
                        colorSwapEntryPromptPending = true
                    }
                }
                showColorSwapShowcase -> {
                    showColorSwapShowcase = false
                    sharedPrefs.edit { putBoolean("color_showcase_seen_v2", true) }
                    if (experienceMode == ExperienceMode.COLOR_SWAP && !showBottomToolsDeck) {
                        colorSwapEntryPromptPending = true
                    }
                }
                timerCountdown > 0 -> {
                    timerJob?.cancel()
                    timerJob = null
                    timerCountdown = 0
                }
                isRecordingVideo -> {
                    if (!isFinalizingVideo) {
                        isRecordingVideo = false
                        isFinalizingVideo = true
                        coroutineScope.launch {
                            val savedUri = try {
                                withContext(Dispatchers.IO) { liveVideoRecorder.stopAndSave() }
                            } finally {
                                isFinalizingVideo = false
                            }
                            if (savedUri != null) {
                                lastCapturedUri = savedUri
                                lastCapturedIsVideo = true
                                showStatus(resources.getString(R.string.status_video_saved))
                                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = false)
                            } else {
                                showStatus(resources.getString(R.string.status_video_rec_failed))
                            }
                        }
                    }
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
                    isMaskPreviewActive = false
                }
                experienceMode == ExperienceMode.PRO && !isAutoMode && !isDeckCollapsed -> {
                    isDeckCollapsed = true
                    isMaskPreviewActive = false
                    isPickerActive = false
                    isColorPipetteActive = false
                    isExposureBoxPicking = false
                }
                else -> {
                    showBottomToolsDeck = false
                    isDeckCollapsed = true
                    isColorSubPanelOpen = false
                    isMaskPreviewActive = false
                    isPickerActive = false
                    isColorPipetteActive = false
                    isExposureBoxPicking = false
                    if (experienceMode == ExperienceMode.COLOR_SWAP && !targetedColorConfig.isActive) {
                        colorSwapEntryPromptPending = true
                    }
                }
            }
        }

        LaunchedEffect(isStudioMode) {
            if (isStudioMode) {
                timerJob?.cancel()
                timerJob = null
                timerCountdown = 0
                isAnySliderDragging = false
                cameraScrubController.clear()
                isMaskPreviewActive = false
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
                if (experienceMode == ExperienceMode.COLOR_SWAP) {
                    showBottomToolsDeck = false
                    colorSwapEntryPromptPending = true
                }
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
                    if (tv != null && tv.isAvailable && st != null &&
                        (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                    ) {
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
            val mgr = cameraManager ?: return@DisposableEffect onDispose {}
            val availCallback = object : CameraManager.AvailabilityCallback() {
                override fun onCameraAvailable(cameraId: String) {
                    cameraHandler.post {
                        if (!holder.isDisposed && !currentIsStudioMode && holder.device == null && !holder.isOpening && !holder.isClosingDevice) {
                            val expectedId = holder.activeCameraId
                            if (expectedId == null || expectedId == cameraId) {
                                val tv = textureViewInstance
                                val st = tv?.surfaceTexture
                                if (tv != null && tv.isAvailable && st != null &&
                                    (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                                ) {
                                    startCameraInternal(st)
                                }
                            }
                        }
                    }
                }
            }
            try {
                mgr.registerAvailabilityCallback(availCallback, cameraHandler)
            } catch (_: Throwable) {}
            onDispose {
                try { mgr.unregisterAvailabilityCallback(availCallback) } catch (_: Throwable) {}
            }
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    holder.previewFallbackLevel = 0
                    pendingResumeTransformSync = true
                    syncDisplayRotationTransform()
                    if (!currentIsStudioMode && experienceMode == ExperienceMode.COLOR_SWAP && !showBottomToolsDeck) {
                        colorSwapEntryPromptPending = true
                    }
                    cameraHandler.post {
                        if (!currentIsStudioMode && !holder.isDisposed && holder.device == null) {
                            val tv = textureViewInstance
                            val st = tv?.surfaceTexture
                            if (tv != null && tv.isAvailable && st != null &&
                                (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                            ) {
                                startCameraInternal(st)
                            }
                        }
                    }
                } else if (event == Lifecycle.Event.ON_PAUSE) {
                    timerJob?.cancel()
                    timerJob = null
                    timerCountdown = 0
                    isComparingAuto = false
                    isAnySliderDragging = false
                    cameraScrubController.clear()
                    isMaskPreviewActive = false
                    if (liveVideoRecorder.isRecording) {
                        isRecordingVideo = false
                        isFinalizingVideo = true
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val saved = liveVideoRecorder.stopAndSave()
                                if (saved != null) {
                                    withContext(Dispatchers.Main) {
                                        lastCapturedUri = saved
                                        lastCapturedIsVideo = true
                                    }
                                }
                            } finally {
                                withContext(Dispatchers.Main) {
                                    isFinalizingVideo = false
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
                timerJob?.cancel()
                timerJob = null
                lifecycleOwner.lifecycle.removeObserver(observer)
                if (liveVideoRecorder.isRecording) {
                    try { liveVideoRecorder.abortAndCleanup() } catch (_: Throwable) {}
                }
                cameraHandler.removeCallbacksAndMessages(null)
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
            showCameraHistogram,
            histogramDisplayMode,
            showZebra,
            meteringMode,
            exposureBoxNorm,
            exposureBoxSizeNorm,
            showBottomToolsDeck,
            isDeckCollapsed,
            activeTab,
            isColorSubPanelOpen,
            colorPanelMode,
            surfaceGeneration
        ) {
            val pollMs = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) 750L else 450L
            while (cameraReady && !isStudioMode) {
                val colorMixerHistogramVisible = showBottomToolsDeck && !isDeckCollapsed && (
                    (experienceMode == ExperienceMode.PRO && activeTab == ControlTab.RENK && isColorSubPanelOpen &&
                        (colorPanelMode == ColorPanelMode.BANTLAR || colorPanelMode == ColorPanelMode.PIPET)) ||
                        experienceMode == ExperienceMode.COLOR_SWAP
                    )
                val needTelemetryReadback =
                    (showCameraHistogram && histogramDisplayMode != HistogramDisplayMode.ICON) ||
                        colorMixerHistogramVisible ||
                        (experienceMode == ExperienceMode.PRO && (showZebra || meteringMode == ExposureMeteringMode.BOX_SPOT))
                if (needTelemetryReadback && !holder.isTakingPhoto && !isAnySliderDragging) {
                    measureAndApplyExposureMetering(applyEvAdjust = false)
                }
                delay(pollMs)
            }
        }

        DisposableEffect(allowVolumeShutter) {
            onRegisterVolumeShutter(if (allowVolumeShutter) { { triggerCaptureWithTimer() } } else null)
            onDispose { onRegisterVolumeShutter(null) }
        }

        LaunchedEffect(experienceMode) {
            cameraUndoHistory.clear()
            cameraUndoHistory.add(snapNow)
            cameraHistoryIdx = 0
            skipNextCameraHistoryPush = false
        }

        LaunchedEffect(snapNow, isEffectivelyScrubbing) {
            if (isEffectivelyScrubbing) return@LaunchedEffect
            delay(120L)
            if (skipNextCameraHistoryPush) {
                skipNextCameraHistoryPush = false
                return@LaunchedEffect
            }
            val cur = cameraUndoHistory.getOrNull(cameraHistoryIdx)
            if (cur == snapNow) return@LaunchedEffect
            while (cameraUndoHistory.size > cameraHistoryIdx + 1) {
                cameraUndoHistory.removeAt(cameraUndoHistory.lastIndex)
            }
            cameraUndoHistory.add(snapNow)
            if (cameraUndoHistory.size > 30) {
                cameraUndoHistory.removeAt(0)
            }
            cameraHistoryIdx = cameraUndoHistory.lastIndex
        }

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
                    val pausedForOverlay = latestScrubbing ||
                        isRecordingVideo ||
                        showSettingsDialog ||
                        showPresetsListDialog ||
                        showResolutionDialog ||
                        showLanguageDialog
                    if (view != null && view.isAvailable && !pausedForOverlay && view.width > 16 && view.height > 16) {
                        val maxW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 360 else 240
                        val minW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 240 else 180
                        val targetW = (view.width / 3).coerceIn(minW, maxW)
                        val targetH = ((targetW.toFloat() * view.height.toFloat()) / view.width.toFloat())
                            .roundToInt()
                            .coerceIn(minW, 720)
                        if (bufA == null || bufB == null || curW != targetW || curH != targetH) {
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
                        } else {
                            val dst = if (toggle) bufA else bufB
                            toggle = !toggle
                            if (!dst.isRecycled) {
                                try {
                                    view.getBitmap(dst)
                                    cameraBackdropState.publishFrame(dst)
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                    delay(50L)
                }
            } finally {
                cameraBackdropState.publishFrame(null)
                bufA = null
                bufB = null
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

        val strings = rememberCameraUiStrings()
        with(strings) {
            CompositionLocalProvider(
                LocalSliderScrubController provides cameraScrubController,
                LocalLiveGlassBackdrop provides cameraBackdropState
            ) {
            Box(modifier = Modifier.fillMaxSize().background(LightroomTokens.CanvasBlack)) {
            CameraAmbientBleedLayer(
                backdropState = cameraBackdropState,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (showExperienceWelcome || showColorSwapShowcase) 0f else 1f)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (showExperienceWelcome || showColorSwapShowcase) 0f else 1f)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                CameraTopChromeBar(strings = strings)

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isExpandedLandscape = maxWidth >= 600.dp && maxWidth > maxHeight
                    if (isExpandedLandscape) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            CameraViewfinderArea(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                isExpandedLandscape = true,
                                strings = strings,
                                deckBgAlpha = deckBgAlpha,
                                ghostChromeAlpha = ghostChromeAlpha
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(LightroomTokens.Hairline)
                            )
                            CameraShutterSideRail(strings = strings)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            CameraViewfinderArea(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                isExpandedLandscape = false,
                                strings = strings,
                                deckBgAlpha = deckBgAlpha,
                                ghostChromeAlpha = ghostChromeAlpha
                            )
                            CameraShutterBottomDock(strings = strings)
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
                highRefreshRateEnabled = highRefreshRateEnabled,
                displayCapabilities = displayCapabilities,
                onToggleHighRefreshRate = { enabled ->
                    onToggleHighRefreshRate(enabled)
                    showStatus(
                        resources.getString(
                            if (enabled) R.string.status_high_refresh_on
                            else R.string.status_high_refresh_off
                        )
                    )
                },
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
    }
}

/**
 * Full-screen real-time blurred ambient bleed of the live camera feed behind the sharp 4:3 viewfinder,
 * top chrome bar, and bottom shutter dock so every Liquid Glass control refracts real scene color/light
 * instead of sitting on dead black bars. Reads [LiveGlassBackdropState.frameVersion] only inside
 * `drawBehind` for zero per-frame Compose recompositions.
 */
@Composable
internal fun CameraAmbientBleedLayer(
    backdropState: LiveGlassBackdropState,
    modifier: Modifier = Modifier
) {
    val previewEffectVersion = backdropState.previewEffectVersion
    val ambientComposeEffect = remember(previewEffectVersion) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val blur = AndroidRenderEffect.createBlurEffect(56f, 56f, AndroidShader.TileMode.CLAMP)
                val previewFx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    backdropState.previewRenderEffect
                } else {
                    null
                }
                val chained = if (previewFx != null) {
                    AndroidRenderEffect.createChainEffect(blur, previewFx)
                } else {
                    blur
                }
                chained.asComposeRenderEffect()
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { backdropState.updateAmbientBounds(it) }
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (ambientComposeEffect != null) {
                        renderEffect = ambientComposeEffect
                    }
                    // Slight overscale prevents blur edge falloff at screen borders
                    scaleX = 1.08f
                    scaleY = 1.08f
                }
                .drawBehind {
                    val tick = backdropState.frameVersion
                    if (tick < 0 || size.width <= 1f || size.height <= 1f) return@drawBehind
                    val bmp = backdropState.bitmap ?: return@drawBehind
                    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return@drawBehind

                    val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
                    val viewAspect = size.width / size.height
                    val drawW: Float
                    val drawH: Float
                    val offsetX: Float
                    val offsetY: Float
                    if (bmpAspect > viewAspect) {
                        drawH = size.height
                        drawW = drawH * bmpAspect
                        offsetX = (size.width - drawW) * 0.5f
                        offsetY = 0f
                    } else {
                        drawW = size.width
                        drawH = drawW / bmpAspect
                        offsetX = 0f
                        offsetY = (size.height - drawH) * 0.5f
                    }
                    drawImage(
                        image = bmp.asImageBitmap(),
                        dstOffset = IntOffset(offsetX.roundToInt(), offsetY.roundToInt()),
                        dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                    )
                }
        )
        // Optical darkroom scrim so ambient bleed glows richly while glass pills stay effortlessly legible
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color(0x8C06080F),
                        0.16f to Color(0x5E06080F),
                        0.50f to Color(0x4006080F),
                        0.82f to Color(0x6806080F),
                        1.00f to Color(0x9806080F)
                    )
                )
        )
    }
}

