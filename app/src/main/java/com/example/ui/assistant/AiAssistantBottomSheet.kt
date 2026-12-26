package com.example.ui.assistant

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ContentPasteSearch
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.CustomAiConfig
import com.example.system.ai.AiAssistantMode
import com.example.system.ai.AiAssistantRepository
import com.example.system.ai.AiChatMessage
import com.example.system.ai.AiExecutionDefaults
import com.example.system.ai.AiExecutionResult
import com.example.system.ai.AiMemoExecutionGateway
import com.example.system.ai.AiMessageRole
import com.example.system.ai.StartFocusLaunchRequest
import com.example.ui.components.AtelierBottomSheet
import com.example.ui.components.LiveBreathingDot
import com.example.ui.settings.CustomAiConfigSheet
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion

private data class AiSuggestionPrompt(
    val label: String,
    val fillOnlyPrefix: String? = null
)

private val QUICK_ACTION_SUGGESTIONS = listOf(
    AiSuggestionPrompt(
        label = "粘贴群通知提取 DDL",
        fillOnlyPrefix = "请帮我从下面这段群通知中提取 DDL：\n"
    ),
    AiSuggestionPrompt(label = "下月 10 号交毛概论文，拆成 4 步"),
    AiSuggestionPrompt(label = "高数作业标紧急并设闹钟提醒"),
    AiSuggestionPrompt(label = "开 45 分钟专注，配暖炉微火")
)

private val PLAN_QA_SUGGESTIONS = listOf(
    AiSuggestionPrompt(label = "这周哪天最空？帮我排期"),
    AiSuggestionPrompt(label = "今晚有 40 分钟，先做什么？"),
    AiSuggestionPrompt(label = "复盘一下我近 7 天的专注")
)

/**
 * Dual-mode AI Learning Assistant bottom sheet ("行动" | "对话").
 *
 * Strictly reuses [AtelierBottomSheet] so immersive fullscreen system bars, `SOFT_INPUT_ADJUST_RESIZE`,
 * and IME/navigation-bar avoidance stay unified with the rest of the application.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantBottomSheet(
    assistantViewModel: AiAssistantViewModel,
    allMemos: List<MemoItem>,
    categories: List<CategoryTag>,
    focusSessions: List<FocusSessionEntity>,
    currentTimeMillis: Long,
    executionDefaults: AiExecutionDefaults,
    memoGateway: AiMemoExecutionGateway,
    onShowMessage: (String) -> Unit,
    onOpenOfflineStageBreakdown: () -> Unit,
    onOpenOfflineNoticeExtract: () -> Unit,
    onStartFocusRequested: (StartFocusLaunchRequest) -> Unit,
    onOpenMemo: (MemoItem) -> Unit = {},
    onFocusMemo: (MemoItem) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val uiState by assistantViewModel.uiState.collectAsStateWithLifecycle()

    val aiConfig = remember(uiState.configRevision) {
        CustomAiConfig.load(context)
    }

    var inputText by rememberSaveable { mutableStateOf("") }
    var showConfigSheet by rememberSaveable { mutableStateOf(false) }
    val inputFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size, uiState.isLoading) {
        val totalItems = uiState.messages.size + if (uiState.isLoading) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    fun submitPrompt(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || uiState.isLoading) return
        inputText = ""
        keyboardController?.hide()
        assistantViewModel.sendMessage(
            context = context,
            rawInput = clean,
            allMemos = allMemos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = currentTimeMillis
        )
    }

    AtelierBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentHeightFraction = 0.86f,
        bottomPadding = 12.dp,
        horizontalPadding = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("ai_assistant_bottom_sheet")
        ) {
            // 1. Top Header Bar: Mode Segmented Pill ("行动" | "对话") + Clear + Close
            AiAssistantTopHeader(
                mode = uiState.mode,
                hasMessages = uiState.messages.isNotEmpty(),
                onSelectMode = assistantViewModel::setMode,
                onClear = { assistantViewModel.clearConversation() },
                onClose = onDismiss
            )

            Spacer(modifier = Modifier.height(6.dp))

            AiModeStatusCaption(mode = uiState.mode)

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Main Content Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    !aiConfig.isConfigured -> {
                        AiUnconfiguredEmptyState(
                            mode = uiState.mode,
                            onOpenConfig = { showConfigSheet = true },
                            onOpenOfflineStageBreakdown = {
                                onDismiss()
                                onOpenOfflineStageBreakdown()
                            },
                            onOpenOfflineNoticeExtract = {
                                onDismiss()
                                onOpenOfflineNoticeExtract()
                            }
                        )
                    }

                    uiState.messages.isEmpty() && !uiState.isLoading -> {
                        AiConfiguredEmptyState(
                            mode = uiState.mode,
                            onSuggestionClick = { suggestion ->
                                if (suggestion.fillOnlyPrefix != null) {
                                    inputText = suggestion.fillOnlyPrefix
                                    inputFocusRequester.requestFocus()
                                    keyboardController?.show()
                                } else {
                                    submitPrompt(suggestion.label)
                                }
                            }
                        )
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("ai_assistant_message_list"),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = uiState.messages,
                                key = { it.id }
                            ) { message ->
                                AiChatMessageItem(
                                    message = message,
                                    existingMemos = allMemos,
                                    isExecuting = uiState.executingMessageId == message.id,
                                    onRetry = {
                                        assistantViewModel.retryErrorMessage(
                                            context = context,
                                            errorMessageId = message.id,
                                            allMemos = allMemos,
                                            categories = categories,
                                            focusSessions = focusSessions,
                                            nowMillis = currentTimeMillis
                                        )
                                    },
                                    onToggleAction = { actionId ->
                                        assistantViewModel.toggleActionSelected(message.id, actionId)
                                    },
                                    onToggleStage = { actionId, stageIdx ->
                                        assistantViewModel.toggleStageSelected(message.id, actionId, stageIdx)
                                    },
                                    onConfirmExecute = {
                                        assistantViewModel.executeMessageActions(
                                            context = context,
                                            messageId = message.id,
                                            existingMemos = allMemos,
                                            memoGateway = memoGateway,
                                            defaults = executionDefaults,
                                            onCompleted = { result: AiExecutionResult ->
                                                val focusReq = result.startFocusRequest
                                                if (focusReq != null) {
                                                    onDismiss()
                                                    onStartFocusRequested(focusReq)
                                                } else if (result.executionSummary.isNotBlank()) {
                                                    onShowMessage(result.executionSummary)
                                                }
                                            }
                                        )
                                    },
                                    onOpenMemo = { memo ->
                                        onDismiss()
                                        onOpenMemo(memo)
                                    },
                                    onFocusMemo = { memo ->
                                        onDismiss()
                                        onFocusMemo(memo)
                                    }
                                )
                            }

                            if (uiState.isLoading) {
                                item(key = "ai_loading_indicator") {
                                    AiThinkingRow(
                                        onCancel = { assistantViewModel.cancelActiveRequest() }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Bottom Input Bar (pinned tightly above IME)
            if (aiConfig.isConfigured) {
                Spacer(modifier = Modifier.height(8.dp))
                AiAssistantInputBar(
                    mode = uiState.mode,
                    text = inputText,
                    isLoading = uiState.isLoading,
                    focusRequester = inputFocusRequester,
                    onTextChange = { inputText = it },
                    onSend = { submitPrompt(inputText) },
                    onStop = { assistantViewModel.cancelActiveRequest() }
                )
            }
        }
    }

    if (showConfigSheet) {
        CustomAiConfigSheet(
            initialConfig = aiConfig,
            onConfigSaved = {
                assistantViewModel.notifyConfigUpdated()
                showConfigSheet = false
            },
            onShowMessage = onShowMessage,
            onDismiss = { showConfigSheet = false }
        )
    }
}

@Composable
private fun AiAssistantTopHeader(
    mode: AiAssistantMode,
    hasMessages: Boolean,
    onSelectMode: (AiAssistantMode) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val hapticFeedback = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // High-contrast dual-segment mode capsule: "行动" | "对话"
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
            ),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val segments = listOf(
                    Triple(AiAssistantMode.QUICK_ACTION, "行动", Icons.Outlined.Bolt),
                    Triple(AiAssistantMode.PLAN_QA, "对话", Icons.Outlined.Forum)
                )
                segments.forEach { (segmentMode, label, icon) ->
                    val isSelected = mode == segmentMode
                    val animSpec = tween<Color>(CampusMotion.duration(180, reducedMotion))
                    val pillBg by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        },
                        animationSpec = animSpec,
                        label = "ai_mode_bg_${segmentMode.name}"
                    )
                    val pillInk by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = animSpec,
                        label = "ai_mode_ink_${segmentMode.name}"
                    )
                    Surface(
                        shape = CircleShape,
                        color = pillBg,
                        shadowElevation = if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 84.dp)
                            .clip(CircleShape)
                            .semantics {
                                selected = isSelected
                                contentDescription = "$label 模式"
                            }
                            .clickable(
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectMode(segmentMode)
                                }
                            )
                            .testTag("ai_mode_pill_${segmentMode.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = pillInk,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = label,
                                style = if (isSelected) {
                                    EmphasizedTypography.labelLarge
                                } else {
                                    MaterialTheme.typography.labelLarge
                                },
                                color = pillInk,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Right cluster: optional Clear + Close
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (hasMessages) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("ai_clear_conversation_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = "清空对话",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("ai_close_sheet_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭 AI 助手",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun AiModeStatusCaption(
    mode: AiAssistantMode
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            fadeIn(tween(CampusMotion.duration(160, reducedMotion))) togetherWith
                fadeOut(tween(CampusMotion.duration(120, reducedMotion)))
        },
        label = "ai_mode_status_caption"
    ) { currentMode ->
        val badgeText = if (currentMode == AiAssistantMode.QUICK_ACTION) "行动模式" else "对话模式"
        val description = if (currentMode == AiAssistantMode.QUICK_ACTION) {
            "一句话速记待办、改时间、标完成或开专注"
        } else {
            "结合近期日程与专注统计做排期分析和复盘"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AiUnconfiguredEmptyState(
    mode: AiAssistantMode,
    onOpenConfig: () -> Unit,
    onOpenOfflineStageBreakdown: () -> Unit,
    onOpenOfflineNoticeExtract: () -> Unit
) {
    val modeHint = if (mode == AiAssistantMode.QUICK_ACTION) {
        "当前处于「行动」模式：配置后可一句话提取群通知、批量改期、标完成或一键开启专注。"
    } else {
        "当前处于「对话」模式：配置后可结合近期日程与近 7 天专注记录做排期规划与复习建议。"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CampusShapeTokens.extraLarge,
            color = CampusDepth.editorialCardContainer(),
            border = CampusDepth.hairlineBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CampusShapeTokens.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        imageVector = if (mode == AiAssistantMode.QUICK_ACTION) {
                            Icons.Outlined.Bolt
                        } else {
                            Icons.Outlined.Forum
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Text(
                    text = "配置你自己的 AI 模型接口即可开启 AI 助手",
                    style = EmphasizedTypography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "$modeHint 密钥仅保存在本地设备。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onOpenConfig,
                    shape = CampusShapeTokens.medium,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_go_config_model_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "去配置模型",
                        style = EmphasizedTypography.labelLarge
                    )
                }
            }
        }

        // Offline Quick Entries
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "无需接口也可直接使用离线能力",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OfflineQuickEntryCard(
                    icon = Icons.Outlined.Route,
                    title = "本地倒推拆解",
                    subtitle = "离线生成阶段计划",
                    testTag = "ai_offline_stage_breakdown_btn",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenOfflineStageBreakdown
                )
                OfflineQuickEntryCard(
                    icon = Icons.Outlined.ContentPasteSearch,
                    title = "群通知提取",
                    subtitle = "本地解析时间与地点",
                    testTag = "ai_offline_notice_extract_btn",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenOfflineNoticeExtract
                )
            }
        }
    }
}

@Composable
private fun OfflineQuickEntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CampusDepth.hairlineBorder(),
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(CampusShapeTokens.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = title,
                style = EmphasizedTypography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiConfiguredEmptyState(
    mode: AiAssistantMode,
    onSuggestionClick: (AiSuggestionPrompt) -> Unit
) {
    val suggestions = remember(mode) {
        when (mode) {
            AiAssistantMode.QUICK_ACTION -> QUICK_ACTION_SUGGESTIONS
            AiAssistantMode.PLAN_QA -> PLAN_QA_SUGGESTIONS
        }
    }
    val headline = when (mode) {
        AiAssistantMode.QUICK_ACTION -> "告诉我你想安排什么任务？"
        AiAssistantMode.PLAN_QA -> "结合近期 DDL 与专注记录做排期复盘"
    }
    val subline = when (mode) {
        AiAssistantMode.QUICK_ACTION -> "所有变更都会先以提案卡片呈现，由你勾选确认后再写入。"
        AiAssistantMode.PLAN_QA -> "你可以询问空闲时段、任务优先级排序、阶段拆解或专注复盘。"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = headline,
                    style = EmphasizedTypography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                suggestions.forEachIndexed { idx, suggestion ->
                    Surface(
                        shape = CampusShapeTokens.medium,
                        color = CampusDepth.editorialCardContainer(),
                        border = CampusDepth.hairlineBorder(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CampusShapeTokens.medium)
                            .clickable(
                                role = Role.Button,
                                onClick = { onSuggestionClick(suggestion) }
                            )
                            .testTag("ai_suggestion_${mode.name.lowercase()}_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = suggestion.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "仅发送当前问题与精简的近期任务摘要至你自配的接口，不上传正文与图片。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, bottom = 4.dp, start = 8.dp, end = 8.dp)
        )
    }
}

internal fun sanitizeAiDisplayText(raw: String): String =
    AiAssistantRepository.sanitizeAiReplyText(raw)

private val AI_BOLD_SEGMENT_REGEX = Regex("""\*\*(.+?)\*\*""")
private val AI_LIST_BULLET_REGEX = Regex("""^(\s*)[*-]\s+(.+)$""")

internal fun buildAiMarkdownAnnotatedString(raw: String): AnnotatedString {
    val sanitized = sanitizeAiDisplayText(raw)
    val lines = sanitized.lines()
    return buildAnnotatedString {
        lines.forEachIndexed { lineIdx, rawLine ->
            val bulletMatch = AI_LIST_BULLET_REGEX.matchEntire(rawLine)
            val displayLine = if (bulletMatch != null) {
                val indent = if (bulletMatch.groupValues[1].length >= 2) "    " else "  "
                "${indent}· ${bulletMatch.groupValues[2]}"
            } else {
                rawLine
            }

            var cursor = 0
            AI_BOLD_SEGMENT_REGEX.findAll(displayLine).forEach { match ->
                if (match.range.first > cursor) {
                    append(displayLine.substring(cursor, match.range.first))
                }
                val boldStart = length
                append(match.groupValues[1])
                addStyle(
                    style = SpanStyle(fontWeight = FontWeight.SemiBold),
                    start = boldStart,
                    end = length
                )
                cursor = match.range.last + 1
            }
            if (cursor < displayLine.length) {
                append(displayLine.substring(cursor))
            }
            if (lineIdx < lines.lastIndex) {
                append('\n')
            }
        }
    }
}

internal fun findMentionedLocalMemos(
    replyText: String,
    existingMemos: List<MemoItem>,
    maxMatches: Int = 2
): List<MemoItem> {
    val cleanReply = sanitizeAiDisplayText(replyText)
    if (cleanReply.isBlank() || existingMemos.isEmpty()) return emptyList()
    return existingMemos
        .asSequence()
        .filter { it.title.trim().length >= 2 }
        .sortedWith(
            compareBy<MemoItem> { it.isCompleted }
                .thenByDescending { it.title.trim().length }
        )
        .filter { memo ->
            val needle = memo.title.trim()
            cleanReply.contains(needle, ignoreCase = true)
        }
        .distinctBy { it.id }
        .take(maxMatches.coerceAtLeast(1))
        .toList()
}

@Composable
private fun AiChatMessageItem(
    message: AiChatMessage,
    existingMemos: List<MemoItem>,
    isExecuting: Boolean,
    onRetry: () -> Unit,
    onToggleAction: (String) -> Unit,
    onToggleStage: (String, Int) -> Unit,
    onConfirmExecute: () -> Unit,
    onOpenMemo: (MemoItem) -> Unit,
    onFocusMemo: (MemoItem) -> Unit
) {
    if (message.role == AiMessageRole.USER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 6.dp
                ),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
        return
    }

    if (message.isError) {
        Surface(
            shape = CampusShapeTokens.medium,
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
            border = BorderStroke(
                0.75.dp,
                MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_retry_btn_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("重试", style = EmphasizedTypography.labelLarge)
                }
            }
        }
        return
    }

    // Standard Assistant Reply + Optional Mentioned Memo Quick Pills + Action Proposal Cards
    val formattedReply = remember(message.text) {
        buildAiMarkdownAnnotatedString(message.text)
    }
    val mentionedMemos = remember(message.text, existingMemos) {
        findMentionedLocalMemos(message.text, existingMemos, maxMatches = 2)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 18.dp
            ),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formattedReply,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (mentionedMemos.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        mentionedMemos.forEach { memo ->
                            val shortTitle = if (memo.title.length > 12) {
                                "${memo.title.take(12)}…"
                            } else {
                                memo.title
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onOpenMemo(memo) }
                                        .testTag("ai_reply_view_memo_${memo.id}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "查看 · $shortTitle",
                                            style = EmphasizedTypography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onFocusMemo(memo) }
                                        .testTag("ai_reply_focus_memo_${memo.id}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "去专注",
                                            style = EmphasizedTypography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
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
        }

        if (message.actions.isNotEmpty()) {
            AiActionProposalGroupCard(
                messageId = message.id,
                actions = message.actions,
                existingMemos = existingMemos,
                executionSummary = message.executionSummary,
                isExecuting = isExecuting,
                onToggleAction = onToggleAction,
                onToggleStage = onToggleStage,
                onConfirmExecute = onConfirmExecute
            )
        }
    }
}

@Composable
private fun AiThinkingRow(
    onCancel: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveBreathingDot(
                    color = MaterialTheme.colorScheme.primary,
                    size = 7.dp
                )
                Text(
                    text = "思考中…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_cancel_thinking_btn")
            ) {
                Text(
                    text = "取消",
                    style = EmphasizedTypography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AiAssistantInputBar(
    mode: AiAssistantMode,
    text: String,
    isLoading: Boolean,
    focusRequester: FocusRequester,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val placeholder = when (mode) {
        AiAssistantMode.QUICK_ACTION -> "粘贴群通知，或说“明晚8点交实验报告”…"
        AiAssistantMode.PLAN_QA -> "问问你的排期、待办优先级或专注情况…"
    }
    val canSend = text.isNotBlank() && !isLoading

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (isFocused) 1.25.dp else 0.75.dp,
            color = if (isFocused) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .padding(vertical = 8.dp)
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 21.sp
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    minLines = 1,
                    maxLines = 5,
                    interactionSource = interactionSource,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("ai_assistant_input_field")
                )
            }

            // Right Send / Stop Action Button (guaranteed 48dp touch target)
            IconButton(
                onClick = {
                    if (isLoading) onStop() else if (canSend) onSend()
                },
                enabled = isLoading || canSend,
                modifier = Modifier.testTag(
                    if (isLoading) "ai_stop_btn" else "ai_send_btn"
                )
            ) {
                val containerBg = when {
                    isLoading -> MaterialTheme.colorScheme.errorContainer
                    canSend -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                }
                val iconTint = when {
                    isLoading -> MaterialTheme.colorScheme.onErrorContainer
                    canSend -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(containerBg)
                ) {
                    Icon(
                        imageVector = if (isLoading) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                        contentDescription = if (isLoading) "停止生成" else "发送",
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
