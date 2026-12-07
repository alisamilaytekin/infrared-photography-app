package com.alisamilaytekin.spectras

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compact, serializable snapshot of an active Photo Studio session for process-death survival.
 * Deliberately contains no Bitmaps; media is reloaded from URI / durable cache file on restore.
 */
internal data class StudioSession(
    val isActive: Boolean = false,
    val sourceUri: String? = null,
    val cachedPhotoPath: String? = null,
    val isDemoSample: Boolean = false,
    val isVideoMedia: Boolean = false,
    val editConfig: PhotoEditConfig = PhotoEditConfig(),
    val activePresetName: String? = null,
    val activeLutId: String? = null,
    val lutIntensity: Float = 1f,
    val cropConfig: StudioCropConfig = StudioCropConfig(),
    val videoTrimStartMs: Long = 0L,
    val videoTrimEndMs: Long = 0L,
    val videoMuted: Boolean = false,
    val hasUnsavedChanges: Boolean = false
)

internal fun cropConfigToJson(crop: StudioCropConfig): JSONObject = JSONObject().apply {
    if ((crop.rotationQuarterTurns % 4) != 0) put("rot", crop.rotationQuarterTurns % 4)
    if (crop.flipHorizontal) put("flip", true)
    if (abs(crop.straightenDegrees) > 0.05f) put("str", ((crop.straightenDegrees * 100f).roundToInt()) / 100.0)
    if (crop.aspectPreset != CropAspectPreset.ORIGINAL) put("ar", crop.aspectPreset.name)
    if (crop.cropLeft > 0.002f) put("l", ((crop.cropLeft * 10000f).roundToInt()) / 10000.0)
    if (crop.cropTop > 0.002f) put("t", ((crop.cropTop * 10000f).roundToInt()) / 10000.0)
    if (crop.cropRight < 0.998f) put("r", ((crop.cropRight * 10000f).roundToInt()) / 10000.0)
    if (crop.cropBottom < 0.998f) put("b", ((crop.cropBottom * 10000f).roundToInt()) / 10000.0)
}

internal fun jsonToCropConfig(obj: JSONObject?): StudioCropConfig {
    if (obj == null) return StudioCropConfig()
    val aspect = try {
        val rawName = obj.optString("ar", "")
        if (rawName.isNotBlank()) CropAspectPreset.valueOf(rawName) else CropAspectPreset.ORIGINAL
    } catch (_: Throwable) {
        CropAspectPreset.ORIGINAL
    }
    return StudioCropConfig(
        rotationQuarterTurns = obj.optInt("rot", 0),
        flipHorizontal = obj.optBoolean("flip", false),
        straightenDegrees = obj.optDouble("str", 0.0).toFloat().coerceIn(-45f, 45f),
        aspectPreset = aspect,
        cropLeft = obj.optDouble("l", 0.0).toFloat().coerceIn(0f, 0.9f),
        cropTop = obj.optDouble("t", 0.0).toFloat().coerceIn(0f, 0.9f),
        cropRight = obj.optDouble("r", 1.0).toFloat().coerceIn(0.1f, 1f),
        cropBottom = obj.optDouble("b", 1.0).toFloat().coerceIn(0.1f, 1f)
    )
}

internal fun photoEditConfigToJson(cfg: PhotoEditConfig): JSONObject = JSONObject().apply {
    if (abs(cfg.kelvin - 5500f) >= 0.5f) put("k", cfg.kelvin.roundToInt())
    if (abs(cfg.tint) >= 0.4f) put("t", ((cfg.tint * 10f).roundToInt()) / 10.0)
    if (abs(cfg.exposureEv) >= 0.005f) put("ev", ((cfg.exposureEv * 100f).roundToInt()) / 100.0)
    if (abs(cfg.saturation - DEFAULT_SATURATION) >= 0.005f) put("s", ((cfg.saturation * 100f).roundToInt()) / 100.0)
    if (abs(cfg.contrast - DEFAULT_CONTRAST) >= 0.005f) put("c", ((cfg.contrast * 100f).roundToInt()) / 100.0)
    if (cfg.channelSwap) put("sw", true)
    if (cfg.colorBands.hasBandModification) put("b", colorBandsToJsonArray(cfg.colorBands))
    if (cfg.colorBands.colorZones.isModified) put("cz", colorZonesToJson(cfg.colorBands.colorZones))
    if (cfg.targetedColor.hasEffect || cfg.targetedColor.isActive) put("tc", targetedColorToJson(cfg.targetedColor))
    if (cfg.lookGrade.isActive || cfg.lookGrade.dateStampEnabled) put("lg", lookGradeToJson(cfg.lookGrade))
}

internal fun jsonToPhotoEditConfig(obj: JSONObject?): PhotoEditConfig {
    if (obj == null) return PhotoEditConfig()
    val cz = jsonToColorZones(obj.optJSONObject("cz"))
    val bands = jsonArrayToColorBands(obj.optJSONArray("b"), cz)
    return PhotoEditConfig(
        kelvin = obj.optDouble("k", 5500.0).toFloat().coerceIn(1500f, 10000f),
        tint = obj.optDouble("t", 0.0).toFloat().coerceIn(-100f, 100f),
        exposureEv = obj.optDouble("ev", 0.0).toFloat().coerceIn(-2f, 2f),
        saturation = obj.optDouble("s", DEFAULT_SATURATION.toDouble()).toFloat().coerceIn(0f, 2.2f),
        contrast = obj.optDouble("c", DEFAULT_CONTRAST.toDouble()).toFloat().coerceIn(0.5f, 2.0f),
        channelSwap = obj.optBoolean("sw", false),
        colorBands = bands,
        targetedColor = jsonToTargetedColor(obj.optJSONObject("tc")),
        lookGrade = jsonToLookGrade(obj.optJSONObject("lg"))
    )
}

internal fun studioSessionToJson(session: StudioSession): String {
    val obj = JSONObject().apply {
        put("active", session.isActive)
        if (!session.sourceUri.isNullOrBlank()) put("uri", session.sourceUri)
        if (!session.cachedPhotoPath.isNullOrBlank()) put("cache", session.cachedPhotoPath)
        if (session.isDemoSample) put("demo", true)
        if (session.isVideoMedia) put("vid", true)
        if (session.editConfig.hasAnyEdit || session.editConfig.targetedColor.isActive) {
            put("cfg", photoEditConfigToJson(session.editConfig))
        }
        if (!session.activePresetName.isNullOrBlank()) put("preset", session.activePresetName)
        if (!session.activeLutId.isNullOrBlank()) put("lutId", session.activeLutId)
        if (abs(session.lutIntensity - 1f) > 0.004f) put("lutInt", ((session.lutIntensity * 100f).roundToInt()) / 100.0)
        if (session.cropConfig.isModified || session.cropConfig.aspectPreset != CropAspectPreset.ORIGINAL) {
            put("crop", cropConfigToJson(session.cropConfig))
        }
        if (session.videoTrimStartMs != 0L) put("vStart", session.videoTrimStartMs)
        if (session.videoTrimEndMs != 0L) put("vEnd", session.videoTrimEndMs)
        if (session.videoMuted) put("vMute", true)
        if (session.hasUnsavedChanges) put("dirty", true)
    }
    return obj.toString()
}

internal fun jsonToStudioSession(raw: String?): StudioSession? {
    if (raw.isNullOrBlank()) return null
    return try {
        val obj = JSONObject(raw)
        StudioSession(
            isActive = obj.optBoolean("active", false),
            sourceUri = obj.optString("uri").takeIf { it.isNotBlank() },
            cachedPhotoPath = obj.optString("cache").takeIf { it.isNotBlank() },
            isDemoSample = obj.optBoolean("demo", false),
            isVideoMedia = obj.optBoolean("vid", false),
            editConfig = jsonToPhotoEditConfig(obj.optJSONObject("cfg")),
            activePresetName = obj.optString("preset").takeIf { it.isNotBlank() },
            activeLutId = obj.optString("lutId").takeIf { it.isNotBlank() },
            lutIntensity = obj.optDouble("lutInt", 1.0).toFloat().coerceIn(0f, 1f),
            cropConfig = jsonToCropConfig(obj.optJSONObject("crop")),
            videoTrimStartMs = obj.optLong("vStart", 0L).coerceAtLeast(0L),
            videoTrimEndMs = obj.optLong("vEnd", 0L).coerceAtLeast(0L),
            videoMuted = obj.optBoolean("vMute", false),
            hasUnsavedChanges = obj.optBoolean("dirty", false)
        )
    } catch (_: Throwable) {
        null
    }
}

internal fun undoHistoryToJson(entries: List<StudioHistorySnapshot>, cursor: Int): String {
    val arr = JSONArray()
    entries.forEach { snap ->
        arr.put(JSONObject().apply {
            put("cfg", photoEditConfigToJson(snap.editConfig))
            if (!snap.activePresetName.isNullOrBlank()) put("preset", snap.activePresetName)
            if (!snap.activeLutId.isNullOrBlank()) put("lutId", snap.activeLutId)
            if (abs(snap.lutIntensity - 1f) > 0.004f) put("lutInt", ((snap.lutIntensity * 100f).roundToInt()) / 100.0)
            if (snap.cropConfig.isModified || snap.cropConfig.aspectPreset != CropAspectPreset.ORIGINAL) {
                put("crop", cropConfigToJson(snap.cropConfig))
            }
        })
    }
    return JSONObject().apply {
        put("cursor", cursor)
        put("entries", arr)
    }.toString()
}

internal fun jsonToUndoHistory(raw: String?): Pair<List<StudioHistorySnapshot>, Int>? {
    if (raw.isNullOrBlank()) return null
    return try {
        val obj = JSONObject(raw)
        val cursor = obj.optInt("cursor", -1)
        val arr = obj.optJSONArray("entries") ?: return null
        val list = ArrayList<StudioHistorySnapshot>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            list.add(
                StudioHistorySnapshot(
                    editConfig = jsonToPhotoEditConfig(item.optJSONObject("cfg")),
                    activePresetName = item.optString("preset").takeIf { it.isNotBlank() },
                    activeLutId = item.optString("lutId").takeIf { it.isNotBlank() },
                    lutIntensity = item.optDouble("lutInt", 1.0).toFloat().coerceIn(0f, 1f),
                    cropConfig = jsonToCropConfig(item.optJSONObject("crop"))
                )
            )
        }
        if (list.isEmpty()) null else list to cursor.coerceIn(0, list.lastIndex)
    } catch (_: Throwable) {
        null
    }
}

internal class StudioSessionViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    var session by mutableStateOf(
        jsonToStudioSession(savedStateHandle.get<String>(KEY_SESSION_JSON)) ?: StudioSession()
    )
        private set

    fun updateSession(newSession: StudioSession) {
        session = newSession
        savedStateHandle[KEY_SESSION_JSON] = studioSessionToJson(newSession)
    }

    fun clearSession(filesDir: File? = null) {
        updateSession(StudioSession())
        if (filesDir != null) {
            ioExecutor.execute {
                try {
                    val f = File(filesDir, UNDO_HISTORY_FILE)
                    if (f.exists()) f.delete()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun persistUndoStack(filesDir: File, stack: StudioUndoStack) {
        val (entries, cursor) = stack.snapshotState()
        if (entries.isEmpty()) return
        val jsonStr = undoHistoryToJson(entries, cursor)
        ioExecutor.execute {
            try {
                File(filesDir, UNDO_HISTORY_FILE).writeText(jsonStr, Charsets.UTF_8)
            } catch (t: Throwable) {
                SpectraLog.w("StudioSessionVM", "Failed to save studio undo history", t)
            }
        }
    }

    fun restoreUndoStack(filesDir: File, stack: StudioUndoStack): Boolean {
        val file = File(filesDir, UNDO_HISTORY_FILE)
        if (!file.exists()) return false
        return try {
            val parsed = jsonToUndoHistory(file.readText(Charsets.UTF_8)) ?: return false
            stack.restoreState(parsed.first, parsed.second)
            true
        } catch (t: Throwable) {
            SpectraLog.w("StudioSessionVM", "Failed to restore studio undo history", t)
            false
        }
    }

    fun persistMediaUriForProcessDeath(context: Context, uri: Uri, isVideo: Boolean): String? {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Throwable) {
        }
        if (isVideo) return null
        val cacheTarget = File(context.cacheDir, SESSION_PHOTO_CACHE)
        if (uri.scheme == "file" && uri.path == cacheTarget.absolutePath && cacheTarget.exists()) {
            return cacheTarget.absolutePath
        }
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                cacheTarget.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            if (cacheTarget.exists() && cacheTarget.length() > 0L) cacheTarget.absolutePath else null
        } catch (t: Throwable) {
            SpectraLog.w("StudioSessionVM", "Could not cache studio photo for process death", t)
            null
        }
    }

    companion object {
        private const val KEY_SESSION_JSON = "studio_session_json"
        private const val UNDO_HISTORY_FILE = "studio_undo_history.json"
        private const val SESSION_PHOTO_CACHE = "studio_session_source.jpg"
        private val ioExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "StudioSessionIO").apply { isDaemon = true }
        }
    }
}
