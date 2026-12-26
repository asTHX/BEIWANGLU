package com.example.ui.pomodoro

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.PomodoroTimerEngine
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierTextField
import com.example.ui.components.ChronoBadge
import com.example.ui.components.EmptyStateMotif
import com.example.ui.components.MinimalistLineArtEmptyState
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.horizontalFadingEdge
import com.example.system.atelierImeNavigationPadding
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class AnalyticsPeriod(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月")
}

/**
 * Full-screen Precision Focus Data Center ("专注统计与时间轴"):
 * - Asymmetric Bento KPI Dashboard (tabular-nums)
 * - 28-Day Focus Cadence Heatmap + 7-Day Bar Trend + Category Donut + Hourly Rhythm
 * - Reverse-chronological editorial focus timeline with offline study backfill & study briefing poster
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusAnalyticsScreen(
    allSessions: List<FocusSessionEntity>,
    availableMemos: List<MemoItem>,
    allMemos: List<MemoItem> = availableMemos,
    onAddOfflineSession: (
        taskTitle: String,
        category: String,
        memoId: String,
        startTimeMillis: Long,
        durationMinutes: Int,
        reflectionNote: String
    ) -> Unit,
    onDeleteSession: (String) -> Unit,
    onShowMessage: (String) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val extendedColors = LocalExtendedColors.current
    val reducedMotion = LocalReducedMotion.current
    var backSwipeProgress by remember { mutableFloatStateOf(0f) }

    PredictiveBackHandler { backEvents ->
        try {
            backEvents.collect { event ->
                backSwipeProgress = if (reducedMotion) 0f else event.progress.coerceIn(0f, 1f)
            }
            onBack()
        } catch (_: CancellationException) {
            backSwipeProgress = 0f
        }
    }

    val todayStartMs = remember { normalizeDayStart(System.currentTimeMillis()) }
    var selectedPeriod by rememberSaveable { mutableStateOf(AnalyticsPeriod.WEEK) }
    var selectedDayStartMs by rememberSaveable { mutableLongStateOf(todayStartMs) }
    var showBackfillSheet by rememberSaveable { mutableStateOf(false) }
    var showBriefingDialog by rememberSaveable { mutableStateOf(false) }

    // 1. Period range & KPI aggregations
    val (periodStartMs, periodEndMs, periodTitle) = remember(selectedPeriod, selectedDayStartMs) {
        computePeriodBounds(selectedPeriod, selectedDayStartMs)
    }

    val periodSessions = remember(allSessions, periodStartMs, periodEndMs) {
        allSessions.filter { it.endTimeMillis in periodStartMs until periodEndMs }
    }
    val periodEffectiveFocus = remember(periodSessions) {
        periodSessions.filter {
            it.status == PomodoroTimerEngine.STATUS_COMPLETED ||
                it.status == PomodoroTimerEngine.STATUS_EARLY_FINISHED
        }
    }
    val periodFullCompleted = remember(periodSessions) {
        periodSessions.filter {
            it.status == PomodoroTimerEngine.STATUS_COMPLETED &&
                (it.plannedMinutes <= 0 || it.actualMinutes >= it.plannedMinutes)
        }
    }
    val totalMinutesInPeriod = remember(periodEffectiveFocus) {
        periodEffectiveFocus.sumOf { it.actualMinutes.coerceAtLeast(0) }
    }
    val totalDistractionsInPeriod = remember(periodSessions) {
        periodSessions.sumOf { it.distractionCount.coerceAtLeast(0) }
    }
    val completedRounds = periodFullCompleted.size
    val totalInitiated = periodSessions.size
    val earlyOrAbandonedCount = (totalInitiated - completedRounds).coerceAtLeast(0)
    val successRatio = if (totalInitiated > 0) {
        (completedRounds.toFloat() / totalInitiated.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val successRateText = if (totalInitiated > 0) {
        "${(successRatio * 100f).roundToInt()}%"
    } else {
        "--"
    }
    val completedTodosCountInPeriod = remember(allMemos, periodStartMs, periodEndMs) {
        allMemos.count { memo ->
            if (!memo.isCompleted) return@count false
            val refMs = memo.updatedAt?.toDate()?.time
                ?: memo.deadlineMillis.takeIf { it > 0L }
                ?: memo.createdAt?.toDate()?.time
                ?: 0L
            refMs in periodStartMs until periodEndMs
        }
    }

    // 2. 28-Day (4 aligned Monday-Sunday weeks) Focus Heatmap buckets
    val heatmapDays = remember(allSessions, selectedDayStartMs, todayStartMs) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = todayStartMs
            firstDayOfWeek = Calendar.MONDAY
        }
        val daysFromMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val currentWeekMonday = normalizeDayStart(todayStartMs - daysFromMonday * DAY_MS)
        val startMonday = currentWeekMonday - 21L * DAY_MS

        val dayMinutesMap = HashMap<Long, Int>()
        allSessions.forEach { session ->
            if (session.status == PomodoroTimerEngine.STATUS_COMPLETED ||
                session.status == PomodoroTimerEngine.STATUS_EARLY_FINISHED
            ) {
                val dayKey = normalizeDayStart(session.endTimeMillis)
                if (dayKey >= startMonday) {
                    dayMinutesMap[dayKey] = (dayMinutesMap[dayKey] ?: 0) + session.actualMinutes.coerceAtLeast(0)
                }
            }
        }

        (0 until 28).map { offset ->
            val dayMs = startMonday + offset * DAY_MS
            FocusHeatDayBucket(
                dayStartMillis = dayMs,
                minutes = dayMinutesMap[dayMs] ?: 0,
                isSelected = dayMs == selectedDayStartMs,
                isToday = dayMs == todayStartMs
            )
        }
    }

    // 3. Last 7 days bar buckets
    val last7DayBuckets = remember(allSessions, selectedDayStartMs, todayStartMs) {
        val dateFmt = SimpleDateFormat("M/d", Locale.CHINA)
        val weekNames = arrayOf("日", "一", "二", "三", "四", "五", "六")
        val endAnchor = maxOf(selectedDayStartMs, todayStartMs).let {
            if (selectedDayStartMs < todayStartMs - 6 * DAY_MS) selectedDayStartMs else todayStartMs
        }
        (6 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = endAnchor
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val start = normalizeDayStart(cal.timeInMillis)
            val end = start + DAY_MS
            val mins = allSessions
                .filter {
                    (it.status == PomodoroTimerEngine.STATUS_COMPLETED ||
                        it.status == PomodoroTimerEngine.STATUS_EARLY_FINISHED) &&
                        it.endTimeMillis in start until end
                }
                .sumOf { it.actualMinutes.coerceAtLeast(0) }
            val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
            DayBarBucket(
                dayStartMillis = start,
                dateLabel = dateFmt.format(Date(start)),
                weekdayLabel = "周${weekNames[dow.coerceIn(0, 6)]}",
                minutes = mins,
                isSelected = start == selectedDayStartMs,
                isToday = start == todayStartMs
            )
        }
    }

    // 4. Category slices (current period + cumulative all-time)
    val allTimeEffectiveFocus = remember(allSessions) {
        allSessions.filter {
            it.status == PomodoroTimerEngine.STATUS_COMPLETED ||
                it.status == PomodoroTimerEngine.STATUS_EARLY_FINISHED
        }
    }
    val allTimeTotalMinutes = remember(allTimeEffectiveFocus) {
        allTimeEffectiveFocus.sumOf { it.actualMinutes.coerceAtLeast(0) }
    }
    val categorySlices = remember(periodEffectiveFocus, totalMinutesInPeriod) {
        buildCategorySlices(periodEffectiveFocus, totalMinutesInPeriod)
    }
    val allTimeCategorySlices = remember(allTimeEffectiveFocus, allTimeTotalMinutes) {
        buildCategorySlices(allTimeEffectiveFocus, allTimeTotalMinutes)
    }

    // 5. Hourly distribution
    val hourlySlots = remember(periodEffectiveFocus) {
        val bucketMinutes = IntArray(8)
        val cal = Calendar.getInstance()
        periodEffectiveFocus.forEach { session ->
            val refMs = if (session.startTimeMillis > 0L) session.startTimeMillis else session.endTimeMillis
            cal.timeInMillis = refMs
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            val idx = hour / 3
            bucketMinutes[idx] += session.actualMinutes.coerceAtLeast(0)
        }
        val shortLabels = listOf("00", "03", "06", "09", "12", "15", "18", "21")
        val rangeLabels = listOf(
            "00:00 - 03:00",
            "03:00 - 06:00",
            "06:00 - 09:00",
            "09:00 - 12:00",
            "12:00 - 15:00",
            "15:00 - 18:00",
            "18:00 - 21:00",
            "21:00 - 24:00"
        )
        (0 until 8).map { i ->
            HourlySlotBucket(
                shortLabel = shortLabels[i],
                rangeLabel = rangeLabels[i],
                minutes = bucketMinutes[i]
            )
        }
    }

    // 6. Selected day focus timeline
    val timelineSessions = remember(allSessions, selectedDayStartMs) {
        val dayEnd = selectedDayStartMs + DAY_MS
        allSessions
            .filter { it.endTimeMillis in selectedDayStartMs until dayEnd }
            .sortedByDescending { it.endTimeMillis }
    }
    val selectedDateDisplay = remember(selectedDayStartMs, todayStartMs) {
        val fmt = SimpleDateFormat("M月d日", Locale.CHINA).format(Date(selectedDayStartMs))
        if (selectedDayStartMs == todayStartMs) "今日（$fmt）" else fmt
    }

    val backScale = 1f - (backSwipeProgress * 0.08f)
    val backCornerRadius = (backSwipeProgress * 28f).dp

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = backScale
                scaleY = backScale
                shape = RoundedCornerShape(backCornerRadius)
                clip = backSwipeProgress > 0.01f
            }
            .testTag("focus_analytics_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                windowInsets = com.example.system.atelierTopBarWindowInsets(),
                modifier = Modifier.atelierHorizonGlow(intensity = 0.55f, fadeToBottom = true),
                title = {
                    Text(
                        text = "学情统计与时间轴",
                        style = EmphasizedTypography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("analytics_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回番茄专注"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showBriefingDialog = true },
                        modifier = Modifier.testTag("analytics_share_briefing_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "分享学情简报",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    TextButton(
                        onClick = { showBackfillSheet = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("analytics_backfill_top_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "补录自习",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = CampusSpacing.lg, vertical = CampusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section A: Precision Instrument Bento Overview Deck
            item(key = "analytics_period_and_kpis") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Sculptural Period Tray (按日 / 按周 / 按月)
                        Surface(
                            shape = CampusShapeTokens.pill,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AnalyticsPeriod.entries.forEach { period ->
                                    val selected = selectedPeriod == period
                                    val pillBg by animateColorAsState(
                                        targetValue = if (selected) CampusDepth.editorialCardContainer() else Color.Transparent,
                                        animationSpec = CampusMotion.effectsFast(),
                                        label = "analytics_period_bg_${period.name}"
                                    )
                                    val pillFg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        animationSpec = CampusMotion.effectsFast(),
                                        label = "analytics_period_fg_${period.name}"
                                    )
                                    Surface(
                                        shape = CampusShapeTokens.pill,
                                        color = pillBg,
                                        border = if (selected) CampusDepth.hairlineBorder(emphasis = true) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(CampusShapeTokens.pill)
                                            .clickable(role = Role.Tab) {
                                                if (!selected) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedPeriod = period
                                                }
                                            }
                                            .testTag("analytics_period_${period.name}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = "按${period.label}",
                                                style = if (selected) EmphasizedTypography.labelLarge else MaterialTheme.typography.labelLarge,
                                                color = pillFg,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Date Stepper Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    selectedDayStartMs = shiftPeriodAnchor(selectedPeriod, selectedDayStartMs, -1)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "上一周期",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = periodTitle,
                                    style = ChronoTypography.telemetryPill.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (selectedDayStartMs != todayStartMs) {
                                    ChronoBadge(
                                        text = "回今天",
                                        onClick = { selectedDayStartMs = todayStartMs }
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val next = shiftPeriodAnchor(selectedPeriod, selectedDayStartMs, +1)
                                    selectedDayStartMs = next.coerceAtMost(todayStartMs)
                                },
                                enabled = selectedDayStartMs < todayStartMs
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "下一周期",
                                    tint = if (selectedDayStartMs < todayStartMs) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    }
                                )
                            }
                        }

                        // Asymmetric Bento KPI Grid: Hero Duration Tile + 2 Balanced Precision Sub-Tiles
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Top Hero Focus Minutes Bento Tile (borderless M3E tonal elevation)
                            Surface(
                                shape = CampusShapeTokens.largeIncreased,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "累计专注",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (totalMinutesInPeriod >= 60) {
                                            ChronoBadge(
                                                text = formatHoursCaption(totalMinutesInPeriod),
                                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AnimatedContent(
                                            targetState = totalMinutesInPeriod,
                                            transitionSpec = {
                                                if (reducedMotion) {
                                                    fadeIn(tween(80)) togetherWith fadeOut(tween(80))
                                                } else {
                                                    val dir = if (targetState >= initialState) 1 else -1
                                                    (slideInVertically(tween(180)) { dir * it / 2 } + fadeIn(tween(180)))
                                                        .togetherWith(slideOutVertically(tween(180)) { -dir * it / 2 } + fadeOut(tween(140)))
                                                }
                                            },
                                            label = "analytics_total_minutes_odometer"
                                        ) { animatedMinutes ->
                                            Text(
                                                text = "$animatedMinutes",
                                                style = ChronoTypography.heroClock.copy(
                                                    fontSize = 42.sp,
                                                    lineHeight = 46.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = (-0.5).sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "分钟",
                                            style = EmphasizedTypography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 6.dp)
                                        )
                                    }
                                    Text(
                                        text = when {
                                            totalInitiated <= 0 -> "尚未记录专注时长"
                                            totalDistractionsInPeriod > 0 ->
                                                "有效专注 ${periodEffectiveFocus.size} 次 · 含 $totalDistractionsInPeriod 次分心提醒"
                                            else -> "有效专注 ${periodEffectiveFocus.size} 次 · 完整达成 $completedRounds 轮"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Lower 2-Column Bento Sub-Tiles
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BentoMetricSubTile(
                                    eyebrow = "轮次",
                                    title = "完成轮次",
                                    value = "$completedRounds",
                                    unit = "轮",
                                    subtitle = "共发起 $totalInitiated 次",
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                BentoMetricSubTile(
                                    eyebrow = "完成率",
                                    title = "专注成功率",
                                    value = successRateText,
                                    unit = "",
                                    subtitle = when {
                                        totalInitiated <= 0 -> "等待首轮记录"
                                        totalDistractionsInPeriod > 0 -> "含 $totalDistractionsInPeriod 次分心提醒"
                                        earlyOrAbandonedCount > 0 -> "未满时长 $earlyOrAbandonedCount 次"
                                        else -> "零中断自律"
                                    },
                                    accentColor = if (totalDistractionsInPeriod > 0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        extendedColors.success
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Chart 0: 28-Day Focus Cadence Heatmap
            item(key = "analytics_focus_heatmap") {
                FocusActivityHeatmapCard(
                    days = heatmapDays,
                    onSelectDay = { dayStart -> selectedDayStartMs = dayStart }
                )
            }

            // Chart 1: Last 7 Days Bar Chart
            item(key = "analytics_7day_bar") {
                Last7DaysBarChartCard(
                    buckets = last7DayBuckets,
                    onSelectDay = { dayStart -> selectedDayStartMs = dayStart }
                )
            }

            // Chart 2A: M3E Category Investment Horizontal Bars (本周期 / 累计)
            item(key = "analytics_category_investment_bars") {
                CategoryInvestmentBarsCard(
                    periodSlices = categorySlices,
                    periodTotalMinutes = totalMinutesInPeriod,
                    periodLabel = periodTitle,
                    allTimeSlices = allTimeCategorySlices,
                    allTimeTotalMinutes = allTimeTotalMinutes
                )
            }

            // Chart 2B: Task Category Breakdown Donut Chart
            item(key = "analytics_category_donut") {
                CategoryDonutChartCard(
                    slices = categorySlices,
                    totalMinutes = totalMinutesInPeriod,
                    periodLabel = periodTitle
                )
            }

            // Chart 3: Hourly Peak Focus Distribution
            item(key = "analytics_hourly_efficiency") {
                HourlyEfficiencyChartCard(slots = hourlySlots)
            }

            // Section C: Editorial Focus Timeline
            item(key = "analytics_timeline_section") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analytics_timeline_card"),
                    shape = MaterialTheme.shapes.large,
                    color = CampusDepth.editorialCardContainer(),
                    border = CampusDepth.hairlineBorder(),
                    shadowElevation = CampusDepth.cardShadowElevation(),
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier.padding(CampusSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(CampusSpacing.md)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$selectedDateDisplay · 专注时间轴",
                                style = EmphasizedTypography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (timelineSessions.isNotEmpty()) {
                                ChronoBadge(
                                    text = "${timelineSessions.size} 条",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (timelineSessions.isEmpty()) {
                            MinimalistLineArtEmptyState(
                                motif = EmptyStateMotif.TIMELINE,
                                title = "当日尚无专注记录",
                                verticalPadding = 24.dp
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                timelineSessions.forEachIndexed { idx, session ->
                                    FocusTimelineRowItem(
                                        session = session,
                                        isLast = idx == timelineSessions.lastIndex,
                                        onDelete = { onDeleteSession(session.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "analytics_bottom_spacer") {
                Spacer(modifier = Modifier.height(36.dp))
            }
        }
    }

    if (showBackfillSheet) {
        BackfillOfflineStudyBottomSheet(
            selectedDayStartMs = selectedDayStartMs,
            availableMemos = availableMemos,
            onDismiss = { showBackfillSheet = false },
            onConfirm = { title, category, memoId, startMs, durationMins, note ->
                onAddOfflineSession(title, category, memoId, startMs, durationMins, note)
                showBackfillSheet = false
            }
        )
    }

    if (showBriefingDialog) {
        val periodLabelText = when (selectedPeriod) {
            AnalyticsPeriod.DAY -> "今日复盘"
            AnalyticsPeriod.WEEK -> "本周学情"
            AnalyticsPeriod.MONTH -> "本月总结"
        }
        val academicWeekText = remember(selectedPeriod, selectedDayStartMs, periodStartMs, periodEndMs) {
            when (selectedPeriod) {
                AnalyticsPeriod.DAY -> CampusAcademicHelper.formatAcademicWeekBadge(context, selectedDayStartMs)
                AnalyticsPeriod.WEEK -> "第 ${CampusAcademicHelper.getAcademicWeekNumber(context, periodStartMs)} 周"
                AnalyticsPeriod.MONTH -> {
                    val startW = CampusAcademicHelper.getAcademicWeekNumber(context, periodStartMs)
                    val endW = CampusAcademicHelper.getAcademicWeekNumber(context, (periodEndMs - 1000L).coerceAtLeast(periodStartMs))
                    if (startW == endW) "第 $startW 周" else "第 $startW ~ $endW 周"
                }
            }
        }
        val latestSessionEndTimeText = remember(periodEffectiveFocus) {
            val latest = periodEffectiveFocus.maxByOrNull { it.endTimeMillis } ?: return@remember null
            SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(latest.endTimeMillis))
        }
        FocusBriefingPreviewDialog(
            briefing = FocusBriefingData(
                periodLabel = periodLabelText,
                dateRangeText = periodTitle,
                academicWeekText = academicWeekText,
                totalMinutes = totalMinutesInPeriod,
                completedRounds = completedRounds,
                completedTodosCount = completedTodosCountInPeriod,
                topCategories = categorySlices.take(3),
                effectiveSessionCount = periodEffectiveFocus.size,
                latestSessionEndTimeText = latestSessionEndTimeText
            ),
            onShowMessage = onShowMessage,
            onDismiss = { showBriefingDialog = false }
        )
    }
}

@Composable
private fun BentoMetricSubTile(
    eyebrow: String,
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = CampusDepth.hairlineBorder()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = eyebrow,
                style = ChronoTypography.eyebrowCode.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = value,
                    style = ChronoTypography.countdownValue.copy(fontSize = 24.sp),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
            Text(
                text = "$title · $subtitle",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FocusTimelineRowItem(
    session: FocusSessionEntity,
    isLast: Boolean,
    onDelete: () -> Unit
) {
    val isAbandoned = session.status == PomodoroTimerEngine.STATUS_ABANDONED
    val isEarlyFinished = session.status == PomodoroTimerEngine.STATUS_EARLY_FINISHED ||
        (session.status == PomodoroTimerEngine.STATUS_COMPLETED &&
            session.plannedMinutes > 0 &&
            session.actualMinutes < session.plannedMinutes)
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }
    val startText = timeFmt.format(Date(session.startTimeMillis.coerceAtLeast(0L)))
    val endText = timeFmt.format(Date(session.endTimeMillis.coerceAtLeast(0L)))
    val modeBadge = when (session.timerMode) {
        PomodoroTimerEngine.MODE_STOPWATCH -> "心流"
        PomodoroTimerEngine.MODE_MANUAL -> "补录"
        else -> "倒计时"
    }
    val dotColor = when {
        isAbandoned -> MaterialTheme.colorScheme.error
        isEarlyFinished -> LocalExtendedColors.current.warning
        else -> MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Timeline rail node + connector line
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .height(64.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                )
            }
        }

        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.medium,
            color = if (isAbandoned) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = CampusDepth.hairlineBorder(
                highlightColor = if (isAbandoned) MaterialTheme.colorScheme.error.copy(alpha = 0.35f) else null
            )
        ) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "$startText – $endText",
                            style = ChronoTypography.telemetryPill,
                            color = dotColor
                        )
                        Surface(
                            color = dotColor.copy(alpha = 0.14f),
                            shape = CampusShapeTokens.pill
                        ) {
                            Text(
                                text = when {
                                    isAbandoned -> "放弃 ${session.actualMinutes}m"
                                    isEarlyFinished -> "提前结束 ${session.actualMinutes}/${session.plannedMinutes}m"
                                    else -> "+${session.actualMinutes}m"
                                },
                                style = ChronoTypography.eyebrowCode,
                                color = dotColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = CampusDepth.editorialCardContainer(),
                            shape = CampusShapeTokens.pill
                        ) {
                            Text(
                                text = modeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "删除此记录",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = "[${session.category}] ${session.taskTitle}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if ((isAbandoned || isEarlyFinished) && session.abandonReason.isNotBlank()) {
                    Text(
                        text = if (isAbandoned) "放弃原因：${session.abandonReason}" else session.abandonReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = dotColor
                    )
                }

                if (session.reflectionNote.isNotBlank()) {
                    Text(
                        text = "复盘：${session.reflectionNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (session.distractionCount > 0) {
                    Text(
                        text = "严格模式分心：${session.distractionCount} 次",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BackfillOfflineStudyBottomSheet(
    selectedDayStartMs: Long,
    availableMemos: List<MemoItem>,
    onDismiss: () -> Unit,
    onConfirm: (
        taskTitle: String,
        category: String,
        memoId: String,
        startTimeMillis: Long,
        durationMinutes: Int,
        reflectionNote: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val categories = remember(availableMemos) {
        val base = listOf("个人", "工作", "课程作业", "考试复习", "科研实验", "社团活动", "自由自习")
        val extra = availableMemos.mapNotNull { it.category.trim().takeIf(String::isNotEmpty) }
        (base + extra).distinct()
    }
    val quickDurations = remember { listOf(25, 45, 60, 90, 120) }

    var selectedMemoId by rememberSaveable { mutableStateOf("") }
    var titleInput by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("自由自习") }
    var startHour by rememberSaveable { mutableIntStateOf(14) }
    var startMinute by rememberSaveable { mutableIntStateOf(0) }
    var durationSlider by rememberSaveable { mutableFloatStateOf(45f) }
    var reflectionInput by rememberSaveable { mutableStateOf("") }

    val durationMinutes = durationSlider.roundToInt().coerceIn(10, 240)
    val dateLabel = remember(selectedDayStartMs) {
        SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(Date(selectedDayStartMs))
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
                .atelierImeNavigationPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "补录线下自习记录",
                    style = EmphasizedTypography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "日期：$dateLabel · 自动同步计入热力图与时间轴",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (availableMemos.isNotEmpty()) {
                Text(
                    text = "关联待办事项（选填）",
                    style = EmphasizedTypography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackfillSelectPill(
                        label = "不关联",
                        selected = selectedMemoId.isEmpty(),
                        onClick = { selectedMemoId = "" }
                    )
                    availableMemos.take(12).forEach { memo ->
                        BackfillSelectPill(
                            label = memo.title,
                            selected = selectedMemoId == memo.id,
                            onClick = {
                                selectedMemoId = memo.id
                                titleInput = memo.title
                                selectedCategory = memo.category.ifBlank { "自由自习" }
                            }
                        )
                    }
                }
            }

            AtelierTextField(
                value = titleInput,
                onValueChange = { titleInput = it.take(100) },
                placeholder = "自习内容标题（例如：图书馆刷线性代数习题）",
                modifier = Modifier.testTag("backfill_title_input")
            )

            Text(
                text = "任务分类",
                style = EmphasizedTypography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    BackfillSelectPill(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat }
                    )
                }
            }

            // Start time card (M3E flat Level-2 tonal block)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = CampusShapeTokens.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "开始时间",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "%02d:%02d".format(startHour, startMinute),
                            style = ChronoTypography.countdownValue,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalFadingEdge()
                            .horizontalScroll(rememberScrollState())
                            .padding(end = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(9 to 0, 14 to 0, 19 to 30, 21 to 0).forEach { (h, m) ->
                            BackfillSelectPill(
                                label = "%02d:%02d".format(h, m),
                                selected = startHour == h && startMinute == m,
                                onClick = {
                                    startHour = h
                                    startMinute = m
                                }
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BackfillSelectPill(
                            label = "-1 小时",
                            selected = false,
                            onClick = { startHour = (startHour + 23) % 24 }
                        )
                        BackfillSelectPill(
                            label = "+1 小时",
                            selected = false,
                            onClick = { startHour = (startHour + 1) % 24 }
                        )
                        BackfillSelectPill(
                            label = "+15 分",
                            selected = false,
                            onClick = {
                                val next = startMinute + 15
                                if (next >= 60) {
                                    startMinute = 0
                                    startHour = (startHour + 1) % 24
                                } else {
                                    startMinute = next
                                }
                            }
                        )
                    }
                }
            }

            // Duration slider + presets
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = CampusShapeTokens.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "实际专注时长",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$durationMinutes 分钟",
                            style = ChronoTypography.telemetryPill,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = durationSlider,
                        onValueChange = { durationSlider = it },
                        valueRange = 10f..240f
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalFadingEdge()
                            .horizontalScroll(rememberScrollState())
                            .padding(end = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickDurations.forEach { mins ->
                            BackfillSelectPill(
                                label = "${mins}m",
                                selected = durationMinutes == mins,
                                onClick = { durationSlider = mins.toFloat() }
                            )
                        }
                    }
                }
            }

            AtelierTextField(
                value = reflectionInput,
                onValueChange = { reflectionInput = it.take(160) },
                placeholder = "复盘笔记（选填）",
                singleLine = false,
                minLines = 2,
                maxLines = 2
            )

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
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = selectedDayStartMs
                            set(Calendar.HOUR_OF_DAY, startHour)
                            set(Calendar.MINUTE, startMinute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        onConfirm(
                            titleInput.trim().ifEmpty { "线下专注自习" },
                            selectedCategory,
                            selectedMemoId,
                            cal.timeInMillis,
                            durationMinutes,
                            reflectionInput
                        )
                    },
                    shape = CampusShapeTokens.pill,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("backfill_confirm_btn")
                ) {
                    Text(
                        text = "确认补录 ${durationMinutes}m",
                        style = EmphasizedTypography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun BackfillSelectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = CampusDepth.hairlineBorder(
            highlightColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else null
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CampusShapeTokens.pill)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = ChronoTypography.telemetryPill,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private const val DAY_MS = 24L * 60L * 60L * 1000L

private fun normalizeDayStart(millis: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun computePeriodBounds(period: AnalyticsPeriod, anchorDayStartMs: Long): Triple<Long, Long, String> {
    val cal = Calendar.getInstance().apply { timeInMillis = anchorDayStartMs }
    return when (period) {
        AnalyticsPeriod.DAY -> {
            val start = normalizeDayStart(cal.timeInMillis)
            val title = SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(Date(start))
            Triple(start, start + DAY_MS, title)
        }
        AnalyticsPeriod.WEEK -> {
            cal.firstDayOfWeek = Calendar.MONDAY
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
            val diffToMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
            cal.add(Calendar.DAY_OF_YEAR, diffToMonday)
            val start = normalizeDayStart(cal.timeInMillis)
            val end = start + 7L * DAY_MS
            val fmt = SimpleDateFormat("M/d", Locale.CHINA)
            val title = "${fmt.format(Date(start))} – ${fmt.format(Date(end - 1000L))}"
            Triple(start, end, title)
        }
        AnalyticsPeriod.MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            val start = normalizeDayStart(cal.timeInMillis)
            cal.add(Calendar.MONTH, 1)
            val end = normalizeDayStart(cal.timeInMillis)
            val title = SimpleDateFormat("yyyy年M月", Locale.CHINA).format(Date(start))
            Triple(start, end, title)
        }
    }
}

private fun shiftPeriodAnchor(period: AnalyticsPeriod, anchorDayStartMs: Long, delta: Int): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = anchorDayStartMs }
    when (period) {
        AnalyticsPeriod.DAY -> cal.add(Calendar.DAY_OF_YEAR, delta)
        AnalyticsPeriod.WEEK -> cal.add(Calendar.WEEK_OF_YEAR, delta)
        AnalyticsPeriod.MONTH -> cal.add(Calendar.MONTH, delta)
    }
    return normalizeDayStart(cal.timeInMillis)
}

private fun formatHoursCaption(minutes: Int): String {
    if (minutes <= 0) return "0h 00m"
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h %02dm".format(m) else "${minutes} 分钟"
}

private fun mapCategoryToAnalyticsBucket(category: String): String {
    val norm = category.trim()
    return if (norm.isEmpty() || norm == "自由专注" || norm == "自由自习") {
        "自由自习"
    } else {
        norm
    }
}

private fun buildCategorySlices(
    sessions: List<FocusSessionEntity>,
    totalMinutes: Int
): List<CategorySlice> {
    if (totalMinutes <= 0) return emptyList()
    val presetColors = mapOf(
        "课程作业" to Color(0xFF337357),
        "作业" to Color(0xFF337357),
        "考试复习" to Color(0xFFC26B35),
        "复习" to Color(0xFFC26B35),
        "个人" to Color(0xFF2D6C8E),
        "工作" to Color(0xFF9B4E5F),
        "科研实验" to Color(0xFF3D6896),
        "科研" to Color(0xFF3D6896),
        "社团活动" to Color(0xFF7A5C8C),
        "社团" to Color(0xFF7A5C8C),
        "自由自习" to Color(0xFF2F8488)
    )
    val fallbackColors = listOf(
        Color(0xFF6B5876),
        Color(0xFF2A7E73),
        Color(0xFFB85A42),
        Color(0xFF3B688C),
        Color(0xFF5B8A72)
    )
    val grouped = linkedMapOf<String, Int>()
    sessions.forEach { s ->
        val bucket = mapCategoryToAnalyticsBucket(s.category)
        grouped[bucket] = (grouped[bucket] ?: 0) + s.actualMinutes.coerceAtLeast(0)
    }
    return grouped.entries
        .filter { it.value > 0 }
        .sortedByDescending { it.value }
        .map { (label, mins) ->
            val sliceColor = presetColors[label]
                ?: fallbackColors[kotlin.math.abs(label.hashCode()) % fallbackColors.size]
            CategorySlice(
                label = label,
                minutes = mins,
                ratio = mins.toFloat() / totalMinutes.toFloat(),
                color = sliceColor
            )
        }
}
