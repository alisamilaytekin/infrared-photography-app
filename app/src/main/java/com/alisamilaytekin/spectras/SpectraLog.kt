package com.alisamilaytekin.spectras

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Pure-JVM bounded ring buffer holding up to [capacity] diagnostic log entries.
 */
internal class DiagnosticsRingBuffer(private val capacity: Int = 200) {
    private val entries = ArrayDeque<String>(capacity.coerceAtLeast(1))

    @Synchronized
    fun append(
        level: String,
        tag: String,
        message: String,
        throwableSummary: String? = null,
        timestampUtc: String? = null
    ) {
        val ts = timestampUtc ?: formatUtcNow()
        val detail = if (throwableSummary.isNullOrBlank()) "" else " | $throwableSummary"
        appendRawLine("$ts [$level/$tag] $message$detail")
    }

    @Synchronized
    fun appendRawLine(line: String) {
        val cap = capacity.coerceAtLeast(1)
        while (entries.size >= cap) {
            entries.removeFirst()
        }
        entries.addLast(line)
    }

    @Synchronized
    fun snapshot(): List<String> = entries.toList()

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun renderText(): String = entries.joinToString("\n")

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        internal fun formatUtcNow(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS'Z'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date())
        }
    }
}

/**
 * Centralized diagnostics logger with bounded disk ring buffer and uncaught crash capture.
 */
internal object SpectraLog {
    private const val LOG_FILE_NAME = "diagnostics.log"
    private const val SHARE_FILE_NAME = "spectras-diagnostics-share.txt"
    private val ringBuffer = DiagnosticsRingBuffer(capacity = 200)
    private val throttleTimestamps = ConcurrentHashMap<String, Long>()
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SpectraLogIO").apply { isDaemon = true }
    }
    private val fileLock = Any()

    @Volatile
    private var initialized = false

    @Volatile
    private var crashHandlerInstalled = false

    @Volatile
    private var isDebugBuild = false

    @Volatile
    private var diagnosticsFile: File? = null

    @Volatile
    private var appVersionSummary: String = "unknown"

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        isDebugBuild = (appCtx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        appVersionSummary = resolveVersionSummary(appCtx)

        if (!initialized) {
            synchronized(fileLock) {
                if (!initialized) {
                    val file = File(appCtx.filesDir, LOG_FILE_NAME)
                    diagnosticsFile = file
                    initialized = true
                    ioExecutor.execute {
                        synchronized(fileLock) {
                            loadExistingTailLocked(file)
                        }
                    }
                }
            }
        }

        if (!crashHandlerInstalled) {
            synchronized(fileLock) {
                if (!crashHandlerInstalled) {
                    val previous = Thread.getDefaultUncaughtExceptionHandler()
                    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                        recordUncaughtCrash(thread, throwable)
                        previous?.uncaughtException(thread, throwable)
                    }
                    crashHandlerInstalled = true
                }
            }
        }
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        if (isDebugBuild) {
            if (throwable != null) Log.w(tag, message, throwable) else Log.w(tag, message)
        }
        val summary = throwable?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
        ringBuffer.append("W", tag, message, summary)
        flushAsync()
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) Log.e(tag, message, throwable) else Log.e(tag, message)
        val stackSnippet = throwable?.let { t ->
            stackTraceString(t).lineSequence().take(6).joinToString(" <- ")
        }
        ringBuffer.append("E", tag, message, stackSnippet)
        flushAsync()
    }

    fun wThrottled(
        key: String,
        intervalMs: Long = 5_000L,
        tag: String,
        message: String,
        throwable: Throwable? = null
    ) {
        val now = System.currentTimeMillis()
        val prev = throttleTimestamps[key] ?: 0L
        if (now - prev >= intervalMs) {
            throttleTimestamps[key] = now
            w(tag, message, throwable)
        }
    }

    fun createShareableDiagnosticsFile(context: Context, extraCameraInfo: String? = null): File {
        val appCtx = context.applicationContext ?: context
        if (!initialized) init(appCtx)
        val outFile = File(appCtx.filesDir, SHARE_FILE_NAME)
        val header = buildString {
            appendLine("=== SpectraS Diagnostics Report ===")
            appendLine("Generated (UTC): ${DiagnosticsRingBuffer.formatUtcNow()}")
            appendLine("App Version: $appVersionSummary")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            if (!extraCameraInfo.isNullOrBlank()) {
                appendLine("Camera HAL: $extraCameraInfo")
            }
            appendLine("--- Log Ring Buffer (${ringBuffer.size()} entries) ---")
        }
        val body = ringBuffer.renderText().ifBlank { "(no warning or crash events recorded)" }
        outFile.writeText(header + body + "\n", Charsets.UTF_8)
        return outFile
    }

    private fun recordUncaughtCrash(thread: Thread, throwable: Throwable) {
        try {
            val crashText = buildString {
                appendLine("=== UNCAUGHT EXCEPTION @ ${DiagnosticsRingBuffer.formatUtcNow()} ===")
                appendLine("App Version: $appVersionSummary")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("Thread: ${thread.name}")
                append(stackTraceString(throwable))
            }
            for (line in crashText.lineSequence()) {
                if (line.isNotBlank()) ringBuffer.appendRawLine(line)
            }
            synchronized(fileLock) {
                diagnosticsFile?.writeText(ringBuffer.renderText() + "\n", Charsets.UTF_8)
            }
        } catch (_: Throwable) {
        }
    }

    private fun flushAsync() {
        val target = diagnosticsFile ?: return
        ioExecutor.execute {
            try {
                synchronized(fileLock) {
                    target.writeText(ringBuffer.renderText() + "\n", Charsets.UTF_8)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun loadExistingTailLocked(file: File) {
        try {
            if (!file.exists()) return
            file.readLines(Charsets.UTF_8).takeLast(200).forEach { line ->
                if (line.isNotBlank()) ringBuffer.appendRawLine(line)
            }
        } catch (_: Throwable) {
        }
    }

    private fun stackTraceString(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }

    private fun resolveVersionSummary(context: Context): String {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = PackageInfoCompat.getLongVersionCode(pkgInfo)
            "${pkgInfo.versionName ?: "?"} ($code)"
        } catch (_: Throwable) {
            "unknown"
        }
    }
}
