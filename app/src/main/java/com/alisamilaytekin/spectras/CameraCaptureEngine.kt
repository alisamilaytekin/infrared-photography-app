@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.*
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.WindowManager
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun CameraSessionState.takePhoto() {
    if (holder.isTakingPhoto) return
    syncHolderSettings()
    val camera = holder.device ?: return
    val session = holder.session ?: return
    val reader = holder.imageReader ?: return

    val mgr = cameraManager ?: return
    val cameraId = try {
        holder.activeCameraId ?: mgr.cameraIdList.firstOrNull() ?: return
    } catch (_: Exception) {
        return
    }
    val characteristics = try {
        mgr.getCameraCharacteristics(cameraId)
    } catch (_: Exception) {
        return
    }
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

    val capGen = synchronized(holder) {
        holder.isTakingPhoto = true
        holder.photoCaptureGeneration += 1L
        holder.photoCaptureGeneration
    }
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
        if (holder.isTakingPhoto && holder.photoCaptureGeneration == capGen) {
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
                    try {
                        val imgBmp = displayThumb.asImageBitmap()
                        withContext(Dispatchers.Main) { lastCapturedThumb = imgBmp }
                    } finally {
                        if (displayThumb !== thumbBmp && !thumbBmp.isRecycled) {
                            thumbBmp.recycle()
                        }
                    }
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
                        set(
                            CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                            CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_CANCEL
                        )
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


internal fun CameraSessionState.startVideoRecordingInternal(withAudio: Boolean) {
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

internal fun CameraSessionState.stopVideoRecordingAndSave() {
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

internal fun CameraSessionState.toggleVideoRecording() {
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
            onRequestAudioPermission()
        }
    } else {
        startVideoRecordingInternal(withAudio = false)
    }
}

internal fun CameraSessionState.switchCaptureMode(wantVideo: Boolean) {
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

internal fun CameraSessionState.toggleVideoQuality() {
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

internal fun CameraSessionState.toggleVideoCodec() {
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

internal fun CameraSessionState.toggleVideoFps() {
    if (isRecordingVideo || isFinalizingVideo || supportedVideoFpsOptions.size <= 1) return
    val currentIndex = supportedVideoFpsOptions.indexOf(videoFps)
    val next = supportedVideoFpsOptions[(currentIndex + 1) % supportedVideoFpsOptions.size]
    videoFps = next
    holder.videoFps = next
    sharedPrefs.edit { putString("video_fps", next.prefKey) }
    updatePreviewSettings()
    showStatus(resources.getString(R.string.status_video_fps_fmt, next.fps))
}

internal fun CameraSessionState.triggerCaptureWithTimer() {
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
