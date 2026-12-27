package com.example.ui.home

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChecklistSafeguardParser
import com.example.data.model.MemoItem
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import com.example.system.SyncDialogImmersiveSystemBars
import com.example.system.atelierImeNavigationPadding
import com.example.ui.components.AtelierTag
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal const val KEY_EVENING_TRIAGE_DONE_DATE = "evening_triage_done_date"

internal fun formatTriageDateKey(timeMillis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMillis))

internal fun selectEveningTriageCandidates(
    allMemos: List<MemoItem>,
    nowMillis: Long
): List<MemoItem> {
    val startOfDay = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val endOfDay = startOfDay + 24L * 60L * 60L * 1000L

    return allMemos
        .asSequence()
        .filter { !it.isCompleted }
        .filter { memo ->
            val eff = MemoTimeEngine.effectiveDeadlineMillis(memo)
            eff > 0L && eff < endOfDay
        }
        .sortedWith(
            compareBy<MemoItem> {
                val phase = MemoTimeEngine.resolvePhase(it, nowMillis)
                if (phase == MemoLifecyclePhase.OVERDUE) 0 else 1
            }.thenBy { MemoTimeEngine.effectiveDeadlineMillis(it) }
        )
        .toList()
}

internal fun shouldShowEveningTriageBanner(
    nowMillis: Long,
    eveningHour: Int,
    eveningMinute: Int,
    candidateCount: Int,
    doneDateKey: String?
): Boolean {
    if (candidateCount <= 0) return false
    val todayKey = formatTriageDateKey(nowMillis)
    if (doneDateKey == todayKey) return false
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val currentMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val triggerMinutes = eveningHour.coerceIn(0, 23) * 60 + eveningMinute.coerceIn(0, 59)
    return currentMinutes >= triggerMinutes
}

internal fun markEveningTriageDoneToday(context: Context, nowMillis: Long) {
    context.getSharedPreferences("campus_ddl_theme_prefs", Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_EVENING_TRIAGE_DONE_DATE, formatTriageDateKey(nowMillis))
        .apply()
}

internal fun readEveningTriageDoneDate(context: Context): String? {
    return context.getSharedPreferences("campus_ddl_theme_prefs", Context.MODE_PRIVATE)
        .getString(KEY_EVENING_TRIAGE_DONE_DATE, null)
}

@Composable
internal fun EveningTriageBanner(
    pendingCount: Int,
    onOpenTriage: () -> Unit,
    onDismissForToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onOpenTriage)
            .testTag("evening_triage_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "今日还有 $pendingCount 项未收尾",
                    style = EmphasizedTypography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "花 30 秒整理一下，明天醒来更轻松",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onDismissForToday,
                modifier = Modifier.testTag("evening_triage_banner_dismiss_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "今晚不再提醒",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EveningTriageSheet(
    candidates: List<MemoItem>,
    currentTimeMillis: Long,
    onCompleteMemo: (MemoItem) -> Unit,
    onPostponeOneDay: (MemoItem) -> Unit,
    onAllFinished: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current

    // Snapshot initial queue so cards advance smoothly one by one
    val queue = remember { candidates.toList() }
    var currentIndex by remember { mutableIntStateOf(0) }
    var completedCount by remember { mutableIntStateOf(0) }
    var postponedCount by remember { mutableIntStateOf(0) }
    var safeguardMemo by remember { mutableStateOf<MemoItem?>(null) }

    val currentMemo = queue.getOrNull(currentIndex)
    val isFinished = currentMemo == null

    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }

    LaunchedEffect(currentIndex) {
        offsetX.snapTo(0f)
        offsetY.snapTo(0f)
    }

    fun advanceCard() {
        currentIndex += 1
    }

    fun requestComplete(memo: MemoItem) {
        val unchecked = ChecklistSafeguardParser.extractUncheckedItems(memo.plainContent)
        if (unchecked.isNotEmpty()) {
            safeguardMemo = memo
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onCompleteMemo(memo)
            completedCount += 1
            advanceCard()
        }
    }

    fun requestPostpone(memo: MemoItem) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onPostponeOneDay(memo)
        postponedCount += 1
        advanceCard()
    }

    fun requestSkipLater() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        advanceCard()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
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
        SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding)
                .padding(bottom = 24.dp)
                .testTag("evening_triage_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "睡前 30 秒 · 今日收尾",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isFinished) {
                            "已完成全部待办整理"
                        } else {
                            "整理进度 ${currentIndex + 1} / ${queue.size} · 左右滑或轻点决策"
                        },
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("evening_triage_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭今日收尾",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Progress bar
            val progress = if (queue.isEmpty()) 1f else (currentIndex.toFloat() / queue.size.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            if (isFinished) {
                // Warm completion card
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("evening_triage_completed_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "今日已清空，安心休息吧",
                            style = EmphasizedTypography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "本次标记完成 $completedCount 项 · 顺延至明天 $postponedCount 项",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onAllFinished,
                            shape = CampusShapeTokens.pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("evening_triage_done_btn")
                        ) {
                            Text("完成", style = EmphasizedTypography.labelLarge)
                        }
                    }
                }
            } else {
                val thresholdPx = with(density) { 105.dp.toPx() }
                val downThresholdPx = with(density) { 88.dp.toPx() }

                // Swipeable center paper card
                AnimatedContent(
                    targetState = currentMemo,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(180)))
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "evening_triage_card_transition"
                ) { memo ->
                    val phase = remember(memo, currentTimeMillis) {
                        MemoTimeEngine.resolvePhase(memo, currentTimeMillis)
                    }
                    val presentation = remember(memo, currentTimeMillis) {
                        MemoTimeEngine.formatCardTimePresentation(memo, currentTimeMillis)
                    }
                    val dragHint = when {
                        offsetX.value > thresholdPx * 0.45f -> "松手标记已完成"
                        offsetX.value < -thresholdPx * 0.45f -> "松手顺延到明天"
                        offsetY.value > downThresholdPx * 0.5f -> "松手稍后再说"
                        else -> null
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = offsetX.value
                                translationY = offsetY.value.coerceAtLeast(-20f)
                                rotationZ = if (reducedMotion) 0f else (offsetX.value / 42f).coerceIn(-8f, 8f)
                            }
                            .pointerInput(memo.id) {
                                detectDragGestures(
                                    onDragEnd = {
                                        val dx = offsetX.value
                                        val dy = offsetY.value
                                        when {
                                            dx > thresholdPx -> {
                                                scope.launch {
                                                    offsetX.snapTo(0f)
                                                    offsetY.snapTo(0f)
                                                }
                                                requestComplete(memo)
                                            }
                                            dx < -thresholdPx -> {
                                                scope.launch {
                                                    offsetX.snapTo(0f)
                                                    offsetY.snapTo(0f)
                                                }
                                                requestPostpone(memo)
                                            }
                                            dy > downThresholdPx -> {
                                                scope.launch {
                                                    offsetX.snapTo(0f)
                                                    offsetY.snapTo(0f)
                                                }
                                                requestSkipLater()
                                            }
                                            else -> {
                                                scope.launch {
                                                    offsetX.animateTo(
                                                        0f,
                                                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                                    )
                                                }
                                                scope.launch {
                                                    offsetY.animateTo(
                                                        0f,
                                                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch { offsetX.animateTo(0f) }
                                        scope.launch { offsetY.animateTo(0f) }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        scope.launch {
                                            offsetX.snapTo(offsetX.value + dragAmount.x)
                                            offsetY.snapTo((offsetY.value + dragAmount.y).coerceAtLeast(0f))
                                        }
                                    }
                                )
                            }
                            .testTag("evening_triage_card_${memo.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AtelierTag(
                                    text = memo.category,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (dragHint != null) {
                                    AtelierTag(
                                        text = dragHint,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                } else {
                                    AtelierTag(
                                        text = presentation.statusBadgeText,
                                        containerColor = if (phase == MemoLifecyclePhase.OVERDUE) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        contentColor = if (phase == MemoLifecyclePhase.OVERDUE) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            Text(
                                text = memo.title,
                                style = EmphasizedTypography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            val metadataLine = buildString {
                                if (presentation.scheduleText.isNotBlank()) {
                                    append(presentation.scheduleText)
                                }
                                if (memo.focusedMinutes > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append("已专注 ${memo.focusedMinutes} 分钟")
                                }
                            }
                            if (metadataLine.isNotBlank()) {
                                Text(
                                    text = metadataLine,
                                    style = ChronoTypography.eyebrowCode,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (memo.plainContent.isNotBlank()) {
                                val parsedPreview = remember(memo.plainContent) {
                                    parseMemoBodyPreviewLines(memo.plainContent, maxLines = 3)
                                }
                                if (parsedPreview != null && parsedPreview.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        parsedPreview.forEach { line ->
                                            if (line.isChecklist) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = if (line.isChecked) "✓" else "·",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (line.isChecked) {
                                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                        } else {
                                                            MaterialTheme.colorScheme.primary
                                                        }
                                                    )
                                                    Text(
                                                        text = line.text,
                                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = line.text,
                                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    val triageSpans = remember(memo.styleSpansJson) {
                                        com.example.data.model.RichTextSerializer.deserializeSpans(memo.styleSpansJson)
                                    }
                                    val italicTint = androidx.compose.ui.graphics.lerp(
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                        MaterialTheme.colorScheme.primary,
                                        0.25f
                                    )
                                    Text(
                                        text = com.example.data.model.RichTextSerializer.toPreviewAnnotatedString(
                                            text = memo.plainContent.trim(),
                                            spans = triageSpans,
                                            isStrikethroughOverall = false,
                                            italicColor = italicTint
                                        ),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            lineHeight = 20.sp,
                                            fontSynthesis = androidx.compose.ui.text.font.FontSynthesis.All
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 3 Accessible M3E Bottom Action Buttons (>= 48.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable(role = Role.Button) { requestPostpone(currentMemo) }
                            .testTag("evening_triage_postpone_btn")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EventRepeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "顺延明天",
                                style = EmphasizedTypography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(0.95f)
                            .heightIn(min = 50.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable(role = Role.Button) { requestSkipLater() }
                            .testTag("evening_triage_later_btn")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "稍后再说",
                                style = EmphasizedTypography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Button(
                        onClick = { requestComplete(currentMemo) },
                        shape = CampusShapeTokens.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("evening_triage_complete_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "已完成",
                            style = EmphasizedTypography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    safeguardMemo?.let { pendingMemo ->
        MemoCompletionSafeguardDialog(
            memo = pendingMemo,
            onDismiss = { safeguardMemo = null },
            onReturnToCheck = { safeguardMemo = null },
            onConfirmComplete = {
                safeguardMemo = null
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCompleteMemo(pendingMemo)
                completedCount += 1
                advanceCard()
            }
        )
    }
}
