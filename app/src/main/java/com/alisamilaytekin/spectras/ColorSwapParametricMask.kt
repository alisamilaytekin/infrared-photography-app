@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Color as AndroidColor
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Parametric Mask math (JVM-testable, exact parity with AGSL & GLES2 shaders).
 */
internal object ParametricMaskMath {

    private fun smooth01(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /**
     * Shortest signed angular distance from [targetHue] to [pixelHue] in [-180, +180).
     * Positive = clockwise (higher hue / right side of centered bar),
     * Negative = counter-clockwise (lower hue / left side of centered bar).
     */
    fun signedHueDelta(pixelHue: Float, targetHue: Float): Float {
        var d = ((pixelHue - targetHue) % 360f + 540f) % 360f - 180f
        if (d < -180f) d += 360f
        return d
    }

    /**
     * Asymmetric 4-point Hue trapezoid weight in [0, 1].
     * Mirrors AGSL (`HSL_SKSL` / `EDITOR_FULL_SKSL`) and GLES2 (`FRAGMENT_SHADER`) bit-for-bit.
     */
    fun computeHueTrapezoidWeight(
        pixelHue: Float,
        targetHue: Float,
        widthLow: Float,
        widthHigh: Float,
        featherLow: Float,
        featherHigh: Float
    ): Float {
        val sdh = signedHueDelta(pixelHue, targetHue)
        val dist: Float
        val w: Float
        val f: Float
        if (sdh >= 0f) {
            dist = sdh
            w = widthHigh.coerceAtLeast(0.5f)
            f = featherHigh.coerceAtLeast(0.5f)
        } else {
            dist = -sdh
            w = widthLow.coerceAtLeast(0.5f)
            f = featherLow.coerceAtLeast(0.5f)
        }
        return when {
            dist <= w -> 1f
            dist <= w + f -> 1f - smooth01((dist - w) / f)
            else -> 0f
        }
    }

    /**
     * Smooth trapezoid band-pass gate for linear [0, 1] channels (Saturation or Luminance).
     * When [minVal] <= 0.001, lower roll-off is disabled (always 1.0).
     * When [maxVal] >= 0.999, upper roll-off is disabled (always 1.0).
     */
    fun computeRangeGateWeight(
        value: Float,
        minVal: Float,
        maxVal: Float,
        feather: Float
    ): Float {
        val f = feather.coerceAtLeast(0.01f)
        val wLow = if (minVal <= 0.001f) 1f else smooth01((value - minVal) / f)
        val wHigh = if (maxVal >= 0.999f) 1f else smooth01((maxVal - value) / f)
        return (wLow * wHigh).coerceIn(0f, 1f)
    }

    /**
     * Combined 3D HSL parametric mask weight (`wH * wS * wL`) for [TargetedColorConfig].
     */
    fun computeMaskWeight(
        pixelHue: Float,
        pixelSat: Float,
        pixelLum: Float,
        config: TargetedColorConfig
    ): Float {
        val wH = computeHueTrapezoidWeight(
            pixelHue = pixelHue,
            targetHue = config.targetHue,
            widthLow = config.effectiveHueWidthLow,
            widthHigh = config.effectiveHueWidthHigh,
            featherLow = config.effectiveHueFeatherLow,
            featherHigh = config.effectiveHueFeatherHigh
        )
        if (wH <= 0.0005f) return 0f
        val wS = computeRangeGateWeight(
            value = pixelSat,
            minVal = config.satMin,
            maxVal = config.satMax,
            feather = config.satFeather
        )
        if (wS <= 0.0005f) return 0f
        val wL = computeRangeGateWeight(
            value = pixelLum,
            minVal = config.lumMin,
            maxVal = config.lumMax,
            feather = config.lumFeather
        )
        return (wH * wS * wL).coerceIn(0f, 1f)
    }

    /**
     * Smooth human skin tone protection mask in [0, 1].
     * Protects warm skin hues (~8°..36° core, feathering 358°..46°) at moderate saturation & luminance.
     */
    fun computeSkinProtectionMask(pixelHue: Float, pixelSat: Float, pixelLum: Float): Float {
        val skinH = computeHueTrapezoidWeight(pixelHue, 22f, 14f, 14f, 10f, 10f)
        if (skinH <= 0.0005f) return 0f
        val skinS = smooth01((pixelSat - 0.10f) / 0.12f) * (1f - smooth01((pixelSat - 0.58f) / 0.18f))
        if (skinS <= 0.0005f) return 0f
        val skinL = smooth01((pixelLum - 0.14f) / 0.14f) * (1f - smooth01((pixelLum - 0.78f) / 0.12f))
        return (skinH * skinS * skinL).coerceIn(0f, 1f)
    }

    /**
     * Full effective weight including Invert Mask and Skin Protect modifiers.
     */
    fun computeEffectiveMaskWeight(
        pixelHue: Float,
        pixelSat: Float,
        pixelLum: Float,
        config: TargetedColorConfig
    ): Float {
        var w = computeMaskWeight(pixelHue, pixelSat, pixelLum, config)
        if (config.invertMask) {
            w = 1f - w
        }
        if (config.skinProtect && w > 0.0005f) {
            val skin = computeSkinProtectionMask(pixelHue, pixelSat, pixelLum)
            w *= (1f - skin * 0.92f)
        }
        return w.coerceIn(0f, 1f)
    }

    /**
     * Hue shift with optional Uniformity / Hue Squeeze (0 = relative shift, 1 = lock to exact target hue).
     * Uniformity is automatically bypassed when [invertMask] is true.
     */
    fun computeShiftedHue(
        pixelHue: Float,
        targetHue: Float,
        deltaHue: Float,
        uniformity: Float,
        invertMask: Boolean
    ): Float {
        val sdh = signedHueDelta(pixelHue, targetHue)
        val effU = if (invertMask) 0f else uniformity.coerceIn(0f, 1f)
        var out = (pixelHue + deltaHue - sdh * effU) % 360f
        if (out < 0f) out += 360f
        return out
    }

    /**
     * Approximate visible spectrum wavelength (nm) for spectral hues.
     * Non-spectral magenta/purple (276°..338°) returns null.
     */
    fun hueToApproxWavelengthNm(hueDeg: Float): Int? {
        val h = ((hueDeg % 360f) + 360f) % 360f
        return when {
            h >= 339f -> (650f + ((360f - h) / 21f) * 20f).roundToInt() // Deep red ~650–670 nm
            h <= 275f -> (650f - (h / 275f) * 250f).roundToInt().coerceIn(400, 650)
            else -> null // Non-spectral purple/magenta
        }
    }
}

private enum class ParametricMaskChannel { HUE, SAT, LUM }

private enum class HueHandle {
    NONE,
    FEATHER_LOW,
    WIDTH_LOW,
    WIDTH_HIGH,
    FEATHER_HIGH
}

private enum class LinearHandle {
    NONE,
    MIN,
    MAX
}

/**
 * Compact header preset row: `[Dar] [Dengeli] [Geniş] [İnce]`
 * Highlights active symmetric preset, or lights up `[İnce]` when asymmetric / S-L gates are active.
 */
@Composable
internal fun ParametricMaskPresetChips(
    targetedColor: TargetedColorConfig,
    isFineExpanded: Boolean,
    showFineToggle: Boolean = true,
    accentColor: Color = IrPalette.IrTeal,
    onSelectPreset: (width: Float, feather: Float) -> Unit,
    onToggleFine: () -> Unit
) {
    val isCustom = targetedColor.hasCustomMask
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        listOf(
            Triple(stringResource(R.string.range_narrow), 14f, 12f),
            Triple(stringResource(R.string.range_balanced), 22f, 18f),
            Triple(stringResource(R.string.range_wide), 36f, 26f)
        ).forEach { (lbl, w, f) ->
            val sel = !isCustom && abs(targetedColor.hueWidth - w) < 0.5f
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (sel) accentColor else IrPalette.SurfaceSubtle)
                    .clickable { onSelectPreset(w, f) }
                    .padding(horizontal = 5.5.dp, vertical = 3.dp)
            ) {
                Text(
                    text = lbl,
                    color = if (sel) Color.Black else IrPalette.TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (showFineToggle) {
            // Fine / Parametric Mask toggle chip (visible in Pro mode)
            val fineActive = isFineExpanded || isCustom
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            isFineExpanded -> IrPalette.IrTeal
                            isCustom -> IrPalette.IrTeal.copy(alpha = 0.22f)
                            else -> IrPalette.SurfaceSubtle
                        }
                    )
                    .border(
                        width = if (fineActive) 0.8.dp else 0.dp,
                        color = if (fineActive) IrPalette.IrTeal else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleFine)
                    .padding(horizontal = 5.5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (isCustom && !isFineExpanded) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(IrPalette.IrTeal)
                    )
                }
                Text(
                    text = stringResource(R.string.range_fine),
                    color = when {
                        isFineExpanded -> Color.Black
                        isCustom -> IrPalette.IrTeal
                        else -> IrPalette.TextSecondary
                    },
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

/**
 * Darktable-inspired Parametric Mask Editor:
 * - Tab 1 (H): 4-point asymmetric Hue trapezoid centered on targetHue with live `hueBins` histogram.
 * - Tab 2 (S): Saturation range gate (min..max + feather).
 * - Tab 3 (L): Luminance range gate (min..max + feather).
 * - Header: Target hue ±1° fine nudge + approximate wavelength (nm) + Live Mask preview toggle + Reset.
 */
@Composable
internal fun ParametricMaskEditor(
    targetedColor: TargetedColorConfig,
    hueBins: FloatArray,
    enabled: Boolean = true,
    isMaskPreviewActive: Boolean,
    onMaskPreviewChange: (Boolean) -> Unit,
    onUpdateTargetedColor: (TargetedColorConfig) -> Unit,
    onDraggingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var activeChannel by remember { mutableStateOf(ParametricMaskChannel.HUE) }
    var isDraggingHandle by remember { mutableStateOf(false) }

    // Remember user's manual mask toggle separately from auto-mask while dragging handles
    var manualMaskPinned by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            onMaskPreviewChange(false)
            onDraggingChange(false)
        }
    }

    val effectiveMaskPreview = manualMaskPinned || isDraggingHandle
    LaunchedEffect(effectiveMaskPreview) {
        onMaskPreviewChange(effectiveMaskPreview)
    }

    val approxNm = remember(targetedColor.targetHue) {
        ParametricMaskMath.hueToApproxWavelengthNm(targetedColor.targetHue)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .border(0.8.dp, IrPalette.IrTeal.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Row 1: Center wavelength readout with ±1° nudge + Mask Preview toggle + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                        .clickable(enabled = enabled) {
                            val nextHue = normalizedHue(targetedColor.targetHue - 1f)
                            onUpdateTargetedColor(
                                targetedColor.copy(
                                    targetHue = nextHue,
                                    previewColorInt = AndroidColor.HSVToColor(floatArrayOf(nextHue, 0.88f, 0.94f))
                                )
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("−", color = IrPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                val centerLabel = if (approxNm != null) {
                    "${targetedColor.targetHue.roundToInt()}° · ~${approxNm}nm"
                } else {
                    "${targetedColor.targetHue.roundToInt()}°"
                }
                Text(
                    text = centerLabel,
                    color = IrPalette.TextPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                        .clickable(enabled = enabled) {
                            val nextHue = normalizedHue(targetedColor.targetHue + 1f)
                            onUpdateTargetedColor(
                                targetedColor.copy(
                                    targetHue = nextHue,
                                    previewColorInt = AndroidColor.HSVToColor(floatArrayOf(nextHue, 0.88f, 0.94f))
                                )
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = IrPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Live Mask Preview toggle pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isMaskPreviewActive) IrPalette.IrTeal else Color.White.copy(alpha = 0.10f)
                        )
                        .border(
                            width = 0.8.dp,
                            color = if (isMaskPreviewActive) Color.White else IrPalette.IrTeal.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(enabled = enabled) {
                            manualMaskPinned = !manualMaskPinned
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isMaskPreviewActive) Color.Black else IrPalette.IrTeal)
                    )
                    Text(
                        text = stringResource(R.string.mask_preview_label),
                        color = if (isMaskPreviewActive) Color.Black else IrPalette.IrTeal,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }

                if (targetedColor.hasCustomMask) {
                    Text(
                        text = stringResource(R.string.action_reset_band),
                        color = IrPalette.IrCoral,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(IrPalette.IrCoral.copy(alpha = 0.14f))
                            .clickable(enabled = enabled) {
                                onUpdateTargetedColor(targetedColor.withDefaultMask())
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Row 2: Channel switcher (H | S | L)
        val hasSatGate = targetedColor.hasCustomSatGate
        val hasLumGate = targetedColor.hasCustomLumGate
        val hueTabLabel = stringResource(R.string.mask_tab_hue)
        val satTabLabel = if (hasSatGate) "${stringResource(R.string.mask_tab_sat)} •" else stringResource(R.string.mask_tab_sat)
        val lumTabLabel = if (hasLumGate) "${stringResource(R.string.mask_tab_lum)} •" else stringResource(R.string.mask_tab_lum)

        SegmentedChoiceRow(
            options = listOf(
                ParametricMaskChannel.HUE to hueTabLabel,
                ParametricMaskChannel.SAT to satTabLabel,
                ParametricMaskChannel.LUM to lumTabLabel
            ),
            selected = activeChannel,
            enabled = enabled,
            onSelect = { activeChannel = it }
        )

        // Row 3: Active Channel Interactive Graph
        when (activeChannel) {
            ParametricMaskChannel.HUE -> {
                HueTrapezoidBar(
                    targetedColor = targetedColor,
                    hueBins = hueBins,
                    enabled = enabled,
                    onDraggingChange = { dragging ->
                        isDraggingHandle = dragging
                        onDraggingChange(dragging)
                    },
                    onUpdateBounds = { wLow, wHigh, fLow, fHigh ->
                        onUpdateTargetedColor(
                            targetedColor.copy(
                                hueWidth = ((wLow + wHigh) * 0.5f).coerceIn(2f, 90f),
                                hueFeather = ((fLow + fHigh) * 0.5f).coerceIn(1f, 90f),
                                hueWidthLow = wLow,
                                hueWidthHigh = wHigh,
                                hueFeatherLow = fLow,
                                hueFeatherHigh = fHigh
                            )
                        )
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.mask_hue_left_readout,
                            targetedColor.effectiveHueWidthLow.roundToInt(),
                            targetedColor.effectiveHueFeatherLow.roundToInt()
                        ),
                        color = IrPalette.TextSecondary,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = stringResource(
                            R.string.mask_hue_right_readout,
                            targetedColor.effectiveHueWidthHigh.roundToInt(),
                            targetedColor.effectiveHueFeatherHigh.roundToInt()
                        ),
                        color = IrPalette.TextSecondary,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            ParametricMaskChannel.SAT -> {
                val vividTarget = remember(targetedColor.targetHue) {
                    Color(hslToArgbInt(targetedColor.targetHue, 0.95f, 0.50f))
                }
                LinearParametricGateBar(
                    minVal = targetedColor.satMin,
                    maxVal = targetedColor.satMax,
                    feather = targetedColor.satFeather,
                    gradientColors = listOf(Color(0xFF64748B), vividTarget),
                    enabled = enabled,
                    onDraggingChange = { dragging ->
                        isDraggingHandle = dragging
                        onDraggingChange(dragging)
                    },
                    onRangeChange = { newMin, newMax ->
                        onUpdateTargetedColor(targetedColor.copy(satMin = newMin, satMax = newMax))
                    }
                )
                FeatherCompactRow(
                    rangeReadout = "${(targetedColor.satMin * 100f).roundToInt()}% – ${(targetedColor.satMax * 100f).roundToInt()}%",
                    feather = targetedColor.satFeather,
                    enabled = enabled,
                    onDraggingChange = { dragging ->
                        isDraggingHandle = dragging
                        onDraggingChange(dragging)
                    },
                    onFeatherChange = { f ->
                        onUpdateTargetedColor(targetedColor.copy(satFeather = f))
                    }
                )
            }

            ParametricMaskChannel.LUM -> {
                val midTarget = remember(targetedColor.targetHue) {
                    Color(hslToArgbInt(targetedColor.targetHue, 0.85f, 0.50f))
                }
                LinearParametricGateBar(
                    minVal = targetedColor.lumMin,
                    maxVal = targetedColor.lumMax,
                    feather = targetedColor.lumFeather,
                    gradientColors = listOf(Color(0xFF0A0A0C), midTarget, Color(0xFFF8FAFC)),
                    enabled = enabled,
                    onDraggingChange = { dragging ->
                        isDraggingHandle = dragging
                        onDraggingChange(dragging)
                    },
                    onRangeChange = { newMin, newMax ->
                        onUpdateTargetedColor(targetedColor.copy(lumMin = newMin, lumMax = newMax))
                    }
                )
                FeatherCompactRow(
                    rangeReadout = "${(targetedColor.lumMin * 100f).roundToInt()}% – ${(targetedColor.lumMax * 100f).roundToInt()}%",
                    feather = targetedColor.lumFeather,
                    enabled = enabled,
                    onDraggingChange = { dragging ->
                        isDraggingHandle = dragging
                        onDraggingChange(dragging)
                    },
                    onFeatherChange = { f ->
                        onUpdateTargetedColor(targetedColor.copy(lumFeather = f))
                    }
                )
            }
        }
    }
}

/**
 * 4-Point Asymmetric Hue Trapezoid Bar centered on `targetHue` (`-120°` to `+120°` window).
 * - Live `hueBins` histogram is rotated to align with the `targetHue` center.
 * - Top handles control `hueWidthLow` / `hueWidthHigh` (core 100% region).
 * - Bottom handles control `hueFeatherLow` / `hueFeatherHigh` (smooth roll-off edges).
 */
@Composable
private fun HueTrapezoidBar(
    targetedColor: TargetedColorConfig,
    hueBins: FloatArray,
    enabled: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onUpdateBounds: (wLow: Float, wHigh: Float, fLow: Float, fHigh: Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val halfSpanDeg = 120f // Visible window: [targetHue - 120°, targetHue + 120°]

    val latestConfig by rememberUpdatedState(targetedColor)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnUpdate by rememberUpdatedState(onUpdateBounds)

    var activeHandle by remember { mutableStateOf(HueHandle.NONE) }

    val spectrumStops = remember(targetedColor.targetHue) {
        List(17) { i ->
            val degOffset = -halfSpanDeg + (i / 16f) * (halfSpanDeg * 2f)
            val h = normalizedHue(targetedColor.targetHue + degOffset)
            Color(hslToArgbInt(h, 0.88f, 0.46f))
        }
    }

    val wLow = targetedColor.effectiveHueWidthLow
    val wHigh = targetedColor.effectiveHueWidthHigh
    val fLow = targetedColor.effectiveHueFeatherLow
    val fHigh = targetedColor.effectiveHueFeatherHigh

    fun degToNorm(degOffset: Float): Float = ((degOffset + halfSpanDeg) / (halfSpanDeg * 2f)).coerceIn(0f, 1f)
    fun normToDeg(norm: Float): Float = norm * (halfSpanDeg * 2f) - halfSpanDeg

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (activeHandle != HueHandle.NONE) 1.3.dp else 0.8.dp,
                color = if (activeHandle != HueHandle.NONE) IrPalette.IrTeal else Color.White.copy(alpha = 0.24f),
                shape = RoundedCornerShape(10.dp)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture

                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    val topY = h * 0.20f
                    val botY = h * 0.82f

                    val cfg0 = latestConfig
                    val wl0 = cfg0.effectiveHueWidthLow
                    val wh0 = cfg0.effectiveHueWidthHigh
                    val fl0 = cfg0.effectiveHueFeatherLow
                    val fh0 = cfg0.effectiveHueFeatherHigh

                    val pFL = Offset(degToNorm(-(wl0 + fl0)) * w, botY)
                    val pWL = Offset(degToNorm(-wl0) * w, topY)
                    val pWH = Offset(degToNorm(wh0) * w, topY)
                    val pFH = Offset(degToNorm(wh0 + fh0) * w, botY)

                    val candidates = listOf(
                        HueHandle.FEATHER_LOW to hypot(down.position.x - pFL.x, down.position.y - pFL.y),
                        HueHandle.WIDTH_LOW to hypot(down.position.x - pWL.x, down.position.y - pWL.y),
                        HueHandle.WIDTH_HIGH to hypot(down.position.x - pWH.x, down.position.y - pWH.y),
                        HueHandle.FEATHER_HIGH to hypot(down.position.x - pFH.x, down.position.y - pFH.y)
                    )
                    val picked = candidates.minByOrNull { it.second }?.first ?: HueHandle.NONE
                    activeHandle = picked
                    latestOnDrag(true)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    down.consume()

                    fun applyDrag(pos: Offset) {
                        val normX = (pos.x / w).coerceIn(0f, 1f)
                        val deg = normToDeg(normX)
                        val c = latestConfig
                        var nWL = c.effectiveHueWidthLow
                        var nWH = c.effectiveHueWidthHigh
                        var nFL = c.effectiveHueFeatherLow
                        var nFH = c.effectiveHueFeatherHigh

                        when (picked) {
                            HueHandle.WIDTH_LOW -> {
                                nWL = (-deg).coerceIn(2f, 90f)
                            }
                            HueHandle.WIDTH_HIGH -> {
                                nWH = deg.coerceIn(2f, 90f)
                            }
                            HueHandle.FEATHER_LOW -> {
                                val outer = (-deg).coerceIn(nWL + 1f, halfSpanDeg)
                                nFL = (outer - nWL).coerceIn(1f, 90f)
                            }
                            HueHandle.FEATHER_HIGH -> {
                                val outer = deg.coerceIn(nWH + 1f, halfSpanDeg)
                                nFH = (outer - nWH).coerceIn(1f, 90f)
                            }
                            HueHandle.NONE -> Unit
                        }
                        latestOnUpdate(nWL, nWH, nFL, nFH)
                    }

                    applyDrag(down.position)
                    drag(down.id) { change ->
                        applyDrag(change.position)
                        change.consume()
                    }
                    activeHandle = HueHandle.NONE
                    latestOnDrag(false)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topY = h * 0.20f
            val botY = h * 0.82f

            // 1) Centered Hue Rainbow Background
            drawRect(brush = Brush.horizontalGradient(spectrumStops))

            // 2) Live hueBins histogram bars (rotated to targetHue center)
            if (hueBins.isNotEmpty()) {
                val numBars = 36
                val barW = w / numBars.toFloat()
                val binsCount = hueBins.size
                for (i in 0 until numBars) {
                    val degOffset = -halfSpanDeg + ((i + 0.5f) / numBars) * (halfSpanDeg * 2f)
                    val hueAtBar = normalizedHue(targetedColor.targetHue + degOffset)
                    val binIdx = ((hueAtBar / 360f) * binsCount).toInt().coerceIn(0, binsCount - 1)
                    val v = hueBins[binIdx].coerceIn(0f, 1f)
                    if (v > 0.02f) {
                        val barH = v * (botY - topY) * 0.92f
                        drawRect(
                            color = Color.White.copy(alpha = 0.26f),
                            topLeft = Offset(i * barW + 0.5f, botY - barH),
                            size = Size((barW - 1f).coerceAtLeast(1f), barH)
                        )
                    }
                }
            }

            val xFL = degToNorm(-(wLow + fLow)) * w
            val xWL = degToNorm(-wLow) * w
            val xWH = degToNorm(wHigh) * w
            val xFH = degToNorm(wHigh + fHigh) * w
            val xCenter = w * 0.5f

            // 3) Darken unselected regions outside the trapezoid
            if (xFL > 0f) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.62f),
                    topLeft = Offset.Zero,
                    size = Size(xFL, h)
                )
            }
            if (xFH < w) {
                drawRect(
                    color = Color.Black.copy(alpha = 0.62f),
                    topLeft = Offset(xFH, 0f),
                    size = Size(w - xFH, h)
                )
            }

            // 4) Trapezoid fill & crisp outline
            val trapFill = Path().apply {
                moveTo(xFL, botY)
                lineTo(xWL, topY)
                lineTo(xWH, topY)
                lineTo(xFH, botY)
                close()
            }
            drawPath(trapFill, color = Color.White.copy(alpha = 0.16f))

            val trapLine = Path().apply {
                moveTo(0f, botY)
                lineTo(xFL, botY)
                lineTo(xWL, topY)
                lineTo(xWH, topY)
                lineTo(xFH, botY)
                lineTo(w, botY)
            }
            drawPath(
                path = trapLine,
                color = Color.White,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 5) Center targetHue vertical marker
            drawLine(
                color = Color.White.copy(alpha = 0.65f),
                start = Offset(xCenter, 3.dp.toPx()),
                end = Offset(xCenter, h - 3.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )

            // 6) 4 Draggable Handles (top = solid teal core, bottom = amber feather)
            fun drawHandle(center: Offset, fill: Color, isSelected: Boolean) {
                val r = if (isSelected) 7.5.dp.toPx() else 5.5.dp.toPx()
                drawCircle(color = Color.Black.copy(alpha = 0.65f), radius = r + 1.8.dp.toPx(), center = center)
                drawCircle(color = fill, radius = r, center = center)
                drawCircle(color = Color.White, radius = r, center = center, style = Stroke(width = 1.6.dp.toPx()))
            }

            drawHandle(Offset(xWL, topY), IrPalette.IrTeal, activeHandle == HueHandle.WIDTH_LOW)
            drawHandle(Offset(xWH, topY), IrPalette.IrTeal, activeHandle == HueHandle.WIDTH_HIGH)
            drawHandle(Offset(xFL, botY), IrPalette.IrAmber, activeHandle == HueHandle.FEATHER_LOW)
            drawHandle(Offset(xFH, botY), IrPalette.IrAmber, activeHandle == HueHandle.FEATHER_HIGH)
        }
    }
}

/**
 * Interactive 2-handle linear range trapezoid bar for Saturation (S) or Luminance (L).
 * Draws the smooth feather roll-off ramps at both ends.
 */
@Composable
private fun LinearParametricGateBar(
    minVal: Float,
    maxVal: Float,
    feather: Float,
    gradientColors: List<Color>,
    enabled: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onRangeChange: (newMin: Float, newMax: Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val latestMin by rememberUpdatedState(minVal)
    val latestMax by rememberUpdatedState(maxVal)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnChange by rememberUpdatedState(onRangeChange)

    var activeHandle by remember { mutableStateOf(LinearHandle.NONE) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (activeHandle != LinearHandle.NONE) 1.3.dp else 0.8.dp,
                color = if (activeHandle != LinearHandle.NONE) IrPalette.IrTeal else Color.White.copy(alpha = 0.24f),
                shape = RoundedCornerShape(10.dp)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture

                    val w = size.width.coerceAtLeast(1).toFloat()
                    val xMin = latestMin * w
                    val xMax = latestMax * w
                    val picked = if (abs(down.position.x - xMin) <= abs(down.position.x - xMax)) {
                        LinearHandle.MIN
                    } else {
                        LinearHandle.MAX
                    }
                    activeHandle = picked
                    latestOnDrag(true)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    down.consume()

                    fun applyPos(x: Float) {
                        val nx = (x / w).coerceIn(0f, 1f)
                        val curMin = latestMin
                        val curMax = latestMax
                        when (picked) {
                            LinearHandle.MIN -> latestOnChange(nx.coerceAtMost((curMax - 0.04f).coerceAtLeast(0f)), curMax)
                            LinearHandle.MAX -> latestOnChange(curMin, nx.coerceAtLeast((curMin + 0.04f).coerceAtMost(1f)))
                            LinearHandle.NONE -> Unit
                        }
                    }

                    applyPos(down.position.x)
                    drag(down.id) { change ->
                        applyPos(change.position.x)
                        change.consume()
                    }
                    activeHandle = LinearHandle.NONE
                    latestOnDrag(false)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topY = h * 0.22f
            val botY = h * 0.80f

            drawRect(brush = Brush.horizontalGradient(gradientColors))

            val xMin = minVal.coerceIn(0f, 1f) * w
            val xMax = maxVal.coerceIn(0f, 1f) * w
            val fPx = feather.coerceIn(0.01f, 0.40f) * w
            val xCoreLow = if (minVal <= 0.001f) 0f else (xMin + fPx).coerceAtMost(xMax)
            val xCoreHigh = if (maxVal >= 0.999f) w else (xMax - fPx).coerceAtLeast(xMin)

            // Darken outside min/max
            if (xMin > 0f) {
                drawRect(Color.Black.copy(alpha = 0.65f), Offset.Zero, Size(xMin, h))
            }
            if (xMax < w) {
                drawRect(Color.Black.copy(alpha = 0.65f), Offset(xMax, 0f), Size(w - xMax, h))
            }

            // Trapezoid curve
            val trap = Path().apply {
                moveTo(0f, if (minVal <= 0.001f) topY else botY)
                if (minVal > 0.001f) {
                    lineTo(xMin, botY)
                    lineTo(xCoreLow, topY)
                }
                lineTo(xCoreHigh, topY)
                if (maxVal < 0.999f) {
                    lineTo(xMax, botY)
                    lineTo(w, botY)
                } else {
                    lineTo(w, topY)
                }
            }
            drawPath(
                path = trap,
                color = Color.White,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Min / Max Handles
            fun drawHandle(x: Float, isSelected: Boolean) {
                val r = if (isSelected) 7.dp.toPx() else 5.5.dp.toPx()
                val cy = h * 0.5f
                drawLine(Color.White.copy(alpha = 0.7f), Offset(x, 3.dp.toPx()), Offset(x, h - 3.dp.toPx()), 1.4.dp.toPx())
                drawCircle(Color.Black.copy(alpha = 0.65f), r + 1.6.dp.toPx(), Offset(x, cy))
                drawCircle(IrPalette.IrTeal, r, Offset(x, cy))
                drawCircle(Color.White, r, Offset(x, cy), style = Stroke(width = 1.6.dp.toPx()))
            }

            drawHandle(xMin, activeHandle == LinearHandle.MIN)
            drawHandle(xMax, activeHandle == LinearHandle.MAX)
        }
    }
}

/**
 * Compact horizontal feather slider row for S/L parametric gates.
 */
@Composable
private fun FeatherCompactRow(
    rangeReadout: String,
    feather: Float,
    enabled: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onFeatherChange: (Float) -> Unit
) {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnChange by rememberUpdatedState(onFeatherChange)
    val norm = ((feather - 0.02f) / 0.38f).coerceIn(0f, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = rangeReadout,
            color = IrPalette.TextPrimary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.mask_feather_label, (feather * 100f).roundToInt()),
            color = IrPalette.TextSecondary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture
                        latestOnDrag(true)
                        val w = size.width.coerceAtLeast(1).toFloat()
                        fun update(x: Float) {
                            val t = (x / w).coerceIn(0f, 1f)
                            latestOnChange((0.02f + t * 0.38f).coerceIn(0.02f, 0.40f))
                        }
                        update(down.position.x)
                        down.consume()
                        drag(down.id) { ch ->
                            update(ch.position.x)
                            ch.consume()
                        }
                        latestOnDrag(false)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 4.dp.toPx()
                val cy = size.height * 0.5f
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(0f, cy - trackH * 0.5f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )
                val fillW = (norm * size.width).coerceAtLeast(trackH)
                drawRoundRect(
                    color = IrPalette.IrAmber,
                    topLeft = Offset(0f, cy - trackH * 0.5f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )
                val cx = norm * size.width
                drawCircle(Color.Black.copy(alpha = 0.55f), 7.dp.toPx(), Offset(cx, cy))
                drawCircle(IrPalette.IrAmber, 5.5.dp.toPx(), Offset(cx, cy))
                drawCircle(Color.White, 5.5.dp.toPx(), Offset(cx, cy), style = Stroke(width = 1.4.dp.toPx()))
            }
        }
    }
}

/**
 * Compact Pro Modifiers strip for Color Swap:
 * - Invert Mask (swap everything EXCEPT selected color)
 * - Skin Protect (preserve natural portrait skin tones)
 * - Uniformity / Hue Squeeze (0..100% — converge varied shades to exact target hue)
 */
@Composable
internal fun ProColorSwapModifiersRow(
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Invert Mask chip
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (targetedColor.invertMask) IrPalette.IrAmber else Color.White.copy(alpha = 0.09f))
                .border(
                    width = 0.7.dp,
                    color = if (targetedColor.invertMask) Color.White else Color.White.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(50)
                )
                .clickable(enabled = enabled) {
                    onUpdateTargetedColor(targetedColor.copy(invertMask = !targetedColor.invertMask))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = stringResource(R.string.pro_mod_invert),
                color = if (targetedColor.invertMask) Color.Black else IrPalette.TextPrimary,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }

        // Skin Protect chip
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (targetedColor.skinProtect) IrPalette.IrTeal else Color.White.copy(alpha = 0.09f))
                .border(
                    width = 0.7.dp,
                    color = if (targetedColor.skinProtect) Color.White else Color.White.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(50)
                )
                .clickable(enabled = enabled) {
                    onUpdateTargetedColor(targetedColor.copy(skinProtect = !targetedColor.skinProtect))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = stringResource(R.string.pro_mod_skin_protect),
                color = if (targetedColor.skinProtect) Color.Black else IrPalette.TextPrimary,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }

        // Uniformity inline drag bar
        val uNorm = targetedColor.uniformity.coerceIn(0f, 1f)
        Text(
            text = stringResource(R.string.pro_mod_uniformity, (uNorm * 100f).roundToInt()),
            color = if (uNorm > 0.01f) IrPalette.IrTeal else IrPalette.TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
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
                        fun update(x: Float) {
                            val raw = (x / w).coerceIn(0f, 1f)
                            val v = if (raw < 0.04f) 0f else raw
                            latestOnUpdate(latestCfg.copy(uniformity = v))
                        }
                        update(down.position.x)
                        down.consume()
                        drag(down.id) { ch ->
                            update(ch.position.x)
                            ch.consume()
                        }
                        latestOnDrag(false)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 3.5.dp.toPx()
                val cy = size.height * 0.5f
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(0f, cy - trackH * 0.5f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )
                val fillW = (uNorm * size.width).coerceAtLeast(trackH)
                drawRoundRect(
                    color = IrPalette.IrTeal,
                    topLeft = Offset(0f, cy - trackH * 0.5f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH, trackH)
                )
                val cx = uNorm * size.width
                drawCircle(Color.Black.copy(alpha = 0.55f), 6.5.dp.toPx(), Offset(cx, cy))
                drawCircle(if (uNorm > 0.01f) IrPalette.IrTeal else Color(0xFF94A3B8), 5.dp.toPx(), Offset(cx, cy))
                drawCircle(Color.White, 5.dp.toPx(), Offset(cx, cy), style = Stroke(width = 1.3.dp.toPx()))
            }
        }
    }
}

