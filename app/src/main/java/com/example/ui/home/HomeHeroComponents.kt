package com.example.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TodayProgress
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import com.example.ui.components.AtelierTag
import com.example.ui.components.CampusHaptic
import com.example.ui.components.ChronoBadge
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.MinimalistCheckCircle
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.campusPressable
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.solidSecondaryOnContainer
import com.example.ui.viewmodel.TaskStatusFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Hero Moment · Flighty-inspired DDL Radar Cockpit Card:
 * Lets students grasp their most urgent deadline within 3 seconds via split tabular-nums
 * horology digits (DD / HH / MM), a live urgency pressure hairline, direct Pomodoro focus CTA,
 * and one-tap system clock alarm sync.
 */
@Composable
internal fun UrgentDDLCountdownBanner(
    urgentMemos: List<MemoItem>,
    currentTimeMillis: Long,
    onMemoClick: (MemoItem) -> Unit,
    onStartFocusClick: (MemoItem) -> Unit,
    onSyncAlarmClick: (MemoItem) -> Unit,
    overdueMemos: List<MemoItem> = emptyList(),
    showOverdueStrip: Boolean = false,
    onPostponeAllOverdue: () -> Unit = {}
) {
    if (urgentMemos.isEmpty()) return

    val cardShape = MaterialTheme.shapes.large
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { urgentMemos.size }
    )

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(0.dp),
        pageSpacing = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .testTag("urgent_ddl_pager")
    ) { page ->
        val activeMemo = urgentMemos.getOrNull(page) ?: return@HorizontalPager
        val minuteBucket = currentTimeMillis / 60_000L
        val bannerState = remember(
            activeMemo.id,
            activeMemo.startTimeMillis,
            activeMemo.deadlineMillis,
            activeMemo.isAllDay,
            minuteBucket
        ) {
            MemoTimeEngine.computeBannerCountdownState(activeMemo, currentTimeMillis)
        }
        val phase = remember(activeMemo.id, activeMemo.deadlineMillis, activeMemo.isAllDay, minuteBucket) {
            MemoTimeEngine.resolvePhase(activeMemo, currentTimeMillis)
        }
        val isOverdue = phase == MemoLifecyclePhase.OVERDUE
        val isVeryUrgent = bannerState.isUrgent

        val containerBg = when {
            isOverdue -> MaterialTheme.colorScheme.errorContainer
            isVeryUrgent -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        }
        val contentPrimary = when {
            isOverdue -> MaterialTheme.colorScheme.onErrorContainer
            isVeryUrgent -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        }
        val accentColor = when {
            isOverdue -> MaterialTheme.colorScheme.error
            isVeryUrgent -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.primary
        }

        val diff = bannerState.targetMillis - currentTimeMillis
        val absDiff = abs(diff)
        val days = absDiff / (1000L * 60 * 60 * 24)
        val hours = (absDiff % (1000L * 60 * 60 * 24)) / (1000L * 60 * 60)
        val minutes = (absDiff % (1000L * 60 * 60)) / (1000L * 60)
        val pressureFraction = when {
            isOverdue -> 1f
            diff <= 6L * 3600_000L -> 0.92f
            diff <= 24L * 3600_000L -> 0.76f
            diff <= 72L * 3600_000L -> 0.52f
            else -> 0.28f
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .campusPressable(
                    pressedScale = 0.988f,
                    haptic = CampusHaptic.LIGHT_CLICK,
                    onClick = { onMemoClick(activeMemo) }
                )
                .testTag("urgent_ddl_card"),
            shape = CampusShapeTokens.largeIncreased,
            color = containerBg,
            contentColor = contentPrimary,
            border = null,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            val secondaryContainerInk = MaterialTheme.colorScheme.solidSecondaryOnContainer(
                container = containerBg,
                onContainer = contentPrimary,
                strength = 0.78f
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .atelierHorizonGlow(intensity = 0.6f)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Row 1: Live Radar Telemetry Eyebrow + Spring-expanding Pager Dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val context = LocalContext.current
                    val weekTag = remember(bannerState.targetMillis) {
                        CampusAcademicHelper.formatShortWeekTag(context, bannerState.targetMillis)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        LiveBreathingDot(color = accentColor, size = 6.dp)
                        Text(
                            text = if (isOverdue) "已逾期 · ${activeMemo.category} · $weekTag" else "临近截止 · ${activeMemo.category} · $weekTag",
                            style = ChronoTypography.eyebrowCode,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (urgentMemos.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(urgentMemos.size.coerceAtMost(6)) { dotIndex ->
                                val isCurrentDot = dotIndex == (page % 6)
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isCurrentDot) 16.dp else 5.dp,
                                    animationSpec = CampusMotion.dockMorphSpring(),
                                    label = "ddl_radar_dot_$dotIndex"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(width = dotWidth, height = 5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCurrentDot) accentColor else contentPrimary.copy(alpha = 0.28f)
                                        )
                                )
                            }
                        }
                    }
                }

                // Row 2: Hero Task Title (2-line protected for long Chinese titles)
                Text(
                    text = activeMemo.title,
                    style = EmphasizedTypography.titleLarge,
                    color = contentPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Row 3: Split Horology Tabular Countdown Digits (DD / HH / MM)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorologyDigitTile(
                        value = days.toString().padStart(2, '0'),
                        unit = "天",
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f)
                    )
                    HorologyDigitTile(
                        value = hours.toString().padStart(2, '0'),
                        unit = "时",
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f)
                    )
                    HorologyDigitTile(
                        value = minutes.toString().padStart(2, '0'),
                        unit = "分",
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Urgency Pressure Hairline Track + Status Label
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    LinearProgressIndicator(
                        progress = { pressureFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape),
                        color = accentColor,
                        trackColor = contentPrimary.copy(alpha = 0.14f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (isOverdue) {
                                    MemoTimeEngine.formatOverdueDuration(absDiff)
                                } else {
                                    bannerState.statusLabel
                                },
                                style = ChronoTypography.eyebrowCode,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bannerState.scheduleSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryContainerInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { onSyncAlarmClick(activeMemo) },
                                modifier = Modifier.testTag("urgent_ddl_sync_alarm_btn")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.AccessAlarm,
                                            contentDescription = "同步至系统闹钟",
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = { onStartFocusClick(activeMemo) },
                                shape = CampusShapeTokens.pill,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = if (isOverdue) {
                                        MaterialTheme.colorScheme.onError
                                    } else if (isVeryUrgent) {
                                        MaterialTheme.colorScheme.onSecondary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    }
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("urgent_ddl_start_focus_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "开始专注",
                                    style = EmphasizedTypography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Integrated compact overdue rescue strip to avoid double-card vertical stacking
                if (showOverdueStrip && overdueMemos.isNotEmpty()) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = accentColor.copy(alpha = 0.20f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("overdue_rescue_card"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            LiveBreathingDot(color = MaterialTheme.colorScheme.error, size = 6.dp)
                            Text(
                                text = "共 ${overdueMemos.size} 项已逾期 · 可一键顺延至明天",
                                style = MaterialTheme.typography.labelMedium,
                                color = contentPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onPostponeAllOverdue,
                            shape = CampusShapeTokens.pill,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("postpone_all_overdue_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreTime,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "顺延明天",
                                style = EmphasizedTypography.labelMedium,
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

@Composable
private fun HorologyDigitTile(
    value: String,
    unit: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CampusShapeTokens.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = value,
                style = ChronoTypography.countdownValue.copy(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ),
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = unit,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun OverdueTasksRescueCard(
    overdueMemos: List<MemoItem>,
    onPostponeAllToTomorrow: () -> Unit,
    onItemClick: (MemoItem) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overdue_rescue_card"),
        shape = CampusShapeTokens.largeIncreased,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        border = null,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { overdueMemos.firstOrNull()?.let(onItemClick) }
                .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                LiveBreathingDot(color = MaterialTheme.colorScheme.error, size = 6.dp)
                Text(
                    text = "${overdueMemos.size} 项已逾期 · ${overdueMemos.firstOrNull()?.title.orEmpty()}",
                    style = EmphasizedTypography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onPostponeAllToTomorrow,
                shape = CampusShapeTokens.pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("postpone_all_overdue_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreTime,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "顺延明天",
                    style = EmphasizedTypography.labelMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun NotificationPermissionHintBanner(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notification_permission_banner"),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        border = null,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "未开启通知权限，DDL 提醒将无法弹出",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClick = onOpenSettings
                    )
                    .testTag("open_notification_settings_btn")
            ) {
                Surface(
                    shape = CampusShapeTokens.pill,
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.height(36.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "去开启",
                            style = EmphasizedTypography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_notification_banner_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "暂不提示",
                    tint = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.76f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun TodayMinimalistHeader(
    todayMemos: List<MemoItem>,
    todayProgress: TodayProgress,
    currentTimeMillis: Long,
    onItemClick: (MemoItem) -> Unit,
    onToggleComplete: (MemoItem) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val monthDayFormat = remember { SimpleDateFormat("MM.dd", Locale.CHINA) }
    val weekdayFormat = remember { SimpleDateFormat("EEEE", Locale.CHINA) }
    val date = remember(currentTimeMillis) { Date(currentTimeMillis) }
    val monthDay = remember(currentTimeMillis) { monthDayFormat.format(date) }
    val weekday = remember(currentTimeMillis) { weekdayFormat.format(date) }

    val totalCount = todayProgress.totalCount
    val pendingCount = todayProgress.pendingCount
    val completedCount = todayProgress.completedCount
    val completionFraction = todayProgress.progressFraction
    val animatedProgress by animateFloatAsState(
        targetValue = completionFraction,
        animationSpec = if (reducedMotion) snap() else CampusMotion.effectsDefault(),
        label = "today_completion_progress"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .testTag("today_todo_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "今日 · $monthDay $weekday",
                    style = ChronoTypography.eyebrowCode,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "今日聚焦",
                    style = EmphasizedTypography.headlineMedium.copy(
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val badgeLabel = when {
                totalCount == 0 -> "今日清闲"
                pendingCount == 0 -> "全部完成 $completedCount/$totalCount"
                else -> "进度 $completedCount/$totalCount"
            }
            val reducedMotionToday = LocalReducedMotion.current
            androidx.compose.animation.AnimatedContent(
                targetState = badgeLabel,
                transitionSpec = {
                    if (reducedMotionToday) {
                        androidx.compose.animation.fadeIn(tween(80)) togetherWith androidx.compose.animation.fadeOut(tween(80))
                    } else {
                        (androidx.compose.animation.slideInVertically(tween(180)) { it / 2 } + androidx.compose.animation.fadeIn(tween(180)))
                            .togetherWith(
                                androidx.compose.animation.slideOutVertically(tween(180)) { -it / 2 } + androidx.compose.animation.fadeOut(tween(140))
                            )
                    }
                },
                label = "today_progress_odometer"
            ) { animatedBadgeText ->
                ChronoBadge(
                    text = animatedBadgeText,
                    containerColor = if (totalCount > 0 && pendingCount == 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (totalCount > 0 && pendingCount == 0) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.testTag("today_progress_badge")
                )
            }
        }

        if (totalCount > 0) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .testTag("today_progress_bar"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }

        if (todayMemos.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                todayMemos.forEachIndexed { index, memo ->
                    val catColor = parseCategoryColor(memo.category)
                    val catInk = parseCategoryInkColor(memo.category)
                    val pillText = MemoTimeEngine.formatTodayCardPill(memo, currentTimeMillis)
                    val itemPhase = MemoTimeEngine.resolvePhase(memo, currentTimeMillis)
                    val isItemOverdue = !memo.isCompleted && itemPhase == MemoLifecyclePhase.OVERDUE
                    val groupedShape = com.example.ui.theme.atelierGroupedItemShape(
                        index = index,
                        count = todayMemos.size
                    )

                    Surface(
                        color = if (memo.isCompleted) {
                            MaterialTheme.colorScheme.surfaceContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = groupedShape,
                        border = if (isItemOverdue) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.34f))
                        } else {
                            null
                        },
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(groupedShape)
                            .campusPressable(
                                pressedScale = 0.988f,
                                haptic = CampusHaptic.LIGHT_CLICK,
                                onClick = { onItemClick(memo) }
                            )
                            .testTag("today_todo_item_${memo.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 12.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MinimalistCheckCircle(
                                checked = memo.isCompleted,
                                onCheckedChange = { onToggleComplete(memo) },
                                circleSize = 20.dp,
                                accentColor = if (isItemOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                uncheckedBorderColor = if (isItemOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.testTag("today_todo_checkbox_${memo.id}")
                            )

                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(16.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                    .background(catInk.copy(alpha = if (memo.isCompleted) 0.42f else 0.85f))
                            )

                            Spacer(modifier = Modifier.width(10.dp))

                            Text(
                                text = memo.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = if (memo.isCompleted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textDecoration = if (memo.isCompleted) TextDecoration.LineThrough else null,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            AtelierTag(
                                text = pillText,
                                isTabular = true,
                                containerColor = when {
                                    memo.isCompleted -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    isItemOverdue -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                },
                                contentColor = when {
                                    memo.isCompleted -> MaterialTheme.colorScheme.onSurfaceVariant
                                    isItemOverdue -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )

                            Spacer(modifier = Modifier.width(4.dp))

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "点击进入编辑页",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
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
internal fun MinimalistFilterBar(
    categories: List<CategoryTag>,
    selectedCategory: String,
    statusFilter: TaskStatusFilter,
    filteredCount: Int,
    hasItems: Boolean,
    hasProjectGroups: Boolean,
    groupByProject: Boolean,
    isBatchMode: Boolean,
    onSelectCategory: (String) -> Unit,
    onOpenManageCategories: () -> Unit,
    onSelectStatusFilter: (TaskStatusFilter) -> Unit,
    onToggleGroupByProject: () -> Unit,
    onToggleBatchMode: () -> Unit
) {
    var statusMenuExpanded by remember { mutableStateOf(false) }
    val hasActiveFilterOrMode = statusFilter != TaskStatusFilter.ALL || groupByProject || isBatchMode

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Soft tonal category strip with trailing fading edge & 16dp end clearance
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalFadingEdge()
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 16.dp)
                    .testTag("category_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AtelierCategoryFilterPill(
                    label = "全部",
                    selected = selectedCategory == "全部",
                    dotColor = null,
                    dotBorderColor = null,
                    onClick = { onSelectCategory("全部") }
                )

                categories.forEach { cat ->
                    AtelierCategoryFilterPill(
                        label = cat.name,
                        selected = selectedCategory == cat.name,
                        dotColor = parseCategoryColor(cat.name),
                        dotBorderColor = parseCategoryInkColor(cat.name),
                        onClick = { onSelectCategory(cat.name) }
                    )
                }

                IconButton(
                    onClick = onOpenManageCategories,
                    modifier = Modifier.testTag("add_category_chip")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "管理分类标签",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))
            }

            // Right: Minimal filter/status icon button (replaces redundant "全部 · 0 v" text pill)
            Box {
                IconButton(
                    onClick = { statusMenuExpanded = true },
                    modifier = Modifier.testTag("status_filter_switcher")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (hasActiveFilterOrMode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
                        },
                        border = if (hasActiveFilterOrMode) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
                        } else {
                            null
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = "筛选与列表操作",
                                tint = if (hasActiveFilterOrMode) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            if (hasActiveFilterOrMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }

                DropdownMenu(
                    expanded = statusMenuExpanded,
                    onDismissRequest = { statusMenuExpanded = false }
                ) {
                    TaskStatusFilter.entries.forEach { filter ->
                        val isCurrent = statusFilter == filter
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = filter.label,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            trailingIcon = if (isCurrent) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            onClick = {
                                statusMenuExpanded = false
                                onSelectStatusFilter(filter)
                            }
                        )
                    }
                    if (hasProjectGroups) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (groupByProject) "取消按项目折叠" else "按项目折叠展示",
                                    fontWeight = if (groupByProject) FontWeight.Bold else FontWeight.Normal,
                                    color = if (groupByProject) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Timeline,
                                    contentDescription = null,
                                    tint = if (groupByProject) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            onClick = {
                                statusMenuExpanded = false
                                onToggleGroupByProject()
                            }
                        )
                    }
                    if (hasItems || isBatchMode) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Text(text = if (isBatchMode) "退出批量管理" else "批量管理")
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            onClick = {
                                statusMenuExpanded = false
                                onToggleBatchMode()
                            },
                            modifier = Modifier.testTag("toggle_batch_mode_chip")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AtelierCategoryFilterPill(
    label: String,
    selected: Boolean,
    dotColor: androidx.compose.ui.graphics.Color?,
    dotBorderColor: androidx.compose.ui.graphics.Color?,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f)
        },
        animationSpec = CampusMotion.effectsFast(),
        label = "cat_pill_bg_$label"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = CampusMotion.effectsFast(),
        label = "cat_pill_fg_$label"
    )

    Surface(
        shape = CampusShapeTokens.pill,
        color = bgColor,
        contentColor = fgColor,
        border = null,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CampusShapeTokens.pill)
            .clickable(role = Role.Tab, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        ) {
            if (dotColor != null && !selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(
                            width = 1.dp,
                            color = (dotBorderColor ?: MaterialTheme.colorScheme.outline).copy(alpha = 0.6f),
                            shape = CircleShape
                        )
                )
            }
            Text(
                text = label,
                style = if (selected) EmphasizedTypography.labelMedium else MaterialTheme.typography.labelMedium,
                color = fgColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun MinimalistPoeticEmptyState(
    isSearching: Boolean,
    statusFilter: TaskStatusFilter,
    modifier: Modifier = Modifier,
    onCreateFirstMemo: (() -> Unit)? = null
) {
    val poeticLine = when {
        isSearching -> "未寻得相关记录，换个关键词试试"
        statusFilter == TaskStatusFilter.COMPLETED -> "尚无已完成的足迹，慢慢来"
        else -> "此刻清净，记下一件重要的事"
    }
    val subLine = when {
        isSearching -> "支持按标题、课程名或正文关键词检索"
        statusFilter == TaskStatusFilter.COMPLETED -> "右滑任务卡片或轻点勾选圆圈即可完成打卡"
        else -> "点击下方按钮或右下角加号，快速记录课程 DDL 或灵感"
    }
    val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.44f)
    val accentStroke = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("home_poetic_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = CampusDepth.hairlineBorder(),
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(36.dp)) {
                    val w = size.width
                    val h = size.height
                    val thinStroke = Stroke(
                        width = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )

                    val leafPath = Path().apply {
                        moveTo(w * 0.24f, h * 0.78f)
                        cubicTo(
                            w * 0.18f, h * 0.36f,
                            w * 0.44f, h * 0.16f,
                            w * 0.80f, h * 0.20f
                        )
                        cubicTo(
                            w * 0.78f, h * 0.56f,
                            w * 0.58f, h * 0.78f,
                            w * 0.24f, h * 0.78f
                        )
                    }
                    drawPath(path = leafPath, color = strokeColor, style = thinStroke)

                    drawLine(
                        color = accentStroke,
                        start = Offset(w * 0.16f, h * 0.86f),
                        end = Offset(w * 0.68f, h * 0.32f),
                        strokeWidth = 1.35.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        Text(
            text = poeticLine,
            style = EmphasizedTypography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = 0.3.sp,
            textAlign = TextAlign.Center
        )
        Text(
            text = subLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (!isSearching && statusFilter != TaskStatusFilter.COMPLETED && onCreateFirstMemo != null) {
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onCreateFirstMemo,
                shape = CampusShapeTokens.pill,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("empty_state_create_memo_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "新建第一条待办",
                    style = EmphasizedTypography.labelLarge
                )
            }
        }
    }
}
