@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.runtime.Immutable

internal enum class PipetteControlStyle { TABLE, SLIDERS, ZONES }

@Immutable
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

@Immutable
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
    padHeight: Dp = 74.dp,
    showQuickSwatches: Boolean = true,
    onDraggingChange: (Boolean) -> Unit = {},
    onUserInteract: () -> Unit = {},
    onToggleColorPop: (() -> Unit)? = null,
    onResetAll: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    onColorTransformChange: (deltaHue: Float, deltaSat: Float, deltaLum: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scrubController = LocalSliderScrubController.current
    val scrubId = remember { Any() }
    val spectrumBitmap = remember { getContinuousColorTableBitmap() }
    var isDragging by remember { mutableStateOf(false) }

    val latestConfig by rememberUpdatedState(targetedColor)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnInteract by rememberUpdatedState(onUserInteract)
    val latestOnChange by rememberUpdatedState(onColorTransformChange)

    androidx.compose.runtime.DisposableEffect(scrubController) {
        onDispose {
            if (isDragging) {
                scrubController?.endScrub(scrubId)
                latestOnDrag(false)
            }
        }
    }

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

    var isLargePad by remember { mutableStateOf(false) }
    val animatedPadHeight by animateDpAsState(
        targetValue = if (isLargePad) maxOf(padHeight * 2.35f, 196.dp) else padHeight,
        animationSpec = SpectraMotion.panelSizeSpring(),
        label = "colorTablePadH"
    )
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 13.dp else 9.5.dp,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "colorTableThumbR"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedPadHeight)
                .liquidGlassWell(
                    cornerRadius = 16.dp,
                    focused = isDragging,
                    accentColor = Color.White
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture
                        latestOnInteract()
                        isDragging = true
                        scrubController?.beginScrub(scrubId)
                        latestOnDrag(true)
                        try {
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
                        } finally {
                            isDragging = false
                            scrubController?.endScrub(scrubId)
                            latestOnDrag(false)
                        }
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
            val tableContext = LocalContext.current
            val expandCd = stringResource(if (isLargePad) R.string.zones_collapse else R.string.zones_expand)
            val resetCd = stringResource(R.string.action_reset_band)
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
                            LiquidGlassPillButton(
                                onClick = {
                                    onUserInteract()
                                    onToggleColorPop()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                enabled = enabled,
                                selected = isColorPop,
                                minHeight = 27.dp,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                                modifier = Modifier.semantics {
                                    role = Role.Button
                                    selected = isColorPop
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.5.dp)
                                        .clip(CircleShape)
                                        .background(if (isColorPop) LiquidGlassTokens.TextPrimary else thumbColor)
                                )
                                Text(
                                    text = stringResource(R.string.color_pop_label),
                                    color = LiquidGlassTokens.TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    items(QUICK_TARGET_SWATCHES, key = { "sw_${it.targetHue}" }) { swatch ->
                        val dist = abs(shortestHueDelta(currentTargetHue, swatch.targetHue))
                        val isSelected = !isDesaturated && dist < 14f && abs(targetedColor.deltaHue) > 2f
                        val swatchDesc = stringResource(R.string.cd_color_band_fmt, getHueName(tableContext, swatch.targetHue))
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 22.dp else 19.dp)
                                .clip(CircleShape)
                                .background(swatch.displayColor)
                                .border(
                                    width = if (isSelected) 2.dp else 0.8.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .semantics {
                                    role = Role.RadioButton
                                    selected = isSelected
                                    contentDescription = swatchDesc
                                }
                                .clickable(enabled = enabled, role = Role.RadioButton) {
                                    onUserInteract()
                                    val dHue = shortestHueDelta(targetedColor.targetHue, swatch.targetHue)
                                    onColorTransformChange(dHue, swatch.deltaSat, swatch.deltaLum)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                        )
                    }
                    // Tek tık S&B / Renksiz (seçili objeyi gümüş/siyah-beyaz yapar)
                    item(key = "sw_bw") {
                        LiquidGlassPillButton(
                            onClick = {
                                onUserInteract()
                                if (isDesaturated) {
                                    onColorTransformChange(targetedColor.deltaHue, 0f, targetedColor.deltaLum)
                                } else {
                                    onColorTransformChange(0f, -1.0f, 0f)
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            enabled = enabled,
                            selected = isDesaturated,
                            minHeight = 27.dp,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                            modifier = Modifier.semantics {
                                role = Role.Button
                                selected = isDesaturated
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.color_table_desaturate),
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Optional inline mode switch (e.g. Fine-Tune HSL sliders icon)
                trailingAction?.invoke()

                // Compact icon-only expand/collapse pad toggle
                LiquidGlassIconButton(
                    onClick = {
                        onUserInteract()
                        isLargePad = !isLargePad
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    size = 28.dp,
                    enabled = enabled,
                    selected = isLargePad,
                    contentDescription = expandCd
                ) {
                    LrExpandIcon(
                        expanded = isLargePad,
                        tint = if (isLargePad) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }

                // Compact icon-only reset (shown only when modified)
                val isChanged = isColorPop || abs(targetedColor.deltaHue) > 1f || abs(targetedColor.deltaSat) > 0.02f || abs(targetedColor.deltaLum) > 0.02f
                if (isChanged) {
                    LiquidGlassIconButton(
                        onClick = {
                            onUserInteract()
                            if (onResetAll != null) {
                                onResetAll()
                            } else {
                                onColorTransformChange(0f, 0f, 0f)
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        size = 28.dp,
                        enabled = enabled,
                        destructive = true,
                        contentDescription = resetCd
                    ) {
                        LrUndoIcon(
                            tint = Color(0xFFFFD8DB),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * CANLI RENK DEĞİŞTİR KAMERA KONTROL PANELİ
 * Mat Lightroom/Halide yüzeyde doğrudan pipet + kesintisiz renk tablosu sunar.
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
    var isColorSwapProEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(targetedColor.isActive) {
        if (!targetedColor.isActive) {
            onMaskPreviewChange(false)
            onSelectSlot(0)
            onSelectPipetteMode(SmartPipetteMode.PICK)
        }
    }

    LaunchedEffect(isColorSwapProEnabled) {
        if (!isColorSwapProEnabled) {
            onMaskPreviewChange(false)
            onSelectSlot(0)
            onSelectPipetteMode(SmartPipetteMode.PICK)
        }
    }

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
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            LightroomColorSwapWorkbench(
                targetedColor = targetedColor,
                colorZones = colorZones,
                hueBins = hueBins,
                activeSlotIndex = activeSlotIndex,
                smartPipetteMode = smartPipetteMode,
                isPipetteActive = isColorPipetteActive,
                isMaskPreviewActive = isMaskPreviewActive,
                isProEnabled = isColorSwapProEnabled,
                onProEnabledChange = { isColorSwapProEnabled = it },
                showSpatialMask = false,
                allowProToggle = true,
                showCollapseButton = true,
                isCollapsed = isDeckCollapsed,
                onToggleCollapse = onToggleCollapse,
                enabled = cameraReady,
                ghostChromeAlpha = ghostChromeAlpha,
                onActivatePipette = onActivatePipette,
                onQuickSelectSource = onQuickSelectSource,
                onUpdateTargetedColor = onUpdateTargetedColor,
                onUpdateColorZones = onUpdateColorZones,
                onSelectSlot = onSelectSlot,
                onSelectPipetteMode = onSelectPipetteMode,
                onMaskPreviewChange = onMaskPreviewChange,
                onDraggingChange = onDraggingChange
            )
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
    val resources = LocalResources.current
    var baseDemoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var legacySmallBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(resources) {
        val decoded = withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(resources, R.drawable.mode_color_swap)
        }
        baseDemoBitmap = decoded
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && decoded != null) {
            legacySmallBitmap = withContext(Dispatchers.Default) {
                val w = 480
                val h = (decoded.height * w / decoded.width.coerceAtLeast(1)).coerceIn(180, 360)
                Bitmap.createScaledBitmap(decoded, w, h, true)
            }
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
    val showcaseBackdrop = rememberLiveGlassBackdropState()

    LaunchedEffect(baseDemoBitmap) {
        showcaseBackdrop.publishFrame(baseDemoBitmap)
    }

    // Kullanıcı dokunana kadar canlı renk geçişi önizlemesiyle merak uyandır
    LaunchedEffect(userInteracted) {
        if (userInteracted) return@LaunchedEffect
        val keyTargets = listOf(282f, 224f, 184f, 44f, 332f)
        var stepIdx = 0
        delay(550)
        while (!userInteracted) {
            val fromHue = keyTargets[stepIdx % keyTargets.size]
            val toHue = keyTargets[(stepIdx + 1) % keyTargets.size]
            val diff = shortestHueDelta(fromHue, toHue)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val durationNs = 1_176_000_000L
                var startNs = -1L
                while (!userInteracted) {
                    val done = withFrameNanos { frameNs ->
                        if (startNs < 0L) startNs = frameNs
                        val t = ((frameNs - startNs).toFloat() / durationNs.toFloat()).coerceIn(0f, 1f)
                        val smoothT = 0.5f - 0.5f * cos(t * Math.PI).toFloat()
                        val curHue = normalizedHue(fromHue + diff * smoothT)
                        demoTargetedColor = baseRedTarget.copy(
                            deltaHue = shortestHueDelta(baseRedTarget.targetHue, curHue),
                            deltaSat = 0.12f,
                            deltaLum = 0.02f
                        )
                        t >= 1f
                    }
                    if (done) break
                }
            } else {
                val steps = 28
                for (s in 0..steps) {
                    if (userInteracted) break
                    val t = s.toFloat() / steps
                    val smoothT = 0.5f - 0.5f * cos(t * Math.PI).toFloat()
                    val curHue = normalizedHue(fromHue + diff * smoothT)
                    demoTargetedColor = baseRedTarget.copy(
                        deltaHue = shortestHueDelta(baseRedTarget.targetHue, curHue),
                        deltaSat = 0.12f,
                        deltaLum = 0.02f
                    )
                    delay(42)
                }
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
                bypass = isComparingOriginal,
                onBackdropRenderEffectUpdated = { showcaseBackdrop.publishPreviewEffect(it) }
            )
        } else {
            showcaseBackdrop.publishPreviewEffect(null)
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
            LiquidGlassTokens.AccentCrystal
        } else {
            Color(hslToArgbInt(liveTargetHue, 0.88f, 0.56f))
        },
        animationSpec = tween(160),
        label = "showcaseAccent"
    )

    CompositionLocalProvider(LocalLiveGlassBackdrop provides showcaseBackdrop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LiquidGlassTokens.ObsidianVoid)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1) Üst Satır: SpectraS + Liquid Glass Rozet + Dil Seçici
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
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp
                        )
                        Box(
                            modifier = Modifier
                                .liquidGlassWell(cornerRadius = 50.dp)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.showcase_badge),
                                color = LiquidGlassTokens.TextSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    LiquidGlassPillButton(
                        onClick = onOpenLanguageDialog,
                        minHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)
                    ) {
                        GlobeIcon(tint = LiquidGlassTokens.TextSecondary, modifier = Modifier.size(13.dp))
                        Text(
                            text = activeLanguage.shortCode,
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // 2) Başlık & Alt Metin
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.showcase_title),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 25.sp
                    )
                    Text(
                        text = stringResource(R.string.showcase_subtitle),
                        color = LiquidGlassTokens.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }

                // 3) CANLI İNTERAKTİF DEMO KARTI (Apple Liquid Glass + Gerçek Zamanlı Refraksiyon)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassPanel(
                            cornerRadius = 22.dp,
                            tintColor = Color(0xFF0E131D),
                            tintAlpha = 0.86f,
                            elevated = true
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9.4f)
                            .liquidGlassWell(cornerRadius = 15.dp)
                            .onGloballyPositioned { showcaseBackdrop.updateBounds(it, fitCenter = false) }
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
                                        updateEditorImageViewShader(
                                            view = iv,
                                            config = demoEditConfig,
                                            bypass = isComparingOriginal,
                                            onBackdropRenderEffectUpdated = { showcaseBackdrop.publishPreviewEffect(it) }
                                        )
                                    } else {
                                        showcaseBackdrop.publishPreviewEffect(null)
                                    }
                                },
                                onRelease = { iv ->
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        iv.setRenderEffect(null)
                                    }
                                    showcaseBackdrop.publishPreviewEffect(null)
                                    iv.setImageBitmap(null)
                                    if (demoImageViewRef === iv) demoImageViewRef = null
                                }
                            )
                        }

                        // Sol üst: Canlı renk dönüşüm rozeti (Kaynak → Hedef)
                        LiquidGlassBannerPill(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFD90429))
                                    .border(0.8.dp, Color.White, CircleShape)
                            )
                            Text("→", color = LiquidGlassTokens.TextSecondary, fontSize = 10.sp)
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isComparingOriginal) Color(0xFFD90429) else liveAccentColor)
                                    .border(0.8.dp, Color.White, CircleShape)
                            )
                            Text(
                                text = when {
                                    isComparingOriginal -> stringResource(R.string.action_compare)
                                    demoTargetedColor.colorPop -> "${stringResource(R.string.color_pop_label)} · ${getHueName(context, liveTargetHue)}"
                                    demoTargetedColor.deltaSat <= -0.85f -> stringResource(R.string.color_table_desaturate)
                                    else -> getHueName(context, liveTargetHue)
                                },
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }

                        // Sağ üst: Basılı tut Orijinal karşılaştırma düğmesi
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .liquidGlassButton(
                                    cornerRadius = 50.dp,
                                    selected = isComparingOriginal,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    tintColor = Color(0xFF0A0C10),
                                    tintAlpha = if (isComparingOriginal) 0.65f else 0.22f
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        isComparingOriginal = true
                                        down.consume()
                                        try {
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                if (ev.changes.all { !it.pressed }) break
                                            }
                                        } finally {
                                            isComparingOriginal = false
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CompareEyeIcon(
                                    tint = LiquidGlassTokens.TextPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_compare),
                                    color = LiquidGlassTokens.TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Kullanıcıyı renk tablosuna dokunmaya yönlendiren izole edilmiş nabızlı metin (0 ana ekran recomposition!)
                    ShowcasePulsingHintText(userInteracted = userInteracted)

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

                // 4) Kullanım Alanı Etiketleri (Liquid Glass çipler)
                val ideaTags = listOf(
                    R.string.showcase_idea_outfit,
                    R.string.showcase_idea_car,
                    R.string.showcase_idea_flower,
                    R.string.showcase_idea_eyes
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(ideaTags, key = { it }) { resId ->
                        Box(
                            modifier = Modifier
                                .liquidGlassWell(cornerRadius = 50.dp)
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = stringResource(resId),
                                color = LiquidGlassTokens.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f, fill = false))

                // 5) Ana ve İkincil Hemen Başla Aksiyonları (Liquid Glass CTA)
                LiquidGlassPillButton(
                    onClick = onStartLiveCamera,
                    style = LiquidButtonStyle.SELECTED,
                    minHeight = 50.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PipetteIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.showcase_cta_camera),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassPillButton(
                        onClick = onStartPickPhoto,
                        style = LiquidButtonStyle.NEUTRAL,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        GalleryIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.showcase_cta_photo),
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    LiquidGlassPillButton(
                        onClick = onOpenAllModes,
                        style = LiquidButtonStyle.NEUTRAL,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.showcase_cta_modes),
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowcasePulsingHintText(userInteracted: Boolean) {
    if (userInteracted) {
        Text(
            text = stringResource(R.string.showcase_drag_hint),
            color = LiquidGlassTokens.TextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "hintPulse")
        val hintAlphaState = pulseTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "hintAlpha"
        )
        Text(
            text = stringResource(R.string.showcase_drag_hint),
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.graphicsLayer { alpha = hintAlphaState.value }
        )
    }
}

/**
 * Non-blocking interactive tap invitation overlay shown on the Color Swap viewfinder before a color
 * has been picked. Does NOT consume touch events so tapping directly on the prompt picks the color
 * right underneath it.
 */
@Composable
internal fun ColorSwapTapPromptOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(220)) + scaleIn(
            initialScale = 0.88f,
            animationSpec = SpectraMotion.smoothUiSpring()
        ),
        exit = fadeOut(tween(160)) + scaleOut(
            targetScale = 0.90f,
            animationSpec = tween(160)
        )
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "colorSwapTapPrompt")
        val wave1State = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "tapWave1"
        )
        val wave2State = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, delayMillis = 650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "tapWave2"
        )
        val breatheState = infiniteTransition.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tapBreathe"
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center
            ) {
                // Pulsing prismatic rainbow ripple waves — zero recompositions per frame on 60-144Hz displays
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val center = Offset(size.width * 0.5f, size.height * 0.5f)
                            val maxR = size.minDimension * 0.48f
                            val minR = size.minDimension * 0.24f
                            val stroke1Px = 2.dp.toPx()
                            val stroke2Px = 1.6.dp.toPx()
                            val prismBrush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF4DF0FF),
                                    Color(0xFF9C7CFF),
                                    Color(0xFFFF5FD2),
                                    Color(0xFFFFD15C),
                                    Color(0xFF4DF0FF)
                                ),
                                center = center
                            )
                            onDrawBehind {
                                val wave1 = wave1State.value
                                val r1 = minR + (maxR - minR) * wave1
                                val a1 = (1f - wave1).coerceIn(0f, 1f) * 0.80f
                                if (a1 > 0.01f) {
                                    drawCircle(
                                        brush = prismBrush,
                                        radius = r1,
                                        center = center,
                                        alpha = a1,
                                        style = Stroke(width = stroke1Px)
                                    )
                                }

                                val wave2 = wave2State.value
                                val r2 = minR + (maxR - minR) * wave2
                                val a2 = (1f - wave2).coerceIn(0f, 1f) * 0.65f
                                if (a2 > 0.01f) {
                                    drawCircle(
                                        brush = prismBrush,
                                        radius = r2,
                                        center = center,
                                        alpha = a2,
                                        style = Stroke(width = stroke2Px)
                                    )
                                }
                            }
                        }
                )

                // Central crystal Liquid Glass tap droplet with cached vector finger-tap icon
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .graphicsLayer {
                            val b = breatheState.value
                            scaleX = b
                            scaleY = b
                        }
                        .liquidGlassButton(
                            cornerRadius = 50.dp,
                            selected = true,
                            tintColor = Color(0xFF0A0C10),
                            tintAlpha = 0.14f,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Spacer(
                        modifier = Modifier
                            .size(22.dp)
                            .drawWithCache {
                                val w = size.width
                                val h = size.height
                                val strokePx = 1.75.dp.toPx()
                                val arcStroke = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round)
                                val arcTopLeft = Offset(w * 0.22f, h * 0.04f)
                                val arcSize = androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.40f)
                                val handStroke = Stroke(
                                    width = strokePx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                                val handPath = Path().apply {
                                    moveTo(w * 0.44f, h * 0.56f)
                                    lineTo(w * 0.44f, h * 0.24f)
                                    cubicTo(w * 0.44f, h * 0.16f, w * 0.56f, h * 0.16f, w * 0.56f, h * 0.24f)
                                    lineTo(w * 0.56f, h * 0.50f)
                                    lineTo(w * 0.64f, h * 0.47f)
                                    cubicTo(w * 0.70f, h * 0.45f, w * 0.74f, h * 0.50f, w * 0.74f, h * 0.56f)
                                    lineTo(w * 0.74f, h * 0.68f)
                                    cubicTo(w * 0.74f, h * 0.84f, w * 0.64f, h * 0.92f, w * 0.50f, h * 0.92f)
                                    cubicTo(w * 0.37f, h * 0.92f, w * 0.29f, h * 0.82f, w * 0.26f, h * 0.68f)
                                    lineTo(w * 0.24f, h * 0.60f)
                                    cubicTo(w * 0.23f, h * 0.54f, w * 0.29f, h * 0.50f, w * 0.34f, h * 0.54f)
                                    lineTo(w * 0.44f, h * 0.62f)
                                }
                                onDrawBehind {
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.85f),
                                        startAngle = 205f,
                                        sweepAngle = 130f,
                                        useCenter = false,
                                        topLeft = arcTopLeft,
                                        size = arcSize,
                                        style = arcStroke
                                    )
                                    drawPath(
                                        path = handPath,
                                        color = Color.White,
                                        style = handStroke
                                    )
                                }
                            }
                    )
                }
            }

            // Prismatic Liquid Glass "Tap a color" / "Bir renge dokun" CTA pill
            Row(
                modifier = Modifier
                    .height(LiquidGlassSizes.CompactPillHeight)
                    .liquidGlassButton(
                        cornerRadius = 50.dp,
                        selected = true,
                        tintColor = Color(0xFF0A0C10),
                        tintAlpha = 0.18f
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PipetteIcon(tint = Color.White, modifier = Modifier.size(13.dp))
                Text(
                    text = stringResource(R.string.color_swap_tap_cta),
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

