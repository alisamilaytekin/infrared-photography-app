package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Authentic Apple iOS 26 Clear Liquid Glass Optical Engine for SpectraS (0 external dependencies).
 *
 * Implements the true hardware multi-pass GPU RenderEffect pipeline (Android 13+ / API 33+),
 * modeled directly after Apple's iOS 26 `UIGlassEffect` and Kyant0's Apache-2.0 AndroidLiquidGlass
 * optical shaders:
 * 1. High-resolution live backdrop capture mapped 1:1 with exact sub-pixel `Matrix` & `FILTER_MODE_LINEAR`
 *    into a per-control hardware `GraphicsLayer` (zero low-res pixelation, zero sparse-tap ring blur).
 * 2. Hardware `RenderEffect` chain executed natively on the GPU:
 *    - Apple Vibrancy (`1.50x` saturation + gentle luminous lift) via `createColorFilterEffect`
 *    - Crystal-clear micro Gaussian blur (`2.0dp` buttons/pills, `3.5dp` panels — NEVER foggy `22dp` milk!)
 *      via native `createBlurEffect` with `padding` margin (zero edge vignette or bleed)
 *    - Authentic water-droplet convex bevel refraction (`RoundedRectRefractionShaderString`,
 *      `circleMap` profile with `depthEffect`, crystal-clear undistorted center, unmistakable curved-lens
 *      refraction around per-corner rounded edges) via `createRuntimeShaderEffect`.
 * 3. Minimal crystal surface contrast scrim (`0.13–0.20` alpha — crystal water clarity, zero gray mud),
 *    wet upper meniscus gloss, and authentic dual-corner 45° additive (`BlendMode.Plus`) specular rim
 *    highlight (`DefaultHighlightShaderString`) + subtle dark outer definition hairline.
 * 4. Authentic iOS 26 gel-swell press elasticity (`1.055x` damped spring) + pointer-following bloom.
 * 5. Instant `0f` full-transparency dissolve while dragging any slider via [visibility].
 */

@Stable
internal class LiveGlassBackdropState {
    var bitmap: Bitmap? = null
        private set
    var containerOrigin: Offset = Offset.Zero
        private set
    var containerSize: Size = Size.Zero
        private set
    var fitCenter: Boolean = false
        private set

    // Effective displayed image rect in root coordinates (accounts for FIT_CENTER letterboxing in Studio).
    var rootOrigin: Offset = Offset.Zero
        private set
    var rootSize: Size = Size.Zero
        private set

    // Optional full-screen ambient bleed container bounds (used by CameraScreen so top & bottom Liquid Glass
    // chrome refracts the live blurred ambient bleed behind it instead of falling back to flat gradients).
    var ambientOrigin: Offset = Offset.Zero
        private set
    var ambientSize: Size = Size.Zero
        private set

    // Read ONLY inside DrawScope so live frames redraw GPU layers with ZERO recompositions!
    var frameVersion by mutableIntStateOf(0)
        private set

    // Incremented ONLY when layout/aspect bounds change (never per camera frame).
    var boundsVersion by mutableIntStateOf(0)
        private set

    // Live camera GPU RenderEffect (Color Swap, 12-band HSL, LUT, LookGrade) chained into Liquid Glass!
    var previewRenderEffect: AndroidRenderEffect? = null
        private set
    var previewEffectVersion by mutableIntStateOf(0)
        private set

    fun publishPreviewEffect(effect: AndroidRenderEffect?) {
        previewRenderEffect = effect
        previewEffectVersion++
        frameVersion++
    }

    fun updateBounds(coords: LayoutCoordinates, fitCenter: Boolean = false) {
        if (!coords.isAttached) return
        val pos = coords.positionInRoot()
        val w = coords.size.width.toFloat()
        val h = coords.size.height.toFloat()
        if (w > 1f && h > 1f) {
            if (containerOrigin != pos || containerSize.width != w || containerSize.height != h || this.fitCenter != fitCenter) {
                containerOrigin = pos
                containerSize = Size(w, h)
                this.fitCenter = fitCenter
                recomputeDisplayedRect()
                frameVersion++
            }
        }
    }

    fun updateAmbientBounds(coords: LayoutCoordinates) {
        if (!coords.isAttached) return
        val pos = coords.positionInRoot()
        val w = coords.size.width.toFloat()
        val h = coords.size.height.toFloat()
        if (w > 1f && h > 1f && (ambientOrigin != pos || ambientSize.width != w || ambientSize.height != h)) {
            ambientOrigin = pos
            ambientSize = Size(w, h)
            boundsVersion++
            frameVersion++
        }
    }

    fun publishFrame(bmp: Bitmap?) {
        val prevW = bitmap?.width ?: 0
        val prevH = bitmap?.height ?: 0
        bitmap = bmp
        if (fitCenter && bmp != null && !bmp.isRecycled && (bmp.width != prevW || bmp.height != prevH)) {
            recomputeDisplayedRect()
        }
        frameVersion++
    }

    private fun recomputeDisplayedRect() {
        val cw = containerSize.width
        val ch = containerSize.height
        if (cw <= 1f || ch <= 1f) {
            rootOrigin = containerOrigin
            rootSize = containerSize
            boundsVersion++
            return
        }
        val bmp = bitmap
        if (!fitCenter || bmp == null || bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
            rootOrigin = containerOrigin
            rootSize = containerSize
            boundsVersion++
            return
        }
        val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val boxAspect = cw / ch
        if (bmpAspect > boxAspect) {
            val drawW = cw
            val drawH = cw / bmpAspect
            rootOrigin = Offset(containerOrigin.x, containerOrigin.y + (ch - drawH) * 0.5f)
            rootSize = Size(drawW, drawH)
        } else {
            val drawH = ch
            val drawW = ch * bmpAspect
            rootOrigin = Offset(containerOrigin.x + (cw - drawW) * 0.5f, containerOrigin.y)
            rootSize = Size(drawW, drawH)
        }
        boundsVersion++
    }

    /** True only when the glass surface predominantly sits over the live camera/photo rectangle. */
    fun overlapsRect(origin: Offset, size: Size, minCoverage: Float = 0.80f): Boolean {
        if (rootSize.width <= 1f || rootSize.height <= 1f || size.width <= 1f || size.height <= 1f) {
            return false
        }
        val bLeft = rootOrigin.x
        val bTop = rootOrigin.y
        val bRight = bLeft + rootSize.width
        val bBottom = bTop + rootSize.height
        val sLeft = origin.x
        val sTop = origin.y
        val sRight = sLeft + size.width
        val sBottom = sTop + size.height
        val interW = minOf(bRight, sRight) - maxOf(bLeft, sLeft)
        val interH = minOf(bBottom, sBottom) - maxOf(bTop, sTop)
        if (interW <= 0f || interH <= 0f) return false
        return (interH / size.height) >= minCoverage && (interW / size.width) >= minCoverage
    }

    /**
     * Resolves the backdrop bitmap display rectangle (origin, size, isAmbient) for a glass surface:
     * 1. Inside the sharp 4:3 viewfinder -> exact 1:1 pixel-aligned viewfinder rect (`isAmbient = false`).
     * 2. Outside the 4:3 viewfinder when a full-screen ambient bleed container is active ->
     *    ContentScale.Crop rect of the live frame filling the ambient container (`isAmbient = true`).
     */
    fun resolveBackdropRect(origin: Offset, size: Size, minCoverage: Float = 0.50f): Triple<Offset, Size, Boolean>? {
        if (overlapsRect(origin, size, minCoverage)) {
            return Triple(rootOrigin, rootSize, false)
        }
        val bmp = bitmap
        if (bmp == null || bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return null
        if (ambientSize.width <= 1f || ambientSize.height <= 1f || size.width <= 1f || size.height <= 1f) return null
        val aLeft = ambientOrigin.x
        val aTop = ambientOrigin.y
        val aRight = aLeft + ambientSize.width
        val aBottom = aTop + ambientSize.height
        val interW = minOf(aRight, origin.x + size.width) - maxOf(aLeft, origin.x)
        val interH = minOf(aBottom, origin.y + size.height) - maxOf(aTop, origin.y)
        if (interW <= 0f || interH <= 0f) return null
        if ((interH / size.height) < minCoverage || (interW / size.width) < minCoverage) return null

        val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val boxAspect = ambientSize.width / ambientSize.height
        return if (bmpAspect > boxAspect) {
            val drawH = ambientSize.height
            val drawW = drawH * bmpAspect
            Triple(Offset(ambientOrigin.x + (ambientSize.width - drawW) * 0.5f, ambientOrigin.y), Size(drawW, drawH), true)
        } else {
            val drawW = ambientSize.width
            val drawH = drawW / bmpAspect
            Triple(Offset(ambientOrigin.x, ambientOrigin.y + (ambientSize.height - drawH) * 0.5f), Size(drawW, drawH), true)
        }
    }
}

internal val LocalLiveGlassBackdrop = compositionLocalOf<LiveGlassBackdropState?> { null }

@Composable
internal fun rememberLiveGlassBackdropState(): LiveGlassBackdropState = remember { LiveGlassBackdropState() }

@Stable
internal class GlassBackdropGate(val minCoverage: Float = 0.50f) {
    var origin: Offset by mutableStateOf(Offset.Zero)
    var size: Size by mutableStateOf(Size.Zero)

    fun allows(backdrop: LiveGlassBackdropState): Boolean {
        if (size.width <= 1f || size.height <= 1f) return true
        return backdrop.overlapsRect(origin, size, minCoverage)
    }
}

internal val LocalGlassBackdropGate = compositionLocalOf<GlassBackdropGate?> { null }

/**
 * Ensures a composite Liquid Glass container (such as a bottom deck) and all nested child glass
 * buttons stay visually consistent: if the container extends significantly outside the live camera
 * preview (e.g. in 4:3 mode where the bottom half sits on pure black chrome), both the container
 * and its child buttons render clean Apple Dark Liquid Glass with zero edge-clamped smearing.
 *
 * Evaluated strictly in the Draw phase (via [LocalGlassBackdropGate]) after [onGloballyPositioned]
 * runs in Layout, so opening panels render true Liquid Glass from the very first frame with zero
 * Composition-phase pop-in or shader recompilation.
 */
@Composable
internal fun LiquidGlassBackdropScope(
    modifier: Modifier = Modifier,
    minCoverage: Float = 0.50f,
    content: @Composable () -> Unit
) {
    val gate = remember(minCoverage) { GlassBackdropGate(minCoverage) }
    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val pos = coords.positionInRoot()
                val sz = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                if (pos != gate.origin) gate.origin = pos
                if (sz != gate.size) gate.size = sz
            }
        }
    ) {
        CompositionLocalProvider(LocalGlassBackdropGate provides gate) {
            content()
        }
    }
}

/**
 * Shared spring/tween motion tokens used across all camera & studio panels.
 */
internal object SpectraMotion {
    const val PanelFadeInMs = 180
    const val PanelFadeOutMs = 125
    const val ScrubFadeOutMs = 115
    const val ScrubFadeInMs = 210

    fun <T> panelSizeSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> panelSlideSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = 380f
    )

    /** Authentic iOS 26 Liquid Glass elastic gel-swell spring. */
    fun <T> pressScaleSpring() = spring<T>(
        dampingRatio = 0.58f,
        stiffness = 440f
    )

    /** Critically damped high-refresh (60-144Hz) spring for UI icons, chevrons, and gentle fades. */
    fun <T> smoothUiSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    /** Crisp micro-interaction spring for segmented pills and Liquid Glass switches. */
    fun <T> microSpring() = spring<T>(
        dampingRatio = 0.84f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> fastEaseTween(durationMs: Int = 175) = tween<T>(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )
}

/**
 * Standardized Apple iOS 26 / Leica-grade Liquid Glass control dimensions so every top bar pill,
 * viewfinder floating button, lens selector, and shutter control aligns with clean visual rhythm.
 */
internal object LiquidGlassSizes {
    /** Unified height for top chrome bar pills (Studio button & Flash/Tools/Settings capsule). */
    val TopBarHeight = 38.dp
    /** Unified diameter/height for all viewfinder floating droplets & lens selector capsule. */
    val FloatingControlSize = 38.dp
    /** Unified height for compact status/mode pills (Telemetry pill & Video toggle pill). */
    val CompactPillHeight = 32.dp
    /** Primary shutter outer diameter. */
    val ShutterPrimarySize = 64.dp
    /** Outer shutter row circular buttons (Gallery & Flip Camera). */
    val ShutterOuterButtonSize = 44.dp
    /** Inner shutter row circular buttons (Undo & Reset). */
    val ShutterInnerButtonSize = 38.dp
    /** Standard icon size inside 38dp floating/top glass buttons. */
    val StandardIconSize = 16.dp
}

/**
 * Unified Apple iOS 26 Liquid Glass design tokens across every screen, sheet, dialog,
 * dropdown, slider, segmented control, toggle switch, banner pill, and onboarding surface.
 */
internal object LiquidGlassTokens {
    val ObsidianVoid = Color(0xFF000000)
    val GlassBackdrop = Color(0xFF0B0E14)
    val GlassSurfaceTop = Color(0xFF232732)
    val GlassSurfaceMid = Color(0xFF151820)
    val GlassSurfaceBottom = Color(0xFF0E1016)
    val GlassSelectedTop = Color(0xFF333B4E)
    val GlassSelectedMid = Color(0xFF202533)
    val GlassSelectedBottom = Color(0xFF151924)
    val GlassWellTop = Color(0xFF0A0C11)
    val GlassWellBottom = Color(0xFF131720)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFC2C6D2)
    val TextMuted = Color(0xFF7D8394)

    val AccentCrystal = Color(0xFF7CC4FF)
    val AccentCrystalSoft = Color(0x287CC4FF)
    val DestructiveRuby = Color(0xFFE5484D)
    val DestructiveRubySoft = Color(0x2AE5484D)
    val IndicatorWarm = Color(0xFFF2C97D)

    val HairlineSpecular = Color(0x32FFFFFF)
    val HairlineSubtle = Color(0x18FFFFFF)
}

internal enum class LiquidButtonStyle {
    NEUTRAL,
    SELECTED,
    DESTRUCTIVE,
    SUBTLE
}

/**
 * Exact rounded-rect SDF + outward gradient + water-droplet `circleMap` optical refraction shader
 * with subtle physical RGB chromatic prism dispersion (red bends slightly less than green, blue
 * slightly more — matching Apple iOS 26 Liquid Glass crystal edge optics, with NaN-safe guards for
 * Mali / Exynos Xclipse / Adreno GPUs).
 *
 * - Center (`-sd >= refractionHeight`) returns crystal-clear undistorted pixels.
 * - Curved rim (`0 < -sd < refractionHeight`) smoothly bends rays inward via `circleMap` + `depthEffect`
 *   with subtle prismatic R/G/B wavelength separation.
 */
internal const val LIQUID_GLASS_REFRACTION_AGSL = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float dispersionAmount;
uniform float depthEffect;

float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, float2(0.0))) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        float2 clamped = max(cornerCoord, float2(0.0));
        float len = length(clamped);
        float2 dir = (len > 0.0001) ? (clamped / len) : float2(1.0, 0.0);
        return sign(coord) * dir;
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    float c = clamp(x, 0.0, 1.0);
    return 1.0 - sqrt(max(1.0 - c * c, 0.0));
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float edgeFactor = circleMap(1.0 - (-sd) / max(refractionHeight, 0.001));
    float d = edgeFactor * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 rawGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float cLen = length(centeredCoord);
    float2 centerDir = (cLen > 0.001) ? (centeredCoord / cLen) : float2(0.0);
    float2 combined = rawGrad + depthEffect * centerDir;
    float combLen = length(combined);
    float2 grad = (combLen > 0.0001) ? (combined / combLen) : rawGrad;

    if (dispersionAmount <= 0.05) {
        return content.eval(coord + d * grad);
    }
    float disp = edgeFactor * dispersionAmount;
    half4 gSample = content.eval(coord + d * grad);
    half r = content.eval(coord + (d - disp) * grad).r;
    half b = content.eval(coord + (d + disp) * grad).b;
    return half4(r, gSample.g, b, gSample.a);
}
"""

/**
 * Exact Apple iOS 26 dual-corner 45° additive specular glass rim highlight shader
 * with subtle prismatic spectral dispersion along the curved bevels (delicate cyan-violet-warm
 * crystal shimmer blended into the specular rim, never loud neon).
 */
internal const val LIQUID_GLASS_HIGHLIGHT_AGSL = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float4 highlightColor;
uniform float angle;
uniform float falloff;
uniform float ambientAlpha;
uniform float pressBoost;
uniform float prismStrength;

float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        float2 clamped = max(cornerCoord, float2(0.0));
        float len = length(clamped);
        float2 dir = (len > 0.0001) ? (clamped / len) : float2(1.0, 0.0);
        return sign(coord) * dir;
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float spec = pow(abs(d), falloff);
    float intensity = clamp(ambientAlpha + spec * (1.0 - ambientAlpha) + pressBoost, 0.0, 1.0);
    float a = clamp(highlightColor.a * intensity, 0.0, 1.0);

    // Optical prism spectrum around the bevel perimeter (subtle at rest, vivid rainbow when selected)
    float phase = atan(grad.y, grad.x) * 2.0 + 0.55;
    float3 prism = float3(
        0.5 + 0.5 * cos(phase + 0.0),
        0.5 + 0.5 * cos(phase + 2.094),
        0.5 + 0.5 * cos(phase + 4.188)
    );
    float pStr = clamp(prismStrength, 0.0, 1.0);
    float prismMix = clamp(pStr * (0.55 + 0.45 * spec), 0.0, 0.96);
    float3 vividPrism = mix(float3(1.0), prism, 0.65 + 0.35 * pStr);
    float3 rimRgb = mix(highlightColor.rgb, vividPrism, prismMix);
    return half4(half3(rimRgb * a), half(a));
}
"""

private fun buildVibrantColorMatrix(
    saturation: Float = 1.50f,
    contrast: Float = 1.03f,
    brightness: Float = 0.015f
): FloatArray {
    val invSat = 1f - saturation
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat
    val t = (0.5f - contrast * 0.5f + brightness) * 255f
    val cr = contrast * r
    val cg = contrast * g
    val cb = contrast * b
    val cs = contrast * saturation
    return floatArrayOf(
        cr + cs, cg, cb, 0f, t,
        cr, cg + cs, cb, 0f, t,
        cr, cg, cb + cs, 0f, t,
        0f, 0f, 0f, 1f, 0f
    )
}

private val IOS26_VIBRANCY_COLOR_FILTER by lazy {
    ColorMatrixColorFilter(buildVibrantColorMatrix())
}

private fun DrawScope.extractCornerRadii(shape: Shape, fallbackRadiusPx: Float): FloatArray {
    val maxR = minOf(size.width, size.height) * 0.5f
    val cShape = shape as? CornerBasedShape
        ?: return floatArrayOf(
            fallbackRadiusPx.coerceAtMost(maxR),
            fallbackRadiusPx.coerceAtMost(maxR),
            fallbackRadiusPx.coerceAtMost(maxR),
            fallbackRadiusPx.coerceAtMost(maxR)
        )
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val tl = (if (isLtr) cShape.topStart else cShape.topEnd).toPx(size, this).coerceIn(0f, maxR)
    val tr = (if (isLtr) cShape.topEnd else cShape.topStart).toPx(size, this).coerceIn(0f, maxR)
    val br = (if (isLtr) cShape.bottomEnd else cShape.bottomStart).toPx(size, this).coerceIn(0f, maxR)
    val bl = (if (isLtr) cShape.bottomStart else cShape.bottomEnd).toPx(size, this).coerceIn(0f, maxR)
    return floatArrayOf(tl, tr, br, bl)
}

/**
 * Per-component GPU cache holder:
 * - Caches the component's own `BitmapShader` (zero cross-button `localMatrix` race conditions!).
 * - Caches the compiled `AndroidRenderEffect` chain (rebuilt ONLY when size or optical params change —
 *   zero per-frame `RenderEffect` allocations during 30fps live camera!).
 */
private class LiquidGlassGpuHolder {
    var cachedBmpA: Bitmap? = null
    var cachedGenA: Int = -1
    var localShaderA: BitmapShader? = null
    var cachedBmpB: Bitmap? = null
    var cachedGenB: Int = -1
    var localShaderB: BitmapShader? = null
    var nextSlotA: Boolean = true
    val localMatrix: Matrix = Matrix()
    val localPaint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)

    var lastW: Float = -1f
    var lastH: Float = -1f
    var lastPad: Int = -1
    var lastBlurPx: Float = -1f
    var lastRefractH: Float = -1f
    var lastRefractAmt: Float = -1f
    var lastDepth: Float = -1f
    var lastDispMult: Float = -1f
    var lastPreviewEffectVer: Int = -1
    var lastR0: Float = -1f
    var lastR1: Float = -1f
    var lastR2: Float = -1f
    var lastR3: Float = -1f
    var cachedComposeEffect: ComposeRenderEffect? = null

    fun obtainLocalBitmapShader(bmp: Bitmap): BitmapShader {
        val gen = bmp.generationId
        localShaderA?.let { sA ->
            if (cachedBmpA === bmp && cachedGenA == gen) return sA
        }
        localShaderB?.let { sB ->
            if (cachedBmpB === bmp && cachedGenB == gen) return sB
        }
        val created = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
        }
        val useSlotA = when {
            cachedBmpA == null || cachedBmpA === bmp -> true
            cachedBmpB == null || cachedBmpB === bmp -> false
            else -> nextSlotA.also { nextSlotA = !nextSlotA }
        }
        if (useSlotA) {
            cachedBmpA = bmp
            cachedGenA = gen
            localShaderA = created
        } else {
            cachedBmpB = bmp
            cachedGenB = gen
            localShaderB = created
        }
        return created
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun obtainLensRenderEffect(
        refractionShader: RuntimeShader?,
        width: Float,
        height: Float,
        padPx: Int,
        blurPx: Float,
        refractHeightPx: Float,
        refractAmountPx: Float,
        depthEffect: Float,
        radii: FloatArray,
        dispersionMultiplier: Float = 1f,
        previewRenderEffect: AndroidRenderEffect? = null,
        previewEffectVersion: Int = 0
    ): ComposeRenderEffect? {
        val same = cachedComposeEffect != null &&
            abs(lastW - width) < 0.5f &&
            abs(lastH - height) < 0.5f &&
            lastPad == padPx &&
            abs(lastBlurPx - blurPx) < 0.25f &&
            abs(lastRefractH - refractHeightPx) < 0.25f &&
            abs(lastRefractAmt - refractAmountPx) < 0.25f &&
            abs(lastDepth - depthEffect) < 0.01f &&
            abs(lastDispMult - dispersionMultiplier) < 0.02f &&
            lastPreviewEffectVer == previewEffectVersion &&
            abs(lastR0 - radii[0]) < 0.25f &&
            abs(lastR1 - radii[1]) < 0.25f &&
            abs(lastR2 - radii[2]) < 0.25f &&
            abs(lastR3 - radii[3]) < 0.25f

        if (same) return cachedComposeEffect

        val built = buildHardwareLiquidGlassEffect(
            refractionShader = refractionShader,
            width = width,
            height = height,
            padPx = padPx,
            blurPx = blurPx,
            refractHeightPx = refractHeightPx,
            refractAmountPx = refractAmountPx,
            depthEffect = depthEffect,
            radii = radii,
            dispersionMultiplier = dispersionMultiplier,
            previewRenderEffect = previewRenderEffect
        )
        lastW = width
        lastH = height
        lastPad = padPx
        lastBlurPx = blurPx
        lastRefractH = refractHeightPx
        lastRefractAmt = refractAmountPx
        lastDepth = depthEffect
        lastDispMult = dispersionMultiplier
        lastPreviewEffectVer = previewEffectVersion
        lastR0 = radii[0]
        lastR1 = radii[1]
        lastR2 = radii[2]
        lastR3 = radii[3]
        cachedComposeEffect = built
        return built
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildHardwareLiquidGlassEffect(
    refractionShader: RuntimeShader?,
    width: Float,
    height: Float,
    padPx: Int,
    blurPx: Float,
    refractHeightPx: Float,
    refractAmountPx: Float,
    depthEffect: Float,
    radii: FloatArray,
    dispersionMultiplier: Float = 1f,
    previewRenderEffect: AndroidRenderEffect? = null
): ComposeRenderEffect? {
    return try {
        // 1) Live camera grading effect (Color Swap, 12-band HSL, LUT, LookGrade) -> Apple Vibrancy lift
        var chain: AndroidRenderEffect = AndroidRenderEffect.createColorFilterEffect(IOS26_VIBRANCY_COLOR_FILTER)
        if (previewRenderEffect != null) {
            chain = AndroidRenderEffect.createChainEffect(chain, previewRenderEffect)
        }

        // 2) Crystal-clear hardware Gaussian blur (2–4dp max, zero sparse-tap banding!)
        if (blurPx > 0.25f) {
            chain = AndroidRenderEffect.createBlurEffect(blurPx, blurPx, chain, Shader.TileMode.CLAMP)
        }

        // 3) Authentic iOS 26 convex water-droplet rim refraction with optical RGB prism dispersion
        if (refractionShader != null && refractHeightPx > 1f && refractAmountPx > 0.5f) {
            refractionShader.setFloatUniform("size", width, height)
            refractionShader.setFloatUniform("offset", -padPx.toFloat(), -padPx.toFloat())
            refractionShader.setFloatUniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
            refractionShader.setFloatUniform("refractionHeight", refractHeightPx)
            // Negative refractionAmount bends rim rays inward like a real convex water droplet!
            refractionShader.setFloatUniform("refractionAmount", -refractAmountPx)
            // Optical prism chromatic dispersion along curved glass bevels (boosted when selected)
            val dispersionPx = (refractAmountPx * 0.16f * dispersionMultiplier).coerceIn(2.0f, 10.5f)
            refractionShader.setFloatUniform("dispersionAmount", dispersionPx)
            refractionShader.setFloatUniform("depthEffect", depthEffect)
            val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(refractionShader, "content")
            chain = AndroidRenderEffect.createChainEffect(lensEffect, chain)
        }
        chain.asComposeRenderEffect()
    } catch (_: Throwable) {
        null
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawIos26SpecularRim(
    highlightShader: RuntimeShader?,
    highlightBrush: ShaderBrush?,
    shape: Shape,
    radii: FloatArray,
    visibility: Float,
    selected: Boolean,
    pressProgress: Float,
    strokeWidthDp: Dp = 1.65.dp
) {
    val outline = shape.createOutline(size, layoutDirection, this)
    // Whisper-subtle dark outer-edge definition line (separates clear water droplet over bright scenes)
    drawOutline(
        outline = outline,
        color = Color.Black.copy(alpha = 0.22f * visibility),
        style = Stroke(width = 1.0.dp.toPx())
    )
    if (highlightShader != null && highlightBrush != null) {
        highlightShader.setFloatUniform("size", size.width, size.height)
        highlightShader.setFloatUniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
        highlightShader.setFloatUniform(
            "highlightColor",
            1f,
            1f,
            1f,
            (if (selected) 0.96f else 0.64f) * visibility
        )
        highlightShader.setFloatUniform("angle", (45.0 * PI / 180.0).toFloat())
        highlightShader.setFloatUniform("falloff", if (selected) 1.05f else 1.35f)
        highlightShader.setFloatUniform("ambientAlpha", if (selected) 0.68f else 0.16f)
        highlightShader.setFloatUniform("pressBoost", 0.28f * pressProgress)
        highlightShader.setFloatUniform("prismStrength", if (selected) 0.92f else 0.34f)
        val effStroke = if (selected) maxOf(strokeWidthDp, 2.4.dp) else strokeWidthDp
        drawOutline(
            outline = outline,
            brush = highlightBrush,
            style = Stroke(width = effStroke.toPx()),
            blendMode = BlendMode.Plus
        )
    } else {
        drawFallbackSpecularRim(outline, visibility, selected, pressProgress)
    }
}

private fun DrawScope.drawFallbackSpecularRim(
    outline: androidx.compose.ui.graphics.Outline,
    visibility: Float,
    selected: Boolean,
    pressProgress: Float
) {
    val brush = if (selected) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFF4DF0FF).copy(alpha = 0.92f * visibility),
                0.28f to Color(0xFF9C7CFF).copy(alpha = 0.88f * visibility),
                0.55f to Color(0xFFFF5FD2).copy(alpha = 0.90f * visibility),
                0.80f to Color(0xFFFFD15C).copy(alpha = 0.90f * visibility),
                1.00f to Color(0xFF4DF0FF).copy(alpha = 0.92f * visibility)
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    } else {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFFD8F7FF).copy(alpha = (0.58f + 0.18f * pressProgress) * visibility),
                0.45f to Color.White.copy(alpha = 0.14f * visibility),
                0.55f to Color.White.copy(alpha = 0.14f * visibility),
                1.00f to Color(0xFFFFE0F4).copy(alpha = (0.48f + 0.16f * pressProgress) * visibility)
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    }
    drawOutline(
        outline = outline,
        brush = brush,
        style = Stroke(width = (if (selected) 2.2.dp else 1.4.dp).toPx()),
        blendMode = BlendMode.Plus
    )
}

private fun buildLegacyBackdropSlice(
    bmp: Bitmap,
    backdropOrigin: Offset,
    backdropSize: Size,
    selfOrigin: Offset,
    selfSize: Size
): Pair<IntOffset, IntSize>? {
    if (bmp.isRecycled || backdropSize.width <= 1f || backdropSize.height <= 1f) return null
    val sx = bmp.width.toFloat() / backdropSize.width
    val sy = bmp.height.toFloat() / backdropSize.height
    val left = ((selfOrigin.x - backdropOrigin.x) * sx).roundToInt().coerceIn(0, (bmp.width - 2).coerceAtLeast(0))
    val top = ((selfOrigin.y - backdropOrigin.y) * sy).roundToInt().coerceIn(0, (bmp.height - 2).coerceAtLeast(0))
    val right = ((selfOrigin.x + selfSize.width - backdropOrigin.x) * sx).roundToInt().coerceIn(left + 1, bmp.width)
    val bottom = ((selfOrigin.y + selfSize.height - backdropOrigin.y) * sy).roundToInt().coerceIn(top + 1, bmp.height)
    return IntOffset(left, top) to IntSize((right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))
}

/**
 * Applies authentic Apple iOS 26 Clear Liquid Glass panel material:
 * - Android 13+: Hardware `GraphicsLayer` + `RenderEffect` chain (`Vibrancy 1.5x` → crisp `3.5dp`
 *   hardware Gaussian → convex water-droplet `RoundedRectRefractionShaderString` bevel refraction)
 *   + minimal crystal tint + wet meniscus gloss + dual-corner 45° additive specular rim.
 * - Controls sitting strictly on pure black chrome bars (`!overlapsRect`) render clean Apple dark
 *   Liquid Glass without leaking any camera edge pixels.
 * - Dissolves smoothly to `0f` (100% transparent) while dragging any slider via [visibility].
 */
internal fun Modifier.liquidGlassPanel(
    cornerRadius: Dp = 24.dp,
    tintColor: Color = Color(0xFF0A0C10),
    tintAlpha: Float = 0.18f,
    visibility: Float = 1f,
    elevated: Boolean = true,
    blurRadius: Dp = 3.5.dp,
    refractStrength: Dp = 30.dp,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val clampedVis = visibility.coerceIn(0f, 1f)
    val liveBackdrop = LocalLiveGlassBackdrop.current
    val backdropGate = LocalGlassBackdropGate.current
    var selfRootOrigin by remember { mutableStateOf(Offset.Zero) }

    val backdropLayer = rememberGraphicsLayer()
    val gpuHolder = remember { LiquidGlassGpuHolder() }

    val hasBackdropSource = liveBackdrop != null
    val refractionShader = remember(hasBackdropSource) {
        if (hasBackdropSource && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val highlightShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_HIGHLIGHT_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val highlightBrush = remember(highlightShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && highlightShader != null) {
            ShaderBrush(highlightShader)
        } else {
            null
        }
    }

    val shadowMod = if (elevated && clampedVis > 0.30f) {
        Modifier.shadow(
            elevation = (10f * clampedVis).dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.30f * clampedVis),
            spotColor = Color.Black.copy(alpha = 0.42f * clampedVis),
            clip = false
        )
    } else {
        Modifier
    }

    this
        .then(shadowMod)
        .clip(shape)
        .onGloballyPositioned { coords: LayoutCoordinates ->
            if (coords.isAttached) {
                selfRootOrigin = coords.positionInRoot()
            }
        }
        .drawBehind {
            val tick = liveBackdrop?.frameVersion ?: 0
            if (tick < 0 || clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@drawBehind

            val minDim = minOf(size.width, size.height)
            val fallbackR = cornerRadius.toPx().coerceAtMost(minDim * 0.5f)
            val radii = extractCornerRadii(shape, fallbackR)
            val outline = shape.createOutline(size, layoutDirection, this)
            val bmp = liveBackdrop?.bitmap

            val resolvedRect = if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0 &&
                (backdropGate == null || backdropGate.allows(liveBackdrop))
            ) {
                liveBackdrop.resolveBackdropRect(selfRootOrigin, size, minCoverage = 0.50f)
            } else {
                null
            }

            if (bmp != null && resolvedRect != null) {
                val (bgOrigin, bgSize, isAmbient) = resolvedRect
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // Authentic iOS 26 Clear Glass: crisp blur over sharp viewfinder, softer ambient blur over ambient bleed
                    val effBlurPx = if (isAmbient) {
                        maxOf(blurRadius.toPx(), 10.dp.toPx()).coerceAtMost(14.dp.toPx())
                    } else {
                        blurRadius.toPx().coerceIn(0f, 6.dp.toPx())
                    }
                    val padPx = ceil(effBlurPx * 2f).toInt().coerceIn(2, 28)
                    val recW = (ceil(size.width).toInt() + padPx * 2).coerceAtLeast(1)
                    val recH = (ceil(size.height).toInt() + padPx * 2).coerceAtLeast(1)

                    // Strong convex water-droplet bevel refraction along perimeter, crystal-clear center
                    val refractHeightPx = minOf(20.dp.toPx(), minDim * 0.40f)
                    val refractAmountPx = minOf(refractStrength.toPx().coerceAtLeast(18.dp.toPx()), minDim * 0.58f)

                    val bmpLeft = bgOrigin.x - selfRootOrigin.x + padPx.toFloat()
                    val bmpTop = bgOrigin.y - selfRootOrigin.y + padPx.toFloat()
                    val bmpRight = bmpLeft + bgSize.width
                    val bmpBottom = bmpTop + bgSize.height

                    val bmpShader = gpuHolder.obtainLocalBitmapShader(bmp)
                    val m = gpuHolder.localMatrix
                    m.reset()
                    m.setScale(
                        bgSize.width / bmp.width.toFloat(),
                        bgSize.height / bmp.height.toFloat()
                    )
                    m.postTranslate(bmpLeft, bmpTop)
                    bmpShader.setLocalMatrix(m)
                    gpuHolder.localPaint.shader = bmpShader

                    backdropLayer.alpha = clampedVis
                    backdropLayer.renderEffect = gpuHolder.obtainLensRenderEffect(
                        refractionShader = refractionShader,
                        width = size.width,
                        height = size.height,
                        padPx = padPx,
                        blurPx = effBlurPx,
                        refractHeightPx = refractHeightPx,
                        refractAmountPx = refractAmountPx,
                        depthEffect = 0.85f,
                        radii = radii,
                        previewRenderEffect = liveBackdrop.previewRenderEffect,
                        previewEffectVersion = liveBackdrop.previewEffectVersion
                    )
                    backdropLayer.record(size = IntSize(recW, recH)) {
                        val nativeCanvas = drawContext.canvas.nativeCanvas
                        nativeCanvas.drawColor(android.graphics.Color.BLACK)
                        val drawL = bmpLeft.coerceIn(0f, recW.toFloat())
                        val drawT = bmpTop.coerceIn(0f, recH.toFloat())
                        val drawR = bmpRight.coerceIn(0f, recW.toFloat())
                        val drawB = bmpBottom.coerceIn(0f, recH.toFloat())
                        if (drawR > drawL && drawB > drawT) {
                            nativeCanvas.drawRect(drawL, drawT, drawR, drawB, gpuHolder.localPaint)
                        }
                    }
                    translate(-padPx.toFloat(), -padPx.toFloat()) {
                        drawLayer(backdropLayer)
                    }

                    // Crystal-clear dark optical tint (slightly richer over ambient bleed to match scrim harmony)
                    val crystalTintAlpha = if (isAmbient) {
                        (tintAlpha + 0.14f).coerceIn(0.22f, 0.38f)
                    } else {
                        tintAlpha.coerceIn(0.08f, 0.24f)
                    }
                    drawRect(color = tintColor.copy(alpha = crystalTintAlpha * clampedVis))
                    // Subtle glossy water-droplet meniscus sheen (bright top lip, gentle bottom depth)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.White.copy(alpha = 0.09f * clampedVis),
                            0.28f to Color.White.copy(alpha = 0.02f * clampedVis),
                            0.72f to Color.Transparent,
                            1.00f to Color.Black.copy(alpha = 0.08f * clampedVis)
                        )
                    )
                    drawIos26SpecularRim(
                        highlightShader = highlightShader,
                        highlightBrush = highlightBrush,
                        shape = shape,
                        radii = radii,
                        visibility = clampedVis,
                        selected = false,
                        pressProgress = 0f,
                        strokeWidthDp = 1.65.dp
                    )
                } else {
                    val slice = buildLegacyBackdropSlice(
                        bmp = bmp,
                        backdropOrigin = bgOrigin,
                        backdropSize = bgSize,
                        selfOrigin = selfRootOrigin,
                        selfSize = size
                    )
                    if (slice != null) {
                        drawImage(
                            image = bmp.asImageBitmap(),
                            srcOffset = slice.first,
                            srcSize = slice.second,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                            alpha = clampedVis
                        )
                    }
                    drawRect(color = tintColor.copy(alpha = (if (isAmbient) 0.34f else tintAlpha.coerceIn(0.16f, 0.30f)) * clampedVis))
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.10f * clampedVis),
                            0.4f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.08f * clampedVis)
                        )
                    )
                    drawFallbackSpecularRim(outline, clampedVis, selected = false, pressProgress = 0f)
                }
            } else {
                // Sleek Apple iOS 26 Dark Liquid Glass for chrome bars & floating modals
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to LiquidGlassTokens.GlassSurfaceTop.copy(alpha = 0.88f * clampedVis),
                        0.48f to LiquidGlassTokens.GlassSurfaceMid.copy(alpha = 0.86f * clampedVis),
                        1.0f to LiquidGlassTokens.GlassSurfaceBottom.copy(alpha = 0.90f * clampedVis)
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f * clampedVis),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.16f, size.height * 0.10f),
                        radius = maxOf(size.width, size.height) * 0.72f
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.09f * clampedVis),
                        0.32f to Color.Transparent
                    )
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    drawIos26SpecularRim(
                        highlightShader = highlightShader,
                        highlightBrush = highlightBrush,
                        shape = shape,
                        radii = radii,
                        visibility = clampedVis,
                        selected = false,
                        pressProgress = 0f,
                        strokeWidthDp = 1.55.dp
                    )
                } else {
                    drawFallbackSpecularRim(outline, clampedVis, selected = false, pressProgress = 0f)
                }
            }
        }
}

/**
 * Recessed obsidian glass well for numeric badges, text fields, segmented switch tracks,
 * progress grooves, and curve canvases.
 */
internal fun Modifier.liquidGlassWell(
    cornerRadius: Dp = 14.dp,
    visibility: Float = 1f,
    focused: Boolean = false,
    accentColor: Color = LiquidGlassTokens.AccentCrystal,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier {
    val clampedVis = visibility.coerceIn(0f, 1f)
    return this
        .clip(shape)
        .drawBehind {
            if (clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@drawBehind
            val outline = shape.createOutline(size, layoutDirection, this)
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to LiquidGlassTokens.GlassWellTop.copy(alpha = 0.90f * clampedVis),
                    1.0f to LiquidGlassTokens.GlassWellBottom.copy(alpha = 0.86f * clampedVis)
                )
            )
            // Subtle bottom-edge internal specular catch
            drawRect(
                brush = Brush.verticalGradient(
                    0.65f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = 0.05f * clampedVis)
                )
            )
            val strokeBrush = if (focused) {
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.72f * clampedVis),
                        Color.White.copy(alpha = 0.36f * clampedVis),
                        accentColor.copy(alpha = 0.56f * clampedVis)
                    )
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = 0.14f * clampedVis),
                    0.5f to Color.White.copy(alpha = 0.08f * clampedVis),
                    1.0f to Color.White.copy(alpha = 0.18f * clampedVis)
                )
            }
            drawOutline(
                outline = outline,
                brush = strokeBrush,
                style = Stroke(width = (if (focused) 1.35.dp else 1.dp).toPx())
            )
        }
}

/**
 * Authentic Apple iOS 26 Clear Liquid Glass button/droplet modifier:
 * - Android 13+: Hardware `GraphicsLayer` + `RenderEffect` chain (`Vibrancy 1.5x` → ultra-clear `2.0dp`
 *   hardware Gaussian → strong water-droplet `RoundedRectRefractionShaderString` with `depthEffect = 1.0`)
 *   so background lines visibly bend cleanly around the droplet rim while the center stays crystal clear!
 * - Dual-corner 45° additive specular highlight (`BlendMode.Plus`) + subtle dark edge definition.
 * - Authentic iOS 26 gel-swell (`1.055x` damped spring) + pointer-following radial white glow.
 */
internal fun Modifier.liquidGlassButton(
    cornerRadius: Dp = 50.dp,
    selected: Boolean = false,
    accentColor: Color = LiquidGlassTokens.AccentCrystal,
    tintColor: Color = Color(0xFF0A0C10),
    tintAlpha: Float = if (selected) 0.65f else 0.14f,
    visibility: Float = 1f,
    interactionSource: InteractionSource? = null,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val clampedVis = visibility.coerceIn(0f, 1f)
    val liveBackdrop = LocalLiveGlassBackdrop.current
    val backdropGate = LocalGlassBackdropGate.current
    var selfRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var lastPressPos by remember { mutableStateOf(Offset.Unspecified) }

    val backdropLayer = rememberGraphicsLayer()
    val gpuHolder = remember { LiquidGlassGpuHolder() }

    val isPressed = interactionSource?.collectIsPressedAsState()?.value ?: false
    LaunchedEffect(interactionSource) {
        interactionSource?.interactions?.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                lastPressPos = interaction.pressPosition
            }
        }
    }

    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(durationMillis = if (isPressed) 75 else 210, easing = FastOutSlowInEasing),
        label = "liquidGlassPress"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 1.055f else 1f,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "liquidGlassSwell"
    )

    val hasBackdropSource = liveBackdrop != null
    val refractionShader = remember(hasBackdropSource) {
        if (hasBackdropSource && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val highlightShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_HIGHLIGHT_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val highlightBrush = remember(highlightShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && highlightShader != null) {
            ShaderBrush(highlightShader)
        } else {
            null
        }
    }

    val shadowMod = if (clampedVis > 0.35f) {
        Modifier.shadow(
            elevation = (7f * clampedVis).dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.28f * clampedVis),
            spotColor = Color.Black.copy(alpha = 0.38f * clampedVis),
            clip = false
        )
    } else {
        Modifier
    }

    this
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .then(shadowMod)
        .clip(shape)
        .onGloballyPositioned { coords: LayoutCoordinates ->
            if (coords.isAttached) {
                selfRootOrigin = coords.positionInRoot()
            }
        }
        .drawBehind {
            val tick = liveBackdrop?.frameVersion ?: 0
            if (tick < 0 || clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@drawBehind

            val minDim = minOf(size.width, size.height)
            val fallbackR = cornerRadius.toPx().coerceAtMost(minDim * 0.5f)
            val radii = extractCornerRadii(shape, fallbackR)
            val outline = shape.createOutline(size, layoutDirection, this)
            val bmp = liveBackdrop?.bitmap
            val isDestructiveAccent = selected &&
                (accentColor == LiquidGlassTokens.DestructiveRuby || accentColor == LightroomTokens.Destructive)

            val fingerX = if (lastPressPos == Offset.Unspecified) size.width * 0.5f else lastPressPos.x.coerceIn(0f, size.width)
            val fingerY = if (lastPressPos == Offset.Unspecified) size.height * 0.5f else lastPressPos.y.coerceIn(0f, size.height)

            val resolvedRect = if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0 &&
                (backdropGate == null || backdropGate.allows(liveBackdrop))
            ) {
                liveBackdrop.resolveBackdropRect(selfRootOrigin, size, minCoverage = 0.50f)
            } else {
                null
            }

            if (bmp != null && resolvedRect != null) {
                val (bgOrigin, bgSize, isAmbient) = resolvedRect
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // Exact Apple iOS 26 Clear Liquid Button optics: crisp micro blur over viewfinder, softer blur over ambient bleed
                    val effBlurPx = if (isAmbient) {
                        (if (selected) 8.dp else 7.dp).toPx()
                    } else {
                        (if (selected) 2.2.dp else 1.8.dp).toPx()
                    }
                    val padPx = ceil(effBlurPx * 2f).toInt().coerceIn(2, 24)
                    val recW = (ceil(size.width).toInt() + padPx * 2).coerceAtLeast(1)
                    val recH = (ceil(size.height).toInt() + padPx * 2).coerceAtLeast(1)

                    val refractHeightPx = minOf(15.dp.toPx(), minDim * 0.44f)
                    val refractAmountPx = minOf(28.dp.toPx(), minDim * 0.68f)

                    val bmpLeft = bgOrigin.x - selfRootOrigin.x + padPx.toFloat()
                    val bmpTop = bgOrigin.y - selfRootOrigin.y + padPx.toFloat()
                    val bmpRight = bmpLeft + bgSize.width
                    val bmpBottom = bmpTop + bgSize.height

                    val bmpShader = gpuHolder.obtainLocalBitmapShader(bmp)
                    val m = gpuHolder.localMatrix
                    m.reset()
                    m.setScale(
                        bgSize.width / bmp.width.toFloat(),
                        bgSize.height / bmp.height.toFloat()
                    )
                    m.postTranslate(bmpLeft, bmpTop)
                    bmpShader.setLocalMatrix(m)
                    gpuHolder.localPaint.shader = bmpShader

                    backdropLayer.alpha = clampedVis
                    backdropLayer.renderEffect = gpuHolder.obtainLensRenderEffect(
                        refractionShader = refractionShader,
                        width = size.width,
                        height = size.height,
                        padPx = padPx,
                        blurPx = effBlurPx,
                        refractHeightPx = refractHeightPx,
                        refractAmountPx = refractAmountPx,
                        depthEffect = 1.0f,
                        radii = radii,
                        dispersionMultiplier = if (selected) 2.2f else 1.0f,
                        previewRenderEffect = liveBackdrop.previewRenderEffect,
                        previewEffectVersion = liveBackdrop.previewEffectVersion
                    )
                    backdropLayer.record(size = IntSize(recW, recH)) {
                        val nativeCanvas = drawContext.canvas.nativeCanvas
                        nativeCanvas.drawColor(android.graphics.Color.BLACK)
                        val drawL = bmpLeft.coerceIn(0f, recW.toFloat())
                        val drawT = bmpTop.coerceIn(0f, recH.toFloat())
                        val drawR = bmpRight.coerceIn(0f, recW.toFloat())
                        val drawB = bmpBottom.coerceIn(0f, recH.toFloat())
                        if (drawR > drawL && drawB > drawT) {
                            nativeCanvas.drawRect(drawL, drawT, drawR, drawB, gpuHolder.localPaint)
                        }
                    }
                    translate(-padPx.toFloat(), -padPx.toFloat()) {
                        drawLayer(backdropLayer)
                    }

                    if (isDestructiveAccent) {
                        // Translucent ruby crystal glass for active recording / reset states
                        drawRect(color = accentColor.copy(alpha = 0.30f * clampedVis))
                    } else if (selected) {
                        // True luminous crystal Liquid Glass (zero opaque blue paint — highlighted by vivid prism rainbow rim!)
                        drawRect(color = Color.White.copy(alpha = 0.14f * clampedVis), blendMode = BlendMode.Plus)
                        drawRect(color = tintColor.copy(alpha = (if (isAmbient) 0.20f else 0.08f) * clampedVis))
                    } else {
                        // Ultra-clear water-droplet contrast tint
                        val clearAlpha = if (isAmbient) {
                            (tintAlpha + 0.12f).coerceIn(0.20f, 0.34f)
                        } else {
                            tintAlpha.coerceIn(0.06f, 0.16f)
                        }
                        drawRect(color = tintColor.copy(alpha = clearAlpha * clampedVis))
                    }

                    // Glossy water-droplet top meniscus sheen
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.White.copy(alpha = (if (selected) 0.22f else 0.12f) * clampedVis),
                            0.35f to Color.Transparent,
                            1.00f to Color.Black.copy(alpha = 0.08f * clampedVis)
                        )
                    )
                } else {
                    val slice = buildLegacyBackdropSlice(
                        bmp = bmp,
                        backdropOrigin = bgOrigin,
                        backdropSize = bgSize,
                        selfOrigin = selfRootOrigin,
                        selfSize = size
                    )
                    if (slice != null) {
                        drawImage(
                            image = bmp.asImageBitmap(),
                            srcOffset = slice.first,
                            srcSize = slice.second,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                            alpha = clampedVis
                        )
                    }
                    if (isDestructiveAccent) {
                        drawRect(color = accentColor.copy(alpha = 0.34f * clampedVis))
                    } else if (selected) {
                        drawRect(color = Color.White.copy(alpha = 0.14f * clampedVis))
                    } else {
                        drawRect(color = tintColor.copy(alpha = 0.20f * clampedVis))
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = (if (selected) 0.20f else 0.14f) * clampedVis),
                            0.45f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.08f * clampedVis)
                        )
                    )
                }
            } else {
                // Clean Apple iOS 26 Dark Liquid Glass button on pure black chrome bars & modals
                if (isDestructiveAccent) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color(0xFF541921).copy(alpha = 0.88f * clampedVis),
                            0.5f to Color(0xFF381016).copy(alpha = 0.86f * clampedVis),
                            1.0f to Color(0xFF240B0F).copy(alpha = 0.90f * clampedVis)
                        )
                    )
                } else if (selected) {
                    // Luminous dark crystal glass + subtle upper caustic glow + prism rainbow rim
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to LiquidGlassTokens.GlassSelectedTop.copy(alpha = 0.90f * clampedVis),
                            0.5f to LiquidGlassTokens.GlassSelectedMid.copy(alpha = 0.86f * clampedVis),
                            1.0f to LiquidGlassTokens.GlassSelectedBottom.copy(alpha = 0.90f * clampedVis)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LiquidGlassTokens.AccentCrystal.copy(alpha = 0.14f * clampedVis),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.25f, size.height * 0.15f),
                            radius = maxOf(size.width, size.height) * 0.85f
                        )
                    )
                } else {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to LiquidGlassTokens.GlassSurfaceTop.copy(alpha = 0.86f * clampedVis),
                            0.5f to LiquidGlassTokens.GlassSurfaceMid.copy(alpha = 0.84f * clampedVis),
                            1.0f to LiquidGlassTokens.GlassSurfaceBottom.copy(alpha = 0.88f * clampedVis)
                        )
                    )
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = (if (selected) 0.22f else 0.11f) * clampedVis),
                        0.38f to Color.Transparent
                    )
                )
            }

            // Soft pointer-following interactive touch bloom
            if (pressProgress > 0.01f) {
                val glowRadius = maxOf(size.width, size.height) * 0.95f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.28f * pressProgress * clampedVis),
                            Color.Transparent
                        ),
                        center = Offset(fingerX, fingerY),
                        radius = glowRadius
                    ),
                    center = Offset(fingerX, fingerY),
                    radius = glowRadius,
                    blendMode = BlendMode.Plus
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                drawIos26SpecularRim(
                    highlightShader = highlightShader,
                    highlightBrush = highlightBrush,
                    shape = shape,
                    radii = radii,
                    visibility = clampedVis,
                    selected = selected,
                    pressProgress = pressProgress,
                    strokeWidthDp = 1.6.dp
                )
            } else {
                drawFallbackSpecularRim(outline, clampedVis, selected = selected, pressProgress = pressProgress)
            }
        }
}

