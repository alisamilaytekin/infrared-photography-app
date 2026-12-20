@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.*
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
        LiquidGlassDialog(
            onDismissRequest = onDismiss,
            maxWidth = 360.dp,
            title = {
                Text(
                    text = stringResource(R.string.dialog_reset_all_title),
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            dismissAction = {
                LiquidGlassPillButton(
                    onClick = onDismiss,
                    style = LiquidButtonStyle.SUBTLE,
                    minHeight = 38.dp
                ) {
                    Text(
                        text = stringResource(R.string.dialog_cancel),
                        color = LiquidGlassTokens.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmAction = {
                LiquidGlassPillButton(
                    onClick = onConfirmReset,
                    destructive = true,
                    minHeight = 38.dp
                ) {
                    Text(
                        text = stringResource(R.string.dialog_confirm),
                        color = Color(0xFFFFD8DB),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        ) {
            Text(
                text = stringResource(R.string.dialog_reset_all_message),
                fontSize = 14.sp,
                color = LiquidGlassTokens.TextSecondary
            )
        }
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
        val resources = LocalResources.current
        val coroutineScope = rememberCoroutineScope()
        val applyPresetToCamera: (CameraPreset) -> Unit = { preset -> onApplyPreset(preset) }
        LiquidGlassDialog(
            onDismissRequest = onDismiss,
            maxWidth = 420.dp,
            confirmAction = {
                LiquidGlassPillButton(
                    onClick = onDismiss,
                    minHeight = 36.dp
                ) {
                    Text(
                        text = stringResource(R.string.dialog_close),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.dialog_presets_title),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassPillButton(
                            onClick = onScanQrClick,
                            minHeight = 30.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "QR",
                                color = LiquidGlassTokens.AccentCrystal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        LiquidGlassPillButton(
                            onClick = {
                                try {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    val imported = decodePresetShareCode(clipText)
                                    if (imported != null) {
                                        onImportPreset(imported)
                                    } else {
                                        onShowStatus(resources.getString(R.string.status_import_preset_hint))
                                    }
                                } catch (_: Exception) {
                                    onShowStatus(resources.getString(R.string.status_import_preset_hint))
                                }
                            },
                            minHeight = 30.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_import_preset),
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LiquidGlassPillButton(
                            onClick = onNewPresetClick,
                            selected = true,
                            minHeight = 30.dp,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.dialog_presets_new),
                                color = LiquidGlassTokens.TextPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "hdr_builtin") {
                        Text(
                            text = stringResource(R.string.presets_section_builtin),
                            color = LiquidGlassTokens.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp, start = 2.dp)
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
                        val presetInteraction = rememberLiquidInteractionSource()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassButton(
                                    cornerRadius = 16.dp,
                                    selected = isMatching,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    tintAlpha = if (isMatching) 0.64f else 0.16f,
                                    interactionSource = presetInteraction
                                )
                                .clickable(
                                    interactionSource = presetInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) { applyPresetToCamera(preset) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.68f), CircleShape)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = preset.name,
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (isMatching) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$strWbShort ${preset.kelvin.toInt()}K · C ${String.format(appLocale, "%.2f", preset.contrast)}x · S ${String.format(appLocale, "%.2f", preset.saturation)}x",
                                        color = LiquidGlassTokens.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (preset.channelSwap) {
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassWell(cornerRadius = 50.dp)
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = strBadgeSwap,
                                            color = LiquidGlassTokens.AccentCrystal,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                                LiquidGlassPillButton(
                                    onClick = {
                                        coroutineScope.launch(Dispatchers.IO) {
                                            PresetQrRecipeEngine.shareStandalonePresetQrCard(context, preset)
                                        }
                                    },
                                    minHeight = 26.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "QR",
                                        color = LiquidGlassTokens.AccentCrystal,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    item(key = "hdr_custom") {
                        Text(
                            text = stringResource(R.string.presets_section_custom),
                            color = LiquidGlassTokens.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 2.dp)
                        )
                    }
                    if (savedPresets.isEmpty()) {
                        item(key = "empty_custom") {
                            Text(
                                text = stringResource(R.string.dialog_presets_empty),
                                color = LiquidGlassTokens.TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    } else {
                        items(savedPresets, key = { "u_${it.name}" }) { preset ->
                            val isMatching = !isAutoMode &&
                                abs(kelvinValue - preset.kelvin) < 5f &&
                                abs(tintValue - preset.tint) < 1f &&
                                channelSwapEnabled == preset.channelSwap
                            val customInteraction = rememberLiquidInteractionSource()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassButton(
                                        cornerRadius = 16.dp,
                                        selected = isMatching,
                                        accentColor = LiquidGlassTokens.AccentCrystal,
                                        tintAlpha = if (isMatching) 0.64f else 0.16f,
                                        interactionSource = customInteraction
                                    )
                                    .clickable(
                                        interactionSource = customInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) { applyPresetToCamera(preset) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        color = if (isMatching) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$strWbShort ${preset.kelvin.toInt()}K · $strTintShort ${formatSigned(preset.tint)} · C ${String.format(appLocale, "%.2f", preset.contrast)}x${if (preset.channelSwap) " · $strBadgeSwap" else ""}",
                                        color = LiquidGlassTokens.TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                LiquidGlassPillButton(
                                    onClick = {
                                        coroutineScope.launch(Dispatchers.IO) {
                                            PresetQrRecipeEngine.shareStandalonePresetQrCard(context, preset)
                                        }
                                    },
                                    minHeight = 28.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "QR",
                                        color = LiquidGlassTokens.AccentCrystal,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                LiquidGlassIconButton(
                                    onClick = {
                                        try {
                                            val code = encodePresetShareCode(preset)
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("SpectraS Preset", code))
                                            onShowStatus(resources.getString(R.string.status_preset_copied_fmt, preset.name))
                                        } catch (_: Exception) {}
                                    },
                                    size = 32.dp
                                ) {
                                    ShareIcon(
                                        tint = LiquidGlassTokens.TextPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                LiquidGlassIconButton(
                                    onClick = { onDeletePreset(preset) },
                                    size = 32.dp,
                                    destructive = true
                                ) {
                                    LrCloseXIcon(
                                        tint = Color(0xFFFFD8DB),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
        LiquidGlassDialog(
            onDismissRequest = onDismiss,
            maxWidth = 380.dp,
            title = {
                Text(
                    text = stringResource(R.string.dialog_save_preset_title),
                    color = LiquidGlassTokens.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            dismissAction = {
                LiquidGlassPillButton(
                    onClick = onDismiss,
                    style = LiquidButtonStyle.SUBTLE,
                    minHeight = 38.dp
                ) {
                    Text(
                        text = stringResource(R.string.dialog_cancel),
                        color = LiquidGlassTokens.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmAction = {
                LiquidGlassPillButton(
                    onClick = onConfirmSave,
                    selected = true,
                    minHeight = 38.dp
                ) {
                    Text(
                        text = stringResource(R.string.dialog_save),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (summaryText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassWell(cornerRadius = 12.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = summaryText,
                            color = LiquidGlassTokens.AccentCrystal,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.dialog_preset_name_label),
                    color = LiquidGlassTokens.TextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LiquidGlassTextField(
                    value = presetNameInput,
                    onValueChange = onPresetNameChange,
                    placeholder = stringResource(R.string.dialog_preset_name_hint),
                    singleLine = true
                )
            }
        }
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
    highRefreshRateEnabled: Boolean = true,
    displayCapabilities: DisplayRefreshCapabilities = DisplayRefreshCapabilities(),
    onToggleHighRefreshRate: (Boolean) -> Unit = {},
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
    // Ayarlar & Deneyim Modu Menüsü — Apple iOS 26 Inset Grouped + 3 Kategorili Liquid Glass Alt Sayfa
    if (visible) {
        val context = LocalContext.current
        val resources = LocalResources.current
        val diagScope = rememberCoroutineScope()
        var selectedTab by remember { mutableIntStateOf(0) }
        val tabLabels = listOf(
            stringResource(R.string.settings_exp_section),
            stringResource(R.string.settings_tools_section),
            stringResource(R.string.settings_about_section)
        )
        LiquidGlassBottomSheet(
            onDismissRequest = onDismiss,
            maxWidth = 480.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Apple tight-tracked SemiBold başlık + standart 34dp Liquid Glass kapat butonu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.35).sp,
                        modifier = Modifier.semantics { heading() }
                    )
                    LiquidGlassIconButton(
                        onClick = onDismiss,
                        size = 34.dp
                    ) {
                        LrCloseXIcon(tint = LiquidGlassTokens.TextPrimary, modifier = Modifier.size(14.dp))
                    }
                }

                // 3'lü Apple Segmented Liquid Glass Kategori Barı (Çekim Modu · Kamera Araçları · Hakkında)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .liquidGlassWell(cornerRadius = 50.dp)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabLabels.forEachIndexed { idx, label ->
                        val isTabSel = selectedTab == idx
                        val tabInteraction = rememberLiquidInteractionSource()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .liquidGlassButton(
                                    cornerRadius = 50.dp,
                                    selected = isTabSel,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    tintColor = Color(0xFF1A2030),
                                    tintAlpha = if (isTabSel) 0.72f else 0f,
                                    visibility = if (isTabSel) 1f else 0f,
                                    interactionSource = tabInteraction
                                )
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = isTabSel
                                }
                                .clickable(
                                    interactionSource = tabInteraction,
                                    indication = null,
                                    role = Role.Tab
                                ) { selectedTab = idx }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isTabSel) Color.White else Color.White.copy(alpha = 0.80f),
                                fontSize = 11.5.sp,
                                fontWeight = if (isTabSel) FontWeight.SemiBold else FontWeight.Medium,
                                letterSpacing = (-0.15).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            val fadePx = 16.dp.toPx().coerceAtMost(size.height * 0.12f)
                            if (fadePx > 1f) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0f to Color.Black,
                                            ((size.height - fadePx) / size.height).coerceIn(0f, 1f) to Color.Black,
                                            1f to Color.Transparent
                                        ),
                                        startY = 0f,
                                        endY = size.height
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        },
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedTab == 0) {
                        item(key = "grp_modes") {
                            val expItems = listOf(
                                ExperienceMode.COLOR_SWAP to (R.string.exp_color_swap_title to R.string.exp_color_swap_tags),
                                ExperienceMode.AESTHETIC to (R.string.exp_aesthetic_title to R.string.exp_aesthetic_tags),
                                ExperienceMode.PRO to (R.string.exp_pro_title to R.string.exp_pro_tags)
                            )
                            LiquidGlassInsetGroup {
                                expItems.forEachIndexed { idx, (mode, resPair) ->
                                    val isSel = experienceMode == mode
                                    val modeInteraction = rememberLiquidInteractionSource()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 58.dp)
                                            .background(if (isSel) LiquidGlassTokens.AccentCrystalSoft else Color.Transparent)
                                            .clickable(
                                                interactionSource = modeInteraction,
                                                indication = null,
                                                role = Role.RadioButton
                                            ) { onSwitchExperienceMode(mode) }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = stringResource(resPair.first),
                                                color = if (isSel) Color.White else LiquidGlassTokens.TextPrimary,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.2).sp
                                            )
                                            Text(
                                                text = stringResource(resPair.second),
                                                color = if (isSel) Color.White.copy(alpha = 0.80f) else LiquidGlassTokens.TextSecondary,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        if (isSel) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(LiquidGlassTokens.AccentCrystal.copy(alpha = 0.22f))
                                                    .border(0.8.dp, LiquidGlassTokens.AccentCrystal.copy(alpha = 0.65f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LiquidGlassCheckIcon(
                                                    modifier = Modifier.size(12.dp),
                                                    color = LiquidGlassTokens.AccentCrystal
                                                )
                                            }
                                        }
                                    }
                                    if (idx < expItems.lastIndex) {
                                        LiquidGlassInsetDivider()
                                    }
                                }
                            }
                        }

                        item(key = "grp_showcase") {
                            val showcaseInteraction = rememberLiquidInteractionSource()
                            LiquidGlassInsetGroup {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            interactionSource = showcaseInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) { onOpenColorSwapShowcase() }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        SparkleAutoIcon(tint = LiquidGlassTokens.AccentCrystal, modifier = Modifier.size(17.dp))
                                        Text(
                                            text = stringResource(R.string.settings_open_showcase),
                                            color = LiquidGlassTokens.TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Normal,
                                            letterSpacing = (-0.18).sp
                                        )
                                    }
                                    ChevronIcon(
                                        tint = LiquidGlassTokens.TextSecondary,
                                        modifier = Modifier.size(13.dp).rotate(-90f)
                                    )
                                }
                            }
                        }
                    } else if (selectedTab == 1) {
                        item(key = "grp_capture") {
                            val activeRes = selectedResolution
                            val resTxt = if (activeRes != null) "${formatMegapixels(activeRes)} (${formatAspectRatioTag(activeRes)})" else strResFallback
                            LiquidGlassInsetGroup {
                                val gridInteraction = rememberLiquidInteractionSource()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            interactionSource = gridInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) { onCycleGridGuide() }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_grid),
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = (-0.18).sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassWell(cornerRadius = 50.dp)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = gridGuideMode.badgeLabel,
                                            color = if (gridGuideMode != GridGuideMode.OFF) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                LiquidGlassInsetDivider()
                                LiquidSettingsToggleRow(
                                    label = stringResource(R.string.settings_level),
                                    checked = showLevel,
                                    onToggle = onToggleLevel
                                )
                                if (supportsRaw) {
                                    LiquidGlassInsetDivider()
                                    LiquidSettingsToggleRow(
                                        label = stringResource(R.string.settings_raw),
                                        checked = rawEnabled,
                                        onToggle = onToggleRaw
                                    )
                                }
                                LiquidGlassInsetDivider()
                                LiquidSettingsToggleRow(
                                    label = stringResource(R.string.settings_process_zero),
                                    checked = processZeroEnabled,
                                    onToggle = onToggleProcessZero
                                )
                                LiquidGlassInsetDivider()
                                val resInteraction = rememberLiquidInteractionSource()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            enabled = hasAvailableResolutions,
                                            interactionSource = resInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) { onOpenResolutionDialog() }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_resolution),
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = (-0.18).sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassWell(cornerRadius = 50.dp)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = resTxt,
                                            color = LiquidGlassTokens.AccentCrystal,
                                            fontSize = 11.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "grp_hardware") {
                            val maxHzInt = displayCapabilities.maxRefreshRateHz.roundToInt().coerceAtLeast(60)
                            val refreshLabel = if (displayCapabilities.supportsHighRefreshRate) {
                                stringResource(R.string.settings_high_refresh_rate, maxHzInt)
                            } else {
                                stringResource(R.string.settings_high_refresh_rate_standard, maxHzInt)
                            }
                            LiquidGlassInsetGroup {
                                var needsDivider = false
                                if (supportsOis || supportsVideoEis) {
                                    val stabModeSuffix = when {
                                        supportsOis && supportsVideoEis -> stringResource(R.string.settings_stabilization_ois_eis)
                                        supportsOis -> stringResource(R.string.settings_stabilization_ois)
                                        else -> stringResource(R.string.settings_stabilization_eis)
                                    }
                                    LiquidSettingsToggleRow(
                                        label = "${stringResource(R.string.settings_stabilization)} ($stabModeSuffix)",
                                        checked = stabilizationEnabled,
                                        onToggle = onToggleStabilization
                                    )
                                    needsDivider = true
                                }
                                if (hasFrontCamera) {
                                    if (needsDivider) LiquidGlassInsetDivider()
                                    LiquidSettingsToggleRow(
                                        label = stringResource(R.string.settings_mirror_front_camera),
                                        checked = mirrorFrontCamera,
                                        onToggle = onToggleMirrorFront
                                    )
                                    needsDivider = true
                                }
                                if (supportsManualFocus) {
                                    if (needsDivider) LiquidGlassInsetDivider()
                                    LiquidSettingsToggleRow(
                                        label = stringResource(R.string.settings_manual_focus),
                                        checked = manualFocusUiEnabled,
                                        onToggle = onToggleManualFocus
                                    )
                                    needsDivider = true
                                }
                                if (needsDivider) LiquidGlassInsetDivider()
                                LiquidSettingsToggleRow(
                                    label = refreshLabel,
                                    checked = highRefreshRateEnabled && displayCapabilities.supportsHighRefreshRate,
                                    enabled = displayCapabilities.supportsHighRefreshRate,
                                    onToggle = {
                                        if (displayCapabilities.supportsHighRefreshRate) {
                                            onToggleHighRefreshRate(!highRefreshRateEnabled)
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        item(key = "grp_app_about") {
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
                            LiquidGlassInsetGroup {
                                val langInteraction = rememberLiquidInteractionSource()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            interactionSource = langInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) { onOpenLanguageDialog() }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        GlobeIcon(tint = LiquidGlassTokens.AccentCrystal, modifier = Modifier.size(17.dp))
                                        Text(
                                            text = stringResource(R.string.settings_language),
                                            color = LiquidGlassTokens.TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Normal,
                                            letterSpacing = (-0.18).sp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassWell(cornerRadius = 50.dp)
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = activeLanguage.nativeName,
                                            color = LiquidGlassTokens.AccentCrystal,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                LiquidGlassInsetDivider()
                                val rateInteraction = rememberLiquidInteractionSource()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            interactionSource = rateInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            InAppReviewHelper.openPlayStoreListing(context)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_rate_app),
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = (-0.18).sp
                                    )
                                    PresetStarIcon(tint = LiquidGlassTokens.IndicatorWarm, modifier = Modifier.size(16.dp))
                                }
                                LiquidGlassInsetDivider()
                                val privacyInteraction = rememberLiquidInteractionSource()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            interactionSource = privacyInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            try {
                                                val intent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://alisamilaytekin.github.io/infrared-photography-app/privacy-policy.html")
                                                )
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_privacy_policy),
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = (-0.18).sp
                                    )
                                    ChevronIcon(
                                        tint = LiquidGlassTokens.TextSecondary,
                                        modifier = Modifier.size(13.dp).rotate(-90f)
                                    )
                                }
                                LiquidGlassInsetDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_version),
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = (-0.18).sp
                                    )
                                    Text(
                                        text = "v$appVersionName",
                                        color = LiquidGlassTokens.TextSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        item(key = "grp_diag") {
                            val diagExtra = if (cameraDiagSummary.isNotBlank()) {
                                "${Build.MANUFACTURER} ${Build.MODEL} | $cameraDiagSummary"
                            } else null
                            val diagChooserTitle = resources.getString(R.string.settings_share_diagnostics_chooser)
                            LiquidGlassInsetGroup {
                                if (cameraDiagSummary.isNotBlank()) {
                                    val fullDiag = "${Build.MANUFACTURER} ${Build.MODEL} | $cameraDiagSummary"
                                    val diagInteraction = rememberLiquidInteractionSource()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(
                                                interactionSource = diagInteraction,
                                                indication = null
                                            ) {
                                                try {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(ClipData.newPlainText("SpectraS Camera Info", fullDiag))
                                                    onShowStatus(resources.getString(R.string.status_copied_fmt, cameraDiagSummary))
                                                } catch (_: Exception) {}
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_camera_hal_info),
                                            color = LiquidGlassTokens.TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = fullDiag,
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    LiquidGlassInsetDivider()
                                }
                                val shareInteraction = rememberLiquidInteractionSource()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .clickable(
                                            interactionSource = shareInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            val appContext = context.applicationContext
                                            diagScope.launch {
                                                try {
                                                    val reportFile = withContext(Dispatchers.IO) {
                                                        SpectraLog.createShareableDiagnosticsFile(appContext, diagExtra)
                                                    }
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
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_share_diagnostics),
                                        color = LiquidGlassTokens.AccentCrystal,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.18).sp
                                    )
                                    ShareIcon(tint = LiquidGlassTokens.AccentCrystal, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidSettingsToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                selected = checked
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = onToggle
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = if (enabled) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.18).sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        LiquidGlassToggleSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null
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
        LiquidGlassDialog(
            onDismissRequest = onDismiss,
            maxWidth = 390.dp,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlobeIcon(tint = LiquidGlassTokens.AccentCrystal, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.dialog_language_title),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmAction = {
                LiquidGlassPillButton(
                    onClick = onDismiss,
                    minHeight = 36.dp
                ) {
                    Text(
                        text = stringResource(R.string.dialog_close),
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(AppLanguage.entries, key = { it.code }) { lang ->
                    val isSel = activeLanguage == lang
                    val langInteraction = rememberLiquidInteractionSource()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassButton(
                                cornerRadius = 15.dp,
                                selected = isSel,
                                accentColor = LiquidGlassTokens.AccentCrystal,
                                tintAlpha = if (isSel) 0.64f else 0.16f,
                                interactionSource = langInteraction
                            )
                            .clickable(
                                interactionSource = langInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                onDismiss()
                                if (lang != activeLanguage) {
                                    onSelectLanguage(lang)
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = lang.nativeName,
                            color = if (isSel) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .liquidGlassWell(cornerRadius = 50.dp)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = lang.shortCode,
                                    color = if (isSel) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (isSel) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(LiquidGlassTokens.AccentCrystalSoft)
                                        .border(0.8.dp, LiquidGlassTokens.AccentCrystal.copy(alpha = 0.55f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LiquidGlassCheckIcon(
                                        modifier = Modifier.size(11.dp),
                                        color = LiquidGlassTokens.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
