package com.alisamilaytekin.spectras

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
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * Zero-dependency Apple iOS 26-inspired Liquid Glass optical engine for SpectraS.
 *
 * - Android 13+ (API 33+): Real GPU-accelerated AGSL [RuntimeShader] computing a rounded-rectangle
 *   Signed Distance Field (SDF), Fresnel edge reflection, directional top-left / bottom-right
 *   specular lobes, subtle chromatic dispersion rim, internal caustic gradient, and gel-press
 *   elastic lighting. Also supports true live backdrop refraction + blur over Compose layers via
 *   [LiquidGlassBackdropHost] and [rememberGraphicsLayer].
 * - Android 7–12 (API 24–32): Seamless multi-layer Canvas specular rim + translucent dark-glass
 *   fallback with identical API, zero extra dependencies, and ~0 KB APK bloat.
 * - Full transparency support via [visibility] (0f..1f) so panels become 100% transparent while
 *   actively dragging any slider.
 */

@Stable
internal class LiquidGlassBackdropState(
    val layer: GraphicsLayer
) {
    var rootOffset by mutableStateOf(Offset.Zero)
    var hasRecorded by mutableStateOf(false)
}

internal val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

/**
 * Captures the underlying Compose content (e.g. Photo Studio canvas) into a reusable GPU
 * [GraphicsLayer] so floating Liquid Glass controls can refract and blur real pixels behind them.
 */
@Composable
internal fun LiquidGlassBackdropHost(
    modifier: Modifier = Modifier,
    content: @Composable (backdropModifier: Modifier) -> Unit
) {
    val graphicsLayer = rememberGraphicsLayer()
    val state = remember(graphicsLayer) { LiquidGlassBackdropState(graphicsLayer) }
    val captureModifier = Modifier
        .onGloballyPositioned { coords ->
            state.rootOffset = coords.positionInRoot()
        }
        .drawWithContent {
            if (size.width > 1f && size.height > 1f) {
                graphicsLayer.record {
                    this@drawWithContent.drawContent()
                }
                state.hasRecorded = true
            }
            drawLayer(graphicsLayer)
        }

    CompositionLocalProvider(LocalLiquidGlassBackdrop provides state) {
        content(modifier.then(captureModifier))
    }
}

/**
 * Shared spring/tween motion tokens used across all camera & studio panels for consistent,
 * bounce-free Apple/Lightroom panel transitions.
 */
internal object SpectraMotion {
    const val PanelFadeInMs = 180
    const val PanelFadeOutMs = 125
    const val ScrubFadeOutMs = 115
    const val ScrubFadeInMs = 210

    fun <T> panelSizeSpring() = spring<T>(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> panelSlideSpring() = spring<T>(
        dampingRatio = 0.88f,
        stiffness = 380f
    )

    fun <T> pressScaleSpring() = spring<T>(
        dampingRatio = 0.68f,
        stiffness = 520f
    )

    fun <T> fastEaseTween(durationMs: Int = 175) = tween<T>(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )
}

/**
 * AGSL Surface Liquid Glass Shader (Android 13+ API 33+):
 * Evaluates a crisp rounded-rectangle SDF with:
 * - Translucent darkroom tinted glass body with subtle internal caustic gradient
 * - Curved meniscus edge refraction sheen (Fresnel grazing-angle brightness)
 * - Directional top-left primary specular arc + bottom-right secondary counter-reflection
 * - Micro chromatic dispersion (cool cyan-blue / warm prism edge tint)
 * - Interactive press glow bloom when touched
 * - Smooth [uVisibility] multiplier so dragging any slider fades the glass to 100% transparent (0f)
 */
internal const val LIQUID_GLASS_SURFACE_AGSL = """
uniform float2 uSize;
uniform float uRadius;
uniform float4 uTint;
uniform float uVisibility;
uniform float uPress;
uniform float uElevated;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    if (uVisibility <= 0.002) {
        return half4(0.0);
    }

    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, r);
    // Anti-aliased shape mask
    float shapeMask = clamp(0.5 - d, 0.0, 1.0);
    if (shapeMask <= 0.001) {
        return half4(0.0);
    }

    // Analytical outward normal near the glass rim
    float2 q = abs(p) - (halfSize - float2(r));
    float2 qClamped = max(q, float2(0.0));
    float2 nAbs = (length(qClamped) > 0.001)
        ? normalize(qClamped)
        : ((q.x > q.y) ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float2 normal = nAbs * sign(p + float2(0.0001));

    // Distance inward from edge in pixels
    float edgeDist = max(-d, 0.0);
    float rimWidth = max(min(halfSize.x, halfSize.y) * 0.36, 6.0);
    float bevelBand = exp(-edgeDist / max(rimWidth * 0.38, 2.2));
    float crispRim = exp(-edgeDist / 1.45);
    float innerRim = exp(-abs(edgeDist - 1.5) / 1.6);

    // Normalized position (-1..1) for directional specular lighting
    float2 uvNorm = p / halfSize;

    // Top-left primary light source & bottom-right subtle bounce
    float2 lightDir = normalize(float2(-0.55, -0.84));
    float topLeftSpec = pow(clamp(dot(normal, lightDir) * 0.5 + 0.5, 0.0, 1.0), 3.0);
    float bottomRightSpec = pow(clamp(dot(normal, -lightDir) * 0.5 + 0.5, 0.0, 1.0), 4.0);

    // Subtle top glossy reflection sweep across upper glass curvature
    float topGloss = smoothstep(0.35, -1.0, uvNorm.y) * (0.085 + 0.045 * uElevated);
    // Subtle lower depth shadow for 3D meniscus volume
    float bottomDepth = smoothstep(-0.1, 1.0, uvNorm.y) * 0.07;

    // Micro chromatic dispersion along curved rim (cool cyan top-left, violet-warm bottom-right)
    float3 dispCool = float3(0.58, 0.84, 1.00) * topLeftSpec * innerRim * (0.20 + 0.10 * uElevated);
    float3 dispWarm = float3(0.95, 0.80, 1.00) * bottomRightSpec * innerRim * (0.11 + 0.06 * uElevated);

    // Crisp Fresnel specular edge highlight
    float rimIntensity = crispRim * (0.18 + 0.42 * topLeftSpec + 0.16 * bottomRightSpec + 0.24 * uPress);
    float3 rimColor = float3(1.0) * rimIntensity;

    // Soft beveled Fresnel glow right inside the border
    float3 bevelGlow = float3(0.88, 0.94, 1.0) * bevelBand * (0.055 + 0.06 * topLeftSpec + 0.08 * uPress);

    // Base translucent tinted glass color
    float3 baseRgb = uTint.rgb + float3(topGloss) - float3(bottomDepth) + float3(0.08 * uPress);
    float3 finalRgb = clamp(baseRgb + bevelGlow + dispCool + dispWarm + rimColor, 0.0, 1.0);

    float finalAlpha = clamp(
        (uTint.a + rimIntensity * 0.65 + bevelBand * 0.12 + 0.08 * uPress) * shapeMask * uVisibility,
        0.0,
        1.0
    );

    // Premultiplied alpha output expected by AGSL
    return half4(half3(finalRgb * finalAlpha), half(finalAlpha));
}
"""

/**
 * AGSL Live Backdrop Lens Refraction Shader (Android 13+ API 33+):
 * Applied via [AndroidRenderEffect.createRuntimeShaderEffect] on a captured backdrop layer
 * behind floating Liquid Glass surfaces to bend background pixels along the rounded-rect SDF rim
 * with edge chromatic dispersion.
 */
internal const val LIQUID_GLASS_BACKDROP_REFRACT_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uRadius;
uniform float uRefractStrength;
uniform float uDispersion;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, r);
    float edgeDist = max(-d, 0.0);
    float rimZone = max(min(halfSize.x, halfSize.y) * 0.34, 8.0);
    float lensFactor = exp(-edgeDist / max(rimZone * 0.45, 3.0));

    float2 q = abs(p) - (halfSize - float2(r));
    float2 qClamped = max(q, float2(0.0));
    float2 nAbs = (length(qClamped) > 0.001)
        ? normalize(qClamped)
        : ((q.x > q.y) ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float2 normal = nAbs * sign(p + float2(0.0001));

    // Inward refraction displacement along curved glass meniscus
    float2 refractOffset = -normal * (lensFactor * uRefractStrength);
    float2 dispOffset = normal * (lensFactor * uDispersion);

    float2 sampleBase = clamp(fragCoord + refractOffset, float2(0.5), uSize - float2(0.5));
    float2 sampleR = clamp(sampleBase + dispOffset, float2(0.5), uSize - float2(0.5));
    float2 sampleB = clamp(sampleBase - dispOffset, float2(0.5), uSize - float2(0.5));

    half4 cG = content.eval(sampleBase);
    half rCh = content.eval(sampleR).r;
    half bCh = content.eval(sampleB).b;

    return half4(rCh, cG.g, bCh, cG.a);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildBackdropGlassRenderEffect(
    shader: RuntimeShader,
    width: Float,
    height: Float,
    radiusPx: Float,
    blurPx: Float,
    refractPx: Float,
    dispersionPx: Float
): AndroidRenderEffect {
    shader.setFloatUniform("uSize", width.coerceAtLeast(2f), height.coerceAtLeast(2f))
    shader.setFloatUniform("uRadius", radiusPx.coerceAtLeast(1f))
    shader.setFloatUniform("uRefractStrength", refractPx)
    shader.setFloatUniform("uDispersion", dispersionPx)
    val refractEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
    return if (blurPx > 0.5f) {
        val blurEffect = AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        AndroidRenderEffect.createChainEffect(refractEffect, blurEffect)
    } else {
        refractEffect
    }
}

/**
 * Applies SpectraS's signature Liquid Glass panel material:
 * - On Android 13+: GPU AGSL SDF specular/Fresnel/dispersion surface + live backdrop blur/refraction
 *   exclusively on the captured background layer (foreground text/icons remain razor-sharp!).
 * - On Android 7–12: Crisp multi-layered specular Fresnel rim + dark frosted glass gradient.
 * - Supports [visibility] in `0f..1f`: when `0f` (e.g. while scrubbing a slider), the entire glass
 *   panel, blur, border, and sheen dissolve to 100% transparent so the image is completely unobstructed.
 */
internal fun Modifier.liquidGlassPanel(
    cornerRadius: Dp = 16.dp,
    tintColor: Color = Color(0xFF12151C),
    tintAlpha: Float = 0.58f,
    visibility: Float = 1f,
    elevated: Boolean = false,
    blurRadius: Dp = 14.dp,
    refractStrength: Dp = 6.dp,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val clampedVis = visibility.coerceIn(0f, 1f)
    val backdrop = LocalLiquidGlassBackdrop.current
    var selfRootPos by remember { mutableStateOf(Offset.Zero) }
    val filteredBackdropLayer = if (backdrop != null) rememberGraphicsLayer() else null

    val surfaceShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_SURFACE_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val surfaceBrush = remember(surfaceShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && surfaceShader != null) {
            androidx.compose.ui.graphics.ShaderBrush(surfaceShader)
        } else {
            null
        }
    }
    val refractShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_BACKDROP_REFRACT_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    val posModifier = if (backdrop != null) {
        Modifier.onGloballyPositioned { coords: LayoutCoordinates ->
            selfRootPos = coords.positionInRoot()
        }
    } else {
        Modifier
    }

    this
        .clip(shape)
        .then(posModifier)
        .drawWithCache {
            val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val corner = CornerRadius(radiusPx, radiusPx)
            val topHighlightBrush = Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (if (elevated) 0.17f else 0.12f) * clampedVis),
                0.38f to Color.White.copy(alpha = 0.02f * clampedVis),
                1.0f to Color.Black.copy(alpha = 0.10f * clampedVis)
            )
            val fresnelBorderBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFFFFFFFF).copy(alpha = (if (elevated) 0.46f else 0.36f) * clampedVis),
                    0.28f to Color(0xFF9CD4FF).copy(alpha = (if (elevated) 0.24f else 0.17f) * clampedVis),
                    0.65f to Color(0xFFFFFFFF).copy(alpha = 0.08f * clampedVis),
                    1.0f to Color(0xFFE0D4FF).copy(alpha = (if (elevated) 0.28f else 0.20f) * clampedVis)
                ),
                start = Offset.Zero,
                end = Offset(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            )

            onDrawBehind {
                if (clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@onDrawBehind

                // 1) Optional live refracted + blurred backdrop layer (Android 12+/13+ when inside LiquidGlassBackdropHost)
                if (backdrop != null && backdrop.hasRecorded && filteredBackdropLayer != null) {
                    val offsetX = backdrop.rootOffset.x - selfRootPos.x
                    val offsetY = backdrop.rootOffset.y - selfRootPos.y
                    filteredBackdropLayer.record {
                        drawContext.canvas.save()
                        drawContext.canvas.translate(offsetX, offsetY)
                        drawLayer(backdrop.layer)
                        drawContext.canvas.restore()
                    }
                    filteredBackdropLayer.clip = true
                    filteredBackdropLayer.alpha = clampedVis
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && refractShader != null) {
                        filteredBackdropLayer.renderEffect = buildBackdropGlassRenderEffect(
                            shader = refractShader,
                            width = size.width,
                            height = size.height,
                            radiusPx = radiusPx,
                            blurPx = blurRadius.toPx() * clampedVis,
                            refractPx = refractStrength.toPx() * clampedVis,
                            dispersionPx = 1.6.dp.toPx() * clampedVis
                        ).asComposeRenderEffect()
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val b = (blurRadius.toPx() * clampedVis).coerceAtLeast(0.5f)
                        filteredBackdropLayer.renderEffect = AndroidRenderEffect.createBlurEffect(
                            b,
                            b,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                    drawLayer(filteredBackdropLayer)
                }

                // 2) Optical Liquid Glass shell (specular rim + Fresnel sheen + chromatic edge)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && surfaceShader != null && surfaceBrush != null) {
                    surfaceShader.setFloatUniform("uSize", size.width, size.height)
                    surfaceShader.setFloatUniform("uRadius", radiusPx)
                    surfaceShader.setFloatUniform(
                        "uTint",
                        tintColor.red,
                        tintColor.green,
                        tintColor.blue,
                        tintAlpha
                    )
                    surfaceShader.setFloatUniform("uVisibility", clampedVis)
                    surfaceShader.setFloatUniform("uPress", 0f)
                    surfaceShader.setFloatUniform("uElevated", if (elevated) 1f else 0f)
                    drawRect(brush = surfaceBrush)
                } else {
                    drawRoundRect(
                        color = tintColor.copy(alpha = tintAlpha * clampedVis),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        brush = topHighlightBrush,
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        brush = fresnelBorderBrush,
                        topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                        size = Size(
                            (size.width - 1.dp.toPx()).coerceAtLeast(1f),
                            (size.height - 1.dp.toPx()).coerceAtLeast(1f)
                        ),
                        cornerRadius = corner,
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
            }
        }
}

/**
 * Interactive Liquid Glass button/pill modifier with gel-press spring elasticity + GPU AGSL
 * specular refraction & rim glow on Android 13+ (and matching Fresnel fallback on Android 7–12).
 */
internal fun Modifier.liquidGlassButton(
    cornerRadius: Dp = 12.dp,
    selected: Boolean = false,
    accentColor: Color = LightroomTokens.AccentBlue,
    tintColor: Color = Color(0xFF1A1D25),
    tintAlpha: Float = if (selected) 0.80f else 0.54f,
    visibility: Float = 1f,
    interactionSource: InteractionSource? = null,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val clampedVis = visibility.coerceIn(0f, 1f)
    val isPressed = interactionSource?.collectIsPressedAsState()?.value ?: false
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(durationMillis = if (isPressed) 85 else 190, easing = FastOutSlowInEasing),
        label = "liquidGlassPress"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.955f else 1f,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "liquidGlassScale"
    )

    val resolvedTint = if (selected) accentColor else tintColor
    val surfaceShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_SURFACE_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val surfaceBrush = remember(surfaceShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && surfaceShader != null) {
            androidx.compose.ui.graphics.ShaderBrush(surfaceShader)
        } else {
            null
        }
    }

    this
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .clip(shape)
        .drawWithCache {
            val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val corner = CornerRadius(radiusPx, radiusPx)
            val glossBrush = Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = (if (selected) 0.24f else 0.16f) * clampedVis),
                0.45f to Color.White.copy(alpha = 0.02f * clampedVis),
                1.0f to Color.Black.copy(alpha = 0.08f * clampedVis)
            )
            val rimBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (if (selected) 0.58f else 0.38f) * clampedVis),
                    0.35f to (if (selected) Color(0xFFB6DEFF) else Color(0xFF9ACFFF)).copy(alpha = 0.22f * clampedVis),
                    0.70f to Color.White.copy(alpha = 0.08f * clampedVis),
                    1.0f to Color(0xFFD8D0FF).copy(alpha = 0.24f * clampedVis)
                ),
                start = Offset.Zero,
                end = Offset(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            )

            onDrawBehind {
                if (clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@onDrawBehind

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && surfaceShader != null && surfaceBrush != null) {
                    surfaceShader.setFloatUniform("uSize", size.width, size.height)
                    surfaceShader.setFloatUniform("uRadius", radiusPx)
                    surfaceShader.setFloatUniform(
                        "uTint",
                        resolvedTint.red,
                        resolvedTint.green,
                        resolvedTint.blue,
                        tintAlpha
                    )
                    surfaceShader.setFloatUniform("uVisibility", clampedVis)
                    surfaceShader.setFloatUniform("uPress", pressProgress)
                    surfaceShader.setFloatUniform("uElevated", if (selected) 1f else 0.45f)
                    drawRect(brush = surfaceBrush)
                } else {
                    drawRoundRect(
                        color = resolvedTint.copy(alpha = (tintAlpha + 0.08f * pressProgress).coerceAtMost(0.95f) * clampedVis),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        brush = glossBrush,
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                        size = Size(
                            (size.width - 1.dp.toPx()).coerceAtLeast(1f),
                            (size.height - 1.dp.toPx()).coerceAtLeast(1f)
                        ),
                        cornerRadius = corner,
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
            }
        }
}

@Composable
internal fun rememberLiquidInteractionSource(): MutableInteractionSource = remember { MutableInteractionSource() }
