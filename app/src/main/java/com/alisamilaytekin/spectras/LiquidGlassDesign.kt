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
 * Clean, artifact-free Apple iOS 26 Liquid Glass optical engine for SpectraS (0 external deps).
 *
 * Strictly adheres to real iOS 26 `UIGlassEffect` visual craft:
 * - Pure neutral monochrome crystal optics (ZERO artificial blue/red/purple rainbow fringing).
 * - Smooth 17-tap 2-ring Gaussian disk blur over a sharp 270×480 live backdrop (`TileMode.CLAMP`)
 *   with subtle, artifact-free `circleMap` rim refraction (`8dp`) ONLY for glass surfaces that
 *   actually overlap the live viewfinder/photo bounds (controls sitting on pure black chrome bars
 *   never mirror-leak the camera image).
 * - Razor-thin (`0.85px`) directional specular hairline (`-45°` upper-left + `+135°` lower-right)
 *   and gentle silky dome sheen — never thick white plastic rings.
 * - Authentic iOS 26 gel-swell press elasticity (`1.045x`, damped spring) + soft white pointer glow.
 * - Instant `0f` full-transparency fade while dragging any slider via [visibility].
 */

@Stable
internal class LiveGlassBackdropState {
    var bitmap: Bitmap? = null
        private set
    var rootOrigin: Offset = Offset.Zero
        private set
    var rootSize: Size = Size.Zero
        private set

    // Read ONLY inside DrawScope so live frames redraw GPU shaders with ZERO recompositions!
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

    /** True only when the glass surface genuinely overlaps the live camera/photo rectangle. */
    fun overlapsRect(origin: Offset, size: Size): Boolean {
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
        // Require at least 30% vertical overlap so bars sitting strictly above/below viewfinder stay clean!
        return (interH / size.height) >= 0.30f && (interW / size.width) >= 0.30f
    }

    fun publishFrame(bmp: Bitmap?) {
        bitmap = bmp
        if (bmp != null && !bmp.isRecycled) {
            val gen = bmp.generationId
            if (bmp !== cachedShaderBitmap || gen != cachedGenerationId) {
                cachedShaderBitmap = bmp
                cachedGenerationId = gen
                cachedBitmapShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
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
        val created = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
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

    /** Subtle iOS 26 Liquid Glass elastic gel-swell spring. */
    fun <T> pressScaleSpring() = spring<T>(
        dampingRatio = 0.62f,
        stiffness = 460f
    )

    fun <T> fastEaseTween(durationMs: Int = 175) = tween<T>(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )
}

/**
 * Clean, Artifact-Free Apple iOS 26 Liquid Glass AGSL RuntimeShader (Android 13+ / API 33+):
 * - Smooth 17-tap 2-ring Gaussian disk blur (eliminates blockiness & pixelation completely)
 * - Subtle optical `circleMap` edge refraction (no blocky stretching, zero rainbow color fringes)
 * - Clean neutral Apple Vibrancy (slight saturation & luminance polish, never muddy gray)
 * - Razor-thin (`0.85px`) dual-angle white specular hairline (`-45°` & `+135°`)
 * - Soft radial white pointer bloom when touched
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
uniform float4 uTint;
uniform float uSelected;
uniform float uVisibility;
uniform float uPress;
uniform float2 uPressPos;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float circleMap(float x) {
    float c = clamp(x, 0.0, 1.0);
    return 1.0 - sqrt(max(1.0 - c * c, 0.0));
}

float3 sampleSmoothGaussian(float2 texPos, float2 texScale, float blurPx) {
    // 17-tap 2-ring smooth Gaussian disk blur (1 center + 8 inner + 8 outer)
    float2 r1 = float2(blurPx * 0.45) * texScale;
    float2 r2 = float2(blurPx) * texScale;
    float2 maxCoord = max(uBackdropTexSize - float2(1.0), float2(1.0));

    float3 acc = float3(uBackdrop.eval(clamp(texPos, float2(0.5), maxCoord)).rgb) * 0.12;

    // Inner ring (8 taps, weight 0.065 each -> 0.52)
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 1.000,  0.000) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-1.000,  0.000) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.000,  1.000) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.000, -1.000) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.707,  0.707) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-0.707,  0.707) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.707, -0.707) * r1, float2(0.5), maxCoord)).rgb) * 0.065;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-0.707, -0.707) * r1, float2(0.5), maxCoord)).rgb) * 0.065;

    // Outer ring (8 taps rotated 22.5°, weight 0.045 each -> 0.36; total = 1.00)
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.924,  0.383) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.383,  0.924) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-0.383,  0.924) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-0.924,  0.383) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-0.924, -0.383) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2(-0.383, -0.924) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.383, -0.924) * r2, float2(0.5), maxCoord)).rgb) * 0.045;
    acc += float3(uBackdrop.eval(clamp(texPos + float2( 0.924, -0.383) * r2, float2(0.5), maxCoord)).rgb) * 0.045;

    return acc;
}

float3 applyCleanVibrancy(float3 c) {
    float luma = dot(c, float3(0.2126, 0.7152, 0.0722));
    // Gentle Apple vibrancy (1.28x): lively natural colors without clipping or color artifacts
    float3 vivid = mix(float3(luma), c, 1.28);
    return clamp(vivid * 1.04 + float3(0.03), 0.0, 1.0);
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

    float edgeDist = max(-d, 0.0);
    float effRefractH = clamp(uRefractHeight, 4.0, minHalf * 0.85);
    float edgeRatio = clamp(1.0 - edgeDist / effRefractH, 0.0, 1.0);
    float lensBend = circleMap(edgeRatio);

    // 1) Smooth frosted live backdrop with subtle artifact-free lens refraction
    float3 glassBody;
    if (uHasBackdrop > 0.5 && uBackdropRect.z > 1.0 && uBackdropRect.w > 1.0) {
        // Gentle real optical meniscus pull (clean, zero blocky pixel smearing!)
        float2 refractShift = -sdfNormal * (lensBend * uRefractAmount * (1.0 + 0.25 * uPress));
        float2 rootSample = uOrigin + fragCoord + refractShift;

        float2 texScale = uBackdropTexSize / uBackdropRect.zw;
        float2 baseTexPos = (rootSample - uBackdropRect.xy) * texScale;

        // Always smooth Gaussian blur (slightly tighter at rim for glass bevel crispness, never raw pixelated)
        float localBlur = uBlurPx * mix(1.0, 0.65, lensBend);
        float3 baseCol = sampleSmoothGaussian(baseTexPos, texScale, localBlur);
        glassBody = applyCleanVibrancy(baseCol);

        float bgLuma = dot(glassBody, float3(0.299, 0.587, 0.114));
        if (uSelected > 0.5) {
            // Translucent Apple Tinted Glass
            glassBody = mix(glassBody * 0.55 + uTint.rgb * 0.45, uTint.rgb, clamp(uTint.a, 0.45, 0.82));
        } else {
            // Authentic iOS 26 dark-room smoked crystal glass: transparent, silky, neutral
            float adaptiveScrim = mix(0.22, 0.36, smoothstep(0.45, 0.90, bgLuma));
            float scrimAlpha = clamp(uTint.a * 0.45 + adaptiveScrim, 0.18, 0.44);
            glassBody = mix(glassBody, uTint.rgb, scrimAlpha);
        }
    } else {
        // Clean Apple Dark Liquid Glass for chrome bars sitting on pure black (no camera mirror-leaks!)
        float2 uvNormFb = p / halfSize;
        float verticalSheen = smoothstep(1.0, -1.0, uvNormFb.y);
        float3 neutralDarkGlass = mix(float3(0.08, 0.09, 0.11), float3(0.16, 0.17, 0.20), verticalSheen);
        glassBody = (uSelected > 0.5)
            ? mix(neutralDarkGlass, uTint.rgb, clamp(uTint.a, 0.65, 0.92))
            : neutralDarkGlass;
    }

    // 2) Authentic Apple iOS 26 Pure White Specular Hairline & Silky Dome Sheen (ZERO rainbow tint!)
    float2 uvNorm = p / halfSize;
    float2 lightDir = normalize(float2(-0.58, -0.81));
    float topLeftSpec = pow(clamp(dot(sdfNormal, lightDir), 0.0, 1.0), 2.2);
    float botRightSpec = pow(clamp(dot(sdfNormal, -lightDir), 0.0, 1.0), 2.6);

    // Razor-thin 0.85px crisp hairline contour (replaces thick white border!)
    float hairlineRim = exp(-edgeDist / 0.85);
    // Whisper-soft inner glass meniscus glow (3px)
    float innerSheen = exp(-edgeDist / 3.5);

    // Gentle glossy top reflection across upper glass curvature
    float upperDome = smoothstep(0.05, -1.0, uvNorm.y) * (0.075 + 0.04 * uSelected);
    // Subtle lower interior depth
    float lowerDepth = smoothstep(0.30, 1.0, uvNorm.y) * exp(-edgeDist / 6.0) * 0.06;

    // Pure white-silver monochrome specular rim (clean iOS 26 elegance)
    float rimIntensity = hairlineRim * (0.11 + 0.46 * topLeftSpec + 0.20 * botRightSpec + 0.22 * uPress);
    float bevelIntensity = innerSheen * (0.03 + 0.05 * topLeftSpec + 0.025 * botRightSpec);

    // 3) Soft white pointer-following interactive glow when pressed
    float touchGlow = 0.0;
    if (uPress > 0.005) {
        float touchRadius = max(min(uSize.x, uSize.y) * 1.4, 24.0);
        float distToFinger = length(fragCoord - uPressPos);
        float radial = clamp(1.0 - distToFinger / touchRadius, 0.0, 1.0);
        touchGlow = uPress * (0.08 + 0.20 * radial * radial);
    }

    float3 finalRgb = clamp(
        glassBody + float3(upperDome - lowerDepth + rimIntensity + bevelIntensity + touchGlow),
        0.0,
        1.0
    );

    float baseAlpha = (uHasBackdrop > 0.5)
        ? 1.0
        : clamp(0.84 + rimIntensity * 0.35 + touchGlow, 0.0, 1.0);
    float finalAlpha = clamp(baseAlpha * shapeMask * uVisibility, 0.0, 1.0);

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
 * Applies clean, artifact-free Apple iOS 26 Liquid Glass panel material:
 * - Only samples the live Camera/Photo backdrop when genuinely overlapping it (zero edge mirror leaks).
 * - Smooth 17-tap Gaussian blur + subtle `8dp` optical meniscus refraction + pure white `0.85px` hairline.
 * - Dissolves cleanly to `0f` (100% transparent) while dragging any slider via [visibility].
 */
internal fun Modifier.liquidGlassPanel(
    cornerRadius: Dp = 24.dp,
    tintColor: Color = Color(0xFF0E1015),
    tintAlpha: Float = 0.28f,
    visibility: Float = 1f,
    elevated: Boolean = true,
    blurRadius: Dp = 22.dp,
    refractStrength: Dp = 8.dp,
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
            elevation = (8f * clampedVis).dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.38f * clampedVis),
            spotColor = Color.Black.copy(alpha = 0.48f * clampedVis),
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

            val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val corner = CornerRadius(radiusPx, radiusPx)
            val bmp = liveBackdrop?.bitmap
            val hasRealBackdrop = bmp != null && !bmp.isRecycled &&
                liveBackdrop.overlapsRect(selfRootOrigin, size)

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
                shader.setFloatUniform("uRefractHeight", 18.dp.toPx())
                shader.setFloatUniform("uRefractAmount", refractStrength.toPx())
                shader.setFloatUniform("uTint", tintColor.red, tintColor.green, tintColor.blue, tintAlpha)
                shader.setFloatUniform("uSelected", 0f)
                shader.setFloatUniform("uVisibility", clampedVis)
                shader.setFloatUniform("uPress", 0f)
                shader.setFloatUniform("uPressPos", size.width * 0.5f, size.height * 0.5f)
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
                    color = tintColor.copy(alpha = (if (hasRealBackdrop) 0.42f else 0.82f) * clampedVis),
                    cornerRadius = corner
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.12f * clampedVis),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.08f * clampedVis)
                    ),
                    cornerRadius = corner
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.44f * clampedVis),
                            0.45f to Color.White.copy(alpha = 0.10f * clampedVis),
                            1.0f to Color.White.copy(alpha = 0.24f * clampedVis)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(0.45.dp.toPx(), 0.45.dp.toPx()),
                    size = Size(
                        (size.width - 0.9.dp.toPx()).coerceAtLeast(1f),
                        (size.height - 0.9.dp.toPx()).coerceAtLeast(1f)
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }
        }
}

/**
 * Clean Apple iOS 26 Liquid Glass button/capsule modifier:
 * - Smooth frosted live backdrop with subtle edge refraction when overlapping the live preview
 * - Pure neutral dark glass when sitting on black chrome bars (zero mirror artifacts)
 * - Razor-thin pure white specular hairline + gentle gel-swell (`1.045x`) & soft white touch bloom
 */
internal fun Modifier.liquidGlassButton(
    cornerRadius: Dp = 50.dp,
    selected: Boolean = false,
    accentColor: Color = LightroomTokens.AccentBlue,
    tintColor: Color = Color(0xFF12141A),
    tintAlpha: Float = if (selected) 0.68f else 0.26f,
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
        animationSpec = tween(durationMillis = if (isPressed) 80 else 210, easing = FastOutSlowInEasing),
        label = "liquidGlassPress"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 1.045f else 1f,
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
                liveBackdrop.overlapsRect(selfRootOrigin, size)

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
                shader.setFloatUniform("uBlurPx", if (selected) 14.dp.toPx() else 18.dp.toPx())
                shader.setFloatUniform("uRefractHeight", 14.dp.toPx())
                shader.setFloatUniform("uRefractAmount", 7.dp.toPx())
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
                        alpha = (if (selected) 0.76f else if (hasRealBackdrop) 0.36f else 0.72f + 0.08f * pressProgress)
                            .coerceAtMost(0.94f) * clampedVis
                    ),
                    cornerRadius = corner
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = (if (selected) 0.20f else 0.14f) * clampedVis),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.06f * clampedVis)
                    ),
                    cornerRadius = corner
                )
                if (pressProgress > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.26f * pressProgress * clampedVis),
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
                            0.0f to Color.White.copy(alpha = (if (selected) 0.56f else 0.44f) * clampedVis),
                            0.45f to Color.White.copy(alpha = 0.10f * clampedVis),
                            1.0f to Color.White.copy(alpha = 0.26f * clampedVis)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(0.45.dp.toPx(), 0.45.dp.toPx()),
                    size = Size(
                        (size.width - 0.9.dp.toPx()).coerceAtLeast(1f),
                        (size.height - 0.9.dp.toPx()).coerceAtLeast(1f)
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }
        }
}

@Composable
internal fun rememberLiquidInteractionSource(): MutableInteractionSource = remember { MutableInteractionSource() }
