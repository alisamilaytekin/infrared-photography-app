package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow

internal data class GlesUniformSnapshot(
    val bypass: Boolean = false,
    val editorPreActive: Boolean = false,
    val edWbR: Float = 1f,
    val edWbG: Float = 1f,
    val edWbB: Float = 1f,
    val edExpScale: Float = 1f,
    val edContrast: Float = 1f,
    val edSaturation: Float = 1f,
    val hasLook: Boolean = false,
    val sharpness: Float = 0f,
    val clarity: Float = 0f,
    val wbR: Float = 1f,
    val wbG: Float = 1f,
    val wbB: Float = 1f,
    val expScale: Float = 1f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val dehaze: Float = 0f,
    val curveActive: Boolean = false,
    val curveKey: Int = 0,
    val curveBitmap: Bitmap? = null,
    val vibrance: Float = 0f,
    val saturation: Float = 0f,
    val hasSplit: Boolean = false,
    val shR: Float = 0f,
    val shG: Float = 0f,
    val shB: Float = 0f,
    val midR: Float = 0f,
    val midG: Float = 0f,
    val midB: Float = 0f,
    val hiR: Float = 0f,
    val hiG: Float = 0f,
    val hiB: Float = 0f,
    val monoMix: Float = 0f,
    val bwR: Float = 0.2126f,
    val bwG: Float = 0.7152f,
    val bwB: Float = 0.0722f,
    val halation: Float = 0f,
    val grain: Float = 0f,
    val vignette: Float = 0f,
    val dateStampEnabled: Boolean = false,
    val channelSwap: Boolean = false,
    val hasPoint: Boolean = false,
    val targetHue: Float = 0f,
    val hueWidthLow: Float = 22f,
    val hueWidthHigh: Float = 22f,
    val hueFeatherLow: Float = 18f,
    val hueFeatherHigh: Float = 18f,
    val satMin: Float = 0.06f,
    val satMax: Float = 1.00f,
    val satFeather: Float = 0.14f,
    val lumMin: Float = 0.04f,
    val lumMax: Float = 0.99f,
    val lumFeather: Float = 0.10f,
    val deltaHue: Float = 0f,
    val deltaSat: Float = 0f,
    val deltaLum: Float = 0f,
    val colorPop: Boolean = false,
    val maskPreview: Boolean = false,
    val invertMask: Boolean = false,
    val skinProtect: Boolean = false,
    val uniformity: Float = 0f,
    val perceptualMode: Boolean = false,
    val spatialCenterX: Float = 0.5f,
    val spatialCenterY: Float = 0.5f,
    val spatialRadius: Float = 0.30f,
    val spatialFeather: Float = 0.15f,
    val spatialMode: Float = 0f,
    val extraSlots: List<TargetedColorConfig> = emptyList(),
    val hasBands: Boolean = false,
    val zonesActive: Boolean = false,
    val zonesKey: Int = 0,
    val zonesBitmap: Bitmap? = null,
    val bandHue: FloatArray = FloatArray(12),
    val bandSat: FloatArray = FloatArray(12),
    val bandLum: FloatArray = FloatArray(12),
    val lutId: String? = null,
    val lutBitmap: Bitmap? = null,
    val lutIntensity: Float = 0f,
    val splitWipePos: Float = -1f,
    val focusPeaking: Boolean = false
) {
    companion object {
        fun fromCameraParams(
            config: TargetedColorConfig,
            colorBands: ColorBandsConfig,
            channelSwap: Boolean,
            lookGrade: LookGradeParams,
            bypass: Boolean,
            focusPeaking: Boolean = false,
            activeLut: CubeLutData? = null,
            lutIntensity: Float = 1f,
            splitWipePos: Float = -1f,
            maskPreview: Boolean = false,
            maskPreviewSlotIndex: Int = 0
        ): GlesUniformSnapshot {
            val activeMaskSlot = if (maskPreview) MultiSlotColorHelper.getSlot(config, maskPreviewSlotIndex) else config
            val activeMaskPreview = !bypass && activeMaskSlot.isActive && maskPreview
            val hasPoint = config.hasEffect || activeMaskPreview
            val hasBandMod = colorBands.hasBandModification
            val hasZones = colorBands.colorZones.isModified
            val hasLook = lookGrade.isActive
            val (wbR, wbG, wbB) = if (hasLook) computeLookWbGains(lookGrade.tempShift, lookGrade.tintShift) else Triple(1f, 1f, 1f)
            val hasSplit = hasLook && lookGrade.hasSplitToning
            val (shR, shG, shB) = if (hasSplit) computeSplitWheelTint(lookGrade.shadowHue, lookGrade.shadowSat) else Triple(0f, 0f, 0f)
            val (midR, midG, midB) = if (hasSplit) computeSplitWheelTint(lookGrade.midtoneHue, lookGrade.midtoneSat) else Triple(0f, 0f, 0f)
            val (hiR, hiG, hiB) = if (hasSplit) computeSplitWheelTint(lookGrade.highlightHue, lookGrade.highlightSat) else Triple(0f, 0f, 0f)

            val b = colorBands.bands
            val bh = FloatArray(12) { idx -> b.getOrNull(idx)?.deltaHue ?: 0f }
            val bs = FloatArray(12) { idx -> b.getOrNull(idx)?.deltaSat ?: 0f }
            val bl = FloatArray(12) { idx -> b.getOrNull(idx)?.deltaLum ?: 0f }

            val validLut = if (activeLut != null && !activeLut.atlasBitmap.isRecycled && lutIntensity > 0.004f) activeLut else null
            val hasCurve = hasLook && lookGrade.toneCurve.isModified
            val curveKey = if (hasCurve) lookGrade.toneCurve.cacheKey else 0
            val curveBmp = if (hasCurve) CurveTextureCache.getOrBuildCurveBitmap(lookGrade.toneCurve) else null
            val zonesKey = if (hasZones) colorBands.colorZones.cacheKey else 0
            val zonesBmp = if (hasZones) ColorZonesTextureCache.getOrBuildZonesBitmap(colorBands.colorZones) else null
            val slot0Src = if (activeMaskPreview) activeMaskSlot else config

            return GlesUniformSnapshot(
                bypass = bypass,
                hasLook = hasLook,
                sharpness = if (hasLook) lookGrade.sharpness else 0f,
                clarity = if (hasLook) lookGrade.clarity else 0f,
                wbR = wbR,
                wbG = wbG,
                wbB = wbB,
                expScale = if (hasLook) 2.0f.pow(lookGrade.exposureEv) else 1f,
                contrast = if (hasLook) lookGrade.contrast else 0f,
                highlights = if (hasLook) lookGrade.highlights else 0f,
                shadows = if (hasLook) lookGrade.shadows else 0f,
                whites = if (hasLook) lookGrade.whites else 0f,
                blacks = if (hasLook) lookGrade.blacks else 0f,
                dehaze = if (hasLook) lookGrade.dehaze else 0f,
                curveActive = hasCurve,
                curveKey = curveKey,
                curveBitmap = curveBmp,
                vibrance = if (hasLook) lookGrade.vibrance else 0f,
                saturation = if (hasLook) lookGrade.saturation else 0f,
                hasSplit = hasSplit,
                shR = shR,
                shG = shG,
                shB = shB,
                midR = midR,
                midG = midG,
                midB = midB,
                hiR = hiR,
                hiG = hiG,
                hiB = hiB,
                monoMix = if (hasLook) lookGrade.monochromeMix else 0f,
                bwR = lookGrade.bwWeightR,
                bwG = lookGrade.bwWeightG,
                bwB = lookGrade.bwWeightB,
                halation = if (hasLook) lookGrade.halation else 0f,
                grain = if (hasLook) lookGrade.grain else 0f,
                vignette = if (hasLook) lookGrade.vignette else 0f,
                dateStampEnabled = lookGrade.dateStampEnabled,
                channelSwap = channelSwap,
                hasPoint = hasPoint,
                targetHue = slot0Src.targetHue,
                hueWidthLow = slot0Src.effectiveHueWidthLow,
                hueWidthHigh = slot0Src.effectiveHueWidthHigh,
                hueFeatherLow = slot0Src.effectiveHueFeatherLow,
                hueFeatherHigh = slot0Src.effectiveHueFeatherHigh,
                satMin = slot0Src.satMin,
                satMax = slot0Src.satMax,
                satFeather = slot0Src.satFeather,
                lumMin = slot0Src.lumMin,
                lumMax = slot0Src.lumMax,
                lumFeather = slot0Src.lumFeather,
                deltaHue = config.deltaHue,
                deltaSat = config.deltaSat,
                deltaLum = config.deltaLum,
                colorPop = config.colorPop,
                maskPreview = activeMaskPreview,
                invertMask = slot0Src.invertMask,
                skinProtect = slot0Src.skinProtect,
                uniformity = slot0Src.uniformity.coerceIn(0f, 1f),
                perceptualMode = config.perceptualMode,
                spatialCenterX = config.spatialCenterX,
                spatialCenterY = config.spatialCenterY,
                spatialRadius = config.spatialRadius,
                spatialFeather = config.spatialFeather,
                spatialMode = if (!config.spatialEnabled) 0f else if (config.spatialInvert) -1f else 1f,
                extraSlots = config.extraSlots.take(3),
                hasBands = hasBandMod,
                zonesActive = hasZones,
                zonesKey = zonesKey,
                zonesBitmap = zonesBmp,
                bandHue = bh,
                bandSat = bs,
                bandLum = bl,
                lutId = validLut?.id,
                lutBitmap = validLut?.atlasBitmap,
                lutIntensity = if (validLut != null) lutIntensity.coerceIn(0f, 1f) else 0f,
                splitWipePos = splitWipePos,
                focusPeaking = focusPeaking
            )
        }

        fun fromPhotoEditConfig(
            config: PhotoEditConfig,
            bypass: Boolean = false,
            activeLut: CubeLutData? = null,
            lutIntensity: Float = 1f,
            splitWipePos: Float = -1f,
            maskPreview: Boolean = false,
            maskPreviewSlotIndex: Int = 0
        ): GlesUniformSnapshot {
            val base = fromCameraParams(
                config = config.targetedColor,
                colorBands = config.colorBands,
                channelSwap = config.channelSwap,
                lookGrade = config.lookGrade,
                bypass = bypass,
                focusPeaking = false,
                activeLut = activeLut,
                lutIntensity = lutIntensity,
                splitWipePos = splitWipePos,
                maskPreview = maskPreview,
                maskPreviewSlotIndex = maskPreviewSlotIndex
            )
            val temp = ((config.kelvin - 5500f) / 4500f).coerceIn(-0.95f, 1.0f)
            val tintN = (config.tint / 100f).coerceIn(-1.0f, 1.0f)
            val rRaw = (1.0f + temp * 0.42f + tintN * 0.12f).coerceAtLeast(0.25f)
            val gRaw = (1.0f - tintN * 0.30f).coerceAtLeast(0.25f)
            val bRaw = (1.0f - temp * 0.42f + tintN * 0.12f).coerceAtLeast(0.25f)
            val lumNorm = (0.2126f * rRaw + 0.7152f * gRaw + 0.0722f * bRaw).coerceAtLeast(0.01f)
            val edPre = config.isWbModified || abs(config.exposureEv) > 0.03f ||
                abs(config.contrast - 1f) > 0.005f || abs(config.saturation - 1f) > 0.005f

            return base.copy(
                editorPreActive = edPre,
                edWbR = rRaw / lumNorm,
                edWbG = gRaw / lumNorm,
                edWbB = bRaw / lumNorm,
                edExpScale = 2.0f.pow(config.exposureEv),
                edContrast = config.contrast,
                edSaturation = config.saturation
            )
        }
    }
}

/**
 * Shared OpenGL ES 2.0 shader program used by:
 *  1) Pre-Tiramisu (Android 7–12) live camera preview
 *  2) Live 1080p/4K GPU-filtered Camera Video Recording (Android 7–16)
 *  3) Studio Live Video Preview & Gallery Video MP4 Exporter (VideoStudioExporter)
 */
internal class GlesGradingShaderProgram {
    private var program: Int = 0
    private var passthroughProgram: Int = 0
    private var lutTexId: Int = 0
    private var dateTexId: Int = 0
    private var curveTexId: Int = 0
    private var zonesTexId: Int = 0
    private var uploadedLutId: String? = null
    private var uploadedCurveKey: Int = -1
    private var uploadedZonesKey: Int = -1
    private var dateTexInitialized: Boolean = false
    private var lastUploadedSnapshot: GlesUniformSnapshot? = null
    private var lastUsedProgram: Int = 0
    private var frameCounter: Int = 0

    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(16 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 0f,
                     1f, -1f, 1f, 0f,
                    -1f,  1f, 0f, 1f,
                     1f,  1f, 1f, 1f
                )
            )
            position(0)
        }

    // Rotated 90° CCW so landscape-only H.264/HEVC encoders + orientationHint=90° play upright at full 1080p/4K
    private val quadVerticesRot90Ccw: FloatBuffer = ByteBuffer
        .allocateDirect(16 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f, 1f,
                     1f, -1f, 0f, 0f,
                    -1f,  1f, 1f, 1f,
                     1f,  1f, 1f, 0f
                )
            )
            position(0)
        }

    private var pPositionLoc = -1
    private var pTexCoordLoc = -1
    private var pTexMatrixLoc = -1
    private var pContentLoc = -1

    private var aPositionLoc = -1
    private var aTexCoordLoc = -1
    private var uTexMatrixLoc = -1
    private var uContentLoc = -1
    private var uLutTexLoc = -1
    private var uDateTexLoc = -1
    private var uCurveTexLoc = -1
    private var uZonesTexLoc = -1
    private var uTexelSizeLoc = -1

    private var uEdPreActiveLoc = -1
    private var uEdWbGainsLoc = -1
    private var uEdExpScaleLoc = -1
    private var uEdContrastLoc = -1
    private var uEdSaturationLoc = -1

    private var uLookActiveLoc = -1
    private var uLookSharpnessLoc = -1
    private var uClarityLoc = -1
    private var uLookWbGainsLoc = -1
    private var uLookExpScaleLoc = -1
    private var uLookContrastLoc = -1
    private var uLookHighlightsLoc = -1
    private var uLookShadowsLoc = -1
    private var uLookWhitesLoc = -1
    private var uLookBlacksLoc = -1
    private var uDehazeLoc = -1
    private var uCurveActiveLoc = -1
    private var uLookVibranceLoc = -1
    private var uLookSatLoc = -1
    private var uSplitActiveLoc = -1
    private var uSplitShadowLoc = -1
    private var uSplitMidLoc = -1
    private var uSplitHighLoc = -1
    private var uMonoMixLoc = -1
    private var uBwWeightsLoc = -1
    private var uHalationLoc = -1
    private var uGrainLoc = -1
    private var uVignetteLoc = -1
    private var uFrameSeedLoc = -1
    private var uDateStampActiveLoc = -1
    private var uLutIntensityLoc = -1
    private var uSplitWipePosLoc = -1

    private var uChannelSwapLoc = -1
    private var uTargetHueLoc = -1
    private var uHueBoundsLoc = -1
    private var uSatLumMaskLoc = -1
    private var uSatLumFeatherLoc = -1
    private var uDeltaHueLoc = -1
    private var uDeltaSatLoc = -1
    private var uDeltaLumLoc = -1
    private var uColorPopLoc = -1
    private var uMaskPreviewLoc = -1
    private var uPointModifiersLoc = -1
    private var uPerceptualModeLoc = -1
    private var uSpatialMaskLoc = -1
    private var uSpatialModeLoc = -1
    private var uExtraSlotCountLoc = -1
    private val uSlotALoc = IntArray(3) { -1 }
    private val uSlotBLoc = IntArray(3) { -1 }
    private val uSlotCLoc = IntArray(3) { -1 }
    private val uSlotDLoc = IntArray(3) { -1 }
    private var uActiveLoc = -1
    private var uBandsActiveLoc = -1
    private var uZonesActiveLoc = -1
    private var uBandHueALoc = -1
    private var uBandHueBLoc = -1
    private var uBandHueCLoc = -1
    private var uBandSatALoc = -1
    private var uBandSatBLoc = -1
    private var uBandSatCLoc = -1
    private var uBandLumALoc = -1
    private var uBandLumBLoc = -1
    private var uBandLumCLoc = -1
    private var uFocusPeakingLoc = -1

    val isInitialized: Boolean
        get() = program != 0

    fun initOnGlThread() {
        if (program != 0) return
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linkStatus[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw IllegalStateException("Program link failed: $log")
        }
        program = prog

        aPositionLoc = GLES20.glGetAttribLocation(prog, "aPosition")
        aTexCoordLoc = GLES20.glGetAttribLocation(prog, "aTexCoord")
        uTexMatrixLoc = GLES20.glGetUniformLocation(prog, "uTexMatrix")
        uContentLoc = GLES20.glGetUniformLocation(prog, "uContent")
        uLutTexLoc = GLES20.glGetUniformLocation(prog, "uLutTex")
        uDateTexLoc = GLES20.glGetUniformLocation(prog, "uDateTex")
        uCurveTexLoc = GLES20.glGetUniformLocation(prog, "uCurveTex")
        uZonesTexLoc = GLES20.glGetUniformLocation(prog, "uZonesTex")
        uTexelSizeLoc = GLES20.glGetUniformLocation(prog, "uTexelSize")

        uEdPreActiveLoc = GLES20.glGetUniformLocation(prog, "uEdPreActive")
        uEdWbGainsLoc = GLES20.glGetUniformLocation(prog, "uEdWbGains")
        uEdExpScaleLoc = GLES20.glGetUniformLocation(prog, "uEdExpScale")
        uEdContrastLoc = GLES20.glGetUniformLocation(prog, "uEdContrast")
        uEdSaturationLoc = GLES20.glGetUniformLocation(prog, "uEdSaturation")

        uLookActiveLoc = GLES20.glGetUniformLocation(prog, "uLookActive")
        uLookSharpnessLoc = GLES20.glGetUniformLocation(prog, "uLookSharpness")
        uClarityLoc = GLES20.glGetUniformLocation(prog, "uClarity")
        uLookWbGainsLoc = GLES20.glGetUniformLocation(prog, "uLookWbGains")
        uLookExpScaleLoc = GLES20.glGetUniformLocation(prog, "uLookExpScale")
        uLookContrastLoc = GLES20.glGetUniformLocation(prog, "uLookContrast")
        uLookHighlightsLoc = GLES20.glGetUniformLocation(prog, "uLookHighlights")
        uLookShadowsLoc = GLES20.glGetUniformLocation(prog, "uLookShadows")
        uLookWhitesLoc = GLES20.glGetUniformLocation(prog, "uLookWhites")
        uLookBlacksLoc = GLES20.glGetUniformLocation(prog, "uLookBlacks")
        uDehazeLoc = GLES20.glGetUniformLocation(prog, "uDehaze")
        uCurveActiveLoc = GLES20.glGetUniformLocation(prog, "uCurveActive")
        uLookVibranceLoc = GLES20.glGetUniformLocation(prog, "uLookVibrance")
        uLookSatLoc = GLES20.glGetUniformLocation(prog, "uLookSat")
        uSplitActiveLoc = GLES20.glGetUniformLocation(prog, "uSplitActive")
        uSplitShadowLoc = GLES20.glGetUniformLocation(prog, "uSplitShadow")
        uSplitMidLoc = GLES20.glGetUniformLocation(prog, "uSplitMid")
        uSplitHighLoc = GLES20.glGetUniformLocation(prog, "uSplitHigh")
        uMonoMixLoc = GLES20.glGetUniformLocation(prog, "uMonoMix")
        uBwWeightsLoc = GLES20.glGetUniformLocation(prog, "uBwWeights")
        uHalationLoc = GLES20.glGetUniformLocation(prog, "uHalation")
        uGrainLoc = GLES20.glGetUniformLocation(prog, "uGrain")
        uVignetteLoc = GLES20.glGetUniformLocation(prog, "uVignette")
        uFrameSeedLoc = GLES20.glGetUniformLocation(prog, "uFrameSeed")
        uDateStampActiveLoc = GLES20.glGetUniformLocation(prog, "uDateStampActive")
        uLutIntensityLoc = GLES20.glGetUniformLocation(prog, "uLutIntensity")
        uSplitWipePosLoc = GLES20.glGetUniformLocation(prog, "uSplitWipePos")

        uChannelSwapLoc = GLES20.glGetUniformLocation(prog, "uChannelSwap")
        uTargetHueLoc = GLES20.glGetUniformLocation(prog, "uTargetHue")
        uHueBoundsLoc = GLES20.glGetUniformLocation(prog, "uHueBounds")
        uSatLumMaskLoc = GLES20.glGetUniformLocation(prog, "uSatLumMask")
        uSatLumFeatherLoc = GLES20.glGetUniformLocation(prog, "uSatLumFeather")
        uDeltaHueLoc = GLES20.glGetUniformLocation(prog, "uDeltaHue")
        uDeltaSatLoc = GLES20.glGetUniformLocation(prog, "uDeltaSat")
        uDeltaLumLoc = GLES20.glGetUniformLocation(prog, "uDeltaLum")
        uColorPopLoc = GLES20.glGetUniformLocation(prog, "uColorPop")
        uMaskPreviewLoc = GLES20.glGetUniformLocation(prog, "uMaskPreview")
        uPointModifiersLoc = GLES20.glGetUniformLocation(prog, "uPointModifiers")
        uPerceptualModeLoc = GLES20.glGetUniformLocation(prog, "uPerceptualMode")
        uSpatialMaskLoc = GLES20.glGetUniformLocation(prog, "uSpatialMask")
        uSpatialModeLoc = GLES20.glGetUniformLocation(prog, "uSpatialMode")
        uExtraSlotCountLoc = GLES20.glGetUniformLocation(prog, "uExtraSlotCount")
        for (i in 0 until 3) {
            val n = i + 1
            uSlotALoc[i] = GLES20.glGetUniformLocation(prog, "uSlot${n}A")
            uSlotBLoc[i] = GLES20.glGetUniformLocation(prog, "uSlot${n}B")
            uSlotCLoc[i] = GLES20.glGetUniformLocation(prog, "uSlot${n}C")
            uSlotDLoc[i] = GLES20.glGetUniformLocation(prog, "uSlot${n}D")
        }
        uActiveLoc = GLES20.glGetUniformLocation(prog, "uActive")
        uBandsActiveLoc = GLES20.glGetUniformLocation(prog, "uBandsActive")
        uZonesActiveLoc = GLES20.glGetUniformLocation(prog, "uZonesActive")
        uBandHueALoc = GLES20.glGetUniformLocation(prog, "uBandHueA")
        uBandHueBLoc = GLES20.glGetUniformLocation(prog, "uBandHueB")
        uBandHueCLoc = GLES20.glGetUniformLocation(prog, "uBandHueC")
        uBandSatALoc = GLES20.glGetUniformLocation(prog, "uBandSatA")
        uBandSatBLoc = GLES20.glGetUniformLocation(prog, "uBandSatB")
        uBandSatCLoc = GLES20.glGetUniformLocation(prog, "uBandSatC")
        uBandLumALoc = GLES20.glGetUniformLocation(prog, "uBandLumA")
        uBandLumBLoc = GLES20.glGetUniformLocation(prog, "uBandLumB")
        uBandLumCLoc = GLES20.glGetUniformLocation(prog, "uBandLumC")
        uFocusPeakingLoc = GLES20.glGetUniformLocation(prog, "uFocusPeaking")

        // Allocate 2D textures for 3D .cube LUT atlas (unit 1), Date Stamp (unit 2), 256x2 Tone Curve (unit 3), and 256x1 Color Zones (unit 4)
        val auxTex = IntArray(4)
        GLES20.glGenTextures(4, auxTex, 0)
        lutTexId = auxTex[0]
        dateTexId = auxTex[1]
        curveTexId = auxTex[2]
        zonesTexId = auxTex[3]

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, CubeLutEngine.DUMMY_LUT_BITMAP, 0)

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, dateTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, CubeLutEngine.DUMMY_LUT_BITMAP, 0)

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, curveTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, CurveTextureCache.DUMMY_CURVE_BITMAP, 0)
        uploadedCurveKey = 0

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, zonesTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, ColorZonesTextureCache.DUMMY_ZONES_BITMAP, 0)
        uploadedZonesKey = 0

        try {
            val pVs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val pFs = compileShader(GLES20.GL_FRAGMENT_SHADER, PASSTHROUGH_FRAGMENT_SHADER)
            val pProg = GLES20.glCreateProgram()
            GLES20.glAttachShader(pProg, pVs)
            GLES20.glAttachShader(pProg, pFs)
            GLES20.glLinkProgram(pProg)
            val pStatus = IntArray(1)
            GLES20.glGetProgramiv(pProg, GLES20.GL_LINK_STATUS, pStatus, 0)
            GLES20.glDeleteShader(pVs)
            GLES20.glDeleteShader(pFs)
            if (pStatus[0] == GLES20.GL_TRUE) {
                passthroughProgram = pProg
                pPositionLoc = GLES20.glGetAttribLocation(pProg, "aPosition")
                pTexCoordLoc = GLES20.glGetAttribLocation(pProg, "aTexCoord")
                pTexMatrixLoc = GLES20.glGetUniformLocation(pProg, "uTexMatrix")
                pContentLoc = GLES20.glGetUniformLocation(pProg, "uContent")
            } else {
                GLES20.glDeleteProgram(pProg)
            }
        } catch (_: Throwable) {
            passthroughProgram = 0
        }
    }

    fun resetStateCache() {
        lastUsedProgram = 0
        lastUploadedSnapshot = null
    }

    fun releaseOnGlThread() {
        lastUsedProgram = 0
        lastUploadedSnapshot = null
        uploadedLutId = null
        uploadedCurveKey = -1
        uploadedZonesKey = -1
        dateTexInitialized = false
        if (lutTexId != 0 || dateTexId != 0 || curveTexId != 0 || zonesTexId != 0) {
            val arr = intArrayOf(lutTexId, dateTexId, curveTexId, zonesTexId)
            GLES20.glDeleteTextures(4, arr, 0)
            lutTexId = 0
            dateTexId = 0
            curveTexId = 0
            zonesTexId = 0
        }
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
        if (passthroughProgram != 0) {
            GLES20.glDeleteProgram(passthroughProgram)
            passthroughProgram = 0
        }
    }

    private fun ensureAuxTexturesUploaded(s: GlesUniformSnapshot, bakeDateStamp: Boolean) {
        val wantLutId = s.lutId
        val wantLutBmp = s.lutBitmap
        if (wantLutId != null && wantLutBmp != null && !wantLutBmp.isRecycled && wantLutId != uploadedLutId) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, wantLutBmp, 0)
            uploadedLutId = wantLutId
        }
        if (bakeDateStamp && s.dateStampEnabled && !dateTexInitialized) {
            val sprite = FilmOpticsAndDateStamp.createDateStampSpriteBitmap()
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, dateTexId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, sprite, 0)
            sprite.recycle()
            dateTexInitialized = true
        }
        val wantCurveBmp = if (s.curveActive && s.curveBitmap != null && !s.curveBitmap.isRecycled) {
            s.curveBitmap
        } else {
            CurveTextureCache.DUMMY_CURVE_BITMAP
        }
        val wantCurveKey = if (s.curveActive) s.curveKey else 0
        if (wantCurveKey != uploadedCurveKey) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, curveTexId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, wantCurveBmp, 0)
            uploadedCurveKey = wantCurveKey
        }
        val wantZonesBmp = if (s.zonesActive && s.zonesBitmap != null && !s.zonesBitmap.isRecycled) {
            s.zonesBitmap
        } else {
            ColorZonesTextureCache.DUMMY_ZONES_BITMAP
        }
        val wantZonesKey = if (s.zonesActive) s.zonesKey else 0
        if (wantZonesKey != uploadedZonesKey) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, zonesTexId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, wantZonesBmp, 0)
            uploadedZonesKey = wantZonesKey
        }
    }

    fun renderPass(
        oesTextureId: Int,
        texMatrix: FloatArray,
        w: Int,
        h: Int,
        s: GlesUniformSnapshot,
        allowFocusPeaking: Boolean,
        bakeDateStamp: Boolean,
        rotate90Ccw: Boolean = false,
        advanceGrainSeed: Boolean = false
    ) {
        GLES20.glViewport(0, 0, w, h)
        val activeEdPre = !s.bypass && s.editorPreActive
        val activeLook = !s.bypass && s.hasLook
        val activeSwap = !s.bypass && s.channelSwap
        val activePoint = !s.bypass && s.hasPoint
        val activeBands = !s.bypass && s.hasBands
        val activeZones = !s.bypass && s.zonesActive
        val activeLut = !s.bypass && s.lutIntensity > 0.004f && s.lutBitmap != null
        val activeDate = !s.bypass && bakeDateStamp && s.dateStampEnabled
        val activePeaking = allowFocusPeaking && s.focusPeaking
        val needsGrading = activeEdPre || activeLook || activeSwap || activePoint ||
            activeBands || activeZones || activeLut || activeDate || activePeaking
        val verts = if (rotate90Ccw) quadVerticesRot90Ccw else quadVertices

        if (!needsGrading && passthroughProgram != 0) {
            if (lastUsedProgram != passthroughProgram) {
                GLES20.glUseProgram(passthroughProgram)
                lastUsedProgram = passthroughProgram
            }
            verts.position(0)
            GLES20.glEnableVertexAttribArray(pPositionLoc)
            GLES20.glVertexAttribPointer(pPositionLoc, 2, GLES20.GL_FLOAT, false, 16, verts)

            verts.position(2)
            GLES20.glEnableVertexAttribArray(pTexCoordLoc)
            GLES20.glVertexAttribPointer(pTexCoordLoc, 2, GLES20.GL_FLOAT, false, 16, verts)

            GLES20.glUniformMatrix4fv(pTexMatrixLoc, 1, false, texMatrix, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glUniform1i(pContentLoc, 0)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glDisableVertexAttribArray(pPositionLoc)
            GLES20.glDisableVertexAttribArray(pTexCoordLoc)
            return
        }

        ensureAuxTexturesUploaded(s, bakeDateStamp)

        val switchedProgram = lastUsedProgram != program
        if (switchedProgram) {
            GLES20.glUseProgram(program)
            lastUsedProgram = program
        }

        verts.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 16, verts)

        verts.position(2)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 16, verts)

        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        GLES20.glUniform2f(uTexelSizeLoc, 1.0f / w.toFloat(), 1.0f / h.toFloat())

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(uContentLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glUniform1i(uLutTexLoc, 1)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, dateTexId)
        GLES20.glUniform1i(uDateTexLoc, 2)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, curveTexId)
        GLES20.glUniform1i(uCurveTexLoc, 3)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, zonesTexId)
        GLES20.glUniform1i(uZonesTexLoc, 4)

        if (switchedProgram || lastUploadedSnapshot !== s) {
            lastUploadedSnapshot = s
            GLES20.glUniform1f(uEdPreActiveLoc, if (activeEdPre) 1f else 0f)
            GLES20.glUniform3f(uEdWbGainsLoc, s.edWbR, s.edWbG, s.edWbB)
            GLES20.glUniform1f(uEdExpScaleLoc, s.edExpScale)
            GLES20.glUniform1f(uEdContrastLoc, s.edContrast)
            GLES20.glUniform1f(uEdSaturationLoc, s.edSaturation)

            GLES20.glUniform1f(uLookActiveLoc, if (activeLook) 1f else 0f)
            GLES20.glUniform1f(uLookSharpnessLoc, if (activeLook) s.sharpness else 0f)
            GLES20.glUniform1f(uClarityLoc, if (activeLook) s.clarity else 0f)
            GLES20.glUniform3f(uLookWbGainsLoc, s.wbR, s.wbG, s.wbB)
            GLES20.glUniform1f(uLookExpScaleLoc, if (activeLook) s.expScale else 1f)
            GLES20.glUniform1f(uLookContrastLoc, if (activeLook) s.contrast else 0f)
            GLES20.glUniform1f(uLookHighlightsLoc, if (activeLook) s.highlights else 0f)
            GLES20.glUniform1f(uLookShadowsLoc, if (activeLook) s.shadows else 0f)
            GLES20.glUniform1f(uLookWhitesLoc, if (activeLook) s.whites else 0f)
            GLES20.glUniform1f(uLookBlacksLoc, if (activeLook) s.blacks else 0f)
            GLES20.glUniform1f(uDehazeLoc, if (activeLook) s.dehaze else 0f)
            GLES20.glUniform1f(uCurveActiveLoc, if (activeLook && s.curveActive) 1f else 0f)
            GLES20.glUniform1f(uLookVibranceLoc, if (activeLook) s.vibrance else 0f)
            GLES20.glUniform1f(uLookSatLoc, if (activeLook) s.saturation else 0f)
            GLES20.glUniform1f(uSplitActiveLoc, if (activeLook && s.hasSplit) 1f else 0f)
            GLES20.glUniform3f(uSplitShadowLoc, s.shR, s.shG, s.shB)
            GLES20.glUniform3f(uSplitMidLoc, s.midR, s.midG, s.midB)
            GLES20.glUniform3f(uSplitHighLoc, s.hiR, s.hiG, s.hiB)
            GLES20.glUniform1f(uMonoMixLoc, if (activeLook) s.monoMix else 0f)
            GLES20.glUniform3f(uBwWeightsLoc, s.bwR, s.bwG, s.bwB)
            GLES20.glUniform1f(uHalationLoc, if (activeLook) s.halation else 0f)
            GLES20.glUniform1f(uGrainLoc, if (activeLook) s.grain else 0f)
            GLES20.glUniform1f(uVignetteLoc, if (activeLook) s.vignette else 0f)
            GLES20.glUniform1f(uLutIntensityLoc, if (activeLut) s.lutIntensity else 0f)
            GLES20.glUniform1f(uSplitWipePosLoc, if (!s.bypass) s.splitWipePos else -1f)

            GLES20.glUniform1f(uChannelSwapLoc, if (activeSwap) 1f else 0f)
            GLES20.glUniform1f(uTargetHueLoc, s.targetHue)
            GLES20.glUniform4f(uHueBoundsLoc, s.hueWidthLow, s.hueWidthHigh, s.hueFeatherLow, s.hueFeatherHigh)
            GLES20.glUniform4f(uSatLumMaskLoc, s.satMin, s.satMax, s.lumMin, s.lumMax)
            GLES20.glUniform2f(uSatLumFeatherLoc, s.satFeather, s.lumFeather)
            GLES20.glUniform1f(uDeltaHueLoc, s.deltaHue)
            GLES20.glUniform1f(uDeltaSatLoc, s.deltaSat)
            GLES20.glUniform1f(uDeltaLumLoc, s.deltaLum)
            GLES20.glUniform1f(uColorPopLoc, if (s.colorPop) 1f else 0f)
            GLES20.glUniform1f(uMaskPreviewLoc, if (s.maskPreview) 1f else 0f)
            GLES20.glUniform3f(
                uPointModifiersLoc,
                if (s.invertMask) 1f else 0f,
                if (s.skinProtect) 1f else 0f,
                s.uniformity
            )
            GLES20.glUniform1f(uPerceptualModeLoc, if (s.perceptualMode) 1f else 0f)
            GLES20.glUniform4f(uSpatialMaskLoc, s.spatialCenterX, s.spatialCenterY, s.spatialRadius, s.spatialFeather)
            GLES20.glUniform1f(uSpatialModeLoc, s.spatialMode)
            GLES20.glUniform1f(uExtraSlotCountLoc, s.extraSlots.size.coerceAtMost(3).toFloat())
            for (i in 0 until 3) {
                val sl = s.extraSlots.getOrNull(i)
                if (sl != null && sl.isActive) {
                    GLES20.glUniform4f(uSlotALoc[i], sl.targetHue, sl.deltaHue, sl.deltaSat, sl.deltaLum)
                    GLES20.glUniform4f(uSlotBLoc[i], sl.effectiveHueWidthLow, sl.effectiveHueWidthHigh, sl.effectiveHueFeatherLow, sl.effectiveHueFeatherHigh)
                    GLES20.glUniform4f(uSlotCLoc[i], sl.satMin, sl.satMax, sl.lumMin, sl.lumMax)
                    GLES20.glUniform4f(uSlotDLoc[i], sl.satFeather, sl.lumFeather, MultiSlotColorHelper.packSlotFlags(sl), sl.uniformity.coerceIn(0f, 1f))
                } else {
                    GLES20.glUniform4f(uSlotALoc[i], 0f, 0f, 0f, 0f)
                    GLES20.glUniform4f(uSlotBLoc[i], 22f, 22f, 18f, 18f)
                    GLES20.glUniform4f(uSlotCLoc[i], 0.06f, 1f, 0.04f, 0.99f)
                    GLES20.glUniform4f(uSlotDLoc[i], 0.14f, 0.10f, 0f, 0f)
                }
            }
            GLES20.glUniform1f(uActiveLoc, if (activePoint) 1f else 0f)
            GLES20.glUniform1f(uBandsActiveLoc, if (activeBands) 1f else 0f)
            GLES20.glUniform1f(uZonesActiveLoc, if (activeZones) 1f else 0f)

            GLES20.glUniform4f(uBandHueALoc, s.bandHue[0], s.bandHue[1], s.bandHue[2], s.bandHue[3])
            GLES20.glUniform4f(uBandHueBLoc, s.bandHue[4], s.bandHue[5], s.bandHue[6], s.bandHue[7])
            GLES20.glUniform4f(uBandHueCLoc, s.bandHue[8], s.bandHue[9], s.bandHue[10], s.bandHue[11])
            GLES20.glUniform4f(uBandSatALoc, s.bandSat[0], s.bandSat[1], s.bandSat[2], s.bandSat[3])
            GLES20.glUniform4f(uBandSatBLoc, s.bandSat[4], s.bandSat[5], s.bandSat[6], s.bandSat[7])
            GLES20.glUniform4f(uBandSatCLoc, s.bandSat[8], s.bandSat[9], s.bandSat[10], s.bandSat[11])
            GLES20.glUniform4f(uBandLumALoc, s.bandLum[0], s.bandLum[1], s.bandLum[2], s.bandLum[3])
            GLES20.glUniform4f(uBandLumBLoc, s.bandLum[4], s.bandLum[5], s.bandLum[6], s.bandLum[7])
            GLES20.glUniform4f(uBandLumCLoc, s.bandLum[8], s.bandLum[9], s.bandLum[10], s.bandLum[11])
        }

        if (advanceGrainSeed) {
            frameCounter = (frameCounter + 1) % 600
        }
        val seedVal = 1.0f + (frameCounter % 97) * 0.137f
        GLES20.glUniform1f(uFrameSeedLoc, seedVal)
        GLES20.glUniform1f(uDateStampActiveLoc, if (activeDate) 1f else 0f)
        GLES20.glUniform1f(uFocusPeakingLoc, if (activePeaking) 1f else 0f)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aTexCoordLoc)
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            varying vec2 vFrameUv;
            void main() {
                gl_Position = aPosition;
                vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
                vFrameUv = aTexCoord;
            }
        """

        private const val PASSTHROUGH_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying highp vec2 vTexCoord;
            varying highp vec2 vFrameUv;
            uniform samplerExternalOES uContent;
            void main() {
                gl_FragColor = texture2D(uContent, vTexCoord);
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;

            varying highp vec2 vTexCoord;
            varying highp vec2 vFrameUv;
            uniform samplerExternalOES uContent;
            uniform sampler2D uLutTex;
            uniform sampler2D uDateTex;
            uniform sampler2D uCurveTex;
            uniform sampler2D uZonesTex;
            uniform vec2 uTexelSize;

            uniform float uEdPreActive;
            uniform vec3 uEdWbGains;
            uniform float uEdExpScale;
            uniform float uEdContrast;
            uniform float uEdSaturation;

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
            uniform float uFrameSeed;
            uniform float uDateStampActive;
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

            float applySCurve(float v, float k) {
                float x = clamp(v, 0.0, 1.0);
                if (x <= 0.5) {
                    return 0.5 * pow(max(2.0 * x, 0.0005), k);
                }
                return 1.0 - 0.5 * pow(max(2.0 * (1.0 - x), 0.0005), k);
            }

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
                float m = lum * 0.65 + pk * 0.35;
                return clamp((m - 0.70) / 0.30, 0.0, 1.0);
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

            void main() {
                vec4 color = texture2D(uContent, vTexCoord);
                vec3 origSourceRgb = color.rgb;
                vec3 rgb = origSourceRgb;

                if (uLookSharpness > 0.004) {
                    vec3 cN = texture2D(uContent, vTexCoord + vec2(0.0, -uTexelSize.y)).rgb;
                    vec3 cS = texture2D(uContent, vTexCoord + vec2(0.0,  uTexelSize.y)).rgb;
                    vec3 cW = texture2D(uContent, vTexCoord + vec2(-uTexelSize.x, 0.0)).rgb;
                    vec3 cE = texture2D(uContent, vTexCoord + vec2( uTexelSize.x, 0.0)).rgb;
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

                if (abs(uClarity) > 0.004) {
                    vec2 cr = uTexelSize * 4.0;
                    vec3 m1 = texture2D(uContent, vTexCoord + vec2(-cr.x, -cr.y)).rgb;
                    vec3 m2 = texture2D(uContent, vTexCoord + vec2( cr.x, -cr.y)).rgb;
                    vec3 m3 = texture2D(uContent, vTexCoord + vec2(-cr.x,  cr.y)).rgb;
                    vec3 m4 = texture2D(uContent, vTexCoord + vec2( cr.x,  cr.y)).rgb;
                    float lumC = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    float lumMed = dot((m1 + m2 + m3 + m4) * 0.25, vec3(0.2126, 0.7152, 0.0722));
                    float midBell = 4.0 * lumC * (1.0 - lumC);
                    float cDelta = clamp((lumC - lumMed) * uClarity * 1.15 * midBell, -0.22, 0.22);
                    rgb = clamp(rgb + vec3(cDelta), 0.0, 1.0);
                }

                if (uEdPreActive > 0.5) {
                    rgb = clamp(rgb * uEdWbGains * uEdExpScale, 0.0, 1.0);
                    if (abs(uEdContrast - 1.0) > 0.005) {
                        rgb = vec3(
                            applySCurve(rgb.r, uEdContrast),
                            applySCurve(rgb.g, uEdContrast),
                            applySCurve(rgb.b, uEdContrast)
                        );
                    }
                    if (abs(uEdSaturation - 1.0) > 0.005) {
                        float edLum = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                        rgb = clamp(mix(vec3(edLum), rgb, uEdSaturation), 0.0, 1.0);
                    }
                }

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
                            ? 0.5 * pow(max(2.0 * targetL, 0.0005), k)
                            : 1.0 - 0.5 * pow(max(2.0 * (1.0 - targetL), 0.0005), k);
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
                        float mr = texture2D(uCurveTex, vec2((clamp(rgb.r, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.75)).r;
                        float mg = texture2D(uCurveTex, vec2((clamp(rgb.g, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.75)).r;
                        float mb = texture2D(uCurveTex, vec2((clamp(rgb.b, 0.0, 1.0) * 255.0 + 0.5) / 256.0, 0.75)).r;
                        rgb = vec3(
                            texture2D(uCurveTex, vec2((mr * 255.0 + 0.5) / 256.0, 0.25)).r,
                            texture2D(uCurveTex, vec2((mg * 255.0 + 0.5) / 256.0, 0.25)).g,
                            texture2D(uCurveTex, vec2((mb * 255.0 + 0.5) / 256.0, 0.25)).b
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

                if (uChannelSwap > 0.5) {
                    rgb = rgb.bgr;
                }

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

                if (uZonesActive > 0.5) {
                    vec3 hsl = rgb2hsl(rgb);
                    float satClamp = clamp((hsl.y - 0.05) / 0.14, 0.0, 1.0);
                    float wS = satClamp * satClamp * (3.0 - 2.0 * satClamp);
                    float lumLow = clamp((hsl.z - 0.04) / 0.10, 0.0, 1.0);
                    float lumHigh = 1.0 - clamp((hsl.z - 0.93) / 0.06, 0.0, 1.0);
                    float zMask = wS * lumLow * lumHigh;
                    if (zMask > 0.001) {
                        float uUv = (mod(max(hsl.x, 0.0), 360.0) / 360.0 * 256.0 + 0.5) / 256.0;
                        vec3 rawZ = texture2D(uZonesTex, vec2(uUv, 0.5)).rgb;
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
                        float aspS = uTexelSize.y / max(uTexelSize.x, 0.00001);
                        vec2 screenUv = vec2(vFrameUv.x, 1.0 - vFrameUv.y);
                        vec2 dS = (screenUv - uSpatialMask.xy) * vec2(aspS, 1.0);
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

                if (uMonoMix > 0.004) {
                    float mono = clamp(dot(rgb, uBwWeights), 0.0, 1.0);
                    rgb = mix(rgb, vec3(mono), clamp(uMonoMix, 0.0, 1.0));
                }

                // 3D .cube LUT trilinear lookup on 1024x32 horizontal strip atlas
                if (uLutIntensity > 0.004) {
                    float bScaled = clamp(rgb.b, 0.0, 1.0) * 31.0;
                    float b0 = floor(bScaled);
                    float b1 = min(b0 + 1.0, 31.0);
                    float bf = bScaled - b0;
                    float rOff = 0.5 + clamp(rgb.r, 0.0, 1.0) * 31.0;
                    float gUv = (0.5 + clamp(rgb.g, 0.0, 1.0) * 31.0) / 32.0;
                    vec3 lut0 = texture2D(uLutTex, vec2((b0 * 32.0 + rOff) / 1024.0, gUv)).rgb;
                    vec3 lut1 = texture2D(uLutTex, vec2((b1 * 32.0 + rOff) / 1024.0, gUv)).rgb;
                    rgb = mix(rgb, mix(lut0, lut1, bf), clamp(uLutIntensity, 0.0, 1.0));
                }

                // Cinestill 800T / Aerochrome warm highlight Halation bloom
                if (uHalation > 0.004) {
                    vec2 r1 = uTexelSize * 8.0;
                    vec2 r2 = uTexelSize * 18.0;
                    float hSum = highlightEnergy(texture2D(uContent, vTexCoord + vec2( r1.x, 0.0)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2(-r1.x, 0.0)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2(0.0,  r1.y)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2(0.0, -r1.y)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2( r2.x,  r2.y)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2(-r2.x,  r2.y)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2( r2.x, -r2.y)).rgb)
                               + highlightEnergy(texture2D(uContent, vTexCoord + vec2(-r2.x, -r2.y)).rgb);
                    float bloom = clamp((hSum * 0.125) * uHalation * 0.88, 0.0, 0.92);
                    vec3 glow = vec3(1.0, 0.25, 0.06) * bloom;
                    rgb = vec3(1.0) - (vec3(1.0) - rgb) * (vec3(1.0) - glow);
                }

                // Optical lens Vignette
                if (uVignette > 0.004) {
                    float vd = length(vFrameUv - vec2(0.5, 0.5));
                    float vig = 1.0 - smoothstep(0.26, 0.80, vd) * uVignette * 0.68;
                    rgb *= clamp(vig, 0.15, 1.0);
                }

                // Organic 35mm silver-halide Film Grain (triangular PDF)
                if (uGrain > 0.004) {
                    vec2 gCell = floor(vFrameUv * vec2(780.0, 1380.0)) + vec2(uFrameSeed * 17.0, uFrameSeed * 31.0);
                    float n1 = fract(sin(dot(gCell, vec2(12.9898, 78.233))) * 43758.5453);
                    float n2 = fract(sin(dot(gCell + vec2(3.1, 7.7), vec2(39.346, 11.135))) * 24634.6345);
                    float tri = (n1 + n2) - 1.0;
                    float gl = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    float hiFade = 1.0 - smoothstep(0.80, 1.0, gl) * 0.68;
                    float shFade = 0.38 + 0.62 * smoothstep(0.0, 0.12, gl);
                    rgb = clamp(rgb + vec3(tri * uGrain * 0.115 * hiFade * shFade), 0.0, 1.0);
                }

                // '98 Retro Quartz Date Stamp (bottom-right sprite when recording/exporting video)
                if (uDateStampActive > 0.5) {
                    if (vFrameUv.x >= 0.60 && vFrameUv.x <= 0.96 && vFrameUv.y >= 0.03 && vFrameUv.y <= 0.105) {
                        vec2 dUv = vec2((vFrameUv.x - 0.60) / 0.36, 1.0 - (vFrameUv.y - 0.03) / 0.075);
                        vec4 ds = texture2D(uDateTex, dUv);
                        rgb = clamp(rgb * (1.0 - ds.a) + ds.rgb, 0.0, 1.0);
                    }
                }

                // Live Split-Screen Wipe (Before on left, After on right)
                if (uSplitWipePos > 0.01 && uSplitWipePos < 0.99) {
                    if (vFrameUv.x < uSplitWipePos) {
                        rgb = origSourceRgb;
                    }
                    float lineDist = abs(vFrameUv.x - uSplitWipePos);
                    if (lineDist < 0.0022) {
                        rgb = mix(rgb, vec3(0.88, 1.0, 0.98), 0.92);
                    }
                }

                if (uFocusPeaking > 0.5) {
                    vec2 step2 = uTexelSize * 2.0;
                    float lN = dot(texture2D(uContent, vTexCoord + vec2(0.0, -step2.y)).rgb, vec3(0.2126, 0.7152, 0.0722));
                    float lS = dot(texture2D(uContent, vTexCoord + vec2(0.0,  step2.y)).rgb, vec3(0.2126, 0.7152, 0.0722));
                    float lW = dot(texture2D(uContent, vTexCoord + vec2(-step2.x, 0.0)).rgb, vec3(0.2126, 0.7152, 0.0722));
                    float lE = dot(texture2D(uContent, vTexCoord + vec2( step2.x, 0.0)).rgb, vec3(0.2126, 0.7152, 0.0722));
                    float edgeMag = abs(lN - lS) + abs(lW - lE);
                    float peakMask = smoothstep(0.16, 0.34, edgeMag);
                    rgb = mix(rgb, vec3(0.22, 0.88, 1.0), peakMask * 0.88);
                }

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), color.a);
            }
        """
    }
}

/**
 * OpenGL ES 2.0 OES-to-EGL live preview & dual-surface video recording renderer.
 * Supports Camera2 live preview/recording AND Studio live looping video preview.
 */
internal class PreTiramisuGlPreviewRenderer {

    private val glThread = HandlerThread("SpectrasGlPreview").apply { start() }
    private val glHandler = Handler(glThread.looper)

    @Volatile
    private var snapshot = GlesUniformSnapshot()

    @Volatile
    var isFailed: Boolean = false
        private set

    @Volatile
    private var isReleased: Boolean = false

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var attachedOutputSt: SurfaceTexture? = null
    private var recordingEglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var recordingWidth: Int = 0
    private var recordingHeight: Int = 0
    private var recordingRotate90Ccw: Boolean = false
    private var recordingStartNs: Long = -1L
    private var recordingFrameCallback: ((Long) -> Unit)? = null

    private val shaderProgram = GlesGradingShaderProgram()
    private var oesTextureId: Int = 0
    private var inputSurfaceTexture: SurfaceTexture? = null
    private var hasFirstFrame: Boolean = false
    private val redrawRunnable = Runnable {
        if (!isReleased && !isFailed && hasFirstFrame && eglSurface != EGL14.EGL_NO_SURFACE) {
            drawCurrentFrame(updateTexture = false)
        }
    }

    private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val surfaceDim = IntArray(2)

    fun updateUniforms(
        config: TargetedColorConfig,
        colorBands: ColorBandsConfig,
        channelSwap: Boolean,
        lookGrade: LookGradeParams,
        bypass: Boolean,
        focusPeaking: Boolean = false,
        activeLut: CubeLutData? = null,
        lutIntensity: Float = 1f,
        splitWipePos: Float = -1f,
        maskPreview: Boolean = false,
        maskPreviewSlotIndex: Int = 0
    ) {
        if (isReleased || isFailed) return
        snapshot = GlesUniformSnapshot.fromCameraParams(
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
        glHandler.removeCallbacks(redrawRunnable)
        glHandler.post(redrawRunnable)
    }

    fun updateEditorUniforms(
        config: PhotoEditConfig,
        bypass: Boolean,
        activeLut: CubeLutData? = null,
        lutIntensity: Float = 1f,
        splitWipePos: Float = -1f,
        maskPreview: Boolean = false,
        maskPreviewSlotIndex: Int = 0
    ) {
        if (isReleased || isFailed) return
        snapshot = GlesUniformSnapshot.fromPhotoEditConfig(
            config = config,
            bypass = bypass,
            activeLut = activeLut,
            lutIntensity = lutIntensity,
            splitWipePos = splitWipePos,
            maskPreview = maskPreview,
            maskPreviewSlotIndex = maskPreviewSlotIndex
        )
        glHandler.removeCallbacks(redrawRunnable)
        glHandler.post(redrawRunnable)
    }

    fun getOrAttachInputSurface(outputSt: SurfaceTexture): SurfaceTexture? {
        if (isReleased || isFailed) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && outputSt.isReleased) return null

        val latch = CountDownLatch(1)
        var result: SurfaceTexture? = null
        val posted = glHandler.post {
            try {
                result = attachOnGlThread(outputSt)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize GL preview", t)
                isFailed = true
                cleanupSurfaceOnGlThread()
                result = null
            } finally {
                latch.countDown()
            }
        }
        if (!posted) return null
        try {
            latch.await(1500, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            return null
        }
        return result
    }

    fun detachOutputSurface(outputSt: SurfaceTexture) {
        if (isReleased) return
        val latch = CountDownLatch(1)
        val posted = glHandler.post {
            try {
                if (attachedOutputSt === outputSt) {
                    cleanupSurfaceOnGlThread()
                }
            } finally {
                latch.countDown()
            }
        }
        if (posted) {
            try {
                latch.await(300, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {}
        }
    }

    fun attachRecordingSurface(
        surface: Surface,
        width: Int,
        height: Int,
        rotate90Ccw: Boolean = false,
        onFrameEncoded: (Long) -> Unit
    ): Boolean {
        if (isReleased || isFailed) return false
        val latch = CountDownLatch(1)
        var attached = false
        val posted = glHandler.post {
            try {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglConfig != null) {
                    detachRecordingSurfaceOnGlThread()
                    val attribs = intArrayOf(EGL14.EGL_NONE)
                    val recSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, attribs, 0)
                    if (recSurface != null && recSurface != EGL14.EGL_NO_SURFACE) {
                        recordingEglSurface = recSurface
                        recordingWidth = width.coerceAtLeast(16)
                        recordingHeight = height.coerceAtLeast(16)
                        recordingRotate90Ccw = rotate90Ccw
                        recordingStartNs = -1L
                        recordingFrameCallback = onFrameEncoded
                        attached = true
                    } else {
                        SpectraLog.e(TAG, "Failed to create recording EGLSurface: 0x${Integer.toHexString(EGL14.eglGetError())}")
                    }
                }
            } catch (t: Throwable) {
                SpectraLog.e(TAG, "attachRecordingSurface error", t)
                detachRecordingSurfaceOnGlThread()
            } finally {
                latch.countDown()
            }
        }
        if (!posted) return false
        try {
            latch.await(1000, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            return false
        }
        return attached
    }

    fun detachRecordingSurface() {
        if (isReleased) return
        val latch = CountDownLatch(1)
        val posted = glHandler.post {
            try {
                detachRecordingSurfaceOnGlThread()
            } finally {
                latch.countDown()
            }
        }
        if (posted) {
            try {
                latch.await(1000, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {}
        }
    }

    private fun detachRecordingSurfaceOnGlThread() {
        recordingFrameCallback = null
        recordingStartNs = -1L
        recordingWidth = 0
        recordingHeight = 0
        recordingRotate90Ccw = false
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && recordingEglSurface != EGL14.EGL_NO_SURFACE) {
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
            } else {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
            EGL14.eglDestroySurface(eglDisplay, recordingEglSurface)
            recordingEglSurface = EGL14.EGL_NO_SURFACE
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        val latch = CountDownLatch(1)
        val posted = glHandler.post {
            try {
                cleanupSurfaceOnGlThread()
                cleanupContextOnGlThread()
            } catch (t: Throwable) {
                SpectraLog.w(TAG, "Error during GL release", t)
            } finally {
                latch.countDown()
            }
        }
        if (posted) {
            try {
                latch.await(800, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {}
        }
        glThread.quitSafely()
    }

    private fun attachOnGlThread(outputSt: SurfaceTexture): SurfaceTexture? {
        if (isReleased) return null
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            initEglContextOnGlThread()
        }
        val existingInput = inputSurfaceTexture
        val inputAlive = existingInput != null &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !existingInput.isReleased)
        if (attachedOutputSt === outputSt && eglSurface != EGL14.EGL_NO_SURFACE && inputAlive) {
            return existingInput
        }

        cleanupSurfaceOnGlThread()

        val cfg = eglConfig ?: return null
        val attribs = intArrayOf(EGL14.EGL_NONE)
        val surface = EGL14.eglCreateWindowSurface(eglDisplay, cfg, outputSt, attribs, 0)
        if (surface == null || surface == EGL14.EGL_NO_SURFACE) {
            Log.e(TAG, "eglCreateWindowSurface failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            return null
        }
        if (!EGL14.eglMakeCurrent(eglDisplay, surface, surface, eglContext)) {
            Log.e(TAG, "eglMakeCurrent failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            EGL14.eglDestroySurface(eglDisplay, surface)
            return null
        }
        eglSurface = surface
        attachedOutputSt = outputSt
        hasFirstFrame = false

        if (!shaderProgram.isInitialized) {
            shaderProgram.initOnGlThread()
        }

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        oesTextureId = texIds[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val st = SurfaceTexture(oesTextureId)
        st.setOnFrameAvailableListener({
            if (!isReleased && !isFailed && inputSurfaceTexture === st) {
                drawCurrentFrame(updateTexture = true)
            }
        }, glHandler)
        inputSurfaceTexture = st
        return st
    }

    private fun initEglContextOnGlThread() {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            throw IllegalStateException("eglGetDisplay failed")
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw IllegalStateException("eglInitialize failed")
        }
        val recordableConfigAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val fallbackConfigAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val chosen = EGL14.eglChooseConfig(display, recordableConfigAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0
        if (!chosen) {
            if (!EGL14.eglChooseConfig(display, fallbackConfigAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                throw IllegalStateException("eglChooseConfig failed")
            }
        }
        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        val context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (context == null || context == EGL14.EGL_NO_CONTEXT) {
            throw IllegalStateException("eglCreateContext failed")
        }
        eglDisplay = display
        eglConfig = configs[0]
        eglContext = context
    }

    private fun drawCurrentFrame(updateTexture: Boolean) {
        val st = inputSurfaceTexture ?: return
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE || !shaderProgram.isInitialized) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && st.isReleased) return

        try {
            if (EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW) != eglSurface) {
                if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return
            }
            if (updateTexture) {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
                hasFirstFrame = true
            }
            if (!hasFirstFrame) return

            EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_WIDTH, surfaceDim, 0)
            EGL14.eglQuerySurface(eglDisplay, eglSurface, EGL14.EGL_HEIGHT, surfaceDim, 1)
            val w = surfaceDim[0].coerceAtLeast(1)
            val h = surfaceDim[1].coerceAtLeast(1)

            val s = snapshot
            shaderProgram.renderPass(
                oesTextureId = oesTextureId,
                texMatrix = texMatrix,
                w = w,
                h = h,
                s = s,
                allowFocusPeaking = true,
                bakeDateStamp = true,
                rotate90Ccw = false,
                advanceGrainSeed = updateTexture
            )
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)

            // Secondary GPU pass directly into MediaCodec's EGLSurface while recording live video
            val recSurface = recordingEglSurface
            if (updateTexture && recSurface != EGL14.EGL_NO_SURFACE && recordingWidth > 0 && recordingHeight > 0) {
                if (EGL14.eglMakeCurrent(eglDisplay, recSurface, recSurface, eglContext)) {
                    val nowNs = System.nanoTime()
                    if (recordingStartNs < 0L) recordingStartNs = nowNs
                    val relPtsNs = (nowNs - recordingStartNs).coerceAtLeast(0L)
                    shaderProgram.renderPass(
                        oesTextureId = oesTextureId,
                        texMatrix = texMatrix,
                        w = recordingWidth,
                        h = recordingHeight,
                        s = s,
                        allowFocusPeaking = false,
                        bakeDateStamp = true,
                        rotate90Ccw = recordingRotate90Ccw,
                        advanceGrainSeed = false
                    )
                    EGLExt.eglPresentationTimeANDROID(eglDisplay, recSurface, relPtsNs)
                    EGL14.eglSwapBuffers(eglDisplay, recSurface)
                    EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    recordingFrameCallback?.invoke(relPtsNs / 1000L)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "drawCurrentFrame error", t)
        }
    }

    private fun cleanupSurfaceOnGlThread() {
        detachRecordingSurfaceOnGlThread()
        hasFirstFrame = false
        attachedOutputSt = null
        shaderProgram.resetStateCache()
        inputSurfaceTexture?.let { st ->
            try {
                st.setOnFrameAvailableListener(null)
                st.release()
            } catch (_: Throwable) {}
        }
        inputSurfaceTexture = null

        if (oesTextureId != 0) {
            val tex = intArrayOf(oesTextureId)
            GLES20.glDeleteTextures(1, tex, 0)
            oesTextureId = 0
        }

        if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            eglSurface = EGL14.EGL_NO_SURFACE
        }
    }

    private fun cleanupContextOnGlThread() {
        detachRecordingSurfaceOnGlThread()
        shaderProgram.releaseOnGlThread()
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }

    companion object {
        private const val TAG = "PreTiramisuGlPreview"
        internal const val EGL_RECORDABLE_ANDROID = 0x3142
    }
}
