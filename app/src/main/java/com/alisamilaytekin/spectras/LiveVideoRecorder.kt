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
import kotlin.math.roundToInt

internal enum class VideoQualityOption(
    val prefKey: String,
    val shortLabel: String,
    val targetShortEdge: Int
) {
    FHD_1080P("1080p", "1080p", 1080),
    UHD_4K("4k", "4K", 2160);

    companion object {
        fun fromKey(key: String?): VideoQualityOption =
            entries.firstOrNull { it.prefKey == key } ?: FHD_1080P
    }
}

internal enum class VideoCodecOption(
    val prefKey: String,
    val shortLabel: String,
    val mimeType: String
) {
    H264("h264", "H.264", MediaFormat.MIMETYPE_VIDEO_AVC),
    HEVC("hevc", "HEVC", MediaFormat.MIMETYPE_VIDEO_HEVC);

    companion object {
        fun fromKey(key: String?): VideoCodecOption =
            entries.firstOrNull { it.prefKey == key } ?: H264
    }
}

internal enum class VideoFpsOption(
    val prefKey: String,
    val fps: Int,
    val label: String
) {
    FPS_24("24", 24, "24p"),
    FPS_30("30", 30, "30p"),
    FPS_60("60", 60, "60p");

    companion object {
        fun fromKey(key: String?): VideoFpsOption =
            entries.firstOrNull { it.prefKey == key } ?: FPS_30
    }
}

internal data class VideoEncodeSpec(
    val encoderWidth: Int,
    val encoderHeight: Int,
    val rotate90CcwForLandscape: Boolean,
    val mimeType: String,
    val bitrateBps: Int
)

private fun getEncoderVideoCapabilities(mimeType: String): List<MediaCodecInfo.VideoCapabilities> {
    return try {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { info ->
                info.isEncoder &&
                    info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
            }
            .sortedByDescending { info ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (info.isHardwareAccelerated) 1 else 0
                } else {
                    val lower = info.name.lowercase(Locale.US)
                    if (lower.startsWith("omx.google.") || lower.startsWith("c2.android.")) 0 else 1
                }
            }
            .mapNotNull { info ->
                try {
                    info.getCapabilitiesForType(mimeType).videoCapabilities
                } catch (_: Throwable) {
                    null
                }
            }
    } catch (_: Throwable) {
        emptyList()
    }
}

internal fun isHevcEncoderSupported(): Boolean {
    return getEncoderVideoCapabilities(MediaFormat.MIMETYPE_VIDEO_HEVC).isNotEmpty()
}

internal fun is4kVideoEncoderSupported(codec: VideoCodecOption = VideoCodecOption.H264): Boolean {
    val caps = getEncoderVideoCapabilities(codec.mimeType)
        .ifEmpty { getEncoderVideoCapabilities(MediaFormat.MIMETYPE_VIDEO_AVC) }
    return caps.any { cap ->
        cap.isSizeSupported(3840, 2160) || cap.isSizeSupported(2160, 3840)
    }
}

internal fun computeHighQualityBitrate(width: Int, height: Int, mimeType: String): Int {
    val pixels = width.toLong() * height.toLong()
    val isHevc = mimeType.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)
    return when {
        pixels >= 7_000_000L -> if (isHevc) 34_000_000 else 48_000_000   // 4K UHD (3840x2160)
        pixels >= 3_200_000L -> if (isHevc) 20_000_000 else 28_000_000   // 2K QHD
        pixels >= 1_800_000L -> if (isHevc) 13_000_000 else 18_000_000   // 1080p Full HD
        pixels >= 850_000L -> if (isHevc) 7_500_000 else 11_000_000      // 720p HD
        else -> if (isHevc) 4_500_000 else 6_500_000
    }
}

/**
 * Selects the highest crisp video encoder resolution (up to 4K UHD / 1080p FHD) that matches the
 * requested aspect ratio and is supported by the device's hardware H.264 / HEVC encoder.
 *
 * Crucial Android fix: Many Snapdragon/Exynos/MediaTek encoders reject portrait sizes like
 * 1080x1920 or 2160x3840 in isSizeSupported(), while supporting 1920x1080 or 3840x2160!
 * When portrait isn't directly supported, we encode in landscape (rotate90CcwForLandscape = true)
 * with +90° MP4 orientationHint so the video plays 100% upright at FULL 1080p/4K resolution!
 */
internal fun chooseBestVideoEncodeSpec(
    desiredWidth: Int,
    desiredHeight: Int,
    maxShortEdge: Int = 1080,
    preferredCodec: VideoCodecOption = VideoCodecOption.H264
): VideoEncodeSpec {
    fun align16(v: Int): Int = ((v + 8) / 16).coerceAtLeast(16) * 16
    val aspect = desiredWidth.toFloat() / desiredHeight.coerceAtLeast(1).toFloat()
    val portrait = desiredHeight >= desiredWidth
    val maxLongEdge = if (maxShortEdge >= 2000) 3840 else 1920

    val preferredCaps = getEncoderVideoCapabilities(preferredCodec.mimeType)
    val resolvedMime = if (preferredCaps.isNotEmpty()) preferredCodec.mimeType else MediaFormat.MIMETYPE_VIDEO_AVC
    val caps = preferredCaps.ifEmpty { getEncoderVideoCapabilities(MediaFormat.MIMETYPE_VIDEO_AVC) }

    val candidateShortEdges = listOf(2160, 1440, 1080, 720, 540, 480)
        .filter { it <= maxShortEdge.coerceAtLeast(720) }

    val candidates = candidateShortEdges.map { shortEdge ->
        val rawW = if (portrait) shortEdge else (shortEdge * aspect).roundToInt()
        val rawH = if (portrait) (shortEdge / aspect.coerceAtLeast(0.25f)).roundToInt() else shortEdge
        val w = align16(rawW.coerceIn(320, maxLongEdge))
        val h = align16(rawH.coerceIn(320, maxLongEdge))
        w to h
    }.distinct()

    if (caps.isNotEmpty()) {
        for ((w, h) in candidates) {
            if (caps.any { cap -> cap.isSizeSupported(w, h) }) {
                return VideoEncodeSpec(
                    encoderWidth = w,
                    encoderHeight = h,
                    rotate90CcwForLandscape = false,
                    mimeType = resolvedMime,
                    bitrateBps = computeHighQualityBitrate(w, h, resolvedMime)
                )
            }
            // Portrait not listed? Check landscape dimensions (h x w) so we NEVER downgrade from 4K/1080p!
            if (portrait && h > w && caps.any { cap -> cap.isSizeSupported(h, w) }) {
                return VideoEncodeSpec(
                    encoderWidth = h,
                    encoderHeight = w,
                    rotate90CcwForLandscape = true,
                    mimeType = resolvedMime,
                    bitrateBps = computeHighQualityBitrate(h, w, resolvedMime)
                )
            }
        }
    }

    // Safe fallback: 1080p landscape-swapped if portrait, else 1920x1080
    val fb = candidates.firstOrNull { minOf(it.first, it.second) <= 1080 } ?: (1080 to 1920)
    return if (portrait && fb.second > fb.first) {
        VideoEncodeSpec(
            encoderWidth = fb.second,
            encoderHeight = fb.first,
            rotate90CcwForLandscape = true,
            mimeType = resolvedMime,
            bitrateBps = computeHighQualityBitrate(fb.second, fb.first, resolvedMime)
        )
    } else {
        VideoEncodeSpec(
            encoderWidth = fb.first,
            encoderHeight = fb.second,
            rotate90CcwForLandscape = false,
            mimeType = resolvedMime,
            bitrateBps = computeHighQualityBitrate(fb.first, fb.second, resolvedMime)
        )
    }
}

/**
 * Configures a high-quality Surface MediaCodec encoder (H.264 High Profile / HEVC Main Profile + VBR),
 * with automatic safe fallback to default profile and H.264 if any vendor codec rejects explicit profile tags.
 */
internal fun createConfiguredVideoEncoder(
    spec: VideoEncodeSpec,
    fps: Int = 30
): Pair<MediaCodec, VideoEncodeSpec> {
    fun buildFormat(mime: String, bitrate: Int, withHighProfile: Boolean): MediaFormat {
        return MediaFormat.createVideoFormat(mime, spec.encoderWidth, spec.encoderHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            if (withHighProfile) {
                if (mime.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)) {
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                    val level = if (spec.encoderWidth.toLong() * spec.encoderHeight.toLong() >= 7_000_000L) {
                        MediaCodecInfo.CodecProfileLevel.AVCLevel51
                    } else {
                        MediaCodecInfo.CodecProfileLevel.AVCLevel41
                    }
                    setInteger(MediaFormat.KEY_LEVEL, level)
                } else if (mime.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)) {
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain)
                }
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            }
        }
    }

    val attempts = buildList {
        add(spec.mimeType to true)
        add(spec.mimeType to false)
        if (!spec.mimeType.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)) {
            add(MediaFormat.MIMETYPE_VIDEO_AVC to true)
            add(MediaFormat.MIMETYPE_VIDEO_AVC to false)
        }
    }

    var lastError: Throwable? = null
    for ((mime, highProfile) in attempts) {
        var codec: MediaCodec? = null
        try {
            val baseBr = computeHighQualityBitrate(spec.encoderWidth, spec.encoderHeight, mime)
            val fpsMult = when {
                fps >= 55 -> 1.35f
                fps <= 25 -> 0.90f
                else -> 1.0f
            }
            val br = (baseBr * fpsMult).roundToInt()
            codec = MediaCodec.createEncoderByType(mime)
            codec.configure(buildFormat(mime, br, highProfile), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            return codec to spec.copy(mimeType = mime, bitrateBps = br)
        } catch (t: Throwable) {
            lastError = t
            try { codec?.release() } catch (_: Throwable) {}
        }
    }
    throw IllegalStateException("Unable to configure video encoder for ${spec.encoderWidth}x${spec.encoderHeight}", lastError)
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
                SpectraLog.e("VideoGallery", "Failed writing MediaStore video", t)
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
        SpectraLog.e("VideoGallery", "saveVideoFileToGallery failed", t)
        null
    }
}

/**
 * Hardware-accelerated Live Filtered Video Recorder (1080p FHD / 4K UHD, H.264 High / HEVC H.265 + AAC Audio).
 * Works directly with [PreTiramisuGlPreviewRenderer]'s secondary EGLSurface so every live shader
 * effect (Color Swap 2D pad, Color Pop, 26 Film/IR looks, 12-band mixer, R↔B swap) is baked into
 * the MP4 at 24/30/60fps in real time without restarting the camera.
 */
internal class LiveVideoRecorder(
    private val context: Context,
    private val glRenderer: PreTiramisuGlPreviewRenderer
) {
    private val muxerLock = Any()
    private val audioCodecLock = Any()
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
        recordAudio: Boolean,
        quality: VideoQualityOption = VideoQualityOption.FHD_1080P,
        preferredCodec: VideoCodecOption = VideoCodecOption.H264,
        targetFps: Int = 30
    ): Boolean {
        if (!isRecordingFlag.compareAndSet(false, true)) return false
        stopRequested.set(false)
        videoTrackIndex = -1
        audioTrackIndex = -1
        muxerStarted = false
        videoFrameCount = 0
        lastVideoPtsUs = -1L
        lastAudioPtsUs = -1L

        val spec = chooseBestVideoEncodeSpec(
            desiredWidth = desiredWidth,
            desiredHeight = desiredHeight,
            maxShortEdge = quality.targetShortEdge,
            preferredCodec = preferredCodec
        )
        val outFile = File(context.cacheDir, "spectras_live_${System.currentTimeMillis()}.mp4")
        tempFile = outFile

        try {
            val (vCodec, activeSpec) = createConfiguredVideoEncoder(spec, fps = targetFps.coerceIn(24, 60))
            val inputSurface = vCodec.createInputSurface()
            vCodec.start()
            videoCodec = vCodec
            videoInputSurface = inputSurface
            Log.d(
                TAG,
                "Recording ${activeSpec.encoderWidth}x${activeSpec.encoderHeight} " +
                    "(${activeSpec.mimeType}, ${activeSpec.bitrateBps / 1_000_000}Mbps, rot90=${activeSpec.rotate90CcwForLandscape})"
            )

            val m = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val baseRotation = if (activeSpec.rotate90CcwForLandscape) 90 else 0
            val combinedHint = ((baseRotation + orientationHintDegrees) % 360 + 360) % 360
            val normalizedHint = when (combinedHint) {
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
                width = activeSpec.encoderWidth,
                height = activeSpec.encoderHeight,
                rotate90Ccw = activeSpec.rotate90CcwForLandscape
            ) {
                drainVideoEncoder(endOfStream = false)
            }
            if (!attached) {
                SpectraLog.e(TAG, "Could not attach MediaCodec surface to GL renderer")
                abortAndCleanup()
                return false
            }

            if (expectAudioTrack) {
                startAudioThread()
            }
            return true
        } catch (t: Throwable) {
            SpectraLog.e(TAG, "Failed to start LiveVideoRecorder (${spec.encoderWidth}x${spec.encoderHeight})", t)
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

        // 2. Stop AudioRecord before joining audio thread so blocking read() exits immediately
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {}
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
        try { audioRecord?.stop() } catch (_: Throwable) {}
        try { audioThread?.join(500) } catch (_: InterruptedException) {}
        audioThread = null
        releaseCodecsAndMuxer()
        try { tempFile?.delete() } catch (_: Throwable) {}
        tempFile = null
        isRecordingFlag.set(false)
    }

    @SuppressLint("MissingPermission")
    private fun setupAudioPipeline(): Boolean {
        val sampleRates = listOf(48_000 to 192_000, 44_100 to 128_000)
        for ((sampleRate, bitRate) in sampleRates) {
            var rec: AudioRecord? = null
            var aCodec: MediaCodec? = null
            try {
                val channelConfig = AudioFormat.CHANNEL_IN_MONO
                val audioEncoding = AudioFormat.ENCODING_PCM_16BIT
                val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioEncoding)
                if (minBuf <= 0) continue
                val bufSize = (minBuf * 2).coerceAtLeast(4096)
                rec = AudioRecord(
                    MediaRecorder.AudioSource.CAMCORDER,
                    sampleRate,
                    channelConfig,
                    audioEncoding,
                    bufSize
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    continue
                }

                val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufSize)
                }
                aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                aCodec.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                aCodec.start()

                audioRecord = rec
                audioCodec = aCodec
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "Audio setup ($sampleRate Hz) failed", t)
                try { rec?.release() } catch (_: Throwable) {}
                try { aCodec?.release() } catch (_: Throwable) {}
            }
        }
        audioRecord = null
        audioCodec = null
        return false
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
                SpectraLog.e(TAG, "MediaMuxer start failed", t)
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
        synchronized(audioCodecLock) {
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
    }

    private fun releaseCodecsAndMuxer() {
        try { videoCodec?.stop() } catch (_: Throwable) {}
        try { videoCodec?.release() } catch (_: Throwable) {}
        videoCodec = null

        try { videoInputSurface?.release() } catch (_: Throwable) {}
        videoInputSurface = null

        try { audioRecord?.release() } catch (_: Throwable) {}
        audioRecord = null

        synchronized(audioCodecLock) {
            try { audioCodec?.stop() } catch (_: Throwable) {}
            try { audioCodec?.release() } catch (_: Throwable) {}
            audioCodec = null
        }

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
