package com.example.ui.pomodoro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalReducedMotion
import kotlin.math.roundToInt

data class DayBarBucket(
    val dayStartMillis: Long,
    val dateLabel: String,
    val weekdayLabel: String,
    val minutes: Int,
    val isSelected: Boolean,
    val isToday: Boolean
)

data class CategorySlice(
    val label: String,
    val minutes: Int,
    val ratio: Float,
    val color: Color
)

data class HourlySlotBucket(
    val shortLabel: String,
    val rangeLabel: String,
    val minutes: Int
)

data class FocusHeatDayBucket(
    val dayStartMillis: Long,
    val minutes: Int,
    val isSelected: Boolean,
    val isToday: Boolean
)

/**
 * Chart 0: Precision 28-Day (4x7) Focus Cadence Heatmap.
 * Empty cells stay intentionally clean recessed architectural tiles (zero clutter text).
 */
@Composable
fun FocusActivityHeatmapCard(
    days: List<FocusHeatDayBucket>,
    onSelectDay: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val emptyTileColor = MaterialTheme.colorScheme.surfaceContainer
    val activeDays = remember(days) { days.count { it.minutes > 0 } }
    val peakMinutes = remember(days) { days.maxOfOrNull { it.minutes } ?: 0 }
    val weekHeaders = remember { listOf("一", "二", "三", "四", "五", "六", "日") }

    fun heatColor(mins: Int): Color = when {
        mins <= 0 -> emptyTileColor
        mins < 30 -> primaryColor.copy(alpha = 0.24f)
        mins < 60 -> primaryColor.copy(alpha = 0.46f)
        mins < 120 -> primaryColor.copy(alpha = 0.72f)
        else -> primaryColor
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_focus_heatmap_card"),
        shape = CampusShapeTokens.largeIncreased,
        color = CampusDepth.editorialCardContainer(),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GridView,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "近 4 周专注热力图",
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (peakMinutes > 0) "活跃 $activeDays 天 · 峰值 ${peakMinutes}m" else "活跃 0 天",
                    style = ChronoTypography.telemetryPill,
                    color = if (activeDays > 0) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Weekday column labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                weekHeaders.forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4 x 7 architectural grid rendered on a single GPU Canvas (1 node instead of 28+ Boxes)
            val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
            val legendShape = remember { RoundedCornerShape(3.dp) }
            val rowCount = ((days.size + 6) / 7).coerceAtLeast(1)
            val selectedDayIndex = days.indexOfFirst { it.isSelected }
            val selectedCellScale = remember { androidx.compose.animation.core.Animatable(1.04f) }
            androidx.compose.runtime.LaunchedEffect(selectedDayIndex) {
                selectedCellScale.snapTo(1.0f)
                selectedCellScale.animateTo(
                    targetValue = 1.04f,
                    animationSpec = androidx.compose.animation.core.spring(
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                    )
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((rowCount * 36 + (rowCount - 1) * 6).dp)
                    .pointerInput(days) {
                        detectTapGestures { offset ->
                            val gapPx = 6.dp.toPx()
                            val cellW = (size.width - gapPx * 6f) / 7f
                            val cellH = (size.height - gapPx * (rowCount - 1)) / rowCount
                            if (cellW > 0f && cellH > 0f) {
                                val col = (offset.x / (cellW + gapPx)).toInt().coerceIn(0, 6)
                                val row = (offset.y / (cellH + gapPx)).toInt().coerceIn(0, rowCount - 1)
                                val idx = row * 7 + col
                                if (idx in days.indices) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectDay(days[idx].dayStartMillis)
                                }
                            }
                        }
                    }
            ) {
                val gapPx = 6.dp.toPx()
                val cellW = ((size.width - gapPx * 6f) / 7f).coerceAtLeast(1f)
                val cellH = ((size.height - gapPx * (rowCount - 1)) / rowCount).coerceAtLeast(1f)
                val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                val selectedStroke = Stroke(width = 2.dp.toPx())
                val todayDotRadius = 2.dp.toPx()

                fun drawHeatmapCell(idx: Int, scale: Float) {
                    val cell = days[idx]
                    val row = idx / 7
                    val col = idx % 7
                    val left = col * (cellW + gapPx)
                    val top = row * (cellH + gapPx)
                    val scaledW = cellW * scale
                    val scaledH = cellH * scale
                    val drawLeft = left - (scaledW - cellW) / 2f
                    val drawTop = top - (scaledH - cellH) / 2f
                    val topLeft = Offset(drawLeft, drawTop)
                    val cellSize = Size(scaledW, scaledH)

                    drawRoundRect(
                        color = heatColor(cell.minutes),
                        topLeft = topLeft,
                        size = cellSize,
                        cornerRadius = corner
                    )
                    if (cell.isSelected) {
                        drawRoundRect(
                            color = primaryColor,
                            topLeft = topLeft,
                            size = cellSize,
                            cornerRadius = corner,
                            style = selectedStroke
                        )
                    }
                    if (cell.isToday) {
                        drawCircle(
                            color = if (cell.minutes >= 60) onPrimaryColor else primaryColor,
                            radius = todayDotRadius,
                            center = Offset(
                                x = drawLeft + scaledW / 2f,
                                y = drawTop + scaledH - 4.5.dp.toPx()
                            )
                        )
                    }
                }

                days.forEachIndexed { idx, cell ->
                    if (!cell.isSelected) {
                        drawHeatmapCell(idx, 1.0f)
                    }
                }
                if (selectedDayIndex in days.indices) {
                    drawHeatmapCell(selectedDayIndex, selectedCellScale.value)
                }
            }

            // Quiet scale legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "轻触任意日期查看当日时间轴",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "少",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    listOf(0, 20, 45, 90, 140).forEach { sample ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(legendShape)
                                .background(heatColor(sample))
                                .border(
                                    width = 0.6.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    shape = legendShape
                                )
                        )
                    }
                    Text(
                        text = "多",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Chart 1: Interactive 7-day focus duration vertical bar chart drawn with Compose Canvas.
 */
@Composable
fun Last7DaysBarChartCard(
    buckets: List<DayBarBucket>,
    onSelectDay: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val rawMax = buckets.maxOfOrNull { it.minutes } ?: 0
    val maxMinutes = if (rawMax <= 0) 60 else rawMax.coerceAtLeast(30)
    val midMinutes = maxMinutes / 2
    val total7Days = buckets.sumOf { it.minutes }
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
    val placeholderBarColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
    val reducedMotion = LocalReducedMotion.current
    val dataSignature = remember(buckets) { buckets.map { it.minutes } }
    val revealProgress = remember { Animatable(if (reducedMotion || total7Days <= 0) 1f else 0f) }

    LaunchedEffect(dataSignature, reducedMotion, total7Days) {
        if (reducedMotion || total7Days <= 0) {
            revealProgress.snapTo(1f)
        } else {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = CampusMotion.Chart,
                    easing = CampusMotion.EaseOutCubic
                )
            )
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_7day_bar_card"),
        shape = CampusShapeTokens.largeIncreased,
        color = CampusDepth.editorialCardContainer(),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "近 7 天专注时长趋势",
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = primaryColor.copy(alpha = 0.12f),
                    shape = CampusShapeTokens.pill
                ) {
                    Text(
                        text = "${total7Days}m",
                        style = ChronoTypography.telemetryPill,
                        color = primaryColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Value labels above bars (strict tabular alignment)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                buckets.forEach { bucket ->
                    Text(
                        text = if (bucket.minutes > 0) "${bucket.minutes}" else "",
                        style = ChronoTypography.eyebrowCode.copy(fontSize = 10.sp),
                        fontWeight = if (bucket.isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (bucket.isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Y-axis reference labels + Canvas Bars
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(36.dp)
                        .height(132.dp)
                        .padding(end = 6.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    listOf("${maxMinutes}m", "${midMinutes}m", "0m").forEach { axisText ->
                        Text(
                            text = axisText,
                            style = ChronoTypography.eyebrowCode.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                }

                val barDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
                val selectedBarBrush = remember(primaryColor, tertiaryColor) {
                    Brush.verticalGradient(listOf(primaryColor, tertiaryColor))
                }
                val normalBarBrush = remember(primaryColor) {
                    Brush.verticalGradient(
                        listOf(
                            primaryColor.copy(alpha = 0.68f),
                            primaryColor.copy(alpha = 0.34f)
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(132.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val topPad = 4.dp.toPx()
                        val chartHeight = (size.height - topPad - 4.dp.toPx()).coerceAtLeast(1f)

                        listOf(0f, 0.5f, 1f).forEach { fraction ->
                            val y = topPad + chartHeight * fraction
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = if (fraction < 1f) barDashEffect else null
                            )
                        }

                        if (buckets.isNotEmpty()) {
                            val slotWidth = size.width / buckets.size
                            val barWidth = (slotWidth * 0.42f).coerceIn(13.dp.toPx(), 26.dp.toPx())
                            val cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                            val globalP = revealProgress.value
                            buckets.forEachIndexed { idx, bucket ->
                                val centerX = slotWidth * idx + slotWidth / 2f
                                val left = centerX - barWidth / 2f
                                val staggerStart = (idx * 0.045f).coerceAtMost(0.32f)
                                val localP = ((globalP - staggerStart) / (1f - staggerStart)).coerceIn(0f, 1f)

                                if (bucket.minutes > 0) {
                                    val heightRatio = (bucket.minutes.toFloat() / maxMinutes.toFloat())
                                        .coerceIn(0.08f, 1f)
                                    val barHeight = (chartHeight * heightRatio * localP).coerceAtLeast(2.dp.toPx() * localP)
                                    val top = topPad + (chartHeight - barHeight)

                                    if (barHeight > 0.5f) {
                                        drawRoundRect(
                                            brush = if (bucket.isSelected) selectedBarBrush else normalBarBrush,
                                            topLeft = Offset(left, top),
                                            size = Size(barWidth, barHeight),
                                            cornerRadius = cornerRadius
                                        )
                                    }
                                } else {
                                    // Quiet architectural baseline stub on 0-minute days
                                    val stubHeight = 6.dp.toPx()
                                    val top = topPad + (chartHeight - stubHeight)
                                    drawRoundRect(
                                        color = if (bucket.isSelected) {
                                            primaryColor.copy(alpha = 0.32f)
                                        } else {
                                            placeholderBarColor
                                        },
                                        topLeft = Offset(left, top),
                                        size = Size(barWidth, stubHeight),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                    )
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxSize()) {
                        buckets.forEach { bucket ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectDay(bucket.dayStartMillis)
                                    }
                                    .testTag("bar_day_${bucket.dateLabel}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // X-axis weekday + tabular date labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                buckets.forEach { bucket ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDay(bucket.dayStartMillis)
                            }
                            .padding(vertical = 3.dp)
                    ) {
                        Text(
                            text = if (bucket.isToday) "今天" else bucket.weekdayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (bucket.isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (bucket.isSelected) primaryColor else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = bucket.dateLabel,
                            style = ChronoTypography.eyebrowCode.copy(fontSize = 9.5.sp),
                            color = if (bucket.isSelected) {
                                primaryColor.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * M3E grouped horizontal proportion bar module: 分类投入分布
 * Supports switching between current period (本周期) and cumulative all-time (累计) focus minutes.
 */
@Composable
fun CategoryInvestmentBarsCard(
    periodSlices: List<CategorySlice>,
    periodTotalMinutes: Int,
    periodLabel: String,
    allTimeSlices: List<CategorySlice>,
    allTimeTotalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    var showAllTime by remember { mutableStateOf(false) }

    val activeSlices = if (showAllTime) allTimeSlices else periodSlices
    val activeTotalMinutes = if (showAllTime) allTimeTotalMinutes else periodTotalMinutes

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_category_investment_bars_card"),
        shape = CampusShapeTokens.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "分类投入分布",
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (showAllTime) {
                            "全部历史 · 累计 $activeTotalMinutes 分钟"
                        } else {
                            "$periodLabel · 合计 $activeTotalMinutes 分钟"
                        },
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Restrained borderless M3E scope toggle (本周期 / 累计)
                Surface(
                    shape = CampusShapeTokens.pill,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val scopeOptions = listOf(false to "本周期", true to "累计")
                        scopeOptions.forEach { (isCumulative, label) ->
                            val selected = showAllTime == isCumulative
                            Surface(
                                shape = CampusShapeTokens.pill,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CampusShapeTokens.pill)
                                    .clickable(role = Role.Tab) {
                                        if (!selected) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showAllTime = isCumulative
                                        }
                                    }
                                    .testTag(
                                        if (isCumulative) "category_bars_scope_all" else "category_bars_scope_period"
                                    )
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = EmphasizedTypography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeTotalMinutes <= 0 || activeSlices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (showAllTime) {
                            "暂无历史专注投入记录，完成一轮番茄后将自动归类统计。"
                        } else {
                            "当前周期暂无分类专注记录，可切换「累计」查看历史投入。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    activeSlices.forEach { slice ->
                        val percent = (slice.ratio * 100f).roundToInt().coerceIn(1, 100)
                        val animatedRatio by animateFloatAsState(
                            targetValue = slice.ratio.coerceIn(0.03f, 1f),
                            animationSpec = if (reducedMotion) {
                                tween(durationMillis = 0)
                            } else {
                                tween(durationMillis = CampusMotion.Chart, easing = CampusMotion.EaseOutCubic)
                            },
                            label = "cat_bar_ratio_${slice.label}"
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("category_investment_row_${slice.label}"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(slice.color)
                                    )
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${slice.minutes} 分钟 · $percent%",
                                    style = ChronoTypography.telemetryPill,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedRatio)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(slice.color)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Chart 2: Donut breakdown of completed focus minutes across task categories.
 */
@Composable
fun CategoryDonutChartCard(
    slices: List<CategorySlice>,
    totalMinutes: Int,
    periodLabel: String,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val emptyDashColor = MaterialTheme.colorScheme.outlineVariant
    val reducedMotion = LocalReducedMotion.current
    val donutSignature = remember(slices, periodLabel) { periodLabel to slices.map { it.minutes } }
    val sweepProgress = remember { Animatable(if (reducedMotion || totalMinutes <= 0 || slices.isEmpty()) 1f else 0f) }

    LaunchedEffect(donutSignature, reducedMotion, totalMinutes) {
        if (reducedMotion || totalMinutes <= 0 || slices.isEmpty()) {
            sweepProgress.snapTo(1f)
        } else {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = CampusMotion.Chart,
                    easing = CampusMotion.EaseOutCubic
                )
            )
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_category_donut_card"),
        shape = CampusShapeTokens.largeIncreased,
        color = CampusDepth.editorialCardContainer(),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DonutLarge,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "任务分类专注占比",
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (totalMinutes <= 0 || slices.isEmpty()) {
                // Clean architectural empty ring placeholder (serene, never cramped)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val emptyDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f) }
                    Box(
                        modifier = Modifier.size(92.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 10.dp.toPx()
                            val diameter = size.minDimension - strokeW
                            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                            drawArc(
                                color = emptyDashColor.copy(alpha = 0.65f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(
                                    width = strokeW,
                                    pathEffect = emptyDashEffect
                                )
                            )
                        }
                        Text(
                            text = "0m",
                            style = ChronoTypography.telemetryPill,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "本周期尚无分类专注",
                            style = EmphasizedTypography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "完成一轮番茄计时或补录自习后，此处自动呈现各学科精力分配。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(134.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 18.dp.toPx()
                            val diameter = size.minDimension - strokeW
                            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                            val arcSize = Size(diameter, diameter)

                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW)
                            )

                            val gapDeg = if (slices.size > 1) 3.2f else 0f
                            val maxTotalDeg = 360f * sweepProgress.value
                            var consumedDeg = 0f
                            var startAngle = -90f
                            slices.forEach { slice ->
                                val rawSweep = 360f * slice.ratio
                                val remainingBudget = (maxTotalDeg - consumedDeg).coerceAtLeast(0f)
                                val visibleRaw = rawSweep.coerceAtMost(remainingBudget)
                                val drawSweep = (visibleRaw - gapDeg).coerceAtLeast(0f)
                                if (drawSweep > 0.5f) {
                                    drawArc(
                                        color = slice.color,
                                        startAngle = startAngle,
                                        sweepAngle = drawSweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                    )
                                }
                                startAngle += rawSweep
                                consumedDeg += rawSweep
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$totalMinutes",
                                style = ChronoTypography.countdownValue.copy(fontSize = 24.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "分钟",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        slices.forEach { slice ->
                            val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(slice.color)
                                        )
                                        Text(
                                            text = slice.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${slice.minutes}m · $pct%",
                                        style = ChronoTypography.eyebrowCode,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(slice.ratio.coerceIn(0.04f, 1f))
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(slice.color)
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
 * Chart 3: Time-of-day peak focus distribution (hybrid soft bars + smooth trend curve).
 */
@Composable
fun HourlyEfficiencyChartCard(
    slots: List<HourlySlotBucket>,
    modifier: Modifier = Modifier
) {
    val peakSlot = slots.maxByOrNull { it.minutes }?.takeIf { it.minutes > 0 }
    val maxMinutes = (slots.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(25)
    val accentColor = MaterialTheme.colorScheme.tertiary
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceDotColor = CampusDepth.editorialCardContainer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
    val reducedMotion = LocalReducedMotion.current
    val slotsSignature = remember(slots) { slots.map { it.minutes } }
    val hasHourlyData = peakSlot != null
    val hourlyProgress = remember { Animatable(if (reducedMotion || !hasHourlyData) 1f else 0f) }

    LaunchedEffect(slotsSignature, reducedMotion, hasHourlyData) {
        if (reducedMotion || !hasHourlyData) {
            hourlyProgress.snapTo(1f)
        } else {
            hourlyProgress.snapTo(0f)
            hourlyProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = CampusMotion.Chart,
                    easing = CampusMotion.EaseOutCubic
                )
            )
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_hourly_efficiency_card"),
        shape = CampusShapeTokens.largeIncreased,
        color = CampusDepth.editorialCardContainer(),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoGraph,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "高效时段分布",
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (peakSlot != null) {
                    Surface(
                        color = accentColor.copy(alpha = 0.14f),
                        shape = CampusShapeTokens.pill
                    ) {
                        Text(
                            text = "${peakSlot.rangeLabel} · ${peakSlot.minutes}m",
                            style = ChronoTypography.eyebrowCode,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text(
                        text = "00:00 — 24:00",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val hourlyDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
            val linePath = remember { Path() }
            val fillPath = remember { Path() }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
            ) {
                val topPad = 12.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = topPad + plotHeight * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (frac < 1f) hourlyDash else null
                    )
                }

                if (slots.isNotEmpty()) {
                    val slotW = size.width / slots.size
                    val barW = (slotW * 0.38f).coerceIn(10.dp.toPx(), 20.dp.toPx())
                    val points = ArrayList<Offset>(slots.size)
                    val p = hourlyProgress.value

                    slots.forEachIndexed { idx, slot ->
                        val cx = slotW * idx + slotW / 2f
                        val ratio = (slot.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                        val barH = plotHeight * ratio * p
                        val y = topPad + (plotHeight - barH)
                        points.add(Offset(cx, y))

                        if (slot.minutes > 0 && barH > 0.5f) {
                            val isPeak = peakSlot != null && slot.rangeLabel == peakSlot.rangeLabel
                            drawRoundRect(
                                color = if (isPeak) accentColor.copy(alpha = 0.36f) else primaryColor.copy(alpha = 0.16f),
                                topLeft = Offset(cx - barW / 2f, y),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                        }
                    }

                    if (points.size >= 2 && hasHourlyData && p > 0.02f) {
                        linePath.reset()
                        linePath.moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val curr = points[i]
                            val ctrlX = (prev.x + curr.x) / 2f
                            linePath.cubicTo(ctrlX, prev.y, ctrlX, curr.y, curr.x, curr.y)
                        }
                        fillPath.reset()
                        fillPath.addPath(linePath)
                        fillPath.lineTo(points.last().x, topPad + plotHeight)
                        fillPath.lineTo(points.first().x, topPad + plotHeight)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(accentColor.copy(alpha = 0.22f * p), Color.Transparent),
                                startY = topPad,
                                endY = topPad + plotHeight
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = accentColor.copy(alpha = p),
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    if (p > 0.35f) {
                        val dotScale = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        points.forEachIndexed { idx, pt ->
                            val slot = slots[idx]
                            if (slot.minutes > 0) {
                                val isPeak = peakSlot != null && slot.rangeLabel == peakSlot.rangeLabel
                                drawCircle(
                                    color = if (isPeak) accentColor else primaryColor,
                                    radius = (if (isPeak) 5.dp.toPx() else 3.5.dp.toPx()) * dotScale,
                                    center = pt
                                )
                                drawCircle(
                                    color = surfaceDotColor,
                                    radius = (if (isPeak) 2.2.dp.toPx() else 1.5.dp.toPx()) * dotScale,
                                    center = pt
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                slots.forEach { slot ->
                    val isPeak = peakSlot != null && slot.rangeLabel == peakSlot.rangeLabel
                    Text(
                        text = slot.shortLabel,
                        style = ChronoTypography.eyebrowCode.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                        color = if (isPeak) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
