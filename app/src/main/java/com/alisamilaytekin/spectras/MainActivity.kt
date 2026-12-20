@file:Suppress("SpellCheckingInspection")

package com.alisamilaytekin.spectras

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.hardware.camera2.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.get
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.runtime.Immutable

internal enum class AppLanguage(val code: String, val nativeName: String, val shortCode: String) {
    EN("en", "English", "EN"),
    TR("tr", "Türkçe", "TR"),
    ES("es", "Español", "ES"),
    PT("pt", "Português", "PT"),
    HI("hi", "हिन्दी", "HI"),
    ID("in", "Bahasa Indonesia", "ID"),
    AR("ar", "العربية", "AR"),
    FR("fr", "Français", "FR"),
    DE("de", "Deutsch", "DE"),
    RU("ru", "Русский", "RU"),
    JA("ja", "日本語", "JA"),
    KO("ko", "한국어", "KO"),
    ZH("zh-CN", "简体中文", "中文");

    fun toLocale(): Locale = Locale.forLanguageTag(if (code == "in") "id" else code)

    companion object {
        const val PREF_KEY = "app_language_code"
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull {
                it.code.equals(code, ignoreCase = true) || (code.equals("id", ignoreCase = true) && it == ID)
            } ?: EN
    }
}

internal fun getSavedAppLanguage(context: Context): AppLanguage {
    val prefs = context.getSharedPreferences("CameraPresetsPrefs", Context.MODE_PRIVATE)
    return AppLanguage.fromCode(prefs.getString(AppLanguage.PREF_KEY, AppLanguage.EN.code))
}

internal fun saveAppLanguageAndRecreate(context: Context, language: AppLanguage) {
    val prefs = context.getSharedPreferences("CameraPresetsPrefs", Context.MODE_PRIVATE)
    prefs.edit().putString(AppLanguage.PREF_KEY, language.code).commit()
    (context as? Activity)?.recreate()
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val lang = getSavedAppLanguage(newBase)
        val locale = lang.toLocale()
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    private var hasCameraPermission by mutableStateOf(false)
    private var incomingEditUri by mutableStateOf<Uri?>(null)
    private var incomingEditNonce by mutableIntStateOf(0)
    private var highRefreshRateEnabled by mutableStateOf(true)
    private var displayCapabilities by mutableStateOf(DisplayRefreshCapabilities())
    @Volatile private var volumeShutterAction: (() -> Unit)? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val camGranted = results[Manifest.permission.CAMERA]
                ?: (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            hasCameraPermission = camGranted
            if (!camGranted) {
                Toast.makeText(this, getString(R.string.status_camera_permission), Toast.LENGTH_LONG).show()
            }
        }

    private fun extractImageUriFromIntent(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
            }
            Intent.ACTION_EDIT, Intent.ACTION_VIEW -> intent.data
            else -> null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractImageUriFromIntent(intent)?.let { uri ->
            incomingEditUri = uri
            incomingEditNonce++
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val action = volumeShutterAction
            if (action != null && (event == null || event.repeatCount == 0)) {
                action.invoke()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun requestCameraPermissions() {
        val missingPermissions = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.CAMERA)
        }
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                missingPermissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (missingPermissions.isNotEmpty()) {
            permissionLauncher.launch(missingPermissions.toTypedArray())
        } else {
            hasCameraPermission = true
        }
    }

    private fun openAppSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        hasCameraPermission =
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        displayCapabilities = DisplayRefreshRateController.applyToActivity(this, highRefreshRateEnabled)
        InAppReviewHelper.maybePromptPendingReview(this)
    }

    private fun enforceLightSystemBarIcons() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enforceLightSystemBarIcons()
            displayCapabilities = DisplayRefreshRateController.applyToActivity(this, highRefreshRateEnabled)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SpectraLog.init(applicationContext)
        highRefreshRateEnabled = DisplayRefreshRateController.isHighRefreshRateEnabled(this)
        displayCapabilities = DisplayRefreshRateController.applyToActivity(this, highRefreshRateEnabled)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        enforceLightSystemBarIcons()
        extractImageUriFromIntent(intent)?.let { uri ->
            incomingEditUri = uri
            incomingEditNonce++
        }
        hasCameraPermission =
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermission || (Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
        ) {
            requestCameraPermissions()
        }
        val liquidScheme = darkColorScheme(
            primary = LiquidGlassTokens.AccentCrystal,
            onPrimary = LiquidGlassTokens.ObsidianVoid,
            primaryContainer = LiquidGlassTokens.GlassSelectedMid,
            onPrimaryContainer = LiquidGlassTokens.TextPrimary,
            secondary = LiquidGlassTokens.AccentCrystal,
            onSecondary = LiquidGlassTokens.ObsidianVoid,
            background = LiquidGlassTokens.ObsidianVoid,
            onBackground = LiquidGlassTokens.TextPrimary,
            surface = LiquidGlassTokens.GlassSurfaceMid,
            onSurface = LiquidGlassTokens.TextPrimary,
            surfaceVariant = LiquidGlassTokens.GlassSurfaceTop,
            onSurfaceVariant = LiquidGlassTokens.TextSecondary,
            error = LiquidGlassTokens.DestructiveRuby,
            onError = Color.White,
            outline = LiquidGlassTokens.HairlineSpecular,
            outlineVariant = LiquidGlassTokens.HairlineSubtle
        )
        setContent {
            MaterialTheme(colorScheme = liquidScheme) {
                CameraScreen(
                    hasCameraPermission = hasCameraPermission,
                    incomingEditUri = incomingEditUri,
                    incomingEditNonce = incomingEditNonce,
                    highRefreshRateEnabled = highRefreshRateEnabled,
                    displayCapabilities = displayCapabilities,
                    onToggleHighRefreshRate = { enabled ->
                        highRefreshRateEnabled = enabled
                        DisplayRefreshRateController.setHighRefreshRateEnabled(this@MainActivity, enabled)
                        displayCapabilities = DisplayRefreshRateController.applyToActivity(this@MainActivity, enabled)
                    },
                    onRegisterVolumeShutter = { cb -> volumeShutterAction = cb },
                    onRequestCameraPermission = { requestCameraPermissions() },
                    onOpenAppSettings = { openAppSettings() }
                )
            }
        }
    }
}

internal enum class AppMode { AUTO, PRO, STUDIO }

internal enum class ExperienceMode(val prefKey: String) {
    COLOR_SWAP("color_swap"),
    AESTHETIC("aesthetic"),
    PRO("pro");

    companion object {
        fun fromKey(key: String?): ExperienceMode = when (key) {
            "ir_lab" -> PRO
            else -> entries.firstOrNull { it.prefKey == key } ?: COLOR_SWAP
        }
    }
}

internal enum class AestheticSubSlider { STRENGTH, BRIGHTNESS, FILM_FX }

internal enum class FlashMode { OFF, AUTO, ON, TORCH }

// Ana kontrol çipleri: Beyaz Dengesi, Pozlama, Renk, Ölçüm
internal enum class ControlTab { BD, POZ, RENK, OLCUM }

// Beyaz dengesi alt tekil kaydırıcı seçimi (önizleme yüksekliğini korur)
internal enum class WbSubSlider { KELVIN, TINT }

// Renk çipi üst modları: Genel, Renk Bantları, Pipet, Film FX & 3D LUT
internal enum class ColorPanelMode { GENEL, BANTLAR, PIPET, FILM_LUT }

// Renk çipi alt tekil kaydırıcı seçimi
internal enum class ColorSubSlider { DOYGUNLUK, KONTRAST }

// Noktasal renk pipeti ve renk bantları alt tekil kaydırıcı seçimi
internal enum class PointColorSubSlider { TON, DOYGUNLUK, PARLAKLIK }

// Lightroom / Darkroom tarzı 12 sık profesyonel renk bandı (30° uniform adım + çoklu seçim uyumlu)
internal enum class ColorBand(
    val index: Int,
    val labelRes: Int,
    val centerHue: Float,
    val swatchColor: Color
) {
    RED(0, R.string.band_red, 0f, Color(0xFFEF4444)),
    ORANGE(1, R.string.band_orange, 30f, Color(0xFFF97316)),
    YELLOW(2, R.string.band_yellow, 60f, Color(0xFFEAB308)),
    LIME(3, R.string.band_lime, 90f, Color(0xFF84CC16)),
    GREEN(4, R.string.band_green, 120f, Color(0xFF22C55E)),
    EMERALD(5, R.string.band_emerald, 150f, Color(0xFF10B981)),
    CYAN(6, R.string.band_cyan, 180f, Color(0xFF06B6D4)),
    AZURE(7, R.string.band_azure, 210f, Color(0xFF0EA5E9)),
    BLUE(8, R.string.band_blue, 240f, Color(0xFF3B82F6)),
    PURPLE(9, R.string.band_purple, 270f, Color(0xFF8B5CF6)),
    MAGENTA(10, R.string.band_magenta, 300f, Color(0xFFD946EF)),
    ROSE(11, R.string.band_rose, 330f, Color(0xFFF43F5E))
}

@Immutable
internal data class BandHslAdjustment(
    val deltaHue: Float = 0f,
    val deltaSat: Float = 0f,
    val deltaLum: Float = 0f
) {
    val isModified: Boolean
        get() = abs(deltaHue) > 0.5f || abs(deltaSat) > 0.01f || abs(deltaLum) > 0.01f
}

@Immutable
internal data class ColorBandsConfig(
    val bands: List<BandHslAdjustment> = List(ColorBand.entries.size) { BandHslAdjustment() },
    val colorZones: ColorZonesConfig = ColorZonesConfig()
) {
    val hasBandModification: Boolean
        get() = bands.any { it.isModified }

    val hasAnyModification: Boolean
        get() = hasBandModification || colorZones.isModified

    fun get(band: ColorBand): BandHslAdjustment = bands.getOrElse(band.index) { BandHslAdjustment() }

    fun update(band: ColorBand, transform: (BandHslAdjustment) -> BandHslAdjustment): ColorBandsConfig {
        val next = bands.toMutableList()
        if (band.index in next.indices) {
            next[band.index] = transform(next[band.index])
        }
        return copy(bands = next)
    }

    fun updateAll(targetBands: Set<ColorBand>, transform: (BandHslAdjustment) -> BandHslAdjustment): ColorBandsConfig {
        val next = bands.toMutableList()
        for (band in targetBands) {
            if (band.index in next.indices) {
                next[band.index] = transform(next[band.index])
            }
        }
        return copy(bands = next)
    }
}

internal class ProHistogramData(
    val r: FloatArray = FloatArray(48),
    val g: FloatArray = FloatArray(48),
    val b: FloatArray = FloatArray(48),
    val luma: FloatArray = FloatArray(48),
    val hueBins: FloatArray = FloatArray(48),
    val spectrum: FloatArray = FloatArray(48),
    val peakWavelengthNm: Int = 550,
    val shadowClip: Boolean = false,
    val highlightClip: Boolean = false
)

internal enum class HistogramDisplayMode(val prefKey: String) {
    RGB_NORMAL("rgb_normal"),
    RGB_EXPANDED("rgb_expanded"),
    SPECTRUM_NORMAL("spectrum_normal"),
    SPECTRUM_EXPANDED("spectrum_expanded"),
    ICON("icon");

    fun next(): HistogramDisplayMode = when (this) {
        RGB_NORMAL -> RGB_EXPANDED
        RGB_EXPANDED -> SPECTRUM_NORMAL
        SPECTRUM_NORMAL -> SPECTRUM_EXPANDED
        SPECTRUM_EXPANDED -> ICON
        ICON -> RGB_NORMAL
    }

    companion object {
        fun fromKey(key: String?): HistogramDisplayMode =
            entries.firstOrNull { it.prefKey == key } ?: RGB_NORMAL
    }
}

internal enum class GridGuideMode(val prefKey: String, val badgeLabel: String) {
    OFF("off", "Off"),
    THIRDS("thirds", "3×3"),
    GOLDEN("golden", "Phi"),
    DIAGONAL("diagonal", "Diag"),
    CINEMA_239("cinema", "2.39:1");

    fun next(): GridGuideMode = when (this) {
        OFF -> THIRDS
        THIRDS -> GOLDEN
        GOLDEN -> DIAGONAL
        DIAGONAL -> CINEMA_239
        CINEMA_239 -> OFF
    }

    companion object {
        fun fromKey(key: String?): GridGuideMode =
            entries.firstOrNull { it.prefKey == key } ?: OFF
    }
}
