package com.example

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.ui.assistant.KeepAliveAndAiScreen
import com.example.ui.calendar.CalendarScreen
import com.example.ui.home.HomeScreen
import com.example.ui.pomodoro.BoundMemoFocusCompletionBar
import com.example.ui.pomodoro.FocusAnalyticsScreen
import com.example.ui.pomodoro.FocusSessionSummaryDialog
import com.example.ui.pomodoro.ImmersiveFocusClockOverlay
import com.example.ui.pomodoro.PomodoroScreen
import com.example.ui.pomodoro.StrictModeDistractionDialog
import com.example.ui.settings.AppPreferencesState
import com.example.ui.shell.ATELIER_TAB_TRANSITION_MS
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.LocalTabVisible
import com.example.ui.pomodoro.PomodoroViewModel
import com.example.ui.viewmodel.MemoViewModel

/**
 * Keeps visited tab trees warm in memory while running synchronized directional enter/exit
 * transitions (200ms EaseOutCubic, 28dp horizontal shift + clean 0..1 opacity cross-dissolve):
 * - Zero cold recomposition & zero LazyList/Pager scroll-state loss when revisiting tabs.
 * - Exiting tab animates smoothly out on the GPU before collapsing to layout(0, 0) so there
 *   is never an abrupt snap, blank flash, or semi-transparent ghost frame.
 * - Honors [reducedMotion] with an instant 0ms cut.
 */
@Composable
internal fun KeepAliveTabSlot(
    isSelected: Boolean,
    transitionDirection: Int,
    animateFirstAppear: Boolean,
    reducedMotion: Boolean,
    content: @Composable () -> Unit
) {
    val visibilityProgress = remember {
        Animatable(if ((isSelected && !animateFirstAppear) || (isSelected && reducedMotion)) 1f else 0f)
    }
    var isExiting by remember { mutableStateOf(false) }
    var hasBeenSelected by remember { mutableStateOf(isSelected) }
    var latchedDirection by remember { mutableIntStateOf(transitionDirection) }
    val latestDirection by rememberUpdatedState(transitionDirection)

    LaunchedEffect(isSelected, reducedMotion) {
        if (isSelected) {
            hasBeenSelected = true
            isExiting = false
            latchedDirection = latestDirection
            if (reducedMotion) {
                visibilityProgress.snapTo(1f)
            } else if (visibilityProgress.value < 0.999f) {
                visibilityProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = ATELIER_TAB_TRANSITION_MS,
                        easing = CampusMotion.EaseOutCubic
                    )
                )
            }
        } else {
            if (reducedMotion || !hasBeenSelected) {
                isExiting = false
                visibilityProgress.snapTo(0f)
            } else {
                isExiting = true
                latchedDirection = latestDirection
                visibilityProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = ATELIER_TAB_TRANSITION_MS,
                        easing = CampusMotion.EaseOutCubic
                    )
                )
                isExiting = false
            }
        }
    }

    val slideDistancePx = with(LocalDensity.current) { 28.dp.toPx() }
    val shouldPlace = isSelected || isExiting || visibilityProgress.value > 0.001f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isSelected) 1f else 0f)
            .layout { measurable, constraints ->
                if (!shouldPlace) {
                    layout(0, 0) {}
                } else {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            }
            .graphicsLayer {
                val p = visibilityProgress.value.coerceIn(0f, 1f)
                alpha = p
                translationX = if (reducedMotion) {
                    0f
                } else if (isSelected) {
                    (1f - p) * slideDistancePx * latchedDirection
                } else {
                    -(1f - p) * slideDistancePx * latchedDirection
                }
            }
            .background(MaterialTheme.colorScheme.surface)
    ) {
        CompositionLocalProvider(LocalTabVisible provides isSelected) {
            content()
        }
    }
}

@Composable
internal fun HomeTabContainer(
    allMemos: List<MemoItem>,
    categories: List<CategoryTag>,
    searchQuery: String,
    currentTimeMillis: Long,
    appPreferences: AppPreferencesState,
    viewModel: MemoViewModel,
    context: Context,
    onEditMemo: (MemoItem) -> Unit,
    onStartPomodoroForMemo: (MemoItem) -> Unit,
    onCreateTodayMemo: () -> Unit,
    showNotificationDeniedBanner: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
    onDismissNotificationBanner: () -> Unit = {}
) {
    val filteredMemos by viewModel.filteredMemos.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val homeDerivedState by viewModel.homeDerivedState.collectAsStateWithLifecycle()

    val onToggleComplete = remember(viewModel, context) {
        { memo: MemoItem -> viewModel.toggleCompletion(context, memo) }
    }
    val onDeleteMemo = remember(viewModel, context) {
        { memo: MemoItem -> viewModel.deleteMemo(context, memo) }
    }
    val onSeedSampleMemos = remember(viewModel, context) {
        { viewModel.seedSampleCampusMemosIfNeeded(context) }
    }
    val onPostponeOneDay = remember(viewModel, context) {
        { memo: MemoItem -> viewModel.postponeMemoOneDay(context, memo) }
    }
    val onPostponeByHours = remember(viewModel, context) {
        { memo: MemoItem, hours: Int -> viewModel.postponeMemoByHours(context, memo, hours) }
    }
    val onPostponeToCustomDeadline = remember(viewModel, context) {
        { memo: MemoItem, newDeadline: Long ->
            viewModel.postponeMemoToCustomDeadline(context, memo, newDeadline)
        }
    }
    val onPostponeAllOverdue = remember(viewModel, context) {
        { overdueList: List<MemoItem> -> viewModel.postponeAllOverdueMemos(context, overdueList) }
    }
    val onBatchComplete = remember(viewModel, context) {
        { memos: List<MemoItem> -> viewModel.batchCompleteMemos(context, memos) }
    }
    val onBatchPostponeOneDay = remember(viewModel, context) {
        { memos: List<MemoItem> -> viewModel.batchPostponeMemosOneDay(context, memos) }
    }
    val onBatchDelete = remember(viewModel, context) {
        { memos: List<MemoItem> -> viewModel.batchDeleteMemos(context, memos) }
    }

    HomeScreen(
        allMemos = allMemos,
        filteredMemos = filteredMemos,
        categories = categories,
        searchQuery = searchQuery,
        selectedCategory = selectedCategory,
        statusFilter = statusFilter,
        currentTimeMillis = currentTimeMillis,
        showCountdownBanner = appPreferences.showHomeRadarCard,
        showTodayTodoCard = appPreferences.showTodayTodoCardOnHome,
        showOverdueRescueBanner = appPreferences.showOverdueRescueBannerOnHome,
        compactCardMode = appPreferences.compactCardMode,
        collapseMilestonesByDefault = appPreferences.collapseHomeMilestonesByDefault,
        confirmBeforeComplete = appPreferences.confirmBeforeComplete,
        eveningDigestHour = appPreferences.eveningDigestHour,
        eveningDigestMinute = appPreferences.eveningDigestMinute,
        memoSortOrder = appPreferences.memoSortOrder,
        precomputedHomeState = homeDerivedState,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSelectCategory = viewModel::selectCategory,
        onSelectStatusFilter = viewModel::selectStatusFilter,
        onAddCustomCategory = viewModel::addCustomCategory,
        onDeleteCategory = viewModel::deleteCategory,
        onToggleComplete = onToggleComplete,
        onTogglePin = viewModel::togglePinToNotification,
        onDeleteMemo = onDeleteMemo,
        onEditMemo = onEditMemo,
        onSeedSampleMemos = onSeedSampleMemos,
        onStartPomodoroForMemo = onStartPomodoroForMemo,
        onCreateTodayMemo = onCreateTodayMemo,
        onPostponeOneDay = onPostponeOneDay,
        onPostponeByHours = onPostponeByHours,
        onPostponeToCustomDeadline = onPostponeToCustomDeadline,
        onPostponeAllOverdue = onPostponeAllOverdue,
        onBatchComplete = onBatchComplete,
        onBatchPostponeOneDay = onBatchPostponeOneDay,
        onBatchDelete = onBatchDelete,
        showNotificationDeniedBanner = showNotificationDeniedBanner,
        onOpenNotificationSettings = onOpenNotificationSettings,
        onDismissNotificationBanner = onDismissNotificationBanner
    )
}

@Composable
internal fun CalendarTabContainer(
    allMemos: List<MemoItem>,
    currentTimeMillis: Long,
    academicWeekVersion: Int,
    compactCardMode: Boolean,
    viewModel: MemoViewModel,
    context: Context,
    onCreateMemoAtDate: (Long) -> Unit,
    onCreateMemoAtSlot: (Long) -> Unit,
    onEditMemo: (MemoItem) -> Unit,
    onStartPomodoroForMemo: (MemoItem) -> Unit
) {
    val calendarViewMode by viewModel.calendarViewMode.collectAsStateWithLifecycle()
    val selectedDateMillis by viewModel.selectedDateMillis.collectAsStateWithLifecycle()

    val onToggleComplete = remember(viewModel, context) {
        { memo: MemoItem -> viewModel.toggleCompletion(context, memo) }
    }
    val onDeleteMemo = remember(viewModel, context) {
        { memo: MemoItem -> viewModel.deleteMemo(context, memo) }
    }
    val onPostponeOneDay = remember(viewModel, context) {
        { memo: MemoItem -> viewModel.postponeMemoOneDay(context, memo) }
    }
    val onPostponeByHours = remember(viewModel, context) {
        { memo: MemoItem, hours: Int -> viewModel.postponeMemoByHours(context, memo, hours) }
    }
    val onPostponeToCustomDeadline = remember(viewModel, context) {
        { memo: MemoItem, newDeadline: Long ->
            viewModel.postponeMemoToCustomDeadline(context, memo, newDeadline)
        }
    }

    CalendarScreen(
        allMemos = allMemos,
        viewMode = calendarViewMode,
        selectedDateMillis = selectedDateMillis,
        currentTimeMillis = currentTimeMillis,
        academicWeekVersion = academicWeekVersion,
        compactCardMode = compactCardMode,
        onViewModeChange = viewModel::setCalendarViewMode,
        onSelectDate = viewModel::selectCalendarDate,
        onCreateMemoAtDate = onCreateMemoAtDate,
        onCreateMemoAtSlot = onCreateMemoAtSlot,
        onEditMemo = onEditMemo,
        onToggleComplete = onToggleComplete,
        onTogglePin = viewModel::togglePinToNotification,
        onDeleteMemo = onDeleteMemo,
        onPostponeOneDay = onPostponeOneDay,
        onPostponeByHours = onPostponeByHours,
        onPostponeToCustomDeadline = onPostponeToCustomDeadline,
        onStartPomodoroForMemo = onStartPomodoroForMemo
    )
}

@Composable
internal fun PomodoroTabContainer(
    viewModel: MemoViewModel,
    pomodoroViewModel: PomodoroViewModel,
    context: Context,
    onOpenFocusAnalytics: () -> Unit,
    onEnterImmersiveClock: () -> Unit
) {
    val pomodoroState by pomodoroViewModel.uiState.collectAsStateWithLifecycle()
    val uncompletedMemos by viewModel.uncompletedMemos.collectAsStateWithLifecycle()

    val onSelectMode = remember(pomodoroViewModel, context) {
        { mode: com.example.system.PomodoroTimerMode -> pomodoroViewModel.setTimerMode(context, mode) }
    }
    val onSelectPhase = remember(pomodoroViewModel, context) {
        { phase: com.example.system.PomodoroPhase -> pomodoroViewModel.selectPhase(context, phase) }
    }
    val onSetCustomFocusMinutes = remember(pomodoroViewModel, context) {
        { mins: Int -> pomodoroViewModel.setCustomFocusMinutes(context, mins) }
    }
    val onSetAutoStartBreak = remember(pomodoroViewModel, context) {
        { enabled: Boolean -> pomodoroViewModel.setAutoStartBreak(context, enabled) }
    }
    val onSetStrictMode = remember(pomodoroViewModel, context) {
        { enabled: Boolean -> pomodoroViewModel.setStrictMode(context, enabled) }
    }
    val onToggleAmbient = remember(pomodoroViewModel, context) {
        { enabled: Boolean -> pomodoroViewModel.setAmbientEnabled(context, enabled) }
    }
    val onSelectAmbientPreset = remember(pomodoroViewModel, context) {
        { preset: com.example.system.AmbientSoundPreset ->
            pomodoroViewModel.selectAmbientPreset(context, preset, autoPlay = true)
        }
    }
    val onImportLocalAudio = remember(pomodoroViewModel, context) {
        { uri: android.net.Uri -> pomodoroViewModel.importLocalAudioTrack(context, uri) }
    }
    val onSelectLocalAudioTrack = remember(pomodoroViewModel, context) {
        { trackId: String -> pomodoroViewModel.selectLocalAudioTrack(context, trackId, autoPlay = true) }
    }
    val onRenameLocalAudioTrack = remember(pomodoroViewModel, context) {
        { trackId: String, title: String -> pomodoroViewModel.renameLocalAudioTrack(context, trackId, title) }
    }
    val onDeleteLocalAudioTrack = remember(pomodoroViewModel, context) {
        { trackId: String -> pomodoroViewModel.deleteLocalAudioTrack(context, trackId) }
    }
    val onToggleSyncAmbientWithTimer = remember(pomodoroViewModel, context) {
        { enabled: Boolean -> pomodoroViewModel.setSyncAmbientWithTimer(context, enabled) }
    }
    val onSetAmbientVolume = remember(pomodoroViewModel, context) {
        { vol: Float -> pomodoroViewModel.setAmbientVolume(context, vol) }
    }
    val onToggleStartPause = remember(pomodoroViewModel, context) {
        { pomodoroViewModel.toggleStartPause(context) }
    }
    val onReset = remember(pomodoroViewModel, context) {
        { pomodoroViewModel.resetTimer(context) }
    }
    val onAbandonWithReason = remember(pomodoroViewModel, context) {
        { reason: String -> pomodoroViewModel.abandonFocusWithReason(context, reason) }
    }
    val onAddFiveMinutes = remember(pomodoroViewModel, context) {
        { pomodoroViewModel.addFiveMinutes(context) }
    }
    val onSkipBreak = remember(pomodoroViewModel, context) {
        { pomodoroViewModel.skipBreak(context) }
    }
    val onFinishEarly = remember(pomodoroViewModel, context) {
        { pomodoroViewModel.finishCurrentFocusEarly(context) }
    }
    val onCompleteBoundMemo = remember(viewModel, pomodoroViewModel, context) {
        { memo: MemoItem ->
            viewModel.toggleCompletion(context, memo)
            pomodoroViewModel.bindMemoTask(null)
        }
    }

    PomodoroScreen(
        uncompletedMemos = uncompletedMemos,
        engineState = pomodoroState,
        onSelectMode = onSelectMode,
        onSelectPhase = onSelectPhase,
        onSetCustomFocusMinutes = onSetCustomFocusMinutes,
        onSetAutoStartBreak = onSetAutoStartBreak,
        onSetStrictMode = onSetStrictMode,
        onToggleAmbient = onToggleAmbient,
        onSelectAmbientPreset = onSelectAmbientPreset,
        onImportLocalAudio = onImportLocalAudio,
        onSelectLocalAudioTrack = onSelectLocalAudioTrack,
        onRenameLocalAudioTrack = onRenameLocalAudioTrack,
        onDeleteLocalAudioTrack = onDeleteLocalAudioTrack,
        onToggleSyncAmbientWithTimer = onToggleSyncAmbientWithTimer,
        onSetAmbientVolume = onSetAmbientVolume,
        onBindMemo = pomodoroViewModel::bindMemoTask,
        onToggleStartPause = onToggleStartPause,
        onReset = onReset,
        onAbandonWithReason = onAbandonWithReason,
        onAddFiveMinutes = onAddFiveMinutes,
        onSkipBreak = onSkipBreak,
        onFinishEarly = onFinishEarly,
        onOpenFocusAnalytics = onOpenFocusAnalytics,
        onEnterImmersiveClock = onEnterImmersiveClock,
        onCompleteBoundMemo = onCompleteBoundMemo
    )
}

@Composable
internal fun AssistantTabContainer(
    allMemos: List<MemoItem>,
    currentTimeMillis: Long,
    academicWeekVersion: Int,
    categories: List<CategoryTag>,
    appPreferences: AppPreferencesState,
    viewModel: MemoViewModel,
    pomodoroViewModel: PomodoroViewModel,
    context: Context,
    onSwitchToHome: () -> Unit,
    onSwitchToPomodoro: () -> Unit,
    onOpenMemo: (MemoItem) -> Unit,
    onOpenAiAssistant: () -> Unit = {},
    onOpenNoticeExtract: () -> Unit = {},
    onOpenFocusAnalytics: () -> Unit = {},
    openStageBreakdownTrigger: Int = 0,
    aiConfigRevision: Int = 0
) {
    val aiPlannerState by viewModel.aiPlannerState.collectAsStateWithLifecycle()
    val pomodoroState by pomodoroViewModel.uiState.collectAsStateWithLifecycle()

    KeepAliveAndAiScreen(
        allMemos = allMemos,
        currentTimeMillis = currentTimeMillis,
        academicWeekVersion = academicWeekVersion,
        aiPlannerState = aiPlannerState,
        categories = categories,
        onGenerateBreakdown = { goal, mode, days, template, effort ->
            viewModel.generateStudyBreakdown(
                context = context,
                goalDescription = goal,
                mode = mode,
                totalDays = days,
                template = template,
                effortIntensity = effort
            )
        },
        onAdjustSubtaskDays = viewModel::adjustSuggestedSubtaskDays,
        onToggleSubtaskSelected = viewModel::toggleSuggestedSubtaskSelected,
        onApplyCategoryToAll = viewModel::applyCategoryToAllSuggestedSubtasks,
        onRemoveSubtask = viewModel::removeSuggestedSubtask,
        onClearPlan = viewModel::clearAiPlannerState,
        onImportSubtasks = { projectTitle, subtasks ->
            viewModel.importSuggestedSubtasks(
                context = context,
                projectTitle = projectTitle,
                subtasks = subtasks,
                defaultReminderOffsetMinutes = appPreferences.defaultReminderOffsetMinutes,
                defaultReminderMode = appPreferences.defaultReminderMode,
                defaultShowInCountdown = appPreferences.defaultShowInCountdown
            )
            onSwitchToHome()
        },
        onStartQuick25mFocus = { memo ->
            pomodoroViewModel.startQuick25mFocus(context, memo)
            onSwitchToPomodoro()
        },
        onOpenMemo = onOpenMemo,
        onShowMessage = viewModel::showMessage,
        onOpenAiAssistant = onOpenAiAssistant,
        onOpenNoticeExtract = onOpenNoticeExtract,
        onOpenFocusAnalytics = onOpenFocusAnalytics,
        todayFocusMinutes = pomodoroState.totalFocusMinutes,
        openStageBreakdownTrigger = openStageBreakdownTrigger,
        aiConfigRevision = aiConfigRevision
    )
}

@Composable
internal fun BoxScope.PomodoroOverlaysHost(
    allMemos: List<MemoItem>,
    viewModel: MemoViewModel,
    pomodoroViewModel: PomodoroViewModel,
    context: Context,
    showFocusAnalytics: Boolean,
    isImmersivePomodoroOpen: Boolean,
    reducedMotion: Boolean,
    onDismissFocusAnalytics: () -> Unit,
    onExitImmersiveClock: () -> Unit
) {
    val pomodoroState by pomodoroViewModel.uiState.collectAsStateWithLifecycle()
    val uncompletedMemos by viewModel.uncompletedMemos.collectAsStateWithLifecycle()

    // Focus Data Center ("专注统计与时间轴") Full-Screen Overlay
    AnimatedVisibility(
        visible = showFocusAnalytics && !isImmersivePomodoroOpen,
        enter = CampusMotion.overlaySlideUpEnter(reducedMotion),
        exit = CampusMotion.overlaySlideDownExit(reducedMotion),
        modifier = Modifier.fillMaxSize()
    ) {
        FocusAnalyticsScreen(
            allSessions = pomodoroState.allFocusSessions,
            availableMemos = uncompletedMemos,
            allMemos = allMemos,
            onAddOfflineSession = { title, category, memoId, startMs, durationMinutes, note ->
                pomodoroViewModel.addOfflineFocusSession(
                    context = context,
                    taskTitle = title,
                    category = category,
                    memoId = memoId,
                    startTimeMillis = startMs,
                    durationMinutes = durationMinutes,
                    reflectionNote = note
                )
            },
            onDeleteSession = { sessionId ->
                pomodoroViewModel.deleteFocusSession(context, sessionId)
            },
            onShowMessage = viewModel::showMessage,
            onBack = onDismissFocusAnalytics
        )
    }

    // Full-bleed Immersive Flip-Clock Overlay (hides TopBar & BottomNav completely)
    AnimatedVisibility(
        visible = isImmersivePomodoroOpen,
        enter = CampusMotion.immersiveScaleEnter(reducedMotion),
        exit = CampusMotion.immersiveScaleExit(reducedMotion),
        modifier = Modifier.fillMaxSize()
    ) {
        ImmersiveFocusClockOverlay(
            engineState = pomodoroState,
            onToggleStartPause = { pomodoroViewModel.toggleStartPause(context) },
            onToggleAmbient = {
                pomodoroViewModel.setAmbientEnabled(context, !pomodoroState.ambientEnabled)
            },
            onSkipBreak = { pomodoroViewModel.skipBreak(context) },
            onExit = onExitImmersiveClock
        )
    }

    // Strict Mode Distraction Reminder Dialog (>5s background switch during focus)
    pomodoroState.pendingDistractionAlert?.let { alert ->
        StrictModeDistractionDialog(
            alert = alert,
            onDismiss = pomodoroViewModel::dismissDistractionAlert
        )
    }

    // Post-Session Feedback
    val activeSummary = pomodoroState.pendingSessionSummary
    val boundSummaryMemo = activeSummary?.boundMemo
    if (activeSummary != null && boundSummaryMemo == null) {
        FocusSessionSummaryDialog(
            summary = activeSummary,
            onSaveSummary = { note, memoToComplete ->
                pomodoroViewModel.saveSessionReflection(context, activeSummary.recordId, note)
                if (memoToComplete != null) {
                    viewModel.toggleCompletion(context, memoToComplete)
                    pomodoroViewModel.bindMemoTask(null)
                }
            },
            onStartNextRound = {
                pomodoroViewModel.startNextFocusRound(context)
            },
            onDismiss = pomodoroViewModel::dismissSessionSummary
        )
    }

    AnimatedVisibility(
        visible = activeSummary != null && boundSummaryMemo != null,
        enter = slideInVertically(
            animationSpec = tween(
                CampusMotion.duration(CampusMotion.Panel, reducedMotion),
                easing = CampusMotion.EaseOutCubic
            ),
            initialOffsetY = { it }
        ) + fadeIn(tween(CampusMotion.duration(CampusMotion.Standard, reducedMotion))),
        exit = slideOutVertically(
            animationSpec = tween(
                CampusMotion.duration(CampusMotion.Standard, reducedMotion),
                easing = CampusMotion.EaseInQuick
            ),
            targetOffsetY = { it }
        ) + fadeOut(tween(CampusMotion.duration(CampusMotion.Micro, reducedMotion))),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(
                horizontal = 16.dp,
                vertical = if (isImmersivePomodoroOpen || showFocusAnalytics) 20.dp else 90.dp
            )
    ) {
        if (activeSummary != null && boundSummaryMemo != null) {
            BoundMemoFocusCompletionBar(
                summary = activeSummary,
                memo = boundSummaryMemo,
                onCompleteBoundMemo = { memoToComplete ->
                    viewModel.toggleCompletion(context, memoToComplete)
                    pomodoroViewModel.bindMemoTask(null)
                    pomodoroViewModel.dismissSessionSummary()
                },
                onStartNextRound = {
                    pomodoroViewModel.startNextFocusRound(context)
                },
                onDismiss = pomodoroViewModel::dismissSessionSummary
            )
        }
    }
}
