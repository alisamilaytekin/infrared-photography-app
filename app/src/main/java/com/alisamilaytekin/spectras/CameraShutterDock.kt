@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.hardware.camera2.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val ShutterBorderDisabled = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.20f))
)
private val ShutterBorderRecording = Brush.linearGradient(
    listOf(LiquidGlassTokens.DestructiveRuby, Color(0xFFFF8F96))
)
private val ShutterBorderTimer = Brush.linearGradient(
    listOf(LiquidGlassTokens.DestructiveRuby, LiquidGlassTokens.IndicatorWarm)
)
private val ShutterBorderReady = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = 0.96f),
        LiquidGlassTokens.AccentCrystal.copy(alpha = 0.72f),
        Color.White.copy(alpha = 0.88f)
    )
)

private val CameraSessionState.showShutterAdjustButtons: Boolean
    get() = (showBottomToolsDeck || cameraCanUndo || cameraCanResetNow) && !isRecordingVideo && !isFinalizingVideo

private val CameraSessionState.is4kActive: Boolean
    get() = videoQuality == VideoQualityOption.UHD_4K && supports4kVideo

private val CameraSessionState.isHevcActive: Boolean
    get() = videoCodec == VideoCodecOption.HEVC && supportsHevcVideo

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraShutterButton() {
    val strShutterCaptureCd = stringResource(R.string.cd_shutter_capture)
    val strShutterStartRecCd = stringResource(R.string.cd_shutter_record_start)
    val strShutterStopRecCd = stringResource(R.string.cd_shutter_record_stop)
    val strShutterDynamicCd = when {
        isRecordingVideo -> strShutterStopRecCd
        isVideoMode -> strShutterStartRecCd
        else -> strShutterCaptureCd
    }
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
    val shutterBorderBrush = when {
        !cameraReady -> ShutterBorderDisabled
        isRecordingVideo -> ShutterBorderRecording
        timerCountdown > 0 -> ShutterBorderTimer
        else -> ShutterBorderReady
    }
    Box(
        modifier = Modifier
            .size(LiquidGlassSizes.ShutterPrimarySize)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = strShutterDynamicCd
            }
            .clip(CircleShape)
            .border(2.5.dp, shutterBorderBrush, CircleShape)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraGalleryButton(strings: CameraUiStrings) {
    val haptic = LocalHapticFeedback.current
    val strGalleryCd = strings.strGalleryCd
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraUndoButton() {
    val haptic = LocalHapticFeedback.current
    val strUndoCd = stringResource(R.string.action_undo)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraResetButton(strings: CameraUiStrings) {
    val haptic = LocalHapticFeedback.current
    val strResetAllCd = strings.strResetAllCd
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraFlipCameraButton(strings: CameraUiStrings) {
    val strFlipCameraCd = strings.strFlipCameraCd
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraVideoToggleChip() {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraModeItem(mode: ExperienceMode, label: String) {
    val haptic = LocalHapticFeedback.current
    val isSel = experienceMode == mode
    val modeInteraction = rememberLiquidInteractionSource()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(LiquidGlassSizes.CompactPillHeight)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = isSel,
                accentColor = LightroomTokens.AccentBlue,
                tintColor = Color(0xFF141B28),
                tintAlpha = if (isSel) 0.62f else 0.22f,
                interactionSource = modeInteraction
            )
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                selected = isSel
            }
            .clickable(
                enabled = !isRecordingVideo && !isFinalizingVideo,
                interactionSource = modeInteraction,
                indication = null,
                role = Role.Tab
            ) {
                if (experienceMode != mode) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isDeckCollapsed = true
                    isColorSubPanelOpen = false
                    switchExperienceMode(mode, announce = true)
                } else if (mode == ExperienceMode.COLOR_SWAP) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showQuickToolsDrawer = false
                    showBottomToolsDeck = false
                    isPickerActive = false
                    isColorPipetteActive = false
                    isExposureBoxPicking = false
                    isMaskPreviewActive = false
                    colorSwapEntryPromptPending = true
                }
            }
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label.uppercase(appLocale),
            color = if (isSel) Color.White else LightroomTokens.TextSecondary,
            fontSize = 9.5.sp,
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun CameraSessionState.CameraShutterSideRail(strings: CameraUiStrings) {
    with(strings) {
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
                    CameraModeItem(ExperienceMode.COLOR_SWAP, stringResource(R.string.mode_color_swap_short))
                    CameraModeItem(ExperienceMode.AESTHETIC, strModeCameraShort)
                    CameraModeItem(ExperienceMode.PRO, strModePro)
                    CameraVideoToggleChip()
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
                CameraFlipCameraButton(strings)
                CameraShutterButton()
                if (showShutterAdjustButtons) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CameraUndoButton()
                        CameraResetButton(strings)
                    }
                }
                CameraGalleryButton(strings)
            }
        }
    }
}

@Composable
internal fun CameraSessionState.CameraShutterBottomDock(strings: CameraUiStrings) {
    with(strings) {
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

            // TEK SATIRLI KOMPAKT LIQUID GLASS MOD + FOTO/VİDEO ŞERİDİ
            if (!isRecordingVideo && !isFinalizingVideo) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraModeItem(ExperienceMode.COLOR_SWAP, stringResource(R.string.mode_color_swap_short))
                    CameraModeItem(ExperienceMode.AESTHETIC, strModeCameraShort)
                    CameraModeItem(ExperienceMode.PRO, strModePro)

                    // İnce dikey ayırıcı
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(14.dp)
                            .background(LightroomTokens.Hairline)
                    )

                    // Kompakt iOS 26 Liquid Glass tek tuş Video / Foto geçişi
                    CameraVideoToggleChip()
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
                    CameraGalleryButton(strings)

                    Spacer(modifier = Modifier.weight(1f))

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showShutterAdjustButtons,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120))
                    ) {
                        CameraUndoButton()
                    }
                }

                // Orta: Profesyonel çift halkalı deklanşör / Kırmızı Video Kayıt düğmesi (62dp)
                CameraShutterButton()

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
                        CameraResetButton(strings)
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    CameraFlipCameraButton(strings)
                }
            }
        }
    }
}
