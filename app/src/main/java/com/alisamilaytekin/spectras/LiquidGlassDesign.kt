package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Authentic Apple iOS 26 / Kyant0-inspired Liquid Glass optical engine for SpectraS (0 external deps).
 *
 * How it produces true iPhone Liquid Glass instead of flat translucent gray boxes:
 * 1. Real live backdrop sampling ([LiveGlassBackdropState]): captures the live Camera TextureView
 *    frame (~22fps into ping-pong reusable 144×256 bitmaps, 0 GC allocations) or the live Studio
 *    photo bitmap, mapped 1:1 by root screen coordinates with `TileMode.MIRROR`.
 * 2. Real GPU AGSL SDF optics (Android 13+ / API 33+):
 *    - Continuous rounded-box / capsule Signed Distance Field (`sdRoundedBox`) with ±0.5px AA edge.
 *    - Kyant0 / Apple `circleMap(x) = 1 - sqrt(1 - x^2)` curved meniscus lens refraction along
 *      the glass rim that genuinely bends & magnifies objects passing behind the glass edges.
 *    - 13-tap 2-ring golden-angle disk frosted blur (hardware bilinear filtered).
 *    - Prismatic chromatic dispersion (RGB spectral split) concentrated along the curved rim.
 *    - Apple iOS 26 Vibrancy boost (`saturation = 1.58x` + adaptive luminance lift) so colors
 *      glow vividly through the glass instead of turning muddy gray.
 *    - Crisp dual-angle specular rim (`-45°` bright top-left + `+135°` counter-reflection) plus
 *      inner meniscus caustic highlight & subtle ambient depth shadow.
 *    - Interactive gel-swell press physics: buttons swell (`1.055x`, underdamped spring) and emit
 *      a radial pointer-following specular bloom (`InteractiveHighlight`) where the finger touches!
 * 3. Full transparency mode via [visibility] (`0f..1f`): dragging any slider fades the entire
 *    glass refraction, blur, specular rim, and shadow cleanly to `0f`.
 * 4. High-craft Android 7–12 (API 24–32) fallback drawing the real live backdrop slice + vivid
 *    crystalline rim & specular dome highlight with zero crashes and zero Lint errors.
 */

@Stable
internal class LiveGlassBackdropState {
    var bitmap: Bitmap? = null
        private set
    var rootOrigin: Offset = Offset.Zero
        private set
    var rootSize: Size = Size.Zero
        private set

    // Read ONLY inside DrawScope so live camera frames redraw GPU shaders with ZERO recompositions!
    var frameVersion by mutableIntStateOf(0)
        private set

    private var cachedShaderBitmap: Bitmap? = null
    private var cachedGenerationId: Int = -1
    private var cachedBitmapShader: BitmapShader? = null

    fun updateBounds(coords: LayoutCoordinates) {
        if (!coords.isAttached) return
        val pos = coords.positionInRoot()
        val w = coords.size.width.toFloat()
        val h = coords.size.height.toFloat()
        if (w > 1f && h > 1f) {
            if (rootOrigin != pos || rootSize.width != w || rootSize.height != h) {
                rootOrigin = pos
                rootSize = Size(w, h)
                frameVersion++
            }
        }
    }

    fun publishFrame(bmp: Bitmap?) {
        bitmap = bmp
        if (bmp != null && !bmp.isRecycled) {
            val gen = bmp.generationId
            if (bmp !== cachedShaderBitmap || gen != cachedGenerationId) {
                cachedShaderBitmap = bmp
                cachedGenerationId = gen
                cachedBitmapShader = BitmapShader(bmp, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
                    }
                }
            }
        } else {
            cachedShaderBitmap = null
            cachedGenerationId = -1
            cachedBitmapShader = null
        }
        frameVersion++
    }

    fun obtainBitmapShader(): BitmapShader? {
        val bmp = bitmap ?: return null
        if (bmp.isRecycled) return null
        val gen = bmp.generationId
        val existing = cachedBitmapShader
        if (existing != null && cachedShaderBitmap === bmp && cachedGenerationId == gen) {
            return existing
        }
        val created = BitmapShader(bmp, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
        }
        cachedShaderBitmap = bmp
        cachedGenerationId = gen
        cachedBitmapShader = created
        return created
    }
}

internal val LocalLiveGlassBackdrop = compositionLocalOf<LiveGlassBackdropState?> { null }

@Composable
internal fun rememberLiveGlassBackdropState(): LiveGlassBackdropState = remember { LiveGlassBackdropState() }

/**
 * Shared spring/tween motion tokens used across all camera & studio panels for consistent,
 * natural Apple iOS 26 / Lightroom motion.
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

    /** Authentic iOS 26 Liquid Glass elastic gel-swell spring (underdamped droplet bounce). */
    fun <T> pressScaleSpring() = spring<T>(
        dampingRatio = 0.56f,
        stiffness = 440f
    )

    fun <T> fastEaseTween(durationMs: Int = 175) = tween<T>(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )
}

/**
 * True Single-Pass Apple iOS 26 Liquid Glass AGSL RuntimeShader (Android 13+ / API 33+):
 * - Samples the live camera or photo backdrop via [uBackdrop] using exact root-screen coordinates
 * - Applies Kyant0's `circleMap` curved meniscus lens refraction + droplet magnification
 * - Applies 13-tap 2-ring golden-angle frosted disk blur
 * - Applies prismatic RGB chromatic dispersion along the curved rim
 * - Applies Apple Vibrancy (`1.55x` saturation boost + adaptive contrast/luminance lift)
 * - Renders crisp dual-angle specular rim (`-45°` & `+135°`), inner meniscus caustic sheen,
 *   and pointer-following interactive radial glow (`uPress`, `uPressPos`)
 */
internal const val LIQUID_GLASS_IOS26_AGSL = """
uniform shader uBackdrop;
uniform float2 uBackdropTexSize;
uniform float4 uBackdropRect;
uniform float2 uOrigin;
uniform float2 uSize;
uniform float uRadius;
uniform float uHasBackdrop;
uniform float uBlurPx;
uniform float uRefractHeight;
uniform float uRefractAmount;
uniform float uDispersion;
uniform float4 uTint;
uniform float uSelected;
uniform float uVisibility;
uniform float uPress;
uniform float2 uPressPos;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

// Kyant0 / Apple iOS 26 circular meniscus curve: strong optical bend near rim, flat inside
float circleMap(float x) {
    float c = clamp(x, 0.0, 1.0);
    return 1.0 - sqrt(max(1.0 - c * c, 0.0));
}

float3 sampleBlurredBackdrop(float2 texPos, float2 texScale, float blurPx) {
    // 13-tap 2-ring disk blur (center + 4 inner + 8 outer) with hardware bilinear filtering
    float2 rInner = float2(blurPx * 0.48) * texScale;
    float2 rOuter = float2(blurPx) * texScale;

    float3 acc = float3(uBackdrop.eval(texPos).rgb) * 0.16;

    // Inner ring (45° rotated square)
    acc += float3(uBackdrop.eval(texPos + float2( 0.707,  0.707) * rInner).rgb) * 0.09;
    acc += float3(uBackdrop.eval(texPos + float2(-0.707,  0.707) * rInner).rgb) * 0.09;
    acc += float3(uBackdrop.eval(texPos + float2( 0.707, -0.707) * rInner).rgb) * 0.09;
    acc += float3(uBackdrop.eval(texPos + float2(-0.707, -0.707) * rInner).rgb) * 0.09;

    // Outer ring (8 compass directions)
    acc += float3(uBackdrop.eval(texPos + float2( 1.000,  0.000) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2(-1.000,  0.000) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2( 0.000,  1.000) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2( 0.000, -1.000) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2( 0.707,  0.707) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2(-0.707,  0.707) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2( 0.707, -0.707) * rOuter).rgb) * 0.06;
    acc += float3(uBackdrop.eval(texPos + float2(-0.707, -0.707) * rOuter).rgb) * 0.06;

    return acc;
}

float3 applyAppleVibrancy(float3 c) {
    float luma = dot(c, float3(0.2126, 0.7152, 0.0722));
    // Boost chroma vitality (1.58x) so glass glows with underlying world colors instead of dull gray
    float3 vivid = mix(float3(luma), c, 1.58);
    // Gentle S-lift: lift deep shadows slightly so dark scenes remain luminous glass, preserve bright highlights
    float3 lifted = vivid * 1.08 + float3(0.045);
    return clamp(lifted, 0.0, 1.0);
}

half4 main(float2 fragCoord) {
    if (uVisibility <= 0.002) {
        return half4(0.0);
    }

    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float minHalf = min(halfSize.x, halfSize.y);
    float r = clamp(uRadius, 1.0, minHalf);
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, r);
    // Crisp ±0.5px SDF anti-aliased silhouette (Kyant0 fidelity)
    float shapeMask = clamp(0.5 - d, 0.0, 1.0);
    if (shapeMask <= 0.001) {
        return half4(0.0);
    }

    // Analytical outward normal of the rounded-box SDF
    float2 q = abs(p) - (halfSize - float2(r));
    float2 qPos = max(q, float2(0.0));
    float2 nAbs = (length(qPos) > 0.001)
        ? normalize(qPos)
        : ((q.x > q.y) ? float2(1.0, 0.0) : float2(0.0, 1.0));
    float2 sdfNormal = nAbs * sign(p + float2(0.0001));

    // Blend slightly toward radial vector for 3D domed depthEffect
    float2 radialDir = (length(p) > 0.001) ? normalize(p) : float2(0.0, -1.0);
    float2 lensNormal = normalize(mix(sdfNormal, radialDir, 0.28));

    float edgeDist = max(-d, 0.0);
    float effRefractH = clamp(uRefractHeight, 4.0, minHalf * 0.95);
    float edgeRatio = clamp(1.0 - edgeDist / effRefractH, 0.0, 1.0);
    float lensBend = circleMap(edgeRatio);

    // 1) Sample & refract real live backdrop (Camera TextureView or Photo Studio Canvas)
    float3 glassBody;
    if (uHasBackdrop > 0.5 && uBackdropRect.z > 1.0 && uBackdropRect.w > 1.0) {
        // Inward optical refraction pull along meniscus normal + gentle droplet center magnification
        float2 refractShift = -lensNormal * (lensBend * uRefractAmount * (1.0 + 0.35 * uPress));
        float2 dropletZoom = -p * (0.045 + 0.065 * uPress) * (1.0 - edgeRatio * 0.7);
        float2 rootSample = uOrigin + fragCoord + refractShift + dropletZoom;

        float2 texScale = uBackdropTexSize / uBackdropRect.zw;
        float2 baseTexPos = (rootSample - uBackdropRect.xy) * texScale;

        // Sharper at the refracting rim (like real clear glass bevel), softly frosted in the center
        float localBlur = uBlurPx * mix(1.0, 0.35, lensBend);
        float3 baseCol = sampleBlurredBackdrop(baseTexPos, texScale, localBlur);

        // Prismatic RGB chromatic dispersion along the curved outer meniscus
        float dispStrength = pow(edgeRatio, 1.45) * uDispersion * (1.0 + 0.45 * uPress);
        if (dispStrength > 0.15) {
            float2 dispPx = lensNormal * dispStrength * texScale;
            float rCh = float(uBackdrop.eval(baseTexPos + dispPx * 1.15).r);
            float bCh = float(uBackdrop.eval(baseTexPos - dispPx * 1.15).b);
            float3 dispersed = float3(
                mix(baseCol.r, rCh, 0.72),
                baseCol.g,
                mix(baseCol.b, bCh, 0.72)
            );
            baseCol = mix(baseCol, dispersed, clamp(edgeRatio * 1.1, 0.0, 1.0));
        }

        glassBody = applyAppleVibrancy(baseCol);

        // Adaptive readability scrim (brighter scenes get gentle cool tint; never muddy opaque gray)
        float bgLuma = dot(glassBody, float3(0.299, 0.587, 0.114));
        if (uSelected > 0.5) {
            // Apple Tinted Liquid Glass: luminous translucent jewel tint preserving backdrop texture
            float3 jewel = mix(glassBody * (0.45 + 0.65 * uTint.rgb), uTint.rgb, clamp(uTint.a, 0.35, 0.74));
            glassBody = jewel + uTint.rgb * (0.14 * lensBend);
        } else {
            // Clear iOS 26 Dark-Room Liquid Glass: crystalline translucency + crisp contrast floor
            float adaptiveScrim = mix(0.20, 0.34, smoothstep(0.45, 0.90, bgLuma));
            float scrimAlpha = clamp(uTint.a * 0.48 + adaptiveScrim, 0.14, 0.44);
            glassBody = mix(glassBody, uTint.rgb, scrimAlpha);
        }
    } else {
        // Fallback luminous crystalline gradient when rendered outside any live backdrop
        float2 uvNormFallback = p / halfSize;
        float domeGrad = smoothstep(1.0, -1.0, uvNormFallback.y);
        float3 crystalBase = mix(uTint.rgb * 0.85, uTint.rgb + float3(0.14, 0.17, 0.22), domeGrad);
        glassBody = (uSelected > 0.5)
            ? mix(crystalBase, uTint.rgb, 0.72)
            : crystalBase;
    }

    // 2) Authentic Apple iOS 26 Directional Specular Rim & Inner Meniscus Caustics
    float2 uvNorm = p / halfSize;
    float2 lightDir = normalize(float2(-0.62, -0.78)); // classic -45° iOS upper-left light
    float topLeftDot = clamp(dot(sdfNormal, lightDir), 0.0, 1.0);
    float botRightDot = clamp(dot(sdfNormal, -lightDir), 0.0, 1.0);

    // Sharp 1.35px outer glass edge highlight (signature bright iPhone Liquid Glass contour!)
    float crispRim = exp(-edgeDist / 1.35);
    // Secondary softer inner glass thickness bevel (3.5..7px)
    float innerBevel = exp(-abs(edgeDist - 2.4) / 2.6);
    float outerBand = exp(-edgeDist / max(effRefractH * 0.42, 3.0));

    float topLeftSpec = pow(topLeftDot, 1.75);
    float botRightSpec = pow(botRightDot, 2.2);

    // Upper dome curved glass reflection sweep
    float upperSweep = smoothstep(0.15, -1.0, uvNorm.y) * (0.13 + 0.07 * uSelected);
    // Subtle lower inner bounce shadow for 3D convex volume
    float innerShadow = smoothstep(0.25, 1.0, uvNorm.y) * exp(-edgeDist / 8.0) * 0.10;

    // Bright crystalline specular rim (strong white-silver top-left + secondary bottom-right + ambient 360° rim)
    float rimLight = crispRim * (0.24 + 0.72 * topLeftSpec + 0.44 * botRightSpec + 0.28 * uPress);
    float3 rimColor = float3(1.0, 1.0, 1.0) * rimLight;

    // Subtle prismatic iridescence inside the bevel edge (cool ice-cyan & subtle lavender counter-glint)
    float3 prismCool = float3(0.68, 0.90, 1.00) * innerBevel * (0.18 + 0.26 * topLeftSpec);
    float3 prismWarm = float3(0.95, 0.84, 1.00) * innerBevel * (0.10 + 0.18 * botRightSpec);

    // Internal meniscus glow right inside the curved border
    float3 meniscusGlow = float3(0.94, 0.97, 1.0) * outerBand * (0.06 + 0.10 * topLeftSpec + 0.05 * botRightSpec);

    // 3) Kyant0 InteractiveHighlight: pointer-following radial white glow when touched
    float touchGlow = 0.0;
    if (uPress > 0.005) {
        float touchRadius = max(min(uSize.x, uSize.y) * 1.45, 24.0);
        float distToFinger = length(fragCoord - uPressPos);
        float radial = clamp(1.0 - distToFinger / touchRadius, 0.0, 1.0);
        touchGlow = uPress * (0.10 + 0.28 * radial * radial);
    }

    float3 finalRgb = clamp(
        glassBody + float3(upperSweep) - float3(innerShadow) + meniscusGlow + prismCool + prismWarm + rimColor + float3(touchGlow),
        0.0,
        1.0
    );

    // When real backdrop is active, surface is fully composited (alpha = 1.0 * shapeMask * uVisibility)
    // so refracted live pixels replace the raw unrefracted background cleanly with zero double-vision!
    float baseAlpha = (uHasBackdrop > 0.5)
        ? 1.0
        : clamp(uTint.a + rimLight * 0.65 + outerBand * 0.14 + touchGlow, 0.0, 1.0);
    float finalAlpha = clamp(baseAlpha * shapeMask * uVisibility, 0.0, 1.0);

    // Premultiplied alpha required by AGSL
    return half4(half3(finalRgb * finalAlpha), half(finalAlpha));
}
"""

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
 * Applies authentic Apple iOS 26 Liquid Glass panel optics:
 * - Android 13+ (API 33+): Real GPU AGSL SDF meniscus refraction (`circleMap`), 13-tap disk blur,
 *   prismatic chromatic dispersion rim, `1.58x` Apple vibrancy boost, and crisp dual-angle specular rim
 *   sampling the live Camera or Photo Studio backdrop behind it!
 * - Android 7–12 (API 24–32): Live backdrop slice + luminous crystalline highlight & dual-angle Fresnel rim.
 * - Full transparency via [visibility] (`0f..1f`): dissolves cleanly to 100% transparent while dragging sliders.
 */
internal fun Modifier.liquidGlassPanel(
    cornerRadius: Dp = 24.dp,
    tintColor: Color = Color(0xFF0E131D),
    tintAlpha: Float = 0.28f,
    visibility: Float = 1f,
    elevated: Boolean = true,
    blurRadius: Dp = 15.dp,
    refractStrength: Dp = 22.dp,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val clampedVis = visibility.coerceIn(0f, 1f)
    val liveBackdrop = LocalLiveGlassBackdrop.current
    var selfRootOrigin by remember { mutableStateOf(Offset.Zero) }

    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_IOS26_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val shaderBrush = remember(shader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            ShaderBrush(shader)
        } else {
            null
        }
    }
    val dummyShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            BitmapShader(
                Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888),
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            )
        } else {
            null
        }
    }

    val shadowMod = if (elevated && clampedVis > 0.35f) {
        Modifier.shadow(
            elevation = (10f * clampedVis).dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.45f * clampedVis),
            spotColor = Color.Black.copy(alpha = 0.55f * clampedVis),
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
            // Read frameVersion inside DrawScope -> live 22fps camera refraction with ZERO recompositions!
            val tick = liveBackdrop?.frameVersion ?: 0
            if (tick < 0 || clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@drawBehind

            val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val corner = CornerRadius(radiusPx, radiusPx)
            val bmp = liveBackdrop?.bitmap
            val hasRealBackdrop = bmp != null && !bmp.isRecycled &&
                liveBackdrop.rootSize.width > 1f && liveBackdrop.rootSize.height > 1f

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && shaderBrush != null) {
                val bmpShader = if (hasRealBackdrop) liveBackdrop?.obtainBitmapShader() else null
                if (bmpShader != null && bmp != null) {
                    shader.setInputShader("uBackdrop", bmpShader)
                    shader.setFloatUniform("uBackdropTexSize", bmp.width.toFloat(), bmp.height.toFloat())
                    shader.setFloatUniform(
                        "uBackdropRect",
                        liveBackdrop.rootOrigin.x,
                        liveBackdrop.rootOrigin.y,
                        liveBackdrop.rootSize.width,
                        liveBackdrop.rootSize.height
                    )
                    shader.setFloatUniform("uHasBackdrop", 1f)
                } else {
                    dummyShader?.let { shader.setInputShader("uBackdrop", it) }
                    shader.setFloatUniform("uBackdropTexSize", 2f, 2f)
                    shader.setFloatUniform("uBackdropRect", 0f, 0f, 2f, 2f)
                    shader.setFloatUniform("uHasBackdrop", 0f)
                }
                shader.setFloatUniform("uOrigin", selfRootOrigin.x, selfRootOrigin.y)
                shader.setFloatUniform("uSize", size.width, size.height)
                shader.setFloatUniform("uRadius", radiusPx)
                shader.setFloatUniform("uBlurPx", blurRadius.toPx())
                shader.setFloatUniform("uRefractHeight", 24.dp.toPx())
                shader.setFloatUniform("uRefractAmount", refractStrength.toPx())
                shader.setFloatUniform("uDispersion", 4.5.dp.toPx())
                shader.setFloatUniform("uTint", tintColor.red, tintColor.green, tintColor.blue, tintAlpha)
                shader.setFloatUniform("uSelected", 0f)
                shader.setFloatUniform("uVisibility", clampedVis)
                shader.setFloatUniform("uPress", 0f)
                shader.setFloatUniform("uPressPos", size.width * 0.5f, size.height * 0.5f)
                drawRect(brush = shaderBrush)
            } else {
                // High-craft API 24–32 crystalline fallback with live backdrop slice
                if (hasRealBackdrop && bmp != null) {
                    val slice = buildLegacyBackdropSlice(
                        bmp = bmp,
                        backdropOrigin = liveBackdrop.rootOrigin,
                        backdropSize = liveBackdrop.rootSize,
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
                }
                drawRoundRect(
                    color = tintColor.copy(alpha = (if (hasRealBackdrop) 0.34f else 0.72f) * clampedVis),
                    cornerRadius = corner
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.22f * clampedVis),
                        0.42f to Color.White.copy(alpha = 0.03f * clampedVis),
                        1.0f to Color.Black.copy(alpha = 0.10f * clampedVis)
                    ),
                    cornerRadius = corner
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.78f * clampedVis),
                            0.25f to Color(0xFFB3E0FF).copy(alpha = 0.38f * clampedVis),
                            0.60f to Color.White.copy(alpha = 0.14f * clampedVis),
                            1.0f to Color(0xFFE6D6FF).copy(alpha = 0.52f * clampedVis)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(0.6.dp.toPx(), 0.6.dp.toPx()),
                    size = Size(
                        (size.width - 1.2.dp.toPx()).coerceAtLeast(1f),
                        (size.height - 1.2.dp.toPx()).coerceAtLeast(1f)
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = 1.15.dp.toPx())
                )
            }
        }
}

/**
 * Interactive Apple iOS 26 Liquid Glass button/capsule modifier:
 * - Real live backdrop lens refraction + frosted blur + prismatic chromatic rim (Android 13+)
 * - Authentic iOS 26 **droplet gel-swell** on press (`scale = 1.055x`, underdamped bounce spring)
 * - Pointer-following radial white specular bloom (`InteractiveHighlight`) at the exact finger press point
 * - Crisp dual-angle `-45°` / `+135°` glass rim so buttons look unmistakably like iPhone Liquid Glass
 */
internal fun Modifier.liquidGlassButton(
    cornerRadius: Dp = 50.dp,
    selected: Boolean = false,
    accentColor: Color = LightroomTokens.AccentBlue,
    tintColor: Color = Color(0xFF141B28),
    tintAlpha: Float = if (selected) 0.58f else 0.24f,
    visibility: Float = 1f,
    interactionSource: InteractionSource? = null,
    shape: Shape = RoundedCornerShape(cornerRadius)
): Modifier = composed {
    val clampedVis = visibility.coerceIn(0f, 1f)
    val liveBackdrop = LocalLiveGlassBackdrop.current
    var selfRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var lastPressPos by remember { mutableStateOf(Offset.Unspecified) }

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
        animationSpec = tween(durationMillis = if (isPressed) 80 else 220, easing = FastOutSlowInEasing),
        label = "liquidGlassPress"
    )
    // Authentic iOS 26 Liquid Glass: droplets SWELL slightly outward when pressed and bounce back!
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 1.055f else 1f,
        animationSpec = SpectraMotion.pressScaleSpring(),
        label = "liquidGlassSwell"
    )

    val resolvedTint = if (selected) accentColor else tintColor
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(LIQUID_GLASS_IOS26_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val shaderBrush = remember(shader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            ShaderBrush(shader)
        } else {
            null
        }
    }
    val dummyShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            BitmapShader(
                Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888),
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            )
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
        .onGloballyPositioned { coords: LayoutCoordinates ->
            if (coords.isAttached) {
                selfRootOrigin = coords.positionInRoot()
            }
        }
        .drawBehind {
            val tick = liveBackdrop?.frameVersion ?: 0
            if (tick < 0 || clampedVis <= 0.002f || size.width <= 1f || size.height <= 1f) return@drawBehind

            val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val corner = CornerRadius(radiusPx, radiusPx)
            val bmp = liveBackdrop?.bitmap
            val hasRealBackdrop = bmp != null && !bmp.isRecycled &&
                liveBackdrop.rootSize.width > 1f && liveBackdrop.rootSize.height > 1f

            val fingerX = if (lastPressPos == Offset.Unspecified) size.width * 0.5f else lastPressPos.x.coerceIn(0f, size.width)
            val fingerY = if (lastPressPos == Offset.Unspecified) size.height * 0.5f else lastPressPos.y.coerceIn(0f, size.height)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && shaderBrush != null) {
                val bmpShader = if (hasRealBackdrop) liveBackdrop?.obtainBitmapShader() else null
                if (bmpShader != null && bmp != null) {
                    shader.setInputShader("uBackdrop", bmpShader)
                    shader.setFloatUniform("uBackdropTexSize", bmp.width.toFloat(), bmp.height.toFloat())
                    shader.setFloatUniform(
                        "uBackdropRect",
                        liveBackdrop.rootOrigin.x,
                        liveBackdrop.rootOrigin.y,
                        liveBackdrop.rootSize.width,
                        liveBackdrop.rootSize.height
                    )
                    shader.setFloatUniform("uHasBackdrop", 1f)
                } else {
                    dummyShader?.let { shader.setInputShader("uBackdrop", it) }
                    shader.setFloatUniform("uBackdropTexSize", 2f, 2f)
                    shader.setFloatUniform("uBackdropRect", 0f, 0f, 2f, 2f)
                    shader.setFloatUniform("uHasBackdrop", 0f)
                }
                shader.setFloatUniform("uOrigin", selfRootOrigin.x, selfRootOrigin.y)
                shader.setFloatUniform("uSize", size.width, size.height)
                shader.setFloatUniform("uRadius", radiusPx)
                shader.setFloatUniform("uBlurPx", if (selected) 9.dp.toPx() else 11.dp.toPx())
                shader.setFloatUniform("uRefractHeight", 16.dp.toPx())
                shader.setFloatUniform("uRefractAmount", 18.dp.toPx())
                shader.setFloatUniform("uDispersion", 4.0.dp.toPx())
                shader.setFloatUniform("uTint", resolvedTint.red, resolvedTint.green, resolvedTint.blue, tintAlpha)
                shader.setFloatUniform("uSelected", if (selected) 1f else 0f)
                shader.setFloatUniform("uVisibility", clampedVis)
                shader.setFloatUniform("uPress", pressProgress)
                shader.setFloatUniform("uPressPos", fingerX, fingerY)
                drawRect(brush = shaderBrush)
            } else {
                if (hasRealBackdrop && bmp != null) {
                    val slice = buildLegacyBackdropSlice(
                        bmp = bmp,
                        backdropOrigin = liveBackdrop.rootOrigin,
                        backdropSize = liveBackdrop.rootSize,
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
                }
                drawRoundRect(
                    color = resolvedTint.copy(
                        alpha = (if (selected) 0.62f else if (hasRealBackdrop) 0.28f else 0.58f + 0.10f * pressProgress)
                            .coerceAtMost(0.92f) * clampedVis
                    ),
                    cornerRadius = corner
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = (if (selected) 0.34f else 0.26f) * clampedVis),
                        0.45f to Color.White.copy(alpha = 0.03f * clampedVis),
                        1.0f to Color.Black.copy(alpha = 0.08f * clampedVis)
                    ),
                    cornerRadius = corner
                )
                if (pressProgress > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.34f * pressProgress * clampedVis),
                                Color.Transparent
                            ),
                            center = Offset(fingerX, fingerY),
                            radius = maxOf(size.width, size.height) * 0.9f
                        ),
                        center = Offset(fingerX, fingerY),
                        radius = maxOf(size.width, size.height) * 0.9f
                    )
                }
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = (if (selected) 0.90f else 0.80f) * clampedVis),
                            0.30f to Color(0xFFB8E2FF).copy(alpha = 0.40f * clampedVis),
                            0.65f to Color.White.copy(alpha = 0.16f * clampedVis),
                            1.0f to Color(0xFFE6D6FF).copy(alpha = 0.55f * clampedVis)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(0.55.dp.toPx(), 0.55.dp.toPx()),
                    size = Size(
                        (size.width - 1.1.dp.toPx()).coerceAtLeast(1f),
                        (size.height - 1.1.dp.toPx()).coerceAtLeast(1f)
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = 1.1.dp.toPx())
                )
            }
        }
}

@Composable
internal fun rememberLiquidInteractionSource(): MutableInteractionSource = remember { MutableInteractionSource() }
