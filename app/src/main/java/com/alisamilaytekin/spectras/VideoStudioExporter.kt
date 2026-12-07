package com.alisamilaytekin.spectras

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal data class StudioVideoMeta(
    val durationMs: Long,
    val uprightWidth: Int,
    val uprightHeight: Int,
    val rotationDegrees: Int,
    val firstFrameBitmap: Bitmap?
)

internal object VideoStudioExporter {
    private const val TAG = "VideoStudioExporter"

    fun inspectVideoUri(context: Context, uri: Uri): StudioVideoMeta? {
        val retriever = MediaMetadataRetriever()
        var rawFrame: Bitmap? = null
        var scaledFrame: Bitmap? = null
        return try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 360 + 360) % 360
            val swapped = rot == 90 || rot == 270
            val upW = if (swapped) rawH else rawW
            val upH = if (swapped) rawW else rawH

            val sampleTimeUs = if (durMs > 600L) 250_000L else 0L
            rawFrame = retriever.getFrameAtTime(sampleTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            scaledFrame = if (rawFrame != null) {
                val maxSide = 1280
                val s = (maxSide.toFloat() / max(rawFrame.width, rawFrame.height).coerceAtLeast(1)).coerceAtMost(1f)
                if (s < 0.99f) {
                    val out = Bitmap.createScaledBitmap(
                        rawFrame,
                        (rawFrame.width * s).roundToInt().coerceAtLeast(32),
                        (rawFrame.height * s).roundToInt().coerceAtLeast(32),
                        true
                    )
                    if (out !== rawFrame) rawFrame.recycle()
                    out
                } else {
                    rawFrame
                }
            } else null

            if (upW <= 0 && scaledFrame == null) return null
            val meta = StudioVideoMeta(
                durationMs = durMs.coerceAtLeast(0L),
                uprightWidth = if (upW > 0) upW else (scaledFrame?.width ?: 1080),
                uprightHeight = if (upH > 0) upH else (scaledFrame?.height ?: 1920),
                rotationDegrees = rot,
                firstFrameBitmap = scaledFrame
            )
            rawFrame = null
            scaledFrame = null
            meta
        } catch (oom: OutOfMemoryError) {
            if (scaledFrame != null && !scaledFrame.isRecycled) scaledFrame.recycle()
            if (rawFrame != null && rawFrame !== scaledFrame && !rawFrame.isRecycled) rawFrame.recycle()
            SpectraLog.e(TAG, "Out of memory inspecting video URI", oom)
            null
        } catch (t: Throwable) {
            if (scaledFrame != null && !scaledFrame.isRecycled) scaledFrame.recycle()
            if (rawFrame != null && rawFrame !== scaledFrame && !rawFrame.isRecycled) rawFrame.recycle()
            SpectraLog.e(TAG, "Failed to inspect video URI", t)
            null
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
    }

    /**
     * Hardware-accelerated Gallery Video Transcoder:
     * MediaExtractor + MediaCodec Decoder -> OES SurfaceTexture -> EGL14 + GlesGradingShaderProgram
     * -> Hardware MediaCodec H.264/HEVC Encoder + lossless AAC Audio Passthrough -> MediaMuxer -> Gallery.
     * Supports frame-accurate start/end trim with synchronized audio rebasing and mid-export cancellation.
     */
    fun exportGradedVideoMp4(
        context: Context,
        sourceUri: Uri,
        config: PhotoEditConfig,
        activeLut: CubeLutData? = null,
        lutIntensity: Float = 1f,
        splitWipePos: Float = -1f,
        quality: VideoQualityOption = VideoQualityOption.FHD_1080P,
        codecOption: VideoCodecOption = VideoCodecOption.H264,
        keepOriginalAudio: Boolean = true,
        trimStartMs: Long = 0L,
        trimEndMs: Long = -1L,
        cancelFlag: AtomicBoolean? = null,
        onProgress: (Float) -> Unit
    ): Uri? {
        val tempFile = File(context.cacheDir, "spectras_vid_edit_${System.currentTimeMillis()}.mp4")
        val callbackThread = HandlerThread("SpectrasVidDecodeCb").apply { start() }
        val callbackHandler = Handler(callbackThread.looper)

        var pfd = context.contentResolver.openFileDescriptor(sourceUri, "r") ?: run {
            callbackThread.quitSafely()
            return null
        }

        var videoExtractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var encoderInputSurface: Surface? = null
        var decoderSurface: Surface? = null
        var decoderSurfaceTexture: SurfaceTexture? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        val shaderProgram = GlesGradingShaderProgram()
        var oesTexId = 0

        return try {
            if (cancelFlag?.get() == true) return null
            onProgress(0.02f)

            // Retrieve container rotation fallback via MediaMetadataRetriever
            var metaRotation = 0
            var metaDurationUs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, sourceUri)
                metaRotation = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 360 + 360) % 360
                metaDurationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
            } catch (_: Throwable) {
            } finally {
                try { retriever.release() } catch (_: Throwable) {}
            }

            videoExtractor = MediaExtractor().apply { setDataSource(pfd.fileDescriptor) }
            var videoTrackIdx = -1
            var audioTrackIdx = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null

            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (videoTrackIdx < 0 && mime.startsWith("video/")) {
                    videoTrackIdx = i
                    videoFormat = fmt
                } else if (audioTrackIdx < 0 && keepOriginalAudio && mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                    audioTrackIdx = i
                    audioFormat = fmt
                }
            }

            val vFmt = videoFormat ?: return null
            val vMime = vFmt.getString(MediaFormat.KEY_MIME) ?: return null
            videoExtractor.selectTrack(videoTrackIdx)

            val trimStartUs = (trimStartMs.coerceAtLeast(0L)) * 1000L
            val effectiveEndUs = if (trimEndMs > trimStartMs) trimEndMs * 1000L else Long.MAX_VALUE
            if (trimStartUs > 0L) {
                videoExtractor.seekTo(trimStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val rawW = if (vFmt.containsKey(MediaFormat.KEY_WIDTH)) vFmt.getInteger(MediaFormat.KEY_WIDTH) else 1920
            val rawH = if (vFmt.containsKey(MediaFormat.KEY_HEIGHT)) vFmt.getInteger(MediaFormat.KEY_HEIGHT) else 1080
            val fmtRot = if (vFmt.containsKey(MediaFormat.KEY_ROTATION)) {
                ((vFmt.getInteger(MediaFormat.KEY_ROTATION) % 360) + 360) % 360
            } else {
                metaRotation
            }
            try { vFmt.setInteger(MediaFormat.KEY_ROTATION, fmtRot) } catch (_: Throwable) {}

            val totalDurationUs = when {
                vFmt.containsKey(MediaFormat.KEY_DURATION) -> vFmt.getLong(MediaFormat.KEY_DURATION)
                else -> metaDurationUs
            }.coerceAtLeast(1L)
            val clipEndBoundUs = if (effectiveEndUs == Long.MAX_VALUE) totalDurationUs else minOf(totalDurationUs, effectiveEndUs)
            val effectiveDurationUs = (clipEndBoundUs - trimStartUs).coerceAtLeast(1L)

            val fps = try {
                if (vFmt.containsKey(MediaFormat.KEY_FRAME_RATE)) vFmt.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(15, 60)
                else 30
            } catch (_: Throwable) {
                30
            }

            val swapped = fmtRot == 90 || fmtRot == 270
            val uprightW = (if (swapped) rawH else rawW).coerceAtLeast(64)
            val uprightH = (if (swapped) rawW else rawH).coerceAtLeast(64)

            val spec = chooseBestVideoEncodeSpec(
                desiredWidth = uprightW,
                desiredHeight = uprightH,
                maxShortEdge = quality.targetShortEdge,
                preferredCodec = codecOption
            )
            val encW = spec.encoderWidth
            val encH = spec.encoderHeight

            val (encCodec, _) = createConfiguredVideoEncoder(spec, fps = fps)
            encoder = encCodec
            encoderInputSurface = encCodec.createInputSurface()
            encCodec.start()

            // Initialize Offscreen EGL bound directly to MediaCodec Encoder Input Surface
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) throw IllegalStateException("eglGetDisplay failed")
            val eglVer = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, eglVer, 0, eglVer, 1)) {
                throw IllegalStateException("eglInitialize failed")
            }
            val cfgAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                PreTiramisuGlPreviewRenderer.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numCfg = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, cfgAttribs, 0, configs, 0, 1, numCfg, 0) || numCfg[0] <= 0) {
                throw IllegalStateException("eglChooseConfig failed")
            }
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], encoderInputSurface, surfAttribs, 0)
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                throw IllegalStateException("eglMakeCurrent failed")
            }

            shaderProgram.initOnGlThread()

            val texArr = IntArray(1)
            GLES20.glGenTextures(1, texArr, 0)
            oesTexId = texArr[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val frameSync = Object()
            var frameAvailable = false
            val st = SurfaceTexture(oesTexId)
            st.setOnFrameAvailableListener({
                synchronized(frameSync) {
                    frameAvailable = true
                    frameSync.notifyAll()
                }
            }, callbackHandler)
            decoderSurfaceTexture = st
            decoderSurface = Surface(st)

            decoder = MediaCodec.createDecoderByType(vMime)
            decoder.configure(vFmt, decoderSurface, null, 0)
            decoder.start()

            val activeMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            activeMuxer.setOrientationHint(if (spec.rotate90CcwForLandscape) 90 else 0)

            var muxerVideoTrack = -1
            var muxerAudioTrack = -1
            val snapshot = GlesUniformSnapshot.fromPhotoEditConfig(
                config = config,
                bypass = false,
                activeLut = activeLut,
                lutIntensity = lutIntensity,
                splitWipePos = splitWipePos
            )

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            val texMatrix = FloatArray(16)
            val rotFixMatrix = FloatArray(16)
            val finalTexMatrix = FloatArray(16)

            var extractorDone = false
            var decoderDone = false
            var encoderDone = false
            var wasCancelled = false
            var lastVideoPtsUs = -1L
            var firstKeptVideoPtsUs = -1L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(encInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxerVideoTrack = activeMuxer.addTrack(encoder.outputFormat)
                                if (audioFormat != null && audioTrackIdx >= 0) {
                                    muxerAudioTrack = try {
                                        activeMuxer.addTrack(audioFormat)
                                    } catch (t: Throwable) {
                                        Log.w(TAG, "Audio track passthrough skipped", t)
                                        -1
                                    }
                                }
                                activeMuxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encodedBuf: ByteBuffer? = encoder.getOutputBuffer(outIdx)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                encInfo.size = 0
                            }
                            if (encInfo.size > 0 && muxerStarted && muxerVideoTrack >= 0 && encodedBuf != null) {
                                if (encInfo.presentationTimeUs <= lastVideoPtsUs) {
                                    encInfo.presentationTimeUs = lastVideoPtsUs + 1000L
                                }
                                lastVideoPtsUs = encInfo.presentationTimeUs
                                encodedBuf.position(encInfo.offset)
                                encodedBuf.limit(encInfo.offset + encInfo.size)
                                activeMuxer.writeSampleData(muxerVideoTrack, encodedBuf, encInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                encoderDone = true
                                break
                            }
                        }
                    }
                }
            }

            while (!encoderDone) {
                if (cancelFlag?.get() == true) {
                    wasCancelled = true
                    break
                }

                // 1) Feed compressed video samples to decoder (up to trimEnd)
                if (!extractorDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) videoExtractor.readSampleData(inBuf, 0) else -1
                        val sampleTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                        if (sampleSize < 0 || (effectiveEndUs < Long.MAX_VALUE && sampleTimeUs > effectiveEndUs + 250_000L)) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extractorDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs, 0)
                            videoExtractor.advance()
                        }
                    }
                }

                // 2) Dequeue decoded frames -> skip < trimStart -> render [trimStart..trimEnd] through GLES shader
                if (!decoderDone) {
                    val decOutIdx = decoder.dequeueOutputBuffer(decInfo, 10_000L)
                    if (decOutIdx >= 0) {
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        val rawPtsUs = decInfo.presentationTimeUs.coerceAtLeast(0L)
                        val inTrimWindow = rawPtsUs >= trimStartUs && rawPtsUs <= effectiveEndUs
                        val doRender = decInfo.size > 0 && inTrimWindow
                        decoder.releaseOutputBuffer(decOutIdx, doRender)

                        if (doRender) {
                            var gotFrame = false
                            synchronized(frameSync) {
                                val deadline = System.currentTimeMillis() + 600L
                                while (!frameAvailable && System.currentTimeMillis() < deadline) {
                                    frameSync.wait(100L)
                                }
                                gotFrame = frameAvailable
                                frameAvailable = false
                            }
                            if (gotFrame) {
                                st.updateTexImage()
                                st.getTransformMatrix(texMatrix)

                                val matrixRotated90 = abs(texMatrix[1]) > 0.4f || abs(texMatrix[4]) > 0.4f
                                val useMatrix = if (fmtRot != 0 && !matrixRotated90 && (fmtRot == 90 || fmtRot == 180 || fmtRot == 270)) {
                                    Matrix.setIdentityM(rotFixMatrix, 0)
                                    Matrix.translateM(rotFixMatrix, 0, 0.5f, 0.5f, 0f)
                                    Matrix.rotateM(rotFixMatrix, 0, -fmtRot.toFloat(), 0f, 0f, 1f)
                                    Matrix.translateM(rotFixMatrix, 0, -0.5f, -0.5f, 0f)
                                    Matrix.multiplyMM(finalTexMatrix, 0, texMatrix, 0, rotFixMatrix, 0)
                                    finalTexMatrix
                                } else {
                                    texMatrix
                                }

                                if (firstKeptVideoPtsUs < 0L) {
                                    firstKeptVideoPtsUs = rawPtsUs
                                }
                                val rebasedPtsUs = (rawPtsUs - firstKeptVideoPtsUs).coerceAtLeast(0L)
                                shaderProgram.renderPass(
                                    oesTextureId = oesTexId,
                                    texMatrix = useMatrix,
                                    w = encW,
                                    h = encH,
                                    s = snapshot,
                                    allowFocusPeaking = false,
                                    bakeDateStamp = true,
                                    rotate90Ccw = spec.rotate90CcwForLandscape,
                                    advanceGrainSeed = true
                                )
                                EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, rebasedPtsUs * 1000L)
                                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                                drainEncoder(endOfStream = false)

                                val prog = (0.04f + 0.88f * (rebasedPtsUs.toFloat() / effectiveDurationUs.toFloat())).coerceIn(0.04f, 0.92f)
                                onProgress(prog)
                            }
                        }

                        if (isEos || rawPtsUs > effectiveEndUs) {
                            decoderDone = true
                            drainEncoder(endOfStream = true)
                        }
                    } else if (decOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        drainEncoder(endOfStream = false)
                    }
                } else {
                    drainEncoder(endOfStream = true)
                }
            }

            if (wasCancelled || cancelFlag?.get() == true) {
                return null
            }

            // 3) Zero-loss AAC Audio Passthrough aligned cleanly to trimmed video window
            if (muxerStarted && muxerAudioTrack >= 0 && audioTrackIdx >= 0) {
                try {
                    pfd.close()
                    pfd = context.contentResolver.openFileDescriptor(sourceUri, "r") ?: pfd
                    audioExtractor = MediaExtractor().apply {
                        setDataSource(pfd.fileDescriptor)
                        selectTrack(audioTrackIdx)
                        if (trimStartUs > 0L) {
                            seekTo(trimStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        }
                    }
                    val audioBuf = ByteBuffer.allocateDirect(256 * 1024)
                    val audioInfo = MediaCodec.BufferInfo()
                    val audioBaseUs = if (firstKeptVideoPtsUs >= 0L) firstKeptVideoPtsUs else trimStartUs
                    var lastAudioPtsUs = -1L
                    val maxRebasedAudioPtsUs = if (lastVideoPtsUs > 0L) lastVideoPtsUs + 200_000L else effectiveDurationUs
                    while (true) {
                        if (cancelFlag?.get() == true) {
                            wasCancelled = true
                            break
                        }
                        audioBuf.clear()
                        val size = audioExtractor.readSampleData(audioBuf, 0)
                        if (size < 0) break
                        val samplePtsUs = audioExtractor.sampleTime
                        if (samplePtsUs < 0L) {
                            audioExtractor.advance()
                            continue
                        }
                        if (effectiveEndUs < Long.MAX_VALUE && samplePtsUs > effectiveEndUs + 200_000L) break
                        if (samplePtsUs >= trimStartUs) {
                            val rebasedAudioPts = (samplePtsUs - audioBaseUs).coerceAtLeast(0L)
                            if (rebasedAudioPts > maxRebasedAudioPtsUs) break
                            if (rebasedAudioPts > lastAudioPtsUs) {
                                audioInfo.offset = 0
                                audioInfo.size = size
                                audioInfo.presentationTimeUs = rebasedAudioPts
                                audioInfo.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                                } else 0
                                activeMuxer.writeSampleData(muxerAudioTrack, audioBuf, audioInfo)
                                lastAudioPtsUs = rebasedAudioPts
                            }
                        }
                        audioExtractor.advance()
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Audio copy warning (video remains intact)", t)
                }
            }

            if (wasCancelled || cancelFlag?.get() == true) {
                return null
            }

            onProgress(0.96f)
            if (muxerStarted) {
                activeMuxer.stop()
                muxerStarted = false
            }
            activeMuxer.release()
            muxer = null

            val savedUri = saveVideoFileToGallery(context, tempFile)
            onProgress(1.0f)
            savedUri
        } catch (t: Throwable) {
            SpectraLog.e(TAG, "Video Studio export failed", t)
            null
        } finally {
            try { decoder?.stop() } catch (_: Throwable) {}
            try { decoder?.release() } catch (_: Throwable) {}
            try { encoder?.stop() } catch (_: Throwable) {}
            try { encoder?.release() } catch (_: Throwable) {}
            try { encoderInputSurface?.release() } catch (_: Throwable) {}
            try { decoderSurface?.release() } catch (_: Throwable) {}
            try {
                decoderSurfaceTexture?.setOnFrameAvailableListener(null)
                decoderSurfaceTexture?.release()
            } catch (_: Throwable) {}
            try { videoExtractor?.release() } catch (_: Throwable) {}
            try { audioExtractor?.release() } catch (_: Throwable) {}
            try { pfd.close() } catch (_: Throwable) {}
            muxer?.let { m ->
                if (muxerStarted) {
                    try { m.stop() } catch (_: Throwable) {}
                }
                try { m.release() } catch (_: Throwable) {}
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                try {
                    if (oesTexId != 0) {
                        GLES20.glDeleteTextures(1, intArrayOf(oesTexId), 0)
                    }
                    shaderProgram.releaseOnGlThread()
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                    EGL14.eglTerminate(eglDisplay)
                } catch (_: Throwable) {}
            }
            callbackThread.quitSafely()
            if (tempFile.exists()) {
                try { tempFile.delete() } catch (_: Throwable) {}
            }
        }
    }
}
