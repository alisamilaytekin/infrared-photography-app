@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.core.graphics.get
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun computeStudioPinchTransform(
    oldZoom: Float,
    oldPan: Offset,
    centroid: Offset,
    panDelta: Offset,
    zoomFactor: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    minZoom: Float = 1f,
    maxZoom: Float = 5f
): Pair<Float, Offset> {
    val safeOldZoom = oldZoom.coerceIn(minZoom, maxZoom)
    val nextZoom = (safeOldZoom * zoomFactor).coerceIn(minZoom, maxZoom)
    if (nextZoom <= 1.01f) {
        return 1f to Offset.Zero
    }
    val scaleRatio = nextZoom / safeOldZoom
    val cRelX = centroid.x - viewportWidth * 0.5f
    val cRelY = centroid.y - viewportHeight * 0.5f
    val maxPanX = (viewportWidth * (nextZoom - 1f) * 0.5f).coerceAtLeast(0f)
    val maxPanY = (viewportHeight * (nextZoom - 1f) * 0.5f).coerceAtLeast(0f)
    val nextX = (cRelX - (cRelX - oldPan.x) * scaleRatio + panDelta.x).coerceIn(-maxPanX, maxPanX)
    val nextY = (cRelY - (cRelY - oldPan.y) * scaleRatio + panDelta.y).coerceIn(-maxPanY, maxPanY)
    return nextZoom to Offset(nextX, nextY)
}

@Composable
internal fun StudioTopActionBar(
    hasMedia: Boolean,
    isVideoMedia: Boolean,
    isComparingOriginal: Boolean,
    isSavingPhoto: Boolean,
    isExportingVideo: Boolean,
    isBatchExporting: Boolean,
    topCanUndo: Boolean,
    topCanRedo: Boolean,
    canResetStudio: Boolean,
    splitWipeActive: Boolean,
    exportStyle: ExportLayoutStyle,
    editConfig: PhotoEditConfig,
    showStudioHistogram: Boolean,
    showMoreMenu: Boolean,
    strBadgeSwap: String,
    onShowMoreMenuChange: (Boolean) -> Unit,
    onExitClick: () -> Unit,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    onComparingOriginalChange: (Boolean) -> Unit,
    onExportClick: (Boolean) -> Unit,
    onOpenPhotoClick: () -> Unit,
    onOpenVideoClick: () -> Unit,
    onSplitWipeToggle: () -> Unit,
    onOpenExportStyleDialog: (Boolean) -> Unit,
    onOpenBatchClick: () -> Unit,
    onToggleChannelSwap: () -> Unit,
    onToggleHistogram: () -> Unit,
    onOpenGalleryClick: () -> Unit,
    onResetAll: () -> Unit
) {
    val curOnComparingOriginalChange by rememberUpdatedState(onComparingOriginalChange)
    val strBackCd = stringResource(R.string.cd_back)
    val strTopUndoCd = stringResource(R.string.cd_undo)
    val strTopRedoCd = stringResource(R.string.cd_redo)
    val strCompareCd = stringResource(R.string.cd_compare_original)
    val strShareCd = stringResource(R.string.editor_share_chooser)
    val strSaveExportCd = stringResource(R.string.cd_save_export)
    val strMoreOptionsCd = stringResource(R.string.cd_more_options)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Sol: Kameraya geri dön (←)
        LiquidGlassIconButton(
            onClick = onExitClick,
            size = 38.dp,
            contentDescription = strBackCd
        ) {
            LrBackIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(19.dp))
        }

        // Sağ: Liquid Glass aksiyon kapsülleri (Geri Al · İleri Al · [Sıfırla] · Karşılaştır · Paylaş · Kaydet · ⋮)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (hasMedia) {
                LiquidGlassIconButton(
                    onClick = {
                        onUndoClick()
                    },
                    size = 36.dp,
                    enabled = topCanUndo,
                    contentDescription = strTopUndoCd
                ) {
                    LrUndoIcon(
                        tint = if (topCanUndo) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                LiquidGlassIconButton(
                    onClick = {
                        onRedoClick()
                    },
                    size = 36.dp,
                    enabled = topCanRedo,
                    contentDescription = strTopRedoCd
                ) {
                    LrRedoIcon(
                        tint = if (topCanRedo) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (canResetStudio) {
                    LiquidGlassIconButton(
                        onClick = onResetAll,
                        size = 36.dp,
                        contentDescription = stringResource(R.string.action_reset)
                    ) {
                        ResetIcon(
                            tint = Color(0xFFFF7A80),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                // Basılı tutarak Önce/Sonra karşılaştırma
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .liquidGlassButton(
                            cornerRadius = 50.dp,
                            selected = isComparingOriginal,
                            accentColor = LiquidGlassTokens.AccentCrystal,
                            tintAlpha = if (isComparingOriginal) 0.65f else 0.16f,
                            shape = CircleShape
                        )
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = strCompareCd
                            onClick(label = strCompareCd) {
                                onComparingOriginalChange(!isComparingOriginal)
                                true
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    curOnComparingOriginalChange(true)
                                    tryAwaitRelease()
                                    curOnComparingOriginalChange(false)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CompareEyeIcon(
                        tint = if (isComparingOriginal) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                // Paylaş
                LiquidGlassIconButton(
                    onClick = {
                        onExportClick(true)
                    },
                    size = 36.dp,
                    enabled = !isSavingPhoto && !isExportingVideo && !isBatchExporting,
                    contentDescription = strShareCd
                ) {
                    ShareIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(17.dp))
                }
                // Kaydet (Lightroom indirme ikonu)
                LiquidGlassIconButton(
                    onClick = {
                        onExportClick(false)
                    },
                    size = 36.dp,
                    enabled = !isSavingPhoto && !isExportingVideo && !isBatchExporting,
                    selected = isSavingPhoto || isExportingVideo,
                    contentDescription = strSaveExportCd
                ) {
                    if (isSavingPhoto || isExportingVideo) {
                        CircularProgressIndicator(
                            color = LiquidGlassTokens.AccentCrystal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        LrDownloadSaveIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // ⋮ Daha Fazla menüsü (Fotoğraf/Video Aç · Böl · Çerçeve · Reels · Toplu · R↔B · Histogram · Galeri · Sıfırla)
            Box {
                LiquidGlassIconButton(
                    onClick = { onShowMoreMenuChange(true) },
                    size = 36.dp,
                    selected = showMoreMenu,
                    contentDescription = strMoreOptionsCd
                ) {
                    LrMoreVertIcon(
                        tint = if (showMoreMenu) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                LiquidGlassDropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { onShowMoreMenuChange(false) },
                    yOffsetDp = 42.dp
                ) {
                    if (hasMedia) {
                        // Apple iOS 26 Hibrit Popover Üst Satırı: Anlık aç/kapa 3'lü cam karo (Böl · R↔B · Histogram)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassQuickTile(
                                label = stringResource(R.string.split_wipe_btn),
                                active = splitWipeActive,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onSplitWipeToggle()
                                }
                            ) { tint ->
                                LiquidGlassSplitHandleIcon(
                                    color = tint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            LiquidGlassQuickTile(
                                label = strBadgeSwap,
                                active = editConfig.channelSwap,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onToggleChannelSwap()
                                }
                            ) { tint ->
                                Text(
                                    text = "R↔B",
                                    color = tint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            LiquidGlassQuickTile(
                                label = stringResource(R.string.lr_menu_histogram),
                                active = showStudioHistogram,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onToggleHistogram()
                                }
                            ) { tint ->
                                Canvas(modifier = Modifier.size(15.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    val barW = w / 5f
                                    val heights = floatArrayOf(0.45f, 0.85f, 0.65f, 1.0f)
                                    heights.forEachIndexed { idx, frac ->
                                        val x = idx * (barW * 1.25f)
                                        val bh = h * frac
                                        drawRoundRect(
                                            color = tint,
                                            topLeft = Offset(x, h - bh),
                                            size = androidx.compose.ui.geometry.Size(barW * 0.9f, bh),
                                            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                        LiquidGlassMenuDivider()
                    }

                    // Grup 1: Medya & Galeri
                    LiquidGlassDropdownItem(
                        text = stringResource(R.string.editor_choose_gallery),
                        onClick = {
                            onShowMoreMenuChange(false)
                            onOpenPhotoClick()
                        }
                    )
                    LiquidGlassDropdownItem(
                        text = stringResource(R.string.editor_choose_video),
                        onClick = {
                            onShowMoreMenuChange(false)
                            onOpenVideoClick()
                        }
                    )
                    if (hasMedia) {
                        LiquidGlassDropdownItem(
                            text = stringResource(R.string.editor_open_sys_gallery),
                            onClick = {
                                onShowMoreMenuChange(false)
                                onOpenGalleryClick()
                            }
                        )

                        // Grup 2: Dışa Aktarma & Üretim (Fotoğraf modunda)
                        if (!isVideoMedia) {
                            LiquidGlassMenuDivider()
                            LiquidGlassDropdownItem(
                                text = stringResource(R.string.export_style_btn),
                                selected = exportStyle != ExportLayoutStyle.ORIGINAL,
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onOpenExportStyleDialog(false)
                                }
                            )
                            LiquidGlassDropdownItem(
                                text = stringResource(R.string.reel_btn_short),
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onOpenExportStyleDialog(true)
                                }
                            )
                            LiquidGlassDropdownItem(
                                text = stringResource(R.string.batch_btn_short),
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onOpenBatchClick()
                                }
                            )
                        }

                        // Grup 3: Yıkıcı Aksiyon (Sıfırla)
                        if (canResetStudio) {
                            LiquidGlassMenuDivider()
                            LiquidGlassDropdownItem(
                                text = stringResource(R.string.action_reset_all),
                                destructive = true,
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onResetAll()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioCanvasArea(
    modifier: Modifier = Modifier,
    context: Context,
    resources: android.content.res.Resources,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    appLocale: Locale,
    hasMedia: Boolean,
    isVideoMedia: Boolean,
    isLoadingPhoto: Boolean,
    isSavingPhoto: Boolean,
    isComparingOriginal: Boolean,
    showCropDialog: Boolean,
    hasModalDialogOpen: Boolean,
    isSpotWbActive: Boolean,
    isPipetteActive: Boolean,
    splitWipeActive: Boolean,
    splitWipePos: Float,
    canvasZoom: Float,
    canvasPan: Offset,
    cropConfig: StudioCropConfig,
    editConfig: PhotoEditConfig,
    activeLut: CubeLutData?,
    lutIntensity: Float,
    previewBmp: Bitmap?,
    fallbackRenderedBitmap: Bitmap?,
    imageViewRef: ImageView?,
    lastCapturedUri: Uri?,
    currentUri: Uri?,
    studioVideoMeta: StudioVideoMeta?,
    videoGlRenderer: PreTiramisuGlPreviewRenderer,
    videoMediaPlayer: MediaPlayer?,
    isVideoPlaying: Boolean,
    isVideoMuted: Boolean,
    videoCurrentMs: Long,
    videoTrimStartMs: Long,
    videoTrimEndMs: Long,
    pickedMarkerPos: Offset?,
    editorPrefs: android.content.SharedPreferences,
    liveHistogram: ProHistogramData,
    histogramDisplayMode: HistogramDisplayMode,
    showStudioHistogram: Boolean,
    statusText: String?,
    studioPrimaryMode: StudioPrimaryMode,
    studioColorSwapPromptPending: Boolean,
    isMaskPreviewActive: Boolean,
    activeStudioSlotIndex: Int,
    studioPipetteMode: SmartPipetteMode,
    studioBackdropState: LiveGlassBackdropState,
    ghostChromeAlpha: Float,
    strTintShort: String,
    strEvShort: String,
    strBadgeSwap: String,
    strTapWb: String,
    strTapColor: String,
    strCancelPick: String,
    strCompareBanner: String,
    onOpenPhotoClick: () -> Unit,
    onOpenVideoClick: () -> Unit,
    onLoadSampleDemoPhoto: () -> Unit,
    onUseLastCapturedUri: () -> Unit,
    onCanvasZoomChange: (Float) -> Unit,
    onCanvasPanChange: (Offset) -> Unit,
    onEditConfigChange: (PhotoEditConfig) -> Unit,
    onPickedMarkerPosChange: (Offset?) -> Unit,
    onSpotWbActiveChange: (Boolean) -> Unit,
    onPipetteActiveChange: (Boolean) -> Unit,
    onColorSwapPromptPendingChange: (Boolean) -> Unit,
    onPrimaryModeChange: (StudioPrimaryMode) -> Unit,
    onFocusedSubSheetChange: (StudioFocusedSubSheet) -> Unit,
    onShowStatus: (String) -> Unit,
    onVideoMediaPlayerChange: (MediaPlayer?) -> Unit,
    onImageViewRefChange: (ImageView?) -> Unit,
    onSplitWipePosChange: (Float) -> Unit,
    onHistogramDisplayModeChange: (HistogramDisplayMode) -> Unit,
    onVideoPlayingChange: (Boolean) -> Unit,
    onVideoMutedChange: (Boolean) -> Unit,
    onVideoCurrentMsChange: (Long) -> Unit,
    onVideoTrimChange: (Long, Long) -> Unit
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (!hasMedia && !isLoadingPhoto) {
    // Boş Stüdyo başlangıç kartı (Apple Liquid Glass)
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .liquidGlassPanel(
                cornerRadius = 26.dp,
                tintColor = Color(0xFF0E131D),
                tintAlpha = 0.88f,
                elevated = true
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .liquidGlassWell(cornerRadius = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            GalleryIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(24.dp))
        }
        Text(
            text = stringResource(R.string.editor_empty_title),
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.editor_empty_subtitle),
            color = LiquidGlassTokens.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        LiquidGlassPillButton(
            onClick = { onOpenPhotoClick() },
            style = LiquidButtonStyle.SELECTED,
            minHeight = 46.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.editor_choose_gallery),
                color = LiquidGlassTokens.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }
        LiquidGlassPillButton(
            onClick = { onOpenVideoClick() },
            style = LiquidButtonStyle.NEUTRAL,
            minHeight = 42.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.editor_choose_video),
                color = LiquidGlassTokens.TextPrimary,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
        }
        LiquidGlassPillButton(
            onClick = onLoadSampleDemoPhoto,
            style = LiquidButtonStyle.NEUTRAL,
            minHeight = 42.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.editor_try_sample),
                color = LiquidGlassTokens.TextPrimary,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
        }
        if (lastCapturedUri != null) {
            LiquidGlassPillButton(
                onClick = onUseLastCapturedUri,
                style = LiquidButtonStyle.SUBTLE,
                minHeight = 42.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.editor_use_last_shot),
                    color = LiquidGlassTokens.TextSecondary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }
        }
    }
            } else if (hasMedia) {
    val liveTransform = remember {
        object {
            var zoom: Float = canvasZoom
            var pan: Offset = canvasPan
        }
    }
    SideEffect {
        liveTransform.zoom = canvasZoom
        liveTransform.pan = canvasPan
    }
    val curOnCanvasZoomChange by rememberUpdatedState(onCanvasZoomChange)
    val curOnCanvasPanChange by rememberUpdatedState(onCanvasPanChange)
    val curActiveStudioSlotIndex by rememberUpdatedState(activeStudioSlotIndex)
    val curStudioPipetteMode by rememberUpdatedState(studioPipetteMode)
    val curOnEditConfigChange by rememberUpdatedState(onEditConfigChange)
    val curOnPickedMarkerPosChange by rememberUpdatedState(onPickedMarkerPosChange)
    val curOnSpotWbActiveChange by rememberUpdatedState(onSpotWbActiveChange)
    val curOnPipetteActiveChange by rememberUpdatedState(onPipetteActiveChange)
    val curOnColorSwapPromptPendingChange by rememberUpdatedState(onColorSwapPromptPendingChange)
    val curOnPrimaryModeChange by rememberUpdatedState(onPrimaryModeChange)
    val curOnFocusedSubSheetChange by rememberUpdatedState(onFocusedSubSheetChange)
    val curOnShowStatus by rememberUpdatedState(onShowStatus)

    LaunchedEffect(isVideoMedia, cropConfig.isModified, splitWipeActive) {
        if (isVideoMedia || cropConfig.isModified || splitWipeActive) {
            liveTransform.zoom = 1f
            liveTransform.pan = Offset.Zero
            curOnCanvasZoomChange(1f)
            curOnCanvasPanChange(Offset.Zero)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .onGloballyPositioned { studioBackdropState.updateBounds(it, fitCenter = !isVideoMedia) }
            .clipToBounds()
            .pointerInput(isVideoMedia, showCropDialog, splitWipeActive) {
                if (!isVideoMedia && !showCropDialog && !splitWipeActive) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val oldZoom = liveTransform.zoom
                        val oldPan = liveTransform.pan
                        if (abs(zoom - 1f) > 0.001f || oldZoom > 1.01f) {
                            val (nextZoom, nextPan) = computeStudioPinchTransform(
                                oldZoom = oldZoom,
                                oldPan = oldPan,
                                centroid = centroid,
                                panDelta = pan,
                                zoomFactor = zoom,
                                viewportWidth = size.width.toFloat(),
                                viewportHeight = size.height.toFloat()
                            )
                            liveTransform.zoom = nextZoom
                            liveTransform.pan = nextPan
                            curOnCanvasZoomChange(nextZoom)
                            curOnCanvasPanChange(nextPan)
                        }
                    }
                }
            }
            .pointerInput(isSpotWbActive, isPipetteActive, previewBmp, editConfig, studioPrimaryMode, studioColorSwapPromptPending, isVideoMedia, splitWipeActive, showCropDialog) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        if (!isVideoMedia && !splitWipeActive && !showCropDialog && !isSpotWbActive && !isPipetteActive) {
                            if (liveTransform.zoom > 1.05f) {
                                liveTransform.zoom = 1f
                                liveTransform.pan = Offset.Zero
                                curOnCanvasZoomChange(1f)
                                curOnCanvasPanChange(Offset.Zero)
                            } else {
                                val (nextZoom, nextPan) = computeStudioPinchTransform(
                                    oldZoom = 1f,
                                    oldPan = Offset.Zero,
                                    centroid = tapOffset,
                                    panDelta = Offset.Zero,
                                    zoomFactor = 2.5f,
                                    viewportWidth = size.width.toFloat(),
                                    viewportHeight = size.height.toFloat()
                                )
                                liveTransform.zoom = nextZoom
                                liveTransform.pan = nextPan
                                curOnCanvasZoomChange(nextZoom)
                                curOnCanvasPanChange(nextPan)
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onTap = { offset ->
                        val tapBmp = previewBmp ?: return@detectTapGestures
                        if (tapBmp.isRecycled) return@detectTapGestures
                        val autoColorPick = studioPrimaryMode == StudioPrimaryMode.COLOR_SWAP &&
                            (!editConfig.targetedColor.isActive || studioColorSwapPromptPending)
                        if (!isSpotWbActive && !isPipetteActive && !autoColorPick) return@detectTapGestures
                        val viewW = size.width.toFloat().coerceAtLeast(1f)
                        val viewH = size.height.toFloat().coerceAtLeast(1f)
                        val bmpW = tapBmp.width.toFloat().coerceAtLeast(1f)
                        val bmpH = tapBmp.height.toFloat().coerceAtLeast(1f)
                        val scale = minOf(viewW / bmpW, viewH / bmpH)
                        val drawnW = bmpW * scale
                        val drawnH = bmpH * scale
                        val left = (viewW - drawnW) * 0.5f
                        val top = (viewH - drawnH) * 0.5f

                        val z = if (isVideoMedia) 1f else liveTransform.zoom.coerceAtLeast(1f)
                        val panOff = if (isVideoMedia) Offset.Zero else liveTransform.pan
                        val cx = viewW * 0.5f
                        val cy = viewH * 0.5f
                        val unzoomedX = (offset.x - cx - panOff.x) / z + cx
                        val unzoomedY = (offset.y - cy - panOff.y) / z + cy

                        val bx = ((unzoomedX - left) / scale).roundToInt().coerceIn(0, tapBmp.width - 1)
                        val by = ((unzoomedY - top) / scale).roundToInt().coerceAtLeast(0).coerceAtMost(tapBmp.height - 1)

                        if (isSpotWbActive) {
                            val (newK, newT) = computePhotoSpotWb(tapBmp, bx, by)
                            curOnEditConfigChange(editConfig.copy(kelvin = newK, tint = newT))
                            curOnPickedMarkerPosChange(offset)
                            curOnSpotWbActiveChange(false)
                            curOnShowStatus(resources.getString(R.string.editor_spot_wb_done))
                        } else if (isPipetteActive || autoColorPick) {
                            val px = tapBmp[bx, by]
                            val r = AndroidColor.red(px)
                            val g = AndroidColor.green(px)
                            val b = AndroidColor.blue(px)
                            val sr = if (editConfig.channelSwap) b else r
                            val sb = if (editConfig.channelSwap) r else b
                            val hslSample = FloatArray(3)
                            rgbToHsl01(sr / 255f, g / 255f, sb / 255f, hslSample)
                            val previewInt = AndroidColor.rgb(sr, g, sb)
                            val sIdx = curActiveStudioSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(editConfig.targetedColor) - 1).coerceAtLeast(0))
                            val curSlot = MultiSlotColorHelper.getSlot(editConfig.targetedColor, sIdx)
                            val pipMode = curStudioPipetteMode
                            val nextSlot = when {
                                pipMode == SmartPipetteMode.ADD && curSlot.isActive ->
                                    SmartPipetteEngine.expandMaskToInclude(curSlot, hslSample[0], hslSample[1], hslSample[2])
                                pipMode == SmartPipetteMode.EXCLUDE && curSlot.isActive ->
                                    SmartPipetteEngine.shrinkMaskToExclude(curSlot, hslSample[0], hslSample[1], hslSample[2])
                                else -> curSlot.copy(
                                    targetHue = hslSample[0],
                                    targetSat = hslSample[1],
                                    targetLum = hslSample[2],
                                    isActive = true,
                                    previewColorInt = previewInt
                                )
                            }
                            curOnEditConfigChange(editConfig.copy(
                                targetedColor = MultiSlotColorHelper.updateSlot(editConfig.targetedColor, sIdx, nextSlot)
                            ))
                            curOnColorSwapPromptPendingChange(false)
                            curOnPickedMarkerPosChange(offset)
                            curOnPipetteActiveChange(false)
                            curOnPrimaryModeChange(StudioPrimaryMode.COLOR_SWAP)
                            curOnFocusedSubSheetChange(StudioFocusedSubSheet.NONE)
                            curOnShowStatus(resources.getString(R.string.status_color_picked, getHueName(context, hslSample[0])))
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (isVideoMedia) {
            val videoUri = currentUri
            val curVideoMediaPlayer by rememberUpdatedState(videoMediaPlayer)
            val curIsVideoPlaying by rememberUpdatedState(isVideoPlaying)
            val curIsVideoMuted by rememberUpdatedState(isVideoMuted)
            val curEditConfig by rememberUpdatedState(editConfig)
            val curIsComparingOriginal by rememberUpdatedState(isComparingOriginal)
            val curActiveLut by rememberUpdatedState(activeLut)
            val curLutIntensity by rememberUpdatedState(lutIntensity)
            val curSplitWipeActive by rememberUpdatedState(splitWipeActive)
            val curSplitWipePos by rememberUpdatedState(splitWipePos)
            val curOnVideoMediaPlayerChange by rememberUpdatedState(onVideoMediaPlayerChange)
            val videoAspect = (
                (studioVideoMeta?.uprightWidth?.toFloat() ?: 9f) /
                    (studioVideoMeta?.uprightHeight?.coerceAtLeast(1)?.toFloat() ?: 16f)
                ).coerceIn(0.25f, 4f)
            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                key(videoUri) {
                    AndroidView(
                        modifier = Modifier.aspectRatio(videoAspect),
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                isOpaque = false
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    private var attachedSurface: Surface? = null
                                    private var localPlayer: MediaPlayer? = null

                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                        videoGlRenderer.updateEditorUniforms(
                                            config = curEditConfig,
                                            bypass = curIsComparingOriginal,
                                            activeLut = curActiveLut,
                                            lutIntensity = curLutIntensity,
                                            splitWipePos = if (curSplitWipeActive) curSplitWipePos else -1f
                                        )
                                        val inputSt = videoGlRenderer.getOrAttachInputSurface(st) ?: return
                                        val targetUri = videoUri ?: return
                                        try {
                                            curVideoMediaPlayer?.let { prev ->
                                                try { prev.stop() } catch (_: Throwable) {}
                                                try { prev.release() } catch (_: Throwable) {}
                                            }
                                        } catch (_: Throwable) {}
                                        try { attachedSurface?.release() } catch (_: Throwable) {}
                                        val surface = Surface(inputSt)
                                        attachedSurface = surface
                                        val mp = MediaPlayer()
                                        localPlayer = mp
                                        curOnVideoMediaPlayerChange(mp)
                                        try {
                                            mp.setDataSource(ctx, targetUri)
                                            mp.setSurface(surface)
                                            mp.isLooping = true
                                            val vol = if (curIsVideoMuted) 0f else 1f
                                            mp.setVolume(vol, vol)
                                            mp.setOnPreparedListener { readyMp ->
                                                if (localPlayer === readyMp && curIsVideoPlaying) {
                                                    try { readyMp.start() } catch (_: Throwable) {}
                                                }
                                            }
                                            mp.setOnErrorListener { _, what, extra ->
                                                SpectraLog.w("PhotoEditor", "Video preview MediaPlayer error: $what/$extra")
                                                true
                                            }
                                            mp.prepareAsync()
                                        } catch (t: Throwable) {
                                            SpectraLog.e("PhotoEditor", "Failed to start Video Studio preview", t)
                                            try { mp.release() } catch (_: Throwable) {}
                                            if (localPlayer === mp) {
                                                localPlayer = null
                                                curOnVideoMediaPlayerChange(null)
                                            }
                                        }
                                    }

                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        val active = localPlayer ?: curVideoMediaPlayer
                                        try {
                                            active?.let { mp ->
                                                try { mp.stop() } catch (_: Throwable) {}
                                                try { mp.release() } catch (_: Throwable) {}
                                            }
                                        } catch (_: Throwable) {}
                                        localPlayer = null
                                        curOnVideoMediaPlayerChange(null)
                                        try { attachedSurface?.release() } catch (_: Throwable) {}
                                        attachedSurface = null
                                        videoGlRenderer.detachOutputSurface(st)
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                                }
                            }
                        }
                    )
                }
            }
        } else if (previewBmp != null) {
            val fb = fallbackRenderedBitmap
            val preTiramisuSplitActive = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                splitWipeActive &&
                !isComparingOriginal &&
                fb != null &&
                !fb.isRecycled
            val displayBmp = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !isComparingOriginal && fb != null && !fb.isRecycled) {
                fb
            } else {
                previewBmp
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = canvasZoom
                        scaleY = canvasZoom
                        translationX = canvasPan.x
                        translationY = canvasPan.y
                    }
            ) {
                if (preTiramisuSplitActive && !previewBmp.isRecycled) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (preTiramisuSplitActive) {
                                Modifier.drawWithContent {
                                    clipRect(left = size.width * splitWipePos.coerceIn(0.06f, 0.94f)) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            adjustViewBounds = false
                            if (!displayBmp.isRecycled) setImageBitmap(displayBmp)
                            onImageViewRefChange(this)
                        }
                    },
                    update = { iv ->
                        val attachedNewView = imageViewRef !== iv
                        if (attachedNewView) onImageViewRefChange(iv)
                        if (!displayBmp.isRecycled) iv.setImageBitmap(displayBmp)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (attachedNewView) {
                                updateEditorImageViewShader(
                                    view = iv,
                                    config = editConfig,
                                    bypass = isComparingOriginal,
                                    activeLut = activeLut,
                                    lutIntensity = lutIntensity,
                                    splitWipePos = if (splitWipeActive) splitWipePos else -1f,
                                    maskPreview = isMaskPreviewActive,
                                    maskPreviewSlotIndex = activeStudioSlotIndex,
                                    onBackdropRenderEffectUpdated = { studioBackdropState.publishPreviewEffect(it) }
                                )
                            }
                        } else {
                            studioBackdropState.publishPreviewEffect(null)
                        }
                    },
                    onRelease = { iv ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            iv.setRenderEffect(null)
                        }
                        studioBackdropState.publishPreviewEffect(null)
                        iv.setImageBitmap(null)
                        if (imageViewRef === iv) onImageViewRefChange(null)
                    }
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                editConfig.lookGrade.dateStampEnabled &&
                !isComparingOriginal
            ) {
                Text(
                    text = FilmOpticsAndDateStamp.formatRetroQuartzDate(),
                    color = Color(0xFFFFA634),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 14.dp)
                        .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }

        if (splitWipeActive && !isComparingOriginal) {
            LiveSplitWipeOverlay(
                splitPos = splitWipePos,
                onSplitPosChange = onSplitWipePosChange,
                drawDividerLineInCompose = !isVideoMedia && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (editConfig.targetedColor.spatialEnabled && !isComparingOriginal && !isPipetteActive && !isSpotWbActive) {
            val spatialMediaW = if (isVideoMedia) {
                studioVideoMeta?.uprightWidth ?: previewBmp?.width ?: 1
            } else {
                previewBmp?.width ?: 1
            }
            val spatialMediaH = if (isVideoMedia) {
                studioVideoMeta?.uprightHeight ?: previewBmp?.height ?: 1
            } else {
                previewBmp?.height ?: 1
            }
            RadialSpatialMaskCanvasOverlay(
                targetedColor = editConfig.targetedColor,
                bitmapWidth = spatialMediaW,
                bitmapHeight = spatialMediaH,
                canvasZoom = if (isVideoMedia) 1f else canvasZoom,
                canvasPan = if (isVideoMedia) Offset.Zero else canvasPan,
                onMoveCenter = { nx, ny ->
                    onEditConfigChange(editConfig.copy(
                        targetedColor = editConfig.targetedColor.copy(
                            spatialCenterX = nx,
                            spatialCenterY = ny
                        )
                    ))
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Aktif seçici kenar çerçevesi & hedef işareti
        Canvas(modifier = Modifier.fillMaxSize()) {
            val reticleAccent = if (isPipetteActive) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.IndicatorWarm
            if (isSpotWbActive || isPipetteActive) {
                drawRect(
                    color = reticleAccent.copy(alpha = 0.85f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            pickedMarkerPos?.let { pos ->
                drawCircle(
                    color = reticleAccent,
                    radius = 20.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = pos)
            }
        }

        // Üst HUD: Varsayılan olarak %100 saf tuval (Histogram & telemetri ⋮ menüsünden açılır)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showStudioHistogram) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .liquidGlassPanel(
                                cornerRadius = 50.dp,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = 0.24f,
                                elevated = true
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "${editConfig.kelvin.toInt()}K · $strTintShort ${formatSigned(editConfig.tint)} · $strEvShort ${formatSignedDecimal(editConfig.exposureEv, appLocale)}",
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }

                    LiveHistogramOverlay(
                        data = liveHistogram,
                        mode = histogramDisplayMode,
                        modifier = Modifier.clickable {
                            val nextMode = histogramDisplayMode.next()
                            onHistogramDisplayModeChange(nextMode)
                            editorPrefs.edit { putString("histogram_display_mode", nextMode.prefKey) }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    )
                }
            }

            if (!isVideoMedia && canvasZoom > 1.05f) {
                LiquidGlassBannerPill(
                    onClick = {
                        onCanvasZoomChange(1f)
                        onCanvasPanChange(Offset.Zero)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                ) {
                    Text(
                        text = "${String.format(appLocale, "%.1f", canvasZoom)}× · ${stringResource(R.string.action_reset)}",
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Seçici aktif şeridi (Pipet / Noktasal BD)
            val toolPrompt = when {
                isSpotWbActive -> strTapWb
                isPipetteActive -> strTapColor
                else -> null
            }
            AnimatedVisibility(visible = toolPrompt != null, enter = fadeIn(tween(140)), exit = fadeOut(tween(160))) {
                toolPrompt?.let { prompt ->
                    val dotColor = if (isPipetteActive) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.IndicatorWarm
                    LiquidGlassBannerPill(
                        accentColor = dotColor,
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        },
                        trailingContent = {
                            LiquidGlassPillButton(
                                onClick = {
                                    onSpotWbActiveChange(false)
                                    onPipetteActiveChange(false)
                                },
                                selected = true,
                                minHeight = 26.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = strCancelPick,
                                    color = LiquidGlassTokens.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    ) {
                        Text(
                            text = prompt,
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            val banner = if (isComparingOriginal) strCompareBanner else if (toolPrompt == null) statusText else null
            AnimatedVisibility(visible = banner != null, enter = fadeIn(tween(140)), exit = fadeOut(tween(180))) {
                banner?.let { msg ->
                    LiquidGlassBannerPill(
                        accentColor = if (isComparingOriginal) LiquidGlassTokens.AccentCrystal else null
                    ) {
                        Text(
                            text = msg,
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Minimal Liquid Glass tuval köşe kontrolleri: yalnızca Video Oynat/Sessiz ve aktifse R↔B rozeti
        if (isVideoMedia || editConfig.channelSwap) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .alpha(ghostChromeAlpha)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (editConfig.channelSwap) {
                    Box(
                        modifier = Modifier
                            .liquidGlassPanel(
                                cornerRadius = 50.dp,
                                tintColor = Color(0xFF0A0C10),
                                tintAlpha = 0.24f,
                                elevated = true,
                                blurRadius = 2.dp,
                                refractStrength = 12.dp
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = strBadgeSwap,
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (isVideoMedia) {
                    val playCd = stringResource(if (isVideoPlaying) R.string.a11y_video_pause else R.string.a11y_video_play)
                    val playInteraction = rememberLiquidInteractionSource()
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = playCd
                            }
                            .liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = false,
                                tintColor = Color(0xFF101622),
                                tintAlpha = 0.22f,
                                interactionSource = playInteraction,
                                shape = CircleShape
                            )
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                role = Role.Button
                            ) { onVideoPlayingChange(!isVideoPlaying) },
                        contentAlignment = Alignment.Center
                    ) {
                        LrPlayPauseIcon(
                            isPlaying = isVideoPlaying,
                            tint = LiquidGlassTokens.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    val muteCd = stringResource(if (isVideoMuted) R.string.a11y_video_unmute else R.string.a11y_video_mute)
                    val muteInteraction = rememberLiquidInteractionSource()
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = muteCd
                            }
                            .liquidGlassButton(
                                cornerRadius = 50.dp,
                                selected = isVideoMuted,
                                accentColor = LiquidGlassTokens.AccentCrystal,
                                tintColor = Color(0xFF101622),
                                tintAlpha = if (isVideoMuted) 0.60f else 0.22f,
                                interactionSource = muteInteraction,
                                shape = CircleShape
                            )
                            .clickable(
                                interactionSource = muteInteraction,
                                indication = null,
                                role = Role.Button
                            ) { onVideoMutedChange(!isVideoMuted) },
                        contentAlignment = Alignment.Center
                    ) {
                        LrVolumeIcon(
                            muted = isVideoMuted,
                            tint = LiquidGlassTokens.TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        val showStudioColorSwapTapPrompt = !isVideoMedia &&
            previewBmp != null &&
            studioPrimaryMode == StudioPrimaryMode.COLOR_SWAP &&
            (!editConfig.targetedColor.isActive || studioColorSwapPromptPending) &&
            !isComparingOriginal &&
            !splitWipeActive &&
            !isPipetteActive &&
            !isSpotWbActive &&
            !showCropDialog &&
            !hasModalDialogOpen &&
            !isSavingPhoto &&
            !isLoadingPhoto
        ColorSwapTapPromptOverlay(
            visible = showStudioColorSwapTapPrompt,
            modifier = Modifier.align(Alignment.Center)
        )
    }
            } else {
    CircularProgressIndicator(color = LiquidGlassTokens.AccentCrystal, strokeWidth = 2.5.dp)
            }
        }

    // 3) VİDEO ZAMAN ÇİZELGESİ & KIRPMA (Varsa tuvalin hemen altında)
    if (hasMedia && isVideoMedia && (studioVideoMeta?.durationMs ?: 0L) > 0L) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LightroomTokens.CanvasBlack)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            VideoStudioSeekAndTrimBar(
                totalDurationMs = studioVideoMeta?.durationMs ?: 1000L,
                currentMs = videoCurrentMs,
                trimStartMs = videoTrimStartMs,
                trimEndMs = videoTrimEndMs,
                onSeekTo = { targetMs ->
                    onVideoCurrentMsChange(targetMs)
                    try {
                        videoMediaPlayer?.seekTo(targetMs.toInt())
                    } catch (_: Throwable) {}
                },
                onTrimChange = { newStart, newEnd ->
                    onVideoTrimChange(newStart, newEnd)
                }
            )
        }
    }
    }
}
