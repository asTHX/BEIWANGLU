package com.example.ui.pomodoro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.system.PomodoroEngineState
import com.example.system.PomodoroPhase
import com.example.system.PomodoroTimerMode
import com.example.ui.components.LiveBreathingDot
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.system.LocalImmersiveClockStateSetter
import com.example.system.LocalImmersiveFullscreen
import com.example.system.applyImmersiveSystemBars
import com.example.system.enforceImmersiveSystemBars
import com.example.ui.theme.ChronoNumeralFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay

@Immutable
private data class FlipClockMaterialPalette(
    val backdrop: Color,
    val ambientGlow: Color,
    val topGradStart: Color,
    val topGradEnd: Color,
    val bottomGradStart: Color,
    val bottomGradEnd: Color,
    val cardRim: Color,
    val specularTopEdge: Color,
    val stackBevel: Color,
    val hingeSlit: Color,
    val axleNotch: Color,
    val digitInk: Color,
    val accentInk: Color,
    val hudContainer: Color,
    val hudBorder: Color,
    val hudOnSurface: Color,
    val hudPrimaryFill: Color,
    val hudOnPrimaryFill: Color,
    val foldShadowColor: Color
)

// Two-stage gravity fall + tactile mechanical settle overshoot curves
private val FlipPhase1GravityEasing = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val FlipPhase2SettleEasing = CubicBezierEasing(0.16f, 0.88f, 0.30f, 1.035f)
private const val FLIP_SPLIT_POINT = 0.44f
private const val FLIP_PHASE1_DURATION_MS = 195
private const val FLIP_PHASE2_DURATION_MS = 245
private const val HUD_AUTO_HIDE_DELAY_MS = 3200L

/**
 * Full-bleed Swiss Horology 3D Split-Flap Immersive Focus Clock.
 *
 * - Supports both **墨韵 (Velvet Ink)** deep theme-tinted obsidian mode and **纸笺 (Paper Sync)**
 *   matching all 6 Paper-Ink themes + Light/Dark + Material You dynamic color.
 * - Uses 4 full-size layers per card sliced strictly at `size.height / 2f` via [clipRect]
 *   around unified pivot `TransformOrigin(0.5f, 0.5f)` so digits can never duplicate or drift.
 * - Uses bundled [JetBrainsMonoFontFamily] with `tnum` for razor-sharp tabular horology numerals.
 */
@Composable
fun ImmersiveFocusClockOverlay(
    engineState: PomodoroEngineState,
    onToggleStartPause: () -> Unit,
    onToggleAmbient: () -> Unit,
    onSkipBreak: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val reducedMotion = LocalReducedMotion.current
    val extendedColors = LocalExtendedColors.current
    val scheme = MaterialTheme.colorScheme
    val isAppDark = CampusDepth.isDarkTheme()

    var isLandscape by rememberSaveable { mutableStateOf(false) }
    var hasForcedLandscape by rememberSaveable { mutableStateOf(false) }
    var hapticTickEnabled by rememberSaveable { mutableStateOf(false) }
    var usePaperSyncSurface by rememberSaveable { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }

    var backSwipeProgress by remember { mutableFloatStateOf(0f) }

    PredictiveBackHandler { backEvents ->
        try {
            backEvents.collect { event ->
                backSwipeProgress = if (reducedMotion) 0f else event.progress.coerceIn(0f, 1f)
            }
            onExit()
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    val keepBarsHiddenOnExit by rememberUpdatedState(LocalImmersiveFullscreen.current)
    val setImmersiveClockActive by rememberUpdatedState(LocalImmersiveClockStateSetter.current)
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep screen awake & hide system bars cleanly while immersive clock is open;
    // record initial screen orientation so exiting from landscape ALWAYS restores portrait
    // (or the original orientation) before releasing back to initialRequestedOrientation.
    DisposableEffect(activity) {
        val window = activity?.window
        val initialConfigOrientation = activity?.resources?.configuration?.orientation
            ?: Configuration.ORIENTATION_PORTRAIT
        val initialRequestedOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        setImmersiveClockActive(true)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (window != null) {
            enforceImmersiveSystemBars(window, enabled = true)
        }

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setImmersiveClockActive(false)
            if (window != null) {
                enforceImmersiveSystemBars(window, enabled = keepBarsHiddenOnExit) {
                    keepBarsHiddenOnExit
                }
            }
            if (activity != null && !activity.isChangingConfigurations && !activity.isFinishing && !activity.isDestroyed) {
                val restoreOrientation = if (initialConfigOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                activity.requestedOrientation = restoreOrientation
                val decorView = window?.decorView
                if (decorView != null) {
                    decorView.postDelayed({
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            activity.requestedOrientation = initialRequestedOrientation
                            activity.window?.let { win ->
                                enforceImmersiveSystemBars(win, enabled = keepBarsHiddenOnExit) {
                                    keepBarsHiddenOnExit
                                }
                            }
                        }
                    }, 150L)
                } else {
                    activity.requestedOrientation = initialRequestedOrientation
                }
            }
        }
    }

    // Re-hide system bars whenever returning from lock screen, notification shade, or background
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                activity?.window?.let { enforceImmersiveSystemBars(it, enabled = true) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Apply requested landscape/portrait orientation smoothly and re-enforce hidden bars after rotation settles
    LaunchedEffect(activity, isLandscape, configuration.orientation) {
        if (activity != null) {
            if (isLandscape) {
                hasForcedLandscape = true
                if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            } else if (hasForcedLandscape) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                delay(150L)
                if (!isLandscape) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    hasForcedLandscape = false
                }
            }
        }
        activity?.window?.let { win ->
            applyImmersiveSystemBars(win, enabled = true)
            delay(120L)
            applyImmersiveSystemBars(win, enabled = true)
            delay(240L)
            applyImmersiveSystemBars(win, enabled = true)
        }
    }

    // Auto-hide translucent HUD controls after inactivity
    LaunchedEffect(showControls, engineState.isRunning, isLandscape, usePaperSyncSurface) {
        if (showControls) {
            delay(HUD_AUTO_HIDE_DELAY_MS)
            showControls = false
        }
    }

    val isShortBreak = engineState.currentPhase == PomodoroPhase.SHORT_BREAK &&
        engineState.timerMode == PomodoroTimerMode.COUNTDOWN
    val isLongBreak = engineState.currentPhase == PomodoroPhase.LONG_BREAK &&
        engineState.timerMode == PomodoroTimerMode.COUNTDOWN

    val phaseAccent = when {
        isShortBreak -> extendedColors.success
        isLongBreak -> extendedColors.warning
        else -> scheme.primary
    }

    // Build theme-reactive material palette (Velvet Obsidian Ink vs Paper-Ink Sync)
    val targetPalette = remember(scheme, phaseAccent, usePaperSyncSurface, isAppDark, isShortBreak, isLongBreak) {
        if (usePaperSyncSurface && !isAppDark) {
            // Tactile Paper-Ink Atelier daytime desk clock harmonizing with all 6 Paper-Ink themes
            val paperBg = scheme.background
            val topStart = scheme.surfaceContainerLowest
            val topEnd = lerp(scheme.surfaceContainerLowest, scheme.surfaceContainerLow, 0.55f)
            val botStart = scheme.surfaceContainerLow
            val botEnd = scheme.surfaceContainer
            val ink = when {
                isShortBreak -> lerp(scheme.onSurface, phaseAccent, 0.36f)
                isLongBreak -> lerp(scheme.onSurface, phaseAccent, 0.34f)
                else -> scheme.onSurface
            }
            FlipClockMaterialPalette(
                backdrop = paperBg,
                ambientGlow = phaseAccent.copy(alpha = 0.08f),
                topGradStart = topStart,
                topGradEnd = topEnd,
                bottomGradStart = botStart,
                bottomGradEnd = botEnd,
                cardRim = scheme.outlineVariant.copy(alpha = 0.78f),
                specularTopEdge = Color.White.copy(alpha = 0.72f),
                stackBevel = scheme.outlineVariant.copy(alpha = 0.45f),
                hingeSlit = lerp(scheme.background, scheme.onSurface, 0.28f),
                axleNotch = lerp(scheme.background, scheme.onSurface, 0.38f),
                digitInk = ink,
                accentInk = phaseAccent,
                hudContainer = scheme.surfaceContainerHigh,
                hudBorder = scheme.outlineVariant.copy(alpha = 0.72f),
                hudOnSurface = scheme.onSurface,
                hudPrimaryFill = scheme.primary,
                hudOnPrimaryFill = scheme.onPrimary,
                foldShadowColor = scheme.onSurface
            )
        } else {
            // Velvet Obsidian Ink tinted subtly by the active theme's hue for museum-grade contrast
            val tintBase = lerp(Color(0xFF060608), scheme.primary, 0.045f)
            val flapBase = lerp(Color(0xFF1A1A1F), scheme.surfaceContainerHigh, if (isAppDark) 0.35f else 0.08f)
            val topStart = lerp(flapBase, Color.White, 0.06f)
            val topEnd = lerp(flapBase, Color.Black, 0.06f)
            val botStart = lerp(flapBase, Color.Black, 0.14f)
            val botEnd = lerp(flapBase, Color.Black, 0.26f)
            val warmIvory = lerp(Color(0xFFF0EDE6), scheme.primaryContainer, 0.12f)
            val ink = when {
                isShortBreak -> lerp(warmIvory, phaseAccent, 0.24f)
                isLongBreak -> lerp(warmIvory, phaseAccent, 0.28f)
                else -> warmIvory
            }
            FlipClockMaterialPalette(
                backdrop = tintBase,
                ambientGlow = phaseAccent.copy(alpha = 0.12f),
                topGradStart = topStart,
                topGradEnd = topEnd,
                bottomGradStart = botStart,
                bottomGradEnd = botEnd,
                cardRim = Color.White.copy(alpha = 0.08f),
                specularTopEdge = Color.White.copy(alpha = 0.14f),
                stackBevel = Color.Black.copy(alpha = 0.65f),
                hingeSlit = Color(0xFF040406),
                axleNotch = Color(0xFF0C0C10),
                digitInk = ink,
                accentInk = lerp(phaseAccent, Color.White, 0.22f),
                hudContainer = Color(0xFF141519),
                hudBorder = Color.White.copy(alpha = 0.14f),
                hudOnSurface = warmIvory,
                hudPrimaryFill = ink,
                hudOnPrimaryFill = Color(0xFF101114),
                foldShadowColor = Color.Black
            )
        }
    }

    val animatedBackdrop by animateColorAsState(
        targetValue = targetPalette.backdrop,
        animationSpec = CampusMotion.effectsSlow(),
        label = "flip_backdrop"
    )
    val animatedDigitInk by animateColorAsState(
        targetValue = targetPalette.digitInk,
        animationSpec = CampusMotion.effectsSlow(),
        label = "flip_digit_ink"
    )

    // Softly subdued breathing colon alpha
    val pulsingColonAlpha = if (engineState.isRunning && !reducedMotion) {
        val colonTransition = rememberInfiniteTransition(label = "immersive_colon")
        val value by colonTransition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.62f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "immersive_colon_alpha"
        )
        value
    } else {
        0.38f
    }

    val phaseText = when {
        engineState.timerMode == PomodoroTimerMode.STOPWATCH -> "心流正计时"
        isLongBreak -> "长休息 · 15 MIN"
        isShortBreak -> "短休息 · 5 MIN"
        else -> "深度专注"
    }

    val totalSecs = engineState.displaySeconds.coerceAtLeast(0)
    val showHours = engineState.timerMode == PomodoroTimerMode.STOPWATCH && totalSecs >= 3600
    val hoursText = "%02d".format(totalSecs / 3600)
    val minutesText = if (showHours) {
        "%02d".format((totalSecs % 3600) / 60)
    } else {
        "%02d".format(totalSecs / 60)
    }
    val secondsText = "%02d".format(totalSecs % 60)

    val sessionProgress = when (engineState.timerMode) {
        PomodoroTimerMode.COUNTDOWN -> if (engineState.totalSeconds > 0) {
            (1f - (engineState.remainingSeconds.toFloat() / engineState.totalSeconds.toFloat())).coerceIn(0f, 1f)
        } else 0f
        PomodoroTimerMode.STOPWATCH -> ((engineState.elapsedSeconds % 60) / 60f).coerceIn(0f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = sessionProgress,
        animationSpec = if (reducedMotion) CampusMotion.effectsFast() else tween(320),
        label = "flip_progress"
    )

    val backScale = 1f - (backSwipeProgress * 0.08f)
    val backCornerRadius = (backSwipeProgress * 28f).dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .graphicsLayer {
                scaleX = backScale
                scaleY = backScale
                shape = RoundedCornerShape(backCornerRadius)
                clip = backSwipeProgress > 0.01f
            }
            .background(animatedBackdrop)
            .drawBehind {
                if (size.width > 0f && size.height > 0f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(targetPalette.ambientGlow, Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.44f),
                            radius = size.maxDimension * 0.65f
                        )
                    )
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showControls = !showControls
                activity?.window?.let { applyImmersiveSystemBars(it, enabled = true) }
            }
            .testTag("immersive_clock_overlay")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            val wideLayout = maxWidth > maxHeight
            val density = LocalDensity.current
            val tileGap = if (wideLayout) 18.dp else 12.dp
            val colonReserveWidth = if (wideLayout) 18.dp else 14.dp

            // Landscape keeps crisp horizontal split-flap tiles; Portrait stacks bold oversized vertical cards
            val portraitAvailableHeight = (maxHeight - 196.dp).coerceAtLeast(240.dp)
            val tileHeight: Dp
            val tileWidth: Dp
            if (wideLayout) {
                val computedWidth = if (showHours) {
                    ((maxWidth - colonReserveWidth * 2 - tileGap * 4) / 3f).coerceIn(132.dp, 210.dp)
                } else {
                    ((maxWidth - colonReserveWidth - tileGap * 2) / 2f).coerceIn(188.dp, 272.dp)
                }
                val maxAllowedHeight = (maxHeight - 134.dp).coerceIn(136.dp, 256.dp)
                tileWidth = computedWidth
                tileHeight = (computedWidth * if (showHours) 1.04f else 1.02f).coerceAtMost(maxAllowedHeight)
            } else if (showHours) {
                val perTileH = ((portraitAvailableHeight - 36.dp) / 3f).coerceIn(112.dp, 184.dp)
                val perTileW = minOf(maxWidth * 0.74f, perTileH * 1.38f).coerceIn(172.dp, 286.dp)
                tileHeight = perTileH
                tileWidth = perTileW
            } else {
                val perTileH = ((portraitAvailableHeight - 28.dp) / 2f).coerceIn(168.dp, 268.dp)
                val perTileW = minOf(maxWidth * 0.80f, perTileH * 1.24f).coerceIn(212.dp, 320.dp)
                tileHeight = perTileH
                tileWidth = perTileW
            }

            // Tabular open-zero geometric numeral proportion calibrated cleanly to card width & height
            val digitFontSize: TextUnit = with(density) {
                minOf(tileHeight.toPx() * 0.62f, tileWidth.toPx() * 0.56f).toSp()
            }

            val colonDotSize: Dp = if (wideLayout) 8.dp else 6.5.dp
            val colonDotGap: Dp = if (wideLayout) 24.dp else 20.dp

            val hudTextAlpha by animateFloatAsState(
                targetValue = if (showControls) 1f else 0f,
                animationSpec = tween(CampusMotion.duration(220, reducedMotion)),
                label = "immersive_hud_text_alpha"
            )

            Column(
                modifier = Modifier.padding(bottom = if (wideLayout) 16.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Top phase badge (smoothly fades with HUD without layout jump)
                Surface(
                    color = animatedDigitInk.copy(alpha = 0.08f),
                    shape = CampusShapeTokens.pill,
                    border = BorderStroke(0.75.dp, animatedDigitInk.copy(alpha = 0.16f)),
                    modifier = Modifier.alpha(hudTextAlpha)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        if (engineState.isRunning) {
                            LiveBreathingDot(color = targetPalette.accentInk, size = 5.5.dp)
                        }
                        Text(
                            text = buildString {
                                append(phaseText)
                                if (!engineState.isRunning) append(" · 已暂停")
                                if (engineState.strictModeEnabled && !engineState.isBreakActive) append(" · 严格模式")
                            },
                            style = ChronoTypography.eyebrowCode,
                            color = animatedDigitInk.copy(alpha = 0.86f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (wideLayout) 16.dp else 20.dp))

                // Hero 3D Mechanical Split-Flap Cards: Side-by-Side in Landscape, Oversized Vertical Stack in Portrait
                if (wideLayout) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(tileGap)
                    ) {
                        if (showHours) {
                            FlipCard(
                                value = hoursText,
                                width = tileWidth,
                                height = tileHeight,
                                fontSize = digitFontSize,
                                textColor = animatedDigitInk,
                                palette = targetPalette,
                                hapticTickEnabled = hapticTickEnabled,
                                reducedMotion = reducedMotion,
                                testTag = "flip_tile_hours"
                            )
                            SoftBreathingColon(
                                dotSize = colonDotSize,
                                dotGap = colonDotGap,
                                color = animatedDigitInk,
                                alphaProvider = { pulsingColonAlpha }
                            )
                        }

                        FlipCard(
                            value = minutesText,
                            width = tileWidth,
                            height = tileHeight,
                            fontSize = digitFontSize,
                            textColor = animatedDigitInk,
                            palette = targetPalette,
                            hapticTickEnabled = hapticTickEnabled,
                            reducedMotion = reducedMotion,
                            testTag = "flip_tile_minutes"
                        )

                        SoftBreathingColon(
                            dotSize = colonDotSize,
                            dotGap = colonDotGap,
                            color = animatedDigitInk,
                            alphaProvider = { pulsingColonAlpha }
                        )

                        FlipCard(
                            value = secondsText,
                            width = tileWidth,
                            height = tileHeight,
                            fontSize = digitFontSize,
                            textColor = animatedDigitInk,
                            palette = targetPalette,
                            hapticTickEnabled = hapticTickEnabled,
                            reducedMotion = reducedMotion,
                            testTag = "flip_tile_seconds"
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (showHours) {
                            FlipCard(
                                value = hoursText,
                                width = tileWidth,
                                height = tileHeight,
                                fontSize = digitFontSize,
                                textColor = animatedDigitInk,
                                palette = targetPalette,
                                hapticTickEnabled = hapticTickEnabled,
                                reducedMotion = reducedMotion,
                                testTag = "flip_tile_hours"
                            )
                            HorizontalBreathingDots(
                                dotSize = colonDotSize,
                                dotGap = colonDotGap,
                                color = animatedDigitInk,
                                alphaProvider = { pulsingColonAlpha }
                            )
                        }

                        FlipCard(
                            value = minutesText,
                            width = tileWidth,
                            height = tileHeight,
                            fontSize = digitFontSize,
                            textColor = animatedDigitInk,
                            palette = targetPalette,
                            hapticTickEnabled = hapticTickEnabled,
                            reducedMotion = reducedMotion,
                            testTag = "flip_tile_minutes"
                        )

                        HorizontalBreathingDots(
                            dotSize = colonDotSize,
                            dotGap = colonDotGap,
                            color = animatedDigitInk,
                            alphaProvider = { pulsingColonAlpha }
                        )

                        FlipCard(
                            value = secondsText,
                            width = tileWidth,
                            height = tileHeight,
                            fontSize = digitFontSize,
                            textColor = animatedDigitInk,
                            palette = targetPalette,
                            hapticTickEnabled = hapticTickEnabled,
                            reducedMotion = reducedMotion,
                            testTag = "flip_tile_seconds"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (wideLayout) 18.dp else 22.dp))

                // Ultra-thin Hairline Session Progress Gauge + Cycle Dots
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val totalClockWidth = if (wideLayout) {
                        if (showHours) {
                            tileWidth * 3 + tileGap * 4 + colonReserveWidth * 2
                        } else {
                            tileWidth * 2 + tileGap * 2 + colonReserveWidth
                        }
                    } else {
                        tileWidth
                    }
                    Box(
                        modifier = Modifier
                            .width((totalClockWidth * if (wideLayout) 0.56f else 0.72f).coerceIn(140.dp, 260.dp))
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(animatedDigitInk.copy(alpha = 0.10f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(targetPalette.accentInk.copy(alpha = 0.72f))
                        )
                    }

                    if (!wideLayout) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (i in 0 until engineState.cyclesPerLongBreak) {
                                val completed = i < engineState.cycleCompletedCount
                                val active = !engineState.isBreakActive &&
                                    i == engineState.cycleCompletedCount.coerceIn(0, (engineState.cyclesPerLongBreak - 1).coerceAtLeast(0)) &&
                                    engineState.cycleCompletedCount < engineState.cyclesPerLongBreak
                                Box(
                                    modifier = Modifier
                                        .height(5.dp)
                                        .width(if (active) 18.dp else 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                completed -> targetPalette.accentInk.copy(alpha = 0.55f)
                                                active -> animatedDigitInk.copy(alpha = 0.34f)
                                                else -> animatedDigitInk.copy(alpha = 0.12f)
                                            }
                                        )
                                )
                            }
                        }
                    }
                }

                if (!wideLayout) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val boundTitle = engineState.boundMemo?.title
                    Text(
                        text = boundTitle.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = animatedDigitInk.copy(alpha = 0.54f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alpha(if (boundTitle != null) hudTextAlpha else 0f)
                    )
                }
            }
        }

        // Top subtle exit pill when HUD is visible
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(CampusMotion.duration(220, reducedMotion))),
            exit = fadeOut(tween(CampusMotion.duration(220, reducedMotion))),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .displayCutoutPadding()
                .padding(16.dp)
        ) {
            Surface(
                color = targetPalette.hudContainer,
                shape = CircleShape,
                border = BorderStroke(0.75.dp, targetPalette.hudBorder)
            ) {
                IconButton(
                    onClick = onExit,
                    modifier = Modifier.testTag("immersive_top_exit_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FullscreenExit,
                        contentDescription = "退出全屏沉浸",
                        tint = targetPalette.hudOnSurface
                    )
                }
            }
        }

        // Translucent floating HUD capsule (scroll-safe on narrow 360dp screens, auto-hides after 3.2s)
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(CampusMotion.duration(220, reducedMotion))) +
                slideInVertically(tween(CampusMotion.duration(240, reducedMotion), easing = CampusMotion.EaseOutCubic)) { it / 2 },
            exit = fadeOut(tween(CampusMotion.duration(180, reducedMotion))) +
                slideOutVertically(tween(CampusMotion.duration(180, reducedMotion), easing = CampusMotion.EaseInQuick)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(10f)
                .navigationBarsPadding()
                .padding(bottom = 16.dp, start = 14.dp, end = 14.dp)
        ) {
            Surface(
                color = targetPalette.hudContainer,
                shape = CampusShapeTokens.extraLarge,
                border = BorderStroke(0.8.dp, targetPalette.hudBorder)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pause / Resume primary pill (48.dp touch target)
                    Surface(
                        color = targetPalette.hudPrimaryFill,
                        shape = CampusShapeTokens.pill,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable(role = Role.Button, onClick = onToggleStartPause)
                            .testTag("immersive_pause_resume_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (engineState.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (engineState.isRunning) "暂停" else "继续",
                                tint = targetPalette.hudOnPrimaryFill,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (engineState.isRunning) "暂停" else "继续",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = targetPalette.hudOnPrimaryFill
                            )
                        }
                    }

                    if (engineState.isBreakActive) {
                        ImmersiveHudAction(
                            icon = Icons.Filled.SkipNext,
                            label = "跳过",
                            tint = targetPalette.accentInk,
                            testTag = "immersive_skip_break_btn",
                            onClick = onSkipBreak
                        )
                    }

                    ImmersiveHudAction(
                        icon = if (engineState.ambientEnabled) Icons.Filled.GraphicEq else Icons.Filled.VolumeOff,
                        label = if (engineState.ambientEnabled) "音效开" else "静音",
                        tint = if (engineState.ambientEnabled) targetPalette.accentInk else targetPalette.hudOnSurface.copy(alpha = 0.62f),
                        testTag = "immersive_ambient_toggle_btn",
                        onClick = onToggleAmbient
                    )

                    if (!isAppDark) {
                        ImmersiveHudAction(
                            icon = Icons.Filled.Contrast,
                            label = if (usePaperSyncSurface) "纸笺" else "墨韵",
                            tint = if (usePaperSyncSurface) targetPalette.accentInk else targetPalette.hudOnSurface.copy(alpha = 0.78f),
                            testTag = "immersive_surface_toggle_btn",
                            onClick = { usePaperSyncSurface = !usePaperSyncSurface }
                        )
                    }

                    ImmersiveHudAction(
                        icon = Icons.Filled.Vibration,
                        label = if (hapticTickEnabled) "震动开" else "震动关",
                        tint = if (hapticTickEnabled) targetPalette.accentInk else targetPalette.hudOnSurface.copy(alpha = 0.60f),
                        testTag = "immersive_haptic_toggle_btn",
                        onClick = { hapticTickEnabled = !hapticTickEnabled }
                    )

                    ImmersiveHudAction(
                        icon = Icons.Filled.ScreenRotation,
                        label = if (isLandscape) "竖屏" else "横屏",
                        tint = targetPalette.hudOnSurface.copy(alpha = 0.85f),
                        testTag = "immersive_rotate_btn",
                        onClick = { isLandscape = !isLandscape }
                    )

                    ImmersiveHudAction(
                        icon = Icons.Filled.FullscreenExit,
                        label = "退出",
                        tint = MaterialTheme.colorScheme.error,
                        testTag = "immersive_exit_btn",
                        onClick = onExit
                    )
                }
            }
        }
    }
}

@Composable
private fun SoftBreathingColon(
    dotSize: Dp,
    dotGap: Dp,
    color: Color,
    alphaProvider: () -> Float
) {
    Column(
        modifier = Modifier.graphicsLayer {
            alpha = alphaProvider()
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dotGap)
    ) {
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun FlipCard(
    value: String,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
    textColor: Color,
    palette: FlipClockMaterialPalette,
    hapticTickEnabled: Boolean,
    reducedMotion: Boolean,
    testTag: String
) {
    val view = LocalView.current
    var currentValue by remember { mutableStateOf(value) }
    var previousValue by remember { mutableStateOf(value) }
    val flipProgress = remember { Animatable(1f) }

    LaunchedEffect(value, reducedMotion) {
        if (value != currentValue) {
            previousValue = currentValue
            currentValue = value
            if (reducedMotion) {
                flipProgress.snapTo(1f)
                previousValue = currentValue
            } else {
                flipProgress.snapTo(0f)
                flipProgress.animateTo(
                    targetValue = FLIP_SPLIT_POINT,
                    animationSpec = tween(
                        durationMillis = FLIP_PHASE1_DURATION_MS,
                        easing = FlipPhase1GravityEasing
                    )
                )
                flipProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = FLIP_PHASE2_DURATION_MS,
                        easing = FlipPhase2SettleEasing
                    )
                )
                previousValue = currentValue
            }
            if (hapticTickEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    val cardShape = remember { RoundedCornerShape(18.dp) }
    val topSurfaceBrush = remember(palette.topGradStart, palette.topGradEnd) {
        Brush.verticalGradient(colors = listOf(palette.topGradStart, palette.topGradEnd))
    }
    val bottomSurfaceBrush = remember(palette.bottomGradStart, palette.bottomGradEnd) {
        Brush.verticalGradient(colors = listOf(palette.bottomGradStart, palette.bottomGradEnd))
    }
    val digitTextStyle = remember(fontSize, textColor) {
        TextStyle(
            fontFamily = ChronoNumeralFontFamily,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum 1, zero 0",
            letterSpacing = (-2.0).sp,
            color = textColor,
            textAlign = TextAlign.Center,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
    }

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .testTag(testTag)
    ) {
        // Subtle recessed physical stack bevel below the card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp, start = 3.dp, end = 3.dp)
                .clip(cardShape)
                .background(palette.stackBevel)
        )

        // Main 4-layer 3D split-flap assembly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 3.dp)
        ) {
            // STATIC BACK LAYER 1: New digit (top half)
            FullSizeClippedHalfCard(
                digit = currentValue,
                isTopHalf = true,
                cardShape = cardShape,
                surfaceBrush = topSurfaceBrush,
                rimColor = palette.cardRim,
                specularTopEdge = palette.specularTopEdge,
                shadowColor = palette.foldShadowColor,
                textStyle = digitTextStyle,
                shadowAlphaProvider = {
                    val p = flipProgress.value
                    if (p < FLIP_SPLIT_POINT) {
                        val phase1 = (p / FLIP_SPLIT_POINT).coerceIn(0f, 1f)
                        0.38f * (1f - phase1)
                    } else {
                        0f
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // STATIC BACK LAYER 2: Old digit (bottom half)
            FullSizeClippedHalfCard(
                digit = previousValue,
                isTopHalf = false,
                cardShape = cardShape,
                surfaceBrush = bottomSurfaceBrush,
                rimColor = palette.cardRim,
                specularTopEdge = palette.specularTopEdge,
                shadowColor = palette.foldShadowColor,
                textStyle = digitTextStyle,
                shadowAlphaProvider = {
                    val p = flipProgress.value
                    if (p >= FLIP_SPLIT_POINT) {
                        val phase2 = ((p - FLIP_SPLIT_POINT) / (1f - FLIP_SPLIT_POINT)).coerceIn(0f, 1f)
                        0.48f * phase2
                    } else {
                        0f
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // DYNAMIC FRONT LAYER 1: Old digit top half folding 0° -> -90°
            FullSizeClippedHalfCard(
                digit = previousValue,
                isTopHalf = true,
                cardShape = cardShape,
                surfaceBrush = topSurfaceBrush,
                rimColor = palette.cardRim,
                specularTopEdge = palette.specularTopEdge,
                shadowColor = palette.foldShadowColor,
                textStyle = digitTextStyle,
                shadowAlphaProvider = {
                    val p = flipProgress.value
                    if (p < FLIP_SPLIT_POINT) {
                        val phase1 = (p / FLIP_SPLIT_POINT).coerceIn(0f, 1f)
                        0.56f * phase1
                    } else {
                        0f
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = flipProgress.value
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        cameraDistance = 14f * density
                        if (p < FLIP_SPLIT_POINT) {
                            val phase1 = (p / FLIP_SPLIT_POINT).coerceIn(0f, 1f)
                            alpha = 1f
                            rotationX = -90f * phase1
                        } else {
                            alpha = 0f
                            rotationX = -90f
                        }
                    }
            )

            // DYNAMIC FRONT LAYER 2: New digit bottom half unfolding 90° -> 0°
            FullSizeClippedHalfCard(
                digit = currentValue,
                isTopHalf = false,
                cardShape = cardShape,
                surfaceBrush = bottomSurfaceBrush,
                rimColor = palette.cardRim,
                specularTopEdge = palette.specularTopEdge,
                shadowColor = palette.foldShadowColor,
                textStyle = digitTextStyle,
                shadowAlphaProvider = {
                    val p = flipProgress.value
                    if (p >= FLIP_SPLIT_POINT && p < 1f) {
                        val phase2Clamped = ((p - FLIP_SPLIT_POINT) / (1f - FLIP_SPLIT_POINT)).coerceIn(0f, 1f)
                        0.56f * (1f - phase2Clamped)
                    } else {
                        0f
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = flipProgress.value
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        cameraDistance = 14f * density
                        if (p >= FLIP_SPLIT_POINT) {
                            val phase2Raw = (p - FLIP_SPLIT_POINT) / (1f - FLIP_SPLIT_POINT)
                            alpha = 1f
                            rotationX = 90f * (1f - phase2Raw)
                        } else {
                            alpha = 0f
                            rotationX = 90f
                        }
                    }
            )

            // Machined Center Mechanical Hinge Seam + Side Axle Pins
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .align(Alignment.Center)
                    .background(palette.hingeSlit)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(4.5.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(topEnd = 2.5.dp, bottomEnd = 2.5.dp))
                    .background(palette.axleNotch)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(4.5.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(topStart = 2.5.dp, bottomStart = 2.5.dp))
                    .background(palette.axleNotch)
            )
        }
    }
}

@Composable
private fun FullSizeClippedHalfCard(
    digit: String,
    isTopHalf: Boolean,
    cardShape: RoundedCornerShape,
    surfaceBrush: Brush,
    rimColor: Color,
    specularTopEdge: Color,
    shadowColor: Color,
    textStyle: TextStyle,
    shadowAlphaProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(cardShape)
            .drawWithContent {
                val halfH = size.height / 2f
                val clipTop = if (isTopHalf) 0f else halfH
                val clipBottom = if (isTopHalf) halfH else size.height
                clipRect(
                    left = 0f,
                    top = clipTop,
                    right = size.width,
                    bottom = clipBottom
                ) {
                    this@drawWithContent.drawContent()
                    if (isTopHalf) {
                        // Crisp overhead-light 1.dp specular bevel
                        drawRect(
                            color = specularTopEdge,
                            topLeft = Offset.Zero,
                            size = Size(size.width, 1.dp.toPx())
                        )
                    }
                    val shadowAlpha = shadowAlphaProvider()
                    if (shadowAlpha > 0.001f) {
                        drawRect(
                            color = shadowColor.copy(alpha = shadowAlpha),
                            topLeft = Offset(0f, clipTop),
                            size = Size(size.width, halfH)
                        )
                    }
                }
            }
            .background(surfaceBrush)
            .border(
                width = 0.9.dp,
                color = rimColor,
                shape = cardShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = digit,
            style = textStyle,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HorizontalBreathingDots(
    dotSize: Dp,
    dotGap: Dp,
    color: Color,
    alphaProvider: () -> Float
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(dotGap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(vertical = 2.dp)
            .graphicsLayer { alpha = alphaProvider() }
    ) {
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun ImmersiveHudAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = tint,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
