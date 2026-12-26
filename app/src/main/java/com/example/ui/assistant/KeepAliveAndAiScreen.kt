package com.example.ui.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ContentPasteSearch
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StudyTemplateStore
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.CustomAiConfig
import com.example.system.atelierImeNavigationPadding
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTag
import com.example.ui.components.AtelierTextField
import com.example.ui.components.AtelierTonalButton
import com.example.ui.components.CampusHaptic
import com.example.ui.components.ChronoBadge
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.campusPressable
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.settings.CustomAiConfigSheet
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalWidthClass
import com.example.ui.theme.WidthClass
import com.example.ui.theme.solidMutedTextOnSurface
import com.example.ui.viewmodel.AiPlannerState
import com.example.ui.viewmodel.DailyEffortIntensity
import com.example.ui.viewmodel.LocalStudyTemplate
import com.example.ui.viewmodel.PlannerEngineMode
import com.example.ui.viewmodel.SuggestedSubtask
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class ActiveToolboxModal {
    NONE,
    STAGE_BREAKDOWN,
    DDL_WALL,
    PROCRASTINATION_BREAKER,
    TASK_TEMPLATES
}

/**
 * 「学途工具箱」— Chrono-Paper Atelier Editorial Bento Hub
 * 收纳：截止倒数日墙（实时头牌聚光卡）、智能阶段任务拆解、拖延破冰选一个、高频任务模板库
 */
@Composable
fun KeepAliveAndAiScreen(
    allMemos: List<MemoItem>,
    currentTimeMillis: Long,
    academicWeekVersion: Int,
    aiPlannerState: AiPlannerState,
    categories: List<CategoryTag>,
    onGenerateBreakdown: (String, PlannerEngineMode, Int, LocalStudyTemplate, DailyEffortIntensity) -> Unit,
    onAdjustSubtaskDays: (Int, Int) -> Unit = { _, _ -> },
    onToggleSubtaskSelected: (Int) -> Unit = {},
    onApplyCategoryToAll: (String) -> Unit = {},
    onRemoveSubtask: (Int) -> Unit = {},
    onClearPlan: () -> Unit = {},
    onImportSubtasks: (projectTitle: String, subtasks: List<SuggestedSubtask>) -> Unit,
    onStartQuick25mFocus: (MemoItem?) -> Unit = {},
    onOpenMemo: (MemoItem) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onOpenAiAssistant: () -> Unit = {},
    onOpenNoticeExtract: () -> Unit = {},
    onOpenFocusAnalytics: () -> Unit = {},
    todayFocusMinutes: Int = 0,
    openStageBreakdownTrigger: Int = 0,
    aiConfigRevision: Int = 0
) {
    val context = LocalContext.current

    var activeModalName by rememberSaveable { mutableStateOf(ActiveToolboxModal.NONE.name) }
    var lastHandledStageTrigger by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(openStageBreakdownTrigger) {
        if (openStageBreakdownTrigger > lastHandledStageTrigger) {
            lastHandledStageTrigger = openStageBreakdownTrigger
            activeModalName = ActiveToolboxModal.STAGE_BREAKDOWN.name
        }
    }
    val activeModal = remember(activeModalName) {
        ActiveToolboxModal.entries.firstOrNull { it.name == activeModalName }
            ?: ActiveToolboxModal.NONE
    }
    var showPreviewSheet by rememberSaveable { mutableStateOf(false) }

    val successState = aiPlannerState as? AiPlannerState.Success
    LaunchedEffect(successState?.generationToken) {
        showPreviewSheet = successState != null
    }

    val uncompletedMemos = remember(allMemos) {
        allMemos.filter { !it.isCompleted }
    }
    val trackedDdlMemos = remember(uncompletedMemos) {
        val major = uncompletedMemos.filter { it.priority >= 2L || it.category == "考试复习" }
        (if (major.isNotEmpty()) major else uncompletedMemos)
            .sortedWith(compareBy<MemoItem> { it.deadlineMillis }.thenByDescending { it.priority })
    }
    val topUrgentMemo = trackedDdlMemos.firstOrNull()
    val academicWeekBadge = remember(currentTimeMillis, academicWeekVersion) {
        CampusAcademicHelper.formatAcademicWeekBadge(context, currentTimeMillis)
    }
    val aiReady = remember(activeModalName, aiConfigRevision) {
        CustomAiConfig.load(context).isConfigured
    }
    val templateCount = remember(activeModalName) {
        StudyTemplateStore.loadTemplates(context).size
    }

    val widthClass = LocalWidthClass.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .atelierHorizonGlow(intensity = 0.72f),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtelierDimens.ScreenHorizontalPadding, vertical = CampusSpacing.md)
                .padding(bottom = 112.dp)
                .testTag("keepalive_and_ai_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            if (widthClass == WidthClass.Expanded) {
                // Expanded Tablet Architectural Bento
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DdlWallSpotlightBentoCard(
                        topMemo = topUrgentMemo,
                        trackedCount = trackedDdlMemos.size,
                        currentTimeMillis = currentTimeMillis,
                        modifier = Modifier.weight(1.25f),
                        onClick = { activeModalName = ActiveToolboxModal.DDL_WALL.name }
                    )
                    AiLearningAssistantBentoCard(
                        aiReady = aiReady,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenAiAssistant
                    )
                }
                StageBreakdownBentoCard(
                    aiReady = aiReady,
                    hasPendingPlan = successState != null,
                    pendingCount = successState?.subtasks?.count { it.isSelected } ?: 0,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { activeModalName = ActiveToolboxModal.STAGE_BREAKDOWN.name }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ToolboxCompactModuleCard(
                        eyebrow = "破冰起步",
                        icon = Icons.Outlined.AutoAwesome,
                        title = "帮我选一个",
                        subtitle = "拖延破冰 · 随机锁定 25 分钟起步",
                        metricBadge = "${uncompletedMemos.size} 项候选",
                        testTag = "toolbox_card_breaker",
                        modifier = Modifier.weight(1f),
                        onClick = { activeModalName = ActiveToolboxModal.PROCRASTINATION_BREAKER.name }
                    )
                    ToolboxCompactModuleCard(
                        eyebrow = "标准流程",
                        icon = Icons.Outlined.Bookmarks,
                        title = "高频任务模板",
                        subtitle = "一键套用学业流程模板",
                        metricBadge = "$templateCount 套模板",
                        testTag = "toolbox_card_templates",
                        modifier = Modifier.weight(1f),
                        onClick = { activeModalName = ActiveToolboxModal.TASK_TEMPLATES.name }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ToolboxCompactModuleCard(
                        eyebrow = "文本解析",
                        icon = Icons.Outlined.ContentPasteSearch,
                        title = "群通知智能提取",
                        subtitle = "粘贴群通知一键解析 DDL 与地点",
                        metricBadge = "离线可用",
                        testTag = "toolbox_card_notice_extract",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenNoticeExtract
                    )
                    ToolboxCompactModuleCard(
                        eyebrow = "时间账本",
                        icon = Icons.Outlined.Insights,
                        title = "专注复盘统计",
                        subtitle = "热力图、时段分布与专注明细",
                        metricBadge = if (todayFocusMinutes > 0) "今日 ${todayFocusMinutes}m" else "复盘图表",
                        testTag = "toolbox_card_focus_analytics",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenFocusAnalytics
                    )
                }
            } else {
                // Compact / Medium Editorial Bento Stack
                DdlWallSpotlightBentoCard(
                    topMemo = topUrgentMemo,
                    trackedCount = trackedDdlMemos.size,
                    currentTimeMillis = currentTimeMillis,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { activeModalName = ActiveToolboxModal.DDL_WALL.name }
                )

                AiLearningAssistantBentoCard(
                    aiReady = aiReady,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenAiAssistant
                )

                StageBreakdownBentoCard(
                    aiReady = aiReady,
                    hasPendingPlan = successState != null,
                    pendingCount = successState?.subtasks?.count { it.isSelected } ?: 0,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { activeModalName = ActiveToolboxModal.STAGE_BREAKDOWN.name }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolboxCompactModuleCard(
                        eyebrow = "破冰起步",
                        icon = Icons.Outlined.AutoAwesome,
                        title = "帮我选一个",
                        subtitle = "拖延破冰 · 立刻开干",
                        metricBadge = "${uncompletedMemos.size} 项候选",
                        testTag = "toolbox_card_breaker",
                        modifier = Modifier.weight(1f),
                        onClick = { activeModalName = ActiveToolboxModal.PROCRASTINATION_BREAKER.name }
                    )
                    ToolboxCompactModuleCard(
                        eyebrow = "标准流程",
                        icon = Icons.Outlined.Bookmarks,
                        title = "高频任务模板",
                        subtitle = "一键套用学业流程模板",
                        metricBadge = "$templateCount 套",
                        testTag = "toolbox_card_templates",
                        modifier = Modifier.weight(1f),
                        onClick = { activeModalName = ActiveToolboxModal.TASK_TEMPLATES.name }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolboxCompactModuleCard(
                        eyebrow = "文本解析",
                        icon = Icons.Outlined.ContentPasteSearch,
                        title = "群通知智能提取",
                        subtitle = "一键提取 DDL 与地点",
                        metricBadge = "离线可用",
                        testTag = "toolbox_card_notice_extract",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenNoticeExtract
                    )
                    ToolboxCompactModuleCard(
                        eyebrow = "时间账本",
                        icon = Icons.Outlined.Insights,
                        title = "专注复盘统计",
                        subtitle = "热力图与专注分布",
                        metricBadge = if (todayFocusMinutes > 0) "今日 ${todayFocusMinutes}m" else "复盘图表",
                        testTag = "toolbox_card_focus_analytics",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenFocusAnalytics
                    )
                }
            }
        }
    }

    when (activeModal) {
        ActiveToolboxModal.STAGE_BREAKDOWN -> {
            StageBreakdownWorkbenchSheet(
                aiPlannerState = aiPlannerState,
                onGenerateBreakdown = onGenerateBreakdown,
                onOpenPreview = { showPreviewSheet = true },
                onClearPlan = onClearPlan,
                onShowMessage = onShowMessage,
                onDismiss = { activeModalName = ActiveToolboxModal.NONE.name }
            )
        }
        ActiveToolboxModal.DDL_WALL -> {
            DeadlineCountdownWallSheet(
                allMemos = allMemos,
                currentTimeMillis = currentTimeMillis,
                academicWeekVersion = academicWeekVersion,
                onMemoClick = onOpenMemo,
                onStartFocusForMemo = onStartQuick25mFocus,
                onDismiss = { activeModalName = ActiveToolboxModal.NONE.name }
            )
        }
        ActiveToolboxModal.PROCRASTINATION_BREAKER -> {
            ProcrastinationBreakerSheet(
                uncompletedMemos = uncompletedMemos,
                currentTimeMillis = currentTimeMillis,
                onStartQuick25mFocus = onStartQuick25mFocus,
                onShowMessage = onShowMessage,
                onDismiss = { activeModalName = ActiveToolboxModal.NONE.name }
            )
        }
        ActiveToolboxModal.TASK_TEMPLATES -> {
            TaskTemplateLibrarySheet(
                categories = categories,
                currentTimeMillis = currentTimeMillis,
                onApplyTemplateAsProject = { projectTitle, subtasks ->
                    activeModalName = ActiveToolboxModal.NONE.name
                    onImportSubtasks(projectTitle, subtasks)
                },
                onShowMessage = onShowMessage,
                onDismiss = { activeModalName = ActiveToolboxModal.NONE.name }
            )
        }
        ActiveToolboxModal.NONE -> {}
    }

    if (showPreviewSheet && successState != null) {
        StageBreakdownPreviewBottomSheet(
            state = successState,
            categories = categories,
            onAdjustSubtaskDays = onAdjustSubtaskDays,
            onToggleSubtaskSelected = onToggleSubtaskSelected,
            onApplyCategoryToAll = onApplyCategoryToAll,
            onRemoveSubtask = onRemoveSubtask,
            onSwitchLocalTemplate = { newTemplate ->
                val goal = successState.sourceGoal.ifBlank { successState.projectTitle }
                onGenerateBreakdown(
                    goal,
                    PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR,
                    successState.sourceTotalDays,
                    newTemplate,
                    DailyEffortIntensity.NORMAL
                )
            },
            onImport = { projectTitle ->
                showPreviewSheet = false
                activeModalName = ActiveToolboxModal.NONE.name
                onImportSubtasks(projectTitle, successState.subtasks)
            },
            onDismiss = { showPreviewSheet = false }
        )
    }
}

/**
 * Hero Bento Card for DDL Countdown Wall — surfaces the live #1 closest deadline
 * with tabular numerals and urgency indicator directly on the Toolbox Hub.
 */
@Composable
private fun DdlWallSpotlightBentoCard(
    topMemo: MemoItem?,
    trackedCount: Int,
    currentTimeMillis: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val dayMs = 24L * 3600_000L
    val remainingMs = topMemo?.let { it.deadlineMillis - currentTimeMillis }
    val isOverdue = remainingMs != null && remainingMs < 0L
    val isUrgent = remainingMs != null && remainingMs in 0L..(3L * dayMs)

    val heroContainer = MaterialTheme.colorScheme.primaryContainer
    val heroOnContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val heroMutedInk = heroOnContainer.copy(alpha = 0.78f)
    val accentColor = when {
        isOverdue -> MaterialTheme.colorScheme.error
        isUrgent -> ext.warning
        else -> heroOnContainer
    }
    val badgeBg = when {
        isOverdue -> MaterialTheme.colorScheme.error
        isUrgent -> ext.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeInk = when {
        isOverdue -> MaterialTheme.colorScheme.onError
        isUrgent -> ext.onWarning
        else -> MaterialTheme.colorScheme.onPrimary
    }

    val heroNumber = remember(remainingMs) {
        if (remainingMs == null) {
            "00"
        } else {
            val days = (abs(remainingMs) / dayMs).toInt()
            if (days > 0) String.format(Locale.US, "%02d", days)
            else String.format(Locale.US, "%02d", ((abs(remainingMs) % dayMs) / 3600_000L).coerceAtLeast(1L))
        }
    }
    val heroUnit = remember(remainingMs) {
        when {
            remainingMs == null -> "空档"
            remainingMs < 0L -> if (abs(remainingMs) >= dayMs) "天已逾期" else "小时逾期"
            remainingMs >= dayMs -> "天截止"
            else -> "小时冲刺"
        }
    }

    Surface(
        shape = CampusShapeTokens.extraLarge,
        color = heroContainer,
        contentColor = heroOnContainer,
        border = if (isOverdue) {
            BorderStroke(1.25.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        } else {
            null
        },
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = 154.dp)
            .clip(CampusShapeTokens.extraLarge)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("toolbox_card_ddl_wall")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AtelierDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CampusShapeTokens.medium)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventNote,
                            contentDescription = "DDL 倒数日墙",
                            tint = badgeInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "截止看板",
                            style = ChronoTypography.eyebrowCode,
                            color = heroMutedInk
                        )
                        Text(
                            text = "DDL 倒数日墙",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = heroOnContainer
                        )
                    }
                }

                ChronoBadge(
                    text = if (trackedCount > 0) "$trackedCount 项追踪" else "空闲",
                    containerColor = badgeBg,
                    contentColor = badgeInk,
                    showLiveDot = isOverdue || isUrgent,
                    dotColor = badgeInk
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (topMemo != null) "最近截止焦点" else "当前暂无重点 DDL",
                        style = MaterialTheme.typography.bodySmall,
                        color = heroMutedInk
                    )
                    Text(
                        text = topMemo?.title ?: "打开倒数日墙检视全学期阶段计划",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = heroOnContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = heroNumber,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 36.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = accentColor
                    )
                    Text(
                        text = heroUnit,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor.copy(alpha = 0.88f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StageBreakdownBentoCard(
    aiReady: Boolean,
    hasPendingPlan: Boolean,
    pendingCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (hasPendingPlan) {
            BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            null
        },
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = 132.dp)
            .clip(CampusShapeTokens.extraLarge)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("toolbox_card_breakdown")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AtelierDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CampusShapeTokens.medium)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timeline,
                            contentDescription = "阶段任务拆解",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "阶段拆解",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "阶段任务拆解",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (hasPendingPlan) {
                    ChronoBadge(
                        text = "待导入 $pendingCount",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        showLiveDot = true,
                        dotColor = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI 负荷排期与本地截止日倒推，一键生成阶段清单",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                AtelierTag(
                    text = if (aiReady) "AI 已就绪" else "本地倒推",
                    containerColor = if (aiReady) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (aiReady) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun AiLearningAssistantBentoCard(
    aiReady: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = 124.dp)
            .clip(CampusShapeTokens.extraLarge)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("toolbox_card_ai_assistant")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AtelierDimens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CampusShapeTokens.medium)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "AI 学习助手",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "行动 · 对话",
                            style = ChronoTypography.eyebrowCode,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "AI 学习助手",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "一句话速记与拆解 · 结合日程排期复盘",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                AtelierTag(
                    text = if (aiReady) "已就绪" else "待配置",
                    containerColor = if (aiReady) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (aiReady) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun ToolboxCompactModuleCard(
    eyebrow: String,
    icon: ImageVector,
    title: String,
    subtitle: String,
    metricBadge: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        modifier = modifier
            .heightIn(min = 148.dp)
            .clip(CampusShapeTokens.extraLarge)
            .campusPressable(
                pressedScale = 0.985f,
                haptic = CampusHaptic.LIGHT_CLICK,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AtelierDimens.CardPadding),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CampusShapeTokens.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AtelierTag(
                    text = metricBadge,
                    isTabular = true,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = eyebrow,
                    style = ChronoTypography.eyebrowCode,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StageBreakdownWorkbenchSheet(
    aiPlannerState: AiPlannerState,
    onGenerateBreakdown: (String, PlannerEngineMode, Int, LocalStudyTemplate, DailyEffortIntensity) -> Unit,
    onOpenPreview: () -> Unit,
    onClearPlan: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var customAiConfig by remember { mutableStateOf(CustomAiConfig.load(context)) }
    var showAiConfigSheet by rememberSaveable { mutableStateOf(false) }

    var studyGoalInput by rememberSaveable { mutableStateOf("") }
    var selectedEngineName by rememberSaveable {
        mutableStateOf(PlannerEngineMode.SCHEME_A_CLOUD_AI.name)
    }
    val selectedEngine = remember(selectedEngineName) {
        PlannerEngineMode.entries.firstOrNull { it.name == selectedEngineName }
            ?: PlannerEngineMode.SCHEME_A_CLOUD_AI
    }

    var totalDaysInput by rememberSaveable { mutableIntStateOf(14) }
    var selectedTemplateName by rememberSaveable {
        mutableStateOf(LocalStudyTemplate.AUTO_DETECT.name)
    }
    val selectedTemplate = remember(selectedTemplateName) {
        LocalStudyTemplate.entries.firstOrNull { it.name == selectedTemplateName }
            ?: LocalStudyTemplate.AUTO_DETECT
    }
    var selectedEffortName by rememberSaveable {
        mutableStateOf(DailyEffortIntensity.NORMAL.name)
    }
    val selectedEffort = remember(selectedEffortName) {
        DailyEffortIntensity.entries.firstOrNull { it.name == selectedEffortName }
            ?: DailyEffortIntensity.NORMAL
    }

    var showTutorialDialog by rememberSaveable { mutableStateOf(false) }

    val shortDateFormat = remember { SimpleDateFormat("MM月dd日", Locale.CHINA) }
    val dayMs = 24L * 3600_000L
    val targetDeadlineMillis = remember(totalDaysInput) {
        System.currentTimeMillis() + totalDaysInput.toLong() * dayMs
    }
    val targetAcademicTag = remember(targetDeadlineMillis) {
        val dateStr = shortDateFormat.format(Date(targetDeadlineMillis))
        val weekTag = CampusAcademicHelper.formatShortWeekTag(context, targetDeadlineMillis)
        "$dateStr · $weekTag"
    }

    val orderedStyleTemplates = remember(selectedEngine) {
        if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI) {
            listOf(
                LocalStudyTemplate.AUTO_DETECT to "智能识别",
                LocalStudyTemplate.EXAM_REVIEW to "考试冲刺",
                LocalStudyTemplate.CODING_PROJECT to "课程大作业",
                LocalStudyTemplate.PAPER_REPORT to "科研论文",
                LocalStudyTemplate.GENERAL_STUDY to "通用学习"
            )
        } else {
            LocalStudyTemplate.entries.map { it to it.label }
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
                .testTag("stage_breakdown_workbench_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "阶段任务拆解",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI) {
                            "结合当前日程负荷与投入强度智能拆解"
                        } else {
                            "按截止时间本地倒推排期并一键导入"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI) {
                        IconButton(
                            onClick = { showAiConfigSheet = true },
                            modifier = Modifier.testTag("workbench_ai_config_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "配置 AI 模型接口",
                                tint = if (customAiConfig.isConfigured) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { showTutorialDialog = true },
                            modifier = Modifier.testTag("scheme_c_tutorial_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "排期说明",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "关闭",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Sculptural 2-option pill engine switcher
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
                    PlannerEngineMode.entries.forEach { mode ->
                        val isSelected = selectedEngine == mode
                        Surface(
                            shape = CampusShapeTokens.pill,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(CampusShapeTokens.pill)
                                .clickable { selectedEngineName = mode.name }
                                .testTag("planner_mode_${mode.name}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Unconfigured AI BYOK guidance card
            if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI && !customAiConfig.isConfigured) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    shape = CampusShapeTokens.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_unconfigured_guide_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "尚未配置自带大模型 API Key",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AtelierPrimaryButton(
                                text = "去配置 API",
                                onClick = { showAiConfigSheet = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("guide_open_ai_config_btn")
                            )
                            AtelierOutlinedButton(
                                text = "改用倒推排期",
                                onClick = { selectedEngineName = PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR.name },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Target days card
            Surface(
                color = CampusDepth.editorialCardContainer(),
                shape = CampusShapeTokens.large,
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "时间跨度",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ChronoBadge(
                            text = "截止 $targetAcademicTag",
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { if (totalDaysInput > 2) totalDaysInput -= 1 }) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "减少 1 天", modifier = Modifier.size(16.dp))
                            }
                        }

                        Text(
                            text = "共 $totalDaysInput 天",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        IconButton(onClick = { if (totalDaysInput < 120) totalDaysInput += 1 }) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "增加 1 天", modifier = Modifier.size(16.dp))
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .horizontalFadingEdge()
                                .horizontalScroll(rememberScrollState())
                                .padding(end = 16.dp)
                        ) {
                            listOf(7, 14, 30).forEach { presetDays ->
                                ToolboxSelectPill(
                                    label = "$presetDays 天",
                                    selected = totalDaysInput == presetDays,
                                    onClick = { totalDaysInput = presetDays }
                                )
                            }
                        }
                    }
                }
            }

            // Daily effort intensity selector card
            Surface(
                color = CampusDepth.editorialCardContainer(),
                shape = CampusShapeTokens.large,
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "每日可投入强度",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI && customAiConfig.isConfigured) {
                            Text(
                                text = customAiConfig.preset.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.72f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DailyEffortIntensity.entries.forEach { intensity ->
                            val isSelected = selectedEffort == intensity
                            Surface(
                                shape = CampusShapeTokens.medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                } else {
                                    CampusDepth.hairlineBorder()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .clip(CampusShapeTokens.medium)
                                    .clickable { selectedEffortName = intensity.name }
                                    .testTag("effort_intensity_${intensity.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = intensity.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = intensity.hoursLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Planning style templates strip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderedStyleTemplates.forEach { (template, displayLabel) ->
                        ToolboxSelectPill(
                            label = displayLabel,
                            selected = selectedTemplate == template,
                            onClick = { selectedTemplateName = template.name },
                            modifier = Modifier.testTag("planner_template_${template.name}")
                        )
                    }
                }
                if (selectedEngine == PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR) {
                    Text(
                        text = selectedTemplate.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }

            AtelierTextField(
                value = studyGoalInput,
                onValueChange = { studyGoalInput = it },
                placeholder = when {
                    selectedEngine == PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR &&
                        selectedTemplate == LocalStudyTemplate.CHAPTER_AUTO -> {
                        "输入多个章节，并用「、」「，」或换行分隔（至少 2 项）"
                    }
                    selectedEngine == PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR -> {
                        "输入课程作业、考试复习目标，或用「、」分隔多章节"
                    }
                    else -> {
                        "输入课程作业、复习重点或科研目标"
                    }
                },
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.testTag("ai_goal_input")
            )

            // Primary Generate CTA
            val isThinking = aiPlannerState is AiPlannerState.Thinking
            val ctaEnabled = !isThinking && (
                studyGoalInput.isNotBlank() ||
                    (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI && !customAiConfig.isConfigured)
                )

            if (isThinking) {
                Surface(
                    shape = CampusShapeTokens.pill,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("ai_generate_breakdown_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "AI 正在结合日程负荷排期...",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                AtelierPrimaryButton(
                    text = if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI && !customAiConfig.isConfigured) {
                        "配置 API 后生成阶段计划"
                    } else {
                        "生成阶段计划"
                    },
                    icon = if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI) {
                        Icons.Outlined.AutoAwesome
                    } else {
                        Icons.Filled.Timeline
                    },
                    enabled = ctaEnabled,
                    onClick = {
                        if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI && !customAiConfig.isConfigured) {
                            showAiConfigSheet = true
                        } else {
                            onGenerateBreakdown(
                                studyGoalInput,
                                selectedEngine,
                                totalDaysInput,
                                selectedTemplate,
                                selectedEffort
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("ai_generate_breakdown_btn")
                )
            }

            // State Banner (Error / Success Re-open)
            when (aiPlannerState) {
                is AiPlannerState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = CampusShapeTokens.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planner_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = aiPlannerState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (selectedEngine == PlannerEngineMode.SCHEME_A_CLOUD_AI) {
                                    if (aiPlannerState.needsApiConfig) {
                                        AtelierOutlinedButton(
                                            text = "检查 API 配置",
                                            onClick = { showAiConfigSheet = true },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    AtelierTonalButton(
                                        text = "改用倒推排期",
                                        icon = Icons.Filled.Calculate,
                                        onClick = {
                                            val fallbackTemplate = if (selectedTemplate == LocalStudyTemplate.CHAPTER_AUTO) {
                                                LocalStudyTemplate.AUTO_DETECT
                                            } else {
                                                selectedTemplate
                                            }
                                            selectedEngineName = PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR.name
                                            selectedTemplateName = fallbackTemplate.name
                                            onGenerateBreakdown(
                                                studyGoalInput,
                                                PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR,
                                                totalDaysInput,
                                                fallbackTemplate,
                                                selectedEffort
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    AtelierOutlinedButton(
                                        text = "改用智能识别",
                                        onClick = {
                                            selectedTemplateName = LocalStudyTemplate.AUTO_DETECT.name
                                            onGenerateBreakdown(
                                                studyGoalInput,
                                                PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR,
                                                totalDaysInput,
                                                LocalStudyTemplate.AUTO_DETECT,
                                                selectedEffort
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("planner_error_switch_auto_btn")
                                    )
                                    AtelierTonalButton(
                                        text = "改用考试复习",
                                        onClick = {
                                            selectedTemplateName = LocalStudyTemplate.EXAM_REVIEW.name
                                            onGenerateBreakdown(
                                                studyGoalInput,
                                                PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR,
                                                totalDaysInput,
                                                LocalStudyTemplate.EXAM_REVIEW,
                                                selectedEffort
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("planner_error_switch_exam_btn")
                                    )
                                }
                            }
                        }
                    }
                }
                is AiPlannerState.Success -> {
                    val selectedCount = aiPlannerState.subtasks.count { it.isSelected }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = CampusShapeTokens.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CampusShapeTokens.large)
                            .clickable(onClick = onOpenPreview)
                            .testTag("reopen_plan_preview_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                LiveBreathingDot(color = MaterialTheme.colorScheme.primary, size = 6.dp)
                                Column {
                                    Text(
                                        text = "已生成「${aiPlannerState.projectTitle}」",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "已选 $selectedCount/${aiPlannerState.subtasks.size} 项 · 点击预览并导入",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onClearPlan) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "清除计划",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "打开预览",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                else -> {}
            }
        }
    }

    if (showAiConfigSheet) {
        CustomAiConfigSheet(
            initialConfig = customAiConfig,
            onConfigSaved = { updated -> customAiConfig = updated },
            onShowMessage = onShowMessage,
            onDismiss = { showAiConfigSheet = false }
        )
    }

    if (showTutorialDialog) {
        AtelierDialog(
            onDismissRequest = { showTutorialDialog = false },
            title = "倒推排期与章节拆解说明",
            actions = {
                AtelierPrimaryButton(
                    text = "知道了",
                    onClick = { showTutorialDialog = false }
                )
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "01 · 输入章节或模块名称并用顿号「、」分隔，系统会自动均匀分配阶段周期。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "02 · 生成后支持勾选删减子任务、微调截止日及统一设置分类，一键批量导入到待办与提醒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StageBreakdownPreviewBottomSheet(
    state: AiPlannerState.Success,
    categories: List<CategoryTag>,
    onAdjustSubtaskDays: (Int, Int) -> Unit,
    onToggleSubtaskSelected: (Int) -> Unit,
    onApplyCategoryToAll: (String) -> Unit,
    onRemoveSubtask: (Int) -> Unit,
    onSwitchLocalTemplate: ((LocalStudyTemplate) -> Unit)? = null,
    onImport: (projectTitle: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editableProjectTitle by remember(state.generationToken) {
        mutableStateOf(state.projectTitle)
    }

    val shortDateFormat = remember { SimpleDateFormat("MM月dd日", Locale.CHINA) }
    val dayMs = 24L * 3600_000L
    val selectedCount = state.subtasks.count { it.isSelected }

    val availableCategoryNames = remember(categories, state.subtasks) {
        val defaults = listOf("课程作业", "考试复习", "科研实验", "个人", "工作")
        (categories.map { it.name } + state.subtasks.map { it.category } + defaults)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val uniformCategory = state.subtasks.map { it.category }.distinct().singleOrNull()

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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "阶段清单预览",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = state.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ChronoBadge(
                    text = "已选 $selectedCount/${state.subtasks.size}",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            if (state.engineUsed == PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR &&
                state.appliedTemplate != null &&
                onSwitchLocalTemplate != null
            ) {
                val switchableTemplates = remember(state.appliedTemplate) {
                    buildList {
                        if (state.appliedTemplate == LocalStudyTemplate.CHAPTER_AUTO) {
                            add(LocalStudyTemplate.CHAPTER_AUTO)
                        }
                        add(LocalStudyTemplate.EXAM_REVIEW)
                        add(LocalStudyTemplate.CODING_PROJECT)
                        add(LocalStudyTemplate.PAPER_REPORT)
                        add(LocalStudyTemplate.GENERAL_STUDY)
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("preview_template_switcher")
                ) {
                    Text(
                        text = if (state.wasAutoDetected) {
                            "已智能匹配「${state.appliedTemplate.label}」模板（可切换）"
                        } else {
                            "当前排期模板：${state.appliedTemplate.label}（可切换）"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalFadingEdge()
                            .horizontalScroll(rememberScrollState())
                            .padding(end = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        switchableTemplates.forEach { tpl ->
                            ToolboxSelectPill(
                                label = tpl.label,
                                selected = state.appliedTemplate == tpl,
                                onClick = {
                                    if (state.appliedTemplate != tpl) {
                                        onSwitchLocalTemplate(tpl)
                                    }
                                },
                                modifier = Modifier.testTag("preview_switch_template_${tpl.name}")
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "归属项目名称（用于首页折叠聚合）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AtelierTextField(
                    value = editableProjectTitle,
                    onValueChange = { editableProjectTitle = it.take(60) },
                    placeholder = "输入项目聚合名称",
                    singleLine = true,
                    modifier = Modifier.testTag("preview_project_title_input")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "统一分类标签",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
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
                    availableCategoryNames.forEach { catName ->
                        val isActive = uniformCategory == catName
                        ToolboxSelectPill(
                            label = catName,
                            selected = isActive,
                            onClick = { onApplyCategoryToAll(catName) },
                            modifier = Modifier.testTag("preview_category_chip_$catName")
                        )
                    }
                }
            }

            // Editorial Phase Timeline Subtasks
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.subtasks.forEachIndexed { index, sub ->
                    val subDeadlineMs = System.currentTimeMillis() + sub.daysFromNow.toLong() * dayMs
                    val subDateLabel = shortDateFormat.format(Date(subDeadlineMs))
                    val subWeekLabel = CampusAcademicHelper.formatShortWeekTag(context, subDeadlineMs)
                    val catBg = parseCategoryColor(sub.category)
                    val catInk = parseCategoryInkColor(sub.category)
                    val phaseCode = String.format(Locale.US, "%02d", index + 1)

                    Surface(
                        color = if (sub.isSelected) {
                            CampusDepth.editorialCardContainer()
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        shape = CampusShapeTokens.large,
                        border = CampusDepth.hairlineBorder(emphasis = sub.isSelected),
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (sub.isSelected) 1f else 0.62f)
                            .testTag("preview_subtask_item_$index")
                    ) {
                        Column(
                            modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = sub.isSelected,
                                    onCheckedChange = { onToggleSubtaskSelected(index) },
                                    modifier = Modifier.testTag("preview_subtask_checkbox_$index")
                                )
                                Surface(
                                    shape = CampusShapeTokens.extraSmall,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                ) {
                                    Text(
                                        text = phaseCode,
                                        style = ChronoTypography.telemetryPill,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = sub.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (state.subtasks.size > 1) {
                                    IconButton(
                                        onClick = { onRemoveSubtask(index) },
                                        modifier = Modifier.testTag("preview_subtask_remove_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "删除此阶段",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (sub.content.isNotBlank()) {
                                Text(
                                    text = sub.content,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 48.dp, end = 8.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 48.dp, end = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        color = catBg,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = sub.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = catInk,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "$subDateLabel · $subWeekLabel（${sub.daysFromNow} 天后）",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DayAdjustPillButton(
                                        label = "-1 天",
                                        onClick = { onAdjustSubtaskDays(index, -1) }
                                    )
                                    DayAdjustPillButton(
                                        label = "+1 天",
                                        onClick = { onAdjustSubtaskDays(index, 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AtelierOutlinedButton(
                    text = "暂存关闭",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                AtelierPrimaryButton(
                    text = if (selectedCount > 0) "一键导入（$selectedCount）" else "请至少勾选 1 项",
                    icon = Icons.Filled.AlarmOn,
                    enabled = selectedCount > 0,
                    onClick = { onImport(editableProjectTitle) },
                    modifier = Modifier
                        .weight(1.7f)
                        .testTag("import_ai_subtasks_btn")
                )
            }
        }
    }
}

@Composable
private fun DayAdjustPillButton(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CampusShapeTokens.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CampusDepth.hairlineBorder(),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CampusShapeTokens.pill)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = ChronoTypography.telemetryPill,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
