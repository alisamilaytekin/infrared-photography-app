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
    get() = (cameraCanUndo || cameraCanResetNow) && !isRecordingVideo && !isFinalizingVideo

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

@Composable
private fun LiquidVideoSpecSegment(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    monospace: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .height(26.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = selected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141824),
                tintAlpha = if (selected) 0.56f else 0f,
                visibility = if (selected) 1f else 0f,
                interactionSource = interactionSource
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else LiquidGlassTokens.TextSecondary,
            fontSize = 9.5.sp,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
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
                tintAlpha = 0.26f,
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
            GalleryIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(18.dp))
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
            .alpha(if (cameraCanUndo) 1f else 0.40f)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = false,
                tintColor = Color(0xFF0A0C10),
                tintAlpha = if (cameraCanUndo) 0.24f else 0.14f,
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
            .alpha(if (cameraCanResetNow) 1f else 0.40f)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = false,
                tintColor = if (cameraCanResetNow) Color(0xFF280D12) else Color(0xFF0A0C10),
                tintAlpha = if (cameraCanResetNow) 0.34f else 0.14f,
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
            tint = if (cameraCanResetNow) Color(0xFFFF7A80) else LiquidGlassTokens.TextPrimary,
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
                .size(LiquidGlassSizes.ShutterOuterButtonSize)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = strFlipCameraCd
                }
                .liquidGlassButton(
                    cornerRadius = 50.dp,
                    selected = useFrontCamera,
                    accentColor = LightroomTokens.AccentBlue,
                    tintColor = Color(0xFF0A0C10),
                    tintAlpha = if (useFrontCamera) 0.54f else 0.26f,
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
        Spacer(modifier = Modifier.size(LiquidGlassSizes.ShutterOuterButtonSize))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraVideoToggleChip() {
    val videoBtnInteraction = rememberLiquidInteractionSource()
    Row(
        modifier = Modifier
            .height(36.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = isVideoMode,
                accentColor = LightroomTokens.Destructive,
                tintColor = Color(0xFF0A0C10),
                tintAlpha = if (isVideoMode) 0.68f else 0.24f,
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
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.5.dp)
                .clip(CircleShape)
                .background(if (isVideoMode) Color.White else LightroomTokens.Destructive)
        )
        Text(
            text = stringResource(R.string.capture_mode_video).uppercase(appLocale),
            color = if (isVideoMode) Color.White else LiquidGlassTokens.TextPrimary,
            fontSize = 10.sp,
            fontWeight = if (isVideoMode) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CameraSessionState.CameraModeSegmentItem(
    mode: ExperienceMode,
    label: String
) {
    val haptic = LocalHapticFeedback.current
    val isSel = experienceMode == mode
    val modeInteraction = rememberLiquidInteractionSource()
    val labelColor by animateColorAsState(
        targetValue = if (isSel) Color.White else Color.White.copy(alpha = 0.84f),
        animationSpec = tween(160),
        label = "modeSegLabelColor"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(30.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = isSel,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141824),
                tintAlpha = if (isSel) 0.56f else 0f,
                visibility = if (isSel) 1f else 0f,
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
            .padding(horizontal = 11.dp)
    ) {
        Text(
            text = label.uppercase(appLocale),
            color = labelColor,
            fontSize = 10.sp,
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.45.sp,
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
                    Column(
                        modifier = Modifier
                            .liquidGlassPanel(
                                cornerRadius = 20.dp,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = 0.24f,
                                elevated = true,
                                blurRadius = 3.dp,
                                refractStrength = 14.dp
                            )
                            .padding(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CameraModeSegmentItem(ExperienceMode.COLOR_SWAP, stringResource(R.string.mode_color_swap_short))
                        CameraModeSegmentItem(ExperienceMode.AESTHETIC, strModeCameraShort)
                        CameraModeSegmentItem(ExperienceMode.PRO, strModePro)
                    }
                    CameraVideoToggleChip()
                }
                if (isVideoMode) {
                    Column(
                        modifier = Modifier
                            .liquidGlassPanel(
                                cornerRadius = 18.dp,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = 0.24f,
                                elevated = false,
                                blurRadius = 2.5.dp,
                                refractStrength = 14.dp
                            )
                            .padding(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        LiquidVideoSpecSegment(
                            text = if (is4kActive) "4K" else "1080p",
                            selected = is4kActive,
                            enabled = supports4kVideo && !isRecordingVideo && !isFinalizingVideo,
                            onClick = { toggleVideoQuality() }
                        )
                        if (supportsHevcVideo) {
                            LiquidVideoSpecSegment(
                                text = if (isHevcActive) "HEVC" else "H.264",
                                selected = isHevcActive,
                                enabled = !isRecordingVideo && !isFinalizingVideo,
                                onClick = { toggleVideoCodec() }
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
                        if (cameraCanUndo) CameraUndoButton()
                        if (cameraCanResetNow) CameraResetButton(strings)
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
                .padding(top = 8.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Video teknik micro-şeridi: YALNIZCA Video modundayken tek Liquid Glass kapsülde açılır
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
                        .liquidGlassPanel(
                            cornerRadius = 50.dp,
                            tintColor = Color(0xFF0A0C10),
                            tintAlpha = 0.24f,
                            elevated = true,
                            blurRadius = 3.dp,
                            refractStrength = 14.dp
                        )
                        .padding(horizontal = 3.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidVideoSpecSegment(
                        text = if (is4kActive) "4K" else "1080p",
                        selected = is4kActive,
                        enabled = supports4kVideo && !isRecordingVideo && !isFinalizingVideo,
                        onClick = { toggleVideoQuality() }
                    )
                    if (supportsHevcVideo) {
                        LiquidVideoSpecSegment(
                            text = if (isHevcActive) "HEVC" else "H.264",
                            selected = isHevcActive,
                            enabled = !isRecordingVideo && !isFinalizingVideo,
                            onClick = { toggleVideoCodec() }
                        )
                    }
                    if (supportedVideoFpsOptions.size > 1) {
                        val isNonDefaultFps = videoFps != VideoFpsOption.FPS_30
                        LiquidVideoSpecSegment(
                            text = videoFps.label,
                            selected = isNonDefaultFps,
                            enabled = !isRecordingVideo && !isFinalizingVideo,
                            onClick = { toggleVideoFps() }
                        )
                    }
                    LiquidVideoSpecSegment(
                        text = stringResource(if (videoMicEnabled) R.string.video_mic_on else R.string.video_mic_off),
                        selected = videoMicEnabled,
                        enabled = !isRecordingVideo && !isFinalizingVideo,
                        monospace = false,
                        onClick = {
                            videoMicEnabled = !videoMicEnabled
                            showStatus(
                                resources.getString(
                                    if (videoMicEnabled) R.string.status_video_mic_on else R.string.status_video_mic_off
                                )
                            )
                        }
                    )
                }
            }

            // TEK BİRLEŞİK iOS 26 LIQUID GLASS MOD KAPSÜLÜ (COLOR SWAP · CAMERA · PRO) + AYRI VIDEO CAM DÜĞMESİ
            if (!isRecordingVideo && !isFinalizingVideo) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .liquidGlassPanel(
                                cornerRadius = 50.dp,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = 0.24f,
                                elevated = true,
                                blurRadius = 3.dp,
                                refractStrength = 14.dp
                            )
                            .padding(horizontal = 3.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CameraModeSegmentItem(ExperienceMode.COLOR_SWAP, stringResource(R.string.mode_color_swap_short))
                        CameraModeSegmentItem(ExperienceMode.AESTHETIC, strModeCameraShort)
                        CameraModeSegmentItem(ExperienceMode.PRO, strModePro)
                    }

                    CameraVideoToggleChip()
                }
            }

            // %100 LIQUID GLASS DEKLANŞÖR SATIRI: Sol [ (🖼 Galeri) · (↶ Geri Al) ] · Orta (( ● Deklanşör )) · Sağ [ (↺ Sıfırla) · (🔄 Kamera) ]
            val allowAdjustNow = !isRecordingVideo && !isFinalizingVideo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraGalleryButton(strings)

                    Spacer(modifier = Modifier.weight(1f))

                    androidx.compose.animation.AnimatedVisibility(
                        visible = allowAdjustNow && cameraCanUndo,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120))
                    ) {
                        CameraUndoButton()
                    }
                }

                CameraShutterButton()

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = allowAdjustNow && cameraCanResetNow,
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
