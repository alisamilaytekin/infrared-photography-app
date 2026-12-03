package com.alisamilaytekin.spectras

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Surface
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal fun chooseSupportedAvcSize(
    desiredWidth: Int,
    desiredHeight: Int
): Pair<Int, Int> {
    fun align16(v: Int): Int = ((v + 8) / 16).coerceAtLeast(16) * 16
    val aspect = desiredWidth.toFloat() / desiredHeight.coerceAtLeast(1).toFloat()
    val portrait = desiredHeight >= desiredWidth

    val candidateShortEdges = listOf(1080, 720, 540, 480)
    val candidates = candidateShortEdges.map { shortEdge ->
        val rawW = if (portrait) shortEdge else (shortEdge * aspect).toInt()
        val rawH = if (portrait) (shortEdge / aspect.coerceAtLeast(0.25f)).toInt() else shortEdge
        val w = align16(rawW.coerceIn(320, 1920))
        val h = align16(rawH.coerceIn(320, 1920))
        w to h
    }.distinct()

    val avcCaps = try {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && it.supportedTypes.any { t -> t.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) } }
            .mapNotNull { info ->
                try {
                    info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                } catch (_: Throwable) {
                    null
                }
            }
    } catch (_: Throwable) {
        emptyList()
    }

    if (avcCaps.isNotEmpty()) {
        for ((w, h) in candidates) {
            if (avcCaps.any { cap -> cap.isSizeSupported(w, h) }) {
                return w to h
            }
        }
    }
    return candidates.firstOrNull { minOf(it.first, it.second) <= 720 } ?: (720 to 960)
}

internal fun saveVideoFileToGallery(
    context: Context,
    sourceMp4: File,
    filePrefix: String = "SpectraS_VID"
): Uri? {
    if (!sourceMp4.exists() || sourceMp4.length() < 1024L) return null
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val fileName = "${filePrefix}_$stamp.mp4"
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/SpectraS")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceMp4).use { inp ->
                        inp.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: run {
                    resolver.delete(uri, null, null)
                    return null
                }
                val publish = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                resolver.update(uri, publish, null, null)
                uri
            } catch (t: Throwable) {
                Log.e("VideoGallery", "Failed writing MediaStore video", t)
                try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                "SpectraS"
            )
            if (!dir.exists()) dir.mkdirs()
            val dst = File(dir, fileName)
            FileInputStream(sourceMp4).use { inp ->
                FileOutputStream(dst).use { out ->
                    inp.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            try {
                MediaScannerConnection.scanFile(context, arrayOf(dst.absolutePath), arrayOf("video/mp4"), null)
            } catch (_: Throwable) {}
            Uri.fromFile(dst)
        }
    } catch (t: Throwable) {
        Log.e("VideoGallery", "saveVideoFileToGallery failed", t)
        null
    }
}

/**
 * Hardware-accelerated Live Filtered Video Recorder (H.264 Surface MediaCodec + optional AAC Audio).
 * Works directly with [PreTiramisuGlPreviewRenderer]'s secondary EGLSurface so every live shader
 * effect (Color Swap 2D pad, Color Pop, 26 Film/IR looks, 12-band mixer, R↔B swap) is baked into
 * the MP4 at 30fps in real time without restarting the camera.
 */
internal class LiveVideoRecorder(
    private val context: Context,
    private val glRenderer: PreTiramisuGlPreviewRenderer
) {
    private val muxerLock = Any()
    private val isRecordingFlag = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)

    private var tempFile: File? = null
    private var videoCodec: MediaCodec? = null
    private var videoInputSurface: Surface? = null
    private var audioCodec: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null
    private var muxer: MediaMuxer? = null

    private var videoTrackIndex: Int = -1
    private var audioTrackIndex: Int = -1
    private var expectAudioTrack: Boolean = false
    private var muxerStarted: Boolean = false
    private var videoFrameCount: Int = 0
    private var lastVideoPtsUs: Long = -1L
    private var lastAudioPtsUs: Long = -1L
    private var recordStartNs: Long = 0L

    private val videoBufferInfo = MediaCodec.BufferInfo()
    private val audioBufferInfo = MediaCodec.BufferInfo()

    val isRecording: Boolean
        get() = isRecordingFlag.get()

    fun start(
        desiredWidth: Int,
        desiredHeight: Int,
        orientationHintDegrees: Int,
        recordAudio: Boolean
    ): Boolean {
        if (!isRecordingFlag.compareAndSet(false, true)) return false
        stopRequested.set(false)
        videoTrackIndex = -1
        audioTrackIndex = -1
        muxerStarted = false
        videoFrameCount = 0
        lastVideoPtsUs = -1L
        lastAudioPtsUs = -1L

        val (encW, encH) = chooseSupportedAvcSize(desiredWidth, desiredHeight)
        val outFile = File(context.cacheDir, "spectras_live_${System.currentTimeMillis()}.mp4")
        tempFile = outFile

        try {
            val bitrate = if (minOf(encW, encH) >= 1000) 8_500_000 else 5_000_000
            val vFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            vCodec.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = vCodec.createInputSurface()
            vCodec.start()
            videoCodec = vCodec
            videoInputSurface = inputSurface

            val m = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val normalizedHint = when ((orientationHintDegrees % 360 + 360) % 360) {
                90 -> 90
                180 -> 180
                270 -> 270
                else -> 0
            }
            m.setOrientationHint(normalizedHint)
            muxer = m

            val hasMicPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            expectAudioTrack = if (recordAudio && hasMicPerm) setupAudioPipeline() else false

            recordStartNs = System.nanoTime()
            val attached = glRenderer.attachRecordingSurface(
                surface = inputSurface,
                width = encW,
                height = encH
            ) {
                drainVideoEncoder(endOfStream = false)
            }
            if (!attached) {
                Log.e(TAG, "Could not attach MediaCodec surface to GL renderer")
                abortAndCleanup()
                return false
            }

            if (expectAudioTrack) {
                startAudioThread()
            }
            return true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start LiveVideoRecorder (${encW}x${encH})", t)
            abortAndCleanup()
            return false
        }
    }

    fun stopAndSave(): Uri? {
        if (!isRecordingFlag.get()) return null
        stopRequested.set(true)

        // 1. Stop GL rendering into MediaCodec surface before signaling EOS
        try {
            glRenderer.detachRecordingSurface()
        } catch (_: Throwable) {}

        // 2. Stop audio thread cleanly
        try {
            audioThread?.join(1500)
        } catch (_: InterruptedException) {}
        audioThread = null

        // 3. Signal EOS and drain remaining video frames
        try {
            videoCodec?.signalEndOfInputStream()
        } catch (_: Throwable) {}
        drainVideoEncoder(endOfStream = true)

        val validOutput = synchronized(muxerLock) {
            muxerStarted && videoFrameCount >= 2
        }

        val fileToSave = tempFile
        releaseCodecsAndMuxer()
        isRecordingFlag.set(false)

        if (!validOutput || fileToSave == null) {
            try { fileToSave?.delete() } catch (_: Throwable) {}
            tempFile = null
            return null
        }

        val savedUri = saveVideoFileToGallery(context, fileToSave, filePrefix = "SpectraS_VID")
        try { fileToSave.delete() } catch (_: Throwable) {}
        tempFile = null
        return savedUri
    }

    fun abortAndCleanup() {
        stopRequested.set(true)
        try { glRenderer.detachRecordingSurface() } catch (_: Throwable) {}
        try { audioThread?.join(500) } catch (_: InterruptedException) {}
        audioThread = null
        releaseCodecsAndMuxer()
        try { tempFile?.delete() } catch (_: Throwable) {}
        tempFile = null
        isRecordingFlag.set(false)
    }

    @SuppressLint("MissingPermission")
    private fun setupAudioPipeline(): Boolean {
        return try {
            val sampleRate = 44_100
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioEncoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioEncoding)
            if (minBuf <= 0) return false
            val bufSize = (minBuf * 2).coerceAtLeast(4096)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.CAMCORDER,
                sampleRate,
                channelConfig,
                audioEncoding,
                bufSize
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return false
            }

            val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufSize)
            }
            val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aCodec.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aCodec.start()

            audioRecord = rec
            audioCodec = aCodec
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Audio setup failed, falling back to video-only MP4", t)
            try { audioRecord?.release() } catch (_: Throwable) {}
            try { audioCodec?.release() } catch (_: Throwable) {}
            audioRecord = null
            audioCodec = null
            false
        }
    }

    private fun startAudioThread() {
        val rec = audioRecord ?: return
        val aCodec = audioCodec ?: return
        val t = Thread({
            val pcmBuf = ByteArray(2048)
            try {
                rec.startRecording()
                while (!stopRequested.get()) {
                    val read = rec.read(pcmBuf, 0, pcmBuf.size)
                    if (read > 0) {
                        val inIdx = aCodec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = aCodec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                inBuf.clear()
                                inBuf.put(pcmBuf, 0, read)
                                val ptsUs = ((System.nanoTime() - recordStartNs) / 1000L).coerceAtLeast(0L)
                                aCodec.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                            }
                        }
                    }
                    drainAudioEncoder(endOfStream = false)
                }
                val inIdx = aCodec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val ptsUs = ((System.nanoTime() - recordStartNs) / 1000L).coerceAtLeast(0L)
                    aCodec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
                drainAudioEncoder(endOfStream = true)
            } catch (e: Throwable) {
                Log.w(TAG, "Audio loop error", e)
                synchronized(muxerLock) {
                    if (audioTrackIndex < 0) {
                        expectAudioTrack = false
                        tryStartMuxerLocked()
                    }
                }
            } finally {
                try { rec.stop() } catch (_: Throwable) {}
            }
        }, "SpectrasAudioRec")
        audioThread = t
        t.start()
    }

    private fun tryStartMuxerLocked() {
        if (muxerStarted) return
        val videoReady = videoTrackIndex >= 0
        val audioReady = !expectAudioTrack || audioTrackIndex >= 0
        if (videoReady && audioReady) {
            try {
                muxer?.start()
                muxerStarted = true
            } catch (t: Throwable) {
                Log.e(TAG, "MediaMuxer start failed", t)
            }
        }
    }

    private fun drainVideoEncoder(endOfStream: Boolean) {
        val codec = videoCodec ?: return
        val timeoutUs = if (endOfStream) 10_000L else 0L
        var loops = 0
        while (loops < 64) {
            loops++
            val outIdx = try {
                codec.dequeueOutputBuffer(videoBufferInfo, timeoutUs)
            } catch (_: Throwable) {
                break
            }
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex < 0) {
                            videoTrackIndex = muxer?.addTrack(codec.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outIdx >= 0 -> {
                    val encodedData: ByteBuffer? = codec.getOutputBuffer(outIdx)
                    if ((videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        videoBufferInfo.size = 0
                    }
                    if (videoBufferInfo.size > 0 && encodedData != null) {
                        synchronized(muxerLock) {
                            if (muxerStarted && videoTrackIndex >= 0) {
                                encodedData.position(videoBufferInfo.offset)
                                encodedData.limit(videoBufferInfo.offset + videoBufferInfo.size)
                                if (videoBufferInfo.presentationTimeUs <= lastVideoPtsUs) {
                                    videoBufferInfo.presentationTimeUs = lastVideoPtsUs + 1_000L
                                }
                                lastVideoPtsUs = videoBufferInfo.presentationTimeUs
                                try {
                                    muxer?.writeSampleData(videoTrackIndex, encodedData, videoBufferInfo)
                                    videoFrameCount++
                                } catch (t: Throwable) {
                                    Log.w(TAG, "writeSampleData(video) failed", t)
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
                else -> break
            }
        }
    }

    private fun drainAudioEncoder(endOfStream: Boolean) {
        val codec = audioCodec ?: return
        val timeoutUs = if (endOfStream) 10_000L else 0L
        var loops = 0
        while (loops < 32) {
            loops++
            val outIdx = try {
                codec.dequeueOutputBuffer(audioBufferInfo, timeoutUs)
            } catch (_: Throwable) {
                break
            }
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (audioTrackIndex < 0) {
                            audioTrackIndex = muxer?.addTrack(codec.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outIdx >= 0 -> {
                    val encodedData: ByteBuffer? = codec.getOutputBuffer(outIdx)
                    if ((audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        audioBufferInfo.size = 0
                    }
                    if (audioBufferInfo.size > 0 && encodedData != null) {
                        synchronized(muxerLock) {
                            if (muxerStarted && audioTrackIndex >= 0) {
                                encodedData.position(audioBufferInfo.offset)
                                encodedData.limit(audioBufferInfo.offset + audioBufferInfo.size)
                                if (audioBufferInfo.presentationTimeUs <= lastAudioPtsUs) {
                                    audioBufferInfo.presentationTimeUs = lastAudioPtsUs + 1_000L
                                }
                                lastAudioPtsUs = audioBufferInfo.presentationTimeUs
                                try {
                                    muxer?.writeSampleData(audioTrackIndex, encodedData, audioBufferInfo)
                                } catch (t: Throwable) {
                                    Log.w(TAG, "writeSampleData(audio) failed", t)
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
                else -> break
            }
        }
    }

    private fun releaseCodecsAndMuxer() {
        try { videoCodec?.stop() } catch (_: Throwable) {}
        try { videoCodec?.release() } catch (_: Throwable) {}
        videoCodec = null

        try { videoInputSurface?.release() } catch (_: Throwable) {}
        videoInputSurface = null

        try { audioRecord?.release() } catch (_: Throwable) {}
        audioRecord = null

        try { audioCodec?.stop() } catch (_: Throwable) {}
        try { audioCodec?.release() } catch (_: Throwable) {}
        audioCodec = null

        synchronized(muxerLock) {
            if (muxerStarted) {
                try { muxer?.stop() } catch (_: Throwable) {}
            }
            try { muxer?.release() } catch (_: Throwable) {}
            muxer = null
            muxerStarted = false
        }
    }

    companion object {
        private const val TAG = "LiveVideoRecorder"
    }
}
