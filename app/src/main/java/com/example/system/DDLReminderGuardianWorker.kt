package com.example.system

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.local.LocalMemoStore
import com.example.data.model.MemoItem
import com.example.widget.DDLAppWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * WorkManager + AlarmManager Dual-Engine Guardian Worker:
 * 1. Periodically wakes up every 1 hour under system JobScheduler supervision.
 * 2. Detects genuinely missed reminder stages within the last 30 minutes (never firing historical
 *    stages that occurred before the memo was created/scheduled) and sends catch-up notifications.
 * 3. Re-verifies and re-schedules AlarmManager exact alarms & the Daily Auto-Wake Pulse.
 * 4. Pushes the Morning Daily DDL Digest (07:00~10:59) when enabled and pending tasks exist.
 * 5. Refreshes the ongoing notification bar & desktop widget.
 */
class DDLReminderGuardianWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val context = applicationContext
            MemoTimeEngine.syncRequireManualCheckPreference(context)
            val now = System.currentTimeMillis()
            val rawMemos = LocalMemoStore.readMemosSnapshotDirect(context)
            val allMemos = rawMemos.map { memo ->
                val rolled = MemoTimeEngine.rollRecurringMemoIfNeeded(memo, now)
                if (rolled != null) {
                    LocalMemoStore.updateMemoDirect(context, rolled)
                    rolled
                } else {
                    memo
                }
            }
            val activeMemos = allMemos.filter { !it.isCompleted }

            val ongoingRecoveryOnly = inputData.getBoolean(KEY_ONGOING_RECOVERY_ONLY, false)
            if (ongoingRecoveryOnly) {
                val ongoingEnabled = context.getSharedPreferences(
                    ReminderSchedulePolicy.THEME_PREFS_NAME,
                    Context.MODE_PRIVATE
                ).getBoolean("pref_enable_ongoing_notification", true)
                if (!ongoingEnabled) {
                    DDLNotificationHelper.cancelNotification(context, DDLNotificationHelper.ONGOING_NOTIFICATION_ID)
                    return@withContext Result.success()
                }
                if (!DDLNotificationHelper.hasNotificationPermission(context)) {
                    return@withContext Result.success()
                }
                DDLNotificationHelper.updateOngoingDDLNotification(context, allMemos)
                DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, allMemos)
                MemoAlarmScheduler.scheduleNextDailyPulse(context)
                return@withContext Result.success()
            }

            // 1. Check for genuinely missed reminder stages BEFORE rescheduling updates scheduledAt timestamps
            val smartConfig = SmartDdlReminderConfig.load(context)
            val catchUpWindowStart = now - 30 * 60_000L
            activeMemos.forEach { rawMemo ->
                val memo = MemoTimeEngine.normalizeMemoBounds(rawMemo)
                val effEnd = MemoTimeEngine.effectiveDeadlineMillis(memo)
                if (effEnd > 0L && effEnd + 30 * 60_000L > now && memo.reminderOffsetMinutes >= 0) {
                    val scheduledAt = getMemoScheduledAt(context, memo.id)
                    val candidateStages = getAllCandidateStages(memo, smartConfig)
                    val missedStage = candidateStages.lastOrNull { stage ->
                        stage.triggerMillis in catchUpWindowStart..now &&
                            (scheduledAt <= 0L || stage.triggerMillis >= scheduledAt - 60_000L)
                    }
                    if (missedStage != null && !wasStageAlreadyNotified(context, memo.id, missedStage.triggerMillis)) {
                        markStageNotified(context, memo.id, missedStage.triggerMillis)
                        DDLNotificationHelper.showAlarmTriggeredNotification(
                            context = context,
                            memoId = memo.id,
                            title = memo.title,
                            category = memo.category,
                            content = memo.plainContent,
                            deadlineMillis = memo.deadlineMillis,
                            isAllDay = memo.isAllDay,
                            startTimeMillis = memo.startTimeMillis,
                            stageTargetMillis = missedStage.triggerMillis,
                            tierLabel = missedStage.tierLabel,
                            isSystemAlarmStage = missedStage.useSystemAlarmClock,
                            reminderMode = memo.reminderMode
                        )
                    }
                }
            }

            // 2. Re-register all future AlarmManager exact alarms & daily auto-wake pulse
            MemoAlarmScheduler.rescheduleAllActiveReminders(context, activeMemos)
            MemoAlarmScheduler.scheduleNextDailyPulse(context)

            // 3. Morning Digest (07:00 ~ 10:59) & Evening Review (20:00 ~ 22:59) check
            checkAndSendDailyDigestIfNeeded(context, activeMemos, now)

            // 4. Refresh ongoing notification bar & desktop widget
            DDLNotificationHelper.updateOngoingDDLNotification(context, allMemos)
            DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, allMemos)

            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "DDLReminderGuardianWorker failed, will retry", e)
            Result.retry()
        }
    }

    private fun getAllCandidateStages(
        memo: MemoItem,
        smartConfig: SmartDdlReminderConfig
    ): List<ScheduledReminderStage> {
        return MemoAlarmScheduler.computeEffectiveStages(memo, smartConfig)
    }

    companion object {
        private const val TAG = "DDLGuardianWorker"
        private const val UNIQUE_PERIODIC_WORK_NAME = "campus_ddl_periodic_guardian_v1"
        private const val UNIQUE_ONGOING_RECOVERY_WORK_NAME = "campus_ddl_ongoing_recovery_v1"
        private const val KEY_ONGOING_RECOVERY_ONLY = "ongoing_recovery_only"
        private const val PREFS_GUARDIAN = "campus_ddl_guardian_prefs"
        private const val KEY_LAST_DIGEST_SLOT = "last_digest_slot"
        private const val KEY_DAILY_DIGEST_ENABLED = "daily_digest_enabled"
        private const val MAX_STORED_NOTIFIED_STAGES = 12

        fun ensurePeriodicGuardianScheduled(context: Context) {
            try {
                val request = PeriodicWorkRequestBuilder<DDLReminderGuardianWorker>(
                    1, TimeUnit.HOURS,
                    15, TimeUnit.MINUTES
                ).build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to schedule periodic guardian worker", e)
            }
        }

        fun scheduleDelayedOngoingRecovery(context: Context, delaySeconds: Long = 5L) {
            try {
                val request = OneTimeWorkRequestBuilder<DDLReminderGuardianWorker>()
                    .setInitialDelay(delaySeconds.coerceAtLeast(1L), TimeUnit.SECONDS)
                    .setInputData(workDataOf(KEY_ONGOING_RECOVERY_ONLY to true))
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    UNIQUE_ONGOING_RECOVERY_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to schedule delayed ongoing notification recovery", e)
            }
        }

        fun cancelOngoingRecoveryWork(context: Context) {
            try {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_ONGOING_RECOVERY_WORK_NAME)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to cancel ongoing notification recovery work", e)
            }
        }

        fun runImmediateSelfCheck(context: Context) {
            try {
                val oneTime = OneTimeWorkRequestBuilder<DDLReminderGuardianWorker>().build()
                WorkManager.getInstance(context.applicationContext).enqueue(oneTime)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to enqueue immediate guardian self-check", e)
            }
        }

        fun checkAndSendMorningDigestIfNeeded(
            context: Context,
            activeMemos: List<MemoItem>,
            now: Long = System.currentTimeMillis()
        ) {
            checkAndSendDailyDigestIfNeeded(context, activeMemos, now)
        }

        fun checkAndSendDailyDigestIfNeeded(
            context: Context,
            activeMemos: List<MemoItem>,
            now: Long = System.currentTimeMillis()
        ) {
            if (!isDailyDigestEnabled(context)) return
            val appPrefs = com.example.ui.settings.AppPreferencesState.load(
                context.getSharedPreferences(ReminderSchedulePolicy.THEME_PREFS_NAME, Context.MODE_PRIVATE)
            )
            if (
                appPrefs.dndEnabled && ReminderSchedulePolicy.isInDndWindow(
                    nowMillis = now,
                    startHour = appPrefs.dndStartHour,
                    startMinute = appPrefs.dndStartMinute,
                    endHour = appPrefs.dndEndHour,
                    endMinute = appPrefs.dndEndMinute
                )
            ) {
                // Defer morning/evening digests during Do-Not-Disturb hours without consuming today's slot
                return
            }

            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            val morningDateKey = ReminderSchedulePolicy.matchDigestSlotDateKey(
                nowMillis = now,
                targetHour = appPrefs.morningDigestHour,
                targetMinute = appPrefs.morningDigestMinute,
                windowMinutes = 180
            )
            if (morningDateKey != null) {
                val slotKey = "${morningDateKey}_MORNING"
                if (prefs.getString(KEY_LAST_DIGEST_SLOT, null) == slotKey) return

                val dueTodayOrTomorrow = activeMemos.filter { memo ->
                    val effEnd = MemoTimeEngine.effectiveDeadlineMillis(memo)
                    effEnd > 0L && (
                        effEnd <= now ||
                            MemoTimeEngine.isMemoOnDay(memo, now) ||
                            MemoTimeEngine.isMemoOnDay(memo, now + 24 * 3600_000L)
                        )
                }.sortedBy { MemoTimeEngine.effectiveDeadlineMillis(it) }

                if (dueTodayOrTomorrow.isNotEmpty()) {
                    prefs.edit().putString(KEY_LAST_DIGEST_SLOT, slotKey).apply()
                    val digestTitle = "早安简报 · 近期 ${dueTodayOrTomorrow.size} 项待完成"
                    DDLNotificationHelper.showDailyDigestNotification(
                        context = context,
                        digestTitle = digestTitle,
                        items = dueTodayOrTomorrow,
                        scopeLabel = "今明两日",
                        nowMillis = now
                    )
                }
                return
            }

            val eveningDateKey = ReminderSchedulePolicy.matchDigestSlotDateKey(
                nowMillis = now,
                targetHour = appPrefs.eveningDigestHour,
                targetMinute = appPrefs.eveningDigestMinute,
                windowMinutes = 180
            )
            if (eveningDateKey != null) {
                val slotKey = "${eveningDateKey}_EVENING"
                if (prefs.getString(KEY_LAST_DIGEST_SLOT, null) == slotKey) return

                val horizonEnd = now + 72 * 3600_000L
                val upcoming72h = activeMemos.filter { memo ->
                    val effEnd = MemoTimeEngine.effectiveDeadlineMillis(memo)
                    val effStart = MemoTimeEngine.effectiveStartMillis(memo)
                    effEnd > 0L && (
                        effEnd <= horizonEnd ||
                            (effStart in 1..horizonEnd)
                        )
                }.sortedBy { MemoTimeEngine.effectiveDeadlineMillis(it) }

                if (upcoming72h.isNotEmpty()) {
                    prefs.edit().putString(KEY_LAST_DIGEST_SLOT, slotKey).apply()
                    val digestTitle = "晚间盘点 · 近期 ${upcoming72h.size} 项待完成"
                    DDLNotificationHelper.showDailyDigestNotification(
                        context = context,
                        digestTitle = digestTitle,
                        items = upcoming72h,
                        scopeLabel = "未来 72 小时内",
                        nowMillis = now
                    )
                }
            }
        }

        fun markMemoScheduled(context: Context, memoId: String, scheduledAtMillis: Long) {
            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            prefs.edit().putLong("sched_$memoId", scheduledAtMillis).apply()
        }

        fun getMemoScheduledAt(context: Context, memoId: String): Long {
            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            return prefs.getLong("sched_$memoId", 0L)
        }

        fun markStageNotified(context: Context, memoId: String, stageMillis: Long) {
            if (stageMillis <= 0L) return
            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            val existing = readNotifiedStageList(prefs, memoId)
            val updated = (existing + stageMillis)
                .distinct()
                .sorted()
                .takeLast(MAX_STORED_NOTIFIED_STAGES)
            prefs.edit()
                .putString("stages_$memoId", updated.joinToString(","))
                .putLong("stage_$memoId", stageMillis)
                .apply()
        }

        fun wasStageAlreadyNotified(context: Context, memoId: String, stageMillis: Long): Boolean {
            if (stageMillis <= 0L) return false
            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            val recorded = readNotifiedStageList(prefs, memoId)
            if (recorded.any { kotlin.math.abs(it - stageMillis) < 5 * 60_000L }) {
                return true
            }
            val legacyLast = prefs.getLong("stage_$memoId", 0L)
            return legacyLast > 0L && kotlin.math.abs(legacyLast - stageMillis) < 5 * 60_000L
        }

        private fun readNotifiedStageList(
            prefs: android.content.SharedPreferences,
            memoId: String
        ): List<Long> {
            val raw = prefs.getString("stages_$memoId", null) ?: return emptyList()
            return raw.split(",").mapNotNull { it.trim().toLongOrNull() }
        }

        fun isDailyDigestEnabled(context: Context): Boolean {
            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            return prefs.getBoolean(KEY_DAILY_DIGEST_ENABLED, true)
        }

        fun setDailyDigestEnabled(context: Context, enabled: Boolean) {
            val prefs = context.getSharedPreferences(PREFS_GUARDIAN, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_DAILY_DIGEST_ENABLED, enabled).apply()
        }
    }
}

/**
 * Sliding-window throttle for automatic ongoing notification recovery after Android 14+ swipe-dismiss
 * or system "Clear All", preventing rapid re-post loops (max 3 recoveries within 10 minutes).
 */
object OngoingDismissRecoveryThrottle {
    const val WINDOW_MILLIS: Long = 10 * 60_000L
    const val MAX_RECOVERIES_IN_WINDOW: Int = 3
    private const val PREFS_NAME = "campus_ddl_guardian_prefs"
    private const val KEY_RECOVERY_TIMESTAMPS = "ongoing_dismiss_recovery_timestamps"

    fun evaluate(
        recentTimestamps: List<Long>,
        nowMillis: Long,
        windowMillis: Long = WINDOW_MILLIS,
        maxCount: Int = MAX_RECOVERIES_IN_WINDOW
    ): Pair<Boolean, List<Long>> {
        val cutoff = nowMillis - windowMillis
        val inWindow = recentTimestamps.filter { it in cutoff..nowMillis }.sorted()
        return if (inWindow.size < maxCount) {
            true to (inWindow + nowMillis)
        } else {
            false to inWindow
        }
    }

    fun recordAndShouldRecover(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECOVERY_TIMESTAMPS, null).orEmpty()
        val existing = raw.split(",").mapNotNull { it.trim().toLongOrNull() }
        val (allowed, updated) = evaluate(existing, nowMillis)
        prefs.edit()
            .putString(KEY_RECOVERY_TIMESTAMPS, updated.joinToString(","))
            .apply()
        return allowed
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_RECOVERY_TIMESTAMPS)
            .apply()
    }
}

