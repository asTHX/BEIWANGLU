package com.example.system

import com.example.data.model.MemoItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MemoLifecyclePhase {
    NO_DEADLINE,
    ALL_DAY_UPCOMING,
    ALL_DAY_TODAY,
    UPCOMING,
    IN_PROGRESS,
    OVERDUE
}

data class CardTimePresentation(
    val phase: MemoLifecyclePhase,
    val scheduleText: String,
    val statusBadgeText: String,
    val isOverdue: Boolean,
    val isUrgent24h: Boolean,
    val isUpcoming: Boolean,
    val isInProgress: Boolean
)

data class BannerCountdownState(
    val phase: MemoLifecyclePhase,
    val statusLabel: String,
    val targetMillis: Long,
    val scheduleSubtitle: String,
    val isUrgent: Boolean,
    val isOverdue: Boolean
)

/**
 * Centralized time-semantics and lifecycle engine for Campus DDL & Memo items.
 * Unifies All-Day boundary normalization (00:00:00.000 ~ 23:59:59.999),
 * 3-stage lifecycle transitions (UPCOMING -> IN_PROGRESS -> OVERDUE),
 * reminder anchor computation, and anti-truncation notification formatting.
 */
object MemoTimeEngine {

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L
    private const val ALL_DAY_MORNING_ANCHOR_HOUR = 9

    fun normalizeToStartOfDay(millis: Long): Long {
        if (millis <= 0L) return 0L
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun normalizeToEndOfDay(millis: Long): Long {
        if (millis <= 0L) return 0L
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun isSameDay(millis1: Long, millis2: Long): Boolean {
        if (millis1 <= 0L || millis2 <= 0L) return false
        val c1 = Calendar.getInstance().apply { timeInMillis = millis1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = millis2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun effectiveStartMillis(memo: MemoItem): Long {
        return if (memo.isAllDay) {
            val raw = if (memo.startTimeMillis > 0L) memo.startTimeMillis else memo.deadlineMillis
            normalizeToStartOfDay(raw)
        } else {
            memo.startTimeMillis
        }
    }

    fun effectiveDeadlineMillis(memo: MemoItem): Long {
        return if (memo.isAllDay) {
            val raw = if (memo.deadlineMillis > 0L) memo.deadlineMillis else memo.startTimeMillis
            val startNorm = effectiveStartMillis(memo)
            val endNorm = normalizeToEndOfDay(raw)
            if (startNorm > 0L && endNorm < startNorm) {
                normalizeToEndOfDay(startNorm)
            } else {
                endNorm
            }
        } else {
            memo.deadlineMillis
        }
    }

    fun isWorkday(millis: Long): Boolean {
        if (millis <= 0L) return false
        val dow = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_WEEK)
        return dow in Calendar.MONDAY..Calendar.FRIDAY
    }

    /**
     * Normalizes start/deadline timestamps when [MemoItem.isAllDay] is true,
     * and ensures uncompleted "工作日" (Monday-Friday) memos never land on Saturday or Sunday.
     */
    fun normalizeMemoBounds(memo: MemoItem): MemoItem {
        var result = if (memo.isAllDay) {
            val normStart = effectiveStartMillis(memo)
            val normEnd = effectiveDeadlineMillis(memo)
            if (normStart != memo.startTimeMillis || normEnd != memo.deadlineMillis) {
                memo.copy(
                    startTimeMillis = normStart,
                    deadlineMillis = normEnd
                )
            } else {
                memo
            }
        } else {
            memo
        }

        if (!result.isCompleted && result.repeatRule.trim() == "工作日" && result.deadlineMillis > 0L) {
            val anchorMs = if (result.startTimeMillis in 1..result.deadlineMillis) {
                result.startTimeMillis
            } else {
                result.deadlineMillis
            }
            if (!isWorkday(anchorMs)) {
                val cal = Calendar.getInstance().apply { timeInMillis = anchorMs }
                var shiftDays = 0
                while (
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                ) {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    shiftDays++
                }
                if (shiftDays > 0) {
                    val shiftMs = shiftDays * DAY_MS
                    val shiftedStart = if (result.startTimeMillis > 0L) result.startTimeMillis + shiftMs else 0L
                    val shiftedEnd = result.deadlineMillis + shiftMs
                    val shiftedReminder = if (result.reminderOffsetMinutes >= 0) {
                        computePrimaryReminderMillis(
                            isAllDay = result.isAllDay,
                            startTimeMillis = shiftedStart,
                            deadlineMillis = shiftedEnd,
                            reminderOffsetMinutes = result.reminderOffsetMinutes
                        )
                    } else {
                        0L
                    }
                    result = result.copy(
                        startTimeMillis = shiftedStart,
                        deadlineMillis = shiftedEnd,
                        reminderMillis = shiftedReminder
                    )
                }
            }
        }

        return result
    }

    fun isRecurring(memo: MemoItem): Boolean {
        val rule = memo.repeatRule.trim()
        return rule.isNotEmpty() && rule != "一次性日程" && effectiveDeadlineMillis(memo) > 0L
    }

    private fun addOneRepeatCycle(cal: Calendar, repeatRule: String) {
        when (repeatRule.trim()) {
            "每天" -> cal.add(Calendar.DAY_OF_YEAR, 1)
            "工作日" -> {
                do {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                } while (
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                )
            }
            "每周" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            "每两周" -> cal.add(Calendar.WEEK_OF_YEAR, 2)
            "每月" -> cal.add(Calendar.MONTH, 1)
            "每年" -> cal.add(Calendar.YEAR, 1)
            else -> cal.add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    /**
     * Advances a recurring memo to its next upcoming cycle whose deadline is strictly after [nowMillis],
     * preserving its original time-of-day, duration span, and all-day normalization, and recomputing
     * its primary reminder timestamp via [computePrimaryReminderMillis].
     */
    fun advanceMemoToNextCycle(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): MemoItem {
        val norm = normalizeMemoBounds(memo)
        val origStart = effectiveStartMillis(norm)
        val origEnd = effectiveDeadlineMillis(norm)
        if (origEnd <= 0L) return norm

        val nextStartMs: Long
        val nextEndMs: Long

        if (norm.isAllDay) {
            val baseStartDay = normalizeToStartOfDay(if (origStart > 0L) origStart else origEnd)
            val baseEndDay = normalizeToStartOfDay(origEnd)
            val spanDays = ((baseEndDay - baseStartDay) / DAY_MS).toInt().coerceAtLeast(0)
            val startCal = Calendar.getInstance().apply { timeInMillis = baseStartDay }
            var candidateStart: Long
            var candidateEnd: Long
            do {
                addOneRepeatCycle(startCal, norm.repeatRule)
                candidateStart = normalizeToStartOfDay(startCal.timeInMillis)
                val endCal = Calendar.getInstance().apply {
                    timeInMillis = candidateStart
                    if (spanDays > 0) add(Calendar.DAY_OF_YEAR, spanDays)
                }
                candidateEnd = normalizeToEndOfDay(endCal.timeInMillis)
            } while (candidateEnd <= nowMillis)
            nextStartMs = candidateStart
            nextEndMs = candidateEnd
        } else if (origStart in 1 until origEnd) {
            val durationMs = (origEnd - origStart).coerceAtLeast(MINUTE_MS)
            val startCal = Calendar.getInstance().apply { timeInMillis = origStart }
            val endCal = Calendar.getInstance().apply { timeInMillis = origEnd }
            do {
                addOneRepeatCycle(startCal, norm.repeatRule)
                addOneRepeatCycle(endCal, norm.repeatRule)
            } while (endCal.timeInMillis <= nowMillis)
            nextStartMs = startCal.timeInMillis
            nextEndMs = endCal.timeInMillis.coerceAtLeast(nextStartMs + durationMs)
        } else {
            val endCal = Calendar.getInstance().apply { timeInMillis = origEnd }
            do {
                addOneRepeatCycle(endCal, norm.repeatRule)
            } while (endCal.timeInMillis <= nowMillis)
            nextStartMs = 0L
            nextEndMs = endCal.timeInMillis
        }

        val nextReminderMs = if (norm.reminderOffsetMinutes >= 0) {
            computePrimaryReminderMillis(
                isAllDay = norm.isAllDay,
                startTimeMillis = nextStartMs,
                deadlineMillis = nextEndMs,
                reminderOffsetMinutes = norm.reminderOffsetMinutes
            )
        } else {
            0L
        }

        return norm.copy(
            startTimeMillis = nextStartMs,
            deadlineMillis = nextEndMs,
            reminderMillis = nextReminderMs,
            isCompleted = false
        )
    }

    private const val PREFS_THEME = "campus_ddl_theme_prefs"
    const val KEY_REQUIRE_MANUAL_CHECK_DAILY = "pref_require_manual_check_for_daily"

    @Volatile
    var requireManualCheckForDaily: Boolean = false

    fun syncRequireManualCheckPreference(context: android.content.Context): Boolean {
        val enabled = context.getSharedPreferences(PREFS_THEME, android.content.Context.MODE_PRIVATE)
            .getBoolean(KEY_REQUIRE_MANUAL_CHECK_DAILY, false)
        requireManualCheckForDaily = enabled
        return enabled
    }

    fun setRequireManualCheckForDaily(context: android.content.Context, enabled: Boolean) {
        requireManualCheckForDaily = enabled
        context.getSharedPreferences(PREFS_THEME, android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_REQUIRE_MANUAL_CHECK_DAILY, enabled)
            .apply()
    }

    /**
     * Checks if an uncompleted recurring memo has passed its current cycle's deadline.
     * When [requireManualCheckForDaily] is false, returns the rolled [MemoItem] for the next
     * upcoming cycle; when [requireManualCheckForDaily] is true, returns null so the memo
     * stays in its current cycle and displays as OVERDUE until manually checked off.
     */
    fun rollRecurringMemoIfNeeded(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): MemoItem? {
        if (requireManualCheckForDaily) return null
        if (memo.isCompleted || !isRecurring(memo)) return null
        val endMs = effectiveDeadlineMillis(memo)
        if (endMs in 1 until nowMillis) {
            return advanceMemoToNextCycle(memo, nowMillis)
        }
        return null
    }

    /**
     * Returns the effective active view of a memo at [nowMillis]: if a recurring memo has passed
     * its current cycle's deadline, evaluates it against its next cycle so it is never falsely
     * classified as OVERDUE in UI cards, banners, or notifications.
     */
    fun effectiveActiveMemo(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): MemoItem {
        val norm = normalizeMemoBounds(memo)
        return rollRecurringMemoIfNeeded(norm, nowMillis) ?: norm
    }

    /**
     * Shifts a memo's schedule to a new [targetDeadlineMillis] while preserving its original
     * duration span, All-Day boundaries, and properly anchored [MemoItem.reminderMillis].
     */
    fun shiftMemoSchedule(
        memo: MemoItem,
        targetDeadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): MemoItem {
        val norm = normalizeMemoBounds(memo)
        val origStart = effectiveStartMillis(norm)
        val origEnd = effectiveDeadlineMillis(norm)

        val newStartMs: Long
        val newEndMs: Long

        if (norm.isAllDay) {
            val baseStartDay = normalizeToStartOfDay(if (origStart > 0L) origStart else origEnd)
            val baseEndDay = normalizeToStartOfDay(origEnd)
            val spanDays = if (origStart in 1..origEnd) {
                ((baseEndDay - baseStartDay) / DAY_MS).toInt().coerceAtLeast(0)
            } else {
                0
            }
            newEndMs = normalizeToEndOfDay(targetDeadlineMillis)
            val startCal = Calendar.getInstance().apply {
                timeInMillis = normalizeToStartOfDay(newEndMs)
                if (spanDays > 0) add(Calendar.DAY_OF_YEAR, -spanDays)
            }
            newStartMs = normalizeToStartOfDay(startCal.timeInMillis)
        } else {
            newEndMs = targetDeadlineMillis
            newStartMs = if (origStart in 1 until origEnd) {
                val durationMs = (origEnd - origStart).coerceAtLeast(MINUTE_MS)
                newEndMs - durationMs
            } else {
                0L
            }
        }

        val rawReminder = if (norm.reminderOffsetMinutes >= 0) {
            computePrimaryReminderMillis(
                isAllDay = norm.isAllDay,
                startTimeMillis = newStartMs,
                deadlineMillis = newEndMs,
                reminderOffsetMinutes = norm.reminderOffsetMinutes
            )
        } else {
            0L
        }
        val newReminderMs = if (rawReminder in 1..nowMillis && newEndMs > nowMillis + MINUTE_MS) {
            (nowMillis + MINUTE_MS).coerceAtMost(newEndMs)
        } else {
            rawReminder
        }

        return norm.copy(
            startTimeMillis = newStartMs,
            deadlineMillis = newEndMs,
            reminderMillis = newReminderMs
        )
    }

    fun resolvePhase(memo: MemoItem, nowMillis: Long = System.currentTimeMillis()): MemoLifecyclePhase {
        val activeMemo = effectiveActiveMemo(memo, nowMillis)
        val endMs = effectiveDeadlineMillis(activeMemo)
        if (endMs <= 0L) return MemoLifecyclePhase.NO_DEADLINE
        val startMs = effectiveStartMillis(activeMemo)

        if (nowMillis > endMs) {
            return MemoLifecyclePhase.OVERDUE
        }

        if (activeMemo.isAllDay) {
            return if (startMs > 0L && nowMillis < startMs) {
                MemoLifecyclePhase.ALL_DAY_UPCOMING
            } else {
                MemoLifecyclePhase.ALL_DAY_TODAY
            }
        }

        return if (startMs in 1 until endMs && nowMillis < startMs) {
            MemoLifecyclePhase.UPCOMING
        } else {
            MemoLifecyclePhase.IN_PROGRESS
        }
    }

    /**
     * Projects [memo] onto [targetDayMillis] if the memo occurs on that day (either directly
     * in its current cycle or via future recurrence projection for "每天", "每周", "每两周", "每月", "每年").
     * Returns the projected [MemoItem] for that date, or null if the memo does not occur on [targetDayMillis].
     */
    fun projectMemoToDay(memo: MemoItem, targetDayMillis: Long): MemoItem? {
        val norm = normalizeMemoBounds(memo)
        val endMs = effectiveDeadlineMillis(norm)
        if (endMs <= 0L || targetDayMillis <= 0L) return null
        val startMs = effectiveStartMillis(norm)
        val dayStart = normalizeToStartOfDay(targetDayMillis)
        val dayEnd = normalizeToEndOfDay(targetDayMillis)

        // Workday ("工作日") memos only appear Monday through Friday
        if (norm.repeatRule.trim() == "工作日" && !isWorkday(dayStart)) {
            return null
        }

        val directMatch = if (startMs in 1..endMs) {
            startMs <= dayEnd && endMs >= dayStart
        } else {
            isSameDay(endMs, targetDayMillis)
        }
        if (directMatch) return norm

        if (norm.isCompleted || !isRecurring(norm)) return null

        val anchorMs = if (startMs in 1..endMs) startMs else endMs
        val anchorDayStart = normalizeToStartOfDay(anchorMs)
        if (dayStart <= anchorDayStart) return null

        val diffDays = Math.round((dayStart - anchorDayStart).toDouble() / DAY_MS.toDouble()).toLong()
        if (diffDays < 1L) return null

        val anchorCal = Calendar.getInstance().apply { timeInMillis = anchorMs }
        val targetCal = Calendar.getInstance().apply { timeInMillis = dayStart }

        val matchesRecurrence = when (norm.repeatRule.trim()) {
            "每天" -> true
            "工作日" -> isWorkday(dayStart)
            "每周" -> targetCal.get(Calendar.DAY_OF_WEEK) == anchorCal.get(Calendar.DAY_OF_WEEK)
            "每两周" -> diffDays % 14L == 0L
            "每月" -> {
                val anchorDom = anchorCal.get(Calendar.DAY_OF_MONTH)
                val maxDom = targetCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                targetCal.get(Calendar.DAY_OF_MONTH) == anchorDom.coerceAtMost(maxDom)
            }
            "每年" -> {
                val anchorMonth = anchorCal.get(Calendar.MONTH)
                val anchorDom = anchorCal.get(Calendar.DAY_OF_MONTH)
                val maxDom = targetCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                targetCal.get(Calendar.MONTH) == anchorMonth &&
                    targetCal.get(Calendar.DAY_OF_MONTH) == anchorDom.coerceAtMost(maxDom)
            }
            else -> false
        }

        if (!matchesRecurrence) return null

        return if (norm.isAllDay) {
            norm.copy(
                startTimeMillis = dayStart,
                deadlineMillis = dayEnd
            )
        } else if (startMs in 1 until endMs) {
            val origStartCal = Calendar.getInstance().apply { timeInMillis = startMs }
            val projStartCal = Calendar.getInstance().apply {
                timeInMillis = dayStart
                set(Calendar.HOUR_OF_DAY, origStartCal.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, origStartCal.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val projStart = projStartCal.timeInMillis
            val projEnd = projStart + (endMs - startMs)
            norm.copy(
                startTimeMillis = projStart,
                deadlineMillis = projEnd
            )
        } else {
            val origEndCal = Calendar.getInstance().apply { timeInMillis = endMs }
            val projEndCal = Calendar.getInstance().apply {
                timeInMillis = dayStart
                set(Calendar.HOUR_OF_DAY, origEndCal.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, origEndCal.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            norm.copy(
                startTimeMillis = 0L,
                deadlineMillis = projEndCal.timeInMillis
            )
        }
    }

    /**
     * Checks whether a memo is relevant to [targetDayMillis] (due on that day,
     * starting on that day, spanning across that day, or projected via recurrence).
     */
    fun isMemoOnDay(memo: MemoItem, targetDayMillis: Long): Boolean {
        return projectMemoToDay(memo, targetDayMillis) != null
    }

    /**
     * Computes the primary anchor timestamp from which advance reminder offsets are subtracted:
     * - All-Day tasks: 09:00 AM on the start/target day.
     * - Timed tasks with a valid start time (< deadline): anchored to [startTimeMillis].
     * - Deadline-only tasks: anchored to [deadlineMillis].
     */
    fun computeReminderAnchorMillis(
        isAllDay: Boolean,
        startTimeMillis: Long,
        deadlineMillis: Long
    ): Long {
        if (isAllDay) {
            val baseDay = normalizeToStartOfDay(
                if (startTimeMillis > 0L) startTimeMillis else deadlineMillis
            )
            return if (baseDay > 0L) baseDay + ALL_DAY_MORNING_ANCHOR_HOUR * HOUR_MS else 0L
        }
        return if (startTimeMillis in 1 until deadlineMillis) {
            startTimeMillis
        } else {
            deadlineMillis
        }
    }

    fun computePrimaryReminderMillis(
        isAllDay: Boolean,
        startTimeMillis: Long,
        deadlineMillis: Long,
        reminderOffsetMinutes: Int
    ): Long {
        if (reminderOffsetMinutes < 0) return 0L
        val anchor = computeReminderAnchorMillis(isAllDay, startTimeMillis, deadlineMillis)
        if (anchor <= 0L) return 0L
        return anchor - reminderOffsetMinutes * MINUTE_MS
    }

    /**
     * Formats a compact time string relative to [referenceDayMs]:
     * - Same calendar day -> "HH:mm"
     * - Next calendar day -> "明 HH:mm"
     * - Previous calendar day -> "昨 HH:mm"
     * - Other days -> "MM/dd HH:mm"
     */
    fun formatCompactDayTime(targetMs: Long, referenceDayMs: Long): String {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        if (referenceDayMs <= 0L || isSameDay(targetMs, referenceDayMs)) {
            return timeFmt.format(Date(targetMs))
        }
        val targetDay = normalizeToStartOfDay(targetMs)
        val refDay = normalizeToStartOfDay(referenceDayMs)
        val diffDays = Math.round((targetDay - refDay).toDouble() / DAY_MS.toDouble()).toInt()
        return when (diffDays) {
            1 -> "明 ${timeFmt.format(Date(targetMs))}"
            -1 -> "昨 ${timeFmt.format(Date(targetMs))}"
            else -> SimpleDateFormat("MM/dd HH:mm", Locale.CHINA).format(Date(targetMs))
        }
    }

    /**
     * Formats the compact pill on the right side of the "今日待办" (Today's To-Do) card.
     * Never shows an arbitrary hour like "21:00" for an All-Day task, distinguishes
     * "HH:mm 开始" vs "HH:mm 截止" for timed tasks, and includes a date prefix whenever
     * a cross-day task starts or ends on another calendar day.
     */
    fun formatTodayCardPill(memo: MemoItem, nowMillis: Long): String {
        val activeMemo = if (!memo.isCompleted && isRecurring(memo)) {
            projectMemoToDay(memo, nowMillis) ?: effectiveActiveMemo(memo, nowMillis)
        } else {
            effectiveActiveMemo(memo, nowMillis)
        }
        if (activeMemo.isAllDay) return "全天"
        val startMs = effectiveStartMillis(activeMemo)
        val endMs = effectiveDeadlineMillis(activeMemo)
        if (endMs <= 0L) return "待办"
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        val endLabel = formatCompactDayTime(endMs, nowMillis)
        val phase = resolvePhase(activeMemo, nowMillis)
        return when {
            activeMemo.isCompleted -> if (startMs in 1 until endMs && isSameDay(startMs, endMs) && isSameDay(endMs, nowMillis)) {
                "${timeFmt.format(Date(startMs))}-${timeFmt.format(Date(endMs))}"
            } else {
                endLabel
            }
            phase == MemoLifecyclePhase.UPCOMING -> "${formatCompactDayTime(startMs, nowMillis)} 开始"
            phase == MemoLifecyclePhase.OVERDUE -> "已逾 · $endLabel"
            startMs in 1 until endMs && nowMillis >= startMs -> {
                "进行中 · $endLabel 截止"
            }
            else -> "$endLabel 截止"
        }
    }

    /**
     * Formats the time schedule label in Week / Day calendar views.
     * When [displayDayMillis] is provided and a cross-day task ends on another day,
     * explicitly prefixes the deadline date (e.g. "明 23:59 截止" / "MM/dd HH:mm 截止").
     */
    fun formatCalendarSlotTime(memo: MemoItem, displayDayMillis: Long = 0L): String {
        if (memo.isAllDay) return "全天"
        val startMs = effectiveStartMillis(memo)
        val endMs = effectiveDeadlineMillis(memo)
        if (endMs <= 0L) return "待办"
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        if (startMs in 1 until endMs && isSameDay(startMs, endMs)) {
            return if (displayDayMillis <= 0L || isSameDay(endMs, displayDayMillis)) {
                "${timeFmt.format(Date(startMs))}-${timeFmt.format(Date(endMs))}"
            } else {
                "${formatCompactDayTime(endMs, displayDayMillis)} 截止"
            }
        }
        if (displayDayMillis > 0L && !isSameDay(endMs, displayDayMillis)) {
            return "${formatCompactDayTime(endMs, displayDayMillis)} 截止"
        }
        return timeFmt.format(Date(endMs))
    }

    /**
     * Formats the main MemoCard's schedule prefix and lifecycle status badge.
     */
    fun formatCardTimePresentation(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): CardTimePresentation {
        val activeMemo = effectiveActiveMemo(memo, nowMillis)
        val endMs = effectiveDeadlineMillis(activeMemo)
        val startMs = effectiveStartMillis(activeMemo)
        val phase = resolvePhase(activeMemo, nowMillis)

        if (endMs <= 0L) {
            return CardTimePresentation(
                phase = MemoLifecyclePhase.NO_DEADLINE,
                scheduleText = "",
                statusBadgeText = if (activeMemo.isCompleted) "已完成" else "常驻待办",
                isOverdue = false,
                isUrgent24h = false,
                isUpcoming = false,
                isInProgress = false
            )
        }

        val isOverdue = !activeMemo.isCompleted && phase == MemoLifecyclePhase.OVERDUE
        val isUpcoming = !activeMemo.isCompleted && (
            phase == MemoLifecyclePhase.UPCOMING || phase == MemoLifecyclePhase.ALL_DAY_UPCOMING
            )
        val isInProgress = !activeMemo.isCompleted && (
            phase == MemoLifecyclePhase.IN_PROGRESS || phase == MemoLifecyclePhase.ALL_DAY_TODAY
            )
        val isUrgent24h = !activeMemo.isCompleted && !isOverdue && (endMs - nowMillis) in 1..(24 * HOUR_MS)

        if (activeMemo.isAllDay) {
            val dayPrefix = formatSmartDayLabel(startMs.takeIf { it > 0L } ?: endMs, nowMillis)
            val scheduleStr = if (startMs > 0L && !isSameDay(startMs, endMs)) {
                val mdFmt = SimpleDateFormat("MM 月 dd 日", Locale.CHINA)
                "${mdFmt.format(Date(startMs))}-${mdFmt.format(Date(endMs))} 全天"
            } else {
                "$dayPrefix 全天"
            }

            val badgeStr = when {
                activeMemo.isCompleted -> "已完成"
                phase == MemoLifecyclePhase.OVERDUE -> {
                    formatOverdueDuration((nowMillis - endMs).coerceAtLeast(DAY_MS))
                }
                phase == MemoLifecyclePhase.ALL_DAY_TODAY -> "今日全天"
                else -> {
                    val startDayNorm = normalizeToStartOfDay(startMs.takeIf { it > 0L } ?: endMs)
                    val todayNorm = normalizeToStartOfDay(nowMillis)
                    val diffDays = ((startDayNorm - todayNorm) / DAY_MS).coerceAtLeast(1L)
                    if (diffDays == 1L) "明天全天" else "$diffDays 天后"
                }
            }

            return CardTimePresentation(
                phase = phase,
                scheduleText = scheduleStr,
                statusBadgeText = badgeStr,
                isOverdue = isOverdue,
                isUrgent24h = isUrgent24h,
                isUpcoming = isUpcoming,
                isInProgress = isInProgress
            )
        }

        // Timed memo (!activeMemo.isAllDay)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        val hasDistinctRange = startMs in 1 until endMs
        val scheduleStr = if (hasDistinctRange && isSameDay(startMs, endMs)) {
            val dayLabel = formatSmartDayLabel(startMs, nowMillis)
            "$dayLabel ${timeFmt.format(Date(startMs))}-${timeFmt.format(Date(endMs))}"
        } else if (hasDistinctRange) {
            val mdTimeFmt = SimpleDateFormat("MM 月 dd 日 HH:mm", Locale.CHINA)
            "${mdTimeFmt.format(Date(startMs))} 至 ${mdTimeFmt.format(Date(endMs))}"
        } else {
            val dayLabel = formatSmartDayLabel(endMs, nowMillis)
            "$dayLabel ${timeFmt.format(Date(endMs))} 截止"
        }

        val badgeStr = when {
            activeMemo.isCompleted -> "已完成"
            phase == MemoLifecyclePhase.OVERDUE -> formatOverdueDuration(nowMillis - endMs)
            phase == MemoLifecyclePhase.UPCOMING -> "距开始 ${formatDurationCompact(startMs - nowMillis)}"
            hasDistinctRange -> "进行中 · 剩 ${formatDurationCompact(endMs - nowMillis)}"
            else -> "剩 ${formatDurationCompact(endMs - nowMillis)}"
        }

        return CardTimePresentation(
            phase = phase,
            scheduleText = scheduleStr,
            statusBadgeText = badgeStr,
            isOverdue = isOverdue,
            isUrgent24h = isUrgent24h,
            isUpcoming = isUpcoming,
            isInProgress = isInProgress
        )
    }

    /**
     * Computes the Top Countdown Banner state so that:
     * - Upcoming tasks count down to their START time ("距离开始").
     * - Today's All-Day tasks show "今日全天" and count down to 24:00 end-of-day.
     * - In-progress tasks count down to their DEADLINE ("距离截止").
     * - Overdue tasks count up from their DEADLINE ("已超时").
     */
    fun computeBannerCountdownState(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): BannerCountdownState {
        val activeMemo = effectiveActiveMemo(memo, nowMillis)
        val phase = resolvePhase(activeMemo, nowMillis)
        val startMs = effectiveStartMillis(activeMemo)
        val endMs = effectiveDeadlineMillis(activeMemo)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)

        return when (phase) {
            MemoLifecyclePhase.UPCOMING -> {
                val dayLabel = formatSmartDayLabel(startMs, nowMillis)
                val subtitle = if (isSameDay(startMs, endMs)) {
                    "$dayLabel ${timeFmt.format(Date(startMs))} 开始 · ${timeFmt.format(Date(endMs))} 截止"
                } else {
                    "${MemoAlarmScheduler.formatDateTime(startMs)} 开始"
                }
                BannerCountdownState(
                    phase = phase,
                    statusLabel = "距离开始",
                    targetMillis = startMs,
                    scheduleSubtitle = subtitle,
                    isUrgent = (startMs - nowMillis) in 1..(6 * HOUR_MS),
                    isOverdue = false
                )
            }
            MemoLifecyclePhase.ALL_DAY_UPCOMING -> {
                val dayLabel = formatSmartDayLabel(startMs, nowMillis)
                BannerCountdownState(
                    phase = phase,
                    statusLabel = "距离开始",
                    targetMillis = startMs,
                    scheduleSubtitle = "$dayLabel 全天事项",
                    isUrgent = false,
                    isOverdue = false
                )
            }
            MemoLifecyclePhase.ALL_DAY_TODAY -> {
                BannerCountdownState(
                    phase = phase,
                    statusLabel = "今日全天",
                    targetMillis = endMs,
                    scheduleSubtitle = "今日全天待办（今日 24:00 前完成）",
                    isUrgent = (endMs - nowMillis) < 6 * HOUR_MS,
                    isOverdue = false
                )
            }
            MemoLifecyclePhase.OVERDUE -> {
                val subtitle = if (activeMemo.isAllDay) {
                    "${formatSmartDayLabel(endMs, nowMillis)} 全天 · 已逾期"
                } else {
                    "${MemoAlarmScheduler.formatDateTime(endMs)} 截止"
                }
                BannerCountdownState(
                    phase = phase,
                    statusLabel = "已超时",
                    targetMillis = endMs,
                    scheduleSubtitle = subtitle,
                    isUrgent = true,
                    isOverdue = true
                )
            }
            else -> {
                val subtitle = if (startMs in 1 until endMs && isSameDay(startMs, endMs)) {
                    "进行中 · 今日 ${timeFmt.format(Date(endMs))} 截止"
                } else {
                    "${MemoAlarmScheduler.formatDateTime(endMs)} 截止"
                }
                BannerCountdownState(
                    phase = phase,
                    statusLabel = "距离截止",
                    targetMillis = endMs,
                    scheduleSubtitle = subtitle,
                    isUrgent = (endMs - nowMillis) in 1..(24 * HOUR_MS),
                    isOverdue = false
                )
            }
        }
    }

    /**
     * Selects and prioritizes the most relevant active memos for the phone's Ongoing Notification Center,
     * preventing distant future memos from drowning out today's or urgent tasks.
     */
    fun selectFocusedOngoingMemos(
        memos: List<MemoItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<MemoItem> {
        val active = memos.filter { !it.isCompleted }.map { effectiveActiveMemo(it, nowMillis) }
        if (active.isEmpty()) return emptyList()

        // Priority tier 1: Overdue, Active today (starting/due/spanning today), or starting/due within 36 hours
        val immediateWindowEnd = nowMillis + 36 * HOUR_MS
        val tier1 = active.filter { memo ->
            val endMs = effectiveDeadlineMillis(memo)
            val startMs = effectiveStartMillis(memo)
            if (endMs <= 0L) {
                false
            } else {
                isMemoOnDay(memo, nowMillis) ||
                    endMs <= immediateWindowEnd ||
                    (startMs > 0L && startMs <= immediateWindowEnd)
            }
        }

        // Priority tier 2: Explicitly pinned tasks
        val pinned = active.filter { it.isPinnedToNotification }

        val candidatePool = when {
            tier1.isNotEmpty() -> (tier1 + pinned.filter { p ->
                val endMs = effectiveDeadlineMillis(p)
                endMs <= 0L || endMs <= nowMillis + 7 * DAY_MS
            }).distinctBy { it.id }
            pinned.isNotEmpty() -> pinned
            else -> emptyList()
        }

        return candidatePool.sortedWith(
            compareBy<MemoItem> { memo ->
                when (resolvePhase(memo, nowMillis)) {
                    MemoLifecyclePhase.OVERDUE -> 0
                    MemoLifecyclePhase.IN_PROGRESS -> 1
                    MemoLifecyclePhase.UPCOMING -> 2
                    MemoLifecyclePhase.ALL_DAY_TODAY -> 3
                    MemoLifecyclePhase.ALL_DAY_UPCOMING -> 4
                    MemoLifecyclePhase.NO_DEADLINE -> 5
                }
            }.thenBy { memo ->
                val phase = resolvePhase(memo, nowMillis)
                when (phase) {
                    MemoLifecyclePhase.UPCOMING, MemoLifecyclePhase.ALL_DAY_UPCOMING -> effectiveStartMillis(memo)
                    else -> effectiveDeadlineMillis(memo).takeIf { it > 0L } ?: Long.MAX_VALUE
                }
            }.thenByDescending { it.priority }
        )
    }

    /**
     * Formats clean, non-stale schedule copy for the Desktop Widget spotlight card and
     * Ongoing Notification primary subtitle (e.g., "明天 11:50 开始", "今天 18:00 截止",
     * "进行中 · 18:00 截止", "今天 全天", "已逾期 · 昨天 18:00").
     * Avoids decaying minute-level countdowns that go stale between background refreshes.
     */
    fun formatWidgetSpotlightTime(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val norm = effectiveActiveMemo(memo, nowMillis)
        val phase = resolvePhase(norm, nowMillis)
        val startMs = effectiveStartMillis(norm)
        val endMs = effectiveDeadlineMillis(norm)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)

        return when (phase) {
            MemoLifecyclePhase.NO_DEADLINE -> "常驻待办"
            MemoLifecyclePhase.ALL_DAY_TODAY -> "今天 全天"
            MemoLifecyclePhase.ALL_DAY_UPCOMING -> "${formatSmartDayLabel(startMs, nowMillis)} 全天"
            MemoLifecyclePhase.UPCOMING -> {
                val dayLabel = formatSmartDayLabel(startMs, nowMillis)
                "$dayLabel ${timeFmt.format(Date(startMs))} 开始"
            }
            MemoLifecyclePhase.IN_PROGRESS -> {
                if (startMs in 1 until endMs && isSameDay(startMs, endMs) && isSameDay(endMs, nowMillis)) {
                    "进行中 · ${timeFmt.format(Date(endMs))} 截止"
                } else {
                    val dayLabel = formatSmartDayLabel(endMs, nowMillis)
                    "$dayLabel ${timeFmt.format(Date(endMs))} 截止"
                }
            }
            MemoLifecyclePhase.OVERDUE -> {
                val dayLabel = formatSmartDayLabel(endMs, nowMillis)
                if (norm.isAllDay) {
                    "已逾期 · $dayLabel"
                } else {
                    "已逾期 · $dayLabel ${timeFmt.format(Date(endMs))}"
                }
            }
        }
    }

    /**
     * Formats ultra-compact right-side time tags for Desktop Widget secondary rows
     * (e.g., "今天 18:00", "明天 21:30", "后天", "3 天后", "已逾期") so task titles keep maximum width.
     */
    fun formatWidgetShortTimeTag(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val norm = effectiveActiveMemo(memo, nowMillis)
        val phase = resolvePhase(norm, nowMillis)
        val startMs = effectiveStartMillis(norm)
        val endMs = effectiveDeadlineMillis(norm)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        val shortDateFmt = SimpleDateFormat("MM.dd", Locale.CHINA)
        val todayStart = normalizeToStartOfDay(nowMillis)

        fun dayDiff(targetMs: Long): Long {
            val targetStart = normalizeToStartOfDay(targetMs)
            return Math.round((targetStart - todayStart).toDouble() / DAY_MS.toDouble()).toLong()
        }

        return when (phase) {
            MemoLifecyclePhase.NO_DEADLINE -> "待办"
            MemoLifecyclePhase.OVERDUE -> "已逾期"
            MemoLifecyclePhase.ALL_DAY_TODAY -> "今天"
            MemoLifecyclePhase.ALL_DAY_UPCOMING -> {
                val diff = dayDiff(startMs)
                when {
                    diff <= 0L -> "今天"
                    diff == 1L -> "明天"
                    diff == 2L -> "后天"
                    diff in 3L..7L -> "$diff 天后"
                    else -> shortDateFmt.format(Date(startMs))
                }
            }
            MemoLifecyclePhase.UPCOMING -> {
                val diff = dayDiff(startMs)
                when {
                    diff <= 0L -> "今天 ${timeFmt.format(Date(startMs))}"
                    diff == 1L -> "明天 ${timeFmt.format(Date(startMs))}"
                    diff == 2L -> "后天"
                    diff in 3L..7L -> "$diff 天后"
                    else -> shortDateFmt.format(Date(startMs))
                }
            }
            MemoLifecyclePhase.IN_PROGRESS -> {
                val diff = dayDiff(endMs)
                when {
                    diff <= 0L -> "今天 ${timeFmt.format(Date(endMs))}"
                    diff == 1L -> "明天 ${timeFmt.format(Date(endMs))}"
                    diff == 2L -> "后天"
                    diff in 3L..7L -> "$diff 天后"
                    else -> shortDateFmt.format(Date(endMs))
                }
            }
        }
    }

    /**
     * Formats a clean, bracket-free time token for Notification InboxStyle lines and Digest bodies
     * (e.g., "明天 11:50", "今天 18:00", "后天 全天", "已逾期", "常驻待办").
     */
    fun formatNotificationCompactTime(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val norm = effectiveActiveMemo(memo, nowMillis)
        val phase = resolvePhase(norm, nowMillis)
        val startMs = effectiveStartMillis(norm)
        val endMs = effectiveDeadlineMillis(norm)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)

        return when (phase) {
            MemoLifecyclePhase.NO_DEADLINE -> "常驻待办"
            MemoLifecyclePhase.ALL_DAY_TODAY -> "今天 全天"
            MemoLifecyclePhase.ALL_DAY_UPCOMING -> "${formatSmartDayLabel(startMs, nowMillis)} 全天"
            MemoLifecyclePhase.UPCOMING -> "${formatSmartDayLabel(startMs, nowMillis)} ${timeFmt.format(Date(startMs))}"
            MemoLifecyclePhase.IN_PROGRESS -> "${formatSmartDayLabel(endMs, nowMillis)} ${timeFmt.format(Date(endMs))}"
            MemoLifecyclePhase.OVERDUE -> {
                val dayLabel = formatSmartDayLabel(endMs, nowMillis)
                if (norm.isAllDay) "已逾期 $dayLabel" else "已逾期 $dayLabel ${timeFmt.format(Date(endMs))}"
            }
        }
    }

    /**
     * Structured ongoing notification presentation model so count semantics and InboxStyle
     * formatting stay unified and directly unit-testable.
     */
    data class OngoingNotificationContent(
        val topMemo: MemoItem?,
        val totalPendingCount: Int,
        val focusedCount: Int,
        val titleText: String,
        val subtitleText: String,
        val inboxLines: List<String>,
        val summaryText: String?
    )

    /**
     * Formats the single-item subtitle or top summary in the Ongoing Notification.
     */
    fun formatOngoingSummaryStatus(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): String = formatWidgetSpotlightTime(memo, nowMillis)

    /**
     * Formats Line 1 of InboxStyle for the top memo: displays ONLY status and time
     * (never repeating the top memo title already shown in setContentTitle / setBigContentTitle).
     */
    fun formatOngoingTopInboxLine(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis()
    ): String = formatWidgetSpotlightTime(memo, nowMillis)

    /**
     * Formats subsequent lines (lines 2+) in NotificationCompat.InboxStyle as "时间 · 标题"
     * with clean tail ellipsis for overly long titles.
     */
    fun formatOngoingInboxLine(
        memo: MemoItem,
        nowMillis: Long = System.currentTimeMillis(),
        maxTitleChars: Int = 22
    ): String {
        val norm = effectiveActiveMemo(memo, nowMillis)
        val timePrefix = formatNotificationCompactTime(norm, nowMillis)
        val cleanTitle = norm.title.trim()
        val displayTitle = if (cleanTitle.length > maxTitleChars) {
            cleanTitle.take(maxTitleChars - 1).trimEnd() + "…"
        } else {
            cleanTitle
        }
        return "$timePrefix · $displayTitle"
    }

    /**
     * Builds the ongoing notification title, subtitle, InboxStyle lines, and summary text
     * with consistent pending-vs-focused count semantics and zero title duplication.
     */
    fun buildOngoingNotificationContent(
        memos: List<MemoItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): OngoingNotificationContent {
        val totalPendingCount = memos.count { !it.isCompleted }
        val focusedMemos = selectFocusedOngoingMemos(memos, nowMillis)
        val topMemo = focusedMemos.firstOrNull()

        if (topMemo == null) {
            return if (totalPendingCount > 0) {
                OngoingNotificationContent(
                    topMemo = null,
                    totalPendingCount = totalPendingCount,
                    focusedCount = 0,
                    titleText = "近期暂无紧急待办",
                    subtitleText = "共有 $totalPendingCount 项远期待办",
                    inboxLines = emptyList(),
                    summaryText = null
                )
            } else {
                OngoingNotificationContent(
                    topMemo = null,
                    totalPendingCount = 0,
                    focusedCount = 0,
                    titleText = "此刻清净，暂无待办",
                    subtitleText = "点击进入学途备忘录记录新日程",
                    inboxLines = emptyList(),
                    summaryText = null
                )
            }
        }

        val topSchedule = formatOngoingTopInboxLine(topMemo, nowMillis)
        val extraPendingCount = (totalPendingCount - 1).coerceAtLeast(0)
        val subtitleText = if (extraPendingCount > 0) {
            "$topSchedule · 另有 $extraPendingCount 项待办"
        } else {
            topSchedule
        }

        val useInboxStyle = focusedMemos.size > 1 || totalPendingCount > 1
        val inboxLines = if (useInboxStyle) {
            buildList {
                add(topSchedule)
                focusedMemos.drop(1).take(3).forEach { item ->
                    add(formatOngoingInboxLine(item, nowMillis))
                }
            }
        } else {
            emptyList()
        }

        val summaryText = if (useInboxStyle) {
            if (totalPendingCount > focusedMemos.size) {
                "重点 ${focusedMemos.size} 项 · 共 $totalPendingCount 项待办"
            } else {
                "共 $totalPendingCount 项待办"
            }
        } else {
            null
        }

        return OngoingNotificationContent(
            topMemo = topMemo,
            totalPendingCount = totalPendingCount,
            focusedCount = focusedMemos.size,
            titleText = topMemo.title,
            subtitleText = subtitleText,
            inboxLines = inboxLines,
            summaryText = summaryText
        )
    }

    /**
     * Formats remaining time concisely:
     * - If under 1 hour: "X分钟"
     * - If 1 hour or more: "X小时Y分钟" or "X小时"
     */
    fun formatRemainingTime(remainingMillis: Long): String {
        val safeMs = remainingMillis.coerceAtLeast(0L)
        val hours = safeMs / HOUR_MS
        val minutes = (safeMs % HOUR_MS) / MINUTE_MS
        return when {
            hours > 0 && minutes > 0 -> "$hours 小时 $minutes 分钟"
            hours > 0 -> "$hours 小时"
            else -> "${minutes.coerceAtLeast(1)} 分钟"
        }
    }

    /**
     * Formats the message body when an alarm/reminder notification pops up (Heads-Up & In-App Banner).
     * For timed tasks with "准时提醒" + "持续通知", dynamically reflects:
     * - Start: "日程已开始（HH:mm - HH:mm）"
     * - 50% stage: "时间已过半 · 距结束还有 X小时Y分钟/X分钟"
     * - 75% stage (Stage 2): "距结束仅剩 X 分钟（如果满一小时显示X小时X分钟）"
     * - Deadline: "日程已到截止时间，请确认完成"
     * - Post-deadline (+5m, +15m): "已超时 X分钟，请尽快处理"
     */
    fun formatTriggeredAlarmBody(
        isAllDay: Boolean,
        startTimeMillis: Long,
        deadlineMillis: Long,
        content: String,
        nowMillis: Long = System.currentTimeMillis(),
        stageTargetMillis: Long = 0L,
        isSnooze: Boolean = false
    ): String {
        val dummy = MemoItem(
            isAllDay = isAllDay,
            startTimeMillis = startTimeMillis,
            deadlineMillis = deadlineMillis,
            plainContent = content
        )
        val norm = normalizeMemoBounds(dummy)
        val evalTime = if (isSnooze || stageTargetMillis <= 0L) nowMillis else stageTargetMillis
        val phase = resolvePhase(norm, evalTime)
        val startMs = effectiveStartMillis(norm)
        val endMs = effectiveDeadlineMillis(norm)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.CHINA)

        if (isSnooze && endMs > 0L) {
            return when {
                norm.isAllDay -> "延后提醒 · 今日全天待办事项"
                startMs > evalTime -> "延后提醒 · 距开始还有 ${formatRemainingTime(startMs - evalTime)}"
                endMs > evalTime -> "延后提醒 · 距结束仅剩 ${formatRemainingTime(endMs - evalTime)}"
                else -> "延后提醒 · ${formatOverdueDuration(evalTime - endMs)}，请尽快处理"
            }
        }

        return when (phase) {
            MemoLifecyclePhase.NO_DEADLINE -> content.ifBlank { "提醒时间已到" }
            MemoLifecyclePhase.ALL_DAY_TODAY -> {
                if (content.isNotBlank()) "今日全天待办 · $content" else "今日全天待办事项提醒"
            }
            MemoLifecyclePhase.ALL_DAY_UPCOMING -> {
                "${formatSmartDayLabel(startMs, evalTime)} 全天事项提前提醒"
            }
            MemoLifecyclePhase.UPCOMING -> {
                val diffToStart = (startMs - evalTime).coerceAtLeast(0L)
                val waitStr = if (diffToStart < MINUTE_MS) "即将开始" else "还有 ${formatDurationCompact(diffToStart)} 开始"
                "${timeFmt.format(Date(startMs))} 开始（$waitStr）"
            }
            MemoLifecyclePhase.IN_PROGRESS -> {
                val totalSpan = endMs - startMs
                if (startMs in 1 until endMs && totalSpan >= 2 * MINUTE_MS) {
                    val t50 = startMs + (totalSpan * 0.50).toLong()
                    val t75 = startMs + (totalSpan * 0.75).toLong()
                    val remainingMs = (endMs - evalTime).coerceAtLeast(0L)

                    when {
                        // Near start (within 2 minutes of start)
                        evalTime < startMs + 2 * MINUTE_MS -> {
                            "日程已开始（${timeFmt.format(Date(startMs))} - ${timeFmt.format(Date(endMs))}）"
                        }
                        // Stage 2: 75% elapsed window onwards until deadline
                        evalTime >= t75 - MINUTE_MS -> {
                            "距结束仅剩 ${formatRemainingTime(remainingMs)}"
                        }
                        // Stage 1: 50% elapsed window onwards until 75%
                        evalTime >= t50 - MINUTE_MS -> {
                            "时间已过半 · 距结束还有 ${formatRemainingTime(remainingMs)}"
                        }
                        else -> {
                            "进行中 · 距结束还有 ${formatRemainingTime(remainingMs)}"
                        }
                    }
                } else if (startMs in 1 until endMs && kotlin.math.abs(evalTime - startMs) <= 2 * MINUTE_MS) {
                    "日程已开始（${timeFmt.format(Date(startMs))} - ${timeFmt.format(Date(endMs))}）"
                } else {
                    "距离截止：剩 ${formatDurationCompact(endMs - evalTime)}"
                }
            }
            MemoLifecyclePhase.OVERDUE -> {
                if (kotlin.math.abs(evalTime - endMs) <= 2 * MINUTE_MS) {
                    "日程已到截止时间，请确认完成"
                } else {
                    "${formatOverdueDuration(evalTime - endMs)}，请尽快处理"
                }
            }
        }
    }

    fun formatSmartDayLabel(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (targetMillis <= 0L) return ""
        val targetStart = normalizeToStartOfDay(targetMillis)
        val todayStart = normalizeToStartOfDay(nowMillis)
        val diffDays = Math.round((targetStart - todayStart).toDouble() / DAY_MS.toDouble()).toLong()
        return when (diffDays) {
            0L -> "今天"
            1L -> "明天"
            2L -> "后天"
            -1L -> "昨天"
            else -> SimpleDateFormat("MM 月 dd 日", Locale.CHINA).format(Date(targetMillis))
        }
    }

    fun formatDurationCompact(durationMillis: Long): String {
        val safeMs = kotlin.math.abs(durationMillis)
        val days = safeMs / DAY_MS
        val hours = (safeMs % DAY_MS) / HOUR_MS
        val minutes = (safeMs % HOUR_MS) / MINUTE_MS
        return when {
            days > 0 -> if (hours > 0) "$days 天 $hours 小时" else "$days 天"
            hours > 0 -> if (minutes > 0) "$hours 小时 $minutes 分" else "$hours 小时"
            else -> "${minutes.coerceAtLeast(1)} 分钟"
        }
    }

    /**
     * Unified human-readable overdue duration formatter across Home cards, banners, and DDL Wall:
     * - Under 1 hour: "已逾期 X 分钟"
     * - 1h .. 23h59m: "已逾期 X 小时 Y 分" (or "已逾期 X 小时" on exact hour)
     * - 24h or more:  "已逾期 X 天"
     * Never produces leading zeros ("01") or negative debug tokens ("-1H").
     */
    fun formatOverdueDuration(
        overdueMillis: Long,
        includePrefix: Boolean = true
    ): String {
        val safeMs = overdueMillis.coerceAtLeast(0L)
        val days = safeMs / DAY_MS
        val hours = (safeMs % DAY_MS) / HOUR_MS
        val minutes = (safeMs % HOUR_MS) / MINUTE_MS
        val body = when {
            days > 0 -> "$days 天"
            hours > 0 -> if (minutes > 0) "$hours 小时 $minutes 分" else "$hours 小时"
            else -> "${minutes.coerceAtLeast(1)} 分钟"
        }
        return if (includePrefix) "已逾期 $body" else body
    }
}
