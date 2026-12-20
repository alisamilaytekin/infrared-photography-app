@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.hardware.camera2.*
import android.util.Size
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Profesyonel 5-bölge RGB + Parlaklık (Luma) canlı kamera histogramı.
 * Lightroom / Sony Alpha / Halide tarzı yumuşatılmış RGB kanalları + parlaklık zarfı + gölge/vurgu taşma uyarıları.
 */
@Composable
internal fun LiveHistogramOverlay(
    data: ProHistogramData,
    mode: HistogramDisplayMode = HistogramDisplayMode.RGB_NORMAL,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    val isExpanded = mode == HistogramDisplayMode.RGB_EXPANDED || mode == HistogramDisplayMode.SPECTRUM_EXPANDED
    val isSpectrum = mode == HistogramDisplayMode.SPECTRUM_NORMAL || mode == HistogramDisplayMode.SPECTRUM_EXPANDED
    val borderColor = when {
        data.highlightClip -> LiquidGlassTokens.DestructiveRuby.copy(alpha = 0.72f)
        data.shadowClip -> LiquidGlassTokens.AccentCrystal.copy(alpha = 0.65f)
        else -> LiquidGlassTokens.HairlineSubtle
    }
    val targetWidth by animateDpAsState(
        targetValue = when (mode) {
            HistogramDisplayMode.RGB_NORMAL, HistogramDisplayMode.SPECTRUM_NORMAL -> 114.dp
            HistogramDisplayMode.RGB_EXPANDED, HistogramDisplayMode.SPECTRUM_EXPANDED -> 174.dp
            HistogramDisplayMode.ICON -> 36.dp
        },
        animationSpec = tween(180),
        label = "histWidth"
    )
    val targetHeight by animateDpAsState(
        targetValue = when (mode) {
            HistogramDisplayMode.RGB_NORMAL, HistogramDisplayMode.SPECTRUM_NORMAL -> 44.dp
            HistogramDisplayMode.RGB_EXPANDED, HistogramDisplayMode.SPECTRUM_EXPANDED -> 78.dp
            HistogramDisplayMode.ICON -> 32.dp
        },
        animationSpec = tween(180),
        label = "histHeight"
    )
    val microStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
    val spectrumColors = remember {
        listOf(
            Color(0xFF5B21B6), // 360nm UV-Violet
            Color(0xFF7C3AED), // 405nm Violet
            Color(0xFF2563EB), // 455nm Blue
            Color(0xFF06B6D4), // 495nm Cyan
            Color(0xFF22C55E), // 535nm Green
            Color(0xFFEAB308), // 575nm Yellow
            Color(0xFFF97316), // 610nm Orange
            Color(0xFFEF4444), // 655nm Red
            Color(0xFF991B1B)  // 700nm Far-Red / NIR edge
        )
    }

    Box(
        modifier = modifier
            .width(targetWidth)
            .height(targetHeight)
            .liquidGlassPanel(
                cornerRadius = 14.dp,
                tintColor = Color(0xFF090C12),
                tintAlpha = 0.34f,
                elevated = true,
                blurRadius = 3.dp,
                refractStrength = 10.dp
            )
            .then(
                if (data.highlightClip || data.shadowClip) {
                    Modifier.border(0.9.dp, borderColor, RoundedCornerShape(14.dp))
                } else {
                    Modifier
                }
            )
            .padding(
                horizontal = 7.dp,
                vertical = if (mode == HistogramDisplayMode.ICON) 6.dp else 4.dp
            )
    ) {
        if (mode == HistogramDisplayMode.ICON) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val barHeights = floatArrayOf(0.40f, 0.78f, 0.96f, 0.68f, 0.48f)
                val barColors = listOf(
                    Color(0xFF7C3AED),
                    Color(0xFF2563EB),
                    Color(0xFF22C55E),
                    Color(0xFFF97316),
                    Color(0xFFEF4444)
                )
                val count = barHeights.size
                val gap = 2.dp.toPx()
                val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(1.5f)
                for (i in 0 until count) {
                    val bh = (h * barHeights[i]).coerceAtLeast(2f)
                    val x = i * (barW + gap)
                    drawRoundRect(
                        color = barColors[i].copy(alpha = 0.92f),
                        topLeft = Offset(x, h - bh),
                        size = androidx.compose.ui.geometry.Size(barW, bh),
                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isExpanded) {
                    if (isSpectrum) {
                        val peakColor = wavelengthToSpectralColor(data.peakWavelengthNm.toFloat())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "λ 360–700nm",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = microStyle,
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "${data.peakWavelengthNm}nm",
                                    color = peakColor,
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = microStyle,
                                    maxLines = 1
                                )
                                if (onClose != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                            .clickable(onClick = onClose),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LrCloseXIcon(tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(7.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RGB · Luma",
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = microStyle,
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text("R", color = Color(0xFFFF5A4F), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, style = microStyle)
                                Text("G", color = Color(0xFF30D158), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, style = microStyle)
                                Text("B", color = Color(0xFF38BDF8), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, style = microStyle)
                                if (onClose != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                            .clickable(onClick = onClose),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LrCloseXIcon(tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(7.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val w = size.width
                    val h = size.height

                    if (isSpectrum) {
                        val spec = data.spectrum
                        if (spec.isEmpty()) return@Canvas
                        val stripH = 2.2.dp.toPx()
                        val baseY = (h - stripH - 1.dp.toPx()).coerceAtLeast(2f)
                        val topPad = 2.5.dp.toPx()
                        val graphH = (baseY - topPad).coerceAtLeast(1f)

                        // Bilimsel dalgaboyu dikey referans çizgileri: 400nm · 500nm · 600nm
                        val gridColor = Color.White.copy(alpha = 0.11f)
                        val midGuide = Color.White.copy(alpha = 0.15f)
                        for (wl in listOf(400f, 500f, 600f)) {
                            val frac = (wl - SPECTRUM_LAMBDA_MIN) / SPECTRUM_LAMBDA_SPAN
                            val x = w * frac
                            drawLine(gridColor, Offset(x, 0f), Offset(x, baseY), strokeWidth = 0.7.dp.toPx())
                        }
                        drawLine(
                            midGuide,
                            Offset(0f, topPad + graphH * 0.5f),
                            Offset(w, topPad + graphH * 0.5f),
                            strokeWidth = 0.6.dp.toPx()
                        )

                        val step = w / (spec.size - 1).coerceAtLeast(1)
                        val fillPath = Path()
                        val strokePath = Path()
                        fillPath.moveTo(0f, baseY)
                        var prevX = 0f
                        var prevY = baseY - (spec[0].coerceIn(0f, 1f) * graphH)
                        fillPath.lineTo(prevX, prevY)
                        strokePath.moveTo(prevX, prevY)
                        for (i in 1 until spec.size) {
                            val cx = i * step
                            val cy = baseY - (spec[i].coerceIn(0f, 1f) * graphH)
                            val midX = (prevX + cx) * 0.5f
                            val midY = (prevY + cy) * 0.5f
                            fillPath.quadraticTo(prevX, prevY, midX, midY)
                            strokePath.quadraticTo(prevX, prevY, midX, midY)
                            prevX = cx
                            prevY = cy
                        }
                        fillPath.lineTo(prevX, prevY)
                        fillPath.lineTo(w, baseY)
                        fillPath.close()
                        strokePath.lineTo(prevX, prevY)

                        drawPath(
                            path = fillPath,
                            brush = Brush.horizontalGradient(
                                colors = spectrumColors.map { it.copy(alpha = 0.56f) }
                            ),
                            style = Fill
                        )
                        drawPath(
                            path = strokePath,
                            brush = Brush.horizontalGradient(colors = spectrumColors),
                            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = strokePath,
                            color = Color.White.copy(alpha = 0.72f),
                            style = Stroke(width = 0.75.dp.toPx(), join = StrokeJoin.Round)
                        )

                        val peakFrac = ((data.peakWavelengthNm - SPECTRUM_LAMBDA_MIN) / SPECTRUM_LAMBDA_SPAN)
                            .coerceIn(0f, 1f)
                        val peakX = w * peakFrac
                        val peakBin = (peakFrac * (spec.size - 1)).roundToInt().coerceIn(0, spec.size - 1)
                        val peakY = baseY - (spec[peakBin].coerceIn(0f, 1f) * graphH)
                        val peakCol = wavelengthToSpectralColor(data.peakWavelengthNm.toFloat())
                        drawLine(
                            color = peakCol.copy(alpha = 0.55f),
                            start = Offset(peakX, peakY),
                            end = Offset(peakX, baseY),
                            strokeWidth = 0.8.dp.toPx()
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 1.9.dp.toPx(),
                            center = Offset(peakX, peakY)
                        )

                        drawRoundRect(
                            brush = Brush.horizontalGradient(colors = spectrumColors),
                            topLeft = Offset(0f, h - stripH),
                            size = androidx.compose.ui.geometry.Size(w, stripH),
                            cornerRadius = CornerRadius(stripH * 0.5f, stripH * 0.5f)
                        )
                    } else {
                        val luma = data.luma
                        if (luma.isEmpty()) return@Canvas
                        val topPad = 2.5.dp.toPx()
                        val graphH = (h - topPad).coerceAtLeast(1f)

                        // 5 pozlama bölgesi dikey referans ızgarası (Siyahlar · Gölgeler · Orta · Vurgular · Beyazlar)
                        val zoneGuide = Color.White.copy(alpha = 0.10f)
                        val midGuide = Color.White.copy(alpha = 0.17f)
                        for (z in 1..4) {
                            val x = w * (z / 5f)
                            drawLine(zoneGuide, Offset(x, 0f), Offset(x, h), strokeWidth = 0.7.dp.toPx())
                        }
                        drawLine(midGuide, Offset(0f, topPad + graphH * 0.5f), Offset(w, topPad + graphH * 0.5f), strokeWidth = 0.6.dp.toPx())

                        fun buildSmoothCurvePaths(bins: FloatArray): Pair<Path, Path> {
                            val step = w / (bins.size - 1).coerceAtLeast(1)
                            val fillPath = Path()
                            val strokePath = Path()
                            fillPath.moveTo(0f, h)
                            var prevX = 0f
                            var prevY = h - (bins[0].coerceIn(0f, 1f) * graphH)
                            fillPath.lineTo(prevX, prevY)
                            strokePath.moveTo(prevX, prevY)
                            for (i in 1 until bins.size) {
                                val cx = i * step
                                val cy = h - (bins[i].coerceIn(0f, 1f) * graphH)
                                val midX = (prevX + cx) * 0.5f
                                val midY = (prevY + cy) * 0.5f
                                fillPath.quadraticTo(prevX, prevY, midX, midY)
                                strokePath.quadraticTo(prevX, prevY, midX, midY)
                                prevX = cx
                                prevY = cy
                            }
                            fillPath.lineTo(prevX, prevY)
                            fillPath.lineTo(w, h)
                            fillPath.close()
                            strokePath.lineTo(prevX, prevY)
                            return fillPath to strokePath
                        }

                        val channels = listOf(
                            Triple(data.r, Color(0xFFFF453A), 0.34f),
                            Triple(data.g, Color(0xFF30D158), 0.32f),
                            Triple(data.b, Color(0xFF0A84FF), 0.36f)
                        )
                        channels.forEach { (bins, color, fillAlpha) ->
                            if (bins.isNotEmpty()) {
                                val (fillP, strokeP) = buildSmoothCurvePaths(bins)
                                drawPath(
                                    path = fillP,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = fillAlpha), color.copy(alpha = 0.04f))
                                    ),
                                    style = Fill
                                )
                                drawPath(
                                    path = strokeP,
                                    color = color.copy(alpha = 0.72f),
                                    style = Stroke(width = 0.9.dp.toPx(), join = StrokeJoin.Round)
                                )
                            }
                        }

                        val (lumaFill, lumaStroke) = buildSmoothCurvePaths(luma)
                        drawPath(
                            path = lumaFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.02f))
                            ),
                            style = Fill
                        )
                        drawPath(
                            path = lumaStroke,
                            color = Color.White.copy(alpha = 0.94f),
                            style = Stroke(width = 1.25.dp.toPx(), join = StrokeJoin.Round)
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f),
                            start = Offset(0f, h),
                            end = Offset(w, h),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }

                    // Sol üst gölge + sağ üst vurgu taşma göstergeleri
                    val tri = 3.8.dp.toPx()
                    val shadowTri = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(tri, 0f)
                        lineTo(0f, tri)
                        close()
                    }
                    drawPath(
                        path = shadowTri,
                        color = if (data.shadowClip) LiquidGlassTokens.AccentCrystal else Color.White.copy(alpha = 0.16f),
                        style = Fill
                    )

                    val highlightTri = Path().apply {
                        moveTo(w, 0f)
                        lineTo(w - tri, 0f)
                        lineTo(w, tri)
                        close()
                    }
                    drawPath(
                        path = highlightTri,
                        color = if (data.highlightClip) LiquidGlassTokens.DestructiveRuby else Color.White.copy(alpha = 0.16f),
                        style = Fill
                    )
                }

                if (isExpanded) {
                    val ticks = if (isSpectrum) {
                        listOf("360", "445", "530", "615", "700nm")
                    } else {
                        listOf("0", "64", "128", "192", "255")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ticks.forEach { tick ->
                            Text(
                                text = tick,
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 6.8.sp,
                                style = microStyle,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightroom / Darkroom tarzı etkileşimli Canlı Renk Tonu (Hue) Histogramı ve 12-Bantlı Çoklu Seçici.
 * Histogramda veya alttaki 12 renk noktasından tekli ya da çoklu renk seçip eşzamanlı düzenleyebilirsiniz.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColorHistogramBandPicker(
    hueBins: FloatArray,
    selectedBands: Set<ColorBand>,
    multiSelectMode: Boolean,
    config: ColorBandsConfig,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelectBand: (ColorBand) -> Unit,
    onSelectBandRange: (Set<ColorBand>) -> Unit,
    onLongPressBand: (ColorBand) -> Unit
) {
    val currentOnSelect by rememberUpdatedState(onSelectBand)
    val currentOnSelectRange by rememberUpdatedState(onSelectBandRange)
    val currentMultiMode by rememberUpdatedState(multiSelectMode)
    val allBands = ColorBand.entries

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassWell(cornerRadius = 14.dp)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Üst: Canlı 48 sütunlu gökkuşağı Hue histogramı + seçili bant çerçeveleri (dokun & aralık sürükle)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF06080D).copy(alpha = 0.44f))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    fun xToBand(x: Float): ColorBand {
                        val frac = (x / size.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 0.9999f)
                        val idx = (frac * allBands.size).toInt().coerceIn(0, allBands.lastIndex)
                        return allBands[idx]
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val anchorBand = xToBand(down.position.x)
                        down.consume()
                        if (!currentMultiMode) {
                            var lastBand = anchorBand
                            currentOnSelect(anchorBand)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val curBand = xToBand(change.position.x)
                                if (curBand != lastBand) {
                                    lastBand = curBand
                                    currentOnSelect(curBand)
                                }
                                change.consume()
                            }
                        } else {
                            var didRangeDrag = false
                            var lastRange: Pair<Int, Int>? = null
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val curBand = xToBand(change.position.x)
                                if (curBand != anchorBand || didRangeDrag) {
                                    didRangeDrag = true
                                    val lo = minOf(anchorBand.index, curBand.index)
                                    val hi = maxOf(anchorBand.index, curBand.index)
                                    val pair = lo to hi
                                    if (pair != lastRange) {
                                        lastRange = pair
                                        currentOnSelectRange(allBands.subList(lo, hi + 1).toSet())
                                    }
                                }
                                change.consume()
                            }
                            if (!didRangeDrag) {
                                currentOnSelect(anchorBand)
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val bandW = w / allBands.size.toFloat()

                // 1) Seçili tüm bantların arka plan vurgusu
                for (band in selectedBands) {
                    val selLeft = band.index * bandW
                    drawRect(
                        color = band.swatchColor.copy(alpha = 0.20f),
                        topLeft = Offset(selLeft, 0f),
                        size = androidx.compose.ui.geometry.Size(bandW, h)
                    )
                }

                // 2) 12 bant dikey ayırıcı çizgileri
                for (i in 1 until allBands.size) {
                    val x = i * bandW
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 0.7.dp.toPx()
                    )
                }

                // 3) 48 sütunlu canlı gökkuşağı Hue dağılım histogramı
                if (hueBins.isNotEmpty()) {
                    val barW = w / hueBins.size.toFloat()
                    val maxBarH = h - 6.dp.toPx()
                    for (i in hueBins.indices) {
                        val v = hueBins[i].coerceIn(0f, 1f)
                        val bandPos = ((i + 0.5f) / hueBins.size.toFloat()) * allBands.size.toFloat()
                        val hueDeg = perceptualBandPosToHue(bandPos).coerceIn(0f, 359.99f)
                        val barColor = Color.hsv(hueDeg, 0.86f, 0.96f)
                        val barH = (v * maxBarH).coerceAtLeast(1.5.dp.toPx())
                        val bx = i * barW
                        drawRect(
                            color = barColor.copy(alpha = 0.58f),
                            topLeft = Offset(bx + 0.4f, h - barH),
                            size = androidx.compose.ui.geometry.Size((barW - 0.8f).coerceAtLeast(1f), barH)
                        )
                        // Üst kenar parlak taç çizgisi
                        drawLine(
                            color = barColor.copy(alpha = 0.95f),
                            start = Offset(bx, h - barH),
                            end = Offset(bx + barW, h - barH),
                            strokeWidth = 1.4.dp.toPx()
                        )
                    }
                }

                // 4) Seçili bantların keskin optik çerçeveleri
                for (band in selectedBands) {
                    val selLeft = band.index * bandW
                    drawRoundRect(
                        color = band.swatchColor,
                        topLeft = Offset(selLeft + 0.7.dp.toPx(), 0.7.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size((bandW - 1.4.dp.toPx()).coerceAtLeast(2f), h - 1.4.dp.toPx()),
                        cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                }
            }
        }

        // Alt: Histogram bantlarıyla 1:1 hizalı 12 renk noktası (bas-bırak seçim + uzun bas: çoklu seçim)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            allBands.forEach { band ->
                val isSelected = band in selectedBands
                val isBandModified = config.get(band).isModified
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .combinedClickable(
                            enabled = enabled,
                            onClick = { onSelectBand(band) },
                            onLongClick = { onLongPressBand(band) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 14.dp else 10.dp)
                            .clip(CircleShape)
                            .background(band.swatchColor)
                            .border(
                                width = if (isSelected) 1.8.dp else 0.8.dp,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.28f),
                                shape = CircleShape
                            )
                    )
                    if (isBandModified) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 1.dp, end = 2.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(LiquidGlassTokens.IndicatorWarm)
                        )
                    }
                }
            }
        }
    }
}

