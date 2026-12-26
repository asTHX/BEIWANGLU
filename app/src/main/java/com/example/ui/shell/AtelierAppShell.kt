package com.example.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainNavTab
import com.example.system.atelierTopBarWindowInsets
import com.example.ui.components.ChronoBadge
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.atelierPressScale
import com.example.ui.pomodoro.PomodoroViewModel
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val ATELIER_TAB_TRANSITION_MS = 200

internal fun MainNavTab.atelierTestTag(): String = when (this) {
    MainNavTab.HOME -> "nav_tab_home"
    MainNavTab.CALENDAR -> "nav_tab_calendar"
    MainNavTab.POMODORO -> "nav_tab_pomodoro"
    MainNavTab.ASSISTANT -> "nav_tab_assistant"
}

internal fun MainNavTab.atelierShortLabel(): String = when (this) {
    MainNavTab.HOME -> "清单"
    MainNavTab.CALENDAR -> "日历"
    MainNavTab.POMODORO -> "专注"
    MainNavTab.ASSISTANT -> "工坊"
}

internal fun MainNavTab.atelierEditorialTitle(): String = when (this) {
    MainNavTab.HOME -> "学途备忘录"
    MainNavTab.CALENDAR -> "教学周历"
    MainNavTab.POMODORO -> "深度专注"
    MainNavTab.ASSISTANT -> "效率工坊"
}

internal fun MainNavTab.atelierIcon(selected: Boolean): ImageVector = when (this) {
    MainNavTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    MainNavTab.CALENDAR -> if (selected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
    MainNavTab.POMODORO -> if (selected) Icons.Filled.Timer else Icons.Outlined.Timer
    MainNavTab.ASSISTANT -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
}

/**
 * Chrono-Paper Atelier Editorial Command Header:
 * - Replaces the stock Material TopAppBar with a spacious, tactile editorial masthead.
 * - Features a subtle theme-reactive horizon glow, monospace academic week/date stamp,
 *   isolated live Pomodoro telemetry pill (zero parent recomposition on 1Hz ticks),
 *   and a hairline-rimmed Action Pill Cluster.
 */
@Composable
fun AtelierEditorialHeader(
    currentTab: MainNavTab,
    currentAcademicWeekBadge: String,
    currentTimeMillis: Long,
    isHomeSearchExpanded: Boolean,
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    showSettingsSheet: Boolean,
    pomodoroViewModel: PomodoroViewModel,
    onSearchQueryChange: (String) -> Unit,
    onExpandSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    onOpenPalette: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWeekCalibrate: () -> Unit,
    onJumpToPomodoro: () -> Unit,
    hideActionCluster: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val showInlineSearch = currentTab == MainNavTab.HOME && isHomeSearchExpanded

    val shortMonthDay = remember(currentTimeMillis) {
        val formatter = SimpleDateFormat("MM.dd", Locale.CHINA)
        formatter.format(Date(currentTimeMillis))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .atelierHorizonGlow(intensity = 0.9f, fadeToBottom = true)
            .windowInsetsPadding(atelierTopBarWindowInsets())
    ) {
        AnimatedContent(
            targetState = showInlineSearch,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    fadeIn(tween(150, easing = CampusMotion.EaseOutCubic)) togetherWith
                        fadeOut(tween(90, easing = CampusMotion.EaseInQuick))
                }
            },
            label = "atelier_header_mode",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AtelierDimens.ScreenHorizontalPadding, vertical = 4.dp)
        ) { searching ->
            if (searching) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AtelierDimens.TopBarMinHeight)
                ) {
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = CampusDepth.hairlineBorder(emphasis = true),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "搜索备忘、课程或内容...",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester)
                                        .testTag("search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = "清空搜索",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = onCancelSearch,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cancel_search_btn")
                    ) {
                        Text(
                            text = "取消",
                            style = EmphasizedTypography.labelLarge
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AtelierDimens.TopBarMinHeight)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        HeaderTelemetryEyebrow(
                            currentTab = currentTab,
                            currentAcademicWeekBadge = currentAcademicWeekBadge,
                            shortMonthDay = shortMonthDay,
                            pomodoroViewModel = pomodoroViewModel,
                            onOpenWeekCalibrate = onOpenWeekCalibrate,
                            onJumpToPomodoro = onJumpToPomodoro
                        )

                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                    val spec = tween<Float>(
                                        durationMillis = ATELIER_TAB_TRANSITION_MS,
                                        easing = CampusMotion.EaseOutCubic
                                    )
                                    val offsetSpec = tween<androidx.compose.ui.unit.IntOffset>(
                                        durationMillis = ATELIER_TAB_TRANSITION_MS,
                                        easing = CampusMotion.EaseOutCubic
                                    )
                                    (fadeIn(spec) + slideInHorizontally(offsetSpec) { width ->
                                        dir * (width / 5).coerceIn(24, 72)
                                    }) togetherWith (fadeOut(spec) + slideOutHorizontally(offsetSpec) { width ->
                                        -dir * (width / 5).coerceIn(24, 72)
                                    })
                                }
                            },
                            label = "atelier_header_title"
                        ) { tab ->
                            val isHomeMasthead = tab == MainNavTab.HOME
                            Text(
                                text = tab.atelierEditorialTitle(),
                                style = if (isHomeMasthead) {
                                    MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        lineHeight = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.2.sp
                                    )
                                } else {
                                    EmphasizedTypography.headlineSmall
                                },
                                color = if (isHomeMasthead) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Sculpted Action Pill Cluster (gently fades out when Pomodoro focus timer is actively running)
                    AnimatedVisibility(
                        visible = !hideActionCluster,
                        enter = fadeIn(tween(CampusMotion.duration(220, reducedMotion))) +
                            expandHorizontally(CampusMotion.dockMorphSpring()),
                        exit = fadeOut(tween(CampusMotion.duration(180, reducedMotion))) +
                            shrinkHorizontally(CampusMotion.dockMorphSpring())
                    ) {
                        Surface(
                            shape = CampusShapeTokens.actionCluster,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AtelierDimens.TopBarActionSpacing),
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .animateContentSize(CampusMotion.dockMorphSpring())
                            ) {
                                AnimatedVisibility(
                                    visible = currentTab == MainNavTab.HOME,
                                    enter = fadeIn(tween(CampusMotion.duration(110, reducedMotion))) +
                                        expandHorizontally(CampusMotion.dockMorphSpring()),
                                    exit = fadeOut(tween(CampusMotion.duration(80, reducedMotion))) +
                                        shrinkHorizontally(CampusMotion.dockMorphSpring())
                                ) {
                                    IconButton(
                                        onClick = onExpandSearch,
                                        modifier = Modifier.testTag("top_bar_search_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = "搜索备忘",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onOpenPalette,
                                    modifier = Modifier.testTag("palette_picker_top_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Palette,
                                        contentDescription = "主题配色与深浅模式",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("top_bar_settings_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showSettingsSheet) Icons.Filled.Settings else Icons.Outlined.Settings,
                                        contentDescription = "个性化与设置菜单",
                                        tint = if (showSettingsSheet) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated telemetry eyebrow child Composable:
 * Collects [PomodoroViewModel.uiState] strictly inside its own narrow scope so 1Hz timer ticks
 * NEVER recompose the parent header, Scaffold, or active content tab.
 */
@Composable
private fun HeaderTelemetryEyebrow(
    currentTab: MainNavTab,
    currentAcademicWeekBadge: String,
    shortMonthDay: String,
    pomodoroViewModel: PomodoroViewModel,
    onOpenWeekCalibrate: () -> Unit,
    onJumpToPomodoro: () -> Unit
) {
    val pomodoroState by pomodoroViewModel.uiState.collectAsStateWithLifecycle()
    val showLivePomodoroPill = (pomodoroState.isRunning || pomodoroState.isSessionActive) &&
        currentTab != MainNavTab.POMODORO

    if (showLivePomodoroPill) {
        val totalSec = pomodoroState.displaySeconds.coerceAtLeast(0)
        val minutes = totalSec / 60
        val seconds = totalSec % 60
        val clockLabel = String.format(Locale.US, "%02d:%02d", minutes, seconds)
        val prefix = if (pomodoroState.isBreakActive) "休息中" else "专注中"
        ChronoBadge(
            text = "$prefix · $clockLabel",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            showLiveDot = pomodoroState.isRunning,
            dotColor = MaterialTheme.colorScheme.primary,
            onClick = onJumpToPomodoro,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("header_live_pomodoro_pill")
        )
    } else {
        val cleanWeek = remember(currentAcademicWeekBadge) {
            currentAcademicWeekBadge.substringBefore("·").trim().ifBlank { currentAcademicWeekBadge }
        }
        val stamp = if (currentTab == MainNavTab.HOME) {
            cleanWeek
        } else {
            "$cleanWeek · $shortMonthDay"
        }
        val reducedMotion = LocalReducedMotion.current
        val displayStamp = if (currentTab == MainNavTab.CALENDAR) "$stamp · 校准周次" else stamp
        if (currentTab == MainNavTab.CALENDAR) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CampusShapeTokens.extraSmall)
                    .clickable(role = Role.Button, onClick = onOpenWeekCalibrate)
                    .padding(vertical = 2.dp)
            ) {
                AnimatedContent(
                    targetState = displayStamp,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (slideInVertically(tween(180)) { -it / 2 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(tween(150)) { it / 2 } + fadeOut(tween(150)))
                        }
                    },
                    label = "header_week_odometer"
                ) { textValue ->
                    Text(
                        text = textValue,
                        style = ChronoTypography.eyebrowCode.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            AnimatedContent(
                targetState = displayStamp,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                    } else {
                        (slideInVertically(tween(180)) { -it / 2 } + fadeIn(tween(180))) togetherWith
                            (slideOutVertically(tween(150)) { it / 2 } + fadeOut(tween(150)))
                    }
                },
                label = "header_week_odometer_static"
            ) { textValue ->
                Text(
                    text = textValue,
                    style = ChronoTypography.eyebrowCode.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Chrono-Paper Atelier Sculptural Floating Capsule Navigation Dock + Detached Thumb Quick-Add Button
 * for Compact screens (<600.dp).
 *
 * Rendered in `Scaffold(bottomBar = ...)` so all business screens automatically receive safe
 * bottom inset padding with zero list occlusion and full gesture-bar clearance.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AtelierFloatingDockBar(
    currentTab: MainNavTab,
    pomodoroViewModel: PomodoroViewModel,
    onSelectTab: (MainNavTab) -> Unit,
    onNewMemo: () -> Unit,
    onOpenAiAssistant: () -> Unit = {},
    onOpenFabQuickTools: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hapticFeedback = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val dragUpThresholdPx = remember(density) { with(density) { 36.dp.toPx() } }
    val surfaceFade = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        surfaceFade.copy(alpha = 0f),
                        surfaceFade.copy(alpha = 0.88f),
                        surfaceFade
                    )
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
        ) {
            // Left/Center Floating Capsule Dock (elevated tonal tier + 0.5dp rim in dark mode)
            val isDarkDock = CampusDepth.isDarkTheme()
            Surface(
                shape = CampusShapeTokens.floatingDock,
                color = if (isDarkDock) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (isDarkDock) {
                    BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
                } else {
                    null
                },
                shadowElevation = CampusDepth.dockShadowElevation(),
                tonalElevation = 0.dp,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    MainNavTab.entries.forEach { tab ->
                        val isSelected = currentTab == tab
                        val tabColorSpec = tween<Color>(
                            durationMillis = CampusMotion.duration(ATELIER_TAB_TRANSITION_MS, reducedMotion),
                            easing = CampusMotion.EaseOutCubic
                        )
                        val pillContainerColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tabColorSpec,
                            label = "dock_pill_bg_${tab.name}"
                        )
                        val pillContentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tabColorSpec,
                            label = "dock_pill_fg_${tab.name}"
                        )
                        val interactionSource = remember(tab) { MutableInteractionSource() }

                        Surface(
                            shape = CircleShape,
                            color = pillContainerColor,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = tab.label
                                    selected = isSelected
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!isSelected) {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelectTab(tab)
                                    }
                                )
                                .testTag(tab.atelierTestTag())
                        ) {
                                val tabSizeSpec = tween<androidx.compose.ui.unit.IntSize>(
                                    durationMillis = CampusMotion.duration(ATELIER_TAB_TRANSITION_MS, reducedMotion),
                                    easing = CampusMotion.EaseOutCubic
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(
                                        horizontal = if (isSelected) 16.dp else 12.dp,
                                        vertical = 11.dp
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        Icon(
                                            imageVector = tab.atelierIcon(isSelected),
                                            contentDescription = null,
                                            tint = pillContentColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        if (tab == MainNavTab.POMODORO && !isSelected) {
                                            PomodoroDockLiveDot(pomodoroViewModel = pomodoroViewModel)
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isSelected,
                                        enter = fadeIn(
                                            tween(
                                                durationMillis = CampusMotion.duration(ATELIER_TAB_TRANSITION_MS, reducedMotion),
                                                easing = CampusMotion.EaseOutCubic
                                            )
                                        ) + expandHorizontally(
                                            animationSpec = tabSizeSpec,
                                            expandFrom = Alignment.Start
                                        ),
                                        exit = fadeOut(
                                            tween(
                                                durationMillis = CampusMotion.duration(ATELIER_TAB_TRANSITION_MS, reducedMotion),
                                                easing = CampusMotion.EaseOutCubic
                                            )
                                        ) + shrinkHorizontally(
                                            animationSpec = tabSizeSpec,
                                            shrinkTowards = Alignment.Start
                                        )
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = tab.atelierShortLabel(),
                                                style = EmphasizedTypography.labelLarge,
                                                color = pillContentColor,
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
            }

            // Right Detached Thumb Quick-Add Button (glides smoothly in lockstep with dock width)
            val fabSizeSpec = tween<androidx.compose.ui.unit.IntSize>(
                durationMillis = CampusMotion.duration(ATELIER_TAB_TRANSITION_MS, reducedMotion),
                easing = CampusMotion.EaseOutCubic
            )
            AnimatedVisibility(
                visible = currentTab == MainNavTab.HOME,
                enter = expandHorizontally(
                    animationSpec = fabSizeSpec,
                    expandFrom = Alignment.Start
                ) + fadeIn(
                    tween(
                        durationMillis = CampusMotion.duration(180, reducedMotion),
                        easing = CampusMotion.EaseOutCubic
                    )
                ),
                exit = shrinkHorizontally(
                    animationSpec = fabSizeSpec,
                    shrinkTowards = Alignment.Start
                ) + fadeOut(
                    tween(
                        durationMillis = CampusMotion.duration(150, reducedMotion),
                        easing = CampusMotion.EaseOutCubic
                    )
                )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(10.dp))
                    val fabInteractionSource = remember { MutableInteractionSource() }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)),
                        shadowElevation = CampusDepth.floatingShadowElevation(),
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .size(58.dp)
                            .atelierPressScale(
                                interactionSource = fabInteractionSource,
                                pressedScale = 0.96f
                            )
                            .clip(CircleShape)
                            .semantics {
                                contentDescription = "新建备忘，长按或上滑打开快捷工具与 AI 助手"
                            }
                            .pointerInput(dragUpThresholdPx, onOpenFabQuickTools) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial
                                    )
                                    val startY = down.position.y
                                    var triggered = false
                                    while (true) {
                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val dragUpDistance = startY - change.position.y
                                        if (!triggered && dragUpDistance > dragUpThresholdPx) {
                                            triggered = true
                                            event.changes.forEach { it.consume() }
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onOpenFabQuickTools()
                                            break
                                        }
                                    }
                                }
                            }
                            .combinedClickable(
                                interactionSource = fabInteractionSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClickLabel = "新建备忘",
                                onLongClickLabel = "打开 AI 助手",
                                onClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNewMemo()
                                },
                                onLongClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenAiAssistant()
                                }
                            )
                            .testTag("add_memo_fab")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated live breathing indicator for the Pomodoro dock tab so 1Hz ticks never recompose the Dock.
 */
@Composable
private fun PomodoroDockLiveDot(
    pomodoroViewModel: PomodoroViewModel
) {
    val state by pomodoroViewModel.uiState.collectAsStateWithLifecycle()
    if (state.isRunning) {
        LiveBreathingDot(
            color = MaterialTheme.colorScheme.primary,
            size = 5.5.dp
        )
    }
}

/**
 * Adaptive Chrono-Paper Atelier NavigationRail for Medium / Expanded screens (>=600.dp):
 * surfaceContainerLow rail with crisp hairline vertical divider and sculptural circular FAB.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AtelierNavigationRail(
    currentTab: MainNavTab,
    onSelectTab: (MainNavTab) -> Unit,
    onNewMemo: () -> Unit,
    onOpenAiAssistant: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val hapticFeedback = LocalHapticFeedback.current
    Row(modifier = modifier.fillMaxHeight()) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            windowInsets = NavigationRailDefaults.windowInsets,
            header = {
                Spacer(modifier = Modifier.height(10.dp))
                val railFabInteractionSource = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = CampusDepth.cardShadowElevation(isRaised = true),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = "新建备忘，长按打开 AI 助手"
                        }
                        .combinedClickable(
                            interactionSource = railFabInteractionSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClickLabel = "新建备忘",
                            onLongClickLabel = "打开 AI 助手",
                            onClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNewMemo()
                            },
                            onLongClick = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                onOpenAiAssistant()
                            }
                        )
                        .testTag("add_memo_fab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        ) {
            MainNavTab.entries.forEach { tab ->
                val isSelected = currentTab == tab
                NavigationRailItem(
                    selected = isSelected,
                    onClick = {
                        if (!isSelected) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelectTab(tab)
                    },
                    icon = {
                        Icon(
                            imageVector = tab.atelierIcon(isSelected),
                            contentDescription = tab.label
                        )
                    },
                    label = {
                        Text(
                            text = tab.atelierShortLabel(),
                            style = if (isSelected) EmphasizedTypography.labelMedium else MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(tab.atelierTestTag())
                )
            }
        }
        VerticalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    }
}
