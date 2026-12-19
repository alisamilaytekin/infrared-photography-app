@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Build
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun CameraSessionState.applyCamera2Settings(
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


internal fun CameraSessionState.createCaptureCallback(): CameraCaptureSession.CaptureCallback =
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
            if (!holder.manualExposureActive && holder.currentExperienceMode == ExperienceMode.PRO) {
                val sens = result[CaptureResult.SENSOR_SENSITIVITY]
                val expNs = result[CaptureResult.SENSOR_EXPOSURE_TIME]
                if (sens != null || expNs != null) {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - holder.lastSensorTelemetryUpdateMs >= 250L) {
                        holder.lastSensorTelemetryUpdateMs = nowMs
                        mainHandler.post {
                            if (sens != null && sens > 0 && abs(liveSensorIso - sens) >= 5) {
                                liveSensorIso = sens
                            }
                            if (expNs != null && expNs > 0L && abs(liveSensorShutterNs - expNs) >= 500_000L) {
                                liveSensorShutterNs = expNs
                            }
                        }
                    }
                }
            }
        }
    }

internal fun CameraSessionState.submitRepeatingRequest(session: CameraCaptureSession, builder: CaptureRequest.Builder): Boolean {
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

internal fun CameraSessionState.updatePreviewSettings() {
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


internal fun CameraSessionState.measureAndApplyExposureMetering(applyEvAdjust: Boolean) {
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


internal fun CameraSessionState.runAutoCalibrate() {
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

internal fun CameraSessionState.runAutoContrast() {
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


internal fun CameraSessionState.closeCameraInternal(releaseReader: Boolean = true, pendingReopen: SurfaceTexture? = null): Boolean {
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
internal fun CameraSessionState.startCameraInternal(surfaceTexture: SurfaceTexture) {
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

    val mgr = cameraManager ?: run {
        synchronized(holder) { holder.isOpening = false }
        return
    }

    try {
        val cameraIdList = mgr.cameraIdList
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
                val c = mgr.getCameraCharacteristics(id)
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
                    mgr.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING) == desiredFacing
                } catch (_: Exception) {
                    false
                }
            } ?: cameraIdList[0]
        } else {
            val scored = matchingIds.map { id ->
                val c = mgr.getCameraCharacteristics(id)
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

        val chars = mgr.getCameraCharacteristics(cameraId)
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

        mgr.openCamera(cameraId, object : CameraDevice.StateCallback() {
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
                                    pendingResumeTransformSync = true
                                    textureViewInstance?.let { tv ->
                                        tv.surfaceTexture?.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
                                        applyPreviewTransform(tv, chosenPreview, sensorOrientation, holder.displayRotationDeg)
                                        tv.post {
                                            if (textureViewInstance === tv && tv.isAvailable) {
                                                tv.surfaceTexture?.setDefaultBufferSize(chosenPreview.width, chosenPreview.height)
                                                applyPreviewTransform(tv, chosenPreview, sensorOrientation, holder.displayRotationDeg)
                                                textureSizeNonce++
                                            }
                                        }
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
                            if (tv != null && tv.isAvailable && st != null &&
                                (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !st.isReleased)
                            ) {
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


internal fun CameraSessionState.startCamera(surfaceTexture: SurfaceTexture) {
    cameraHandler.post { startCameraInternal(surfaceTexture) }
}

internal fun CameraSessionState.restartForResolution(res: Size) {
    previewAspectRatio = computeEffectivePreviewAspectRatio(
        previewWidth = res.width,
        previewHeight = res.height,
        sensorOrientation = holder.activeSensorOrientation,
        displayRotationDeg = holder.displayRotationDeg
    )
    cameraHandler.post { closeCameraInternal(releaseReader = true) }
    surfaceGeneration += 1
}

