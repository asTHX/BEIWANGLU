package com.example.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.MemoTimeEngine
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTonalButton
import com.example.ui.components.ChronoBadge
import com.example.ui.components.EmptyStateMotif
import com.example.ui.components.MinimalistLineArtEmptyState
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.home.MemoCardContent
import com.example.ui.home.MemoCompletionSafeguardDialog
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.viewmodel.CalendarViewMode
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    allMemos: List<MemoItem>,
    viewMode: CalendarViewMode,
    selectedDateMillis: Long,
    currentTimeMillis: Long,
    academicWeekVersion: Int = 0,
    compactCardMode: Boolean = false,
    onViewModeChange: (CalendarViewMode) -> Unit,
    onSelectDate: (Long) -> Unit,
    onCreateMemoAtDate: (Long) -> Unit,
    onCreateMemoAtSlot: (Long) -> Unit = onCreateMemoAtDate,
    onEditMemo: (MemoItem) -> Unit,
    onToggleComplete: (MemoItem) -> Unit,
    onTogglePin: (MemoItem) -> Unit,
    onDeleteMemo: (MemoItem) -> Unit,
    onPostponeOneDay: (MemoItem) -> Unit = {},
    onPostponeByHours: (MemoItem, Int) -> Unit = { memo, _ -> onPostponeOneDay(memo) },
    onPostponeToCustomDeadline: (MemoItem, Long) -> Unit = { _, _ -> },
    onStartPomodoroForMemo: (MemoItem) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val memosWithDeadlines = remember(allMemos) {
        allMemos.filter { it.deadlineMillis > 0L }.sortedBy { it.deadlineMillis }
    }

    val coroutineScope = rememberCoroutineScope()
    var pendingCompleteMemo by remember { mutableStateOf<MemoItem?>(null) }

    val handleCalendarToggleComplete: (MemoItem) -> Unit = { targetMemo ->
        val unchecked = if (!targetMemo.isCompleted) {
            com.example.data.model.ChecklistSafeguardParser.extractUncheckedItems(targetMemo.plainContent)
        } else {
            emptyList()
        }
        if (!targetMemo.isCompleted && unchecked.isNotEmpty()) {
            pendingCompleteMemo = targetMemo
        } else {
            onToggleComplete(targetMemo)
        }
    }

    val baseMonthCal = remember {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val baseMonthMillis = remember { baseMonthCal.timeInMillis }
    val baseMonthPage = 1200

    fun calcMonthPage(dateMs: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMs }
        val bCal = Calendar.getInstance().apply { timeInMillis = baseMonthMillis }
        val diff = (cal.get(Calendar.YEAR) - bCal.get(Calendar.YEAR)) * 12 +
            (cal.get(Calendar.MONTH) - bCal.get(Calendar.MONTH))
        return baseMonthPage + diff
    }

    val monthPagerState = rememberPagerState(
        initialPage = calcMonthPage(selectedDateMillis),
        pageCount = { 2400 }
    )

    LaunchedEffect(selectedDateMillis) {
        val targetPage = calcMonthPage(selectedDateMillis)
        if (monthPagerState.currentPage != targetPage) {
            monthPagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(monthPagerState.currentPage) {
        val page = monthPagerState.currentPage
        val pageMonthCal = Calendar.getInstance().apply {
            timeInMillis = baseMonthMillis
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, page - baseMonthPage)
        }
        val curSelCal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        if (curSelCal.get(Calendar.YEAR) != pageMonthCal.get(Calendar.YEAR) ||
            curSelCal.get(Calendar.MONTH) != pageMonthCal.get(Calendar.MONTH)
        ) {
            val maxDay = pageMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val day = curSelCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, maxDay)
            pageMonthCal.set(Calendar.DAY_OF_MONTH, day)
            onSelectDate(pageMonthCal.timeInMillis)
        }
    }

    val selectedDayMemos = remember(memosWithDeadlines, selectedDateMillis) {
        memosWithDeadlines.mapNotNull { MemoTimeEngine.projectMemoToDay(it, selectedDateMillis) }
    }

    val listState = rememberLazyListState()
    val headerFormat = remember { SimpleDateFormat("yyyy 年 MM 月", Locale.CHINA) }
    val dayDetailFormat = remember { SimpleDateFormat("MM 月 dd 日 EEEE", Locale.CHINA) }
    val selectedAcademicBadge = remember(selectedDateMillis, academicWeekVersion) {
        CampusAcademicHelper.formatAcademicWeekBadge(context, selectedDateMillis)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("calendar_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Chrono Calendar Control Deck (Period Stepper + Academic Week Stamp + View Mode Pill Bar)
        item(key = "calendar_top_bar") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CampusShapeTokens.largeIncreased,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = null,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .atelierHorizonGlow(intensity = 0.45f)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (viewMode) {
                                        CalendarViewMode.MONTH, CalendarViewMode.HEATMAP -> {
                                            coroutineScope.launch {
                                                if (monthPagerState.currentPage > 0) {
                                                    monthPagerState.animateScrollToPage(monthPagerState.currentPage - 1)
                                                }
                                            }
                                        }
                                        CalendarViewMode.WEEK -> {
                                            val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                                            cal.add(Calendar.DAY_OF_YEAR, -7)
                                            onSelectDate(cal.timeInMillis)
                                        }
                                        CalendarViewMode.DAY -> {
                                            val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                                            cal.add(Calendar.DAY_OF_YEAR, -1)
                                            onSelectDate(cal.timeInMillis)
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("calendar_prev_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "上一周期",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = headerFormat.format(Date(selectedDateMillis)),
                                    style = EmphasizedTypography.headlineSmall.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 24.sp,
                                        lineHeight = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.5).sp,
                                        fontFeatureSettings = "tnum 1, zero 0"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                ChronoBadge(
                                    text = selectedAcademicBadge,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (viewMode) {
                                        CalendarViewMode.MONTH, CalendarViewMode.HEATMAP -> {
                                            coroutineScope.launch {
                                                if (monthPagerState.currentPage < 2399) {
                                                    monthPagerState.animateScrollToPage(monthPagerState.currentPage + 1)
                                                }
                                            }
                                        }
                                        CalendarViewMode.WEEK -> {
                                            val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                                            cal.add(Calendar.DAY_OF_YEAR, 7)
                                            onSelectDate(cal.timeInMillis)
                                        }
                                        CalendarViewMode.DAY -> {
                                            val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                                            cal.add(Calendar.DAY_OF_YEAR, 1)
                                            onSelectDate(cal.timeInMillis)
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("calendar_next_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "下一周期",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        AtelierTonalButton(
                            text = "今天",
                            icon = Icons.Filled.CalendarToday,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            onClick = {
                                val nowMs = System.currentTimeMillis()
                                onSelectDate(nowMs)
                                coroutineScope.launch {
                                    if (viewMode == CalendarViewMode.MONTH || viewMode == CalendarViewMode.HEATMAP) {
                                        monthPagerState.animateScrollToPage(calcMonthPage(nowMs))
                                    }
                                }
                            }
                        )
                    }

                    // Sculptural 4-Mode Atelier Segmented Tray (Month / Heatmap / Week / Day)
                    CalendarViewModeTray(
                        viewMode = viewMode,
                        onViewModeChange = onViewModeChange
                    )
                }
            }
        }

        // 2. Calendar Body Based on Selected Mode (Month / Heatmap / Week / Day)
        item(key = "calendar_body") {
            val reducedMotion = LocalReducedMotion.current
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = { CampusMotion.panelCrossfadeScale(reducedMotion) },
                label = "calendar_view_mode_transition"
            ) { activeMode ->
                when (activeMode) {
                    CalendarViewMode.MONTH -> MonthCalendarGrid(
                        selectedDateMillis = selectedDateMillis,
                        memosWithDeadlines = memosWithDeadlines,
                        onSelectDate = onSelectDate,
                        monthPagerState = monthPagerState,
                        baseMonthMillis = baseMonthMillis,
                        baseMonthPage = baseMonthPage
                    )
                    CalendarViewMode.HEATMAP -> MonthHeatmapCalendar(
                        selectedDateMillis = selectedDateMillis,
                        memosWithDeadlines = memosWithDeadlines,
                        onSelectDateAndJump = { clickedDayMillis ->
                            onSelectDate(clickedDayMillis)
                            coroutineScope.launch {
                                listState.animateScrollToItem(index = 2)
                            }
                        },
                        monthPagerState = monthPagerState,
                        baseMonthMillis = baseMonthMillis,
                        baseMonthPage = baseMonthPage
                    )
                    CalendarViewMode.WEEK -> WeekCalendarView(
                        selectedDateMillis = selectedDateMillis,
                        academicWeekVersion = academicWeekVersion,
                        memosWithDeadlines = memosWithDeadlines,
                        onSelectDate = onSelectDate,
                        onCreateAtDate = onCreateMemoAtDate,
                        onEditMemo = onEditMemo
                    )
                    CalendarViewMode.DAY -> DayTimelineView(
                        selectedDateMillis = selectedDateMillis,
                        dayMemos = selectedDayMemos,
                        onCreateAtDateTime = onCreateMemoAtSlot,
                        onEditMemo = onEditMemo
                    )
                }
            }
        }

        // 3. Selected Date Editorial Action Header
        item(key = "selected_date_header") {
            val reducedMotion = LocalReducedMotion.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = selectedDateMillis to selectedDayMemos.size,
                    transitionSpec = {
                        CampusMotion.directionalContentSlide(
                            forward = targetState.first >= initialState.first,
                            reducedMotion = reducedMotion
                        )
                    },
                    modifier = Modifier.weight(1f),
                    label = "calendar_selected_day_header"
                ) { (dateMs, taskCount) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "当日日程 · $taskCount 项截止",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (taskCount > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = dayDetailFormat.format(Date(dateMs)),
                            style = EmphasizedTypography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                AtelierPrimaryButton(
                    text = "在此日新建",
                    icon = Icons.Filled.Add,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    onClick = {
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = selectedDateMillis
                            set(Calendar.HOUR_OF_DAY, 18)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        onCreateMemoAtDate(cal.timeInMillis)
                    },
                    modifier = Modifier.testTag("calendar_add_memo_button")
                )
            }
        }

        // 4. Tasks on Selected Date
        if (selectedDayMemos.isEmpty()) {
            item(key = "empty_day_memos") {
                MinimalistLineArtEmptyState(
                    motif = EmptyStateMotif.CALENDAR,
                    title = "当日清闲，暂无截止安排",
                    verticalPadding = 32.dp
                )
            }
        } else {
            items(
                items = selectedDayMemos,
                key = { "cal_memo_${it.id}" }
            ) { memo ->
                MemoCardContent(
                    memo = memo,
                    currentTimeMillis = currentTimeMillis,
                    compactMode = compactCardMode,
                    onToggleComplete = { handleCalendarToggleComplete(memo) },
                    onTogglePin = { onTogglePin(memo) },
                    onPostponeOneDay = { onPostponeOneDay(memo) },
                    onPostponeByHours = { hours -> onPostponeByHours(memo, hours) },
                    onPostponeToCustomDeadline = { newDeadline -> onPostponeToCustomDeadline(memo, newDeadline) },
                    onDelete = { onDeleteMemo(memo) },
                    onClick = { onEditMemo(memo) },
                    onStartFocus = { onStartPomodoroForMemo(memo) }
                )
            }
        }

        item(key = "calendar_bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    pendingCompleteMemo?.let { memoToComplete ->
        MemoCompletionSafeguardDialog(
            memo = memoToComplete,
            onDismiss = { pendingCompleteMemo = null },
            onReturnToCheck = {
                pendingCompleteMemo = null
                onEditMemo(memoToComplete)
            },
            onConfirmComplete = {
                pendingCompleteMemo = null
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleComplete(memoToComplete)
            }
        )
    }
}

@Composable
private fun CalendarViewModeTray(
    viewMode: CalendarViewMode,
    onViewModeChange: (CalendarViewMode) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val entries = CalendarViewMode.entries

    Surface(
        shape = CampusShapeTokens.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CampusDepth.hairlineBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            entries.forEach { mode ->
                val selected = viewMode == mode
                val tag = when (mode) {
                    CalendarViewMode.MONTH -> "calendar_mode_month"
                    CalendarViewMode.HEATMAP -> "calendar_mode_heatmap"
                    CalendarViewMode.WEEK -> "calendar_mode_week"
                    CalendarViewMode.DAY -> "calendar_mode_day"
                }

                val pillBg by animateColorAsState(
                    targetValue = if (selected) {
                        CampusDepth.editorialCardContainer()
                    } else {
                        Color.Transparent
                    },
                    animationSpec = CampusMotion.effectsFast(),
                    label = "cal_mode_bg_${mode.name}"
                )
                val pillText by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = CampusMotion.effectsFast(),
                    label = "cal_mode_text_${mode.name}"
                )

                Surface(
                    shape = CampusShapeTokens.pill,
                    color = pillBg,
                    border = if (selected) CampusDepth.hairlineBorder(emphasis = true) else null,
                    shadowElevation = if (selected && !CampusDepth.isDarkTheme()) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CampusShapeTokens.pill)
                        .clickable(role = Role.Tab) {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onViewModeChange(mode)
                            }
                        }
                        .testTag(tag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = mode.label,
                            style = if (selected) EmphasizedTypography.labelLarge else MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = pillText,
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
