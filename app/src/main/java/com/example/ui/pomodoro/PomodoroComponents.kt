package com.example.ui.pomodoro

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.system.PomodoroEngineState
import com.example.system.PomodoroPhase
import com.example.system.PomodoroTimerMode
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LocalTabVisible
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Sculptural Chrono-Paper Atelier segmented mode pill tray (倒计时 / 正计时).
 */
@Composable
internal fun PomodoroModeToggle(
    currentMode: PomodoroTimerMode,
    accentColor: Color,
    onSelectMode: (PomodoroTimerMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val modes = PomodoroTimerMode.entries

    Surface(
        shape = CampusShapeTokens.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = null,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            modes.forEach { mode ->
                val selected = currentMode == mode
                val displayLabel = if (mode == PomodoroTimerMode.COUNTDOWN) "倒计时" else "心流正计时"
                val pillBg by animateColorAsState(
                    targetValue = if (selected) CampusDepth.editorialCardContainer() else Color.Transparent,
                    animationSpec = CampusMotion.effectsFast(),
                    label = "pomo_mode_bg_${mode.name}"
                )
                val pillFg by animateColorAsState(
                    targetValue = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = CampusMotion.effectsFast(),
                    label = "pomo_mode_fg_${mode.name}"
                )

                Surface(
                    shape = CampusShapeTokens.pill,
                    color = pillBg,
                    border = if (selected) CampusDepth.hairlineBorder(highlightColor = accentColor.copy(alpha = 0.42f)) else null,
                    shadowElevation = if (selected && !CampusDepth.isDarkTheme()) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CampusShapeTokens.pill)
                        .clickable(role = Role.Tab) {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectMode(mode)
                            }
                        }
                        .testTag(
                            if (mode == PomodoroTimerMode.COUNTDOWN) {
                                "pomodoro_mode_countdown"
                            } else {
                                "pomodoro_mode_stopwatch"
                            }
                        )
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = if (mode == PomodoroTimerMode.COUNTDOWN) {
                                Icons.Filled.Timer
                            } else {
                                Icons.Filled.AllInclusive
                            },
                            contentDescription = null,
                            tint = pillFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = displayLabel,
                            style = if (selected) EmphasizedTypography.labelLarge else MaterialTheme.typography.labelLarge,
                            color = pillFg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Animated 4-bar miniature acoustic waveform visualizing live ambient soundscape playback.
 * Cleanly freezes to a balanced architectural silhouette when paused or reduced-motion is enabled.
 */
@Composable
internal fun LiveSoundscapeMiniBars(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    barWidth: Dp = 2.5.dp,
    maxBarHeight: Dp = 12.dp
) {
    val reducedMotion = LocalReducedMotion.current
    val tabVisible = LocalTabVisible.current
    val animateBars = isPlaying && !reducedMotion && tabVisible
    val phaseState = if (animateBars) {
        rememberInfiniteTransition(label = "soundscape_bars").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "soundscape_phase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val totalWidth = barWidth * 4 + 2.dp * 3
    Canvas(
        modifier = modifier.size(width = totalWidth, height = maxBarHeight)
    ) {
        val barW = barWidth.toPx()
        val gap = 2.dp.toPx()
        val maxH = size.height
        val phase = phaseState.value
        val ratios = if (!isPlaying) {
            floatArrayOf(0.32f, 0.56f, 0.42f, 0.28f)
        } else {
            floatArrayOf(
                0.35f + 0.55f * ((sin(phase) + 1f) / 2f),
                0.35f + 0.65f * ((sin(phase + 1.3f) + 1f) / 2f),
                0.35f + 0.58f * ((sin(phase + 2.6f) + 1f) / 2f),
                0.30f + 0.50f * ((sin(phase + 3.9f) + 1f) / 2f)
            )
        }
        val radius = androidx.compose.ui.geometry.CornerRadius(barW / 2f, barW / 2f)
        for (i in 0..3) {
            val h = (maxH * ratios[i].coerceIn(0.25f, 1f)).coerceAtLeast(barW)
            val left = i * (barW + gap)
            val top = (maxH - h) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barW, h),
                cornerRadius = radius
            )
        }
    }
}

/**
 * Swiss Chronograph Focus Dial:
 * - 60 machined minute index ticks (5-minute primary cardinal indices)
 * - Soft breathing Sanctuary aura when active (honors [LocalReducedMotion])
 * - High-precision tabular JetBrains Mono readout (`tnum`, zero horizontal jitter)
 */
@Composable
internal fun PomodoroDialRing(
    state: PomodoroEngineState,
    ringPrimaryColor: Color,
    ringSecondaryColor: Color,
    trackColor: Color,
    onTimeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current

    val rawProgress = when (state.timerMode) {
        PomodoroTimerMode.COUNTDOWN -> {
            if (state.totalSeconds > 0) {
                (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
        PomodoroTimerMode.STOPWATCH -> {
            if (state.elapsedSeconds == 0) {
                0f
            } else {
                val secInMinute = state.elapsedSeconds % 60
                if (secInMinute == 0) 1f else secInMinute / 60f
            }
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = if (reducedMotion) CampusMotion.effectsFast() else tween(durationMillis = 360),
        label = "pomodoro_ring_progress"
    )

    val tabVisible = LocalTabVisible.current
    val animateWaves = state.isRunning && !reducedMotion && tabVisible
    val breathingAuraState = if (animateWaves) {
        rememberInfiniteTransition(label = "dial_breathing").animateFloat(
            initialValue = 0.06f,
            targetValue = 0.16f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dial_aura_alpha"
        )
    } else {
        remember { mutableFloatStateOf(0.07f) }
    }
    val waveAmplitudeFactor by animateFloatAsState(
        targetValue = if (animateWaves) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pomodoro_wave_amplitude"
    )
    val wavePhaseState = if (animateWaves) {
        rememberInfiniteTransition(label = "dial_wave_phase").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dial_wave_phase_value"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val wavePath = remember { Path() }

    val canEditDuration = state.timerMode == PomodoroTimerMode.COUNTDOWN &&
        !state.currentPhase.isBreak &&
        !state.isRunning

    val formattedTime = state.formattedDisplayTime()
    val timeFontSize = if (formattedTime.length >= 8) 36.sp else 48.sp

    val badgeLabel: String? = when {
        state.timerMode == PomodoroTimerMode.STOPWATCH && state.isRunning -> "心流计秒"
        state.currentPhase == PomodoroPhase.LONG_BREAK -> "长休息"
        state.currentPhase == PomodoroPhase.SHORT_BREAK -> "短休息"
        state.ambientEnabled -> state.selectedAmbience
        state.isRunning -> "深度专注"
        else -> null
    }

    val majorTickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
    val minorTickColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
    val dialSurfaceColor = CampusDepth.editorialCardContainer()

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(258.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerStrokeWidth = 10.dp.toPx()
            val haloWidth = 24.dp.toPx()
            val centerPt = Offset(size.width / 2f, size.height / 2f)
            val mainRadius = (size.minDimension - haloWidth) / 2f
            val arcDiameter = mainRadius * 2f
            val topLeft = Offset(centerPt.x - mainRadius, centerPt.y - mainRadius)
            val arcSize = Size(arcDiameter, arcDiameter)

            // 1. Subtle radial breathing aura behind dial face (read inside DrawScope -> zero recomposition)
            val breathingAura = breathingAuraState.value
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringPrimaryColor.copy(alpha = breathingAura * 1.15f),
                        ringPrimaryColor.copy(alpha = breathingAura * 0.30f),
                        Color.Transparent
                    ),
                    center = centerPt,
                    radius = size.minDimension * 0.54f
                ),
                radius = size.minDimension * 0.54f,
                center = centerPt
            )

            // 1.5 Ultra-fine outer horology bezel ring framing the dial cleanly
            drawCircle(
                color = majorTickColor.copy(alpha = 0.28f),
                radius = mainRadius + outerStrokeWidth * 0.85f,
                center = centerPt,
                style = Stroke(width = 0.85.dp.toPx())
            )

            // 2. Crisp recessed inner watch face
            drawCircle(
                color = dialSurfaceColor.copy(alpha = 0.88f),
                radius = mainRadius - outerStrokeWidth * 0.65f,
                center = centerPt
            )

            // 3. 60 Swiss horology index ticks tucked inside the outer progress ring
            val tickOuterR = mainRadius - outerStrokeWidth - 5.dp.toPx()
            for (tick in 0 until 60) {
                val isMajor = tick % 5 == 0
                val angleDeg = -90.0 + tick * 6.0
                val angleRad = Math.toRadians(angleDeg)
                val tickLen = if (isMajor) 7.5.dp.toPx() else 3.8.dp.toPx()
                val tickInnerR = tickOuterR - tickLen
                val tickProgress = tick / 60f
                val isLit = animatedProgress > 0f && tickProgress <= animatedProgress

                val start = Offset(
                    x = centerPt.x + (tickInnerR * cos(angleRad)).toFloat(),
                    y = centerPt.y + (tickInnerR * sin(angleRad)).toFloat()
                )
                val end = Offset(
                    x = centerPt.x + (tickOuterR * cos(angleRad)).toFloat(),
                    y = centerPt.y + (tickOuterR * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = when {
                        isLit && isMajor -> ringPrimaryColor.copy(alpha = 0.78f)
                        isLit -> ringPrimaryColor.copy(alpha = 0.36f)
                        isMajor -> majorTickColor
                        else -> minorTickColor
                    },
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 4. Outer track ring
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = outerStrokeWidth, cap = StrokeCap.Round)
            )

            // 5. Active progress sweep arc (M3E wavy path while running, crisp static arc while paused)
            val sweepAngle = 360f * animatedProgress
            if (sweepAngle > 0.5f) {
                val waveAmpPx = 2.4.dp.toPx() * waveAmplitudeFactor
                val activeBrush = Brush.sweepGradient(
                    colors = listOf(ringPrimaryColor, ringSecondaryColor, ringPrimaryColor),
                    center = centerPt
                )

                if (waveAmpPx > 0.15f && sweepAngle > 2f) {
                    wavePath.reset()
                    val phase = wavePhaseState.value
                    val steps = (sweepAngle * 1.1f).toInt().coerceIn(24, 360)
                    val waveCycles = 18.0
                    for (i in 0..steps) {
                        val frac = i.toFloat() / steps.toFloat()
                        val deg = -90.0 + sweepAngle * frac
                        val rad = Math.toRadians(deg)
                        val endTaper = minOf(frac * 12f, (1f - frac) * 12f, 1f)
                        val offsetR = (sin(rad * waveCycles - phase) * waveAmpPx * endTaper).toFloat()
                        val r = mainRadius + offsetR
                        val x = centerPt.x + (r * cos(rad)).toFloat()
                        val y = centerPt.y + (r * sin(rad)).toFloat()
                        if (i == 0) {
                            wavePath.moveTo(x, y)
                        } else {
                            wavePath.lineTo(x, y)
                        }
                    }
                    // Soft wide ambient halo behind the wavy progress arc
                    drawPath(
                        path = wavePath,
                        color = ringPrimaryColor.copy(alpha = 0.22f),
                        style = Stroke(
                            width = outerStrokeWidth * 2.15f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawPath(
                        path = wavePath,
                        brush = activeBrush,
                        style = Stroke(
                            width = outerStrokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                } else {
                    // Soft wide ambient halo behind the progress arc
                    drawArc(
                        color = ringPrimaryColor.copy(alpha = if (state.isRunning) 0.24f else 0.14f),
                        startAngle = -90f,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = outerStrokeWidth * 2.15f, cap = StrokeCap.Round)
                    )

                    drawArc(
                        brush = activeBrush,
                        startAngle = -90f,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = outerStrokeWidth, cap = StrokeCap.Round)
                    )
                }

                val angleRad = Math.toRadians((-90f + sweepAngle).toDouble())
                val headOrbitRadius = (mainRadius - 4.dp.toPx()).coerceAtLeast(0f)
                val headCenter = Offset(
                    x = centerPt.x + (headOrbitRadius * cos(angleRad)).toFloat(),
                    y = centerPt.y + (headOrbitRadius * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = ringPrimaryColor.copy(alpha = if (state.isRunning) 0.38f else 0.24f),
                    radius = 7.dp.toPx(),
                    center = headCenter
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.8.dp.toPx(),
                    center = headCenter
                )
            }
        }

        // Center Typography Stack
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedVisibility(
                visible = badgeLabel != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180))
            ) {
                if (badgeLabel != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            color = ringPrimaryColor.copy(alpha = 0.13f),
                            shape = CampusShapeTokens.pill,
                            border = null,
                            modifier = Modifier.testTag("pomodoro_dial_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                if (state.ambientEnabled) {
                                    LiveSoundscapeMiniBars(
                                        isPlaying = state.isRunning || !state.syncAmbientWithTimer,
                                        color = ringPrimaryColor,
                                        maxBarHeight = 10.dp
                                    )
                                } else if (state.isRunning) {
                                    LiveBreathingDot(color = ringPrimaryColor, size = 5.5.dp)
                                }
                                Text(
                                    text = badgeLabel,
                                    style = ChronoTypography.eyebrowCode,
                                    color = ringPrimaryColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            // Interactive Time Display (tapping in idle countdown opens custom duration sheet)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .clip(MaterialTheme.shapes.large)
                    .then(
                        if (canEditDuration) {
                            Modifier.clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTimeClick()
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("pomodoro_timer_display_hitbox")
            ) {
                Text(
                    text = formattedTime,
                    style = ChronoTypography.heroClock.copy(
                        fontSize = timeFontSize,
                        lineHeight = timeFontSize * 1.08f,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("pomodoro_timer_display")
                )
            }

            AnimatedVisibility(
                visible = canEditDuration,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.76f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "轻触调时长",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
internal fun PomodoroCycleDotsIndicator(
    completedInCycle: Int,
    totalRounds: Int,
    isBreak: Boolean,
    isLongBreak: Boolean,
    isRunning: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val activeRoundIndex = completedInCycle.coerceIn(0, (totalRounds - 1).coerceAtLeast(0))

    Row(
        modifier = modifier.testTag("pomodoro_cycle_indicator"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until totalRounds) {
            val isCompletedDot = i < completedInCycle
            val isCurrentDot = !isBreak && i == activeRoundIndex && completedInCycle < totalRounds
            val dotWidth by animateDpAsState(
                targetValue = if (isCurrentDot) 24.dp else 7.dp,
                animationSpec = CampusMotion.expressiveSpatial(),
                label = "cycle_dot_width_$i"
            )
            val dotColor by animateColorAsState(
                targetValue = when {
                    isCompletedDot -> accentColor
                    isCurrentDot && isRunning -> accentColor.copy(alpha = 0.88f)
                    isCurrentDot -> accentColor.copy(alpha = 0.36f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = CampusMotion.effectsDefault(),
                label = "cycle_dot_color_$i"
            )
            Box(
                modifier = Modifier
                    .height(7.dp)
                    .width(dotWidth)
                    .clip(CircleShape)
                    .background(dotColor)
                    .testTag("pomodoro_cycle_dot_$i")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomDurationBottomSheet(
    initialMinutes: Int,
    accentColor: Color,
    onDismiss: () -> Unit,
    onConfirmMinutes: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderValue by remember(initialMinutes) {
        mutableFloatStateOf(initialMinutes.coerceIn(5, 120).toFloat())
    }
    val selectedMinutes = sliderValue.roundToInt().coerceIn(5, 120)
    val quickOptions = remember {
        listOf(
            25 to "25m",
            45 to "45m",
            60 to "60m",
            90 to "90m+"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "自定义专注时长",
                style = EmphasizedTypography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "支持 5 ~ 120 分钟自由设定",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = CampusShapeTokens.largeIncreased
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "$selectedMinutes",
                        style = ChronoTypography.heroClock.copy(fontSize = 48.sp, lineHeight = 52.sp),
                        color = accentColor,
                        modifier = Modifier.testTag("custom_duration_value_text")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "分钟",
                        style = EmphasizedTypography.titleMedium,
                        color = accentColor,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Fine-tune nudge pills (48.dp touch target)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(-5, -1, +1, +5).forEach { delta ->
                    val label = if (delta > 0) "+${delta}m" else "${delta}m"
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = CampusDepth.hairlineBorder(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                sliderValue = (selectedMinutes + delta).coerceIn(5, 120).toFloat()
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = label,
                                style = ChronoTypography.telemetryPill,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = 5f..120f,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pomodoro_custom_duration_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("05m", "60m", "120m").forEach { mark ->
                    Text(
                        text = mark,
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickOptions.forEach { (mins, label) ->
                    val isSelected = if (mins == 90) selectedMinutes >= 90 else selectedMinutes == mins
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = if (isSelected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (isSelected) {
                            BorderStroke(1.25.dp, accentColor.copy(alpha = 0.55f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                sliderValue = if (mins == 90 && selectedMinutes == 90) {
                                    120f
                                } else {
                                    mins.toFloat()
                                }
                            }
                            .testTag("custom_duration_preset_$mins")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = label,
                                style = ChronoTypography.telemetryPill,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AtelierOutlinedButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConfirmMinutes(selectedMinutes)
                    },
                    modifier = Modifier
                        .weight(1.45f)
                        .heightIn(min = 48.dp)
                        .testTag("pomodoro_custom_duration_confirm"),
                    shape = CampusShapeTokens.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text(
                        text = "应用 $selectedMinutes 分钟",
                        style = EmphasizedTypography.labelLarge
                    )
                }
            }
        }
    }
}
