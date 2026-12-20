package com.alisamilaytekin.spectras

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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Single-focus Pro tool rail tabs following Adobe Lightroom Android ergonomics:
 * switching tabs swaps ONE compact workspace instead of stacking multiple toolbars vertically.
 */
internal enum class ColorSwapProTab {
    COLOR,
    MASK,
    REFINE,
    REGION,
    CURVES
}

/**
 * Backwards-compatible alias delegating directly to the canonical [LightroomSlider]
 * in [SpectraDesignSystem.kt] so every slider shares identical hollow white ring + blue underline craft.
 */
@Composable
internal fun LightroomSlimSlider(
    label: String,
    valueText: String,
    value: Float,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    gradient: Brush,
    enabled: Boolean = true,
    isModified: Boolean = abs(value - defaultValue) > 0.01f,
    snapTolerance: Float = 0f,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = LiquidGlassTokens.AccentCrystal,
    onDraggingChange: (Boolean) -> Unit = {},
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    LightroomSlider(
        label = label,
        valueText = valueText,
        value = value,
        defaultValue = defaultValue,
        valueRange = valueRange,
        gradient = gradient,
        enabled = enabled,
        isModified = isModified,
        snapTolerance = snapTolerance,
        onDraggingChange = onDraggingChange,
        onReset = onReset,
        onValueChange = onValueChange,
        modifier = modifier
    )
}

/**
 * Unified Adobe Lightroom Android-grade Color Swap Workbench used across:
 * 1. Photo & Video Studio (dedicated top-level Color Swap sheet)
 * 2. Camera Color Swap Mode (`ColorSwapCameraDeck`)
 * 3. Camera Pro Mode (`ControlTab.RENK -> ColorPanelMode.PIPET`)
 *
 * Strictly obeys DESIGN.md & Unslop rules:
 * - Zero neon box clutter, zero stacked toolbars, unified Liquid Glass crystal accents
 * - Empty state never auto-explodes a giant curve box; user picks a color or taps Curves intentionally
 * - PRO mode switches via clean Liquid Glass segmented control
 * - Sliders use authentic [LightroomSlider] with Liquid Glass crystal capsule thumb
 */
@Composable
internal fun LightroomColorSwapWorkbench(
    targetedColor: TargetedColorConfig,
    colorZones: ColorZonesConfig,
    hueBins: FloatArray,
    activeSlotIndex: Int,
    smartPipetteMode: SmartPipetteMode,
    isPipetteActive: Boolean,
    isMaskPreviewActive: Boolean,
    isProEnabled: Boolean,
    onProEnabledChange: (Boolean) -> Unit,
    showSpatialMask: Boolean = false,
    allowProToggle: Boolean = true,
    showCollapseButton: Boolean = false,
    isCollapsed: Boolean = false,
    onToggleCollapse: () -> Unit = {},
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = LiquidGlassTokens.AccentCrystal,
    ghostChromeAlpha: Float = 1f,
    emptyPromptText: String? = null,
    onActivatePipette: () -> Unit,
    onQuickSelectSource: (QuickSourceColor) -> Unit,
    onUpdateTargetedColor: (TargetedColorConfig) -> Unit,
    onUpdateColorZones: (ColorZonesConfig) -> Unit,
    onSelectSlot: (Int) -> Unit,
    onSelectPipetteMode: (SmartPipetteMode) -> Unit,
    onMaskPreviewChange: (Boolean) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onStatusMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current

    var colorInputStyle by remember { mutableStateOf(PipetteControlStyle.TABLE) }
    var activeProTab by remember { mutableStateOf(ColorSwapProTab.COLOR) }
    var showEmptyZones by remember { mutableStateOf(false) }

    val safeSlotIdx = activeSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(targetedColor) - 1).coerceAtLeast(0))
    val activeSlot = MultiSlotColorHelper.getSlot(targetedColor, safeSlotIdx)
    fun updateActiveSlot(updated: TargetedColorConfig) {
        onUpdateTargetedColor(MultiSlotColorHelper.updateSlot(targetedColor, safeSlotIdx, updated))
    }

    if (!targetedColor.isActive) {
        // ULTRA-COMPACT EMPTY STATE: Clean single-screen Pick Color controls
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!emptyPromptText.isNullOrBlank()) {
                Text(
                    text = emptyPromptText,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LightroomActionButton(
                    label = if (isPipetteActive) {
                        stringResource(R.string.action_color_pipette_active)
                    } else {
                        stringResource(R.string.action_color_pipette)
                    },
                    selected = isPipetteActive,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    leadingIcon = { tint -> PipetteIcon(tint = tint, modifier = Modifier.size(14.dp)) },
                    onClick = onActivatePipette
                )

                // Clean optional Curves toggle (only expands Color Zones when explicitly requested)
                LightroomActionButton(
                    label = stringResource(R.string.color_table_mode_zones),
                    selected = showEmptyZones || colorZones.isModified,
                    enabled = enabled,
                    onClick = { showEmptyZones = !showEmptyZones }
                )
            }

            AnimatedVisibility(
                visible = showEmptyZones,
                enter = expandVertically(
                    expandFrom = Alignment.Bottom,
                    animationSpec = SpectraMotion.panelSizeSpring()
                ) + fadeIn(tween(SpectraMotion.PanelFadeInMs)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Bottom,
                    animationSpec = SpectraMotion.fastEaseTween(150)
                ) + fadeOut(tween(SpectraMotion.PanelFadeOutMs))
            ) {
                ColorZonesCurveEditor(
                    colorZones = colorZones,
                    hueBins = hueBins,
                    enabled = enabled,
                    onUpdateColorZones = onUpdateColorZones,
                    onDraggingChange = onDraggingChange
                )
            }

            // Compact Lightroom-style circular color ring quick sources — evenly distributed across 100% width
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QUICK_SOURCE_COLORS.forEach { src ->
                    val srcLabel = stringResource(src.labelRes)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .semantics(mergeDescendants = true) {
                                role = Role.RadioButton
                                selected = false
                                contentDescription = srcLabel
                            }
                            .clickable(enabled = enabled, role = Role.RadioButton) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onQuickSelectSource(src)
                            }
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                    ) {
                        LightroomColorRingSwatch(
                            color = Color(src.previewColorInt),
                            selected = false,
                            size = 22.dp,
                            onClick = null
                        )
                        Text(
                            text = srcLabel,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        return
    }

    // ACTIVE STATE
    val shiftedHue = normalizedHue(activeSlot.targetHue + activeSlot.deltaHue)
    val hasShift = abs(activeSlot.deltaHue) > 1f || activeSlot.deltaSat <= -0.85f
    val hasAnyProExtras = targetedColor.hasCustomMask ||
        targetedColor.hasProModifiers ||
        targetedColor.extraSlots.isNotEmpty() ||
        targetedColor.perceptualMode ||
        targetedColor.spatialEnabled ||
        colorZones.isModified

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // ROW 1: COMPACT HEADER (Swatches/Slots on left · PRO · Pipette · Clear · Collapse on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(ghostChromeAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isProEnabled) {
                val slotCount = MultiSlotColorHelper.slotCount(targetedColor)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    for (i in 0 until slotCount) {
                        val slot = MultiSlotColorHelper.getSlot(targetedColor, i)
                        val isSel = i == safeSlotIdx
                        val slotShifted = normalizedHue(slot.targetHue + slot.deltaHue)
                        val dotColor = if (abs(slot.deltaHue) > 1f) {
                            Color(hslToArgbInt(slotShifted, 0.90f, 0.52f))
                        } else {
                            Color(if (slot.previewColorInt != 0) slot.previewColorInt else hslToArgbInt(slot.targetHue, 0.85f, 0.50f))
                        }
                        val slotInteraction = rememberLiquidInteractionSource()
                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .liquidGlassButton(
                                    cornerRadius = 50.dp,
                                    selected = isSel,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    tintAlpha = if (isSel) 0.56f else 0.16f,
                                    interactionSource = slotInteraction
                                )
                                .clickable(
                                    enabled = enabled,
                                    interactionSource = slotInteraction,
                                    indication = null
                                ) {
                                    onSelectSlot(i)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            )
                            Text(
                                text = "${i + 1}",
                                color = if (isSel) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isSel && slotCount > 1) {
                                val strRemoveSlotCd = stringResource(R.string.cd_close)
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "$strRemoveSlotCd ${i + 1}"
                                        }
                                        .clickable(enabled = enabled, role = Role.Button) {
                                            val (nextRoot, nextIdx) = MultiSlotColorHelper.removeSlot(targetedColor, i)
                                            onUpdateTargetedColor(nextRoot)
                                            onSelectSlot(nextIdx)
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    LrCloseXIcon(tint = LiquidGlassTokens.TextSecondary, modifier = Modifier.size(10.dp))
                                }
                            }
                        }
                    }

                    if (slotCount < MultiSlotColorHelper.MAX_SLOTS) {
                        LiquidGlassIconButton(
                            onClick = {
                                val (nextRoot, newIdx) = MultiSlotColorHelper.addSlot(targetedColor)
                                onUpdateTargetedColor(nextRoot)
                                onSelectSlot(newIdx)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            size = 28.dp,
                            enabled = enabled
                        ) {
                            Text(
                                text = "+",
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (slotCount <= 2) {
                        Text(
                            text = if (hasShift && activeSlot.deltaSat > -0.85f) {
                                getHueName(context, shiftedHue)
                            } else {
                                getHueName(context, activeSlot.targetHue)
                            },
                            color = LiquidGlassTokens.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                Color(
                                    if (activeSlot.previewColorInt != 0) activeSlot.previewColorInt
                                    else hslToArgbInt(activeSlot.targetHue, 0.85f, 0.50f)
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    )
                    if (hasShift) {
                        val targetDotColor = if (activeSlot.deltaSat <= -0.85f) {
                            Color(0xFFCBD5E1)
                        } else {
                            Color(hslToArgbInt(shiftedHue, 0.92f, (0.50f + activeSlot.deltaLum * 0.45f).coerceIn(0.24f, 0.80f)))
                        }
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(targetDotColor)
                                .border(1.2.dp, Color.White, CircleShape)
                        )
                    }
                    Text(
                        text = when {
                            activeSlot.colorPop && hasShift && activeSlot.deltaSat > -0.85f ->
                                "${stringResource(R.string.color_pop_label)} · ${getHueName(context, shiftedHue)}"
                            activeSlot.colorPop ->
                                "${stringResource(R.string.color_pop_label)} · ${getHueName(context, activeSlot.targetHue)}"
                            activeSlot.deltaSat <= -0.85f ->
                                stringResource(R.string.color_table_desaturate)
                            hasShift ->
                                getHueName(context, shiftedHue)
                            else ->
                                getHueName(context, activeSlot.targetHue)
                        },
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Liquid Glass action cluster
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isMaskPreviewActive) {
                    LiquidGlassPillButton(
                        onClick = { onMaskPreviewChange(false) },
                        enabled = enabled,
                        selected = true,
                        minHeight = 28.dp,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.mask_preview_label),
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (allowProToggle) {
                    LightroomProTogglePill(
                        isProEnabled = isProEnabled,
                        hasProModifications = hasAnyProExtras,
                        enabled = enabled,
                        onClick = {
                            val nextPro = !isProEnabled
                            onProEnabledChange(nextPro)
                            if (!nextPro) {
                                activeProTab = ColorSwapProTab.COLOR
                                onMaskPreviewChange(false)
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }

                val strPipetteCd = stringResource(R.string.cd_pipette)
                LiquidGlassIconButton(
                    onClick = onActivatePipette,
                    size = 30.dp,
                    enabled = enabled,
                    selected = isPipetteActive,
                    contentDescription = strPipetteCd
                ) {
                    PipetteIcon(
                        tint = if (isPipetteActive) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }

                val strClearSwapCd = stringResource(R.string.cd_close)
                LiquidGlassIconButton(
                    onClick = {
                        onMaskPreviewChange(false)
                        onSelectSlot(0)
                        activeProTab = ColorSwapProTab.COLOR
                        onUpdateTargetedColor(TargetedColorConfig())
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    size = 30.dp,
                    enabled = enabled,
                    destructive = true,
                    contentDescription = strClearSwapCd
                ) {
                    LrCloseXIcon(tint = Color(0xFFFFD8DB), modifier = Modifier.size(12.dp))
                }

                if (showCollapseButton) {
                    val chevRot by animateFloatAsState(
                        targetValue = if (isCollapsed) 180f else 0f,
                        animationSpec = SpectraMotion.smoothUiSpring(),
                        label = "lrCsChev"
                    )
                    LiquidGlassIconButton(
                        onClick = onToggleCollapse,
                        size = 30.dp
                    ) {
                        ChevronIcon(
                            tint = LiquidGlassTokens.TextPrimary,
                            modifier = Modifier
                                .size(12.dp)
                                .graphicsLayer { rotationZ = chevRot }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !isCollapsed,
            enter = expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = SpectraMotion.panelSizeSpring()
            ) + fadeIn(tween(SpectraMotion.PanelFadeInMs)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = SpectraMotion.fastEaseTween(155)
            ) + fadeOut(tween(SpectraMotion.PanelFadeOutMs))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isProEnabled) {
                    // STANDARD MODE: 1 ultra-compact bar [Narrow · Balanced · Wide] + [Pad/HSL] toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(ghostChromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LightroomRangeQuickChips(
                            slot = activeSlot,
                            enabled = enabled,
                            onSelectPreset = { w, f ->
                                updateActiveSlot(activeSlot.withSymmetricHuePreset(w, f))
                            }
                        )

                        Row(
                            modifier = Modifier
                                .liquidGlassWell(cornerRadius = 50.dp)
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                                PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders)
                            ).forEach { (style, lbl) ->
                                val sel = colorInputStyle == style
                                val modeInteraction = rememberLiquidInteractionSource()
                                Box(
                                    modifier = Modifier
                                        .height(25.dp)
                                        .then(
                                            if (sel) {
                                                Modifier.liquidGlassButton(
                                                    cornerRadius = 50.dp,
                                                    selected = true,
                                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                                    tintAlpha = 0.62f,
                                                    interactionSource = modeInteraction
                                                )
                                            } else {
                                                Modifier.clip(RoundedCornerShape(50))
                                            }
                                        )
                                        .clickable(
                                            enabled = enabled,
                                            interactionSource = modeInteraction,
                                            indication = null
                                        ) {
                                            colorInputStyle = style
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        .padding(horizontal = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (sel) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    LightroomColorShiftWorkspace(
                        activeSlot = activeSlot,
                        inputStyle = colorInputStyle,
                        enabled = enabled,
                        onUpdateSlot = ::updateActiveSlot,
                        onDraggingChange = onDraggingChange,
                        onStatusMessage = onStatusMessage
                    )
                } else {
                    // PRO MODE: Borderless Liquid Glass Segmented Tab Bar
                    val currentTab = if (activeProTab == ColorSwapProTab.REGION && !showSpatialMask) {
                        ColorSwapProTab.COLOR
                    } else {
                        activeProTab
                    }
                    val tabItems = buildList {
                        add(
                            Triple(
                                ColorSwapProTab.COLOR,
                                stringResource(R.string.chip_color),
                                abs(activeSlot.deltaHue) > 1f || abs(activeSlot.deltaSat) > 0.02f || abs(activeSlot.deltaLum) > 0.02f || activeSlot.colorPop
                            )
                        )
                        add(
                            Triple(
                                ColorSwapProTab.MASK,
                                stringResource(R.string.mask_preview_label),
                                activeSlot.hasCustomMask || isMaskPreviewActive || smartPipetteMode != SmartPipetteMode.PICK
                            )
                        )
                        add(
                            Triple(
                                ColorSwapProTab.REFINE,
                                stringResource(R.string.range_fine),
                                activeSlot.hasProModifiers || activeSlot.perceptualMode
                            )
                        )
                        if (showSpatialMask) {
                            add(
                                Triple(
                                    ColorSwapProTab.REGION,
                                    stringResource(R.string.spatial_mask_toggle),
                                    targetedColor.spatialEnabled
                                )
                            )
                        }
                        add(
                            Triple(
                                ColorSwapProTab.CURVES,
                                stringResource(R.string.color_table_mode_zones),
                                colorZones.isModified
                            )
                        )
                    }

                    LightroomUnderlineTabBar(
                        items = tabItems,
                        selected = currentTab,
                        enabled = enabled,
                        modifier = Modifier.alpha(ghostChromeAlpha),
                        onSelect = { activeProTab = it }
                    )

                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                            (slideInHorizontally(animationSpec = SpectraMotion.fastEaseTween(175)) { dir * it / 6 } +
                                fadeIn(tween(175))) togetherWith
                                (slideOutHorizontally(animationSpec = SpectraMotion.fastEaseTween(130)) { -dir * it / 8 } +
                                    fadeOut(tween(115))) using
                                SizeTransform(clip = true) { _, _ -> SpectraMotion.panelSizeSpring() }
                        },
                        label = "lrProWorkspace"
                    ) { tab ->
                        when (tab) {
                            ColorSwapProTab.COLOR -> {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (colorInputStyle == PipetteControlStyle.SLIDERS) {
                                        val resetCd = stringResource(R.string.action_reset)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .alpha(ghostChromeAlpha),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            LiquidGlassPillButton(
                                                onClick = {
                                                    colorInputStyle = PipetteControlStyle.TABLE
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                },
                                                enabled = enabled,
                                                minHeight = 26.dp,
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.color_table_mode_pad),
                                                    color = LiquidGlassTokens.TextPrimary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                LiquidGlassPillButton(
                                                    onClick = {
                                                        val nextPop = !activeSlot.colorPop
                                                        val nextSat = if (nextPop && activeSlot.deltaSat <= -0.80f) 0f else activeSlot.deltaSat
                                                        updateActiveSlot(activeSlot.copy(colorPop = nextPop, deltaSat = nextSat))
                                                        onStatusMessage(
                                                            resources.getString(
                                                                if (nextPop) R.string.status_color_pop_on else R.string.status_color_pop_off
                                                            )
                                                        )
                                                    },
                                                    enabled = enabled,
                                                    selected = activeSlot.colorPop,
                                                    minHeight = 26.dp,
                                                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.color_pop_label),
                                                        color = LiquidGlassTokens.TextPrimary,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                LiquidGlassIconButton(
                                                    onClick = {
                                                        updateActiveSlot(activeSlot.copy(deltaHue = 0f, deltaSat = 0f, deltaLum = 0f, colorPop = false))
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    size = 26.dp,
                                                    enabled = enabled,
                                                    contentDescription = resetCd
                                                ) {
                                                    LrUndoIcon(
                                                        tint = LiquidGlassTokens.TextSecondary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val slidersCd = stringResource(R.string.color_table_mode_sliders)
                                    LightroomColorShiftWorkspace(
                                        activeSlot = activeSlot,
                                        inputStyle = colorInputStyle,
                                        enabled = enabled,
                                        tableTrailingAction = {
                                            LiquidGlassIconButton(
                                                onClick = {
                                                    colorInputStyle = PipetteControlStyle.SLIDERS
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                },
                                                size = 28.dp,
                                                enabled = enabled,
                                                contentDescription = slidersCd
                                            ) {
                                                LrSlidersEditIcon(
                                                    tint = LiquidGlassTokens.TextPrimary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        },
                                        onUpdateSlot = ::updateActiveSlot,
                                        onDraggingChange = onDraggingChange,
                                        onStatusMessage = onStatusMessage
                                    )
                                }
                            }

                            ColorSwapProTab.MASK -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(ghostChromeAlpha),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        LightroomRangeQuickChips(
                                            slot = activeSlot,
                                            enabled = enabled,
                                            onSelectPreset = { w, f ->
                                                updateActiveSlot(activeSlot.withSymmetricHuePreset(w, f))
                                            }
                                        )

                                        Row(
                                            modifier = Modifier
                                                .liquidGlassWell(cornerRadius = 50.dp)
                                                .padding(2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf(
                                                SmartPipetteMode.PICK to stringResource(R.string.smart_pipette_pick),
                                                SmartPipetteMode.ADD to stringResource(R.string.smart_pipette_add),
                                                SmartPipetteMode.EXCLUDE to stringResource(R.string.smart_pipette_exclude)
                                            ).forEach { (mode, lbl) ->
                                                val sel = smartPipetteMode == mode
                                                val pickModeInteraction = rememberLiquidInteractionSource()
                                                Box(
                                                    modifier = Modifier
                                                        .height(25.dp)
                                                        .then(
                                                            if (sel) {
                                                                Modifier.liquidGlassButton(
                                                                    cornerRadius = 50.dp,
                                                                    selected = true,
                                                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                                                    tintAlpha = 0.62f,
                                                                    interactionSource = pickModeInteraction
                                                                )
                                                            } else {
                                                                Modifier.clip(RoundedCornerShape(50))
                                                            }
                                                        )
                                                        .clickable(
                                                            enabled = enabled,
                                                            interactionSource = pickModeInteraction,
                                                            indication = null
                                                        ) {
                                                            onSelectPipetteMode(mode)
                                                            if (mode != SmartPipetteMode.PICK) onActivatePipette()
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        .padding(horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = lbl,
                                                        color = if (sel) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    ParametricMaskEditor(
                                        targetedColor = activeSlot,
                                        hueBins = hueBins,
                                        enabled = enabled,
                                        isMaskPreviewActive = isMaskPreviewActive,
                                        onMaskPreviewChange = onMaskPreviewChange,
                                        onUpdateTargetedColor = ::updateActiveSlot,
                                        onDraggingChange = onDraggingChange
                                    )
                                }
                            }

                            ColorSwapProTab.REFINE -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LightroomActionButton(
                                            label = stringResource(R.string.pro_mod_skin_protect),
                                            selected = activeSlot.skinProtect,
                                            enabled = enabled,
                                            modifier = Modifier.weight(1f),
                                            onClick = { updateActiveSlot(activeSlot.copy(skinProtect = !activeSlot.skinProtect)) }
                                        )
                                        LightroomActionButton(
                                            label = stringResource(R.string.pro_mod_invert),
                                            selected = activeSlot.invertMask,
                                            enabled = enabled,
                                            modifier = Modifier.weight(1f),
                                            onClick = { updateActiveSlot(activeSlot.copy(invertMask = !activeSlot.invertMask)) }
                                        )
                                        LightroomActionButton(
                                            label = stringResource(R.string.pro_mode_oklch),
                                            selected = activeSlot.perceptualMode,
                                            enabled = enabled,
                                            modifier = Modifier.weight(1f),
                                            onClick = { updateActiveSlot(activeSlot.copy(perceptualMode = !activeSlot.perceptualMode)) }
                                        )
                                    }

                                    // Fixed: clean label without duplicated percentage ("Uniformity" left, "0%" right)
                                    val unifPct = (activeSlot.uniformity * 100f).roundToInt()
                                    LightroomSlider(
                                        label = stringResource(R.string.pro_mod_uniformity_label),
                                        valueText = "$unifPct%",
                                        value = activeSlot.uniformity,
                                        defaultValue = 0f,
                                        valueRange = 0f..1f,
                                        enabled = enabled && !activeSlot.invertMask,
                                        isModified = activeSlot.uniformity > 0.01f,
                                        onDraggingChange = onDraggingChange,
                                        onReset = { updateActiveSlot(activeSlot.copy(uniformity = 0f)) },
                                        onValueChange = { updateActiveSlot(activeSlot.copy(uniformity = it)) }
                                    )
                                }
                            }

                            ColorSwapProTab.REGION -> {
                                StudioRadialMaskControls(
                                    targetedColor = targetedColor,
                                    enabled = enabled,
                                    onDraggingChange = onDraggingChange,
                                    onUpdateTargetedColor = onUpdateTargetedColor
                                )
                            }

                            ColorSwapProTab.CURVES -> {
                                ColorZonesCurveEditor(
                                    colorZones = colorZones,
                                    hueBins = hueBins,
                                    enabled = enabled,
                                    onUpdateColorZones = onUpdateColorZones,
                                    onDraggingChange = onDraggingChange
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightroomColorShiftWorkspace(
    activeSlot: TargetedColorConfig,
    inputStyle: PipetteControlStyle,
    enabled: Boolean,
    tableTrailingAction: (@Composable () -> Unit)? = null,
    onUpdateSlot: (TargetedColorConfig) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val resources = LocalResources.current
    if (inputStyle == PipetteControlStyle.TABLE) {
        ContinuousColorTablePad(
            targetedColor = activeSlot,
            enabled = enabled,
            padHeight = 72.dp,
            showQuickSwatches = true,
            onDraggingChange = onDraggingChange,
            onToggleColorPop = {
                val nextPop = !activeSlot.colorPop
                val nextSat = if (nextPop && activeSlot.deltaSat <= -0.80f) 0f else activeSlot.deltaSat
                onUpdateSlot(
                    activeSlot.copy(
                        colorPop = nextPop,
                        deltaSat = nextSat
                    )
                )
                onStatusMessage(
                    resources.getString(
                        if (nextPop) R.string.status_color_pop_on else R.string.status_color_pop_off
                    )
                )
            },
            onResetAll = {
                onUpdateSlot(
                    activeSlot.copy(
                        deltaHue = 0f,
                        deltaSat = 0f,
                        deltaLum = 0f,
                        colorPop = false,
                        invertMask = false,
                        skinProtect = false,
                        uniformity = 0f,
                        perceptualMode = false
                    )
                )
            },
            trailingAction = tableTrailingAction,
            onColorTransformChange = { dHue, dSat, dLum ->
                val clearPop = dSat <= -0.85f && activeSlot.colorPop
                onUpdateSlot(
                    activeSlot.copy(
                        deltaHue = dHue,
                        deltaSat = dSat,
                        deltaLum = dLum,
                        colorPop = if (clearPop) false else activeSlot.colorPop
                    )
                )
            }
        )
    } else {
        // Authentic Lightroom 3-Slider Stack (Hue + Saturation + Luminance visible together!)
        val hueSpectrum = remember(activeSlot.targetHue) {
            List(9) { idx ->
                Color.hsv(normalizedHue(activeSlot.targetHue - 180f + idx * 45f), 0.85f, 0.92f)
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            LightroomSlider(
                label = stringResource(R.string.sub_tint),
                valueText = "${formatSigned(activeSlot.deltaHue)}°",
                value = activeSlot.deltaHue,
                defaultValue = 0f,
                valueRange = -180f..180f,
                gradient = Brush.horizontalGradient(hueSpectrum),
                enabled = enabled,
                isModified = abs(activeSlot.deltaHue) > 0.5f,
                snapTolerance = 4f,
                onDraggingChange = onDraggingChange,
                onReset = { onUpdateSlot(activeSlot.copy(deltaHue = 0f)) },
                onValueChange = { onUpdateSlot(activeSlot.copy(deltaHue = it)) }
            )
            LightroomSlider(
                label = stringResource(R.string.sub_sat_short),
                valueText = "${formatSigned(activeSlot.deltaSat * 100f)}%",
                value = activeSlot.deltaSat,
                defaultValue = 0f,
                valueRange = -1f..1f,
                gradient = Brush.horizontalGradient(
                    listOf(Color(0xFF52525B), Color(0xFF8E8E93), Color(0xFFEF4444))
                ),
                enabled = enabled,
                isModified = abs(activeSlot.deltaSat) > 0.02f,
                snapTolerance = 0.04f,
                onDraggingChange = onDraggingChange,
                onReset = { onUpdateSlot(activeSlot.copy(deltaSat = 0f)) },
                onValueChange = { onUpdateSlot(activeSlot.copy(deltaSat = it)) }
            )
            LightroomSlider(
                label = stringResource(R.string.sub_lum_short),
                valueText = "${formatSigned(activeSlot.deltaLum * 100f)}%",
                value = activeSlot.deltaLum,
                defaultValue = 0f,
                valueRange = -1f..1f,
                gradient = Brush.horizontalGradient(listOf(Color(0xFF27272A), Color(0xFFE4E4E7))),
                enabled = enabled,
                isModified = abs(activeSlot.deltaLum) > 0.02f,
                snapTolerance = 0.04f,
                onDraggingChange = onDraggingChange,
                onReset = { onUpdateSlot(activeSlot.copy(deltaLum = 0f)) },
                onValueChange = { onUpdateSlot(activeSlot.copy(deltaLum = it)) }
            )
        }
    }
}

@Composable
private fun LightroomProTogglePill(
    isProEnabled: Boolean,
    hasProModifications: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    LiquidGlassPillButton(
        onClick = onClick,
        enabled = enabled,
        selected = isProEnabled,
        minHeight = 28.dp,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp)
    ) {
        Text(
            text = stringResource(R.string.color_swap_pro_toggle),
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        if (!isProEnabled && hasProModifications) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(LiquidGlassTokens.IndicatorWarm)
            )
        }
    }
}

@Composable
private fun LightroomRangeQuickChips(
    slot: TargetedColorConfig,
    enabled: Boolean,
    onSelectPreset: (width: Float, feather: Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isCustom = slot.hasCustomMask
    Row(
        modifier = Modifier
            .liquidGlassWell(cornerRadius = 50.dp)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(
            Triple(stringResource(R.string.range_narrow), 14f, 12f),
            Triple(stringResource(R.string.range_balanced), 22f, 18f),
            Triple(stringResource(R.string.range_wide), 36f, 26f)
        ).forEach { (lbl, w, f) ->
            val sel = !isCustom && abs(slot.hueWidth - w) < 0.5f
            val chipInteraction = rememberLiquidInteractionSource()
            Box(
                modifier = Modifier
                    .height(25.dp)
                    .then(
                        if (sel) {
                            Modifier.liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = true,
                                accentColor = LiquidGlassTokens.AccentCrystal,
                                tintAlpha = 0.62f,
                                interactionSource = chipInteraction
                            )
                        } else {
                            Modifier.clip(RoundedCornerShape(50))
                        }
                    )
                    .clickable(
                        enabled = enabled,
                        interactionSource = chipInteraction,
                        indication = null
                    ) {
                        onSelectPreset(w, f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lbl,
                    color = if (sel) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

