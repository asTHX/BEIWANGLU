package com.example.system.ai

import androidx.compose.runtime.Immutable
import java.util.UUID

/**
 * Dual-mode AI learning assistant operating modes.
 * - [QUICK_ACTION]: Fast structured extraction, quick edits, task completion, and focus launching.
 * - [PLAN_QA]: Schedule triage, workload diagnosis, multi-stage breakdown, and learning Q&A.
 */
enum class AiAssistantMode(
    val displayName: String,
    val shortHint: String
) {
    QUICK_ACTION(
        displayName = "速记",
        shortHint = "快速记待办、改时间、标完成、开专注"
    ),
    PLAN_QA(
        displayName = "规划",
        shortHint = "负荷分析、阶段拆解、排期建议与问答"
    )
}

enum class AiMessageRole {
    USER,
    ASSISTANT
}

/**
 * In-memory conversation message for the AI assistant session.
 * Intentionally NOT persisted to Room to avoid schema migrations and keep private chats ephemeral.
 */
@Immutable
data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AiMessageRole,
    val text: String,
    val actions: List<AiProposedAction> = emptyList(),
    val isError: Boolean = false,
    val executionSummary: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Immutable
data class AiStageItem(
    val title: String,
    val dueTime: String? = null,
    val priority: String? = null,
    val selected: Boolean = true
)

/**
 * Controlled set of 7 user-confirmable actions that the AI assistant may propose.
 *
 * Security boundary: Destructive or system-level mutations (deleting memos, clearing completed
 * memos, overwriting rich-text bodies, or modifying global app settings) are strictly excluded
 * from this hierarchy and cannot be represented or executed.
 */
@Immutable
sealed class AiProposedAction {
    abstract val actionId: String
    abstract val selected: Boolean
    abstract val isExecuted: Boolean
    abstract val skipReason: String?

    fun withSelected(nextSelected: Boolean): AiProposedAction = when (this) {
        is CreateMemo -> copy(selected = nextSelected)
        is CreateStagePlan -> copy(selected = nextSelected)
        is UpdateMemoTime -> copy(selected = nextSelected)
        is UpdateMemoMeta -> copy(selected = nextSelected)
        is AppendNote -> copy(selected = nextSelected)
        is CompleteMemo -> copy(selected = nextSelected)
        is StartFocus -> copy(selected = nextSelected)
    }

    fun withExecutionOutcome(
        executed: Boolean,
        skipReason: String? = null
    ): AiProposedAction = when (this) {
        is CreateMemo -> copy(isExecuted = executed, skipReason = skipReason)
        is CreateStagePlan -> copy(isExecuted = executed, skipReason = skipReason)
        is UpdateMemoTime -> copy(isExecuted = executed, skipReason = skipReason)
        is UpdateMemoMeta -> copy(isExecuted = executed, skipReason = skipReason)
        is AppendNote -> copy(isExecuted = executed, skipReason = skipReason)
        is CompleteMemo -> copy(isExecuted = executed, skipReason = skipReason)
        is StartFocus -> copy(isExecuted = executed, skipReason = skipReason)
    }

    /** 1. Create a new memo/DDL item (multiple instances allowed in one response). */
    @Immutable
    data class CreateMemo(
        override val actionId: String = UUID.randomUUID().toString(),
        val title: String,
        val startTime: String? = null,
        val dueTime: String? = null,
        val category: String? = null,
        val priority: String? = null,
        val note: String? = null,
        val repeatRule: String? = null,
        val reminderMethod: String? = null,
        val reminderLeadMinutes: Int? = null,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()

    /** 2. Create a linked multi-stage project plan / milestone breakdown. */
    @Immutable
    data class CreateStagePlan(
        override val actionId: String = UUID.randomUUID().toString(),
        val projectTitle: String,
        val category: String? = null,
        val stages: List<AiStageItem>,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()

    /** 3. Update start/due time of an existing memo (multiple instances allowed for batch reschedule). */
    @Immutable
    data class UpdateMemoTime(
        override val actionId: String = UUID.randomUUID().toString(),
        val memoId: String,
        val memoTitle: String,
        val oldDueTimeDisplay: String? = null,
        val newStartTime: String? = null,
        val newDueTime: String,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()

    /**
     * 4. Update non-null metadata fields of an existing memo.
     * Strictly preserves start/due timestamps and rich-text body content.
     */
    @Immutable
    data class UpdateMemoMeta(
        override val actionId: String = UUID.randomUUID().toString(),
        val memoId: String,
        val memoTitle: String,
        val category: String? = null,
        val priority: String? = null,
        val isPinnedToNotification: Boolean? = null,
        val repeatRule: String? = null,
        val reminderMethod: String? = null,
        val reminderLeadMinutes: Int? = null,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()

    /**
     * 5. Append plain text at the end of an existing memo's note body after a newline.
     * Strictly preserves existing rich-text style spans and attached images.
     */
    @Immutable
    data class AppendNote(
        override val actionId: String = UUID.randomUUID().toString(),
        val memoId: String,
        val memoTitle: String,
        val textToAppend: String,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()

    /** 6. Mark an existing memo complete (or advance recurring memo to its next cycle). */
    @Immutable
    data class CompleteMemo(
        override val actionId: String = UUID.randomUUID().toString(),
        val memoId: String,
        val memoTitle: String,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()

    /** 7. Bind an optional memo, configure focus timer & ambient noise, and start a focus session. */
    @Immutable
    data class StartFocus(
        override val actionId: String = UUID.randomUUID().toString(),
        val memoId: String? = null,
        val memoTitle: String? = null,
        val durationMinutes: Int = 25,
        val ambientNoise: String? = null,
        val openFlipClock: Boolean = false,
        override val selected: Boolean = true,
        override val isExecuted: Boolean = false,
        override val skipReason: String? = null
    ) : AiProposedAction()
}

@Immutable
data class FocusSevenDaySummary(
    val totalFocusMinutes: Int,
    val completedSessions: Int,
    val abandonedSessions: Int
)

@Immutable
data class AiContextMemoSummary(
    val id: String,
    val title: String,
    val dueTime: String,
    val category: String? = null,
    val priority: String? = null,
    val isOverdue: Boolean? = null
)

@Immutable
data class AiContextSnapshot(
    val mode: AiAssistantMode,
    val currentDateTime: String,
    val weekdayLabel: String,
    val academicWeekLabel: String,
    val availableCategories: List<String>,
    val repeatRuleOptions: List<String>,
    val reminderMethodDescriptions: List<String>,
    val ambientNoiseDescriptions: List<String>,
    val memos: List<AiContextMemoSummary>,
    val totalActiveMemoCount: Int,
    val sevenDayFocusSummary: FocusSevenDaySummary? = null
) {
    /**
     * Renders a compact, privacy-safe context block for the LLM system prompt.
     * Contains zero memo body text, style spans, image URIs, or credentials.
     */
    fun toPromptText(): String = buildString {
        appendLine("【当前上下文】")
        appendLine("- 当前时间：$currentDateTime（$weekdayLabel${if (academicWeekLabel.isNotBlank()) "，$academicWeekLabel" else ""}）")
        appendLine("- 现有分类：${availableCategories.joinToString("、")}")
        appendLine("- 支持的重复规则：${repeatRuleOptions.joinToString(" / ")}")
        appendLine("- 支持的提醒方式：${reminderMethodDescriptions.joinToString("；")}")
        appendLine("- 内置专注白噪音：${ambientNoiseDescriptions.joinToString("；")}")
        if (sevenDayFocusSummary != null) {
            appendLine(
                "- 近7天专注统计：累计专注 ${sevenDayFocusSummary.totalFocusMinutes} 分钟，" +
                    "完成 ${sevenDayFocusSummary.completedSessions} 次，" +
                    "中途放弃 ${sevenDayFocusSummary.abandonedSessions} 次"
            )
        }
        appendLine("- 未完成待办摘要（展示 ${memos.size} / 共 $totalActiveMemoCount 项，不含正文隐私）：")
        if (memos.isEmpty()) {
            appendLine("  （当前暂无未完成待办）")
        } else {
            memos.forEachIndexed { idx, item ->
                if (mode == AiAssistantMode.QUICK_ACTION) {
                    appendLine("  ${idx + 1}. [id=${item.id}] ${item.title} | 截止：${item.dueTime}")
                } else {
                    val overdueTag = if (item.isOverdue == true) "已逾期" else "待进行"
                    appendLine(
                        "  ${idx + 1}. [id=${item.id}] ${item.title} | 截止：${item.dueTime}" +
                            " | 分类：${item.category.orEmpty()} | 优先级：${item.priority.orEmpty()} | 状态：$overdueTag"
                    )
                }
            }
        }
    }.trim()
}

@Immutable
data class AiAssistantResponse(
    val reply: String,
    val actions: List<AiProposedAction>,
    val rawText: String = "",
    val usedPlainTextFallback: Boolean = false
)

@Immutable
data class StartFocusLaunchRequest(
    val memoId: String? = null,
    val memoTitle: String? = null,
    val durationMinutes: Int = 25,
    val ambientPresetId: String? = null,
    val openFlipClock: Boolean = false
)

@Immutable
data class AiExecutionResult(
    val updatedActions: List<AiProposedAction>,
    val executedCount: Int,
    val skippedCount: Int,
    val executionSummary: String,
    val startFocusRequest: StartFocusLaunchRequest? = null
)

/**
 * Canonical protocol mappings shared across context builder, parser, and executor.
 */
object AiAssistantProtocol {
    val SUPPORTED_REPEAT_RULES: List<String> = listOf(
        "一次性日程",
        "每天",
        "工作日",
        "每周",
        "每两周",
        "每月",
        "每年"
    )

    val SUPPORTED_REMINDER_METHODS: List<Pair<String, String>> = listOf(
        "NOTIFICATION" to "单次通知",
        "NOTIFICATION_CONTINUOUS" to "持续阶段通知",
        "ALARM" to "同步系统闹钟强唤醒"
    )

    fun priorityLongToLabel(priority: Long): String = when {
        priority >= 3L -> "urgent"
        priority == 2L -> "high"
        else -> "normal"
    }

    fun normalizePriority(raw: String?): String? {
        val cleaned = raw?.trim()?.lowercase().orEmpty()
        if (cleaned.isEmpty()) return null
        return when (cleaned) {
            "urgent", "p0", "p1", "3", "紧急", "最高", "特急", "高危" -> "urgent"
            "high", "important", "p2", "2", "重要", "高", "较高" -> "high"
            "normal", "medium", "low", "p3", "1", "0", "普通", "一般", "默认", "常规" -> "normal"
            else -> null
        }
    }

    fun priorityLabelToLong(label: String?): Long = when (normalizePriority(label)) {
        "urgent" -> 3L
        "high" -> 2L
        else -> 1L
    }

    fun normalizeRepeatRule(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return when (cleaned.uppercase()) {
            "NONE", "ONCE", "ONE_TIME", "一次性日程", "不重复", "仅一次", "无" -> "一次性日程"
            "DAILY", "EVERY_DAY", "每天", "每日" -> "每天"
            "WORKDAY", "WEEKDAYS", "WEEKDAY", "工作日", "周一到周五", "周一至周五" -> "工作日"
            "WEEKLY", "EVERY_WEEK", "每周", "每星期" -> "每周"
            "BIWEEKLY", "FORTNIGHTLY", "每两周", "隔周" -> "每两周"
            "MONTHLY", "EVERY_MONTH", "每月" -> "每月"
            "YEARLY", "ANNUALLY", "每年" -> "每年"
            else -> SUPPORTED_REPEAT_RULES.firstOrNull { it == cleaned }
        }
    }

    fun normalizeReminderMethod(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val upper = cleaned.uppercase()
        return when {
            upper == "ALARM" || cleaned.contains("闹钟") || cleaned.contains("强唤醒") -> "ALARM"
            upper == "NOTIFICATION_CONTINUOUS" ||
                upper == "CONTINUOUS" ||
                cleaned.contains("持续") -> "NOTIFICATION_CONTINUOUS"
            upper == "NOTIFICATION" ||
                upper == "SINGLE" ||
                cleaned.contains("单次") ||
                cleaned.contains("通知") -> "NOTIFICATION"
            else -> null
        }
    }
}
