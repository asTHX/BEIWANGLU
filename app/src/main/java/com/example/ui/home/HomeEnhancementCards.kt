package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MemoItem
import com.example.system.MemoAlarmScheduler
import com.example.ui.components.AtelierTag
import com.example.ui.components.MinimalistCheckCircle
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.solidMutedTextOnSurface

@Immutable
data class MilestoneProjectGroup(
    val groupKey: String,
    val groupName: String,
    val category: String,
    val stages: List<MemoItem>,
    val completedCount: Int,
    val totalCount: Int
) {
    val progressFraction: Float
        get() = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
}

private val STAGE_PREFIX_REGEX =
    Regex("^阶段\\s*([0-9一二三四五六七八九十]+)\\s*[：:]\\s*(.+?)\\s*[·•\\-—]\\s*(.+)$")
private val SIMPLE_STAGE_REGEX =
    Regex("^阶段\\s*([0-9一二三四五六七八九十]+)\\s*[：:]\\s*(.+)$")

fun extractMilestoneGroups(memos: List<MemoItem>): List<MilestoneProjectGroup> {
    val explicitGrouped = LinkedHashMap<String, MutableList<MemoItem>>()
    val legacyGrouped = LinkedHashMap<String, MutableList<MemoItem>>()

    memos.forEach { memo ->
        val trimmed = memo.title.trim()
        if (memo.projectId.isNotBlank()) {
            explicitGrouped.getOrPut("proj:${memo.projectId}") { mutableListOf() }.add(memo)
        } else {
            val matchWithProject = STAGE_PREFIX_REGEX.find(trimmed)
            if (matchWithProject != null) {
                val projectName = matchWithProject.groupValues[2].trim()
                if (projectName.isNotEmpty()) {
                    legacyGrouped.getOrPut("legacy:$projectName") { mutableListOf() }.add(memo)
                }
            } else if (SIMPLE_STAGE_REGEX.matches(trimmed)) {
                val fallbackGroup = "${memo.category}阶段计划"
                legacyGrouped.getOrPut("legacy:$fallbackGroup") { mutableListOf() }.add(memo)
            }
        }
    }

    val results = mutableListOf<MilestoneProjectGroup>()

    fun buildGroup(groupKey: String, displayName: String, items: List<MemoItem>): MilestoneProjectGroup {
        val sortedStages = items.sortedWith(
            compareBy<MemoItem> { if (it.deadlineMillis > 0L) it.deadlineMillis else Long.MAX_VALUE }
                .thenBy { it.title }
        )
        return MilestoneProjectGroup(
            groupKey = groupKey,
            groupName = displayName,
            category = sortedStages.first().category,
            stages = sortedStages,
            completedCount = sortedStages.count { it.isCompleted },
            totalCount = sortedStages.size
        )
    }

    explicitGrouped.forEach { (key, items) ->
        if (items.isNotEmpty()) {
            val firstTitle = items.firstOrNull { it.projectTitle.isNotBlank() }?.projectTitle?.trim()
            val fallbackName = STAGE_PREFIX_REGEX.find(items.first().title.trim())?.groupValues?.getOrNull(2)?.trim()
                ?: "${items.first().category}阶段计划"
            results.add(buildGroup(key, firstTitle?.ifEmpty { fallbackName } ?: fallbackName, items))
        }
    }

    legacyGrouped.forEach { (key, items) ->
        if (items.size >= 2) {
            val displayName = key.removePrefix("legacy:")
            results.add(buildGroup(key, displayName, items))
        }
    }

    return results
}

@Composable
fun MilestoneGroupProgressSection(
    groups: List<MilestoneProjectGroup>,
    collapseByDefault: Boolean = false,
    onToggleStageComplete: (MemoItem) -> Unit,
    onStageClick: (MemoItem) -> Unit
) {
    if (groups.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    var sectionExpanded by rememberSaveable(collapseByDefault) { mutableStateOf(!collapseByDefault) }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (reducedMotion) Modifier else Modifier.animateContentSize(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                )
            )
            .testTag("milestone_groups_card"),
        shape = MaterialTheme.shapes.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(if (sectionExpanded) 12.dp else 0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        sectionExpanded = !sectionExpanded
                    }
                    .testTag("milestone_groups_toggle_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = CampusDepth.hairlineBorder(
                            highlightColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Timeline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "阶段计划 · ${groups.size} 项",
                            style = ChronoTypography.eyebrowCode,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "大作业与阶段复习进度",
                            style = EmphasizedTypography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!sectionExpanded) {
                        Text(
                            text = "展开",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (sectionExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (sectionExpanded) "收起阶段计划" else "展开阶段计划",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = sectionExpanded,
                enter = CampusMotion.panelExpandEnter(reducedMotion),
                exit = CampusMotion.panelShrinkExit(reducedMotion)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            groups.forEachIndexed { idx, group ->
                val isExpanded = expandedMap[group.groupKey] ?: false
                val animatedProgress by animateFloatAsState(
                    targetValue = group.progressFraction,
                    animationSpec = if (reducedMotion) snap() else CampusMotion.effectsDefault(),
                    label = "milestone_progress_${group.groupKey}"
                )
                val catColor = parseCategoryColor(group.category)
                val catInk = parseCategoryInkColor(group.category)
                val nextPendingStage = group.stages.firstOrNull { !it.isCompleted }
                val groupShape = com.example.ui.theme.atelierGroupedItemShape(
                    index = idx,
                    count = groups.size
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = groupShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(groupShape)
                        .clickable { expandedMap[group.groupKey] = !isExpanded }
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                AtelierTag(
                                    text = group.category,
                                    containerColor = catColor,
                                    contentColor = catInk
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = group.groupName,
                                    style = EmphasizedTypography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .width(46.dp)
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                Text(
                                    text = "${group.completedCount}/${group.totalCount}",
                                    style = ChronoTypography.telemetryPill,
                                    color = if (group.completedCount == group.totalCount) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (isExpanded) "收起阶段" else "展开阶段",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (nextPendingStage != null && !isExpanded) {
                            val cleanStageTitle = nextPendingStage.title
                                .replace("${group.groupName} · ", "")
                            Text(
                                text = "当前推进：$cleanStageTitle · 截止 ${MemoAlarmScheduler.formatDateTime(nextPendingStage.deadlineMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (nextPendingStage == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "全部 ${group.totalCount} 个阶段均已完成",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = CampusMotion.panelExpandEnter(reducedMotion),
                            exit = CampusMotion.panelShrinkExit(reducedMotion)
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                group.stages.forEachIndexed { stageIdx, stageMemo ->
                                    val shortStageTitle = stageMemo.title
                                        .replace("${group.groupName} · ", "")
                                    val stageShape = com.example.ui.theme.atelierGroupedItemShape(
                                        index = stageIdx,
                                        count = group.stages.size
                                    )
                                    Surface(
                                        color = CampusDepth.editorialCardContainer(),
                                        shape = stageShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(stageShape)
                                            .clickable { onStageClick(stageMemo) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(end = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            MinimalistCheckCircle(
                                                checked = stageMemo.isCompleted,
                                                onCheckedChange = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onToggleStageComplete(stageMemo)
                                                },
                                                circleSize = 20.dp
                                            )
                                            Text(
                                                text = shortStageTitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                textDecoration = if (stageMemo.isCompleted) TextDecoration.LineThrough else null,
                                                color = if (stageMemo.isCompleted) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (stageMemo.focusedMinutes > 0) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                val stageFocusText = if (stageMemo.estimatedPomodoros > 0) {
                                                    val approxRounds = ((stageMemo.focusedMinutes + 12) / 25).coerceAtLeast(1)
                                                    "已专注 ${stageMemo.focusedMinutes} 分钟 · 约 $approxRounds/${stageMemo.estimatedPomodoros} 轮"
                                                } else {
                                                    "已专注 ${stageMemo.focusedMinutes} 分钟"
                                                }
                                                Text(
                                                    text = stageFocusText,
                                                    style = ChronoTypography.eyebrowCode,
                                                    color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.75f)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = MemoAlarmScheduler.formatDateTime(stageMemo.deadlineMillis),
                                                style = ChronoTypography.eyebrowCode,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
}

@Composable
fun ProjectAccordionCard(
    group: MilestoneProjectGroup,
    onToggleStageComplete: (MemoItem) -> Unit,
    onStageClick: (MemoItem) -> Unit,
    onStartFocus: (MemoItem) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val expanded = remember(group.groupKey) { mutableStateOf(false) }
    val animatedProgress by animateFloatAsState(
        targetValue = group.progressFraction,
        animationSpec = if (reducedMotion) snap() else CampusMotion.effectsDefault(),
        label = "project_accordion_progress_${group.groupKey}"
    )
    val catColor = parseCategoryColor(group.category)
    val catInk = parseCategoryInkColor(group.category)
    val nextPendingStage = group.stages.firstOrNull { !it.isCompleted }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (reducedMotion) Modifier else Modifier.animateContentSize(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                )
            )
            .testTag("project_accordion_${group.groupKey}"),
        shape = CampusShapeTokens.largeIncreased,
        color = CampusDepth.editorialCardContainer(),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded.value = !expanded.value }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    AtelierTag(
                        text = group.category,
                        containerColor = catColor,
                        contentColor = catInk
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = group.groupName,
                        style = EmphasizedTypography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .width(46.dp)
                            .height(4.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Text(
                        text = "${group.completedCount}/${group.totalCount}",
                        style = ChronoTypography.telemetryPill,
                        color = if (group.completedCount == group.totalCount) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Icon(
                        imageVector = if (expanded.value) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded.value) "收起项目" else "展开项目",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!expanded.value) {
                if (nextPendingStage != null) {
                    val cleanTitle = nextPendingStage.title.replace("${group.groupName} · ", "")
                    Text(
                        text = "下一阶段：$cleanTitle · ${MemoAlarmScheduler.formatDateTime(nextPendingStage.deadlineMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "全部 ${group.totalCount} 个阶段已完成",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded.value,
                enter = CampusMotion.panelExpandEnter(reducedMotion),
                exit = CampusMotion.panelShrinkExit(reducedMotion)
            ) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    group.stages.forEachIndexed { stageIdx, stageMemo ->
                        val shortStageTitle = stageMemo.title.replace("${group.groupName} · ", "")
                        val stageShape = com.example.ui.theme.atelierGroupedItemShape(
                            index = stageIdx,
                            count = group.stages.size
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = stageShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(stageShape)
                                .clickable { onStageClick(stageMemo) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MinimalistCheckCircle(
                                    checked = stageMemo.isCompleted,
                                    onCheckedChange = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleStageComplete(stageMemo)
                                    },
                                    circleSize = 20.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = shortStageTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        textDecoration = if (stageMemo.isCompleted) TextDecoration.LineThrough else null,
                                        color = if (stageMemo.isCompleted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (stageMemo.deadlineMillis > 0L) {
                                            Text(
                                                text = MemoAlarmScheduler.formatDateTime(stageMemo.deadlineMillis),
                                                style = ChronoTypography.eyebrowCode,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (stageMemo.focusedMinutes > 0) {
                                            val stageFocusText = if (stageMemo.estimatedPomodoros > 0) {
                                                val approxRounds = ((stageMemo.focusedMinutes + 12) / 25).coerceAtLeast(1)
                                                "已专注 ${stageMemo.focusedMinutes} 分钟 · 约 $approxRounds/${stageMemo.estimatedPomodoros} 轮"
                                            } else {
                                                "已专注 ${stageMemo.focusedMinutes} 分钟"
                                            }
                                            Text(
                                                text = stageFocusText,
                                                style = ChronoTypography.eyebrowCode,
                                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.75f)
                                            )
                                        }
                                    }
                                }
                                if (!stageMemo.isCompleted) {
                                    IconButton(
                                        onClick = { onStartFocus(stageMemo) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Timer,
                                            contentDescription = "专注此阶段",
                                            tint = MaterialTheme.colorScheme.primary,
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
}

@Composable
fun BatchActionToolbar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onBatchComplete: () -> Unit,
    onBatchPostponeOneDay: () -> Unit,
    onBatchDelete: () -> Unit,
    onExitBatchMode: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = CampusShapeTokens.largeIncreased,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch_action_toolbar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Text(
                        text = "已选 $selectedCount / $totalCount",
                        style = ChronoTypography.telemetryPill,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = onSelectAll,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (selectedCount == totalCount && totalCount > 0) "取消全选" else "全选",
                            style = EmphasizedTypography.labelLarge
                        )
                    }
                }

                TextButton(
                    onClick = onExitBatchMode,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("batch_exit_btn")
                ) {
                    Text("退出", style = EmphasizedTypography.labelLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBatchComplete()
                    },
                    enabled = selectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    shape = CampusShapeTokens.pill,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("batch_complete_btn")
                ) {
                    Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("标为完成", style = EmphasizedTypography.labelMedium, maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBatchPostponeOneDay()
                    },
                    enabled = selectedCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    shape = CampusShapeTokens.pill,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("batch_postpone_btn")
                ) {
                    Icon(Icons.Filled.MoreTime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("顺延 +1 天", style = EmphasizedTypography.labelMedium, maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBatchDelete()
                    },
                    enabled = selectedCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    shape = CampusShapeTokens.pill,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("batch_delete_btn")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("删除", style = EmphasizedTypography.labelMedium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
