package com.alisamilaytekin.spectras

import android.graphics.Bitmap
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.SurfaceTexture
import android.media.ImageReader
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Instrumented GPU/CPU parity suite verifying that the live preview shaders
 * (OpenGL ES 2.0 on all Android 7+ devices and AGSL RuntimeShader on Android 13+)
 * match CPU [applyTargetedHslToBitmap] output within <= 3/255 per channel.
 */
@RunWith(AndroidJUnit4::class)
class GpuCpuParityInstrumentedTest {

    private data class ParityScenario(
        val name: String,
        val config: TargetedColorConfig = TargetedColorConfig(),
        val colorBands: ColorBandsConfig = ColorBandsConfig(),
        val channelSwap: Boolean = false,
        val lookGrade: LookGradeParams = LookGradeParams(),
        val bypass: Boolean = false
    )

    private fun buildTestPaletteBitmap(): Bitmap {
        val w = PALETTE_SIZE
        val h = PALETTE_SIZE
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                pixels[y * w + x] = when {
                    y < 48 -> {
                        val hue = (x.toFloat() / w.toFloat()) * 360f
                        val sat = 0.20f + 0.80f * (x % 8) / 7f
                        val value = 0.25f + 0.72f * (y.toFloat() / 47f)
                        hsvToArgbInt(hue, sat, value)
                    }
                    else -> {
                        val gray = (24 + (x * 212) / (w - 1)).coerceIn(0, 255)
                        (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun buildScenarios(): List<ParityScenario> {
        val rawFilm = AESTHETIC_PRESETS.first { it.name != "Natural" && it.lookGrade.isActive }
        val isolatedFilmLook = rawFilm.lookGrade.copy(
            sharpness = 0f,
            clarity = 0f,
            halation = 0f,
            grain = 0f,
            vignette = 0f,
            dateStampEnabled = false
        )
        return listOf(
            ParityScenario(
                name = "neutral_passthrough",
                bypass = false
            ),
            ParityScenario(
                name = "infrared_channel_swap",
                channelSwap = true
            ),
            ParityScenario(
                name = "film_preset_${rawFilm.name}",
                colorBands = rawFilm.colorBands,
                channelSwap = rawFilm.channelSwap,
                lookGrade = isolatedFilmLook
            ),
            ParityScenario(
                name = "monotone_tone_curve",
                lookGrade = LookGradeParams(toneCurve = ToneCurvePreset.MEDIUM_S.toConfig())
            ),
            ParityScenario(
                name = "bands_hsl_plus_targeted_swap",
                config = TargetedColorConfig(
                    targetHue = 120f,
                    targetSat = 0.70f,
                    targetLum = 0.50f,
                    deltaHue = 75f,
                    deltaSat = 0.15f,
                    deltaLum = 0.08f,
                    hueWidth = 24f,
                    hueFeather = 18f,
                    isActive = true
                ),
                colorBands = ColorBandsConfig().update(ColorBand.BLUE) {
                    it.copy(deltaHue = -32f, deltaSat = 0.22f, deltaLum = -0.10f)
                }
            )
        )
    }

    @Test
    fun gpuAndCpuGradingPipelinesStayWithinTolerance() {
        val srcBitmap = buildTestPaletteBitmap()
        val srcCopyForGl = srcBitmap.copy(Bitmap.Config.ARGB_8888, false)
        val w = srcBitmap.width
        val h = srcBitmap.height
        val scenarios = buildScenarios()
        try {
            val glesSession = GlesOffscreenHarness(w, h)
            try {
                for (scenario in scenarios) {
                    val cpuOut = applyTargetedHslToBitmap(
                        bitmap = srcBitmap.copy(Bitmap.Config.ARGB_8888, true),
                        config = scenario.config,
                        colorBands = scenario.colorBands,
                        channelSwap = scenario.channelSwap,
                        lookGrade = scenario.lookGrade,
                        bakeDateStamp = false
                    )
                    val cpuPixels = IntArray(w * h)
                    cpuOut.getPixels(cpuPixels, 0, w, 0, 0, w, h)
                    if (cpuOut !== srcBitmap && !cpuOut.isRecycled) cpuOut.recycle()

                    val glesPixels = glesSession.renderBitmap(srcCopyForGl, scenario)
                    assertChannelParity(
                        pipelineName = "GLES2",
                        scenarioName = scenario.name,
                        w = w,
                        h = h,
                        expectedArgb = cpuPixels,
                        actualArgb = glesPixels,
                        maxAllowedDelta = MAX_CHANNEL_DELTA
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val agslPixels = renderAgslBitmap(srcBitmap, scenario)
                        assertChannelParity(
                            pipelineName = "AGSL",
                            scenarioName = scenario.name,
                            w = w,
                            h = h,
                            expectedArgb = cpuPixels,
                            actualArgb = agslPixels,
                            maxAllowedDelta = MAX_CHANNEL_DELTA
                        )
                    }
                }
            } finally {
                glesSession.release()
            }
        } finally {
            if (!srcCopyForGl.isRecycled) srcCopyForGl.recycle()
            if (!srcBitmap.isRecycled) srcBitmap.recycle()
        }
    }

    private fun assertChannelParity(
        pipelineName: String,
        scenarioName: String,
        w: Int,
        h: Int,
        expectedArgb: IntArray,
        actualArgb: IntArray,
        maxAllowedDelta: Int
    ) {
        var worstDelta = 0
        var worstInfo = ""
        for (i in expectedArgb.indices) {
            val exp = expectedArgb[i]
            val act = actualArgb[i]
            val er = (exp ushr 16) and 0xFF
            val eg = (exp ushr 8) and 0xFF
            val eb = exp and 0xFF
            val ar = (act ushr 16) and 0xFF
            val ag = (act ushr 8) and 0xFF
            val ab = act and 0xFF
            val delta = maxOf(abs(er - ar), maxOf(abs(eg - ag), abs(eb - ab)))
            if (delta > worstDelta) {
                worstDelta = delta
                val x = i % w
                val y = i / w
                worstInfo = "$pipelineName [$scenarioName] at ($x,$y) in ${w}x$h: cpu=($er,$eg,$eb) gpu=($ar,$ag,$ab) delta=$delta"
            }
        }
        assertTrue(
            "$pipelineName parity exceeded tolerance ($maxAllowedDelta/255): $worstInfo",
            worstDelta <= maxAllowedDelta
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun renderAgslBitmap(srcBitmap: Bitmap, scenario: ParityScenario): IntArray {
        val w = srcBitmap.width
        val h = srcBitmap.height
        val imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        val hardwareRenderer = HardwareRenderer()
        try {
            hardwareRenderer.setSurface(imageReader.surface)
            val renderNode = RenderNode("agsl_parity_${scenario.name}").apply {
                setPosition(0, 0, w, h)
                val canvas = beginRecording(w, h)
                canvas.drawBitmap(srcBitmap, 0f, 0f, null)
                endRecording()
                val shader = buildHslRuntimeShader(
                    width = w.toFloat(),
                    height = h.toFloat(),
                    config = scenario.config,
                    colorBands = scenario.colorBands,
                    channelSwap = scenario.channelSwap,
                    lookGrade = scenario.lookGrade,
                    bypass = scenario.bypass
                )
                setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "uContent"))
            }
            hardwareRenderer.setContentRoot(renderNode)
            hardwareRenderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()

            val image = imageReader.acquireLatestImage()
                ?: error("ImageReader returned null image for AGSL scenario ${scenario.name}")
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val out = IntArray(w * h)
                for (y in 0 until h) {
                    val rowStart = y * rowStride
                    for (x in 0 until w) {
                        val off = rowStart + x * pixelStride
                        val r = buffer.get(off).toInt() and 0xFF
                        val g = buffer.get(off + 1).toInt() and 0xFF
                        val b = buffer.get(off + 2).toInt() and 0xFF
                        val a = buffer.get(off + 3).toInt() and 0xFF
                        out[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                return out
            } finally {
                image.close()
            }
        } finally {
            try {
                hardwareRenderer.destroy()
            } catch (_: Throwable) {
            }
            try {
                imageReader.close()
            } catch (_: Throwable) {
            }
        }
    }

    private class GlesOffscreenHarness(
        private val width: Int,
        private val height: Int
    ) {
        private val frameThread = HandlerThread("ParitySurfaceTex").apply { start() }
        private val frameHandler = Handler(frameThread.looper)

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var oesTexId: Int = 0
        private var surfaceTexture: SurfaceTexture? = null
        private var inputSurface: Surface? = null
        private val shaderProgram = GlesGradingShaderProgram()
        private val readBuffer: ByteBuffer =
            ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())

        @Volatile
        private var frameLatch: CountDownLatch? = null

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            require(eglDisplay != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay failed" }
            val vers = IntArray(2)
            require(EGL14.eglInitialize(eglDisplay, vers, 0, vers, 1)) { "eglInitialize failed" }

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            require(EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) {
                "eglChooseConfig failed"
            }
            val config = configs[0]!!
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            require(eglContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, config, pbufferAttribs, 0)
            require(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface failed" }
            require(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                "eglMakeCurrent failed"
            }

            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            oesTexId = texIds[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val st = SurfaceTexture(oesTexId).apply {
                setDefaultBufferSize(width, height)
                setOnFrameAvailableListener({ frameLatch?.countDown() }, frameHandler)
            }
            surfaceTexture = st
            inputSurface = Surface(st)
            shaderProgram.initOnGlThread()
        }

        fun renderBitmap(srcBitmap: Bitmap, scenario: ParityScenario): IntArray {
            val st = surfaceTexture!!
            val surf = inputSurface!!
            val latch = CountDownLatch(1)
            frameLatch = latch

            val canvas = surf.lockCanvas(null)
            try {
                canvas.drawBitmap(srcBitmap, 0f, 0f, null)
            } finally {
                surf.unlockCanvasAndPost(canvas)
            }
            assertTrue("Timed out waiting for SurfaceTexture frame", latch.await(5, TimeUnit.SECONDS))
            st.updateTexImage()
            val texMatrix = FloatArray(16)
            st.getTransformMatrix(texMatrix)

            val snap = GlesUniformSnapshot.fromCameraParams(
                config = scenario.config,
                colorBands = scenario.colorBands,
                channelSwap = scenario.channelSwap,
                lookGrade = scenario.lookGrade,
                bypass = scenario.bypass
            )
            shaderProgram.renderPass(
                oesTextureId = oesTexId,
                texMatrix = texMatrix,
                w = width,
                h = height,
                s = snap,
                allowFocusPeaking = false,
                bakeDateStamp = false,
                rotate90Ccw = false,
                advanceGrainSeed = false
            )
            GLES20.glFinish()

            readBuffer.clear()
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, readBuffer)
            readBuffer.rewind()

            val out = IntArray(width * height)
            // glReadPixels reads bottom-up rows; flip vertically into top-down Android Bitmap coords
            for (glY in 0 until height) {
                val androidY = height - 1 - glY
                val rowOff = androidY * width
                for (x in 0 until width) {
                    val r = readBuffer.get().toInt() and 0xFF
                    val g = readBuffer.get().toInt() and 0xFF
                    val b = readBuffer.get().toInt() and 0xFF
                    val a = readBuffer.get().toInt() and 0xFF
                    out[rowOff + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return out
        }

        fun release() {
            try {
                shaderProgram.releaseOnGlThread()
            } catch (_: Throwable) {
            }
            try {
                inputSurface?.release()
            } catch (_: Throwable) {
            }
            try {
                surfaceTexture?.release()
            } catch (_: Throwable) {
            }
            if (oesTexId != 0) {
                try {
                    GLES20.glDeleteTextures(1, intArrayOf(oesTexId), 0)
                } catch (_: Throwable) {
                }
                oesTexId = 0
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            }
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            eglDisplay = EGL14.EGL_NO_DISPLAY
            frameThread.quitSafely()
        }
    }

    companion object {
        private const val PALETTE_SIZE = 64
        private const val MAX_CHANNEL_DELTA = 3
    }
}
