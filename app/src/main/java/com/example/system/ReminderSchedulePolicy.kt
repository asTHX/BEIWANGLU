package com.example.system

import android.content.Context
import com.example.data.model.CategoryTag
import com.example.ui.settings.AppPreferencesState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Pure scheduling & quiet-hours policy utilities for:
 * 1. Default new-memo deadline calculation (with automatic rollover to tomorrow when passed).
 * 2. Safe default-category resolution when a saved category was later deleted.
 * 3. Cross-midnight / same-day Do-Not-Disturb window evaluation.
 * 4. Custom morning/evening digest time-window matching.
 */
object ReminderSchedulePolicy {
    const val THEME_PREFS_NAME = "campus_ddl_theme_prefs"
    private const val MINUTES_PER_DAY = 24 * 60

    /**
     * Evaluates whether [nowMillis] falls inside the quiet-hours window
     * `[startHour:startMinute, endHour:endMinute)` in the device's local timezone.
     *
     * Rules:
     * - Equal start and end (e.g., 23:00–23:00) is treated as disabled and returns `false`.
     * - Same-day window (e.g., 12:30–14:00): `nowMin in startMin until endMin`.
     * - Cross-midnight window (e.g., 23:00–07:00): `nowMin >= startMin || nowMin < endMin`.
     */
    fun isInDndWindow(
        nowMillis: Long,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Boolean {
        val startMin = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endMin = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        if (startMin == endMin) return false

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMin < endMin) {
            nowMin in startMin until endMin
        } else {
            nowMin >= startMin || nowMin < endMin
        }
    }

    /**
     * Convenience helper that reads persisted DND preferences and checks if quiet hours are active.
     */
    fun isCurrentlyInDnd(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            val appPrefs = AppPreferencesState.load(prefs)
            appPrefs.dndEnabled && isInDndWindow(
                nowMillis = nowMillis,
                startHour = appPrefs.dndStartHour,
                startMinute = appPrefs.dndStartMinute,
                endHour = appPrefs.dndEndHour,
                endMinute = appPrefs.dndEndMinute
            )
        }.getOrDefault(false)
    }

    /**
     * Computes the default deadline timestamp for a brand-new memo without an external date/slot override.
     * - If today's `defaultHour:defaultMinute` is strictly in the future (`> nowMillis`), uses today.
     * - If today's `defaultHour:defaultMinute` has already passed (`<= nowMillis`), automatically rolls
     *   to tomorrow at the exact same `defaultHour:defaultMinute`.
     */
    fun computeDefaultNewMemoDueMillis(
        nowMillis: Long,
        defaultHour: Int,
        defaultMinute: Int
    ): Long {
        val safeHour = defaultHour.coerceIn(0, 23)
        val safeMinute = defaultMinute.coerceIn(0, 59)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, safeMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /**
     * Computes a coherent start timestamp paired with [dueMillis] for a newly created memo.
     * - If [dueMillis] is on the same calendar day as [nowMillis], starts at [nowMillis] (clamped <= dueMillis).
     * - If [dueMillis] rolled over to tomorrow, starts 1 hour prior on that same target day (clamped >= 00:00).
     */
    fun computeDefaultNewMemoStartMillis(
        nowMillis: Long,
        dueMillis: Long
    ): Long {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dueCal = Calendar.getInstance().apply { timeInMillis = dueMillis }
        val sameDay = nowCal.get(Calendar.YEAR) == dueCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == dueCal.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            nowMillis.coerceAtMost(dueMillis)
        } else {
            val dayStart = MemoTimeEngine.normalizeToStartOfDay(dueMillis)
            (dueMillis - 3600_000L).coerceAtLeast(dayStart)
        }
    }

    /**
     * Resolves the user's preferred default category against live [availableCategories].
     * Falls back safely to the first available category (or "个人") if blank or previously deleted.
     */
    fun resolveDefaultCategory(
        savedCategory: String,
        availableCategories: List<CategoryTag>
    ): String {
        val trimmed = savedCategory.trim()
        if (trimmed.isNotEmpty() && availableCategories.any { it.name == trimmed }) {
            return trimmed
        }
        return availableCategories.firstOrNull()?.name ?: "个人"
    }

    /**
     * Checks whether [nowMillis] is within `[targetHour:targetMinute, targetHour:targetMinute + windowMinutes)`
     * and returns the logical `yyyyMMdd` slot date key of the target start time (wrapping midnight cleanly),
     * or `null` if outside the window.
     */
    fun matchDigestSlotDateKey(
        nowMillis: Long,
        targetHour: Int,
        targetMinute: Int,
        windowMinutes: Int = 180
    ): String? {
        val targetMin = targetHour.coerceIn(0, 23) * 60 + targetMinute.coerceIn(0, 59)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val deltaMinutes = ((nowMin - targetMin) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        if (deltaMinutes !in 0 until windowMinutes.coerceIn(1, 720)) {
            return null
        }
        val logicalStartMillis = nowMillis - deltaMinutes * 60_000L
        return SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date(logicalStartMillis))
    }

    fun formatHourMinute(hour: Int, minute: Int): String {
        return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }
}
