package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import java.util.Calendar
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Fast, downsampled 2-pass separable box-blur highlight field for authentic Cinestill 800T /
 * Aerochrome warm red-orange optical halation during full-resolution CPU photo export.
 */
internal class HalationBlurField private constructor(
    private val gridW: Int,
    private val gridH: Int,
    private val field: FloatArray
) {
    fun sample(normX: Float, normY: Float): Float {
        val fx = (normX.coerceIn(0f, 1f) * (gridW - 1)).coerceIn(0f, (gridW - 1).toFloat())
        val fy = (normY.coerceIn(0f, 1f) * (gridH - 1)).coerceIn(0f, (gridH - 1).toFloat())
        val x0 = floor(fx).toInt().coerceIn(0, gridW - 1)
        val y0 = floor(fy).toInt().coerceIn(0, gridH - 1)
        val x1 = (x0 + 1).coerceAtMost(gridW - 1)
        val y1 = (y0 + 1).coerceAtMost(gridH - 1)
        val dx = fx - x0
        val dy = fy - y0

        val r0 = y0 * gridW
        val r1 = y1 * gridW
        val v00 = field[r0 + x0]
        val v10 = field[r0 + x1]
        val v01 = field[r1 + x0]
        val v11 = field[r1 + x1]
        val top = v00 + (v10 - v00) * dx
        val bot = v01 + (v11 - v01) * dx
        return (top + (bot - top) * dy).coerceIn(0f, 1f)
    }

    companion object {
        fun fromBitmap(bitmap: Bitmap, halationStrength: Float): HalationBlurField? {
            if (halationStrength <= 0.004f || bitmap.width < 8 || bitmap.height < 8) return null
            val maxGrid = 220
            val scale = (maxGrid.toFloat() / max(bitmap.width, bitmap.height).toFloat()).coerceAtMost(0.5f)
            val gw = (bitmap.width * scale).roundToInt().coerceIn(24, maxGrid)
            val gh = (bitmap.height * scale).roundToInt().coerceIn(24, maxGrid)

            val small = Bitmap.createScaledBitmap(bitmap, gw, gh, true)
            val px = IntArray(gw * gh)
            small.getPixels(px, 0, gw, 0, 0, gw, gh)
            if (small !== bitmap) small.recycle()

            val inv255 = 1f / 255f
            var bufA = FloatArray(gw * gh)
            var bufB = FloatArray(gw * gh)

            for (i in px.indices) {
                val c = px[i]
                val r = ((c ushr 16) and 0xFF) * inv255
                val g = ((c ushr 8) and 0xFF) * inv255
                val b = (c and 0xFF) * inv255
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val peak = max(r, max(g, b))
                val metric = luma * 0.65f + peak * 0.35f
                bufA[i] = if (metric > 0.70f) ((metric - 0.70f) / 0.30f).coerceIn(0f, 1f) else 0f
            }

            val radius = (min(gw, gh) * 0.032f).roundToInt().coerceIn(2, 7)
            // 2-pass separable box blur approximates wide Gaussian emulsion scatter cleanly
            repeat(2) {
                // Horizontal pass: bufA -> bufB
                for (y in 0 until gh) {
                    val row = y * gw
                    for (x in 0 until gw) {
                        var sum = 0f
                        var cnt = 0
                        val xMin = (x - radius).coerceAtLeast(0)
                        val xMax = (x + radius).coerceAtMost(gw - 1)
                        for (kx in xMin..xMax) {
                            sum += bufA[row + kx]
                            cnt++
                        }
                        bufB[row + x] = sum / cnt
                    }
                }
                // Vertical pass: bufB -> bufA
                for (x in 0 until gw) {
                    for (y in 0 until gh) {
                        var sum = 0f
                        var cnt = 0
                        val yMin = (y - radius).coerceAtLeast(0)
                        val yMax = (y + radius).coerceAtMost(gh - 1)
                        for (ky in yMin..yMax) {
                            sum += bufB[ky * gw + x]
                            cnt++
                        }
                        bufA[y * gw + x] = sum / cnt
                    }
                }
            }

            return HalationBlurField(gw, gh, bufA)
        }
    }
}

internal object FilmOpticsAndDateStamp {

    fun computeOpticalVignetteFactor(normX: Float, normY: Float, vignette: Float): Float {
        if (vignette <= 0.004f) return 1f
        val dx = normX - 0.5f
        val dy = normY - 0.5f
        val d = sqrt(dx * dx + dy * dy)
        val t = ((d - 0.26f) / 0.54f).coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        return (1f - smooth * vignette.coerceIn(0f, 1f) * 0.68f).coerceIn(0.15f, 1f)
    }

    /**
     * Resolution-normalized 35mm silver-halide film grain with triangular PDF (zero digital banding)
     * and photographic midtone weighting so shadows don't turn gray and specular whites stay clean.
     */
    fun computeFilmGrainDelta(
        rx: Int,
        gy: Int,
        width: Int,
        height: Int,
        luma: Float,
        grain: Float,
        seed: Int = 1998
    ): Float {
        if (grain <= 0.004f) return 0f
        // Normalize grain cell scale so 12MP–50MP exports show real 35mm grain clumps matching preview
        val cellDiv = (max(width, height) / 1350f).coerceAtLeast(1f)
        val gx = (rx / cellDiv).toInt()
        val gyCell = (gy / cellDiv).toInt()

        val n1 = wangHash01(gx * 374761393 + gyCell * 668265263 + seed)
        val n2 = wangHash01(gx * 1274126177 + gyCell * 1911520717 + (seed xor 0x5A5A5A))
        val triNoise = (n1 + n2) - 1.0f // [-1, +1] triangular PDF

        val hiFade = 1f - smooth01(0.80f, 1.0f, luma) * 0.68f
        val shFade = 0.38f + 0.62f * smooth01(0.0f, 0.12f, luma)
        return triNoise * grain.coerceIn(0f, 1f) * 0.115f * hiFade * shFade
    }

    private fun wangHash01(input: Int): Float {
        var x = input
        x = (x xor 61) xor (x ushr 16)
        x += (x shl 3)
        x = x xor (x ushr 4)
        x *= 0x27d4eb2d
        x = x xor (x ushr 15)
        return (x and 0x7FFFFFFF).toFloat() / 2147483647.0f
    }

    private fun smooth01(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Classic 90s 35mm compact film camera quartz LED format: "'26 12 04" ('YY MM DD).
     */
    fun formatRetroQuartzDate(timestampMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val yy = cal.get(Calendar.YEAR) % 100
        val mm = cal.get(Calendar.MONTH) + 1
        val dd = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "'%02d %02d %02d", yy, mm, dd)
    }

    /**
     * Draws an authentic glowing orange-red 35mm quartz date stamp in the bottom-right corner.
     */
    fun drawRetroQuartzDateStamp(
        canvas: Canvas,
        width: Int,
        height: Int,
        dateText: String = formatRetroQuartzDate()
    ) {
        if (width < 32 || height < 32) return
        val shortEdge = min(width, height).toFloat()
        val textSizePx = (shortEdge * 0.036f).coerceIn(18f, 118f)
        val marginX = (shortEdge * 0.052f).coerceAtLeast(16f)
        val marginY = (shortEdge * 0.048f).coerceAtLeast(16f)

        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = textSizePx
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
            textSkewX = -0.10f // subtle 7-segment italic slant
            color = AndroidColor.argb(95, 255, 42, 0)
            this.style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (textSizePx * 0.24f).coerceAtLeast(3f)
        }

        val midGlowPaint = Paint(glowPaint).apply {
            color = AndroidColor.argb(150, 255, 84, 12)
            strokeWidth = (textSizePx * 0.11f).coerceAtLeast(1.8f)
        }

        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = textSizePx
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
            textSkewX = -0.10f
            color = AndroidColor.argb(242, 255, 166, 52)
            this.style = Paint.Style.FILL
        }

        val x = width - marginX
        val y = height - marginY
        canvas.drawText(dateText, x, y, glowPaint)
        canvas.drawText(dateText, x, y, midGlowPaint)
        canvas.drawText(dateText, x, y, corePaint)
    }

    fun applyDateStampInPlaceOrCopy(bitmap: Bitmap, dateText: String = formatRetroQuartzDate()): Bitmap {
        val out = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        drawRetroQuartzDateStamp(canvas, out.width, out.height, dateText)
        return out
    }

    /**
     * Generates a pre-rendered transparent 320×72 quartz date stamp sprite texture for 0-overhead
     * GPU blending during live 1080p/4K video recording & Video Studio MP4 export.
     */
    fun createDateStampSpriteBitmap(dateText: String = formatRetroQuartzDate()): Bitmap {
        val w = 320
        val h = 72
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AndroidColor.TRANSPARENT)
        val canvas = Canvas(bmp)
        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val textSizePx = 36f

        val outerGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = textSizePx
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
            textSkewX = -0.10f
            color = AndroidColor.argb(105, 255, 42, 0)
            this.style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 9f
        }
        val innerGlow = Paint(outerGlow).apply {
            color = AndroidColor.argb(165, 255, 88, 14)
            strokeWidth = 4.2f
        }
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = textSizePx
            letterSpacing = 0.14f
            textAlign = Paint.Align.RIGHT
            textSkewX = -0.10f
            color = AndroidColor.argb(246, 255, 170, 58)
            this.style = Paint.Style.FILL
        }

        val x = w - 16f
        val y = h - 20f
        canvas.drawText(dateText, x, y, outerGlow)
        canvas.drawText(dateText, x, y, innerGlow)
        canvas.drawText(dateText, x, y, core)
        return bmp
    }
}
