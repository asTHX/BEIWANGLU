package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.MemoItem
import com.example.system.MemoTimeEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

/**
 * Single source of truth for "Today Focus" progress metrics.
 * Combines today's visible one-off memos with recurring instances completed today
 * (whose deadlines have already rolled forward to the next cycle).
 */
data class TodayProgress(
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val pendingCount: Int = 0
) {
    val progressFraction: Float
        get() = if (totalCount > 0) {
            (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isAllCompleted: Boolean
        get() = totalCount > 0 && pendingCount == 0
}

/**
 * Pure calculation helper shared between MemoViewModel and HomeScreen fallback paths.
 */
object TodayProgressCalculator {

    fun dateKeyFor(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun computeTodayProgress(
        allMemos: List<MemoItem>,
        nowMillis: Long,
        completedRecurringIdsToday: Set<String>
    ): TodayProgress {
        val todayMemos = allMemos.filter { MemoTimeEngine.isMemoOnDay(it, nowMillis) }
        val todayOneOffCompleted = todayMemos.count { it.isCompleted }
        val todayPending = todayMemos.count { !it.isCompleted }

        val completedIdsAlreadyOnToday = todayMemos
            .asSequence()
            .filter { it.isCompleted }
            .map { it.id }
            .toSet()

        val extraRecurringCompleted = completedRecurringIdsToday.count { id ->
            id !in completedIdsAlreadyOnToday
        }

        val completedCount = todayOneOffCompleted + extraRecurringCompleted
        val pendingCount = todayPending
        val totalCount = completedCount + pendingCount
        return TodayProgress(
            totalCount = totalCount,
            completedCount = completedCount,
            pendingCount = pendingCount
        )
    }
}

/**
 * Persistent daily ledger recording recurring memo IDs completed today.
 * Backed by SharedPreferences so progress survives cold restarts and process death,
 * and automatically resets when the local calendar day rolls over at midnight.
 */
class TodayRecurringCompletionLedger(
    private val prefs: SharedPreferences
) {
    private val lock = Any()
    private val _completedIdsToday = MutableStateFlow<Set<String>>(emptySet())
    val completedIdsToday: StateFlow<Set<String>> = _completedIdsToday.asStateFlow()

    init {
        refreshForDay(System.currentTimeMillis())
    }

    fun refreshForDay(nowMillis: Long): Set<String> {
        val todayKey = TodayProgressCalculator.dateKeyFor(nowMillis)
        val snapshot = synchronized(lock) {
            val storedKey = prefs.getString(KEY_DATE, null)
            if (storedKey != todayKey) {
                prefs.edit()
                    .putString(KEY_DATE, todayKey)
                    .putStringSet(KEY_COMPLETED_IDS, emptySet())
                    .apply()
                emptySet()
            } else {
                prefs.getStringSet(KEY_COMPLETED_IDS, emptySet())?.toSet() ?: emptySet()
            }
        }
        if (_completedIdsToday.value != snapshot) {
            _completedIdsToday.value = snapshot
        }
        return snapshot
    }

    fun recordCompleted(memoId: String, nowMillis: Long = System.currentTimeMillis()) {
        if (memoId.isBlank()) return
        val todayKey = TodayProgressCalculator.dateKeyFor(nowMillis)
        val updated = synchronized(lock) {
            val base = readSetForDayLocked(todayKey)
            val next = base + memoId
            prefs.edit()
                .putString(KEY_DATE, todayKey)
                .putStringSet(KEY_COMPLETED_IDS, next)
                .apply()
            next
        }
        _completedIdsToday.value = updated
    }

    fun removeCompleted(memoId: String, nowMillis: Long = System.currentTimeMillis()) {
        if (memoId.isBlank()) return
        val todayKey = TodayProgressCalculator.dateKeyFor(nowMillis)
        val updated = synchronized(lock) {
            val base = readSetForDayLocked(todayKey)
            val next = base - memoId
            prefs.edit()
                .putString(KEY_DATE, todayKey)
                .putStringSet(KEY_COMPLETED_IDS, next)
                .apply()
            next
        }
        _completedIdsToday.value = updated
    }

    fun currentIdsForDay(nowMillis: Long = System.currentTimeMillis()): Set<String> {
        return refreshForDay(nowMillis)
    }

    private fun readSetForDayLocked(todayKey: String): Set<String> {
        val storedKey = prefs.getString(KEY_DATE, null)
        return if (storedKey == todayKey) {
            prefs.getStringSet(KEY_COMPLETED_IDS, emptySet())?.toSet() ?: emptySet()
        } else {
            emptySet()
        }
    }

    companion object {
        private const val PREFS_NAME = "campus_ddl_recurring_today_ledger_v1"
        private const val KEY_DATE = "ledger_date_key"
        private const val KEY_COMPLETED_IDS = "ledger_completed_recurring_ids"

        @Volatile
        private var sharedInstance: TodayRecurringCompletionLedger? = null

        fun getInstance(context: Context): TodayRecurringCompletionLedger {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: TodayRecurringCompletionLedger(
                    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ).also { sharedInstance = it }
            }
        }

        fun recordCompletedDirect(context: Context, memoId: String, nowMillis: Long = System.currentTimeMillis()) {
            getInstance(context).recordCompleted(memoId, nowMillis)
        }
    }
}
