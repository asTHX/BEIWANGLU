package com.example.ui.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.MemoTimeEngine
import com.example.ui.components.AtelierTag
import com.example.ui.components.CampusHaptic
import com.example.ui.components.campusPressable
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.solidMutedTextOnSurface
import com.example.ui.viewmodel.MemoViewModel
import java.util.Calendar

internal fun buildMonthTasksMap(
    monthCells: List<Long?>,
    memosWithDeadlines: List<MemoItem>
): Map<Long, List<MemoItem>> {
    val validDays = monthCells.filterNotNull()
    if (validDays.isEmpty() || memosWithDeadlines.isEmpty()) return emptyMap()

    val dayCount = validDays.size
    val dayStarts = LongArray(dayCount)
    val dayEnds = LongArray(dayCount)
    val dayIsWorkday = BooleanArray(dayCount)
    val cal = Calendar.getInstance()
    for (i in 0 until dayCount) {
        val start = validDays[i]
        dayStarts[i] = start
        cal.timeInMillis = start
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        dayIsWorkday[i] = dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        dayEnds[i] = cal.timeInMillis
    }

    val firstDayStart = dayStarts[0]
    val lastDayEnd = dayEnds[dayCount - 1]
    val result = HashMap<Long, MutableList<MemoItem>>(dayCount)

    for (memo in memosWithDeadlines) {
        val norm = MemoTimeEngine.normalizeMemoBounds(memo)
        val endMs = MemoTimeEngine.effectiveDeadlineMillis(norm)
        if (endMs <= 0L) continue
        val startMs = MemoTimeEngine.effectiveStartMillis(norm)
        val isRecurringActive = !norm.isCompleted && MemoTimeEngine.isRecurring(norm)
        val isWorkdayRule = norm.repeatRule.trim() == "工作日"

        if (!isRecurringActive) {
            val rangeStart = if (startMs in 1..endMs) startMs else endMs
            // Fast O(1) bounds reject for memos completely outside this month
            if (endMs < firstDayStart || rangeStart > lastDayEnd) continue
            for (i in 0 until dayCount) {
                if (isWorkdayRule && !dayIsWorkday[i]) continue
                if (rangeStart <= dayEnds[i] && endMs >= dayStarts[i]) {
                    result.getOrPut(dayStarts[i]) { mutableListOf() }.add(norm)
                }
            }
        } else {
            for (i in 0 until dayCount) {
                if (isWorkdayRule && !dayIsWorkday[i]) continue
                val projected = MemoTimeEngine.projectMemoToDay(norm, dayStarts[i])
                if (projected != null) {
                    result.getOrPut(dayStarts[i]) { mutableListOf() }.add(projected)
                }
            }
        }
    }
    return result
}

@Composable
internal fun MonthCalendarGrid(
    selectedDateMillis: Long,
    memosWithDeadlines: List<MemoItem>,
    onSelectDate: (Long) -> Unit,
    monthPagerState: PagerState,
    baseMonthMillis: Long,
    baseMonthPage: Int
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_month_grid"),
        shape = MaterialTheme.shapes.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(),
        tonalElevation = 0.dp
    ) {
        HorizontalPager(
            state = monthPagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val pageMonthStartMillis = remember(page, baseMonthMillis) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = baseMonthMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.MONTH, page - baseMonthPage)
                }
                cal.timeInMillis
            }

            MonthCalendarPage(
                monthStartMillis = pageMonthStartMillis,
                selectedDateMillis = selectedDateMillis,
                memosWithDeadlines = memosWithDeadlines,
                onSelectDate = onSelectDate
            )
        }
    }
}

@Composable
private fun MonthCalendarPage(
    monthStartMillis: Long,
    selectedDateMillis: Long,
    memosWithDeadlines: List<MemoItem>,
    onSelectDate: (Long) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val weekDays = remember { listOf("一", "二", "三", "四", "五", "六", "日") }
    val monthCells = remember(monthStartMillis) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = monthStartMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOffsetFromMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val list = ArrayList<Long?>(42)
        repeat(firstDayOffsetFromMonday) { list.add(null) }
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            list.add(cal.timeInMillis)
        }
        while (list.size % 7 != 0) {
            list.add(null)
        }
        list
    }

    val dayNumberMap = remember(monthCells) {
        val cal = Calendar.getInstance()
        val map = HashMap<Long, Int>(monthCells.size)
        monthCells.forEach { dayMs ->
            if (dayMs != null) {
                cal.timeInMillis = dayMs
                map[dayMs] = cal.get(Calendar.DAY_OF_MONTH)
            }
        }
        map
    }

    val dayDotTasksMap = remember(monthCells, memosWithDeadlines) {
        val rawMap = buildMonthTasksMap(monthCells, memosWithDeadlines)
        val sortedMap = HashMap<Long, List<MemoItem>>(rawMap.size)
        rawMap.forEach { (dayMs, tasks) ->
            sortedMap[dayMs] = if (tasks.size <= 1) {
                tasks
            } else {
                tasks.sortedWith(
                    compareBy<MemoItem> { it.isCompleted }.thenByDescending { it.priority }
                ).take(3)
            }
        }
        sortedMap
    }

    val todayMillis = remember { MemoViewModel.normalizeToStartOfDay(System.currentTimeMillis()) }
    val selectedDayStart = remember(selectedDateMillis) {
        MemoViewModel.normalizeToStartOfDay(selectedDateMillis)
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val weekendTextColor = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.76f)
    val todayContainerBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
    val completedDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val highPriorityDotColor = MaterialTheme.colorScheme.error
    val mediumPriorityDotColor = MaterialTheme.colorScheme.secondary
    val normalPriorityDotColor = primaryColor.copy(alpha = 0.82f)

    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
        // Swiss Weekday Header Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            weekDays.forEachIndexed { colIndex, label ->
                val isWeekend = colIndex >= 5
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isWeekend) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Hairline rule separating header from days
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        )
        Spacer(modifier = Modifier.height(8.dp))

        val rows = remember(monthCells) { monthCells.chunked(7) }
        rows.forEach { weekRow ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                weekRow.forEachIndexed { colIndex, dayMillis ->
                    if (dayMillis == null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        )
                    } else {
                        val isSelected = dayMillis == selectedDayStart
                        val isToday = dayMillis == todayMillis
                        val isWeekend = colIndex >= 5
                        val dotTasks = dayDotTasksMap[dayMillis]
                        val dayNumber = dayNumberMap[dayMillis] ?: 1

                        val cellScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.04f else 1f,
                            animationSpec = CampusMotion.bouncyPop(),
                            label = "calendar_day_scale"
                        )
                        val animatedBg by animateColorAsState(
                            targetValue = when {
                                isSelected -> primaryColor
                                isToday -> todayContainerBg
                                else -> Color.Transparent
                            },
                            animationSpec = CampusMotion.effectsFast(),
                            label = "calendar_day_bg"
                        )
                        val animatedTextColor by animateColorAsState(
                            targetValue = when {
                                isSelected -> onPrimaryColor
                                isToday -> primaryColor
                                isWeekend -> weekendTextColor
                                else -> onSurfaceColor
                            },
                            animationSpec = CampusMotion.effectsFast(),
                            label = "calendar_day_text"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.Button) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectDate(dayMillis)
                                }
                                .padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .graphicsLayer {
                                        scaleX = cellScale
                                        scaleY = cellScale
                                    }
                                    .clip(CircleShape)
                                    .background(animatedBg)
                                    .then(
                                        if (isToday && !isSelected) {
                                            Modifier.border(
                                                width = 1.5.dp,
                                                color = primaryColor.copy(alpha = 0.78f),
                                                shape = CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Text(
                                    text = dayNumber.toString(),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 13.sp
                                    ),
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = animatedTextColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Row(
                                modifier = Modifier.height(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!dotTasks.isNullOrEmpty()) {
                                    dotTasks.forEach { task ->
                                        val dotColor = when {
                                            task.isCompleted -> completedDotColor
                                            task.priority >= 3L -> highPriorityDotColor
                                            task.priority == 2L -> mediumPriorityDotColor
                                            else -> normalPriorityDotColor
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(4.5.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
internal fun MonthHeatmapCalendar(
    selectedDateMillis: Long,
    memosWithDeadlines: List<MemoItem>,
    onSelectDateAndJump: (Long) -> Unit,
    monthPagerState: PagerState,
    baseMonthMillis: Long,
    baseMonthPage: Int
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_month_heatmap"),
        shape = MaterialTheme.shapes.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(),
        tonalElevation = 0.dp
    ) {
        HorizontalPager(
            state = monthPagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val pageMonthStartMillis = remember(page, baseMonthMillis) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = baseMonthMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.MONTH, page - baseMonthPage)
                }
                cal.timeInMillis
            }

            MonthHeatmapPage(
                monthStartMillis = pageMonthStartMillis,
                selectedDateMillis = selectedDateMillis,
                memosWithDeadlines = memosWithDeadlines,
                onSelectDateAndJump = onSelectDateAndJump
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthHeatmapPage(
    monthStartMillis: Long,
    selectedDateMillis: Long,
    memosWithDeadlines: List<MemoItem>,
    onSelectDateAndJump: (Long) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val weekDays = remember { listOf("一", "二", "三", "四", "五", "六", "日") }
    val monthCells = remember(monthStartMillis) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = monthStartMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOffsetFromMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val list = ArrayList<Long?>(42)
        repeat(firstDayOffsetFromMonday) { list.add(null) }
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            list.add(cal.timeInMillis)
        }
        while (list.size % 7 != 0) {
            list.add(null)
        }
        list
    }

    val heatmapDayNumberMap = remember(monthCells) {
        val cal = Calendar.getInstance()
        val map = HashMap<Long, Int>(monthCells.size)
        monthCells.forEach { dayMs ->
            if (dayMs != null) {
                cal.timeInMillis = dayMs
                map[dayMs] = cal.get(Calendar.DAY_OF_MONTH)
            }
        }
        map
    }

    val dayTasksMap = remember(monthCells, memosWithDeadlines) {
        buildMonthTasksMap(monthCells, memosWithDeadlines)
    }

    val totalMonthTasks = remember(dayTasksMap) { dayTasksMap.values.sumOf { it.size } }
    val activeDaysCount = remember(dayTasksMap) { dayTasksMap.values.count { it.isNotEmpty() } }
    val peakDayCount = remember(dayTasksMap) { dayTasksMap.values.maxOfOrNull { it.size } ?: 0 }

    val todayMillis = remember { MemoViewModel.normalizeToStartOfDay(System.currentTimeMillis()) }
    val selectedDayStart = remember(selectedDateMillis) {
        MemoViewModel.normalizeToStartOfDay(selectedDateMillis)
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val emptyCellColor = MaterialTheme.colorScheme.surfaceContainer

    fun resolveHeatCellColor(count: Int): Color = when {
        count <= 0 -> emptyCellColor.copy(alpha = 0.55f)
        count == 1 -> primaryColor.copy(alpha = 0.18f)
        count == 2 -> primaryColor.copy(alpha = 0.40f)
        count in 3..4 -> primaryColor.copy(alpha = 0.72f)
        else -> primaryColor
    }

    val summaryLine = remember(totalMonthTasks, activeDaysCount, peakDayCount) {
        if (peakDayCount > 0) {
            "本月 $totalMonthTasks 项  ·  活跃 $activeDaysCount 天  ·  单日峰值 $peakDayCount 项"
        } else {
            "本月 $totalMonthTasks 项  ·  活跃 $activeDaysCount 天"
        }
    }

    Column(modifier = Modifier.padding(14.dp)) {
        // 1. Tabular Monthly Busyness Telemetry Strip
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CampusShapeTokens.small,
            border = CampusDepth.hairlineBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = summaryLine,
                style = ChronoTypography.telemetryPill,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Weekday Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            weekDays.forEachIndexed { idx, label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (idx >= 5) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 3. Tactile Heatmap Grid
        val rows = remember(monthCells) { monthCells.chunked(7) }
        rows.forEach { weekRow ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                weekRow.forEach { dayMillis ->
                    if (dayMillis == null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        )
                    } else {
                        val isSelected = dayMillis == selectedDayStart
                        val isToday = dayMillis == todayMillis
                        val tasks = dayTasksMap[dayMillis].orEmpty()
                        val count = tasks.size
                        val dayNumber = heatmapDayNumberMap[dayMillis] ?: 1

                        val cellBg = resolveHeatCellColor(count)
                        val useLightText = count >= 3
                        val contentColor = when {
                            useLightText -> MaterialTheme.colorScheme.onPrimary
                            count > 0 -> MaterialTheme.colorScheme.onSurface
                            isToday -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.solidMutedTextOnSurface(0.68f)
                        }
                        val subTextColor = if (useLightText) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.90f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        }

                        val cellScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.04f else 1f,
                            animationSpec = CampusMotion.bouncyPop(),
                            label = "heatmap_cell_scale"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = cellScale
                                    scaleY = cellScale
                                }
                                .clip(CampusShapeTokens.small)
                                .background(cellBg)
                                .border(
                                    width = when {
                                        isSelected -> 1.8.dp
                                        isToday -> 1.25.dp
                                        else -> 0.75.dp
                                    },
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onSurface
                                        isToday -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    },
                                    shape = CampusShapeTokens.small
                                )
                                .clickable(role = Role.Button) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectDateAndJump(dayMillis)
                                }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                                .testTag("heatmap_day_$dayNumber"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = dayNumber.toString(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 13.sp
                                ),
                                fontWeight = if (isSelected || isToday || count > 0) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )

                            if (count > 0) {
                                Text(
                                    text = "${count}项",
                                    style = ChronoTypography.eyebrowCode.copy(
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    fontWeight = if (count >= 2) FontWeight.Bold else FontWeight.Medium,
                                    color = subTextColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 4. Narrow-Screen-Safe Intensity Scale Legend
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "负荷热力",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val levels = remember {
                    listOf(
                        0 to "0",
                        1 to "1",
                        2 to "2",
                        3 to "3-4",
                        5 to "5+"
                    )
                }
                levels.forEach { (sampleCount, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(resolveHeatCellColor(sampleCount))
                                .border(
                                    width = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                        Text(
                            text = label,
                            style = ChronoTypography.eyebrowCode.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeekCalendarView(
    selectedDateMillis: Long,
    academicWeekVersion: Int,
    memosWithDeadlines: List<MemoItem>,
    onSelectDate: (Long) -> Unit,
    onCreateAtDate: (Long) -> Unit,
    onEditMemo: (MemoItem) -> Unit
) {
    val baseWeekMillis = remember {
        Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val daysFromMonday = (get(Calendar.DAY_OF_WEEK) + 5) % 7
            add(Calendar.DAY_OF_YEAR, -daysFromMonday)
        }.timeInMillis
    }
    val baseWeekPage = 2000

    fun calcWeekPage(dateMs: Long): Int {
        val diffDays = ((dateMs - baseWeekMillis) / 86400000L).toInt()
        val diffWeeks = Math.floorDiv(diffDays, 7)
        return baseWeekPage + diffWeeks
    }

    val weekPagerState = rememberPagerState(
        initialPage = calcWeekPage(selectedDateMillis),
        pageCount = { 4000 }
    )

    LaunchedEffect(selectedDateMillis) {
        val targetPage = calcWeekPage(selectedDateMillis)
        if (weekPagerState.currentPage != targetPage) {
            weekPagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(weekPagerState.currentPage) {
        val page = weekPagerState.currentPage
        val pageMondayMs = baseWeekMillis + (page - baseWeekPage) * 7 * 86400000L
        val curSelCal = Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            firstDayOfWeek = Calendar.MONDAY
        }
        val targetMondayCal = Calendar.getInstance().apply {
            timeInMillis = pageMondayMs
            firstDayOfWeek = Calendar.MONDAY
        }
        if (curSelCal.get(Calendar.YEAR) != targetMondayCal.get(Calendar.YEAR) ||
            curSelCal.get(Calendar.WEEK_OF_YEAR) != targetMondayCal.get(Calendar.WEEK_OF_YEAR)
        ) {
            val dayOfWeekOffset = (curSelCal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val newDayMs = pageMondayMs + dayOfWeekOffset * 86400000L
            onSelectDate(newDayMs)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_week_view"),
        shape = MaterialTheme.shapes.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(),
        tonalElevation = 0.dp
    ) {
        HorizontalPager(
            state = weekPagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val pageWeekAnchorMillis = remember(page, baseWeekMillis) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = baseWeekMillis
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, (page - baseWeekPage) * 7)
                }
                cal.timeInMillis
            }

            WeekCalendarPage(
                weekAnchorMillis = pageWeekAnchorMillis,
                selectedDateMillis = selectedDateMillis,
                academicWeekVersion = academicWeekVersion,
                memosWithDeadlines = memosWithDeadlines,
                onSelectDate = onSelectDate,
                onCreateAtDate = onCreateAtDate,
                onEditMemo = onEditMemo
            )
        }
    }
}

@Composable
private fun WeekCalendarPage(
    weekAnchorMillis: Long,
    selectedDateMillis: Long,
    academicWeekVersion: Int,
    memosWithDeadlines: List<MemoItem>,
    onSelectDate: (Long) -> Unit,
    onCreateAtDate: (Long) -> Unit,
    onEditMemo: (MemoItem) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val shortWeekDays = remember { listOf("一", "二", "三", "四", "五", "六", "日") }

    val weekDates = remember(weekAnchorMillis) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = weekAnchorMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val daysFromMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(Calendar.DAY_OF_YEAR, -daysFromMonday)
        (0..6).map {
            val ms = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            ms
        }
    }

    val weekDayNumbers = remember(weekDates) {
        val cal = Calendar.getInstance()
        weekDates.map { ms ->
            cal.timeInMillis = ms
            cal.get(Calendar.DAY_OF_MONTH)
        }
    }

    val weekRangeTitle = remember(weekAnchorMillis, academicWeekVersion) {
        CampusAcademicHelper.formatAcademicWeekRangeHeader(context, weekAnchorMillis)
    }

    val weekTasksMap = remember(weekDates, memosWithDeadlines) {
        buildMonthTasksMap(weekDates, memosWithDeadlines)
    }
    val todayMillis = remember { MemoViewModel.normalizeToStartOfDay(System.currentTimeMillis()) }
    val selectedDayStart = remember(selectedDateMillis) {
        MemoViewModel.normalizeToStartOfDay(selectedDateMillis)
    }

    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Academic Week Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = weekRangeTitle,
                style = EmphasizedTypography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "MON — SUN",
                style = ChronoTypography.eyebrowCode,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 2. Swiss 7-Day Quick-Jump Ribbon (Mon-Sun with urgency dot & spring selection)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            border = CampusDepth.hairlineBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                weekDates.forEachIndexed { idx, dayMs ->
                    val isSelected = dayMs == selectedDayStart
                    val isToday = dayMs == todayMillis
                    val dayTasks = weekTasksMap[dayMs].orEmpty()
                    val hasUrgent = dayTasks.any { !it.isCompleted && it.priority >= 3L }
                    val hasActive = dayTasks.any { !it.isCompleted }

                    val pillBg by animateColorAsState(
                        targetValue = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else -> Color.Transparent
                        },
                        animationSpec = CampusMotion.effectsFast(),
                        label = "week_ribbon_bg"
                    )
                    val pillScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.03f else 1f,
                        animationSpec = CampusMotion.bouncyPop(),
                        label = "week_ribbon_scale"
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(CampusShapeTokens.small)
                            .background(pillBg)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDate(dayMs)
                            }
                            .padding(vertical = 5.dp)
                    ) {
                        Text(
                            text = shortWeekDays[idx],
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = weekDayNumbers[idx].toString(),
                            style = ChronoTypography.telemetryPill.copy(fontSize = 13.sp),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                isToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        dayTasks.isEmpty() -> Color.Transparent
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        hasUrgent -> MaterialTheme.colorScheme.error
                                        hasActive -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    }
                                )
                        )
                    }
                }
            }
        }

        // 3. 7-Day Editorial Itinerary Stack
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            weekDates.forEach { dayMs ->
                val isSelected = dayMs == selectedDayStart
                val isToday = dayMs == todayMillis
                val dayTasks = weekTasksMap[dayMs].orEmpty()

                val cardBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    animationSpec = CampusMotion.effectsFast(),
                    label = "week_day_card_bg"
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = cardBg,
                    border = if (isSelected) {
                        CampusDepth.hairlineBorder(
                            highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                    } else {
                        CampusDepth.hairlineBorder()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDate(dayMs)
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = if (dayTasks.isEmpty()) 4.dp else 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = CampusAcademicHelper.formatWeekdayLabel(dayMs),
                                    style = EmphasizedTypography.titleSmall,
                                    color = if (isSelected || isToday) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isToday) {
                                    AtelierTag(
                                        text = "今日",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${dayTasks.size} 项",
                                    style = ChronoTypography.telemetryPill,
                                    color = if (dayTasks.isEmpty()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                IconButton(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply {
                                            timeInMillis = dayMs
                                            set(Calendar.HOUR_OF_DAY, 18)
                                            set(Calendar.MINUTE, 0)
                                            set(Calendar.SECOND, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }
                                        onCreateAtDate(cal.timeInMillis)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "在该日新建",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (dayTasks.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                            ) {
                                dayTasks.forEach { task ->
                                    val categoryFill = parseCategoryColor(task.category)
                                    val categoryInk = parseCategoryInkColor(task.category)
                                    Surface(
                                        shape = CampusShapeTokens.small,
                                        color = CampusDepth.editorialCardContainer(),
                                        border = CampusDepth.hairlineBorder(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CampusShapeTokens.small)
                                            .campusPressable(
                                                pressedScale = 0.985f,
                                                haptic = CampusHaptic.LIGHT_CLICK,
                                                role = Role.Button,
                                                onClick = { onEditMemo(task) }
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .height(14.dp)
                                                        .clip(CircleShape)
                                                        .background(categoryInk)
                                                )
                                                Text(
                                                    text = task.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (task.isCompleted) {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                color = categoryFill.copy(alpha = 0.72f),
                                                shape = CampusShapeTokens.extraSmall
                                            ) {
                                                Text(
                                                    text = MemoTimeEngine.formatCalendarSlotTime(task),
                                                    style = ChronoTypography.eyebrowCode,
                                                    color = categoryInk,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
        }
    }
}

private data class DayTimeSlotSpec(
    val clockMark: String,
    val label: String,
    val rangeText: String,
    val hourRange: IntRange,
    val defaultHour: Int
)

@Composable
internal fun DayTimelineView(
    selectedDateMillis: Long,
    dayMemos: List<MemoItem>,
    onCreateAtDateTime: (Long) -> Unit,
    onEditMemo: (MemoItem) -> Unit
) {
    val allDayTasks = remember(dayMemos) { dayMemos.filter { it.isAllDay } }
    val timedDayMemos = remember(dayMemos) { dayMemos.filter { !it.isAllDay } }
    val timeSlots = remember {
        listOf(
            DayTimeSlotSpec("00:00", "凌晨 / 早间", "00:00 – 08:00", 0..7, 0),
            DayTimeSlotSpec("08:00", "上午时段", "08:00 – 12:00", 8..11, 8),
            DayTimeSlotSpec("12:00", "下午时段", "12:00 – 18:00", 12..17, 12),
            DayTimeSlotSpec("18:00", "晚间自习", "18:00 – 24:00", 18..23, 18)
        )
    }

    val slotTasksList = remember(timedDayMemos, selectedDateMillis) {
        val cal = Calendar.getInstance()
        val buckets = List(timeSlots.size) { mutableListOf<MemoItem>() }
        timedDayMemos.forEach { memo ->
            val anchorMs = if (memo.startTimeMillis in 1 until memo.deadlineMillis &&
                MemoTimeEngine.isSameDay(memo.startTimeMillis, selectedDateMillis)
            ) {
                memo.startTimeMillis
            } else {
                memo.deadlineMillis
            }
            cal.timeInMillis = anchorMs
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val idx = timeSlots.indexOfFirst { hour in it.hourRange }
            if (idx >= 0) buckets[idx].add(memo)
        }
        buckets
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_day_view"),
        shape = MaterialTheme.shapes.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. All-Day Banner Section
            if (allDayTasks.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                    border = CampusDepth.hairlineBorder(
                        highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "全天事项",
                                style = EmphasizedTypography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "ALL-DAY · ${allDayTasks.size}",
                                style = ChronoTypography.eyebrowCode,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        allDayTasks.forEach { task ->
                            DayTimelineTaskRow(
                                task = task,
                                timeBadgeText = "全天",
                                onClick = { onEditMemo(task) }
                            )
                        }
                    }
                }
            }

            // 2. Notion-Calendar-Inspired Left Monospace Time Gutter + Hairline Timeline Rail
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                timeSlots.forEachIndexed { slotIndex, spec ->
                    val slotTasks = slotTasksList[slotIndex]
                    val hasTasks = slotTasks.isNotEmpty()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Left Time Gutter + Timeline Node
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .width(46.dp)
                                .padding(top = 12.dp)
                        ) {
                            Text(
                                text = spec.clockMark,
                                style = ChronoTypography.telemetryPill,
                                color = if (hasTasks) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (hasTasks) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                            )
                        }

                        // Right Tonal Time Block
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = if (hasTasks) {
                                CampusDepth.hairlineBorder(
                                    highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                )
                            } else {
                                CampusDepth.hairlineBorder()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(role = Role.Button) {
                                    val cal = Calendar.getInstance().apply {
                                        timeInMillis = selectedDateMillis
                                        set(Calendar.HOUR_OF_DAY, spec.defaultHour)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    onCreateAtDateTime(cal.timeInMillis)
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = spec.label,
                                            style = EmphasizedTypography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = spec.rangeText,
                                            style = ChronoTypography.eyebrowCode,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = "在该时段新建事项",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                if (slotTasks.isEmpty()) {
                                    Text(
                                        text = "空闲时段 · 点击快速排期",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.70f)
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        slotTasks.forEach { task ->
                                            DayTimelineTaskRow(
                                                task = task,
                                                timeBadgeText = MemoTimeEngine.formatCalendarSlotTime(task),
                                                onClick = { onEditMemo(task) }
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
    }
}

@Composable
private fun DayTimelineTaskRow(
    task: MemoItem,
    timeBadgeText: String,
    onClick: () -> Unit
) {
    val categoryFill = parseCategoryColor(task.category)
    val categoryInk = parseCategoryInkColor(task.category)

    Surface(
        shape = CampusShapeTokens.small,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CampusShapeTokens.small)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(categoryInk)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (task.isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = if (task.plainContent.isNotBlank()) {
                    "${task.category} · ${task.plainContent}"
                } else {
                    task.category
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = categoryFill.copy(alpha = 0.78f),
                shape = CampusShapeTokens.extraSmall
            ) {
                Text(
                    text = timeBadgeText,
                    style = ChronoTypography.telemetryPill,
                    color = categoryInk,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
