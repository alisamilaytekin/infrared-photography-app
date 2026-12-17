@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.*
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.params.StreamConfigurationMap
import android.hardware.camera2.params.TonemapCurve
import android.media.ExifInterface
import android.media.ImageReader
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.util.Range
import android.util.Rational
import android.util.Size
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class CameraDeckKind {
    NONE,
    COLOR_SWAP,
    AESTHETIC,
    PRO
}

internal data class ProDeckRoute(
    val depth: Int,
    val tab: ControlTab,
    val colorMode: ColorPanelMode
)

@Composable
internal fun GlobeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.11f
        val r = size.minDimension * 0.42f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = tint, radius = r, center = c, style = Stroke(width = stroke))
        drawOval(
            color = tint,
            topLeft = Offset(c.x - r * 0.48f, c.y - r),
            size = androidx.compose.ui.geometry.Size(r * 0.96f, r * 2f),
            style = Stroke(width = stroke * 0.85f)
        )
        drawLine(
            color = tint,
            start = Offset(c.x - r, c.y),
            end = Offset(c.x + r, c.y),
            strokeWidth = stroke * 0.85f
        )
    }
}

@Composable
internal fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    onToggle: () -> Unit
) {
    val rowInteraction = rememberLiquidInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .liquidGlassPanel(
                cornerRadius = 16.dp,
                tintColor = if (checked) Color(0xFF151C28) else Color(0xFF0E1118),
                tintAlpha = if (checked) 0.72f else 0.56f,
                elevated = false
            )
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                selected = checked
            }
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                role = Role.Switch,
                onClick = onToggle
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium
        )
        LiquidGlassToggleSwitch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
internal fun ModeSegmentItem(
    text: String,
    selected: Boolean,
    @Suppress("UNUSED_PARAMETER") activeColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    val textColor by animateColorAsState(
        targetValue = if (selected) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
        animationSpec = tween(160),
        label = "modeSegTxt"
    )
    Box(
        modifier = Modifier
            .height(34.dp)
            .sizeIn(minWidth = 44.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = selected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141824),
                tintAlpha = if (selected) 0.65f else 0f,
                visibility = if (selected) 1f else 0f,
                interactionSource = interactionSource
            )
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun TopBadgeButton(
    text: String,
    active: Boolean,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .height(32.dp)
            .sizeIn(minWidth = 34.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = active,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141926),
                tintAlpha = if (active) 0.62f else 0f,
                visibility = if (active) 1f else 0f,
                interactionSource = interactionSource
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                selected = active
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (active) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun TopIconButton(
    active: Boolean,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    contentDesc: String,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    // Standardized 34dp icon slot inside the 38dp Liquid Glass top bar capsule
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .size(34.dp)
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
            .liquidGlassButton(
                cornerRadius = 17.dp,
                selected = active,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141926),
                tintAlpha = if (active) 0.58f else 0f,
                visibility = if (active) 1f else 0f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        icon(if (active) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary)
    }
}

@Composable
internal fun StatusTelemetryChip(
    text: String,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = accentColor,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Profesyonel 5-bölge RGB + Parlaklık (Luma) canlı kamera histogramı.
 * Lightroom / Sony Alpha / Halide tarzı yumuşatılmış RGB kanalları + parlaklık zarfı + gölge/vurgu taşma uyarıları.
 */
@Composable
internal fun LiveHistogramOverlay(
    data: ProHistogramData,
    mode: HistogramDisplayMode = HistogramDisplayMode.RGB_NORMAL,
    modifier: Modifier = Modifier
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
            HistogramDisplayMode.RGB_EXPANDED, HistogramDisplayMode.SPECTRUM_EXPANDED -> 168.dp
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
                tintAlpha = 0.68f,
                elevated = true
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
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = microStyle,
                                maxLines = 1
                            )
                            Text(
                                text = "Peak ${data.peakWavelengthNm}nm",
                                color = peakColor,
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.Bold,
                                style = microStyle,
                                maxLines = 1
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RGB · Luma",
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = microStyle,
                                maxLines = 1
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("R", color = Color(0xFFFF5A4F), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, style = microStyle)
                                Text("G", color = Color(0xFF30D158), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, style = microStyle)
                                Text("B", color = Color(0xFF38BDF8), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, style = microStyle)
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
                .background(Color(0xFF06080D))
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

@Composable
internal fun <T> SegmentedChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    val selectedPair = options.firstOrNull { it.first == selected } ?: options.firstOrNull() ?: return
    LiquidGlassSegmentedControl(
        items = options,
        selectedItem = selectedPair,
        onSelect = { onSelect(it.first) },
        labelProvider = { it.second },
        enabledProvider = { enabled },
        compact = true,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun ActionPillButton(
    label: String,
    selected: Boolean,
    accentColor: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val isDestructive = accentColor == LiquidGlassTokens.DestructiveRuby ||
        accentColor == LightroomTokens.Destructive
    val contentColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        isDestructive && selected -> Color(0xFFFFD8DB)
        else -> LiquidGlassTokens.TextPrimary
    }

    LiquidGlassPillButton(
        onClick = onClick,
        enabled = enabled,
        selected = selected,
        destructive = isDestructive && selected,
        minHeight = 32.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = modifier
    ) {
        if (leadingIcon != null) {
            leadingIcon(contentColor)
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TabChip(
    title: String,
    selected: Boolean,
    hasActiveIndicator: Boolean,
    modifier: Modifier = Modifier,
    icon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    val contentColor = if (selected) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary

    Box(
        modifier = modifier
            .height(38.dp)
            .liquidGlassButton(
                cornerRadius = 18.dp,
                selected = selected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141822),
                tintAlpha = if (selected) 0.58f else 0f,
                visibility = if (selected) 1f else 0f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            icon?.let {
                Box(
                    modifier = Modifier.size(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    it(if (selected) LiquidGlassTokens.TextPrimary else contentColor)
                }
            }
            Text(
                text = title,
                color = contentColor,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
            )
        }
        if (hasActiveIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 5.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(LiquidGlassTokens.IndicatorWarm)
            )
        }
    }
}

/**
 * Profesyonel optik skala kaydırıcı:
 * - Çift çizgi karışıklığını tamamen ortadan kaldıran dairesel mekanik düğme
 * - Üstte ince ters üçgen varsayılan referans işareti + altta hassas cetvel çentikleri
 * - Sürükleme sırasında onDraggingChange ile Hayalet Mod desteği
 */
@Composable
internal fun ProGradientSliderRow(
    label: String,
    valueBadge: String,
    isModified: Boolean,
    value: Float,
    defaultValue: Float,
    snapTolerance: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    gradient: Brush,
    trailingHeaderContent: (@Composable () -> Unit)? = null,
    onDraggingChange: (Boolean) -> Unit = {},
    onStepMinus: () -> Unit,
    onStepPlus: () -> Unit,
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scrubController = LocalSliderScrubController.current
    val scrubId = remember { Any() }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)
    var wasSnapped by remember { mutableStateOf(abs(value - defaultValue) <= snapTolerance * 0.5f) }
    var isDragging by remember { mutableStateOf(false) }

    DisposableEffect(scrubController) {
        onDispose {
            if (isDragging) {
                scrubController?.endScrub(scrubId)
                currentOnDraggingChange(false)
            }
        }
    }

    val isAnotherScrubbing = scrubController?.isScrubbing == true &&
        scrubController.activeScrubId != scrubId &&
        !isDragging
    val siblingAlpha by animateFloatAsState(
        targetValue = if (isAnotherScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isAnotherScrubbing) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "proSliderSiblingAlpha"
    )
    val stepAlpha by animateFloatAsState(
        targetValue = if (isDragging || isAnotherScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isDragging) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "proSliderStepAlpha"
    )
    val textShadow = if (isDragging) {
        Shadow(color = Color.Black.copy(alpha = 0.90f), offset = Offset(0f, 1.5f), blurRadius = 7f)
    } else {
        Shadow.None
    }

    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 26.dp else 18.dp,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "proThumbWidth"
    )
    val thumbHeightDp by animateDpAsState(
        targetValue = if (isDragging) 19.dp else 16.dp,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "proThumbHeight"
    )

    Column(
        modifier = Modifier.alpha(siblingAlpha),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    color = if (isDragging) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(shadow = textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isDragging) Color.Black.copy(alpha = 0.42f)
                            else if (isModified) LiquidGlassTokens.AccentCrystalSoft
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            width = 0.6.dp,
                            color = if (isModified && !isDragging) {
                                LiquidGlassTokens.AccentCrystal.copy(alpha = 0.50f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(enabled = enabled && !isAnotherScrubbing, onClick = onReset)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = valueBadge,
                        color = if (isDragging || isModified) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(shadow = textShadow)
                    )
                    if (isModified && !isDragging) {
                        ResetIcon(
                            tint = LiquidGlassTokens.AccentCrystal.copy(alpha = 0.90f),
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.alpha(stepAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                trailingHeaderContent?.invoke()
                StepButton(symbol = "−", enabled = enabled, onClick = onStepMinus)
                StepButton(symbol = "+", enabled = enabled, onClick = onStepPlus)
            }
        }

        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
        val clampedVal = value.coerceIn(valueRange.start, valueRange.endInclusive)
        val valueFraction = ((clampedVal - valueRange.start) / span).coerceIn(0f, 1f)
        val defaultFraction = ((defaultValue - valueRange.start) / span).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(34.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = valueBadge
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = clampedVal,
                        range = valueRange
                    )
                    setProgress { target ->
                        if (!enabled) false else {
                            currentOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                            true
                        }
                    }
                }
                .pointerInput(enabled, valueRange, defaultValue, snapTolerance) {
                    if (!enabled) return@pointerInput
                    val padPx = 14.dp.toPx()
                    fun xToSnapped(x: Float): Float {
                        val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val frac = ((x - padPx) / usable).coerceIn(0f, 1f)
                        val raw = valueRange.start + frac * (valueRange.endInclusive - valueRange.start)
                        return if (abs(raw - defaultValue) <= snapTolerance) {
                            if (!wasSnapped) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                wasSnapped = true
                            }
                            defaultValue
                        } else {
                            wasSnapped = false
                            raw
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        scrubController?.beginScrub(scrubId)
                        currentOnDraggingChange(true)
                        try {
                            currentOnValueChange(xToSnapped(down.position.x))
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                currentOnValueChange(xToSnapped(change.position.x))
                                change.consume()
                            }
                        } finally {
                            isDragging = false
                            scrubController?.endScrub(scrubId)
                            currentOnDraggingChange(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 14.dp.toPx()
                val trackW = (size.width - padX * 2f).coerceAtLeast(1f)
                val trackY = size.height * 0.46f
                val trackH = 4.5.dp.toPx()
                val cornerR = trackH * 0.5f

                // 1) Spektrum arka plan rayı
                drawRoundRect(
                    brush = gradient,
                    topLeft = Offset(padX, trackY - cornerR),
                    size = androidx.compose.ui.geometry.Size(trackW, trackH),
                    cornerRadius = CornerRadius(cornerR, cornerR),
                    alpha = if (enabled) 0.94f else 0.35f
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(padX, trackY - cornerR),
                    size = androidx.compose.ui.geometry.Size(trackW, trackH),
                    cornerRadius = CornerRadius(cornerR, cornerR),
                    style = Stroke(width = 0.7.dp.toPx())
                )

                // 2) Altta hassas cetvel çentikleri
                val tickCount = 16
                val tickTop = trackY + cornerR + 3.dp.toPx()
                for (i in 0..tickCount) {
                    val tx = padX + trackW * (i.toFloat() / tickCount)
                    val isMajor = i % 4 == 0
                    val tickLen = if (isMajor) 5.dp.toPx() else 2.8.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = if (isMajor) 0.38f else 0.18f),
                        start = Offset(tx, tickTop),
                        end = Offset(tx, tickTop + tickLen),
                        strokeWidth = if (isMajor) 1.1.dp.toPx() else 0.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // 3) Üstte ince ters üçgen varsayılan değer işareti
                val defX = padX + trackW * defaultFraction
                val triTop = trackY - cornerR - 7.dp.toPx()
                val triBottom = trackY - cornerR - 2.dp.toPx()
                val triHalfW = 3.dp.toPx()
                val notchPath = Path().apply {
                    moveTo(defX - triHalfW, triTop)
                    lineTo(defX + triHalfW, triTop)
                    lineTo(defX, triBottom)
                    close()
                }
                drawPath(
                    path = notchPath,
                    color = LiquidGlassTokens.TextSecondary.copy(alpha = 0.88f),
                    style = Fill
                )

                // 4) Varsayılan ile mevcut değer arası ince parlak vurgu çizgisi
                val thumbX = padX + trackW * valueFraction
                if (abs(thumbX - defX) > 2.dp.toPx()) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.90f),
                        start = Offset(defX, trackY),
                        end = Offset(thumbX, trackY),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // 5) Birleşik Liquid Glass genleşen kristal kapsül düğme
                val rw = thumbWidthDp.toPx()
                val rh = thumbHeightDp.toPx()
                val cr = rh * 0.5f
                val tLeft = thumbX - rw * 0.5f
                val tTop = trackY - rh * 0.5f
                if (isDragging) {
                    drawRoundRect(
                        color = LiquidGlassTokens.AccentCrystal.copy(alpha = 0.22f),
                        topLeft = Offset(tLeft - 3.dp.toPx(), tTop - 3.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(rw + 6.dp.toPx(), rh + 6.dp.toPx()),
                        cornerRadius = CornerRadius(cr + 3.dp.toPx(), cr + 3.dp.toPx())
                    )
                }
                drawRoundRect(
                    color = if (isDragging) Color(0x34FFFFFF) else Color(0xCC161B26),
                    topLeft = Offset(tLeft, tTop),
                    size = androidx.compose.ui.geometry.Size(rw, rh),
                    cornerRadius = CornerRadius(cr, cr)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (enabled) 0.96f else 0.35f),
                            LiquidGlassTokens.AccentCrystal.copy(alpha = if (enabled) 0.84f else 0.30f),
                            Color(0xFFFFD8F0).copy(alpha = if (enabled) 0.72f else 0.25f)
                        ),
                        start = Offset(tLeft, tTop),
                        end = Offset(tLeft + rw, tTop + rh)
                    ),
                    topLeft = Offset(tLeft, tTop),
                    size = androidx.compose.ui.geometry.Size(rw, rh),
                    cornerRadius = CornerRadius(cr, cr),
                    style = Stroke(width = if (isDragging) 2.1.dp.toPx() else 1.75.dp.toPx())
                )
                if (isModified && enabled) {
                    drawCircle(
                        color = LiquidGlassTokens.IndicatorWarm,
                        radius = 2.4.dp.toPx(),
                        center = Offset(thumbX, trackY)
                    )
                }
            }
        }
    }
}

@Composable
internal fun StepButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .size(width = 28.dp, height = 24.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .liquidGlassButton(
                cornerRadius = 8.dp,
                selected = false,
                tintColor = Color(0xFF141822),
                tintAlpha = 0.26f,
                interactionSource = if (enabled) interactionSource else null
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun QuickPillAction(
    text: String,
    highlighted: Boolean = false,
    compact: Boolean = false,
    enabled: Boolean,
    leadingIcon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        highlighted -> LiquidGlassTokens.TextPrimary
        else -> LiquidGlassTokens.TextPrimary
    }

    LiquidGlassPillButton(
        onClick = onClick,
        enabled = enabled,
        selected = highlighted,
        minHeight = 38.dp,
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 14.dp, vertical = 7.dp),
        modifier = Modifier.sizeIn(minWidth = 40.dp)
    ) {
        leadingIcon?.invoke(contentColor)
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun ResolutionSelectorDialog(
    availableResolutions: List<Size>,
    selectedResolution: Size?,
    onSelect: (Size) -> Unit,
    onDismiss: () -> Unit
) {
    val grouped = remember(availableResolutions) {
        availableResolutions
            .sortedByDescending { it.width.toLong() * it.height.toLong() }
            .groupBy { formatAspectRatioTag(it) }
    }
    val preferredOrder = listOf("4:3", "16:9", "1:1", "20:9")
    val availableRatios = remember(grouped) {
        val ordered = preferredOrder.filter { grouped.containsKey(it) }
        val others = grouped.keys.filter { it !in preferredOrder }.sorted()
        ordered + others
    }

    val initialRatioTag = remember(selectedResolution, availableRatios) {
        selectedResolution?.let { formatAspectRatioTag(it) }
            ?.takeIf { it in availableRatios }
            ?: availableRatios.firstOrNull()
            ?: "4:3"
    }
    var selectedRatioTag by remember { mutableStateOf(initialRatioTag) }
    var showAdvanced by remember { mutableStateOf(false) }

    val ratioResolutions = grouped[selectedRatioTag].orEmpty()
    val (primaryList, advancedList) = remember(ratioResolutions) {
        val primary = mutableListOf<Size>()
        val advanced = mutableListOf<Size>()
        for (res in ratioResolutions) {
            val px = res.width.toLong() * res.height.toLong()
            val isNearDuplicate = primary.any { existing ->
                val exPx = existing.width.toLong() * existing.height.toLong()
                abs(exPx - px).toDouble() / maxOf(exPx, 1L).toDouble() < 0.08
            }
            if (isNearDuplicate) {
                advanced.add(res)
            } else {
                primary.add(res)
            }
        }
        primary to advanced
    }

    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        title = {
            Text(
                text = stringResource(R.string.dialog_resolution_title),
                color = LiquidGlassTokens.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        subtitle = {
            Text(
                text = stringResource(R.string.dialog_resolution_subtitle),
                color = LiquidGlassTokens.TextSecondary,
                fontSize = 12.sp
            )
        },
        confirmAction = {
            LiquidGlassPillButton(
                onClick = onDismiss,
                selected = false,
                minHeight = 36.dp
            ) {
                Text(
                    text = stringResource(R.string.dialog_close),
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (availableRatios.size in 2..4) {
                LiquidGlassSegmentedControl(
                    items = availableRatios,
                    selectedItem = selectedRatioTag,
                    onSelect = { ratioTag ->
                        selectedRatioTag = ratioTag
                        showAdvanced = false
                    },
                    labelProvider = { it },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableRatios) { ratioTag ->
                        val isSel = ratioTag == selectedRatioTag
                        LiquidGlassPillButton(
                            onClick = {
                                selectedRatioTag = ratioTag
                                showAdvanced = false
                            },
                            selected = isSel,
                            minHeight = 36.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = ratioTag,
                                color = if (isSel) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(primaryList, key = { "${it.width}x${it.height}" }) { res ->
                    val isSelected = selectedResolution?.let { it.width == res.width && it.height == res.height } == true
                    val isTopRecommended = res == primaryList.firstOrNull()
                    ResolutionItemRow(
                        res = res,
                        isSelected = isSelected,
                        isRecommended = isTopRecommended,
                        onClick = { onSelect(res) }
                    )
                }

                if (advancedList.isNotEmpty()) {
                    item(key = "advanced_toggle") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showAdvanced = !showAdvanced }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${stringResource(R.string.dialog_resolution_advanced)} (${advancedList.size})",
                                color = LiquidGlassTokens.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            ChevronIcon(
                                tint = LiquidGlassTokens.TextSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .rotate(if (showAdvanced) 180f else 0f)
                            )
                        }
                    }
                    if (showAdvanced) {
                        items(advancedList, key = { "adv_${it.width}x${it.height}" }) { res ->
                            val isSelected = selectedResolution?.let { it.width == res.width && it.height == res.height } == true
                            ResolutionItemRow(
                                res = res,
                                isSelected = isSelected,
                                isRecommended = false,
                                onClick = { onSelect(res) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResolutionItemRow(
    res: Size,
    isSelected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .liquidGlassButton(
                cornerRadius = 16.dp,
                selected = isSelected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintAlpha = if (isSelected) 0.65f else 0.16f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatMegapixels(res),
                color = if (isSelected) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "${res.width} × ${res.height}",
                color = LiquidGlassTokens.TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isRecommended) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LiquidGlassTokens.AccentCrystalSoft)
                        .border(0.6.dp, LiquidGlassTokens.AccentCrystal.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dialog_resolution_recommended),
                        color = LiquidGlassTokens.AccentCrystal,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(LiquidGlassTokens.AccentCrystalSoft)
                        .border(0.8.dp, LiquidGlassTokens.AccentCrystal.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCheckIcon(
                        modifier = Modifier.size(12.dp),
                        color = LiquidGlassTokens.TextPrimary,
                        strokeWidth = 2.dp
                    )
                }
            }
        }
    }
}

// --- Özel Keskin Vektör İkonları (Canvas) ---

@Composable
internal fun GridIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val x1 = size.width / 3f
        val x2 = size.width * 2f / 3f
        val y1 = size.height / 3f
        val y2 = size.height * 2f / 3f
        drawLine(tint, Offset(x1, 0f), Offset(x1, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(x2, 0f), Offset(x2, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(0f, y1), Offset(size.width, y1), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(0f, y2), Offset(size.width, y2), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun ChevronIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.2f, size.height * 0.35f)
            lineTo(size.width * 0.5f, size.height * 0.68f)
            lineTo(size.width * 0.8f, size.height * 0.35f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
internal fun TimerIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.56f
        val r = size.minDimension * 0.38f
        drawCircle(tint, radius = r, center = Offset(cx, cy), style = Stroke(width = stroke))
        drawLine(tint, Offset(cx - r * 0.35f, size.height * 0.08f), Offset(cx + r * 0.35f, size.height * 0.08f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx, cy), Offset(cx + r * 0.45f, cy - r * 0.45f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun LevelIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.6.dp.toPx()
        val cy = size.height * 0.5f
        drawLine(tint, Offset(size.width * 0.08f, cy), Offset(size.width * 0.34f, cy), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.66f, cy), Offset(size.width * 0.92f, cy), stroke, cap = StrokeCap.Round)
        drawCircle(tint, radius = size.minDimension * 0.14f, center = Offset(size.width * 0.5f, cy), style = Stroke(width = stroke))
    }
}

@Composable
internal fun ShieldIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.5f, size.height * 0.08f)
            lineTo(size.width * 0.86f, size.height * 0.24f)
            lineTo(size.width * 0.86f, size.height * 0.52f)
            quadraticTo(size.width * 0.86f, size.height * 0.80f, size.width * 0.5f, size.height * 0.94f)
            quadraticTo(size.width * 0.14f, size.height * 0.80f, size.width * 0.14f, size.height * 0.52f)
            lineTo(size.width * 0.14f, size.height * 0.24f)
            close()
        }
        drawPath(path, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
    }
}

@Composable
internal fun ZebraIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        drawRoundRect(
            color = tint,
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawLine(tint, Offset(size.width * 0.18f, size.height * 0.55f), Offset(size.width * 0.55f, size.height * 0.18f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.22f, size.height * 0.84f), Offset(size.width * 0.84f, size.height * 0.22f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.52f, size.height * 0.84f), Offset(size.width * 0.84f, size.height * 0.52f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun TargetCrosshairIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.34f
        drawCircle(tint, radius = r, center = Offset(cx, cy), style = Stroke(width = stroke))
        drawLine(tint, Offset(cx, size.height * 0.04f), Offset(cx, cy - r * 0.6f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx, cy + r * 0.6f), Offset(cx, size.height * 0.96f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.04f, cy), Offset(cx - r * 0.6f, cy), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(cx + r * 0.6f, cy), Offset(size.width * 0.96f, cy), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun PipetteIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        drawLine(tint, Offset(size.width * 0.22f, size.height * 0.78f), Offset(size.width * 0.70f, size.height * 0.30f), stroke, cap = StrokeCap.Round)
        drawCircle(tint, radius = size.minDimension * 0.16f, center = Offset(size.width * 0.76f, size.height * 0.24f), style = Stroke(width = stroke))
        drawLine(tint, Offset(size.width * 0.52f, size.height * 0.24f), Offset(size.width * 0.76f, size.height * 0.48f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun SparkleAutoIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val path = Path().apply {
            moveTo(cx, size.height * 0.08f)
            quadraticTo(cx, cy, size.width * 0.92f, cy)
            quadraticTo(cx, cy, cx, size.height * 0.92f)
            quadraticTo(cx, cy, size.width * 0.08f, cy)
            quadraticTo(cx, cy, cx, size.height * 0.08f)
            close()
        }
        drawPath(path, color = tint, style = Fill)
    }
}

@Composable
internal fun ResetIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.6.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.34f
        drawArc(
            color = tint,
            startAngle = -140f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        val tipRad = Math.toRadians(-140.0)
        val tipX = cx + (cos(tipRad) * r).toFloat()
        val tipY = cy + (sin(tipRad) * r).toFloat()
        val barb = r * 0.48f
        val a1 = Math.toRadians(-8.0)
        val a2 = Math.toRadians(-98.0)
        val arrow = Path().apply {
            moveTo(tipX + (cos(a1) * barb).toFloat(), tipY + (sin(a1) * barb).toFloat())
            lineTo(tipX, tipY)
            lineTo(tipX + (cos(a2) * barb).toFloat(), tipY + (sin(a2) * barb).toFloat())
        }
        drawPath(
            path = arrow,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
internal fun GalleryIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        drawRoundRect(
            color = tint,
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = stroke)
        )
        val mountain = Path().apply {
            moveTo(size.width * 0.14f, size.height * 0.78f)
            lineTo(size.width * 0.42f, size.height * 0.46f)
            lineTo(size.width * 0.60f, size.height * 0.66f)
            lineTo(size.width * 0.74f, size.height * 0.52f)
            lineTo(size.width * 0.88f, size.height * 0.78f)
        }
        drawPath(mountain, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(tint, radius = size.minDimension * 0.09f, center = Offset(size.width * 0.30f, size.height * 0.30f))
    }
}

@Composable
internal fun PresetStarIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val outer = size.minDimension * 0.44f
        val inner = outer * 0.44f
        val path = Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val r = if (i % 2 == 0) outer else inner
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
    }
}

@Composable
internal fun WhiteBalanceIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.24f
        drawCircle(tint, radius = r, center = Offset(cx, cy), style = Stroke(width = stroke))
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val x0 = cx + (cos(angle) * (r + size.minDimension * 0.11f)).toFloat()
            val y0 = cy + (sin(angle) * (r + size.minDimension * 0.11f)).toFloat()
            val x1 = cx + (cos(angle) * (size.minDimension * 0.46f)).toFloat()
            val y1 = cy + (sin(angle) * (size.minDimension * 0.46f)).toFloat()
            drawLine(tint, Offset(x0, y0), Offset(x1, y1), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun ExposureIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        drawRoundRect(
            color = tint,
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawLine(tint, Offset(size.width * 0.22f, size.height * 0.78f), Offset(size.width * 0.78f, size.height * 0.22f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.22f, size.height * 0.32f), Offset(size.width * 0.44f, size.height * 0.32f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.33f, size.height * 0.21f), Offset(size.width * 0.33f, size.height * 0.43f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.56f, size.height * 0.70f), Offset(size.width * 0.78f, size.height * 0.70f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun ColorWheelIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val r = size.minDimension * 0.26f
        drawCircle(tint, radius = r, center = Offset(size.width * 0.50f, size.height * 0.34f), style = Stroke(width = stroke))
        drawCircle(tint, radius = r, center = Offset(size.width * 0.34f, size.height * 0.64f), style = Stroke(width = stroke))
        drawCircle(tint, radius = r, center = Offset(size.width * 0.66f, size.height * 0.64f), style = Stroke(width = stroke))
    }
}

@Composable
internal fun MeteringFrameIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val m = size.minDimension * 0.12f
        val c = size.minDimension * 0.26f
        val r = size.width - m
        val b = size.height - m
        drawLine(tint, Offset(m, m), Offset(m + c, m), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(m, m), Offset(m, m + c), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(r, m), Offset(r - c, m), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(r, m), Offset(r, m + c), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(m, b), Offset(m + c, b), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(m, b), Offset(m, b - c), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(r, b), Offset(r - c, b), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(r, b), Offset(r, b - c), stroke, cap = StrokeCap.Round)
        drawCircle(tint, radius = size.minDimension * 0.11f, center = Offset(size.width * 0.5f, size.height * 0.5f))
    }
}

@Composable
internal fun CompareEyeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val cy = size.height * 0.5f
        val eye = Path().apply {
            moveTo(size.width * 0.08f, cy)
            quadraticTo(size.width * 0.5f, size.height * 0.10f, size.width * 0.92f, cy)
            quadraticTo(size.width * 0.5f, size.height * 0.90f, size.width * 0.08f, cy)
            close()
        }
        drawPath(eye, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
        drawCircle(tint, radius = size.minDimension * 0.15f, center = Offset(size.width * 0.5f, cy))
    }
}

@Composable
internal fun FlashIcon(mode: FlashMode, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val bolt = Path().apply {
            moveTo(size.width * 0.58f, size.height * 0.06f)
            lineTo(size.width * 0.22f, size.height * 0.54f)
            lineTo(size.width * 0.50f, size.height * 0.54f)
            lineTo(size.width * 0.38f, size.height * 0.94f)
            lineTo(size.width * 0.78f, size.height * 0.44f)
            lineTo(size.width * 0.50f, size.height * 0.44f)
            close()
        }
        if (mode == FlashMode.ON || mode == FlashMode.TORCH) {
            drawPath(bolt, color = tint, style = Fill)
        } else {
            drawPath(bolt, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
        }
        if (mode == FlashMode.OFF) {
            drawLine(
                color = tint,
                start = Offset(size.width * 0.14f, size.height * 0.14f),
                end = Offset(size.width * 0.86f, size.height * 0.86f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        } else if (mode == FlashMode.AUTO) {
            drawCircle(tint, radius = size.minDimension * 0.10f, center = Offset(size.width * 0.82f, size.height * 0.82f))
        }
    }
}

@Composable
internal fun FlipCameraIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.65.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = size.minDimension * 0.34f
        val arcTopLeft = Offset(cx - r, cy - r)
        val arcSize = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)

        drawArc(
            color = tint,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawArc(
            color = tint,
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        fun drawArrowHead(endAngleDeg: Double) {
            val endRad = Math.toRadians(endAngleDeg)
            val tx = cx + r * cos(endRad).toFloat()
            val ty = cy + r * sin(endRad).toFloat()
            val wingLen = r * 0.48f
            val backDeg = endAngleDeg - 90.0
            val w1Rad = Math.toRadians(backDeg - 38.0)
            val w2Rad = Math.toRadians(backDeg + 38.0)
            val arrowPath = Path().apply {
                moveTo(tx + wingLen * cos(w1Rad).toFloat(), ty + wingLen * sin(w1Rad).toFloat())
                lineTo(tx, ty)
                lineTo(tx + wingLen * cos(w2Rad).toFloat(), ty + wingLen * sin(w2Rad).toFloat())
            }
            drawPath(
                path = arrowPath,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        drawArrowHead(335.0)
        drawArrowHead(155.0)
    }
}

@Composable
internal fun SwapChannelIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        drawLine(tint, Offset(size.width * 0.14f, size.height * 0.32f), Offset(size.width * 0.84f, size.height * 0.32f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.66f, size.height * 0.16f), Offset(size.width * 0.84f, size.height * 0.32f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.66f, size.height * 0.48f), Offset(size.width * 0.84f, size.height * 0.32f), stroke, cap = StrokeCap.Round)

        drawLine(tint, Offset(size.width * 0.86f, size.height * 0.68f), Offset(size.width * 0.16f, size.height * 0.68f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.34f, size.height * 0.52f), Offset(size.width * 0.16f, size.height * 0.68f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.34f, size.height * 0.84f), Offset(size.width * 0.16f, size.height * 0.68f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun ShareIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val r = size.minDimension * 0.13f
        val pLeft = Offset(size.width * 0.22f, size.height * 0.50f)
        val pTop = Offset(size.width * 0.76f, size.height * 0.20f)
        val pBot = Offset(size.width * 0.76f, size.height * 0.80f)
        drawLine(tint, pLeft, pTop, stroke, cap = StrokeCap.Round)
        drawLine(tint, pLeft, pBot, stroke, cap = StrokeCap.Round)
        drawCircle(tint, radius = r, center = pLeft)
        drawCircle(tint, radius = r, center = pTop)
        drawCircle(tint, radius = r, center = pBot)
    }
}

@Composable
internal fun SaveIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        val cx = size.width * 0.50f
        drawLine(tint, Offset(cx, size.height * 0.12f), Offset(cx, size.height * 0.66f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.28f, size.height * 0.46f), Offset(cx, size.height * 0.68f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.72f, size.height * 0.46f), Offset(cx, size.height * 0.68f), stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.16f, size.height * 0.86f), Offset(size.width * 0.84f, size.height * 0.86f), stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun SettingsGearIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.45.dp.toPx()
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val innerR = size.minDimension * 0.19f
        val outerR = size.minDimension * 0.36f
        val toothOuter = size.minDimension * 0.47f
        drawCircle(tint, radius = innerR, center = Offset(cx, cy), style = Stroke(width = stroke))
        drawCircle(tint, radius = outerR, center = Offset(cx, cy), style = Stroke(width = stroke))
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val x0 = cx + (cos(angle) * outerR).toFloat()
            val y0 = cy + (sin(angle) * outerR).toFloat()
            val x1 = cx + (cos(angle) * toothOuter).toFloat()
            val y1 = cy + (sin(angle) * toothOuter).toFloat()
            drawLine(tint, Offset(x0, y0), Offset(x1, y1), strokeWidth = stroke * 1.15f, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun LockIcon(locked: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val bodyTop = size.height * 0.46f
        val bodyH = size.height * 0.46f
        val bodyW = size.width * 0.68f
        val bodyLeft = (size.width - bodyW) * 0.5f
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = androidx.compose.ui.geometry.Size(bodyW, bodyH),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = stroke)
        )
        val archW = size.width * 0.40f
        val archLeft = (size.width - archW) * 0.5f
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = if (locked) 180f else 135f,
            useCenter = false,
            topLeft = Offset(archLeft, size.height * 0.14f),
            size = androidx.compose.ui.geometry.Size(archW, size.height * 0.56f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        if (locked) {
            drawCircle(tint, radius = size.minDimension * 0.08f, center = Offset(size.width * 0.5f, bodyTop + bodyH * 0.5f))
        }
    }
}

internal fun formatSigned(value: Float): String {
    val intVal = value.roundToInt()
    return when {
        intVal > 0 -> "+$intVal"
        intVal < 0 -> "−${abs(intVal)}"
        else -> "0"
    }
}

internal fun formatSignedDecimal(value: Float, locale: Locale): String {
    val formatted = String.format(locale, "%.1f", abs(value))
    return when {
        value > 0.05f -> "+$formatted"
        value < -0.05f -> "−$formatted"
        else -> String.format(locale, "%.1f", 0f)
    }
}

