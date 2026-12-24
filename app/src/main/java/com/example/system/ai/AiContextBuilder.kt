package com.example.system.ai

import android.content.Context
import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.data.model.PresetCategories
import com.example.system.AmbientSoundPreset
import com.example.system.CampusAcademicHelper
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import com.example.system.PomodoroTimerEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Privacy-first, token-budgeted context assembler for the dual-mode AI learning assistant.
 *
 * Hard privacy redlines:
 * - NEVER reads or includes [MemoItem.plainContent], [MemoItem.styleSpansJson],
 *   [MemoItem.imageUrisJson], deleted items, or any user credentials / API keys.
 * - Caps context items at [MAX_QUICK_ACTION_MEMOS] (15) in [AiAssistantMode.QUICK_ACTION]
 *   and [MAX_PLAN_QA_MEMOS] (25) + 7-day focus stats summary in [AiAssistantMode.PLAN_QA].
 */
object AiContextBuilder {

    const val MAX_QUICK_ACTION_MEMOS = 15
    const val MAX_PLAN_QA_MEMOS = 25
    private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    private const val MAX_TITLE_CHARS = 48

    fun build(
        context: Context,
        mode: AiAssistantMode,
        allMemos: List<MemoItem>,
        categories: List<CategoryTag>,
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): AiContextSnapshot {
        val academicWeekLabel = runCatching {
            CampusAcademicHelper.formatAcademicWeekBadge(context, nowMillis)
        }.getOrDefault("")
        return build(
            mode = mode,
            allMemos = allMemos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = nowMillis,
            academicWeekLabel = academicWeekLabel
        )
    }

    /**
     * Pure JVM-friendly overload for deterministic unit testing and non-Android callers.
     */
    fun build(
        mode: AiAssistantMode,
        allMemos: List<MemoItem>,
        categories: List<CategoryTag>,
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        academicWeekLabel: String = ""
    ): AiContextSnapshot {
        val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        val dateOnlyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        val currentDateTime = dateTimeFormat.format(Date(nowMillis))
        val weekdayLabel = formatChineseWeekday(nowMillis)

        val categoryNames = categories
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .ifEmpty { PresetCategories.DEFAULT_LIST.map { it.name } }

        val activeMemos = allMemos
            .filter { !it.isCompleted && it.id.isNotBlank() }

        val prioritizedMemos = activeMemos.sortedWith(
            compareBy<MemoItem>(
                { memo ->
                    val effectiveDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
                    when {
                        effectiveDeadline <= 0L -> 2
                        MemoTimeEngine.resolvePhase(memo, nowMillis) == MemoLifecyclePhase.OVERDUE -> 0
                        else -> 1
                    }
                },
                { memo ->
                    val effectiveDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
                    if (effectiveDeadline > 0L) effectiveDeadline else Long.MAX_VALUE
                },
                { memo -> -memo.priority },
                { memo -> memo.title }
            )
        )

        val limit = when (mode) {
            AiAssistantMode.QUICK_ACTION -> MAX_QUICK_ACTION_MEMOS
            AiAssistantMode.PLAN_QA -> MAX_PLAN_QA_MEMOS
        }

        val memoSummaries = prioritizedMemos.take(limit).map { memo ->
            val sanitizedTitle = memo.title.trim().replace(Regex("\\s+"), " ").take(MAX_TITLE_CHARS)
            val effectiveDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
            val dueDisplay = when {
                effectiveDeadline <= 0L -> "无截止时间"
                memo.isAllDay -> "${dateOnlyFormat.format(Date(effectiveDeadline))} 全天"
                else -> dateTimeFormat.format(Date(effectiveDeadline))
            }

            if (mode == AiAssistantMode.QUICK_ACTION) {
                AiContextMemoSummary(
                    id = memo.id,
                    title = sanitizedTitle,
                    dueTime = dueDisplay,
                    category = null,
                    priority = null,
                    isOverdue = null
                )
            } else {
                val isOverdue = MemoTimeEngine.resolvePhase(memo, nowMillis) == MemoLifecyclePhase.OVERDUE
                AiContextMemoSummary(
                    id = memo.id,
                    title = sanitizedTitle,
                    dueTime = dueDisplay,
                    category = memo.category.trim().ifEmpty { "个人" },
                    priority = AiAssistantProtocol.priorityLongToLabel(memo.priority),
                    isOverdue = isOverdue
                )
            }
        }

        val sevenDaySummary = if (mode == AiAssistantMode.PLAN_QA) {
            computeSevenDayFocusSummary(focusSessions, nowMillis)
        } else {
            null
        }

        val reminderDescriptions = AiAssistantProtocol.SUPPORTED_REMINDER_METHODS.map { (code, label) ->
            "$code（$label）"
        }
        val ambientDescriptions = AmbientSoundPreset.entries.map { preset ->
            "${preset.id}（${preset.label}）"
        }

        return AiContextSnapshot(
            mode = mode,
            currentDateTime = currentDateTime,
            weekdayLabel = weekdayLabel,
            academicWeekLabel = academicWeekLabel.trim(),
            availableCategories = categoryNames,
            repeatRuleOptions = AiAssistantProtocol.SUPPORTED_REPEAT_RULES,
            reminderMethodDescriptions = reminderDescriptions,
            ambientNoiseDescriptions = ambientDescriptions,
            memos = memoSummaries,
            totalActiveMemoCount = activeMemos.size,
            sevenDayFocusSummary = sevenDaySummary
        )
    }

    fun computeSevenDayFocusSummary(
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long
    ): FocusSevenDaySummary {
        val windowStart = (nowMillis - SEVEN_DAYS_MS).coerceAtLeast(0L)
        var totalMinutes = 0
        var completed = 0
        var abandoned = 0

        focusSessions.forEach { session ->
            val sessionTime = if (session.endTimeMillis > 0L) {
                session.endTimeMillis
            } else {
                session.startTimeMillis
            }
            if (sessionTime in windowStart..nowMillis) {
                when (session.status) {
                    PomodoroTimerEngine.STATUS_COMPLETED -> {
                        completed++
                        totalMinutes += session.actualMinutes.coerceAtLeast(0)
                    }
                    PomodoroTimerEngine.STATUS_ABANDONED -> {
                        abandoned++
                        totalMinutes += session.actualMinutes.coerceAtLeast(0)
                    }
                }
            }
        }

        return FocusSevenDaySummary(
            totalFocusMinutes = totalMinutes,
            completedSessions = completed,
            abandonedSessions = abandoned
        )
    }

    private fun formatChineseWeekday(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "星期一"
            Calendar.TUESDAY -> "星期二"
            Calendar.WEDNESDAY -> "星期三"
            Calendar.THURSDAY -> "星期四"
            Calendar.FRIDAY -> "星期五"
            Calendar.SATURDAY -> "星期六"
            Calendar.SUNDAY -> "星期日"
            else -> ""
        }
    }
}
