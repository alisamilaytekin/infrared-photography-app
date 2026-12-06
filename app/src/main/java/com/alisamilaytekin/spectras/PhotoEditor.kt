@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.edit
import androidx.core.graphics.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private enum class EditorTab { WB, EXPOSURE, COLOR, LOOKS }

internal enum class ExportLayoutStyle {
    ORIGINAL,
    FILM_FRAME,
    BEFORE_AFTER,
    SIDE_BY_SIDE,
    QR_RECIPE_CARD
}

internal data class PhotoEditConfig(
    val kelvin: Float = 5500f,
    val tint: Float = 0f,
    val exposureEv: Float = 0f,
    val saturation: Float = DEFAULT_SATURATION,
    val contrast: Float = DEFAULT_CONTRAST,
    val channelSwap: Boolean = false,
    val colorBands: ColorBandsConfig = ColorBandsConfig(),
    val targetedColor: TargetedColorConfig = TargetedColorConfig(),
    val lookGrade: LookGradeParams = LookGradeParams()
) {
    val isWbModified: Boolean
        get() = abs(kelvin - 5500f) > 40f || abs(tint) > 1.5f

    val isExposureModified: Boolean
        get() = abs(exposureEv) > 0.03f ||
            abs(lookGrade.highlights) > 0.004f ||
            abs(lookGrade.shadows) > 0.004f ||
            abs(lookGrade.whites) > 0.004f ||
            abs(lookGrade.blacks) > 0.004f ||
            abs(lookGrade.clarity) > 0.004f ||
            abs(lookGrade.dehaze) > 0.004f ||
            lookGrade.sharpness > 0.004f ||
            lookGrade.toneCurve.isModified

    val isColorModified: Boolean
        get() = abs(saturation - DEFAULT_SATURATION) > 0.02f ||
            abs(contrast - DEFAULT_CONTRAST) > 0.02f ||
            channelSwap ||
            lookGrade.isActive ||
            lookGrade.hasFilmFx ||
            colorBands.hasAnyModification ||
            targetedColor.hasEffect

    val hasAnyEdit: Boolean
        get() = isWbModified || isExposureModified || isColorModified
}

private fun computeEditorWbGains(kelvin: Float, tint: Float): Triple<Float, Float, Float> {
    val temp = ((kelvin - 5500f) / 4500f).coerceIn(-0.95f, 1.0f)
    val tintN = (tint / 100f).coerceIn(-1.0f, 1.0f)
    val rRaw = (1.0f + temp * 0.42f + tintN * 0.12f).coerceAtLeast(0.25f)
    val gRaw = (1.0f - tintN * 0.30f).coerceAtLeast(0.25f)
    val bRaw = (1.0f - temp * 0.42f + tintN * 0.12f).coerceAtLeast(0.25f)
    val lumNorm = (0.2126f * rRaw + 0.7152f * gRaw + 0.0722f * bRaw).coerceAtLeast(0.01f)
    return Triple(rRaw / lumNorm, gRaw / lumNorm, bRaw / lumNorm)
}

private const val EDITOR_FULL_SKSL = """
    uniform shader uContent;
    uniform shader uLut;
    uniform shader uCurveLut;
    uniform shader uZonesLut;
    uniform vec2 uResolution;
    uniform vec4 uImageBounds;
    uniform vec3 uWbGains;
    uniform float uExposureScale;
    uniform float uContrast;
    uniform float uSaturation;
    uniform float uLookActive;
    uniform float uLookSharpness;
    uniform float uClarity;
    uniform vec3 uLookWbGains;
    uniform float uLookExpScale;
    uniform float uLookContrast;
    uniform float uLookHighlights;
    uniform float uLookShadows;
    uniform float uLookWhites;
    uniform float uLookBlacks;
    uniform float uDehaze;
    uniform float uCurveActive;
    uniform float uLookVibrance;
    uniform float uLookSat;
    uniform float uSplitActive;
    uniform vec3 uSplitShadow;
    uniform vec3 uSplitMid;
    uniform vec3 uSplitHigh;
    uniform float uMonoMix;
    uniform vec3 uBwWeights;
    uniform float uHalation;
    uniform float uGrain;
    uniform float uVignette;
    uniform float uLutIntensity;
    uniform float uSplitWipePos;
    uniform float uChannelSwap;
    uniform float uTargetHue;
    uniform vec4 uHueBounds;
    uniform vec4 uSatLumMask;
    uniform vec2 uSatLumFeather;
    uniform float uDeltaHue;
    uniform float uDeltaSat;
    uniform float uDeltaLum;
    uniform float uColorPop;
    uniform float uMaskPreview;
    uniform vec3 uPointModifiers;
    uniform float uPerceptualMode;
    uniform vec4 uSpatialMask;
    uniform float uSpatialMode;
    uniform float uExtraSlotCount;
    uniform vec4 uSlot1A;
    uniform vec4 uSlot1B;
    uniform vec4 uSlot1C;
    uniform vec4 uSlot1D;
    uniform vec4 uSlot2A;
    uniform vec4 uSlot2B;
    uniform vec4 uSlot2C;
    uniform vec4 uSlot2D;
    uniform vec4 uSlot3A;
    uniform vec4 uSlot3B;
    uniform vec4 uSlot3C;
    uniform vec4 uSlot3D;
    uniform float uPointActive;
    uniform float uBandsActive;
    uniform float uZonesActive;
    uniform vec4 uBandHueA;
    uniform vec4 uBandHueB;
    uniform vec4 uBandHueC;
    uniform vec4 uBandSatA;
    uniform vec4 uBandSatB;
    uniform vec4 uBandSatC;
    uniform vec4 uBandLumA;
    uniform vec4 uBandLumB;
    uniform vec4 uBandLumC;

    vec3 rgb2hsl(vec3 c) {
        float cMin = min(min(c.r, c.g), c.b);
        float cMax = max(max(c.r, c.g), c.b);
        float delta = cMax - cMin;
        float l = (cMax + cMin) * 0.5;
        float s = 0.0;
        float h = 0.0;
        if (delta > 0.001) {
            s = l < 0.5 ? delta / (cMax + cMin) : delta / (2.0 - cMax - cMin);
            if (c.r >= cMax) {
                h = (c.g - c.b) / delta + (c.g < c.b ? 6.0 : 0.0);
            } else if (c.g >= cMax) {
                h = (c.b - c.r) / delta + 2.0;
            } else {
                h = (c.r - c.g) / delta + 4.0;
            }
            h *= 60.0;
        }
        return vec3(h, s, l);
    }

    float hue2rgb(float p, float q, float t) {
        if (t < 0.0) t += 1.0;
        if (t > 1.0) t -= 1.0;
        if (t < 0.1666667) return p + (q - p) * 6.0 * t;
        if (t < 0.5) return q;
        if (t < 0.6666667) return p + (q - p) * (0.6666667 - t) * 6.0;
        return p;
    }

    vec3 hsl2rgb(vec3 hsl) {
        float h = hsl.x / 360.0;
        float s = hsl.y;
        float l = hsl.z;
        if (s <= 0.001) return vec3(l);
        float q = l < 0.5 ? l * (1.0 + s) : l + s - l * s;
        float p = 2.0 * l - q;
        return vec3(
            hue2rgb(p, q, h + 0.3333333),
            hue2rgb(p, q, h),
            hue2rgb(p, q, h - 0.3333333)
        );
    }

    float applySCurve(float v, float k) {
        float x = clamp(v, 0.0, 1.0);
        if (x <= 0.5) {
            return 0.5 * pow(max(2.0 * x, 0.00001), k);
        } else {
            return 1.0 - 0.5 * pow(max(2.0 * (1.0 - x), 0.00001), k);
        }
    }

    vec3 getBandDelta(int idx) {
        if (idx == 0) return vec3(uBandHueA.x, uBandSatA.x, uBandLumA.x);
        if (idx == 1) return vec3(uBandHueA.y, uBandSatA.y, uBandLumA.y);
        if (idx == 2) return vec3(uBandHueA.z, uBandSatA.z, uBandLumA.z);
        if (idx == 3) return vec3(uBandHueA.w, uBandSatA.w, uBandLumA.w);
        if (idx == 4) return vec3(uBandHueB.x, uBandSatB.x, uBandLumB.x);
        if (idx == 5) return vec3(uBandHueB.y, uBandSatB.y, uBandLumB.y);
        if (idx == 6) return vec3(uBandHueB.z, uBandSatB.z, uBandLumB.z);
        if (idx == 7) return vec3(uBandHueB.w, uBandSatB.w, uBandLumB.w);
        if (idx == 8) return vec3(uBandHueC.x, uBandSatC.x, uBandLumC.x);
        if (idx == 9) return vec3(uBandHueC.y, uBandSatC.y, uBandLumC.y);
        if (idx == 10) return vec3(uBandHueC.z, uBandSatC.z, uBandLumC.z);
        return vec3(uBandHueC.w, uBandSatC.w, uBandLumC.w);
    }

    float highlightEnergy(vec3 c) {
        float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
        float pk = max(max(c.r, c.g), c.b);
        return clamp((lum * 0.65 + pk * 0.35 - 0.70) / 0.30, 0.0, 1.0);
    }

    vec3 srgbToLinear3(vec3 c) {
        vec3 v = clamp(c, 0.0, 1.0);
        return vec3(
            (v.r <= 0.04045) ? (v.r / 12.92) : pow((v.r + 0.055) / 1.055, 2.4),
            (v.g <= 0.04045) ? (v.g / 12.92) : pow((v.g + 0.055) / 1.055, 2.4),
            (v.b <= 0.04045) ? (v.b / 12.92) : pow((v.b + 0.055) / 1.055, 2.4)
        );
    }

    vec3 linearToSrgb3(vec3 c) {
        vec3 v = clamp(c, 0.0, 1.0);
        return vec3(
            (v.r <= 0.0031308) ? (v.r * 12.92) : (1.055 * pow(v.r, 1.0 / 2.4) - 0.055),
            (v.g <= 0.0031308) ? (v.g * 12.92) : (1.055 * pow(v.g, 1.0 / 2.4) - 0.055),
            (v.b <= 0.0031308) ? (v.b * 12.92) : (1.055 * pow(v.b, 1.0 / 2.4) - 0.055)
        );
    }

    vec3 applyOklchShift(vec3 rgb, float sdh, float dHue, float dSat, float dLum, float effU) {
        vec3 lin = srgbToLinear3(rgb);
        float l = 0.4122214708 * lin.r + 0.5363325363 * lin.g + 0.0514459929 * lin.b;
        float m = 0.2119034982 * lin.r + 0.6806995451 * lin.g + 0.1073969566 * lin.b;
        float s = 0.0883024619 * lin.r + 0.2817188376 * lin.g + 0.6299787005 * lin.b;
        float l_ = pow(max(l, 0.0), 0.33333333);
        float m_ = pow(max(m, 0.0), 0.33333333);
        float s_ = pow(max(s, 0.0), 0.33333333);
        float L = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_;
        float a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_;
        float b = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_;
        float C = sqrt(a * a + b * b);
        float hRad = atan(b, a);
        float newHRad = hRad + (dHue - sdh * effU) * 0.0174532925;
        float newC = clamp(C * (1.0 + dSat), 0.0, 0.37);
        float newL = clamp(L + dLum * 0.28 * (4.0 * L * (1.0 - L)), 0.0, 1.0);
        float na = newC * cos(newHRad);
        float nb = newC * sin(newHRad);
        float ol_ = newL + 0.3963377774 * na + 0.2158037573 * nb;
        float om_ = newL - 0.1055613458 * na - 0.0638541728 * nb;
        float os_ = newL - 0.0894841775 * na - 1.2914855480 * nb;
        float ol = ol_ * ol_ * ol_;
        float om = om_ * om_ * om_;
        float os = os_ * os_ * os_;
        vec3 outLin = vec3(
            4.0767416621 * ol - 3.3077115913 * om + 0.2309699292 * os,
            -1.2684380046 * ol + 2.6097574011 * om - 0.3413193965 * os,
            -0.0041960863 * ol - 0.7034186147 * om + 1.7076147010 * os
        );
        return clamp(linearToSrgb3(outLin), 0.0, 1.0);
    }

    vec3 applyExtraPointSlot(vec3 rgb, vec4 sA, vec4 sB, vec4 sC, vec4 sD, float spatialW) {
        if (abs(sA.y) < 0.01 && abs(sA.z) < 0.005 && abs(sA.w) < 0.005 && sD.w < 0.01) return rgb;
        vec3 hsl = rgb2hsl(rgb);
        float sdh = mod(hsl.x - sA.x + 540.0, 360.0) - 180.0;
        float distH = abs(sdh);
        float hW = (sdh >= 0.0) ? sB.y : sB.x;
        float hF = max((sdh >= 0.0) ? sB.w : sB.z, 0.5);
        float wH = 0.0;
        if (distH <= hW) {
            wH = 1.0;
        } else if (distH <= hW + hF) {
            float t = (distH - hW) / hF;
            wH = 1.0 - t * t * (3.0 - 2.0 * t);
        }
        float sF = max(sD.x, 0.01);
        float sLowT = clamp((hsl.y - sC.x) / sF, 0.0, 1.0);
        float wSLow = (sC.x <= 0.001) ? 1.0 : (sLowT * sLowT * (3.0 - 2.0 * sLowT));
        float sHighT = clamp((sC.y - hsl.y) / sF, 0.0, 1.0);
        float wSHigh = (sC.y >= 0.999) ? 1.0 : (sHighT * sHighT * (3.0 - 2.0 * sHighT));
        float lF = max(sD.y, 0.01);
        float lLowT = clamp((hsl.z - sC.z) / lF, 0.0, 1.0);
        float wLLow = (sC.z <= 0.001) ? 1.0 : (lLowT * lLowT * (3.0 - 2.0 * lLowT));
        float lHighT = clamp((sC.w - hsl.z) / lF, 0.0, 1.0);
        float wLHigh = (sC.w >= 0.999) ? 1.0 : (lHighT * lHighT * (3.0 - 2.0 * lHighT));
        float weight = wH * (wSLow * wSHigh) * (wLLow * wLHigh);
        float flags = sD.z;
        float invFlag = mod(floor(flags), 2.0);
        float skpFlag = mod(floor(flags * 0.5), 2.0);
        float okFlag = mod(floor(flags * 0.25), 2.0);
        if (invFlag > 0.5) weight = 1.0 - weight;
        if (skpFlag > 0.5 && weight > 0.001) {
            float skDH = abs(mod(hsl.x - 22.0 + 540.0, 360.0) - 180.0);
            float skH = (skDH <= 14.0) ? 1.0 : ((skDH <= 24.0) ? (1.0 - smoothstep(14.0, 24.0, skDH)) : 0.0);
            float skS = smoothstep(0.10, 0.22, hsl.y) * (1.0 - smoothstep(0.58, 0.76, hsl.y));
            float skL = smoothstep(0.14, 0.28, hsl.z) * (1.0 - smoothstep(0.78, 0.90, hsl.z));
            weight = weight * (1.0 - skH * skS * skL * 0.92);
        }
        weight *= spatialW;
        if (weight <= 0.001) return rgb;
        float effU = (invFlag > 0.5) ? 0.0 : sD.w;
        vec3 targetRgb;
        if (okFlag > 0.5) {
            targetRgb = applyOklchShift(rgb, sdh, sA.y, sA.z, sA.w, effU);
        } else {
            float lumBell = 4.0 * hsl.z * (1.0 - hsl.z);
            vec3 shifted = vec3(
                mod(hsl.x + sA.y - sdh * effU + 360.0, 360.0),
                clamp(hsl.y * (1.0 + sA.z), 0.0, 1.0),
                clamp(hsl.z + sA.w * 0.42 * lumBell, 0.0, 1.0)
            );
            targetRgb = hsl2rgb(shifted);
        }
        return mix(rgb, targetRgb, weight);
    }

    vec4 main(vec2 fragCoord) {
        vec4 color = uContent.eval(fragCoord);
        vec3 origSourceRgb = color.rgb;
        vec3 rgb = origSourceRgb;

        // 0) Edge-guarded luminance-only optical unsharp mask
        if (uLookSharpness > 0.004) {
            vec3 cN = uContent.eval(fragCoord + vec2(0.0, -1.0)).rgb;
            vec3 cS = uContent.eval(fragCoord + vec2(0.0,  1.0)).rgb;
            vec3 cW = uContent.eval(fragCoord + vec2(-1.0, 0.0)).rgb;
            vec3 cE = uContent.eval(fragCoord + vec2( 1.0, 0.0)).rgb;
            vec3 avg = (cN + cS + cW + cE) * 0.25;
            float lumC = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            float lumAvg = dot(avg, vec3(0.2126, 0.7152, 0.0722));
            float detail = lumC - lumAvg;
            float absD = abs(detail);
            float noiseGate = smoothstep(0.006, 0.025, absD);
            float haloGuard = 1.0 - smoothstep(0.18, 0.45, absD);
            float boost = detail * uLookSharpness * 1.35 * noiseGate * haloGuard;
            rgb = clamp(rgb + vec3(boost), 0.0, 1.0);
        }

        // 0.5) Camera Raw midtone local contrast (Clarity)
        if (abs(uClarity) > 0.004) {
            vec3 m1 = uContent.eval(fragCoord + vec2(-4.0, -4.0)).rgb;
            vec3 m2 = uContent.eval(fragCoord + vec2( 4.0, -4.0)).rgb;
            vec3 m3 = uContent.eval(fragCoord + vec2(-4.0,  4.0)).rgb;
            vec3 m4 = uContent.eval(fragCoord + vec2( 4.0,  4.0)).rgb;
            float lumC = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            float lumMed = dot((m1 + m2 + m3 + m4) * 0.25, vec3(0.2126, 0.7152, 0.0722));
            float midBell = 4.0 * lumC * (1.0 - lumC);
            float cDelta = clamp((lumC - lumMed) * uClarity * 1.15 * midBell, -0.22, 0.22);
            rgb = clamp(rgb + vec3(cDelta), 0.0, 1.0);
        }

        // 1) White balance + exposure
        rgb = clamp(rgb * uWbGains * uExposureScale, 0.0, 1.0);

        // 2) Midpoint-anchored perceptual contrast S-curve
        if (abs(uContrast - 1.0) > 0.005) {
            rgb = vec3(
                applySCurve(rgb.r, uContrast),
                applySCurve(rgb.g, uContrast),
                applySCurve(rgb.b, uContrast)
            );
        }

        // 3) Global saturation
        if (abs(uSaturation - 1.0) > 0.005) {
            float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            rgb = clamp(mix(vec3(luma), rgb, uSaturation), 0.0, 1.0);
        }

        // 3.5) Pro Lightroom Look Grade (WB + Soft-Shoulder + Tone Zones + Dehaze + Tone Curve + Vibrance + 3-Way Split Toning)
        if (uLookActive > 0.5) {
            rgb = rgb * uLookWbGains * uLookExpScale;
            rgb = rgb / (1.0 + max(rgb - vec3(0.88), vec3(0.0)) * 0.55);
            rgb = clamp(rgb, 0.0, 1.0);

            float l = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            float oml = 1.0 - l;
            float shMask = oml * oml * smoothstep(0.0, 0.08, l);
            float hiMask = l * l * (1.0 - smoothstep(0.96, 1.0, l) * 0.25);
            float blkMask = oml * oml * oml;
            float whtMask = l * l * l;
            float targetL = clamp(
                l + uLookShadows * 0.24 * shMask
                  + uLookHighlights * 0.22 * hiMask
                  + uLookBlacks * 0.10 * blkMask
                  + uLookWhites * 0.12 * whtMask,
                0.0, 1.0
            );
            if (abs(uLookContrast) > 0.004) {
                float k = clamp(1.0 + uLookContrast * 0.85, 0.70, 1.55);
                targetL = targetL <= 0.5
                    ? 0.5 * pow(max(2.0 * targetL, 0.00001), k)
                    : 1.0 - 0.5 * pow(max(2.0 * (1.0 - targetL), 0.00001), k);
            }
            float lRatio = targetL / max(l, 0.001);
            rgb = clamp(rgb * mix(1.0, lRatio, 0.92) + vec3((targetL - l) * 0.08), 0.0, 1.0);

            if (abs(uDehaze) > 0.004) {
                if (uDehaze > 0.0) {
                    float darkCh = min(rgb.r, min(rgb.g, rgb.b));
                    float trans = max(1.0 - uDehaze * 0.62 * darkCh, 0.28);
                    rgb = clamp((rgb - vec3(0.92 * (1.0 - trans))) / trans, 0.0, 1.0);
                    float dhLum = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = clamp(mix(vec3(dhLum), rgb, 1.0 + uDehaze * 0.22), 0.0, 1.0);
                } else {
                    float dhLum = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = clamp(mix(rgb, vec3(0.88), (-uDehaze) * 0.32 * (0.4 + 0.6 * dhLum)), 0.0, 1.0);
                }
            }

            if (uCurveActive > 0.5) {
                float mr = uCurveLut.eval(vec2(clamp(rgb.r, 0.0, 1.0) * 255.0 + 0.5, 1.5)).r;
                float mg = uCurveLut.eval(vec2(clamp(rgb.g, 0.0, 1.0) * 255.0 + 0.5, 1.5)).r;
                float mb = uCurveLut.eval(vec2(clamp(rgb.b, 0.0, 1.0) * 255.0 + 0.5, 1.5)).r;
                rgb = vec3(
                    uCurveLut.eval(vec2(mr * 255.0 + 0.5, 0.5)).r,
                    uCurveLut.eval(vec2(mg * 255.0 + 0.5, 0.5)).g,
                    uCurveLut.eval(vec2(mb * 255.0 + 0.5, 0.5)).b
                );
            }

            if (abs(uLookVibrance) > 0.004 || abs(uLookSat) > 0.004) {
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float maxC = max(max(rgb.r, rgb.g), rgb.b);
                float minC = min(min(rgb.r, rgb.g), rgb.b);
                float curSat = maxC - minC;
                float skinMask = clamp((rgb.r - rgb.g) * 3.0, 0.0, 1.0) * clamp((rgb.g - rgb.b) * 3.0, 0.0, 1.0);
                float vibBoost = uLookVibrance * (1.0 - curSat) * (1.0 - skinMask * 0.65);
                float satFactor = clamp(1.0 + uLookSat + vibBoost, 0.0, 2.0);
                rgb = clamp(mix(vec3(luma), rgb, satFactor), 0.0, 1.0);
            }

            if (uSplitActive > 0.5) {
                float ls = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float omls = 1.0 - ls;
                float wSh = omls * omls * smoothstep(0.0, 0.10, ls);
                float wHi = ls * ls * (1.0 - smoothstep(0.92, 1.0, ls) * 0.70);
                float wMid = 4.0 * ls * omls;
                rgb = clamp(rgb + (uSplitShadow * wSh + uSplitMid * wMid + uSplitHigh * wHi) * 0.42, 0.0, 1.0);
            }
        }

        // 4) Infrared R<->B Channel Swap
        if (uChannelSwap > 0.5) {
            rgb = rgb.bgr;
        }

        // 5) 12-Band Color Histogram Mixer (skin-safe bell-curve luminance)
        if (uBandsActive > 0.5) {
            vec3 hsl = rgb2hsl(rgb);
            float satClamp = clamp((hsl.y - 0.05) / 0.14, 0.0, 1.0);
            float wS = satClamp * satClamp * (3.0 - 2.0 * satClamp);
            float lumLow = clamp((hsl.z - 0.04) / 0.10, 0.0, 1.0);
            float lumHigh = 1.0 - clamp((hsl.z - 0.93) / 0.06, 0.0, 1.0);
            float mask = wS * lumLow * lumHigh;

            if (mask > 0.001) {
                float scaled = mod(max(hsl.x, 0.0), 360.0) / 30.0;
                int idxA = int(floor(scaled));
                if (idxA < 0) idxA = 0;
                if (idxA >= 12) idxA = 0;
                int idxB = idxA + 1;
                if (idxB >= 12) idxB = 0;
                float t = fract(scaled);
                float s = t * t * (3.0 - 2.0 * t);
                vec3 dA = getBandDelta(idxA);
                vec3 dB = getBandDelta(idxB);
                bool actA = (abs(dA.x) > 0.5 || abs(dA.y) > 0.01 || abs(dA.z) > 0.01);
                bool actB = (abs(dB.x) > 0.5 || abs(dB.y) > 0.01 || abs(dB.z) > 0.01);
                float wA = actA ? (1.0 - s) * mask : 0.0;
                float wB = actB ? s * mask : 0.0;
                float wTot = clamp(wA + wB, 0.0, 1.0);
                if (wTot > 0.001) {
                    float lumBell = 4.0 * hsl.z * (1.0 - hsl.z);
                    vec3 acc = rgb * (1.0 - wTot);
                    if (wA > 0.001) {
                        vec3 shA = vec3(
                            mod(hsl.x + dA.x + 360.0, 360.0),
                            clamp(hsl.y * (1.0 + dA.y), 0.0, 1.0),
                            clamp(hsl.z + dA.z * 0.42 * lumBell, 0.0, 1.0)
                        );
                        acc += hsl2rgb(shA) * wA;
                    }
                    if (wB > 0.001) {
                        vec3 shB = vec3(
                            mod(hsl.x + dB.x + 360.0, 360.0),
                            clamp(hsl.y * (1.0 + dB.y), 0.0, 1.0),
                            clamp(hsl.z + dB.z * 0.42 * lumBell, 0.0, 1.0)
                        );
                        acc += hsl2rgb(shB) * wB;
                    }
                    rgb = acc;
                }
            }
        }

        // 5b) Darktable Color Zones 360-degree Spline LUT (Hue vs Hue / Sat / Lum)
        if (uZonesActive > 0.5) {
            vec3 hsl = rgb2hsl(rgb);
            float satClamp = clamp((hsl.y - 0.05) / 0.14, 0.0, 1.0);
            float wS = satClamp * satClamp * (3.0 - 2.0 * satClamp);
            float lumLow = clamp((hsl.z - 0.04) / 0.10, 0.0, 1.0);
            float lumHigh = 1.0 - clamp((hsl.z - 0.93) / 0.06, 0.0, 1.0);
            float zMask = wS * lumLow * lumHigh;
            if (zMask > 0.001) {
                float uPx = mod(max(hsl.x, 0.0), 360.0) / 360.0 * 256.0 + 0.5;
                vec3 rawZ = uZonesLut.eval(vec2(uPx, 0.5)).rgb;
                float zDH = clamp((rawZ.r * 255.0 - 127.0) / 127.0, -1.0, 1.0) * 180.0;
                float zDS = clamp((rawZ.g * 255.0 - 127.0) / 127.0, -1.0, 1.0);
                float zDL = clamp((rawZ.b * 255.0 - 127.0) / 127.0, -1.0, 1.0);
                if (abs(zDH) > 0.4 || abs(zDS) > 0.008 || abs(zDL) > 0.008) {
                    float lumBell = 4.0 * hsl.z * (1.0 - hsl.z);
                    vec3 sh = vec3(
                        mod(hsl.x + zDH + 360.0, 360.0),
                        clamp(hsl.y * (1.0 + zDS), 0.0, 1.0),
                        clamp(hsl.z + zDL * 0.42 * lumBell, 0.0, 1.0)
                    );
                    rgb = mix(rgb, hsl2rgb(sh), zMask);
                }
            }
        }

        // 6) 360-degree Point Color Pipette (4-point asymmetric Hue + S/L parametric mask + Invert/Skin/Uniformity + live mask preview)
        if (uPointActive > 0.5) {
            vec3 hsl = rgb2hsl(rgb);
            float sdh = mod(hsl.x - uTargetHue + 540.0, 360.0) - 180.0;
            float distH = abs(sdh);
            float hW = (sdh >= 0.0) ? uHueBounds.y : uHueBounds.x;
            float hF = max((sdh >= 0.0) ? uHueBounds.w : uHueBounds.z, 0.5);

            float wH = 0.0;
            if (distH <= hW) {
                wH = 1.0;
            } else if (distH <= hW + hF) {
                float t = (distH - hW) / hF;
                wH = 1.0 - t * t * (3.0 - 2.0 * t);
            }

            float sF = max(uSatLumFeather.x, 0.01);
            float sLowT = clamp((hsl.y - uSatLumMask.x) / sF, 0.0, 1.0);
            float wSLow = (uSatLumMask.x <= 0.001) ? 1.0 : (sLowT * sLowT * (3.0 - 2.0 * sLowT));
            float sHighT = clamp((uSatLumMask.y - hsl.y) / sF, 0.0, 1.0);
            float wSHigh = (uSatLumMask.y >= 0.999) ? 1.0 : (sHighT * sHighT * (3.0 - 2.0 * sHighT));
            float wS = wSLow * wSHigh;

            float lF = max(uSatLumFeather.y, 0.01);
            float lLowT = clamp((hsl.z - uSatLumMask.z) / lF, 0.0, 1.0);
            float wLLow = (uSatLumMask.z <= 0.001) ? 1.0 : (lLowT * lLowT * (3.0 - 2.0 * lLowT));
            float lHighT = clamp((uSatLumMask.w - hsl.z) / lF, 0.0, 1.0);
            float wLHigh = (uSatLumMask.w >= 0.999) ? 1.0 : (lHighT * lHighT * (3.0 - 2.0 * lHighT));
            float wL = wLLow * wLHigh;

            float weight = wH * wS * wL;
            if (uPointModifiers.x > 0.5) {
                weight = 1.0 - weight;
            }
            if (uPointModifiers.y > 0.5 && weight > 0.001) {
                float skDH = abs(mod(hsl.x - 22.0 + 540.0, 360.0) - 180.0);
                float skH = (skDH <= 14.0) ? 1.0 : ((skDH <= 24.0) ? (1.0 - smoothstep(14.0, 24.0, skDH)) : 0.0);
                float skS = smoothstep(0.10, 0.22, hsl.y) * (1.0 - smoothstep(0.58, 0.76, hsl.y));
                float skL = smoothstep(0.14, 0.28, hsl.z) * (1.0 - smoothstep(0.78, 0.90, hsl.z));
                weight = weight * (1.0 - skH * skS * skL * 0.92);
            }
            float spatialW = 1.0;
            if (abs(uSpatialMode) > 0.5) {
                vec2 safeDrawS = max(uImageBounds.zw, vec2(1.0, 1.0));
                vec2 uvS = (fragCoord - uImageBounds.xy) / safeDrawS;
                vec2 dS = (uvS - uSpatialMask.xy) * vec2(safeDrawS.x / safeDrawS.y, 1.0);
                float distS = length(dS);
                spatialW = 1.0 - smoothstep(uSpatialMask.z, uSpatialMask.z + max(uSpatialMask.w, 0.01), distS);
                if (uSpatialMode < 0.0) spatialW = 1.0 - spatialW;
            }
            weight *= spatialW;

            vec3 origRgb = rgb;
            if (uMaskPreview > 0.5) {
                float mLuma = dot(origRgb, vec3(0.2126, 0.7152, 0.0722));
                vec3 bg = vec3(mLuma * 0.32);
                vec3 fg = mix(origRgb, vec3(0.18, 0.92, 0.82), 0.18);
                rgb = mix(bg, fg, weight);
            } else {
                if (weight > 0.001 && (abs(uDeltaHue) > 0.01 || abs(uDeltaSat) > 0.005 || abs(uDeltaLum) > 0.005 || uPointModifiers.z > 0.01)) {
                    float effU = (uPointModifiers.x > 0.5) ? 0.0 : uPointModifiers.z;
                    vec3 targetRgb;
                    if (uPerceptualMode > 0.5) {
                        targetRgb = applyOklchShift(rgb, sdh, uDeltaHue, uDeltaSat, uDeltaLum, effU);
                    } else {
                        float lumBell = 4.0 * hsl.z * (1.0 - hsl.z);
                        vec3 shifted = hsl;
                        shifted.x = mod(hsl.x + uDeltaHue - sdh * effU + 360.0, 360.0);
                        shifted.y = clamp(hsl.y * (1.0 + uDeltaSat), 0.0, 1.0);
                        shifted.z = clamp(hsl.z + uDeltaLum * 0.42 * lumBell, 0.0, 1.0);
                        targetRgb = hsl2rgb(shifted);
                    }
                    rgb = mix(rgb, targetRgb, weight);
                }
                if (uColorPop > 0.5) {
                    float popLuma = dot(origRgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = mix(vec3(popLuma), rgb, weight);
                }
                if (uExtraSlotCount >= 1.0) {
                    rgb = applyExtraPointSlot(rgb, uSlot1A, uSlot1B, uSlot1C, uSlot1D, spatialW);
                }
                if (uExtraSlotCount >= 2.0) {
                    rgb = applyExtraPointSlot(rgb, uSlot2A, uSlot2B, uSlot2C, uSlot2D, spatialW);
                }
                if (uExtraSlotCount >= 3.0) {
                    rgb = applyExtraPointSlot(rgb, uSlot3A, uSlot3B, uSlot3C, uSlot3D, spatialW);
                }
            }
        }

        // 7) True Channel-Mixed Monochrome (e.g. Fujifilm Acros B&W)
        if (uMonoMix > 0.004) {
            float mono = clamp(dot(rgb, uBwWeights), 0.0, 1.0);
            rgb = mix(rgb, vec3(mono), clamp(uMonoMix, 0.0, 1.0));
        }

        // 8) 3D .cube LUT trilinear lookup on 1024x32 pixel atlas
        if (uLutIntensity > 0.004) {
            float bScaled = clamp(rgb.b, 0.0, 1.0) * 31.0;
            float b0 = floor(bScaled);
            float b1 = min(b0 + 1.0, 31.0);
            float bf = bScaled - b0;
            float rOff = 0.5 + clamp(rgb.r, 0.0, 1.0) * 31.0;
            float gPx = 0.5 + clamp(rgb.g, 0.0, 1.0) * 31.0;
            vec3 lut0 = uLut.eval(vec2(b0 * 32.0 + rOff, gPx)).rgb;
            vec3 lut1 = uLut.eval(vec2(b1 * 32.0 + rOff, gPx)).rgb;
            rgb = mix(rgb, mix(lut0, lut1, bf), clamp(uLutIntensity, 0.0, 1.0));
        }

        // 9) Cinestill 800T / Aerochrome Optical Halation + Vignette + 35mm Film Grain
        vec2 safeRes = max(uResolution, vec2(1.0, 1.0));
        vec2 uv = fragCoord / safeRes;
        if (uHalation > 0.004) {
            float r1 = max(min(safeRes.x, safeRes.y) * 0.009, 4.0);
            float r2 = r1 * 2.1;
            float hSum = highlightEnergy(uContent.eval(fragCoord + vec2( r1, 0.0)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2(-r1, 0.0)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2(0.0,  r1)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2(0.0, -r1)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2( r2,  r2)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2(-r2,  r2)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2( r2, -r2)).rgb)
                       + highlightEnergy(uContent.eval(fragCoord + vec2(-r2, -r2)).rgb);
            float bloom = clamp((hSum * 0.125) * uHalation * 0.88, 0.0, 0.92);
            vec3 glow = vec3(1.0, 0.25, 0.06) * bloom;
            rgb = vec3(1.0) - (vec3(1.0) - rgb) * (vec3(1.0) - glow);
        }

        if (uVignette > 0.004) {
            float vd = length(uv - vec2(0.5, 0.5));
            float vig = 1.0 - smoothstep(0.26, 0.80, vd) * uVignette * 0.68;
            rgb *= clamp(vig, 0.15, 1.0);
        }

        if (uGrain > 0.004) {
            vec2 gCell = floor(uv * vec2(780.0, 1380.0));
            float n1 = fract(sin(dot(gCell, vec2(12.9898, 78.233))) * 43758.5453);
            float n2 = fract(sin(dot(gCell + vec2(3.1, 7.7), vec2(39.346, 11.135))) * 24634.6345);
            float tri = (n1 + n2) - 1.0;
            float gl = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
            float hiFade = 1.0 - smoothstep(0.80, 1.0, gl) * 0.68;
            float shFade = 0.38 + 0.62 * smoothstep(0.0, 0.12, gl);
            rgb = clamp(rgb + vec3(tri * uGrain * 0.115 * hiFade * shFade), 0.0, 1.0);
        }

        // 10) Live Split-Screen Wipe (Before on left, After on right)
        if (uSplitWipePos > 0.01 && uSplitWipePos < 0.99) {
            if (uv.x < uSplitWipePos) {
                rgb = origSourceRgb;
            }
            if (abs(uv.x - uSplitWipePos) * safeRes.x < 1.8) {
                rgb = mix(rgb, vec3(0.88, 1.0, 0.98), 0.92);
            }
        }

        return vec4(clamp(rgb, 0.0, 1.0), color.a);
    }
"""

@Suppress("UNUSED_PARAMETER")
internal fun updateEditorImageViewShader(
    view: ImageView?,
    config: PhotoEditConfig,
    bypass: Boolean,
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    splitWipePos: Float = -1f,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0
) {
    if (view == null) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            val hasLut = activeLut != null && lutIntensity > 0.004f
            val hasWipe = splitWipePos in 0.01f..0.99f
            val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config.targetedColor, maskPreviewSlotIndex) else config.targetedColor
            val activeMaskPreview = !bypass && activeMaskSlot.isActive && maskPreview
            if (bypass || (!config.hasAnyEdit && !hasLut && !hasWipe && !activeMaskPreview)) {
                view.setRenderEffect(null)
                return
            }
            val shader = RuntimeShader(EDITOR_FULL_SKSL)
            shader.setInputShader("uLut", CubeLutEngine.createAgslLutShader(if (hasLut) activeLut else null))
            val lg = config.lookGrade
            val hasLook = lg.isActive
            val hasCurve = hasLook && lg.toneCurve.isModified
            val hasBandMod = config.colorBands.hasBandModification
            val hasZones = config.colorBands.colorZones.isModified
            shader.setInputShader(
                "uCurveLut",
                if (hasCurve) CurveTextureCache.createAgslCurveShader(lg.toneCurve)
                else CurveTextureCache.DUMMY_CURVE_SHADER
            )
            shader.setInputShader(
                "uZonesLut",
                if (hasZones) ColorZonesTextureCache.createAgslZonesShader(config.colorBands.colorZones)
                else ColorZonesTextureCache.DUMMY_ZONES_SHADER
            )
            val viewW = view.width.coerceAtLeast(1).toFloat()
            val viewH = view.height.coerceAtLeast(1).toFloat()
            shader.setFloatUniform("uResolution", viewW, viewH)
            val dr = view.drawable
            val bmpW = (dr?.intrinsicWidth ?: 0).toFloat()
            val bmpH = (dr?.intrinsicHeight ?: 0).toFloat()
            if (bmpW > 0f && bmpH > 0f) {
                val scale = minOf(viewW / bmpW, viewH / bmpH)
                val drawW = (bmpW * scale).coerceAtLeast(1f)
                val drawH = (bmpH * scale).coerceAtLeast(1f)
                val left = (viewW - drawW) * 0.5f
                val top = (viewH - drawH) * 0.5f
                shader.setFloatUniform("uImageBounds", left, top, drawW, drawH)
            } else {
                shader.setFloatUniform("uImageBounds", 0f, 0f, viewW, viewH)
            }
            val (rG, gG, bG) = computeEditorWbGains(config.kelvin, config.tint)
            val evScale = 2.0f.pow(config.exposureEv)
            val pt = config.targetedColor
            val slot0Src = if (activeMaskPreview) activeMaskSlot else pt
            val hasPoint = pt.hasEffect || activeMaskPreview
            val (lWbR, lWbG, lWbB) = if (hasLook) computeLookWbGains(lg.tempShift, lg.tintShift) else Triple(1f, 1f, 1f)
            val hasSplit = hasLook && lg.hasSplitToning
            val (shR, shG, shB) = if (hasSplit) computeSplitWheelTint(lg.shadowHue, lg.shadowSat) else Triple(0f, 0f, 0f)
            val (midR, midG, midB) = if (hasSplit) computeSplitWheelTint(lg.midtoneHue, lg.midtoneSat) else Triple(0f, 0f, 0f)
            val (hiR, hiG, hiB) = if (hasSplit) computeSplitWheelTint(lg.highlightHue, lg.highlightSat) else Triple(0f, 0f, 0f)

            shader.setFloatUniform("uWbGains", rG, gG, bG)
            shader.setFloatUniform("uExposureScale", evScale)
            shader.setFloatUniform("uContrast", config.contrast)
            shader.setFloatUniform("uSaturation", config.saturation)
            shader.setFloatUniform("uLookActive", if (hasLook) 1.0f else 0.0f)
            shader.setFloatUniform("uLookSharpness", if (hasLook) lg.sharpness else 0.0f)
            shader.setFloatUniform("uClarity", if (hasLook) lg.clarity else 0.0f)
            shader.setFloatUniform("uLookWbGains", lWbR, lWbG, lWbB)
            shader.setFloatUniform("uLookExpScale", if (hasLook) 2.0f.pow(lg.exposureEv) else 1.0f)
            shader.setFloatUniform("uLookContrast", if (hasLook) lg.contrast else 0.0f)
            shader.setFloatUniform("uLookHighlights", if (hasLook) lg.highlights else 0.0f)
            shader.setFloatUniform("uLookShadows", if (hasLook) lg.shadows else 0.0f)
            shader.setFloatUniform("uLookWhites", if (hasLook) lg.whites else 0.0f)
            shader.setFloatUniform("uLookBlacks", if (hasLook) lg.blacks else 0.0f)
            shader.setFloatUniform("uDehaze", if (hasLook) lg.dehaze else 0.0f)
            shader.setFloatUniform("uCurveActive", if (hasCurve) 1.0f else 0.0f)
            shader.setFloatUniform("uLookVibrance", if (hasLook) lg.vibrance else 0.0f)
            shader.setFloatUniform("uLookSat", if (hasLook) lg.saturation else 0.0f)
            shader.setFloatUniform("uSplitActive", if (hasSplit) 1.0f else 0.0f)
            shader.setFloatUniform("uSplitShadow", shR, shG, shB)
            shader.setFloatUniform("uSplitMid", midR, midG, midB)
            shader.setFloatUniform("uSplitHigh", hiR, hiG, hiB)
            shader.setFloatUniform("uMonoMix", if (hasLook) lg.monochromeMix else 0.0f)
            shader.setFloatUniform("uBwWeights", lg.bwWeightR, lg.bwWeightG, lg.bwWeightB)
            shader.setFloatUniform("uHalation", if (hasLook) lg.halation else 0.0f)
            shader.setFloatUniform("uGrain", if (hasLook) lg.grain else 0.0f)
            shader.setFloatUniform("uVignette", if (hasLook) lg.vignette else 0.0f)
            shader.setFloatUniform("uLutIntensity", if (hasLut) lutIntensity.coerceIn(0f, 1f) else 0.0f)
            shader.setFloatUniform("uSplitWipePos", splitWipePos)
            shader.setFloatUniform("uChannelSwap", if (config.channelSwap) 1.0f else 0.0f)
            shader.setFloatUniform("uTargetHue", slot0Src.targetHue)
            shader.setFloatUniform(
                "uHueBounds",
                slot0Src.effectiveHueWidthLow,
                slot0Src.effectiveHueWidthHigh,
                slot0Src.effectiveHueFeatherLow,
                slot0Src.effectiveHueFeatherHigh
            )
            shader.setFloatUniform("uSatLumMask", slot0Src.satMin, slot0Src.satMax, slot0Src.lumMin, slot0Src.lumMax)
            shader.setFloatUniform("uSatLumFeather", slot0Src.satFeather, slot0Src.lumFeather)
            shader.setFloatUniform("uDeltaHue", pt.deltaHue)
            shader.setFloatUniform("uDeltaSat", pt.deltaSat)
            shader.setFloatUniform("uDeltaLum", pt.deltaLum)
            shader.setFloatUniform("uColorPop", if (pt.colorPop) 1.0f else 0.0f)
            shader.setFloatUniform("uMaskPreview", if (activeMaskPreview) 1.0f else 0.0f)
            shader.setFloatUniform(
                "uPointModifiers",
                if (slot0Src.invertMask) 1.0f else 0.0f,
                if (slot0Src.skinProtect) 1.0f else 0.0f,
                slot0Src.uniformity.coerceIn(0f, 1f)
            )
            shader.setFloatUniform("uPerceptualMode", if (pt.perceptualMode) 1.0f else 0.0f)
            shader.setFloatUniform(
                "uSpatialMask",
                pt.spatialCenterX,
                pt.spatialCenterY,
                pt.spatialRadius,
                pt.spatialFeather
            )
            shader.setFloatUniform(
                "uSpatialMode",
                if (!pt.spatialEnabled) 0.0f else if (pt.spatialInvert) -1.0f else 1.0f
            )
            val extras = pt.extraSlots
            shader.setFloatUniform("uExtraSlotCount", extras.size.coerceAtMost(3).toFloat())
            fun bindExtraSlot(idx: Int, name: String) {
                val s = extras.getOrNull(idx)
                if (s != null && s.isActive) {
                    shader.setFloatUniform("${name}A", s.targetHue, s.deltaHue, s.deltaSat, s.deltaLum)
                    shader.setFloatUniform("${name}B", s.effectiveHueWidthLow, s.effectiveHueWidthHigh, s.effectiveHueFeatherLow, s.effectiveHueFeatherHigh)
                    shader.setFloatUniform("${name}C", s.satMin, s.satMax, s.lumMin, s.lumMax)
                    shader.setFloatUniform("${name}D", s.satFeather, s.lumFeather, MultiSlotColorHelper.packSlotFlags(s), s.uniformity.coerceIn(0f, 1f))
                } else {
                    shader.setFloatUniform("${name}A", 0f, 0f, 0f, 0f)
                    shader.setFloatUniform("${name}B", 22f, 22f, 18f, 18f)
                    shader.setFloatUniform("${name}C", 0.06f, 1f, 0.04f, 0.99f)
                    shader.setFloatUniform("${name}D", 0.14f, 0.10f, 0f, 0f)
                }
            }
            bindExtraSlot(0, "uSlot1")
            bindExtraSlot(1, "uSlot2")
            bindExtraSlot(2, "uSlot3")
            shader.setFloatUniform("uPointActive", if (hasPoint) 1.0f else 0.0f)
            shader.setFloatUniform("uBandsActive", if (hasBandMod) 1.0f else 0.0f)
            shader.setFloatUniform("uZonesActive", if (hasZones) 1.0f else 0.0f)

            val b = config.colorBands.bands
            fun bd(idx: Int) = b.getOrElse(idx) { BandHslAdjustment() }
            shader.setFloatUniform("uBandHueA", bd(0).deltaHue, bd(1).deltaHue, bd(2).deltaHue, bd(3).deltaHue)
            shader.setFloatUniform("uBandHueB", bd(4).deltaHue, bd(5).deltaHue, bd(6).deltaHue, bd(7).deltaHue)
            shader.setFloatUniform("uBandHueC", bd(8).deltaHue, bd(9).deltaHue, bd(10).deltaHue, bd(11).deltaHue)
            shader.setFloatUniform("uBandSatA", bd(0).deltaSat, bd(1).deltaSat, bd(2).deltaSat, bd(3).deltaSat)
            shader.setFloatUniform("uBandSatB", bd(4).deltaSat, bd(5).deltaSat, bd(6).deltaSat, bd(7).deltaSat)
            shader.setFloatUniform("uBandSatC", bd(8).deltaSat, bd(9).deltaSat, bd(10).deltaSat, bd(11).deltaSat)
            shader.setFloatUniform("uBandLumA", bd(0).deltaLum, bd(1).deltaLum, bd(2).deltaLum, bd(3).deltaLum)
            shader.setFloatUniform("uBandLumB", bd(4).deltaLum, bd(5).deltaLum, bd(6).deltaLum, bd(7).deltaLum)
            shader.setFloatUniform("uBandLumC", bd(8).deltaLum, bd(9).deltaLum, bd(10).deltaLum, bd(11).deltaLum)

            view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "uContent"))
        } catch (e: Throwable) {
            Log.e("PhotoEditor", "AGSL RenderEffect failed", e)
        }
    }
}

internal fun applyFullPhotoEditToBitmap(
    source: Bitmap,
    config: PhotoEditConfig,
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    bakeDateStamp: Boolean = true,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0
): Bitmap {
    val work = source.copy(Bitmap.Config.ARGB_8888, true)
    val hasLut = activeLut != null && lutIntensity > 0.004f
    val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config.targetedColor, maskPreviewSlotIndex) else config.targetedColor
    val activeMaskPreview = activeMaskSlot.isActive && maskPreview
    if (!config.hasAnyEdit && !hasLut && !config.lookGrade.dateStampEnabled && !activeMaskPreview) return work

    val (rG, gG, bG) = computeEditorWbGains(config.kelvin, config.tint)
    val evScale = 2.0f.pow(config.exposureEv)
    val rMul = rG * evScale
    val gMul = gG * evScale
    val bMul = bG * evScale
    val doWbExp = abs(rMul - 1f) > 0.004f || abs(gMul - 1f) > 0.004f || abs(bMul - 1f) > 0.004f
    val doContrast = abs(config.contrast - 1f) > 0.005f
    val doSat = abs(config.saturation - 1f) > 0.005f

    // Precompute fast 256-entry perceptual S-curve LUT for crisp export speed
    val contrastLut = if (doContrast) {
        IntArray(256) { idx ->
            val x = idx / 255f
            val y = if (x <= 0.5f) {
                0.5f * (2f * x).coerceAtLeast(0.00001f).pow(config.contrast)
            } else {
                1.0f - 0.5f * (2f * (1f - x)).coerceAtLeast(0.00001f).pow(config.contrast)
            }
            (y * 255f).roundToInt().coerceIn(0, 255)
        }
    } else null

    val w = work.width
    val h = work.height
    val stripHeight = 256.coerceAtMost(h)
    val rowBuf = IntArray(w * stripHeight)

    if (doWbExp || doContrast || doSat) {
        var y = 0
        while (y < h) {
            val rows = minOf(stripHeight, h - y)
            work.getPixels(rowBuf, 0, w, 0, y, w, rows)
            val count = w * rows
            for (i in 0 until count) {
                val px = rowBuf[i]
                val a = px and -0x1000000
                var r = (px ushr 16) and 0xFF
                var g = (px ushr 8) and 0xFF
                var b = px and 0xFF

                if (doWbExp) {
                    r = (r * rMul).roundToInt().coerceIn(0, 255)
                    g = (g * gMul).roundToInt().coerceIn(0, 255)
                    b = (b * bMul).roundToInt().coerceIn(0, 255)
                }
                if (contrastLut != null) {
                    r = contrastLut[r]
                    g = contrastLut[g]
                    b = contrastLut[b]
                }
                if (doSat) {
                    val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    r = (luma + (r - luma) * config.saturation).roundToInt().coerceIn(0, 255)
                    g = (luma + (g - luma) * config.saturation).roundToInt().coerceIn(0, 255)
                    b = (luma + (b - luma) * config.saturation).roundToInt().coerceIn(0, 255)
                }
                rowBuf[i] = a or (r shl 16) or (g shl 8) or b
            }
            work.setPixels(rowBuf, 0, w, 0, y, w, rows)
            y += rows
        }
    }

    return applyTargetedHslToBitmap(
        bitmap = work,
        config = config.targetedColor,
        colorBands = config.colorBands,
        channelSwap = config.channelSwap,
        lookGrade = config.lookGrade,
        activeLut = activeLut,
        lutIntensity = lutIntensity,
        bakeDateStamp = bakeDateStamp,
        maskPreview = activeMaskPreview,
        maskPreviewSlotIndex = maskPreviewSlotIndex
    )
}

internal fun decodeUprightBitmapFromUri(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
    return try {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        while (longEdge / (sample * 2) >= maxEdge) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
        } else {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return decoded
        }
        val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (transformed !== decoded) decoded.recycle()
        transformed
    } catch (e: Throwable) {
        Log.e("PhotoEditor", "Failed to decode URI: $uri", e)
        null
    }
}

private fun readShortExifCaption(context: Context, uri: Uri, peakNm: Int, w: Int, h: Int): String {
    val parts = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.getAttribute("FNumber")?.toDoubleOrNull()?.let { f ->
                    if (f > 0.0) parts.add("f/${String.format(Locale.US, "%.1f", f)}")
                }
                exif.getAttribute("ExposureTime")?.toDoubleOrNull()?.let { exp ->
                    if (exp > 0.0) {
                        val s = if (exp >= 1.0) "${String.format(Locale.US, "%.1f", exp)}s"
                        else "1/${(1.0 / exp).roundToInt().coerceAtLeast(1)}s"
                        parts.add(s)
                    }
                }
                exif.getAttribute("ISOSpeedRatings")?.trim()?.takeIf { it.isNotEmpty() }?.let { iso ->
                    parts.add("ISO $iso")
                }
            }
        } catch (_: Throwable) {}
    }
    if (parts.isEmpty()) {
        parts.add("${w}×${h}")
    }
    parts.add("λ ${peakNm}nm")
    return parts.joinToString("  ·  ")
}

private fun buildExportRightLabel(
    context: Context,
    config: PhotoEditConfig,
    activePresetName: String?,
    fallbackMeta: String
): String {
    val tc = config.targetedColor
    return when {
        tc.hasEffect -> {
            val shiftedHue = normalizedHue(tc.targetHue + tc.deltaHue)
            val hasHueShift = abs(tc.deltaHue) > 1.5f
            val isDesat = tc.deltaSat <= -0.85f
            when {
                tc.colorPop && hasHueShift && !isDesat ->
                    "${context.getString(R.string.color_pop_label)} · ${getHueName(context, shiftedHue)}"
                tc.colorPop ->
                    "${context.getString(R.string.color_pop_label)} · ${getHueName(context, tc.targetHue)}"
                isDesat ->
                    "${getHueName(context, tc.targetHue)} → ${context.getString(R.string.color_table_desaturate)}"
                hasHueShift ->
                    "${getHueName(context, tc.targetHue)} → ${getHueName(context, shiftedHue)}"
                else -> fallbackMeta
            }
        }
        !activePresetName.isNullOrBlank() -> activePresetName
        else -> fallbackMeta
    }
}

private fun drawTransformationDots(
    canvas: AndroidCanvas,
    tc: TargetedColorConfig,
    rightX: Float,
    centerY: Float,
    radius: Float,
    lightBackground: Boolean
): Float {
    if (!tc.hasEffect) return rightX
    val hasShift = abs(tc.deltaHue) > 1.5f || tc.deltaSat <= -0.85f
    val strokeColor = if (lightBackground) AndroidColor.rgb(220, 224, 232) else AndroidColor.argb(215, 255, 255, 255)
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (radius * 0.22f).coerceAtLeast(1.2f)
        color = strokeColor
    }

    var cursorX = rightX
    if (hasShift) {
        val targetColorInt = if (tc.deltaSat <= -0.85f) {
            AndroidColor.rgb(185, 194, 208)
        } else {
            val shiftedHue = normalizedHue(tc.targetHue + tc.deltaHue)
            val lum = (0.50f + tc.deltaLum * 0.45f).coerceIn(0.24f, 0.80f)
            hslToArgbInt(shiftedHue, 0.92f, lum)
        }
        cursorX -= radius
        dotPaint.color = targetColorInt
        canvas.drawCircle(cursorX, centerY, radius, dotPaint)
        canvas.drawCircle(cursorX, centerY, radius, ringPaint)

        // Small connector line between source and target dots
        val gap = radius * 0.95f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lightBackground) AndroidColor.rgb(130, 136, 148) else AndroidColor.argb(175, 255, 255, 255)
            strokeWidth = (radius * 0.22f).coerceAtLeast(1.2f)
            strokeCap = Paint.Cap.ROUND
        }
        val lineEndX = cursorX - radius - radius * 0.35f
        val lineStartX = lineEndX - gap
        canvas.drawLine(lineStartX, centerY, lineEndX, centerY, linePaint)

        cursorX = lineStartX - radius * 0.35f - radius
        dotPaint.color = tc.previewColorInt
        canvas.drawCircle(cursorX, centerY, radius, dotPaint)
        canvas.drawCircle(cursorX, centerY, radius, ringPaint)
        cursorX -= radius + radius * 1.15f
    } else {
        // Color Pop on original hue: single vibrant dot with outer accent halo
        cursorX -= radius
        dotPaint.color = tc.previewColorInt
        canvas.drawCircle(cursorX, centerY, radius, dotPaint)
        canvas.drawCircle(cursorX, centerY, radius, ringPaint)
        cursorX -= radius + radius * 1.15f
    }
    return cursorX
}

private fun drawCornerBadgePill(
    canvas: AndroidCanvas,
    text: String,
    anchorX: Float,
    anchorY: Float,
    alignRight: Boolean,
    textSizePx: Float,
    bgColor: Int,
    textColor: Int,
    borderColor: Int
) {
    val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = textSizePx
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.08f
    }
    val textW = txtPaint.measureText(text)
    val padH = textSizePx * 0.85f
    val padV = textSizePx * 0.44f
    val pillW = textW + padH * 2f
    val pillH = textSizePx + padV * 2f
    val left = if (alignRight) anchorX - pillW else anchorX
    val rect = RectF(left, anchorY, left + pillW, anchorY + pillH)
    val corner = pillH * 0.5f

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = (textSizePx * 0.08f).coerceAtLeast(1.2f)
    }
    canvas.drawRoundRect(rect, corner, corner, bgPaint)
    canvas.drawRoundRect(rect, corner, corner, strokePaint)

    val fm = txtPaint.fontMetrics
    val textY = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
    canvas.drawText(text, rect.left + padH, textY, txtPaint)
}

private fun drawBitmapRounded(
    canvas: AndroidCanvas,
    bmp: Bitmap,
    dst: RectF,
    cornerRadius: Float,
    borderColor: Int
) {
    val path = Path().apply { addRoundRect(dst, cornerRadius, cornerRadius, Path.Direction.CW) }
    val saveCount = canvas.save()
    canvas.clipPath(path)
    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(bmp, null, dst, bmpPaint)
    canvas.restoreToCount(saveCount)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = (cornerRadius * 0.07f).coerceIn(1.2f, 3.0f)
    }
    canvas.drawRoundRect(dst, cornerRadius, cornerRadius, borderPaint)
}

private fun applyGalleryFilmFrame(
    source: Bitmap,
    metaRight: String,
    lookLabel: String? = null,
    targetedColor: TargetedColorConfig = TargetedColorConfig()
): Bitmap {
    val shortEdge = minOf(source.width, source.height).coerceAtLeast(100)
    val padSide = (shortEdge * 0.036f).roundToInt().coerceAtLeast(14)
    val padBottom = (shortEdge * 0.118f).roundToInt().coerceAtLeast(44)
    val outW = source.width + padSide * 2
    val outH = source.height + padSide + padBottom
    val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(framed)
    canvas.drawColor(AndroidColor.rgb(248, 248, 246))

    // Subtle crisp inner hairline around photo
    val photoRect = RectF(
        padSide.toFloat(),
        padSide.toFloat(),
        (padSide + source.width).toFloat(),
        (padSide + source.height).toFloat()
    )
    canvas.drawBitmap(source, null, photoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(26, 15, 23, 42)
        style = Paint.Style.STROKE
        strokeWidth = (shortEdge * 0.0018f).coerceAtLeast(1f)
    }
    canvas.drawRect(photoRect, hairlinePaint)

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(22, 24, 30)
        textSize = (padBottom * 0.27f).coerceIn(12f, 66f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.16f
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(92, 99, 112)
        textSize = (padBottom * 0.20f).coerceIn(10f, 48f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(108, 114, 126)
        textSize = (padBottom * 0.19f).coerceIn(9.5f, 46f)
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.RIGHT
    }

    val footerCenterY = (source.height + padSide) + padBottom * 0.52f
    val fmBrand = brandPaint.fontMetrics
    val brandY = footerCenterY - (fmBrand.ascent + fmBrand.descent) * 0.5f
    canvas.drawText("SPECTRAS", padSide.toFloat(), brandY, brandPaint)

    val brandWidth = brandPaint.measureText("SPECTRAS")
    if (!lookLabel.isNullOrBlank()) {
        val fmSub = subPaint.fontMetrics
        val subY = footerCenterY - (fmSub.ascent + fmSub.descent) * 0.5f
        canvas.drawText("  ·  $lookLabel", padSide + brandWidth, subY, subPaint)
    }

    val fmMeta = metaPaint.fontMetrics
    val metaY = footerCenterY - (fmMeta.ascent + fmMeta.descent) * 0.5f
    val rightEdge = (outW - padSide).toFloat()
    val dotRadius = (padBottom * 0.11f).coerceIn(5f, 20f)
    if (targetedColor.hasEffect) {
        val metaW = metaPaint.measureText(metaRight)
        canvas.drawText(metaRight, rightEdge, metaY, metaPaint)
        val dotAnchor = rightEdge - metaW - dotRadius * 1.5f
        if (dotAnchor > padSide + brandWidth + dotRadius * 4f) {
            drawTransformationDots(canvas, targetedColor, dotAnchor, footerCenterY, dotRadius, lightBackground = true)
        }
    } else {
        canvas.drawText(metaRight, rightEdge, metaY, metaPaint)
    }
    return framed
}

private fun applyBeforeAfterSplitCard(
    original: Bitmap,
    graded: Bitmap,
    beforeLabel: String,
    afterLabel: String,
    rightCaption: String,
    targetedColor: TargetedColorConfig
): Bitmap {
    val w = graded.width
    val h = graded.height
    val shortEdge = minOf(w, h).coerceAtLeast(100)
    val pad = (shortEdge * 0.026f).roundToInt().coerceAtLeast(10)
    val footerH = (shortEdge * 0.105f).roundToInt().coerceAtLeast(40)
    val outW = w + pad * 2
    val outH = h + pad + footerH
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(AndroidColor.rgb(11, 14, 20))

    val photoRect = RectF(pad.toFloat(), pad.toFloat(), (pad + w).toFloat(), (pad + h).toFloat())
    val cornerR = (shortEdge * 0.024f).coerceIn(8f, 38f)
    val splitX = photoRect.centerX()
    val clipPath = Path().apply { addRoundRect(photoRect, cornerR, cornerR, Path.Direction.CW) }
    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Left 50%: Original
    val saveL = canvas.save()
    canvas.clipPath(clipPath)
    canvas.clipRect(photoRect.left, photoRect.top, splitX, photoRect.bottom)
    canvas.drawBitmap(original, null, photoRect, bmpPaint)
    canvas.restoreToCount(saveL)

    // Right 50%: SpectraS Graded
    val saveR = canvas.save()
    canvas.clipPath(clipPath)
    canvas.clipRect(splitX, photoRect.top, photoRect.right, photoRect.bottom)
    canvas.drawBitmap(graded, null, photoRect, bmpPaint)
    canvas.restoreToCount(saveR)

    // Subtle outer border around photo
    val frameBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(60, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = (shortEdge * 0.002f).coerceIn(1.2f, 3.0f)
    }
    canvas.drawRoundRect(photoRect, cornerR, cornerR, frameBorder)

    // Crisp center split line + handle badge
    val lineStroke = (shortEdge * 0.0038f).coerceIn(2f, 6f)
    val shadowLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(125, 0, 0, 0)
        strokeWidth = lineStroke * 2.1f
    }
    val whiteLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        strokeWidth = lineStroke
    }
    canvas.drawLine(splitX, photoRect.top, splitX, photoRect.bottom, shadowLine)
    canvas.drawLine(splitX, photoRect.top, splitX, photoRect.bottom, whiteLine)

    val handleR = (shortEdge * 0.029f).coerceIn(12f, 44f)
    val handleCy = photoRect.centerY()
    canvas.drawCircle(
        splitX,
        handleCy,
        handleR,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(210, 11, 14, 20) }
    )
    canvas.drawCircle(
        splitX,
        handleCy,
        handleR,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.STROKE
            strokeWidth = (lineStroke * 0.85f).coerceAtLeast(1.8f)
        }
    )
    val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = (handleR * 0.14f).coerceAtLeast(1.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val ch = handleR * 0.28f
    val co = handleR * 0.24f
    val leftArrow = Path().apply {
        moveTo(splitX - co, handleCy - ch)
        lineTo(splitX - co - ch * 0.85f, handleCy)
        lineTo(splitX - co, handleCy + ch)
    }
    val rightArrow = Path().apply {
        moveTo(splitX + co, handleCy - ch)
        lineTo(splitX + co + ch * 0.85f, handleCy)
        lineTo(splitX + co, handleCy + ch)
    }
    canvas.drawPath(leftArrow, chevronPaint)
    canvas.drawPath(rightArrow, chevronPaint)

    // BEFORE & AFTER corner pills
    val badgeInset = (shortEdge * 0.026f).coerceIn(10f, 38f)
    val badgeTextSize = (shortEdge * 0.026f).coerceIn(11f, 36f)
    drawCornerBadgePill(
        canvas = canvas,
        text = beforeLabel.uppercase(Locale.getDefault()),
        anchorX = photoRect.left + badgeInset,
        anchorY = photoRect.top + badgeInset,
        alignRight = false,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(185, 8, 11, 17),
        textColor = AndroidColor.rgb(226, 232, 240),
        borderColor = AndroidColor.argb(95, 255, 255, 255)
    )
    drawCornerBadgePill(
        canvas = canvas,
        text = afterLabel.uppercase(Locale.getDefault()),
        anchorX = photoRect.right - badgeInset,
        anchorY = photoRect.top + badgeInset,
        alignRight = true,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(225, 45, 212, 191),
        textColor = AndroidColor.rgb(7, 14, 18),
        borderColor = AndroidColor.argb(220, 255, 255, 255)
    )

    // Footer bar: SPECTRAS + Color Swap dots / Caption
    val footerCy = photoRect.bottom + footerH * 0.52f
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = (footerH * 0.29f).coerceIn(12f, 54f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.15f
    }
    val fmBrand = brandPaint.fontMetrics
    canvas.drawText("SPECTRAS", pad.toFloat(), footerCy - (fmBrand.ascent + fmBrand.descent) * 0.5f, brandPaint)

    val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(190, 204, 222)
        textSize = (footerH * 0.24f).coerceIn(10.5f, 44f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    val fmCap = capPaint.fontMetrics
    val capRight = (outW - pad).toFloat()
    canvas.drawText(rightCaption, capRight, footerCy - (fmCap.ascent + fmCap.descent) * 0.5f, capPaint)
    val dotR = (footerH * 0.12f).coerceIn(5f, 18f)
    val dotAnchor = capRight - capPaint.measureText(rightCaption) - dotR * 1.4f
    if (targetedColor.hasEffect && dotAnchor > pad + brandPaint.measureText("SPECTRAS") + dotR * 4f) {
        drawTransformationDots(canvas, targetedColor, dotAnchor, footerCy, dotR, lightBackground = false)
    }

    return out
}

private fun applyBeforeAfterCollageCard(
    original: Bitmap,
    graded: Bitmap,
    beforeLabel: String,
    afterLabel: String,
    rightCaption: String,
    targetedColor: TargetedColorConfig
): Bitmap {
    val w = graded.width
    val h = graded.height
    val stackVertical = w > h * 1.15f
    val shortEdge = minOf(w, h).coerceAtLeast(100)
    val pad = (shortEdge * 0.032f).roundToInt().coerceAtLeast(10)
    val gap = (shortEdge * 0.024f).roundToInt().coerceAtLeast(8)
    val footerH = (shortEdge * 0.115f).roundToInt().coerceAtLeast(42)

    val outW = if (stackVertical) w + pad * 2 else w * 2 + pad * 2 + gap
    val outH = if (stackVertical) h * 2 + pad + gap + footerH else h + pad + footerH
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(AndroidColor.rgb(11, 14, 20))

    val rectBefore = RectF(pad.toFloat(), pad.toFloat(), (pad + w).toFloat(), (pad + h).toFloat())
    val rectAfter = if (stackVertical) {
        RectF(pad.toFloat(), (pad + h + gap).toFloat(), (pad + w).toFloat(), (pad + h * 2 + gap).toFloat())
    } else {
        RectF((pad + w + gap).toFloat(), pad.toFloat(), (pad + w * 2 + gap).toFloat(), (pad + h).toFloat())
    }
    val cornerR = (shortEdge * 0.026f).coerceIn(8f, 36f)
    val borderColor = AndroidColor.argb(55, 255, 255, 255)
    drawBitmapRounded(canvas, original, rectBefore, cornerR, borderColor)
    drawBitmapRounded(canvas, graded, rectAfter, cornerR, AndroidColor.argb(120, 45, 212, 191))

    val badgeInset = (shortEdge * 0.026f).coerceIn(8f, 34f)
    val badgeTextSize = (shortEdge * 0.030f).coerceIn(10f, 34f)
    drawCornerBadgePill(
        canvas = canvas,
        text = beforeLabel.uppercase(Locale.getDefault()),
        anchorX = rectBefore.left + badgeInset,
        anchorY = rectBefore.top + badgeInset,
        alignRight = false,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(190, 8, 11, 17),
        textColor = AndroidColor.rgb(226, 232, 240),
        borderColor = AndroidColor.argb(95, 255, 255, 255)
    )
    drawCornerBadgePill(
        canvas = canvas,
        text = afterLabel.uppercase(Locale.getDefault()),
        anchorX = rectAfter.left + badgeInset,
        anchorY = rectAfter.top + badgeInset,
        alignRight = false,
        textSizePx = badgeTextSize,
        bgColor = AndroidColor.argb(230, 45, 212, 191),
        textColor = AndroidColor.rgb(7, 14, 18),
        borderColor = AndroidColor.argb(220, 255, 255, 255)
    )

    // Footer bar
    val footerTop = rectAfter.bottom
    val footerCy = footerTop + footerH * 0.52f
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = (footerH * 0.30f).coerceIn(12f, 56f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        letterSpacing = 0.16f
    }
    val fmBrand = brandPaint.fontMetrics
    canvas.drawText("SPECTRAS", pad.toFloat(), footerCy - (fmBrand.ascent + fmBrand.descent) * 0.5f, brandPaint)

    val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(190, 204, 222)
        textSize = (footerH * 0.25f).coerceIn(10.5f, 46f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    val fmCap = capPaint.fontMetrics
    val capRight = (outW - pad).toFloat()
    canvas.drawText(rightCaption, capRight, footerCy - (fmCap.ascent + fmCap.descent) * 0.5f, capPaint)
    val dotR = (footerH * 0.12f).coerceIn(5f, 18f)
    val dotAnchor = capRight - capPaint.measureText(rightCaption) - dotR * 1.4f
    if (targetedColor.hasEffect && dotAnchor > pad + brandPaint.measureText("SPECTRAS") + dotR * 4f) {
        drawTransformationDots(canvas, targetedColor, dotAnchor, footerCy, dotR, lightBackground = false)
    }

    return out
}

internal fun buildExportStyleBitmap(
    context: Context,
    original: Bitmap,
    graded: Bitmap,
    style: ExportLayoutStyle,
    config: PhotoEditConfig,
    activePresetName: String?,
    metaCaption: String
): Bitmap {
    val beforeLabel = context.getString(R.string.export_badge_before)
    val afterLabel = context.getString(R.string.export_badge_after)
    val rightLabel = buildExportRightLabel(context, config, activePresetName, metaCaption)
    return when (style) {
        ExportLayoutStyle.ORIGINAL -> graded
        ExportLayoutStyle.FILM_FRAME -> applyGalleryFilmFrame(
            source = graded,
            metaRight = metaCaption,
            lookLabel = if (config.targetedColor.hasEffect) rightLabel else activePresetName,
            targetedColor = config.targetedColor
        )
        ExportLayoutStyle.BEFORE_AFTER -> applyBeforeAfterSplitCard(
            original = original,
            graded = graded,
            beforeLabel = beforeLabel,
            afterLabel = afterLabel,
            rightCaption = rightLabel,
            targetedColor = config.targetedColor
        )
        ExportLayoutStyle.SIDE_BY_SIDE -> applyBeforeAfterCollageCard(
            original = original,
            graded = graded,
            beforeLabel = beforeLabel,
            afterLabel = afterLabel,
            rightCaption = rightLabel,
            targetedColor = config.targetedColor
        )
        ExportLayoutStyle.QR_RECIPE_CARD -> PresetQrRecipeEngine.renderQrRecipeCardBitmap(
            context = context,
            gradedPhoto = graded,
            preset = CameraPreset(
                name = activePresetName ?: "SpectraS",
                kelvin = config.kelvin,
                tint = config.tint,
                contrast = config.contrast,
                saturation = config.saturation,
                channelSwap = config.channelSwap,
                colorBands = config.colorBands,
                lookGrade = config.lookGrade,
                targetedColor = config.targetedColor
            ),
            metaCaption = metaCaption
        )
    }
}

private fun computePhotoSpotWb(bitmap: Bitmap, cx: Int, cy: Int): Pair<Float, Float> {
    var sumR = 0.0
    var sumG = 0.0
    var sumB = 0.0
    var count = 0
    val radius = 10
    val x0 = (cx - radius).coerceIn(0, bitmap.width - 1)
    val x1 = (cx + radius).coerceIn(0, bitmap.width - 1)
    val y0 = (cy - radius).coerceIn(0, bitmap.height - 1)
    val y1 = (cy + radius).coerceIn(0, bitmap.height - 1)
    for (y in y0..y1) {
        for (x in x0..x1) {
            val c = bitmap[x, y]
            sumR += AndroidColor.red(c)
            sumG += AndroidColor.green(c)
            sumB += AndroidColor.blue(c)
            count++
        }
    }
    if (count == 0) return 5500f to 0f
    val mr = (sumR / count).toFloat().coerceAtLeast(8f)
    val mg = (sumG / count).toFloat().coerceAtLeast(8f)
    val mb = (sumB / count).toFloat().coerceAtLeast(8f)

    // Solve temp such that mr*(1 + 0.42*temp) ~= mb*(1 - 0.42*temp)
    val temp = (((mb - mr) / (mr + mb).coerceAtLeast(1f)) / 0.42f).coerceIn(-0.85f, 0.95f)
    val kelvin = (5500f + temp * 4500f).coerceIn(1500f, 10000f)

    val rbAvg = (mr * (1f + temp * 0.42f) + mb * (1f - temp * 0.42f)) * 0.5f
    val tintRatio = ((mg - rbAvg) / (mg + rbAvg).coerceAtLeast(1f)) / 0.30f
    val tint = (tintRatio * 100f).coerceIn(-100f, 100f)
    return kelvin to tint
}

private fun computePhotoAutoWb(bitmap: Bitmap): Pair<Float, Float> {
    var sumR = 0.0
    var sumG = 0.0
    var sumB = 0.0
    var count = 0
    val stepX = maxOf(1, bitmap.width / 32)
    val stepY = maxOf(1, bitmap.height / 32)
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val c = bitmap[x, y]
            val r = AndroidColor.red(c)
            val g = AndroidColor.green(c)
            val b = AndroidColor.blue(c)
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            if (luma in 35f..235f) {
                sumR += r
                sumG += g
                sumB += b
                count++
            }
            x += stepX
        }
        y += stepY
    }
    if (count == 0) return 5500f to 0f
    val mr = (sumR / count).toFloat().coerceAtLeast(8f)
    val mg = (sumG / count).toFloat().coerceAtLeast(8f)
    val mb = (sumB / count).toFloat().coerceAtLeast(8f)
    val temp = ((((mb - mr) / (mr + mb).coerceAtLeast(1f)) / 0.42f) * 0.72f).coerceIn(-0.65f, 0.65f)
    val kelvin = (5500f + temp * 4500f).coerceIn(2200f, 9200f)
    val rbAvg = (mr * (1f + temp * 0.42f) + mb * (1f - temp * 0.42f)) * 0.5f
    val tint = ((((mg - rbAvg) / (mg + rbAvg).coerceAtLeast(1f)) / 0.30f) * 70f).coerceIn(-60f, 60f)
    return kelvin to tint
}

private fun computePhotoAutoContrast(bitmap: Bitmap): Float {
    val hist = IntArray(256)
    var total = 0
    val stepX = maxOf(1, bitmap.width / 36)
    val stepY = maxOf(1, bitmap.height / 36)
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val c = bitmap[x, y]
            val luma = (0.299f * AndroidColor.red(c) + 0.587f * AndroidColor.green(c) + 0.114f * AndroidColor.blue(c)).roundToInt()
            hist[luma.coerceIn(0, 255)]++
            total++
            x += stepX
        }
        y += stepY
    }
    if (total == 0) return 1.0f
    val lowCut = (total * 0.008f).roundToInt()
    val highCut = (total * 0.992f).roundToInt()
    var acc = 0
    var pLow = 0
    var pHigh = 255
    for (i in 0 until 256) {
        acc += hist[i]
        if (acc >= lowCut && pLow == 0) pLow = i
        if (acc >= highCut) {
            pHigh = i
            break
        }
    }
    val span = (pHigh - pLow).coerceAtLeast(20)
    return when {
        span < 110 -> 1.24f
        span < 150 -> 1.15f
        span < 185 -> 1.08f
        span > 230 -> 0.95f
        else -> 1.02f
    }
}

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
    onVideoSaved: (Uri) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val appLocale = remember { Locale.getDefault() }

    var currentUri by remember { mutableStateOf(initialUri) }
    var usingSamplePhoto by remember { mutableStateOf(false) }
    var rawSourcePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourcePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var smallSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fallbackRenderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageViewRef by remember { mutableStateOf<ImageView?>(null) }

    var cropConfig by remember { mutableStateOf(StudioCropConfig()) }
    var showCropDialog by remember { mutableStateOf(false) }
    var activeLut by remember { mutableStateOf<CubeLutData?>(null) }
    var lutIntensity by remember { mutableFloatStateOf(1f) }
    var splitWipeActive by remember { mutableStateOf(false) }
    var splitWipePos by remember { mutableFloatStateOf(0.50f) }

    var isVideoMedia by remember { mutableStateOf(false) }
    var studioVideoMeta by remember { mutableStateOf<StudioVideoMeta?>(null) }
    val videoGlRenderer = remember { PreTiramisuGlPreviewRenderer() }
    var videoMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isVideoPlaying by remember { mutableStateOf(true) }
    var isVideoMuted by remember { mutableStateOf(false) }
    var isExportingVideo by remember { mutableStateOf(false) }
    var videoExportProgress by remember { mutableFloatStateOf(0f) }
    var videoCurrentMs by remember { mutableLongStateOf(0L) }
    var videoTrimStartMs by remember { mutableLongStateOf(0L) }
    var videoTrimEndMs by remember { mutableLongStateOf(0L) }
    var videoExportCancelFlag by remember { mutableStateOf<AtomicBoolean?>(null) }
    var isCancellingVideoExport by remember { mutableStateOf(false) }

    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var canvasPan by remember { mutableStateOf(Offset.Zero) }

    var isBatchExporting by remember { mutableStateOf(false) }
    var batchCompleted by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }

    var isLoadingPhoto by remember { mutableStateOf(false) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var editConfig by remember { mutableStateOf(PhotoEditConfig()) }
    var activeTab by remember {
        mutableStateOf(if (experienceMode == ExperienceMode.COLOR_SWAP) EditorTab.COLOR else EditorTab.LOOKS)
    }
    var activeWbSubSlider by remember { mutableStateOf(WbSubSlider.KELVIN) }
    var colorPanelMode by remember {
        mutableStateOf(if (experienceMode == ExperienceMode.COLOR_SWAP) ColorPanelMode.PIPET else ColorPanelMode.GENEL)
    }
    var activeColorSubSlider by remember { mutableStateOf(ColorSubSlider.DOYGUNLUK) }
    var selectedColorBands by remember { mutableStateOf(setOf(ColorBand.RED)) }
    var isMultiBandMode by remember { mutableStateOf(false) }
    var activeBandSubSlider by remember { mutableStateOf(PointColorSubSlider.TON) }
    var activePointSubSlider by remember { mutableStateOf(PointColorSubSlider.TON) }
    var pipetteControlStyle by remember { mutableStateOf(PipetteControlStyle.TABLE) }
    var isDeckCollapsed by remember { mutableStateOf(false) }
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
    var activePresetName by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusNonce by remember { mutableIntStateOf(0) }
    var lastExportedUri by remember { mutableStateOf<Uri?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    val undoStack = remember { StudioUndoStack(maxDepth = 40) }
    var historyVersion by remember { mutableIntStateOf(0) }
    var isApplyingHistory by remember { mutableStateOf(false) }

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
        showEditorStatus(context.getString(R.string.status_preset_applied, preset.name))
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
            } else if (undoStack.pushIfChanged(snap)) {
                historyVersion++
            }
        }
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
        contract = ActivityResultContracts.GetContent()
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
        contract = ActivityResultContracts.GetContent()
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
                    showEditorStatus(context.getString(R.string.status_lut_imported, imported.name))
                } else {
                    showEditorStatus(context.getString(R.string.status_lut_failed))
                }
            }
        }
    }

    val qrScanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val scanned = withContext(Dispatchers.Default) {
                    PresetQrRecipeEngine.decodePresetFromUri(context, uri)
                }
                if (scanned != null) {
                    onSaveCustomPreset(scanned)
                    applyPresetToEditor(scanned)
                    showEditorStatus(context.getString(R.string.status_qr_recipe_loaded, scanned.name))
                } else {
                    showEditorStatus(context.getString(R.string.status_qr_recipe_not_found))
                }
            }
        }
    }

    val batchPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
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
                showEditorStatus(context.getString(R.string.status_batch_done, savedCount))
            }
        }
    }

    LaunchedEffect(openPickerOnStart) {
        if (openPickerOnStart) {
            onPickerStartConsumed()
            activeTab = EditorTab.COLOR
            colorPanelMode = ColorPanelMode.PIPET
            pipetteControlStyle = PipetteControlStyle.TABLE
            photoPickerLauncher.launch("image/*")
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

    fun loadSampleDemoPhoto() {
        coroutineScope.launch {
            isLoadingPhoto = true
            val loaded = withContext(Dispatchers.IO) {
                BitmapFactory.decodeResource(context.resources, R.drawable.mode_color_swap)
            }
            if (loaded != null) {
                usingSamplePhoto = true
                isVideoMedia = false
                studioVideoMeta = null
                cropConfig = StudioCropConfig()
                canvasZoom = 1f
                canvasPan = Offset.Zero
                currentUri = null
                rawSourcePreviewBitmap = loaded
                sourcePreviewBitmap = loaded
                val smallW = 180
                val smallH = (loaded.height * smallW / loaded.width.coerceAtLeast(1)).coerceIn(60, 260)
                smallSourceBitmap = Bitmap.createScaledBitmap(loaded, smallW, smallH, true)
                fallbackRenderedBitmap = null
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
                activeTab = EditorTab.COLOR
                colorPanelMode = ColorPanelMode.PIPET
                pipetteControlStyle = PipetteControlStyle.TABLE
                isSpotWbActive = false
                isPipetteActive = false
            }
            isLoadingPhoto = false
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
        isLoadingPhoto = true
        val looksLikeVideo = isVideoContentUri(uri)
        if (looksLikeVideo) {
            isVideoMedia = true
            cropConfig = StudioCropConfig()
            val meta = withContext(Dispatchers.IO) {
                VideoStudioExporter.inspectVideoUri(context, uri)
            }
            if (meta != null) {
                studioVideoMeta = meta
                videoCurrentMs = 0L
                videoTrimStartMs = 0L
                videoTrimEndMs = meta.durationMs
                val thumb = meta.firstFrameBitmap
                rawSourcePreviewBitmap = thumb
                sourcePreviewBitmap = thumb
                if (thumb != null) {
                    val smallW = 180
                    val smallH = (thumb.height * smallW / thumb.width.coerceAtLeast(1)).coerceIn(60, 260)
                    smallSourceBitmap = Bitmap.createScaledBitmap(thumb, smallW, smallH, true)
                } else {
                    smallSourceBitmap = null
                }
                fallbackRenderedBitmap = null
                val initCfg = PhotoEditConfig()
                editConfig = initCfg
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
                isSpotWbActive = false
                isPipetteActive = false
                isVideoPlaying = true
            } else {
                showEditorStatus(context.getString(R.string.editor_load_failed))
            }
        } else {
            isVideoMedia = false
            studioVideoMeta = null
            videoCurrentMs = 0L
            videoTrimStartMs = 0L
            videoTrimEndMs = 0L
            cropConfig = StudioCropConfig()
            val loaded = withContext(Dispatchers.IO) {
                decodeUprightBitmapFromUri(context, uri, maxEdge = 1500)
            }
            if (loaded != null) {
                rawSourcePreviewBitmap = loaded
                sourcePreviewBitmap = loaded
                val smallW = 180
                val smallH = (loaded.height * smallW / loaded.width.coerceAtLeast(1)).coerceIn(60, 260)
                smallSourceBitmap = Bitmap.createScaledBitmap(loaded, smallW, smallH, true)
                fallbackRenderedBitmap = null
                val initCfg = PhotoEditConfig()
                editConfig = initCfg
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
                isSpotWbActive = false
                isPipetteActive = false
            } else {
                showEditorStatus(context.getString(R.string.editor_load_failed))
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
                smallSourceBitmap = Bitmap.createScaledBitmap(raw, smallW, smallH, true)
                fallbackRenderedBitmap = null
            }
            return@LaunchedEffect
        }
        val transformed = withContext(Dispatchers.Default) {
            try {
                applyStudioCropToBitmap(raw, cropConfig)
            } catch (_: Throwable) {
                raw
            }
        }
        sourcePreviewBitmap = transformed
        val smallW = 180
        val smallH = (transformed.height * smallW / transformed.width.coerceAtLeast(1)).coerceIn(60, 260)
        smallSourceBitmap = Bitmap.createScaledBitmap(transformed, smallW, smallH, true)
        fallbackRenderedBitmap = null
    }

    var isMaskPreviewActive by remember { mutableStateOf(false) }
    var isFineRangeExpanded by remember { mutableStateOf(false) }
    var isStudioColorSwapProEnabled by remember { mutableStateOf(false) }
    var activeStudioSlotIndex by remember { mutableStateOf(0) }
    var studioPipetteMode by remember { mutableStateOf(SmartPipetteMode.PICK) }

    LaunchedEffect(editConfig.targetedColor.isActive) {
        if (!editConfig.targetedColor.isActive) {
            isMaskPreviewActive = false
            isFineRangeExpanded = false
            activeStudioSlotIndex = 0
            studioPipetteMode = SmartPipetteMode.PICK
        }
    }

    LaunchedEffect(isStudioColorSwapProEnabled) {
        if (!isStudioColorSwapProEnabled) {
            isFineRangeExpanded = false
            isMaskPreviewActive = false
            activeStudioSlotIndex = 0
            studioPipetteMode = SmartPipetteMode.PICK
            if (pipetteControlStyle == PipetteControlStyle.ZONES) {
                pipetteControlStyle = PipetteControlStyle.TABLE
            }
        }
    }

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
                maskPreviewSlotIndex = activeStudioSlotIndex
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

    fun exportPhoto(andShare: Boolean, styleOverride: ExportLayoutStyle? = null) {
        val uri = currentUri
        if (isVideoMedia || (uri == null && !usingSamplePhoto)) return
        if (isSavingPhoto || isBatchExporting) return
        val activeStyle = styleOverride ?: exportStyle
        isSavingPhoto = true
        coroutineScope.launch {
            var exportedUri: Uri? = null
            val ok = withContext(Dispatchers.IO) {
                var rawBmp: Bitmap? = null
                var croppedBmp: Bitmap? = null
                var gradedBmp: Bitmap? = null
                var styledBmp: Bitmap? = null
                try {
                    val maxEdge = when (activeStyle) {
                        ExportLayoutStyle.SIDE_BY_SIDE -> 2048
                        ExportLayoutStyle.QR_RECIPE_CARD -> 2400
                        ExportLayoutStyle.BEFORE_AFTER -> 3200
                        ExportLayoutStyle.FILM_FRAME, ExportLayoutStyle.ORIGINAL -> 4096
                    }
                    rawBmp = if (uri != null) {
                        decodeUprightBitmapFromUri(context, uri, maxEdge = maxEdge)
                    } else {
                        BitmapFactory.decodeResource(context.resources, R.drawable.mode_color_swap)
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
                } catch (e: Throwable) {
                    Log.e("PhotoEditor", "Export failed", e)
                    false
                } finally {
                    if (styledBmp != null && styledBmp !== gradedBmp && styledBmp !== croppedBmp && styledBmp !== rawBmp) styledBmp.recycle()
                    if (gradedBmp != null && gradedBmp !== croppedBmp && gradedBmp !== rawBmp) gradedBmp.recycle()
                    if (croppedBmp != null && croppedBmp !== rawBmp) croppedBmp.recycle()
                    rawBmp?.recycle()
                }
            }
            isSavingPhoto = false
            if (ok) {
                val saved = exportedUri
                if (saved != null) {
                    lastExportedUri = saved
                    onPhotoSaved(saved)
                }
                showEditorStatus(context.getString(R.string.editor_saved_status))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = andShare)
                if (andShare && saved != null) {
                    try {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, saved)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, context.getString(R.string.editor_share_chooser))
                        )
                    } catch (_: Exception) {}
                }
            } else {
                showEditorStatus(context.getString(R.string.editor_save_failed))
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
                        BitmapFactory.decodeResource(context.resources, R.drawable.mode_color_swap)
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
                } catch (e: Throwable) {
                    Log.e("PhotoEditor", "Reel MP4 export failed", e)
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
                showEditorStatus(context.getString(R.string.status_reel_saved))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = andShare)
                if (andShare) {
                    try {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, savedVideoUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, context.getString(R.string.editor_share_chooser))
                        )
                    } catch (_: Exception) {}
                }
            } else {
                showEditorStatus(context.getString(R.string.status_reel_failed))
            }
        }
    }

    fun exportGalleryVideo(andShare: Boolean) {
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
                    Log.e("PhotoEditor", "Video Studio MP4 export failed", t)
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
                lastExportedUri = savedVideoUri
                onVideoSaved(savedVideoUri)
                showEditorStatus(context.getString(R.string.status_video_saved))
                InAppReviewHelper.recordSuccessfulSave(context, launchedShareSheet = andShare)
                if (andShare) {
                    try {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, savedVideoUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, context.getString(R.string.editor_share_chooser))
                        )
                    } catch (_: Exception) {}
                }
            } else if (wasCancelled) {
                showEditorStatus(context.getString(R.string.status_video_export_cancelled))
            } else {
                showEditorStatus(context.getString(R.string.status_video_rec_failed))
            }
        }
    }

    val deckBgAlpha by animateFloatAsState(
        targetValue = if (isAnySliderDragging) 0.14f else 0.78f,
        animationSpec = tween(150),
        label = "edDeckBgAlpha"
    )
    val ghostChromeAlpha by animateFloatAsState(
        targetValue = if (isAnySliderDragging) 0.08f else 1f,
        animationSpec = tween(150),
        label = "edGhostAlpha"
    )

    val hasPhoto = !isVideoMedia && sourcePreviewBitmap != null
    val hasMedia = sourcePreviewBitmap != null || (isVideoMedia && studioVideoMeta != null)
    val strModeAuto = stringResource(R.string.mode_auto)
    val strModePro = stringResource(R.string.mode_pro)
    val strModeStudio = stringResource(R.string.mode_studio)
    val strWbShort = stringResource(R.string.label_wb_short)
    val strTintShort = stringResource(R.string.label_tint)
    val strEvShort = stringResource(R.string.label_ev_short)
    val strBadgeSwap = stringResource(R.string.badge_channel_swap)
    val strTapWb = stringResource(R.string.status_tap_wb)
    val strTapColor = stringResource(R.string.status_tap_color)
    val strCancelPick = stringResource(R.string.action_cancel_pick)
    val strCompare = stringResource(R.string.action_compare)
    val strCompareBanner = stringResource(R.string.editor_compare_banner)
    val strPanelCd = stringResource(R.string.cd_panel_toggle)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IrPalette.VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1) ÜST BAR: [Oto | Pro | Stüdyo] + [Aç] · [Kaydet] · [Paylaş]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(IrPalette.HudCard)
                    .border(1.dp, IrPalette.BorderSubtle, RoundedCornerShape(50))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (experienceMode == ExperienceMode.COLOR_SWAP) {
                    ModeSegmentItem(
                        text = stringResource(R.string.mode_color_swap_short),
                        selected = false,
                        activeColor = IrPalette.IrTeal,
                        enabled = true,
                        onClick = { onSwitchToCamera(false) }
                    )
                } else if (experienceMode == ExperienceMode.AESTHETIC) {
                    ModeSegmentItem(
                        text = stringResource(R.string.mode_camera_short),
                        selected = false,
                        activeColor = IrPalette.IrMagenta,
                        enabled = true,
                        onClick = { onSwitchToCamera(false) }
                    )
                } else {
                    ModeSegmentItem(
                        text = strModeAuto,
                        selected = false,
                        activeColor = IrPalette.IrEmerald,
                        enabled = true,
                        onClick = { onSwitchToCamera(false) }
                    )
                    ModeSegmentItem(
                        text = strModePro,
                        selected = false,
                        activeColor = IrPalette.IrAmber,
                        enabled = true,
                        onClick = { onSwitchToCamera(true) }
                    )
                }
                ModeSegmentItem(
                    text = strModeStudio,
                    selected = true,
                    activeColor = IrPalette.IrCyan,
                    enabled = true,
                    onClick = {}
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                TopBadgeButton(
                    text = stringResource(R.string.editor_pick_photo),
                    active = false,
                    accentColor = IrPalette.IrCyan,
                    enabled = !isSavingPhoto && !isExportingVideo && !isBatchExporting,
                    onClick = { photoPickerLauncher.launch("image/*") }
                )
                TopBadgeButton(
                    text = stringResource(R.string.editor_pick_video),
                    active = isVideoMedia,
                    accentColor = IrPalette.IrTeal,
                    enabled = !isSavingPhoto && !isExportingVideo && !isBatchExporting,
                    onClick = { videoPickerLauncher.launch("video/*") }
                )
                if (hasMedia) {
                    if (!isVideoMedia) {
                        val styleBadgeLabel = when (exportStyle) {
                            ExportLayoutStyle.ORIGINAL -> stringResource(R.string.export_style_btn)
                            ExportLayoutStyle.FILM_FRAME -> stringResource(R.string.export_style_film_short)
                            ExportLayoutStyle.BEFORE_AFTER -> stringResource(R.string.export_style_split_short)
                            ExportLayoutStyle.SIDE_BY_SIDE -> stringResource(R.string.export_style_collage_short)
                            ExportLayoutStyle.QR_RECIPE_CARD -> stringResource(R.string.export_style_qr_short)
                        }
                        TopBadgeButton(
                            text = styleBadgeLabel,
                            active = exportStyle != ExportLayoutStyle.ORIGINAL,
                            accentColor = IrPalette.IrTeal,
                            enabled = !isSavingPhoto && !isBatchExporting,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                exportDialogIsVideo = false
                                showExportStyleDialog = true
                            }
                        )
                        TopIconButton(
                            active = false,
                            accentColor = IrPalette.IrCyan,
                            contentDesc = stringResource(R.string.editor_share),
                            onClick = { exportPhoto(andShare = true) }
                        ) { tint ->
                            ShareIcon(tint = tint, modifier = Modifier.size(14.dp))
                        }
                        TopBadgeButton(
                            text = if (isSavingPhoto) stringResource(R.string.editor_saving) else stringResource(R.string.editor_save),
                            active = true,
                            accentColor = IrPalette.IrAmber,
                            enabled = !isSavingPhoto && !isBatchExporting,
                            onClick = { exportPhoto(andShare = false) }
                        )
                    } else {
                        TopIconButton(
                            active = false,
                            accentColor = IrPalette.IrCyan,
                            contentDesc = stringResource(R.string.editor_share),
                            onClick = { exportGalleryVideo(andShare = true) }
                        ) { tint ->
                            ShareIcon(tint = tint, modifier = Modifier.size(14.dp))
                        }
                        TopBadgeButton(
                            text = if (isExportingVideo) stringResource(R.string.editor_saving) else stringResource(R.string.reel_save_mp4),
                            active = true,
                            accentColor = IrPalette.IrAmber,
                            enabled = !isExportingVideo,
                            onClick = { exportGalleryVideo(andShare = false) }
                        )
                    }
                }
            }
        }

        // 2) ANA TUVAL: Tam ekran fotoğraf / video + canlı histogram + yüzen yarı saydam Pro Stüdyo paneli
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(IrPalette.VoidBlack),
            contentAlignment = Alignment.Center
        ) {
            val previewBmp = sourcePreviewBitmap
            if (!hasMedia && !isLoadingPhoto) {
                // Boş Stüdyo başlangıç kartı
                Column(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(IrPalette.HudCard)
                        .border(1.dp, IrPalette.BorderSubtle, RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(IrPalette.IrCyan.copy(alpha = 0.14f))
                            .border(1.dp, IrPalette.IrCyan.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        GalleryIcon(tint = IrPalette.IrCyan, modifier = Modifier.size(26.dp))
                    }
                    Text(
                        text = stringResource(R.string.editor_empty_title),
                        color = IrPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.editor_empty_subtitle),
                        color = IrPalette.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { photoPickerLauncher.launch("image/*") },
                        colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrAmber),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.editor_choose_gallery),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { videoPickerLauncher.launch("video/*") },
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.IrCyan.copy(alpha = 0.75f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.editor_choose_video),
                            color = IrPalette.IrCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { loadSampleDemoPhoto() },
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.IrTeal.copy(alpha = 0.75f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.editor_try_sample),
                            color = IrPalette.IrTeal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    if (lastCapturedUri != null) {
                        OutlinedButton(
                            onClick = { currentUri = lastCapturedUri },
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.IrCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.editor_use_last_shot),
                                color = IrPalette.IrCyan,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else if (hasMedia) {
                val curCanvasZoom by rememberUpdatedState(canvasZoom)
                val curCanvasPan by rememberUpdatedState(canvasPan)
                val previewHistogram = remember(previewBmp) { computeBitmapHistogramRgb(previewBmp) }

                LaunchedEffect(isVideoMedia, cropConfig.isModified, splitWipeActive) {
                    if (isVideoMedia || cropConfig.isModified || splitWipeActive) {
                        canvasZoom = 1f
                        canvasPan = Offset.Zero
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clipToBounds()
                        .pointerInput(isVideoMedia, showCropDialog, splitWipeActive) {
                            if (!isVideoMedia && !showCropDialog && !splitWipeActive) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    if (abs(zoom - 1f) > 0.002f || canvasZoom > 1.02f) {
                                        val nextZoom = (canvasZoom * zoom).coerceIn(1f, 5f)
                                        canvasZoom = nextZoom
                                        if (nextZoom <= 1.02f) {
                                            canvasPan = Offset.Zero
                                        } else {
                                            val maxPanX = size.width * (nextZoom - 1f) * 0.5f
                                            val maxPanY = size.height * (nextZoom - 1f) * 0.5f
                                            canvasPan = Offset(
                                                x = (canvasPan.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                                y = (canvasPan.y + pan.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(isSpotWbActive, isPipetteActive, previewBmp, editConfig, activeTab, colorPanelMode, isVideoMedia, splitWipeActive, showCropDialog) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (!isVideoMedia && !splitWipeActive && !showCropDialog && !isSpotWbActive && !isPipetteActive) {
                                        if (curCanvasZoom > 1.05f) {
                                            canvasZoom = 1f
                                            canvasPan = Offset.Zero
                                        } else {
                                            canvasZoom = 2.5f
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onTap = { offset ->
                                    val tapBmp = previewBmp ?: return@detectTapGestures
                                    val autoColorPick = activeTab == EditorTab.COLOR &&
                                        colorPanelMode == ColorPanelMode.PIPET &&
                                        !editConfig.targetedColor.isActive
                                    if (!isSpotWbActive && !isPipetteActive && !autoColorPick) return@detectTapGestures
                                    val viewW = size.width.toFloat().coerceAtLeast(1f)
                                    val viewH = size.height.toFloat().coerceAtLeast(1f)
                                    val bmpW = tapBmp.width.toFloat().coerceAtLeast(1f)
                                    val bmpH = tapBmp.height.toFloat().coerceAtLeast(1f)
                                    val scale = minOf(viewW / bmpW, viewH / bmpH)
                                    val drawnW = bmpW * scale
                                    val drawnH = bmpH * scale
                                    val left = (viewW - drawnW) * 0.5f
                                    val top = (viewH - drawnH) * 0.5f

                                    val z = if (isVideoMedia) 1f else curCanvasZoom.coerceAtLeast(1f)
                                    val panOff = if (isVideoMedia) Offset.Zero else curCanvasPan
                                    val cx = viewW * 0.5f
                                    val cy = viewH * 0.5f
                                    val unzoomedX = (offset.x - cx - panOff.x) / z + cx
                                    val unzoomedY = (offset.y - cy - panOff.y) / z + cy

                                    val bx = ((unzoomedX - left) / scale).roundToInt().coerceIn(0, tapBmp.width - 1)
                                    val by = ((unzoomedY - top) / scale).roundToInt().coerceIn(0, tapBmp.height - 1)

                                    if (isSpotWbActive) {
                                        val (newK, newT) = computePhotoSpotWb(tapBmp, bx, by)
                                        editConfig = editConfig.copy(kelvin = newK, tint = newT)
                                        pickedMarkerPos = offset
                                        isSpotWbActive = false
                                        showEditorStatus(context.getString(R.string.editor_spot_wb_done))
                                    } else if (isPipetteActive || autoColorPick) {
                                        val px = tapBmp[bx, by]
                                        val r = AndroidColor.red(px)
                                        val g = AndroidColor.green(px)
                                        val b = AndroidColor.blue(px)
                                        val sr = if (editConfig.channelSwap) b else r
                                        val sb = if (editConfig.channelSwap) r else b
                                        val hslSample = FloatArray(3)
                                        rgbToHsl01(sr / 255f, g / 255f, sb / 255f, hslSample)
                                        val previewInt = AndroidColor.rgb(sr, g, sb)
                                        val sIdx = activeStudioSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(editConfig.targetedColor) - 1).coerceAtLeast(0))
                                        val curSlot = MultiSlotColorHelper.getSlot(editConfig.targetedColor, sIdx)
                                        val nextSlot = when {
                                            studioPipetteMode == SmartPipetteMode.ADD && curSlot.isActive ->
                                                SmartPipetteEngine.expandMaskToInclude(curSlot, hslSample[0], hslSample[1], hslSample[2])
                                            studioPipetteMode == SmartPipetteMode.EXCLUDE && curSlot.isActive ->
                                                SmartPipetteEngine.shrinkMaskToExclude(curSlot, hslSample[0], hslSample[1], hslSample[2])
                                            else -> curSlot.copy(
                                                targetHue = hslSample[0],
                                                targetSat = hslSample[1],
                                                targetLum = hslSample[2],
                                                isActive = true,
                                                previewColorInt = previewInt
                                            )
                                        }
                                        editConfig = editConfig.copy(
                                            targetedColor = MultiSlotColorHelper.updateSlot(editConfig.targetedColor, sIdx, nextSlot)
                                        )
                                        pickedMarkerPos = offset
                                        isPipetteActive = false
                                        activeTab = EditorTab.COLOR
                                        colorPanelMode = ColorPanelMode.PIPET
                                        showEditorStatus(context.getString(R.string.status_color_picked, getHueName(context, hslSample[0])))
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isVideoMedia) {
                        val videoUri = currentUri
                        val videoAspect = (
                            (studioVideoMeta?.uprightWidth?.toFloat() ?: 9f) /
                                (studioVideoMeta?.uprightHeight?.coerceAtLeast(1)?.toFloat() ?: 16f)
                            ).coerceIn(0.25f, 4f)
                        Box(
                            modifier = Modifier
                                .fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            key(videoUri) {
                                AndroidView(
                                    modifier = Modifier.aspectRatio(videoAspect),
                                    factory = { ctx ->
                                        TextureView(ctx).apply {
                                            isOpaque = false
                                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                                private var attachedSurface: Surface? = null

                                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                                    videoGlRenderer.updateEditorUniforms(
                                                        config = editConfig,
                                                        bypass = isComparingOriginal,
                                                        activeLut = activeLut,
                                                        lutIntensity = lutIntensity,
                                                        splitWipePos = if (splitWipeActive) splitWipePos else -1f
                                                    )
                                                    val inputSt = videoGlRenderer.getOrAttachInputSurface(st) ?: return
                                                    val targetUri = videoUri ?: return
                                                    try {
                                                        videoMediaPlayer?.let { prev ->
                                                            try { prev.stop() } catch (_: Throwable) {}
                                                            try { prev.release() } catch (_: Throwable) {}
                                                        }
                                                    } catch (_: Throwable) {}
                                                    try { attachedSurface?.release() } catch (_: Throwable) {}
                                                    val surface = Surface(inputSt)
                                                    attachedSurface = surface
                                                    val mp = MediaPlayer()
                                                    videoMediaPlayer = mp
                                                    try {
                                                        mp.setDataSource(ctx, targetUri)
                                                        mp.setSurface(surface)
                                                        mp.isLooping = true
                                                        val vol = if (isVideoMuted) 0f else 1f
                                                        mp.setVolume(vol, vol)
                                                        mp.setOnPreparedListener { readyMp ->
                                                            if (videoMediaPlayer === readyMp && isVideoPlaying) {
                                                                try { readyMp.start() } catch (_: Throwable) {}
                                                            }
                                                        }
                                                        mp.setOnErrorListener { _, what, extra ->
                                                            Log.w("PhotoEditor", "Video preview MediaPlayer error: $what/$extra")
                                                            true
                                                        }
                                                        mp.prepareAsync()
                                                    } catch (t: Throwable) {
                                                        Log.e("PhotoEditor", "Failed to start Video Studio preview", t)
                                                        try { mp.release() } catch (_: Throwable) {}
                                                        if (videoMediaPlayer === mp) videoMediaPlayer = null
                                                    }
                                                }

                                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}

                                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                                    try {
                                                        videoMediaPlayer?.let { mp ->
                                                            try { mp.stop() } catch (_: Throwable) {}
                                                            try { mp.release() } catch (_: Throwable) {}
                                                        }
                                                    } catch (_: Throwable) {}
                                                    videoMediaPlayer = null
                                                    try { attachedSurface?.release() } catch (_: Throwable) {}
                                                    attachedSurface = null
                                                    videoGlRenderer.detachOutputSurface(st)
                                                    return true
                                                }

                                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    } else if (previewBmp != null) {
                        val preTiramisuSplitActive = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                            splitWipeActive &&
                            !isComparingOriginal &&
                            fallbackRenderedBitmap != null &&
                            !fallbackRenderedBitmap!!.isRecycled
                        val displayBmp = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !isComparingOriginal) {
                            fallbackRenderedBitmap ?: previewBmp
                        } else {
                            previewBmp
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = canvasZoom
                                    scaleY = canvasZoom
                                    translationX = canvasPan.x
                                    translationY = canvasPan.y
                                }
                        ) {
                            if (preTiramisuSplitActive && !previewBmp.isRecycled) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            AndroidView(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (preTiramisuSplitActive) {
                                            Modifier.drawWithContent {
                                                clipRect(left = size.width * splitWipePos.coerceIn(0.06f, 0.94f)) {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                        } else {
                                            Modifier
                                        }
                                    ),
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                        adjustViewBounds = false
                                        if (!displayBmp.isRecycled) setImageBitmap(displayBmp)
                                        imageViewRef = this
                                    }
                                },
                                update = { iv ->
                                    if (imageViewRef !== iv) imageViewRef = iv
                                    if (!displayBmp.isRecycled) iv.setImageBitmap(displayBmp)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        updateEditorImageViewShader(
                                            view = iv,
                                            config = editConfig,
                                            bypass = isComparingOriginal,
                                            activeLut = activeLut,
                                            lutIntensity = lutIntensity,
                                            splitWipePos = if (splitWipeActive) splitWipePos else -1f,
                                            maskPreview = isMaskPreviewActive,
                                            maskPreviewSlotIndex = activeStudioSlotIndex
                                        )
                                    }
                                },
                                onRelease = { iv ->
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        iv.setRenderEffect(null)
                                    }
                                    iv.setImageBitmap(null)
                                    if (imageViewRef === iv) imageViewRef = null
                                }
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            editConfig.lookGrade.dateStampEnabled &&
                            !isComparingOriginal
                        ) {
                            Text(
                                text = FilmOpticsAndDateStamp.formatRetroQuartzDate(),
                                color = Color(0xFFFFA634),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 14.dp, bottom = 14.dp)
                                    .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    if (splitWipeActive && !isComparingOriginal) {
                        LiveSplitWipeOverlay(
                            splitPos = splitWipePos,
                            onSplitPosChange = { splitWipePos = it },
                            drawDividerLineInCompose = !isVideoMedia && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (editConfig.targetedColor.spatialEnabled && !isComparingOriginal && !isPipetteActive && !isSpotWbActive) {
                        val spatialMediaW = if (isVideoMedia) {
                            studioVideoMeta?.uprightWidth ?: previewBmp?.width ?: 1
                        } else {
                            previewBmp?.width ?: 1
                        }
                        val spatialMediaH = if (isVideoMedia) {
                            studioVideoMeta?.uprightHeight ?: previewBmp?.height ?: 1
                        } else {
                            previewBmp?.height ?: 1
                        }
                        RadialSpatialMaskCanvasOverlay(
                            targetedColor = editConfig.targetedColor,
                            bitmapWidth = spatialMediaW,
                            bitmapHeight = spatialMediaH,
                            canvasZoom = if (isVideoMedia) 1f else canvasZoom,
                            canvasPan = if (isVideoMedia) Offset.Zero else canvasPan,
                            onMoveCenter = { nx, ny ->
                                editConfig = editConfig.copy(
                                    targetedColor = editConfig.targetedColor.copy(
                                        spatialCenterX = nx,
                                        spatialCenterY = ny
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Aktif seçici kenar çerçevesi & hedef işareti
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (isSpotWbActive || isPipetteActive) {
                            drawRect(
                                color = if (isPipetteActive) IrPalette.IrTeal.copy(alpha = 0.85f) else IrPalette.IrAmber.copy(alpha = 0.85f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                        pickedMarkerPos?.let { pos ->
                            drawCircle(
                                color = if (isPipetteActive) IrPalette.IrTeal else IrPalette.IrAmber,
                                radius = 20.dp.toPx(),
                                center = pos,
                                style = Stroke(width = 2.dp.toPx())
                            )
                            drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = pos)
                        }
                    }

                    // Üst HUD: Sol canlı telemetri + Sağ canlı RGB histogram
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IrPalette.HudScrim)
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "${editConfig.kelvin.toInt()}K · $strTintShort ${formatSigned(editConfig.tint)} · $strEvShort ${formatSignedDecimal(editConfig.exposureEv, appLocale)}",
                                    color = IrPalette.TextPrimary,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            LiveHistogramOverlay(
                                data = liveHistogram,
                                mode = histogramDisplayMode,
                                modifier = Modifier.clickable {
                                    val nextMode = histogramDisplayMode.next()
                                    histogramDisplayMode = nextMode
                                    editorPrefs.edit { putString("histogram_display_mode", nextMode.prefKey) }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            )
                        }

                        if (!isVideoMedia && canvasZoom > 1.05f) {
                            Text(
                                text = "${String.format(appLocale, "%.1f", canvasZoom)}× · ${stringResource(R.string.action_reset)}",
                                color = Color.Black,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(IrPalette.IrCyan.copy(alpha = 0.92f))
                                    .clickable {
                                        canvasZoom = 1f
                                        canvasPan = Offset.Zero
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 3.5.dp)
                            )
                        }

                        // Seçici aktif şeridi (Pipet / Noktasal BD)
                        val toolPrompt = when {
                            isSpotWbActive -> strTapWb
                            isPipetteActive -> strTapColor
                            else -> null
                        }
                        AnimatedVisibility(visible = toolPrompt != null, enter = fadeIn(tween(140)), exit = fadeOut(tween(160))) {
                            toolPrompt?.let { prompt ->
                                val accent = if (isPipetteActive) IrPalette.IrTeal else IrPalette.IrAmber
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(IrPalette.HudScrim)
                                        .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(50))
                                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accent))
                                    Text(text = prompt, color = IrPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = strCancelPick,
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(accent)
                                            .clickable {
                                                isSpotWbActive = false
                                                isPipetteActive = false
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        val banner = if (isComparingOriginal) strCompareBanner else if (toolPrompt == null) statusText else null
                        AnimatedVisibility(visible = banner != null, enter = fadeIn(tween(140)), exit = fadeOut(tween(180))) {
                            banner?.let { msg ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isComparingOriginal) IrPalette.IrEmerald.copy(alpha = 0.94f) else IrPalette.HudScrim)
                                        .border(
                                            1.dp,
                                            if (isComparingOriginal) IrPalette.IrEmerald else IrPalette.BorderBright,
                                            RoundedCornerShape(50)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = msg,
                                        color = if (isComparingOriginal) Color.Black else IrPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // YÜZEN ALT STÜDYO PANELİ: Karşılaştır + Geri/İleri + Video Trim + Yarı saydam Pro kontrol paneli
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(ghostChromeAlpha)
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 40.dp, minHeight = 34.dp)
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onPress = {
                                                    isComparingOriginal = true
                                                    tryAwaitRelease()
                                                    isComparingOriginal = false
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (isComparingOriginal) IrPalette.IrEmerald else IrPalette.HudScrim)
                                            .border(
                                                0.8.dp,
                                                if (isComparingOriginal) IrPalette.IrEmerald else Color.White.copy(alpha = 0.20f),
                                                RoundedCornerShape(50)
                                            )
                                            .padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        CompareEyeIcon(
                                            tint = if (isComparingOriginal) Color.Black else IrPalette.TextPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = strCompare,
                                            color = if (isComparingOriginal) Color.Black else IrPalette.TextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                SplitWipeTogglePill(
                                    active = splitWipeActive,
                                    onToggle = { splitWipeActive = !splitWipeActive }
                                )
                                val canUndo = historyVersion >= 0 && undoStack.canUndo
                                val canRedo = historyVersion >= 0 && undoStack.canRedo
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(IrPalette.HudScrim)
                                        .border(
                                            0.8.dp,
                                            if (canUndo) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                            RoundedCornerShape(50)
                                        )
                                        .clickable(enabled = canUndo) {
                                            undoStack.undo()?.let { snap ->
                                                applyHistorySnapshot(snap)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showEditorStatus(context.getString(R.string.status_undone))
                                            }
                                        }
                                        .alpha(if (canUndo) 1f else 0.35f)
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "↶",
                                        color = IrPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(IrPalette.HudScrim)
                                        .border(
                                            0.8.dp,
                                            if (canRedo) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                            RoundedCornerShape(50)
                                        )
                                        .clickable(enabled = canRedo) {
                                            undoStack.redo()?.let { snap ->
                                                applyHistorySnapshot(snap)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showEditorStatus(context.getString(R.string.status_redone))
                                            }
                                        }
                                        .alpha(if (canRedo) 1f else 0.35f)
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "↷",
                                        color = IrPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isVideoMedia) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(IrPalette.HudScrim)
                                            .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                                            .clickable { isVideoPlaying = !isVideoPlaying }
                                            .padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (isVideoPlaying) "❚❚" else "▶",
                                            color = IrPalette.TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(IrPalette.HudScrim)
                                            .border(
                                                0.8.dp,
                                                if (isVideoMuted) IrPalette.IrCoral.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.20f),
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { isVideoMuted = !isVideoMuted }
                                            .padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (isVideoMuted) "🔇" else "🔊",
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                if (editConfig.channelSwap) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(IrPalette.HudScrim)
                                            .border(0.8.dp, IrPalette.IrCyan.copy(alpha = 0.7f), RoundedCornerShape(50))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = strBadgeSwap,
                                            color = IrPalette.IrCyan,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (isVideoMedia && (studioVideoMeta?.durationMs ?: 0L) > 0L) {
                            VideoStudioSeekAndTrimBar(
                                totalDurationMs = studioVideoMeta?.durationMs ?: 1000L,
                                currentMs = videoCurrentMs,
                                trimStartMs = videoTrimStartMs,
                                trimEndMs = videoTrimEndMs,
                                onSeekTo = { targetMs ->
                                    videoCurrentMs = targetMs
                                    try {
                                        videoMediaPlayer?.seekTo(targetMs.toInt())
                                    } catch (_: Throwable) {}
                                },
                                onTrimChange = { newStart, newEnd ->
                                    videoTrimStartMs = newStart
                                    videoTrimEndMs = newEnd
                                },
                                modifier = Modifier.alpha(ghostChromeAlpha)
                            )
                        }

                        AnimatedVisibility(
                            visible = !isSpotWbActive && !isPipetteActive,
                            enter = fadeIn(tween(160)) + slideInVertically(tween(180)) { it / 3 },
                            exit = fadeOut(tween(140)) + slideOutVertically(tween(150)) { it / 3 }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(IrPalette.HudGlass.copy(alpha = deckBgAlpha))
                                    .border(
                                        0.8.dp,
                                        IrPalette.BorderSubtle.copy(alpha = if (isAnySliderDragging) 0.08f else 0.24f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AnimatedVisibility(
                                    visible = !isDeckCollapsed,
                                    enter = fadeIn(tween(140)) + slideInVertically(tween(160)) { it / 4 },
                                    exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 4 }
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        when (activeTab) {
                                            EditorTab.WB -> {
                                                SegmentedChoiceRow(
                                                    options = listOf(
                                                        WbSubSlider.KELVIN to "${stringResource(R.string.sub_kelvin)} · ${editConfig.kelvin.toInt()}K",
                                                        WbSubSlider.TINT to "${stringResource(R.string.sub_tint_wb)} · ${formatSigned(editConfig.tint)}"
                                                    ),
                                                    selected = activeWbSubSlider,
                                                    enabled = true,
                                                    modifier = Modifier.alpha(ghostChromeAlpha),
                                                    onSelect = { activeWbSubSlider = it }
                                                )

                                                if (activeWbSubSlider == WbSubSlider.KELVIN) {
                                                    ProGradientSliderRow(
                                                        label = stringResource(R.string.slider_kelvin),
                                                        valueBadge = "${editConfig.kelvin.toInt()} K",
                                                        isModified = abs(editConfig.kelvin - 5500f) > 40f,
                                                        value = editConfig.kelvin,
                                                        defaultValue = 5500f,
                                                        snapTolerance = 140f,
                                                        valueRange = 1500f..10000f,
                                                        enabled = true,
                                                        gradient = Brush.horizontalGradient(
                                                            listOf(IrPalette.IrCyan, Color(0xFFFFF4E6), Color(0xFFFF6B2B))
                                                        ),
                                                        onDraggingChange = { isAnySliderDragging = it },
                                                        onStepMinus = { editConfig = editConfig.copy(kelvin = (editConfig.kelvin - 100f).coerceIn(1500f, 10000f)) },
                                                        onStepPlus = { editConfig = editConfig.copy(kelvin = (editConfig.kelvin + 100f).coerceIn(1500f, 10000f)) },
                                                        onReset = {
                                                            editConfig = editConfig.copy(kelvin = 5500f)
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onValueChange = { editConfig = editConfig.copy(kelvin = it) }
                                                    )
                                                } else {
                                                    ProGradientSliderRow(
                                                        label = stringResource(R.string.slider_tint),
                                                        valueBadge = formatSigned(editConfig.tint),
                                                        isModified = abs(editConfig.tint) > 1.5f,
                                                        value = editConfig.tint,
                                                        defaultValue = 0f,
                                                        snapTolerance = 4f,
                                                        valueRange = -100f..100f,
                                                        enabled = true,
                                                        gradient = Brush.horizontalGradient(
                                                            listOf(IrPalette.IrEmerald, Color(0xFFE2E8F0), IrPalette.IrMagenta)
                                                        ),
                                                        onDraggingChange = { isAnySliderDragging = it },
                                                        onStepMinus = { editConfig = editConfig.copy(tint = (editConfig.tint - 5f).coerceIn(-100f, 100f)) },
                                                        onStepPlus = { editConfig = editConfig.copy(tint = (editConfig.tint + 5f).coerceIn(-100f, 100f)) },
                                                        onReset = {
                                                            editConfig = editConfig.copy(tint = 0f)
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onValueChange = { editConfig = editConfig.copy(tint = it) }
                                                    )
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    ActionPillButton(
                                                        label = stringResource(R.string.action_auto_calibrate),
                                                        selected = false,
                                                        accentColor = IrPalette.IrAmber,
                                                        enabled = true,
                                                        modifier = Modifier.weight(1f),
                                                        leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                                                        onClick = {
                                                            val bmp = previewBmp
                                                            if (bmp != null && !bmp.isRecycled) {
                                                                val (k, t) = computePhotoAutoWb(bmp)
                                                                editConfig = editConfig.copy(kelvin = k, tint = t)
                                                                showEditorStatus(context.getString(R.string.editor_auto_wb_done))
                                                            }
                                                        }
                                                    )
                                                    ActionPillButton(
                                                        label = stringResource(R.string.action_spot_wb),
                                                        selected = isSpotWbActive,
                                                        accentColor = IrPalette.IrAmber,
                                                        enabled = true,
                                                        modifier = Modifier.weight(1f),
                                                        leadingIcon = { tint -> TargetCrosshairIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                                                        onClick = {
                                                            isSpotWbActive = true
                                                            isPipetteActive = false
                                                        }
                                                    )
                                                }
                                            }

                                            EditorTab.EXPOSURE -> {
                                                CameraRawToneAndDetailDeck(
                                                    editConfig = editConfig,
                                                    histogramRgb = previewHistogram,
                                                    appLocale = appLocale,
                                                    ghostChromeAlpha = ghostChromeAlpha,
                                                    strEvShort = strEvShort,
                                                    onDraggingChange = { isAnySliderDragging = it },
                                                    onEditConfigChange = { editConfig = it },
                                                    onAutoContrast = {
                                                        val bmp = previewBmp
                                                        if (bmp != null && !bmp.isRecycled) {
                                                            val rec = computePhotoAutoContrast(bmp)
                                                            editConfig = editConfig.copy(contrast = rec)
                                                            val fmt = String.format(appLocale, "%.2f", rec)
                                                            showEditorStatus(context.getString(R.string.status_auto_contrast_fmt, fmt))
                                                        }
                                                    },
                                                    onToggleChannelSwap = {
                                                        val next = !editConfig.channelSwap
                                                        editConfig = editConfig.copy(channelSwap = next)
                                                        showEditorStatus(
                                                            context.getString(
                                                                if (next) R.string.status_channel_swap_on
                                                                else R.string.status_channel_swap_off
                                                            )
                                                        )
                                                    }
                                                )
                                            }

                                            EditorTab.COLOR -> {
                                                val bandsLabel = if (editConfig.colorBands.hasAnyModification) {
                                                    "${stringResource(R.string.color_mode_bands)} •"
                                                } else {
                                                    stringResource(R.string.color_mode_bands)
                                                }
                                                val pipetteLabel = if (editConfig.targetedColor.isActive) {
                                                    "${stringResource(R.string.color_mode_pipette)} •"
                                                } else {
                                                    stringResource(R.string.color_mode_pipette)
                                                }
                                                val filmLutLabel = if (editConfig.lookGrade.hasFilmFx || activeLut != null) {
                                                    "Film·LUT •"
                                                } else {
                                                    "Film·LUT"
                                                }
                                                SegmentedChoiceRow(
                                                    options = listOf(
                                                        ColorPanelMode.GENEL to stringResource(R.string.color_mode_general),
                                                        ColorPanelMode.BANTLAR to bandsLabel,
                                                        ColorPanelMode.PIPET to pipetteLabel,
                                                        ColorPanelMode.FILM_LUT to filmLutLabel
                                                    ),
                                                    selected = colorPanelMode,
                                                    enabled = true,
                                                    modifier = Modifier.alpha(ghostChromeAlpha),
                                                    onSelect = { mode ->
                                                        colorPanelMode = mode
                                                        if (mode != ColorPanelMode.PIPET) {
                                                            isPipetteActive = false
                                                        }
                                                    }
                                                )

                                                when (colorPanelMode) {
                                                    ColorPanelMode.GENEL -> {
                                                        val satStr = String.format(appLocale, "%.2f", editConfig.saturation)
                                                        val conStr = String.format(appLocale, "%.2f", editConfig.contrast)
                                                        SegmentedChoiceRow(
                                                            options = listOf(
                                                                ColorSubSlider.DOYGUNLUK to "${stringResource(R.string.slider_saturation)} · ${satStr}x",
                                                                ColorSubSlider.KONTRAST to "${stringResource(R.string.slider_contrast)} · ${conStr}x"
                                                            ),
                                                            selected = activeColorSubSlider,
                                                            enabled = true,
                                                            modifier = Modifier.alpha(ghostChromeAlpha),
                                                            onSelect = { activeColorSubSlider = it }
                                                        )

                                                        if (activeColorSubSlider == ColorSubSlider.DOYGUNLUK) {
                                                            ProGradientSliderRow(
                                                                label = stringResource(R.string.slider_saturation),
                                                                valueBadge = "${satStr}x",
                                                                isModified = abs(editConfig.saturation - DEFAULT_SATURATION) > 0.02f,
                                                                value = editConfig.saturation,
                                                                defaultValue = DEFAULT_SATURATION,
                                                                snapTolerance = 0.04f,
                                                                valueRange = 0.0f..2.0f,
                                                                enabled = true,
                                                                gradient = Brush.horizontalGradient(
                                                                    listOf(Color(0xFF64748B), Color(0xFF94A3B8), Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF4444))
                                                                ),
                                                                onDraggingChange = { isAnySliderDragging = it },
                                                                onStepMinus = { editConfig = editConfig.copy(saturation = (editConfig.saturation - 0.05f).coerceIn(0f, 2f)) },
                                                                onStepPlus = { editConfig = editConfig.copy(saturation = (editConfig.saturation + 0.05f).coerceIn(0f, 2f)) },
                                                                onReset = {
                                                                    editConfig = editConfig.copy(saturation = DEFAULT_SATURATION)
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onValueChange = { editConfig = editConfig.copy(saturation = it) }
                                                            )
                                                        } else {
                                                            ProGradientSliderRow(
                                                                label = stringResource(R.string.slider_contrast),
                                                                valueBadge = "${conStr}x",
                                                                isModified = abs(editConfig.contrast - DEFAULT_CONTRAST) > 0.02f,
                                                                value = editConfig.contrast,
                                                                defaultValue = DEFAULT_CONTRAST,
                                                                snapTolerance = 0.04f,
                                                                valueRange = 0.50f..1.80f,
                                                                enabled = true,
                                                                gradient = Brush.horizontalGradient(
                                                                    listOf(Color(0xFF475569), Color(0xFFCBD5E1), Color.White)
                                                                ),
                                                                onDraggingChange = { isAnySliderDragging = it },
                                                                onStepMinus = { editConfig = editConfig.copy(contrast = (editConfig.contrast - 0.05f).coerceIn(0.50f, 1.80f)) },
                                                                onStepPlus = { editConfig = editConfig.copy(contrast = (editConfig.contrast + 0.05f).coerceIn(0.50f, 1.80f)) },
                                                                onReset = {
                                                                    editConfig = editConfig.copy(contrast = DEFAULT_CONTRAST)
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onValueChange = { editConfig = editConfig.copy(contrast = it) }
                                                            )
                                                        }

                                                        Row(
                                                            modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            ActionPillButton(
                                                                label = stringResource(R.string.action_auto_contrast),
                                                                selected = false,
                                                                accentColor = IrPalette.IrAmber,
                                                                enabled = true,
                                                                modifier = Modifier.weight(1f),
                                                                leadingIcon = { tint -> SparkleAutoIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                                                onClick = {
                                                                    val bmp = previewBmp
                                                                    if (bmp != null && !bmp.isRecycled) {
                                                                        val rec = computePhotoAutoContrast(bmp)
                                                                        editConfig = editConfig.copy(contrast = rec)
                                                                        activeColorSubSlider = ColorSubSlider.KONTRAST
                                                                        showEditorStatus(context.getString(R.string.status_auto_contrast_fmt, String.format(appLocale, "%.2f", rec)))
                                                                    }
                                                                }
                                                            )
                                                            ActionPillButton(
                                                                label = stringResource(R.string.action_channel_swap),
                                                                selected = editConfig.channelSwap,
                                                                accentColor = IrPalette.IrCyan,
                                                                enabled = true,
                                                                modifier = Modifier.weight(1f),
                                                                leadingIcon = { tint -> SwapChannelIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                                                onClick = {
                                                                    val next = !editConfig.channelSwap
                                                                    editConfig = editConfig.copy(channelSwap = next)
                                                                    showEditorStatus(
                                                                        context.getString(
                                                                            if (next) R.string.status_channel_swap_on
                                                                            else R.string.status_channel_swap_off
                                                                        )
                                                                    )
                                                                }
                                                            )
                                                            ActionPillButton(
                                                                label = stringResource(R.string.action_color_pipette),
                                                                selected = isPipetteActive,
                                                                accentColor = IrPalette.IrTeal,
                                                                enabled = true,
                                                                modifier = Modifier.weight(0.85f),
                                                                leadingIcon = { tint -> PipetteIcon(tint = tint, modifier = Modifier.size(12.dp)) },
                                                                onClick = {
                                                                    colorPanelMode = ColorPanelMode.PIPET
                                                                    isPipetteActive = true
                                                                    isSpotWbActive = false
                                                                }
                                                            )
                                                        }
                                                    }

                                                    ColorPanelMode.BANTLAR -> {
                                                        val activeBands = selectedColorBands.ifEmpty { setOf(ColorBand.RED) }
                                                        val orderedSelected = ColorBand.entries.filter { it in activeBands }
                                                        val primaryBand = orderedSelected.first()
                                                        val isMultiSelection = orderedSelected.size > 1
                                                        val avgHue = orderedSelected.sumOf { editConfig.colorBands.get(it).deltaHue.toDouble() }.toFloat() / orderedSelected.size
                                                        val avgSat = orderedSelected.sumOf { editConfig.colorBands.get(it).deltaSat.toDouble() }.toFloat() / orderedSelected.size
                                                        val avgLum = orderedSelected.sumOf { editConfig.colorBands.get(it).deltaLum.toDouble() }.toFloat() / orderedSelected.size
                                                        val bandLabel = if (isMultiSelection) {
                                                            stringResource(R.string.bands_selected_count, orderedSelected.size)
                                                        } else {
                                                            stringResource(primaryBand.labelRes)
                                                        }
                                                        val bandShiftedHue = (((primaryBand.centerHue + avgHue) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
                                                        val bandHasHueShift = !isMultiSelection && abs(avgHue) > 1f
                                                        val selectedModified = orderedSelected.any { editConfig.colorBands.get(it).isModified }
                                                        val satGradColors = if (isMultiSelection) {
                                                            listOf(Color(0xFF475569)) + orderedSelected.map { it.swatchColor }
                                                        } else {
                                                            listOf(Color(0xFF475569), primaryBand.swatchColor)
                                                        }
                                                        val lumGradColors = if (isMultiSelection) {
                                                            listOf(Color(0xFF1E293B)) + orderedSelected.map { it.swatchColor } + listOf(Color.White)
                                                        } else {
                                                            listOf(Color(0xFF1E293B), primaryBand.swatchColor, Color.White)
                                                        }

                                                        Row(
                                                            modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                modifier = Modifier.weight(1f, fill = false)
                                                            ) {
                                                                if (isMultiSelection) {
                                                                    orderedSelected.take(4).forEach { selBand ->
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .size(11.dp)
                                                                                .clip(CircleShape)
                                                                                .background(selBand.swatchColor)
                                                                                .border(0.9.dp, Color.White.copy(alpha = 0.78f), CircleShape)
                                                                        )
                                                                    }
                                                                    if (orderedSelected.size > 4) {
                                                                        Text(
                                                                            text = "+${orderedSelected.size - 4}",
                                                                            color = IrPalette.TextSecondary,
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold
                                                                        )
                                                                    }
                                                                } else {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .size(13.dp)
                                                                            .clip(CircleShape)
                                                                            .background(primaryBand.swatchColor)
                                                                            .border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                                                                    )
                                                                    if (bandHasHueShift) {
                                                                        val shiftedC = Color.hsv(
                                                                            hue = bandShiftedHue,
                                                                            saturation = (0.85f * (1f + avgSat * 0.5f)).coerceIn(0.25f, 1f),
                                                                            value = (0.94f + avgLum * 0.35f).coerceIn(0.30f, 1f)
                                                                        )
                                                                        Text("→", color = IrPalette.TextSecondary, fontSize = 10.sp)
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .size(13.dp)
                                                                                .clip(CircleShape)
                                                                                .background(shiftedC)
                                                                                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                                                        )
                                                                    }
                                                                }
                                                                Text(
                                                                    text = if (bandHasHueShift) "$bandLabel → ${getHueName(context, bandShiftedHue)}" else bandLabel,
                                                                    color = IrPalette.TextPrimary,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Text(
                                                                    text = stringResource(R.string.action_multi_select),
                                                                    color = if (isMultiBandMode) IrPalette.IrAmber else IrPalette.TextSecondary,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = if (isMultiBandMode) FontWeight.Bold else FontWeight.SemiBold,
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .background(
                                                                            if (isMultiBandMode) IrPalette.IrAmber.copy(alpha = 0.20f)
                                                                            else Color.White.copy(alpha = 0.07f)
                                                                        )
                                                                        .border(
                                                                            0.8.dp,
                                                                            if (isMultiBandMode) IrPalette.IrAmber.copy(alpha = 0.78f)
                                                                            else IrPalette.BorderSubtle,
                                                                            RoundedCornerShape(6.dp)
                                                                        )
                                                                        .clickable {
                                                                            isMultiBandMode = !isMultiBandMode
                                                                            if (!isMultiBandMode) {
                                                                                selectedColorBands = setOf(primaryBand)
                                                                            }
                                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        }
                                                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                                                )
                                                                if (isMultiBandMode) {
                                                                    val allSelected = activeBands.size == ColorBand.entries.size
                                                                    Text(
                                                                        text = stringResource(R.string.action_select_all_bands),
                                                                        color = if (allSelected) IrPalette.IrCyan else IrPalette.TextSecondary,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(
                                                                                if (allSelected) IrPalette.IrCyan.copy(alpha = 0.18f)
                                                                                else Color.White.copy(alpha = 0.07f)
                                                                            )
                                                                            .border(
                                                                                0.8.dp,
                                                                                if (allSelected) IrPalette.IrCyan.copy(alpha = 0.75f)
                                                                                else IrPalette.BorderSubtle,
                                                                                RoundedCornerShape(6.dp)
                                                                            )
                                                                            .clickable {
                                                                                selectedColorBands = if (allSelected) {
                                                                                    setOf(primaryBand)
                                                                                } else {
                                                                                    ColorBand.entries.toSet()
                                                                                }
                                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            }
                                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                                    )
                                                                }
                                                                if (selectedModified) {
                                                                    Text(
                                                                        text = stringResource(R.string.action_reset_band),
                                                                        color = IrPalette.IrAmber,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(IrPalette.IrAmber.copy(alpha = 0.14f))
                                                                            .clickable {
                                                                                editConfig = editConfig.copy(
                                                                                    colorBands = editConfig.colorBands.updateAll(activeBands) { BandHslAdjustment() }
                                                                                )
                                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                            }
                                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                                    )
                                                                } else if (editConfig.colorBands.hasAnyModification) {
                                                                    Text(
                                                                        text = stringResource(R.string.action_reset_all_bands),
                                                                        color = IrPalette.IrCoral,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(IrPalette.IrCoral.copy(alpha = 0.14f))
                                                                            .clickable {
                                                                                editConfig = editConfig.copy(colorBands = ColorBandsConfig())
                                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                            }
                                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                                    )
                                                                }
                                                            }
                                                        }

                                                        ColorHistogramBandPicker(
                                                            hueBins = liveHistogram.hueBins,
                                                            selectedBands = activeBands,
                                                            multiSelectMode = isMultiBandMode,
                                                            config = editConfig.colorBands,
                                                            enabled = true,
                                                            modifier = Modifier.alpha(ghostChromeAlpha),
                                                            onSelectBand = { band ->
                                                                if (isMultiBandMode) {
                                                                    selectedColorBands = if (band in activeBands && activeBands.size > 1) {
                                                                        activeBands - band
                                                                    } else {
                                                                        activeBands + band
                                                                    }
                                                                } else {
                                                                    selectedColorBands = setOf(band)
                                                                }
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            },
                                                            onSelectBandRange = { range ->
                                                                selectedColorBands = range.ifEmpty { setOf(ColorBand.RED) }
                                                            },
                                                            onLongPressBand = { band ->
                                                                isMultiBandMode = true
                                                                selectedColorBands = activeBands + band
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            }
                                                        )

                                                        SegmentedChoiceRow(
                                                            options = listOf(
                                                                PointColorSubSlider.TON to "${stringResource(R.string.sub_tint)} · ${formatSigned(avgHue)}°",
                                                                PointColorSubSlider.DOYGUNLUK to "${stringResource(R.string.sub_sat_short)} · ${formatSigned(avgSat * 100f)}%",
                                                                PointColorSubSlider.PARLAKLIK to "${stringResource(R.string.sub_lum_short)} · ${formatSigned(avgLum * 100f)}%"
                                                            ),
                                                            selected = activeBandSubSlider,
                                                            enabled = true,
                                                            modifier = Modifier.alpha(ghostChromeAlpha),
                                                            onSelect = { activeBandSubSlider = it }
                                                        )

                                                        when (activeBandSubSlider) {
                                                            PointColorSubSlider.TON -> {
                                                                val spectrum = remember(primaryBand) {
                                                                    val base = primaryBand.centerHue
                                                                    List(9) { idx ->
                                                                        val h = (((base - 180f + idx * 45f) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
                                                                        Color.hsv(h, 0.88f, 0.96f)
                                                                    }
                                                                }
                                                                ProGradientSliderRow(
                                                                    label = "$bandLabel · ${stringResource(R.string.sub_tint)}",
                                                                    valueBadge = "${formatSigned(avgHue)}°",
                                                                    isModified = orderedSelected.any { abs(editConfig.colorBands.get(it).deltaHue) > 0.5f },
                                                                    value = avgHue,
                                                                    defaultValue = 0f,
                                                                    snapTolerance = 5f,
                                                                    valueRange = -180f..180f,
                                                                    enabled = true,
                                                                    gradient = Brush.horizontalGradient(spectrum),
                                                                    onDraggingChange = { isAnySliderDragging = it },
                                                                    onStepMinus = {
                                                                        editConfig = editConfig.copy(
                                                                            colorBands = editConfig.colorBands.updateAll(activeBands) {
                                                                                it.copy(deltaHue = (it.deltaHue - 10f).coerceIn(-180f, 180f))
                                                                            }
                                                                        )
                                                                    },
                                                                    onStepPlus = {
                                                                        editConfig = editConfig.copy(
                                                                            colorBands = editConfig.colorBands.updateAll(activeBands) {
                                                                                it.copy(deltaHue = (it.deltaHue + 10f).coerceIn(-180f, 180f))
                                                                            }
                                                                        )
                                                                    },
                                                                    onReset = {
                                                                        editConfig = editConfig.copy(
                                                                            colorBands = editConfig.colorBands.updateAll(activeBands) { it.copy(deltaHue = 0f) }
                                                                        )
                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    },
                                                                    onValueChange = { v ->
                                                                        val updated = if (activeBands.size == 1) {
                                                                            editConfig.colorBands.update(primaryBand) { it.copy(deltaHue = v) }
                                                                        } else {
                                                                            val liveAvg = activeBands.sumOf { editConfig.colorBands.get(it).deltaHue.toDouble() }.toFloat() / activeBands.size
                                                                            val delta = v - liveAvg
                                                                            editConfig.colorBands.updateAll(activeBands) {
                                                                                it.copy(deltaHue = (it.deltaHue + delta).coerceIn(-180f, 180f))
                                                                            }
                                                                        }
                                                                        editConfig = editConfig.copy(colorBands = updated)
                                                                    }
                                                                )
                                                            }
                                                            PointColorSubSlider.DOYGUNLUK -> ProGradientSliderRow(
                                                                label = "$bandLabel · ${stringResource(R.string.slider_saturation)}",
                                                                valueBadge = "${formatSigned(avgSat * 100f)}%",
                                                                isModified = orderedSelected.any { abs(editConfig.colorBands.get(it).deltaSat) > 0.02f },
                                                                value = avgSat,
                                                                defaultValue = 0f,
                                                                snapTolerance = 0.05f,
                                                                valueRange = -1f..1f,
                                                                enabled = true,
                                                                gradient = Brush.horizontalGradient(satGradColors),
                                                                onDraggingChange = { isAnySliderDragging = it },
                                                                onStepMinus = {
                                                                    editConfig = editConfig.copy(
                                                                        colorBands = editConfig.colorBands.updateAll(activeBands) {
                                                                            it.copy(deltaSat = (it.deltaSat - 0.05f).coerceIn(-1f, 1f))
                                                                        }
                                                                    )
                                                                },
                                                                onStepPlus = {
                                                                    editConfig = editConfig.copy(
                                                                        colorBands = editConfig.colorBands.updateAll(activeBands) {
                                                                            it.copy(deltaSat = (it.deltaSat + 0.05f).coerceIn(-1f, 1f))
                                                                        }
                                                                    )
                                                                },
                                                                onReset = {
                                                                    editConfig = editConfig.copy(
                                                                        colorBands = editConfig.colorBands.updateAll(activeBands) { it.copy(deltaSat = 0f) }
                                                                    )
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onValueChange = { v ->
                                                                    val updated = if (activeBands.size == 1) {
                                                                        editConfig.colorBands.update(primaryBand) { it.copy(deltaSat = v) }
                                                                    } else {
                                                                        val liveAvg = activeBands.sumOf { editConfig.colorBands.get(it).deltaSat.toDouble() }.toFloat() / activeBands.size
                                                                        val delta = v - liveAvg
                                                                        editConfig.colorBands.updateAll(activeBands) {
                                                                            it.copy(deltaSat = (it.deltaSat + delta).coerceIn(-1f, 1f))
                                                                        }
                                                                    }
                                                                    editConfig = editConfig.copy(colorBands = updated)
                                                                }
                                                            )
                                                            PointColorSubSlider.PARLAKLIK -> ProGradientSliderRow(
                                                                label = "$bandLabel · ${stringResource(R.string.sub_lum_short)}",
                                                                valueBadge = "${formatSigned(avgLum * 100f)}%",
                                                                isModified = orderedSelected.any { abs(editConfig.colorBands.get(it).deltaLum) > 0.02f },
                                                                value = avgLum,
                                                                defaultValue = 0f,
                                                                snapTolerance = 0.05f,
                                                                valueRange = -1f..1f,
                                                                enabled = true,
                                                                gradient = Brush.horizontalGradient(lumGradColors),
                                                                onDraggingChange = { isAnySliderDragging = it },
                                                                onStepMinus = {
                                                                    editConfig = editConfig.copy(
                                                                        colorBands = editConfig.colorBands.updateAll(activeBands) {
                                                                            it.copy(deltaLum = (it.deltaLum - 0.05f).coerceIn(-1f, 1f))
                                                                        }
                                                                    )
                                                                },
                                                                onStepPlus = {
                                                                    editConfig = editConfig.copy(
                                                                        colorBands = editConfig.colorBands.updateAll(activeBands) {
                                                                            it.copy(deltaLum = (it.deltaLum + 0.05f).coerceIn(-1f, 1f))
                                                                        }
                                                                    )
                                                                },
                                                                onReset = {
                                                                    editConfig = editConfig.copy(
                                                                        colorBands = editConfig.colorBands.updateAll(activeBands) { it.copy(deltaLum = 0f) }
                                                                    )
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onValueChange = { v ->
                                                                    val updated = if (activeBands.size == 1) {
                                                                        editConfig.colorBands.update(primaryBand) { it.copy(deltaLum = v) }
                                                                    } else {
                                                                        val liveAvg = activeBands.sumOf { editConfig.colorBands.get(it).deltaLum.toDouble() }.toFloat() / activeBands.size
                                                                        val delta = v - liveAvg
                                                                        editConfig.colorBands.updateAll(activeBands) {
                                                                            it.copy(deltaLum = (it.deltaLum + delta).coerceIn(-1f, 1f))
                                                                        }
                                                                    }
                                                                    editConfig = editConfig.copy(colorBands = updated)
                                                                }
                                                            )
                                                        }
                                                    }

                                                    ColorPanelMode.PIPET -> {
                                                        val tc = editConfig.targetedColor
                                                        if (tc.isActive) {
                                                            val studioSlotIdx = activeStudioSlotIndex.coerceIn(0, (MultiSlotColorHelper.slotCount(tc) - 1).coerceAtLeast(0))
                                                            val studioActiveSlot = MultiSlotColorHelper.getSlot(tc, studioSlotIdx)
                                                            fun updateStudioActiveSlot(updated: TargetedColorConfig) {
                                                                editConfig = editConfig.copy(
                                                                    targetedColor = MultiSlotColorHelper.updateSlot(tc, studioSlotIdx, updated)
                                                                )
                                                            }
                                                            val shiftedHue = (((studioActiveSlot.targetHue + studioActiveSlot.deltaHue) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
                                                            val hasShift = abs(studioActiveSlot.deltaHue) > 1f
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth().alpha(ghostChromeAlpha),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                ) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .size(13.dp)
                                                                            .clip(CircleShape)
                                                                            .background(Color(studioActiveSlot.previewColorInt))
                                                                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                                                    )
                                                                    if (hasShift) {
                                                                        val sc = Color.hsv(
                                                                            hue = shiftedHue,
                                                                            saturation = (studioActiveSlot.targetSat * (1f + studioActiveSlot.deltaSat)).coerceIn(0.35f, 1f),
                                                                            value = (studioActiveSlot.targetLum + studioActiveSlot.deltaLum * 0.45f).coerceIn(0.35f, 1f)
                                                                        )
                                                                        Text("→", color = IrPalette.TextSecondary, fontSize = 10.sp)
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .size(13.dp)
                                                                                .clip(CircleShape)
                                                                                .background(sc)
                                                                                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                                                        )
                                                                    }
                                                                    Text(
                                                                        text = when {
                                                                            studioActiveSlot.colorPop && hasShift ->
                                                                                "${stringResource(R.string.color_pop_label)} · ${getHueName(context, shiftedHue)}"
                                                                            studioActiveSlot.colorPop ->
                                                                                "${stringResource(R.string.color_pop_label)} · ${getHueName(context, studioActiveSlot.targetHue)}"
                                                                            hasShift ->
                                                                                getHueName(context, shiftedHue)
                                                                            else ->
                                                                                "${getHueName(context, studioActiveSlot.targetHue)} (${studioActiveSlot.targetHue.toInt()}°)"
                                                                        },
                                                                        color = IrPalette.IrTeal,
                                                                        fontSize = 11.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                                ) {
                                                                    ParametricMaskPresetChips(
                                                                        targetedColor = studioActiveSlot,
                                                                        isFineExpanded = isFineRangeExpanded,
                                                                        showFineToggle = isStudioColorSwapProEnabled,
                                                                        accentColor = IrPalette.IrAmber,
                                                                        onSelectPreset = { w, f ->
                                                                            updateStudioActiveSlot(studioActiveSlot.withSymmetricHuePreset(w, f))
                                                                        },
                                                                        onToggleFine = {
                                                                            isFineRangeExpanded = !isFineRangeExpanded
                                                                            if (!isFineRangeExpanded) isMaskPreviewActive = false
                                                                        }
                                                                    )
                                                                    val hasStudioProExtras = tc.hasCustomMask || tc.hasProModifiers || tc.extraSlots.isNotEmpty() || tc.perceptualMode || tc.spatialEnabled || editConfig.colorBands.colorZones.isModified
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(
                                                                                when {
                                                                                    isStudioColorSwapProEnabled -> IrPalette.IrAmber
                                                                                    hasStudioProExtras -> IrPalette.IrAmber.copy(alpha = 0.22f)
                                                                                    else -> IrPalette.SurfaceSubtle
                                                                                }
                                                                            )
                                                                            .border(
                                                                                width = if (isStudioColorSwapProEnabled || hasStudioProExtras) 0.7.dp else 0.dp,
                                                                                color = if (isStudioColorSwapProEnabled || hasStudioProExtras) IrPalette.IrAmber else Color.Transparent,
                                                                                shape = RoundedCornerShape(6.dp)
                                                                            )
                                                                            .clickable {
                                                                                isStudioColorSwapProEnabled = !isStudioColorSwapProEnabled
                                                                            }
                                                                            .padding(horizontal = 5.5.dp, vertical = 3.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = stringResource(R.string.color_swap_pro_toggle),
                                                                            color = if (isStudioColorSwapProEnabled) Color.Black else IrPalette.IrAmber,
                                                                            fontSize = 9.sp,
                                                                            fontWeight = FontWeight.ExtraBold
                                                                        )
                                                                    }
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(IrPalette.IrTeal.copy(alpha = 0.16f))
                                                                            .clickable {
                                                                                isPipetteActive = true
                                                                                isSpotWbActive = false
                                                                            }
                                                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                                                    ) {
                                                                        PipetteIcon(tint = IrPalette.IrTeal, modifier = Modifier.size(12.dp))
                                                                    }
                                                                    Text(
                                                                        text = stringResource(R.string.action_remove),
                                                                        color = IrPalette.IrCoral,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .clickable {
                                                                                isFineRangeExpanded = false
                                                                                isMaskPreviewActive = false
                                                                                editConfig = editConfig.copy(targetedColor = TargetedColorConfig())
                                                                            }
                                                                            .padding(horizontal = 5.dp, vertical = 3.dp)
                                                                    )
                                                                }
                                                            }

                                                            AnimatedVisibility(visible = isStudioColorSwapProEnabled) {
                                                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                                    ProPhase3SlotsAndToolsBar(
                                                                        rootConfig = tc,
                                                                        activeSlotIndex = studioSlotIdx,
                                                                        pipetteMode = studioPipetteMode,
                                                                        enabled = true,
                                                                        onSelectSlot = { activeStudioSlotIndex = it },
                                                                        onAddSlot = {
                                                                            val (nextRoot, newIdx) = MultiSlotColorHelper.addSlot(tc)
                                                                            editConfig = editConfig.copy(targetedColor = nextRoot)
                                                                            activeStudioSlotIndex = newIdx
                                                                        },
                                                                        onRemoveSlot = { idx ->
                                                                            val (nextRoot, nextIdx) = MultiSlotColorHelper.removeSlot(tc, idx)
                                                                            editConfig = editConfig.copy(targetedColor = nextRoot)
                                                                            activeStudioSlotIndex = nextIdx
                                                                        },
                                                                        onTogglePerceptual = {
                                                                            updateStudioActiveSlot(studioActiveSlot.copy(perceptualMode = !studioActiveSlot.perceptualMode))
                                                                        },
                                                                        onSelectPipetteMode = { mode ->
                                                                            studioPipetteMode = mode
                                                                            if (mode != SmartPipetteMode.PICK) {
                                                                                isPipetteActive = true
                                                                                isSpotWbActive = false
                                                                            }
                                                                        }
                                                                    )
                                                                    StudioRadialMaskControls(
                                                                        targetedColor = tc,
                                                                        enabled = true,
                                                                        onDraggingChange = { isAnySliderDragging = it },
                                                                        onUpdateTargetedColor = { updated ->
                                                                            editConfig = editConfig.copy(targetedColor = updated)
                                                                        }
                                                                    )
                                                                }
                                                            }

                                                            AnimatedVisibility(visible = isStudioColorSwapProEnabled && isFineRangeExpanded) {
                                                                ParametricMaskEditor(
                                                                    targetedColor = studioActiveSlot,
                                                                    hueBins = liveHistogram.hueBins,
                                                                    enabled = true,
                                                                    isMaskPreviewActive = isMaskPreviewActive,
                                                                    onMaskPreviewChange = { isMaskPreviewActive = it },
                                                                    onUpdateTargetedColor = ::updateStudioActiveSlot,
                                                                    onDraggingChange = { isAnySliderDragging = it }
                                                                )
                                                            }

                                                            AnimatedVisibility(visible = isStudioColorSwapProEnabled) {
                                                                ProColorSwapModifiersRow(
                                                                    targetedColor = studioActiveSlot,
                                                                    enabled = true,
                                                                    onDraggingChange = { isAnySliderDragging = it },
                                                                    onUpdateTargetedColor = ::updateStudioActiveSlot
                                                                )
                                                            }

                                                            val studioStyleOptions = if (isStudioColorSwapProEnabled) {
                                                                listOf(
                                                                    PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                                                                    PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders),
                                                                    PipetteControlStyle.ZONES to stringResource(R.string.color_table_mode_zones)
                                                                )
                                                            } else {
                                                                listOf(
                                                                    PipetteControlStyle.TABLE to stringResource(R.string.color_table_mode_pad),
                                                                    PipetteControlStyle.SLIDERS to stringResource(R.string.color_table_mode_sliders)
                                                                )
                                                            }
                                                            SegmentedChoiceRow(
                                                                options = studioStyleOptions,
                                                                selected = pipetteControlStyle,
                                                                enabled = true,
                                                                modifier = Modifier.alpha(ghostChromeAlpha),
                                                                onSelect = { pipetteControlStyle = it }
                                                            )

                                                            if (pipetteControlStyle == PipetteControlStyle.ZONES) {
                                                                ColorZonesCurveEditor(
                                                                    colorZones = editConfig.colorBands.colorZones,
                                                                    hueBins = liveHistogram.hueBins,
                                                                    enabled = true,
                                                                    onUpdateColorZones = { zones ->
                                                                        editConfig = editConfig.copy(
                                                                            colorBands = editConfig.colorBands.copy(colorZones = zones)
                                                                        )
                                                                    },
                                                                    onDraggingChange = { isAnySliderDragging = it }
                                                                )
                                                            } else if (pipetteControlStyle == PipetteControlStyle.TABLE) {
                                                                ContinuousColorTablePad(
                                                                    targetedColor = studioActiveSlot,
                                                                    enabled = true,
                                                                    padHeight = 88.dp,
                                                                    showQuickSwatches = true,
                                                                    onDraggingChange = { isAnySliderDragging = it },
                                                                    onToggleColorPop = {
                                                                        val nextPop = !studioActiveSlot.colorPop
                                                                        val nextSat = if (nextPop && studioActiveSlot.deltaSat <= -0.80f) 0f else studioActiveSlot.deltaSat
                                                                        updateStudioActiveSlot(
                                                                            studioActiveSlot.copy(
                                                                                colorPop = nextPop,
                                                                                deltaSat = nextSat
                                                                            )
                                                                        )
                                                                        showEditorStatus(
                                                                            context.getString(
                                                                                if (nextPop) R.string.status_color_pop_on else R.string.status_color_pop_off
                                                                            )
                                                                        )
                                                                    },
                                                                    onResetAll = {
                                                                        updateStudioActiveSlot(
                                                                            studioActiveSlot.copy(
                                                                                deltaHue = 0f,
                                                                                deltaSat = 0f,
                                                                                deltaLum = 0f,
                                                                                colorPop = false,
                                                                                invertMask = false,
                                                                                skinProtect = false,
                                                                                uniformity = 0f,
                                                                                perceptualMode = false
                                                                            )
                                                                        )
                                                                    },
                                                                    onColorTransformChange = { dHue, dSat, dLum ->
                                                                        val clearPop = dSat <= -0.85f && studioActiveSlot.colorPop
                                                                        updateStudioActiveSlot(
                                                                            studioActiveSlot.copy(
                                                                                deltaHue = dHue,
                                                                                deltaSat = dSat,
                                                                                deltaLum = dLum,
                                                                                colorPop = if (clearPop) false else studioActiveSlot.colorPop
                                                                            )
                                                                        )
                                                                    }
                                                                )
                                                            } else {
                                                            SegmentedChoiceRow(
                                                                options = listOf(
                                                                    PointColorSubSlider.TON to "${stringResource(R.string.sub_tint)} · ${formatSigned(studioActiveSlot.deltaHue)}°",
                                                                    PointColorSubSlider.DOYGUNLUK to "${stringResource(R.string.sub_sat_short)} · ${formatSigned(studioActiveSlot.deltaSat * 100f)}%",
                                                                    PointColorSubSlider.PARLAKLIK to "${stringResource(R.string.sub_lum_short)} · ${formatSigned(studioActiveSlot.deltaLum * 100f)}%"
                                                                ),
                                                                selected = activePointSubSlider,
                                                                enabled = true,
                                                                modifier = Modifier.alpha(ghostChromeAlpha),
                                                                onSelect = { activePointSubSlider = it }
                                                            )

                                                            when (activePointSubSlider) {
                                                                PointColorSubSlider.TON -> {
                                                                    val spectrum = remember(studioActiveSlot.targetHue) {
                                                                        List(9) { idx ->
                                                                            val h = (((studioActiveSlot.targetHue - 180f + idx * 45f) % 360f + 360f) % 360f).coerceIn(0f, 359.99f)
                                                                            Color.hsv(h, 0.88f, 0.96f)
                                                                        }
                                                                    }
                                                                    ProGradientSliderRow(
                                                                        label = stringResource(R.string.slider_point_hue),
                                                                        valueBadge = "${formatSigned(studioActiveSlot.deltaHue)}°",
                                                                        isModified = abs(studioActiveSlot.deltaHue) > 0.5f,
                                                                        value = studioActiveSlot.deltaHue,
                                                                        defaultValue = 0f,
                                                                        snapTolerance = 5f,
                                                                        valueRange = -180f..180f,
                                                                        enabled = true,
                                                                        gradient = Brush.horizontalGradient(spectrum),
                                                                        onDraggingChange = { isAnySliderDragging = it },
                                                                        onStepMinus = { updateStudioActiveSlot(studioActiveSlot.copy(deltaHue = (studioActiveSlot.deltaHue - 10f).coerceIn(-180f, 180f))) },
                                                                        onStepPlus = { updateStudioActiveSlot(studioActiveSlot.copy(deltaHue = (studioActiveSlot.deltaHue + 10f).coerceIn(-180f, 180f))) },
                                                                        onReset = { updateStudioActiveSlot(studioActiveSlot.copy(deltaHue = 0f)) },
                                                                        onValueChange = { updateStudioActiveSlot(studioActiveSlot.copy(deltaHue = it)) }
                                                                    )
                                                                }
                                                                PointColorSubSlider.DOYGUNLUK -> ProGradientSliderRow(
                                                                    label = stringResource(R.string.slider_point_sat),
                                                                    valueBadge = "${formatSigned(studioActiveSlot.deltaSat * 100f)}%",
                                                                    isModified = abs(studioActiveSlot.deltaSat) > 0.02f,
                                                                    value = studioActiveSlot.deltaSat,
                                                                    defaultValue = 0f,
                                                                    snapTolerance = 0.05f,
                                                                    valueRange = -1f..1f,
                                                                    enabled = true,
                                                                    gradient = Brush.horizontalGradient(listOf(Color(0xFF64748B), Color(0xFF22C55E), Color(0xFFF59E0B), Color(0xFFEF4444))),
                                                                    onDraggingChange = { isAnySliderDragging = it },
                                                                    onStepMinus = { updateStudioActiveSlot(studioActiveSlot.copy(deltaSat = (studioActiveSlot.deltaSat - 0.05f).coerceIn(-1f, 1f))) },
                                                                    onStepPlus = { updateStudioActiveSlot(studioActiveSlot.copy(deltaSat = (studioActiveSlot.deltaSat + 0.05f).coerceIn(-1f, 1f))) },
                                                                    onReset = { updateStudioActiveSlot(studioActiveSlot.copy(deltaSat = 0f)) },
                                                                    onValueChange = { updateStudioActiveSlot(studioActiveSlot.copy(deltaSat = it)) }
                                                                )
                                                                PointColorSubSlider.PARLAKLIK -> ProGradientSliderRow(
                                                                    label = stringResource(R.string.slider_point_lum),
                                                                    valueBadge = "${formatSigned(studioActiveSlot.deltaLum * 100f)}%",
                                                                    isModified = abs(studioActiveSlot.deltaLum) > 0.02f,
                                                                    value = studioActiveSlot.deltaLum,
                                                                    defaultValue = 0f,
                                                                    snapTolerance = 0.05f,
                                                                    valueRange = -1f..1f,
                                                                    enabled = true,
                                                                    gradient = Brush.horizontalGradient(listOf(Color(0xFF334155), Color.White)),
                                                                    onDraggingChange = { isAnySliderDragging = it },
                                                                    onStepMinus = { updateStudioActiveSlot(studioActiveSlot.copy(deltaLum = (studioActiveSlot.deltaLum - 0.05f).coerceIn(-1f, 1f))) },
                                                                    onStepPlus = { updateStudioActiveSlot(studioActiveSlot.copy(deltaLum = (studioActiveSlot.deltaLum + 0.05f).coerceIn(-1f, 1f))) },
                                                                    onReset = { updateStudioActiveSlot(studioActiveSlot.copy(deltaLum = 0f)) },
                                                                    onValueChange = { updateStudioActiveSlot(studioActiveSlot.copy(deltaLum = it)) }
                                                                )
                                                            }
                                                            }
                                                        } else {
                                                            Text(
                                                                text = stringResource(R.string.pipette_empty_hint),
                                                                color = IrPalette.TextSecondary,
                                                                fontSize = 11.sp
                                                            )
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                ActionPillButton(
                                                                    label = stringResource(R.string.action_color_pipette),
                                                                    selected = isPipetteActive,
                                                                    accentColor = IrPalette.IrTeal,
                                                                    enabled = true,
                                                                    modifier = Modifier.weight(1f),
                                                                    leadingIcon = { tint -> PipetteIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                                                                    onClick = {
                                                                        isPipetteActive = true
                                                                        isSpotWbActive = false
                                                                    }
                                                                )
                                                                val hasEmptyProZones = editConfig.colorBands.colorZones.isModified
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(10.dp))
                                                                        .background(
                                                                            when {
                                                                                isStudioColorSwapProEnabled -> IrPalette.IrAmber
                                                                                hasEmptyProZones -> IrPalette.IrAmber.copy(alpha = 0.22f)
                                                                                else -> IrPalette.SurfaceSubtle
                                                                            }
                                                                        )
                                                                        .border(
                                                                            width = if (isStudioColorSwapProEnabled || hasEmptyProZones) 0.9.dp else 0.7.dp,
                                                                            color = if (isStudioColorSwapProEnabled || hasEmptyProZones) IrPalette.IrAmber else Color.White.copy(alpha = 0.12f),
                                                                            shape = RoundedCornerShape(10.dp)
                                                                        )
                                                                        .clickable {
                                                                            isStudioColorSwapProEnabled = !isStudioColorSwapProEnabled
                                                                        }
                                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    Text(
                                                                        text = stringResource(R.string.color_swap_pro_toggle),
                                                                        color = if (isStudioColorSwapProEnabled) Color.Black else IrPalette.IrAmber,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.ExtraBold
                                                                    )
                                                                }
                                                            }
                                                            AnimatedVisibility(visible = isStudioColorSwapProEnabled) {
                                                                ColorZonesCurveEditor(
                                                                    colorZones = editConfig.colorBands.colorZones,
                                                                    hueBins = liveHistogram.hueBins,
                                                                    enabled = true,
                                                                    onUpdateColorZones = { zones ->
                                                                        editConfig = editConfig.copy(
                                                                            colorBands = editConfig.colorBands.copy(colorZones = zones)
                                                                        )
                                                                    },
                                                                    onDraggingChange = { isAnySliderDragging = it }
                                                                )
                                                            }
                                                            LazyRow(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                items(QUICK_SOURCE_COLORS, key = { "ed_src_${it.hue}" }) { src ->
                                                                    Row(
                                                                        modifier = Modifier
                                                                            .height(26.dp)
                                                                            .clip(RoundedCornerShape(50))
                                                                            .background(Color.White.copy(alpha = 0.07f))
                                                                            .border(0.8.dp, Color(src.previewColorInt).copy(alpha = 0.65f), RoundedCornerShape(50))
                                                                            .clickable {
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
                                                                                pipetteControlStyle = PipetteControlStyle.TABLE
                                                                                showEditorStatus(context.getString(R.string.status_color_picked, context.getString(src.labelRes)))
                                                                            }
                                                                            .padding(horizontal = 8.dp),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                    ) {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .size(9.dp)
                                                                                .clip(CircleShape)
                                                                                .background(Color(src.previewColorInt))
                                                                                .border(0.6.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                                                        )
                                                                        Text(
                                                                            text = stringResource(src.labelRes),
                                                                            color = IrPalette.TextPrimary,
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            maxLines = 1
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }

                                                    ColorPanelMode.FILM_LUT -> {
                                                        FilmFxAndLutDeckSection(
                                                            lookGrade = editConfig.lookGrade,
                                                            onUpdateLookGrade = { nextLook ->
                                                                editConfig = editConfig.copy(lookGrade = nextLook)
                                                            },
                                                            savedLuts = savedLuts,
                                                            activeLut = activeLut,
                                                            lutIntensity = lutIntensity,
                                                            onSelectLut = { activeLut = it },
                                                            onLutIntensityChange = { lutIntensity = it },
                                                            onImportCubeClick = { cubePickerLauncher.launch("*/*") },
                                                            onExportCubeClick = {
                                                                coroutineScope.launch(Dispatchers.IO) {
                                                                    CubeLutEngine.exportGradeAsCube(
                                                                        context = context,
                                                                        title = "SpectraS_${activePresetName ?: "Studio"}_${System.currentTimeMillis() / 1000L}",
                                                                        config = editConfig,
                                                                        activeLut = activeLut,
                                                                        lutIntensity = lutIntensity,
                                                                        shareAfterSave = true
                                                                    )
                                                                }
                                                            },
                                                            onDeleteLut = onLutDeleted,
                                                            enabled = true,
                                                            ghostAlpha = ghostChromeAlpha,
                                                            onDraggingChange = { isAnySliderDragging = it }
                                                        )
                                                    }
                                                }
                                            }

                                            EditorTab.LOOKS -> {
                                                // Aktif deneyim modunun görünümleri en başta olacak şekilde tüm görünümler + Özel Kaydet
                                                val allLooks = remember(savedPresets, experienceMode) {
                                                    getAllBuiltInPresetsForMode(experienceMode) + savedPresets
                                                }
                                                LazyRow(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    item(key = "save_new_look") {
                                                        Box(
                                                            modifier = Modifier
                                                                .height(48.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(IrPalette.IrAmber.copy(alpha = 0.14f))
                                                                .border(0.9.dp, IrPalette.IrAmber.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                                                .clickable { showSavePresetDialog = true }
                                                                .padding(horizontal = 10.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = stringResource(R.string.dialog_presets_new),
                                                                color = IrPalette.IrAmber,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                    item(key = "scan_qr_look") {
                                                        Box(
                                                            modifier = Modifier
                                                                .height(48.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(IrPalette.IrTeal.copy(alpha = 0.14f))
                                                                .border(0.9.dp, IrPalette.IrTeal.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                                                .clickable { qrScanLauncher.launch("image/*") }
                                                                .padding(horizontal = 10.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = "QR",
                                                                color = IrPalette.IrTeal,
                                                                fontSize = 11.sp,
                                                                fontFamily = FontFamily.Monospace,
                                                                fontWeight = FontWeight.ExtraBold
                                                            )
                                                        }
                                                    }
                                                    items(allLooks, key = { "${it.isBuiltIn}_${it.name}" }) { preset ->
                                                        val isSel = abs(editConfig.kelvin - preset.kelvin) < 5f &&
                                                            abs(editConfig.tint - preset.tint) < 1f &&
                                                            editConfig.channelSwap == preset.channelSwap &&
                                                            editConfig.colorBands == preset.colorBands
                                                        val dotC = Color(preset.accentHex)
                                                        Column(
                                                            modifier = Modifier
                                                                .height(48.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(if (isSel) dotC.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                                                                .border(
                                                                    0.9.dp,
                                                                    if (isSel) dotC else IrPalette.BorderSubtle,
                                                                    RoundedCornerShape(10.dp)
                                                                )
                                                                .clickable { applyPresetToEditor(preset) }
                                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                                            verticalArrangement = Arrangement.Center,
                                                            horizontalAlignment = Alignment.Start
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(8.dp)
                                                                        .clip(CircleShape)
                                                                        .background(dotC)
                                                                )
                                                                Text(
                                                                    text = preset.name,
                                                                    color = if (isSel) dotC else IrPalette.TextPrimary,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 1
                                                                )
                                                                if (!preset.isBuiltIn) {
                                                                    Text(
                                                                        text = "✕",
                                                                        color = IrPalette.TextTertiary,
                                                                        fontSize = 10.sp,
                                                                        modifier = Modifier
                                                                            .clip(CircleShape)
                                                                            .clickable {
                                                                                onDeleteCustomPreset(preset)
                                                                                showEditorStatus(context.getString(R.string.status_preset_deleted, preset.name))
                                                                            }
                                                                            .padding(horizontal = 3.dp)
                                                                    )
                                                                }
                                                            }
                                                            if (preset.channelSwap) {
                                                                Text(
                                                                    text = strBadgeSwap,
                                                                    color = IrPalette.IrCyan,
                                                                    fontSize = 9.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Alt Stüdyo Sekme Çubuğu (kaydırarak gizle/aç)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(ghostChromeAlpha)
                                        .pointerInput(Unit) {
                                            detectVerticalDragGestures { _, dragAmount ->
                                                if (dragAmount > 14f) isDeckCollapsed = true
                                                else if (dragAmount < -14f) isDeckCollapsed = false
                                            }
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.05f))
                                            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                            .padding(2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        val tabs = listOf(
                                            Triple(EditorTab.LOOKS, stringResource(R.string.editor_tab_looks), false),
                                            Triple(EditorTab.WB, stringResource(R.string.chip_wb), editConfig.isWbModified),
                                            Triple(EditorTab.EXPOSURE, stringResource(R.string.chip_exposure), editConfig.isExposureModified),
                                            Triple(EditorTab.COLOR, stringResource(R.string.chip_color), editConfig.isColorModified || activeLut != null)
                                        )
                                        tabs.forEach { (tab, title, mod) ->
                                            TabChip(
                                                title = title,
                                                selected = activeTab == tab && !isDeckCollapsed,
                                                hasActiveIndicator = mod,
                                                modifier = Modifier.weight(1f),
                                                icon = { tint ->
                                                    when (tab) {
                                                        EditorTab.LOOKS -> PresetStarIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                        EditorTab.WB -> WhiteBalanceIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                        EditorTab.EXPOSURE -> ExposureIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                        EditorTab.COLOR -> ColorWheelIcon(tint = tint, modifier = Modifier.size(13.dp))
                                                    }
                                                },
                                                onClick = {
                                                    if (activeTab == tab && !isDeckCollapsed) {
                                                        isDeckCollapsed = true
                                                    } else {
                                                        activeTab = tab
                                                        isDeckCollapsed = false
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    val chevronRot by animateFloatAsState(
                                        targetValue = if (isDeckCollapsed) 180f else 0f,
                                        animationSpec = tween(200),
                                        label = "edChevronRot"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .semantics { contentDescription = strPanelCd }
                                            .clip(CircleShape)
                                            .clickable { isDeckCollapsed = !isDeckCollapsed },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (isDeckCollapsed) IrPalette.IrAmber.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.06f))
                                                .border(0.8.dp, if (isDeckCollapsed) IrPalette.IrAmber else IrPalette.BorderSubtle, RoundedCornerShape(9.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ChevronIcon(
                                                tint = if (isDeckCollapsed) IrPalette.IrAmber else IrPalette.TextPrimary,
                                                modifier = Modifier.size(14.dp).rotate(chevronRot)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                CircularProgressIndicator(color = IrPalette.IrAmber, strokeWidth = 2.5.dp)
            }
        }

        // 3) KOMPAKT ALT STÜDYO İŞLEM ÇUBUĞU: Sistem Galerisi · Kırp · Toplu · R↔B · Reels · Sıfırla · Kaydet
        if (hasMedia) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(IrPalette.VoidBlack)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickPillAction(
                    text = stringResource(R.string.editor_open_sys_gallery),
                    compact = true,
                    enabled = true,
                    leadingIcon = { tint -> GalleryIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                    onClick = {
                        if (!openGallerySafely(context, lastExportedUri ?: currentUri)) {
                            showEditorStatus(context.getString(R.string.status_gallery_open_failed))
                        }
                    }
                )

                LazyRow(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (!isVideoMedia) {
                        item(key = "act_crop") {
                            QuickPillAction(
                                text = stringResource(R.string.crop_btn_short),
                                highlighted = cropConfig.isModified,
                                compact = true,
                                enabled = !isSavingPhoto && !isBatchExporting,
                                onClick = { showCropDialog = true }
                            )
                        }
                        item(key = "act_batch") {
                            QuickPillAction(
                                text = stringResource(R.string.batch_btn_short),
                                highlighted = false,
                                compact = true,
                                enabled = !isSavingPhoto && !isBatchExporting && !isExportingReel,
                                onClick = { batchPickerLauncher.launch("image/*") }
                            )
                        }
                    }

                    item(key = "act_swap") {
                        QuickPillAction(
                            text = strBadgeSwap,
                            highlighted = editConfig.channelSwap,
                            compact = true,
                            enabled = true,
                            leadingIcon = { tint -> SwapChannelIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                            onClick = {
                                val next = !editConfig.channelSwap
                                editConfig = editConfig.copy(channelSwap = next)
                                showEditorStatus(
                                    context.getString(
                                        if (next) R.string.status_channel_swap_on
                                        else R.string.status_channel_swap_off
                                    )
                                )
                            }
                        )
                    }

                    if (!isVideoMedia) {
                        item(key = "act_reel") {
                            QuickPillAction(
                                text = stringResource(R.string.reel_btn_short),
                                highlighted = false,
                                compact = true,
                                enabled = !isSavingPhoto && !isExportingReel,
                                onClick = {
                                    exportDialogIsVideo = true
                                    showExportStyleDialog = true
                                }
                            )
                        }
                    }

                    item(key = "act_reset") {
                        val canReset = editConfig.hasAnyEdit || activeLut != null || cropConfig.isModified
                        QuickPillAction(
                            text = stringResource(R.string.dialog_confirm),
                            highlighted = canReset,
                            compact = true,
                            enabled = canReset,
                            leadingIcon = { tint -> ResetIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                            onClick = {
                                editConfig = PhotoEditConfig()
                                activeLut = null
                                lutIntensity = 1f
                                cropConfig = StudioCropConfig()
                                splitWipeActive = false
                                activePresetName = null
                                isSpotWbActive = false
                                isPipetteActive = false
                                showEditorStatus(context.getString(R.string.editor_reset_done))
                            }
                        )
                    }
                }

                QuickPillAction(
                    text = if (isSavingPhoto || isExportingVideo) {
                        stringResource(R.string.editor_saving)
                    } else if (isVideoMedia) {
                        stringResource(R.string.reel_save_mp4)
                    } else {
                        stringResource(R.string.editor_save)
                    },
                    highlighted = true,
                    compact = true,
                    enabled = !isSavingPhoto && !isExportingReel && !isExportingVideo && !isBatchExporting,
                    leadingIcon = { tint -> SaveIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                    onClick = {
                        if (isVideoMedia) {
                            exportGalleryVideo(andShare = false)
                        } else {
                            exportPhoto(andShare = false)
                        }
                    }
                )
            }
        }
    }

    // Canlı Önizlemeli Kaydetme & Paylaşım Stili Diyaloğu (Fotoğraf Kartları + Tek Tuş Reels MP4 Videosu)
    if (showExportStyleDialog && hasPhoto) {
        var previewCardBmp by remember { mutableStateOf<Bitmap?>(null) }

        LaunchedEffect(exportStyle, exportDialogIsVideo, selectedReelStyle, editConfig, sourcePreviewBitmap, activePresetName, activeLut, lutIntensity) {
            val baseSrc = sourcePreviewBitmap ?: return@LaunchedEffect
            val previewLayoutStyle = if (exportDialogIsVideo) {
                when (selectedReelStyle) {
                    StudioReelStyle.WIPE_REVEAL -> ExportLayoutStyle.BEFORE_AFTER
                    StudioReelStyle.COLOR_CYCLE -> ExportLayoutStyle.FILM_FRAME
                    StudioReelStyle.COLOR_POP_REVEAL -> ExportLayoutStyle.BEFORE_AFTER
                }
            } else {
                exportStyle
            }
            val rendered = withContext(Dispatchers.Default) {
                var scaledOrig: Bitmap? = null
                var gradedPrev: Bitmap? = null
                try {
                    val maxPrev = 520
                    val scale = (maxPrev.toFloat() / maxOf(baseSrc.width, baseSrc.height).coerceAtLeast(1)).coerceAtMost(1f)
                    val pw = (baseSrc.width * scale).roundToInt().coerceAtLeast(64)
                    val ph = (baseSrc.height * scale).roundToInt().coerceAtLeast(64)
                    scaledOrig = Bitmap.createScaledBitmap(baseSrc, pw, ph, true)
                    val previewConfig = if (exportDialogIsVideo && selectedReelStyle == StudioReelStyle.COLOR_POP_REVEAL && editConfig.targetedColor.isActive) {
                        editConfig.copy(targetedColor = editConfig.targetedColor.copy(colorPop = true))
                    } else {
                        editConfig
                    }
                    gradedPrev = applyFullPhotoEditToBitmap(
                        source = scaledOrig,
                        config = previewConfig,
                        activeLut = activeLut,
                        lutIntensity = lutIntensity,
                        bakeDateStamp = true
                    )
                    val caption = "${baseSrc.width}×${baseSrc.height}  ·  λ ${liveHistogram.peakWavelengthNm}nm"
                    val out = buildExportStyleBitmap(
                        context = context,
                        original = scaledOrig,
                        graded = gradedPrev,
                        style = previewLayoutStyle,
                        config = previewConfig,
                        activePresetName = activePresetName,
                        metaCaption = caption
                    )
                    if (out === gradedPrev) out.copy(Bitmap.Config.ARGB_8888, false) else out
                } catch (_: Throwable) {
                    null
                } finally {
                    if (gradedPrev != null && gradedPrev !== scaledOrig) gradedPrev.recycle()
                    scaledOrig?.recycle()
                }
            }
            previewCardBmp = rendered
        }

        Dialog(onDismissRequest = { if (!isExportingReel) showExportStyleDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(IrPalette.SurfaceElevated)
                    .border(1.dp, IrPalette.BorderBright, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.export_style_title),
                        color = IrPalette.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (!isExportingReel) {
                        Text(
                            text = "✕",
                            color = IrPalette.TextSecondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showExportStyleDialog = false }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Üst Sekme: Fotoğraf Kartı | Reels Videosu (MP4)
                SegmentedChoiceRow(
                    options = listOf(
                        false to stringResource(R.string.export_tab_photo_card),
                        true to stringResource(R.string.export_tab_reel_mp4)
                    ),
                    selected = exportDialogIsVideo,
                    enabled = !isExportingReel && !isSavingPhoto,
                    onSelect = { exportDialogIsVideo = it }
                )

                // Canlı kart önizlemesi
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF06080D))
                        .border(0.9.dp, IrPalette.BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewCardBmp
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.export_style_title),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator(
                            color = IrPalette.IrTeal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    if (exportDialogIsVideo) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xD9EF4444))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "▶ 1080p · 30fps MP4",
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                if (!exportDialogIsVideo) {
                    // 4 Fotoğraf Kartı Stili (2×2 ızgara) + 5. Tam Genişlik QR Tarif Kartı
                    val styleItems = listOf(
                        Triple(ExportLayoutStyle.ORIGINAL, R.string.export_style_clean, R.string.export_style_clean_desc),
                        Triple(ExportLayoutStyle.FILM_FRAME, R.string.export_style_film, R.string.export_style_film_desc),
                        Triple(ExportLayoutStyle.BEFORE_AFTER, R.string.export_style_split, R.string.export_style_split_desc),
                        Triple(ExportLayoutStyle.SIDE_BY_SIDE, R.string.export_style_collage, R.string.export_style_collage_desc)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        styleItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                pair.forEach { (style, titleRes, descRes) ->
                                    val selected = exportStyle == style
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) IrPalette.IrTeal.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                                            .border(
                                                width = if (selected) 1.4.dp else 0.8.dp,
                                                color = if (selected) IrPalette.IrTeal else IrPalette.BorderSubtle,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                exportStyle = style
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(titleRes),
                                            color = if (selected) IrPalette.IrTeal else IrPalette.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(descRes),
                                            color = IrPalette.TextSecondary,
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        val qrSelected = exportStyle == ExportLayoutStyle.QR_RECIPE_CARD
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (qrSelected) IrPalette.IrTeal.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                                .border(
                                    width = if (qrSelected) 1.4.dp else 0.8.dp,
                                    color = if (qrSelected) IrPalette.IrTeal else IrPalette.BorderSubtle,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    exportStyle = ExportLayoutStyle.QR_RECIPE_CARD
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.export_style_qr),
                                    color = if (qrSelected) IrPalette.IrTeal else IrPalette.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.export_style_qr_desc),
                                    color = IrPalette.TextSecondary,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "QR",
                                color = if (qrSelected) Color.Black else IrPalette.IrTeal,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (qrSelected) IrPalette.IrTeal else IrPalette.IrTeal.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Fotoğraf Kartı Alt Aksiyonları
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val chosen = exportStyle
                                showExportStyleDialog = false
                                exportPhoto(andShare = false, styleOverride = chosen)
                            },
                            enabled = !isSavingPhoto,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.IrAmber.copy(alpha = 0.75f)),
                            modifier = Modifier.weight(1f).height(42.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                SaveIcon(tint = IrPalette.IrAmber, modifier = Modifier.size(14.dp))
                                Text(
                                    text = stringResource(R.string.editor_save),
                                    color = IrPalette.IrAmber,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val chosen = exportStyle
                                showExportStyleDialog = false
                                exportPhoto(andShare = true, styleOverride = chosen)
                            },
                            enabled = !isSavingPhoto,
                            colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrTeal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.25f).height(42.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                ShareIcon(tint = Color.Black, modifier = Modifier.size(14.dp))
                                Text(
                                    text = stringResource(R.string.export_style_save_share),
                                    color = Color.Black,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    // 3 Reels Dönüşüm Videosu Stili (MP4)
                    val reelItems = listOf(
                        Triple(StudioReelStyle.WIPE_REVEAL, R.string.reel_style_wipe, R.string.reel_style_wipe_desc),
                        Triple(StudioReelStyle.COLOR_CYCLE, R.string.reel_style_cycle, R.string.reel_style_cycle_desc),
                        Triple(StudioReelStyle.COLOR_POP_REVEAL, R.string.reel_style_pop, R.string.reel_style_pop_desc)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        reelItems.forEach { (rStyle, titleRes, descRes) ->
                            val selected = selectedReelStyle == rStyle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) IrPalette.IrTeal.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                                    .border(
                                        width = if (selected) 1.4.dp else 0.8.dp,
                                        color = if (selected) IrPalette.IrTeal else IrPalette.BorderSubtle,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !isExportingReel) {
                                        selectedReelStyle = rStyle
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(titleRes),
                                        color = if (selected) IrPalette.IrTeal else IrPalette.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(descRes),
                                        color = IrPalette.TextSecondary,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (selected) "●" else "○",
                                    color = if (selected) IrPalette.IrTeal else IrPalette.TextTertiary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }

                    if (isExportingReel) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.reel_exporting_label),
                                    color = IrPalette.IrTeal,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${(reelExportProgress * 100f).roundToInt()}%",
                                    color = IrPalette.TextPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { reelExportProgress.coerceIn(0f, 1f) },
                                color = IrPalette.IrTeal,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { exportReelVideo(andShare = false, style = selectedReelStyle) },
                                enabled = !isSavingPhoto && !isExportingReel,
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, IrPalette.IrAmber.copy(alpha = 0.75f)),
                                modifier = Modifier.weight(1f).height(42.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.reel_save_mp4),
                                    color = IrPalette.IrAmber,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { exportReelVideo(andShare = true, style = selectedReelStyle) },
                                enabled = !isSavingPhoto && !isExportingReel,
                                colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrTeal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.25f).height(42.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    ShareIcon(tint = Color.Black, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = stringResource(R.string.reel_share_mp4),
                                        color = Color.Black,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Stüdyo ayarlarını ortak Özel Ön Ayar olarak kaydetme diyalogu (Canlı Kamerada da çalışır!)
    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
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
                        text = "$strWbShort ${editConfig.kelvin.toInt()}K · $strTintShort ${formatSigned(editConfig.tint)} · C ${String.format(appLocale, "%.2f", editConfig.contrast)}x · S ${String.format(appLocale, "%.2f", editConfig.saturation)}x${if (editConfig.channelSwap) " · $strBadgeSwap" else ""}",
                        color = IrPalette.IrAmber,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it },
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
                    onClick = {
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
                            showEditorStatus(context.getString(R.string.status_preset_saved, trimmed))
                        } else {
                            showEditorStatus(context.getString(R.string.status_enter_name))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IrPalette.IrAmber)
                ) {
                    Text(stringResource(R.string.dialog_save), color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text(stringResource(R.string.dialog_cancel), color = IrPalette.TextSecondary)
                }
            }
        )
    }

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
        Dialog(onDismissRequest = {}) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(IrPalette.SurfaceElevated)
                    .border(1.dp, IrPalette.IrTeal.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.video_studio_exporting),
                        color = IrPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${(videoExportProgress * 100f).roundToInt()}%",
                        color = IrPalette.IrTeal,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { videoExportProgress.coerceIn(0.02f, 1f) },
                    color = IrPalette.IrTeal,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = !isCancellingVideoExport,
                        onClick = {
                            isCancellingVideoExport = true
                            videoExportCancelFlag?.set(true)
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = if (isCancellingVideoExport) IrPalette.TextSecondary else IrPalette.IrCoral,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
