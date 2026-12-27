package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.local.TodayProgressCalculator
import com.example.data.local.TodayRecurringCompletionLedger
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.data.model.RichTextSerializer
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import com.example.ui.components.AtelierDatePickerDialog
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTag
import com.example.ui.components.AtelierTextField
import com.example.ui.components.AtelierTimePickerDialog
import com.example.ui.components.CampusHaptic
import com.example.ui.components.ChronoBadge
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.MemoImageAttachmentCard
import com.example.ui.components.MinimalistCheckCircle
import com.example.ui.components.campusPressable
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.settings.MemoSortOrder
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.solidMutedTextOnSurface
import com.example.ui.viewmodel.HomeDerivedState
import com.example.ui.viewmodel.TaskStatusFilter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    allMemos: List<MemoItem>,
    filteredMemos: List<MemoItem>,
    categories: List<CategoryTag>,
    searchQuery: String,
    selectedCategory: String,
    statusFilter: TaskStatusFilter,
    currentTimeMillis: Long,
    showCountdownBanner: Boolean = true,
    showTodayTodoCard: Boolean = true,
    showOverdueRescueBanner: Boolean = true,
    showNotificationDeniedBanner: Boolean = false,
    onOpenNotificationSettings: () -> Unit = {},
    onDismissNotificationBanner: () -> Unit = {},
    compactCardMode: Boolean = false,
    collapseMilestonesByDefault: Boolean = false,
    confirmBeforeComplete: Boolean = true,
    eveningDigestHour: Int = 20,
    eveningDigestMinute: Int = 30,
    memoSortOrder: MemoSortOrder = MemoSortOrder.BY_DEADLINE,
    precomputedHomeState: HomeDerivedState? = null,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectStatusFilter: (TaskStatusFilter) -> Unit,
    onAddCustomCategory: (String, String) -> Unit,
    onDeleteCategory: (CategoryTag) -> Unit = {},
    onToggleComplete: (MemoItem) -> Unit,
    onTogglePin: (MemoItem) -> Unit,
    onDeleteMemo: (MemoItem) -> Unit,
    onEditMemo: (MemoItem) -> Unit,
    onSeedSampleMemos: () -> Unit = {},
    onStartPomodoroForMemo: (MemoItem) -> Unit = {},
    onCreateTodayMemo: () -> Unit = {},
    onPostponeOneDay: (MemoItem) -> Unit = {},
    onPostponeByHours: (MemoItem, Int) -> Unit = { memo, _ -> onPostponeOneDay(memo) },
    onPostponeToCustomDeadline: (MemoItem, Long) -> Unit = { _, _ -> },
    onPostponeAllOverdue: (List<MemoItem>) -> Unit = {},
    onBatchComplete: (List<MemoItem>) -> Unit = {},
    onBatchPostponeOneDay: (List<MemoItem>) -> Unit = {},
    onBatchDelete: (List<MemoItem>) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var isBatchMode by remember { mutableStateOf(false) }
    var groupByProject by rememberSaveable { mutableStateOf(false) }
    val selectedBatchIds = remember { mutableStateListOf<String>() }
    var pendingBatchDeleteMemos by remember { mutableStateOf<List<MemoItem>>(emptyList()) }
    var pendingCompleteMemo by remember { mutableStateOf<MemoItem?>(null) }
    var showEveningTriageSheet by rememberSaveable { mutableStateOf(false) }
    var eveningTriageDoneDate by remember { mutableStateOf(readEveningTriageDoneDate(context)) }
    val eveningTriageCandidates = remember(allMemos, currentTimeMillis) {
        selectEveningTriageCandidates(allMemos, currentTimeMillis)
    }
    val showEveningTriageBanner = remember(
        currentTimeMillis,
        eveningDigestHour,
        eveningDigestMinute,
        eveningTriageCandidates.size,
        eveningTriageDoneDate
    ) {
        shouldShowEveningTriageBanner(
            nowMillis = currentTimeMillis,
            eveningHour = eveningDigestHour,
            eveningMinute = eveningDigestMinute,
            candidateCount = eveningTriageCandidates.size,
            doneDateKey = eveningTriageDoneDate
        )
    }

    val handleToggleComplete: (MemoItem) -> Unit = { targetMemo ->
        val uncheckedItems = if (!targetMemo.isCompleted) {
            com.example.data.model.ChecklistSafeguardParser.extractUncheckedItems(targetMemo.plainContent)
        } else {
            emptyList()
        }
        if (!targetMemo.isCompleted && (uncheckedItems.isNotEmpty() || confirmBeforeComplete)) {
            pendingCompleteMemo = targetMemo
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onToggleComplete(targetMemo)
        }
    }

    val urgentDdlList = precomputedHomeState?.urgentDdlList ?: remember(allMemos, currentTimeMillis) {
        allMemos.filter {
            !it.isCompleted && MemoTimeEngine.effectiveDeadlineMillis(it) > 0L && it.showInCountdown
        }.sortedWith(
            compareBy<MemoItem> { memo ->
                when (MemoTimeEngine.resolvePhase(memo, currentTimeMillis)) {
                    MemoLifecyclePhase.OVERDUE -> 0
                    MemoLifecyclePhase.IN_PROGRESS -> 1
                    MemoLifecyclePhase.UPCOMING -> 2
                    MemoLifecyclePhase.ALL_DAY_TODAY -> 3
                    MemoLifecyclePhase.ALL_DAY_UPCOMING -> 4
                    MemoLifecyclePhase.NO_DEADLINE -> 5
                }
            }.thenByDescending { it.category == "考试复习" || it.priority >= 3L }
                .thenBy { MemoTimeEngine.effectiveDeadlineMillis(it) }
        )
    }

    val sortedFilteredMemos = precomputedHomeState?.sortedFilteredMemos ?: remember(filteredMemos, memoSortOrder) {
        when (memoSortOrder) {
            MemoSortOrder.BY_DEADLINE -> filteredMemos.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
            )
            MemoSortOrder.BY_PRIORITY -> filteredMemos.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenByDescending { it.priority }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
            )
            MemoSortOrder.BY_CATEGORY -> filteredMemos.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenBy { it.category }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
            )
        }
    }

    val overdueMemos = precomputedHomeState?.overdueMemos ?: remember(allMemos, currentTimeMillis) {
        allMemos.filter {
            !it.isCompleted && MemoTimeEngine.resolvePhase(it, currentTimeMillis) == MemoLifecyclePhase.OVERDUE
        }.sortedBy { MemoTimeEngine.effectiveDeadlineMillis(it) }
    }

    val todayMemos = precomputedHomeState?.todayMemos ?: remember(allMemos, currentTimeMillis) {
        allMemos.filter { memo ->
            MemoTimeEngine.isMemoOnDay(memo, currentTimeMillis)
        }.sortedWith(
            compareBy<MemoItem> { it.isCompleted }
                .thenBy { if (it.isAllDay) 1 else 0 }
                .thenBy {
                    val startMs = MemoTimeEngine.effectiveStartMillis(it)
                    val endMs = MemoTimeEngine.effectiveDeadlineMillis(it)
                    if (startMs in 1 until endMs) startMs else endMs
                }
                .thenByDescending { it.priority }
        )
    }

    val todayProgress = precomputedHomeState?.todayProgress ?: remember(allMemos, currentTimeMillis) {
        val completedRecurringIds = TodayRecurringCompletionLedger.getInstance(context)
            .currentIdsForDay(currentTimeMillis)
        TodayProgressCalculator.computeTodayProgress(
            allMemos = allMemos,
            nowMillis = currentTimeMillis,
            completedRecurringIdsToday = completedRecurringIds
        )
    }

    val milestoneGroups = precomputedHomeState?.milestoneGroups ?: remember(allMemos) {
        extractMilestoneGroups(allMemos)
    }

    val filteredMilestoneGroups = remember(sortedFilteredMemos) {
        extractMilestoneGroups(sortedFilteredMemos)
    }
    val foldedProjectGroups = remember(filteredMilestoneGroups, groupByProject) {
        if (groupByProject) filteredMilestoneGroups else emptyList()
    }
    val shouldCollapseStagesIntoCard = remember(filteredMilestoneGroups, isBatchMode, searchQuery) {
        filteredMilestoneGroups.isNotEmpty() && !isBatchMode && searchQuery.isBlank()
    }
    val foldedStageIds = remember(filteredMilestoneGroups, shouldCollapseStagesIntoCard, groupByProject) {
        if (shouldCollapseStagesIntoCard || groupByProject) {
            filteredMilestoneGroups.flatMap { group -> group.stages.map { it.id } }.toHashSet()
        } else {
            emptySet()
        }
    }
    val standaloneFilteredMemos = remember(sortedFilteredMemos, foldedStageIds) {
        if (foldedStageIds.isNotEmpty()) {
            sortedFilteredMemos.filterNot { it.id in foldedStageIds }
        } else {
            sortedFilteredMemos
        }
    }

    val hasHeroCountdownBanner = showCountdownBanner && urgentDdlList.isNotEmpty()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("memo_lazy_column"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = if (hasHeroCountdownBanner) 4.dp else 8.dp,
            bottom = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Notification Permission Denied Hint Banner (Dismissible)
        if (showNotificationDeniedBanner) {
            item(key = "notification_permission_denied_banner") {
                NotificationPermissionHintBanner(
                    onOpenSettings = onOpenNotificationSettings,
                    onDismiss = onDismissNotificationBanner
                )
            }
        }

        // 0.5 Bedtime 30-second Evening Triage Banner (after eveningDigestHour:eveningDigestMinute)
        if (showEveningTriageBanner) {
            item(key = "evening_triage_banner") {
                EveningTriageBanner(
                    pendingCount = eveningTriageCandidates.size,
                    onOpenTriage = { showEveningTriageSheet = true },
                    onDismissForToday = {
                        markEveningTriageDoneToday(context, currentTimeMillis)
                        eveningTriageDoneDate = formatTriageDateKey(currentTimeMillis)
                    }
                )
            }
        }

        // 1. Hero DDL Radar Cockpit (with integrated overdue rescue strip when overdue tasks exist)
        if (hasHeroCountdownBanner) {
            item(key = "urgent_ddl_countdown_banner") {
                UrgentDDLCountdownBanner(
                    urgentMemos = urgentDdlList,
                    currentTimeMillis = currentTimeMillis,
                    onMemoClick = onEditMemo,
                    onStartFocusClick = onStartPomodoroForMemo,
                    onSyncAlarmClick = { memo ->
                        MemoAlarmScheduler.openSystemClockAlarm(
                            context = context,
                            title = memo.title,
                            triggerMillis = memo.deadlineMillis,
                            skipUi = false
                        )
                    },
                    overdueMemos = overdueMemos,
                    showOverdueStrip = showOverdueRescueBanner && overdueMemos.isNotEmpty(),
                    onPostponeAllOverdue = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPostponeAllOverdue(overdueMemos)
                    }
                )
            }
        } else if (showCountdownBanner && showOverdueRescueBanner && overdueMemos.isNotEmpty()) {
            // 1.5 Compact single-line fallback overdue bar when radar is enabled but no countdown card is shown
            item(key = "overdue_rescue_banner") {
                OverdueTasksRescueCard(
                    overdueMemos = overdueMemos,
                    onPostponeAllToTomorrow = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPostponeAllOverdue(overdueMemos)
                    },
                    onItemClick = onEditMemo
                )
            }
        }

        // 2. Editorial Today Focus Digest
        if (showTodayTodoCard) {
            item(key = "today_todo_card_section") {
                TodayMinimalistHeader(
                    todayMemos = todayMemos,
                    todayProgress = todayProgress,
                    currentTimeMillis = currentTimeMillis,
                    onItemClick = onEditMemo,
                    onToggleComplete = handleToggleComplete
                )
            }
        }

        // 3. Sculptural Category Pills + Status Filter & Optional Batch Action Toolbar
        item(key = "search_and_filters") {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MinimalistFilterBar(
                    categories = categories,
                    selectedCategory = selectedCategory,
                    statusFilter = statusFilter,
                    filteredCount = filteredMemos.size,
                    hasItems = filteredMemos.isNotEmpty(),
                    hasProjectGroups = milestoneGroups.isNotEmpty(),
                    groupByProject = groupByProject,
                    isBatchMode = isBatchMode,
                    onSelectCategory = { cat ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCategory(cat)
                    },
                    onOpenManageCategories = { showAddCategoryDialog = true },
                    onSelectStatusFilter = { filter ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectStatusFilter(filter)
                    },
                    onToggleGroupByProject = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        groupByProject = !groupByProject
                    },
                    onToggleBatchMode = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isBatchMode = !isBatchMode
                        if (!isBatchMode) selectedBatchIds.clear()
                    }
                )

                if (isBatchMode && filteredMemos.isNotEmpty()) {
                    val selectedMemos = filteredMemos.filter { it.id in selectedBatchIds }
                    BatchActionToolbar(
                        selectedCount = selectedMemos.size,
                        totalCount = filteredMemos.size,
                        onSelectAll = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (selectedBatchIds.size == filteredMemos.size) {
                                selectedBatchIds.clear()
                            } else {
                                selectedBatchIds.clear()
                                selectedBatchIds.addAll(filteredMemos.map { it.id })
                            }
                        },
                        onBatchComplete = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onBatchComplete(selectedMemos)
                            selectedBatchIds.clear()
                            isBatchMode = false
                        },
                        onBatchPostponeOneDay = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onBatchPostponeOneDay(selectedMemos)
                            selectedBatchIds.clear()
                            isBatchMode = false
                        },
                        onBatchDelete = {
                            if (selectedMemos.isNotEmpty()) {
                                pendingBatchDeleteMemos = selectedMemos
                            }
                        },
                        onExitBatchMode = {
                            selectedBatchIds.clear()
                            isBatchMode = false
                        }
                    )
                }
            }
        }

        // 4. Paper-Index Task Stream
        if (sortedFilteredMemos.isEmpty()) {
            item(key = "empty_state") {
                MinimalistPoeticEmptyState(
                    isSearching = searchQuery.isNotBlank(),
                    statusFilter = statusFilter,
                    modifier = Modifier.fillParentMaxHeight(0.68f),
                    onCreateFirstMemo = onCreateTodayMemo
                )
            }
        } else {
            if (groupByProject && foldedProjectGroups.isNotEmpty()) {
                items(
                    items = foldedProjectGroups,
                    key = { it.groupKey }
                ) { group ->
                    Box(
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(durationMillis = 220),
                            placementSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            fadeOutSpec = tween(durationMillis = 180)
                        )
                    ) {
                        ProjectAccordionCard(
                            group = group,
                            onToggleStageComplete = handleToggleComplete,
                            onStageClick = onEditMemo,
                            onStartFocus = onStartPomodoroForMemo
                        )
                    }
                }
            } else if (shouldCollapseStagesIntoCard && filteredMilestoneGroups.isNotEmpty()) {
                // Unified collapsible Milestone Project / Stage Breakdown card (aggregates templates + stage breakdown + AI plans)
                item(key = "milestone_groups_section") {
                    MilestoneGroupProgressSection(
                        groups = filteredMilestoneGroups,
                        collapseByDefault = collapseMilestonesByDefault,
                        onToggleStageComplete = handleToggleComplete,
                        onStageClick = onEditMemo
                    )
                }
            }

            items(
                items = standaloneFilteredMemos,
                key = { it.id }
            ) { memo ->
                val isSelectedInBatch = memo.id in selectedBatchIds
                Box(
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(durationMillis = 220),
                        placementSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        fadeOutSpec = tween(durationMillis = 180)
                    )
                ) {
                    SwipeableMemoItemCard(
                        memo = memo,
                        currentTimeMillis = currentTimeMillis,
                        compactMode = compactCardMode,
                        isBatchMode = isBatchMode,
                        isSelectedInBatch = isSelectedInBatch,
                        onToggleBatchSelect = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isSelectedInBatch) {
                                selectedBatchIds.remove(memo.id)
                            } else {
                                selectedBatchIds.add(memo.id)
                            }
                        },
                        onToggleComplete = { handleToggleComplete(memo) },
                        onTogglePin = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePin(memo)
                        },
                        onPostponeOneDay = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPostponeOneDay(memo)
                        },
                        onPostponeByHours = { hours ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPostponeByHours(memo, hours)
                        },
                        onPostponeToCustomDeadline = { newDeadline ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPostponeToCustomDeadline(memo, newDeadline)
                        },
                        onDelete = { onDeleteMemo(memo) },
                        onClick = {
                            if (isBatchMode) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isSelectedInBatch) {
                                    selectedBatchIds.remove(memo.id)
                                } else {
                                    selectedBatchIds.add(memo.id)
                                }
                            } else {
                                onEditMemo(memo)
                            }
                        },
                        onStartFocus = { onStartPomodoroForMemo(memo) }
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showAddCategoryDialog) {
        AtelierDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = "管理分类标签",
            actions = {
                TextButton(
                    onClick = {
                        if (newCategoryName.isNotBlank()) {
                            onAddCustomCategory(newCategoryName.trim(), "#F3F9F5")
                            newCategoryName = ""
                        }
                        showAddCategoryDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("完成", style = EmphasizedTypography.labelLarge)
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AtelierTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = "输入新标签名称",
                        modifier = Modifier.weight(1f)
                    )
                    AtelierPrimaryButton(
                        text = "添加",
                        onClick = {
                            if (newCategoryName.isNotBlank()) {
                                onAddCustomCategory(newCategoryName.trim(), "#F3F9F5")
                                newCategoryName = ""
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    )
                }

                if (categories.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            val pastelBg = parseCategoryColor(cat.name)
                            val inkColor = parseCategoryInkColor(cat.name)
                            Surface(
                                color = CampusDepth.editorialCardContainer(),
                                shape = MaterialTheme.shapes.medium,
                                border = CampusDepth.hairlineBorder(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = pastelBg,
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, inkColor.copy(alpha = 0.6f)),
                                            modifier = Modifier.size(12.dp)
                                        ) {}
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCategory(cat) },
                                        modifier = Modifier.testTag("dialog_delete_category_${cat.name}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "删除标签 ${cat.name}",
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
        }
    }

    if (pendingBatchDeleteMemos.isNotEmpty()) {
        AtelierDialog(
            onDismissRequest = { pendingBatchDeleteMemos = emptyList() },
            eyebrow = "已选 ${pendingBatchDeleteMemos.size} 项",
            title = "确认批量删除",
            actions = {
                TextButton(
                    onClick = { pendingBatchDeleteMemos = emptyList() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("取消", style = EmphasizedTypography.labelLarge)
                }
                Button(
                    onClick = {
                        val toDelete = pendingBatchDeleteMemos
                        pendingBatchDeleteMemos = emptyList()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBatchDelete(toDelete)
                        selectedBatchIds.clear()
                        isBatchMode = false
                    },
                    shape = CampusShapeTokens.pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_batch_delete_btn")
                ) {
                    Text("确认删除 (${pendingBatchDeleteMemos.size})", style = EmphasizedTypography.labelLarge)
                }
            }
        ) {
            Text(
                text = "确定要永久删除选中的 ${pendingBatchDeleteMemos.size} 项备忘吗？此操作无法一键撤销。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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

    if (showEveningTriageSheet) {
        EveningTriageSheet(
            candidates = eveningTriageCandidates,
            currentTimeMillis = currentTimeMillis,
            onCompleteMemo = { memo -> onToggleComplete(memo) },
            onPostponeOneDay = { memo -> onPostponeOneDay(memo) },
            onAllFinished = {
                markEveningTriageDoneToday(context, currentTimeMillis)
                eveningTriageDoneDate = formatTriageDateKey(currentTimeMillis)
                showEveningTriageSheet = false
            },
            onDismiss = { showEveningTriageSheet = false }
        )
    }
}

@Composable
fun MemoCompletionSafeguardDialog(
    memo: MemoItem,
    onDismiss: () -> Unit,
    onReturnToCheck: () -> Unit,
    onConfirmComplete: () -> Unit
) {
    val isRecurringTask = MemoTimeEngine.isRecurring(memo)
    val uncheckedItems = remember(memo.id, memo.plainContent) {
        com.example.data.model.ChecklistSafeguardParser.extractUncheckedItems(memo.plainContent)
    }
    val hasUncheckedChecklist = uncheckedItems.isNotEmpty()

    AtelierDialog(
        onDismissRequest = onDismiss,
        eyebrow = if (isRecurringTask && !hasUncheckedChecklist) "周期任务" else null,
        title = if (hasUncheckedChecklist) {
            "还有 ${uncheckedItems.size} 项清单未勾选"
        } else {
            "确认标记为已完成？"
        },
        actions = {
            if (hasUncheckedChecklist) {
                TextButton(
                    onClick = onReturnToCheck,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("safeguard_return_check_btn")
                ) {
                    Text("返回检查", style = EmphasizedTypography.labelLarge)
                }
                Button(
                    onClick = onConfirmComplete,
                    shape = CampusShapeTokens.pill,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_complete_memo_btn")
                ) {
                    Text("仍要完成", style = EmphasizedTypography.labelLarge)
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_complete_memo_btn")
                ) {
                    Text("取消", style = EmphasizedTypography.labelLarge)
                }
                Button(
                    onClick = onConfirmComplete,
                    shape = CampusShapeTokens.pill,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_complete_memo_btn")
                ) {
                    Text("确认完成", style = EmphasizedTypography.labelLarge)
                }
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasUncheckedChecklist) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uncheckedItems.take(3).forEach { itemText ->
                            Text(
                                text = "· $itemText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uncheckedItems.size > 3) {
                            Text(
                                text = "等共 ${uncheckedItems.size} 项未勾选",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "确认直接标记为完成吗？",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = memo.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (isRecurringTask) {
                Text(
                    text = "该事项为周期任务，确认后将计入今日完成进度，并自动顺延至下周期。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SwipeableMemoItemCard(
    memo: MemoItem,
    currentTimeMillis: Long,
    compactMode: Boolean = false,
    isBatchMode: Boolean = false,
    isSelectedInBatch: Boolean = false,
    onToggleBatchSelect: () -> Unit = {},
    onToggleComplete: () -> Unit,
    onTogglePin: () -> Unit,
    onPostponeOneDay: () -> Unit = {},
    onPostponeByHours: (Int) -> Unit = { _ -> onPostponeOneDay() },
    onPostponeToCustomDeadline: (Long) -> Unit = {},
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onStartFocus: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var isDismissedBySwipe by remember(memo.id) { mutableStateOf(false) }

    val canSwipeFocus = onStartFocus != null && !memo.isCompleted
    val revealWidthDp = if (canSwipeFocus) 152.dp else 78.dp
    val revealWidthPx = with(density) { revealWidthDp.toPx() }
    val completeThresholdPx = with(density) { 76.dp.toPx() }
    val maxRightDragPx = with(density) { 112.dp.toPx() }

    val offsetX = remember(memo.id) { Animatable(0f) }
    var crossedCompleteThreshold by remember(memo.id) { mutableStateOf(false) }

    LaunchedEffect(isBatchMode) {
        if (isBatchMode && offsetX.value != 0f) {
            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    LaunchedEffect(isDismissedBySwipe) {
        if (isDismissedBySwipe) {
            delay(230L)
            onDelete()
        }
    }

    val reducedMotionSwipe = LocalReducedMotion.current
    AnimatedVisibility(
        visible = !isDismissedBySwipe,
        enter = CampusMotion.panelExpandEnter(reducedMotionSwipe),
        exit = CampusMotion.panelShrinkExit(reducedMotionSwipe)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(MaterialTheme.shapes.large)
        ) {
            val currentOffset = offsetX.value

            // Right-swipe background: tactile check-complete reveal
            if (currentOffset > 2f) {
                val isArmed = currentOffset >= completeThresholdPx
                val bgColor by animateColorAsState(
                    targetValue = if (isArmed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    },
                    animationSpec = CampusMotion.effectsFast(),
                    label = "swipe_complete_bg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isArmed) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    animationSpec = CampusMotion.effectsFast(),
                    label = "swipe_complete_fg"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isArmed) 1.14f else 0.92f,
                    animationSpec = CampusMotion.bouncyPop(),
                    label = "swipe_complete_scale"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.scale(iconScale)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "完成事项",
                            tint = fgColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when {
                                memo.isCompleted && isArmed -> "松手恢复待办"
                                memo.isCompleted -> "右滑恢复待办"
                                isArmed -> "松手勾选完成"
                                else -> "右滑完成"
                            },
                            style = EmphasizedTypography.labelLarge,
                            color = fgColor
                        )
                    }
                }
            }

            // Left-swipe background: Focus & Delete quick capsules (capped at 96dp, vertically centered)
            if (currentOffset < -2f) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canSwipeFocus) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(68.dp)
                                .heightIn(max = 96.dp)
                                .fillMaxHeight()
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                    }
                                    onStartFocus?.invoke()
                                }
                                .testTag("swipe_focus_action_${memo.id}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = "番茄专注",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "专注",
                                    style = EmphasizedTypography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(68.dp)
                            .heightIn(max = 96.dp)
                            .fillMaxHeight()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch {
                                    offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                }
                                showDeleteConfirmDialog = true
                            }
                            .testTag("swipe_delete_action_${memo.id}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "删除备忘",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "删除",
                                style = EmphasizedTypography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Foreground draggable paper card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .draggable(
                        enabled = !isBatchMode,
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                val next = (offsetX.value + delta).coerceIn(-revealWidthPx, maxRightDragPx)
                                offsetX.snapTo(next)
                                val nowCrossed = next >= completeThresholdPx
                                if (nowCrossed && !crossedCompleteThreshold) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                crossedCompleteThreshold = nowCrossed
                            }
                        },
                        onDragStopped = { velocity ->
                            scope.launch {
                                val pos = offsetX.value
                                when {
                                    pos >= completeThresholdPx -> {
                                        crossedCompleteThreshold = false
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                        onToggleComplete()
                                    }
                                    pos <= -revealWidthPx * 0.40f || (pos < -16f && velocity < -450f) -> {
                                        crossedCompleteThreshold = false
                                        offsetX.animateTo(
                                            targetValue = -revealWidthPx,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                    else -> {
                                        crossedCompleteThreshold = false
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    )
            ) {
                MemoCardContent(
                    memo = memo,
                    currentTimeMillis = currentTimeMillis,
                    compactMode = compactMode,
                    isBatchMode = isBatchMode,
                    isSelectedInBatch = isSelectedInBatch,
                    onToggleBatchSelect = onToggleBatchSelect,
                    onToggleComplete = onToggleComplete,
                    onTogglePin = onTogglePin,
                    onPostponeOneDay = onPostponeOneDay,
                    onPostponeByHours = onPostponeByHours,
                    onPostponeToCustomDeadline = onPostponeToCustomDeadline,
                    onDelete = { showDeleteConfirmDialog = true },
                    onClick = {
                        if (offsetX.value != 0f) {
                            scope.launch {
                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            }
                        } else {
                            onClick()
                        }
                    },
                    onStartFocus = onStartFocus
                )
            }
        }
    }

    if (showDeleteConfirmDialog) {
        AtelierDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = "确认删除备忘",
            actions = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_delete_memo_btn")
                ) {
                    Text("取消", style = EmphasizedTypography.labelLarge)
                }
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        isDismissedBySwipe = true
                    },
                    shape = CampusShapeTokens.pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_memo_btn")
                ) {
                    Text("确认删除", style = EmphasizedTypography.labelLarge)
                }
            }
        ) {
            Text(
                text = "确定要删除「${memo.title}」吗？删除后可在底部提示栏点击「撤销」恢复。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Hero Moment · Chrono-Paper Atelier Task Index Card:
 * - Pure paper tonal face (`surfaceContainerLowest` in Light, `surfaceContainerLow` in Dark)
 *   paired with ultra-subtle hairline rim (zero heavy grey borders).
 * - Full-width Chinese title breathing room on compact phones: quiet quick actions sit cleanly
 *   on the bottom metadata footer row instead of squeezing the title.
 * - Tactile completion celebration: checking off triggers a spring card pulse (`1f -> 1.022f -> 1f`)
 *   + brief celebratory primary tint wash alongside the bouncy checkmark pop.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoCardContent(
    memo: MemoItem,
    currentTimeMillis: Long,
    compactMode: Boolean = false,
    isBatchMode: Boolean = false,
    isSelectedInBatch: Boolean = false,
    onToggleBatchSelect: () -> Unit = {},
    onToggleComplete: () -> Unit,
    onTogglePin: () -> Unit,
    onPostponeOneDay: () -> Unit = {},
    onPostponeByHours: (Int) -> Unit = { _ -> onPostponeOneDay() },
    onPostponeToCustomDeadline: (Long) -> Unit = {},
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onStartFocus: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current

    // Celebratory micro-interaction when transitioning to completed
    val celebrationScale = remember(memo.id) { Animatable(1f) }
    var previousCompleted by remember(memo.id) { mutableStateOf(memo.isCompleted) }
    var showCelebrateFlash by remember(memo.id) { mutableStateOf(false) }

    LaunchedEffect(memo.isCompleted) {
        if (!previousCompleted && memo.isCompleted && !reducedMotion) {
            showCelebrateFlash = true
            celebrationScale.animateTo(
                targetValue = 1.022f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 750f)
            )
            celebrationScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f)
            )
            delay(180L)
            showCelebrateFlash = false
        }
        previousCompleted = memo.isCompleted
    }

    var showCustomPostponeDatePicker by remember(memo.id) { mutableStateOf(false) }
    var customPostponePickedDate by remember(memo.id) { mutableStateOf<Triple<Int, Int, Int>?>(null) }

    val spans = remember(memo.styleSpansJson) {
        RichTextSerializer.deserializeSpans(memo.styleSpansJson)
    }
    val images = remember(memo.imageUrisJson) {
        RichTextSerializer.deserializeImages(memo.imageUrisJson)
    }
    val catColor = parseCategoryColor(memo.category)
    val catInkColor = parseCategoryInkColor(memo.category)

    val minuteBucket = currentTimeMillis / 60_000L
    val timePresentation = remember(
        memo.id,
        memo.deadlineMillis,
        memo.startTimeMillis,
        memo.isAllDay,
        memo.isCompleted,
        minuteBucket
    ) {
        MemoTimeEngine.formatCardTimePresentation(memo, currentTimeMillis)
    }
    val isOverdue = timePresentation.isOverdue
    val isUrgent24h = timePresentation.isUrgent24h
    val hasDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo) > 0L

    var showPostponeMenu by remember { mutableStateOf(false) }
    var viewingImageIndex by remember { mutableStateOf<Int?>(null) }

    val baseSurface = CampusDepth.editorialCardContainer()
    val cardContainerColor by animateColorAsState(
        targetValue = when {
            showCelebrateFlash -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f).compositeOver(baseSurface)
            isSelectedInBatch -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f).compositeOver(baseSurface)
            memo.isCompleted -> MaterialTheme.colorScheme.surfaceContainer
            isOverdue -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.52f).compositeOver(baseSurface)
            else -> baseSurface
        },
        animationSpec = CampusMotion.effectsDefault(),
        label = "memo_card_container_${memo.id}"
    )
    val completedAlphaState = animateFloatAsState(
        targetValue = if (memo.isCompleted && !isBatchMode) 0.68f else 1f,
        animationSpec = CampusMotion.effectsDefault(),
        label = "memo_card_alpha_${memo.id}"
    )

    val cardBorder = when {
        isSelectedInBatch -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        else -> null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = celebrationScale.value
                scaleX = s
                scaleY = s
            }
            .clip(CampusShapeTokens.largeIncreased)
            .campusPressable(
                pressedScale = 0.988f,
                haptic = CampusHaptic.NONE,
                onClick = onClick
            )
            .testTag("memo_card_${memo.id}"),
        shape = CampusShapeTokens.largeIncreased,
        color = cardContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = cardBorder,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = completedAlphaState.value }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                // Inset vertical urgency accent pill (only for Overdue or <24h urgent DDLs)
                if (!memo.isCompleted && (isOverdue || isUrgent24h)) {
                    Box(
                        modifier = Modifier
                            .padding(start = 7.dp, top = 13.dp, bottom = 13.dp)
                            .width(3.5.dp)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(
                            start = 4.dp,
                            end = 14.dp,
                            top = if (compactMode) 10.dp else 13.dp,
                            bottom = if (memo.isCompleted || compactMode) 10.dp else 4.dp
                        )
                ) {
                    // Row 1: Checkbox + Generous Full-Width Title + Urgency Chrono Pill
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MinimalistCheckCircle(
                            checked = if (isBatchMode) isSelectedInBatch else memo.isCompleted,
                            onCheckedChange = {
                                if (isBatchMode) onToggleBatchSelect() else onToggleComplete()
                            },
                            circleSize = 22.dp,
                            accentColor = when {
                                isBatchMode -> MaterialTheme.colorScheme.primary
                                isOverdue -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            },
                            uncheckedBorderColor = when {
                                isOverdue -> MaterialTheme.colorScheme.error
                                isUrgent24h -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.testTag("memo_checkbox_${memo.id}")
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                val reducedMotionTitle = LocalReducedMotion.current
                                val strikeSweepProgress by animateFloatAsState(
                                    targetValue = if (memo.isCompleted) 1f else 0f,
                                    animationSpec = if (reducedMotionTitle) {
                                        snap()
                                    } else {
                                        tween(durationMillis = 260, easing = CampusMotion.EaseOutCubic)
                                    },
                                    label = "memo_title_strike_${memo.id}"
                                )
                                val strikeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                Text(
                                    text = memo.title,
                                    style = EmphasizedTypography.titleMedium,
                                    color = when {
                                        memo.isCompleted -> MaterialTheme.colorScheme.onSurfaceVariant
                                        isOverdue -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = if (memo.isCompleted || compactMode) 1 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                        .drawWithContent {
                                            drawContent()
                                            val sweep = strikeSweepProgress
                                            if (sweep > 0.01f) {
                                                val lineY = size.height * 0.52f
                                                drawLine(
                                                    color = strikeColor,
                                                    start = Offset(0f, lineY),
                                                    end = Offset(size.width * sweep, lineY),
                                                    strokeWidth = 1.6.dp.toPx(),
                                                    cap = StrokeCap.Round
                                                )
                                            }
                                        }
                                )

                                if (!memo.isCompleted && hasDeadline && (isOverdue || isUrgent24h)) {
                                    ChronoBadge(
                                        text = timePresentation.statusBadgeText,
                                        containerColor = if (isOverdue) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        contentColor = if (isOverdue) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                        showLiveDot = isOverdue
                                    )
                                }
                            }

                            // Row 2: Tonal Metadata Pills (Category / Priority / Tabular Deadline / Focus Minutes)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AtelierTag(
                                    text = memo.category,
                                    containerColor = catColor,
                                    contentColor = catInkColor
                                )

                                if (memo.priority >= 3L && !memo.isCompleted) {
                                    AtelierTag(
                                        text = "紧急",
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                } else if (memo.priority == 2L && !memo.isCompleted) {
                                    AtelierTag(
                                        text = "重要",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (hasDeadline) {
                                    val extraMeta = buildString {
                                        if (memo.repeatRule.isNotBlank() && memo.repeatRule != "一次性日程") {
                                            append(" · ↻${memo.repeatRule}")
                                        }
                                        if (memo.location.isNotBlank()) {
                                            append(" · ${memo.location}")
                                        }
                                    }
                                    val scheduleDisplay = if (!memo.isCompleted && (isOverdue || isUrgent24h)) {
                                        "${timePresentation.scheduleText}$extraMeta"
                                    } else {
                                        "${timePresentation.scheduleText} · ${timePresentation.statusBadgeText}$extraMeta"
                                    }
                                    Text(
                                        text = scheduleDisplay,
                                        style = ChronoTypography.eyebrowCode,
                                        color = when {
                                            memo.isCompleted -> MaterialTheme.colorScheme.onSurfaceVariant
                                            isOverdue -> MaterialTheme.colorScheme.error
                                            isUrgent24h -> MaterialTheme.colorScheme.secondary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }

                                if (memo.focusedMinutes > 0) {
                                    val focusSummaryText = if (memo.estimatedPomodoros > 0) {
                                        val approxRounds = ((memo.focusedMinutes + 12) / 25).coerceAtLeast(1)
                                        "已专注 ${memo.focusedMinutes} 分钟 · 约 $approxRounds/${memo.estimatedPomodoros} 轮"
                                    } else {
                                        "已专注 ${memo.focusedMinutes} 分钟"
                                    }
                                    AtelierTag(
                                        text = focusSummaryText,
                                        isTabular = true,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.84f),
                                        modifier = Modifier.testTag("memo_focused_minutes_${memo.id}")
                                    )
                                }
                            }

                            // Optional Body Preview (clean CJK readability, vector checklist icons instead of raw ☐/☑)
                            if (!compactMode && memo.plainContent.isNotBlank()) {
                                MemoBodyPreview(
                                    plainContent = memo.plainContent,
                                    spans = spans,
                                    isCompleted = memo.isCompleted
                                )
                            }
                        }
                    }
                }
            }

            // Optional Image Attachments Strip
            if (!compactMode && images.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 16.dp),
                    modifier = Modifier
                        .padding(start = 48.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                        .horizontalFadingEdge()
                ) {
                    itemsIndexed(images) { index, uriStr ->
                        MemoImageAttachmentCard(
                            uriString = uriStr,
                            modifier = Modifier.width(142.dp),
                            height = 84.dp,
                            onClick = { viewingImageIndex = index }
                        )
                    }
                }
            }

            // Quiet Bottom Action Footer (only for active tasks — keeps titles 100% uncompressed on narrow screens!)
            if (!memo.isCompleted && !isBatchMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 44.dp, end = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasDeadline) {
                        Box {
                            IconButton(
                                onClick = { showPostponeMenu = true },
                                modifier = Modifier.testTag("memo_postpone_btn_${memo.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreTime,
                                    contentDescription = "顺延选项",
                                    tint = if (isOverdue) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showPostponeMenu,
                                onDismissRequest = { showPostponeMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("顺延 2 小时") },
                                    onClick = {
                                        showPostponeMenu = false
                                        onPostponeByHours(2)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("顺延 1 天（明天）") },
                                    onClick = {
                                        showPostponeMenu = false
                                        onPostponeOneDay()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("顺延 3 天") },
                                    onClick = {
                                        showPostponeMenu = false
                                        onPostponeByHours(72)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("顺延 1 周（下周）") },
                                    onClick = {
                                        showPostponeMenu = false
                                        onPostponeByHours(168)
                                    }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text("自定义顺延时间...") },
                                    onClick = {
                                        showPostponeMenu = false
                                        showCustomPostponeDatePicker = true
                                    }
                                )
                            }
                        }
                    }

                    if (onStartFocus != null) {
                        IconButton(
                            onClick = onStartFocus,
                            modifier = Modifier.testTag("memo_focus_btn_${memo.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "番茄专注此事项",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onTogglePin
                    ) {
                        Icon(
                            imageVector = if (memo.isPinnedToNotification) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "常驻通知栏切换",
                            tint = if (memo.isPinnedToNotification) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    viewingImageIndex?.let { index ->
        FullscreenImageViewerDialog(
            images = images,
            initialIndex = index,
            onDismissRequest = { viewingImageIndex = null }
        )
    }

    if (showCustomPostponeDatePicker) {
        val baseMs = if (memo.deadlineMillis > 0L) memo.deadlineMillis else System.currentTimeMillis() + 3600_000L
        AtelierDatePickerDialog(
            initialMillis = baseMs,
            title = "选择顺延日期",
            confirmLabel = "下一步",
            onDismissRequest = { showCustomPostponeDatePicker = false },
            onConfirm = { year, month, day ->
                showCustomPostponeDatePicker = false
                customPostponePickedDate = Triple(year, month, day)
            }
        )
    }

    customPostponePickedDate?.let { (year, month, day) ->
        val baseCal = remember(memo.deadlineMillis) {
            Calendar.getInstance().apply {
                timeInMillis = if (memo.deadlineMillis > 0L) memo.deadlineMillis else System.currentTimeMillis() + 3600_000L
            }
        }
        AtelierTimePickerDialog(
            initialHour = baseCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = baseCal.get(Calendar.MINUTE),
            title = "选择顺延时间",
            confirmLabel = "确认顺延",
            onDismissRequest = { customPostponePickedDate = null },
            onConfirm = { hour, minute ->
                customPostponePickedDate = null
                val pickedCal = Calendar.getInstance().apply {
                    set(year, month, day, hour, minute, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onPostponeToCustomDeadline(pickedCal.timeInMillis)
            }
        )
    }
}

internal data class MemoPreviewLine(
    val isChecklist: Boolean,
    val isChecked: Boolean,
    val text: String
)

private val MARKDOWN_CHECKLIST_REGEX = Regex("""^\s*[-*+]\s*\[([ xX])\]\s*(.*)$""")
private val INLINE_CHECKLIST_MARKERS_REGEX = Regex("""(?:\[\s*[xX ]?\s*\]|☐|☑)\s*""")

internal fun parseMemoBodyPreviewLines(
    plainContent: String,
    maxLines: Int
): List<MemoPreviewLine>? {
    if (plainContent.isBlank()) return null
    val rawLines = plainContent
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (rawLines.isEmpty()) return null

    val hasAnyChecklist = rawLines.any { line ->
        line.contains('☐') || line.contains('☑') || MARKDOWN_CHECKLIST_REGEX.matches(line)
    }
    if (!hasAnyChecklist) return null

    return rawLines
        .take(maxLines.coerceAtLeast(1))
        .map { rawLine ->
            val mdMatch = MARKDOWN_CHECKLIST_REGEX.matchEntire(rawLine)
            when {
                mdMatch != null -> {
                    val mark = mdMatch.groupValues[1]
                    val checked = mark.equals("x", ignoreCase = true)
                    val cleaned = com.example.data.model.RichTextMarkdownParser.stripPairedMarkers(
                        mdMatch.groupValues[2]
                            .replace(INLINE_CHECKLIST_MARKERS_REGEX, "")
                            .trim()
                    )
                    MemoPreviewLine(isChecklist = true, isChecked = checked, text = cleaned)
                }
                rawLine.startsWith("☑") -> {
                    val cleaned = com.example.data.model.RichTextMarkdownParser.stripPairedMarkers(
                        rawLine.removePrefix("☑")
                            .replace("☐", "")
                            .replace("☑", "")
                            .trimStart()
                    )
                    MemoPreviewLine(isChecklist = true, isChecked = true, text = cleaned)
                }
                rawLine.startsWith("☐") -> {
                    val cleaned = com.example.data.model.RichTextMarkdownParser.stripPairedMarkers(
                        rawLine.removePrefix("☐")
                            .replace("☐", "")
                            .replace("☑", "")
                            .trimStart()
                    )
                    MemoPreviewLine(isChecklist = true, isChecked = false, text = cleaned)
                }
                else -> {
                    val cleaned = com.example.data.model.RichTextMarkdownParser.stripPairedMarkers(
                        rawLine
                            .replace("☐", "")
                            .replace("☑", "")
                            .trim()
                    )
                    MemoPreviewLine(isChecklist = false, isChecked = false, text = cleaned)
                }
            }
        }
        .filter { it.text.isNotEmpty() }
}

@Composable
private fun MemoBodyPreview(
    plainContent: String,
    spans: List<com.example.data.model.RichStyleSpan>,
    isCompleted: Boolean
) {
    val maxPreviewLines = if (isCompleted) 1 else 2
    val parsedLines = remember(plainContent, maxPreviewLines) {
        parseMemoBodyPreviewLines(plainContent, maxPreviewLines)
    }
    if (parsedLines == null) {
        val italicTint = androidx.compose.ui.graphics.lerp(
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.primary,
            0.25f
        )
        Text(
            text = RichTextSerializer.toPreviewAnnotatedString(
                text = plainContent,
                spans = spans,
                isStrikethroughOverall = isCompleted,
                italicColor = italicTint
            ),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSynthesis = androidx.compose.ui.text.font.FontSynthesis.All
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxPreviewLines,
            overflow = TextOverflow.Ellipsis
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        parsedLines.forEach { line ->
            if (line.isChecklist) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (line.isChecked) "✓" else "·",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (line.isChecked || isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = if (isCompleted || line.isChecked) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


