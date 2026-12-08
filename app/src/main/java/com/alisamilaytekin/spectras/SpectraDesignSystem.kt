package com.alisamilaytekin.spectras

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Coordinates full-transparency preview mode while dragging any slider across Camera & Studio:
 * - The panel glass background, borders, headers, tabs, and all OTHER sibling controls fade to
 *   100% transparent (`0f`) so the user sees the live photo/camera preview completely unobstructed.
 * - Only the actively dragged slider track + live value readout stay crisp and legible.
 */
@Stable
internal class SliderScrubController {
    var activeScrubId by mutableStateOf<Any?>(null)
        private set

    val isScrubbing: Boolean
        get() = activeScrubId != null

    fun beginScrub(id: Any) {
        activeScrubId = id
    }

    fun endScrub(id: Any) {
        if (activeScrubId == id) {
            activeScrubId = null
        }
    }

    fun clear() {
        activeScrubId = null
    }
}

internal val LocalSliderScrubController = compositionLocalOf<SliderScrubController?> { null }

@Composable
internal fun rememberSliderScrubController(): SliderScrubController = remember { SliderScrubController() }

/**
 * Single source of truth for SpectraS's Adobe Lightroom Android × Halide darkroom design tokens.
 * Enforces pure matte surfaces, single primary accent, and zero neon box clutter (see DESIGN.md).
 */
internal object LightroomTokens {
    val CanvasBlack = Color(0xFF000000)
    val SheetSurface = Color(0xFF161618)
    val SubtleSurface = Color(0xFF1E1E22)
    val ElevatedSurface = Color(0xFF242429)
    val TrackInactive = Color(0xFF3A3A40)
    val Hairline = Color(0x1CFFFFFF)
    val ButtonBorder = Color(0x28FFFFFF)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9A9AA0)
    val TextMuted = Color(0xFF6B6B72)

    val AccentBlue = Color(0xFF1473E6)
    val AccentBlueSoft = Color(0x2E1473E6)
    val ModifiedDot = Color(0xFFE5A93B)
    val Destructive = Color(0xFFE5484D)
    val DestructiveSoft = Color(0x22E5484D)
}

/**
 * Authentic Adobe Lightroom Android full-width borderless slider with Liquid Glass tactile lens
 * thumb & automatic full-transparency panel scrub mode via [LocalSliderScrubController]:
 * - Crisp 13.sp label on left, tabular value on right with subtle Lightroom Blue underline
 * - While dragging: parent panel dissolves to 100% transparent, sibling sliders fade out,
 *   and the active slider keeps crisp shadowed legibility + enlarged Liquid Glass ring thumb.
 * - Tap label or value readout to reset to [defaultValue] with haptic feedback.
 */
@Composable
internal fun LightroomSlider(
    label: String,
    valueText: String,
    value: Float,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    gradient: Brush? = null,
    enabled: Boolean = true,
    isModified: Boolean = abs(value - defaultValue) > 0.01f,
    snapTolerance: Float = 0f,
    onDraggingChange: (Boolean) -> Unit = {},
    onReset: () -> Unit,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scrubController = LocalSliderScrubController.current
    val scrubId = remember { Any() }
    var isThisDragging by remember { mutableStateOf(false) }

    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnDrag by rememberUpdatedState(onDraggingChange)
    val latestOnChange by rememberUpdatedState(onValueChange)

    DisposableEffect(scrubController) {
        onDispose {
            if (isThisDragging) {
                scrubController?.endScrub(scrubId)
                latestOnDrag(false)
            }
        }
    }

    val isAnotherSliderScrubbing = scrubController?.isScrubbing == true &&
        scrubController.activeScrubId != scrubId &&
        !isThisDragging
    val siblingAlpha by animateFloatAsState(
        targetValue = if (isAnotherSliderScrubbing) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (isAnotherSliderScrubbing) SpectraMotion.ScrubFadeOutMs else SpectraMotion.ScrubFadeInMs,
            easing = FastOutSlowInEasing
        ),
        label = "sliderSiblingAlpha"
    )
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isThisDragging) 11.dp else 9.dp,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "sliderThumbRadius"
    )
    val textShadow = if (isThisDragging) {
        Shadow(color = Color.Black.copy(alpha = 0.90f), offset = Offset(0f, 1.5f), blurRadius = 7f)
    } else {
        Shadow.None
    }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val defaultNorm = ((defaultValue - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha((if (enabled) 1f else 0.42f) * siblingAlpha),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(enabled = enabled && isModified && !isAnotherSliderScrubbing) {
                        onReset()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .padding(vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = label,
                    color = LightroomTokens.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = if (isModified || isThisDragging) FontWeight.SemiBold else FontWeight.Normal,
                    style = TextStyle(shadow = textShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isModified) {
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(LightroomTokens.AccentBlue)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(enabled = enabled && isModified && !isAnotherSliderScrubbing) {
                        onReset()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .padding(horizontal = 2.dp, vertical = 0.dp)
            ) {
                Text(
                    text = valueText,
                    color = LightroomTokens.TextPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(shadow = textShadow)
                )
                Spacer(modifier = Modifier.height(1.dp))
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(1.5.dp)
                        .background(
                            if (isModified || isThisDragging) LightroomTokens.AccentBlue
                            else LightroomTokens.AccentBlue.copy(alpha = 0.55f)
                        )
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = valueText
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                        range = valueRange
                    )
                    setProgress { target ->
                        if (!latestEnabled) {
                            false
                        } else {
                            val clamped = target.coerceIn(valueRange.start, valueRange.endInclusive)
                            val snapped = if (snapTolerance > 0f && abs(clamped - defaultValue) <= snapTolerance) {
                                defaultValue
                            } else {
                                clamped
                            }
                            latestOnChange(snapped)
                            true
                        }
                    }
                }
                .pointerInput(valueRange.start, valueRange.endInclusive, defaultValue, snapTolerance) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestEnabled) return@awaitEachGesture
                        isThisDragging = true
                        scrubController?.beginScrub(scrubId)
                        latestOnDrag(true)
                        try {
                            val w = size.width.coerceAtLeast(1).toFloat()
                            fun applyX(x: Float) {
                                val padPx = 10.dp.toPx()
                                val usable = (w - padPx * 2f).coerceAtLeast(1f)
                                val t = ((x - padPx) / usable).coerceIn(0f, 1f)
                                var v = valueRange.start + t * span
                                if (snapTolerance > 0f && abs(v - defaultValue) <= snapTolerance) {
                                    v = defaultValue
                                }
                                latestOnChange(v.coerceIn(valueRange.start, valueRange.endInclusive))
                            }
                            applyX(down.position.x)
                            down.consume()
                            drag(down.id) { change ->
                                applyX(change.position.x)
                                change.consume()
                            }
                        } finally {
                            isThisDragging = false
                            scrubController?.endScrub(scrubId)
                            latestOnDrag(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 2.6.dp.toPx()
                val cy = size.height * 0.5f
                val padX = 11.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val thumbX = padX + norm * usableW
                val defaultX = padX + defaultNorm * usableW

                // Subtle dark halo behind track when scrubbing over bright live image
                if (isThisDragging) {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.42f),
                        topLeft = Offset(padX - 1.dp.toPx(), cy - (trackH + 2.dp.toPx()) * 0.5f),
                        size = Size(usableW + 2.dp.toPx(), trackH + 2.dp.toPx()),
                        cornerRadius = CornerRadius(trackH, trackH)
                    )
                }

                if (gradient != null) {
                    drawRoundRect(
                        brush = gradient,
                        topLeft = Offset(padX, cy - trackH * 0.5f),
                        size = Size(usableW, trackH),
                        cornerRadius = CornerRadius(trackH, trackH),
                        alpha = if (isThisDragging) 0.96f else 0.88f
                    )
                } else {
                    drawRoundRect(
                        color = if (isThisDragging) Color.White.copy(alpha = 0.34f) else LightroomTokens.TrackInactive,
                        topLeft = Offset(padX, cy - trackH * 0.5f),
                        size = Size(usableW, trackH),
                        cornerRadius = CornerRadius(trackH, trackH)
                    )
                    val segStart = minOf(defaultX, thumbX)
                    val segW = abs(thumbX - defaultX)
                    if (segW > 1f) {
                        drawRoundRect(
                            color = LightroomTokens.TextPrimary,
                            topLeft = Offset(segStart, cy - trackH * 0.5f),
                            size = Size(segW, trackH),
                            cornerRadius = CornerRadius(trackH, trackH)
                        )
                    }
                }

                // Subtle default center tick
                if (defaultNorm in 0.05f..0.95f && abs(thumbX - defaultX) > 12.dp.toPx()) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(defaultX, cy - 4.dp.toPx()),
                        end = Offset(defaultX, cy + 4.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Liquid Glass translucent lens thumb
                val r = thumbRadiusDp.toPx()
                val center = Offset(thumbX, cy)
                drawCircle(
                    color = if (isThisDragging) Color(0x38FFFFFF) else Color(0xB8181B22),
                    radius = r,
                    center = center
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f),
                            Color(0xFFB3DEFF).copy(alpha = 0.80f),
                            Color.White.copy(alpha = 0.65f)
                        ),
                        start = Offset(thumbX - r, cy - r),
                        end = Offset(thumbX + r, cy + r)
                    ),
                    radius = r,
                    center = center,
                    style = Stroke(width = if (isThisDragging) 2.2.dp.toPx() else 1.9.dp.toPx())
                )
            }
        }
    }
}

/**
 * Clean borderless Lightroom underline tab strip (`TON | DOYGUNLUK | IŞIKLILIK` or `RENK | MASKE | İNCE | BÖLGE | EĞRİLER`).
 * Eliminates heavy nested pill boxes; active tab shows crisp white text + 2.dp Lightroom Blue underline.
 */
@Composable
internal fun <T> LightroomUnderlineTabBar(
    items: List<Triple<T, String, Boolean>>, // (key, label, isModified)
    selected: T,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (key, label, isModified) ->
                val isSel = key == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            role = Role.Tab
                            this.selected = isSel
                        }
                        .clickable(enabled = enabled, role = Role.Tab) {
                            onSelect(key)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .padding(top = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 3.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (isSel) LightroomTokens.TextPrimary else LightroomTokens.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isModified && !isSel) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(LightroomTokens.ModifiedDot)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(2.dp)
                            .background(if (isSel) LightroomTokens.AccentBlue else Color.Transparent)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(LightroomTokens.Hairline)
        )
    }
}

/**
 * Focused Lightroom sub-sheet header (`Renk Karıştırma` / `Renk Değiştir` + optional actions + Liquid Glass `[BİTTİ]` button).
 */
@Composable
internal fun LightroomSubSheetHeader(
    title: String,
    doneLabel: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    trailingActions: @Composable () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val doneInteraction = rememberLiquidInteractionSource()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = LightroomTokens.TextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .semantics { heading() }
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            trailingActions()
            Box(
                modifier = Modifier
                    .height(28.dp)
                    .liquidGlassButton(
                        cornerRadius = 50.dp,
                        selected = true,
                        accentColor = LightroomTokens.AccentBlue,
                        tintColor = Color(0xFF141B28),
                        tintAlpha = 0.62f,
                        interactionSource = doneInteraction
                    )
                    .clickable(
                        interactionSource = doneInteraction,
                        indication = null,
                        role = Role.Button
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDone()
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = doneLabel.uppercase(),
                    color = LightroomTokens.TextPrimary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}

/**
 * Apple iOS 26 Liquid Glass capsule action button (`Siyah Beyaz`, `Derecelendirme`, `Karışım`)
 * with real backdrop refraction, gel-swell elasticity, and dual-angle specular rim.
 */
@Composable
internal fun LightroomActionButton(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = rememberLiquidInteractionSource()
    val fg = LightroomTokens.TextPrimary
    Row(
        modifier = modifier
            .height(30.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = selected,
                accentColor = LightroomTokens.AccentBlue,
                tintColor = Color(0xFF141B28),
                tintAlpha = if (selected) 0.62f else 0.24f,
                interactionSource = interactionSource
            )
            .semantics {
                role = Role.Button
                this.selected = selected
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        if (leadingIcon != null) {
            leadingIcon(fg)
        }
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Authentic Lightroom Android Color Ring Swatch (`○` hollow colored ring -> `●` filled with white center dot when selected).
 */
@Composable
internal fun LightroomColorRingSwatch(
    color: Color,
    selected: Boolean,
    hasModification: Boolean = false,
    size: Dp = 26.dp,
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val baseMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .size(size + 8.dp)
            .clip(CircleShape)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            }
            .clickable(role = Role.RadioButton) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    } else {
        Modifier
            .size(size + 8.dp)
            .clip(CircleShape)
    }
    Box(
        modifier = baseMod,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val r = this.size.minDimension * 0.5f
            if (selected) {
                drawCircle(color = color, radius = r)
                drawCircle(color = Color.White, radius = r * 0.28f)
            } else {
                drawCircle(
                    color = color,
                    radius = r - 1.5.dp.toPx(),
                    style = Stroke(width = 2.2.dp.toPx())
                )
                if (hasModification) {
                    drawCircle(color = color.copy(alpha = 0.45f), radius = r * 0.36f)
                }
            }
        }
    }
}

/**
 * Clean Lightroom bottom navigation icon item with iOS 26 Liquid Glass capsule highlight.
 */
@Composable
internal fun LightroomBottomNavItem(
    label: String?,
    selected: Boolean,
    hasIndicatorDot: Boolean = false,
    useBlueTileWhenSelected: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = rememberLiquidInteractionSource()
    val fg = when {
        selected -> LightroomTokens.TextPrimary
        else -> LightroomTokens.TextSecondary
    }
    val showGlass = selected && (useBlueTileWhenSelected || label != null)
    val resolvedDesc = contentDescription ?: label
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .liquidGlassButton(
                cornerRadius = 18.dp,
                selected = selected && useBlueTileWhenSelected,
                accentColor = LightroomTokens.AccentBlue,
                tintColor = Color(0xFF1A2232),
                tintAlpha = if (selected && useBlueTileWhenSelected) 0.66f else 0.26f,
                visibility = if (showGlass) 1f else 0f,
                interactionSource = interactionSource
            )
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                if (resolvedDesc != null) {
                    this.contentDescription = resolvedDesc
                }
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = if (label == null) 8.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            icon(fg)
            if (hasIndicatorDot && !selected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(LightroomTokens.AccentBlue)
                )
            }
        }
        if (label != null) {
            Text(
                text = label,
                color = fg,
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ============================================================================
// UNIFIED LIGHTROOM VECTOR ICON LIBRARY (1.75.dp uniform stroke — ZERO emojis!)
// ============================================================================

@Composable
internal fun LrBackIcon(tint: Color, modifier: Modifier = Modifier.size(22.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.9.dp.toPx()
        val cy = h * 0.5f
        drawLine(tint, Offset(w * 0.22f, cy), Offset(w * 0.82f, cy), strokeWidth = sw, cap = StrokeCap.Round)
        val p = Path().apply {
            moveTo(w * 0.46f, h * 0.24f)
            lineTo(w * 0.20f, cy)
            lineTo(w * 0.46f, h * 0.76f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrUndoIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        val head = Path().apply {
            moveTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.16f, h * 0.40f)
            lineTo(w * 0.36f, h * 0.58f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val arc = Path().apply {
            moveTo(w * 0.18f, h * 0.40f)
            lineTo(w * 0.62f, h * 0.40f)
            cubicTo(w * 0.86f, h * 0.40f, w * 0.86f, h * 0.76f, w * 0.58f, h * 0.76f)
            lineTo(w * 0.44f, h * 0.76f)
        }
        drawPath(arc, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrRedoIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        val head = Path().apply {
            moveTo(w * 0.64f, h * 0.22f)
            lineTo(w * 0.84f, h * 0.40f)
            lineTo(w * 0.64f, h * 0.58f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val arc = Path().apply {
            moveTo(w * 0.82f, h * 0.40f)
            lineTo(w * 0.38f, h * 0.40f)
            cubicTo(w * 0.14f, h * 0.40f, w * 0.14f, h * 0.76f, w * 0.42f, h * 0.76f)
            lineTo(w * 0.56f, h * 0.76f)
        }
        drawPath(arc, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrDownloadSaveIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        drawLine(tint, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.66f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.30f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.70f, h * 0.48f)
        }
        drawPath(arrow, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.68f)
            lineTo(w * 0.18f, h * 0.82f)
            lineTo(w * 0.82f, h * 0.82f)
            lineTo(w * 0.82f, h * 0.68f)
        }
        drawPath(tray, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrMoreVertIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val cx = size.width * 0.5f
        val r = 1.7.dp.toPx()
        drawCircle(tint, r, Offset(cx, size.height * 0.24f))
        drawCircle(tint, r, Offset(cx, size.height * 0.50f))
        drawCircle(tint, r, Offset(cx, size.height * 0.76f))
    }
}

@Composable
internal fun LrPresetsIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val r = w * 0.25f
        drawCircle(tint, r, Offset(w * 0.40f, h * 0.58f), style = Stroke(sw))
        drawCircle(tint, r, Offset(w * 0.60f, h * 0.42f), style = Stroke(sw))
    }
}

@Composable
internal fun LrCropIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.7.dp.toPx()
        val p1 = Path().apply {
            moveTo(w * 0.30f, h * 0.14f)
            lineTo(w * 0.30f, h * 0.70f)
            lineTo(w * 0.86f, h * 0.70f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.14f, h * 0.30f)
            lineTo(w * 0.70f, h * 0.30f)
            lineTo(w * 0.70f, h * 0.86f)
        }
        drawPath(p1, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p2, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrSlidersEditIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.65.dp.toPx()
        val r = 2.4.dp.toPx()
        val ys = listOf(h * 0.32f, h * 0.68f)
        val xs = listOf(w * 0.36f, w * 0.64f)
        ys.forEachIndexed { idx, y ->
            val kx = xs[idx]
            drawLine(tint, Offset(w * 0.15f, y), Offset(kx - r, y), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(kx + r, y), Offset(w * 0.85f, y), sw, cap = StrokeCap.Round)
            drawCircle(tint, r, Offset(kx, y), style = Stroke(sw))
        }
    }
}

@Composable
internal fun LrColorSwapIcon(tint: Color, modifier: Modifier = Modifier.size(21.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.65.dp.toPx()
        val top = Path().apply {
            moveTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.78f, h * 0.36f)
            moveTo(w * 0.62f, h * 0.20f)
            lineTo(w * 0.78f, h * 0.36f)
            lineTo(w * 0.62f, h * 0.52f)
        }
        val bot = Path().apply {
            moveTo(w * 0.78f, h * 0.66f)
            lineTo(w * 0.22f, h * 0.66f)
            moveTo(w * 0.38f, h * 0.50f)
            lineTo(w * 0.22f, h * 0.66f)
            lineTo(w * 0.38f, h * 0.82f)
        }
        drawPath(top, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(bot, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrAutoWandIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        drawLine(tint, Offset(w * 0.20f, h * 0.80f), Offset(w * 0.68f, h * 0.32f), sw, cap = StrokeCap.Round)
        // Small 4-point sparkle at tip
        drawLine(tint, Offset(w * 0.72f, h * 0.14f), Offset(w * 0.72f, h * 0.28f), sw * 0.85f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.65f, h * 0.21f), Offset(w * 0.79f, h * 0.21f), sw * 0.85f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.84f, h * 0.36f), Offset(w * 0.84f, h * 0.46f), sw * 0.8f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.79f, h * 0.41f), Offset(w * 0.89f, h * 0.41f), sw * 0.8f, cap = StrokeCap.Round)
    }
}

@Composable
internal fun LrLightSunIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val sw = 1.6.dp.toPx()
        val r = size.minDimension * 0.20f
        drawCircle(tint, r, Offset(cx, cy), style = Stroke(sw))
        val rayIn = r + 2.5.dp.toPx()
        val rayOut = r + 5.dp.toPx()
        for (i in 0 until 8) {
            val ang = (i * 45.0) * Math.PI / 180.0
            val c = kotlin.math.cos(ang).toFloat()
            val s = kotlin.math.sin(ang).toFloat()
            drawLine(tint, Offset(cx + c * rayIn, cy + s * rayIn), Offset(cx + c * rayOut, cy + s * rayOut), sw * 0.9f, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun LrColorThermometerIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val h = size.height
        val sw = 1.6.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(cx - 2.6.dp.toPx(), h * 0.14f),
            size = Size(5.2.dp.toPx(), h * 0.48f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(sw)
        )
        drawCircle(tint, 4.2.dp.toPx(), Offset(cx, h * 0.72f), style = Stroke(sw))
    }
}

@Composable
internal fun LrEffectsSquareIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val sw = 1.6.dp.toPx()
        val pad = size.width * 0.18f
        val side = size.width - pad * 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(side, side),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(sw)
        )
        drawCircle(tint, side * 0.22f, Offset(size.width * 0.5f, size.height * 0.5f), style = Stroke(sw * 0.9f))
    }
}

@Composable
internal fun LrDetailTriangleIcon(tint: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val tri = Path().apply {
            moveTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.80f, h * 0.80f)
            lineTo(w * 0.20f, h * 0.80f)
            close()
        }
        drawPath(tri, tint, style = Stroke(sw, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LrColorMixRingIcon(modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.5f - 1.5.dp.toPx()
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(
                    Color(0xFFFF3B30),
                    Color(0xFFFFCC00),
                    Color(0xFF34C759),
                    Color(0xFF32ADE6),
                    Color(0xFFAF52DE),
                    Color(0xFFFF3B30)
                )
            ),
            radius = r,
            style = Stroke(width = 2.4.dp.toPx())
        )
    }
}

@Composable
internal fun LrGradingCirclesIcon(tint: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.5.dp.toPx()
        val r = w * 0.19f
        drawCircle(tint, r, Offset(w * 0.50f, h * 0.30f), style = Stroke(sw))
        drawCircle(tint, r, Offset(w * 0.30f, h * 0.68f), style = Stroke(sw))
        drawCircle(tint, r, Offset(w * 0.70f, h * 0.68f), style = Stroke(sw))
    }
}

@Composable
internal fun LrCloseXIcon(tint: Color, modifier: Modifier = Modifier.size(16.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val pad = size.width * 0.24f
        val sw = 1.75.dp.toPx()
        drawLine(tint, Offset(pad, pad), Offset(size.width - pad, size.height - pad), sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width - pad, pad), Offset(pad, size.height - pad), sw, cap = StrokeCap.Round)
    }
}

@Composable
internal fun LrVolumeIcon(muted: Boolean, tint: Color, modifier: Modifier = Modifier.size(18.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.16f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.56f, h * 0.22f)
            lineTo(w * 0.56f, h * 0.78f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.62f)
            close()
        }
        drawPath(body, tint, style = Stroke(sw, join = StrokeJoin.Round))
        if (muted) {
            drawLine(tint, Offset(w * 0.68f, h * 0.38f), Offset(w * 0.88f, h * 0.62f), sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.88f, h * 0.38f), Offset(w * 0.68f, h * 0.62f), sw, cap = StrokeCap.Round)
        } else {
            val wave = Path().apply {
                moveTo(w * 0.70f, h * 0.34f)
                cubicTo(w * 0.82f, h * 0.44f, w * 0.82f, h * 0.56f, w * 0.70f, h * 0.66f)
            }
            drawPath(wave, tint, style = Stroke(sw, cap = StrokeCap.Round))
        }
    }
}

@Composable
internal fun LrPlayPauseIcon(isPlaying: Boolean, tint: Color, modifier: Modifier = Modifier.size(16.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        if (isPlaying) {
            val bw = w * 0.18f
            drawRoundRect(tint, Offset(w * 0.26f, h * 0.22f), Size(bw, h * 0.56f), CornerRadius(2f, 2f))
            drawRoundRect(tint, Offset(w * 0.56f, h * 0.22f), Size(bw, h * 0.56f), CornerRadius(2f, 2f))
        } else {
            val tri = Path().apply {
                moveTo(w * 0.28f, h * 0.20f)
                lineTo(w * 0.80f, h * 0.50f)
                lineTo(w * 0.28f, h * 0.80f)
                close()
            }
            drawPath(tri, tint)
        }
    }
}

@Composable
internal fun LrExpandIcon(expanded: Boolean, tint: Color, modifier: Modifier = Modifier.size(14.dp), contentDescription: String? = null) {
    val semMod = if (contentDescription != null) modifier.semantics { this.contentDescription = contentDescription } else modifier
    Canvas(modifier = semMod) {
        val w = size.width
        val h = size.height
        val sw = 1.65.dp.toPx()
        val cap = StrokeCap.Round
        if (!expanded) {
            // Outward diagonal arrows (expand)
            drawLine(tint, Offset(w * 0.56f, h * 0.44f), Offset(w * 0.84f, h * 0.16f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.60f, h * 0.16f), Offset(w * 0.84f, h * 0.16f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.84f, h * 0.40f), Offset(w * 0.84f, h * 0.16f), strokeWidth = sw, cap = cap)

            drawLine(tint, Offset(w * 0.44f, h * 0.56f), Offset(w * 0.16f, h * 0.84f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.40f, h * 0.84f), Offset(w * 0.16f, h * 0.84f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.16f, h * 0.60f), Offset(w * 0.16f, h * 0.84f), strokeWidth = sw, cap = cap)
        } else {
            // Inward diagonal arrows (collapse)
            drawLine(tint, Offset(w * 0.84f, h * 0.16f), Offset(w * 0.56f, h * 0.44f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.56f, h * 0.22f), Offset(w * 0.56f, h * 0.44f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.78f, h * 0.44f), Offset(w * 0.56f, h * 0.44f), strokeWidth = sw, cap = cap)

            drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.44f, h * 0.56f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.44f, h * 0.78f), Offset(w * 0.44f, h * 0.56f), strokeWidth = sw, cap = cap)
            drawLine(tint, Offset(w * 0.22f, h * 0.56f), Offset(w * 0.44f, h * 0.56f), strokeWidth = sw, cap = cap)
        }
    }
}

/**
 * Compact bottom-pinned Undo (↶), Redo (↷), and Reset (↺) action strip displayed consistently
 * in the lower thumb zone while making adjustments in both Live Camera and Photo Studio.
 */
@Composable
internal fun PinnedAdjustActionBar(
    canUndo: Boolean,
    canRedo: Boolean,
    canReset: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    useGlassCapsule: Boolean = false,
    visibility: Float = 1f,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val undoTint = if (canUndo) LightroomTokens.TextPrimary else LightroomTokens.TextPrimary.copy(alpha = 0.34f)
    val redoTint = if (canRedo) LightroomTokens.TextPrimary else LightroomTokens.TextPrimary.copy(alpha = 0.32f)
    val resetTint = if (canReset) LightroomTokens.Destructive else LightroomTokens.TextPrimary.copy(alpha = 0.34f)

    val containerMod = if (useGlassCapsule) {
        modifier
            .fillMaxWidth()
            .liquidGlassPanel(
                cornerRadius = 50.dp,
                tintColor = Color(0xFF0A0C10),
                tintAlpha = 0.18f,
                visibility = visibility,
                elevated = true,
                blurRadius = 2.5.dp,
                refractStrength = 26.dp
            )
            .alpha(visibility)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    } else {
        modifier
            .fillMaxWidth()
            .alpha(visibility)
            .padding(horizontal = 14.dp, vertical = 5.dp)
    }

    Row(
        modifier = containerMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val strUndoCd = stringResource(R.string.cd_undo)
        val strRedoCd = stringResource(R.string.cd_redo)
        val strResetCd = stringResource(R.string.cd_reset_all)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (canUndo) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.04f)
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = strUndoCd
                    }
                    .clickable(enabled = canUndo, role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUndo()
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                LrUndoIcon(tint = undoTint, modifier = Modifier.size(15.dp))
                Text(
                    text = stringResource(R.string.action_undo),
                    color = undoTint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        if (canRedo) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.04f)
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription = strRedoCd
                    }
                    .clickable(enabled = canRedo, role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRedo()
                    },
                contentAlignment = Alignment.Center
            ) {
                LrRedoIcon(tint = redoTint, modifier = Modifier.size(15.dp))
            }
        }

        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(30.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (canReset) LightroomTokens.Destructive.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f)
                )
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = strResetCd
                }
                .clickable(enabled = canReset, role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onReset()
                }
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ResetIcon(tint = resetTint, modifier = Modifier.size(13.5.dp))
            Text(
                text = stringResource(R.string.action_reset),
                color = resetTint,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(view, lifecycleOwner, enabled) {
        fun updateKeepScreenOn() {
            val isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            view.keepScreenOn = enabled && isStarted
        }
        updateKeepScreenOn()
        val observer = LifecycleEventObserver { _, _ -> updateKeepScreenOn() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view.keepScreenOn = false
        }
    }
}
