package com.example.ui.assistant

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StudyTaskTemplate
import com.example.data.local.StudyTemplateStore
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.MemoTimeEngine
import com.example.system.atelierImeNavigationPadding
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTag
import com.example.ui.components.AtelierTextField
import com.example.ui.components.AtelierTonalButton
import com.example.ui.components.CampusHaptic
import com.example.ui.components.EmptyStateMotif
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.MinimalistLineArtEmptyState
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.campusPressable
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.viewmodel.MemoViewModel
import com.example.ui.viewmodel.SuggestedSubtask
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TOOLBOX_DAY_MS = 24L * 60L * 60L * 1000L
private const val TOOLBOX_HOUR_MS = 60L * 60L * 1000L

@Composable
internal fun ToolboxSheetDragBar() {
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

/**
 * Tool 2 Highlight Moment: Deadline Countdown Wall ("DDL 倒数日墙").
 * Editorial Boarding-Pass & Chrono Ticket Wall featuring:
 * - Urgency telemetry summary strip (overdue / 3-day sprint / total count)
 * - Hero Spotlight Boarding Pass for the #1 nearest critical deadline with oversized
 *   tabular numeral readout (`tnum`), perforated ticket tear-line, and 1-tap 25m focus launch
 * - Sculpted Chrono Ticket stack for all subsequent high-priority / exam deadlines
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeadlineCountdownWallSheet(
    allMemos: List<MemoItem>,
    currentTimeMillis: Long,
    academicWeekVersion: Int,
    onMemoClick: (MemoItem) -> Unit,
    onStartFocusForMemo: (MemoItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extendedColors = LocalExtendedColors.current
    val dateFmt = remember { SimpleDateFormat("M月d日 HH:mm", Locale.CHINA) }
    val weekdayNames = remember { arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六") }

    val countdownMemos = remember(allMemos, currentTimeMillis) {
        allMemos
            .filter { !it.isCompleted && (it.priority >= 2L || it.category == "考试复习") }
            .sortedWith(
                compareBy<MemoItem> {
                    val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                    if (eff > 0L) eff else Long.MAX_VALUE
                }.thenByDescending { it.priority }
            )
    }

    val todayStartMs = remember(currentTimeMillis) {
        MemoViewModel.normalizeToStartOfDay(currentTimeMillis)
    }
    val academicWeekBadge = remember(currentTimeMillis, academicWeekVersion) {
        CampusAcademicHelper.formatAcademicWeekBadge(context, currentTimeMillis)
    }

    val overdueCount = remember(countdownMemos, currentTimeMillis, todayStartMs) {
        countdownMemos.count { memo ->
            val eff = MemoTimeEngine.effectiveDeadlineMillis(memo)
            eff > 0L && eff < currentTimeMillis
        }
    }
    val sprintCount = remember(countdownMemos, currentTimeMillis, todayStartMs) {
        countdownMemos.count { memo ->
            val eff = MemoTimeEngine.effectiveDeadlineMillis(memo)
            if (eff <= 0L || eff < currentTimeMillis) return@count false
            val diffDays = ((MemoViewModel.normalizeToStartOfDay(eff) - todayStartMs).toDouble() / TOOLBOX_DAY_MS).roundToInt()
            diffDays in 0..3
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = { ToolboxSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 28.dp)
                .testTag("ddl_countdown_wall_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Masthead
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = academicWeekBadge,
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "DDL 倒数日墙",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Urgency Telemetry Strip
            if (countdownMemos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (overdueCount > 0) {
                        AtelierTag(
                            text = "已逾期 $overdueCount",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                            isTabular = true
                        )
                    }
                    if (sprintCount > 0) {
                        AtelierTag(
                            text = "72H 冲刺 $sprintCount",
                            containerColor = extendedColors.warningContainer,
                            contentColor = extendedColors.onWarningContainer,
                            borderColor = extendedColors.warning.copy(alpha = 0.35f),
                            isTabular = true
                        )
                    }
                    AtelierTag(
                        text = "追踪中 ${countdownMemos.size} 项",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        isTabular = true
                    )
                }
            }

            if (countdownMemos.isEmpty()) {
                Surface(
                    color = CampusDepth.editorialCardContainer(),
                    shape = MaterialTheme.shapes.large,
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MinimalistLineArtEmptyState(
                        motif = EmptyStateMotif.HOURGLASS,
                        title = "暂无高优或考试倒数事项",
                        subtitle = "将重要作业标为「重要/紧急」或归入「考试复习」，即刻在此点亮倒数看板",
                        verticalPadding = 38.dp
                    )
                }
            } else {
                // #1 Hero Boarding-Pass Spotlight Ticket
                val heroMemo = countdownMemos.first()
                DeadlineHeroSpotlightTicket(
                    memo = heroMemo,
                    currentTimeMillis = currentTimeMillis,
                    todayStartMs = todayStartMs,
                    academicWeekVersion = academicWeekVersion,
                    dateFmt = dateFmt,
                    weekdayNames = weekdayNames,
                    onOpenMemo = {
                        onDismiss()
                        onMemoClick(heroMemo)
                    },
                    onStartFocus = {
                        onDismiss()
                        onStartFocusForMemo(heroMemo)
                    }
                )

                // Subsequent Chrono Tickets
                val secondaryMemos = countdownMemos.drop(1)
                if (secondaryMemos.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "后续截止队列",
                            style = ChronoTypography.eyebrowCode,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${secondaryMemos.size} 项",
                            style = ChronoTypography.eyebrowCode,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        secondaryMemos.forEachIndexed { idx, memo ->
                            DeadlineSecondaryTicketCard(
                                index = idx + 2,
                                memo = memo,
                                currentTimeMillis = currentTimeMillis,
                                todayStartMs = todayStartMs,
                                academicWeekVersion = academicWeekVersion,
                                dateFmt = dateFmt,
                                weekdayNames = weekdayNames,
                                onOpenMemo = {
                                    onDismiss()
                                    onMemoClick(memo)
                                },
                                onStartFocus = {
                                    onDismiss()
                                    onStartFocusForMemo(memo)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class DeadlineReadout(
    val primaryNumber: String,
    val unitLabel: String,
    val statusBadge: String,
    val academicWeekCode: String,
    val exactTimeLabel: String,
    val urgencyTier: Int // 0 = normal, 1 = sprint (<=3d), 2 = overdue / today critical
)

@Composable
private fun rememberDeadlineReadout(
    memo: MemoItem,
    currentTimeMillis: Long,
    todayStartMs: Long,
    academicWeekVersion: Int,
    dateFmt: SimpleDateFormat,
    weekdayNames: Array<String>
): DeadlineReadout {
    val context = LocalContext.current
    return remember(memo.id, memo.deadlineMillis, currentTimeMillis / 60_000L, todayStartMs, academicWeekVersion) {
        val effDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
        if (effDeadline <= 0L) {
            DeadlineReadout(
                primaryNumber = "--",
                unitLabel = "未设截止日",
                statusBadge = "待排期",
                academicWeekCode = "灵活",
                exactTimeLabel = "点击卡片补充截止时间",
                urgencyTier = 0
            )
        } else {
            val deadlineDayStart = MemoViewModel.normalizeToStartOfDay(effDeadline)
            val diffDays = ((deadlineDayStart - todayStartMs).toDouble() / TOOLBOX_DAY_MS.toDouble()).roundToInt()
            val diffMillis = effDeadline - currentTimeMillis
            val weekNum = CampusAcademicHelper.getAcademicWeekNumber(context, effDeadline)
            val cal = Calendar.getInstance().apply { timeInMillis = effDeadline }
            val weekday = weekdayNames[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            val exactStr = dateFmt.format(Date(effDeadline))
            val weekCode = "第 $weekNum 周 · $weekday"

            when {
                diffMillis < 0L -> {
                    val overdueMs = -diffMillis
                    val overdueDays = overdueMs / TOOLBOX_DAY_MS
                    val overdueHours = (overdueMs % TOOLBOX_DAY_MS) / TOOLBOX_HOUR_MS
                    val overdueMins = ((overdueMs % TOOLBOX_HOUR_MS) / 60_000L).coerceAtLeast(1L)
                    val unifiedOverdueLabel = MemoTimeEngine.formatOverdueDuration(overdueMs)
                    val (numStr, unitStr) = when {
                        overdueDays > 0L -> "$overdueDays" to "逾期天"
                        overdueHours > 0L -> "$overdueHours" to "逾期时"
                        else -> "$overdueMins" to "逾期分"
                    }
                    DeadlineReadout(
                        primaryNumber = numStr,
                        unitLabel = unitStr,
                        statusBadge = unifiedOverdueLabel,
                        academicWeekCode = weekCode,
                        exactTimeLabel = exactStr,
                        urgencyTier = 2
                    )
                }
                diffDays == 0 -> {
                    val hoursLeft = (diffMillis / TOOLBOX_HOUR_MS).toInt()
                    val minsLeft = ((diffMillis % TOOLBOX_HOUR_MS) / 60_000L).toInt().coerceAtLeast(1)
                    val (numberStr, unitStr) = if (hoursLeft > 0) {
                        "$hoursLeft" to "剩小时"
                    } else {
                        "$minsLeft" to "剩分钟"
                    }
                    DeadlineReadout(
                        primaryNumber = numberStr,
                        unitLabel = unitStr,
                        statusBadge = "就在今天",
                        academicWeekCode = weekCode,
                        exactTimeLabel = exactStr,
                        urgencyTier = 2
                    )
                }
                diffDays in 1..3 -> {
                    DeadlineReadout(
                        primaryNumber = "$diffDays",
                        unitLabel = "剩余天",
                        statusBadge = "临近冲刺",
                        academicWeekCode = weekCode,
                        exactTimeLabel = exactStr,
                        urgencyTier = 1
                    )
                }
                else -> {
                    DeadlineReadout(
                        primaryNumber = "$diffDays",
                        unitLabel = "剩余天",
                        statusBadge = "稳步推进",
                        academicWeekCode = weekCode,
                        exactTimeLabel = exactStr,
                        urgencyTier = 0
                    )
                }
            }
        }
    }
}

@Composable
private fun DeadlineHeroSpotlightTicket(
    memo: MemoItem,
    currentTimeMillis: Long,
    todayStartMs: Long,
    academicWeekVersion: Int,
    dateFmt: SimpleDateFormat,
    weekdayNames: Array<String>,
    onOpenMemo: () -> Unit,
    onStartFocus: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val readout = rememberDeadlineReadout(
        memo = memo,
        currentTimeMillis = currentTimeMillis,
        todayStartMs = todayStartMs,
        academicWeekVersion = academicWeekVersion,
        dateFmt = dateFmt,
        weekdayNames = weekdayNames
    )
    val accentColor = when (readout.urgencyTier) {
        2 -> MaterialTheme.colorScheme.error
        1 -> extendedColors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val accentContainer = when (readout.urgencyTier) {
        2 -> MaterialTheme.colorScheme.errorContainer
        1 -> extendedColors.warningContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val onAccentContainer = when (readout.urgencyTier) {
        2 -> MaterialTheme.colorScheme.onErrorContainer
        1 -> extendedColors.onWarningContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val catBg = parseCategoryColor(memo.category)
    val catInk = parseCategoryInkColor(memo.category)
    val notchBg = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        shape = CampusShapeTokens.extraLarge,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(highlightColor = accentColor.copy(alpha = 0.42f)),
        shadowElevation = CampusDepth.cardShadowElevation(isRaised = true),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(CampusShapeTokens.extraLarge)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                onClick = onOpenMemo
            )
            .testTag("ddl_wall_item_${memo.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierHorizonGlow(intensity = 0.9f)
        ) {
            // Top Boarding-Pass Main Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header telemetry row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiveBreathingDot(color = accentColor, size = 6.dp)
                        Text(
                            text = "首要截止 · ${readout.statusBadge}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                    }
                    Surface(
                        color = catBg,
                        shape = CampusShapeTokens.extraSmall
                    ) {
                        Text(
                            text = memo.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = catInk,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Giant Tabular Numeral + Title Split
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = readout.primaryNumber,
                            style = ChronoTypography.heroClock.copy(
                                fontSize = 52.sp,
                                lineHeight = 56.sp
                            ),
                            color = accentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        Surface(
                            color = accentContainer,
                            shape = CampusShapeTokens.extraSmall
                        ) {
                            Text(
                                text = readout.unitLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = onAccentContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = memo.title,
                            style = EmphasizedTypography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = readout.academicWeekCode,
                            style = ChronoTypography.telemetryPill,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = readout.exactTimeLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Architectural Perforated Ticket Tear-Line with semicircular side notches
            val dashColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
            ) {
                val centerY = size.height / 2f
                val notchRadius = 7.dp.toPx()
                drawLine(
                    color = dashColor,
                    start = Offset(notchRadius + 6.dp.toPx(), centerY),
                    end = Offset(size.width - notchRadius - 6.dp.toPx(), centerY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
                drawCircle(
                    color = notchBg,
                    radius = notchRadius,
                    center = Offset(0f, centerY)
                )
                drawCircle(
                    color = notchBg,
                    radius = notchRadius,
                    center = Offset(size.width, centerY)
                )
            }

            // Bottom Ticket Stub Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (memo.focusedMinutes > 0) "已投入 ${memo.focusedMinutes}m 专注" else "尚未开启番茄推进",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "点击卡片查看完整统计",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                AtelierPrimaryButton(
                    text = "立刻专注",
                    icon = Icons.Filled.PlayArrow,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    onClick = onStartFocus,
                    modifier = Modifier.testTag("ddl_wall_focus_${memo.id}")
                )
            }
        }
    }
}

@Composable
private fun DeadlineSecondaryTicketCard(
    index: Int,
    memo: MemoItem,
    currentTimeMillis: Long,
    todayStartMs: Long,
    academicWeekVersion: Int,
    dateFmt: SimpleDateFormat,
    weekdayNames: Array<String>,
    onOpenMemo: () -> Unit,
    onStartFocus: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val readout = rememberDeadlineReadout(
        memo = memo,
        currentTimeMillis = currentTimeMillis,
        todayStartMs = todayStartMs,
        academicWeekVersion = academicWeekVersion,
        dateFmt = dateFmt,
        weekdayNames = weekdayNames
    )
    val accentColor = when (readout.urgencyTier) {
        2 -> MaterialTheme.colorScheme.error
        1 -> extendedColors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val catBg = parseCategoryColor(memo.category)
    val catInk = parseCategoryInkColor(memo.category)

    Surface(
        color = CampusDepth.editorialCardContainer(),
        shape = MaterialTheme.shapes.large,
        border = CampusDepth.hairlineBorder(
            highlightColor = if (readout.urgencyTier == 2) accentColor.copy(alpha = 0.35f) else null
        ),
        shadowElevation = CampusDepth.cardShadowElevation(isRaised = false),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                onClick = onOpenMemo
            )
            .testTag("ddl_wall_item_${memo.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left Vertical Urgency Accent Stripe
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(0.76f)
                    .clip(CircleShape)
                    .background(accentColor)
            )

            // Oversized Tabular Number Column
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(62.dp)
            ) {
                Text(
                    text = readout.primaryNumber,
                    style = ChronoTypography.countdownValue.copy(
                        fontSize = 30.sp,
                        lineHeight = 32.sp
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = readout.unitLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Hairline vertical rule
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight(0.68f)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            )

            // Center Metadata
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "#%02d".format(index),
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = catBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = memo.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = catInk,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (memo.priority >= 3L) {
                        Text(
                            text = "紧急",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = memo.title,
                    style = EmphasizedTypography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${readout.academicWeekCode} · ${readout.exactTimeLabel}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 48.dp Quick Focus Play Orb
            IconButton(
                onClick = onStartFocus,
                modifier = Modifier.testTag("ddl_wall_focus_${memo.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "立刻专注",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Tool 3: Anti-Procrastination Picker ("帮我选一个").
 * Draws 1 uncompleted task using weighted randomness (deadline proximity + priority),
 * styled as a tactile Atelier Oracle Card with spring card swap and 1-tap 25m focus launch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcrastinationBreakerSheet(
    uncompletedMemos: List<MemoItem>,
    currentTimeMillis: Long,
    onStartQuick25mFocus: (MemoItem?) -> Unit,
    onOpenMemo: ((MemoItem) -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var drawnMemo by remember(uncompletedMemos.size) {
        mutableStateOf(
            drawWeightedMemo(
                candidates = uncompletedMemos,
                nowMillis = currentTimeMillis,
                excludeId = null
            )
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = { ToolboxSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 28.dp)
                .testTag("procrastination_breaker_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "加权破冰推荐",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "帮我选一个",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uncompletedMemos.isEmpty() || drawnMemo == null) {
                Surface(
                    color = CampusDepth.editorialCardContainer(),
                    shape = CampusShapeTokens.extraLarge,
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .atelierHorizonGlow(intensity = 0.65f)
                            .padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            border = CampusDepth.hairlineBorder(
                                highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = "此刻待办已清",
                            style = EmphasizedTypography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "无需纠结选哪项，不如直接开启一段 25 分钟自由心流",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                AtelierPrimaryButton(
                    text = "25 分钟自由专注",
                    icon = Icons.Filled.PlayArrow,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDismiss()
                        onStartQuick25mFocus(null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("breaker_free_focus_25m_btn")
                )
            } else {
                val reducedMotion = LocalReducedMotion.current
                AnimatedContent(
                    targetState = drawnMemo!!,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (fadeIn(tween(CampusMotion.Panel, easing = CampusMotion.EaseOutCubic)) +
                                slideInHorizontally(
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 440f)
                                ) { width -> width / 8 } +
                                scaleIn(
                                    initialScale = 0.95f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f)
                                )) togetherWith
                                (fadeOut(tween(CampusMotion.Exit, easing = CampusMotion.EaseInQuick)) +
                                    slideOutHorizontally(
                                        animationSpec = tween(CampusMotion.Exit, easing = CampusMotion.EaseInQuick)
                                    ) { width -> -width / 10 } +
                                    scaleOut(
                                        targetScale = 0.96f,
                                        animationSpec = tween(CampusMotion.Exit, easing = CampusMotion.EaseInQuick)
                                    ))
                        }
                    },
                    label = "breaker_drawn_memo_anim"
                ) { targetMemo ->
                    val settleAnim = remember(targetMemo.id) {
                        Animatable(if (reducedMotion) 1f else 0f)
                    }
                    LaunchedEffect(targetMemo.id, reducedMotion) {
                        if (reducedMotion) {
                            settleAnim.snapTo(1f)
                        } else {
                            settleAnim.snapTo(0f)
                            settleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)
                            )
                        }
                    }
                    val effDeadline = MemoTimeEngine.effectiveDeadlineMillis(targetMemo)
                    val catBg = parseCategoryColor(targetMemo.category)
                    val catInk = parseCategoryInkColor(targetMemo.category)
                    val deadlineCaption = if (effDeadline > 0L) {
                        val pres = MemoTimeEngine.formatCardTimePresentation(targetMemo, currentTimeMillis)
                        "${pres.scheduleText} · ${pres.statusBadgeText}"
                    } else {
                        "无固定截止时间 · 适合随时推进"
                    }

                    Surface(
                        color = CampusDepth.editorialCardContainer(),
                        shape = CampusShapeTokens.extraLarge,
                        border = CampusDepth.hairlineBorder(
                            highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                        ),
                        shadowElevation = CampusDepth.cardShadowElevation(isRaised = true),
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val rem = 1f - settleAnim.value
                                rotationZ = 2.0f * rem
                                translationY = 6.dp.toPx() * rem
                            }
                            .testTag("breaker_selected_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .atelierHorizonGlow(intensity = 0.85f)
                                .padding(horizontal = 24.dp, vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "推荐优先推进",
                                style = ChronoTypography.eyebrowCode,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = catBg,
                                    shape = CampusShapeTokens.extraSmall
                                ) {
                                    Text(
                                        text = targetMemo.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = catInk,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                                if (targetMemo.priority >= 2L) {
                                    Surface(
                                        color = if (targetMemo.priority >= 3L) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                        shape = CampusShapeTokens.extraSmall
                                    ) {
                                        Text(
                                            text = if (targetMemo.priority >= 3L) "紧急" else "重要",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (targetMemo.priority >= 3L) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = targetMemo.title,
                                style = EmphasizedTypography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = CampusShapeTokens.pill,
                                border = CampusDepth.hairlineBorder()
                            ) {
                                Text(
                                    text = buildString {
                                        append(deadlineCaption)
                                        if (targetMemo.focusedMinutes > 0) {
                                            append(" · 已专注 ${targetMemo.focusedMinutes}m")
                                        }
                                    },
                                    style = ChronoTypography.telemetryPill,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Dual Pill Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AtelierTonalButton(
                        text = "换一个",
                        icon = Icons.Filled.Refresh,
                        onClick = {
                            if (uncompletedMemos.size <= 1) {
                                onShowMessage("当前仅此一项未完成待办")
                            } else {
                                drawnMemo = drawWeightedMemo(
                                    candidates = uncompletedMemos,
                                    nowMillis = currentTimeMillis,
                                    excludeId = drawnMemo?.id
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("breaker_redraw_btn")
                    )

                    AtelierPrimaryButton(
                        text = "立刻专注 25m",
                        icon = Icons.Filled.PlayArrow,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val target = drawnMemo
                            onDismiss()
                            onStartQuick25mFocus(target)
                        },
                        modifier = Modifier
                            .weight(1.45f)
                            .testTag("breaker_start_25m_btn")
                    )
                }

                if (onOpenMemo != null && drawnMemo != null) {
                    TextButton(
                        onClick = {
                            val target = drawnMemo ?: return@TextButton
                            onDismiss()
                            onOpenMemo(target)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("breaker_edit_memo_link")
                    ) {
                        Text(
                            text = "编辑此待办详情",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun drawWeightedMemo(
    candidates: List<MemoItem>,
    nowMillis: Long,
    excludeId: String?
): MemoItem? {
    if (candidates.isEmpty()) return null
    val pool = if (excludeId != null && candidates.size > 1) {
        candidates.filterNot { it.id == excludeId }
    } else {
        candidates
    }
    if (pool.size == 1) return pool.first()

    val weights = pool.map { memo ->
        val priorityWeight = when {
            memo.priority >= 3L -> 4.0
            memo.priority == 2L -> 2.4
            else -> 1.2
        }
        val effDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
        val deadlineWeight = if (effDeadline <= 0L) {
            1.0
        } else {
            val hoursLeft = (effDeadline - nowMillis) / 3_600_000.0
            when {
                hoursLeft <= 24.0 -> 4.5
                hoursLeft <= 72.0 -> 3.2
                hoursLeft <= 168.0 -> 2.0
                else -> 1.15
            }
        }
        priorityWeight * deadlineWeight
    }

    val total = weights.sum()
    if (total <= 0.0) return pool.random()
    var r = Random.nextDouble() * total
    pool.forEachIndexed { idx, memo ->
        r -= weights[idx]
        if (r <= 0.0) return memo
    }
    return pool.last()
}

/**
 * Tool 4: Frequent Campus Task Template Library ("高频任务模板库").
 * Backed by SharedPreferences + JSON ([StudyTemplateStore]) without altering Room schema.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskTemplateLibrarySheet(
    categories: List<CategoryTag>,
    currentTimeMillis: Long,
    onApplyTemplateAsProject: (projectTitle: String, subtasks: List<SuggestedSubtask>) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var templates by remember { mutableStateOf(StudyTemplateStore.loadTemplates(context)) }
    var editingTemplate by remember { mutableStateOf<StudyTaskTemplate?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var applyingTemplate by remember { mutableStateOf<StudyTaskTemplate?>(null) }

    val availableCategories = remember(categories) {
        val defaults = listOf("课程作业", "考试复习", "科研实验", "个人", "工作", "社团活动")
        (categories.map { it.name } + defaults).distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = { ToolboxSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 28.dp)
                .testTag("task_template_library_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "共 ${templates.size} 套模板",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "高频任务模板",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "一键套用学业流程模板",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Full-width / clean action bar for New Template
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AtelierTonalButton(
                    text = "新建模板",
                    icon = Icons.Filled.Add,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    onClick = {
                        isCreatingNew = true
                        editingTemplate = StudyTaskTemplate(
                            id = UUID.randomUUID().toString(),
                            title = "",
                            defaultCategory = availableCategories.firstOrNull() ?: "课程作业",
                            defaultDays = 5,
                            steps = listOf(""),
                            isBuiltIn = false
                        )
                    },
                    modifier = Modifier.testTag("add_template_btn")
                )

                if (templates.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            templates = StudyTemplateStore.resetBuiltIns(context)
                            onShowMessage("已恢复内置校园模板")
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "重置内置",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (templates.isEmpty()) {
                Surface(
                    color = CampusDepth.editorialCardContainer(),
                    shape = MaterialTheme.shapes.large,
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MinimalistLineArtEmptyState(
                        motif = EmptyStateMotif.NOTES,
                        title = "暂无保存的模板",
                        subtitle = "一键套用学业流程模板，或自定义专属任务流程",
                        actionLabel = "恢复内置模板",
                        onAction = {
                            templates = StudyTemplateStore.resetBuiltIns(context)
                            onShowMessage("已恢复内置校园模板")
                        },
                        verticalPadding = 28.dp
                    )
                }
            } else {
                templates.forEach { tpl ->
                    val catBg = parseCategoryColor(tpl.defaultCategory)
                    val catInk = parseCategoryInkColor(tpl.defaultCategory)

                    Surface(
                        color = CampusDepth.editorialCardContainer(),
                        shape = MaterialTheme.shapes.large,
                        border = CampusDepth.hairlineBorder(),
                        shadowElevation = CampusDepth.cardShadowElevation(isRaised = false),
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_card_${tpl.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = tpl.title,
                                        style = EmphasizedTypography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = catBg,
                                            shape = CampusShapeTokens.extraSmall
                                        ) {
                                            Text(
                                                text = tpl.defaultCategory,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = catInk,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = "${tpl.steps.size} 步 · 建议 ${tpl.defaultDays} 天",
                                            style = ChronoTypography.eyebrowCode,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            isCreatingNew = false
                                            editingTemplate = tpl
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "编辑模板",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = templates.filterNot { it.id == tpl.id }
                                            templates = updated
                                            StudyTemplateStore.saveTemplates(context, updated)
                                            onShowMessage("已删除模板「${tpl.title}」")
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "删除模板",
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Numbered Step Pills Preview
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tpl.steps.take(6).forEachIndexed { stepIdx, stepLabel ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        shape = CampusShapeTokens.extraSmall,
                                        border = CampusDepth.hairlineBorder()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "%02d".format(stepIdx + 1),
                                                style = ChronoTypography.eyebrowCode,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = stepLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (tpl.steps.size > 6) {
                                    AtelierTag(
                                        text = "+${tpl.steps.size - 6} 步",
                                        isTabular = true
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                AtelierPrimaryButton(
                                    text = "应用模板",
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    onClick = { applyingTemplate = tpl },
                                    modifier = Modifier.testTag("apply_template_btn_${tpl.id}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Template Editor Dialog (Create / Edit)
    editingTemplate?.let { target ->
        TemplateEditorDialog(
            initialTemplate = target,
            isCreatingNew = isCreatingNew,
            availableCategories = availableCategories,
            onSave = { saved ->
                val updated = if (isCreatingNew) {
                    listOf(saved) + templates
                } else {
                    templates.map { if (it.id == saved.id) saved else it }
                }
                templates = updated
                StudyTemplateStore.saveTemplates(context, updated)
                editingTemplate = null
                onShowMessage(if (isCreatingNew) "已新建模板「${saved.title}」" else "已更新模板「${saved.title}」")
            },
            onDismiss = { editingTemplate = null }
        )
    }

    // Apply Template Configuration Dialog
    applyingTemplate?.let { target ->
        ApplyTemplateConfigDialog(
            template = target,
            availableCategories = availableCategories,
            currentTimeMillis = currentTimeMillis,
            onConfirm = { topicName, targetDeadlineMs, chosenCategory ->
                val todayStart = MemoViewModel.normalizeToStartOfDay(currentTimeMillis)
                val targetStart = MemoViewModel.normalizeToStartOfDay(targetDeadlineMs)
                val totalDays = ((targetStart - todayStart) / TOOLBOX_DAY_MS).toInt().coerceAtLeast(0)
                val cleanSteps = target.steps.map { it.trim() }.filter { it.isNotEmpty() }

                val generatedSubtasks = cleanSteps.mapIndexed { idx, stepText ->
                    val dayOffset = when {
                        totalDays <= 0 -> 0
                        idx == cleanSteps.lastIndex -> totalDays
                        else -> {
                            val ratio = (idx + 1).toDouble() / cleanSteps.size.toDouble()
                            val minDay = if (totalDays >= cleanSteps.size) 1 else 0
                            kotlin.math.round(totalDays * ratio).toInt().coerceIn(minDay, totalDays)
                        }
                    }
                    SuggestedSubtask(
                        title = "阶段${idx + 1}：$topicName · $stepText",
                        content = "来自模板「${target.title}」第 ${idx + 1}/${cleanSteps.size} 步：$stepText",
                        category = chosenCategory,
                        daysFromNow = dayOffset,
                        priority = if (idx == cleanSteps.lastIndex) 3L else 2L,
                        isSelected = true
                    )
                }

                applyingTemplate = null
                onDismiss()
                onApplyTemplateAsProject(topicName, generatedSubtasks)
            },
            onDismiss = { applyingTemplate = null }
        )
    }
}

@Composable
private fun TemplateEditorDialog(
    initialTemplate: StudyTaskTemplate,
    isCreatingNew: Boolean,
    availableCategories: List<String>,
    onSave: (StudyTaskTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember(initialTemplate.id) { mutableStateOf(initialTemplate.title) }
    var selectedCategory by remember(initialTemplate.id) { mutableStateOf(initialTemplate.defaultCategory) }
    var defaultDays by remember(initialTemplate.id) { mutableIntStateOf(initialTemplate.defaultDays) }
    val stepsList = remember(initialTemplate.id) {
        mutableStateListOf<String>().apply {
            addAll(initialTemplate.steps.ifEmpty { listOf("") })
        }
    }

    val cleanSteps = stepsList.map { it.trim() }.filter { it.isNotEmpty() }
    val canSave = titleInput.trim().isNotEmpty() && cleanSteps.isNotEmpty()

    AtelierDialog(
        onDismissRequest = onDismiss,
        title = if (isCreatingNew) "新建任务模板" else "编辑模板",
        actions = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("取消")
            }
            AtelierPrimaryButton(
                text = "保存模板",
                enabled = canSave,
                onClick = {
                    onSave(
                        initialTemplate.copy(
                            title = titleInput.trim(),
                            defaultCategory = selectedCategory,
                            defaultDays = defaultDays,
                            steps = cleanSteps
                        )
                    )
                },
                modifier = Modifier.testTag("template_editor_save_btn")
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AtelierTextField(
                value = titleInput,
                onValueChange = { titleInput = it.take(40) },
                placeholder = "模板名称（例如：课程大作业提交流程）",
                modifier = Modifier.testTag("template_editor_title_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "默认分类",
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
                    availableCategories.forEach { cat ->
                        ToolboxSelectPill(
                            label = cat,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }
            }

            Surface(
                color = CampusDepth.editorialCardContainer(),
                shape = MaterialTheme.shapes.medium,
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "默认周期",
                        style = EmphasizedTypography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (defaultDays > 1) defaultDays -= 1 },
                            enabled = defaultDays > 1
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "减少 1 天", modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = "${defaultDays} 天",
                            style = ChronoTypography.telemetryPill,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        IconButton(
                            onClick = { if (defaultDays < 60) defaultDays += 1 },
                            enabled = defaultDays < 60
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "增加 1 天", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "任务步骤（${stepsList.size}/10）",
                    style = EmphasizedTypography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { if (stepsList.size < 10) stepsList.add("") },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("+ 加一步", style = EmphasizedTypography.labelLarge)
                }
            }

            stepsList.forEachIndexed { idx, stepValue ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AtelierTextField(
                        value = stepValue,
                        onValueChange = { stepsList[idx] = it.take(50) },
                        placeholder = "第 ${idx + 1} 步内容",
                        modifier = Modifier.weight(1f)
                    )
                    if (stepsList.size > 1) {
                        IconButton(onClick = { stepsList.removeAt(idx) }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "删除步骤",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplyTemplateConfigDialog(
    template: StudyTaskTemplate,
    availableCategories: List<String>,
    currentTimeMillis: Long,
    onConfirm: (topicName: String, targetDeadlineMillis: Long, category: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var topicName by remember(template.id) { mutableStateOf(template.title) }
    var selectedCategory by remember(template.id) { mutableStateOf(template.defaultCategory) }
    var targetDeadlineMillis by remember(template.id) {
        mutableLongStateOf(
            MemoViewModel.normalizeToStartOfDay(currentTimeMillis) + template.defaultDays.toLong() * TOOLBOX_DAY_MS
        )
    }

    val dateLabel = remember(targetDeadlineMillis) {
        val fmt = SimpleDateFormat("M月d日", Locale.CHINA).format(Date(targetDeadlineMillis))
        val weekTag = CampusAcademicHelper.formatShortWeekTag(context, targetDeadlineMillis)
        "$fmt · $weekTag"
    }

    var showDeadlineDatePicker by remember { mutableStateOf(false) }

    AtelierDialog(
        onDismissRequest = onDismiss,
        eyebrow = "共 ${template.steps.size} 步",
        title = "应用「${template.title}」",
        actions = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("取消")
            }
            AtelierPrimaryButton(
                text = "生成 ${template.steps.size} 项待办",
                onClick = {
                    val finalTopic = topicName.trim().ifEmpty { template.title }
                    onConfirm(finalTopic, targetDeadlineMillis, selectedCategory)
                },
                modifier = Modifier.testTag("apply_template_confirm_btn")
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AtelierTextField(
                value = topicName,
                onValueChange = { topicName = it.take(50) },
                placeholder = "任务主题名（例如：《模电》实验二报告）",
                modifier = Modifier.testTag("apply_template_topic_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "最终截止日期",
                    style = EmphasizedTypography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = CampusDepth.editorialCardContainer(),
                    shape = MaterialTheme.shapes.medium,
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button) {
                            showDeadlineDatePicker = true
                        }
                        .testTag("apply_template_date_picker")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = dateLabel,
                                style = ChronoTypography.telemetryPill,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "修改日期",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "分类标签",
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
                    availableCategories.forEach { cat ->
                        ToolboxSelectPill(
                            label = cat,
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }
            }
        }
    }

    if (showDeadlineDatePicker) {
        com.example.ui.components.AtelierDatePickerDialog(
            initialMillis = targetDeadlineMillis,
            title = "选择最终截止日期",
            confirmLabel = "确认日期",
            onDismissRequest = { showDeadlineDatePicker = false },
            onConfirm = { y, m, d ->
                showDeadlineDatePicker = false
                val picked = Calendar.getInstance().apply {
                    set(y, m, d, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val todayStart = MemoViewModel.normalizeToStartOfDay(currentTimeMillis)
                targetDeadlineMillis = picked.coerceAtLeast(todayStart)
            }
        )
    }
}

@Composable
internal fun ToolboxSelectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CampusShapeTokens.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = CampusDepth.hairlineBorder(
            highlightColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.52f) else null
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CampusShapeTokens.pill)
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
