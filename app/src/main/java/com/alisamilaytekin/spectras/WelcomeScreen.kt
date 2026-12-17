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

@Composable
internal fun ExperienceWelcomeOverlay(
    visible: Boolean,
    activeLanguage: AppLanguage,
    defaultWelcomeMode: ExperienceMode,
    onOpenLanguageDialog: () -> Unit,
    onStartSelectedMode: (ExperienceMode) -> Unit
) {
    // İLK AÇILIŞ GÖRSEL DENEYİM MODU SEÇİCİSİ (Renk Değiştir · Estetik · Pro & IR Lab — Mat Lightroom/Halide)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(220))
    ) {
        val haptic = LocalHapticFeedback.current
        var pickedWelcomeMode by remember(visible, defaultWelcomeMode) { mutableStateOf(defaultWelcomeMode) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LiquidGlassTokens.ObsidianVoid)
                .pointerInput(Unit) {}
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Üst başlık + Sağ üst Liquid Glass Dil seçici
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "SpectraS",
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp
                        )
                        Text(
                            text = stringResource(R.string.welcome_title),
                            color = LiquidGlassTokens.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    LiquidGlassPillButton(
                        onClick = onOpenLanguageDialog,
                        minHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        GlobeIcon(tint = LiquidGlassTokens.TextSecondary, modifier = Modifier.size(14.dp))
                        Text(
                            text = activeLanguage.shortCode,
                            color = LiquidGlassTokens.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.welcome_subtitle),
                    color = LiquidGlassTokens.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                val modeCards = listOf(
                    listOf(
                        ExperienceMode.COLOR_SWAP,
                        R.drawable.mode_color_swap,
                        R.string.exp_color_swap_title,
                        R.string.exp_color_swap_desc,
                        R.string.exp_color_swap_tags
                    ),
                    listOf(
                        ExperienceMode.AESTHETIC,
                        R.drawable.mode_aesthetic,
                        R.string.exp_aesthetic_title,
                        R.string.exp_aesthetic_desc,
                        R.string.exp_aesthetic_tags
                    ),
                    listOf(
                        ExperienceMode.PRO,
                        R.drawable.mode_pro,
                        R.string.exp_pro_title,
                        R.string.exp_pro_desc,
                        R.string.exp_pro_tags
                    )
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(modeCards, key = { (it[0] as ExperienceMode).prefKey }) { card ->
                        val mode = card[0] as ExperienceMode
                        val imageRes = card[1] as Int
                        val titleRes = card[2] as Int
                        val descRes = card[3] as Int
                        val tagsRes = card[4] as Int
                        val selected = pickedWelcomeMode == mode
                        val cardHeight by animateDpAsState(
                            targetValue = if (selected) 174.dp else 144.dp,
                            animationSpec = tween(220),
                            label = "welcomeCardH_${mode.prefKey}"
                        )
                        val cardInteraction = rememberLiquidInteractionSource()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cardHeight)
                                .liquidGlassButton(
                                    cornerRadius = 22.dp,
                                    selected = selected,
                                    accentColor = LiquidGlassTokens.AccentCrystal,
                                    tintAlpha = if (selected) 0.36f else 0.14f,
                                    interactionSource = cardInteraction
                                )
                                .clickable(
                                    interactionSource = cardInteraction,
                                    indication = null
                                ) {
                                    pickedWelcomeMode = mode
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                        ) {
                            Image(
                                painter = painterResource(id = imageRes),
                                contentDescription = stringResource(titleRes),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(22.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color.Black.copy(alpha = if (selected) 0.08f else 0.34f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color.Black.copy(alpha = 0.24f),
                                                0.38f to Color.Transparent,
                                                0.66f to Color(0xAA000000),
                                                1.0f to Color(0xF0000000)
                                            )
                                        )
                                    )
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .liquidGlassPanel(
                                            cornerRadius = 50.dp,
                                            tintColor = Color(0xFF0A0C10),
                                            tintAlpha = 0.42f,
                                            elevated = true
                                        )
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(tagsRes),
                                        color = LiquidGlassTokens.TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Row(
                                        modifier = Modifier
                                            .liquidGlassButton(
                                                cornerRadius = 50.dp,
                                                selected = true,
                                                accentColor = LiquidGlassTokens.AccentCrystal,
                                                tintAlpha = 0.72f
                                            )
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        LiquidGlassCheckIcon(
                                            modifier = Modifier.size(11.dp),
                                            color = LiquidGlassTokens.TextPrimary
                                        )
                                        Text(
                                            text = stringResource(R.string.welcome_selected_badge),
                                            color = LiquidGlassTokens.TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .liquidGlassWell(cornerRadius = 11.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(titleRes),
                                    color = LiquidGlassTokens.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(descRes),
                                    color = LiquidGlassTokens.TextSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Alt aksiyon düğmesi (Apple Liquid Glass Crystal CTA)
                val pickedTitle = when (pickedWelcomeMode) {
                    ExperienceMode.COLOR_SWAP -> stringResource(R.string.exp_color_swap_title)
                    ExperienceMode.AESTHETIC -> stringResource(R.string.exp_aesthetic_title)
                    ExperienceMode.PRO -> stringResource(R.string.exp_pro_title)
                }
                LiquidGlassPillButton(
                    onClick = { onStartSelectedMode(pickedWelcomeMode) },
                    style = LiquidButtonStyle.SELECTED,
                    minHeight = 50.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${stringResource(R.string.welcome_start)} · $pickedTitle",
                        color = LiquidGlassTokens.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
