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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Immutable

@Immutable
internal data class CurvePoint(
    val x: Float,
    val y: Float
)

internal enum class ToneCurveChannel {
    MASTER,
    RED,
    GREEN,
    BLUE
}

internal enum class ToneCurvePreset {
    LINEAR,
    MEDIUM_S,
    STRONG_S,
    MATTE_FADE,
    CROSS_PROCESS,
    HIGH_KEY;

    fun toConfig(): ToneCurveConfig = when (this) {
        LINEAR -> ToneCurveConfig()
        MEDIUM_S -> ToneCurveConfig(
            master = listOf(
                CurvePoint(0f, 0f),
                CurvePoint(0.25f, 0.20f),
                CurvePoint(0.75f, 0.80f),
                CurvePoint(1f, 1f)
            )
        )
        STRONG_S -> ToneCurveConfig(
            master = listOf(
                CurvePoint(0f, 0f),
                CurvePoint(0.22f, 0.13f),
                CurvePoint(0.78f, 0.88f),
                CurvePoint(1f, 1f)
            )
        )
        MATTE_FADE -> ToneCurveConfig(
            master = listOf(
                CurvePoint(0f, 0.08f),
                CurvePoint(0.24f, 0.23f),
                CurvePoint(0.78f, 0.81f),
                CurvePoint(1f, 0.96f)
            )
        )
        CROSS_PROCESS -> ToneCurveConfig(
            master = listOf(
                CurvePoint(0f, 0f),
                CurvePoint(0.26f, 0.22f),
                CurvePoint(0.74f, 0.79f),
                CurvePoint(1f, 1f)
            ),
            red = listOf(
                CurvePoint(0f, 0f),
                CurvePoint(0.32f, 0.26f),
                CurvePoint(0.72f, 0.80f),
                CurvePoint(1f, 1f)
            ),
            green = listOf(
                CurvePoint(0f, 0f),
                CurvePoint(0.25f, 0.28f),
                CurvePoint(0.75f, 0.72f),
                CurvePoint(1f, 1f)
            ),
            blue = listOf(
                CurvePoint(0f, 0.07f),
                CurvePoint(0.35f, 0.36f),
                CurvePoint(0.75f, 0.70f),
                CurvePoint(1f, 0.91f)
            )
        )
        HIGH_KEY -> ToneCurveConfig(
            master = listOf(
                CurvePoint(0f, 0.04f),
                CurvePoint(0.35f, 0.45f),
                CurvePoint(0.70f, 0.82f),
                CurvePoint(1f, 1f)
            )
        )
    }
}

@Immutable
internal data class ToneCurveConfig(
    val master: List<CurvePoint> = DEFAULT_POINTS,
    val red: List<CurvePoint> = DEFAULT_POINTS,
    val green: List<CurvePoint> = DEFAULT_POINTS,
    val blue: List<CurvePoint> = DEFAULT_POINTS
) {
    companion object {
        val DEFAULT_POINTS: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))

        private fun isChannelModified(pts: List<CurvePoint>): Boolean {
            if (pts.isEmpty()) return false
            if (pts.size != 2) return pts.any { abs(it.y - it.x) > 0.004f }
            val a = pts[0]
            val b = pts[1]
            return abs(a.x) > 0.004f || abs(a.y) > 0.004f ||
                abs(b.x - 1f) > 0.004f || abs(b.y - 1f) > 0.004f
        }
    }

    val isModified: Boolean
        get() = isChannelModified(master) ||
            isChannelModified(red) ||
            isChannelModified(green) ||
            isChannelModified(blue)

    fun isChannelActive(channel: ToneCurveChannel): Boolean = isChannelModified(pointsFor(channel))

    fun pointsFor(channel: ToneCurveChannel): List<CurvePoint> = when (channel) {
        ToneCurveChannel.MASTER -> master
        ToneCurveChannel.RED -> red
        ToneCurveChannel.GREEN -> green
        ToneCurveChannel.BLUE -> blue
    }

    fun withPoints(channel: ToneCurveChannel, points: List<CurvePoint>): ToneCurveConfig {
        val sorted = normalizeCurvePoints(points)
        return when (channel) {
            ToneCurveChannel.MASTER -> copy(master = sorted)
            ToneCurveChannel.RED -> copy(red = sorted)
            ToneCurveChannel.GREEN -> copy(green = sorted)
            ToneCurveChannel.BLUE -> copy(blue = sorted)
        }
    }

    val cacheKey: Int
        get() {
            fun hashList(pts: List<CurvePoint>): Int {
                var h = pts.size
                for (p in pts) {
                    h = 31 * h + (p.x * 1000f).roundToInt()
                    h = 31 * h + (p.y * 1000f).roundToInt()
                }
                return h
            }
            var result = hashList(master)
            result = 31 * result + hashList(red)
            result = 31 * result + hashList(green)
            result = 31 * result + hashList(blue)
            return result
        }
}

internal fun normalizeCurvePoints(points: List<CurvePoint>): List<CurvePoint> {
    if (points.isEmpty()) return ToneCurveConfig.DEFAULT_POINTS
    val sorted = points
        .map { CurvePoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
        .sortedBy { it.x }
    val merged = ArrayList<CurvePoint>(sorted.size)
    for (pt in sorted) {
        if (merged.isEmpty()) {
            merged.add(pt)
        } else {
            val prev = merged.last()
            if (pt.x - prev.x < 0.005f) {
                merged[merged.lastIndex] = CurvePoint(prev.x, pt.y)
            } else {
                merged.add(pt)
            }
        }
    }
    return if (merged.size >= 2) merged else ToneCurveConfig.DEFAULT_POINTS
}

/**
 * Fritsch-Carlson monotone cubic Hermite spline interpolation sampled at 256 levels [0..255].
 * Guarantees smooth photographic curves with zero overshoot or ringing.
 */
internal fun evaluateMonotoneCurve256(points: List<CurvePoint>): FloatArray {
    val pts = normalizeCurvePoints(points)
    val n = pts.size
    if (n < 2) {
        return FloatArray(256) { it / 255f }
    }

    val x = FloatArray(n) { pts[it].x }
    val y = FloatArray(n) { pts[it].y }
    val segCount = n - 1
    val h = FloatArray(segCount)
    val delta = FloatArray(segCount)
    for (k in 0 until segCount) {
        val dx = (x[k + 1] - x[k]).coerceAtLeast(1e-5f)
        h[k] = dx
        delta[k] = (y[k + 1] - y[k]) / dx
    }

    val m = FloatArray(n)
    m[0] = delta[0]
    m[n - 1] = delta[segCount - 1]
    for (k in 1 until n - 1) {
        val d0 = delta[k - 1]
        val d1 = delta[k]
        m[k] = if (d0 * d1 <= 0f) 0f else 0.5f * (d0 + d1)
    }

    for (k in 0 until segCount) {
        val dk = delta[k]
        if (abs(dk) < 1e-6f) {
            m[k] = 0f
            m[k + 1] = 0f
        } else {
            val alpha = m[k] / dk
            val beta = m[k + 1] / dk
            val s2 = alpha * alpha + beta * beta
            if (s2 > 9f) {
                val tau = 3f / sqrt(s2)
                m[k] = tau * alpha * dk
                m[k + 1] = tau * beta * dk
            }
        }
    }

    val out = FloatArray(256)
    var seg = 0
    for (i in 0 until 256) {
        val xv = i / 255f
        when {
            xv <= x[0] -> out[i] = y[0].coerceIn(0f, 1f)
            xv >= x[n - 1] -> out[i] = y[n - 1].coerceIn(0f, 1f)
            else -> {
                while (seg < segCount - 1 && xv > x[seg + 1]) {
                    seg++
                }
                val dx = h[seg]
                val t = ((xv - x[seg]) / dx).coerceIn(0f, 1f)
                val t2 = t * t
                val t3 = t2 * t
                val h00 = 2f * t3 - 3f * t2 + 1f
                val h10 = t3 - 2f * t2 + t
                val h01 = -2f * t3 + 3f * t2
                val h11 = t3 - t2
                val yVal = h00 * y[seg] + h10 * dx * m[seg] + h01 * y[seg + 1] + h11 * dx * m[seg + 1]
                out[i] = yVal.coerceIn(0f, 1f)
            }
        }
    }
    return out
}

internal data class CurveLutTables(
    val master: FloatArray,
    val red: FloatArray,
    val green: FloatArray,
    val blue: FloatArray
)

internal fun buildCurveLutTables(curve: ToneCurveConfig): CurveLutTables {
    return CurveLutTables(
        master = evaluateMonotoneCurve256(curve.master),
        red = evaluateMonotoneCurve256(curve.red),
        green = evaluateMonotoneCurve256(curve.green),
        blue = evaluateMonotoneCurve256(curve.blue)
    )
}

internal fun sampleCurveLut1D(table: FloatArray, v: Float): Float {
    val pos = v.coerceIn(0f, 1f) * 255f
    val i0 = pos.toInt().coerceIn(0, 255)
    val i1 = (i0 + 1).coerceAtMost(255)
    val f = pos - i0
    val a = table[i0]
    val b = table[i1]
    return (a + (b - a) * f).coerceIn(0f, 1f)
}

internal fun scaleToneCurve(curve: ToneCurveConfig, strength: Float): ToneCurveConfig {
    val s = strength.coerceIn(0f, 1f)
    if (!curve.isModified || s >= 0.995f) return curve
    if (s <= 0.005f) return ToneCurveConfig()
    fun scaleList(pts: List<CurvePoint>): List<CurvePoint> =
        pts.map { pt -> CurvePoint(pt.x, (pt.x + (pt.y - pt.x) * s).coerceIn(0f, 1f)) }
    return ToneCurveConfig(
        master = scaleList(curve.master),
        red = scaleList(curve.red),
        green = scaleList(curve.green),
        blue = scaleList(curve.blue)
    )
}

internal fun toneCurveToJson(curve: ToneCurveConfig): JSONObject = JSONObject().apply {
    fun encodeList(pts: List<CurvePoint>): JSONArray = JSONArray().apply {
        for (p in pts) {
            put(JSONArray().apply {
                put((p.x * 1000f).roundToInt() / 1000.0)
                put((p.y * 1000f).roundToInt() / 1000.0)
            })
        }
    }
    if (curve.isChannelActive(ToneCurveChannel.MASTER)) put("m", encodeList(curve.master))
    if (curve.isChannelActive(ToneCurveChannel.RED)) put("r", encodeList(curve.red))
    if (curve.isChannelActive(ToneCurveChannel.GREEN)) put("g", encodeList(curve.green))
    if (curve.isChannelActive(ToneCurveChannel.BLUE)) put("b", encodeList(curve.blue))
}

internal fun jsonToToneCurve(obj: JSONObject?): ToneCurveConfig {
    if (obj == null) return ToneCurveConfig()
    fun decodeList(key: String): List<CurvePoint> {
        val arr = obj.optJSONArray(key) ?: return ToneCurveConfig.DEFAULT_POINTS
        if (arr.length() < 2) return ToneCurveConfig.DEFAULT_POINTS
        val parsed = ArrayList<CurvePoint>(arr.length())
        for (i in 0 until arr.length()) {
            val pair = arr.optJSONArray(i) ?: continue
            if (pair.length() >= 2) {
                val px = pair.optDouble(0, 0.0).toFloat()
                val py = pair.optDouble(1, 0.0).toFloat()
                parsed.add(CurvePoint(px, py))
            }
        }
        return if (parsed.size >= 2) normalizeCurvePoints(parsed) else ToneCurveConfig.DEFAULT_POINTS
    }
    return ToneCurveConfig(
        master = decodeList("m"),
        red = decodeList("r"),
        green = decodeList("g"),
        blue = decodeList("b")
    )
}

/**
 * 256×2 fully opaque (A = 255) curve lookup texture cache for AGSL and GLES2 shaders.
 * Row y=0 holds (Red, Green, Blue, 255); Row y=1 holds (Master, Master, Master, 255).
 * NEVER stores LUT data in Alpha because Android premultiplies RGB by Alpha on shader upload.
 */
internal object CurveTextureCache {
    private val cacheLock = Any()
    private val bitmapLru = object : LinkedHashMap<Int, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>?): Boolean = size > 6
    }

    val DUMMY_CURVE_BITMAP: Bitmap by lazy {
        buildCurveLutBitmap256(ToneCurveConfig())
    }

    @get:RequiresApi(Build.VERSION_CODES.TIRAMISU)
    val DUMMY_CURVE_SHADER: BitmapShader by lazy {
        BitmapShader(DUMMY_CURVE_BITMAP, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
        }
    }

    fun getOrBuildCurveBitmap(curve: ToneCurveConfig): Bitmap {
        if (!curve.isModified) return DUMMY_CURVE_BITMAP
        val key = curve.cacheKey
        synchronized(cacheLock) {
            bitmapLru[key]?.let { existing ->
                if (!existing.isRecycled) return existing
            }
        }
        val built = buildCurveLutBitmap256(curve)
        synchronized(cacheLock) {
            bitmapLru[key] = built
        }
        return built
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createAgslCurveShader(curve: ToneCurveConfig): BitmapShader {
        if (!curve.isModified) return DUMMY_CURVE_SHADER
        val bmp = getOrBuildCurveBitmap(curve)
        return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
    }
}

internal fun buildCurveLutBitmap256(curve: ToneCurveConfig): Bitmap {
    val tables = buildCurveLutTables(curve)
    val pixels = IntArray(256 * 2)
    for (i in 0 until 256) {
        val r = (tables.red[i] * 255f).roundToInt().coerceIn(0, 255)
        val g = (tables.green[i] * 255f).roundToInt().coerceIn(0, 255)
        val b = (tables.blue[i] * 255f).roundToInt().coerceIn(0, 255)
        pixels[i] = -0x1000000 or (r shl 16) or (g shl 8) or b

        val m = (tables.master[i] * 255f).roundToInt().coerceIn(0, 255)
        pixels[256 + i] = -0x1000000 or (m shl 16) or (m shl 8) or m
    }
    return Bitmap.createBitmap(pixels, 256, 2, Bitmap.Config.ARGB_8888)
}

@Immutable
internal data class StudioHistorySnapshot(
    val editConfig: PhotoEditConfig,
    val activePresetName: String?,
    val activeLutId: String?,
    val lutIntensity: Float,
    val cropConfig: StudioCropConfig
)

internal class StudioUndoStack(private val maxDepth: Int = 40) {
    private val entries = ArrayList<StudioHistorySnapshot>()
    private var cursor = -1

    val canUndo: Boolean
        get() = cursor > 0

    val canRedo: Boolean
        get() = cursor >= 0 && cursor < entries.size - 1

    val size: Int
        get() = entries.size

    fun reset(initial: StudioHistorySnapshot) {
        entries.clear()
        entries.add(initial)
        cursor = 0
    }

    fun current(): StudioHistorySnapshot? = entries.getOrNull(cursor)

    fun pushIfChanged(snapshot: StudioHistorySnapshot): Boolean {
        if (cursor >= 0 && entries[cursor] == snapshot) return false
        while (entries.size - 1 > cursor) {
            entries.removeAt(entries.size - 1)
        }
        entries.add(snapshot)
        while (entries.size > maxDepth) {
            entries.removeAt(0)
        }
        cursor = entries.size - 1
        return true
    }

    fun undo(): StudioHistorySnapshot? {
        if (!canUndo) return null
        cursor--
        return entries[cursor]
    }

    fun redo(): StudioHistorySnapshot? {
        if (!canRedo) return null
        cursor++
        return entries[cursor]
    }

    fun snapshotState(): Pair<List<StudioHistorySnapshot>, Int> = entries.toList() to cursor

    fun restoreState(restoredEntries: List<StudioHistorySnapshot>, restoredCursor: Int) {
        entries.clear()
        entries.addAll(restoredEntries.takeLast(maxDepth))
        cursor = if (entries.isEmpty()) -1 else restoredCursor.coerceIn(0, entries.lastIndex)
    }
}

/**
 * Computes normalized 64-bin RGB + Luma histograms for the Tone Curve canvas backdrop.
 */
internal fun computeBitmapHistogramRgb(bitmap: Bitmap?): Array<FloatArray>? {
    if (bitmap == null || bitmap.isRecycled) return null
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val luma = IntArray(64)
    val red = IntArray(64)
    val green = IntArray(64)
    val blue = IntArray(64)
    val stepX = maxOf(1, w / 64)
    val stepY = maxOf(1, h / 64)
    var total = 0
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bitmap.getPixel(x, y)
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b).roundToInt().coerceIn(0, 255)
            luma[lum ushr 2]++
            red[r ushr 2]++
            green[g ushr 2]++
            blue[b ushr 2]++
            total++
            x += stepX
        }
        y += stepY
    }
    if (total <= 0) return null
    fun norm(arr: IntArray): FloatArray {
        val peak = (arr.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
        return FloatArray(64) { (arr[it] / peak).coerceIn(0f, 1f) }
    }
    return arrayOf(norm(luma), norm(red), norm(green), norm(blue))
}

internal enum class CameraRawSubTab {
    LIGHT,
    CURVE,
    DETAIL,
    GRADE
}

private enum class SplitGradeZone {
    SHADOWS,
    MIDTONES,
    HIGHLIGHTS
}

@Composable
internal fun PhotoshopToneCurvePad(
    curve: ToneCurveConfig,
    histogramRgb: Array<FloatArray>?,
    enabled: Boolean,
    ghostAlpha: Float = 1f,
    onDraggingChange: (Boolean) -> Unit,
    onCurveChange: (ToneCurveConfig) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var selectedChannel by remember { mutableStateOf(ToneCurveChannel.MASTER) }

    val currentCurve by rememberUpdatedState(curve)
    val currentChannel by rememberUpdatedState(selectedChannel)
    val currentOnCurveChange by rememberUpdatedState(onCurveChange)
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)

    DisposableEffect(Unit) {
        onDispose { currentOnDraggingChange(false) }
    }

    val channelColor = when (selectedChannel) {
        ToneCurveChannel.MASTER -> LiquidGlassTokens.TextPrimary
        ToneCurveChannel.RED -> Color(0xFFFF5252)
        ToneCurveChannel.GREEN -> Color(0xFF4ADE80)
        ToneCurveChannel.BLUE -> Color(0xFF38BDF8)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Channel switcher + Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(ghostAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val channels = listOf(
                    Triple(ToneCurveChannel.MASTER, "RGB", LiquidGlassTokens.AccentCrystal),
                    Triple(ToneCurveChannel.RED, "R", Color(0xFFFF5252)),
                    Triple(ToneCurveChannel.GREEN, "G", Color(0xFF4ADE80)),
                    Triple(ToneCurveChannel.BLUE, "B", Color(0xFF38BDF8))
                )
                channels.forEach { (ch, chLabel, accent) ->
                    val selected = selectedChannel == ch
                    val modified = curve.isChannelActive(ch)
                    val chInteraction = rememberLiquidInteractionSource()
                    Row(
                        modifier = Modifier
                            .height(27.dp)
                            .liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = selected,
                                accentColor = accent,
                                tintAlpha = if (selected) 0.56f else 0.16f,
                                interactionSource = chInteraction
                            )
                            .clickable(
                                enabled = enabled,
                                interactionSource = chInteraction,
                                indication = null
                            ) {
                                selectedChannel = ch
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = chLabel,
                            color = if (selected) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        if (modified) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val chModified = curve.isChannelActive(selectedChannel)
                if (chModified || curve.isModified) {
                    LiquidGlassPillButton(
                        onClick = {
                            val next = if (chModified) {
                                curve.withPoints(selectedChannel, ToneCurveConfig.DEFAULT_POINTS)
                            } else {
                                ToneCurveConfig()
                            }
                            onCurveChange(next)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        enabled = enabled,
                        style = LiquidButtonStyle.DESTRUCTIVE,
                        minHeight = 27.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.curve_reset),
                            color = Color(0xFFFFD8DB),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Scrollable Curve Presets Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(ghostAlpha)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val presets = listOf(
                ToneCurvePreset.LINEAR to stringResource(R.string.curve_preset_linear),
                ToneCurvePreset.MEDIUM_S to stringResource(R.string.curve_preset_medium_s),
                ToneCurvePreset.STRONG_S to stringResource(R.string.curve_preset_strong_s),
                ToneCurvePreset.MATTE_FADE to stringResource(R.string.curve_preset_matte),
                ToneCurvePreset.CROSS_PROCESS to stringResource(R.string.curve_preset_cross),
                ToneCurvePreset.HIGH_KEY to stringResource(R.string.curve_preset_high_key)
            )
            presets.forEach { (preset, label) ->
                val cfg = preset.toConfig()
                val active = curve.cacheKey == cfg.cacheKey
                LiquidGlassPillButton(
                    onClick = {
                        onCurveChange(cfg)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    enabled = enabled,
                    selected = active,
                    minHeight = 27.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = label,
                        color = if (active) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Interactive Curve Graph Canvas
        var activeDragIndex by remember { mutableIntStateOf(-1) }
        val activeLutTables = remember(curve) { buildCurveLutTables(curve) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .liquidGlassWell(
                    cornerRadius = 16.dp,
                    focused = activeDragIndex >= 0,
                    accentColor = channelColor
                )
                .clipToBounds()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onTap = { tap ->
                            val padPx = 10.dp.toPx()
                            val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val innerH = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val nx = ((tap.x - padPx) / innerW).coerceIn(0f, 1f)
                            val ny = (1f - (tap.y - padPx) / innerH).coerceIn(0f, 1f)
                            val pts = currentCurve.pointsFor(currentChannel).toMutableList()
                            val nearIdx = pts.indexOfFirst { pt ->
                                val px = padPx + pt.x * innerW
                                val py = padPx + (1f - pt.y) * innerH
                                abs(px - tap.x) < 22.dp.toPx() && abs(py - tap.y) < 22.dp.toPx()
                            }
                            if (nearIdx < 0 && pts.size < 9) {
                                val safeX = nx.coerceIn(0.03f, 0.97f)
                                if (pts.none { abs(it.x - safeX) < 0.045f }) {
                                    pts.add(CurvePoint(safeX, ny))
                                    currentOnCurveChange(currentCurve.withPoints(currentChannel, pts))
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        onDoubleTap = { tap ->
                            val padPx = 10.dp.toPx()
                            val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val innerH = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val pts = currentCurve.pointsFor(currentChannel).toMutableList()
                            val nearIdx = pts.indexOfFirst { pt ->
                                val px = padPx + pt.x * innerW
                                val py = padPx + (1f - pt.y) * innerH
                                abs(px - tap.x) < 24.dp.toPx() && abs(py - tap.y) < 24.dp.toPx()
                            }
                            if (nearIdx >= 0) {
                                if (nearIdx == 0) {
                                    pts[0] = CurvePoint(0f, 0f)
                                } else if (nearIdx == pts.lastIndex) {
                                    pts[pts.lastIndex] = CurvePoint(1f, 1f)
                                } else {
                                    pts.removeAt(nearIdx)
                                }
                                currentOnCurveChange(currentCurve.withPoints(currentChannel, pts))
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { start ->
                            val padPx = 10.dp.toPx()
                            val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val innerH = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val pts = currentCurve.pointsFor(currentChannel)
                            var bestIdx = -1
                            var bestDist = 28.dp.toPx()
                            for (i in pts.indices) {
                                val px = padPx + pts[i].x * innerW
                                val py = padPx + (1f - pts[i].y) * innerH
                                val d = sqrt((px - start.x) * (px - start.x) + (py - start.y) * (py - start.y))
                                if (d < bestDist) {
                                    bestDist = d
                                    bestIdx = i
                                }
                            }
                            if (bestIdx < 0 && pts.size < 9) {
                                val nx = ((start.x - padPx) / innerW).coerceIn(0.03f, 0.97f)
                                val ny = (1f - (start.y - padPx) / innerH).coerceIn(0f, 1f)
                                if (pts.none { abs(it.x - nx) < 0.045f }) {
                                    val updated = (pts + CurvePoint(nx, ny)).sortedBy { it.x }
                                    bestIdx = updated.indexOfFirst { abs(it.x - nx) < 1e-4f }
                                    currentOnCurveChange(currentCurve.withPoints(currentChannel, updated))
                                }
                            }
                            activeDragIndex = bestIdx
                            if (bestIdx >= 0) {
                                currentOnDraggingChange(true)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDrag = { change, _ ->
                            val idx = activeDragIndex
                            if (idx < 0) return@detectDragGestures
                            change.consume()
                            val padPx = 10.dp.toPx()
                            val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val innerH = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val pts = currentCurve.pointsFor(currentChannel).toMutableList()
                            if (idx !in pts.indices) return@detectDragGestures

                            val rawX = ((change.position.x - padPx) / innerW).coerceIn(0f, 1f)
                            val rawY = (1f - (change.position.y - padPx) / innerH).coerceIn(0f, 1f)
                            val clampedX = when (idx) {
                                0 -> rawX.coerceIn(0f, (pts.getOrNull(1)?.x ?: 1f) - 0.03f).let {
                                    if (abs(it) < 0.025f) 0f else it
                                }
                                pts.lastIndex -> rawX.coerceIn((pts.getOrNull(idx - 1)?.x ?: 0f) + 0.03f, 1f).let {
                                    if (abs(it - 1f) < 0.025f) 1f else it
                                }
                                else -> {
                                    val minX = pts[idx - 1].x + 0.025f
                                    val maxX = pts[idx + 1].x - 0.025f
                                    rawX.coerceIn(minX, maxOf(minX, maxX))
                                }
                            }
                            pts[idx] = CurvePoint(clampedX, rawY)
                            currentOnCurveChange(currentCurve.withPoints(currentChannel, pts))
                        },
                        onDragEnd = {
                            activeDragIndex = -1
                            currentOnDraggingChange(false)
                        },
                        onDragCancel = {
                            activeDragIndex = -1
                            currentOnDraggingChange(false)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padPx = 10.dp.toPx()
                val innerW = (size.width - padPx * 2f).coerceAtLeast(1f)
                val innerH = (size.height - padPx * 2f).coerceAtLeast(1f)

                // 1) Histogram backdrop
                val histBins = when (selectedChannel) {
                    ToneCurveChannel.MASTER -> histogramRgb?.getOrNull(0)
                    ToneCurveChannel.RED -> histogramRgb?.getOrNull(1)
                    ToneCurveChannel.GREEN -> histogramRgb?.getOrNull(2)
                    ToneCurveChannel.BLUE -> histogramRgb?.getOrNull(3)
                }
                if (histBins != null && histBins.isNotEmpty()) {
                    val histPath = Path().apply {
                        moveTo(padPx, padPx + innerH)
                        for (i in histBins.indices) {
                            val hx = padPx + (i / (histBins.size - 1f)) * innerW
                            val hy = padPx + (1f - histBins[i] * 0.72f) * innerH
                            lineTo(hx, hy)
                        }
                        lineTo(padPx + innerW, padPx + innerH)
                        close()
                    }
                    drawPath(histPath, color = channelColor.copy(alpha = 0.14f))
                }

                // 2) Photographic 4x4 grid + diagonal reference line
                val gridColor = Color.White.copy(alpha = 0.11f)
                for (g in 0..4) {
                    val f = g / 4f
                    val gx = padPx + f * innerW
                    val gy = padPx + f * innerH
                    drawLine(gridColor, Offset(gx, padPx), Offset(gx, padPx + innerH), strokeWidth = 0.8f)
                    drawLine(gridColor, Offset(padPx, gy), Offset(padPx + innerW, gy), strokeWidth = 0.8f)
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.20f),
                    start = Offset(padPx, padPx + innerH),
                    end = Offset(padPx + innerW, padPx),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )

                // 3) Subtle inactive modified channel curves in background
                fun drawCurveLut(table: FloatArray, color: Color, strokeWidthPx: Float, alpha: Float) {
                    val path = Path()
                    val step = 4
                    var i = 0
                    while (i <= 255) {
                        val vx = padPx + (i / 255f) * innerW
                        val vy = padPx + (1f - table[i]) * innerH
                        if (i == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
                        i += step
                    }
                    val endY = padPx + (1f - table[255]) * innerH
                    path.lineTo(padPx + innerW, endY)
                    drawPath(
                        path = path,
                        color = color.copy(alpha = alpha),
                        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                    )
                }

                if (selectedChannel != ToneCurveChannel.MASTER && curve.isChannelActive(ToneCurveChannel.MASTER)) {
                    drawCurveLut(activeLutTables.master, LiquidGlassTokens.TextPrimary, 1.3.dp.toPx(), 0.35f)
                }
                if (selectedChannel != ToneCurveChannel.RED && curve.isChannelActive(ToneCurveChannel.RED)) {
                    drawCurveLut(activeLutTables.red, Color(0xFFFF5252), 1.3.dp.toPx(), 0.40f)
                }
                if (selectedChannel != ToneCurveChannel.GREEN && curve.isChannelActive(ToneCurveChannel.GREEN)) {
                    drawCurveLut(activeLutTables.green, Color(0xFF4ADE80), 1.3.dp.toPx(), 0.40f)
                }
                if (selectedChannel != ToneCurveChannel.BLUE && curve.isChannelActive(ToneCurveChannel.BLUE)) {
                    drawCurveLut(activeLutTables.blue, Color(0xFF38BDF8), 1.3.dp.toPx(), 0.40f)
                }

                // 4) Active channel spline curve
                val activeTable = when (selectedChannel) {
                    ToneCurveChannel.MASTER -> activeLutTables.master
                    ToneCurveChannel.RED -> activeLutTables.red
                    ToneCurveChannel.GREEN -> activeLutTables.green
                    ToneCurveChannel.BLUE -> activeLutTables.blue
                }
                drawCurveLut(activeTable, channelColor, 2.2.dp.toPx(), 0.96f)

                // 5) Draggable control points
                val pts = curve.pointsFor(selectedChannel)
                for (i in pts.indices) {
                    val pt = pts[i]
                    val cx = padPx + pt.x * innerW
                    val cy = padPx + (1f - pt.y) * innerH
                    val isDragging = i == activeDragIndex
                    drawCircle(
                        color = Color(0xFF0A0D13),
                        radius = if (isDragging) 7.dp.toPx() else 5.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = channelColor,
                        radius = if (isDragging) 7.dp.toPx() else 5.5.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isDragging) 2.5.dp.toPx() else 2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
internal fun CameraRawToneAndDetailDeck(
    editConfig: PhotoEditConfig,
    histogramRgb: Array<FloatArray>?,
    appLocale: Locale,
    ghostChromeAlpha: Float,
    strEvShort: String,
    onDraggingChange: (Boolean) -> Unit,
    onEditConfigChange: (PhotoEditConfig) -> Unit,
    onAutoContrast: () -> Unit,
    onToggleChannelSwap: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var subTab by remember { mutableStateOf(CameraRawSubTab.LIGHT) }
    var gradeZone by remember { mutableStateOf(SplitGradeZone.SHADOWS) }
    val lg = editConfig.lookGrade

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SegmentedChoiceRow(
            options = listOf(
                CameraRawSubTab.LIGHT to stringResource(R.string.raw_sub_light),
                CameraRawSubTab.CURVE to if (lg.toneCurve.isModified) "${stringResource(R.string.raw_sub_curve)} •" else stringResource(R.string.raw_sub_curve),
                CameraRawSubTab.DETAIL to if (abs(lg.clarity) > 0.02f || abs(lg.dehaze) > 0.02f || lg.sharpness > 0.02f || abs(lg.vibrance) > 0.02f) "${stringResource(R.string.raw_sub_detail)} •" else stringResource(R.string.raw_sub_detail),
                CameraRawSubTab.GRADE to if (lg.hasSplitToning) "${stringResource(R.string.raw_sub_grade)} •" else stringResource(R.string.raw_sub_grade)
            ),
            selected = subTab,
            enabled = true,
            modifier = Modifier.alpha(ghostChromeAlpha),
            onSelect = { subTab = it }
        )

        when (subTab) {
            CameraRawSubTab.LIGHT -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                ProGradientSliderRow(
                    label = stringResource(R.string.slider_exposure),
                    valueBadge = "${formatSignedDecimal(editConfig.exposureEv, appLocale)} $strEvShort",
                    isModified = abs(editConfig.exposureEv) > 0.03f,
                    value = editConfig.exposureEv,
                    defaultValue = 0f,
                    snapTolerance = 0.08f,
                    valueRange = -2.0f..2.0f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF1E293B), Color(0xFF94A3B8), Color(0xFFFEF08A))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(exposureEv = (editConfig.exposureEv - 0.1f).coerceIn(-2f, 2f))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(exposureEv = (editConfig.exposureEv + 0.1f).coerceIn(-2f, 2f))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(exposureEv = 0f))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(exposureEv = it)) }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.slider_contrast),
                    valueBadge = "${String.format(appLocale, "%.2f", editConfig.contrast)}x",
                    isModified = abs(editConfig.contrast - DEFAULT_CONTRAST) > 0.02f,
                    value = editConfig.contrast,
                    defaultValue = DEFAULT_CONTRAST,
                    snapTolerance = 0.03f,
                    valueRange = 0.55f..1.65f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF475569), Color(0xFF94A3B8), Color(0xFFF8FAFC))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(contrast = (editConfig.contrast - 0.05f).coerceIn(0.55f, 1.65f))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(contrast = (editConfig.contrast + 0.05f).coerceIn(0.55f, 1.65f))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(contrast = DEFAULT_CONTRAST))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(contrast = it)) }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.slider_highlights),
                    valueBadge = "${(lg.highlights * 100f).roundToInt()}",
                    isModified = abs(lg.highlights) > 0.01f,
                    value = lg.highlights,
                    defaultValue = 0f,
                    snapTolerance = 0.04f,
                    valueRange = -1.0f..1.0f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF64748B), Color(0xFFCBD5E1), Color(0xFFFFFFFF))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(highlights = (lg.highlights - 0.05f).coerceIn(-1f, 1f)))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(highlights = (lg.highlights + 0.05f).coerceIn(-1f, 1f)))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(highlights = 0f)))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(highlights = it))) }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.slider_shadows),
                    valueBadge = "${(lg.shadows * 100f).roundToInt()}",
                    isModified = abs(lg.shadows) > 0.01f,
                    value = lg.shadows,
                    defaultValue = 0f,
                    snapTolerance = 0.04f,
                    valueRange = -1.0f..1.0f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF0F172A), Color(0xFF334155), Color(0xFF94A3B8))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(shadows = (lg.shadows - 0.05f).coerceIn(-1f, 1f)))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(shadows = (lg.shadows + 0.05f).coerceIn(-1f, 1f)))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(shadows = 0f)))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(shadows = it))) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ProGradientSliderRow(
                            label = stringResource(R.string.slider_whites),
                            valueBadge = "${(lg.whites * 100f).roundToInt()}",
                            isModified = abs(lg.whites) > 0.01f,
                            value = lg.whites,
                            defaultValue = 0f,
                            snapTolerance = 0.04f,
                            valueRange = -1.0f..1.0f,
                            enabled = true,
                            gradient = Brush.horizontalGradient(
                                listOf(Color(0xFF475569), Color(0xFFF8FAFC))
                            ),
                            onDraggingChange = onDraggingChange,
                            onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(whites = (lg.whites - 0.05f).coerceIn(-1f, 1f)))) },
                            onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(whites = (lg.whites + 0.05f).coerceIn(-1f, 1f)))) },
                            onReset = {
                                onEditConfigChange(editConfig.copy(lookGrade = lg.copy(whites = 0f)))
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(whites = it))) }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ProGradientSliderRow(
                            label = stringResource(R.string.slider_blacks),
                            valueBadge = "${(lg.blacks * 100f).roundToInt()}",
                            isModified = abs(lg.blacks) > 0.01f,
                            value = lg.blacks,
                            defaultValue = 0f,
                            snapTolerance = 0.04f,
                            valueRange = -1.0f..1.0f,
                            enabled = true,
                            gradient = Brush.horizontalGradient(
                                listOf(Color(0xFF020617), Color(0xFF64748B))
                            ),
                            onDraggingChange = onDraggingChange,
                            onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(blacks = (lg.blacks - 0.05f).coerceIn(-1f, 1f)))) },
                            onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(blacks = (lg.blacks + 0.05f).coerceIn(-1f, 1f)))) },
                            onReset = {
                                onEditConfigChange(editConfig.copy(lookGrade = lg.copy(blacks = 0f)))
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(blacks = it))) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ActionPillButton(
                        label = stringResource(R.string.action_auto_contrast),
                        selected = false,
                        accentColor = LiquidGlassTokens.IndicatorWarm,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        onClick = onAutoContrast
                    )
                    ActionPillButton(
                        label = stringResource(R.string.action_channel_swap),
                        selected = editConfig.channelSwap,
                        accentColor = LiquidGlassTokens.AccentCrystal,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        leadingIcon = { tint -> SwapChannelIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        onClick = onToggleChannelSwap
                    )
                }
                }
            }

            CameraRawSubTab.CURVE -> {
                PhotoshopToneCurvePad(
                    curve = lg.toneCurve,
                    histogramRgb = histogramRgb,
                    enabled = true,
                    ghostAlpha = ghostChromeAlpha,
                    onDraggingChange = onDraggingChange,
                    onCurveChange = { nextCurve ->
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(toneCurve = nextCurve)))
                    }
                )
            }

            CameraRawSubTab.DETAIL -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                ProGradientSliderRow(
                    label = stringResource(R.string.slider_clarity),
                    valueBadge = "${(lg.clarity * 100f).roundToInt()}",
                    isModified = abs(lg.clarity) > 0.01f,
                    value = lg.clarity,
                    defaultValue = 0f,
                    snapTolerance = 0.04f,
                    valueRange = -1.0f..1.0f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF475569), Color(0xFF94A3B8), Color(0xFF38BDF8))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(clarity = (lg.clarity - 0.05f).coerceIn(-1f, 1f)))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(clarity = (lg.clarity + 0.05f).coerceIn(-1f, 1f)))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(clarity = 0f)))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(clarity = it))) }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.slider_dehaze),
                    valueBadge = "${(lg.dehaze * 100f).roundToInt()}",
                    isModified = abs(lg.dehaze) > 0.01f,
                    value = lg.dehaze,
                    defaultValue = 0f,
                    snapTolerance = 0.04f,
                    valueRange = -1.0f..1.0f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF0F172A))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(dehaze = (lg.dehaze - 0.05f).coerceIn(-1f, 1f)))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(dehaze = (lg.dehaze + 0.05f).coerceIn(-1f, 1f)))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(dehaze = 0f)))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(dehaze = it))) }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.slider_sharpness),
                    valueBadge = "${(lg.sharpness * 100f / 0.6f).roundToInt()}",
                    isModified = lg.sharpness > 0.005f,
                    value = lg.sharpness,
                    defaultValue = 0f,
                    snapTolerance = 0.02f,
                    valueRange = 0f..0.60f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF334155), Color(0xFF2DD4BF))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(sharpness = (lg.sharpness - 0.04f).coerceIn(0f, 0.6f)))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(sharpness = (lg.sharpness + 0.04f).coerceIn(0f, 0.6f)))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(sharpness = 0f)))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(sharpness = it))) }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.slider_vibrance),
                    valueBadge = "${(lg.vibrance * 100f).roundToInt()}",
                    isModified = abs(lg.vibrance) > 0.01f,
                    value = lg.vibrance,
                    defaultValue = 0f,
                    snapTolerance = 0.04f,
                    valueRange = -1.0f..1.0f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF64748B), Color(0xFFF5A623), Color(0xFFEC4899))
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(vibrance = (lg.vibrance - 0.05f).coerceIn(-1f, 1f)))) },
                    onStepPlus = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(vibrance = (lg.vibrance + 0.05f).coerceIn(-1f, 1f)))) },
                    onReset = {
                        onEditConfigChange(editConfig.copy(lookGrade = lg.copy(vibrance = 0f)))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { onEditConfigChange(editConfig.copy(lookGrade = lg.copy(vibrance = it))) }
                )
                }
            }

            CameraRawSubTab.GRADE -> {
                SegmentedChoiceRow(
                    options = listOf(
                        SplitGradeZone.SHADOWS to if (lg.shadowSat > 0.004f) "${stringResource(R.string.grade_shadows)} •" else stringResource(R.string.grade_shadows),
                        SplitGradeZone.MIDTONES to if (lg.midtoneSat > 0.004f) "${stringResource(R.string.grade_midtones)} •" else stringResource(R.string.grade_midtones),
                        SplitGradeZone.HIGHLIGHTS to if (lg.highlightSat > 0.004f) "${stringResource(R.string.grade_highlights)} •" else stringResource(R.string.grade_highlights)
                    ),
                    selected = gradeZone,
                    enabled = true,
                    modifier = Modifier.alpha(ghostChromeAlpha),
                    onSelect = { gradeZone = it }
                )

                val curHue = when (gradeZone) {
                    SplitGradeZone.SHADOWS -> lg.shadowHue
                    SplitGradeZone.MIDTONES -> lg.midtoneHue
                    SplitGradeZone.HIGHLIGHTS -> lg.highlightHue
                }
                val curSat = when (gradeZone) {
                    SplitGradeZone.SHADOWS -> lg.shadowSat
                    SplitGradeZone.MIDTONES -> lg.midtoneSat
                    SplitGradeZone.HIGHLIGHTS -> lg.highlightSat
                }

                fun updateGrade(hue: Float, sat: Float) {
                    val h = ((hue % 360f) + 360f) % 360f
                    val s = sat.coerceIn(0f, 0.35f)
                    val nextLg = when (gradeZone) {
                        SplitGradeZone.SHADOWS -> lg.copy(shadowHue = h, shadowSat = s)
                        SplitGradeZone.MIDTONES -> lg.copy(midtoneHue = h, midtoneSat = s)
                        SplitGradeZone.HIGHLIGHTS -> lg.copy(highlightHue = h, highlightSat = s)
                    }
                    onEditConfigChange(editConfig.copy(lookGrade = nextLg))
                }

                ProGradientSliderRow(
                    label = stringResource(R.string.grade_hue),
                    valueBadge = "${curHue.roundToInt()}°",
                    isModified = curSat > 0.004f,
                    value = curHue,
                    defaultValue = 0f,
                    snapTolerance = 3f,
                    valueRange = 0f..360f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF3B30),
                            Color(0xFFFFCC00),
                            Color(0xFF34C759),
                            Color(0xFF00C7BE),
                            Color(0xFF007AFF),
                            Color(0xFFAF52DE),
                            Color(0xFFFF3B30)
                        )
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { updateGrade(curHue - 10f, if (curSat < 0.01f) 0.14f else curSat) },
                    onStepPlus = { updateGrade(curHue + 10f, if (curSat < 0.01f) 0.14f else curSat) },
                    onReset = {
                        updateGrade(0f, 0f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { newH ->
                        updateGrade(newH, if (curSat < 0.005f) 0.14f else curSat)
                    }
                )

                ProGradientSliderRow(
                    label = stringResource(R.string.grade_intensity),
                    valueBadge = "${(curSat * 100f / 0.35f).roundToInt()}%",
                    isModified = curSat > 0.004f,
                    value = curSat,
                    defaultValue = 0f,
                    snapTolerance = 0.012f,
                    valueRange = 0f..0.35f,
                    enabled = true,
                    gradient = Brush.horizontalGradient(
                        listOf(Color(0xFF334155), LiquidGlassTokens.IndicatorWarm)
                    ),
                    onDraggingChange = onDraggingChange,
                    onStepMinus = { updateGrade(curHue, curSat - 0.03f) },
                    onStepPlus = { updateGrade(curHue, curSat + 0.03f) },
                    onReset = {
                        updateGrade(0f, 0f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onValueChange = { newS -> updateGrade(curHue, newS) }
                )

                if (lg.hasSplitToning) {
                    ActionPillButton(
                        label = stringResource(R.string.grade_reset),
                        selected = true,
                        accentColor = LiquidGlassTokens.IndicatorWarm,
                        enabled = true,
                        modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                        leadingIcon = { tint -> ResetIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        onClick = {
                            onEditConfigChange(
                                editConfig.copy(
                                    lookGrade = lg.copy(
                                        shadowHue = 0f, shadowSat = 0f,
                                        midtoneHue = 0f, midtoneSat = 0f,
                                        highlightHue = 0f, highlightSat = 0f
                                    )
                                )
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    )
                }
            }
        }
    }
}

private enum class TimelineDragTarget { NONE, PLAYHEAD, START, END }

internal fun formatTimeMmSs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

@Composable
internal fun VideoStudioSeekAndTrimBar(
    totalDurationMs: Long,
    currentMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    onSeekTo: (Long) -> Unit,
    onTrimChange: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val safeTotal = totalDurationMs.coerceAtLeast(500L)
    val safeStart = trimStartMs.coerceIn(0L, safeTotal - 400L)
    val safeEnd = trimEndMs.coerceIn(safeStart + 400L, safeTotal)

    val curTotal by rememberUpdatedState(safeTotal)
    val curPos by rememberUpdatedState(currentMs)
    val curStart by rememberUpdatedState(safeStart)
    val curEnd by rememberUpdatedState(safeEnd)
    val curOnSeek by rememberUpdatedState(onSeekTo)
    val curOnTrim by rememberUpdatedState(onTrimChange)

    var dragTarget by remember { mutableStateOf(TimelineDragTarget.NONE) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassPanel(
                cornerRadius = 18.dp,
                tintColor = LiquidGlassTokens.GlassBackdrop,
                tintAlpha = 0.72f,
                elevated = true
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatTimeMmSs(curPos)} / ${formatTimeMmSs(safeTotal)}",
                color = LiquidGlassTokens.TextPrimary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.video_trim_range, formatTimeMmSs(safeStart), formatTimeMmSs(safeEnd)),
                color = if (safeStart > 50L || safeEnd < safeTotal - 50L) LiquidGlassTokens.IndicatorWarm else LiquidGlassTokens.TextSecondary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val pad = 10.dp.toPx()
                        val w = (size.width - pad * 2f).coerceAtLeast(1f)
                        val frac = ((tap.x - pad) / w).coerceIn(0f, 1f)
                        val ms = (frac * curTotal).roundToLongSafe()
                        curOnSeek(ms.coerceIn(curStart, curEnd))
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val pad = 10.dp.toPx()
                            val w = (size.width - pad * 2f).coerceAtLeast(1f)
                            val startX = pad + (curStart.toFloat() / curTotal) * w
                            val endX = pad + (curEnd.toFloat() / curTotal) * w
                            val hitTol = 20.dp.toPx()
                            val dStart = abs(startOffset.x - startX)
                            val dEnd = abs(startOffset.x - endX)
                            dragTarget = when {
                                dStart <= hitTol && dStart <= dEnd -> TimelineDragTarget.START
                                dEnd <= hitTol -> TimelineDragTarget.END
                                else -> TimelineDragTarget.PLAYHEAD
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val pad = 10.dp.toPx()
                            val w = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((change.position.x - pad) / w).coerceIn(0f, 1f)
                            val ms = (frac * curTotal).roundToLongSafe()
                            val minGap = 500L.coerceAtMost(curTotal / 2L)
                            when (dragTarget) {
                                TimelineDragTarget.START -> {
                                    val newStart = ms.coerceIn(0L, (curEnd - minGap).coerceAtLeast(0L))
                                    curOnTrim(newStart, curEnd)
                                    curOnSeek(newStart)
                                }
                                TimelineDragTarget.END -> {
                                    val newEnd = ms.coerceIn((curStart + minGap).coerceAtMost(curTotal), curTotal)
                                    curOnTrim(curStart, newEnd)
                                    curOnSeek((newEnd - 250L).coerceAtLeast(curStart))
                                }
                                TimelineDragTarget.PLAYHEAD, TimelineDragTarget.NONE -> {
                                    curOnSeek(ms.coerceIn(curStart, curEnd))
                                }
                            }
                        },
                        onDragEnd = { dragTarget = TimelineDragTarget.NONE },
                        onDragCancel = { dragTarget = TimelineDragTarget.NONE }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 10.dp.toPx()
                val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
                val cy = size.height * 0.5f
                val trackH = 6.dp.toPx()

                val startX = pad + (safeStart.toFloat() / safeTotal) * trackW
                val endX = pad + (safeEnd.toFloat() / safeTotal) * trackW
                val playX = (pad + (currentMs.coerceIn(0L, safeTotal).toFloat() / safeTotal) * trackW).coerceIn(pad, pad + trackW)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(pad, cy - trackH * 0.5f),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                )

                drawRoundRect(
                    color = LiquidGlassTokens.IndicatorWarm.copy(alpha = 0.35f),
                    topLeft = Offset(startX, cy - trackH * 0.5f),
                    size = Size((endX - startX).coerceAtLeast(2f), trackH),
                    cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                )

                // Trim Start & End handles
                val handleH = 18.dp.toPx()
                val handleW = 5.dp.toPx()
                drawRoundRect(
                    color = LiquidGlassTokens.IndicatorWarm,
                    topLeft = Offset(startX - handleW * 0.5f, cy - handleH * 0.5f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                drawRoundRect(
                    color = LiquidGlassTokens.IndicatorWarm,
                    topLeft = Offset(endX - handleW * 0.5f, cy - handleH * 0.5f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )

                // Live Playhead
                drawLine(
                    color = LiquidGlassTokens.AccentCrystal,
                    start = Offset(playX, cy - 12.dp.toPx()),
                    end = Offset(playX, cy + 12.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(playX, cy)
                )
            }
        }
    }
}

private fun Float.roundToLongSafe(): Long = if (isNaN() || isInfinite()) 0L else toLong()
