@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Color as AndroidColor
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.os.Build
import android.util.Size
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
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
internal fun CameraSessionState.CameraTopChromeBar(strings: CameraUiStrings) {
    val haptic = LocalHapticFeedback.current
    with(strings) {
        // 1) %100 BÜTÜNLEŞİK iOS 26 LIQUID GLASS ÜST ÇUBUK (Apple 16dp kenar ritmi + Canlı Ambient Bleed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Sol: Canlı ışık kıran Liquid Glass Stüdyo kapsülü
            val studioInteraction = rememberLiquidInteractionSource()
            Box(
                modifier = Modifier
                    .height(LiquidGlassSizes.TopBarHeight)
                    .sizeIn(minWidth = 72.dp)
                    .liquidGlassButton(
                        cornerRadius = 50.dp,
                        selected = false,
                        tintColor = Color(0xFF0A0C10),
                        tintAlpha = 0.16f,
                        interactionSource = studioInteraction
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                    }
                    .clickable(
                        interactionSource = studioInteraction,
                        indication = null,
                        role = Role.Button
                    ) { isStudioMode = true }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strModeStudio,
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Orta: Yalnızca aktif edilmiş teknik durumlar buzlu mikro cam kapsül olarak görünür
            val armedChips = buildList<String> {
                if (experienceMode == ExperienceMode.PRO && isAutoMode) add(strModeAuto)
                if (experienceMode == ExperienceMode.PRO && rawEnabled && supportsRaw) add(strRaw)
                if (experienceMode == ExperienceMode.PRO && processZeroEnabled) add(stringResource(R.string.badge_process_zero))
                if (timerSeconds > 0) add("${timerSeconds}s")
            }
            if (armedChips.isNotEmpty() && !showQuickToolsDrawer) {
                Row(
                    modifier = Modifier
                        .height(26.dp)
                        .liquidGlassPanel(
                            cornerRadius = 50.dp,
                            tintColor = Color(0xFF0A0C10),
                            tintAlpha = 0.26f,
                            elevated = false,
                            blurRadius = 2.5.dp,
                            refractStrength = 12.dp
                        )
                        .clickable { showQuickToolsDrawer = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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

            // Sağ: Canlı ışık kıran 3 temel ikonluk Liquid Glass kapsülü [⚡ Flaş · ⌃ Hızlı Araçlar · ⚙ Ayarlar]
            val hasAnyQuickToolActive = (experienceMode == ExperienceMode.PRO && (rawEnabled || processZeroEnabled || isAutoMode)) ||
                timerSeconds > 0 ||
                showCameraHistogram ||
                gridGuideMode != GridGuideMode.OFF
            val toolsChevronRot by animateFloatAsState(
                targetValue = if (showQuickToolsDrawer) 0f else 180f,
                animationSpec = SpectraMotion.smoothUiSpring(),
                label = "quickToolsChevronRot"
            )
            Row(
                modifier = Modifier
                    .height(LiquidGlassSizes.TopBarHeight)
                    .liquidGlassPanel(
                        cornerRadius = 50.dp,
                        tintColor = Color(0xFF0A0C10),
                        tintAlpha = 0.24f,
                        elevated = true,
                        blurRadius = 3.dp,
                        refractStrength = 14.dp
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
                                .graphicsLayer { rotationZ = toolsChevronRot }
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CameraSessionState.CameraViewfinderArea(
    modifier: Modifier = Modifier,
    isExpandedLandscape: Boolean,
    strings: CameraUiStrings,
    deckBgAlpha: Float,
    ghostChromeAlpha: Float
) {
    val haptic = LocalHapticFeedback.current
    with(strings) {
        BoxWithConstraints(
            modifier = modifier,
            contentAlignment = if (isExpandedLandscape) Alignment.Center else Alignment.TopCenter
        ) {
        val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 0.75f
        val topInsetDp = if (isExpandedLandscape) 0.dp else 4.dp
        val desiredPortraitH = if (!isExpandedLandscape) {
            (maxWidth / previewAspectRatio.coerceAtLeast(0.4f)).coerceAtMost(maxHeight - topInsetDp)
        } else {
            maxHeight
        }
        val bottomStageSpace = if (!isExpandedLandscape) {
            (maxHeight - topInsetDp - desiredPortraitH).coerceAtLeast(0.dp)
        } else {
            0.dp
        }
        val viewfinderModifier = if (!isExpandedLandscape) {
            // Dikey telefon modunda 4:3 net kadraj üst çubuğun hemen altına zarifçe oturur (üstte ölü boşluk yok!)
            if (desiredPortraitH < maxHeight - topInsetDp) {
                Modifier.padding(top = topInsetDp).fillMaxWidth().height(desiredPortraitH)
            } else {
                Modifier.fillMaxSize()
            }
        } else if (containerRatio > previewAspectRatio) {
            Modifier.fillMaxHeight().aspectRatio(previewAspectRatio)
        } else {
            Modifier.fillMaxWidth().aspectRatio(previewAspectRatio)
        }

        val frameShape = RoundedCornerShape(20.dp)
        BoxWithConstraints(
        modifier = viewfinderModifier
            .clip(frameShape)
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), frameShape)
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
                    .pointerInput(isPickerActive, isColorPipetteActive, isExposureBoxPicking, meteringMode, experienceMode, targetedColorConfig.isActive, colorSwapEntryPromptPending) {
                        detectTapGestures(onTap = { offset ->
                            val view = textureViewInstance ?: return@detectTapGestures
                            val directColorSwapPick = experienceMode == ExperienceMode.COLOR_SWAP &&
                                (!targetedColorConfig.isActive || colorSwapEntryPromptPending)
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
                                        colorSwapEntryPromptPending = false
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
                        addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                            val newW = right - left
                            val newH = bottom - top
                            val oldW = oldRight - oldLeft
                            val oldH = oldBottom - oldTop
                            if (newW > 0 && newH > 0 && (newW != oldW || newH != oldH)) {
                                holder.activePreviewSize?.let { preview ->
                                    surfaceTexture?.setDefaultBufferSize(preview.width, preview.height)
                                }
                                applyPreviewTransform(this@apply, holder.activePreviewSize, holder.activeSensorOrientation, holder.displayRotationDeg)
                                textureSizeNonce++
                            }
                        }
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
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                                if (pendingResumeTransformSync) {
                                    pendingResumeTransformSync = false
                                    holder.activePreviewSize?.let { preview ->
                                        st.setDefaultBufferSize(preview.width, preview.height)
                                    }
                                    applyPreviewTransform(this@apply, holder.activePreviewSize, holder.activeSensorOrientation, holder.displayRotationDeg)
                                    textureSizeNonce++
                                }
                            }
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
                    val phiColor = LiquidGlassTokens.IndicatorWarm.copy(alpha = 0.34f)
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
                val levelColor = if (isFlat) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.85f)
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
                        isColorPipetteActive -> LiquidGlassTokens.AccentCrystal.copy(alpha = 0.80f)
                        isPickerActive -> LiquidGlassTokens.IndicatorWarm.copy(alpha = 0.80f)
                        else -> LiquidGlassTokens.IndicatorWarm.copy(alpha = 0.70f)
                    },
                    style = Stroke(width = borderStroke)
                )
            }

            // Ekrana dokununca çıkan odak/ölçüm kutusu: 0,5 saniye sonra yumuşakça silinir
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
                val baseColor = if (isExposureBoxPicking) LiquidGlassTokens.DestructiveRuby else LiquidGlassTokens.IndicatorWarm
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
                    color = LiquidGlassTokens.AccentCrystal,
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
            // A) APPLE iOS 26 CONTROL CENTER LIQUID GLASS HIZLI ARAÇLAR IZGARASI (⌃ ile açılır/kapanır)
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
                val strHistLabel = stringResource(R.string.lr_menu_histogram)
                val strShowcaseLabel = stringResource(R.string.tile_demo)
                val strPresetsLabel = stringResource(R.string.action_presets)
                val strP0Label = stringResource(R.string.tile_process_zero)
                val strTimerLabel = stringResource(R.string.tile_timer)
                val strGridLabel = stringResource(R.string.tile_grid)
                val strResetShortLabel = stringResource(R.string.action_reset)

                val quickTiles = buildList<@Composable RowScope.() -> Unit> {
                    if (experienceMode == ExperienceMode.PRO) {
                        add {
                            LiquidGlassQuickTile(
                                label = if (isAutoMode) strModeAuto else strModePro,
                                valueText = if (isAutoMode) strModeAuto else strModePro,
                                active = !isAutoMode,
                                enabled = cameraReady,
                                modifier = Modifier.weight(1f),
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
                            ) { tint ->
                                Text(
                                    text = if (isAutoMode) "A" else "M",
                                    color = tint,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        add {
                            val activeRes = selectedResolution
                            val resLabel = if (activeRes != null) formatMegapixels(activeRes) else strResFallback
                            LiquidGlassQuickTile(
                                label = strResFallback,
                                valueText = resLabel,
                                active = false,
                                enabled = availableResolutions.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showQuickToolsDrawer = false
                                    showResolutionDialog = true
                                }
                            ) { tint ->
                                Text(
                                    text = "MP",
                                    color = tint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        if (supportsRaw) {
                            add {
                                LiquidGlassQuickTile(
                                    label = strRaw,
                                    valueText = strRaw,
                                    active = rawEnabled,
                                    enabled = cameraReady,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        rawEnabled = !rawEnabled
                                        holder.rawCaptureEnabled = rawEnabled
                                        showStatus(if (rawEnabled) strRawOn else strRawOff)
                                        cameraHandler.post { closeCameraInternal(releaseReader = true) }
                                        surfaceGeneration += 1
                                    }
                                ) { tint ->
                                    Text(
                                        text = "DNG",
                                        color = tint,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        add {
                            LiquidGlassQuickTile(
                                label = strP0Label,
                                active = processZeroEnabled,
                                enabled = cameraReady,
                                modifier = Modifier.weight(1f),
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
                            ) { tint ->
                                Text(
                                    text = "P0",
                                    color = tint,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    // Zamanlayıcı (tüm modlarda)
                    add {
                        LiquidGlassQuickTile(
                            label = strTimerLabel,
                            valueText = if (timerSeconds > 0) "${timerSeconds}s" else null,
                            active = timerSeconds > 0,
                            modifier = Modifier.weight(1f),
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
                            TimerIcon(tint = tint, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Izgara (tüm modlarda)
                    add {
                        LiquidGlassQuickTile(
                            label = strGridLabel,
                            valueText = if (gridGuideMode != GridGuideMode.OFF) gridGuideMode.badgeLabel else null,
                            active = gridGuideMode != GridGuideMode.OFF,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val next = gridGuideMode.next()
                                gridGuideMode = next
                                sharedPrefs.edit { putString("grid_guide_mode", next.prefKey) }
                                showStatus("${resources.getString(R.string.settings_grid)}: ${next.badgeLabel}")
                            }
                        ) { tint ->
                            GridIcon(tint = tint, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Canlı RGB Histogram (tüm modlarda)
                    add {
                        LiquidGlassQuickTile(
                            label = strHistLabel,
                            active = showCameraHistogram,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showCameraHistogram = !showCameraHistogram
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        ) { tint ->
                            Canvas(modifier = Modifier.size(15.dp)) {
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
                    }

                    // Renk Değiştir İnteraktif Demo
                    if (experienceMode == ExperienceMode.COLOR_SWAP) {
                        add {
                            LiquidGlassQuickTile(
                                label = strShowcaseLabel,
                                active = showColorSwapShowcase,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showQuickToolsDrawer = false
                                    showColorSwapShowcase = true
                                }
                            ) { tint ->
                                SparkleAutoIcon(tint = tint, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Filtreler & Ön Ayarlar (Pro & Color Swap)
                    if (experienceMode != ExperienceMode.AESTHETIC) {
                        add {
                            LiquidGlassQuickTile(
                                label = strPresetsLabel,
                                active = showPresetsListDialog,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showQuickToolsDrawer = false
                                    showPresetsListDialog = true
                                }
                            ) { tint ->
                                PresetStarIcon(tint = tint, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Tüm Ayarları Sıfırla (aktif değişiklik varsa)
                    if (!isAutoMode || hasAnyManualChange || (experienceMode == ExperienceMode.COLOR_SWAP && targetedColorConfig.isActive)) {
                        add {
                            LiquidGlassQuickTile(
                                label = strResetShortLabel,
                                active = hasAnyManualChange,
                                destructive = true,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showQuickToolsDrawer = false
                                    showResetAllDialog = true
                                }
                            ) { tint ->
                                ResetIcon(tint = tint, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassPanel(
                            cornerRadius = 22.dp,
                            tintColor = Color(0xFF0A0D15),
                            tintAlpha = 0.34f,
                            elevated = true,
                            blurRadius = 5.dp,
                            refractStrength = 14.dp
                        )
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickTiles.chunked(3).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowTiles.forEach { tile -> tile() }
                            repeat(3 - rowTiles.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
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
                                        tintColor = Color(0xFF0A0D14),
                                        tintAlpha = 0.30f,
                                        elevated = true,
                                        blurRadius = 4.dp,
                                        refractStrength = 12.dp
                                    )
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusTelemetryChip(
                                    text = "${displayKelvin.toInt()}K",
                                    accentColor = if (isWbModified) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
                                    enabled = cameraReady,
                                    onClick = {
                                        activeWbSubSlider = WbSubSlider.KELVIN
                                        openProControl(ControlTab.BD)
                                    }
                                )
                                if (!isAutoMode) {
                                    Text(
                                        text = "·",
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 10.sp
                                    )
                                    StatusTelemetryChip(
                                        text = "$strTintShort ${formatSigned(displayTint)}",
                                        accentColor = if (isWbModified && abs(tintValue - liveAutoTint) > 3f) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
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
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 10.sp
                                    )
                                    StatusTelemetryChip(
                                        text = "ISO $manualIso · ${formatShutterSpeed(manualShutterNs)}",
                                        accentColor = LightroomTokens.AccentBlue,
                                        enabled = cameraReady,
                                        onClick = {
                                            openProControl(ControlTab.POZ)
                                        }
                                    )
                                } else if (aeRange.upper > aeRange.lower) {
                                    Text(
                                        text = "·",
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 10.sp
                                    )
                                    val evFormatted = formatSignedDecimal(evDisplayVal, appLocale)
                                    StatusTelemetryChip(
                                        text = "$strEvShort $evFormatted",
                                        accentColor = if (isEvModified) LightroomTokens.AccentBlue else LightroomTokens.TextPrimary,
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
                            LiquidGlassIconButton(
                                onClick = { showCameraHistogram = false },
                                size = 24.dp
                            ) {
                                LrCloseXIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(10.dp))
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
                LiquidGlassBannerPill(
                    accentColor = LiquidGlassTokens.DestructiveRuby,
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .alpha(if (isFinalizingVideo) 0.5f else dotAlpha)
                                .clip(CircleShape)
                                .background(LiquidGlassTokens.DestructiveRuby)
                        )
                    }
                ) {
                    Text(
                        text = if (isFinalizingVideo) stringResource(R.string.editor_saving) else recClock,
                        color = LiquidGlassTokens.TextPrimary,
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
                    val toolAccent = if (isColorPipetteActive) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.IndicatorWarm
                    LiquidGlassBannerPill(
                        accentColor = toolAccent,
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(toolAccent)
                            )
                        },
                        trailingContent = {
                            LiquidGlassPillButton(
                                onClick = {
                                    isPickerActive = false
                                    isColorPipetteActive = false
                                },
                                selected = true,
                                minHeight = 26.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = strCancelPick,
                                    color = LiquidGlassTokens.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    ) {
                        Text(
                            text = prompt,
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                    LiquidGlassBannerPill(
                        accentColor = if (isComparingAuto) LiquidGlassTokens.AccentCrystal else null
                    ) {
                        Text(
                            text = msg,
                            color = LiquidGlassTokens.TextPrimary,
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

        // Color Swap moduna her gelindiğinde dokunmaya teşvik eden gösterge
        val showColorSwapTapPrompt = cameraReady &&
            !isStudioMode &&
            !showExperienceWelcome &&
            !showColorSwapShowcase &&
            experienceMode == ExperienceMode.COLOR_SWAP &&
            (!targetedColorConfig.isActive || colorSwapEntryPromptPending) &&
            !showBottomToolsDeck &&
            !isColorPipetteActive &&
            !isRecordingVideo &&
            !isFinalizingVideo &&
            !liveFocusLoupeVisible &&
            !splitWipeActive &&
            !isComparingAuto &&
            !isPickerActive &&
            !isExposureBoxPicking &&
            !showSettingsDialog &&
            !showPresetsListDialog &&
            !showLanguageDialog &&
            !showResolutionDialog &&
            !showSaveDialog &&
            !showResetAllDialog &&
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
                    .size(96.dp)
                    .liquidGlassPanel(
                        cornerRadius = 48.dp,
                        tintColor = Color(0xFF0E131D),
                        tintAlpha = 0.72f,
                        elevated = true
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$timerCountdown",
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Deklanşör çekim flaş efekti
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = shutterFlashAlpha.value
                    if (a > 0.01f) {
                        drawRect(Color.White.copy(alpha = a))
                    }
                }
        )

        // Kamera izni reddedildiğinde siyah ekran yerine açıklayıcı Liquid Glass kart göster
        if (!hasCameraPermission && !showExperienceWelcome && !showColorSwapShowcase) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LiquidGlassTokens.ObsidianVoid.copy(alpha = 0.88f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .liquidGlassPanel(
                            cornerRadius = 26.dp,
                            tintColor = Color(0xFF10141E),
                            tintAlpha = 0.90f,
                            elevated = true
                        )
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.permission_camera_title),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.permission_camera_body),
                        color = LiquidGlassTokens.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                    LiquidGlassPillButton(
                        onClick = onRequestCameraPermission,
                        selected = true,
                        minHeight = 46.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.permission_camera_grant),
                            color = LiquidGlassTokens.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    LiquidGlassPillButton(
                        onClick = onOpenAppSettings,
                        minHeight = 44.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.permission_open_settings),
                            color = LiquidGlassTokens.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                    LiquidGlassPillButton(
                        onClick = { isStudioMode = true },
                        style = LiquidButtonStyle.SUBTLE,
                        minHeight = 40.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.permission_use_studio),
                            color = LiquidGlassTokens.AccentCrystal,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
        }

        // YÜZEN ALT KATMAN: Panel kapalıyken 0.6x/1x/2x + araç damlaları 4:3 çerçevenin alt kenarına ASLA binmez!
        // Uzun ekranlarda 4:3 altındaki Ambient Bleed alanında ortalanır; dar ekranlarda çerçevenin içine 10dp oturur.
        val idleBottomPad = if (!isExpandedLandscape && activeDeckKind == CameraDeckKind.NONE) {
            if (bottomStageSpace >= 50.dp) {
                ((bottomStageSpace - LiquidGlassSizes.FloatingControlSize) / 2f).coerceAtLeast(6.dp)
            } else {
                10.dp
            }
        } else {
            6.dp
        }
        Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = idleBottomPad),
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
                                        tintColor = Color(0xFF0A0D14),
                                        tintAlpha = if (isComparingAuto) 0.62f else 0.30f,
                                        shape = CircleShape
                                    )
                                    .pointerInput(cameraReady, isAutoMode) {
                                        detectTapGestures(
                                            onPress = {
                                                isComparingAuto = true
                                                if (!isAutoMode) updatePreviewSettings()
                                                try {
                                                    tryAwaitRelease()
                                                } finally {
                                                    isComparingAuto = false
                                                    if (!isAutoMode) updatePreviewSettings()
                                                }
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
                                        tintColor = Color(0xFF0A0D14),
                                        tintAlpha = if (splitWipeActive) 0.62f else 0.30f,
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
                                        color = Color.White.copy(alpha = 0.86f),
                                        topLeft = Offset(1f, 1f),
                                        size = androidx.compose.ui.geometry.Size((w - 2f) * 0.5f, h - 2f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Orta slot: iPhone iOS 26 Liquid Glass mercek seçici (0.6x · 1x · 2x) — yüksek gündüz kontrastlı
                if (availableZoomOptions.size > 1) {
                    Row(
                        modifier = Modifier
                            .height(LiquidGlassSizes.FloatingControlSize)
                            .liquidGlassPanel(
                                cornerRadius = 50.dp,
                                tintColor = Color(0xFF0A0D14),
                                tintAlpha = 0.28f,
                                elevated = true,
                                blurRadius = 4.dp,
                                refractStrength = 12.dp
                            )
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        availableZoomOptions.forEach { z ->
                            val isSelected = abs(zoomRatio - z) < 0.08f
                            val zLabel = if (z < 0.99f) String.format(appLocale, "%.1fx", z) else "${z.toInt()}x"
                            val zoomInteraction = rememberLiquidInteractionSource()
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .liquidGlassButton(
                                        cornerRadius = 16.dp,
                                        selected = isSelected,
                                        accentColor = LiquidGlassTokens.AccentCrystal,
                                        tintColor = Color(0xFF101622),
                                        tintAlpha = if (isSelected) 0.58f else 0f,
                                        visibility = if (isSelected) 1f else 0f,
                                        interactionSource = zoomInteraction,
                                        shape = CircleShape
                                    )
                                    .clickable(
                                        interactionSource = zoomInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) {
                                        zoomRatio = z
                                        updatePreviewSettings()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = zLabel,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.88f),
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
                                    tintColor = Color(0xFF0A0D14),
                                    tintAlpha = if (showPresetsListDialog) 0.62f else 0.30f,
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
                                    tintColor = Color(0xFF0A0D14),
                                    tintAlpha = 0.30f,
                                    elevated = true,
                                    blurRadius = 4.dp,
                                    refractStrength = 12.dp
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
                                    tintColor = Color(0xFF0A0D14),
                                    tintAlpha = if (showBottomToolsDeck) 0.62f else 0.30f,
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
                                        if (experienceMode == ExperienceMode.COLOR_SWAP && !targetedColorConfig.isActive) {
                                            colorSwapEntryPromptPending = true
                                        }
                                    } else {
                                        if (experienceMode == ExperienceMode.PRO && isAutoMode) {
                                            kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
                                            tintValue = liveAutoTint.coerceIn(-100f, 100f)
                                            isAutoMode = false
                                            updatePreviewSettings()
                                        }
                                        if (experienceMode == ExperienceMode.COLOR_SWAP) {
                                            colorSwapEntryPromptPending = false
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
                        tintAlpha = 0.24f,
                        visibility = deckBgAlpha,
                        elevated = true,
                        blurRadius = 3.5.dp,
                        refractStrength = 14.dp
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

                LiquidGlassInlineSlider(
                    value = manualFocusSlider,
                    onValueChange = { next ->
                        manualFocusSlider = next.coerceIn(0f, 1f)
                        if (!manualFocusActive) {
                            manualFocusActive = true
                        }
                        updatePreviewSettings()
                    },
                    onDragStateChange = { dragging ->
                        isAnySliderDragging = dragging
                    },
                    enabled = cameraReady,
                    valueRange = 0f..1f,
                    notifyScrubController = false,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = "∞",
                    color = LiquidGlassTokens.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alpha(ghostChromeAlpha)
                )

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp)
                        .alpha(ghostChromeAlpha)
                        .liquidGlassWell(
                            cornerRadius = 50.dp,
                            visibility = deckBgAlpha.coerceAtLeast(0.45f),
                            focused = manualFocusActive
                        )
                        .clickable(enabled = cameraReady && manualFocusActive) {
                            manualFocusActive = false
                            updatePreviewSettings()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = focusBadge,
                        color = if (manualFocusActive) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
            }
        }

        CameraActiveToolsDeck(strings = strings, deckBgAlpha = deckBgAlpha, ghostChromeAlpha = ghostChromeAlpha)
        }
        }
    }
}
