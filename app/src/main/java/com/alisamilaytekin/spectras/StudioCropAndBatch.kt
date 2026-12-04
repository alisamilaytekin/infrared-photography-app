package com.alisamilaytekin.spectras

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class CropAspectPreset(val ratioWh: Float?) {
    ORIGINAL(null),
    FREE(null),
    SQUARE_1_1(1f),
    PORTRAIT_4_5(4f / 5f),
    STORY_9_16(9f / 16f),
    LANDSCAPE_16_9(16f / 9f),
    CLASSIC_3_4(3f / 4f)
}

internal data class StudioCropConfig(
    val rotationQuarterTurns: Int = 0,
    val flipHorizontal: Boolean = false,
    val straightenDegrees: Float = 0f,
    val aspectPreset: CropAspectPreset = CropAspectPreset.ORIGINAL,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f
) {
    val isModified: Boolean
        get() = (rotationQuarterTurns % 4) != 0 ||
            flipHorizontal ||
            abs(straightenDegrees) > 0.08f ||
            cropLeft > 0.004f ||
            cropTop > 0.004f ||
            cropRight < 0.996f ||
            cropBottom < 0.996f
}

internal fun computeCenteredAspectCrop(width: Int, height: Int, ratioWh: Float): RectF {
    if (width <= 0 || height <= 0 || ratioWh <= 0.05f) return RectF(0f, 0f, 1f, 1f)
    val srcRatio = width.toFloat() / height.toFloat()
    return if (srcRatio > ratioWh) {
        val normW = (ratioWh / srcRatio).coerceIn(0.1f, 1f)
        val padX = (1f - normW) * 0.5f
        RectF(padX, 0f, 1f - padX, 1f)
    } else {
        val normH = (srcRatio / ratioWh).coerceIn(0.1f, 1f)
        val padY = (1f - normH) * 0.5f
        RectF(0f, padY, 1f, 1f - padY)
    }
}

/**
 * Applies 90° quarter turns, mirror flip, and horizon straighten with exact inscribed-rectangle
 * auto-zoom so corners never show black triangles.
 */
internal fun applyBaseRotationAndStraighten(source: Bitmap, crop: StudioCropConfig): Bitmap {
    val turns = ((crop.rotationQuarterTurns % 4) + 4) % 4
    val doFlip = crop.flipHorizontal
    val angle = crop.straightenDegrees.coerceIn(-25f, 25f)
    val doStraighten = abs(angle) > 0.05f

    if (turns == 0 && !doFlip && !doStraighten) return source

    val step1: Bitmap = if (turns != 0 || doFlip) {
        val m = Matrix()
        if (doFlip) {
            m.postScale(-1f, 1f, source.width * 0.5f, source.height * 0.5f)
        }
        if (turns != 0) {
            m.postRotate(turns * 90f)
        }
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    } else {
        source
    }

    if (!doStraighten) return step1

    val rw = step1.width.coerceAtLeast(2)
    val rh = step1.height.coerceAtLeast(2)
    val rad = Math.toRadians(abs(angle).toDouble())
    val aspectMax = max(rw.toFloat() / rh.toFloat(), rh.toFloat() / rw.toFloat())
    val zoom = (cos(rad) + sin(rad) * aspectMax).toFloat().coerceIn(1f, 2.4f)

    val out = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val m2 = Matrix().apply {
        postTranslate(-rw * 0.5f, -rh * 0.5f)
        postRotate(angle)
        postScale(zoom, zoom)
        postTranslate(rw * 0.5f, rh * 0.5f)
    }
    canvas.drawBitmap(step1, m2, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    if (step1 !== source) step1.recycle()
    return out
}

/**
 * Applies full non-destructive crop + rotation + flip + horizon straighten to [source].
 */
internal fun applyStudioCropToBitmap(source: Bitmap, crop: StudioCropConfig): Bitmap {
    if (!crop.isModified) return source
    val base = applyBaseRotationAndStraighten(source, crop)
    val bw = base.width.coerceAtLeast(2)
    val bh = base.height.coerceAtLeast(2)

    val lNorm = crop.cropLeft.coerceIn(0f, 0.90f)
    val tNorm = crop.cropTop.coerceIn(0f, 0.90f)
    val rNorm = crop.cropRight.coerceIn(lNorm + 0.10f, 1f)
    val bNorm = crop.cropBottom.coerceIn(tNorm + 0.10f, 1f)

    val x = (lNorm * bw).roundToInt().coerceIn(0, bw - 2)
    val y = (tNorm * bh).roundToInt().coerceIn(0, bh - 2)
    val cw = ((rNorm - lNorm) * bw).roundToInt().coerceIn(2, bw - x)
    val ch = ((bNorm - tNorm) * bh).roundToInt().coerceIn(2, bh - y)

    if (x == 0 && y == 0 && cw == bw && ch == bh) {
        return base
    }
    val cropped = Bitmap.createBitmap(base, x, y, cw, ch)
    if (base !== source && base !== cropped) base.recycle()
    return cropped
}

@Composable
internal fun StudioCropDialog(
    rawSourceBitmap: Bitmap,
    initialCrop: StudioCropConfig,
    onDismiss: () -> Unit,
    onApply: (StudioCropConfig) -> Unit
) {
    var draft by remember(initialCrop) { mutableStateOf(initialCrop) }
    var transformedPreview by remember { mutableStateOf<Bitmap?>(null) }
    var boxW by remember { mutableFloatStateOf(1f) }
    var boxH by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(rawSourceBitmap, draft.rotationQuarterTurns, draft.flipHorizontal, draft.straightenDegrees) {
        val rendered = withContext(Dispatchers.Default) {
            val maxPrev = 960
            val s = (maxPrev.toFloat() / max(rawSourceBitmap.width, rawSourceBitmap.height).coerceAtLeast(1)).coerceAtMost(1f)
            val small = if (s < 0.99f) {
                Bitmap.createScaledBitmap(
                    rawSourceBitmap,
                    (rawSourceBitmap.width * s).roundToInt().coerceAtLeast(32),
                    (rawSourceBitmap.height * s).roundToInt().coerceAtLeast(32),
                    true
                )
            } else {
                rawSourceBitmap
            }
            val out = applyBaseRotationAndStraighten(small, draft)
            if (small !== rawSourceBitmap && small !== out) small.recycle()
            out
        }
        transformedPreview = rendered
    }

    fun applyAspectPreset(preset: CropAspectPreset) {
        val bmp = transformedPreview ?: rawSourceBitmap
        val rect = when (preset) {
            CropAspectPreset.ORIGINAL -> RectF(0f, 0f, 1f, 1f)
            CropAspectPreset.FREE -> RectF(draft.cropLeft, draft.cropTop, draft.cropRight, draft.cropBottom)
            else -> computeCenteredAspectCrop(bmp.width, bmp.height, preset.ratioWh ?: 1f)
        }
        draft = draft.copy(
            aspectPreset = preset,
            cropLeft = rect.left,
            cropTop = rect.top,
            cropRight = rect.right,
            cropBottom = rect.bottom
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(20.dp))
                .background(IrPalette.SurfaceElevated)
                .border(1.dp, IrPalette.BorderBright, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.crop_dialog_title),
                    color = IrPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "✕",
                    color = IrPalette.TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Interactive Crop Canvas
            val dispBmp = transformedPreview ?: rawSourceBitmap
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF05070B))
                    .border(0.9.dp, IrPalette.BorderSubtle, RoundedCornerShape(14.dp))
                    .pointerInput(dispBmp.width, dispBmp.height, draft.aspectPreset) {
                        var activeDragMode = 0 // 0=pan, 1=TL, 2=TR, 3=BL, 4=BR
                        detectDragGestures(
                            onDragStart = { startPos ->
                                val vw = size.width.toFloat().coerceAtLeast(1f)
                                val vh = size.height.toFloat().coerceAtLeast(1f)
                                boxW = vw
                                boxH = vh
                                val bw = dispBmp.width.toFloat().coerceAtLeast(1f)
                                val bh = dispBmp.height.toFloat().coerceAtLeast(1f)
                                val scale = min(vw / bw, vh / bh)
                                val dw = bw * scale
                                val dh = bh * scale
                                val ox = (vw - dw) * 0.5f
                                val oy = (vh - dh) * 0.5f

                                val cl = ox + draft.cropLeft * dw
                                val ct = oy + draft.cropTop * dh
                                val cr = ox + draft.cropRight * dw
                                val cb = oy + draft.cropBottom * dh
                                val hitR = 36.dp.toPx()

                                activeDragMode = when {
                                    hypot(startPos.x - cl, startPos.y - ct) <= hitR -> 1
                                    hypot(startPos.x - cr, startPos.y - ct) <= hitR -> 2
                                    hypot(startPos.x - cl, startPos.y - cb) <= hitR -> 3
                                    hypot(startPos.x - cr, startPos.y - cb) <= hitR -> 4
                                    else -> 0
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val vw = size.width.toFloat().coerceAtLeast(1f)
                                val vh = size.height.toFloat().coerceAtLeast(1f)
                                val bw = dispBmp.width.toFloat().coerceAtLeast(1f)
                                val bh = dispBmp.height.toFloat().coerceAtLeast(1f)
                                val scale = min(vw / bw, vh / bh)
                                val dw = (bw * scale).coerceAtLeast(1f)
                                val dh = (bh * scale).coerceAtLeast(1f)

                                val dx = dragAmount.x / dw
                                val dy = dragAmount.y / dh
                                val minSpan = 0.16f
                                val lockedRatio = draft.aspectPreset.ratioWh

                                if (activeDragMode == 0) {
                                    val wSpan = draft.cropRight - draft.cropLeft
                                    val hSpan = draft.cropBottom - draft.cropTop
                                    val nl = (draft.cropLeft + dx).coerceIn(0f, 1f - wSpan)
                                    val nt = (draft.cropTop + dy).coerceIn(0f, 1f - hSpan)
                                    draft = draft.copy(
                                        cropLeft = nl,
                                        cropTop = nt,
                                        cropRight = nl + wSpan,
                                        cropBottom = nt + hSpan
                                    )
                                } else if (lockedRatio == null) {
                                    val nextPreset = if (draft.aspectPreset == CropAspectPreset.ORIGINAL) CropAspectPreset.FREE else draft.aspectPreset
                                    when (activeDragMode) {
                                        1 -> draft = draft.copy(
                                            aspectPreset = nextPreset,
                                            cropLeft = (draft.cropLeft + dx).coerceIn(0f, draft.cropRight - minSpan),
                                            cropTop = (draft.cropTop + dy).coerceIn(0f, draft.cropBottom - minSpan)
                                        )
                                        2 -> draft = draft.copy(
                                            aspectPreset = nextPreset,
                                            cropRight = (draft.cropRight + dx).coerceIn(draft.cropLeft + minSpan, 1f),
                                            cropTop = (draft.cropTop + dy).coerceIn(0f, draft.cropBottom - minSpan)
                                        )
                                        3 -> draft = draft.copy(
                                            aspectPreset = nextPreset,
                                            cropLeft = (draft.cropLeft + dx).coerceIn(0f, draft.cropRight - minSpan),
                                            cropBottom = (draft.cropBottom + dy).coerceIn(draft.cropTop + minSpan, 1f)
                                        )
                                        4 -> draft = draft.copy(
                                            aspectPreset = nextPreset,
                                            cropRight = (draft.cropRight + dx).coerceIn(draft.cropLeft + minSpan, 1f),
                                            cropBottom = (draft.cropBottom + dy).coerceIn(draft.cropTop + minSpan, 1f)
                                        )
                                    }
                                } else {
                                    // Aspect-locked corner resize
                                    val imgRatio = bw / bh
                                    val normWh = lockedRatio / imgRatio // desired (wSpan / hSpan)
                                    val signX = if (activeDragMode == 2 || activeDragMode == 4) 1f else -1f
                                    val curW = draft.cropRight - draft.cropLeft
                                    val maxAllowedW = min(1f, normWh)
                                    val nextW = (curW + dx * signX).coerceIn(minSpan, maxAllowedW)
                                    val nextH = (nextW / normWh).coerceIn(minSpan * 0.5f, 1f)
                                    val actualW = (nextH * normWh).coerceAtMost(1f)
                                    val cx = (draft.cropLeft + draft.cropRight) * 0.5f
                                    val cy = (draft.cropTop + draft.cropBottom) * 0.5f
                                    val nl = (cx - actualW * 0.5f).coerceIn(0f, 1f - actualW)
                                    val nt = (cy - nextH * 0.5f).coerceIn(0f, 1f - nextH)
                                    draft = draft.copy(
                                        cropLeft = nl,
                                        cropTop = nt,
                                        cropRight = nl + actualW,
                                        cropBottom = nt + nextH
                                    )
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (!dispBmp.isRecycled) {
                    Image(
                        bitmap = dispBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val vw = size.width.coerceAtLeast(1f)
                    val vh = size.height.coerceAtLeast(1f)
                    val bw = dispBmp.width.toFloat().coerceAtLeast(1f)
                    val bh = dispBmp.height.toFloat().coerceAtLeast(1f)
                    val scale = min(vw / bw, vh / bh)
                    val dw = bw * scale
                    val dh = bh * scale
                    val ox = (vw - dw) * 0.5f
                    val oy = (vh - dh) * 0.5f

                    val cl = ox + draft.cropLeft * dw
                    val ct = oy + draft.cropTop * dh
                    val cr = ox + draft.cropRight * dw
                    val cb = oy + draft.cropBottom * dh

                    // Dark scrim outside crop box
                    val scrim = Color.Black.copy(alpha = 0.58f)
                    drawRect(scrim, topLeft = Offset(ox, oy), size = Size(dw, (ct - oy).coerceAtLeast(0f)))
                    drawRect(scrim, topLeft = Offset(ox, cb), size = Size(dw, (oy + dh - cb).coerceAtLeast(0f)))
                    drawRect(scrim, topLeft = Offset(ox, ct), size = Size((cl - ox).coerceAtLeast(0f), (cb - ct).coerceAtLeast(0f)))
                    drawRect(scrim, topLeft = Offset(cr, ct), size = Size((ox + dw - cr).coerceAtLeast(0f), (cb - ct).coerceAtLeast(0f)))

                    // Rule of thirds inside crop box
                    val cw = (cr - cl).coerceAtLeast(1f)
                    val ch = (cb - ct).coerceAtLeast(1f)
                    val gridColor = Color.White.copy(alpha = 0.32f)
                    for (k in 1..2) {
                        val gx = cl + cw * (k / 3f)
                        val gy = ct + ch * (k / 3f)
                        drawLine(gridColor, Offset(gx, ct), Offset(gx, cb), strokeWidth = 1.dp.toPx())
                        drawLine(gridColor, Offset(cl, gy), Offset(cr, gy), strokeWidth = 1.dp.toPx())
                    }

                    // Crisp amber border + corner handles
                    drawRect(
                        color = IrPalette.IrAmber,
                        topLeft = Offset(cl, ct),
                        size = Size(cw, ch),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    val handleLen = 14.dp.toPx()
                    val hw = 3.2.dp.toPx()
                    // TL
                    drawLine(IrPalette.IrAmber, Offset(cl, ct), Offset(cl + handleLen, ct), hw)
                    drawLine(IrPalette.IrAmber, Offset(cl, ct), Offset(cl, ct + handleLen), hw)
                    // TR
                    drawLine(IrPalette.IrAmber, Offset(cr - handleLen, ct), Offset(cr, ct), hw)
                    drawLine(IrPalette.IrAmber, Offset(cr, ct), Offset(cr, ct + handleLen), hw)
                    // BL
                    drawLine(IrPalette.IrAmber, Offset(cl, cb), Offset(cl + handleLen, cb), hw)
                    drawLine(IrPalette.IrAmber, Offset(cl, cb - handleLen), Offset(cl, cb), hw)
                    // BR
                    drawLine(IrPalette.IrAmber, Offset(cr - handleLen, cb), Offset(cr, cb), hw)
                    drawLine(IrPalette.IrAmber, Offset(cr, cb - handleLen), Offset(cr, cb), hw)
                }
            }

            // Aspect Ratio Selector Row
            val ratioOptions = listOf(
                CropAspectPreset.ORIGINAL to stringResource(R.string.crop_ratio_original),
                CropAspectPreset.FREE to stringResource(R.string.crop_ratio_free),
                CropAspectPreset.SQUARE_1_1 to "1:1",
                CropAspectPreset.PORTRAIT_4_5 to "4:5",
                CropAspectPreset.STORY_9_16 to "9:16",
                CropAspectPreset.LANDSCAPE_16_9 to "16:9",
                CropAspectPreset.CLASSIC_3_4 to "3:4"
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(ratioOptions, key = { it.first.name }) { (preset, label) ->
                    val selected = draft.aspectPreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) IrPalette.IrAmber else Color.White.copy(alpha = 0.07f))
                            .border(
                                0.9.dp,
                                if (selected) IrPalette.IrAmber else IrPalette.BorderSubtle,
                                RoundedCornerShape(50)
                            )
                            .clickable { applyAspectPreset(preset) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.Black else IrPalette.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 90° Rotate + Mirror Flip Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionPillButton(
                    label = stringResource(R.string.crop_rotate_90),
                    selected = (draft.rotationQuarterTurns % 4) != 0,
                    accentColor = IrPalette.IrCyan,
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val nextTurns = (draft.rotationQuarterTurns + 1) % 4
                        draft = draft.copy(
                            rotationQuarterTurns = nextTurns,
                            cropLeft = 0f,
                            cropTop = 0f,
                            cropRight = 1f,
                            cropBottom = 1f,
                            aspectPreset = CropAspectPreset.ORIGINAL
                        )
                    }
                )
                ActionPillButton(
                    label = stringResource(R.string.crop_flip_horizontal),
                    selected = draft.flipHorizontal,
                    accentColor = IrPalette.IrTeal,
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        draft = draft.copy(flipHorizontal = !draft.flipHorizontal)
                    }
                )
            }

            // Straighten / Horizon Slider (-25°..+25°)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.crop_straighten_label),
                        color = IrPalette.TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.getDefault(), "%+.1f°", draft.straightenDegrees),
                            color = if (abs(draft.straightenDegrees) > 0.1f) IrPalette.IrAmber else IrPalette.TextPrimary,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        if (abs(draft.straightenDegrees) > 0.1f) {
                            Text(
                                text = "↺",
                                color = IrPalette.IrAmber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable {
                                    draft = draft.copy(straightenDegrees = 0f)
                                }
                            )
                        }
                    }
                }
                Slider(
                    value = draft.straightenDegrees,
                    onValueChange = { v ->
                        val snapped = if (abs(v) < 0.45f) 0f else v
                        draft = draft.copy(straightenDegrees = snapped.coerceIn(-25f, 25f))
                    },
                    valueRange = -25f..25f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = IrPalette.IrAmber,
                        activeTrackColor = IrPalette.IrAmber,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    )
                )
            }

            // Reset / Apply Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { draft = StudioCropConfig() },
                    enabled = draft.isModified,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, IrPalette.BorderBright),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(42.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dialog_confirm),
                        color = IrPalette.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { onApply(draft) },
                    colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrAmber),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(42.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.crop_apply_btn),
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Batch-exports multiple gallery photos with the exact active Studio look, LUT, film FX,
 * aspect ratio / rotation, card frame, and retro date stamp.
 */
internal suspend fun runStudioBatchExport(
    context: Context,
    uris: List<Uri>,
    config: PhotoEditConfig,
    cropConfig: StudioCropConfig,
    activeLut: CubeLutData?,
    lutIntensity: Float,
    exportStyle: ExportLayoutStyle,
    activePresetName: String?,
    onProgress: (completed: Int, total: Int) -> Unit
): Int = withContext(Dispatchers.IO) {
    var successCount = 0
    val total = uris.size
    val recipeComment = encodePresetShareCode(
        CameraPreset(
            name = activePresetName ?: "SpectraS",
            kelvin = config.kelvin,
            tint = config.tint,
            contrast = config.contrast,
            saturation = config.saturation,
            channelSwap = config.channelSwap,
            colorBands = config.colorBands,
            lookGrade = config.lookGrade,
            targetedColor = config.targetedColor
        )
    )

    uris.forEachIndexed { index, uri ->
        onProgress(index, total)
        var rawBmp: Bitmap? = null
        var croppedBmp: Bitmap? = null
        var gradedBmp: Bitmap? = null
        var styledBmp: Bitmap? = null
        try {
            rawBmp = decodeUprightBitmapFromUri(context, uri, maxEdge = 3200)
            if (rawBmp != null) {
                val perPhotoCrop = if (cropConfig.aspectPreset.ratioWh != null) {
                    val base = applyBaseRotationAndStraighten(rawBmp, cropConfig)
                    val centered = computeCenteredAspectCrop(base.width, base.height, cropConfig.aspectPreset.ratioWh)
                    if (base !== rawBmp) base.recycle()
                    cropConfig.copy(
                        cropLeft = centered.left,
                        cropTop = centered.top,
                        cropRight = centered.right,
                        cropBottom = centered.bottom
                    )
                } else {
                    cropConfig
                }
                croppedBmp = applyStudioCropToBitmap(rawBmp, perPhotoCrop)
                gradedBmp = applyFullPhotoEditToBitmap(
                    source = croppedBmp,
                    config = config,
                    activeLut = activeLut,
                    lutIntensity = lutIntensity
                )
                val finalBmp = if (exportStyle != ExportLayoutStyle.ORIGINAL) {
                    val caption = "${gradedBmp.width}×${gradedBmp.height}"
                    styledBmp = buildExportStyleBitmap(
                        context = context,
                        original = croppedBmp,
                        graded = gradedBmp,
                        style = exportStyle,
                        config = config,
                        activePresetName = activePresetName,
                        metaCaption = caption
                    )
                    styledBmp
                } else {
                    gradedBmp
                }
                val savedOk = saveOutputToGallery(
                    context = context,
                    rawBytes = null,
                    processedBitmap = finalBmp,
                    exifOrientation = ExifInterface.ORIENTATION_NORMAL,
                    presetRecipeComment = recipeComment
                ) {}
                if (savedOk) successCount++
            }
        } catch (t: Throwable) {
            Log.e("StudioBatchExport", "Batch item failed: $uri", t)
        } finally {
            if (styledBmp != null && styledBmp !== gradedBmp && styledBmp !== croppedBmp && styledBmp !== rawBmp) {
                styledBmp.recycle()
            }
            if (gradedBmp != null && gradedBmp !== croppedBmp && gradedBmp !== rawBmp) {
                gradedBmp.recycle()
            }
            if (croppedBmp != null && croppedBmp !== rawBmp) {
                croppedBmp.recycle()
            }
            rawBmp?.recycle()
        }
    }
    onProgress(total, total)
    successCount
}

@Composable
internal fun BatchExportProgressDialog(
    completed: Int,
    total: Int
) {
    Dialog(onDismissRequest = {}) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(IrPalette.SurfaceElevated)
                .border(1.dp, IrPalette.IrAmber.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.batch_exporting_title),
                    color = IrPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "$completed / $total",
                    color = IrPalette.IrAmber,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            val frac = if (total > 0) (completed.toFloat() / total.toFloat()).coerceIn(0.03f, 1f) else 0.05f
            LinearProgressIndicator(
                progress = { frac },
                color = IrPalette.IrAmber,
                trackColor = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}
