@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.graphics.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
internal fun StudioExportStyleDialog(
    sourcePreviewBitmap: Bitmap?,
    editConfig: PhotoEditConfig,
    activePresetName: String?,
    activeLut: CubeLutData?,
    lutIntensity: Float,
    liveHistogram: ProHistogramData,
    exportStyle: ExportLayoutStyle,
    exportDialogIsVideo: Boolean,
    selectedReelStyle: StudioReelStyle,
    isExportingReel: Boolean,
    reelExportProgress: Float,
    isSavingPhoto: Boolean,
    onDismiss: () -> Unit,
    onExportDialogIsVideoChange: (Boolean) -> Unit,
    onExportStyleChange: (ExportLayoutStyle) -> Unit,
    onSelectedReelStyleChange: (StudioReelStyle) -> Unit,
    onExportPhoto: (Boolean, ExportLayoutStyle?) -> Unit,
    onExportReelVideo: (Boolean, StudioReelStyle) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    var previewCardBmp by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(exportStyle, exportDialogIsVideo, selectedReelStyle, editConfig, sourcePreviewBitmap, activePresetName, activeLut, lutIntensity) {
        val baseSrc = sourcePreviewBitmap ?: return@LaunchedEffect
        val previewLayoutStyle = if (exportDialogIsVideo) {
            when (selectedReelStyle) {
                StudioReelStyle.WIPE_REVEAL -> ExportLayoutStyle.BEFORE_AFTER
                StudioReelStyle.COLOR_CYCLE -> ExportLayoutStyle.FILM_FRAME
                StudioReelStyle.COLOR_POP_REVEAL -> ExportLayoutStyle.BEFORE_AFTER
            }
        } else {
            exportStyle
        }
        val rendered = withContext(Dispatchers.Default) {
            var scaledOrig: Bitmap? = null
            var gradedPrev: Bitmap? = null
            try {
                val maxPrev = 520
                val scale = (maxPrev.toFloat() / maxOf(baseSrc.width, baseSrc.height).coerceAtLeast(1)).coerceAtMost(1f)
                val pw = (baseSrc.width * scale).roundToInt().coerceAtLeast(64)
                val ph = (baseSrc.height * scale).roundToInt().coerceAtLeast(64)
                scaledOrig = Bitmap.createScaledBitmap(baseSrc, pw, ph, true)
                val previewConfig = if (exportDialogIsVideo && selectedReelStyle == StudioReelStyle.COLOR_POP_REVEAL && editConfig.targetedColor.isActive) {
                    editConfig.copy(targetedColor = editConfig.targetedColor.copy(colorPop = true))
                } else {
                    editConfig
                }
                gradedPrev = applyFullPhotoEditToBitmap(
                    source = scaledOrig,
                    config = previewConfig,
                    activeLut = activeLut,
                    lutIntensity = lutIntensity,
                    bakeDateStamp = true
                )
                val caption = "${baseSrc.width}×${baseSrc.height}  ·  λ ${liveHistogram.peakWavelengthNm}nm"
                val out = buildExportStyleBitmap(
                    context = context,
                    original = scaledOrig,
                    graded = gradedPrev,
                    style = previewLayoutStyle,
                    config = previewConfig,
                    activePresetName = activePresetName,
                    metaCaption = caption
                )
                if (out === gradedPrev) out.copy(Bitmap.Config.ARGB_8888, false) else out
            } catch (_: Throwable) {
                null
            } finally {
                if (gradedPrev != null && gradedPrev !== scaledOrig) gradedPrev.recycle()
                scaledOrig?.recycle()
            }
        }
        previewCardBmp = rendered
    }

    LiquidGlassDialog(
        onDismissRequest = { if (!isExportingReel) onDismiss() },
        maxWidth = 420.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.export_style_title),
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (!isExportingReel) {
                    val strCloseExportCd = stringResource(R.string.cd_close)
                    LiquidGlassIconButton(
                        onClick = onDismiss,
                        size = 32.dp,
                        contentDescription = strCloseExportCd
                    ) {
                        LrCloseXIcon(tint = LiquidGlassTokens.TextSecondary, modifier = Modifier.size(14.dp))
                    }
                }
            }

            // Üst Sekme: Fotoğraf Kartı | Reels Videosu (MP4)
            SegmentedChoiceRow(
                options = listOf(
                    false to stringResource(R.string.export_tab_photo_card),
                    true to stringResource(R.string.export_tab_reel_mp4)
                ),
                selected = exportDialogIsVideo,
                enabled = !isExportingReel && !isSavingPhoto,
                onSelect = onExportDialogIsVideoChange
            )

            // Canlı kart önizlemesi
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .liquidGlassWell(cornerRadius = 16.dp)
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewCardBmp
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.export_style_title),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(
                        color = LiquidGlassTokens.AccentCrystal,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (exportDialogIsVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = true,
                                accentColor = LiquidGlassTokens.DestructiveRuby,
                                tintAlpha = 0.72f
                            )
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "1080p · 30fps MP4",
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!exportDialogIsVideo) {
                // 4 Fotoğraf Kartı Stili (2×2 ızgara) + 5. Tam Genişlik QR Tarif Kartı
                val styleItems = listOf(
                    Triple(ExportLayoutStyle.ORIGINAL, R.string.export_style_clean, R.string.export_style_clean_desc),
                    Triple(ExportLayoutStyle.FILM_FRAME, R.string.export_style_film, R.string.export_style_film_desc),
                    Triple(ExportLayoutStyle.BEFORE_AFTER, R.string.export_style_split, R.string.export_style_split_desc),
                    Triple(ExportLayoutStyle.SIDE_BY_SIDE, R.string.export_style_collage, R.string.export_style_collage_desc)
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    styleItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            pair.forEach { (style, titleRes, descRes) ->
                                val selected = exportStyle == style
                                val styleInteraction = rememberLiquidInteractionSource()
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidGlassButton(
                                            cornerRadius = 14.dp,
                                            selected = selected,
                                            accentColor = LiquidGlassTokens.AccentCrystal,
                                            tintAlpha = if (selected) 0.54f else 0.16f,
                                            interactionSource = styleInteraction
                                        )
                                        .clickable(
                                            interactionSource = styleInteraction,
                                            indication = null
                                        ) {
                                            onExportStyleChange(style)
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        .padding(horizontal = 11.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(titleRes),
                                        color = if (selected) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(descRes),
                                        color = LiquidGlassTokens.TextSecondary,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val qrSelected = exportStyle == ExportLayoutStyle.QR_RECIPE_CARD
                    val qrInteraction = rememberLiquidInteractionSource()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassButton(
                                cornerRadius = 14.dp,
                                selected = qrSelected,
                                accentColor = LiquidGlassTokens.AccentCrystal,
                                tintAlpha = if (qrSelected) 0.54f else 0.16f,
                                interactionSource = qrInteraction
                            )
                            .clickable(
                                interactionSource = qrInteraction,
                                indication = null
                            ) {
                                onExportStyleChange(ExportLayoutStyle.QR_RECIPE_CARD)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.export_style_qr),
                                color = if (qrSelected) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.export_style_qr_desc),
                                color = LiquidGlassTokens.TextSecondary,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "QR",
                            color = if (qrSelected) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.AccentCrystal,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (qrSelected) LiquidGlassTokens.AccentCrystal.copy(alpha = 0.45f)
                                    else LiquidGlassTokens.AccentCrystalSoft
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Fotoğraf Kartı Alt Aksiyonları
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassPillButton(
                        onClick = {
                            onDismiss()
                            onExportPhoto(false, exportStyle)
                        },
                        enabled = !isSavingPhoto,
                        style = LiquidButtonStyle.NEUTRAL,
                        minHeight = 42.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        SaveIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.editor_save),
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    LiquidGlassPillButton(
                        onClick = {
                            onDismiss()
                            onExportPhoto(true, exportStyle)
                        },
                        enabled = !isSavingPhoto,
                        style = LiquidButtonStyle.SELECTED,
                        minHeight = 42.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.25f)
                    ) {
                        ShareIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.export_style_save_share),
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                // 3 Reels Dönüşüm Videosu Stili (MP4)
                val reelItems = listOf(
                    Triple(StudioReelStyle.WIPE_REVEAL, R.string.reel_style_wipe, R.string.reel_style_wipe_desc),
                    Triple(StudioReelStyle.COLOR_CYCLE, R.string.reel_style_cycle, R.string.reel_style_cycle_desc),
                    Triple(StudioReelStyle.COLOR_POP_REVEAL, R.string.reel_style_pop, R.string.reel_style_pop_desc)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    reelItems.forEach { (rStyle, titleRes, descRes) ->
                        val selected = selectedReelStyle == rStyle
                        val reelInteraction = rememberLiquidInteractionSource()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassButton(
                                    cornerRadius = 14.dp,
                                    selected = selected,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    tintAlpha = if (selected) 0.54f else 0.16f,
                                    interactionSource = reelInteraction
                                )
                                .clickable(
                                    enabled = !isExportingReel,
                                    interactionSource = reelInteraction,
                                    indication = null
                                ) {
                                    onSelectedReelStyleChange(rStyle)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(titleRes),
                                    color = if (selected) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(descRes),
                                    color = LiquidGlassTokens.TextSecondary,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Canvas(
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(16.dp)
                            ) {
                                val r = size.minDimension * 0.45f
                                if (selected) {
                                    drawCircle(
                                        color = LiquidGlassTokens.AccentCrystal,
                                        radius = r,
                                        style = Stroke(width = 1.6.dp.toPx())
                                    )
                                    drawCircle(
                                        color = LiquidGlassTokens.AccentCrystal,
                                        radius = r * 0.52f
                                    )
                                } else {
                                    drawCircle(
                                        color = LiquidGlassTokens.TextMuted,
                                        radius = r,
                                        style = Stroke(width = 1.3.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                if (isExportingReel) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.reel_exporting_label),
                                color = LiquidGlassTokens.AccentCrystal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(reelExportProgress * 100f).roundToInt()}%",
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LiquidGlassProgressBar(
                            progress = reelExportProgress.coerceIn(0f, 1f)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassPillButton(
                            onClick = { onExportReelVideo(false, selectedReelStyle) },
                            enabled = !isSavingPhoto && !isExportingReel,
                            style = LiquidButtonStyle.NEUTRAL,
                            minHeight = 42.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.reel_save_mp4),
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LiquidGlassPillButton(
                            onClick = { onExportReelVideo(true, selectedReelStyle) },
                            enabled = !isSavingPhoto && !isExportingReel,
                            style = LiquidButtonStyle.SELECTED,
                            minHeight = 42.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.25f)
                        ) {
                            ShareIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(14.dp))
                            Text(
                                text = stringResource(R.string.reel_share_mp4),
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioUnsavedExitDialog(
    isSavingPhoto: Boolean,
    isExportingVideo: Boolean,
    isBatchExporting: Boolean,
    onDismiss: () -> Unit,
    onSaveAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit
) {
    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        maxWidth = 400.dp,
        title = {
            Text(
                text = stringResource(R.string.dialog_unsaved_exit_title),
                color = LiquidGlassTokens.TextPrimary,
                fontSize = 17.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    ) {
        Text(
            text = stringResource(R.string.dialog_unsaved_exit_message),
            color = LiquidGlassTokens.TextSecondary,
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        )
        Spacer(modifier = Modifier.height(18.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassPillButton(
                onClick = onSaveAndExit,
                enabled = !isSavingPhoto && !isExportingVideo && !isBatchExporting,
                style = LiquidButtonStyle.SELECTED,
                minHeight = 44.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.action_save_exit),
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassPillButton(
                    onClick = onDismiss,
                    style = LiquidButtonStyle.SUBTLE,
                    minHeight = 40.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.action_stay),
                        color = LiquidGlassTokens.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LiquidGlassPillButton(
                    onClick = onDiscardAndExit,
                    style = LiquidButtonStyle.DESTRUCTIVE,
                    minHeight = 40.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.action_discard_exit),
                        color = Color(0xFFFFD8DB),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
