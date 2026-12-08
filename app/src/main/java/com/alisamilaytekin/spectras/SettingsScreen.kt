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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import androidx.core.content.FileProvider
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

@Composable
internal fun ResetAllConfirmDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    // Tümünü Sıfırla Onay Diyalogu
    if (visible) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = IrPalette.SurfaceElevated,
            titleContentColor = IrPalette.TextPrimary,
            textContentColor = IrPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.dialog_reset_all_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_reset_all_message),
                    fontSize = 14.sp,
                    color = IrPalette.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmReset,
                    colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrAmber)
                ) {
                    Text(stringResource(R.string.dialog_confirm), color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_cancel), color = IrPalette.TextSecondary)
                }
            }
        )
    }
}

@Composable
internal fun CameraPresetsDialog(
    visible: Boolean,
    experienceMode: ExperienceMode,
    savedPresets: List<CameraPreset>,
    isAutoMode: Boolean,
    kelvinValue: Float,
    tintValue: Float,
    channelSwapEnabled: Boolean,
    colorBandsConfig: ColorBandsConfig,
    strWbShort: String,
    strTintShort: String,
    strBadgeSwap: String,
    appLocale: Locale,
    onDismiss: () -> Unit,
    onApplyPreset: (CameraPreset) -> Unit,
    onScanQrClick: () -> Unit,
    onNewPresetClick: () -> Unit,
    onImportPreset: (CameraPreset) -> Unit,
    onDeletePreset: (CameraPreset) -> Unit,
    onShowStatus: (String) -> Unit
) {
    // Görünümler & Ön Ayarlar Listesi Diyalogu (Hazır Kızılötesi/Sinema Görünümleri + Özel Ön Ayarlar)
    if (visible) {
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
        val applyPresetToCamera: (CameraPreset) -> Unit = { preset -> onApplyPreset(preset) }
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = IrPalette.SurfaceElevated,
            titleContentColor = IrPalette.TextPrimary,
            textContentColor = IrPalette.TextSecondary,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.dialog_presets_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "QR",
                            color = IrPalette.IrTeal,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(IrPalette.IrTeal.copy(alpha = 0.14f))
                                .clickable {
                                    onScanQrClick()
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                        Text(
                            text = "Import",
                            color = IrPalette.IrCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(IrPalette.IrCyan.copy(alpha = 0.14f))
                                .clickable {
                                    try {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        val imported = decodePresetShareCode(clipText)
                                        if (imported != null) {
                                            onImportPreset(imported)
                                        } else {
                                            onShowStatus("Copy a SPECTRAS1:... code first")
                                        }
                                    } catch (_: Exception) {
                                        onShowStatus("Copy a SPECTRAS1:... code first")
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                        Text(
                            text = stringResource(R.string.dialog_presets_new),
                            color = IrPalette.IrAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(IrPalette.IrAmber.copy(alpha = 0.14f))
                                .clickable { onNewPresetClick() }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    item(key = "hdr_builtin") {
                        Text(
                            text = stringResource(R.string.presets_section_builtin),
                            color = IrPalette.IrAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                        )
                    }
                    val modeOrderedBuiltIns = getAllBuiltInPresetsForMode(experienceMode)
                    items(modeOrderedBuiltIns, key = { "bi_${it.name}" }) { preset ->
                        val isMatching = !isAutoMode &&
                            abs(kelvinValue - preset.kelvin) < 5f &&
                            abs(tintValue - preset.tint) < 1f &&
                            channelSwapEnabled == preset.channelSwap &&
                            colorBandsConfig == preset.colorBands
                        val dotColor = Color(preset.accentHex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    if (isMatching) dotColor.copy(alpha = 0.18f)
                                    else Color.White.copy(alpha = 0.05f)
                                )
                                .border(
                                    1.dp,
                                    if (isMatching) dotColor else Color.White.copy(alpha = 0.10f),
                                    RoundedCornerShape(11.dp)
                                )
                                .clickable { applyPresetToCamera(preset) }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = preset.name,
                                        color = if (isMatching) dotColor else IrPalette.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$strWbShort ${preset.kelvin.toInt()}K · C ${String.format(appLocale, "%.2f", preset.contrast)}x · S ${String.format(appLocale, "%.2f", preset.saturation)}x",
                                        color = IrPalette.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (preset.channelSwap) {
                                    Text(
                                        text = strBadgeSwap,
                                        color = IrPalette.IrCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(IrPalette.IrCyan.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "QR",
                                    color = IrPalette.IrTeal,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(IrPalette.IrTeal.copy(alpha = 0.14f))
                                        .clickable {
                                            coroutineScope.launch(Dispatchers.IO) {
                                                PresetQrRecipeEngine.shareStandalonePresetQrCard(context, preset)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    item(key = "hdr_custom") {
                        Text(
                            text = stringResource(R.string.presets_section_custom),
                            color = IrPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    if (savedPresets.isEmpty()) {
                        item(key = "empty_custom") {
                            Text(
                                text = stringResource(R.string.dialog_presets_empty),
                                color = IrPalette.TextTertiary,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        items(savedPresets, key = { "u_${it.name}" }) { preset ->
                            val isMatching = !isAutoMode &&
                                abs(kelvinValue - preset.kelvin) < 5f &&
                                abs(tintValue - preset.tint) < 1f &&
                                channelSwapEnabled == preset.channelSwap
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (isMatching) IrPalette.IrAmber.copy(alpha = 0.18f)
                                        else Color.White.copy(alpha = 0.05f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isMatching) IrPalette.IrAmber else Color.White.copy(alpha = 0.10f),
                                        RoundedCornerShape(11.dp)
                                    )
                                    .clickable { applyPresetToCamera(preset) }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        color = if (isMatching) IrPalette.IrAmber else IrPalette.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$strWbShort ${preset.kelvin.toInt()}K · $strTintShort ${formatSigned(preset.tint)} · C ${String.format(appLocale, "%.2f", preset.contrast)}x${if (preset.channelSwap) " · $strBadgeSwap" else ""}",
                                        color = IrPalette.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(IrPalette.IrTeal.copy(alpha = 0.14f))
                                        .clickable {
                                            coroutineScope.launch(Dispatchers.IO) {
                                                PresetQrRecipeEngine.shareStandalonePresetQrCard(context, preset)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "QR",
                                        color = IrPalette.IrTeal,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            try {
                                                val code = encodePresetShareCode(preset)
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("SpectraS Preset", code))
                                                onShowStatus("Copied preset: ${preset.name}")
                                            } catch (_: Exception) {}
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "⤴",
                                        color = IrPalette.IrCyan,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeletePreset(preset) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "✕",
                                        color = IrPalette.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_close), color = IrPalette.TextSecondary)
                }
            }
        )
    }

}

@Composable
internal fun SavePresetDialog(
    visible: Boolean,
    presetNameInput: String,
    onPresetNameChange: (String) -> Unit,
    summaryText: String,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    // Ön Ayar Kaydet Diyalogu
    if (visible) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = IrPalette.SurfaceElevated,
            titleContentColor = IrPalette.TextPrimary,
            textContentColor = IrPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.dialog_save_preset_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = summaryText,
                        color = IrPalette.IrAmber,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = onPresetNameChange,
                        label = { Text(stringResource(R.string.dialog_preset_name_label)) },
                        placeholder = { Text(stringResource(R.string.dialog_preset_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = IrPalette.TextPrimary,
                            unfocusedTextColor = IrPalette.TextPrimary,
                            focusedBorderColor = IrPalette.IrAmber,
                            unfocusedBorderColor = IrPalette.BorderSubtle,
                            focusedLabelColor = IrPalette.IrAmber,
                            unfocusedLabelColor = IrPalette.TextSecondary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmSave,
                    colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrAmber)
                ) {
                    Text(stringResource(R.string.dialog_save), color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_cancel), color = IrPalette.TextSecondary)
                }
            }
        )
    }
}

@Composable
internal fun CameraSettingsDialog(
    visible: Boolean,
    experienceMode: ExperienceMode,
    activeLanguage: AppLanguage,
    gridGuideMode: GridGuideMode,
    showLevel: Boolean,
    supportsRaw: Boolean,
    rawEnabled: Boolean,
    processZeroEnabled: Boolean,
    supportsOis: Boolean,
    supportsVideoEis: Boolean,
    stabilizationEnabled: Boolean,
    hasFrontCamera: Boolean,
    mirrorFrontCamera: Boolean,
    supportsManualFocus: Boolean,
    manualFocusUiEnabled: Boolean,
    hasAvailableResolutions: Boolean,
    selectedResolution: Size?,
    cameraDiagSummary: String,
    strResFallback: String,
    onDismiss: () -> Unit,
    onSwitchExperienceMode: (ExperienceMode) -> Unit,
    onOpenColorSwapShowcase: () -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onCycleGridGuide: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleRaw: () -> Unit,
    onToggleProcessZero: () -> Unit,
    onToggleStabilization: () -> Unit,
    onToggleMirrorFront: () -> Unit,
    onToggleManualFocus: () -> Unit,
    onOpenResolutionDialog: () -> Unit,
    onShowStatus: (String) -> Unit
) {
    // Ayarlar & Deneyim Modu Değiştirme Diyalogu (üst çubuktaki ⚙ simgesinden her zaman erişilir)
    if (visible) {
        val context = LocalContext.current
        val resources = LocalResources.current
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = IrPalette.SurfaceElevated,
            titleContentColor = IrPalette.TextPrimary,
            textContentColor = IrPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.settings_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "sec_exp") {
                        Text(
                            text = stringResource(R.string.settings_exp_section),
                            color = IrPalette.IrAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val expItems = listOf(
                        Triple(ExperienceMode.COLOR_SWAP, IrPalette.IrTeal, R.string.exp_color_swap_title to R.string.exp_color_swap_tags),
                        Triple(ExperienceMode.AESTHETIC, IrPalette.IrMagenta, R.string.exp_aesthetic_title to R.string.exp_aesthetic_tags),
                        Triple(ExperienceMode.PRO, IrPalette.IrAmber, R.string.exp_pro_title to R.string.exp_pro_tags)
                    )
                    items(expItems, key = { it.first.prefKey }) { (mode, accent, resPair) ->
                        val isSel = experienceMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                                .border(
                                    1.dp,
                                    if (isSel) accent else Color.White.copy(alpha = 0.10f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSwitchExperienceMode(mode) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(resPair.first),
                                    color = if (isSel) accent else IrPalette.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(resPair.second),
                                    color = IrPalette.TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (isSel) {
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(accent))
                            }
                        }
                    }

                    item(key = "open_color_showcase") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IrPalette.IrTeal.copy(alpha = 0.12f))
                                .border(0.9.dp, IrPalette.IrTeal.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .clickable { onOpenColorSwapShowcase() }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                SparkleAutoIcon(tint = IrPalette.IrTeal, modifier = Modifier.size(15.dp))
                                Text(
                                    text = stringResource(R.string.settings_open_showcase),
                                    color = IrPalette.IrTeal,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text("→", color = IrPalette.IrTeal, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    item(key = "sec_lang") {
                        Text(
                            text = stringResource(R.string.settings_language_section),
                            color = IrPalette.IrCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .semantics { heading() }
                        )
                    }
                    item(key = "tool_lang") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(0.8.dp, IrPalette.IrCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { onOpenLanguageDialog() }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlobeIcon(tint = IrPalette.IrCyan, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.settings_language),
                                    color = IrPalette.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = activeLanguage.nativeName,
                                color = IrPalette.IrCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    item(key = "sec_tools") {
                        Text(
                            text = stringResource(R.string.settings_tools_section),
                            color = IrPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .semantics { heading() }
                        )
                    }
                    item(key = "tool_grid") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable { onCycleGridGuide() }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_grid),
                                color = IrPalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = gridGuideMode.badgeLabel,
                                color = if (gridGuideMode != GridGuideMode.OFF) IrPalette.IrAmber else IrPalette.TextSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    item(key = "tool_level") {
                        SettingsToggleRow(
                            label = stringResource(R.string.settings_level),
                            checked = showLevel,
                            accentColor = IrPalette.IrEmerald,
                            onToggle = onToggleLevel
                        )
                    }
                    if (supportsRaw) {
                        item(key = "tool_raw") {
                            SettingsToggleRow(
                                label = stringResource(R.string.settings_raw),
                                checked = rawEnabled,
                                accentColor = IrPalette.IrAmber,
                                onToggle = onToggleRaw
                            )
                        }
                    }
                    item(key = "tool_process_zero") {
                        SettingsToggleRow(
                            label = stringResource(R.string.settings_process_zero),
                            checked = processZeroEnabled,
                            accentColor = IrPalette.IrEmerald,
                            onToggle = onToggleProcessZero
                        )
                    }
                    if (supportsOis || supportsVideoEis) {
                        item(key = "tool_stabilization") {
                            val stabModeSuffix = when {
                                supportsOis && supportsVideoEis -> stringResource(R.string.settings_stabilization_ois_eis)
                                supportsOis -> stringResource(R.string.settings_stabilization_ois)
                                else -> stringResource(R.string.settings_stabilization_eis)
                            }
                            SettingsToggleRow(
                                label = "${stringResource(R.string.settings_stabilization)} ($stabModeSuffix)",
                                checked = stabilizationEnabled,
                                accentColor = IrPalette.IrCyan,
                                onToggle = onToggleStabilization
                            )
                        }
                    }
                    if (hasFrontCamera) {
                        item(key = "tool_mirror_front") {
                            SettingsToggleRow(
                                label = stringResource(R.string.settings_mirror_front_camera),
                                checked = mirrorFrontCamera,
                                accentColor = IrPalette.IrCyan,
                                onToggle = onToggleMirrorFront
                            )
                        }
                    }
                    if (supportsManualFocus) {
                        item(key = "tool_manual_focus") {
                            SettingsToggleRow(
                                label = stringResource(R.string.settings_manual_focus),
                                checked = manualFocusUiEnabled,
                                accentColor = IrPalette.IrCyan,
                                onToggle = onToggleManualFocus
                            )
                        }
                    }
                    item(key = "tool_res") {
                        val activeRes = selectedResolution
                        val resTxt = if (activeRes != null) "${formatMegapixels(activeRes)} (${formatAspectRatioTag(activeRes)})" else strResFallback
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable(enabled = hasAvailableResolutions) { onOpenResolutionDialog() }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.settings_resolution), color = IrPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(resTxt, color = IrPalette.IrCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }

                    item(key = "sec_about") {
                        Text(
                            text = stringResource(R.string.settings_about_section),
                            color = IrPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .semantics { heading() }
                        )
                    }
                    item(key = "tool_rate_app") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(IrPalette.IrAmber.copy(alpha = 0.12f))
                                .border(0.8.dp, IrPalette.IrAmber.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    InAppReviewHelper.openPlayStoreListing(context)
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_rate_app),
                                color = IrPalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "★ ↗",
                                color = IrPalette.IrAmber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    item(key = "tool_privacy") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable(role = Role.Button) {
                                    try {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://alisamilaytekin.github.io/infrared-photography-app/privacy-policy.html")
                                        )
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_privacy_policy),
                                color = IrPalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "↗",
                                color = IrPalette.IrCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    item(key = "tool_version") {
                        val appVersionName = remember {
                            try {
                                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    context.packageManager.getPackageInfo(
                                        context.packageName,
                                        PackageManager.PackageInfoFlags.of(0)
                                    )
                                } else {
                                    @Suppress("DEPRECATION")
                                    context.packageManager.getPackageInfo(context.packageName, 0)
                                }
                                pkgInfo.versionName ?: "5.0"
                            } catch (_: Exception) {
                                "5.0"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_version),
                                color = IrPalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "v$appVersionName",
                                color = IrPalette.TextSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (cameraDiagSummary.isNotBlank()) {
                        item(key = "tool_camera_diag") {
                            val fullDiag = "${Build.MANUFACTURER} ${Build.MODEL} | $cameraDiagSummary"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .clickable {
                                        try {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("SpectraS Camera Info", fullDiag))
                                            onShowStatus(resources.getString(R.string.status_copied_fmt, cameraDiagSummary))
                                        } catch (_: Exception) {}
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_camera_hal_info),
                                    color = IrPalette.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = fullDiag,
                                    color = IrPalette.IrCyan.copy(alpha = 0.85f),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                    item(key = "tool_share_diagnostics") {
                        val diagExtra = if (cameraDiagSummary.isNotBlank()) {
                            "${Build.MANUFACTURER} ${Build.MODEL} | $cameraDiagSummary"
                        } else null
                        val diagChooserTitle = resources.getString(R.string.settings_share_diagnostics_chooser)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(IrPalette.IrCyan.copy(alpha = 0.10f))
                                .border(0.8.dp, IrPalette.IrCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    try {
                                        val reportFile = SpectraLog.createShareableDiagnosticsFile(context, diagExtra)
                                        val reportUri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            reportFile
                                        )
                                        val subject = "SpectraS Diagnostics — ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
                                        val bodyText = buildString {
                                            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                                            if (!diagExtra.isNullOrBlank()) {
                                                appendLine("Camera HAL: $diagExtra")
                                            }
                                            appendLine()
                                            appendLine("Attached: spectras-diagnostics-share.txt")
                                        }
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_EMAIL, arrayOf("alisamilaytekin@gmail.com"))
                                            putExtra(Intent.EXTRA_SUBJECT, subject)
                                            putExtra(Intent.EXTRA_TEXT, bodyText)
                                            putExtra(Intent.EXTRA_STREAM, reportUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(
                                                shareIntent,
                                                diagChooserTitle
                                            )
                                        )
                                    } catch (t: Throwable) {
                                        SpectraLog.w("SettingsScreen", "Share diagnostics failed", t)
                                        onShowStatus(resources.getString(R.string.status_diagnostics_share_failed))
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_share_diagnostics),
                                color = IrPalette.IrCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            ShareIcon(tint = IrPalette.IrCyan, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_close), color = IrPalette.IrAmber, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
internal fun LanguageSelectorDialog(
    visible: Boolean,
    activeLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    // 13 Küresel Dil Seçim Diyalogu (Varsayılan: English)
    if (visible) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = IrPalette.SurfaceElevated,
            titleContentColor = IrPalette.TextPrimary,
            textContentColor = IrPalette.TextSecondary,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlobeIcon(tint = IrPalette.IrCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.dialog_language_title),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(AppLanguage.entries, key = { it.code }) { lang ->
                        val isSel = activeLanguage == lang
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) IrPalette.IrCyan.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                                .border(
                                    1.dp,
                                    if (isSel) IrPalette.IrCyan else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onDismiss()
                                    if (lang != activeLanguage) {
                                        onSelectLanguage(lang)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lang.nativeName,
                                color = if (isSel) IrPalette.IrCyan else IrPalette.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = lang.shortCode,
                                    color = IrPalette.TextTertiary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSel) {
                                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(IrPalette.IrCyan))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_close), color = IrPalette.IrCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
