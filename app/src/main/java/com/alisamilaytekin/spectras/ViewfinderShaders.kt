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
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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

internal const val HSL_SKSL = """
    uniform shader uContent;
    uniform shader uLut;
    uniform shader uCurveLut;
    uniform shader uZonesLut;
    uniform vec2 uResolution;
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
    uniform float uActive;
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
    uniform float uFocusPeaking;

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

        // A) Edge-guarded luminance-only optical unsharp mask (keeps skin smooth & eyes razor-sharp)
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

        // A.5) Camera Raw midtone local contrast (Clarity)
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

        // B-E) Pro Lightroom Look Grade (WB + Soft-Shoulder Exposure + Tone Zones + Dehaze + Tone Curve + Vibrance + 3-Way Split Toning)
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

        // 0) Kızılötesi R↔B Kanal Takası
        if (uChannelSwap > 0.5) {
            rgb = rgb.bgr;
        }

        // 1) 12-Bantlı Sık Renk Histogramı Mikseri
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

        // 1b) Darktable Color Zones 360° Spline LUT (Hue vs Hue / Sat / Lum)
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

        // 2) Noktasal Renk Pipeti katmanı (4-noktalı asimetrik Hue + S/L parametrik maske + Invert/Skin/Uniformity + Canlı Maske Önizleme)
        if (uActive > 0.5) {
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
                vec2 safeResS = max(uResolution, vec2(1.0, 1.0));
                vec2 uvS = fragCoord / safeResS;
                vec2 dS = (uvS - uSpatialMask.xy) * vec2(safeResS.x / safeResS.y, 1.0);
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

        // F) True Channel-Mixed Monochrome (e.g. Fujifilm Acros B&W)
        if (uMonoMix > 0.004) {
            float mono = clamp(dot(rgb, uBwWeights), 0.0, 1.0);
            rgb = mix(rgb, vec3(mono), clamp(uMonoMix, 0.0, 1.0));
        }

        // G) 3D .cube LUT trilinear lookup on 1024x32 pixel atlas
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

        // H) Cinestill 800T / Aerochrome Optical Halation + Vignette + 35mm Film Grain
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

        // I) Live Split-Screen Wipe (Before on left, After on right)
        if (uSplitWipePos > 0.01 && uSplitWipePos < 0.99) {
            if (uv.x < uSplitWipePos) {
                rgb = origSourceRgb;
            }
            if (abs(uv.x - uSplitWipePos) * safeRes.x < 1.8) {
                rgb = mix(rgb, vec3(0.88, 1.0, 0.98), 0.92);
            }
        }

        // J) Live Viewfinder Focus Peaking (manual focus sharpness highlight, never baked into JPEG)
        if (uFocusPeaking > 0.5) {
            float lN = dot(uContent.eval(fragCoord + vec2(0.0, -2.0)).rgb, vec3(0.2126, 0.7152, 0.0722));
            float lS = dot(uContent.eval(fragCoord + vec2(0.0,  2.0)).rgb, vec3(0.2126, 0.7152, 0.0722));
            float lW = dot(uContent.eval(fragCoord + vec2(-2.0, 0.0)).rgb, vec3(0.2126, 0.7152, 0.0722));
            float lE = dot(uContent.eval(fragCoord + vec2( 2.0, 0.0)).rgb, vec3(0.2126, 0.7152, 0.0722));
            float edgeMag = abs(lN - lS) + abs(lW - lE);
            float peakMask = smoothstep(0.16, 0.34, edgeMag);
            rgb = mix(rgb, vec3(0.22, 0.88, 1.0), peakMask * 0.88);
        }

        return vec4(clamp(rgb, 0.0, 1.0), color.a);
    }
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun buildHslRuntimeShader(
    width: Float,
    height: Float,
    config: TargetedColorConfig,
    colorBands: ColorBandsConfig = ColorBandsConfig(),
    channelSwap: Boolean = false,
    lookGrade: LookGradeParams = LookGradeParams(),
    bypass: Boolean = false,
    focusPeaking: Boolean = false,
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    splitWipePos: Float = -1f,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0
): RuntimeShader {
    val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config, maskPreviewSlotIndex) else config
    val activeMaskPreview = !bypass && activeMaskSlot.isActive && maskPreview
    val hasPoint = !bypass && (config.hasEffect || activeMaskPreview)
    val hasBandMod = !bypass && colorBands.hasBandModification
    val hasZones = !bypass && colorBands.colorZones.isModified
    val hasLook = !bypass && lookGrade.isActive
    val activeSwap = !bypass && channelSwap
    val hasLut = !bypass && activeLut != null && lutIntensity > 0.004f

    val shader = RuntimeShader(HSL_SKSL)
    shader.setInputShader("uLut", CubeLutEngine.createAgslLutShader(if (hasLut) activeLut else null))
    val hasCurve = hasLook && lookGrade.toneCurve.isModified
    shader.setInputShader(
        "uCurveLut",
        if (hasCurve) CurveTextureCache.createAgslCurveShader(lookGrade.toneCurve)
        else CurveTextureCache.DUMMY_CURVE_SHADER
    )
    shader.setInputShader(
        "uZonesLut",
        if (hasZones) ColorZonesTextureCache.createAgslZonesShader(colorBands.colorZones)
        else ColorZonesTextureCache.DUMMY_ZONES_SHADER
    )
    shader.setFloatUniform(
        "uResolution",
        width.coerceAtLeast(1f),
        height.coerceAtLeast(1f)
    )
    val (wbR, wbG, wbB) = if (hasLook) computeLookWbGains(lookGrade.tempShift, lookGrade.tintShift) else Triple(1f, 1f, 1f)
    val hasSplit = hasLook && lookGrade.hasSplitToning
    val (shR, shG, shB) = if (hasSplit) computeSplitWheelTint(lookGrade.shadowHue, lookGrade.shadowSat) else Triple(0f, 0f, 0f)
    val (midR, midG, midB) = if (hasSplit) computeSplitWheelTint(lookGrade.midtoneHue, lookGrade.midtoneSat) else Triple(0f, 0f, 0f)
    val (hiR, hiG, hiB) = if (hasSplit) computeSplitWheelTint(lookGrade.highlightHue, lookGrade.highlightSat) else Triple(0f, 0f, 0f)

    shader.setFloatUniform("uLookActive", if (hasLook) 1.0f else 0.0f)
    shader.setFloatUniform("uLookSharpness", if (hasLook) lookGrade.sharpness else 0.0f)
    shader.setFloatUniform("uClarity", if (hasLook) lookGrade.clarity else 0.0f)
    shader.setFloatUniform("uLookWbGains", wbR, wbG, wbB)
    shader.setFloatUniform("uLookExpScale", if (hasLook) 2.0f.pow(lookGrade.exposureEv) else 1.0f)
    shader.setFloatUniform("uLookContrast", if (hasLook) lookGrade.contrast else 0.0f)
    shader.setFloatUniform("uLookHighlights", if (hasLook) lookGrade.highlights else 0.0f)
    shader.setFloatUniform("uLookShadows", if (hasLook) lookGrade.shadows else 0.0f)
    shader.setFloatUniform("uLookWhites", if (hasLook) lookGrade.whites else 0.0f)
    shader.setFloatUniform("uLookBlacks", if (hasLook) lookGrade.blacks else 0.0f)
    shader.setFloatUniform("uDehaze", if (hasLook) lookGrade.dehaze else 0.0f)
    shader.setFloatUniform("uCurveActive", if (hasCurve) 1.0f else 0.0f)
    shader.setFloatUniform("uLookVibrance", if (hasLook) lookGrade.vibrance else 0.0f)
    shader.setFloatUniform("uLookSat", if (hasLook) lookGrade.saturation else 0.0f)
    shader.setFloatUniform("uSplitActive", if (hasSplit) 1.0f else 0.0f)
    shader.setFloatUniform("uSplitShadow", shR, shG, shB)
    shader.setFloatUniform("uSplitMid", midR, midG, midB)
    shader.setFloatUniform("uSplitHigh", hiR, hiG, hiB)
    shader.setFloatUniform("uMonoMix", if (hasLook) lookGrade.monochromeMix else 0.0f)
    shader.setFloatUniform("uBwWeights", lookGrade.bwWeightR, lookGrade.bwWeightG, lookGrade.bwWeightB)
    shader.setFloatUniform("uHalation", if (hasLook) lookGrade.halation else 0.0f)
    shader.setFloatUniform("uGrain", if (hasLook) lookGrade.grain else 0.0f)
    shader.setFloatUniform("uVignette", if (hasLook) lookGrade.vignette else 0.0f)
    shader.setFloatUniform("uLutIntensity", if (hasLut) lutIntensity.coerceIn(0f, 1f) else 0.0f)
    shader.setFloatUniform("uSplitWipePos", if (!bypass) splitWipePos else -1.0f)

    val slot0UniformSrc = if (activeMaskPreview) activeMaskSlot else config
    shader.setFloatUniform("uChannelSwap", if (activeSwap) 1.0f else 0.0f)
    shader.setFloatUniform("uTargetHue", slot0UniformSrc.targetHue)
    shader.setFloatUniform(
        "uHueBounds",
        slot0UniformSrc.effectiveHueWidthLow,
        slot0UniformSrc.effectiveHueWidthHigh,
        slot0UniformSrc.effectiveHueFeatherLow,
        slot0UniformSrc.effectiveHueFeatherHigh
    )
    shader.setFloatUniform("uSatLumMask", slot0UniformSrc.satMin, slot0UniformSrc.satMax, slot0UniformSrc.lumMin, slot0UniformSrc.lumMax)
    shader.setFloatUniform("uSatLumFeather", slot0UniformSrc.satFeather, slot0UniformSrc.lumFeather)
    shader.setFloatUniform("uDeltaHue", config.deltaHue)
    shader.setFloatUniform("uDeltaSat", config.deltaSat)
    shader.setFloatUniform("uDeltaLum", config.deltaLum)
    shader.setFloatUniform("uColorPop", if (config.colorPop) 1.0f else 0.0f)
    shader.setFloatUniform("uMaskPreview", if (activeMaskPreview) 1.0f else 0.0f)
    shader.setFloatUniform(
        "uPointModifiers",
        if (slot0UniformSrc.invertMask) 1.0f else 0.0f,
        if (slot0UniformSrc.skinProtect) 1.0f else 0.0f,
        slot0UniformSrc.uniformity.coerceIn(0f, 1f)
    )
    shader.setFloatUniform("uPerceptualMode", if (config.perceptualMode) 1.0f else 0.0f)
    shader.setFloatUniform(
        "uSpatialMask",
        config.spatialCenterX,
        config.spatialCenterY,
        config.spatialRadius,
        config.spatialFeather
    )
    shader.setFloatUniform(
        "uSpatialMode",
        if (!config.spatialEnabled) 0.0f else if (config.spatialInvert) -1.0f else 1.0f
    )
    val extras = config.extraSlots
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
    shader.setFloatUniform("uActive", if (hasPoint) 1.0f else 0.0f)
    shader.setFloatUniform("uBandsActive", if (hasBandMod) 1.0f else 0.0f)
    shader.setFloatUniform("uZonesActive", if (hasZones) 1.0f else 0.0f)
    val b = colorBands.bands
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
    shader.setFloatUniform("uFocusPeaking", if (focusPeaking) 1.0f else 0.0f)
    return shader
}

internal fun updateTextureViewShader(
    view: TextureView?,
    config: TargetedColorConfig,
    colorBands: ColorBandsConfig,
    channelSwap: Boolean = false,
    lookGrade: LookGradeParams = LookGradeParams(),
    bypass: Boolean = false,
    preTiramisuGlRenderer: PreTiramisuGlPreviewRenderer? = null,
    focusPeaking: Boolean = false,
    forceGlPipeline: Boolean = false,
    activeLut: CubeLutData? = null,
    lutIntensity: Float = 1f,
    splitWipePos: Float = -1f,
    maskPreview: Boolean = false,
    maskPreviewSlotIndex: Int = 0,
    onBackdropRenderEffectUpdated: ((RenderEffect?) -> Unit)? = null
) {
    if (view == null) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !forceGlPipeline) {
        try {
            val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config, maskPreviewSlotIndex) else config
            val activeMaskPreview = !bypass && activeMaskSlot.isActive && maskPreview
            val hasPoint = !bypass && (config.hasEffect || activeMaskPreview)
            val hasBandMod = !bypass && colorBands.hasBandModification
            val hasZones = !bypass && colorBands.colorZones.isModified
            val hasBands = hasBandMod || hasZones
            val hasLook = !bypass && lookGrade.isActive
            val activeSwap = !bypass && channelSwap
            val hasLut = !bypass && activeLut != null && lutIntensity > 0.004f
            if (!hasLook && !activeSwap && !hasPoint && !hasBands && !hasLut && !focusPeaking) {
                view.setRenderEffect(null)
                onBackdropRenderEffectUpdated?.invoke(null)
                return
            }
            val shader = buildHslRuntimeShader(
                width = view.width.coerceAtLeast(1).toFloat(),
                height = view.height.coerceAtLeast(1).toFloat(),
                config = config,
                colorBands = colorBands,
                channelSwap = channelSwap,
                lookGrade = lookGrade,
                bypass = bypass,
                focusPeaking = focusPeaking,
                activeLut = activeLut,
                lutIntensity = lutIntensity,
                splitWipePos = splitWipePos,
                maskPreview = maskPreview,
                maskPreviewSlotIndex = maskPreviewSlotIndex
            )
            val effect = RenderEffect.createRuntimeShaderEffect(shader, "uContent")
            view.setRenderEffect(effect)

            if (onBackdropRenderEffectUpdated != null) {
                val needsCoordCleanCopy = splitWipePos >= 0f || lookGrade.vignette > 0.004f || lookGrade.grain > 0.004f || focusPeaking
                if (!needsCoordCleanCopy) {
                    onBackdropRenderEffectUpdated(effect)
                } else {
                    val cleanLook = lookGrade.copy(vignette = 0f, grain = 0f)
                    val hasColorGrading = (!bypass && cleanLook.isActive) || activeSwap || hasPoint || hasBands || hasLut
                    if (!hasColorGrading) {
                        onBackdropRenderEffectUpdated(null)
                    } else {
                        val backdropShader = buildHslRuntimeShader(
                            width = view.width.coerceAtLeast(1).toFloat(),
                            height = view.height.coerceAtLeast(1).toFloat(),
                            config = config,
                            colorBands = colorBands,
                            channelSwap = channelSwap,
                            lookGrade = cleanLook,
                            bypass = bypass,
                            focusPeaking = false,
                            activeLut = activeLut,
                            lutIntensity = lutIntensity,
                            splitWipePos = -1f,
                            maskPreview = maskPreview,
                            maskPreviewSlotIndex = maskPreviewSlotIndex
                        )
                        onBackdropRenderEffectUpdated(RenderEffect.createRuntimeShaderEffect(backdropShader, "uContent"))
                    }
                }
            }
        } catch (e: Throwable) {
            SpectraLog.wThrottled("agsl_viewfinder", 10_000L, "ViewfinderShaders", "RenderEffect not supported on this GPU/HAL", e)
        }
    } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try { view.setRenderEffect(null) } catch (_: Throwable) {}
        }
        onBackdropRenderEffectUpdated?.invoke(null)
        preTiramisuGlRenderer?.updateUniforms(
            config = config,
            colorBands = colorBands,
            channelSwap = channelSwap,
            lookGrade = lookGrade,
            bypass = bypass,
            focusPeaking = focusPeaking,
            activeLut = activeLut,
            lutIntensity = lutIntensity,
            splitWipePos = splitWipePos,
            maskPreview = maskPreview,
            maskPreviewSlotIndex = maskPreviewSlotIndex
        )
    }
}


