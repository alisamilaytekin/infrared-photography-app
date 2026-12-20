@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.hardware.camera2.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
internal fun CameraSessionState.CameraActiveToolsDeck(
    strings: CameraUiStrings,
    deckBgAlpha: Float,
    ghostChromeAlpha: Float
) {
    val haptic = LocalHapticFeedback.current
    with(strings) {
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
                            colorSwapEntryPromptPending = false
                            isColorPipetteActive = false
                            isDeckCollapsed = false
                            showStatus(resources.getString(R.string.status_color_picked, resources.getString(src.labelRes)))
                        },
                        onUpdateTargetedColor = { updated ->
                            targetedColorConfig = updated
                            if (!updated.isActive && experienceMode == ExperienceMode.COLOR_SWAP) {
                                showBottomToolsDeck = false
                                colorSwapEntryPromptPending = true
                            }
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
                                tintAlpha = 0.24f,
                                visibility = deckBgAlpha,
                                elevated = true,
                                blurRadius = 3.5.dp,
                                refractStrength = 14.dp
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
                        val effectiveAesTab = if (aestheticSubSlider == AestheticSubSlider.STRENGTH && !hasActiveFilter && hasAeRange) {
                            AestheticSubSlider.BRIGHTNESS
                        } else {
                            aestheticSubSlider
                        }
                        val showAesTabBar = aesOptions.size > 1
                        if (showAesTabBar) {
                            LightroomUnderlineTabBar(
                                items = aesOptions.map { (k, lbl) ->
                                    val tabMod = when (k) {
                                        AestheticSubSlider.STRENGTH -> aestheticFilterStrength < 0.98f
                                        AestheticSubSlider.BRIGHTNESS -> exposureEvIndex != 0
                                        AestheticSubSlider.FILM_FX -> activeLookGrade.hasFilmFx || activeLut != null
                                    }
                                    Triple(k, lbl.removeSuffix(" •"), tabMod)
                                },
                                selected = effectiveAesTab,
                                enabled = cameraReady,
                                onSelect = { picked ->
                                    if (picked == effectiveAesTab) {
                                        // Re-tapping an active modified tab resets it cleanly without needing a duplicate header row
                                        when (picked) {
                                            AestheticSubSlider.STRENGTH -> if (hasActiveFilter && aestheticFilterStrength < 0.98f) {
                                                applyAestheticPreset(selectedAestheticPreset, 1.0f)
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            AestheticSubSlider.BRIGHTNESS -> if (exposureEvIndex != 0) {
                                                exposureEvIndex = 0
                                                updatePreviewSettings()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            AestheticSubSlider.FILM_FX -> {}
                                        }
                                    } else {
                                        aestheticSubSlider = picked
                                    }
                                }
                            )
                        }
                        when (effectiveAesTab) {
                            AestheticSubSlider.FILM_FX -> {
                                FilmFxAndLutDeckSection(
                                    lookGrade = activeLookGrade,
                                    onUpdateLookGrade = { activeLookGrade = it },
                                    savedLuts = savedLuts,
                                    activeLut = activeLut,
                                    lutIntensity = lutIntensity,
                                    onSelectLut = { activeLut = it },
                                    onLutIntensityChange = { lutIntensity = it },
                                    onImportCubeClick = { onLaunchCubePicker() },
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
                                        showHeader = !showAesTabBar,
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
                                        showHeader = !showAesTabBar,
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
                                        showHeader = !showAesTabBar,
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
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                val fadePx = 44.dp.toPx().coerceAtMost(size.width * 0.34f)
                                if (fadePx > 1f) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colorStops = arrayOf(
                                                0f to Color.Black,
                                                ((size.width - fadePx) / size.width).coerceIn(0f, 1f) to Color.Black,
                                                1f to Color.Transparent
                                            ),
                                            startX = 0f,
                                            endX = size.width
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                            },
                        contentPadding = PaddingValues(end = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(AESTHETIC_PRESETS, key = { "aes_${it.name}" }) { preset ->
                            val isSel = selectedAestheticPreset.name == preset.name
                            val accent = Color(preset.accentHex)
                            val chipInteraction = rememberLiquidInteractionSource()
                            val chipMod = if (isSel) {
                                Modifier
                                    .height(32.dp)
                                    .liquidGlassButton(
                                        cornerRadius = 50.dp,
                                        selected = true,
                                        accentColor = LiquidGlassTokens.AccentCrystal,
                                        tintColor = Color(0xFF141B28),
                                        tintAlpha = 0.44f,
                                        interactionSource = chipInteraction
                                    )
                            } else {
                                Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            }
                            Row(
                                modifier = chipMod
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
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.5.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = preset.name,
                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.88f),
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    val aesChevRot by animateFloatAsState(
                        targetValue = if (isDeckCollapsed) 180f else 0f,
                        animationSpec = SpectraMotion.smoothUiSpring(),
                        label = "aesChevRot"
                    )
                    val aesToggleInteraction = rememberLiquidInteractionSource()
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = false,
                                tintColor = Color(0xFF141B28),
                                tintAlpha = 0.22f,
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
                            modifier = Modifier
                                .size(13.dp)
                                .graphicsLayer { rotationZ = aesChevRot }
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
                                tintAlpha = 0.24f,
                                visibility = deckBgAlpha,
                                elevated = true,
                                blurRadius = 3.5.dp,
                                refractStrength = 14.dp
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
                            val routeInColorBands = route.depth == 2 && route.tab == ControlTab.RENK && route.colorMode == ColorPanelMode.BANTLAR
                            val activeSubMenuTitle = when (route.tab) {
                                ControlTab.BD -> strWbShort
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
                                if (!routeInColorChooser && !routeInColorBands) {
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
                                                .height(24.dp)
                                                .liquidGlassButton(
                                                    cornerRadius = 50.dp,
                                                    selected = false,
                                                    tintColor = Color(0xFF141B28),
                                                    tintAlpha = 0.28f,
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
                                            LrBackIcon(tint = LightroomTokens.TextPrimary, modifier = Modifier.size(12.dp))
                                            Text(
                                                text = activeSubMenuTitle,
                                                color = LightroomTokens.TextPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                        val showTabReset = when (route.tab) {
                                            ControlTab.BD -> isWbModified
                                            ControlTab.POZ -> isEvModified
                                            ControlTab.OLCUM -> isMeteringModified
                                            else -> false
                                        }
                                        if (showTabReset) {
                                            LiquidGlassPillButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    when (route.tab) {
                                                        ControlTab.BD -> {
                                                            kelvinValue = liveAutoKelvin.coerceIn(KELVIN_MIN, KELVIN_MAX)
                                                            tintValue = liveAutoTint.coerceIn(-100f, 100f)
                                                            updatePreviewSettings()
                                                        }
                                                        ControlTab.POZ -> {
                                                            exposureEvIndex = 0
                                                            aeLockEnabled = false
                                                            manualExposureActive = false
                                                            exposureSubMode = ExposureControlSubMode.AUTO_EV
                                                            updatePreviewSettings()
                                                        }
                                                        ControlTab.OLCUM -> {
                                                            isCustomMeteringSelected = false
                                                            exposureBoxNorm = Offset(0.5f, 0.5f)
                                                            exposureBoxSizeNorm = MeteringBoxSize.ORTA.norm
                                                            meteringMode = ExposureMeteringMode.FULL_SCREEN
                                                            updatePreviewSettings()
                                                        }
                                                        else -> {}
                                                    }
                                                },
                                                enabled = cameraReady,
                                                minHeight = 24.dp,
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.action_reset),
                                                    color = LiquidGlassTokens.AccentCrystal,
                                                    fontSize = 10.sp,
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
                                    colors = listOf(Color(0xFFFF6B2B), Color(0xFFFFF4E6), Color(0xFF38BDF8))
                                ),
                                enabled = cameraReady,
                                isModified = abs(kelvinValue - liveAutoKelvin) > 120f,
                                snapTolerance = 140f,
                                accentColor = LiquidGlassTokens.AccentCrystal,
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
                                    colors = listOf(Color(0xFF22C55E), Color(0xFFE2E8F0), Color(0xFFE84393))
                                ),
                                enabled = cameraReady,
                                isModified = abs(tintValue - liveAutoTint) > 3f,
                                snapTolerance = 4f,
                                accentColor = LiquidGlassTokens.AccentCrystal,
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
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    enabled = cameraReady,
                                    modifier = Modifier.weight(1f),
                                    leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                                    onClick = { runAutoCalibrate() }
                                )
                                ActionPillButton(
                                    label = if (isPickerActive) stringResource(R.string.action_spot_wb_active) else stringResource(R.string.action_spot_wb),
                                    selected = isPickerActive,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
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
                                            colors = listOf(Color(0xFF334155), Color(0xFFCBD5E1), Color(0xFFFFFFFF))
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
                                    accentColor = LiquidGlassTokens.AccentCrystal,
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
                                    accentColor = LiquidGlassTokens.AccentCrystal,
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
                                    accentColor = LiquidGlassTokens.DestructiveRuby,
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
                                                        tintAlpha = 0.28f,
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
                                                    .padding(horizontal = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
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
                                                                .size(4.5.dp)
                                                                .clip(CircleShape)
                                                                .background(LightroomTokens.ModifiedDot)
                                                        )
                                                    }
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
                                        onSelect = { picked ->
                                            if (picked == activeColorSubSlider) {
                                                if (picked == ColorSubSlider.DOYGUNLUK && abs(saturationValue - DEFAULT_SATURATION) > 0.02f) {
                                                    saturationValue = DEFAULT_SATURATION
                                                    updatePreviewSettings()
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                } else if (picked == ColorSubSlider.KONTRAST && abs(contrastValue - DEFAULT_CONTRAST) > 0.02f) {
                                                    contrastValue = DEFAULT_CONTRAST
                                                    updatePreviewSettings()
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                            } else {
                                                activeColorSubSlider = picked
                                            }
                                        }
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
                                            showHeader = false,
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
                                            showHeader = false,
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
                                            accentColor = LiquidGlassTokens.AccentCrystal,
                                            enabled = cameraReady,
                                            modifier = Modifier.weight(1f),
                                            leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                            onClick = { runAutoContrast() }
                                        )
                                        ActionPillButton(
                                            label = stringResource(R.string.action_channel_swap),
                                            selected = channelSwapEnabled,
                                            accentColor = LiquidGlassTokens.AccentCrystal,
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
                                            accentColor = LiquidGlassTokens.AccentCrystal,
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
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.weight(1f, fill = false)
                                        ) {
                                            val bandsBackInteraction = rememberLiquidInteractionSource()
                                            Box(
                                                modifier = Modifier
                                                    .height(24.dp)
                                                    .liquidGlassButton(
                                                        cornerRadius = 50.dp,
                                                        selected = false,
                                                        tintColor = Color(0xFF141B28),
                                                        tintAlpha = 0.28f,
                                                        interactionSource = bandsBackInteraction
                                                    )
                                                    .clickable(
                                                        interactionSource = bandsBackInteraction,
                                                        indication = null
                                                    ) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        isColorSubPanelOpen = false
                                                        isColorPipetteActive = false
                                                    }
                                                    .padding(horizontal = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LrBackIcon(tint = LightroomTokens.TextPrimary, modifier = Modifier.size(12.dp))
                                            }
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
                                                        color = LiquidGlassTokens.TextSecondary,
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
                                                        color = LiquidGlassTokens.TextSecondary,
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
                                                color = LiquidGlassTokens.TextPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            LiquidGlassPillButton(
                                                onClick = {
                                                    isMultiBandMode = !isMultiBandMode
                                                    if (!isMultiBandMode) {
                                                        selectedColorBands = setOf(primaryBand)
                                                    }
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                },
                                                enabled = cameraReady,
                                                selected = isMultiBandMode,
                                                minHeight = 26.dp,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.action_multi_select),
                                                    color = if (isMultiBandMode) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextSecondary,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (isMultiBandMode) FontWeight.Bold else FontWeight.SemiBold
                                                )
                                            }
                                            if (isMultiBandMode) {
                                                val allSelected = activeBands.size == ColorBand.entries.size
                                                LiquidGlassPillButton(
                                                    onClick = {
                                                        selectedColorBands = if (allSelected) {
                                                            setOf(primaryBand)
                                                        } else {
                                                            ColorBand.entries.toSet()
                                                        }
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    },
                                                    enabled = cameraReady,
                                                    selected = allSelected,
                                                    minHeight = 26.dp,
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.action_select_all_bands),
                                                        color = if (allSelected) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            if (selectedModified) {
                                                LiquidGlassPillButton(
                                                    onClick = {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) { BandHslAdjustment() }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    enabled = cameraReady,
                                                    minHeight = 26.dp,
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.action_reset_band),
                                                        color = LiquidGlassTokens.AccentCrystal,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            } else if (colorBandsConfig.hasAnyModification) {
                                                LiquidGlassPillButton(
                                                    onClick = {
                                                        colorBandsConfig = ColorBandsConfig()
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    enabled = cameraReady,
                                                    destructive = true,
                                                    minHeight = 26.dp,
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.action_reset_all_bands),
                                                        color = Color(0xFFFFD8DB),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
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
                                        onSelect = { picked ->
                                            if (picked == activeBandSubSlider) {
                                                when (picked) {
                                                    PointColorSubSlider.TON -> if (orderedSelected.any { abs(colorBandsConfig.get(it).deltaHue) > 0.5f }) {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) { it.copy(deltaHue = 0f) }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                    PointColorSubSlider.DOYGUNLUK -> if (orderedSelected.any { abs(colorBandsConfig.get(it).deltaSat) > 0.02f }) {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) { it.copy(deltaSat = 0f) }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                    PointColorSubSlider.PARLAKLIK -> if (orderedSelected.any { abs(colorBandsConfig.get(it).deltaLum) > 0.02f }) {
                                                        colorBandsConfig = colorBandsConfig.updateAll(activeBands) { it.copy(deltaLum = 0f) }
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                }
                                            } else {
                                                activeBandSubSlider = picked
                                            }
                                        }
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
                                                showHeader = false,
                                                gradient = Brush.horizontalGradient(bandSpectrum),
                                                onDraggingChange = { isAnySliderDragging = it },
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
                                            showHeader = false,
                                            gradient = Brush.horizontalGradient(satGradColors),
                                            onDraggingChange = { isAnySliderDragging = it },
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
                                            showHeader = false,
                                            gradient = Brush.horizontalGradient(lumGradColors),
                                            onDraggingChange = { isAnySliderDragging = it },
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
                                        accentColor = LiquidGlassTokens.AccentCrystal,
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
                                        onImportCubeClick = { onLaunchCubePicker() },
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
                                    isCustomMeteringSelected = (mode == ExposureMeteringMode.BOX_SPOT)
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
                                            isCustomMeteringSelected = true
                                            updatePreviewSettings()
                                            measureAndApplyExposureMetering(applyEvAdjust = false)
                                        }
                                    )
                                    ActionPillButton(
                                        label = stringResource(R.string.action_center_box),
                                        selected = false,
                                        accentColor = LiquidGlassTokens.AccentCrystal,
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
                                    color = Color.White.copy(alpha = 0.84f),
                                    fontSize = 11.sp
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.metering_full_hint),
                                    color = Color.White.copy(alpha = 0.84f),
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
                            Triple(ControlTab.BD, strWbShort, isWbModified),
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
