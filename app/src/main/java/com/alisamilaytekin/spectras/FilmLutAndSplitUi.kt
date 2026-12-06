package com.alisamilaytekin.spectras

import android.util.Range
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

internal enum class FilmLutSubTool {
    HALATION,
    GRAIN,
    VIGNETTE,
    CUBE_LUT
}

internal enum class ExposureControlSubMode {
    AUTO_EV,
    MANUAL_ISO,
    MANUAL_SHUTTER
}

internal val STANDARD_SHUTTER_NS_STOPS: List<Long> = listOf(
    125_000L,       // 1/8000s
    250_000L,       // 1/4000s
    500_000L,       // 1/2000s
    1_000_000L,     // 1/1000s
    2_000_000L,     // 1/500s
    4_000_000L,     // 1/250s
    8_000_000L,     // 1/125s
    16_666_667L,    // 1/60s
    33_333_333L,    // 1/30s
    66_666_667L,    // 1/15s
    125_000_000L,   // 1/8s
    250_000_000L,   // 1/4s
    500_000_000L,   // 1/2s
    1_000_000_000L, // 1s
    2_000_000_000L, // 2s
    4_000_000_000L  // 4s
)

internal fun formatShutterSpeed(exposureNs: Long): String {
    if (exposureNs <= 0L) return "1/125s"
    return if (exposureNs >= 950_000_000L) {
        val secs = exposureNs / 1_000_000_000.0
        val rounded = (secs * 10.0).roundToInt() / 10.0
        if (abs(rounded - rounded.roundToInt()) < 0.05) {
            "${rounded.roundToInt()}s"
        } else {
            String.format(Locale.US, "%.1fs", rounded)
        }
    } else if (exposureNs >= 300_000_000L) {
        val denom = (1_000_000_000.0 / exposureNs).roundToInt().coerceAtLeast(2)
        "1/${denom}s"
    } else {
        val denom = (1_000_000_000.0 / exposureNs).roundToInt().coerceAtLeast(2)
        val cleanDenom = when {
            denom >= 1500 -> ((denom + 250) / 500) * 500
            denom >= 200 -> ((denom + 25) / 50) * 50
            denom >= 25 -> ((denom + 2) / 5) * 5
            else -> denom
        }
        "1/${cleanDenom}s"
    }
}

/**
 * Compact pill button placed next to Compare Eye icon in Camera & Studio to toggle Live Split-Screen Wipe.
 */
@Composable
internal fun SplitWipeTogglePill(
    active: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active) LightroomTokens.AccentBlue else Color(0xCC161618))
            .border(
                0.7.dp,
                if (active) LightroomTokens.AccentBlue else LightroomTokens.ButtonBorder,
                RoundedCornerShape(50)
            )
            .clickable { onToggle() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Canvas(modifier = Modifier.size(13.dp)) {
            val w = size.width
            val h = size.height
            val sw = 1.4.dp.toPx()
            drawRoundRect(
                color = LightroomTokens.TextPrimary,
                topLeft = Offset(1f, 1f),
                size = Size(w - 2f, h - 2f),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                style = Stroke(sw)
            )
            drawRect(
                color = LightroomTokens.TextPrimary.copy(alpha = 0.75f),
                topLeft = Offset(1f, 1f),
                size = Size((w - 2f) * 0.5f, h - 2f)
            )
        }
        Text(
            text = stringResource(R.string.split_wipe_btn),
            color = LightroomTokens.TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Draggable Before | After split-curtain handle overlay for Camera, Live Video, and Studio.
 * Only intercepts horizontal drags near the handle/curtain so pipette/focus taps keep working.
 */
@Composable
internal fun LiveSplitWipeOverlay(
    splitPos: Float,
    onSplitPosChange: (Float) -> Unit,
    drawDividerLineInCompose: Boolean = false,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current
    val clamped = splitPos.coerceIn(0.06f, 0.94f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz -> widthPx = sz.width.toFloat().coerceAtLeast(1f) }
    ) {
        if (drawDividerLineInCompose) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val x = size.width * clamped
                drawLine(
                    color = Color.White.copy(alpha = 0.88f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }

        // Top subtle BEFORE / AFTER badges
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 44.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (clamped > 0.18f) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xB8000000))
                        .border(0.6.dp, LightroomTokens.ButtonBorder, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.export_badge_before),
                        color = LightroomTokens.TextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Box(modifier = Modifier.size(1.dp))
            }

            if (clamped < 0.82f) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xB8000000))
                        .border(0.6.dp, LightroomTokens.AccentBlue, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.export_badge_after),
                        color = LightroomTokens.TextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Draggable pill thumb centered vertically at x = clamped * widthPx
        val handleWidthDp = 42.dp
        val handleHalfPx = with(density) { (handleWidthDp * 0.5f).toPx() }
        val handleX = (widthPx * clamped - handleHalfPx).roundToInt()

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(handleX, 0) }
                .size(width = handleWidthDp, height = 56.dp)
                .pointerInput(widthPx) {
                    var curPos = clamped
                    detectHorizontalDragGestures(
                        onDragStart = { curPos = splitPos.coerceIn(0.06f, 0.94f) },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            curPos = (curPos + dragAmount / widthPx.coerceAtLeast(1f)).coerceIn(0.06f, 0.94f)
                            onSplitPosChange(curPos)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xE6161618))
                    .border(1.2.dp, Color.White, RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "◂│▸",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Shared Analog Film FX (Halation, 35mm Grain, Vignette, '98 Date Stamp) + 3D .cube LUT control section.
 */
@Composable
internal fun FilmFxAndLutDeckSection(
    lookGrade: LookGradeParams,
    onUpdateLookGrade: (LookGradeParams) -> Unit,
    savedLuts: List<CubeLutData>,
    activeLut: CubeLutData?,
    lutIntensity: Float,
    onSelectLut: (CubeLutData?) -> Unit,
    onLutIntensityChange: (Float) -> Unit,
    onImportCubeClick: () -> Unit,
    onExportCubeClick: () -> Unit,
    onDeleteLut: (CubeLutData) -> Unit,
    enabled: Boolean,
    ghostAlpha: Float = 1f,
    onDraggingChange: (Boolean) -> Unit = {}
) {
    var subTool by remember { mutableStateOf(FilmLutSubTool.HALATION) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(ghostAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                LightroomUnderlineTabBar(
                    items = listOf(
                        Triple(FilmLutSubTool.HALATION, stringResource(R.string.film_fx_halation), lookGrade.halation > 0.01f),
                        Triple(FilmLutSubTool.GRAIN, stringResource(R.string.film_fx_grain), lookGrade.grain > 0.01f),
                        Triple(FilmLutSubTool.VIGNETTE, stringResource(R.string.film_fx_vignette), lookGrade.vignette > 0.01f),
                        Triple(FilmLutSubTool.CUBE_LUT, "3D LUT", activeLut != null)
                    ),
                    selected = subTool,
                    enabled = enabled,
                    onSelect = { subTool = it }
                )
            }

            // 1-tap '98 Retro Quartz Date Stamp toggle
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (lookGrade.dateStampEnabled) LightroomTokens.AccentBlue
                        else LightroomTokens.ElevatedSurface
                    )
                    .clickable(enabled = enabled) {
                        onUpdateLookGrade(lookGrade.copy(dateStampEnabled = !lookGrade.dateStampEnabled))
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.film_fx_date_short),
                    color = if (lookGrade.dateStampEnabled) Color.White else LightroomTokens.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        when (subTool) {
            FilmLutSubTool.HALATION -> {
                LightroomSlider(
                    label = stringResource(R.string.film_fx_halation),
                    valueText = "${(lookGrade.halation * 100f).roundToInt()}%",
                    value = lookGrade.halation,
                    defaultValue = 0f,
                    valueRange = 0f..1f,
                    enabled = enabled,
                    isModified = lookGrade.halation > 0.01f,
                    snapTolerance = 0.03f,
                    onDraggingChange = onDraggingChange,
                    onReset = { onUpdateLookGrade(lookGrade.copy(halation = 0f)) },
                    onValueChange = { onUpdateLookGrade(lookGrade.copy(halation = it)) }
                )
            }

            FilmLutSubTool.GRAIN -> {
                LightroomSlider(
                    label = stringResource(R.string.film_fx_grain),
                    valueText = "${(lookGrade.grain * 100f).roundToInt()}%",
                    value = lookGrade.grain,
                    defaultValue = 0f,
                    valueRange = 0f..1f,
                    enabled = enabled,
                    isModified = lookGrade.grain > 0.01f,
                    snapTolerance = 0.03f,
                    onDraggingChange = onDraggingChange,
                    onReset = { onUpdateLookGrade(lookGrade.copy(grain = 0f)) },
                    onValueChange = { onUpdateLookGrade(lookGrade.copy(grain = it)) }
                )
            }

            FilmLutSubTool.VIGNETTE -> {
                LightroomSlider(
                    label = stringResource(R.string.film_fx_vignette),
                    valueText = "${(lookGrade.vignette * 100f).roundToInt()}%",
                    value = lookGrade.vignette,
                    defaultValue = 0f,
                    valueRange = 0f..1f,
                    enabled = enabled,
                    isModified = lookGrade.vignette > 0.01f,
                    snapTolerance = 0.03f,
                    onDraggingChange = onDraggingChange,
                    onReset = { onUpdateLookGrade(lookGrade.copy(vignette = 0f)) },
                    onValueChange = { onUpdateLookGrade(lookGrade.copy(vignette = it)) }
                )
            }

            FilmLutSubTool.CUBE_LUT -> {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(ghostAlpha),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "lut_import_btn") {
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(LightroomTokens.AccentBlue)
                                .clickable(enabled = enabled) { onImportCubeClick() }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.lut_import_btn),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    item(key = "lut_export_btn") {
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(LightroomTokens.ElevatedSurface)
                                .clickable(enabled = enabled) { onExportCubeClick() }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.lut_export_btn),
                                color = LightroomTokens.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (activeLut != null) {
                        item(key = "lut_none_btn") {
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LightroomTokens.SubtleSurface)
                                    .clickable(enabled = enabled) { onSelectLut(null) }
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.lut_none),
                                    color = LightroomTokens.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    items(savedLuts, key = { it.id }) { lut ->
                        val selected = activeLut?.id == lut.id
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) LightroomTokens.AccentBlueSoft else LightroomTokens.SubtleSurface)
                                .border(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) LightroomTokens.AccentBlue else LightroomTokens.Hairline,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = enabled) {
                                    onSelectLut(if (selected) null else lut)
                                }
                                .padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = lut.name,
                                color = if (selected) Color.White else LightroomTokens.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { onDeleteLut(lut) },
                                contentAlignment = Alignment.Center
                            ) {
                                LrCloseXIcon(tint = LightroomTokens.TextSecondary, modifier = Modifier.size(10.dp))
                            }
                        }
                    }
                }

                if (activeLut != null) {
                    LightroomSlider(
                        label = "${activeLut.name} · ${stringResource(R.string.slider_filter_strength)}",
                        valueText = "${(lutIntensity * 100f).roundToInt()}%",
                        value = lutIntensity,
                        defaultValue = 1f,
                        valueRange = 0f..1f,
                        enabled = enabled,
                        isModified = lutIntensity < 0.98f,
                        snapTolerance = 0.04f,
                        onDraggingChange = onDraggingChange,
                        onReset = { onLutIntensityChange(1f) },
                        onValueChange = { onLutIntensityChange(it) }
                    )
                }
            }
        }
    }
}

/**
 * Hardware Camera2 Manual ISO & Shutter Speed (Long Exposure) controls inside Pro Exposure tab.
 */
@Composable
internal fun ManualIsoShutterControls(
    subMode: ExposureControlSubMode,
    onSubModeChange: (ExposureControlSubMode) -> Unit,
    manualExposureActive: Boolean,
    isoValue: Int,
    isoRange: Range<Int>,
    shutterNs: Long,
    shutterRangeNs: Range<Long>,
    manualMeterEv: Float = 0f,
    onUpdateIso: (Int) -> Unit,
    onUpdateShutterNs: (Long) -> Unit,
    onSwitchToAutoEv: () -> Unit,
    enabled: Boolean,
    ghostAlpha: Float = 1f,
    onDraggingChange: (Boolean) -> Unit = {},
    autoEvContent: @Composable () -> Unit
) {
    val safeIsoMin = isoRange.lower.coerceAtLeast(25)
    val safeIsoMax = isoRange.upper.coerceAtMost(12800).coerceAtLeast(safeIsoMin + 50)
    val validStops = remember(shutterRangeNs) {
        val filtered = STANDARD_SHUTTER_NS_STOPS.filter {
            it >= shutterRangeNs.lower && it <= shutterRangeNs.upper
        }
        filtered.ifEmpty {
            listOf(shutterRangeNs.lower, shutterRangeNs.upper).distinct()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SegmentedChoiceRow(
            options = listOf(
                ExposureControlSubMode.AUTO_EV to stringResource(R.string.exp_mode_auto_ev),
                ExposureControlSubMode.MANUAL_ISO to "ISO · ${if (manualExposureActive) isoValue else stringResource(R.string.mode_auto)}",
                ExposureControlSubMode.MANUAL_SHUTTER to "${stringResource(R.string.exp_mode_shutter)} · ${if (manualExposureActive) formatShutterSpeed(shutterNs) else stringResource(R.string.mode_auto)}"
            ),
            selected = subMode,
            enabled = enabled,
            modifier = Modifier.alpha(ghostAlpha),
            onSelect = { next ->
                onSubModeChange(next)
                if (next == ExposureControlSubMode.AUTO_EV) {
                    onSwitchToAutoEv()
                }
            }
        )

        if (manualExposureActive) {
            val clampedMeter = manualMeterEv.coerceIn(-3f, 3f)
            val meterColor = when {
                abs(clampedMeter) <= 0.45f -> IrPalette.IrEmerald
                abs(clampedMeter) <= 1.65f -> IrPalette.IrAmber
                else -> IrPalette.IrCoral
            }
            val signedMeter = String.format(Locale.US, "%+.1f EV", clampedMeter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(ghostAlpha)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(0.7.dp, IrPalette.BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.manual_ev_meter_label),
                    color = IrPalette.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                ) {
                    val w = size.width
                    val cy = size.height * 0.5f
                    drawLine(
                        color = Color.White.copy(alpha = 0.16f),
                        start = Offset(0f, cy),
                        end = Offset(w, cy),
                        strokeWidth = 2.dp.toPx()
                    )
                    for (step in -3..3) {
                        val tx = ((step + 3) / 6f) * w
                        val tickH = if (step == 0) 10.dp.toPx() else 6.dp.toPx()
                        drawLine(
                            color = if (step == 0) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.28f),
                            start = Offset(tx, cy - tickH * 0.5f),
                            end = Offset(tx, cy + tickH * 0.5f),
                            strokeWidth = if (step == 0) 1.5.dp.toPx() else 1.dp.toPx()
                        )
                    }
                    val needleX = ((clampedMeter + 3f) / 6f) * w
                    drawLine(
                        color = meterColor.copy(alpha = 0.55f),
                        start = Offset(w * 0.5f, cy),
                        end = Offset(needleX, cy),
                        strokeWidth = 3.dp.toPx()
                    )
                    drawCircle(
                        color = meterColor,
                        radius = 4.5.dp.toPx(),
                        center = Offset(needleX, cy)
                    )
                }
                Text(
                    text = signedMeter,
                    color = meterColor,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        when (subMode) {
            ExposureControlSubMode.AUTO_EV -> autoEvContent()

            ExposureControlSubMode.MANUAL_ISO -> {
                val logMin = ln(safeIsoMin.toDouble()).toFloat()
                val logMax = ln(safeIsoMax.toDouble()).toFloat()
                val curLog = ln(isoValue.coerceIn(safeIsoMin, safeIsoMax).toDouble()).toFloat()

                ProGradientSliderRow(
                    label = "ISO",
                    valueBadge = "ISO $isoValue",
                    isModified = manualExposureActive,
                    value = curLog,
                    defaultValue = ln(100.coerceIn(safeIsoMin, safeIsoMax).toDouble()).toFloat(),
                    snapTolerance = 0.05f,
                    valueRange = logMin..logMax,
                    enabled = enabled,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF0F172A), Color(0xFF0EA5E9), Color(0xFFF59E0B))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = {
                        val next = (isoValue * 0.8f).roundToInt().coerceIn(safeIsoMin, safeIsoMax)
                        onUpdateIso(next)
                    },
                    onStepPlus = {
                        val next = (isoValue * 1.25f).roundToInt().coerceIn(safeIsoMin, safeIsoMax)
                        onUpdateIso(next)
                    },
                    onReset = { onSwitchToAutoEv(); onSubModeChange(ExposureControlSubMode.AUTO_EV) },
                    onValueChange = { lv ->
                        val rawIso = kotlin.math.exp(lv.toDouble()).roundToInt()
                        val stepped = ((rawIso + 5) / 10) * 10
                        onUpdateIso(stepped.coerceIn(safeIsoMin, safeIsoMax))
                    }
                )
            }

            ExposureControlSubMode.MANUAL_SHUTTER -> {
                val stopCount = validStops.size.coerceAtLeast(2)
                val nearestIdx = validStops.indices.minByOrNull { idx ->
                    abs(ln(validStops[idx].toDouble()) - ln(shutterNs.coerceAtLeast(1L).toDouble()))
                } ?: 0

                ProGradientSliderRow(
                    label = stringResource(R.string.exp_mode_shutter),
                    valueBadge = formatShutterSpeed(shutterNs),
                    isModified = manualExposureActive,
                    value = nearestIdx.toFloat(),
                    defaultValue = (validStops.indexOfFirst { it >= 8_000_000L }.takeIf { it >= 0 } ?: (stopCount / 2)).toFloat(),
                    snapTolerance = 0.25f,
                    valueRange = 0f..(stopCount - 1).toFloat(),
                    enabled = enabled,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF38BDF8), Color(0xFF94A3B8), Color(0xFFF97316))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = {
                        val prev = (nearestIdx - 1).coerceIn(0, stopCount - 1)
                        onUpdateShutterNs(validStops[prev])
                    },
                    onStepPlus = {
                        val next = (nearestIdx + 1).coerceIn(0, stopCount - 1)
                        onUpdateShutterNs(validStops[next])
                    },
                    onReset = { onSwitchToAutoEv(); onSubModeChange(ExposureControlSubMode.AUTO_EV) },
                    onValueChange = { fIdx ->
                        val idx = fIdx.roundToInt().coerceIn(0, stopCount - 1)
                        onUpdateShutterNs(validStops[idx])
                    }
                )
            }
        }
    }
}
