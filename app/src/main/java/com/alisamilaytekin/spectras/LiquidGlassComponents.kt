package com.alisamilaytekin.spectras

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun rememberLiquidInteractionSource(): MutableInteractionSource = remember { MutableInteractionSource() }

/**
 * Crisp geometric Canvas check mark replacing raw Unicode check glyphs.
 */
@Composable
internal fun LiquidGlassCheckIcon(
    modifier: Modifier = Modifier.size(14.dp),
    color: Color = LiquidGlassTokens.TextPrimary,
    strokeWidth: Dp = 2.dp
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.53f)
            lineTo(w * 0.42f, h * 0.76f)
            lineTo(w * 0.84f, h * 0.26f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = strokeWidth.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * Crisp geometric Canvas split-wipe handle icon (< | >) replacing raw Unicode arrows.
 */
@Composable
internal fun LiquidGlassSplitHandleIcon(
    modifier: Modifier = Modifier.size(20.dp),
    color: Color = LiquidGlassTokens.TextPrimary
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(
            color = color.copy(alpha = 0.72f),
            start = Offset(w * 0.5f, h * 0.20f),
            end = Offset(w * 0.5f, h * 0.80f),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        val leftChev = Path().apply {
            moveTo(w * 0.34f, h * 0.32f)
            lineTo(w * 0.16f, h * 0.50f)
            lineTo(w * 0.34f, h * 0.68f)
        }
        drawPath(path = leftChev, color = color, style = stroke)
        val rightChev = Path().apply {
            moveTo(w * 0.66f, h * 0.32f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.66f, h * 0.68f)
        }
        drawPath(path = rightChev, color = color, style = stroke)
    }
}

@Composable
internal fun LiquidGlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    destructive: Boolean = false,
    style: LiquidButtonStyle = when {
        destructive -> LiquidButtonStyle.DESTRUCTIVE
        selected -> LiquidButtonStyle.SELECTED
        else -> LiquidButtonStyle.NEUTRAL
    },
    cornerRadius: Dp = 50.dp,
    minHeight: Dp = 36.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    visibility: Float = 1f,
    interactionSource: MutableInteractionSource = rememberLiquidInteractionSource(),
    content: @Composable RowScope.() -> Unit
) {
    val isDestructive = style == LiquidButtonStyle.DESTRUCTIVE
    val isSelected = style == LiquidButtonStyle.SELECTED || isDestructive
    val isSubtle = style == LiquidButtonStyle.SUBTLE
    val effectiveAccent = if (isDestructive) LiquidGlassTokens.DestructiveRuby else LiquidGlassTokens.AccentCrystal
    val tintAlpha = when {
        isDestructive -> 0.72f
        isSelected -> 0.65f
        isSubtle -> 0.10f
        else -> 0.16f
    }
    val contentColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        isDestructive -> Color(0xFFFFD8DB)
        isSelected -> LiquidGlassTokens.TextPrimary
        isSubtle -> LiquidGlassTokens.TextSecondary
        else -> LiquidGlassTokens.TextPrimary
    }

    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.46f)
            .heightIn(min = minHeight)
            .liquidGlassButton(
                cornerRadius = cornerRadius,
                selected = isSelected,
                accentColor = effectiveAccent,
                tintAlpha = tintAlpha,
                visibility = visibility,
                interactionSource = if (enabled) interactionSource else null
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
internal fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = LiquidGlassSizes.TopBarHeight,
    enabled: Boolean = true,
    selected: Boolean = false,
    destructive: Boolean = false,
    visibility: Float = 1f,
    contentDescription: String? = null,
    interactionSource: MutableInteractionSource = rememberLiquidInteractionSource(),
    content: @Composable () -> Unit
) {
    val accent = if (destructive) LiquidGlassTokens.DestructiveRuby else LiquidGlassTokens.AccentCrystal
    val tintAlpha = when {
        destructive -> 0.70f
        selected -> 0.65f
        else -> 0.16f
    }
    val iconColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        destructive -> Color(0xFFFFD8DB)
        selected -> LiquidGlassTokens.TextPrimary
        else -> LiquidGlassTokens.TextSecondary
    }
    val semMod = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(semMod)
            .size(size)
            .alpha(if (enabled) 1f else 0.44f)
            .liquidGlassButton(
                cornerRadius = size / 2,
                selected = selected || destructive,
                accentColor = accent,
                tintAlpha = tintAlpha,
                visibility = visibility,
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
        CompositionLocalProvider(LocalContentColor provides iconColor) {
            content()
        }
    }
}

@Composable
internal fun <T> LiquidGlassSegmentedControl(
    items: List<T>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    badgeProvider: ((T) -> Boolean)? = null,
    enabledProvider: ((T) -> Boolean)? = null,
    compact: Boolean = false,
    visibility: Float = 1f
) {
    if (items.isEmpty()) return
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    val barHeight = if (compact) 32.dp else 38.dp
    val outerCorner = barHeight / 2
    val innerCorner = (barHeight - 6.dp) / 2

    BoxWithConstraints(
        modifier = modifier
            .height(barHeight)
            .liquidGlassWell(
                cornerRadius = outerCorner,
                visibility = visibility
            )
            .padding(3.dp)
    ) {
        val count = items.size.coerceAtLeast(1)
        val slotWidth = maxWidth / count
        val indicatorOffsetState = animateDpAsState(
            targetValue = slotWidth * selectedIndex,
            animationSpec = SpectraMotion.microSpring(),
            label = "liquidSegmentSlide"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffsetState.value.roundToPx(), 0) }
                .width(slotWidth)
                .fillMaxHeight()
                .liquidGlassButton(
                    cornerRadius = innerCorner,
                    selected = true,
                    accentColor = LiquidGlassTokens.AccentCrystal,
                    tintAlpha = 0.65f,
                    visibility = visibility
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                val isEnabled = enabledProvider?.invoke(item) ?: true
                val hasBadge = badgeProvider?.invoke(item) ?: false
                val itemInteraction = rememberLiquidInteractionSource()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(if (isEnabled) 1f else 0.45f)
                        .clickable(
                            enabled = isEnabled,
                            role = Role.Tab,
                            interactionSource = itemInteraction,
                            indication = null,
                            onClick = { onSelect(item) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (compact && items.size >= 4) 4.dp else 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val labelFontSize = when {
                            compact && items.size >= 4 -> 10.5.sp
                            compact -> 11.sp
                            else -> 12.sp
                        }
                        Text(
                            text = labelProvider(item),
                            color = if (isSelected) LiquidGlassTokens.TextPrimary else Color.White.copy(alpha = 0.84f),
                            fontSize = labelFontSize,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        if (hasBadge) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(LiquidGlassTokens.IndicatorWarm)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiquidGlassToggleSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = rememberLiquidInteractionSource()
    val isPressed by interactionSource.collectIsPressedAsState()

    val trackTint by animateColorAsState(
        targetValue = if (checked) Color(0xFF2B6FA8) else Color(0xFF141822),
        animationSpec = SpectraMotion.fastEaseTween(160),
        label = "liquidSwitchTrack"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed) 29.dp else 24.dp,
        animationSpec = SpectraMotion.microSpring(),
        label = "liquidSwitchThumbWidth"
    )
    val thumbOffsetXState = animateDpAsState(
        targetValue = if (checked) (52.dp - 3.dp - thumbWidth) else 3.dp,
        animationSpec = SpectraMotion.microSpring(),
        label = "liquidSwitchThumbX"
    )

    val semMod = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    val clickMod = if (onCheckedChange != null) {
        Modifier.clickable(
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(semMod)
            .size(width = 52.dp, height = 30.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(15.dp))
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to trackTint.copy(alpha = if (checked) 0.72f else 0.92f),
                        1.0f to if (checked) Color(0xFF4CA8EB).copy(alpha = 0.62f) else LiquidGlassTokens.GlassSurfaceBottom
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = if (checked) 0.22f else 0.08f),
                        0.45f to Color.Transparent
                    )
                )
                drawOutline(
                    outline = RoundedCornerShape(15.dp).createOutline(size, layoutDirection, this),
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (checked) 0.56f else 0.24f),
                            if (checked) LiquidGlassTokens.AccentCrystal.copy(alpha = 0.46f) else Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .then(clickMod),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetXState.value.roundToPx(), 0) }
                .size(width = thumbWidth, height = 24.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(12.dp),
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.55f)
                )
                .clip(RoundedCornerShape(12.dp))
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color(0xFFFFFFFF),
                            0.55f to Color(0xFFE8EEF7),
                            1.0f to Color(0xFFCBD6E8)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.35f, size.height * 0.25f),
                            radius = size.width * 0.7f
                        )
                    )
                }
        )
    }
}

@Composable
internal fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    maxWidth: Dp = 400.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
    title: (@Composable () -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    dismissAction: (@Composable () -> Unit)? = null,
    confirmAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        CompositionLocalProvider(LocalLiveGlassBackdrop provides null) {
            Column(
                modifier = modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = maxWidth)
                    .liquidGlassPanel(
                        cornerRadius = 28.dp,
                        tintColor = Color(0xFF0F131C),
                        tintAlpha = 0.90f,
                        elevated = true
                    )
                    .padding(contentPadding)
            ) {
                if (title != null || subtitle != null) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        title?.invoke()
                        subtitle?.invoke()
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
                content()
                if (dismissAction != null || confirmAction != null) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        dismissAction?.invoke()
                        confirmAction?.invoke()
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiquidGlassBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 480.dp,
    contentPadding: PaddingValues = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setDimAmount(0f)
        }
        CompositionLocalProvider(LocalLiveGlassBackdrop provides null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.26f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = modifier
                        .fillMaxWidth()
                        .widthIn(max = maxWidth)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .liquidGlassPanel(
                            cornerRadius = 28.dp,
                            tintColor = Color(0xFF0E121B),
                            tintAlpha = 0.92f,
                            elevated = true,
                            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                        )
                        .navigationBarsPadding()
                        .padding(contentPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                    content()
                }
            }
        }
    }
}

@Composable
internal fun LiquidGlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    yOffsetDp: Dp = 44.dp,
    offset: IntOffset? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!expanded) return
    val resolvedOffset = offset ?: with(LocalDensity.current) { IntOffset(0, yOffsetDp.roundToPx()) }
    Popup(
        alignment = Alignment.TopEnd,
        offset = resolvedOffset,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        CompositionLocalProvider(LocalLiveGlassBackdrop provides null) {
            Column(
                modifier = modifier
                    .widthIn(min = 196.dp, max = 276.dp)
                    .liquidGlassPanel(
                        cornerRadius = 20.dp,
                        tintColor = Color(0xFF10141E),
                        tintAlpha = 0.92f,
                        elevated = true
                    )
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    }
}

@Composable
internal fun LiquidGlassDropdownItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true
) {
    val itemColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        destructive -> LiquidGlassTokens.DestructiveRuby
        selected -> LiquidGlassTokens.TextPrimary
        else -> LiquidGlassTokens.TextSecondary
    }
    val rowBg = when {
        destructive -> LiquidGlassTokens.DestructiveRubySoft
        selected -> LiquidGlassTokens.AccentCrystalSoft
        else -> Color.Transparent
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 0.8.dp,
                        color = LiquidGlassTokens.AccentCrystal.copy(alpha = 0.36f),
                        shape = RoundedCornerShape(14.dp)
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = rememberLiquidInteractionSource(),
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides itemColor) {
                leadingIcon()
            }
        }
        Text(
            text = text,
            color = itemColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides itemColor) {
                trailingIcon()
            }
        } else if (selected) {
            LiquidGlassCheckIcon(
                modifier = Modifier.size(14.dp),
                color = LiquidGlassTokens.AccentCrystal
            )
        }
    }
}

/**
 * Apple iOS 26 Inset Grouped Liquid Glass section header (11.5sp SemiBold, subtle uppercase tracking).
 */
@Composable
internal fun LiquidGlassGroupHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        color = LiquidGlassTokens.TextSecondary.copy(alpha = 0.80f),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.55.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/**
 * Apple iOS 26 Inset Grouped Liquid Glass container (`18.dp` radius) so related rows live inside
 * one calm glass surface separated by `0.5.dp` inset hairlines rather than stacked bordered boxes.
 */
@Composable
internal fun LiquidGlassInsetGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassPanel(
                cornerRadius = 18.dp,
                tintColor = Color(0xFF141822),
                tintAlpha = 0.42f,
                elevated = false,
                blurRadius = 3.dp,
                refractStrength = 20.dp
            ),
        content = content
    )
}

/**
 * Apple `0.5.dp` inset row separator aligned to leading content gutter (`16.dp`).
 */
@Composable
internal fun LiquidGlassInsetDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 16.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.10f))
    )
}

/**
 * Apple Popover Menu section divider (`0.5.dp` subtle glass hairline).
 */
@Composable
internal fun LiquidGlassMenuDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.12f))
    )
}

/**
 * Apple iOS 26 Control Center / Hybrid Popover Quick Toggle Tile in unified Liquid Glass.
 */
@Composable
internal fun LiquidGlassQuickTile(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueText: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    icon: @Composable (Color) -> Unit
) {
    val interactionSource = rememberLiquidInteractionSource()
    val accent = if (destructive) LiquidGlassTokens.DestructiveRuby else LiquidGlassTokens.AccentCrystal
    val iconColor = when {
        !enabled -> LiquidGlassTokens.TextMuted
        destructive -> LiquidGlassTokens.DestructiveRuby
        active -> LiquidGlassTokens.AccentCrystal
        else -> LiquidGlassTokens.TextPrimary
    }
    Column(
        modifier = modifier
            .height(58.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .liquidGlassButton(
                cornerRadius = 14.dp,
                selected = active,
                accentColor = accent,
                tintColor = Color(0xFF0C1018),
                tintAlpha = if (active) 0.56f else 0.34f,
                interactionSource = interactionSource
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                selected = active
                contentDescription = if (valueText != null) "$label $valueText" else label
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        icon(iconColor)
        Text(
            text = valueText ?: label,
            color = if (active) Color.White else Color.White.copy(alpha = 0.90f),
            fontSize = 10.5.sp,
            fontFamily = if (valueText != null) FontFamily.Monospace else FontFamily.Default,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun LiquidGlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = 1,
    enabled: Boolean = true,
    textStyle: TextStyle = TextStyle(
        color = LiquidGlassTokens.TextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium
    ),
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .liquidGlassWell(
                cornerRadius = 14.dp,
                focused = isFocused,
                accentColor = LiquidGlassTokens.AccentCrystal
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    color = LiquidGlassTokens.TextMuted,
                    fontSize = textStyle.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                maxLines = maxLines,
                textStyle = textStyle,
                cursorBrush = SolidColor(LiquidGlassTokens.AccentCrystal),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
            )
        }
        if (trailingContent != null) {
            trailingContent()
        }
    }
}

@Composable
internal fun LiquidGlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp,
    accentColor: Color = LiquidGlassTokens.AccentCrystal
) {
    val clamped by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = SpectraMotion.fastEaseTween(140),
        label = "liquidProgressFill"
    )
    val radius = height / 2
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .liquidGlassWell(cornerRadius = radius)
    ) {
        if (clamped > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(RoundedCornerShape(radius))
                    .drawBehind {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.72f),
                                    Color(0xFFC5E9FF)
                                )
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = 0.45f),
                                0.55f to Color.Transparent
                            )
                        )
                    }
            )
        }
    }
}

@Composable
internal fun LiquidGlassBannerPill(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    visibility: Float = 1f,
    onClick: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val baseMod = if (onClick != null) {
        val interactionSource = rememberLiquidInteractionSource()
        modifier
            .liquidGlassButton(
                cornerRadius = 50.dp,
                selected = accentColor != null,
                accentColor = accentColor ?: LiquidGlassTokens.AccentCrystal,
                tintAlpha = if (accentColor != null) 0.62f else 0.16f,
                visibility = visibility,
                interactionSource = interactionSource
            )
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    } else {
        modifier.liquidGlassPanel(
            cornerRadius = 50.dp,
            tintColor = accentColor ?: Color(0xFF0A0C10),
            tintAlpha = if (accentColor != null) 0.24f else 0.18f,
            visibility = visibility,
            elevated = true
        )
    }

    Row(
        modifier = baseMod.padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingContent?.invoke()
        content()
        trailingContent?.invoke()
    }
}

