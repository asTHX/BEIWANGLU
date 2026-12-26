package com.example.ui.pomodoro

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MemoItem
import com.example.system.AmbientSoundPreset
import com.example.system.PomodoroEngineState
import com.example.system.PomodoroPhase
import com.example.system.PomodoroTimerMode
import com.example.ui.components.CampusHaptic
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.atelierPressScale
import com.example.ui.components.campusPressable
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalReducedMotion

@Composable
fun PomodoroScreen(
    uncompletedMemos: List<MemoItem>,
    engineState: PomodoroEngineState,
    onSelectMode: (PomodoroTimerMode) -> Unit,
    onSelectPhase: (PomodoroPhase) -> Unit,
    onSetCustomFocusMinutes: (Int) -> Unit,
    onSetAutoStartBreak: (Boolean) -> Unit,
    onSetStrictMode: (Boolean) -> Unit,
    onToggleAmbient: (Boolean) -> Unit,
    onSelectAmbientPreset: (AmbientSoundPreset) -> Unit,
    onImportLocalAudio: (Uri) -> Unit,
    onSelectLocalAudioTrack: (String) -> Unit,
    onRenameLocalAudioTrack: (String, String) -> Unit,
    onDeleteLocalAudioTrack: (String) -> Unit,
    onToggleSyncAmbientWithTimer: (Boolean) -> Unit,
    onSetAmbientVolume: (Float) -> Unit,
    onBindMemo: (MemoItem?) -> Unit,
    onToggleStartPause: () -> Unit,
    onReset: () -> Unit,
    onAbandonWithReason: (String) -> Unit,
    onAddFiveMinutes: () -> Unit,
    onSkipBreak: () -> Unit,
    onFinishEarly: () -> Unit,
    onOpenFocusAnalytics: () -> Unit,
    onEnterImmersiveClock: () -> Unit,
    onCompleteBoundMemo: (MemoItem) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val extendedColors = LocalExtendedColors.current

    var showCustomDurationSheet by rememberSaveable { mutableStateOf(false) }
    var showAmbientSoundSheet by rememberSaveable { mutableStateOf(false) }
    var showTaskBindingSheet by rememberSaveable { mutableStateOf(false) }
    var showPreferencesSheet by rememberSaveable { mutableStateOf(false) }
    var showAbandonDialog by rememberSaveable { mutableStateOf(false) }

    val isDarkSurface = CampusDepth.isDarkTheme()
    val isShortBreak = engineState.timerMode == PomodoroTimerMode.COUNTDOWN &&
        engineState.currentPhase == PomodoroPhase.SHORT_BREAK
    val isLongBreak = engineState.timerMode == PomodoroTimerMode.COUNTDOWN &&
        engineState.currentPhase == PomodoroPhase.LONG_BREAK

    val targetRingPrimary = when {
        isShortBreak -> extendedColors.success
        isLongBreak -> extendedColors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val targetRingSecondary = when {
        isShortBreak -> extendedColors.success.copy(alpha = 0.72f)
        isLongBreak -> extendedColors.warning.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.tertiary
    }

    val ringPrimaryColor by animateColorAsState(
        targetValue = targetRingPrimary,
        animationSpec = CampusMotion.effectsSlow(),
        label = "pomodoro_ring_primary"
    )
    val ringSecondaryColor by animateColorAsState(
        targetValue = targetRingSecondary,
        animationSpec = CampusMotion.effectsSlow(),
        label = "pomodoro_ring_secondary"
    )
    val trackColor = if (engineState.isBreakActive) {
        ringPrimaryColor.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val primaryButtonFg = when {
        isShortBreak -> extendedColors.onSuccess
        isLongBreak -> extendedColors.onWarning
        ringPrimaryColor == MaterialTheme.colorScheme.primary -> MaterialTheme.colorScheme.onPrimary
        ringPrimaryColor.luminance() > 0.52f -> Color(0xFF1A1714)
        else -> Color.White
    }

    // Sanctuary atmosphere deepens gently when focus is actively running
    val atmosphereIntensity by animateFloatAsState(
        targetValue = if (engineState.isRunning) 1f else 0.50f,
        animationSpec = CampusMotion.effectsSlow(),
        label = "pomodoro_sanctuary_atmosphere"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (size.width > 0f && size.height > 0f) {
                    val peakAlpha = (if (isDarkSurface) 0.19f else 0.105f) * atmosphereIntensity
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ringPrimaryColor.copy(alpha = peakAlpha),
                                ringSecondaryColor.copy(alpha = peakAlpha * 0.36f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.42f),
                            radius = size.maxDimension * 0.66f
                        )
                    )
                }
            }
            .testTag("pomodoro_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Control Header (Auto-hides mode/presets cleanly during active focus)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Telemetry Summary Pill -> Opens Focus Analytics Bento Center
                AnimatedVisibility(
                    visible = !engineState.isRunning,
                    enter = CampusMotion.panelExpandEnter(reducedMotion),
                    exit = CampusMotion.panelShrinkExit(reducedMotion)
                ) {
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CampusShapeTokens.pill)
                            .campusPressable(
                                pressedScale = 0.98f,
                                haptic = CampusHaptic.LIGHT_CLICK,
                                role = Role.Button,
                                onClick = onOpenFocusAnalytics
                            )
                            .testTag("pomodoro_stats_summary_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ringPrimaryColor)
                            )
                            Text(
                                text = "今日 ${engineState.completedPomodoros} 轮 · ${engineState.totalFocusMinutes} 分钟",
                                style = ChronoTypography.telemetryPill,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "查看专注统计",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Quiet Sanctuary Live Eyebrow shown ONLY while actively running
                AnimatedVisibility(
                    visible = engineState.isRunning,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(160))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        LiveBreathingDot(color = ringPrimaryColor, size = 6.dp)
                        Text(
                            text = when {
                                engineState.isBreakActive -> "休整片刻"
                                engineState.timerMode == PomodoroTimerMode.STOPWATCH -> "心流正计时"
                                else -> "沉浸专注中"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ringPrimaryColor
                        )
                    }
                }

                // Immersive auto-hide of Mode Toggle & Preset Duration Bar while timer is actively running
                AnimatedVisibility(
                    visible = !engineState.isRunning,
                    enter = CampusMotion.panelExpandEnter(reducedMotion),
                    exit = CampusMotion.panelShrinkExit(reducedMotion)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PomodoroModeToggle(
                            currentMode = engineState.timerMode,
                            accentColor = ringPrimaryColor,
                            onSelectMode = onSelectMode,
                            modifier = Modifier.widthIn(max = 360.dp)
                        )

                        AnimatedVisibility(
                            visible = engineState.timerMode == PomodoroTimerMode.COUNTDOWN,
                            enter = CampusMotion.panelExpandEnter(reducedMotion),
                            exit = CampusMotion.panelShrinkExit(reducedMotion)
                        ) {
                            val presetItems = listOf(
                                PomodoroPhase.FOCUS_25 to "25m",
                                PomodoroPhase.DEEP_45 to "45m",
                                PomodoroPhase.SHORT_BREAK to "5m",
                                PomodoroPhase.LONG_BREAK to "15m"
                            )
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                presetItems.forEach { (phase, label) ->
                                    val selected = engineState.currentPhase == phase
                                    val chipBg by animateColorAsState(
                                        targetValue = if (selected) {
                                            ringPrimaryColor.copy(alpha = 0.16f)
                                        } else {
                                            CampusDepth.editorialCardContainer()
                                        },
                                        animationSpec = CampusMotion.effectsFast(),
                                        label = "preset_bg_${phase.name}"
                                    )
                                    val chipFg by animateColorAsState(
                                        targetValue = if (selected) {
                                            ringPrimaryColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        animationSpec = CampusMotion.effectsFast(),
                                        label = "preset_fg_${phase.name}"
                                    )
                                    Surface(
                                        shape = CampusShapeTokens.pill,
                                        color = chipBg,
                                        border = CampusDepth.hairlineBorder(
                                            highlightColor = if (selected) ringPrimaryColor.copy(alpha = 0.52f) else null
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(CampusShapeTokens.pill)
                                            .clickable(role = Role.RadioButton) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectPhase(phase)
                                            }
                                            .testTag("pomodoro_phase_${phase.name}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = ChronoTypography.telemetryPill,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = chipFg,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Center Sanctuary Stage: Bound Task Capsule + Swiss Chronograph Dial + Cycle Dots
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                val boundMemo = engineState.boundMemo
                Surface(
                    shape = CampusShapeTokens.pill,
                    color = if (boundMemo != null) {
                        ringPrimaryColor.copy(alpha = 0.13f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = CampusDepth.hairlineBorder(
                        highlightColor = if (boundMemo != null) ringPrimaryColor.copy(alpha = 0.36f) else null
                    ),
                    modifier = Modifier
                        .widthIn(max = 290.dp)
                        .heightIn(min = 48.dp)
                        .clip(CampusShapeTokens.pill)
                        .campusPressable(
                            pressedScale = 0.98f,
                            haptic = CampusHaptic.LIGHT_CLICK,
                            role = Role.Button,
                            onClick = { showTaskBindingSheet = true }
                        )
                        .testTag("pomodoro_bind_task_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        if (boundMemo != null) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ringPrimaryColor)
                            )
                        }
                        Text(
                            text = boundMemo?.title ?: "自由专注 · 关联任务",
                            style = EmphasizedTypography.labelLarge,
                            color = if (boundMemo != null) ringPrimaryColor else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "选择关联待办",
                            tint = if (boundMemo != null) ringPrimaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Swiss Chronograph 60-Tick Focus Dial
                PomodoroDialRing(
                    state = engineState,
                    ringPrimaryColor = ringPrimaryColor,
                    ringSecondaryColor = ringSecondaryColor,
                    trackColor = trackColor,
                    onTimeClick = { showCustomDurationSheet = true }
                )

                // Cycle Progress Indicator
                PomodoroCycleDotsIndicator(
                    completedInCycle = engineState.cycleCompletedCount,
                    totalRounds = engineState.cyclesPerLongBreak,
                    isBreak = engineState.isBreakActive,
                    isLongBreak = isLongBreak,
                    isRunning = engineState.isRunning,
                    accentColor = ringPrimaryColor
                )

                // Subtle single-line distraction badge only when strict mode logged distractions
                AnimatedVisibility(
                    visible = engineState.isSessionActive &&
                        engineState.strictModeEnabled &&
                        !engineState.isBreakActive &&
                        engineState.currentSessionDistractions > 0
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        shape = CampusShapeTokens.pill
                    ) {
                        Text(
                            text = "本轮已记分心 ${engineState.currentSessionDistractions} 次",
                            style = ChronoTypography.eyebrowCode,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 3. Tactile Focus Controls + Refined 3-Action Sanctuary Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val primaryBtnLabel = when {
                    engineState.isRunning && engineState.isBreakActive -> "暂停休息"
                    engineState.isRunning && engineState.timerMode == PomodoroTimerMode.STOPWATCH -> "暂停心流"
                    engineState.isRunning -> "暂停专注"
                    engineState.isSessionActive && engineState.isBreakActive -> "继续休息"
                    engineState.isSessionActive && engineState.timerMode == PomodoroTimerMode.STOPWATCH -> "继续心流"
                    engineState.isSessionActive -> "继续专注"
                    engineState.isBreakActive -> "开始休息"
                    engineState.timerMode == PomodoroTimerMode.STOPWATCH -> "进入心流"
                    else -> "开始专注"
                }

                AnimatedContent(
                    targetState = engineState.isSessionActive,
                    transitionSpec = {
                        fadeIn(tween(CampusMotion.duration(200, reducedMotion))) togetherWith
                            fadeOut(tween(CampusMotion.duration(140, reducedMotion)))
                    },
                    label = "pomodoro_controls_state"
                ) { sessionActive ->
                    if (!sessionActive) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val startBtnInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleStartPause()
                                },
                                interactionSource = startBtnInteraction,
                                shape = CampusShapeTokens.pill,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ringPrimaryColor,
                                    contentColor = primaryButtonFg
                                ),
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = if (isDarkSurface) 0.dp else 2.dp
                                ),
                                contentPadding = PaddingValues(horizontal = 40.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .widthIn(min = 216.dp)
                                    .heightIn(min = 56.dp)
                                    .atelierPressScale(
                                        interactionSource = startBtnInteraction,
                                        pressedScale = 0.97f
                                    )
                                    .testTag("pomodoro_start_pause_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = primaryBtnLabel,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = primaryBtnLabel,
                                    style = EmphasizedTypography.titleMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 420.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val isAbandonable = engineState.hasElapsedFocusProgress
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isAbandonable) {
                                            showAbandonDialog = true
                                        } else {
                                            onReset()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .testTag("pomodoro_reset_btn"),
                                    shape = CampusShapeTokens.pill,
                                    border = CampusDepth.hairlineBorder(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = if (isAbandonable) "放弃" else "重置",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isAbandonable) "放弃" else "重置",
                                        style = EmphasizedTypography.labelLarge,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleStartPause()
                                    },
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .heightIn(min = 52.dp)
                                        .testTag("pomodoro_start_pause_btn"),
                                    shape = CampusShapeTokens.pill,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (engineState.isRunning) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            ringPrimaryColor
                                        },
                                        contentColor = if (engineState.isRunning) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            primaryButtonFg
                                        }
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (engineState.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = primaryBtnLabel,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = primaryBtnLabel,
                                        style = EmphasizedTypography.labelLarge,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                when {
                                    engineState.isBreakActive -> {
                                        OutlinedButton(
                                            onClick = onSkipBreak,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .testTag("pomodoro_skip_break_btn"),
                                            shape = CampusShapeTokens.pill,
                                            border = BorderStroke(1.2.dp, ringPrimaryColor.copy(alpha = 0.65f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ringPrimaryColor),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.SkipNext,
                                                contentDescription = "跳过休息",
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "跳过",
                                                style = EmphasizedTypography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    engineState.timerMode == PomodoroTimerMode.STOPWATCH -> {
                                        OutlinedButton(
                                            onClick = onFinishEarly,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .testTag("pomodoro_finish_flow_btn"),
                                            shape = CampusShapeTokens.pill,
                                            border = CampusDepth.hairlineBorder(),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DoneAll,
                                                contentDescription = "结束记录",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "结束",
                                                style = EmphasizedTypography.labelLarge,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    else -> {
                                        OutlinedButton(
                                            onClick = onAddFiveMinutes,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .testTag("pomodoro_add_5min_btn"),
                                            shape = CampusShapeTokens.pill,
                                            border = CampusDepth.hairlineBorder(),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = "加 5 分钟",
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "5m",
                                                style = ChronoTypography.telemetryPill,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            val showFinishCountdown = engineState.timerMode == PomodoroTimerMode.COUNTDOWN &&
                                !engineState.isBreakActive
                            val activeBoundMemo = engineState.boundMemo
                            if (showFinishCountdown || activeBoundMemo != null) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (showFinishCountdown) {
                                        TextButton(
                                            onClick = onFinishEarly,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("pomodoro_complete_early_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DoneAll,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("提前完成", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    if (activeBoundMemo != null) {
                                        TextButton(
                                            onClick = { onCompleteBoundMemo(activeBoundMemo) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("pomodoro_mark_memo_done_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = extendedColors.success,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "完成待办",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = extendedColors.success
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom 3-Action Sanctuary Tray: 声景 / 专注偏好 / 全屏翻页
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CampusDepth.editorialCardContainer(),
                    border = CampusDepth.hairlineBorder(),
                    shadowElevation = CampusDepth.cardShadowElevation(isRaised = true),
                    modifier = Modifier
                        .widthIn(max = 380.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SanctuaryDockAction(
                            icon = if (engineState.ambientEnabled) Icons.Filled.GraphicEq else Icons.Filled.VolumeOff,
                            label = if (engineState.ambientEnabled) engineState.selectedAmbience else "白噪音",
                            active = engineState.ambientEnabled,
                            showWaveform = engineState.ambientEnabled,
                            isWaveformPlaying = engineState.ambientEnabled && (engineState.isRunning || !engineState.syncAmbientWithTimer),
                            accentColor = ringPrimaryColor,
                            testTag = "pomodoro_ambience_capsule",
                            modifier = Modifier.weight(1f),
                            onClick = { showAmbientSoundSheet = true }
                        )

                        SanctuaryDockAction(
                            icon = if (engineState.strictModeEnabled) Icons.Filled.Shield else Icons.Filled.Tune,
                            label = if (engineState.strictModeEnabled) "严格模式" else "专注偏好",
                            active = engineState.strictModeEnabled,
                            accentColor = if (engineState.strictModeEnabled) {
                                MaterialTheme.colorScheme.error
                            } else {
                                ringPrimaryColor
                            },
                            testTag = "pomodoro_preferences_btn",
                            modifier = Modifier.weight(1f),
                            onClick = { showPreferencesSheet = true }
                        )

                        SanctuaryDockAction(
                            icon = Icons.Filled.Fullscreen,
                            label = "翻页时钟",
                            active = false,
                            accentColor = ringPrimaryColor,
                            testTag = "pomodoro_immersive_btn",
                            modifier = Modifier.weight(1f),
                            onClick = onEnterImmersiveClock
                        )
                    }
                }
            }
        }
    }

    if (showCustomDurationSheet) {
        CustomDurationBottomSheet(
            initialMinutes = engineState.customFocusMinutes,
            accentColor = ringPrimaryColor,
            onDismiss = { showCustomDurationSheet = false },
            onConfirmMinutes = { mins ->
                onSetCustomFocusMinutes(mins)
                showCustomDurationSheet = false
            }
        )
    }

    if (showAmbientSoundSheet) {
        AmbientSoundBottomSheet(
            ambientEnabled = engineState.ambientEnabled,
            selectedPreset = engineState.ambientPreset,
            selectedLocalAudioId = engineState.selectedLocalAudioId,
            importedTracks = engineState.importedAudioTracks,
            syncWithTimer = engineState.syncAmbientWithTimer,
            volume = engineState.ambientVolume,
            accentColor = ringPrimaryColor,
            onToggleEnabled = onToggleAmbient,
            onSelectPreset = onSelectAmbientPreset,
            onImportLocalAudio = onImportLocalAudio,
            onSelectLocalTrack = onSelectLocalAudioTrack,
            onRenameLocalTrack = onRenameLocalAudioTrack,
            onDeleteLocalTrack = onDeleteLocalAudioTrack,
            onToggleSyncWithTimer = onToggleSyncAmbientWithTimer,
            onVolumeChange = onSetAmbientVolume,
            onDismiss = { showAmbientSoundSheet = false }
        )
    }

    if (showTaskBindingSheet) {
        TaskBindingBottomSheet(
            uncompletedMemos = uncompletedMemos,
            boundMemo = engineState.boundMemo,
            accentColor = ringPrimaryColor,
            onBindMemo = onBindMemo,
            onDismiss = { showTaskBindingSheet = false }
        )
    }

    if (showPreferencesSheet) {
        FocusPreferencesBottomSheet(
            strictModeEnabled = engineState.strictModeEnabled,
            autoStartBreakEnabled = engineState.autoStartBreak,
            accentColor = ringPrimaryColor,
            onSetStrictMode = onSetStrictMode,
            onSetAutoStartBreak = onSetAutoStartBreak,
            onDismiss = { showPreferencesSheet = false }
        )
    }

    if (showAbandonDialog) {
        AbandonFocusDialog(
            onDismiss = { showAbandonDialog = false },
            onConfirmAbandon = { reason ->
                showAbandonDialog = false
                onAbandonWithReason(reason)
            }
        )
    }
}

@Composable
private fun SanctuaryDockAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    showWaveform: Boolean = false,
    isWaveformPlaying: Boolean = false,
    onClick: () -> Unit
) {
    val contentTint by animateColorAsState(
        targetValue = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = CampusMotion.effectsFast(),
        label = "sanctuary_dock_tint"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = CampusMotion.effectsFast(),
        label = "sanctuary_dock_bg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .campusPressable(
                pressedScale = 0.96f,
                haptic = CampusHaptic.LIGHT_CLICK,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(badgeBg)
        ) {
            if (showWaveform) {
                LiveSoundscapeMiniBars(
                    isPlaying = isWaveformPlaying,
                    color = contentTint,
                    barWidth = 2.5.dp,
                    maxBarHeight = 14.dp
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentTint,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
