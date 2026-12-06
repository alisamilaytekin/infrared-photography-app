@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

internal enum class PipetteControlStyle { TABLE, SLIDERS, ZONES }

internal data class QuickSourceColor(
    val hue: Float,
    val labelRes: Int,
    val previewColorInt: Int
)

internal val QUICK_SOURCE_COLORS = listOf(
    QuickSourceColor(356f, R.string.band_red, 0xFFE11D48.toInt()),
    QuickSourceColor(26f, R.string.band_orange, 0xFFF97316.toInt()),
    QuickSourceColor(54f, R.string.band_yellow, 0xFFEAB308.toInt()),
    QuickSourceColor(125f, R.string.band_green, 0xFF22C55E.toInt()),
    QuickSourceColor(215f, R.string.band_blue, 0xFF3B82F6.toInt()),
    QuickSourceColor(285f, R.string.band_purple, 0xFFA855F7.toInt()),
    QuickSourceColor(330f, R.string.band_magenta, 0xFFEC4899.toInt())
)

internal data class QuickTargetSwatch(
    val targetHue: Float,
    val deltaSat: Float = 0.08f,
    val deltaLum: Float = 0f,
    val displayColor: Color
)

internal val QUICK_TARGET_SWATCHES = listOf(
    QuickTargetSwatch(282f, 0.12f, 0.02f, Color(0xFF9333EA)), // Royal Purple
    QuickTargetSwatch(224f, 0.14f, 0.02f, Color(0xFF2563EB)), // Cobalt Blue
    QuickTargetSwatch(184f, 0.10f, 0.04f, Color(0xFF06B6D4)), // Turquoise
    QuickTargetSwatch(146f, 0.10f, 0.00f, Color(0xFF10B981)), // Emerald
    QuickTargetSwatch(44f, 0.14f, 0.08f, Color(0xFFF59E0B)),  // Golden Amber
    QuickTargetSwatch(16f, 0.12f, 0.04f, Color(0xFFF97316)),  // Sunset Orange
    QuickTargetSwatch(332f, 0.14f, 0.05f, Color(0xFFEC4899)), // Hot Pink
    QuickTargetSwatch(356f, 0.12f, 0.00f, Color(0xFFE11D48))  // Crimson Red
)

internal fun shortestHueDelta(fromHue: Float, toHue: Float): Float {
    var d = ((toHue - fromHue) % 360f + 540f) % 360f - 180f
    if (d < -180f) d += 360f
    return d.coerceIn(-180f, 180f)
}

internal fun normalizedHue(hue: Float): Float = ((hue % 360f) + 360f) % 360f

internal fun hslToArgbInt(hDeg: Float, s: Float, l: Float): Int {
    val h = normalizedHue(hDeg) / 360f
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h * 6f) % 2f - 1f))
    val m = l - c * 0.5f
    val (r1, g1, b1) = when {
        h < 1f / 6f -> Triple(c, x, 0f)
        h < 2f / 6f -> Triple(x, c, 0f)
        h < 3f / 6f -> Triple(0f, c, x)
        h < 4f / 6f -> Triple(0f, x, c)
        h < 5f / 6f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private var cachedColorTableImageBitmap: ImageBitmap? = null

private fun getContinuousColorTableBitmap(): ImageBitmap {
    cachedColorTableImageBitmap?.let { return it }
    val w = 240
    val h = 72
    val pixels = IntArray(w * h)
    for (y in 0 until h) {
        val ny = y.toFloat() / (h - 1).coerceAtLeast(1)
        // Top = bright pastel (L=0.80), Middle = pure vibrant (L=0.50), Bottom = deep dark (L=0.20)
        val lightness = (0.80f - ny * 0.60f).coerceIn(0.18f, 0.84f)
        val sat = (0.94f - abs(ny - 0.5f) * 0.16f).coerceIn(0.76f, 0.96f)
        val rowOffset = y * w
        for (x in 0 until w) {
            val hue = (x.toFloat() / (w - 1).coerceAtLeast(1)) * 360f
            pixels[rowOffset + x] = hslToArgbInt(hue, sat, lightness)
        }
    }
    val bmp = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    val img = bmp.asImageBitmap()
    cachedColorTableImageBitmap = img
    return img
}

/**
 * Kesintisiz 2D Renk Tablosu (Continuous Hue × Tone Spectrum Pad)
 * X ekseni: 0°..360° kesintisiz hedef renk tonu (parmağını nereye koyarsan obje doğrudan O renge döner)
 * Y ekseni: Üst açık/pastel, orta saf canlı, alt koyu/derin ton (deltaLum -0.50..+0.50)
 */
@Composable
internal fun ContinuousColorTablePad(
    targetedColor: TargetedColorConfig,
    enabled: Boolean = true,
    padHeight: Dp = 92.dp,
    showQuickSwatches: Boolean = true,
    onDraggingChange: (Boolean) -> Unit = {},
    onUserInteract: () -> Unit = {},
    onToggleColorPop: (() -> Unit)? = null,
    onResetAll: (() -> Unit)? = null,
    onColorTransformChange: (deltaHue: Float, deltaSat: Float, deltaLum: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val spectrumBitmap = remember { getContinuousColorTableBitmap() }
    var isDragging by remember { mutableStateOf(false) }

    val latestConfig by rememberUpdatedState(targetedColor)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnInteract by rememberUpdatedState(onUserInteract)
    val latestOnChange by rememberUpdatedState(onColorTransformChange)

    val sourceHueNorm = normalizedHue(targetedColor.targetHue) / 360f
    val currentTargetHue = normalizedHue(targetedColor.targetHue + targetedColor.deltaHue)
    val thumbXNorm = (currentTargetHue / 360f).coerceIn(0f, 1f)
    val thumbYNorm = (0.5f - (targetedColor.deltaLum / 1.0f)).coerceIn(0.04f, 0.96f)
    val isDesaturated = targetedColor.deltaSat <= -0.85f
    val isColorPop = targetedColor.colorPop

    val thumbColor = remember(currentTargetHue, targetedColor.deltaLum, targetedColor.deltaSat) {
        if (targetedColor.deltaSat <= -0.85f) {
            Color(0xFFCBD5E1)
        } else {
            val l = (0.50f + targetedColor.deltaLum * 0.48f).coerceIn(0.22f, 0.82f)
            Color(hslToArgbInt(currentTargetHue, 0.94f, l))
        }
    }

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 10.dp,
        animationSpec = tween(120),
        label = "colorTableThumbR"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(padHeight)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (isDragging) 1.5.dp else 1.dp,
                    color = if (isDragging) thumbColor else Color.White.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(12.dp)
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture
                        latestOnInteract()
                        isDragging = true
                        latestOnDrag(true)
                        var lastSnappedOrigin = false

                        fun applyPosition(pos: Offset) {
                            val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val pickedTargetHue = nx * 360f
                            val rawDeltaHue = shortestHueDelta(latestConfig.targetHue, pickedTargetHue)
                            val snapOrigin = abs(rawDeltaHue) < 4.5f && abs(ny - 0.5f) < 0.10f
                            if (snapOrigin && !lastSnappedOrigin) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            lastSnappedOrigin = snapOrigin
                            val finalDeltaHue = if (snapOrigin) 0f else rawDeltaHue
                            val finalDeltaLum = if (snapOrigin) 0f else ((0.5f - ny) * 1.0f).coerceIn(-0.50f, 0.50f)
                            val nextSat = if (latestConfig.deltaSat <= -0.80f) 0.08f else latestConfig.deltaSat
                            latestOnChange(finalDeltaHue, nextSat, finalDeltaLum)
                        }

                        applyPosition(down.position)
                        down.consume()

                        drag(down.id) { change ->
                            applyPosition(change.position)
                            change.consume()
                        }

                        isDragging = false
                        latestOnDrag(false)
                    }
                }
        ) {
            Image(
                bitmap = spectrumBitmap,
                contentDescription = stringResource(R.string.color_table_mode_pad),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Kaynak (orijinal) rengin ince dikey referans çizgisi
                val origX = sourceHueNorm * w
                drawLine(
                    color = Color.White.copy(alpha = 0.55f),
                    start = Offset(origX, 4.dp.toPx()),
                    end = Offset(origX, h - 4.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.65f),
                    radius = 4.dp.toPx(),
                    center = Offset(origX, h * 0.5f)
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.6.dp.toPx(),
                    center = Offset(origX, h * 0.5f)
                )

                // Aktif hedef renk imleci (parlak çift halkalı reticle)
                val cx = thumbXNorm * w
                val cy = thumbYNorm * h
                val rPx = thumbRadiusDp.toPx()
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = rPx + 2.5.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = thumbColor,
                    radius = rPx,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = rPx,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
        }

        if (showQuickSwatches) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Tek tık Color Pop / Tek Renk (seçili renk canlı kalır, arka plan dramatik S&B olur!)
                    if (onToggleColorPop != null) {
                        item(key = "sw_color_pop") {
                            Row(
                                modifier = Modifier
                                    .height(23.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (isColorPop) IrPalette.IrTeal else Color.White.copy(alpha = 0.12f)
                                    )
                                    .border(
                                        width = if (isColorPop) 1.2.dp else 1.dp,
                                        color = if (isColorPop) Color.White else IrPalette.IrTeal.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(50)
                                    )
                                    .clickable(enabled = enabled) {
                                        onUserInteract()
                                        onToggleColorPop()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isColorPop) Color.Black else thumbColor)
                                        .border(0.8.dp, if (isColorPop) Color.White else Color.White.copy(alpha = 0.85f), CircleShape)
                                )
                                Text(
                                    text = stringResource(R.string.color_pop_label),
                                    color = if (isColorPop) Color.Black else IrPalette.IrTeal,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    items(QUICK_TARGET_SWATCHES, key = { "sw_${it.targetHue}" }) { swatch ->
                        val dist = abs(shortestHueDelta(currentTargetHue, swatch.targetHue))
                        val isSelected = !isDesaturated && dist < 14f && abs(targetedColor.deltaHue) > 2f
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 24.dp else 21.dp)
                                .clip(CircleShape)
                                .background(swatch.displayColor)
                                .border(
                                    width = if (isSelected) 2.2.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clickable(enabled = enabled) {
                                    onUserInteract()
                                    val dHue = shortestHueDelta(targetedColor.targetHue, swatch.targetHue)
                                    onColorTransformChange(dHue, swatch.deltaSat, swatch.deltaLum)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                        )
                    }
                    // Tek tık S&B / Renksiz (seçili objeyi gümüş/siyah-beyaz yapar)
                    item(key = "sw_bw") {
                        Box(
                            modifier = Modifier
                                .height(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isDesaturated) Color.White else Color.White.copy(alpha = 0.12f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isDesaturated) Color.White else Color.White.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(50)
                                )
                                .clickable(enabled = enabled) {
                                    onUserInteract()
                                    if (isDesaturated) {
                                        onColorTransformChange(targetedColor.deltaHue, 0f, targetedColor.deltaLum)
                                    } else {
                                        onColorTransformChange(0f, -1.0f, 0f)
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.color_table_desaturate),
                                color = if (isDesaturated) Color.Black else IrPalette.TextPrimary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Hızlı sıfırlama (orijinal renge dön)
                val isChanged = isColorPop || abs(targetedColor.deltaHue) > 1f || abs(targetedColor.deltaSat) > 0.02f || abs(targetedColor.deltaLum) > 0.02f
                if (isChanged) {
                    Box(
                        modifier = Modifier
                            .height(22.dp)
                            .clip(RoundedCornerShape(50))
                            .background(IrPalette.IrCoral.copy(alpha = 0.18f))
                            .border(0.8.dp, IrPalette.IrCoral.copy(alpha = 0.65f), RoundedCornerShape(50))
                            .clickable(enabled = enabled) {
                                onUserInteract()
                                if (onResetAll != null) {
                                    onResetAll()
                                } else {
                                    onColorTransformChange(0f, 0f, 0f)
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_reset_band),
                            color = IrPalette.IrCoral,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 4. MOD (CANLI RENK DEĞİŞTİR) KAMERA KONTROL PANELİ
 * Kullanıcıyı alt menülere gömmeden doğrudan pipet + kesintisiz renk tablosu sunar.
 */
@Composable
internal fun ColorSwapCameraDeck(
    targetedColor: TargetedColorConfig,
    colorZones: ColorZonesConfig = ColorZonesConfig(),
    hueBins: FloatArray = FloatArray(0),
    activeSlotIndex: Int = 0,
    smartPipetteMode: SmartPipetteMode = SmartPipetteMode.PICK,
    isColorPipetteActive: Boolean,
    isMaskPreviewActive: Boolean = false,
    isDeckCollapsed: Boolean,
    deckBgAlpha: Float,
    ghostChromeAlpha: Float,
    cameraReady: Boolean,
    onToggleCollapse: () -> Unit,
    onActivatePipette: () -> Unit,
    onQuickSelectSource: (QuickSourceColor) -> Unit,
    onUpdateTargetedColor: (TargetedColorConfig) -> Unit,
    onUpdateColorZones: (ColorZonesConfig) -> Unit = {},
    onSelectSlot: (Int) -> Unit = {},
    onSelectPipetteMode: (SmartPipetteMode) -> Unit = {},
    onMaskPreviewChange: (Boolean) -> Unit = {},
    onDraggingChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var controlStyle by remember { mutableStateOf(PipetteControlStyle.TABLE) }
    var activeSubSlider by remember { mutableStateOf(PointColorSubSlider.TON) }
    var isColorSwapProEnabled by remember { mutableStateOf(false) }
    var isFineRangeExpanded by remember { mutableStateOf(false) }

    val safeSlotIdx = activeSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(targetedColor) - 1).coerceAtLeast(0))
    val activeSlot = MultiSlotColorHelper.getSlot(targetedColor, safeSlotIdx)
    fun updateActiveSlot(updated: TargetedColorConfig) {
        onUpdateTargetedColor(MultiSlotColorHelper.updateSlot(targetedColor, safeSlotIdx, updated))
    }

    LaunchedEffect(targetedColor.isActive) {
        if (!targetedColor.isActive) {
            isFineRangeExpanded = false
            onMaskPreviewChange(false)
            onSelectSlot(0)
            onSelectPipetteMode(SmartPipetteMode.PICK)
        }
    }

    LaunchedEffect(isColorSwapProEnabled) {
        if (!isColorSwapProEnabled) {
            isFineRangeExpanded = false
            onMaskPreviewChange(false)
            onSelectSlot(0)
            onSelectPipetteMode(SmartPipetteMode.PICK)
            if (controlStyle == PipetteControlStyle.ZONES) {
                controlStyle = PipetteControlStyle.TABLE
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(IrPalette.HudGlass.copy(alpha = deckBgAlpha))
            .border(
                width = 0.9.dp,
                color = IrPalette.IrTeal.copy(alpha = if (deckBgAlpha < 0.3f) 0.12f else 0.38f),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!targetedColor.isActive) {
            // Henüz renk seçilmediyse: Net 1-dokunuş çağrı + PRO anahtarı + hızlı kaynak renk noktaları
            Row(
                modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ActionPillButton(
                    label = if (isColorPipetteActive) stringResource(R.string.action_color_pipette_active) else stringResource(R.string.action_color_pipette),
                    selected = isColorPipetteActive,
                    accentColor = IrPalette.IrTeal,
                    enabled = cameraReady,
                    modifier = Modifier.weight(1f),
                    leadingIcon = { tint -> PipetteIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                    onClick = onActivatePipette
                )

                val hasActiveProTweaks = colorZones.isModified
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            when {
                                isColorSwapProEnabled -> IrPalette.IrAmber
                                hasActiveProTweaks -> IrPalette.IrAmber.copy(alpha = 0.22f)
                                else -> Color.White.copy(alpha = 0.09f)
                            }
                        )
                        .border(
                            width = 0.8.dp,
                            color = if (isColorSwapProEnabled || hasActiveProTweaks) IrPalette.IrAmber else Color.White.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(enabled = cameraReady) {
                            isColorSwapProEnabled = !isColorSwapProEnabled
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.color_swap_pro_toggle),
                        color = if (isColorSwapProEnabled) Color.Black else IrPalette.IrAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            AnimatedVisibility(visible = !isDeckCollapsed) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AnimatedVisibility(visible = isColorSwapProEnabled) {
                        ColorZonesCurveEditor(
                            colorZones = colorZones,
                            hueBins = hueBins,
                            enabled = cameraReady,
                            onUpdateColorZones = onUpdateColorZones,
                            onDraggingChange = onDraggingChange
                        )
                    }
                    Text(
                        text = stringResource(R.string.color_swap_pick_prompt),
                        color = IrPalette.TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.color_swap_quick_source),
                            color = IrPalette.TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(QUICK_SOURCE_COLORS, key = { "src_${it.hue}" }) { src ->
                                Row(
                                    modifier = Modifier
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .border(0.8.dp, Color(src.previewColorInt).copy(alpha = 0.65f), RoundedCornerShape(50))
                                        .clickable(enabled = cameraReady) {
                                            onQuickSelectSource(src)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Color(src.previewColorInt))
                                            .border(0.6.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                    )
                                    Text(
                                        text = stringResource(src.labelRes),
                                        color = IrPalette.TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Renk seçildi: Üstte kaynak → hedef rozeti + aralık seçimi + pipet + daraltma
            val shiftedHue = normalizedHue(targetedColor.targetHue + targetedColor.deltaHue)
            val hasShift = abs(targetedColor.deltaHue) > 1f || targetedColor.deltaSat <= -0.85f

            Row(
                modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(targetedColor.previewColorInt))
                            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                    )
                    if (hasShift) {
                        val targetDotColor = if (targetedColor.deltaSat <= -0.85f) {
                            Color(0xFFCBD5E1)
                        } else {
                            Color(hslToArgbInt(shiftedHue, 0.92f, (0.50f + targetedColor.deltaLum * 0.45f).coerceIn(0.24f, 0.80f)))
                        }
                        Text("→", color = IrPalette.TextSecondary, fontSize = 10.sp)
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(targetDotColor)
                                .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                        )
                    }
                    Text(
                        text = when {
                            targetedColor.colorPop && hasShift && targetedColor.deltaSat > -0.85f ->
                                "${stringResource(R.string.color_pop_label)} · ${getHueName(context, shiftedHue)}"
                            targetedColor.colorPop ->
                                "${stringResource(R.string.color_pop_label)} · ${getHueName(context, targetedColor.targetHue)}"
                            targetedColor.deltaSat <= -0.85f ->
                                stringResource(R.string.color_table_desaturate)
                            hasShift ->
                                getHueName(context, shiftedHue)
                            else ->
                                getHueName(context, targetedColor.targetHue)
                        },
                        color = IrPalette.IrTeal,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ParametricMaskPresetChips(
                        targetedColor = activeSlot,
                        isFineExpanded = isFineRangeExpanded,
                        showFineToggle = isColorSwapProEnabled,
                        accentColor = IrPalette.IrTeal,
                        onSelectPreset = { w, f ->
                            updateActiveSlot(activeSlot.withSymmetricHuePreset(w, f))
                        },
                        onToggleFine = {
                            isFineRangeExpanded = !isFineRangeExpanded
                            if (!isFineRangeExpanded) onMaskPreviewChange(false)
                        }
                    )

                    val hasProExtras = targetedColor.hasCustomMask || targetedColor.hasProModifiers || colorZones.isModified
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    isColorSwapProEnabled -> IrPalette.IrAmber
                                    hasProExtras -> IrPalette.IrAmber.copy(alpha = 0.22f)
                                    else -> IrPalette.SurfaceSubtle
                                }
                            )
                            .border(
                                width = if (isColorSwapProEnabled || hasProExtras) 0.7.dp else 0.dp,
                                color = if (isColorSwapProEnabled || hasProExtras) IrPalette.IrAmber else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable(enabled = cameraReady) {
                                isColorSwapProEnabled = !isColorSwapProEnabled
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 5.5.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.color_swap_pro_toggle),
                            color = if (isColorSwapProEnabled) Color.Black else IrPalette.IrAmber,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(IrPalette.IrTeal.copy(alpha = 0.18f))
                            .border(0.7.dp, IrPalette.IrTeal.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .clickable(enabled = cameraReady, onClick = onActivatePipette)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        PipetteIcon(tint = IrPalette.IrTeal, modifier = Modifier.size(12.dp))
                    }

                    Text(
                        text = stringResource(R.string.action_remove),
                        color = IrPalette.IrCoral,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                isFineRangeExpanded = false
                                onMaskPreviewChange(false)
                                onSelectSlot(0)
                                onUpdateTargetedColor(TargetedColorConfig())
                            }
                            .padding(horizontal = 4.dp, vertical = 3.dp)
                    )

                    val chevRot by animateFloatAsState(
                        targetValue = if (isDeckCollapsed) 180f else 0f,
                        animationSpec = tween(200),
                        label = "csChevRot"
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onToggleCollapse),
                        contentAlignment = Alignment.Center
                    ) {
                        ChevronIcon(
                            tint = IrPalette.TextPrimary,
                            modifier = Modifier.size(11.dp).rotate(chevRot)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !isDeckCollapsed) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnimatedVisibility(visible = isColorSwapProEnabled) {
                        ProPhase3SlotsAndToolsBar(
                            rootConfig = targetedColor,
                            activeSlotIndex = safeSlotIdx,
                            pipetteMode = smartPipetteMode,
                            enabled = cameraReady,
                            onSelectSlot = onSelectSlot,
                            onAddSlot = {
                                val (nextRoot, newIdx) = MultiSlotColorHelper.addSlot(targetedColor)
                                onUpdateTargetedColor(nextRoot)
                                onSelectSlot(newIdx)
                            },
                            onRemoveSlot = { idx ->
                                val (nextRoot, nextIdx) = MultiSlotColorHelper.removeSlot(targetedColor, idx)
                                onUpdateTargetedColor(nextRoot)
                                onSelectSlot(nextIdx)
                            },
                            onTogglePerceptual = {
                                updateActiveSlot(activeSlot.copy(perceptualMode = !activeSlot.perceptualMode))
                            },
                            onSelectPipetteMode = { mode ->
                                onSelectPipetteMode(mode)
                                if (mode != SmartPipetteMode.PICK) onActivatePipette()
                            }
                        )
                    }

                    AnimatedVisibility(visible = isColorSwapProEnabled && isFineRangeExpanded) {
                        ParametricMaskEditor(
                            targetedColor = activeSlot,
                            hueBins = hueBins,
                            enabled = cameraReady,
                            isMaskPreviewActive = isMaskPreviewActive,
                            onMaskPreviewChange = onMaskPreviewChange,
                            onUpdateTargetedColor = ::updateActiveSlot,
                            onDraggingChange = onDraggingChange
                        )
                    }

                    AnimatedVisibility(visible = isColorSwapProEnabled) {
                        ProColorSwapModifiersRow(
                            targetedColor = activeSlot,
                            enabled = cameraReady,
                            onDraggingChange = onDraggingChange,
                            onUpdateTargetedColor = ::updateActiveSlot
                        )
                    }

                    val styleOptions = if (isColorSwapProEnabled) {
                        listOf(
                            PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                            PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders),
                            PipetteControlStyle.ZONES to stringResource(R.string.color_table_mode_zones)
                        )
                    } else {
                        listOf(
                            PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                            PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders)
                        )
                    }
                    SegmentedChoiceRow(
                        options = styleOptions,
                        selected = controlStyle,
                        enabled = cameraReady,
                        modifier = Modifier.alpha(ghostChromeAlpha),
                        onSelect = { controlStyle = it }
                    )

                    when (controlStyle) {
                        PipetteControlStyle.ZONES -> {
                            ColorZonesCurveEditor(
                                colorZones = colorZones,
                                hueBins = hueBins,
                                enabled = cameraReady,
                                onUpdateColorZones = onUpdateColorZones,
                                onDraggingChange = onDraggingChange
                            )
                        }
                        PipetteControlStyle.TABLE -> {
                            ContinuousColorTablePad(
                                targetedColor = activeSlot,
                                enabled = cameraReady,
                                padHeight = 88.dp,
                                showQuickSwatches = true,
                                onDraggingChange = onDraggingChange,
                                onToggleColorPop = {
                                    val nextPop = !activeSlot.colorPop
                                    val nextSat = if (nextPop && activeSlot.deltaSat <= -0.80f) 0f else activeSlot.deltaSat
                                    updateActiveSlot(
                                        activeSlot.copy(
                                            colorPop = nextPop,
                                            deltaSat = nextSat
                                        )
                                    )
                                },
                                onResetAll = {
                                    updateActiveSlot(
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
                                    updateActiveSlot(
                                        activeSlot.copy(
                                            deltaHue = dHue,
                                            deltaSat = dSat,
                                            deltaLum = dLum,
                                            colorPop = if (clearPop) false else activeSlot.colorPop
                                        )
                                    )
                                }
                            )
                        }
                        PipetteControlStyle.SLIDERS -> {
                        SegmentedChoiceRow(
                            options = listOf(
                                PointColorSubSlider.TON to "${stringResource(R.string.sub_tint)} · ${formatSigned(targetedColor.deltaHue)}°",
                                PointColorSubSlider.DOYGUNLUK to "${stringResource(R.string.sub_sat_short)} · ${formatSigned(targetedColor.deltaSat * 100f)}%",
                                PointColorSubSlider.PARLAKLIK to "${stringResource(R.string.sub_lum_short)} · ${formatSigned(targetedColor.deltaLum * 100f)}%"
                            ),
                            selected = activeSubSlider,
                            enabled = cameraReady,
                            modifier = Modifier.alpha(ghostChromeAlpha),
                            onSelect = { activeSubSlider = it }
                        )
                        when (activeSubSlider) {
                            PointColorSubSlider.TON -> {
                                val spectrum = remember(targetedColor.targetHue) {
                                    List(9) { idx ->
                                        val h = normalizedHue(targetedColor.targetHue - 180f + idx * 45f)
                                        Color.hsv(h, 0.88f, 0.96f)
                                    }
                                }
                                ProGradientSliderRow(
                                    label = stringResource(R.string.slider_point_hue),
                                    valueBadge = "${formatSigned(targetedColor.deltaHue)}°",
                                    isModified = abs(targetedColor.deltaHue) > 0.5f,
                                    value = targetedColor.deltaHue,
                                    defaultValue = 0f,
                                    snapTolerance = 5f,
                                    valueRange = -180f..180f,
                                    enabled = cameraReady,
                                    gradient = Brush.horizontalGradient(spectrum),
                                    onDraggingChange = onDraggingChange,
                                    onStepMinus = { onUpdateTargetedColor(targetedColor.copy(deltaHue = (targetedColor.deltaHue - 10f).coerceIn(-180f, 180f))) },
                                    onStepPlus = { onUpdateTargetedColor(targetedColor.copy(deltaHue = (targetedColor.deltaHue + 10f).coerceIn(-180f, 180f))) },
                                    onReset = { onUpdateTargetedColor(targetedColor.copy(deltaHue = 0f)) },
                                    onValueChange = { onUpdateTargetedColor(targetedColor.copy(deltaHue = it)) }
                                )
                            }
                            PointColorSubSlider.DOYGUNLUK -> ProGradientSliderRow(
                                label = stringResource(R.string.slider_point_sat),
                                valueBadge = "${formatSigned(targetedColor.deltaSat * 100f)}%",
                                isModified = abs(targetedColor.deltaSat) > 0.02f,
                                value = targetedColor.deltaSat,
                                defaultValue = 0f,
                                snapTolerance = 0.05f,
                                valueRange = -1f..1f,
                                enabled = cameraReady,
                                gradient = Brush.horizontalGradient(listOf(Color(0xFF64748B), Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF4444))),
                                onDraggingChange = onDraggingChange,
                                onStepMinus = { onUpdateTargetedColor(targetedColor.copy(deltaSat = (targetedColor.deltaSat - 0.05f).coerceIn(-1f, 1f))) },
                                onStepPlus = { onUpdateTargetedColor(targetedColor.copy(deltaSat = (targetedColor.deltaSat + 0.05f).coerceIn(-1f, 1f))) },
                                onReset = { onUpdateTargetedColor(targetedColor.copy(deltaSat = 0f)) },
                                onValueChange = { onUpdateTargetedColor(targetedColor.copy(deltaSat = it)) }
                            )
                            PointColorSubSlider.PARLAKLIK -> ProGradientSliderRow(
                                label = stringResource(R.string.slider_point_lum),
                                valueBadge = "${formatSigned(targetedColor.deltaLum * 100f)}%",
                                isModified = abs(targetedColor.deltaLum) > 0.02f,
                                value = targetedColor.deltaLum,
                                defaultValue = 0f,
                                snapTolerance = 0.05f,
                                valueRange = -1f..1f,
                                enabled = cameraReady,
                                gradient = Brush.horizontalGradient(listOf(Color(0xFF334155), Color.White)),
                                onDraggingChange = onDraggingChange,
                                onStepMinus = { onUpdateTargetedColor(targetedColor.copy(deltaLum = (targetedColor.deltaLum - 0.05f).coerceIn(-1f, 1f))) },
                                onStepPlus = { onUpdateTargetedColor(targetedColor.copy(deltaLum = (targetedColor.deltaLum + 0.05f).coerceIn(-1f, 1f))) },
                                onReset = { onUpdateTargetedColor(targetedColor.copy(deltaLum = 0f)) },
                                onValueChange = { onUpdateTargetedColor(targetedColor.copy(deltaLum = it)) }
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}

/**
 * İLK AÇILIŞ İNTERAKTİF RENK DEĞİŞTİRME & TEŞVİK SAYFASI
 * Kullanıcı uygulamayı açtığı ilk saniyede gerçek kırmızı gül fotoğrafını
 * ten rengini ve yeşil yaprakları bozmadan canlı olarak renklendirebilir.
 */
@Composable
internal fun ColorSwapShowcaseScreen(
    activeLanguage: AppLanguage,
    onOpenLanguageDialog: () -> Unit,
    onStartLiveCamera: () -> Unit,
    onStartPickPhoto: () -> Unit,
    onOpenAllModes: () -> Unit
) {
    val context = LocalContext.current
    val baseDemoBitmap = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.mode_color_swap)
    }
    val legacySmallBitmap = remember(baseDemoBitmap) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && baseDemoBitmap != null) {
            val w = 480
            val h = (baseDemoBitmap.height * w / baseDemoBitmap.width.coerceAtLeast(1)).coerceIn(180, 360)
            Bitmap.createScaledBitmap(baseDemoBitmap, w, h, true)
        } else {
            null
        }
    }

    // Kırmızı güllere kilitli hassas hedef (ten rengini ve yeşil yaprakları korur)
    val baseRedTarget = remember {
        TargetedColorConfig(
            targetHue = 354f,
            targetSat = 0.88f,
            targetLum = 0.42f,
            deltaHue = -74f, // İlk karede göz alıcı mor gül
            deltaSat = 0.10f,
            deltaLum = 0.02f,
            hueWidth = 14f,
            hueFeather = 12f,
            isActive = true,
            previewColorInt = 0xFFD90429.toInt()
        )
    }

    var demoTargetedColor by remember { mutableStateOf(baseRedTarget) }
    var userInteracted by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var demoImageViewRef by remember { mutableStateOf<ImageView?>(null) }
    var legacyRenderedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Kullanıcı dokunana kadar canlı renk geçişi önizlemesiyle merak uyandır
    LaunchedEffect(userInteracted) {
        if (userInteracted) return@LaunchedEffect
        val keyTargets = listOf(282f, 224f, 184f, 44f, 332f)
        var stepIdx = 0
        delay(550)
        while (!userInteracted) {
            val fromHue = keyTargets[stepIdx % keyTargets.size]
            val toHue = keyTargets[(stepIdx + 1) % keyTargets.size]
            val steps = 28
            for (s in 0..steps) {
                if (userInteracted) break
                val t = s.toFloat() / steps
                val smoothT = 0.5f - 0.5f * cos(t * Math.PI).toFloat()
                val diff = shortestHueDelta(fromHue, toHue)
                val curHue = normalizedHue(fromHue + diff * smoothT)
                demoTargetedColor = baseRedTarget.copy(
                    deltaHue = shortestHueDelta(baseRedTarget.targetHue, curHue),
                    deltaSat = 0.12f,
                    deltaLum = 0.02f
                )
                delay(42)
            }
            if (!userInteracted) delay(650)
            stepIdx++
        }
    }

    val demoEditConfig = remember(demoTargetedColor) {
        PhotoEditConfig(targetedColor = demoTargetedColor)
    }

    // Android 13+ GPU Shader canlı güncelleme
    LaunchedEffect(demoEditConfig, isComparingOriginal, demoImageViewRef) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            updateEditorImageViewShader(
                view = demoImageViewRef,
                config = demoEditConfig,
                bypass = isComparingOriginal
            )
        }
    }

    // Android 7-12 CPU fallback canlı güncelleme
    LaunchedEffect(demoTargetedColor, isComparingOriginal, legacySmallBitmap) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val src = legacySmallBitmap ?: return@LaunchedEffect
            if (isComparingOriginal) {
                legacyRenderedBitmap = null
            } else {
                delay(24)
                val rendered = withContext(Dispatchers.Default) {
                    val copy = src.copy(Bitmap.Config.ARGB_8888, true)
                    applyTargetedHslToBitmap(
                        bitmap = copy,
                        config = demoTargetedColor,
                        colorBands = ColorBandsConfig(),
                        channelSwap = false,
                        lookGrade = LookGradeParams()
                    )
                }
                legacyRenderedBitmap = rendered
            }
        }
    }

    val liveTargetHue = normalizedHue(demoTargetedColor.targetHue + demoTargetedColor.deltaHue)
    val liveAccentColor by animateColorAsState(
        targetValue = if (demoTargetedColor.deltaSat <= -0.85f) {
            IrPalette.IrTeal
        } else {
            Color(hslToArgbInt(liveTargetHue, 0.88f, 0.56f))
        },
        animationSpec = tween(160),
        label = "showcaseAccent"
    )

    val pulseTransition = rememberInfiniteTransition(label = "hintPulse")
    val hintAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "hintAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IrPalette.VoidBlack)
            .background(
                Brush.verticalGradient(
                    listOf(
                        liveAccentColor.copy(alpha = 0.22f),
                        Color(0xFF060910),
                        IrPalette.VoidBlack
                    )
                )
            )
            .pointerInput(Unit) {}
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1) Üst Satır: SpectraS + Yeni Rozet + Dil Seçici
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "SpectraS",
                        color = IrPalette.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(liveAccentColor.copy(alpha = 0.20f))
                            .border(0.9.dp, liveAccentColor.copy(alpha = 0.75f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.showcase_badge),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(IrPalette.HudCard)
                        .border(1.dp, IrPalette.BorderBright, RoundedCornerShape(50))
                        .clickable(onClick = onOpenLanguageDialog)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    GlobeIcon(tint = IrPalette.IrCyan, modifier = Modifier.size(13.dp))
                    Text(
                        text = activeLanguage.shortCode,
                        color = IrPalette.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // 2) Etkileyici Başlık & Alt Metin
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.showcase_title),
                    color = IrPalette.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 26.sp
                )
                Text(
                    text = stringResource(R.string.showcase_subtitle),
                    color = IrPalette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            // 3) CANLI İNTERAKTİF DEMO KARTI (Kırmızı gül anında değişiyor!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(IrPalette.HudCard)
                    .border(1.2.dp, liveAccentColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9.4f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color.Black)
                ) {
                    val bmpToShow = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !isComparingOriginal) {
                        legacyRenderedBitmap ?: legacySmallBitmap ?: baseDemoBitmap
                    } else {
                        baseDemoBitmap
                    }

                    if (bmpToShow != null) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                ImageView(ctx).apply {
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    setImageBitmap(bmpToShow)
                                    demoImageViewRef = this
                                }
                            },
                            update = { iv ->
                                if (demoImageViewRef !== iv) demoImageViewRef = iv
                                if (!bmpToShow.isRecycled) iv.setImageBitmap(bmpToShow)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    updateEditorImageViewShader(iv, demoEditConfig, isComparingOriginal)
                                }
                            },
                            onRelease = { iv ->
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    iv.setRenderEffect(null)
                                }
                                iv.setImageBitmap(null)
                                if (demoImageViewRef === iv) demoImageViewRef = null
                            }
                        )
                    }

                    // Sol üst: Canlı renk dönüşüm rozeti (🔴 → 🟣 Mor)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xCC06080D))
                            .border(0.9.dp, liveAccentColor.copy(alpha = 0.75f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD90429))
                                .border(1.dp, Color.White, CircleShape)
                        )
                        Text("→", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(if (isComparingOriginal) Color(0xFFD90429) else liveAccentColor)
                                .border(1.dp, Color.White, CircleShape)
                        )
                        Text(
                            text = when {
                                isComparingOriginal -> stringResource(R.string.action_compare)
                                demoTargetedColor.colorPop -> "${stringResource(R.string.color_pop_label)} · ${getHueName(context, liveTargetHue)}"
                                demoTargetedColor.deltaSat <= -0.85f -> stringResource(R.string.color_table_desaturate)
                                else -> getHueName(context, liveTargetHue)
                            },
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // Sağ üst: Basılı tut Orijinal karşılaştırma düğmesi
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (isComparingOriginal) IrPalette.IrAmber else Color(0xCC06080D))
                            .border(0.9.dp, if (isComparingOriginal) IrPalette.IrAmber else Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    isComparingOriginal = true
                                    down.consume()
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.all { !it.pressed }) break
                                    }
                                    isComparingOriginal = false
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CompareEyeIcon(
                                tint = if (isComparingOriginal) Color.Black else Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_compare),
                                color = if (isComparingOriginal) Color.Black else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Kullanıcıyı renk tablosuna dokunmaya teşvik eden yönlendirme satırı
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.showcase_drag_hint),
                        color = if (userInteracted) IrPalette.TextSecondary else liveAccentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.alpha(if (userInteracted) 1f else hintAlpha)
                    )
                }

                // KESİNTİSİZ RENK TABLOSU DOĞRUDAN AÇILIŞ SAYFASINDA!
                ContinuousColorTablePad(
                    targetedColor = demoTargetedColor,
                    enabled = true,
                    padHeight = 96.dp,
                    showQuickSwatches = true,
                    onUserInteract = { userInteracted = true },
                    onToggleColorPop = {
                        val nextPop = !demoTargetedColor.colorPop
                        val nextSat = if (nextPop && demoTargetedColor.deltaSat <= -0.80f) 0.08f else demoTargetedColor.deltaSat
                        demoTargetedColor = demoTargetedColor.copy(
                            colorPop = nextPop,
                            deltaSat = nextSat
                        )
                    },
                    onResetAll = {
                        demoTargetedColor = baseRedTarget.copy(
                            deltaHue = 0f,
                            deltaSat = 0f,
                            deltaLum = 0f,
                            colorPop = false
                        )
                    },
                    onColorTransformChange = { dHue, dSat, dLum ->
                        val clearPop = dSat <= -0.85f && demoTargetedColor.colorPop
                        demoTargetedColor = demoTargetedColor.copy(
                            deltaHue = dHue,
                            deltaSat = dSat,
                            deltaLum = dLum,
                            colorPop = if (clearPop) false else demoTargetedColor.colorPop
                        )
                    }
                )
            }

            // 4) İlham Veren Kullanım Alanı Çipleri
            val ideaTags = listOf(
                R.string.showcase_idea_outfit to Color(0xFFEC4899),
                R.string.showcase_idea_car to Color(0xFF38BDF8),
                R.string.showcase_idea_flower to Color(0xFFA855F7),
                R.string.showcase_idea_eyes to Color(0xFF2DD4BF)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(ideaTags, key = { it.first }) { (resId, tint) ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(tint.copy(alpha = 0.13f))
                            .border(0.8.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(tint)
                        )
                        Text(
                            text = stringResource(resId),
                            color = IrPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = false))

            // 5) Ana ve İkincil Hemen Başla Aksiyonları
            Button(
                onClick = onStartLiveCamera,
                colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrTeal),
                shape = RoundedCornerShape(15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PipetteIcon(tint = Color.Black, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.showcase_cta_camera),
                        color = Color.Black,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onStartPickPhoto,
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.IrCyan.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GalleryIcon(tint = IrPalette.IrCyan, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.showcase_cta_photo),
                            color = IrPalette.IrCyan,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenAllModes,
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.BorderBright),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = stringResource(R.string.showcase_cta_modes),
                        color = IrPalette.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
