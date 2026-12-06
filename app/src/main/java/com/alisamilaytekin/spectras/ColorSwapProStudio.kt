@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin Björn Ottosson OKLab / OKLCH perceptual color space engine.
 * Preserves human-eye lightness and texture contrast during dramatic hue swaps (e.g. Blue <-> Yellow).
 * Exact bit-level parity with AGSL (`HSL_SKSL` / `EDITOR_FULL_SKSL`) and GLES2 (`FRAGMENT_SHADER`).
 */
internal object OklchColorMath {

    private fun srgbToLinear(c: Float): Float {
        val v = c.coerceIn(0f, 1f)
        return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun linearToSrgb(c: Float): Float {
        val v = c.coerceIn(0f, 1f)
        return if (v <= 0.0031308f) v * 12.92f else (1.055f * v.pow(1f / 2.4f) - 0.055f).coerceIn(0f, 1f)
    }

    fun srgbToOklab(r: Float, g: Float, b: Float, out: FloatArray) {
        val lr = srgbToLinear(r)
        val lg = srgbToLinear(g)
        val lb = srgbToLinear(b)

        val l = 0.4122214708f * lr + 0.5363325363f * lg + 0.0514459929f * lb
        val m = 0.2119034982f * lr + 0.6806995451f * lg + 0.1073969566f * lb
        val s = 0.0883024619f * lr + 0.2817188376f * lg + 0.6299787005f * lb

        val l_ = cbrt(l.coerceAtLeast(0f).toDouble()).toFloat()
        val m_ = cbrt(m.coerceAtLeast(0f).toDouble()).toFloat()
        val s_ = cbrt(s.coerceAtLeast(0f).toDouble()).toFloat()

        out[0] = 0.2104542553f * l_ + 0.7936177850f * m_ - 0.0040720468f * s_
        out[1] = 1.9779984951f * l_ - 2.4285922050f * m_ + 0.4505937099f * s_
        out[2] = 0.0259040371f * l_ + 0.7827717662f * m_ - 0.8086757660f * s_
    }

    fun oklabToSrgb(L: Float, a: Float, b: Float, out: FloatArray) {
        val l_ = L + 0.3963377774f * a + 0.2158037573f * b
        val m_ = L - 0.1055613458f * a - 0.0638541728f * b
        val s_ = L - 0.0894841775f * a - 1.2914855480f * b

        val l = l_ * l_ * l_
        val m = m_ * m_ * m_
        val s = s_ * s_ * s_

        val lr = +4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s
        val lg = -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s
        val lb = -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s

        out[0] = linearToSrgb(lr)
        out[1] = linearToSrgb(lg)
        out[2] = linearToSrgb(lb)
    }

    /**
     * Perceptual OKLCH color shift matching the GPU shader formula.
     */
    fun applyOklchShift(
        r: Float,
        g: Float,
        b: Float,
        pixelHueDeg: Float,
        targetHueDeg: Float,
        deltaHueDeg: Float,
        deltaSat: Float,
        deltaLum: Float,
        uniformity: Float,
        invertMask: Boolean,
        outRgb: FloatArray
    ) {
        val lab = FloatArray(3)
        srgbToOklab(r, g, b, lab)
        val L = lab[0]
        val a = lab[1]
        val bb = lab[2]
        val C = sqrt(a * a + bb * bb)
        val hRad = atan2(bb.toDouble(), a.toDouble()).toFloat()

        val sdh = ParametricMaskMath.signedHueDelta(pixelHueDeg, targetHueDeg)
        val effU = if (invertMask) 0f else uniformity.coerceIn(0f, 1f)
        val shiftDeg = deltaHueDeg - sdh * effU
        val newHRad = hRad + shiftDeg * (PI.toFloat() / 180f)
        val newC = (C * (1f + deltaSat)).coerceIn(0f, 0.37f)
        val lumBell = 4f * L * (1f - L)
        val newL = (L + deltaLum * 0.28f * lumBell).coerceIn(0f, 1f)

        oklabToSrgb(newL, newC * cos(newHRad), newC * sin(newHRad), outRgb)
    }
}

internal enum class SmartPipetteMode {
    PICK,
    ADD,
    EXCLUDE
}

/**
 * Pure-Kotlin Smart Pipette (+ Add Tone / - Exclude Tone) parametric mask refinement engine.
 */
internal object SmartPipetteEngine {
    /**
     * Expands the parametric Hue trapezoid and S/L gates just enough to include the tapped pixel.
     */
    fun expandMaskToInclude(
        config: TargetedColorConfig,
        pixelHue: Float,
        pixelSat: Float,
        pixelLum: Float
    ): TargetedColorConfig {
        val sdh = ParametricMaskMath.signedHueDelta(pixelHue, config.targetHue)
        var wLow = config.effectiveHueWidthLow
        var wHigh = config.effectiveHueWidthHigh
        if (sdh >= 0f) {
            if (sdh > wHigh) wHigh = (sdh + 4f).coerceIn(2f, 90f)
        } else {
            val d = -sdh
            if (d > wLow) wLow = (d + 4f).coerceIn(2f, 90f)
        }
        val newSatMin = if (pixelSat < config.satMin + config.satFeather * 0.5f) {
            (pixelSat - 0.06f).coerceIn(0f, config.satMax - 0.06f)
        } else config.satMin
        val newSatMax = if (pixelSat > config.satMax - config.satFeather * 0.5f) {
            (pixelSat + 0.06f).coerceIn(newSatMin + 0.06f, 1f)
        } else config.satMax

        val newLumMin = if (pixelLum < config.lumMin + config.lumFeather * 0.5f) {
            (pixelLum - 0.05f).coerceIn(0f, config.lumMax - 0.06f)
        } else config.lumMin
        val newLumMax = if (pixelLum > config.lumMax - config.lumFeather * 0.5f) {
            (pixelLum + 0.05f).coerceIn(newLumMin + 0.06f, 1f)
        } else config.lumMax

        return config.copy(
            hueWidth = ((wLow + wHigh) * 0.5f).coerceIn(2f, 90f),
            hueWidthLow = wLow,
            hueWidthHigh = wHigh,
            hueFeatherLow = config.effectiveHueFeatherLow,
            hueFeatherHigh = config.effectiveHueFeatherHigh,
            satMin = newSatMin,
            satMax = newSatMax,
            lumMin = newLumMin,
            lumMax = newLumMax
        )
    }

    /**
     * Pulls back the Hue trapezoid edge (or S/L gate if same hue) to exclude the tapped bleed pixel.
     */
    fun shrinkMaskToExclude(
        config: TargetedColorConfig,
        pixelHue: Float,
        pixelSat: Float,
        pixelLum: Float
    ): TargetedColorConfig {
        val sdh = ParametricMaskMath.signedHueDelta(pixelHue, config.targetHue)
        var wLow = config.effectiveHueWidthLow
        var wHigh = config.effectiveHueWidthHigh
        var fLow = config.effectiveHueFeatherLow
        var fHigh = config.effectiveHueFeatherHigh

        if (abs(sdh) > 6f) {
            if (sdh > 0f) {
                val maxOuter = (sdh - 2f).coerceAtLeast(3f)
                wHigh = wHigh.coerceAtMost((maxOuter * 0.65f).coerceIn(2f, 90f))
                fHigh = fHigh.coerceAtMost((maxOuter - wHigh).coerceIn(1f, 90f))
            } else {
                val maxOuter = (-sdh - 2f).coerceAtLeast(3f)
                wLow = wLow.coerceAtMost((maxOuter * 0.65f).coerceIn(2f, 90f))
                fLow = fLow.coerceAtMost((maxOuter - wLow).coerceIn(1f, 90f))
            }
            return config.copy(
                hueWidth = ((wLow + wHigh) * 0.5f).coerceIn(2f, 90f),
                hueFeather = ((fLow + fHigh) * 0.5f).coerceIn(1f, 90f),
                hueWidthLow = wLow,
                hueWidthHigh = wHigh,
                hueFeatherLow = fLow,
                hueFeatherHigh = fHigh
            )
        }

        // Same hue as target: exclude by tightening Saturation or Luminance gate
        var newSatMin = config.satMin
        var newSatMax = config.satMax
        var newLumMin = config.lumMin
        var newLumMax = config.lumMax

        val satDiff = abs(pixelSat - config.targetSat)
        val lumDiff = abs(pixelLum - config.targetLum)
        if (satDiff >= lumDiff) {
            if (pixelSat < config.targetSat) {
                newSatMin = (pixelSat + 0.04f).coerceIn(0f, (config.satMax - 0.08f).coerceAtLeast(0.04f))
            } else {
                newSatMax = (pixelSat - 0.04f).coerceIn((config.satMin + 0.08f).coerceAtMost(0.96f), 1f)
            }
        } else {
            if (pixelLum < config.targetLum) {
                newLumMin = (pixelLum + 0.04f).coerceIn(0f, (config.lumMax - 0.08f).coerceAtLeast(0.04f))
            } else {
                newLumMax = (pixelLum - 0.04f).coerceIn((config.lumMin + 0.08f).coerceAtMost(0.96f), 1f)
            }
        }

        return config.copy(
            satMin = newSatMin,
            satMax = newSatMax,
            lumMin = newLumMin,
            lumMax = newLumMax
        )
    }
}

/**
 * Spatial radial mask math helper (JVM-testable, exact parity with AGSL/GLES2 shaders).
 */
internal object SpatialMaskMath {
    private fun smooth01(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    fun computeRadialWeight(
        u: Float,
        v: Float,
        aspectRatio: Float,
        centerX: Float,
        centerY: Float,
        radius: Float,
        feather: Float,
        invert: Boolean
    ): Float {
        val dx = (u - centerX) * aspectRatio.coerceAtLeast(0.25f)
        val dy = v - centerY
        val dist = hypot(dx, dy)
        val r = radius.coerceIn(0.03f, 1.5f)
        val f = feather.coerceAtLeast(0.01f)
        var w = 1f - smooth01((dist - r) / f)
        if (invert) w = 1f - w
        return w.coerceIn(0f, 1f)
    }
}

/**
 * Multi-slot management helpers for up to 4 independent TargetedColorConfig rules.
 * Slot 0 = root config (without its extraSlots list); Slots 1..3 = root.extraSlots[0..2].
 */
internal object MultiSlotColorHelper {
    const val MAX_SLOTS = 4

    fun slotCount(root: TargetedColorConfig): Int = (1 + root.extraSlots.size).coerceAtMost(MAX_SLOTS)

    fun getSlot(root: TargetedColorConfig, index: Int): TargetedColorConfig {
        if (index <= 0) return root.copy(extraSlots = emptyList())
        return root.extraSlots.getOrNull(index - 1) ?: TargetedColorConfig()
    }

    fun updateSlot(
        root: TargetedColorConfig,
        index: Int,
        updated: TargetedColorConfig
    ): TargetedColorConfig {
        val clean = updated.copy(extraSlots = emptyList())
        return if (index <= 0) {
            clean.copy(extraSlots = root.extraSlots)
        } else {
            val extras = root.extraSlots.toMutableList()
            val eIdx = index - 1
            if (eIdx in extras.indices) {
                extras[eIdx] = clean
            }
            root.copy(extraSlots = extras)
        }
    }

    fun addSlot(root: TargetedColorConfig): Pair<TargetedColorConfig, Int> {
        if (slotCount(root) >= MAX_SLOTS) return root to (slotCount(root) - 1)
        val defaultHues = listOf(125f, 215f, 48f, 356f)
        val nextHue = defaultHues.getOrElse(root.extraSlots.size) { 180f }
        val newSlot = TargetedColorConfig(
            targetHue = nextHue,
            targetSat = 0.85f,
            targetLum = 0.50f,
            hueWidth = 22f,
            hueFeather = 18f,
            isActive = true,
            previewColorInt = hslToArgbInt(nextHue, 0.88f, 0.50f)
        )
        val nextExtras = root.extraSlots + newSlot
        return root.copy(extraSlots = nextExtras) to nextExtras.size
    }

    fun removeSlot(root: TargetedColorConfig, index: Int): Pair<TargetedColorConfig, Int> {
        if (root.extraSlots.isEmpty()) {
            return TargetedColorConfig() to 0
        }
        return if (index <= 0) {
            val promoted = root.extraSlots.first()
            val remaining = root.extraSlots.drop(1)
            promoted.copy(extraSlots = remaining) to 0
        } else {
            val extras = root.extraSlots.toMutableList()
            val eIdx = index - 1
            if (eIdx in extras.indices) extras.removeAt(eIdx)
            val nextIdx = (index - 1).coerceIn(0, extras.size)
            root.copy(extraSlots = extras) to nextIdx
        }
    }

    fun packSlotFlags(slot: TargetedColorConfig): Float {
        var bits = 0
        if (slot.invertMask) bits = bits or 1
        if (slot.skinProtect) bits = bits or 2
        if (slot.perceptualMode) bits = bits or 4
        return bits.toFloat()
    }
}

/**
 * Compact Pro Phase 3 toolbar:
 * - Multi-Slot selector (up to 4 independent color swap rules)
 * - Perceptual OKLCH color-space toggle
 * - Smart Pipette mode selector (`Pick | +Add | -Exclude`)
 */
@Composable
internal fun ProPhase3SlotsAndToolsBar(
    rootConfig: TargetedColorConfig,
    activeSlotIndex: Int,
    pipetteMode: SmartPipetteMode,
    enabled: Boolean = true,
    onSelectSlot: (Int) -> Unit,
    onAddSlot: () -> Unit,
    onRemoveSlot: (Int) -> Unit,
    onTogglePerceptual: () -> Unit,
    onSelectPipetteMode: (SmartPipetteMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val count = MultiSlotColorHelper.slotCount(rootConfig)
    val activeSlot = MultiSlotColorHelper.getSlot(rootConfig, activeSlotIndex)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Row 1: Multi-Slot pills (1..4 + Add) + OKLCH toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (i in 0 until count) {
                    val slot = MultiSlotColorHelper.getSlot(rootConfig, i)
                    val isSel = i == activeSlotIndex
                    val shiftedHue = normalizedHue(slot.targetHue + slot.deltaHue)
                    val dotColor = if (abs(slot.deltaHue) > 1f) {
                        Color(hslToArgbInt(shiftedHue, 0.90f, 0.52f))
                    } else {
                        Color(if (slot.previewColorInt != 0) slot.previewColorInt else hslToArgbInt(slot.targetHue, 0.85f, 0.50f))
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSel) IrPalette.IrTeal else Color.White.copy(alpha = 0.09f))
                            .border(
                                width = if (isSel) 1.dp else 0.7.dp,
                                color = if (isSel) Color.White else dotColor.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(50)
                            )
                            .clickable(enabled = enabled) {
                                onSelectSlot(i)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(0.6.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        )
                        Text(
                            text = "${i + 1}",
                            color = if (isSel) Color.Black else IrPalette.TextPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (isSel && count > 1) {
                            Text(
                                text = "×",
                                color = Color.Black.copy(alpha = 0.75f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.clickable(enabled = enabled) {
                                    onRemoveSlot(i)
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            )
                        }
                    }
                }

                if (count < MultiSlotColorHelper.MAX_SLOTS) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(IrPalette.IrTeal.copy(alpha = 0.16f))
                            .border(0.7.dp, IrPalette.IrTeal.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .clickable(enabled = enabled) {
                                onAddSlot()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "+",
                            color = IrPalette.IrTeal,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // OKLCH Perceptual Color Space toggle
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (activeSlot.perceptualMode) IrPalette.IrAmber else Color.White.copy(alpha = 0.09f))
                    .border(
                        width = 0.8.dp,
                        color = if (activeSlot.perceptualMode) Color.White else IrPalette.IrAmber.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable(enabled = enabled) {
                        onTogglePerceptual()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(R.string.pro_mode_oklch),
                    color = if (activeSlot.perceptualMode) Color.Black else IrPalette.IrAmber,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Row 2: Smart Pipette Mode (Pick | +Add Tone | -Exclude Tone)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.smart_pipette_label),
                color = IrPalette.TextTertiary,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold
            )
            listOf(
                SmartPipetteMode.PICK to stringResource(R.string.smart_pipette_pick),
                SmartPipetteMode.ADD to stringResource(R.string.smart_pipette_add),
                SmartPipetteMode.EXCLUDE to stringResource(R.string.smart_pipette_exclude)
            ).forEach { (mode, lbl) ->
                val sel = pipetteMode == mode
                val chipAccent = when (mode) {
                    SmartPipetteMode.PICK -> IrPalette.IrTeal
                    SmartPipetteMode.ADD -> Color(0xFF22C55E)
                    SmartPipetteMode.EXCLUDE -> IrPalette.IrCoral
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) chipAccent else Color.White.copy(alpha = 0.07f))
                        .clickable(enabled = enabled) {
                            onSelectPipetteMode(mode)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lbl,
                        color = if (sel) Color.Black else IrPalette.TextSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Photo Studio Radial Spatial Mask controls (limit Color Swap to a specific circular region).
 */
@Composable
internal fun StudioRadialMaskControls(
    targetedColor: TargetedColorConfig,
    enabled: Boolean = true,
    onDraggingChange: (Boolean) -> Unit = {},
    onUpdateTargetedColor: (TargetedColorConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val latestCfg by rememberUpdatedState(targetedColor)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnUpdate by rememberUpdatedState(onUpdateTargetedColor)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(
                width = 0.7.dp,
                color = if (targetedColor.spatialEnabled) IrPalette.IrTeal.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (targetedColor.spatialEnabled) IrPalette.IrTeal else Color.White.copy(alpha = 0.09f))
                        .clickable(enabled = enabled) {
                            onUpdateTargetedColor(targetedColor.copy(spatialEnabled = !targetedColor.spatialEnabled))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.spatial_mask_toggle),
                        color = if (targetedColor.spatialEnabled) Color.Black else IrPalette.TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (targetedColor.spatialEnabled) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (targetedColor.spatialInvert) IrPalette.IrAmber else Color.White.copy(alpha = 0.09f))
                            .clickable(enabled = enabled) {
                                onUpdateTargetedColor(targetedColor.copy(spatialInvert = !targetedColor.spatialInvert))
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (targetedColor.spatialInvert) stringResource(R.string.spatial_mask_outside) else stringResource(R.string.spatial_mask_inside),
                            color = if (targetedColor.spatialInvert) Color.Black else IrPalette.TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (targetedColor.spatialEnabled) {
                Text(
                    text = stringResource(R.string.spatial_mask_drag_hint),
                    color = IrPalette.TextTertiary,
                    fontSize = 9.sp
                )
            }
        }

        AnimatedVisibility(visible = targetedColor.spatialEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Radius drag bar
                val rNorm = ((targetedColor.spatialRadius - 0.06f) / 0.74f).coerceIn(0f, 1f)
                Text(
                    text = stringResource(R.string.spatial_mask_radius, (targetedColor.spatialRadius * 100f).roundToInt()),
                    color = IrPalette.TextSecondary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!latestEnabled) return@awaitEachGesture
                                latestOnDrag(true)
                                val w = size.width.coerceAtLeast(1).toFloat()
                                fun apply(x: Float) {
                                    val t = (x / w).coerceIn(0f, 1f)
                                    latestOnUpdate(latestCfg.copy(spatialRadius = (0.06f + t * 0.74f).coerceIn(0.06f, 0.80f)))
                                }
                                apply(down.position.x)
                                down.consume()
                                drag(down.id) { ch -> apply(ch.position.x); ch.consume() }
                                latestOnDrag(false)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cy = size.height * 0.5f
                        val th = 3.5.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(0f, cy - th * 0.5f), Size(size.width, th), CornerRadius(th, th))
                        drawRoundRect(IrPalette.IrTeal, Offset(0f, cy - th * 0.5f), Size((rNorm * size.width).coerceAtLeast(th), th), CornerRadius(th, th))
                        drawCircle(IrPalette.IrTeal, 5.dp.toPx(), Offset(rNorm * size.width, cy))
                        drawCircle(Color.White, 5.dp.toPx(), Offset(rNorm * size.width, cy), style = Stroke(1.3.dp.toPx()))
                    }
                }

                // Feather drag bar
                val fNorm = ((targetedColor.spatialFeather - 0.02f) / 0.43f).coerceIn(0f, 1f)
                Text(
                    text = stringResource(R.string.mask_feather_label, (targetedColor.spatialFeather * 100f).roundToInt()),
                    color = IrPalette.TextSecondary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!latestEnabled) return@awaitEachGesture
                                latestOnDrag(true)
                                val w = size.width.coerceAtLeast(1).toFloat()
                                fun apply(x: Float) {
                                    val t = (x / w).coerceIn(0f, 1f)
                                    latestOnUpdate(latestCfg.copy(spatialFeather = (0.02f + t * 0.43f).coerceIn(0.02f, 0.45f)))
                                }
                                apply(down.position.x)
                                down.consume()
                                drag(down.id) { ch -> apply(ch.position.x); ch.consume() }
                                latestOnDrag(false)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cy = size.height * 0.5f
                        val th = 3.5.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(0f, cy - th * 0.5f), Size(size.width, th), CornerRadius(th, th))
                        drawRoundRect(IrPalette.IrAmber, Offset(0f, cy - th * 0.5f), Size((fNorm * size.width).coerceAtLeast(th), th), CornerRadius(th, th))
                        drawCircle(IrPalette.IrAmber, 5.dp.toPx(), Offset(fNorm * size.width, cy))
                        drawCircle(Color.White, 5.dp.toPx(), Offset(fNorm * size.width, cy), style = Stroke(1.3.dp.toPx()))
                    }
                }
            }
        }
    }
}

/**
 * Interactive draggable radial mask reticle overlay drawn on top of the Photo Studio canvas.
 * Maps exact photo-normalized [0..1] coordinates through FIT_CENTER letterbox bounds + zoom/pan
 * so the on-screen circle matches AGSL preview and full-resolution CPU export pixel-for-pixel.
 */
@Composable
internal fun RadialSpatialMaskCanvasOverlay(
    targetedColor: TargetedColorConfig,
    bitmapWidth: Int,
    bitmapHeight: Int,
    canvasZoom: Float = 1f,
    canvasPan: Offset = Offset.Zero,
    onMoveCenter: (nx: Float, ny: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!targetedColor.spatialEnabled) return
    val latestCfg by rememberUpdatedState(targetedColor)
    val latestBmpW by rememberUpdatedState(bitmapWidth.coerceAtLeast(1))
    val latestBmpH by rememberUpdatedState(bitmapHeight.coerceAtLeast(1))
    val latestZoom by rememberUpdatedState(canvasZoom.coerceAtLeast(1f))
    val latestPan by rememberUpdatedState(canvasPan)
    val latestOnMove by rememberUpdatedState(onMoveCenter)

    fun computeFittedRect(viewW: Float, viewH: Float, bmpW: Int, bmpH: Int): FloatArray {
        val scale = minOf(viewW / bmpW.toFloat(), viewH / bmpH.toFloat())
        val drawW = bmpW * scale
        val drawH = bmpH * scale
        val left = (viewW - drawW) * 0.5f
        val top = (viewH - drawH) * 0.5f
        return floatArrayOf(left, top, drawW.coerceAtLeast(1f), drawH.coerceAtLeast(1f))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val vw = size.width.coerceAtLeast(1).toFloat()
                    val vh = size.height.coerceAtLeast(1).toFloat()
                    val rect = computeFittedRect(vw, vh, latestBmpW, latestBmpH)
                    val z = latestZoom
                    val pan = latestPan
                    val vcx = vw * 0.5f
                    val vcy = vh * 0.5f

                    val cfg = latestCfg
                    val baseCx = rect[0] + cfg.spatialCenterX * rect[2]
                    val baseCy = rect[1] + cfg.spatialCenterY * rect[3]
                    val screenCx = (baseCx - vcx) * z + vcx + pan.x
                    val screenCy = (baseCy - vcy) * z + vcy + pan.y
                    val rPx = (cfg.spatialRadius + cfg.spatialFeather) * rect[3] * z
                    if (hypot(down.position.x - screenCx, down.position.y - screenCy) > rPx.coerceAtLeast(56.dp.toPx())) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    drag(down.id) { change ->
                        val curZ = latestZoom
                        val curPan = latestPan
                        val curRect = computeFittedRect(vw, vh, latestBmpW, latestBmpH)
                        val unzoomedX = (change.position.x - vcx - curPan.x) / curZ + vcx
                        val unzoomedY = (change.position.y - vcy - curPan.y) / curZ + vcy
                        val nx = ((unzoomedX - curRect[0]) / curRect[2]).coerceIn(0.02f, 0.98f)
                        val ny = ((unzoomedY - curRect[1]) / curRect[3]).coerceIn(0.02f, 0.98f)
                        latestOnMove(nx, ny)
                        change.consume()
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val vw = size.width
            val vh = size.height
            val rect = computeFittedRect(vw, vh, latestBmpW, latestBmpH)
            val z = latestZoom
            val vcx = vw * 0.5f
            val vcy = vh * 0.5f

            val baseCx = rect[0] + targetedColor.spatialCenterX * rect[2]
            val baseCy = rect[1] + targetedColor.spatialCenterY * rect[3]
            val cx = (baseCx - vcx) * z + vcx + latestPan.x
            val cy = (baseCy - vcy) * z + vcy + latestPan.y
            val rInner = targetedColor.spatialRadius * rect[3] * z
            val rOuter = (targetedColor.spatialRadius + targetedColor.spatialFeather) * rect[3] * z

            // Outer feather ring (dashed amber)
            drawCircle(
                color = IrPalette.IrAmber.copy(alpha = 0.65f),
                radius = rOuter,
                center = Offset(cx, cy),
                style = Stroke(
                    width = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            )
            // Inner core ring (solid teal)
            drawCircle(
                color = IrPalette.IrTeal.copy(alpha = 0.90f),
                radius = rInner,
                center = Offset(cx, cy),
                style = Stroke(width = 1.8.dp.toPx())
            )
            // Center drag handle
            drawCircle(Color.Black.copy(alpha = 0.6f), 11.dp.toPx(), Offset(cx, cy))
            drawCircle(IrPalette.IrTeal, 8.dp.toPx(), Offset(cx, cy))
            drawCircle(Color.White, 8.dp.toPx(), Offset(cx, cy), style = Stroke(1.8.dp.toPx()))
        }
    }
}
