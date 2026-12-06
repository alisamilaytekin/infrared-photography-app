@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal enum class ColorZonesChannel {
    HUE,
    SAT,
    LUM
}

/**
 * Single control node on the 360° Darktable Color Zones spline.
 * @param hue Degrees in [0, 360)
 * @param value Normalized adjustment in [-1, 1] (0 = neutral; for HUE ±1 = ±180°, for SAT/LUM ±1 = ±100%)
 */
internal data class ColorZonesNode(
    val hue: Float,
    val value: Float = 0f
)

internal data class ColorZonesConfig(
    val hueNodes: List<ColorZonesNode> = DEFAULT_NODES,
    val satNodes: List<ColorZonesNode> = DEFAULT_NODES,
    val lumNodes: List<ColorZonesNode> = DEFAULT_NODES
) {
    companion object {
        val DEFAULT_ANCHOR_HUES = listOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)
        val DEFAULT_NODES: List<ColorZonesNode> = DEFAULT_ANCHOR_HUES.map { ColorZonesNode(it, 0f) }

        fun isListModified(nodes: List<ColorZonesNode>): Boolean =
            nodes.any { abs(it.value) > 0.008f }
    }

    val isModified: Boolean
        get() = isListModified(hueNodes) || isListModified(satNodes) || isListModified(lumNodes)

    fun isChannelModified(channel: ColorZonesChannel): Boolean = isListModified(nodesFor(channel))

    fun nodesFor(channel: ColorZonesChannel): List<ColorZonesNode> = when (channel) {
        ColorZonesChannel.HUE -> hueNodes
        ColorZonesChannel.SAT -> satNodes
        ColorZonesChannel.LUM -> lumNodes
    }

    fun withNodes(channel: ColorZonesChannel, nodes: List<ColorZonesNode>): ColorZonesConfig {
        val norm = normalizeZoneNodes(nodes)
        return when (channel) {
            ColorZonesChannel.HUE -> copy(hueNodes = norm)
            ColorZonesChannel.SAT -> copy(satNodes = norm)
            ColorZonesChannel.LUM -> copy(lumNodes = norm)
        }
    }

    fun resetChannel(channel: ColorZonesChannel): ColorZonesConfig = withNodes(channel, DEFAULT_NODES)

    val cacheKey: Int
        get() {
            var h = 17
            fun mixList(list: List<ColorZonesNode>) {
                h = 31 * h + list.size
                for (n in list) {
                    h = 31 * h + (n.hue * 10f).roundToInt()
                    h = 31 * h + (n.value * 1000f).roundToInt()
                }
            }
            mixList(hueNodes)
            mixList(satNodes)
            mixList(lumNodes)
            return h
        }
}

internal fun normalizeZoneNodes(nodes: List<ColorZonesNode>): List<ColorZonesNode> {
    if (nodes.isEmpty()) return ColorZonesConfig.DEFAULT_NODES
    val sorted = nodes
        .map { ColorZonesNode(((it.hue % 360f) + 360f) % 360f, it.value.coerceIn(-1f, 1f)) }
        .sortedBy { it.hue }
    val merged = ArrayList<ColorZonesNode>(sorted.size)
    for (pt in sorted) {
        if (merged.isNotEmpty() && abs(pt.hue - merged.last().hue) < 4f) {
            merged[merged.lastIndex] = pt
        } else {
            merged.add(pt)
        }
    }
    if (merged.size > 1 && (360f - merged.last().hue + merged.first().hue) < 4f) {
        merged.removeAt(merged.lastIndex)
    }
    return if (merged.size >= 2) merged else ColorZonesConfig.DEFAULT_NODES
}

/**
 * Periodic Fritsch-Carlson monotone cubic Hermite spline across [0°, 360°),
 * sampled at 256 bins (`hue = i * 360f / 256f`).
 * Guarantees smooth C1 wrap-around across 0°/360° with zero overshoot or ringing.
 */
internal fun evaluatePeriodicMonotoneCurve256(nodes: List<ColorZonesNode>): FloatArray {
    val pts = normalizeZoneNodes(nodes)
    val n = pts.size
    if (n < 2 || !ColorZonesConfig.isListModified(pts)) {
        return FloatArray(256) { 0f }
    }

    // Periodic segment lengths and secant slopes
    val h = FloatArray(n)
    val delta = FloatArray(n)
    for (k in 0 until n) {
        val nextIdx = (k + 1) % n
        val rawDx = if (nextIdx == 0) (pts[0].hue + 360f - pts[k].hue) else (pts[nextIdx].hue - pts[k].hue)
        val dx = rawDx.coerceAtLeast(1e-3f)
        h[k] = dx
        delta[k] = (pts[nextIdx].value - pts[k].value) / dx
    }

    // Tangents with periodic Fritsch-Carlson monotonicity constraint
    val m = FloatArray(n)
    for (k in 0 until n) {
        val prev = (k - 1 + n) % n
        val d0 = delta[prev]
        val d1 = delta[k]
        m[k] = if (d0 * d1 <= 0f) 0f else 0.5f * (d0 + d1)
    }
    for (k in 0 until n) {
        val dk = delta[k]
        val nextIdx = (k + 1) % n
        if (abs(dk) < 1e-6f) {
            m[k] = 0f
            m[nextIdx] = 0f
        } else {
            val alpha = m[k] / dk
            val beta = m[nextIdx] / dk
            val s2 = alpha * alpha + beta * beta
            if (s2 > 9f) {
                val tau = 3f / sqrt(s2)
                m[k] = tau * alpha * dk
                m[nextIdx] = tau * beta * dk
            }
        }
    }

    val out = FloatArray(256)
    for (i in 0 until 256) {
        val hue = (i / 256f) * 360f
        // Find periodic segment [pts[seg].hue .. pts[next].hue] containing hue
        var seg = n - 1
        for (k in 0 until n - 1) {
            if (hue >= pts[k].hue && hue < pts[k + 1].hue) {
                seg = k
                break
            }
        }
        val nextIdx = (seg + 1) % n
        val dx = h[seg]
        val relX = if (seg == n - 1 && hue < pts[0].hue) {
            hue + 360f - pts[seg].hue
        } else {
            hue - pts[seg].hue
        }
        val t = (relX / dx).coerceIn(0f, 1f)
        val t2 = t * t
        val t3 = t2 * t
        val h00 = 2f * t3 - 3f * t2 + 1f
        val h10 = t3 - 2f * t2 + t
        val h01 = -2f * t3 + 3f * t2
        val h11 = t3 - t2
        val yVal = h00 * pts[seg].value + h10 * dx * m[seg] + h01 * pts[nextIdx].value + h11 * dx * m[nextIdx]
        out[i] = yVal.coerceIn(-1f, 1f)
    }
    return out
}

/**
 * Exact neutral-preserving 8-bit encoding:
 * `0.0 -> 127`, `-1.0 -> 0`, `+1.0 -> 254` (decoded as `(byte - 127) / 127.0`).
 */
internal fun encodeZoneDeltaByte(normDelta: Float): Int =
    (127 + (normDelta.coerceIn(-1f, 1f) * 127f).roundToInt()).coerceIn(0, 254)

internal fun decodeZoneDeltaNormalized(tex01: Float): Float =
    ((tex01 * 255f - 127f) / 127f).coerceIn(-1f, 1f)

internal data class ColorZonesLutTables(
    val hueNorm: FloatArray,
    val satNorm: FloatArray,
    val lumNorm: FloatArray
)

internal fun buildColorZonesLutTables(zones: ColorZonesConfig): ColorZonesLutTables = ColorZonesLutTables(
    hueNorm = evaluatePeriodicMonotoneCurve256(zones.hueNodes),
    satNorm = evaluatePeriodicMonotoneCurve256(zones.satNodes),
    lumNorm = evaluatePeriodicMonotoneCurve256(zones.lumNodes)
)

internal fun samplePeriodicLut256(table: FloatArray, hueDeg: Float): Float {
    val hNorm = (((hueDeg % 360f) + 360f) % 360f) / 360f
    val pos = hNorm * 256f
    val i0 = pos.toInt() and 255
    val i1 = (i0 + 1) and 255
    val frac = pos - pos.toInt()
    return (table[i0] + (table[i1] - table[i0]) * frac).coerceIn(-1f, 1f)
}

internal fun scaleColorZones(zones: ColorZonesConfig, strength: Float): ColorZonesConfig {
    val s = strength.coerceIn(0f, 1f)
    if (!zones.isModified || s >= 0.995f) return zones
    if (s <= 0.005f) return ColorZonesConfig()
    fun scaleList(list: List<ColorZonesNode>) = list.map { ColorZonesNode(it.hue, (it.value * s).coerceIn(-1f, 1f)) }
    return ColorZonesConfig(
        hueNodes = scaleList(zones.hueNodes),
        satNodes = scaleList(zones.satNodes),
        lumNodes = scaleList(zones.lumNodes)
    )
}

internal fun colorZonesToJson(zones: ColorZonesConfig): JSONObject = JSONObject().apply {
    fun encode(nodes: List<ColorZonesNode>): JSONArray = JSONArray().apply {
        for (n in nodes) {
            put(JSONArray().apply {
                put((n.hue * 10f).roundToInt() / 10.0)
                put((n.value * 1000f).roundToInt() / 1000.0)
            })
        }
    }
    if (zones.isChannelModified(ColorZonesChannel.HUE)) put("h", encode(zones.hueNodes))
    if (zones.isChannelModified(ColorZonesChannel.SAT)) put("s", encode(zones.satNodes))
    if (zones.isChannelModified(ColorZonesChannel.LUM)) put("l", encode(zones.lumNodes))
}

internal fun jsonToColorZones(obj: JSONObject?): ColorZonesConfig {
    if (obj == null) return ColorZonesConfig()
    fun decode(key: String): List<ColorZonesNode> {
        val arr = obj.optJSONArray(key) ?: return ColorZonesConfig.DEFAULT_NODES
        if (arr.length() < 2) return ColorZonesConfig.DEFAULT_NODES
        val out = ArrayList<ColorZonesNode>(arr.length())
        for (i in 0 until arr.length()) {
            val pair = arr.optJSONArray(i) ?: continue
            if (pair.length() >= 2) {
                out.add(ColorZonesNode(pair.optDouble(0, 0.0).toFloat(), pair.optDouble(1, 0.0).toFloat()))
            }
        }
        return if (out.size >= 2) normalizeZoneNodes(out) else ColorZonesConfig.DEFAULT_NODES
    }
    return ColorZonesConfig(
        hueNodes = decode("h"),
        satNodes = decode("s"),
        lumNodes = decode("l")
    )
}

/**
 * 256×1 fully opaque (`A = 255`) Color Zones lookup texture cache for AGSL and GLES2 shaders.
 * R = deltaHue [-180°..+180°], G = deltaSat [-1..+1], B = deltaLum [-1..+1], A = 255.
 * Uses `TileMode.REPEAT` on X for seamless 0°/360° linear filtering!
 */
internal object ColorZonesTextureCache {
    private val cacheLock = Any()
    private val bitmapLru = object : LinkedHashMap<Int, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?): Boolean = size > 6
    }

    private fun buildBitmap256(zones: ColorZonesConfig): Bitmap {
        val tables = buildColorZonesLutTables(zones)
        val pixels = IntArray(256)
        for (i in 0 until 256) {
            val r = encodeZoneDeltaByte(tables.hueNorm[i])
            val g = encodeZoneDeltaByte(tables.satNorm[i])
            val b = encodeZoneDeltaByte(tables.lumNorm[i])
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, 256, 1, Bitmap.Config.ARGB_8888)
    }

    val DUMMY_ZONES_BITMAP: Bitmap by lazy { buildBitmap256(ColorZonesConfig()) }

    @get:RequiresApi(Build.VERSION_CODES.TIRAMISU)
    val DUMMY_ZONES_SHADER: BitmapShader by lazy {
        BitmapShader(DUMMY_ZONES_BITMAP, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
    }

    fun getOrBuildZonesBitmap(zones: ColorZonesConfig): Bitmap {
        if (!zones.isModified) return DUMMY_ZONES_BITMAP
        val key = zones.cacheKey
        synchronized(cacheLock) {
            bitmapLru[key]?.let { existing ->
                if (!existing.isRecycled) return existing
            }
        }
        val built = buildBitmap256(zones)
        synchronized(cacheLock) {
            bitmapLru[key] = built
        }
        return built
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createAgslZonesShader(zones: ColorZonesConfig): BitmapShader {
        if (!zones.isModified) return DUMMY_ZONES_SHADER
        val bmp = getOrBuildZonesBitmap(zones)
        return BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
    }
}

/**
 * Darktable-inspired 360° Color Zones Spline Curve Table (`Hue vs Hue / Sat / Lum`)
 * with live `hueBins` histogram overlay, tap-to-add & drag nodes, zero-snap haptics, and per-channel reset.
 */
@Composable
internal fun ColorZonesCurveEditor(
    colorZones: ColorZonesConfig,
    hueBins: FloatArray,
    enabled: Boolean = true,
    onUpdateColorZones: (ColorZonesConfig) -> Unit,
    onDraggingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var activeChannel by remember { mutableStateOf(ColorZonesChannel.HUE) }
    var selectedNodeIdx by remember(activeChannel) { mutableStateOf(-1) }
    var isDragging by remember { mutableStateOf(false) }

    val latestZones by rememberUpdatedState(colorZones)
    val latestChannel by rememberUpdatedState(activeChannel)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnUpdate by rememberUpdatedState(onUpdateColorZones)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)

    val currentNodes = colorZones.nodesFor(activeChannel)
    val curve256 = remember(currentNodes) { evaluatePeriodicMonotoneCurve256(currentNodes) }

    val hueTab = if (colorZones.isChannelModified(ColorZonesChannel.HUE)) "${stringResource(R.string.zones_tab_hue)} •" else stringResource(R.string.zones_tab_hue)
    val satTab = if (colorZones.isChannelModified(ColorZonesChannel.SAT)) "${stringResource(R.string.zones_tab_sat)} •" else stringResource(R.string.zones_tab_sat)
    val lumTab = if (colorZones.isChannelModified(ColorZonesChannel.LUM)) "${stringResource(R.string.zones_tab_lum)} •" else stringResource(R.string.zones_tab_lum)

    val spectrumStrip = remember {
        List(13) { idx -> Color(hslToArgbInt(idx * 30f, 0.90f, 0.50f)) }
    }

    val curveAccent = when (activeChannel) {
        ColorZonesChannel.HUE -> IrPalette.IrTeal
        ColorZonesChannel.SAT -> IrPalette.IrAmber
        ColorZonesChannel.LUM -> Color(0xFFE2E8F0)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .border(0.8.dp, IrPalette.IrTeal.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Channel selector + Reset controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SegmentedChoiceRow(
                options = listOf(
                    ColorZonesChannel.HUE to hueTab,
                    ColorZonesChannel.SAT to satTab,
                    ColorZonesChannel.LUM to lumTab
                ),
                selected = activeChannel,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onSelect = { activeChannel = it }
            )

            if (colorZones.isChannelModified(activeChannel)) {
                Text(
                    text = stringResource(R.string.action_reset_band),
                    color = IrPalette.IrCoral,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(IrPalette.IrCoral.copy(alpha = 0.16f))
                        .clickable(enabled = enabled) {
                            selectedNodeIdx = -1
                            onUpdateColorZones(colorZones.resetChannel(activeChannel))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        // Interactive 360° Spline Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(98.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0A0D12))
                .border(
                    width = if (isDragging) 1.3.dp else 0.8.dp,
                    color = if (isDragging) curveAccent else Color.White.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(10.dp)
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture

                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        val stripH = 10.dp.toPx()
                        val graphH = (h - stripH).coerceAtLeast(1f)

                        fun nodeToOffset(n: ColorZonesNode): Offset =
                            Offset((n.hue / 360f) * w, (0.5f - n.value * 0.44f) * graphH)

                        val ch = latestChannel
                        val curList = latestZones.nodesFor(ch).toMutableList()
                        val hitRadius = 22.dp.toPx()

                        var dragIdx = -1
                        var bestDist = Float.MAX_VALUE
                        for (idx in curList.indices) {
                            val d = hypot(down.position.x - nodeToOffset(curList[idx]).x, down.position.y - nodeToOffset(curList[idx]).y)
                            if (d < hitRadius && d < bestDist) {
                                bestDist = d
                                dragIdx = idx
                            }
                        }

                        if (dragIdx == -1 && curList.size < 16) {
                            // Tap on curve to insert a new control node
                            val newHue = ((down.position.x / w).coerceIn(0f, 0.999f)) * 360f
                            val newVal = ((0.5f - (down.position.y / graphH)) / 0.44f).coerceIn(-1f, 1f)
                            curList.add(ColorZonesNode(newHue, newVal))
                            val normalized = normalizeZoneNodes(curList)
                            dragIdx = normalized.indices.minByOrNull { abs(normalized[it].hue - newHue) } ?: 0
                            latestOnUpdate(latestZones.withNodes(ch, normalized))
                        }

                        selectedNodeIdx = dragIdx
                        isDragging = true
                        latestOnDrag(true)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        down.consume()

                        var lastZeroSnap = false
                        fun applyDrag(pos: Offset) {
                            if (dragIdx < 0) return
                            val listNow = latestZones.nodesFor(ch).toMutableList()
                            if (dragIdx !in listNow.indices) return
                            val rawVal = ((0.5f - (pos.y / graphH)) / 0.44f).coerceIn(-1f, 1f)
                            val snapZero = abs(rawVal) < 0.045f
                            if (snapZero && !lastZeroSnap) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            lastZeroSnap = snapZero
                            val finalVal = if (snapZero) 0f else rawVal

                            // Allow horizontal nudge between neighboring nodes
                            val prevHue = if (dragIdx > 0) listNow[dragIdx - 1].hue + 6f else 0f
                            val nextHue = if (dragIdx < listNow.lastIndex) listNow[dragIdx + 1].hue - 6f else 356f
                            val rawHue = ((pos.x / w).coerceIn(0f, 0.999f)) * 360f
                            val finalHue = if (prevHue < nextHue) rawHue.coerceIn(prevHue, nextHue) else listNow[dragIdx].hue

                            listNow[dragIdx] = ColorZonesNode(finalHue, finalVal)
                            latestOnUpdate(latestZones.withNodes(ch, listNow))
                        }

                        applyDrag(down.position)
                        drag(down.id) { change ->
                            applyDrag(change.position)
                            change.consume()
                        }
                        isDragging = false
                        latestOnDrag(false)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stripH = 10.dp.toPx()
                val graphH = (h - stripH).coerceAtLeast(1f)
                val midY = graphH * 0.5f

                // Subtle vertical rainbow wash
                drawRect(
                    brush = Brush.horizontalGradient(spectrumStrip.map { it.copy(alpha = 0.10f) }),
                    topLeft = Offset.Zero,
                    size = Size(w, graphH)
                )

                // Live hueBins histogram in background
                if (hueBins.isNotEmpty()) {
                    val barW = w / hueBins.size.toFloat()
                    for (i in hueBins.indices) {
                        val v = hueBins[i].coerceIn(0f, 1f)
                        if (v > 0.02f) {
                            val bh = v * graphH * 0.80f
                            drawRect(
                                color = Color.White.copy(alpha = 0.14f),
                                topLeft = Offset(i * barW + 0.5f, graphH - bh),
                                size = Size((barW - 1f).coerceAtLeast(1f), bh)
                            )
                        }
                    }
                }

                // Horizontal grid lines (+50%, 0%, -50%)
                drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, graphH * 0.28f), Offset(w, graphH * 0.28f), 0.7.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.34f), Offset(0f, midY), Offset(w, midY), 1.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, graphH * 0.72f), Offset(w, graphH * 0.72f), 0.7.dp.toPx())

                // Periodic spline curve + shaded area to baseline
                val fillPath = Path().apply {
                    moveTo(0f, midY)
                    for (i in 0 until 256) {
                        val x = (i / 255f) * w
                        val y = (0.5f - curve256[i] * 0.44f) * graphH
                        lineTo(x, y)
                    }
                    lineTo(w, midY)
                    close()
                }
                drawPath(fillPath, color = curveAccent.copy(alpha = 0.18f))

                val strokePath = Path().apply {
                    for (i in 0 until 256) {
                        val x = (i / 255f) * w
                        val y = (0.5f - curve256[i] * 0.44f) * graphH
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = strokePath,
                    color = curveAccent,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Control nodes
                currentNodes.forEachIndexed { idx, node ->
                    val cx = (node.hue / 360f) * w
                    val cy = (0.5f - node.value * 0.44f) * graphH
                    val isSel = idx == selectedNodeIdx
                    val isMoved = abs(node.value) > 0.01f
                    val r = when {
                        isSel -> 6.5.dp.toPx()
                        isMoved -> 5.2.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val dotColor = if (activeChannel == ColorZonesChannel.HUE) {
                        Color(hslToArgbInt(normalizedHue(node.hue + node.value * 180f), 0.92f, 0.52f))
                    } else {
                        Color(hslToArgbInt(node.hue, 0.90f, 0.52f))
                    }
                    drawCircle(Color.Black.copy(alpha = 0.65f), r + 1.5.dp.toPx(), Offset(cx, cy))
                    drawCircle(dotColor, r, Offset(cx, cy))
                    drawCircle(
                        color = if (isSel || isMoved) Color.White else Color.White.copy(alpha = 0.72f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isSel) 2.dp.toPx() else 1.3.dp.toPx())
                    )
                }

                // Bottom 360° rainbow reference strip
                drawRect(
                    brush = Brush.horizontalGradient(spectrumStrip),
                    topLeft = Offset(0f, graphH),
                    size = Size(w, stripH)
                )
            }
        }

        // Compact readout / active node reset footer
        val activeNode = currentNodes.getOrNull(selectedNodeIdx)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val readout = if (activeNode != null) {
                val valStr = when (activeChannel) {
                    ColorZonesChannel.HUE -> "${formatSigned(activeNode.value * 180f)}°"
                    ColorZonesChannel.SAT, ColorZonesChannel.LUM -> "${formatSigned(activeNode.value * 100f)}%"
                }
                "${activeNode.hue.roundToInt()}° → $valStr"
            } else {
                stringResource(R.string.zones_hint)
            }
            Text(
                text = readout,
                color = if (activeNode != null) curveAccent else IrPalette.TextTertiary,
                fontSize = 9.5.sp,
                fontFamily = if (activeNode != null) FontFamily.Monospace else FontFamily.Default,
                fontWeight = if (activeNode != null) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )

            if (activeNode != null && abs(activeNode.value) > 0.01f) {
                Text(
                    text = stringResource(R.string.zones_zero_node),
                    color = IrPalette.TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(enabled = enabled) {
                            val listNow = currentNodes.toMutableList()
                            if (selectedNodeIdx in listNow.indices) {
                                listNow[selectedNodeIdx] = listNow[selectedNodeIdx].copy(value = 0f)
                                onUpdateColorZones(colorZones.withNodes(activeChannel, listNow))
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
