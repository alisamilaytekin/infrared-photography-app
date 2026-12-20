@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.graphics.get
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
internal fun PhotoEditorScreen(
    initialUri: Uri?,
    photoNonce: Int,
    lastCapturedUri: Uri?,
    experienceMode: ExperienceMode = ExperienceMode.PRO,
    openPickerOnStart: Boolean = false,
    onPickerStartConsumed: () -> Unit = {},
    savedPresets: List<CameraPreset>,
    savedLuts: List<CubeLutData> = emptyList(),
    onLutImported: (CubeLutData) -> Unit = {},
    onLutDeleted: (CubeLutData) -> Unit = {},
    onSaveCustomPreset: (CameraPreset) -> Unit,
    onDeleteCustomPreset: (CameraPreset) -> Unit,
    onSwitchToCamera: (wantPro: Boolean) -> Unit,
    onPhotoSaved: (Uri) -> Unit,
    onVideoSaved: (Uri) -> Unit = {},
    sessionViewModel: StudioSessionViewModel? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val appLocale = remember { Locale.getDefault() }

    val restoredSession = remember {
        if (initialUri == null) sessionViewModel?.session?.takeIf { it.isActive } else null
    }
    var skipNextUriReset by remember {
        mutableStateOf(
            restoredSession != null &&
                !restoredSession.isDemoSample &&
                (!restoredSession.sourceUri.isNullOrBlank() || !restoredSession.cachedPhotoPath.isNullOrBlank())
        )
    }
    var restoredCachedPath by remember { mutableStateOf(restoredSession?.cachedPhotoPath) }
    var hasUnsavedChanges by remember { mutableStateOf(restoredSession?.hasUnsavedChanges ?: false) }

    var currentUri by remember {
        mutableStateOf(
            initialUri ?: restoredSession?.let { s ->
                s.sourceUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    ?: s.cachedPhotoPath?.let { path -> File(path).takeIf { it.exists() }?.let { Uri.fromFile(it) } }
            }
        )
    }
    var usingSamplePhoto by remember { mutableStateOf(restoredSession?.isDemoSample ?: false) }
    var rawSourcePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourcePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var smallSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fallbackRenderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageViewRef by remember { mutableStateOf<ImageView?>(null) }

    var cropConfig by remember { mutableStateOf(restoredSession?.cropConfig ?: StudioCropConfig()) }
    var showCropDialog by remember { mutableStateOf(false) }
    var activeLut by remember {
        mutableStateOf(
            restoredSession?.activeLutId?.let { id -> savedLuts.firstOrNull { it.id == id } }
        )
    }
    var lutIntensity by remember { mutableFloatStateOf(restoredSession?.lutIntensity ?: 1f) }
    var splitWipeActive by remember { mutableStateOf(false) }
    var splitWipePos by remember { mutableFloatStateOf(0.50f) }

    var isVideoMedia by remember { mutableStateOf(restoredSession?.isVideoMedia ?: false) }
    var studioVideoMeta by remember { mutableStateOf<StudioVideoMeta?>(null) }
    val videoGlRenderer = remember { PreTiramisuGlPreviewRenderer() }
    var videoMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isVideoPlaying by remember { mutableStateOf(true) }
    var isVideoMuted by remember { mutableStateOf(restoredSession?.videoMuted ?: false) }
    var isExportingVideo by remember { mutableStateOf(false) }
    var videoExportProgress by remember { mutableFloatStateOf(0f) }
    var videoCurrentMs by remember { mutableLongStateOf(0L) }
    var videoTrimStartMs by remember { mutableLongStateOf(restoredSession?.videoTrimStartMs ?: 0L) }
    var videoTrimEndMs by remember { mutableLongStateOf(restoredSession?.videoTrimEndMs ?: 0L) }
    var videoExportCancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }
    var isCancellingVideoExport by remember { mutableStateOf(false) }

    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var canvasPan by remember { mutableStateOf(Offset.Zero) }

    var isBatchExporting by remember { mutableStateOf(false) }
    var batchCompleted by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }

    var isLoadingPhoto by remember { mutableStateOf(false) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var isExportingLut by remember { mutableStateOf(false) }
    var editConfig by remember { mutableStateOf(restoredSession?.editConfig ?: PhotoEditConfig()) }
    var studioPrimaryMode by remember {
        mutableStateOf(if (experienceMode == ExperienceMode.COLOR_SWAP) StudioPrimaryMode.COLOR_SWAP else StudioPrimaryMode.NONE)
    }
    var studioColorSwapPromptPending by remember {
        mutableStateOf(experienceMode == ExperienceMode.COLOR_SWAP)
    }
    var studioEditTool by remember { mutableStateOf(StudioEditTool.COLOR) }
    var studioFocusedSubSheet by remember { mutableStateOf(StudioFocusedSubSheet.NONE) }
    var showStudioHistogram by remember { mutableStateOf(false) }
    var selectedColorBands by remember { mutableStateOf(setOf(ColorBand.RED)) }
    var isMultiBandMode by remember { mutableStateOf(false) }
    var isAnySliderDragging by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isSpotWbActive by remember { mutableStateOf(false) }
    var isPipetteActive by remember { mutableStateOf(false) }
    var pickedMarkerPos by remember { mutableStateOf<Offset?>(null) }
    val editorPrefs = remember { context.getSharedPreferences("CameraPresetsPrefs", Context.MODE_PRIVATE) }
    var liveHistogram by remember { mutableStateOf(ProHistogramData()) }
    var histogramDisplayMode by remember {
        mutableStateOf(HistogramDisplayMode.fromKey(editorPrefs.getString("histogram_display_mode", null)))
    }
    var exportStyle by remember { mutableStateOf(ExportLayoutStyle.ORIGINAL) }
    var showExportStyleDialog by remember { mutableStateOf(false) }
    var exportDialogIsVideo by remember { mutableStateOf(false) }
    var selectedReelStyle by remember { mutableStateOf(StudioReelStyle.WIPE_REVEAL) }
    var isExportingReel by remember { mutableStateOf(false) }
    var reelExportProgress by remember { mutableFloatStateOf(0f) }
    var activePresetName by remember { mutableStateOf(restoredSession?.activePresetName) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusNonce by remember { mutableIntStateOf(0) }
    var lastExportedUri by remember { mutableStateOf<Uri?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var showStudioMoreMenu by remember { mutableStateOf(false) }
    var showUnsavedExitDialog by remember { mutableStateOf(false) }

    val undoStack = remember { StudioUndoStack(maxDepth = 40) }
    var historyVersion by remember { mutableIntStateOf(0) }
    var isApplyingHistory by remember { mutableStateOf(false) }

    LaunchedEffect(savedLuts) {
        val restoredLutId = restoredSession?.activeLutId
        if (restoredLutId != null && activeLut == null) {
            activeLut = savedLuts.firstOrNull { it.id == restoredLutId }
        }
    }

    fun buildHistorySnapshot(cfg: PhotoEditConfig = editConfig): StudioHistorySnapshot =
        StudioHistorySnapshot(
            editConfig = cfg,
            activePresetName = activePresetName,
            activeLutId = activeLut?.id,
            lutIntensity = lutIntensity,
            cropConfig = cropConfig
        )

    fun applyHistorySnapshot(snap: StudioHistorySnapshot) {
        isApplyingHistory = true
        editConfig = snap.editConfig
        activePresetName = snap.activePresetName
        activeLut = snap.activeLutId?.let { id -> savedLuts.firstOrNull { it.id == id } }
        lutIntensity = snap.lutIntensity
        cropConfig = snap.cropConfig
        isSpotWbActive = false
        isPipetteActive = false
        historyVersion++
        isApplyingHistory = false
    }

    fun showEditorStatus(msg: String) {
        statusText = msg
        statusNonce++
    }

    fun applyPresetToEditor(preset: CameraPreset) {
        isSpotWbActive = false
        isPipetteActive = false
        activePresetName = preset.name
        editConfig = PhotoEditConfig(
            kelvin = preset.kelvin.coerceIn(1500f, 10000f),
            tint = preset.tint.coerceIn(-100f, 100f),
            exposureEv = 0f,
            saturation = preset.saturation.coerceIn(0f, 2.0f),
            contrast = preset.contrast.coerceIn(0.50f, 1.80f),
            channelSwap = preset.channelSwap,
            colorBands = preset.colorBands,
            targetedColor = preset.targetedColor,
            lookGrade = preset.lookGrade
        )
        showEditorStatus(resources.getString(R.string.status_preset_applied, preset.name))
    }

    fun isVideoContentUri(uri: Uri): Boolean {
        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        if (mime != null) {
            if (mime.startsWith("video/")) return true
            if (mime.startsWith("image/")) return false
        }
        val lower = uri.toString().lowercase(Locale.US)
        return lower.contains("/video/") ||
            lower.endsWith(".mp4") ||
            lower.endsWith(".mov") ||
            lower.endsWith(".mkv") ||
            lower.endsWith(".webm") ||
            lower.endsWith(".3gp")
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                videoMediaPlayer?.let { mp ->
                    try { mp.stop() } catch (_: Throwable) {}
                    try { mp.release() } catch (_: Throwable) {}
                }
            } catch (_: Throwable) {}
            videoMediaPlayer = null
            videoGlRenderer.release()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    try {
                        videoMediaPlayer?.let { mp ->
                            if (mp.isPlaying) mp.pause()
                        }
                    } catch (_: Throwable) {}
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isVideoMedia && isVideoPlaying) {
                        try {
                            videoMediaPlayer?.let { mp ->
                                if (!mp.isPlaying) mp.start()
                            }
                        } catch (_: Throwable) {}
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(savedLuts) {
        val cur = activeLut
        if (cur != null && savedLuts.none { it.id == cur.id }) {
            activeLut = null
        }
    }

    LaunchedEffect(isVideoPlaying, isVideoMuted, videoMediaPlayer) {
        val mp = videoMediaPlayer ?: return@LaunchedEffect
        try {
            val vol = if (isVideoMuted) 0f else 1f
            mp.setVolume(vol, vol)
            if (isVideoPlaying && !mp.isPlaying) {
                mp.start()
            } else if (!isVideoPlaying && mp.isPlaying) {
                mp.pause()
            }
        } catch (_: Throwable) {}
    }

    LaunchedEffect(isVideoMedia, videoMediaPlayer, isVideoPlaying, videoTrimStartMs, videoTrimEndMs) {
        if (!isVideoMedia) return@LaunchedEffect
        while (true) {
            val mp = videoMediaPlayer
            if (mp != null) {
                try {
                    val pos = mp.currentPosition.toLong().coerceAtLeast(0L)
                    videoCurrentMs = pos
                    if (isVideoPlaying && videoTrimEndMs > videoTrimStartMs + 300L && pos >= videoTrimEndMs) {
                        mp.seekTo(videoTrimStartMs.toInt())
                        videoCurrentMs = videoTrimStartMs
                    }
                } catch (_: Throwable) {}
            }
            delay(120L)
        }
    }

    LaunchedEffect(editConfig, activePresetName, activeLut?.id, lutIntensity, cropConfig, isAnySliderDragging, sourcePreviewBitmap, studioVideoMeta) {
        if (sourcePreviewBitmap == null && studioVideoMeta == null) return@LaunchedEffect
        if (isAnySliderDragging || isApplyingHistory) return@LaunchedEffect
        delay(220L)
        if (!isAnySliderDragging && !isApplyingHistory) {
            val snap = buildHistorySnapshot()
            if (undoStack.size == 0) {
                undoStack.reset(snap)
                historyVersion++
                sessionViewModel?.persistUndoStack(context.filesDir, undoStack)
            } else if (undoStack.pushIfChanged(snap)) {
                historyVersion++
                hasUnsavedChanges = editConfig.hasAnyEdit ||
                    cropConfig.isModified ||
                    (activeLut != null && lutIntensity > 0.004f)
                sessionViewModel?.persistUndoStack(context.filesDir, undoStack)
            }
        }
    }

    LaunchedEffect(
        currentUri,
        restoredCachedPath,
        usingSamplePhoto,
        isVideoMedia,
        editConfig,
        activePresetName,
        activeLut?.id,
        lutIntensity,
        cropConfig,
        videoTrimStartMs,
        videoTrimEndMs,
        isVideoMuted,
        hasUnsavedChanges
    ) {
        delay(200L)
        sessionViewModel?.updateSession(
            StudioSession(
                isActive = true,
                sourceUri = currentUri?.toString(),
                cachedPhotoPath = restoredCachedPath,
                isDemoSample = usingSamplePhoto,
                isVideoMedia = isVideoMedia,
                editConfig = editConfig,
                activePresetName = activePresetName,
                activeLutId = activeLut?.id,
                lutIntensity = lutIntensity,
                cropConfig = cropConfig,
                videoTrimStartMs = videoTrimStartMs,
                videoTrimEndMs = videoTrimEndMs,
                videoMuted = isVideoMuted,
                hasUnsavedChanges = hasUnsavedChanges
            )
        )
    }

    LaunchedEffect(statusNonce) {
        if (statusText != null) {
            delay(1800)
            statusText = null
        }
    }

    LaunchedEffect(pickedMarkerPos, isSpotWbActive, isPipetteActive) {
        if (pickedMarkerPos != null && !isSpotWbActive && !isPipetteActive) {
            delay(1500)
            pickedMarkerPos = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            usingSamplePhoto = false
            isVideoMedia = false
            studioVideoMeta = null
            cropConfig = StudioCropConfig()
            currentUri = pickedUri
            lastExportedUri = null
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            usingSamplePhoto = false
            isVideoMedia = true
            cropConfig = StudioCropConfig()
            currentUri = pickedUri
            lastExportedUri = null
        }
    }

    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val imported = withContext(Dispatchers.IO) {
                    CubeLutEngine.importCubeFromUri(context, uri)
                }
                if (imported != null) {
                    onLutImported(imported)
                    activeLut = imported
                    lutIntensity = 1f
                    showEditorStatus(resources.getString(R.string.status_lut_imported, imported.name))
                } else {
                    showEditorStatus(resources.getString(R.string.status_lut_failed))
                }
            }
        }
    }

    val qrScanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val scanned = withContext(Dispatchers.Default) {
                    PresetQrRecipeEngine.decodePresetFromUri(context, uri)
                }
                if (scanned != null) {
                    onSaveCustomPreset(scanned)
                    applyPresetToEditor(scanned)
                    showEditorStatus(resources.getString(R.string.status_qr_recipe_loaded, scanned.name))
                } else {
                    showEditorStatus(resources.getString(R.string.status_qr_recipe_not_found))
                }
            }
        }
    }

    val batchPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty() && !isBatchExporting) {
            isBatchExporting = true
            batchCompleted = 0
            batchTotal = uris.size
            coroutineScope.launch {
                val savedCount = runStudioBatchExport(
                    context = context,
                    uris = uris,
                    config = editConfig,
                    cropConfig = cropConfig,
                    activeLut = activeLut,
                    lutIntensity = lutIntensity,
                    exportStyle = exportStyle,
                    activePresetName = activePresetName,
                    onProgress = { done, tot ->
                        batchCompleted = done
                        batchTotal = tot
                    }
                )
                isBatchExporting = false
                showEditorStatus(resources.getString(R.string.status_batch_done, savedCount))
            }
        }
    }

    LaunchedEffect(openPickerOnStart) {
        if (openPickerOnStart) {
            onPickerStartConsumed()
            studioPrimaryMode = StudioPrimaryMode.COLOR_SWAP
            studioFocusedSubSheet = StudioFocusedSubSheet.NONE
            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    LaunchedEffect(initialUri, photoNonce) {
        if (initialUri != null && initialUri != currentUri) {
            usingSamplePhoto = false
            cropConfig = StudioCropConfig()
            currentUri = initialUri
            lastExportedUri = null
        }
    }

    fun loadSampleDemoPhoto(preserveConfig: Boolean = false) {
        coroutineScope.launch {
            isLoadingPhoto = true
            val loaded = withContext(Dispatchers.IO) {
                BitmapFactory.decodeResource(resources, R.drawable.mode_color_swap)
            }
            if (loaded != null) {
                usingSamplePhoto = true
                isVideoMedia = false
                studioVideoMeta = null
                if (!preserveConfig) {
                    cropConfig = StudioCropConfig()
                }
                canvasZoom = 1f
                canvasPan = Offset.Zero
                currentUri = null
                rawSourcePreviewBitmap = loaded
                sourcePreviewBitmap = loaded
                val smallW = 180
                val smallH = (loaded.height * smallW / loaded.width.coerceAtLeast(1)).coerceIn(60, 260)
                smallSourceBitmap = withContext(Dispatchers.Default) {
                    Bitmap.createScaledBitmap(loaded, smallW, smallH, true)
                }
                fallbackRenderedBitmap = null
                if (!preserveConfig) {
                    val demoCfg = PhotoEditConfig(
                        targetedColor = TargetedColorConfig(
                            targetHue = 354f,
                            targetSat = 0.88f,
                            targetLum = 0.42f,
                            deltaHue = -74f,
                            deltaSat = 0.10f,
                            deltaLum = 0.02f,
                            hueWidth = 14f,
                            hueFeather = 12f,
                            isActive = true,
                            previewColorInt = 0xFFD90429.toInt()
                        )
                    )
                    editConfig = demoCfg
                    hasUnsavedChanges = false
                    undoStack.reset(
                        StudioHistorySnapshot(
                            editConfig = demoCfg,
                            activePresetName = null,
                            activeLutId = null,
                            lutIntensity = lutIntensity,
                            cropConfig = StudioCropConfig()
                        )
                    )
                    historyVersion++
                }
                studioPrimaryMode = StudioPrimaryMode.COLOR_SWAP
                studioColorSwapPromptPending = true
                studioFocusedSubSheet = StudioFocusedSubSheet.NONE
                isSpotWbActive = false
                isPipetteActive = false
            }
            isLoadingPhoto = false
        }
    }

    LaunchedEffect(Unit) {
        val restored = restoredSession ?: return@LaunchedEffect
        val ok = withContext(Dispatchers.IO) {
            sessionViewModel?.restoreUndoStack(context.filesDir, undoStack) == true
        }
        if (ok) {
            historyVersion++
        }
        if (restored.isDemoSample && sourcePreviewBitmap == null) {
            loadSampleDemoPhoto(preserveConfig = true)
        }
    }

    // Load upright preview bitmap or inspect video metadata whenever URI changes
    LaunchedEffect(currentUri) {
        try {
            videoMediaPlayer?.let { mp ->
                try { mp.stop() } catch (_: Throwable) {}
                try { mp.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
        videoMediaPlayer = null
        canvasZoom = 1f
        canvasPan = Offset.Zero

        val uri = currentUri
        if (uri == null) {
            if (!usingSamplePhoto) {
                isVideoMedia = false
                studioVideoMeta = null
                videoCurrentMs = 0L
                videoTrimStartMs = 0L
                videoTrimEndMs = 0L
                rawSourcePreviewBitmap = null
                sourcePreviewBitmap = null
                smallSourceBitmap = null
                fallbackRenderedBitmap = null
            }
            return@LaunchedEffect
        }
        val preserveRestored = skipNextUriReset
        if (preserveRestored) {
            skipNextUriReset = false
        }
        isLoadingPhoto = true
        val looksLikeVideo = isVideoContentUri(uri)
        if (looksLikeVideo) {
            isVideoMedia = true
            if (!preserveRestored) {
                cropConfig = StudioCropConfig()
            }
            val meta = withContext(Dispatchers.IO) {
                VideoStudioExporter.inspectVideoUri(context, uri)
            }
            if (meta != null) {
                studioVideoMeta = meta
                videoCurrentMs = 0L
                if (!preserveRestored) {
                    videoTrimStartMs = 0L
                    videoTrimEndMs = meta.durationMs
                } else {
                    if (videoTrimEndMs <= 0L || videoTrimEndMs > meta.durationMs) {
                        videoTrimEndMs = meta.durationMs
                    }
                    videoTrimStartMs = videoTrimStartMs.coerceIn(0L, videoTrimEndMs)
                }
                val thumb = meta.firstFrameBitmap
                rawSourcePreviewBitmap = thumb
                sourcePreviewBitmap = thumb
                if (thumb != null) {
                    val smallW = 180
                    val smallH = (thumb.height * smallW / thumb.width.coerceAtLeast(1)).coerceIn(60, 260)
                    smallSourceBitmap = withContext(Dispatchers.Default) {
                        Bitmap.createScaledBitmap(thumb, smallW, smallH, true)
                    }
                } else {
                    smallSourceBitmap = null
                }
                fallbackRenderedBitmap = null
                if (!preserveRestored) {
                    val initCfg = PhotoEditConfig()
                    editConfig = initCfg
                    hasUnsavedChanges = false
                    undoStack.reset(
                        StudioHistorySnapshot(
                            editConfig = initCfg,
                            activePresetName = null,
                            activeLutId = null,
                            lutIntensity = lutIntensity,
                            cropConfig = StudioCropConfig()
                        )
                    )
                    historyVersion++
                }
                isSpotWbActive = false
                isPipetteActive = false
                isVideoPlaying = true
                withContext(Dispatchers.IO) {
                    sessionViewModel?.persistMediaUriForProcessDeath(context, uri, isVideo = true)
                }
            } else {
                showEditorStatus(resources.getString(R.string.editor_load_failed))
            }
        } else {
            isVideoMedia = false
            studioVideoMeta = null
            videoCurrentMs = 0L
            videoTrimStartMs = 0L
            videoTrimEndMs = 0L
            if (!preserveRestored) {
                cropConfig = StudioCropConfig()
            }
            val loaded = withContext(Dispatchers.IO) {
                decodeUprightBitmapFromUri(context, uri, maxEdge = 1500)
                    ?: restoredCachedPath?.let { path ->
                        File(path).takeIf { it.exists() }?.let { file ->
                            decodeUprightBitmapFromUri(context, Uri.fromFile(file), maxEdge = 1500)
                        }
                    }
            }
            if (loaded != null) {
                rawSourcePreviewBitmap = loaded
                sourcePreviewBitmap = loaded
                val smallW = 180
                val smallH = (loaded.height * smallW / loaded.width.coerceAtLeast(1)).coerceIn(60, 260)
                smallSourceBitmap = withContext(Dispatchers.Default) {
                    Bitmap.createScaledBitmap(loaded, smallW, smallH, true)
                }
                fallbackRenderedBitmap = null
                if (!preserveRestored) {
                    val initCfg = PhotoEditConfig()
                    editConfig = initCfg
                    hasUnsavedChanges = false
                    undoStack.reset(
                        StudioHistorySnapshot(
                            editConfig = initCfg,
                            activePresetName = null,
                            activeLutId = null,
                            lutIntensity = lutIntensity,
                            cropConfig = StudioCropConfig()
                        )
                    )
                    historyVersion++
                }
                isSpotWbActive = false
                isPipetteActive = false
                val cached = withContext(Dispatchers.IO) {
                    sessionViewModel?.persistMediaUriForProcessDeath(context, uri, isVideo = false)
                }
                if (!cached.isNullOrBlank()) {
                    restoredCachedPath = cached
                }
            } else {
                showEditorStatus(resources.getString(R.string.editor_load_failed))
            }
        }
        isLoadingPhoto = false
    }

    // Apply live crop/rotate/flip/straighten transform on preview bitmap
    LaunchedEffect(rawSourcePreviewBitmap, cropConfig, isVideoMedia) {
        if (isVideoMedia) return@LaunchedEffect
        val raw = rawSourcePreviewBitmap ?: return@LaunchedEffect
        if (!cropConfig.isModified) {
            if (sourcePreviewBitmap !== raw) {
                sourcePreviewBitmap = raw
                val smallW = 180
                val smallH = (raw.height * smallW / raw.width.coerceAtLeast(1)).coerceIn(60, 260)
                smallSourceBitmap = withContext(Dispatchers.Default) {
                    Bitmap.createScaledBitmap(raw, smallW, smallH, true)
                }
                fallbackRenderedBitmap = null
            }
            return@LaunchedEffect
        }
        val (transformed, smallBmp) = withContext(Dispatchers.Default) {
            val outBmp = try {
                applyStudioCropToBitmap(raw, cropConfig)
            } catch (_: Throwable) {
                raw
            }
            val smallW = 180
            val smallH = (outBmp.height * smallW / outBmp.width.coerceAtLeast(1)).coerceIn(60, 260)
            val scaled = Bitmap.createScaledBitmap(outBmp, smallW, smallH, true)
            outBmp to scaled
        }
        sourcePreviewBitmap = transformed
        smallSourceBitmap = smallBmp
        fallbackRenderedBitmap = null
    }

    var isMaskPreviewActive by remember { mutableStateOf(false) }
    var isFineRangeExpanded by remember { mutableStateOf(false) }
    var isStudioColorSwapProEnabled by remember { mutableStateOf(false) }
    var activeStudioSlotIndex by remember { mutableIntStateOf(0) }
    var studioPipetteMode by remember { mutableStateOf(SmartPipetteMode.PICK) }

    LaunchedEffect(editConfig.targetedColor.isActive) {
        if (!editConfig.targetedColor.isActive) {
            isMaskPreviewActive = false
            isFineRangeExpanded = false
            activeStudioSlotIndex = 0
            studioPipetteMode = SmartPipetteMode.PICK
        }
    }

    LaunchedEffect(studioPrimaryMode, currentUri) {
        if (studioPrimaryMode == StudioPrimaryMode.COLOR_SWAP) {
            studioColorSwapPromptPending = true
        } else {
            studioColorSwapPromptPending = false
            isMaskPreviewActive = false
        }
    }

    LaunchedEffect(isStudioColorSwapProEnabled) {
        if (!isStudioColorSwapProEnabled) {
            isFineRangeExpanded = false
            isMaskPreviewActive = false
            activeStudioSlotIndex = 0
            studioPipetteMode = SmartPipetteMode.PICK
        }
    }

    val studioBackdropState = rememberLiveGlassBackdropState()

    // Real-time GPU shader on Android 13+ (API 33+)
    LaunchedEffect(editConfig, isComparingOriginal, imageViewRef, sourcePreviewBitmap, activeLut, lutIntensity, splitWipeActive, splitWipePos, isVideoMedia, isMaskPreviewActive, activeStudioSlotIndex) {
        if (!isVideoMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            updateEditorImageViewShader(
                view = imageViewRef,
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
    }

    // Live Video Studio GLES shader updates across all Android versions
    LaunchedEffect(editConfig, isComparingOriginal, activeLut, lutIntensity, splitWipeActive, splitWipePos, isVideoMedia, isMaskPreviewActive, activeStudioSlotIndex) {
        if (isVideoMedia) {
            videoGlRenderer.updateEditorUniforms(
                config = editConfig,
                bypass = isComparingOriginal,
                activeLut = activeLut,
                lutIntensity = lutIntensity,
                splitWipePos = if (splitWipeActive) splitWipePos else -1f,
                maskPreview = isMaskPreviewActive,
                maskPreviewSlotIndex = activeStudioSlotIndex
            )
        }
    }

    // Live CPU preview fallback for Android 5–12 (API 21–32) so EVERY phone sees live edits!
    LaunchedEffect(editConfig, isComparingOriginal, sourcePreviewBitmap, activeLut, lutIntensity, isVideoMedia, isMaskPreviewActive, activeStudioSlotIndex) {
        if (!isVideoMedia && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val src = sourcePreviewBitmap ?: return@LaunchedEffect
            val hasLut = activeLut != null && lutIntensity > 0.004f
            val activeMaskSlot = if (isMaskPreviewActive) MultiSlotColorHelper.getSlot(editConfig.targetedColor, activeStudioSlotIndex) else editConfig.targetedColor
            val activeMask = activeMaskSlot.isActive && isMaskPreviewActive
            if (isComparingOriginal || (!editConfig.hasAnyEdit && !hasLut && !activeMask)) {
                fallbackRenderedBitmap = null
                return@LaunchedEffect
            }
            delay(45)
            val rendered = withContext(Dispatchers.Default) {
                var working: Bitmap? = null
                try {
                    val maxSide = 860
                    working = if (maxOf(src.width, src.height) > maxSide) {
                        val scale = maxSide.toFloat() / maxOf(src.width, src.height).toFloat()
                        Bitmap.createScaledBitmap(
                            src,
                            (src.width * scale).roundToInt().coerceAtLeast(1),
                            (src.height * scale).roundToInt().coerceAtLeast(1),
                            true
                        )
                    } else {
                        src
                    }
                    val out = applyFullPhotoEditToBitmap(
                        source = working,
                        config = editConfig,
                        activeLut = activeLut,
                        lutIntensity = lutIntensity,
                        bakeDateStamp = true,
                        maskPreview = activeMask,
                        maskPreviewSlotIndex = activeStudioSlotIndex
                    )
                    if (working !== src && working !== out) working.recycle()
                    out
                } catch (t: Throwable) {
                    Log.w("PhotoEditor", "Pre-Tiramisu live preview render skipped", t)
                    if (working != null && working !== src && !working.isRecycled) {
                        try { working.recycle() } catch (_: Throwable) {}
                    }
                    null
                }
            }
            if (rendered != null) {
                fallbackRenderedBitmap = rendered
            }
        }
    }

    // Live edited RGB + Hue Histogram computation (debounced for 60fps UI responsiveness)
    LaunchedEffect(editConfig, isComparingOriginal, smallSourceBitmap, activeLut, lutIntensity) {
        val tiny = smallSourceBitmap ?: return@LaunchedEffect
        delay(80)
        val hasLut = activeLut != null && lutIntensity > 0.004f
        val hist = withContext(Dispatchers.Default) {
            val gradedTiny = if (isComparingOriginal || (!editConfig.hasAnyEdit && !hasLut)) {
                tiny
            } else {
                applyFullPhotoEditToBitmap(
                    source = tiny,
                    config = editConfig,
                    activeLut = activeLut,
                    lutIntensity = lutIntensity,
                    bakeDateStamp = false
                )
            }
            val data = computeProHistogramData(gradedTiny, 48)
            if (gradedTiny !== tiny && !gradedTiny.isRecycled) gradedTiny.recycle()
            data
        }
        liveHistogram = hist
    }

    fun exportPhoto(andShare: Boolean, styleOverride: ExportLayoutStyle? = null, onSavedSuccess: (() -> Unit)? = null) {
        val uri = currentUri
        if (isVideoMedia || (uri == null && !usingSamplePhoto)) return
        if (isSavingPhoto || isBatchExporting) return
        val activeStyle = styleOverride ?: exportStyle
        isSavingPhoto = true
        coroutineScope.launch {
            var exportedUri: Uri? = null
            var hitOutOfMemory = false
            val ok = withContext(Dispatchers.IO) {
                fun runExportAttempt(maxEdgeLimit: Int): Boolean {
                    var rawBmp: Bitmap? = null
                    var croppedBmp: Bitmap? = null
                    var gradedBmp: Bitmap? = null
                    var styledBmp: Bitmap? = null
                    return try {
                        rawBmp = if (uri != null) {
                            decodeUprightBitmapFromUri(context, uri, maxEdge = maxEdgeLimit)
                        } else {
                            BitmapFactory.decodeResource(resources, R.drawable.mode_color_swap)
                        }
                        if (rawBmp != null) {
                            croppedBmp = if (cropConfig.isModified) {
                                applyStudioCropToBitmap(rawBmp, cropConfig)
                            } else {
                                rawBmp
                            }
                            gradedBmp = applyFullPhotoEditToBitmap(
                                source = croppedBmp,
                                config = editConfig,
                                activeLut = activeLut,
                                lutIntensity = lutIntensity,
                                bakeDateStamp = true
                            )
                            val outputBmp = if (activeStyle != ExportLayoutStyle.ORIGINAL) {
                                val caption = if (uri != null) {
                                    readShortExifCaption(
                                        context = context,
                                        uri = uri,
                                        peakNm = liveHistogram.peakWavelengthNm,
                                        w = gradedBmp.width,
                                        h = gradedBmp.height
                                    )
                                } else {
                                    "${gradedBmp.width}×${gradedBmp.height}"
                                }
                                styledBmp = buildExportStyleBitmap(
                                    context = context,
                                    original = croppedBmp,
                                    graded = gradedBmp,
                                    style = activeStyle,
                                    config = editConfig,
                                    activePresetName = activePresetName,
                                    metaCaption = caption
                                )
                                styledBmp
                            } else {
                                gradedBmp
                            }
                            val recipeComment = encodePresetShareCode(
                                CameraPreset(
                                    name = activePresetName ?: "SpectraS",
                                    kelvin = editConfig.kelvin,
                                    tint = editConfig.tint,
                                    contrast = editConfig.contrast,
                                    saturation = editConfig.saturation,
                                    channelSwap = editConfig.channelSwap,
                                    colorBands = editConfig.colorBands,
                                    lookGrade = editConfig.lookGrade,
                                    targetedColor = editConfig.targetedColor
                                )
                            )
                            saveOutputToGallery(
                                context = context,
                                rawBytes = null,
                                processedBitmap = outputBmp,
                                exifOrientation = ExifInterface.ORIENTATION_NORMAL,
                                presetRecipeComment = recipeComment
                            ) { saved ->
                                exportedUri = saved
                            }
                        } else {
                            false
                        }
                    } finally {
                        if (styledBmp != null && styledBmp !== gradedBmp && styledBmp !== croppedBmp && styledBmp !== rawBmp) styledBmp.recycle()
                        if (gradedBmp != null && gradedBmp !== croppedBmp && gradedBmp !== rawBmp) gradedBmp.recycle()
                        if (croppedBmp != null && croppedBmp !== rawBmp) croppedBmp.recycle()
                        rawBmp?.recycle()
                    }
                }

                val maxEdge = when (activeStyle) {
                    ExportLayoutStyle.SIDE_BY_SIDE -> 2048
                    ExportLayoutStyle.QR_RECIPE_CARD -> 2400
                    ExportLayoutStyle.BEFORE_AFTER -> 3200
                    ExportLayoutStyle.FILM_FRAME, ExportLayoutStyle.ORIGINAL -> 4096
                }
                try {
                    runExportAttempt(maxEdge)
                } catch (oom: OutOfMemoryError) {
                    SpectraLog.w("PhotoEditor", "Export OOM at edge=$maxEdge, retrying at 2048", oom)
                    System.gc()
                    try {
                        runExportAttempt(maxEdge.coerceAtMost(2048))
                    } catch (oom2: OutOfMemoryError) {
                        hitOutOfMemory = true
                        SpectraLog.e("PhotoEditor", "Export OOM even after 2048px retry", oom2)
                        false
                    } catch (e2: Throwable) {
                        SpectraLog.e("PhotoEditor", "Export retry failed", e2)
                        false
                    }
                } catch (e: Throwable) {
                    SpectraLog.e("PhotoEditor", "Export failed", e)
                    false
                }
            }
            isSavingPhoto = false
            if (ok) {
                hasUnsavedChanges = false
                val saved = exportedUri
                if (saved != null) {
                    lastExportedUri = saved
                    onPhotoSaved(saved)
                }
                showEditorStatus(resources.getString(R.string.editor_saved_status))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = andShare)
                if (andShare && saved != null) {
                    try {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, saved)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, resources.getString(R.string.editor_share_chooser))
                        )
                    } catch (t: Throwable) {
                        SpectraLog.w("PhotoEditor", "Failed to open photo share sheet", t)
                    }
                }
                onSavedSuccess?.invoke()
            } else {
                showEditorStatus(
                    resources.getString(
                        if (hitOutOfMemory) R.string.status_out_of_memory
                        else R.string.editor_save_failed
                    )
                )
            }
        }
    }

    fun exportReelVideo(andShare: Boolean, style: StudioReelStyle) {
        val uri = currentUri
        if (isVideoMedia || (uri == null && !usingSamplePhoto)) return
        if (isSavingPhoto || isExportingReel || isBatchExporting) return
        isExportingReel = true
        reelExportProgress = 0.02f
        coroutineScope.launch {
            val savedVideoUri = withContext(Dispatchers.Default) {
                var rawBmp: Bitmap? = null
                var srcBmp: Bitmap? = null
                try {
                    rawBmp = if (uri != null) {
                        decodeUprightBitmapFromUri(context, uri, maxEdge = 2160)
                    } else {
                        BitmapFactory.decodeResource(resources, R.drawable.mode_color_swap)
                    }
                    if (rawBmp != null) {
                        srcBmp = if (cropConfig.isModified) {
                            applyStudioCropToBitmap(rawBmp, cropConfig)
                        } else {
                            rawBmp
                        }
                        StudioReelVideoExporter.exportReelMp4(
                            context = context,
                            sourceBitmap = srcBmp,
                            config = editConfig,
                            style = style,
                            activePresetName = activePresetName,
                            activeLut = activeLut,
                            lutIntensity = lutIntensity,
                            onProgress = { p ->
                                coroutineScope.launch {
                                    reelExportProgress = p.coerceIn(0f, 1f)
                                }
                            }
                        )
                    } else {
                        null
                    }
                } catch (oom: OutOfMemoryError) {
                    SpectraLog.e("PhotoEditor", "Reel MP4 export OOM", oom)
                    null
                } catch (e: Throwable) {
                    SpectraLog.e("PhotoEditor", "Reel MP4 export failed", e)
                    null
                } finally {
                    if (srcBmp != null && srcBmp !== rawBmp) srcBmp.recycle()
                    rawBmp?.recycle()
                }
            }
            isExportingReel = false
            reelExportProgress = 0f
            if (savedVideoUri != null) {
                showExportStyleDialog = false
                showEditorStatus(resources.getString(R.string.status_reel_saved))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = andShare)
                if (andShare) {
                    try {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, savedVideoUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, resources.getString(R.string.editor_share_chooser))
                        )
                    } catch (t: Throwable) {
                        SpectraLog.w("PhotoEditor", "Share reel MP4 chooser failed", t)
                    }
                }
            } else {
                showEditorStatus(resources.getString(R.string.status_reel_failed))
            }
        }
    }

    fun exportGalleryVideo(andShare: Boolean, onSavedSuccess: (() -> Unit)? = null) {
        val uri = currentUri
        if (!isVideoMedia || uri == null || isExportingVideo || isSavingPhoto) return
        val cancelFlag = AtomicBoolean(false)
        videoExportCancelFlag = cancelFlag
        isCancellingVideoExport = false
        isExportingVideo = true
        videoExportProgress = 0.02f
        val wasPlaying = isVideoPlaying
        val exportTrimStart = videoTrimStartMs
        val exportTrimEnd = if (videoTrimEndMs > videoTrimStartMs) videoTrimEndMs else -1L
        try {
            videoMediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Throwable) {}
        coroutineScope.launch {
            val quality = VideoQualityOption.fromKey(editorPrefs.getString("video_quality", null))
            val codecOption = VideoCodecOption.fromKey(editorPrefs.getString("video_codec", null))
            val savedVideoUri = withContext(Dispatchers.Default) {
                try {
                    VideoStudioExporter.exportGradedVideoMp4(
                        context = context,
                        sourceUri = uri,
                        config = editConfig,
                        activeLut = activeLut,
                        lutIntensity = lutIntensity,
                        splitWipePos = if (splitWipeActive) splitWipePos else -1f,
                        quality = quality,
                        codecOption = codecOption,
                        keepOriginalAudio = !isVideoMuted,
                        trimStartMs = exportTrimStart,
                        trimEndMs = exportTrimEnd,
                        cancelFlag = cancelFlag,
                        onProgress = { p ->
                            coroutineScope.launch {
                                videoExportProgress = p.coerceIn(0f, 1f)
                            }
                        }
                    )
                } catch (t: Throwable) {
                    SpectraLog.e("PhotoEditor", "Video Studio MP4 export failed", t)
                    null
                }
            }
            val wasCancelled = cancelFlag.get()
            videoExportCancelFlag = null
            isCancellingVideoExport = false
            isExportingVideo = false
            videoExportProgress = 0f
            if (wasPlaying) {
                try {
                    videoMediaPlayer?.let { mp ->
                        if (!mp.isPlaying) mp.start()
                    }
                } catch (_: Throwable) {}
            }
            if (savedVideoUri != null) {
                hasUnsavedChanges = false
                lastExportedUri = savedVideoUri
                onVideoSaved(savedVideoUri)
                showEditorStatus(resources.getString(R.string.status_video_saved))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = andShare)
                if (andShare) {
                    try {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, savedVideoUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, resources.getString(R.string.editor_share_chooser))
                        )
                    } catch (_: Exception) {}
                }
                onSavedSuccess?.invoke()
            } else if (wasCancelled) {
                showEditorStatus(resources.getString(R.string.status_video_export_cancelled))
            } else {
                showEditorStatus(resources.getString(R.string.status_video_rec_failed))
            }
        }
    }

    val studioScrubController = rememberSliderScrubController()
    val isEffectivelyScrubbing = isAnySliderDragging || studioScrubController.isScrubbing
    val ghostChromeAlpha by animateFloatAsState(
        targetValue = if (isEffectivelyScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isEffectivelyScrubbing) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = androidx.compose.animation.core.FastOutSlowInEasing
        ),
        label = "edGhostAlpha"
    )

    val previewBmp = sourcePreviewBitmap
    var previewHistogram by remember { mutableStateOf<Array<FloatArray>?>(null) }
    LaunchedEffect(previewBmp) {
        studioBackdropState.publishFrame(previewBmp)
        previewHistogram = if (previewBmp != null && !previewBmp.isRecycled) {
            withContext(Dispatchers.Default) {
                computeBitmapHistogramRgb(previewBmp)
            }
        } else {
            null
        }
    }
    val allLooks = remember(savedPresets, experienceMode) {
        getAllBuiltInPresetsForMode(experienceMode) + savedPresets
    }
    val hasPhoto = !isVideoMedia && previewBmp != null
    val hasMedia = previewBmp != null || (isVideoMedia && studioVideoMeta != null)
    val strWbShort = stringResource(R.string.label_wb_short)
    val strTintShort = stringResource(R.string.label_tint)
    val strEvShort = stringResource(R.string.label_ev_short)
    val strBadgeSwap = stringResource(R.string.badge_channel_swap)
    val strTapWb = stringResource(R.string.status_tap_wb)
    val strTapColor = stringResource(R.string.status_tap_color)
    val strCancelPick = stringResource(R.string.action_cancel_pick)
    val strCompareBanner = stringResource(R.string.editor_compare_banner)

    fun requestExitStudio() {
        if (hasUnsavedChanges && hasMedia && (editConfig.hasAnyEdit || cropConfig.isModified || (activeLut != null && lutIntensity > 0.004f))) {
            showUnsavedExitDialog = true
        } else {
            onSwitchToCamera(experienceMode == ExperienceMode.PRO)
        }
    }

    BackHandler(enabled = true) {
        when {
            isExportingVideo -> {
                isCancellingVideoExport = true
                videoExportCancelFlag?.set(true)
            }
            isSavingPhoto || isExportingReel || isBatchExporting || isExportingLut -> Unit
            showUnsavedExitDialog -> showUnsavedExitDialog = false
            showSavePresetDialog -> showSavePresetDialog = false
            showExportStyleDialog -> showExportStyleDialog = false
            showCropDialog -> showCropDialog = false
            showStudioMoreMenu -> showStudioMoreMenu = false
            isPipetteActive || isSpotWbActive -> {
                isPipetteActive = false
                isSpotWbActive = false
            }
            splitWipeActive -> splitWipeActive = false
            studioFocusedSubSheet != StudioFocusedSubSheet.NONE -> {
                studioFocusedSubSheet = StudioFocusedSubSheet.NONE
            }
            studioPrimaryMode != StudioPrimaryMode.NONE -> {
                studioPrimaryMode = StudioPrimaryMode.NONE
            }
            else -> requestExitStudio()
        }
    }

    KeepScreenOn(
        enabled = isSavingPhoto || isExportingVideo || isExportingReel || isBatchExporting || isExportingLut || (isVideoMedia && isVideoPlaying)
    )

    CompositionLocalProvider(
        LocalSliderScrubController provides studioScrubController,
        LocalLiveGlassBackdrop provides studioBackdropState
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LightroomTokens.CanvasBlack)
    ) {
        if (hasMedia && !isVideoMedia) {
            CameraAmbientBleedLayer(
                backdropState = studioBackdropState,
                modifier = Modifier.fillMaxSize()
            )
        }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {

        // 1) ÜST BAR (Birebir Lightroom Android): [←]   [↶] [↷] [👁] [Paylaş] [Kaydet] [⋮]
        val topCanUndo = historyVersion >= 0 && undoStack.canUndo
        val topCanRedo = historyVersion >= 0 && undoStack.canRedo
        val canResetStudio = editConfig.hasAnyEdit || activeLut != null || cropConfig.isModified
        StudioTopActionBar(
            hasMedia = hasMedia,
            isVideoMedia = isVideoMedia,
            isComparingOriginal = isComparingOriginal,
            isSavingPhoto = isSavingPhoto,
            isExportingVideo = isExportingVideo,
            isBatchExporting = isBatchExporting,
            topCanUndo = topCanUndo,
            topCanRedo = topCanRedo,
            canResetStudio = canResetStudio,
            splitWipeActive = splitWipeActive,
            exportStyle = exportStyle,
            editConfig = editConfig,
            showStudioHistogram = showStudioHistogram,
            showMoreMenu = showStudioMoreMenu,
            strBadgeSwap = strBadgeSwap,
            onShowMoreMenuChange = { showStudioMoreMenu = it },
            onExitClick = { requestExitStudio() },
            onUndoClick = {
                undoStack.undo()?.let { snap ->
                    applyHistorySnapshot(snap)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showEditorStatus(resources.getString(R.string.status_undone))
                }
            },
            onRedoClick = {
                undoStack.redo()?.let { snap ->
                    applyHistorySnapshot(snap)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showEditorStatus(resources.getString(R.string.status_redone))
                }
            },
            onComparingOriginalChange = { isComparingOriginal = it },
            onExportClick = { andShare ->
                if (isVideoMedia) exportGalleryVideo(andShare = andShare)
                else exportPhoto(andShare = andShare)
            },
            onOpenPhotoClick = {
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenVideoClick = {
                videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            onSplitWipeToggle = { splitWipeActive = !splitWipeActive },
            onOpenExportStyleDialog = { forVideo ->
                exportDialogIsVideo = forVideo
                showExportStyleDialog = true
            },
            onOpenBatchClick = {
                batchPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onToggleChannelSwap = {
                val next = !editConfig.channelSwap
                editConfig = editConfig.copy(channelSwap = next)
                showEditorStatus(
                    resources.getString(
                        if (next) R.string.status_channel_swap_on
                        else R.string.status_channel_swap_off
                    )
                )
            },
            onToggleHistogram = { showStudioHistogram = !showStudioHistogram },
            onOpenGalleryClick = {
                if (!openGallerySafely(context, lastExportedUri ?: currentUri)) {
                    showEditorStatus(resources.getString(R.string.status_gallery_open_failed))
                }
            },
            onResetAll = {
                editConfig = PhotoEditConfig()
                activeLut = null
                lutIntensity = 1f
                cropConfig = StudioCropConfig()
                splitWipeActive = false
                activePresetName = null
                isSpotWbActive = false
                isPipetteActive = false
                hasUnsavedChanges = false
                showEditorStatus(resources.getString(R.string.editor_reset_done))
            }
        )

        // 2) ANA TUVAL VE DÜZENLEME YERLEŞİMİ (Dar ekranda üst/alt Column, >=600dp yatayda yan yana Row)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isExpandedLandscape = maxWidth >= 600.dp && maxWidth > maxHeight

            val studioCanvasArea: @Composable (Modifier) -> Unit = { areaMod ->
                StudioCanvasArea(
                    modifier = areaMod,
                    context = context,
                    resources = resources,
                    haptic = haptic,
                    appLocale = appLocale,
                    hasMedia = hasMedia,
                    isVideoMedia = isVideoMedia,
                    isLoadingPhoto = isLoadingPhoto,
                    isSavingPhoto = isSavingPhoto,
                    isComparingOriginal = isComparingOriginal,
                    showCropDialog = showCropDialog,
                    hasModalDialogOpen = showSavePresetDialog || showExportStyleDialog || showUnsavedExitDialog,
                    isSpotWbActive = isSpotWbActive,
                    isPipetteActive = isPipetteActive,
                    splitWipeActive = splitWipeActive,
                    splitWipePos = splitWipePos,
                    canvasZoom = canvasZoom,
                    canvasPan = canvasPan,
                    cropConfig = cropConfig,
                    editConfig = editConfig,
                    activeLut = activeLut,
                    lutIntensity = lutIntensity,
                    previewBmp = previewBmp,
                    fallbackRenderedBitmap = fallbackRenderedBitmap,
                    imageViewRef = imageViewRef,
                    lastCapturedUri = lastCapturedUri,
                    currentUri = currentUri,
                    studioVideoMeta = studioVideoMeta,
                    videoGlRenderer = videoGlRenderer,
                    videoMediaPlayer = videoMediaPlayer,
                    isVideoPlaying = isVideoPlaying,
                    isVideoMuted = isVideoMuted,
                    videoCurrentMs = videoCurrentMs,
                    videoTrimStartMs = videoTrimStartMs,
                    videoTrimEndMs = videoTrimEndMs,
                    pickedMarkerPos = pickedMarkerPos,
                    editorPrefs = editorPrefs,
                    liveHistogram = liveHistogram,
                    histogramDisplayMode = histogramDisplayMode,
                    showStudioHistogram = showStudioHistogram,
                    statusText = statusText,
                    studioPrimaryMode = studioPrimaryMode,
                    studioColorSwapPromptPending = studioColorSwapPromptPending,
                    isMaskPreviewActive = isMaskPreviewActive,
                    activeStudioSlotIndex = activeStudioSlotIndex,
                    studioPipetteMode = studioPipetteMode,
                    studioBackdropState = studioBackdropState,
                    ghostChromeAlpha = ghostChromeAlpha,
                    strTintShort = strTintShort,
                    strEvShort = strEvShort,
                    strBadgeSwap = strBadgeSwap,
                    strTapWb = strTapWb,
                    strTapColor = strTapColor,
                    strCancelPick = strCancelPick,
                    strCompareBanner = strCompareBanner,
                    onOpenPhotoClick = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onOpenVideoClick = {
                        videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    onLoadSampleDemoPhoto = { loadSampleDemoPhoto() },
                    onUseLastCapturedUri = { currentUri = lastCapturedUri },
                    onCanvasZoomChange = { canvasZoom = it },
                    onCanvasPanChange = { canvasPan = it },
                    onEditConfigChange = { editConfig = it },
                    onPickedMarkerPosChange = { pickedMarkerPos = it },
                    onSpotWbActiveChange = { isSpotWbActive = it },
                    onPipetteActiveChange = { isPipetteActive = it },
                    onColorSwapPromptPendingChange = { studioColorSwapPromptPending = it },
                    onPrimaryModeChange = { studioPrimaryMode = it },
                    onFocusedSubSheetChange = { studioFocusedSubSheet = it },
                    onShowStatus = { showEditorStatus(it) },
                    onVideoMediaPlayerChange = { videoMediaPlayer = it },
                    onImageViewRefChange = { imageViewRef = it },
                    onSplitWipePosChange = { splitWipePos = it },
                    onHistogramDisplayModeChange = { histogramDisplayMode = it },
                    onVideoPlayingChange = { isVideoPlaying = it },
                    onVideoMutedChange = { isVideoMuted = it },
                    onVideoCurrentMsChange = { videoCurrentMs = it },
                    onVideoTrimChange = { newStart, newEnd ->
                        videoTrimStartMs = newStart
                        videoTrimEndMs = newEnd
                    }
                )
            }

            val studioPanelArea: @Composable (Boolean) -> Unit = { isSide ->
                if (hasMedia && !isSpotWbActive && !isPipetteActive) {
                    LightroomStudioBottomSheet(
                        editConfig = editConfig,
                        isVideoMedia = isVideoMedia,
                        cropModified = cropConfig.isModified,
                        allLooks = allLooks,
                        savedLuts = savedLuts,
                        activeLut = activeLut,
                        lutIntensity = lutIntensity,
                        liveHistogram = liveHistogram,
                        previewHistogram = previewHistogram,
                        appLocale = appLocale,
                        primaryMode = studioPrimaryMode,
                        activeEditTool = studioEditTool,
                        focusedSubSheet = studioFocusedSubSheet,
                        selectedColorBands = selectedColorBands,
                        isMultiBandMode = isMultiBandMode,
                        activeStudioSlotIndex = activeStudioSlotIndex,
                        studioPipetteMode = studioPipetteMode,
                        isPipetteActive = isPipetteActive,
                        isSpotWbActive = isSpotWbActive,
                        isMaskPreviewActive = isMaskPreviewActive,
                        isStudioColorSwapProEnabled = isStudioColorSwapProEnabled,
                        ghostChromeAlpha = ghostChromeAlpha,
                        onPrimaryModeChange = { nextMode ->
                            val enteringColorSwap = nextMode == StudioPrimaryMode.COLOR_SWAP
                            val leavingColorSwap = studioPrimaryMode == StudioPrimaryMode.COLOR_SWAP && !enteringColorSwap
                            studioPrimaryMode = nextMode
                            isSpotWbActive = false
                            isPipetteActive = false
                            if (enteringColorSwap) {
                                studioColorSwapPromptPending = true
                            } else if (leavingColorSwap) {
                                studioColorSwapPromptPending = false
                                isMaskPreviewActive = false
                            }
                        },
                        onEditToolChange = { studioEditTool = it },
                        onFocusedSubSheetChange = { studioFocusedSubSheet = it },
                        onOpenCrop = { showCropDialog = true },
                        onRunAutoEnhance = {
                            val bmp = previewBmp
                            if (bmp != null && !bmp.isRecycled) {
                                val (k, t) = computePhotoAutoWb(bmp)
                                val recContrast = computePhotoAutoContrast(bmp)
                                editConfig = editConfig.copy(kelvin = k, tint = t, contrast = recContrast)
                                showEditorStatus(resources.getString(R.string.editor_auto_wb_done))
                            }
                        },
                        onRunAutoWb = {
                            val bmp = previewBmp
                            if (bmp != null && !bmp.isRecycled) {
                                val (k, t) = computePhotoAutoWb(bmp)
                                editConfig = editConfig.copy(kelvin = k, tint = t)
                                showEditorStatus(resources.getString(R.string.editor_auto_wb_done))
                            }
                        },
                        onToggleSpotWb = {
                            isSpotWbActive = !isSpotWbActive
                            if (isSpotWbActive) isPipetteActive = false
                        },
                        onEditConfigChange = { editConfig = it },
                        onApplyPreset = { preset -> applyPresetToEditor(preset) },
                        onSavePresetClick = { showSavePresetDialog = true },
                        onScanQrClick = { qrScanLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onDeleteCustomPreset = { preset ->
                            onDeleteCustomPreset(preset)
                            showEditorStatus(resources.getString(R.string.status_preset_deleted, preset.name))
                        },
                        onSelectLut = { activeLut = it },
                        onLutIntensityChange = { lutIntensity = it },
                        onImportCubeClick = { cubePickerLauncher.launch("*/*") },
                        onExportCubeClick = {
                            if (!isExportingLut) {
                                isExportingLut = true
                                coroutineScope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            CubeLutEngine.exportGradeAsCube(
                                                context = context,
                                                title = "SpectraS_${activePresetName ?: "Studio"}_${System.currentTimeMillis() / 1000L}",
                                                config = editConfig,
                                                activeLut = activeLut,
                                                lutIntensity = lutIntensity,
                                                shareAfterSave = true
                                            )
                                        }
                                    } finally {
                                        isExportingLut = false
                                    }
                                }
                            }
                        },
                        onDeleteLut = onLutDeleted,
                        onSelectedBandsChange = { selectedColorBands = it },
                        onMultiBandModeChange = { isMultiBandMode = it },
                        onProEnabledChange = { isStudioColorSwapProEnabled = it },
                        onActivatePipette = {
                            isPipetteActive = true
                            isSpotWbActive = false
                        },
                        onQuickSelectSource = { src ->
                            editConfig = editConfig.copy(
                                targetedColor = TargetedColorConfig(
                                    targetHue = src.hue,
                                    targetSat = 0.85f,
                                    targetLum = 0.50f,
                                    hueWidth = 22f,
                                    hueFeather = 18f,
                                    isActive = true,
                                    previewColorInt = src.previewColorInt
                                )
                            )
                            studioColorSwapPromptPending = false
                            isPipetteActive = false
                            showEditorStatus(resources.getString(R.string.status_color_picked, resources.getString(src.labelRes)))
                        },
                        onSelectSlot = { activeStudioSlotIndex = it },
                        onSelectPipetteMode = { studioPipetteMode = it },
                        onMaskPreviewChange = { isMaskPreviewActive = it },
                        onDraggingChange = { isAnySliderDragging = it },
                        onStatusMessage = { showEditorStatus(it) },
                        canUndo = topCanUndo,
                        canRedo = topCanRedo,
                        canReset = canResetStudio,
                        onUndo = {
                            undoStack.undo()?.let { snap ->
                                applyHistorySnapshot(snap)
                                showEditorStatus(resources.getString(R.string.status_undone))
                            }
                        },
                        onRedo = {
                            undoStack.redo()?.let { snap ->
                                applyHistorySnapshot(snap)
                                showEditorStatus(resources.getString(R.string.status_redone))
                            }
                        },
                        onResetAll = {
                            editConfig = PhotoEditConfig()
                            activeLut = null
                            lutIntensity = 1f
                            cropConfig = StudioCropConfig()
                            splitWipeActive = false
                            activePresetName = null
                            isSpotWbActive = false
                            isPipetteActive = false
                            isMaskPreviewActive = false
                            studioColorSwapPromptPending = (studioPrimaryMode == StudioPrimaryMode.COLOR_SWAP)
                            hasUnsavedChanges = false
                            showEditorStatus(resources.getString(R.string.editor_reset_done))
                        },
                        isSidePane = isSide
                    )
                }
            }

            if (isExpandedLandscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    studioCanvasArea(Modifier.weight(1f).fillMaxHeight())
                    if (hasMedia && !isSpotWbActive && !isPipetteActive) {
                        Box(
                            modifier = Modifier
                                .width(340.dp)
                                .fillMaxHeight()
                                .liquidGlassPanel(
                                    cornerRadius = 24.dp,
                                    tintColor = Color(0xFF0A0E16),
                                    tintAlpha = 0.84f,
                                    elevated = true,
                                    shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                                )
                        ) {
                            studioPanelArea(true)
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    studioCanvasArea(Modifier.weight(1f).fillMaxWidth())
                    studioPanelArea(false)
                }
            }
        }
    }
    }


    // Canlı Önizlemeli Kaydetme & Paylaşım Stili Diyaloğu (Fotoğraf Kartları + Tek Tuş Reels MP4 Videosu)
    if (showExportStyleDialog && hasPhoto) {
        StudioExportStyleDialog(
            sourcePreviewBitmap = sourcePreviewBitmap,
            editConfig = editConfig,
            activePresetName = activePresetName,
            activeLut = activeLut,
            lutIntensity = lutIntensity,
            liveHistogram = liveHistogram,
            exportStyle = exportStyle,
            exportDialogIsVideo = exportDialogIsVideo,
            selectedReelStyle = selectedReelStyle,
            isExportingReel = isExportingReel,
            reelExportProgress = reelExportProgress,
            isSavingPhoto = isSavingPhoto,
            onDismiss = { if (!isExportingReel) showExportStyleDialog = false },
            onExportDialogIsVideoChange = { exportDialogIsVideo = it },
            onExportStyleChange = { exportStyle = it },
            onSelectedReelStyleChange = { selectedReelStyle = it },
            onExportPhoto = { andShare, styleOverride ->
                exportPhoto(andShare = andShare, styleOverride = styleOverride)
            },
            onExportReelVideo = { andShare, reelStyle ->
                exportReelVideo(andShare = andShare, style = reelStyle)
            }
        )
    }

    // Stüdyo ayarlarını ortak Özel Ön Ayar olarak kaydetme diyalogu (Canlı Kamerada da çalışır!)
    SavePresetDialog(
        visible = showSavePresetDialog,
        presetNameInput = presetNameInput,
        onPresetNameChange = { presetNameInput = it },
        summaryText = "$strWbShort ${editConfig.kelvin.toInt()}K · $strTintShort ${formatSigned(editConfig.tint)} · C ${String.format(appLocale, "%.2f", editConfig.contrast)}x · S ${String.format(appLocale, "%.2f", editConfig.saturation)}x${if (editConfig.channelSwap) " · $strBadgeSwap" else ""}",
        onDismiss = { showSavePresetDialog = false },
        onConfirmSave = {
            val trimmed = presetNameInput.trim()
            if (trimmed.isNotEmpty()) {
                onSaveCustomPreset(
                    CameraPreset(
                        name = trimmed,
                        kelvin = editConfig.kelvin,
                        tint = editConfig.tint,
                        contrast = editConfig.contrast,
                        saturation = editConfig.saturation,
                        channelSwap = editConfig.channelSwap,
                        colorBands = editConfig.colorBands,
                        lookGrade = editConfig.lookGrade,
                        targetedColor = editConfig.targetedColor
                    )
                )
                presetNameInput = ""
                showSavePresetDialog = false
                showEditorStatus(resources.getString(R.string.status_preset_saved, trimmed))
            } else {
                showEditorStatus(resources.getString(R.string.status_enter_name))
            }
        }
    )

    val cropSrc = rawSourcePreviewBitmap
    if (showCropDialog && !isVideoMedia && cropSrc != null && !cropSrc.isRecycled) {
        StudioCropDialog(
            rawSourceBitmap = cropSrc,
            initialCrop = cropConfig,
            onDismiss = { showCropDialog = false },
            onApply = { nextCrop ->
                cropConfig = nextCrop
                showCropDialog = false
            }
        )
    }

    if (isBatchExporting) {
        BatchExportProgressDialog(
            completed = batchCompleted,
            total = batchTotal
        )
    }

    if (isExportingVideo) {
        LiquidGlassDialog(
            onDismissRequest = {},
            maxWidth = 360.dp,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.video_studio_exporting),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${(videoExportProgress * 100f).roundToInt()}%",
                        color = LiquidGlassTokens.AccentCrystal,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmAction = {
                LiquidGlassPillButton(
                    enabled = !isCancellingVideoExport,
                    style = if (isCancellingVideoExport) LiquidButtonStyle.SUBTLE else LiquidButtonStyle.DESTRUCTIVE,
                    minHeight = 38.dp,
                    onClick = {
                        isCancellingVideoExport = true
                        videoExportCancelFlag?.set(true)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = if (isCancellingVideoExport) LiquidGlassTokens.TextSecondary else Color(0xFFFFD8DB),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        ) {
            LiquidGlassProgressBar(
                progress = videoExportProgress.coerceIn(0.02f, 1f)
            )
        }
    }


    if (showUnsavedExitDialog) {
        StudioUnsavedExitDialog(
            isSavingPhoto = isSavingPhoto,
            isExportingVideo = isExportingVideo,
            isBatchExporting = isBatchExporting,
            onDismiss = { showUnsavedExitDialog = false },
            onSaveAndExit = {
                showUnsavedExitDialog = false
                if (isVideoMedia) {
                    exportGalleryVideo(andShare = false) {
                        onSwitchToCamera(experienceMode != ExperienceMode.AESTHETIC)
                    }
                } else {
                    exportPhoto(andShare = false) {
                        onSwitchToCamera(experienceMode != ExperienceMode.AESTHETIC)
                    }
                }
            },
            onDiscardAndExit = {
                showUnsavedExitDialog = false
                onSwitchToCamera(experienceMode != ExperienceMode.AESTHETIC)
            }
        )
    }
}
}
