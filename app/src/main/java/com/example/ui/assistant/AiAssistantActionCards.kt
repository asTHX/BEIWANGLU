package com.example.ui.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MemoItem
import com.example.system.AmbientSoundPreset
import com.example.system.MemoTimeEngine
import com.example.system.ai.AiAssistantProtocol
import com.example.system.ai.AiAssistantRepository
import com.example.system.ai.AiProposedAction
import com.example.ui.components.AtelierTag
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors

/**
 * Grouped preview & confirmation card for all 7 controlled [AiProposedAction] types.
 * Uses strictly semantic Material 3 / Chrono-Paper tokens so all 12 paper-ink palettes,
 * light/dark modes, and Material You dynamic colors stay cohesive.
 */
@Composable
internal fun AiActionProposalGroupCard(
    messageId: String,
    actions: List<AiProposedAction>,
    existingMemos: List<MemoItem>,
    executionSummary: String?,
    isExecuting: Boolean,
    onToggleAction: (actionId: String) -> Unit,
    onToggleStage: (actionId: String, stageIndex: Int) -> Unit,
    onConfirmExecute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val executableCount = remember(actions) {
        AiAssistantViewModel.countExecutableActions(actions)
    }
    val isFinalized = remember(actions) {
        AiAssistantViewModel.areAllActionsFinalized(actions)
    }

    Surface(
        shape = CampusShapeTokens.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(isRaised = false),
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_action_group_$messageId")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFinalized) "操作执行记录" else "待确认提案",
                    style = ChronoTypography.eyebrowCode,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AtelierTag(
                    text = if (isFinalized) "已执行 ✓" else "共 ${actions.size} 项",
                    containerColor = if (isFinalized) {
                        ext.successContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isFinalized) {
                        ext.onSuccessContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Action Items
            actions.forEachIndexed { index, action ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
                when (action) {
                    is AiProposedAction.CreateMemo -> CreateMemoActionRow(
                        action = action,
                        onToggle = { onToggleAction(action.actionId) }
                    )
                    is AiProposedAction.CreateStagePlan -> CreateStagePlanActionRow(
                        action = action,
                        onTogglePlan = { onToggleAction(action.actionId) },
                        onToggleStage = { stageIdx -> onToggleStage(action.actionId, stageIdx) }
                    )
                    is AiProposedAction.UpdateMemoTime -> UpdateMemoTimeActionRow(
                        action = action,
                        existingMemos = existingMemos,
                        onToggle = { onToggleAction(action.actionId) }
                    )
                    is AiProposedAction.UpdateMemoMeta -> UpdateMemoMetaActionRow(
                        action = action,
                        existingMemos = existingMemos,
                        onToggle = { onToggleAction(action.actionId) }
                    )
                    is AiProposedAction.AppendNote -> AppendNoteActionRow(
                        action = action,
                        onToggle = { onToggleAction(action.actionId) }
                    )
                    is AiProposedAction.CompleteMemo -> CompleteMemoActionRow(
                        action = action,
                        existingMemos = existingMemos,
                        onToggle = { onToggleAction(action.actionId) }
                    )
                    is AiProposedAction.StartFocus -> StartFocusActionRow(
                        action = action,
                        onToggle = { onToggleAction(action.actionId) }
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            // Confirmation CTA or Finalized Badge
            if (isFinalized) {
                Surface(
                    shape = CampusShapeTokens.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        0.75.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("ai_actions_executed_badge_$messageId")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "已执行 ✓",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Button(
                    onClick = onConfirmExecute,
                    enabled = executableCount > 0 && !isExecuting,
                    shape = CampusShapeTokens.medium,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_confirm_execute_btn_$messageId")
                ) {
                    if (isExecuting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "正在执行…",
                            style = EmphasizedTypography.labelLarge
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (executableCount > 0) {
                                "确认执行（$executableCount 项）"
                            } else {
                                "请至少勾选 1 项操作"
                            },
                            style = EmphasizedTypography.labelLarge
                        )
                    }
                }
            }

            if (!executionSummary.isNullOrBlank()) {
                Text(
                    text = executionSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun ActionCheckIndicator(
    checked: Boolean,
    executed: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val fillColor = when {
        executed -> ext.success
        checked -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val borderColor = when {
        executed -> ext.success
        checked -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val iconTint = when {
        executed -> ext.onSuccess
        else -> MaterialTheme.colorScheme.onPrimary
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(fillColor)
            .then(
                if (!checked && !executed) {
                    Modifier.background(Color.Transparent)
                } else {
                    Modifier
                }
            )
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = fillColor,
            border = BorderStroke(1.5.dp, borderColor),
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (checked || executed) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionRowShell(
    checked: Boolean,
    executed: Boolean,
    typeLabel: String,
    typeBadgeBg: Color,
    typeBadgeInk: Color,
    title: String,
    skipReason: String?,
    onToggle: () -> Unit,
    extraContent: @Composable () -> Unit = {}
) {
    val contentAlpha = if (!checked && !executed) 0.58f else 1f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CampusShapeTokens.small)
            .clickable(
                enabled = !executed,
                role = Role.Checkbox,
                onClick = onToggle
            )
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .semantics {
                contentDescription = "$typeLabel：$title，${if (executed) "已执行" else if (checked) "已勾选" else "未勾选"}"
            },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ActionCheckIndicator(
                checked = checked,
                executed = executed,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AtelierTag(
                        text = typeLabel,
                        containerColor = typeBadgeBg,
                        contentColor = typeBadgeInk
                    )
                    if (executed) {
                        AtelierTag(
                            text = "已生效",
                            containerColor = LocalExtendedColors.current.successContainer,
                            contentColor = LocalExtendedColors.current.onSuccessContainer
                        )
                    }
                }
                Text(
                    text = title,
                    style = EmphasizedTypography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                extraContent()
                if (!skipReason.isNullOrBlank()) {
                    Text(
                        text = "提示：$skipReason",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalExtendedColors.current.warning
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateMemoActionRow(
    action: AiProposedAction.CreateMemo,
    onToggle: () -> Unit
) {
    val ext = LocalExtendedColors.current
    ActionRowShell(
        checked = action.selected,
        executed = action.isExecuted,
        typeLabel = "新建待办",
        typeBadgeBg = MaterialTheme.colorScheme.primaryContainer,
        typeBadgeInk = MaterialTheme.colorScheme.onPrimaryContainer,
        title = action.title,
        skipReason = action.skipReason,
        onToggle = onToggle
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!action.startTime.isNullOrBlank() && !action.dueTime.isNullOrBlank()) {
                MetaPill("${action.startTime} ~ ${action.dueTime}")
            } else if (!action.dueTime.isNullOrBlank()) {
                MetaPill("截止 ${action.dueTime}")
            } else if (!action.startTime.isNullOrBlank()) {
                MetaPill("开始 ${action.startTime}")
            }
            if (!action.category.isNullOrBlank()) {
                MetaPill(action.category)
            }
            val priorityBadge = formatPriorityBadge(action.priority)
            if (priorityBadge != null) {
                val (label, bg, ink) = priorityBadge
                AtelierTag(text = label, containerColor = bg, contentColor = ink)
            }
            if (!action.repeatRule.isNullOrBlank() && action.repeatRule != "一次性日程") {
                MetaPill("循环 · ${action.repeatRule}")
            }
            val reminderLabel = formatReminderBadge(action.reminderMethod, action.reminderLeadMinutes)
            if (reminderLabel != null) {
                val isAlarm = action.reminderMethod == "ALARM"
                AtelierTag(
                    text = reminderLabel,
                    containerColor = if (isAlarm) ext.warningContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (isAlarm) ext.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!action.note.isNullOrBlank()) {
            Text(
                text = action.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CreateStagePlanActionRow(
    action: AiProposedAction.CreateStagePlan,
    onTogglePlan: () -> Unit,
    onToggleStage: (Int) -> Unit
) {
    val selectedStagesCount = action.stages.count { it.selected }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ActionRowShell(
            checked = action.selected && selectedStagesCount > 0,
            executed = action.isExecuted,
            typeLabel = "阶段拆解",
            typeBadgeBg = MaterialTheme.colorScheme.secondaryContainer,
            typeBadgeInk = MaterialTheme.colorScheme.onSecondaryContainer,
            title = action.projectTitle,
            skipReason = action.skipReason,
            onToggle = onTogglePlan
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!action.category.isNullOrBlank()) {
                    MetaPill(action.category)
                }
                MetaPill("已选 $selectedStagesCount / ${action.stages.size} 步")
            }
        }

        // Expandable individual stage rows (each individually checkable)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 26.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            action.stages.forEachIndexed { idx, stage ->
                val stageEffectiveChecked = action.selected && stage.selected
                Surface(
                    shape = CampusShapeTokens.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = if (stageEffectiveChecked) 0.72f else 0.35f
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CampusShapeTokens.small)
                        .clickable(
                            enabled = !action.isExecuted,
                            role = Role.Checkbox,
                            onClick = { onToggleStage(idx) }
                        )
                        .heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionCheckIndicator(
                            checked = stageEffectiveChecked,
                            executed = action.isExecuted && stage.selected
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${idx + 1}. ${stage.title}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    textDecoration = if (!stageEffectiveChecked && !action.isExecuted) {
                                        TextDecoration.LineThrough
                                    } else {
                                        TextDecoration.None
                                    }
                                ),
                                color = MaterialTheme.colorScheme.onSurface.copy(
                                    alpha = if (stageEffectiveChecked) 1f else 0.5f
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!stage.dueTime.isNullOrBlank()) {
                                Text(
                                    text = "目标 ${stage.dueTime}",
                                    style = ChronoTypography.telemetryPill,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val prio = formatPriorityBadge(stage.priority)
                        if (prio != null && stage.priority != "normal") {
                            val (label, bg, ink) = prio
                            AtelierTag(text = label, containerColor = bg, contentColor = ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateMemoTimeActionRow(
    action: AiProposedAction.UpdateMemoTime,
    existingMemos: List<MemoItem>,
    onToggle: () -> Unit
) {
    val liveMemo = remember(existingMemos, action.memoId, action.memoTitle) {
        AiAssistantRepository.resolveTargetMemo(action.memoId, action.memoTitle, existingMemos)
    }
    val oldDisplay = remember(liveMemo, action.oldDueTimeDisplay) {
        liveMemo?.let { AiAssistantRepository.formatMemoDueDisplay(it) }
            ?: action.oldDueTimeDisplay
            ?: "未设时间"
    }
    val newDisplay = if (!action.newStartTime.isNullOrBlank()) {
        "${action.newStartTime} ~ ${action.newDueTime}"
    } else {
        action.newDueTime
    }

    ActionRowShell(
        checked = action.selected,
        executed = action.isExecuted,
        typeLabel = "调整时间",
        typeBadgeBg = MaterialTheme.colorScheme.tertiaryContainer,
        typeBadgeInk = MaterialTheme.colorScheme.onTertiaryContainer,
        title = liveMemo?.title ?: action.memoTitle,
        skipReason = action.skipReason,
        onToggle = onToggle
    ) {
        DiffLineRow(label = "时间", oldValue = oldDisplay, newValue = newDisplay)
    }
}

@Composable
private fun UpdateMemoMetaActionRow(
    action: AiProposedAction.UpdateMemoMeta,
    existingMemos: List<MemoItem>,
    onToggle: () -> Unit
) {
    val liveMemo = remember(existingMemos, action.memoId, action.memoTitle) {
        AiAssistantRepository.resolveTargetMemo(action.memoId, action.memoTitle, existingMemos)
    }

    ActionRowShell(
        checked = action.selected,
        executed = action.isExecuted,
        typeLabel = "更新属性",
        typeBadgeBg = MaterialTheme.colorScheme.secondaryContainer,
        typeBadgeInk = MaterialTheme.colorScheme.onSecondaryContainer,
        title = liveMemo?.title ?: action.memoTitle,
        skipReason = action.skipReason,
        onToggle = onToggle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!action.category.isNullOrBlank()) {
                DiffLineRow(
                    label = "分类",
                    oldValue = liveMemo?.category?.ifBlank { "个人" } ?: "原分类",
                    newValue = action.category
                )
            }
            if (!action.priority.isNullOrBlank()) {
                DiffLineRow(
                    label = "优先级",
                    oldValue = liveMemo?.let { priorityDisplayName(AiAssistantProtocol.priorityLongToLabel(it.priority)) } ?: "原优先级",
                    newValue = priorityDisplayName(action.priority)
                )
            }
            if (action.isPinnedToNotification != null) {
                DiffLineRow(
                    label = "常驻通知",
                    oldValue = if (liveMemo?.isPinnedToNotification == true) "已固定" else "未固定",
                    newValue = if (action.isPinnedToNotification) "已固定" else "取消固定"
                )
            }
            if (!action.repeatRule.isNullOrBlank()) {
                DiffLineRow(
                    label = "重复周期",
                    oldValue = liveMemo?.repeatRule?.ifBlank { "一次性日程" } ?: "原周期",
                    newValue = action.repeatRule
                )
            }
            if (!action.reminderMethod.isNullOrBlank()) {
                DiffLineRow(
                    label = "提醒方式",
                    oldValue = liveMemo?.let { reminderMethodDisplayName(it.reminderMode) } ?: "原提醒",
                    newValue = reminderMethodDisplayName(action.reminderMethod)
                )
            }
            if (action.reminderLeadMinutes != null) {
                DiffLineRow(
                    label = "提前提醒",
                    oldValue = liveMemo?.let { formatLeadMinutes(it.reminderOffsetMinutes) } ?: "原设置",
                    newValue = formatLeadMinutes(action.reminderLeadMinutes)
                )
            }
        }
    }
}

@Composable
private fun AppendNoteActionRow(
    action: AiProposedAction.AppendNote,
    onToggle: () -> Unit
) {
    ActionRowShell(
        checked = action.selected,
        executed = action.isExecuted,
        typeLabel = "追加至末尾",
        typeBadgeBg = MaterialTheme.colorScheme.surfaceContainerHigh,
        typeBadgeInk = MaterialTheme.colorScheme.onSurfaceVariant,
        title = action.memoTitle,
        skipReason = action.skipReason,
        onToggle = onToggle
    ) {
        Surface(
            shape = CampusShapeTokens.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                )
                Text(
                    text = action.textToAppend,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompleteMemoActionRow(
    action: AiProposedAction.CompleteMemo,
    existingMemos: List<MemoItem>,
    onToggle: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val liveMemo = remember(existingMemos, action.memoId, action.memoTitle) {
        AiAssistantRepository.resolveTargetMemo(action.memoId, action.memoTitle, existingMemos)
    }
    val isRecurring = remember(liveMemo) {
        liveMemo != null && MemoTimeEngine.isRecurring(liveMemo)
    }

    ActionRowShell(
        checked = action.selected,
        executed = action.isExecuted,
        typeLabel = "标记完成",
        typeBadgeBg = ext.successContainer,
        typeBadgeInk = ext.onSuccessContainer,
        title = liveMemo?.title ?: action.memoTitle,
        skipReason = action.skipReason,
        onToggle = onToggle
    ) {
        if (isRecurring) {
            AtelierTag(
                text = "循环任务 · 将顺延至下周期",
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartFocusActionRow(
    action: AiProposedAction.StartFocus,
    onToggle: () -> Unit
) {
    val ambientLabel = remember(action.ambientNoise) {
        action.ambientNoise?.let { id ->
            AmbientSoundPreset.entries.firstOrNull { it.id == id }?.label
        }
    }

    ActionRowShell(
        checked = action.selected,
        executed = action.isExecuted,
        typeLabel = "开启专注",
        typeBadgeBg = MaterialTheme.colorScheme.primaryContainer,
        typeBadgeInk = MaterialTheme.colorScheme.onPrimaryContainer,
        title = action.memoTitle?.takeIf { it.isNotBlank() } ?: "自由专注",
        skipReason = action.skipReason,
        onToggle = onToggle
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AtelierTag(
                text = "${action.durationMinutes} 分钟",
                leadingIcon = Icons.Rounded.PlayArrow,
                isTabular = true,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            if (!ambientLabel.isNullOrBlank()) {
                MetaPill(ambientLabel)
            }
            if (action.openFlipClock) {
                AtelierTag(
                    text = "全屏翻页",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
private fun DiffLineRow(
    label: String,
    oldValue: String,
    newValue: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = oldValue,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Text(
            text = "→",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = newValue,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun MetaPill(text: String) {
    AtelierTag(
        text = text,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun formatPriorityBadge(priority: String?): Triple<String, Color, Color>? {
    val ext = LocalExtendedColors.current
    return when (AiAssistantProtocol.normalizePriority(priority)) {
        "urgent" -> Triple("紧急", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        "high" -> Triple("重要", ext.warningContainer, ext.onWarningContainer)
        "normal" -> Triple("普通", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
        else -> null
    }
}

private fun priorityDisplayName(priority: String?): String = when (AiAssistantProtocol.normalizePriority(priority)) {
    "urgent" -> "紧急"
    "high" -> "重要"
    else -> "普通"
}

private fun reminderMethodDisplayName(method: String?): String = when (AiAssistantProtocol.normalizeReminderMethod(method)) {
    "ALARM" -> "系统闹钟强唤醒"
    "NOTIFICATION_CONTINUOUS" -> "持续阶段通知"
    else -> "单次通知"
}

private fun formatLeadMinutes(minutes: Int): String = when {
    minutes < 0 -> "不提醒"
    minutes == 0 -> "准时提醒"
    minutes >= 60 && minutes % 60 == 0 -> "提前 ${minutes / 60} 小时"
    else -> "提前 $minutes 分钟"
}

private fun formatReminderBadge(method: String?, leadMinutes: Int?): String? {
    val normalizedMethod = AiAssistantProtocol.normalizeReminderMethod(method)
    val methodText = when (normalizedMethod) {
        "ALARM" -> "系统闹钟"
        "NOTIFICATION_CONTINUOUS" -> "持续通知"
        "NOTIFICATION" -> "通知提醒"
        else -> null
    }
    val leadText = leadMinutes?.let { formatLeadMinutes(it) }
    return when {
        methodText != null && leadText != null -> "$methodText · $leadText"
        methodText != null -> methodText
        leadText != null -> leadText
        else -> null
    }
}
