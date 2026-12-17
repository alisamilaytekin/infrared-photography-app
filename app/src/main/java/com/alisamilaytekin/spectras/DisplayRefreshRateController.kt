package com.alisamilaytekin.spectras

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Display
import android.view.WindowManager
import androidx.core.content.edit
import androidx.core.content.getSystemService
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.Immutable

/**
 * Pure-JVM representation of an Android [Display.Mode] candidate so display refresh selection
 * can be verified deterministically in JVM unit tests.
 */
@Immutable
internal data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float
)

@Immutable
data class DisplayRefreshCapabilities(
    val activeRefreshRateHz: Float = 60f,
    val maxRefreshRateHz: Float = 60f,
    val supportedRatesHz: List<Int> = listOf(60)
) {
    val supportsHighRefreshRate: Boolean
        get() = maxRefreshRateHz >= 61f
}

/**
 * Selects the optimal [DisplayModeCandidate] matching the panel's current physical resolution:
 * - When [highRefreshEnabled] is true: picks the highest available refresh rate (>= 59 Hz,
 *   e.g. 144 Hz / 120 Hz / 90 Hz / 60 Hz) so Compose UI & animations run at full panel cadence.
 * - When [highRefreshEnabled] is false: prefers standard 60 Hz (`59f..61f`), falling back to the
 *   lowest available rate >= 59 Hz or closest to 60 Hz.
 */
internal fun selectPreferredDisplayMode(
    modes: List<DisplayModeCandidate>,
    currentWidth: Int,
    currentHeight: Int,
    highRefreshEnabled: Boolean
): DisplayModeCandidate? {
    if (modes.isEmpty()) return null
    val resolutionMatched = if (currentWidth > 0 && currentHeight > 0) {
        modes.filter { it.physicalWidth == currentWidth && it.physicalHeight == currentHeight }
            .ifEmpty { modes }
    } else {
        modes
    }
    return if (highRefreshEnabled) {
        resolutionMatched
            .filter { it.refreshRate >= 59f }
            .maxByOrNull { it.refreshRate }
            ?: resolutionMatched.maxByOrNull { it.refreshRate }
    } else {
        resolutionMatched
            .filter { it.refreshRate in 59f..61f }
            .minByOrNull { abs(it.refreshRate - 60f) }
            ?: resolutionMatched
                .filter { it.refreshRate >= 59f }
                .minByOrNull { it.refreshRate }
            ?: resolutionMatched.minByOrNull { abs(it.refreshRate - 60f) }
    }
}

/**
 * Coordinates 60 Hz / 90 Hz / 120 Hz / 144 Hz+ display refresh rate negotiation on Android
 * Activities so camera previews & UI animations stay locked to the screen's fastest smooth tier.
 */
internal object DisplayRefreshRateController {
    private const val PREFS_NAME = "CameraPresetsPrefs"
    const val PREF_KEY_HIGH_REFRESH = "high_refresh_rate_enabled"

    fun isHighRefreshRateEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(PREF_KEY_HIGH_REFRESH, true)
    }

    fun setHighRefreshRateEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putBoolean(PREF_KEY_HIGH_REFRESH, enabled) }
    }

    fun inspectDisplayCapabilities(activity: Activity): DisplayRefreshCapabilities {
        return try {
            val display = resolveDisplay(activity) ?: return DisplayRefreshCapabilities()
            val curMode = display.mode
            val supported = display.supportedModes ?: emptyArray()
            buildCapabilities(curMode, supported)
        } catch (_: Throwable) {
            DisplayRefreshCapabilities()
        }
    }

    fun applyToActivity(
        activity: Activity,
        highRefreshEnabled: Boolean = isHighRefreshRateEnabled(activity)
    ): DisplayRefreshCapabilities {
        return try {
            val display = resolveDisplay(activity) ?: return DisplayRefreshCapabilities()
            val curMode = display.mode
            val supported = display.supportedModes ?: emptyArray()
            val candidates = supported.map { m ->
                DisplayModeCandidate(
                    modeId = m.modeId,
                    physicalWidth = m.physicalWidth,
                    physicalHeight = m.physicalHeight,
                    refreshRate = m.refreshRate
                )
            }
            val chosen = selectPreferredDisplayMode(
                modes = candidates,
                currentWidth = curMode.physicalWidth,
                currentHeight = curMode.physicalHeight,
                highRefreshEnabled = highRefreshEnabled
            )
            if (chosen != null) {
                val window = activity.window
                val params = window.attributes
                @Suppress("DEPRECATION")
                val prevPreferredRate = params.preferredRefreshRate
                val rateChanged = abs(prevPreferredRate - chosen.refreshRate) > 0.5f
                if (params.preferredDisplayModeId != chosen.modeId || rateChanged) {
                    params.preferredDisplayModeId = chosen.modeId
                    @Suppress("DEPRECATION")
                    params.preferredRefreshRate = chosen.refreshRate
                    window.attributes = params
                }
            }
            buildCapabilities(curMode, supported, chosen)
        } catch (_: Throwable) {
            DisplayRefreshCapabilities()
        }
    }

    private fun resolveDisplay(activity: Activity): Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.getSystemService<WindowManager>()?.defaultDisplay
        }
    }

    private fun buildCapabilities(
        curMode: Display.Mode,
        supported: Array<Display.Mode>,
        chosen: DisplayModeCandidate? = null
    ): DisplayRefreshCapabilities {
        val matching = supported.filter {
            it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight
        }.ifEmpty { supported.toList() }
        val rates = matching
            .map { it.refreshRate.roundToInt() }
            .filter { it >= 59 }
            .distinct()
            .sorted()
            .ifEmpty { listOf(curMode.refreshRate.roundToInt().coerceAtLeast(60)) }
        val maxRate = matching.maxOfOrNull { it.refreshRate } ?: curMode.refreshRate.coerceAtLeast(60f)
        val activeRate = chosen?.refreshRate ?: curMode.refreshRate.coerceAtLeast(60f)
        return DisplayRefreshCapabilities(
            activeRefreshRateHz = activeRate,
            maxRefreshRateHz = maxRate,
            supportedRatesHz = rates
        )
    }
}
