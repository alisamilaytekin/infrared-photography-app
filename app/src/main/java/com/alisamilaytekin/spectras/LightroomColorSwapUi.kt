package com.alisamilaytekin.spectras

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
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
 * Adobe Lightroom Android-inspired sleek gradient slider:
 * - Compact 34dp vertical rhythm (allows Hue + Sat + Lum or Kelvin + Tint side-by-side without extra sub-tabs)
 * - Crisp 3.5dp gradient track with centered zero-notch on bipolar ranges
 * - Tap label or value badge to reset smoothly to [defaultValue] with haptic feedback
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
    accentColor: Color = IrPalette.IrTeal,
    onDraggingChange: (Boolean) -> Unit = {},
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val defaultNorm = ((defaultValue - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(enabled = enabled && isModified) {
                        onReset()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = label,
                    color = if (isModified) IrPalette.TextPrimary else IrPalette.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
                if (isModified) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }
            Text(
                text = valueText,
                color = if (isModified) accentColor else IrPalette.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(enabled = enabled && isModified) {
                        onReset()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(valueRange.start, valueRange.endInclusive, defaultValue, snapTolerance) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture
                        latestOnDrag(true)
                        val w = size.width.coerceAtLeast(1).toFloat()
                        fun applyX(x: Float) {
                            val t = (x / w).coerceIn(0f, 1f)
                            var v = valueRange.start + t * span
                            if (snapTolerance > 0f && abs(v - defaultValue) <= snapTolerance) {
                                v = defaultValue
                            }
                            latestOnChange(v.coerceIn(valueRange.start, valueRange.endInclusive))
                        }
                        applyX(down.position.x)
                        down.consume()
                        drag(down.id) { change ->
                            applyX(change.position.x)
                            change.consume()
                        }
                        latestOnDrag(false)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 3.5.dp.toPx()
                val cy = size.height * 0.5f
                val padX = 7.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)

                drawRoundRect(
                    brush = gradient,
                    topLeft = Offset(padX, cy - trackH * 0.5f),
                    size = Size(usableW, trackH),
                    cornerRadius = CornerRadius(trackH, trackH),
                    alpha = if (enabled) 0.92f else 0.35f
                )

                // Subtle center / default tick mark
                if (defaultNorm in 0.05f..0.95f) {
                    val tickX = padX + defaultNorm * usableW
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(tickX, cy - 5.dp.toPx()),
                        end = Offset(tickX, cy + 5.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val thumbX = padX + norm * usableW
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = 7.5.dp.toPx(),
                    center = Offset(thumbX, cy + 0.8.dp.toPx())
                )
                drawCircle(
                    color = if (isModified) Color.White else Color(0xFFE2E8F0),
                    radius = 6.5.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = if (isModified) accentColor else Color(0xFF475569),
                    radius = 6.5.dp.toPx(),
                    center = Offset(thumbX, cy),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
    }
}

/**
 * Unified Adobe Lightroom Android-grade Color Swap Workbench used across:
 * 1. Camera Color Swap Mode (`ColorSwapCameraDeck`)
 * 2. Photo & Video Studio (`EditorTab.COLOR -> ColorPanelMode.PIPET`)
 * 3. Camera Pro Mode (`ControlTab.RENK -> ColorPanelMode.PIPET`)
 *
 * Enforces the `spectras-lightroom-ui-ux` rules:
 * - Zero stacked Pro toolbars (1 calm header + 1 single-row tool rail + 1 focused workspace)
 * - General users see only Color Table / 3-Slider HSL + Narrow/Balanced/Wide
 * - PRO mode unlocks 5 clean single-focus tabs (Color · Mask · Refine · [Region] · Curves) with modified dots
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
    accentColor: Color = IrPalette.IrTeal,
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
    val haptic = LocalHapticFeedback.current

    var colorInputStyle by remember { mutableStateOf(PipetteControlStyle.TABLE) }
    var activeProTab by remember { mutableStateOf(ColorSwapProTab.COLOR) }

    val safeSlotIdx = activeSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(targetedColor) - 1).coerceAtLeast(0))
    val activeSlot = MultiSlotColorHelper.getSlot(targetedColor, safeSlotIdx)
    fun updateActiveSlot(updated: TargetedColorConfig) {
        onUpdateTargetedColor(MultiSlotColorHelper.updateSlot(targetedColor, safeSlotIdx, updated))
    }

    if (!targetedColor.isActive) {
        // EMPTY STATE: Clean 3-second comprehension
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = emptyPromptText ?: stringResource(R.string.color_swap_pick_prompt),
                color = IrPalette.TextSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionPillButton(
                    label = if (isPipetteActive) {
                        stringResource(R.string.action_color_pipette_active)
                    } else {
                        stringResource(R.string.action_color_pipette)
                    },
                    selected = isPipetteActive,
                    accentColor = accentColor,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    leadingIcon = { tint -> PipetteIcon(tint = tint, modifier = Modifier.size(14.dp)) },
                    onClick = onActivatePipette
                )

                if (allowProToggle) {
                    val hasEmptyProZones = colorZones.isModified
                    LightroomProTogglePill(
                        isProEnabled = isProEnabled,
                        hasProModifications = hasEmptyProZones,
                        enabled = enabled,
                        onClick = {
                            onProEnabledChange(!isProEnabled)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }
            }

            AnimatedVisibility(visible = isProEnabled) {
                ColorZonesCurveEditor(
                    colorZones = colorZones,
                    hueBins = hueBins,
                    enabled = enabled,
                    onUpdateColorZones = onUpdateColorZones,
                    onDraggingChange = onDraggingChange
                )
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(QUICK_SOURCE_COLORS, key = { "lr_quick_${it.hue}" }) { src ->
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(0.7.dp, Color(src.previewColorInt).copy(alpha = 0.55f), RoundedCornerShape(50))
                            .clickable(enabled = enabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onQuickSelectSource(src)
                            }
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(src.previewColorInt))
                                .border(0.7.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        )
                        Text(
                            text = stringResource(src.labelRes),
                            color = IrPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ROW 1: CALM LIGHTROOM HEADER (Swatches/Slots on left · PRO · Pipette · Clear · Collapse on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(ghostChromeAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: In PRO mode show circular Multi-Slot Swatch Dots; in Standard mode show Source -> Target badge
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
                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSel) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                                .border(
                                    width = if (isSel) 1.2.dp else 0.6.dp,
                                    color = if (isSel) accentColor else Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(50)
                                )
                                .clickable(enabled = enabled) {
                                    onSelectSlot(i)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(horizontal = if (isSel && slotCount > 1) 7.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            )
                            Text(
                                text = "${i + 1}",
                                color = if (isSel) Color.White else IrPalette.TextSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isSel && slotCount > 1) {
                                Text(
                                    text = "×",
                                    color = IrPalette.IrCoral,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable(enabled = enabled) {
                                            val (nextRoot, nextIdx) = MultiSlotColorHelper.removeSlot(targetedColor, i)
                                            onUpdateTargetedColor(nextRoot)
                                            onSelectSlot(nextIdx)
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        .padding(start = 2.dp)
                                )
                            }
                        }
                    }

                    if (slotCount < MultiSlotColorHelper.MAX_SLOTS) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.15f))
                                .border(0.8.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                                .clickable(enabled = enabled) {
                                    val (nextRoot, newIdx) = MultiSlotColorHelper.addSlot(targetedColor)
                                    onUpdateTargetedColor(nextRoot)
                                    onSelectSlot(newIdx)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+",
                                color = accentColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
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
                            color = IrPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(
                                Color(
                                    if (activeSlot.previewColorInt != 0) activeSlot.previewColorInt
                                    else hslToArgbInt(activeSlot.targetHue, 0.85f, 0.50f)
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                    )
                    if (hasShift) {
                        val targetDotColor = if (activeSlot.deltaSat <= -0.85f) {
                            Color(0xFFCBD5E1)
                        } else {
                            Color(hslToArgbInt(shiftedHue, 0.92f, (0.50f + activeSlot.deltaLum * 0.45f).coerceIn(0.24f, 0.80f)))
                        }
                        Text("→", color = IrPalette.TextTertiary, fontSize = 11.sp)
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(targetDotColor)
                                .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape)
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
                        color = IrPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right action cluster (max 4 clean, comfortable hit targets)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isMaskPreviewActive) {
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(IrPalette.IrTeal.copy(alpha = 0.22f))
                            .border(0.8.dp, IrPalette.IrTeal, RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled) { onMaskPreviewChange(false) }
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.mask_preview_label),
                            color = IrPalette.IrTeal,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (allowProToggle) {
                    LightroomProTogglePill(
                        isProEnabled = isProEnabled,
                        hasProModifications = hasAnyProExtras,
                        enabled = enabled,
                        compact = true,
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

                // Pipette re-pick button
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(0.7.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                        .clickable(enabled = enabled, onClick = onActivatePipette),
                    contentAlignment = Alignment.Center
                ) {
                    PipetteIcon(tint = accentColor, modifier = Modifier.size(14.dp))
                }

                // Clear / remove color swap button
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(IrPalette.IrCoral.copy(alpha = 0.12f))
                        .clickable(enabled = enabled) {
                            onMaskPreviewChange(false)
                            onSelectSlot(0)
                            activeProTab = ColorSwapProTab.COLOR
                            onUpdateTargetedColor(TargetedColorConfig())
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_remove),
                        color = IrPalette.IrCoral,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showCollapseButton) {
                    val chevRot by animateFloatAsState(
                        targetValue = if (isCollapsed) 180f else 0f,
                        animationSpec = tween(200),
                        label = "lrCsChev"
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onToggleCollapse),
                        contentAlignment = Alignment.Center
                    ) {
                        ChevronIcon(
                            tint = IrPalette.TextPrimary,
                            modifier = Modifier
                                .size(12.dp)
                                .rotate(chevRot)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = !isCollapsed) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isProEnabled) {
                    // STANDARD MODE (General User): 1 clean bar [Table | Fine Tune] + [Narrow · Balanced · Wide]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(ghostChromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                                PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders)
                            ).forEach { (style, lbl) ->
                                val sel = colorInputStyle == style
                                Box(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (sel) accentColor else Color.Transparent)
                                        .clickable(enabled = enabled) {
                                            colorInputStyle = style
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (sel) Color.Black else IrPalette.TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Compact Narrow / Balanced / Wide chips
                        LightroomRangeQuickChips(
                            slot = activeSlot,
                            accentColor = accentColor,
                            enabled = enabled,
                            onSelectPreset = { w, f ->
                                updateActiveSlot(activeSlot.withSymmetricHuePreset(w, f))
                            }
                        )
                    }

                    LightroomColorShiftWorkspace(
                        activeSlot = activeSlot,
                        inputStyle = colorInputStyle,
                        accentColor = accentColor,
                        enabled = enabled,
                        onUpdateSlot = ::updateActiveSlot,
                        onDraggingChange = onDraggingChange,
                        onStatusMessage = onStatusMessage
                    )
                } else {
                    // PRO MODE: Single-Row Lightroom Tool Rail (ZERO stacked toolbars!)
                    val proTabs = remember(showSpatialMask) {
                        buildList {
                            add(ColorSwapProTab.COLOR)
                            add(ColorSwapProTab.MASK)
                            add(ColorSwapProTab.REFINE)
                            if (showSpatialMask) add(ColorSwapProTab.REGION)
                            add(ColorSwapProTab.CURVES)
                        }
                    }
                    val currentTab = if (activeProTab == ColorSwapProTab.REGION && !showSpatialMask) {
                        ColorSwapProTab.COLOR
                    } else {
                        activeProTab
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(ghostChromeAlpha)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.055f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(10.dp))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        proTabs.forEach { tab ->
                            val isSel = currentTab == tab
                            val label = when (tab) {
                                ColorSwapProTab.COLOR -> stringResource(R.string.chip_color)
                                ColorSwapProTab.MASK -> stringResource(R.string.mask_preview_label)
                                ColorSwapProTab.REFINE -> stringResource(R.string.range_fine)
                                ColorSwapProTab.REGION -> stringResource(R.string.spatial_mask_toggle)
                                ColorSwapProTab.CURVES -> stringResource(R.string.color_table_mode_zones)
                            }
                            val isModified = when (tab) {
                                ColorSwapProTab.COLOR -> abs(activeSlot.deltaHue) > 1f || abs(activeSlot.deltaSat) > 0.02f || abs(activeSlot.deltaLum) > 0.02f || activeSlot.colorPop
                                ColorSwapProTab.MASK -> activeSlot.hasCustomMask || isMaskPreviewActive || smartPipetteMode != SmartPipetteMode.PICK
                                ColorSwapProTab.REFINE -> activeSlot.hasProModifiers || activeSlot.perceptualMode
                                ColorSwapProTab.REGION -> targetedColor.spatialEnabled
                                ColorSwapProTab.CURVES -> colorZones.isModified
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(31.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) accentColor else Color.Transparent)
                                    .clickable(enabled = enabled) {
                                        activeProTab = tab
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSel) Color.Black else IrPalette.TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isModified && !isSel) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(IrPalette.IrAmber)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // SINGLE FOCUSED PRO WORKSPACE (Fixed comfortable height, smooth Crossfade!)
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(150),
                        label = "lrProWorkspace"
                    ) { tab ->
                        when (tab) {
                            ColorSwapProTab.COLOR -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(ghostChromeAlpha),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.White.copy(alpha = 0.055f))
                                                .padding(2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            listOf(
                                                PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                                                PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders)
                                            ).forEach { (style, lbl) ->
                                                val sel = colorInputStyle == style
                                                Box(
                                                    modifier = Modifier
                                                        .height(26.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (sel) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                                                        .clickable(enabled = enabled) {
                                                            colorInputStyle = style
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        .padding(horizontal = 10.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = lbl,
                                                        color = if (sel) Color.White else IrPalette.TextSecondary,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }

                                        if (colorInputStyle == PipetteControlStyle.SLIDERS) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .height(26.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(if (activeSlot.colorPop) IrPalette.IrAmber else Color.White.copy(alpha = 0.07f))
                                                        .clickable(enabled = enabled) {
                                                            val nextPop = !activeSlot.colorPop
                                                            val nextSat = if (nextPop && activeSlot.deltaSat <= -0.80f) 0f else activeSlot.deltaSat
                                                            updateActiveSlot(activeSlot.copy(colorPop = nextPop, deltaSat = nextSat))
                                                            onStatusMessage(
                                                                context.getString(
                                                                    if (nextPop) R.string.status_color_pop_on else R.string.status_color_pop_off
                                                                )
                                                            )
                                                        }
                                                        .padding(horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.color_pop_label),
                                                        color = if (activeSlot.colorPop) Color.Black else IrPalette.TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .height(26.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color.White.copy(alpha = 0.07f))
                                                        .clickable(enabled = enabled) {
                                                            updateActiveSlot(activeSlot.copy(deltaHue = 0f, deltaSat = 0f, deltaLum = 0f, colorPop = false))
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        }
                                                        .padding(horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.action_reset),
                                                        color = IrPalette.TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    LightroomColorShiftWorkspace(
                                        activeSlot = activeSlot,
                                        inputStyle = colorInputStyle,
                                        accentColor = accentColor,
                                        enabled = enabled,
                                        onUpdateSlot = ::updateActiveSlot,
                                        onDraggingChange = onDraggingChange,
                                        onStatusMessage = onStatusMessage
                                    )
                                }
                            }

                            ColorSwapProTab.MASK -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    // Top row: Narrow/Balanced/Wide + Smart Pipette (+Add / -Exclude)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(ghostChromeAlpha),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        LightroomRangeQuickChips(
                                            slot = activeSlot,
                                            accentColor = accentColor,
                                            enabled = enabled,
                                            onSelectPreset = { w, f ->
                                                updateActiveSlot(activeSlot.withSymmetricHuePreset(w, f))
                                            }
                                        )

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf(
                                                SmartPipetteMode.PICK to stringResource(R.string.smart_pipette_pick),
                                                SmartPipetteMode.ADD to stringResource(R.string.smart_pipette_add),
                                                SmartPipetteMode.EXCLUDE to stringResource(R.string.smart_pipette_exclude)
                                            ).forEach { (mode, lbl) ->
                                                val sel = smartPipetteMode == mode
                                                val pillAccent = when (mode) {
                                                    SmartPipetteMode.PICK -> accentColor
                                                    SmartPipetteMode.ADD -> IrPalette.IrEmerald
                                                    SmartPipetteMode.EXCLUDE -> IrPalette.IrCoral
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .height(26.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(if (sel) pillAccent else Color.White.copy(alpha = 0.06f))
                                                        .clickable(enabled = enabled) {
                                                            onSelectPipetteMode(mode)
                                                            if (mode != SmartPipetteMode.PICK) onActivatePipette()
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                        .padding(horizontal = 7.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = lbl,
                                                        color = if (sel) Color.Black else IrPalette.TextSecondary,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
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
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    // 3 Clean Lightroom Toggle Pills: Skin Safe · Invert · OKLCH
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LightroomRefineTogglePill(
                                            label = stringResource(R.string.pro_mod_skin_protect),
                                            selected = activeSlot.skinProtect,
                                            activeColor = IrPalette.IrEmerald,
                                            enabled = enabled,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                updateActiveSlot(activeSlot.copy(skinProtect = !activeSlot.skinProtect))
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        )
                                        LightroomRefineTogglePill(
                                            label = stringResource(R.string.pro_mod_invert),
                                            selected = activeSlot.invertMask,
                                            activeColor = IrPalette.IrCoral,
                                            enabled = enabled,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                updateActiveSlot(activeSlot.copy(invertMask = !activeSlot.invertMask))
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        )
                                        LightroomRefineTogglePill(
                                            label = stringResource(R.string.pro_mode_oklch),
                                            selected = activeSlot.perceptualMode,
                                            activeColor = IrPalette.IrAmber,
                                            enabled = enabled,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                updateActiveSlot(activeSlot.copy(perceptualMode = !activeSlot.perceptualMode))
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        )
                                    }

                                    // Uniformity (Hue Squeeze) sleek slider
                                    val unifPct = (activeSlot.uniformity * 100f).roundToInt()
                                    LightroomSlimSlider(
                                        label = stringResource(R.string.pro_mod_uniformity, unifPct),
                                        valueText = "$unifPct%",
                                        value = activeSlot.uniformity,
                                        defaultValue = 0f,
                                        valueRange = 0f..1f,
                                        gradient = Brush.horizontalGradient(
                                            listOf(Color(0xFF475569), accentColor, IrPalette.IrAmber)
                                        ),
                                        enabled = enabled && !activeSlot.invertMask,
                                        isModified = activeSlot.uniformity > 0.01f,
                                        accentColor = IrPalette.IrAmber,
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
    accentColor: Color,
    enabled: Boolean,
    onUpdateSlot: (TargetedColorConfig) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    if (inputStyle == PipetteControlStyle.TABLE) {
        ContinuousColorTablePad(
            targetedColor = activeSlot,
            enabled = enabled,
            padHeight = 84.dp,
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
                    context.getString(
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
        // Lightroom Point Color 3-Slider Stack: Hue + Saturation + Luminance visible simultaneously!
        val hueSpectrum = remember(activeSlot.targetHue) {
            List(9) { idx ->
                Color.hsv(normalizedHue(activeSlot.targetHue - 180f + idx * 45f), 0.88f, 0.96f)
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LightroomSlimSlider(
                label = stringResource(R.string.sub_tint),
                valueText = "${formatSigned(activeSlot.deltaHue)}°",
                value = activeSlot.deltaHue,
                defaultValue = 0f,
                valueRange = -180f..180f,
                gradient = Brush.horizontalGradient(hueSpectrum),
                enabled = enabled,
                isModified = abs(activeSlot.deltaHue) > 0.5f,
                snapTolerance = 4f,
                accentColor = accentColor,
                onDraggingChange = onDraggingChange,
                onReset = { onUpdateSlot(activeSlot.copy(deltaHue = 0f)) },
                onValueChange = { onUpdateSlot(activeSlot.copy(deltaHue = it)) }
            )
            LightroomSlimSlider(
                label = stringResource(R.string.sub_sat_short),
                valueText = "${formatSigned(activeSlot.deltaSat * 100f)}%",
                value = activeSlot.deltaSat,
                defaultValue = 0f,
                valueRange = -1f..1f,
                gradient = Brush.horizontalGradient(
                    listOf(Color(0xFF64748B), Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF4444))
                ),
                enabled = enabled,
                isModified = abs(activeSlot.deltaSat) > 0.02f,
                snapTolerance = 0.04f,
                accentColor = accentColor,
                onDraggingChange = onDraggingChange,
                onReset = { onUpdateSlot(activeSlot.copy(deltaSat = 0f)) },
                onValueChange = { onUpdateSlot(activeSlot.copy(deltaSat = it)) }
            )
            LightroomSlimSlider(
                label = stringResource(R.string.sub_lum_short),
                valueText = "${formatSigned(activeSlot.deltaLum * 100f)}%",
                value = activeSlot.deltaLum,
                defaultValue = 0f,
                valueRange = -1f..1f,
                gradient = Brush.horizontalGradient(listOf(Color(0xFF334155), Color.White)),
                enabled = enabled,
                isModified = abs(activeSlot.deltaLum) > 0.02f,
                snapTolerance = 0.04f,
                accentColor = accentColor,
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
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(if (compact) 30.dp else 36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                when {
                    isProEnabled -> IrPalette.IrAmber
                    hasProModifications -> IrPalette.IrAmber.copy(alpha = 0.20f)
                    else -> Color.White.copy(alpha = 0.07f)
                }
            )
            .border(
                width = if (isProEnabled || hasProModifications) 0.8.dp else 0.6.dp,
                color = if (isProEnabled || hasProModifications) IrPalette.IrAmber else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.color_swap_pro_toggle),
            color = if (isProEnabled) Color.Black else IrPalette.IrAmber,
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        if (!isProEnabled && hasProModifications) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(IrPalette.IrAmber)
            )
        }
    }
}

@Composable
private fun LightroomRangeQuickChips(
    slot: TargetedColorConfig,
    accentColor: Color,
    enabled: Boolean,
    onSelectPreset: (width: Float, feather: Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isCustom = slot.hasCustomMask
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.055f))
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
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (sel) accentColor else Color.Transparent)
                    .clickable(enabled = enabled) {
                        onSelectPreset(w, f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lbl,
                    color = if (sel) Color.Black else IrPalette.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LightroomRefineTogglePill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) activeColor else Color.White.copy(alpha = 0.07f))
            .border(
                width = 0.7.dp,
                color = if (selected) activeColor else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else IrPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
