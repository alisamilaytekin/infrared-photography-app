package com.alisamilaytekin.spectras

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class StudioPrimaryMode {
    NONE,
    PRESETS,
    EDIT,
    COLOR_SWAP
}

internal enum class StudioEditTool {
    LIGHT,
    COLOR,
    EFFECTS,
    DETAIL
}

internal enum class StudioFocusedSubSheet {
    NONE,
    COLOR_MIX,
    GRADING,
    CURVE
}

private enum class StudioGradeWheelZone {
    SHADOWS,
    MIDTONES,
    HIGHLIGHTS
}

private enum class StudioSheetRoute(val depth: Int) {
    NONE(0),
    PRESETS(1),
    EDIT(1),
    COLOR_SWAP(2),
    COLOR_MIX(2),
    CURVE(2),
    GRADING(2)
}

/**
 * Authentic Adobe Lightroom Android Liquid Glass bottom editing sheet for Photo & Video Studio.
 * Placed directly BELOW the photo canvas inside a vertical Column so menus NEVER cover the image,
 * with unified directional panel animations and 100% transparent slider scrub mode.
 */
@Composable
internal fun LightroomStudioBottomSheet(
    editConfig: PhotoEditConfig,
    isVideoMedia: Boolean,
    cropModified: Boolean,
    allLooks: List<CameraPreset>,
    savedLuts: List<CubeLutData>,
    activeLut: CubeLutData?,
    lutIntensity: Float,
    liveHistogram: ProHistogramData,
    previewHistogram: Array<FloatArray>?,
    appLocale: Locale,
    primaryMode: StudioPrimaryMode,
    activeEditTool: StudioEditTool,
    focusedSubSheet: StudioFocusedSubSheet,
    selectedColorBands: Set<ColorBand>,
    isMultiBandMode: Boolean,
    activeStudioSlotIndex: Int,
    studioPipetteMode: SmartPipetteMode,
    isPipetteActive: Boolean,
    isSpotWbActive: Boolean,
    isMaskPreviewActive: Boolean,
    isStudioColorSwapProEnabled: Boolean,
    ghostChromeAlpha: Float,
    onPrimaryModeChange: (StudioPrimaryMode) -> Unit,
    onEditToolChange: (StudioEditTool) -> Unit,
    onFocusedSubSheetChange: (StudioFocusedSubSheet) -> Unit,
    onOpenCrop: () -> Unit,
    onRunAutoEnhance: () -> Unit,
    onRunAutoWb: () -> Unit,
    onToggleSpotWb: () -> Unit,
    onEditConfigChange: (PhotoEditConfig) -> Unit,
    onApplyPreset: (CameraPreset) -> Unit,
    onSavePresetClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onDeleteCustomPreset: (CameraPreset) -> Unit,
    onSelectLut: (CubeLutData?) -> Unit,
    onLutIntensityChange: (Float) -> Unit,
    onImportCubeClick: () -> Unit,
    onExportCubeClick: () -> Unit,
    onDeleteLut: (CubeLutData) -> Unit,
    onSelectedBandsChange: (Set<ColorBand>) -> Unit,
    onMultiBandModeChange: (Boolean) -> Unit,
    onProEnabledChange: (Boolean) -> Unit,
    onActivatePipette: () -> Unit,
    onQuickSelectSource: (QuickSourceColor) -> Unit,
    onSelectSlot: (Int) -> Unit,
    onSelectPipetteMode: (SmartPipetteMode) -> Unit,
    onMaskPreviewChange: (Boolean) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onStatusMessage: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") canUndo: Boolean = false,
    @Suppress("UNUSED_PARAMETER") canRedo: Boolean = false,
    @Suppress("UNUSED_PARAMETER") canReset: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onUndo: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onRedo: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onResetAll: () -> Unit = {},
    isSidePane: Boolean = false
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val strDone = stringResource(R.string.lr_action_done)
    val strEvShort = stringResource(R.string.label_ev_short)
    val strBadgeSwap = stringResource(R.string.badge_channel_swap)

    val isFullFocusedSheet = primaryMode == StudioPrimaryMode.COLOR_SWAP ||
        (primaryMode == StudioPrimaryMode.EDIT && focusedSubSheet != StudioFocusedSubSheet.NONE)

    val sheetRoute = when {
        primaryMode == StudioPrimaryMode.COLOR_SWAP -> StudioSheetRoute.COLOR_SWAP
        primaryMode == StudioPrimaryMode.EDIT && focusedSubSheet == StudioFocusedSubSheet.COLOR_MIX -> StudioSheetRoute.COLOR_MIX
        primaryMode == StudioPrimaryMode.EDIT && focusedSubSheet == StudioFocusedSubSheet.CURVE -> StudioSheetRoute.CURVE
        primaryMode == StudioPrimaryMode.EDIT && focusedSubSheet == StudioFocusedSubSheet.GRADING -> StudioSheetRoute.GRADING
        primaryMode == StudioPrimaryMode.PRESETS -> StudioSheetRoute.PRESETS
        primaryMode == StudioPrimaryMode.EDIT -> StudioSheetRoute.EDIT
        else -> StudioSheetRoute.NONE
    }

    val outerMod = if (isSidePane) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, bottom = 6.dp)
            .liquidGlassPanel(
                cornerRadius = 26.dp,
                tintColor = Color(0xFF0A0C10),
                tintAlpha = 0.24f,
                visibility = ghostChromeAlpha,
                elevated = true,
                blurRadius = 3.5.dp,
                refractStrength = 14.dp,
                shape = RoundedCornerShape(26.dp)
            )
            .animateContentSize(animationSpec = SpectraMotion.panelSizeSpring())
    }
    Column(modifier = outerMod) {
        Box(
            modifier = if (isSidePane) {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxWidth()
            }
        ) {
        AnimatedContent(
            targetState = sheetRoute,
            transitionSpec = {
                when {
                    initialState == StudioSheetRoute.NONE -> {
                        (slideInVertically(animationSpec = SpectraMotion.panelSlideSpring()) { it / 3 } +
                            fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                            fadeOut(tween(90))
                    }
                    targetState == StudioSheetRoute.NONE -> {
                        fadeIn(tween(90)) togetherWith
                            (slideOutVertically(animationSpec = SpectraMotion.fastEaseTween(150)) { it / 3 } +
                                fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                    }
                    targetState.depth > initialState.depth -> {
                        (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(185)) { it / 5 } +
                            fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                            (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(130)) { -it / 7 } +
                                fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                    }
                    targetState.depth < initialState.depth -> {
                        (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(185)) { -it / 5 } +
                            fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                            (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(130)) { it / 7 } +
                                fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                    }
                    else -> {
                        val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                        (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(175)) { dir * it / 6 } +
                            fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                            (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(130)) { -dir * it / 8 } +
                                fadeOut(tween(SpectraMotion.PanelFadeOutMs)))
                    }
                } using SizeTransform(clip = true) { _, _ -> SpectraMotion.panelSizeSpring() }
            },
            label = "lrStudioSheetRoute"
        ) { route ->
            when (route) {
                StudioSheetRoute.NONE -> {
                    Spacer(modifier = Modifier.height(0.dp))
                }

                StudioSheetRoute.COLOR_SWAP -> {
                    // FOCUSED POINT COLOR SWAP SHEET ([Renk Değiştir ... BİTTİ])
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LightroomSubSheetHeader(
                            title = stringResource(R.string.mode_color_swap_short),
                            doneLabel = strDone,
                            modifier = Modifier.alpha(ghostChromeAlpha),
                            onDone = {
                                onMaskPreviewChange(false)
                                onPrimaryModeChange(StudioPrimaryMode.NONE)
                            }
                        )

                        LightroomColorSwapWorkbench(
                            targetedColor = editConfig.targetedColor,
                            colorZones = editConfig.colorBands.colorZones,
                            hueBins = liveHistogram.hueBins,
                            activeSlotIndex = activeStudioSlotIndex,
                            smartPipetteMode = studioPipetteMode,
                            isPipetteActive = isPipetteActive,
                            isMaskPreviewActive = isMaskPreviewActive,
                            isProEnabled = isStudioColorSwapProEnabled,
                            onProEnabledChange = onProEnabledChange,
                            showSpatialMask = true,
                            allowProToggle = true,
                            showCollapseButton = false,
                            enabled = true,
                            ghostChromeAlpha = ghostChromeAlpha,
                            emptyPromptText = stringResource(R.string.pipette_empty_hint),
                            onActivatePipette = onActivatePipette,
                            onQuickSelectSource = onQuickSelectSource,
                            onUpdateTargetedColor = { updated ->
                                onEditConfigChange(editConfig.copy(targetedColor = updated))
                            },
                            onUpdateColorZones = { zones ->
                                onEditConfigChange(
                                    editConfig.copy(colorBands = editConfig.colorBands.copy(colorZones = zones))
                                )
                            },
                            onSelectSlot = onSelectSlot,
                            onSelectPipetteMode = onSelectPipetteMode,
                            onMaskPreviewChange = onMaskPreviewChange,
                            onDraggingChange = onDraggingChange,
                            onStatusMessage = onStatusMessage
                        )
                    }
                }

                StudioSheetRoute.COLOR_MIX -> {
                    // FOCUSED COLOR MIX SHEET (Matches Lightroom Android Color Mix screenshot!)
                    LightroomColorMixSubSheet(
                        editConfig = editConfig,
                        selectedColorBands = selectedColorBands,
                        isMultiBandMode = isMultiBandMode,
                        doneLabel = strDone,
                        ghostChromeAlpha = ghostChromeAlpha,
                        onSelectedBandsChange = onSelectedBandsChange,
                        onMultiBandModeChange = onMultiBandModeChange,
                        onEditConfigChange = onEditConfigChange,
                        onDraggingChange = onDraggingChange,
                        onDone = { onFocusedSubSheetChange(StudioFocusedSubSheet.NONE) }
                    )
                }

                StudioSheetRoute.CURVE -> {
                    // FOCUSED TONE CURVE SUB-SHEET
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LightroomSubSheetHeader(
                            title = stringResource(R.string.raw_sub_curve),
                            doneLabel = strDone,
                            modifier = Modifier.alpha(ghostChromeAlpha),
                            onDone = { onFocusedSubSheetChange(StudioFocusedSubSheet.NONE) }
                        )
                        PhotoshopToneCurvePad(
                            curve = editConfig.lookGrade.toneCurve,
                            histogramRgb = previewHistogram,
                            enabled = true,
                            ghostAlpha = ghostChromeAlpha,
                            onDraggingChange = onDraggingChange,
                            onCurveChange = { nextCurve ->
                                onEditConfigChange(
                                    editConfig.copy(lookGrade = editConfig.lookGrade.copy(toneCurve = nextCurve))
                                )
                            }
                        )
                    }
                }

                StudioSheetRoute.GRADING -> {
                    // FOCUSED 3-WAY COLOR GRADING SUB-SHEET
                    LightroomColorGradingSubSheet(
                        lookGrade = editConfig.lookGrade,
                        doneLabel = strDone,
                        ghostChromeAlpha = ghostChromeAlpha,
                        onUpdateLookGrade = { lg -> onEditConfigChange(editConfig.copy(lookGrade = lg)) },
                        onDraggingChange = onDraggingChange,
                        onDone = { onFocusedSubSheetChange(StudioFocusedSubSheet.NONE) }
                    )
                }

                StudioSheetRoute.PRESETS -> {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                val fadePx = 38.dp.toPx().coerceAtMost(size.width * 0.25f)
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
                        contentPadding = PaddingValues(start = 12.dp, end = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "lr_save_preset") {
                            LightroomActionButton(
                                label = stringResource(R.string.dialog_presets_new),
                                selected = false,
                                onClick = onSavePresetClick
                            )
                        }
                        item(key = "lr_scan_qr") {
                            LightroomActionButton(
                                label = "QR",
                                selected = false,
                                onClick = onScanQrClick
                            )
                        }
                        items(allLooks, key = { "lr_look_${it.isBuiltIn}_${it.name}" }) { preset ->
                            val isSel = abs(editConfig.kelvin - preset.kelvin) < 5f &&
                                abs(editConfig.tint - preset.tint) < 1f &&
                                editConfig.channelSwap == preset.channelSwap &&
                                editConfig.colorBands == preset.colorBands
                            val dotC = Color(preset.accentHex)
                            val presetInteraction = rememberLiquidInteractionSource()
                            val chipMod = if (isSel) {
                                Modifier
                                    .height(32.dp)
                                    .liquidGlassButton(
                                        cornerRadius = 50.dp,
                                        selected = true,
                                        accentColor = LiquidGlassTokens.AccentCrystal,
                                        tintColor = Color(0xFF141B28),
                                        tintAlpha = 0.44f,
                                        interactionSource = presetInteraction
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
                                        interactionSource = presetInteraction,
                                        indication = null
                                    ) { onApplyPreset(preset) }
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.5.dp)
                                        .clip(CircleShape)
                                        .background(dotC)
                                )
                                Text(
                                    text = preset.name,
                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.88f),
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                                if (preset.channelSwap) {
                                    Text(
                                        text = strBadgeSwap,
                                        color = if (isSel) Color.White.copy(alpha = 0.85f) else LightroomTokens.TextSecondary,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (!preset.isBuiltIn) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteCustomPreset(preset) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LrCloseXIcon(tint = LightroomTokens.TextSecondary, modifier = Modifier.size(10.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                StudioSheetRoute.EDIT -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Active Edit Tool Sliders Area (directional slide + spring resize!)
                        AnimatedContent(
                            targetState = activeEditTool,
                            transitionSpec = {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(175)) { dir * it / 6 } +
                                    fadeIn(tween(SpectraMotion.PanelFadeInMs))) togetherWith
                                    (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(125)) { -dir * it / 8 } +
                                        fadeOut(tween(SpectraMotion.PanelFadeOutMs))) using
                                    SizeTransform(clip = true) { _, _ -> SpectraMotion.panelSizeSpring() }
                            },
                            label = "lrStudioEditTool"
                        ) { tool ->
                            when (tool) {
                            StudioEditTool.LIGHT -> {
                                val lg = editConfig.lookGrade
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 228.dp)
                                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                        .drawWithContent {
                                            drawContent()
                                            val fadePx = 18.dp.toPx().coerceAtMost(size.height * 0.14f)
                                            if (fadePx > 1f) {
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        colorStops = arrayOf(
                                                            0f to Color.Black,
                                                            ((size.height - fadePx) / size.height).coerceIn(0f, 1f) to Color.Black,
                                                            1f to Color.Transparent
                                                        ),
                                                        startY = 0f,
                                                        endY = size.height
                                                    ),
                                                    blendMode = BlendMode.DstIn
                                                )
                                            }
                                        }
                                        .verticalScroll(rememberScrollState())
                                        .padding(start = 14.dp, end = 14.dp, top = 7.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        LightroomActionButton(
                                            label = stringResource(R.string.raw_sub_curve),
                                            selected = lg.toneCurve.isModified,
                                            onClick = { onFocusedSubSheetChange(StudioFocusedSubSheet.CURVE) }
                                        )
                                    }

                                    LightroomSlider(
                                        label = stringResource(R.string.slider_exposure),
                                        valueText = "${formatSignedDecimal(editConfig.exposureEv, appLocale)} $strEvShort",
                                        value = editConfig.exposureEv,
                                        defaultValue = 0f,
                                        valueRange = -2.0f..2.0f,
                                        isModified = abs(editConfig.exposureEv) > 0.03f,
                                        snapTolerance = 0.06f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(exposureEv = 0f)) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(exposureEv = it)) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_contrast),
                                        valueText = formatSigned((editConfig.contrast - 1f) * 100f),
                                        value = editConfig.contrast,
                                        defaultValue = 1.0f,
                                        valueRange = 0.50f..1.80f,
                                        isModified = abs(editConfig.contrast - 1f) > 0.01f,
                                        snapTolerance = 0.03f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(contrast = 1.0f)) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(contrast = it)) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_highlights),
                                        valueText = formatSigned(lg.highlights * 100f),
                                        value = lg.highlights,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.highlights) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(highlights = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(highlights = it))) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_shadows),
                                        valueText = formatSigned(lg.shadows * 100f),
                                        value = lg.shadows,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.shadows) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(shadows = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(shadows = it))) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_whites),
                                        valueText = formatSigned(lg.whites * 100f),
                                        value = lg.whites,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.whites) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(whites = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(whites = it))) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_blacks),
                                        valueText = formatSigned(lg.blacks * 100f),
                                        value = lg.blacks,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.blacks) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(blacks = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(blacks = it))) }
                                    )
                                }
                            }

                            StudioEditTool.COLOR -> {
                                // Matches Lightroom Android Color panel (230433) directly!
                                val lg = editConfig.lookGrade
                                val isBw = lg.monochromeMix > 0.5f
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 228.dp)
                                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                        .drawWithContent {
                                            drawContent()
                                            val fadePx = 18.dp.toPx().coerceAtMost(size.height * 0.14f)
                                            if (fadePx > 1f) {
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        colorStops = arrayOf(
                                                            0f to Color.Black,
                                                            ((size.height - fadePx) / size.height).coerceIn(0f, 1f) to Color.Black,
                                                            1f to Color.Transparent
                                                        ),
                                                        startY = 0f,
                                                        endY = size.height
                                                    ),
                                                    blendMode = BlendMode.DstIn
                                                )
                                            }
                                        }
                                        .verticalScroll(rememberScrollState())
                                        .padding(start = 14.dp, end = 14.dp, top = 7.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    // Top action row: [B&W] [Grading] [Color Mix]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LightroomActionButton(
                                            label = stringResource(R.string.color_table_desaturate),
                                            selected = isBw,
                                            modifier = Modifier.weight(0.85f),
                                            onClick = {
                                                onEditConfigChange(
                                                    editConfig.copy(
                                                        lookGrade = lg.copy(monochromeMix = if (isBw) 0f else 1f)
                                                    )
                                                )
                                            }
                                        )
                                        LightroomActionButton(
                                            label = stringResource(R.string.raw_sub_grade),
                                            selected = lg.hasSplitToning,
                                            modifier = Modifier.weight(1.1f),
                                            leadingIcon = { tint -> LrGradingCirclesIcon(tint = tint) },
                                            onClick = { onFocusedSubSheetChange(StudioFocusedSubSheet.GRADING) }
                                        )
                                        LightroomActionButton(
                                            label = stringResource(R.string.color_mode_bands),
                                            selected = editConfig.colorBands.hasBandModification,
                                            modifier = Modifier.weight(1.15f),
                                            leadingIcon = { _ -> LrColorMixRingIcon() },
                                            onClick = { onFocusedSubSheetChange(StudioFocusedSubSheet.COLOR_MIX) }
                                        )
                                    }

                                    // White balance inline row + Auto + Pipette
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.label_wb_short),
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            LiquidGlassPillButton(
                                                onClick = onRunAutoWb,
                                                minHeight = 30.dp,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.action_auto_short),
                                                    color = LiquidGlassTokens.TextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            LiquidGlassIconButton(
                                                onClick = onToggleSpotWb,
                                                size = 32.dp,
                                                selected = isSpotWbActive,
                                                contentDescription = stringResource(R.string.cd_spot_wb)
                                            ) {
                                                PipetteIcon(
                                                    tint = if (isSpotWbActive) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }

                                    LightroomSlider(
                                        label = stringResource(R.string.slider_kelvin),
                                        valueText = "${editConfig.kelvin.toInt()}K",
                                        value = editConfig.kelvin,
                                        defaultValue = 5500f,
                                        valueRange = 1500f..10000f,
                                        gradient = Brush.horizontalGradient(
                                            listOf(Color(0xFF3B82F6), Color(0xFF8E8E93), Color(0xFFEAB308))
                                        ),
                                        isModified = abs(editConfig.kelvin - 5500f) > 40f,
                                        snapTolerance = 120f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(kelvin = 5500f)) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(kelvin = it)) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_tint),
                                        valueText = formatSigned(editConfig.tint),
                                        value = editConfig.tint,
                                        defaultValue = 0f,
                                        valueRange = -100f..100f,
                                        gradient = Brush.horizontalGradient(
                                            listOf(Color(0xFF22C55E), Color(0xFF8E8E93), Color(0xFFD946EF))
                                        ),
                                        isModified = abs(editConfig.tint) > 1.5f,
                                        snapTolerance = 3.5f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(tint = 0f)) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(tint = it)) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_vibrance),
                                        valueText = formatSigned(lg.vibrance * 100f),
                                        value = lg.vibrance,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.vibrance) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(vibrance = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(vibrance = it))) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_saturation),
                                        valueText = formatSigned((editConfig.saturation - 1f) * 100f),
                                        value = editConfig.saturation,
                                        defaultValue = 1.0f,
                                        valueRange = 0f..2.0f,
                                        isModified = abs(editConfig.saturation - 1f) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(saturation = 1.0f)) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(saturation = it)) }
                                    )
                                }
                            }

                            StudioEditTool.EFFECTS -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    FilmFxAndLutDeckSection(
                                        lookGrade = editConfig.lookGrade,
                                        onUpdateLookGrade = { nextLook ->
                                            onEditConfigChange(editConfig.copy(lookGrade = nextLook))
                                        },
                                        savedLuts = savedLuts,
                                        activeLut = activeLut,
                                        lutIntensity = lutIntensity,
                                        onSelectLut = onSelectLut,
                                        onLutIntensityChange = onLutIntensityChange,
                                        onImportCubeClick = onImportCubeClick,
                                        onExportCubeClick = onExportCubeClick,
                                        onDeleteLut = onDeleteLut,
                                        enabled = true,
                                        ghostAlpha = ghostChromeAlpha,
                                        onDraggingChange = onDraggingChange
                                    )
                                }
                            }

                            StudioEditTool.DETAIL -> {
                                val lg = editConfig.lookGrade
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_sharpness),
                                        valueText = "${(lg.sharpness / 0.6f * 100f).roundToInt()}%",
                                        value = lg.sharpness,
                                        defaultValue = 0f,
                                        valueRange = 0f..0.6f,
                                        isModified = lg.sharpness > 0.01f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(sharpness = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(sharpness = it))) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_clarity),
                                        valueText = formatSigned(lg.clarity * 100f),
                                        value = lg.clarity,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.clarity) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(clarity = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(clarity = it))) }
                                    )
                                    LightroomSlider(
                                        label = stringResource(R.string.slider_dehaze),
                                        valueText = formatSigned(lg.dehaze * 100f),
                                        value = lg.dehaze,
                                        defaultValue = 0f,
                                        valueRange = -1f..1f,
                                        isModified = abs(lg.dehaze) > 0.02f,
                                        snapTolerance = 0.04f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(dehaze = 0f))) },
                                        onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(dehaze = it))) }
                                    )
                                }
                            }
                        }
                    }

                    // Hairline above Sub-Tool Icon Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(LightroomTokens.Hairline)
                    )

                    // LIGHTROOM SUB-TOOL ICON STRIP: Auto | Light · Color · Effects · Detail (Matches 230430!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(ghostChromeAlpha)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        LightroomBottomNavItem(
                            label = stringResource(R.string.action_auto_short),
                            selected = false,
                            modifier = Modifier.weight(1f),
                            icon = { tint -> LrAutoWandIcon(tint = tint) },
                            onClick = onRunAutoEnhance
                        )
                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(26.dp)
                                .background(LightroomTokens.Hairline)
                        )
                        LightroomBottomNavItem(
                            label = stringResource(R.string.raw_sub_light),
                            selected = activeEditTool == StudioEditTool.LIGHT,
                            hasIndicatorDot = editConfig.isExposureModified || editConfig.lookGrade.toneCurve.isModified,
                            modifier = Modifier.weight(1f),
                            icon = { tint -> LrLightSunIcon(tint = tint) },
                            onClick = { onEditToolChange(StudioEditTool.LIGHT) }
                        )
                        LightroomBottomNavItem(
                            label = stringResource(R.string.chip_color),
                            selected = activeEditTool == StudioEditTool.COLOR,
                            hasIndicatorDot = editConfig.isWbModified || editConfig.colorBands.hasBandModification || abs(editConfig.saturation - 1f) > 0.02f || editConfig.lookGrade.hasSplitToning,
                            modifier = Modifier.weight(1f),
                            icon = { tint -> LrColorThermometerIcon(tint = tint) },
                            onClick = { onEditToolChange(StudioEditTool.COLOR) }
                        )
                        LightroomBottomNavItem(
                            label = stringResource(R.string.lr_tab_effects),
                            selected = activeEditTool == StudioEditTool.EFFECTS,
                            hasIndicatorDot = editConfig.lookGrade.hasFilmFx || activeLut != null,
                            modifier = Modifier.weight(1f),
                            icon = { tint -> LrEffectsSquareIcon(tint = tint) },
                            onClick = { onEditToolChange(StudioEditTool.EFFECTS) }
                        )
                        LightroomBottomNavItem(
                            label = stringResource(R.string.raw_sub_detail),
                            selected = activeEditTool == StudioEditTool.DETAIL,
                            hasIndicatorDot = editConfig.lookGrade.sharpness > 0.01f || abs(editConfig.lookGrade.clarity) > 0.02f || abs(editConfig.lookGrade.dehaze) > 0.02f,
                            modifier = Modifier.weight(1f),
                            icon = { tint -> LrDetailTriangleIcon(tint = tint) },
                            onClick = { onEditToolChange(StudioEditTool.DETAIL) }
                        )
                    }
                }
            }
            }
        }
        }

        // PRIMARY BOTTOM NAVIGATION BAR (Unified Liquid Glass — Undo/Redo/Reset live in top bar without duplication)
        if (!isFullFocusedSheet) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(LightroomTokens.Hairline.copy(alpha = 0.16f * ghostChromeAlpha))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(ghostChromeAlpha)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                val strLooksTab = stringResource(R.string.editor_tab_looks)
                val strCropTab = stringResource(R.string.crop_btn_short)
                val strEditTab = stringResource(R.string.lr_nav_edit)
                val strColorSwapTab = stringResource(R.string.mode_color_swap_short)
                LightroomBottomNavItem(
                    label = strLooksTab,
                    selected = primaryMode == StudioPrimaryMode.PRESETS,
                    useBlueTileWhenSelected = true,
                    modifier = Modifier.weight(1f),
                    contentDescription = strLooksTab,
                    icon = { tint -> LrPresetsIcon(tint = tint) },
                    onClick = {
                        onPrimaryModeChange(
                            if (primaryMode == StudioPrimaryMode.PRESETS) StudioPrimaryMode.NONE
                            else StudioPrimaryMode.PRESETS
                        )
                    }
                )
                if (!isVideoMedia) {
                    LightroomBottomNavItem(
                        label = strCropTab,
                        selected = false,
                        hasIndicatorDot = cropModified,
                        modifier = Modifier.weight(1f),
                        contentDescription = stringResource(R.string.cd_crop),
                        icon = { tint -> LrCropIcon(tint = tint) },
                        onClick = onOpenCrop
                    )
                }
                LightroomBottomNavItem(
                    label = strEditTab,
                    selected = primaryMode == StudioPrimaryMode.EDIT,
                    hasIndicatorDot = editConfig.isWbModified || editConfig.isExposureModified || editConfig.colorBands.hasBandModification || editConfig.lookGrade.isActive || activeLut != null,
                    useBlueTileWhenSelected = true,
                    modifier = Modifier.weight(1f),
                    contentDescription = strEditTab,
                    icon = { tint -> LrSlidersEditIcon(tint = tint) },
                    onClick = {
                        onFocusedSubSheetChange(StudioFocusedSubSheet.NONE)
                        onPrimaryModeChange(
                            if (primaryMode == StudioPrimaryMode.EDIT) StudioPrimaryMode.NONE
                            else StudioPrimaryMode.EDIT
                        )
                    }
                )
                LightroomBottomNavItem(
                    label = strColorSwapTab,
                    selected = false,
                    hasIndicatorDot = editConfig.targetedColor.hasEffect || editConfig.colorBands.colorZones.isModified,
                    modifier = Modifier.weight(1f),
                    contentDescription = strColorSwapTab,
                    icon = { tint -> LrColorSwapIcon(tint = tint) },
                    onClick = {
                        onFocusedSubSheetChange(StudioFocusedSubSheet.NONE)
                        onPrimaryModeChange(StudioPrimaryMode.COLOR_SWAP)
                    }
                )
            }
        }
    }
}

/**
 * Authentic Adobe Lightroom Android Color Mix sheet (matches screenshot 230454):
 * - Header: `Renk Mikseri` + `Çoklu` + `Sıfırla` + `[BİTTİ]`
 * - Horizontal row of 12 hollow/filled color rings (`○ ○ ○ ●`)
 * - All 3 simultaneous borderless Lightroom sliders: Hue · Saturation · Luminance
 */
@Composable
private fun LightroomColorMixSubSheet(
    editConfig: PhotoEditConfig,
    selectedColorBands: Set<ColorBand>,
    isMultiBandMode: Boolean,
    doneLabel: String,
    ghostChromeAlpha: Float,
    onSelectedBandsChange: (Set<ColorBand>) -> Unit,
    onMultiBandModeChange: (Boolean) -> Unit,
    onEditConfigChange: (PhotoEditConfig) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val activeBands = selectedColorBands.ifEmpty { setOf(ColorBand.RED) }
    val orderedSelected = ColorBand.entries.filter { it in activeBands }
    val primaryBand = orderedSelected.first()
    val isMulti = orderedSelected.size > 1
    val avgHue = orderedSelected.sumOf { editConfig.colorBands.get(it).deltaHue.toDouble() }.toFloat() / orderedSelected.size
    val avgSat = orderedSelected.sumOf { editConfig.colorBands.get(it).deltaSat.toDouble() }.toFloat() / orderedSelected.size
    val avgLum = orderedSelected.sumOf { editConfig.colorBands.get(it).deltaLum.toDouble() }.toFloat() / orderedSelected.size
    val selectedModified = orderedSelected.any { editConfig.colorBands.get(it).isModified }

    val hueSpectrum = remember(primaryBand) {
        val base = primaryBand.centerHue
        List(9) { idx ->
            val h = (((base - 180f + idx * 45f) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
            Color.hsv(h, 0.85f, 0.90f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LightroomSubSheetHeader(
            title = stringResource(R.string.color_mode_bands),
            doneLabel = doneLabel,
            modifier = Modifier.alpha(ghostChromeAlpha),
            onDone = onDone,
            trailingActions = {
                LiquidGlassPillButton(
                    onClick = {
                        val next = !isMultiBandMode
                        onMultiBandModeChange(next)
                        if (!next) onSelectedBandsChange(setOf(primaryBand))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    selected = isMultiBandMode,
                    minHeight = 28.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_multi_select),
                        color = if (isMultiBandMode) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (selectedModified || editConfig.colorBands.hasBandModification) {
                    LiquidGlassPillButton(
                        onClick = {
                            onEditConfigChange(
                                editConfig.copy(
                                    colorBands = if (selectedModified) {
                                        editConfig.colorBands.updateAll(activeBands) { BandHslAdjustment() }
                                    } else {
                                        ColorBandsConfig(colorZones = editConfig.colorBands.colorZones)
                                    }
                                )
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        style = LiquidButtonStyle.SUBTLE,
                        minHeight = 28.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_reset),
                            color = LiquidGlassTokens.TextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        )

        // 12 Circular Lightroom Color Rings (○ ○ ○ ●)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(ghostChromeAlpha),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(ColorBand.entries, key = { "lr_mix_${it.name}" }) { band ->
                val isSel = band in activeBands
                val isMod = editConfig.colorBands.get(band).isModified
                val bandName = stringResource(band.labelRes)
                val bandDesc = stringResource(
                    if (isMod) R.string.cd_color_band_modified_fmt else R.string.cd_color_band_fmt,
                    bandName
                )
                LightroomColorRingSwatch(
                    color = band.swatchColor,
                    selected = isSel,
                    hasModification = isMod,
                    size = 24.dp,
                    contentDescription = bandDesc,
                    onClick = {
                        if (isMultiBandMode) {
                            onSelectedBandsChange(
                                if (band in activeBands && activeBands.size > 1) activeBands - band
                                else activeBands + band
                            )
                        } else {
                            onSelectedBandsChange(setOf(band))
                        }
                    }
                )
            }
        }

        // All 3 borderless Lightroom HSL sliders simultaneously (Hue · Saturation · Luminance)
        LightroomSlider(
            label = stringResource(R.string.sub_tint),
            valueText = "${formatSigned(avgHue)}°",
            value = avgHue,
            defaultValue = 0f,
            valueRange = -180f..180f,
            gradient = Brush.horizontalGradient(hueSpectrum),
            isModified = orderedSelected.any { abs(editConfig.colorBands.get(it).deltaHue) > 0.5f },
            snapTolerance = 4f,
            onDraggingChange = onDraggingChange,
            onReset = {
                onEditConfigChange(
                    editConfig.copy(
                        colorBands = editConfig.colorBands.updateAll(activeBands) { it.copy(deltaHue = 0f) }
                    )
                )
            },
            onValueChange = { v ->
                val updated = if (!isMulti) {
                    editConfig.colorBands.update(primaryBand) { it.copy(deltaHue = v) }
                } else {
                    val liveAvg = activeBands.sumOf { editConfig.colorBands.get(it).deltaHue.toDouble() }.toFloat() / activeBands.size
                    val delta = v - liveAvg
                    editConfig.colorBands.updateAll(activeBands) {
                        it.copy(deltaHue = (it.deltaHue + delta).coerceIn(-180f, 180f))
                    }
                }
                onEditConfigChange(editConfig.copy(colorBands = updated))
            }
        )

        LightroomSlider(
            label = stringResource(R.string.slider_saturation),
            valueText = "${formatSigned(avgSat * 100f)}%",
            value = avgSat,
            defaultValue = 0f,
            valueRange = -1f..1f,
            gradient = Brush.horizontalGradient(listOf(Color(0xFF52525B), primaryBand.swatchColor)),
            isModified = orderedSelected.any { abs(editConfig.colorBands.get(it).deltaSat) > 0.02f },
            snapTolerance = 0.04f,
            onDraggingChange = onDraggingChange,
            onReset = {
                onEditConfigChange(
                    editConfig.copy(
                        colorBands = editConfig.colorBands.updateAll(activeBands) { it.copy(deltaSat = 0f) }
                    )
                )
            },
            onValueChange = { v ->
                val updated = if (!isMulti) {
                    editConfig.colorBands.update(primaryBand) { it.copy(deltaSat = v) }
                } else {
                    val liveAvg = activeBands.sumOf { editConfig.colorBands.get(it).deltaSat.toDouble() }.toFloat() / activeBands.size
                    val delta = v - liveAvg
                    editConfig.colorBands.updateAll(activeBands) {
                        it.copy(deltaSat = (it.deltaSat + delta).coerceIn(-1f, 1f))
                    }
                }
                onEditConfigChange(editConfig.copy(colorBands = updated))
            }
        )

        LightroomSlider(
            label = stringResource(R.string.sub_lum_short),
            valueText = "${formatSigned(avgLum * 100f)}%",
            value = avgLum,
            defaultValue = 0f,
            valueRange = -1f..1f,
            gradient = Brush.horizontalGradient(listOf(Color(0xFF27272A), primaryBand.swatchColor, Color(0xFFE4E4E7))),
            isModified = orderedSelected.any { abs(editConfig.colorBands.get(it).deltaLum) > 0.02f },
            snapTolerance = 0.04f,
            onDraggingChange = onDraggingChange,
            onReset = {
                onEditConfigChange(
                    editConfig.copy(
                        colorBands = editConfig.colorBands.updateAll(activeBands) { it.copy(deltaLum = 0f) }
                    )
                )
            },
            onValueChange = { v ->
                val updated = if (!isMulti) {
                    editConfig.colorBands.update(primaryBand) { it.copy(deltaLum = v) }
                } else {
                    val liveAvg = activeBands.sumOf { editConfig.colorBands.get(it).deltaLum.toDouble() }.toFloat() / activeBands.size
                    val delta = v - liveAvg
                    editConfig.colorBands.updateAll(activeBands) {
                        it.copy(deltaLum = (it.deltaLum + delta).coerceIn(-1f, 1f))
                    }
                }
                onEditConfigChange(editConfig.copy(colorBands = updated))
            }
        )
    }
}

@Composable
private fun LightroomColorGradingSubSheet(
    lookGrade: LookGradeParams,
    doneLabel: String,
    ghostChromeAlpha: Float,
    onUpdateLookGrade: (LookGradeParams) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    var zone by remember { mutableStateOf(StudioGradeWheelZone.SHADOWS) }
    val curHue = when (zone) {
        StudioGradeWheelZone.SHADOWS -> lookGrade.shadowHue
        StudioGradeWheelZone.MIDTONES -> lookGrade.midtoneHue
        StudioGradeWheelZone.HIGHLIGHTS -> lookGrade.highlightHue
    }
    val curSat = when (zone) {
        StudioGradeWheelZone.SHADOWS -> lookGrade.shadowSat
        StudioGradeWheelZone.MIDTONES -> lookGrade.midtoneSat
        StudioGradeWheelZone.HIGHLIGHTS -> lookGrade.highlightSat
    }

    fun updateZone(hue: Float = curHue, sat: Float = curSat) {
        val next = when (zone) {
            StudioGradeWheelZone.SHADOWS -> lookGrade.copy(shadowHue = hue, shadowSat = sat)
            StudioGradeWheelZone.MIDTONES -> lookGrade.copy(midtoneHue = hue, midtoneSat = sat)
            StudioGradeWheelZone.HIGHLIGHTS -> lookGrade.copy(highlightHue = hue, highlightSat = sat)
        }
        onUpdateLookGrade(next)
    }

    val spectrum = remember {
        List(9) { idx -> Color.hsv((idx * 45f) % 360f, 0.85f, 0.92f) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LightroomSubSheetHeader(
            title = stringResource(R.string.raw_sub_grade),
            doneLabel = doneLabel,
            modifier = Modifier.alpha(ghostChromeAlpha),
            onDone = onDone
        )

        LightroomUnderlineTabBar(
            items = listOf(
                Triple(StudioGradeWheelZone.SHADOWS, stringResource(R.string.grade_shadows), lookGrade.shadowSat > 0.005f),
                Triple(StudioGradeWheelZone.MIDTONES, stringResource(R.string.grade_midtones), lookGrade.midtoneSat > 0.005f),
                Triple(StudioGradeWheelZone.HIGHLIGHTS, stringResource(R.string.grade_highlights), lookGrade.highlightSat > 0.005f)
            ),
            selected = zone,
            modifier = Modifier.alpha(ghostChromeAlpha),
            onSelect = { zone = it }
        )

        LightroomSlider(
            label = stringResource(R.string.sub_tint),
            valueText = "${curHue.roundToInt()}°",
            value = curHue,
            defaultValue = 0f,
            valueRange = 0f..360f,
            gradient = Brush.horizontalGradient(spectrum),
            isModified = curSat > 0.005f,
            onDraggingChange = onDraggingChange,
            onReset = { updateZone(hue = 0f, sat = 0f) },
            onValueChange = { h -> updateZone(hue = h, sat = if (curSat < 0.02f) 0.14f else curSat) }
        )

        LightroomSlider(
            label = stringResource(R.string.slider_saturation),
            valueText = "${(curSat / 0.35f * 100f).roundToInt()}%",
            value = curSat,
            defaultValue = 0f,
            valueRange = 0f..0.35f,
            gradient = Brush.horizontalGradient(
                listOf(Color(0xFF52525B), Color.hsv(curHue.coerceIn(0f, 359.9f), 0.85f, 0.92f))
            ),
            isModified = curSat > 0.005f,
            onDraggingChange = onDraggingChange,
            onReset = { updateZone(sat = 0f) },
            onValueChange = { s -> updateZone(sat = s) }
        )
    }
}
