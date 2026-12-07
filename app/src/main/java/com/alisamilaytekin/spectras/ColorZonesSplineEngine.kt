@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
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
 * Cached 360×96 Darktable-style 2D chromatic matrix bitmaps for the 3 Color Zones tabs:
 * - HUE: diagonal 2D rainbow showing the exact target color at every (inputHue, deltaHue) coordinate
 * - SAT (Chroma): vertical neutral-gray -> medium -> hyper-vivid chroma gradient per input hue
 * - LUM (Lightness): vertical deep-shadow -> vivid midtone -> luminous pastel gradient per input hue
 * - Strip: 360×1 pure 360° reference hue bar cropped in sync with 1×/2×/3× X-Zoom
 */
private object DarktableZonesSpectrumCache {
    private const val W = 360
    private const val H = 96

    @Volatile private var hueBmp: ImageBitmap? = null
    @Volatile private var satBmp: ImageBitmap? = null
    @Volatile private var lumBmp: ImageBitmap? = null
    @Volatile private var stripBmp: ImageBitmap? = null

    fun getMatrix(channel: ColorZonesChannel): ImageBitmap = when (channel) {
        ColorZonesChannel.HUE -> hueBmp ?: synchronized(this) {
            hueBmp ?: buildMatrix(ColorZonesChannel.HUE).also { hueBmp = it }
        }
        ColorZonesChannel.SAT -> satBmp ?: synchronized(this) {
            satBmp ?: buildMatrix(ColorZonesChannel.SAT).also { satBmp = it }
        }
        ColorZonesChannel.LUM -> lumBmp ?: synchronized(this) {
            lumBmp ?: buildMatrix(ColorZonesChannel.LUM).also { lumBmp = it }
        }
    }

    fun getReferenceStrip(): ImageBitmap = stripBmp ?: synchronized(this) {
        stripBmp ?: run {
            val pixels = IntArray(W) { x -> hslToArgbInt(x.toFloat(), 0.94f, 0.50f) }
            val bmp = Bitmap.createBitmap(W, 1, Bitmap.Config.ARGB_8888)
            bmp.setPixels(pixels, 0, W, 0, 0, W, 1)
            bmp.asImageBitmap()
        }.also { stripBmp = it }
    }

    private fun buildMatrix(channel: ColorZonesChannel): ImageBitmap {
        val pixels = IntArray(W * H)
        val invHm1 = 1f / (H - 1).toFloat()
        for (y in 0 until H) {
            val v = y * invHm1
            // Exact match with curve vertical mapping: y = (0.5 - val * 0.44) * graphH
            val valNorm = (0.5f - v) / 0.44f
            val valClamped = valNorm.coerceIn(-1f, 1f)
            val rowOff = y * W
            when (channel) {
                ColorZonesChannel.HUE -> {
                    val shiftDeg = valNorm * 180f
                    for (x in 0 until W) {
                        val targetHue = normalizedHue(x.toFloat() + shiftDeg)
                        pixels[rowOff + x] = hslToArgbInt(targetHue, 0.88f, 0.50f)
                    }
                }
                ColorZonesChannel.SAT -> {
                    val sat = (0.52f + valClamped * 0.48f).coerceIn(0.04f, 1.0f)
                    val lum = (0.47f + valClamped * 0.04f).coerceIn(0.40f, 0.52f)
                    for (x in 0 until W) {
                        pixels[rowOff + x] = hslToArgbInt(x.toFloat(), sat, lum)
                    }
                }
                ColorZonesChannel.LUM -> {
                    val lum = (0.48f + valClamped * 0.44f).coerceIn(0.05f, 0.94f)
                    val sat = (0.86f - abs(valClamped) * 0.16f).coerceIn(0.55f, 0.90f)
                    for (x in 0 until W) {
                        pixels[rowOff + x] = hslToArgbInt(x.toFloat(), sat, lum)
                    }
                }
            }
        }
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, W, 0, 0, W, H)
        return bmp.asImageBitmap()
    }
}

private fun circularHueDistanceDeg(a: Float, b: Float): Float {
    val diff = abs(((a - b) % 360f + 540f) % 360f - 180f)
    return diff
}

/**
 * Authentic Darktable-style 360° Color Zones Spline Editor (`Lightness · Chroma · Hue`):
 * - Full 2D chromatic spectrum matrices (diagonal target-hue matrix on Hue, vertical chroma on Chroma,
 *   vertical lightness on Lightness) so you drag directly onto the exact resulting color without guessing.
 * - Dark filled hue-histogram silhouette overlaid cleanly across the chromatic spectrum.
 * - Point mode (tap to add, drag to sculpt, micro −/+ nudge, zero, delete) AND Darktable `Edit by Area`
 *   mode (smooth Gaussian bell wave with visible gray influence envelope & adjustable wavelength width).
 * - One-tap Large Mode (`⤢`) expanding to 268dp tall with 1×/2×/3× Wavelength X-Zoom & Pan bar for
 *   surgical narrow-wavelength adjustments.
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
    val scrubController = LocalSliderScrubController.current
    val scrubId = remember { Any() }

    var activeChannel by remember { mutableStateOf(ColorZonesChannel.HUE) }
    var selectedNodeIdx by remember(activeChannel) { mutableStateOf(-1) }
    var isDragging by remember { mutableStateOf(false) }

    // Darktable precision controls: Large Mode, Wavelength X-Zoom (1×/2×/3×), Edit by Area
    var isLargeMode by remember { mutableStateOf(false) }
    var xZoom by remember { mutableFloatStateOf(1f) }
    var viewStartHue by remember { mutableFloatStateOf(0f) }
    var editByArea by remember { mutableStateOf(false) }
    var areaWidthDeg by remember { mutableFloatStateOf(46f) }
    var activeAreaHue by remember { mutableFloatStateOf(-1f) }

    val latestZones by rememberUpdatedState(colorZones)
    val latestChannel by rememberUpdatedState(activeChannel)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnUpdate by rememberUpdatedState(onUpdateColorZones)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestEditByArea by rememberUpdatedState(editByArea)
    val latestAreaWidth by rememberUpdatedState(areaWidthDeg)
    val latestXZoom by rememberUpdatedState(xZoom)
    val latestViewStart by rememberUpdatedState(viewStartHue)

    DisposableEffect(scrubController) {
        onDispose {
            if (isDragging) {
                scrubController?.endScrub(scrubId)
                latestOnDrag(false)
            }
        }
    }

    val currentNodes = colorZones.nodesFor(activeChannel)
    val curve256 = remember(currentNodes) { evaluatePeriodicMonotoneCurve256(currentNodes) }
    val spectrumMatrix = remember(activeChannel) { DarktableZonesSpectrumCache.getMatrix(activeChannel) }
    val referenceStrip = remember { DarktableZonesSpectrumCache.getReferenceStrip() }

    val spanDeg = (360f / xZoom).coerceIn(90f, 360f)
    val clampedStartHue = if (xZoom <= 1.01f) 0f else viewStartHue.coerceIn(0f, (360f - spanDeg).coerceAtLeast(0f))
    LaunchedEffect(xZoom, isLargeMode) {
        if (!isLargeMode && xZoom > 1.01f) {
            xZoom = 1f
            viewStartHue = 0f
        } else if (xZoom <= 1.01f) {
            viewStartHue = 0f
        } else {
            val maxStart = (360f - 360f / xZoom).coerceAtLeast(0f)
            viewStartHue = viewStartHue.coerceIn(0f, maxStart)
        }
    }

    val canvasHeight by animateDpAsState(
        targetValue = if (isLargeMode) 264.dp else 136.dp,
        animationSpec = SpectraMotion.panelSizeSpring(),
        label = "zonesCanvasH"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(LightroomTokens.Hairline)
        )

        // Header: Authentic Darktable tab order [Lightness · Chroma · Hue] + [⤢ Large] + [Reset]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                LightroomUnderlineTabBar(
                    items = listOf(
                        Triple(ColorZonesChannel.LUM, stringResource(R.string.zones_tab_lum), colorZones.isChannelModified(ColorZonesChannel.LUM)),
                        Triple(ColorZonesChannel.SAT, stringResource(R.string.zones_tab_sat), colorZones.isChannelModified(ColorZonesChannel.SAT)),
                        Triple(ColorZonesChannel.HUE, stringResource(R.string.zones_tab_hue), colorZones.isChannelModified(ColorZonesChannel.HUE))
                    ),
                    selected = activeChannel,
                    enabled = enabled,
                    onSelect = { activeChannel = it }
                )
            }

            // Expand / Large Wavelength Mode toggle (⤢ Büyük / Normal)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isLargeMode) LightroomTokens.AccentBlue.copy(alpha = 0.24f)
                        else Color.White.copy(alpha = 0.08f)
                    )
                    .border(
                        width = 0.7.dp,
                        color = if (isLargeMode) LightroomTokens.AccentBlue.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable(enabled = enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isLargeMode = !isLargeMode
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(if (isLargeMode) R.string.zones_collapse else R.string.zones_expand),
                    color = if (isLargeMode) Color.White else LightroomTokens.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            if (colorZones.isChannelModified(activeChannel)) {
                Text(
                    text = stringResource(R.string.action_reset_band),
                    color = LightroomTokens.Destructive,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable(enabled = enabled) {
                            selectedNodeIdx = -1
                            activeAreaHue = -1f
                            onUpdateColorZones(colorZones.resetChannel(activeChannel))
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        // Interactive Darktable 2D Chromatic Matrix & Periodic Spline Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(LightroomTokens.CanvasBlack)
                .border(
                    width = if (isDragging) 1.2.dp else 0.7.dp,
                    color = if (isDragging) Color.White.copy(alpha = 0.85f) else LightroomTokens.Hairline,
                    shape = RoundedCornerShape(10.dp)
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture

                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        val stripH = 11.dp.toPx()
                        val gapH = 2.dp.toPx()
                        val graphH = (h - stripH - gapH).coerceAtLeast(1f)

                        val curZoom = latestXZoom
                        val curSpan = (360f / curZoom).coerceIn(90f, 360f)
                        val curStart = if (curZoom <= 1.01f) 0f else latestViewStart.coerceIn(0f, (360f - curSpan).coerceAtLeast(0f))

                        fun hueToX(hue: Float): Float = ((hue - curStart) / curSpan) * w
                        fun xToHue(x: Float): Float = (curStart + (x / w).coerceIn(0f, 0.999f) * curSpan).coerceIn(0f, 359.5f)
                        fun valToY(v: Float): Float = (0.5f - v * 0.44f) * graphH
                        fun yToVal(y: Float): Float = ((0.5f - (y / graphH)) / 0.44f).coerceIn(-1f, 1f)

                        val ch = latestChannel
                        val areaMode = latestEditByArea

                        isDragging = true
                        scrubController?.beginScrub(scrubId)
                        latestOnDrag(true)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        down.consume()

                        try {
                            if (areaMode) {
                                // Darktable "Edit by Area" mode: smooth Gaussian bell sculpting across neighboring hues
                                val downHue = xToHue(down.position.x)
                                val downVal = yToVal(down.position.y)
                                activeAreaHue = downHue

                                val baseList = latestZones.nodesFor(ch).toMutableList()
                                val nearestDist = baseList.minOfOrNull { circularHueDistanceDeg(it.hue, downHue) } ?: 360f
                                if (nearestDist > 14f && baseList.size < 16) {
                                    val baseCurve = evaluatePeriodicMonotoneCurve256(baseList)
                                    val sampledVal = samplePeriodicLut256(baseCurve, downHue)
                                    baseList.add(ColorZonesNode(downHue, sampledVal))
                                }
                                val startNodes = normalizeZoneNodes(baseList)
                                val centerIdx = startNodes.indices.minByOrNull { circularHueDistanceDeg(startNodes[it].hue, downHue) } ?: -1
                                selectedNodeIdx = centerIdx
                                val sigma = (latestAreaWidth * 0.45f).coerceIn(8f, 65f)
                                val invTwoSigmaSq = 1f / (2f * sigma * sigma)

                                drag(down.id) { change ->
                                    val curVal = yToVal(change.position.y)
                                    val deltaVal = curVal - downVal
                                    val updated = startNodes.map { node ->
                                        val d = circularHueDistanceDeg(node.hue, downHue)
                                        val weight = exp(-(d * d) * invTwoSigmaSq)
                                        if (weight > 0.008f) {
                                            val nv = (node.value + deltaVal * weight).coerceIn(-1f, 1f)
                                            node.copy(value = if (abs(nv) < 0.015f && abs(deltaVal) > 0.02f) 0f else nv)
                                        } else {
                                            node
                                        }
                                    }
                                    latestOnUpdate(latestZones.withNodes(ch, updated))
                                    change.consume()
                                }
                            } else {
                                // Darktable Free Control Point mode
                                activeAreaHue = -1f
                                val curList = latestZones.nodesFor(ch).toMutableList()
                                val hitRadius = 24.dp.toPx()

                                var dragIdx = -1
                                var bestDist = Float.MAX_VALUE
                                for (idx in curList.indices) {
                                    val nx = hueToX(curList[idx].hue)
                                    if (nx < -hitRadius || nx > w + hitRadius) continue
                                    val ny = valToY(curList[idx].value)
                                    val d = hypot(down.position.x - nx, down.position.y - ny)
                                    if (d < hitRadius && d < bestDist) {
                                        bestDist = d
                                        dragIdx = idx
                                    }
                                }

                                if (dragIdx == -1 && curList.size < 16) {
                                    val newHue = xToHue(down.position.x)
                                    val newVal = yToVal(down.position.y)
                                    curList.add(ColorZonesNode(newHue, newVal))
                                    val normalized = normalizeZoneNodes(curList)
                                    dragIdx = normalized.indices.minByOrNull { abs(normalized[it].hue - newHue) } ?: 0
                                    latestOnUpdate(latestZones.withNodes(ch, normalized))
                                }

                                selectedNodeIdx = dragIdx
                                var lastZeroSnap = false
                                fun applyPointDrag(pos: Offset) {
                                    if (dragIdx < 0) return
                                    val listNow = latestZones.nodesFor(ch).toMutableList()
                                    if (dragIdx !in listNow.indices) return
                                    val rawVal = yToVal(pos.y)
                                    val snapZero = abs(rawVal) < 0.038f
                                    if (snapZero && !lastZeroSnap) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastZeroSnap = snapZero
                                    val finalVal = if (snapZero) 0f else rawVal

                                    val prevHue = if (dragIdx > 0) listNow[dragIdx - 1].hue + 5f else 0f
                                    val nextHue = if (dragIdx < listNow.lastIndex) listNow[dragIdx + 1].hue - 5f else 356f
                                    val rawHue = xToHue(pos.x)
                                    val finalHue = if (prevHue < nextHue) rawHue.coerceIn(prevHue, nextHue) else listNow[dragIdx].hue

                                    listNow[dragIdx] = ColorZonesNode(finalHue, finalVal)
                                    latestOnUpdate(latestZones.withNodes(ch, listNow))
                                }

                                applyPointDrag(down.position)
                                drag(down.id) { change ->
                                    applyPointDrag(change.position)
                                    change.consume()
                                }
                            }
                        } finally {
                            isDragging = false
                            scrubController?.endScrub(scrubId)
                            latestOnDrag(false)
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stripH = 11.dp.toPx()
                val gapH = 2.dp.toPx()
                val graphH = (h - stripH - gapH).coerceAtLeast(1f)
                val midY = graphH * 0.5f

                val srcStartX = clampedStartHue.roundToInt().coerceIn(0, 358)
                val srcWidthX = spanDeg.roundToInt().coerceIn(1, 360 - srcStartX)
                val dstW = w.roundToInt().coerceAtLeast(1)
                val dstGraphH = graphH.roundToInt().coerceAtLeast(1)

                // 1) Authentic Darktable 2D Chromatic Matrix Background (cropped smoothly for 1×/2×/3× X-Zoom)
                drawImage(
                    image = spectrumMatrix,
                    srcOffset = IntOffset(srcStartX, 0),
                    srcSize = IntSize(srcWidthX, spectrumMatrix.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW, dstGraphH),
                    filterQuality = FilterQuality.High
                )

                // 2) Darktable Filled Dark Silhouette Hue Histogram (instantly shows real scene wavelength peaks!)
                if (hueBins.isNotEmpty()) {
                    val samples = 96
                    val histPath = Path().apply {
                        moveTo(0f, graphH)
                        for (i in 0..samples) {
                            val frac = i / samples.toFloat()
                            val sampleHue = (clampedStartHue + frac * spanDeg) % 360f
                            val binPos = (sampleHue / 360f) * hueBins.size
                            val b0 = binPos.toInt().coerceIn(0, hueBins.lastIndex)
                            val b1 = (b0 + 1) % hueBins.size
                            val f = binPos - binPos.toInt()
                            val v = (hueBins[b0] * (1f - f) + hueBins[b1] * f).coerceIn(0f, 1f)
                            val py = graphH - (v * graphH * 0.84f)
                            lineTo(frac * w, py)
                        }
                        lineTo(w, graphH)
                        close()
                    }
                    drawPath(histPath, color = Color(0xFF0E1016).copy(alpha = 0.52f))
                    drawPath(
                        path = histPath,
                        color = Color.Black.copy(alpha = 0.32f),
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }

                // 3) Subtle Reference Grid (extra 30° wavelength vertical guides in Large Mode)
                drawLine(Color.Black.copy(alpha = 0.24f), Offset(0f, graphH * 0.28f), Offset(w, graphH * 0.28f), 0.7.dp.toPx())
                drawLine(Color.Black.copy(alpha = 0.24f), Offset(0f, graphH * 0.72f), Offset(w, graphH * 0.72f), 0.7.dp.toPx())
                if (isLargeMode) {
                    var deg = 30f
                    while (deg < 360f) {
                        if (deg > clampedStartHue && deg < clampedStartHue + spanDeg) {
                            val gx = ((deg - clampedStartHue) / spanDeg) * w
                            drawLine(Color.Black.copy(alpha = 0.22f), Offset(gx, 0f), Offset(gx, graphH), 0.65.dp.toPx())
                        }
                        deg += 30f
                    }
                }

                // 4) Crisp Darktable Horizontal Neutral Midline (y = 0)
                drawLine(Color.Black.copy(alpha = 0.42f), Offset(0f, midY), Offset(w, midY), 2.2.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.88f), Offset(0f, midY), Offset(w, midY), 1.05.dp.toPx())

                // 5) Darktable Gaussian Influence Envelope (visible in Edit by Area mode)
                if (editByArea) {
                    val envHue = when {
                        activeAreaHue >= 0f -> activeAreaHue
                        selectedNodeIdx in currentNodes.indices -> currentNodes[selectedNodeIdx].hue
                        else -> -1f
                    }
                    if (envHue >= 0f) {
                        val sigma = (areaWidthDeg * 0.45f).coerceIn(8f, 65f)
                        val inv2SigSq = 1f / (2f * sigma * sigma)
                        val envPath = Path().apply {
                            moveTo(0f, midY)
                            for (i in 0..96) {
                                val frac = i / 96f
                                val hDeg = clampedStartHue + frac * spanDeg
                                val d = circularHueDistanceDeg(hDeg, envHue)
                                val g = exp(-(d * d) * inv2SigSq)
                                val py = midY - g * graphH * 0.36f
                                lineTo(frac * w, py)
                            }
                            for (i in 96 downTo 0) {
                                val frac = i / 96f
                                val hDeg = clampedStartHue + frac * spanDeg
                                val d = circularHueDistanceDeg(hDeg, envHue)
                                val g = exp(-(d * d) * inv2SigSq)
                                val py = midY + g * graphH * 0.36f
                                lineTo(frac * w, py)
                            }
                            close()
                        }
                        drawPath(envPath, color = Color.White.copy(alpha = 0.22f))
                    }
                }

                // 6) Periodic Spline Curve (dark halo + razor-sharp Darktable white line)
                val curveSamples = 160
                val strokePath = Path().apply {
                    for (i in 0..curveSamples) {
                        val frac = i / curveSamples.toFloat()
                        val sampleHue = clampedStartHue + frac * spanDeg
                        val yNorm = samplePeriodicLut256(curve256, sampleHue)
                        val x = frac * w
                        val y = (0.5f - yNorm * 0.44f) * graphH
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = strokePath,
                    color = Color.Black.copy(alpha = 0.55f),
                    style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = strokePath,
                    color = Color.White,
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // 7) Control Nodes + Selected Wavelength Crosshair Drop-Line
                currentNodes.forEachIndexed { idx, node ->
                    val cx = ((node.hue - clampedStartHue) / spanDeg) * w
                    if (cx < -16f || cx > w + 16f) return@forEachIndexed
                    val cy = (0.5f - node.value * 0.44f) * graphH
                    val isSel = idx == selectedNodeIdx
                    val isMoved = abs(node.value) > 0.01f

                    if (isSel) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.72f),
                            start = Offset(cx, 0f),
                            end = Offset(cx, graphH),
                            strokeWidth = 0.9.dp.toPx()
                        )
                    }

                    val r = when {
                        isSel -> if (isLargeMode) 8.dp.toPx() else 6.8.dp.toPx()
                        isMoved -> if (isLargeMode) 6.dp.toPx() else 5.2.dp.toPx()
                        else -> if (isLargeMode) 4.8.dp.toPx() else 4.dp.toPx()
                    }
                    val dotColor = when (activeChannel) {
                        ColorZonesChannel.HUE ->
                            Color(hslToArgbInt(normalizedHue(node.hue + node.value * 180f), 0.94f, 0.50f))
                        ColorZonesChannel.SAT ->
                            Color(hslToArgbInt(node.hue, (0.52f + node.value * 0.48f).coerceIn(0.05f, 1f), 0.50f))
                        ColorZonesChannel.LUM ->
                            Color(hslToArgbInt(node.hue, 0.84f, (0.48f + node.value * 0.40f).coerceIn(0.10f, 0.92f)))
                    }
                    drawCircle(Color.Black.copy(alpha = 0.72f), r + 1.6.dp.toPx(), Offset(cx, cy))
                    drawCircle(dotColor, r, Offset(cx, cy))
                    drawCircle(
                        color = if (isSel || isMoved) Color.White else Color.White.copy(alpha = 0.80f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isSel) 2.1.dp.toPx() else 1.3.dp.toPx())
                    )
                }

                // 8) Clean 2dp dark gap + Bottom 360° Reference Hue Bar (synced to X-Zoom!)
                drawRect(
                    color = Color.Black,
                    topLeft = Offset(0f, graphH),
                    size = Size(w, gapH)
                )
                drawImage(
                    image = referenceStrip,
                    srcOffset = IntOffset(srcStartX, 0),
                    srcSize = IntSize(srcWidthX, 1),
                    dstOffset = IntOffset(0, (graphH + gapH).roundToInt()),
                    dstSize = IntSize(dstW, stripH.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.High
                )
            }
        }

        // Large Mode Wavelength X-Zoom & Pan Bar (1× · 2× · 3× for surgical narrow-band work!)
        AnimatedVisibility(
            visible = isLargeMode,
            enter = expandVertically(animationSpec = SpectraMotion.panelSizeSpring()) + fadeIn(tween(150)),
            exit = shrinkVertically(animationSpec = SpectraMotion.fastEaseTween(130)) + fadeOut(tween(110))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1f to "1×", 2f to "2×", 3f to "3×").forEach { (zVal, lbl) ->
                    val zSel = abs(xZoom - zVal) < 0.1f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (zSel) LightroomTokens.AccentBlue.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 0.7.dp,
                                color = if (zSel) LightroomTokens.AccentBlue else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(50)
                            )
                            .clickable(enabled = enabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val focusHue = currentNodes.getOrNull(selectedNodeIdx)?.hue
                                    ?: (clampedStartHue + spanDeg * 0.5f)
                                xZoom = zVal
                                if (zVal <= 1.01f) {
                                    viewStartHue = 0f
                                } else {
                                    val newSpan = 360f / zVal
                                    viewStartHue = (focusHue - newSpan * 0.5f).coerceIn(0f, (360f - newSpan).coerceAtLeast(0f))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = if (zSel) Color.White else LightroomTokens.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (xZoom > 1.01f) {
                    val maxPan = (360f - spanDeg).coerceAtLeast(1f)
                    // Mini full-spectrum pan navigator bar
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(0.7.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .pointerInput(xZoom) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val bw = size.width.coerceAtLeast(1).toFloat()
                                    fun updatePan(px: Float) {
                                        val centerDeg = (px / bw).coerceIn(0f, 1f) * 360f
                                        viewStartHue = (centerDeg - spanDeg * 0.5f).coerceIn(0f, maxPan)
                                    }
                                    updatePan(down.position.x)
                                    down.consume()
                                    drag(down.id) { change ->
                                        updatePan(change.position.x)
                                        change.consume()
                                    }
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawImage(
                                image = referenceStrip,
                                dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                                filterQuality = FilterQuality.High
                            )
                            val winLeft = (clampedStartHue / 360f) * size.width
                            val winW = (spanDeg / 360f) * size.width
                            // Dim outside magnified window
                            if (winLeft > 0f) {
                                drawRect(Color.Black.copy(alpha = 0.62f), Offset.Zero, Size(winLeft, size.height))
                            }
                            val rightX = winLeft + winW
                            if (rightX < size.width) {
                                drawRect(Color.Black.copy(alpha = 0.62f), Offset(rightX, 0f), Size(size.width - rightX, size.height))
                            }
                            drawRect(
                                color = Color.White,
                                topLeft = Offset(winLeft, 0.5f),
                                size = Size(winW.coerceAtLeast(2f), size.height - 1f),
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }
                    }

                    Text(
                        text = "${clampedStartHue.roundToInt()}°–${(clampedStartHue + spanDeg).roundToInt()}°",
                        color = LightroomTokens.TextSecondary,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Bottom Darktable Control Bar: [Edit by Area] + (Area Width slider OR Selected Node −/+ / Zero / Delete)
        val activeNode = currentNodes.getOrNull(selectedNodeIdx)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Darktable "Edit by Area" toggle pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (editByArea) LightroomTokens.AccentBlue.copy(alpha = 0.28f)
                        else Color.White.copy(alpha = 0.08f)
                    )
                    .border(
                        width = 0.7.dp,
                        color = if (editByArea) LightroomTokens.AccentBlue else Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    )
                    .clickable(enabled = enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        editByArea = !editByArea
                        if (!editByArea) activeAreaHue = -1f
                    }
                    .padding(horizontal = 8.dp, vertical = 3.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.zones_edit_by_area),
                    color = if (editByArea) Color.White else LightroomTokens.TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            if (editByArea) {
                Text(
                    text = "${stringResource(R.string.zones_area_width)} ${areaWidthDeg.roundToInt()}°",
                    color = LightroomTokens.TextSecondary,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Slider(
                    value = areaWidthDeg,
                    onValueChange = { areaWidthDeg = it.coerceIn(18f, 110f) },
                    valueRange = 18f..110f,
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = LightroomTokens.AccentBlue,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
            } else if (activeNode != null) {
                val valStr = when (activeChannel) {
                    ColorZonesChannel.HUE -> "${formatSigned(activeNode.value * 180f)}°"
                    ColorZonesChannel.SAT, ColorZonesChannel.LUM -> "${formatSigned(activeNode.value * 100f)}%"
                }
                Text(
                    text = "${activeNode.hue.roundToInt()}° → $valStr",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )

                val stepNorm = if (activeChannel == ColorZonesChannel.HUE) (2f / 180f) else 0.03f
                // Fine-tune − / + micro nudge buttons
                listOf(-stepNorm to "−", stepNorm to "+").forEach { (delta, sym) ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable(enabled = enabled) {
                                val listNow = currentNodes.toMutableList()
                                if (selectedNodeIdx in listNow.indices) {
                                    val nextVal = (listNow[selectedNodeIdx].value + delta).coerceIn(-1f, 1f)
                                    listNow[selectedNodeIdx] = listNow[selectedNodeIdx].copy(value = nextVal)
                                    onUpdateColorZones(colorZones.withNodes(activeChannel, listNow))
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sym,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (abs(activeNode.value) > 0.01f) {
                    Text(
                        text = stringResource(R.string.zones_zero_node),
                        color = IrPalette.TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.10f))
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

                if (currentNodes.size > 3) {
                    Text(
                        text = stringResource(R.string.zones_delete_node),
                        color = LightroomTokens.Destructive,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(LightroomTokens.Destructive.copy(alpha = 0.14f))
                            .clickable(enabled = enabled) {
                                val listNow = currentNodes.toMutableList()
                                if (selectedNodeIdx in listNow.indices && listNow.size > 3) {
                                    listNow.removeAt(selectedNodeIdx)
                                    selectedNodeIdx = -1
                                    onUpdateColorZones(colorZones.withNodes(activeChannel, listNow))
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.zones_hint),
                    color = IrPalette.TextTertiary,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
