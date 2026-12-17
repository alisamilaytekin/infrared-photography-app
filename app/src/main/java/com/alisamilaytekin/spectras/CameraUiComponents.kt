@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.hardware.camera2.*
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.runtime.Immutable

internal enum class CameraDeckKind {
    NONE,
    COLOR_SWAP,
    AESTHETIC,
    PRO
}

@Immutable
internal data class ProDeckRoute(
    val depth: Int,
    val tab: ControlTab,
    val colorMode: ColorPanelMode
)

@Composable
internal fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    onToggle: () -> Unit
) {
    val rowInteraction = rememberLiquidInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .liquidGlassPanel(
                cornerRadius = 16.dp,
                tintColor = if (checked) Color(0xFF151C28) else Color(0xFF0E1118),
                tintAlpha = if (checked) 0.72f else 0.56f,
                elevated = false
            )
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                selected = checked
            }
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                role = Role.Switch,
                onClick = onToggle
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium
        )
        LiquidGlassToggleSwitch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
internal fun ModeSegmentItem(
    text: String,
    selected: Boolean,
    @Suppress("UNUSED_PARAMETER") activeColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    val textColor by animateColorAsState(
        targetValue = if (selected) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
        animationSpec = tween(160),
        label = "modeSegTxt"
    )
    Box(
        modifier = Modifier
            .height(34.dp)
            .sizeIn(minWidth = 44.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = selected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141824),
                tintAlpha = if (selected) 0.65f else 0f,
                visibility = if (selected) 1f else 0f,
                interactionSource = interactionSource
            )
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun TopBadgeButton(
    text: String,
    active: Boolean,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .height(32.dp)
            .sizeIn(minWidth = 34.dp)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = active,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141926),
                tintAlpha = if (active) 0.62f else 0f,
                visibility = if (active) 1f else 0f,
                interactionSource = interactionSource
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                selected = active
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (active) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun TopIconButton(
    active: Boolean,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    contentDesc: String,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    // Standardized 34dp icon slot inside the 38dp Liquid Glass top bar capsule
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .size(34.dp)
            .semantics {
                contentDescription = contentDesc
                role = Role.Button
            }
            .liquidGlassButton(
                cornerRadius = 17.dp,
                selected = active,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141926),
                tintAlpha = if (active) 0.58f else 0f,
                visibility = if (active) 1f else 0f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        icon(if (active) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary)
    }
}

@Composable
internal fun StatusTelemetryChip(
    text: String,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = accentColor,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
@Composable
internal fun <T> SegmentedChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    val selectedPair = options.firstOrNull { it.first == selected } ?: options.firstOrNull() ?: return
    LiquidGlassSegmentedControl(
        items = options,
        selectedItem = selectedPair,
        onSelect = { onSelect(it.first) },
        labelProvider = { it.second },
        enabledProvider = { enabled },
        compact = true,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun ActionPillButton(
    label: String,
    selected: Boolean,
    accentColor: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val isDestructive = accentColor == LiquidGlassTokens.DestructiveRuby ||
        accentColor == LightroomTokens.Destructive
    val contentColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        isDestructive && selected -> Color(0xFFFFD8DB)
        else -> LiquidGlassTokens.TextPrimary
    }

    LiquidGlassPillButton(
        onClick = onClick,
        enabled = enabled,
        selected = selected,
        destructive = isDestructive && selected,
        minHeight = 32.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = modifier
    ) {
        if (leadingIcon != null) {
            leadingIcon(contentColor)
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TabChip(
    title: String,
    selected: Boolean,
    hasActiveIndicator: Boolean,
    modifier: Modifier = Modifier,
    icon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    val contentColor = if (selected) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary

    Box(
        modifier = modifier
            .height(38.dp)
            .liquidGlassButton(
                cornerRadius = 18.dp,
                selected = selected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintColor = Color(0xFF141822),
                tintAlpha = if (selected) 0.58f else 0f,
                visibility = if (selected) 1f else 0f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            icon?.let {
                Box(
                    modifier = Modifier.size(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    it(if (selected) LiquidGlassTokens.TextPrimary else contentColor)
                }
            }
            Text(
                text = title,
                color = contentColor,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
            )
        }
        if (hasActiveIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 5.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(LiquidGlassTokens.IndicatorWarm)
            )
        }
    }
}

/**
 * Profesyonel optik skala kaydırıcı:
 * - Çift çizgi karışıklığını tamamen ortadan kaldıran dairesel mekanik düğme
 * - Üstte ince ters üçgen varsayılan referans işareti + altta hassas cetvel çentikleri
 * - Sürükleme sırasında onDraggingChange ile Hayalet Mod desteği
 */
@Composable
internal fun ProGradientSliderRow(
    label: String,
    valueBadge: String,
    isModified: Boolean,
    value: Float,
    defaultValue: Float,
    snapTolerance: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    gradient: Brush,
    trailingHeaderContent: (@Composable () -> Unit)? = null,
    onDraggingChange: (Boolean) -> Unit = {},
    onStepMinus: () -> Unit,
    onStepPlus: () -> Unit,
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scrubController = LocalSliderScrubController.current
    val scrubId = remember { Any() }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)
    var wasSnapped by remember { mutableStateOf(abs(value - defaultValue) <= snapTolerance * 0.5f) }
    var isDragging by remember { mutableStateOf(false) }

    DisposableEffect(scrubController) {
        onDispose {
            if (isDragging) {
                scrubController?.endScrub(scrubId)
                currentOnDraggingChange(false)
            }
        }
    }

    val isAnotherScrubbing = scrubController?.isScrubbing == true &&
        scrubController.activeScrubId != scrubId &&
        !isDragging
    val siblingAlpha by animateFloatAsState(
        targetValue = if (isAnotherScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isAnotherScrubbing) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "proSliderSiblingAlpha"
    )
    val stepAlpha by animateFloatAsState(
        targetValue = if (isDragging || isAnotherScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isDragging) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "proSliderStepAlpha"
    )
    val textShadow = if (isDragging) {
        Shadow(color = Color.Black.copy(alpha = 0.90f), offset = Offset(0f, 1.5f), blurRadius = 7f)
    } else {
        Shadow.None
    }

    val thumbWidthDp by animateDpAsState(
        targetValue = if (isDragging) 26.dp else 18.dp,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "proThumbWidth"
    )
    val thumbHeightDp by animateDpAsState(
        targetValue = if (isDragging) 19.dp else 16.dp,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "proThumbHeight"
    )

    Column(
        modifier = Modifier.alpha(siblingAlpha),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    color = if (isDragging) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(shadow = textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isDragging) Color.Black.copy(alpha = 0.42f)
                            else if (isModified) LiquidGlassTokens.AccentCrystalSoft
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            width = 0.6.dp,
                            color = if (isModified && !isDragging) {
                                LiquidGlassTokens.AccentCrystal.copy(alpha = 0.50f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(enabled = enabled && !isAnotherScrubbing, onClick = onReset)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = valueBadge,
                        color = if (isDragging || isModified) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(shadow = textShadow)
                    )
                    if (isModified && !isDragging) {
                        ResetIcon(
                            tint = LiquidGlassTokens.AccentCrystal.copy(alpha = 0.90f),
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.alpha(stepAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                trailingHeaderContent?.invoke()
                StepButton(symbol = "−", enabled = enabled, onClick = onStepMinus)
                StepButton(symbol = "+", enabled = enabled, onClick = onStepPlus)
            }
        }

        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
        val clampedVal = value.coerceIn(valueRange.start, valueRange.endInclusive)
        val valueFraction = ((clampedVal - valueRange.start) / span).coerceIn(0f, 1f)
        val defaultFraction = ((defaultValue - valueRange.start) / span).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(34.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = valueBadge
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = clampedVal,
                        range = valueRange
                    )
                    setProgress { target ->
                        if (!enabled) false else {
                            currentOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                            true
                        }
                    }
                }
                .pointerInput(enabled, valueRange, defaultValue, snapTolerance) {
                    if (!enabled) return@pointerInput
                    val padPx = 14.dp.toPx()
                    fun xToSnapped(x: Float): Float {
                        val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val frac = ((x - padPx) / usable).coerceIn(0f, 1f)
                        val raw = valueRange.start + frac * (valueRange.endInclusive - valueRange.start)
                        return if (abs(raw - defaultValue) <= snapTolerance) {
                            if (!wasSnapped) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                wasSnapped = true
                            }
                            defaultValue
                        } else {
                            wasSnapped = false
                            raw
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        scrubController?.beginScrub(scrubId)
                        currentOnDraggingChange(true)
                        try {
                            currentOnValueChange(xToSnapped(down.position.x))
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                currentOnValueChange(xToSnapped(change.position.x))
                                change.consume()
                            }
                        } finally {
                            isDragging = false
                            scrubController?.endScrub(scrubId)
                            currentOnDraggingChange(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 14.dp.toPx()
                val trackW = (size.width - padX * 2f).coerceAtLeast(1f)
                val trackY = size.height * 0.46f
                val trackH = 4.5.dp.toPx()
                val cornerR = trackH * 0.5f

                // 1) Spektrum arka plan rayı
                drawRoundRect(
                    brush = gradient,
                    topLeft = Offset(padX, trackY - cornerR),
                    size = androidx.compose.ui.geometry.Size(trackW, trackH),
                    cornerRadius = CornerRadius(cornerR, cornerR),
                    alpha = if (enabled) 0.94f else 0.35f
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(padX, trackY - cornerR),
                    size = androidx.compose.ui.geometry.Size(trackW, trackH),
                    cornerRadius = CornerRadius(cornerR, cornerR),
                    style = Stroke(width = 0.7.dp.toPx())
                )

                // 2) Altta hassas cetvel çentikleri
                val tickCount = 16
                val tickTop = trackY + cornerR + 3.dp.toPx()
                for (i in 0..tickCount) {
                    val tx = padX + trackW * (i.toFloat() / tickCount)
                    val isMajor = i % 4 == 0
                    val tickLen = if (isMajor) 5.dp.toPx() else 2.8.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = if (isMajor) 0.38f else 0.18f),
                        start = Offset(tx, tickTop),
                        end = Offset(tx, tickTop + tickLen),
                        strokeWidth = if (isMajor) 1.1.dp.toPx() else 0.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // 3) Üstte ince ters üçgen varsayılan değer işareti
                val defX = padX + trackW * defaultFraction
                val triTop = trackY - cornerR - 7.dp.toPx()
                val triBottom = trackY - cornerR - 2.dp.toPx()
                val triHalfW = 3.dp.toPx()
                val notchPath = Path().apply {
                    moveTo(defX - triHalfW, triTop)
                    lineTo(defX + triHalfW, triTop)
                    lineTo(defX, triBottom)
                    close()
                }
                drawPath(
                    path = notchPath,
                    color = LiquidGlassTokens.TextSecondary.copy(alpha = 0.88f),
                    style = Fill
                )

                // 4) Varsayılan ile mevcut değer arası ince parlak vurgu çizgisi
                val thumbX = padX + trackW * valueFraction
                if (abs(thumbX - defX) > 2.dp.toPx()) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.90f),
                        start = Offset(defX, trackY),
                        end = Offset(thumbX, trackY),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // 5) Birleşik Liquid Glass genleşen kristal kapsül düğme
                val rw = thumbWidthDp.toPx()
                val rh = thumbHeightDp.toPx()
                val cr = rh * 0.5f
                val tLeft = thumbX - rw * 0.5f
                val tTop = trackY - rh * 0.5f
                if (isDragging) {
                    drawRoundRect(
                        color = LiquidGlassTokens.AccentCrystal.copy(alpha = 0.22f),
                        topLeft = Offset(tLeft - 3.dp.toPx(), tTop - 3.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(rw + 6.dp.toPx(), rh + 6.dp.toPx()),
                        cornerRadius = CornerRadius(cr + 3.dp.toPx(), cr + 3.dp.toPx())
                    )
                }
                drawRoundRect(
                    color = if (isDragging) Color(0x34FFFFFF) else Color(0xCC161B26),
                    topLeft = Offset(tLeft, tTop),
                    size = androidx.compose.ui.geometry.Size(rw, rh),
                    cornerRadius = CornerRadius(cr, cr)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (enabled) 0.96f else 0.35f),
                            LiquidGlassTokens.AccentCrystal.copy(alpha = if (enabled) 0.84f else 0.30f),
                            Color(0xFFFFD8F0).copy(alpha = if (enabled) 0.72f else 0.25f)
                        ),
                        start = Offset(tLeft, tTop),
                        end = Offset(tLeft + rw, tTop + rh)
                    ),
                    topLeft = Offset(tLeft, tTop),
                    size = androidx.compose.ui.geometry.Size(rw, rh),
                    cornerRadius = CornerRadius(cr, cr),
                    style = Stroke(width = if (isDragging) 2.1.dp.toPx() else 1.75.dp.toPx())
                )
                if (isModified && enabled) {
                    drawCircle(
                        color = LiquidGlassTokens.IndicatorWarm,
                        radius = 2.4.dp.toPx(),
                        center = Offset(thumbX, trackY)
                    )
                }
            }
        }
    }
}

@Composable
internal fun StepButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    val interactionSource = rememberLiquidInteractionSource()
    Box(
        modifier = Modifier
            .size(width = 28.dp, height = 24.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .liquidGlassButton(
                cornerRadius = 8.dp,
                selected = false,
                tintColor = Color(0xFF141822),
                tintAlpha = 0.26f,
                interactionSource = if (enabled) interactionSource else null
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = LiquidGlassTokens.TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun QuickPillAction(
    text: String,
    highlighted: Boolean = false,
    compact: Boolean = false,
    enabled: Boolean,
    leadingIcon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        highlighted -> LiquidGlassTokens.TextPrimary
        else -> LiquidGlassTokens.TextPrimary
    }

    LiquidGlassPillButton(
        onClick = onClick,
        enabled = enabled,
        selected = highlighted,
        minHeight = 38.dp,
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 14.dp, vertical = 7.dp),
        modifier = Modifier.sizeIn(minWidth = 40.dp)
    ) {
        leadingIcon?.invoke(contentColor)
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun ResolutionSelectorDialog(
    availableResolutions: List<Size>,
    selectedResolution: Size?,
    onSelect: (Size) -> Unit,
    onDismiss: () -> Unit
) {
    val grouped = remember(availableResolutions) {
        availableResolutions
            .sortedByDescending { it.width.toLong() * it.height.toLong() }
            .groupBy { formatAspectRatioTag(it) }
    }
    val preferredOrder = listOf("4:3", "16:9", "1:1", "20:9")
    val availableRatios = remember(grouped) {
        val ordered = preferredOrder.filter { grouped.containsKey(it) }
        val others = grouped.keys.filter { it !in preferredOrder }.sorted()
        ordered + others
    }

    val initialRatioTag = remember(selectedResolution, availableRatios) {
        selectedResolution?.let { formatAspectRatioTag(it) }
            ?.takeIf { it in availableRatios }
            ?: availableRatios.firstOrNull()
            ?: "4:3"
    }
    var selectedRatioTag by remember { mutableStateOf(initialRatioTag) }
    var showAdvanced by remember { mutableStateOf(false) }

    val ratioResolutions = grouped[selectedRatioTag].orEmpty()
    val (primaryList, advancedList) = remember(ratioResolutions) {
        val primary = mutableListOf<Size>()
        val advanced = mutableListOf<Size>()
        for (res in ratioResolutions) {
            val px = res.width.toLong() * res.height.toLong()
            val isNearDuplicate = primary.any { existing ->
                val exPx = existing.width.toLong() * existing.height.toLong()
                abs(exPx - px).toDouble() / maxOf(exPx, 1L).toDouble() < 0.08
            }
            if (isNearDuplicate) {
                advanced.add(res)
            } else {
                primary.add(res)
            }
        }
        primary to advanced
    }

    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        title = {
            Text(
                text = stringResource(R.string.dialog_resolution_title),
                color = LiquidGlassTokens.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        subtitle = {
            Text(
                text = stringResource(R.string.dialog_resolution_subtitle),
                color = LiquidGlassTokens.TextSecondary,
                fontSize = 12.sp
            )
        },
        confirmAction = {
            LiquidGlassPillButton(
                onClick = onDismiss,
                selected = false,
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
            if (availableRatios.size in 2..4) {
                LiquidGlassSegmentedControl(
                    items = availableRatios,
                    selectedItem = selectedRatioTag,
                    onSelect = { ratioTag ->
                        selectedRatioTag = ratioTag
                        showAdvanced = false
                    },
                    labelProvider = { it },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableRatios) { ratioTag ->
                        val isSel = ratioTag == selectedRatioTag
                        LiquidGlassPillButton(
                            onClick = {
                                selectedRatioTag = ratioTag
                                showAdvanced = false
                            },
                            selected = isSel,
                            minHeight = 36.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = ratioTag,
                                color = if (isSel) LiquidGlassTokens.TextPrimary else LiquidGlassTokens.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(primaryList, key = { "${it.width}x${it.height}" }) { res ->
                    val isSelected = selectedResolution?.let { it.width == res.width && it.height == res.height } == true
                    val isTopRecommended = res == primaryList.firstOrNull()
                    ResolutionItemRow(
                        res = res,
                        isSelected = isSelected,
                        isRecommended = isTopRecommended,
                        onClick = { onSelect(res) }
                    )
                }

                if (advancedList.isNotEmpty()) {
                    item(key = "advanced_toggle") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showAdvanced = !showAdvanced }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${stringResource(R.string.dialog_resolution_advanced)} (${advancedList.size})",
                                color = LiquidGlassTokens.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            ChevronIcon(
                                tint = LiquidGlassTokens.TextSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .rotate(if (showAdvanced) 180f else 0f)
                            )
                        }
                    }
                    if (showAdvanced) {
                        items(advancedList, key = { "adv_${it.width}x${it.height}" }) { res ->
                            val isSelected = selectedResolution?.let { it.width == res.width && it.height == res.height } == true
                            ResolutionItemRow(
                                res = res,
                                isSelected = isSelected,
                                isRecommended = false,
                                onClick = { onSelect(res) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResolutionItemRow(
    res: Size,
    isSelected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .liquidGlassButton(
                cornerRadius = 16.dp,
                selected = isSelected,
                accentColor = LiquidGlassTokens.AccentCrystal,
                tintAlpha = if (isSelected) 0.65f else 0.16f,
                interactionSource = interactionSource
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatMegapixels(res),
                color = if (isSelected) LiquidGlassTokens.AccentCrystal else LiquidGlassTokens.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "${res.width} × ${res.height}",
                color = LiquidGlassTokens.TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isRecommended) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LiquidGlassTokens.AccentCrystalSoft)
                        .border(0.6.dp, LiquidGlassTokens.AccentCrystal.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dialog_resolution_recommended),
                        color = LiquidGlassTokens.AccentCrystal,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(LiquidGlassTokens.AccentCrystalSoft)
                        .border(0.8.dp, LiquidGlassTokens.AccentCrystal.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCheckIcon(
                        modifier = Modifier.size(12.dp),
                        color = LiquidGlassTokens.TextPrimary,
                        strokeWidth = 2.dp
                    )
                }
            }
        }
    }
}


internal fun formatSigned(value: Float): String {
    val intVal = value.roundToInt()
    return when {
        intVal > 0 -> "+$intVal"
        intVal < 0 -> "−${abs(intVal)}"
        else -> "0"
    }
}

internal fun formatSignedDecimal(value: Float, locale: Locale): String {
    val formatted = String.format(locale, "%.1f", abs(value))
    return when {
        value > 0.05f -> "+$formatted"
        value < -0.05f -> "−$formatted"
        else -> String.format(locale, "%.1f", 0f)
    }
}

