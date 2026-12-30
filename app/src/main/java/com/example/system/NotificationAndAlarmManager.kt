package com.example.system

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.UserManager
import android.provider.AlarmClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalMemoStore
import com.example.data.model.MemoItem
import com.example.widget.DDLAppWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WeChatBannerMessage(
    val id: String,
    val senderTitle: String,
    val category: String,
    val title: String,
    val body: String,
    val timeLabel: String = "刚刚"
)

object DDLNotificationHelper {
    const val CHANNEL_ONGOING_ID = "campus_ddl_ongoing_channel"
    const val CHANNEL_ALARM_ID = "campus_ddl_alarm_channel"
    const val CHANNEL_WECHAT_POPUP_ID = "campus_ddl_heads_up_v4"
    private const val LEGACY_POPUP_CHANNEL_ID = "campus_wechat_message_popup_v3"
    const val EXTRA_BIND_MEMO_ID = "extra_bind_memo_id"
    const val EXTRA_OPEN_MEMO_ID = "extra_open_memo_id"
    internal const val ONGOING_NOTIFICATION_ID = 1001
    private const val DIGEST_NOTIFICATION_ID = 1002
    private const val ONGOING_COMPLETE_REQ_CODE = 10011
    private const val ONGOING_FOCUS_REQ_CODE = 10012
    private const val ONGOING_DELETE_REQ_CODE = 10013
    const val BRAND_NOTIFICATION_COLOR: Int = 0xFFE59A00.toInt()

    @Volatile
    private var cachedAppLargeIcon: Bitmap? = null

    fun getAppLargeIcon(context: Context): Bitmap? {
        cachedAppLargeIcon?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            val res = context.applicationContext.resources
            val targetSize = runCatching {
                res.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
            }.getOrDefault(128).coerceIn(96, 192)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(res, R.drawable.ic_launcher_foreground_art, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize >= targetSize * 2 &&
                bounds.outHeight / sampleSize >= targetSize * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeResource(res, R.drawable.ic_launcher_foreground_art, decodeOpts)
                ?: return@runCatching null
            val scaled = if (decoded.width != targetSize || decoded.height != targetSize) {
                Bitmap.createScaledBitmap(decoded, targetSize, targetSize, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            cachedAppLargeIcon = scaled
            scaled
        }.getOrNull()
    }

    private val _bannerEvents = MutableSharedFlow<WeChatBannerMessage>(extraBufferCapacity = 8)
    val bannerEvents: SharedFlow<WeChatBannerMessage> = _bannerEvents.asSharedFlow()

    fun emitInAppBanner(message: WeChatBannerMessage) {
        _bannerEvents.tryEmit(message)
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationId)
        } catch (_: Exception) {
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Clean up legacy DND-bypassing popup channel so normal reminders respect system DND
            runCatching { manager.deleteNotificationChannel(LEGACY_POPUP_CHANNEL_ID) }

            val ongoingChannel = NotificationChannel(
                CHANNEL_ONGOING_ID,
                context.getString(R.string.notification_channel_ongoing_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_ongoing_desc)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }

            val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val alarmAudioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM_ID,
                context.getString(R.string.notification_channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_alarm_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
                setSound(alarmSoundUri, alarmAudioAttrs)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val headsUpPopupChannel = NotificationChannel(
                CHANNEL_WECHAT_POPUP_ID,
                "备忘横幅弹窗提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "日程到达提醒时间时在屏幕顶部弹出清爽横幅通知（遵循系统勿扰模式）"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 90, 180)
                setSound(soundUri, audioAttrs)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            manager.createNotificationChannel(ongoingChannel)
            manager.createNotificationChannel(alarmChannel)
            manager.createNotificationChannel(headsUpPopupChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun updateOngoingDDLNotification(context: Context, memos: List<MemoItem>, forceShow: Boolean = false) {
        MemoTimeEngine.syncRequireManualCheckPreference(context)
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val manager = NotificationManagerCompat.from(context)
        val ongoingEnabled = context.getSharedPreferences(
            ReminderSchedulePolicy.THEME_PREFS_NAME,
            Context.MODE_PRIVATE
        ).getBoolean("pref_enable_ongoing_notification", true)
        if (!ongoingEnabled && !forceShow) {
            manager.cancel(ONGOING_NOTIFICATION_ID)
            DDLReminderGuardianWorker.cancelOngoingRecoveryWork(context)
            return
        }

        val now = System.currentTimeMillis()
        val ongoingContent = MemoTimeEngine.buildOngoingNotificationContent(memos, now)
        val topMemo = ongoingContent.topMemo

        if (topMemo == null && ongoingContent.totalPendingCount == 0 && !forceShow) {
            manager.cancel(ONGOING_NOTIFICATION_ID)
            return
        }

        val titleText = ongoingContent.titleText
        val subtitleText = ongoingContent.subtitleText
        val inboxStyle: NotificationCompat.InboxStyle? = if (topMemo != null && ongoingContent.inboxLines.isNotEmpty()) {
            NotificationCompat.InboxStyle().also { style ->
                style.setBigContentTitle(topMemo.title)
                ongoingContent.inboxLines.forEach { line ->
                    style.addLine(line)
                }
                ongoingContent.summaryText?.let { summary ->
                    style.setSummaryText(summary)
                }
            }
        } else {
            null
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (topMemo != null && topMemo.id.isNotBlank()) {
                putExtra(EXTRA_OPEN_MEMO_ID, topMemo.id)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_stat_campus_memo)
            .setColor(BRAND_NOTIFICATION_COLOR)
            .apply { getAppLargeIcon(context)?.let { setLargeIcon(it) } }
            .setContentTitle(titleText)
            .setContentText(subtitleText)
            .setShowWhen(false)
            .setOngoing(ongoingEnabled)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setDefaults(0)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)

        if (ongoingEnabled) {
            val deleteIntent = Intent(context, MemoAlarmReceiver::class.java).apply {
                action = MemoAlarmScheduler.ACTION_ONGOING_NOTIFICATION_DISMISSED
            }
            val deletePendingIntent = PendingIntent.getBroadcast(
                context,
                ONGOING_DELETE_REQ_CODE,
                deleteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setDeleteIntent(deletePendingIntent)
        }

        if (inboxStyle != null) {
            builder.setStyle(inboxStyle)
        }

        if (topMemo != null && topMemo.id.isNotBlank()) {
            // Quick Action 1: 标记完成 (marks top task complete & refreshes both ongoing notification and widget)
            val markCompleteIntent = Intent(context, MemoAlarmReceiver::class.java).apply {
                action = MemoAlarmScheduler.ACTION_MARK_COMPLETE
                putExtra("memo_id", topMemo.id)
                putExtra("memo_title", topMemo.title)
                putExtra("notification_id", -1)
                putExtra("occurrence_deadline_millis", topMemo.deadlineMillis)
            }
            val markCompletePendingIntent = PendingIntent.getBroadcast(
                context,
                ONGOING_COMPLETE_REQ_CODE,
                markCompleteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Quick Action 2: 开始专注 (opens Pomodoro tab and binds top task automatically)
            val startFocusIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(PomodoroForegroundService.EXTRA_OPEN_POMODORO_TAB, true)
                putExtra(EXTRA_BIND_MEMO_ID, topMemo.id)
            }
            val startFocusPendingIntent = PendingIntent.getActivity(
                context,
                ONGOING_FOCUS_REQ_CODE,
                startFocusIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder
                .addAction(
                    android.R.drawable.checkbox_on_background,
                    "标记完成",
                    markCompletePendingIntent
                )
                .addAction(
                    android.R.drawable.ic_media_play,
                    "开始专注",
                    startFocusPendingIntent
                )
        }

        val notification = builder.build()

        try {
            manager.notify(ONGOING_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w("DDLNotification", "Notification permission missing", e)
        }
    }

    /**
     * Triggers both an in-app top floating message banner AND a clean Android Heads-Up
     * system notification (with quick actions 「✓ 标记完成」 and 「⏰ 延后10分钟」).
     * Only explicit ALARM-mode reminders use the high-urgency alarm channel & full-screen intent;
     * standard notifications appear as clean heads-up banners without hijacking the screen or bypassing DND.
     */
    fun showAlarmTriggeredNotification(
        context: Context,
        memoId: String,
        title: String,
        category: String = "",
        content: String = "",
        deadlineMillis: Long = 0L,
        isAllDay: Boolean = false,
        startTimeMillis: Long = 0L,
        timeLabel: String = "刚刚",
        stageTargetMillis: Long = 0L,
        isSnooze: Boolean = false,
        tierLabel: String = "",
        isSystemAlarmStage: Boolean = false,
        reminderMode: String = "NOTIFICATION"
    ) {
        val isExplicitAlarm = reminderMode == "ALARM"
        val rawCountdownLine = MemoTimeEngine.formatTriggeredAlarmBody(
            isAllDay = isAllDay,
            startTimeMillis = startTimeMillis,
            deadlineMillis = deadlineMillis,
            content = content,
            stageTargetMillis = stageTargetMillis,
            isSnooze = isSnooze
        )
        // Avoid redundant prefixes like "「提前 5分钟」18:00 开始（还有 5分钟开始）"
        val normalizedTier = tierLabel.trim()
        val tierCoreToken = normalizedTier.removePrefix("提前").trim()
        val isTierRedundant = normalizedTier.isBlank() ||
            (tierCoreToken.isNotEmpty() && rawCountdownLine.contains(tierCoreToken)) ||
            (normalizedTier.contains("准时") && (rawCountdownLine.contains("已开始") || rawCountdownLine.contains("已到截止")))

        val countdownLine = when {
            isExplicitAlarm && !isTierRedundant -> "闹钟提醒 · $normalizedTier · $rawCountdownLine"
            isExplicitAlarm -> "闹钟提醒 · $rawCountdownLine"
            !isTierRedundant -> "「$normalizedTier」$rawCountdownLine"
            else -> rawCountdownLine
        }

        // 1. Emit in-app top floating popup banner immediately
        emitInAppBanner(
            WeChatBannerMessage(
                id = memoId,
                senderTitle = title,
                category = category,
                title = title,
                body = countdownLine,
                timeLabel = timeLabel
            )
        )

        // 2. Post clean system Heads-Up notification on the appropriate channel
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val notificationId = memoId.hashCode()
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (memoId.isNotBlank()) {
                putExtra(EXTRA_OPEN_MEMO_ID, memoId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Quick Action 1: 推迟 30 分钟 (Postpone reminder/deadline by 30 minutes without opening the app)
        val snoozeIntent = Intent(context, MemoAlarmReceiver::class.java).apply {
            action = MemoAlarmScheduler.ACTION_SNOOZE_30M
            putExtra("memo_id", memoId)
            putExtra("memo_title", title)
            putExtra("memo_category", category)
            putExtra("memo_content", content)
            putExtra("deadline_millis", deadlineMillis)
            putExtra("is_all_day", isAllDay)
            putExtra("start_time_millis", startTimeMillis)
            putExtra("reminder_mode", reminderMode)
            putExtra("notification_id", notificationId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 31 + 102,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Quick Action 2: 标为完成 (Mark Complete without opening the app)
        val markCompleteIntent = Intent(context, MemoAlarmReceiver::class.java).apply {
            action = MemoAlarmScheduler.ACTION_MARK_COMPLETE
            putExtra("memo_id", memoId)
            putExtra("memo_title", title)
            putExtra("notification_id", notificationId)
            putExtra("occurrence_deadline_millis", deadlineMillis)
        }
        val markCompletePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 31 + 101,
            markCompleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val trimmedNote = content.trim().replace("\n", " ").take(80)
        val expandedBody = if (trimmedNote.isNotEmpty() && !countdownLine.contains(trimmedNote)) {
            "$countdownLine\n$trimmedNote"
        } else {
            countdownLine
        }

        val bypassesDnd = isExplicitAlarm || isSystemAlarmStage
        val silentByDnd = !bypassesDnd && ReminderSchedulePolicy.isCurrentlyInDnd(context)

        val targetChannelId = if (isExplicitAlarm) CHANNEL_ALARM_ID else CHANNEL_WECHAT_POPUP_ID
        val builder = NotificationCompat.Builder(context, targetChannelId)
            .setSmallIcon(R.drawable.ic_stat_campus_memo)
            .setColor(BRAND_NOTIFICATION_COLOR)
            .apply { getAppLargeIcon(context)?.let { setLargeIcon(it) } }
            .setContentTitle(title)
            .setContentText(countdownLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(
                when {
                    isExplicitAlarm -> NotificationCompat.PRIORITY_MAX
                    silentByDnd -> NotificationCompat.PRIORITY_DEFAULT
                    else -> NotificationCompat.PRIORITY_HIGH
                }
            )
            .setCategory(if (isExplicitAlarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(if (silentByDnd) 0 else NotificationCompat.DEFAULT_ALL)
            .setSilent(silentByDnd)
            .setOnlyAlertOnce(silentByDnd)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_lock_idle_alarm,
                "推迟 30 分钟",
                snoozePendingIntent
            )
            .addAction(
                android.R.drawable.checkbox_on_background,
                "标为完成",
                markCompletePendingIntent
            )

        if (category.isNotBlank()) {
            builder.setSubText(category)
        }

        // Only explicit ALARM-mode reminders request full-screen alert behavior on lockscreen
        if (isExplicitAlarm) {
            val sysNotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val allowFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                sysNotificationManager?.canUseFullScreenIntent() == true
            } else {
                true
            }
            if (allowFullScreen) {
                builder.setFullScreenIntent(pendingIntent, true)
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            Log.w("DDLNotification", "Cannot post reminder notification", e)
        }
    }

    fun showDailyDigestNotification(
        context: Context,
        digestTitle: String,
        items: List<MemoItem>,
        scopeLabel: String = "未来 72 小时内",
        nowMillis: Long = System.currentTimeMillis()
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return
        val topMemo = items.firstOrNull() ?: return

        val topTime = MemoTimeEngine.formatNotificationCompactTime(topMemo, nowMillis)
        val collapsedBody = "最近一项：$topTime ${topMemo.title}"

        val inboxStyle = NotificationCompat.InboxStyle().also { style ->
            style.setBigContentTitle(digestTitle)
            style.addLine("统计范围：$scopeLabel")
            items.take(4).forEach { item ->
                style.addLine(MemoTimeEngine.formatOngoingInboxLine(item, nowMillis))
            }
            style.setSummaryText("统计范围：$scopeLabel · 共 ${items.size} 项")
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            DIGEST_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silentByDnd = ReminderSchedulePolicy.isCurrentlyInDnd(context, nowMillis)
        val notification = NotificationCompat.Builder(context, CHANNEL_WECHAT_POPUP_ID)
            .setSmallIcon(R.drawable.ic_stat_campus_memo)
            .setColor(BRAND_NOTIFICATION_COLOR)
            .apply { getAppLargeIcon(context)?.let { setLargeIcon(it) } }
            .setContentTitle(digestTitle)
            .setContentText(collapsedBody)
            .setStyle(inboxStyle)
            .setPriority(if (silentByDnd) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(if (silentByDnd) 0 else NotificationCompat.DEFAULT_ALL)
            .setSilent(silentByDnd)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(DIGEST_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w("DDLNotification", "Cannot post daily digest notification", e)
        }
    }

    fun showDailyDigestNotification(
        context: Context,
        digestTitle: String,
        topMemo: MemoItem,
        totalCount: Int
    ) {
        showDailyDigestNotification(
            context = context,
            digestTitle = digestTitle,
            items = listOf(topMemo),
            scopeLabel = if (totalCount > 1) "近期共 $totalCount 项" else "今明两日"
        )
    }

    fun formatCountdownText(deadlineMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = deadlineMillis - nowMillis
        if (diff <= 0L) {
            val overdueMillis = -diff
            val overdueDays = overdueMillis / (1000L * 60 * 60 * 24)
            val overdueHours = (overdueMillis % (1000L * 60 * 60 * 24)) / (1000L * 60 * 60)
            val overdueMinutes = (overdueMillis % (1000L * 60 * 60)) / (1000L * 60)
            return when {
                overdueDays > 0 -> "已超时 ${overdueDays} 天 ${overdueHours} 小时"
                overdueHours > 0 -> if (overdueMinutes > 0) {
                    "已超时 ${overdueHours} 小时 ${overdueMinutes} 分钟"
                } else {
                    "已超时 ${overdueHours} 小时"
                }
                else -> "已超时 ${overdueMinutes.coerceAtLeast(1)} 分钟"
            }
        }
        val days = diff / (1000L * 60 * 60 * 24)
        val hours = (diff % (1000L * 60 * 60 * 24)) / (1000L * 60 * 60)
        val minutes = (diff % (1000L * 60 * 60)) / (1000L * 60)
        return when {
            days > 0 -> "剩 ${days} 天 ${hours} 小时"
            hours > 0 -> "剩 ${hours} 小时 ${minutes} 分钟"
            else -> "剩 ${minutes.coerceAtLeast(1)} 分钟"
        }
    }
}

data class ScheduledReminderStage(
    val triggerMillis: Long,
    val offsetMinutes: Int,
    val tierLabel: String,
    val useSystemAlarmClock: Boolean,
    val isSmartGradient: Boolean
)

data class AlarmRescheduleSummary(
    val scheduledMemoCount: Int,
    val scheduledStageCount: Int,
    val systemAlarmStageCount: Int,
    val nextTriggerMillis: Long?
)

object MemoAlarmScheduler {
    const val ACTION_MEMO_ALARM = "com.aistudio.campusddl.ACTION_MEMO_ALARM"
    const val ACTION_DAILY_PULSE = "com.aistudio.campusddl.ACTION_DAILY_PULSE"
    const val ACTION_MARK_COMPLETE = "com.aistudio.campusddl.ACTION_MARK_COMPLETE"
    const val ACTION_SNOOZE_30M = "com.aistudio.campusddl.ACTION_SNOOZE_30M"
    const val ACTION_SNOOZE_10M = "com.aistudio.campusddl.ACTION_SNOOZE_10M"
    const val ACTION_ONGOING_NOTIFICATION_DISMISSED = "com.aistudio.campusddl.ACTION_ONGOING_NOTIFICATION_DISMISSED"
    val ONGOING_REFRESH_PULSE_SLOTS: List<Pair<Int, Int>> = listOf(
        0 to 2,
        7 to 5,
        12 to 30,
        18 to 30
    )
    private const val DAILY_PULSE_REQUEST_CODE = 77001
    private const val MAX_CONTINUOUS_STAGES = 16
    const val SNOOZE_STAGE_INDEX = 99
    private val STANDARD_CASCADE_MINUTES = listOf(1440, 60, 30, 15, 5, 0)

    /**
     * Computes the postponed memo state for a notification snooze action:
     * - Sets next reminderMillis = nowMillis + delayMinutes.
     * - For timed tasks whose deadline is already due/overdue or within the snooze window,
     *   also shifts deadlineMillis forward by delayMinutes so Home/Widget reflect the delay
     *   without corrupting distant future exam deadlines.
     */
    fun computeSnoozedMemo(
        memo: MemoItem,
        delayMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): MemoItem {
        val delayMs = delayMinutes.coerceAtLeast(1) * 60_000L
        val nextReminderMs = nowMillis + delayMs
        if (memo.isAllDay || memo.deadlineMillis <= 0L) {
            return memo.copy(reminderMillis = nextReminderMs)
        }
        val shouldShiftDeadline = memo.deadlineMillis <= nextReminderMs
        val newDeadline = if (shouldShiftDeadline) {
            maxOf(nowMillis, memo.deadlineMillis) + delayMs
        } else {
            memo.deadlineMillis
        }
        val newStart = if (memo.startTimeMillis > 0L && memo.startTimeMillis >= newDeadline) {
            (newDeadline - 30 * 60_000L).coerceAtLeast(0L)
        } else {
            memo.startTimeMillis
        }
        return memo.copy(
            startTimeMillis = newStart,
            deadlineMillis = newDeadline,
            reminderMillis = nextReminderMs
        )
    }

    /**
     * Computes the next upcoming daily auto-wake pulse timestamp:
     * - 00:05: midnight rollover for recurring tasks, ongoing notification bar & widget refresh
     * - User-configured morning digest slot (default 07:30)
     * - User-configured evening review slot (default 20:30)
     * - Optional extra slots (e.g. DND end time so deferred digests wake up right after quiet hours)
     */
    fun computeNextDailyPulseMillis(
        nowMillis: Long = System.currentTimeMillis(),
        morningHour: Int = 7,
        morningMinute: Int = 30,
        eveningHour: Int = 20,
        eveningMinute: Int = 30,
        extraSlots: List<Pair<Int, Int>> = emptyList()
    ): Long {
        val minTrigger = nowMillis + 60_000L
        val slotHoursMinutes = buildList {
            add(0 to 5)
            add(morningHour.coerceIn(0, 23) to morningMinute.coerceIn(0, 59))
            add(eveningHour.coerceIn(0, 23) to eveningMinute.coerceIn(0, 59))
            extraSlots.forEach { (h, m) ->
                add(h.coerceIn(0, 23) to m.coerceIn(0, 59))
            }
        }.distinct()
        val candidates = mutableListOf<Long>()
        for (dayOffset in 0..1) {
            for ((hour, minute) in slotHoursMinutes) {
                val cal = java.util.Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(java.util.Calendar.DAY_OF_YEAR, dayOffset)
                    set(java.util.Calendar.HOUR_OF_DAY, hour)
                    set(java.util.Calendar.MINUTE, minute)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis > minTrigger) {
                    candidates.add(cal.timeInMillis)
                }
            }
        }
        return candidates.minOrNull() ?: (nowMillis + 6 * 3600_000L)
    }

    /**
     * Ensures the next daily auto-wake pulse alarm (00:05 + configured morning/evening digest slots)
     * is registered with AlarmManager. Cancels any prior pending daily pulse before scheduling so
     * updated user digest times take effect immediately.
     */
    fun scheduleNextDailyPulse(context: Context) {
        try {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val prefs = appCtx.getSharedPreferences(ReminderSchedulePolicy.THEME_PREFS_NAME, Context.MODE_PRIVATE)
            val appPrefs = com.example.ui.settings.AppPreferencesState.load(prefs)
            val extraSlots = buildList {
                if (appPrefs.dndEnabled) {
                    add(appPrefs.dndEndHour to appPrefs.dndEndMinute)
                }
                if (appPrefs.enableOngoingNotification) {
                    addAll(ONGOING_REFRESH_PULSE_SLOTS)
                }
            }
            val targetMillis = computeNextDailyPulseMillis(
                morningHour = appPrefs.morningDigestHour,
                morningMinute = appPrefs.morningDigestMinute,
                eveningHour = appPrefs.eveningDigestHour,
                eveningMinute = appPrefs.eveningDigestMinute,
                extraSlots = extraSlots
            )
            val intent = Intent(appCtx, MemoAlarmReceiver::class.java).apply {
                action = ACTION_DAILY_PULSE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appCtx,
                DAILY_PULSE_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
            setExactOrFallbackAlarm(alarmManager, targetMillis, pendingIntent)
        } catch (e: Exception) {
            Log.w("MemoAlarmScheduler", "Unable to schedule daily auto-wake pulse", e)
        }
    }

    /**
     * Computes the cascading notification lead-time offsets (in minutes before deadline;
     * negative values represent post-deadline follow-up minutes after the deadline)
     * when "持续通知" (NOTIFICATION_CONTINUOUS) is selected:
     * - 1440m (1天前) -> [1440, 60, 30, 15, 5, 0]
     * - 60m (1小时前) -> [60, 30, 15, 5, 0]
     * - 30m (30分钟前) -> [30, 15, 5, 0]
     * - 15m (15分钟前) -> [15, 5, 0]
     * - 5m (5分钟前) -> [5, 1, 0]
     * - 0m (准时提醒) -> [0, -5, -15] (准时、超时5分钟、超时15分钟追缴提醒)
     */
    fun getContinuousOffsetsMinutes(selectedOffsetMinutes: Int): List<Int> {
        if (selectedOffsetMinutes < 0) return emptyList()
        if (selectedOffsetMinutes == 0) return listOf(0, -5, -15)
        if (selectedOffsetMinutes <= 5) {
            return listOf(selectedOffsetMinutes, 1, 0).distinct().sortedDescending()
        }
        val stages = mutableListOf(selectedOffsetMinutes)
        STANDARD_CASCADE_MINUTES.forEach { milestone ->
            if (milestone < selectedOffsetMinutes && milestone !in stages) {
                stages.add(milestone)
            }
        }
        return stages.sortedDescending()
    }

    fun formatOffsetLabel(minutes: Int): String =
        SmartDdlReminderConfig.formatOffsetLabel(minutes, withPrefix = false)

    fun formatContinuousScheduleSummary(selectedOffsetMinutes: Int): String {
        val offsets = getContinuousOffsetsMinutes(selectedOffsetMinutes)
        if (offsets.isEmpty()) return "不提醒"
        return offsets.joinToString("、") { formatOffsetLabel(it) }
    }

    private fun stageRequestCode(memoId: String, stageIndex: Int): Int {
        return if (stageIndex == 0) {
            memoId.hashCode()
        } else {
            memoId.hashCode() * 31 + stageIndex
        }
    }

    fun rescheduleAllActiveReminders(context: Context, memos: List<MemoItem>) {
        rescheduleAllActiveRemindersWithStats(context, memos)
    }

    fun rescheduleAllActiveRemindersWithStats(
        context: Context,
        memos: List<MemoItem>
    ): AlarmRescheduleSummary {
        val smartConfig = SmartDdlReminderConfig.load(context)
        var scheduledMemos = 0
        var totalStages = 0
        var systemAlarmStages = 0
        var earliestNext: Long? = null

        memos.forEach { memo ->
            if (memo.isCompleted || memo.reminderOffsetMinutes < 0) {
                cancelReminder(context, memo.id)
            } else {
                val registered = scheduleReminderInternal(context, memo, smartConfig)
                if (registered.isNotEmpty()) {
                    scheduledMemos++
                    totalStages += registered.size
                    systemAlarmStages += registered.count { it.useSystemAlarmClock }
                    val minTs = registered.first().triggerMillis
                    if (earliestNext == null || minTs < earliestNext!!) {
                        earliestNext = minTs
                    }
                }
            }
        }

        return AlarmRescheduleSummary(
            scheduledMemoCount = scheduledMemos,
            scheduledStageCount = totalStages,
            systemAlarmStageCount = systemAlarmStages,
            nextTriggerMillis = earliestNext
        )
    }

    /**
     * Computes all chronological reminder stage timestamps for a memo.
     * When reminderMode == "NOTIFICATION_CONTINUOUS":
     * - If "准时提醒" (offset == 0) and memo has start & deadline (range >= 2min):
     *   generates [start, 50%, 75%, deadline] (plus [deadline+5m, deadline+15m] for one-time memos)
     * - Otherwise uses cascading offsets before anchor plus deadline follow-up.
     */
    fun computeContinuousTriggerTimes(memo: MemoItem): List<Long> {
        val anchorMillis = MemoTimeEngine.computeReminderAnchorMillis(
            isAllDay = memo.isAllDay,
            startTimeMillis = memo.startTimeMillis,
            deadlineMillis = memo.deadlineMillis
        )
        if (anchorMillis <= 0L || memo.reminderOffsetMinutes < 0) return emptyList()

        if (memo.reminderMode != "NOTIFICATION_CONTINUOUS") {
            val primary = MemoTimeEngine.computePrimaryReminderMillis(
                isAllDay = memo.isAllDay,
                startTimeMillis = memo.startTimeMillis,
                deadlineMillis = memo.deadlineMillis,
                reminderOffsetMinutes = memo.reminderOffsetMinutes
            ).takeIf { it > 0L } ?: memo.reminderMillis
            return if (primary > 0L) listOf(primary) else emptyList()
        }

        val isRecurring = MemoTimeEngine.isRecurring(memo)
        val suppressOverdueFollowUp = isRecurring && !MemoTimeEngine.requireManualCheckForDaily

        // Special case: 准时提醒 (reminderOffsetMinutes == 0) for timed task with start and deadline
        if (memo.reminderOffsetMinutes == 0 &&
            !memo.isAllDay &&
            memo.startTimeMillis in 1 until memo.deadlineMillis
        ) {
            val startMs = memo.startTimeMillis
            val endMs = memo.deadlineMillis
            val totalSpan = endMs - startMs
            val stages = mutableListOf<Long>()
            stages.add(startMs)

            if (totalSpan >= 2 * 60_000L) {
                val t50 = startMs + (totalSpan * 0.50).toLong()
                val t75 = startMs + (totalSpan * 0.75).toLong()
                if (t50 - startMs >= 60_000L && t75 - t50 >= 60_000L && endMs - t75 >= 60_000L) {
                    stages.add(t50)
                    stages.add(t75)
                } else if (t50 - startMs >= 60_000L && endMs - t50 >= 60_000L) {
                    stages.add(t50)
                }
            }

            stages.add(endMs)
            if (!suppressOverdueFollowUp) {
                stages.add(endMs + 5 * 60_000L)
                stages.add(endMs + 15 * 60_000L)
            }
            return stages.distinct().sorted()
        }

        // Standard continuous cascade
        val rawOffsets = getContinuousOffsetsMinutes(memo.reminderOffsetMinutes)
        val offsets = if (suppressOverdueFollowUp) rawOffsets.filter { it >= 0 } else rawOffsets
        val preStartOrAnchorStages = offsets.map { mins ->
            anchorMillis - mins * 60_000L
        }
        val deadlineFollowUpStages = if (!memo.isAllDay &&
            memo.deadlineMillis > anchorMillis + 10 * 60_000L
        ) {
            listOf(memo.deadlineMillis - 5 * 60_000L, memo.deadlineMillis)
        } else {
            emptyList()
        }
        return (preStartOrAnchorStages + deadlineFollowUpStages).distinct().sorted()
    }

    /**
     * Merges a memo's own configured reminder stage(s) with the user's global
     * multi-tier DDL reminder gradient (days/hours/minutes) and resolves whether
     * each stage should be registered as an Android system AlarmClock.
     */
    fun computeEffectiveStages(
        memo: MemoItem,
        smartConfig: SmartDdlReminderConfig?
    ): List<ScheduledReminderStage> {
        if (memo.isCompleted || memo.reminderOffsetMinutes < 0) return emptyList()

        val effectiveDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
            .takeIf { it > 0L }
            ?: MemoTimeEngine.computeReminderAnchorMillis(
                isAllDay = memo.isAllDay,
                startTimeMillis = memo.startTimeMillis,
                deadlineMillis = memo.deadlineMillis
            )
        if (effectiveDeadline <= 0L) return emptyList()

        val rawStages = mutableListOf<ScheduledReminderStage>()

        // 1. Memo's own primary / continuous reminder stages
        val baseTimes = computeContinuousTriggerTimes(memo)
        baseTimes.forEach { triggerMs ->
            val approxOffsetMin = ((effectiveDeadline - triggerMs) / 60_000L).toInt()
            val useAlarm = smartConfig?.shouldUseSystemAlarmClock(memo, approxOffsetMin)
                ?: (memo.reminderMode == "ALARM")
            val label = if (memo.reminderMode == "NOTIFICATION_CONTINUOUS") {
                ""
            } else {
                SmartDdlReminderConfig.formatOffsetLabel(memo.reminderOffsetMinutes, withPrefix = true)
            }
            rawStages.add(
                ScheduledReminderStage(
                    triggerMillis = triggerMs,
                    offsetMinutes = approxOffsetMin,
                    tierLabel = label,
                    useSystemAlarmClock = useAlarm,
                    isSmartGradient = false
                )
            )
        }

        // 2. Global multi-tier DDL smart reminder gradient (days / hours / minutes)
        //    For All-Day memos, anchor day-level tiers (>= 1 day) to 09:00 AM instead of 23:59:59
        //    so All-Day tasks NEVER blast midnight alarms at 23:29 or 23:59!
        if (smartConfig != null && smartConfig.appliesTo(memo)) {
            val gradientAnchor = if (memo.isAllDay) {
                MemoTimeEngine.computeReminderAnchorMillis(
                    isAllDay = true,
                    startTimeMillis = memo.startTimeMillis,
                    deadlineMillis = memo.deadlineMillis
                )
            } else {
                effectiveDeadline
            }
            smartConfig.normalized().tiersMinutes.forEach { tierMinutes ->
                if (memo.isAllDay && tierMinutes < 1440) {
                    return@forEach
                }
                val triggerMs = gradientAnchor - tierMinutes * 60_000L
                if (triggerMs > 0L) {
                    rawStages.add(
                        ScheduledReminderStage(
                            triggerMillis = triggerMs,
                            offsetMinutes = tierMinutes,
                            tierLabel = SmartDdlReminderConfig.formatOffsetLabel(tierMinutes, withPrefix = true),
                            useSystemAlarmClock = smartConfig.shouldUseSystemAlarmClock(memo, tierMinutes),
                            isSmartGradient = true
                        )
                    )
                }
            }
        }

        if (rawStages.isEmpty()) return emptyList()

        // 3. Sort chronologically and deduplicate stages within 60 seconds,
        //    preserving system-alarm priority and explicit gradient labels.
        val sorted = rawStages.sortedBy { it.triggerMillis }
        val merged = mutableListOf<ScheduledReminderStage>()
        for (stage in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null && kotlin.math.abs(stage.triggerMillis - prev.triggerMillis) < 60_000L) {
                merged[merged.lastIndex] = prev.copy(
                    useSystemAlarmClock = prev.useSystemAlarmClock || stage.useSystemAlarmClock,
                    tierLabel = if (stage.isSmartGradient && stage.tierLabel.isNotBlank()) {
                        stage.tierLabel
                    } else {
                        prev.tierLabel.ifBlank { stage.tierLabel }
                    },
                    isSmartGradient = prev.isSmartGradient || stage.isSmartGradient
                )
            } else {
                merged.add(stage)
            }
        }
        return merged
    }

    fun scheduleReminder(context: Context, rawMemo: MemoItem) {
        val smartConfig = SmartDdlReminderConfig.load(context)
        scheduleReminderInternal(context, rawMemo, smartConfig)
    }

    private fun scheduleReminderInternal(
        context: Context,
        rawMemo: MemoItem,
        smartConfig: SmartDdlReminderConfig
    ): List<ScheduledReminderStage> {
        MemoTimeEngine.syncRequireManualCheckPreference(context)
        val memo = MemoTimeEngine.normalizeMemoBounds(rawMemo)
        cancelReminder(context, memo.id)
        if (memo.isCompleted || memo.reminderOffsetMinutes < 0) return emptyList()

        val now = System.currentTimeMillis()
        DDLReminderGuardianWorker.markMemoScheduled(context, memo.id, now)
        var targetMemo = memo
        var futureStages = computeEffectiveStages(targetMemo, smartConfig).filter { it.triggerMillis > now }

        // If all reminder stages for the current cycle of a recurring memo have already passed,
        // automatically pre-schedule the next cycle's reminder stages so recurring alarms never break.
        if (futureStages.isEmpty() && MemoTimeEngine.isRecurring(targetMemo)) {
            targetMemo = MemoTimeEngine.advanceMemoToNextCycle(targetMemo, now)
            futureStages = computeEffectiveStages(targetMemo, smartConfig).filter { it.triggerMillis > now }
        }

        if (futureStages.isEmpty()) return emptyList()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val boundedStages = futureStages.take(MAX_CONTINUOUS_STAGES)
        boundedStages.forEachIndexed { index, stage ->
            val intent = Intent(context, MemoAlarmReceiver::class.java).apply {
                action = ACTION_MEMO_ALARM
                putExtra("memo_id", targetMemo.id)
                putExtra("memo_title", targetMemo.title)
                putExtra("memo_category", targetMemo.category)
                putExtra("memo_content", targetMemo.plainContent.take(150))
                putExtra("deadline_millis", targetMemo.deadlineMillis)
                putExtra("is_all_day", targetMemo.isAllDay)
                putExtra("start_time_millis", targetMemo.startTimeMillis)
                putExtra("reminder_mode", targetMemo.reminderMode)
                putExtra("reminder_stage_index", index)
                putExtra("stage_target_millis", stage.triggerMillis)
                putExtra("tier_label", stage.tierLabel)
                putExtra("is_system_alarm_stage", stage.useSystemAlarmClock)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                stageRequestCode(targetMemo.id, index),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (stage.useSystemAlarmClock) {
                setSystemAlarmClockOrFallback(
                    context = context,
                    alarmManager = alarmManager,
                    targetMillis = stage.triggerMillis,
                    pendingIntent = pendingIntent,
                    requestCode = stageRequestCode(targetMemo.id, index)
                )
            } else {
                setExactOrFallbackAlarm(alarmManager, stage.triggerMillis, pendingIntent)
            }
        }
        return boundedStages
    }

    fun scheduleSnoozeReminder(
        context: Context,
        memoId: String,
        title: String,
        category: String,
        content: String,
        deadlineMillis: Long,
        isAllDay: Boolean = false,
        startTimeMillis: Long = 0L,
        reminderMode: String = "NOTIFICATION",
        delayMinutes: Int = 10
    ) {
        val targetMillis = System.currentTimeMillis() + delayMinutes * 60_000L
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, MemoAlarmReceiver::class.java).apply {
            action = ACTION_MEMO_ALARM
            putExtra("memo_id", memoId)
            putExtra("memo_title", title)
            putExtra("memo_category", category)
            putExtra("memo_content", content.take(150))
            putExtra("deadline_millis", deadlineMillis)
            putExtra("is_all_day", isAllDay)
            putExtra("start_time_millis", startTimeMillis)
            putExtra("reminder_mode", reminderMode)
            putExtra("reminder_stage_index", SNOOZE_STAGE_INDEX)
            putExtra("stage_target_millis", targetMillis)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            stageRequestCode(memoId, SNOOZE_STAGE_INDEX),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setExactOrFallbackAlarm(alarmManager, targetMillis, pendingIntent)
    }

    /**
     * Registers a system-level AlarmClock via AlarmManager.setAlarmClock().
     * This surfaces the alarm in Android's system status bar / lockscreen, penetrates Doze mode,
     * and wakes the device precisely at the scheduled DDL tier time.
     */
    private fun setSystemAlarmClockOrFallback(
        context: Context,
        alarmManager: AlarmManager,
        targetMillis: Long,
        pendingIntent: PendingIntent,
        requestCode: Int
    ) {
        try {
            val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canScheduleExact) {
                val showIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPendingIntent = PendingIntent.getActivity(
                    context,
                    requestCode,
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val clockInfo = AlarmManager.AlarmClockInfo(targetMillis, showPendingIntent)
                alarmManager.setAlarmClock(clockInfo, pendingIntent)
            } else {
                setExactOrFallbackAlarm(alarmManager, targetMillis, pendingIntent)
            }
        } catch (e: SecurityException) {
            Log.w("MemoAlarmScheduler", "setAlarmClock denied, falling back to standard alarm", e)
            setExactOrFallbackAlarm(alarmManager, targetMillis, pendingIntent)
        }
    }

    private fun setExactOrFallbackAlarm(
        alarmManager: AlarmManager,
        targetMillis: Long,
        pendingIntent: PendingIntent
    ) {
        try {
            val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canScheduleExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    targetMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    targetMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            Log.w("MemoAlarmScheduler", "Fallback to non-exact alarm", e)
            alarmManager.set(AlarmManager.RTC_WAKEUP, targetMillis, pendingIntent)
        }
    }

    fun cancelReminder(context: Context, memoId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val allStageIndices = (0 until MAX_CONTINUOUS_STAGES).toList() + SNOOZE_STAGE_INDEX
        for (stageIndex in allStageIndices) {
            val intent = Intent(context, MemoAlarmReceiver::class.java).apply {
                action = ACTION_MEMO_ALARM
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                stageRequestCode(memoId, stageIndex),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pendingIntent)
        }
    }

    /**
     * Reads Android's currently active next system AlarmClock trigger timestamp (if any).
     */
    fun getNextSystemAlarmMillis(context: Context): Long? {
        return try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.nextAlarmClock?.triggerTime?.takeIf { it > 0L }
        } catch (e: Exception) {
            Log.w("MemoAlarmScheduler", "Unable to query nextAlarmClock", e)
            null
        }
    }

    /**
     * Finds the nearest upcoming reminder stage across all active memos using the current smart gradient.
     */
    fun findNextUpcomingDdlStage(
        context: Context,
        memos: List<MemoItem>
    ): Pair<MemoItem, ScheduledReminderStage>? {
        val smartConfig = SmartDdlReminderConfig.load(context)
        val now = System.currentTimeMillis()
        return memos.asSequence()
            .filter { !it.isCompleted && it.reminderOffsetMinutes >= 0 }
            .mapNotNull { memo ->
                val normalized = MemoTimeEngine.normalizeMemoBounds(memo)
                val nextStage = computeEffectiveStages(normalized, smartConfig)
                    .firstOrNull { it.triggerMillis > now }
                if (nextStage != null) normalized to nextStage else null
            }
            .minByOrNull { it.second.triggerMillis }
    }

    /**
     * One-tap sync of the nearest upcoming DDL reminder stage into the phone's native System Clock app.
     */
    fun syncNextUpcomingDdlToNativeClock(
        context: Context,
        memos: List<MemoItem>,
        skipUi: Boolean = false
    ): Pair<MemoItem, ScheduledReminderStage>? {
        val nearest = findNextUpcomingDdlStage(context, memos) ?: return null
        val (memo, stage) = nearest
        val label = if (stage.tierLabel.isNotBlank()) {
            "${memo.title} · ${stage.tierLabel}"
        } else {
            memo.title
        }
        val launched = openSystemClockAlarm(
            context = context,
            title = label,
            triggerMillis = stage.triggerMillis,
            skipUi = skipUi
        )
        return if (launched) nearest else null
    }

    /**
     * Syncs an alarm to the phone's native system Clock app via AlarmClock.ACTION_SET_ALARM.
     */
    fun openSystemClockAlarm(
        context: Context,
        title: String,
        triggerMillis: Long,
        skipUi: Boolean = true
    ): Boolean {
        val now = System.currentTimeMillis()
        val effectiveMs = if (triggerMillis > 0L) triggerMillis else now + 3600_000L
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = effectiveMs
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_MESSAGE, title)
            putExtra(AlarmClock.EXTRA_HOUR, cal.get(java.util.Calendar.HOUR_OF_DAY))
            putExtra(AlarmClock.EXTRA_MINUTES, cal.get(java.util.Calendar.MINUTE))
            putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
            val diffMillis = effectiveMs - now
            if (diffMillis in (24 * 3600_000L)..(7 * 24 * 3600_000L)) {
                putExtra(AlarmClock.EXTRA_DAYS, arrayListOf(cal.get(java.util.Calendar.DAY_OF_WEEK)))
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w("MemoAlarmScheduler", "Unable to launch system clock alarm", e)
            false
        }
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "未设置"
        val sdf = SimpleDateFormat("MM 月 dd 日 HH:mm", Locale.CHINA)
        return sdf.format(Date(millis))
    }
}

internal data class RecurringCompletionResolution(
    val updatedMemo: MemoItem,
    val wasAlreadyRolled: Boolean,
    val shouldRecordTodayLedger: Boolean
)

class MemoAlarmReceiver : BroadcastReceiver() {
    companion object {
        /**
         * Resolves a notification/widget "Mark Complete" click for a recurring memo without
         * double-advancing when [ACTION_MEMO_ALARM] or the daily pulse already auto-rolled the
         * memo to the next cycle, while ensuring today's completion ledger still increments +1.
         */
        internal fun resolveRecurringNotificationCompletion(
            targetMemo: MemoItem,
            occurrenceDeadlineMillis: Long,
            nowMillis: Long
        ): RecurringCompletionResolution {
            val currentDeadline = MemoTimeEngine.effectiveDeadlineMillis(targetMemo)
            val wasAlreadyRolled = occurrenceDeadlineMillis > 0L && currentDeadline > occurrenceDeadlineMillis
            val occurrenceWasToday = occurrenceDeadlineMillis > 0L &&
                MemoTimeEngine.normalizeToStartOfDay(occurrenceDeadlineMillis) ==
                MemoTimeEngine.normalizeToStartOfDay(nowMillis)
            val shouldRecordToday = occurrenceWasToday || MemoTimeEngine.isMemoOnDay(targetMemo, nowMillis)
            val updatedMemo = if (wasAlreadyRolled) {
                targetMemo
            } else {
                val anchorMillis = if (occurrenceDeadlineMillis > 0L) {
                    maxOf(nowMillis, occurrenceDeadlineMillis)
                } else {
                    nowMillis
                }
                MemoTimeEngine.advanceMemoToNextCycle(targetMemo, anchorMillis)
            }
            return RecurringCompletionResolution(
                updatedMemo = updatedMemo,
                wasAlreadyRolled = wasAlreadyRolled,
                shouldRecordTodayLedger = shouldRecordToday
            )
        }
    }
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        // Avoid touching Credential-Encrypted Room/SharedPreferences before device unlock
        val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager != null && !userManager.isUserUnlocked) {
            Log.i("MemoAlarmReceiver", "User storage still locked; deferring $action until USER_UNLOCKED")
            return
        }

        MemoTimeEngine.syncRequireManualCheckPreference(context)
        when (action) {
            MemoAlarmScheduler.ACTION_MEMO_ALARM -> {
                val memoId = intent.getStringExtra("memo_id") ?: "default_id"
                val fallbackTitle = intent.getStringExtra("memo_title") ?: "备忘提醒"
                val fallbackCategory = intent.getStringExtra("memo_category") ?: ""
                val fallbackContent = intent.getStringExtra("memo_content") ?: ""
                val intentDeadlineMillis = intent.getLongExtra("deadline_millis", 0L)
                val fallbackIsAllDay = intent.getBooleanExtra("is_all_day", false)
                val fallbackStartMillis = intent.getLongExtra("start_time_millis", 0L)
                val fallbackMode = intent.getStringExtra("reminder_mode") ?: "NOTIFICATION"
                val stageIndex = intent.getIntExtra("reminder_stage_index", 0)
                val isSnooze = stageIndex == MemoAlarmScheduler.SNOOZE_STAGE_INDEX
                val stageTargetMillis = intent.getLongExtra("stage_target_millis", System.currentTimeMillis())
                val tierLabel = intent.getStringExtra("tier_label").orEmpty()
                val isSystemAlarmStage = intent.getBooleanExtra("is_system_alarm_stage", false)

                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val now = System.currentTimeMillis()
                        val snapshot = LocalMemoStore.readMemosSnapshotDirect(context)
                        val liveMemo = snapshot.firstOrNull { it.id == memoId }

                        // Verify against live Room state so completed/deleted/silenced/rescheduled memos never fire ghost popups
                        val shouldFire = when {
                            liveMemo == null -> false
                            liveMemo.isCompleted -> false
                            !isSnooze && liveMemo.reminderOffsetMinutes < 0 -> false
                            !isSnooze && stageTargetMillis > 0L &&
                                DDLReminderGuardianWorker.wasStageAlreadyNotified(context, memoId, stageTargetMillis) -> false
                            !isSnooze && !MemoTimeEngine.isRecurring(liveMemo) && intentDeadlineMillis > 0L &&
                                kotlin.math.abs(MemoTimeEngine.effectiveDeadlineMillis(liveMemo) - intentDeadlineMillis) > 5 * 60_000L -> false
                            else -> true
                        }

                        if (shouldFire && liveMemo != null) {
                            if (!isSnooze) {
                                DDLReminderGuardianWorker.markStageNotified(context, memoId, stageTargetMillis)
                            }
                            DDLNotificationHelper.showAlarmTriggeredNotification(
                                context = context,
                                memoId = liveMemo.id,
                                title = liveMemo.title.ifBlank { fallbackTitle },
                                category = liveMemo.category.ifBlank { fallbackCategory },
                                content = liveMemo.plainContent.ifBlank { fallbackContent },
                                deadlineMillis = if (MemoTimeEngine.isRecurring(liveMemo) && intentDeadlineMillis > 0L) {
                                    intentDeadlineMillis
                                } else {
                                    liveMemo.deadlineMillis
                                },
                                isAllDay = liveMemo.isAllDay,
                                startTimeMillis = if (MemoTimeEngine.isRecurring(liveMemo) && fallbackStartMillis > 0L) {
                                    fallbackStartMillis
                                } else {
                                    liveMemo.startTimeMillis
                                },
                                stageTargetMillis = stageTargetMillis,
                                isSnooze = isSnooze,
                                tierLabel = tierLabel,
                                isSystemAlarmStage = isSystemAlarmStage,
                                reminderMode = liveMemo.reminderMode.ifBlank { fallbackMode }
                            )
                        } else if (liveMemo == null || liveMemo.isCompleted) {
                            MemoAlarmScheduler.cancelReminder(context, memoId)
                        }

                        val finalMemos = snapshot.map { item ->
                            val rolled = MemoTimeEngine.rollRecurringMemoIfNeeded(item, now)
                            if (rolled != null) {
                                LocalMemoStore.updateMemoDirect(context, rolled)
                                if (rolled.reminderOffsetMinutes >= 0) {
                                    MemoAlarmScheduler.scheduleReminder(context, rolled)
                                }
                                rolled
                            } else {
                                if (item.id == memoId && !item.isCompleted && MemoTimeEngine.isRecurring(item)) {
                                    // Ensure next cycle's alarm is pre-scheduled once today's reminder fires
                                    MemoAlarmScheduler.scheduleReminder(context, item)
                                }
                                item
                            }
                        }
                        DDLNotificationHelper.updateOngoingDDLNotification(context, finalMemos)
                        DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, finalMemos)
                        MemoAlarmScheduler.scheduleNextDailyPulse(context)
                    } catch (e: Exception) {
                        Log.w("MemoAlarmReceiver", "Failed to process alarm broadcast", e)
                        DDLAppWidgetProvider.requestWidgetUpdate(context)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            MemoAlarmScheduler.ACTION_MARK_COMPLETE -> {
                val memoId = intent.getStringExtra("memo_id") ?: return
                val title = intent.getStringExtra("memo_title") ?: "备忘事项"
                val notificationId = intent.getIntExtra("notification_id", -1)
                val occurrenceDeadlineMillis = intent.getLongExtra("occurrence_deadline_millis", 0L)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        MemoAlarmScheduler.cancelReminder(context, memoId)
                        if (notificationId != -1 && notificationId != DDLNotificationHelper.ONGOING_NOTIFICATION_ID) {
                            DDLNotificationHelper.cancelNotification(context, notificationId)
                        }
                        val currentMemos = LocalMemoStore.readMemosSnapshotDirect(context)
                        val targetMemo = currentMemos.firstOrNull { it.id == memoId }
                        val now = System.currentTimeMillis()

                        if (targetMemo != null && !targetMemo.isCompleted && MemoTimeEngine.isRecurring(targetMemo)) {
                            val resolution = resolveRecurringNotificationCompletion(
                                targetMemo = targetMemo,
                                occurrenceDeadlineMillis = occurrenceDeadlineMillis,
                                nowMillis = now
                            )
                            val rolledMemo = resolution.updatedMemo
                            if (!resolution.wasAlreadyRolled) {
                                LocalMemoStore.updateMemoDirect(context, rolledMemo)
                            }
                            if (resolution.shouldRecordTodayLedger) {
                                com.example.data.local.TodayRecurringCompletionLedger.recordCompletedDirect(
                                    context = context,
                                    memoId = targetMemo.id,
                                    nowMillis = now
                                )
                            }
                            if (rolledMemo.reminderOffsetMinutes >= 0) {
                                MemoAlarmScheduler.scheduleReminder(context, rolledMemo)
                            }
                            val updatedMemos = LocalMemoStore.readMemosSnapshotDirect(context)
                            DDLNotificationHelper.updateOngoingDDLNotification(context, updatedMemos)
                            DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, updatedMemos)
                            DDLNotificationHelper.emitInAppBanner(
                                WeChatBannerMessage(
                                    id = memoId,
                                    senderTitle = title,
                                    category = targetMemo.category,
                                    title = "已完成本期：$title",
                                    body = "已自动顺延至下周期（${MemoAlarmScheduler.formatDateTime(rolledMemo.deadlineMillis)}）"
                                )
                            )
                        } else {
                            LocalMemoStore.toggleMemoCompletionDirect(context, memoId, true)
                            val updatedMemos = LocalMemoStore.readMemosSnapshotDirect(context)
                            DDLNotificationHelper.updateOngoingDDLNotification(context, updatedMemos)
                            DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, updatedMemos)
                            DDLNotificationHelper.emitInAppBanner(
                                WeChatBannerMessage(
                                    id = memoId,
                                    senderTitle = title,
                                    category = targetMemo?.category.orEmpty(),
                                    title = "已完成：$title",
                                    body = "已从待办提醒队列移除"
                                )
                            )
                        }
                    } catch (e: Exception) {
                        Log.w("MemoAlarmReceiver", "Failed to mark complete from notification action", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            MemoAlarmScheduler.ACTION_SNOOZE_30M,
            MemoAlarmScheduler.ACTION_SNOOZE_10M -> {
                val memoId = intent.getStringExtra("memo_id") ?: return
                val fallbackTitle = intent.getStringExtra("memo_title") ?: "备忘提醒"
                val fallbackCategory = intent.getStringExtra("memo_category") ?: ""
                val fallbackContent = intent.getStringExtra("memo_content") ?: ""
                val fallbackDeadlineMillis = intent.getLongExtra("deadline_millis", 0L)
                val fallbackIsAllDay = intent.getBooleanExtra("is_all_day", false)
                val fallbackStartTimeMillis = intent.getLongExtra("start_time_millis", 0L)
                val fallbackReminderMode = intent.getStringExtra("reminder_mode") ?: "NOTIFICATION"
                val notificationId = intent.getIntExtra("notification_id", memoId.hashCode())
                val delayMinutes = if (action == MemoAlarmScheduler.ACTION_SNOOZE_10M) 10 else 30

                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        DDLNotificationHelper.cancelNotification(context, notificationId)
                        val now = System.currentTimeMillis()
                        val snapshot = LocalMemoStore.readMemosSnapshotDirect(context)
                        val liveMemo = snapshot.firstOrNull { it.id == memoId }
                        val snoozedMemo = if (liveMemo != null && !liveMemo.isCompleted) {
                            MemoAlarmScheduler.computeSnoozedMemo(
                                memo = liveMemo,
                                delayMinutes = delayMinutes,
                                nowMillis = now
                            ).also { updated ->
                                LocalMemoStore.updateMemoDirect(context, updated)
                            }
                        } else {
                            null
                        }

                        MemoAlarmScheduler.scheduleSnoozeReminder(
                            context = context,
                            memoId = memoId,
                            title = snoozedMemo?.title ?: fallbackTitle,
                            category = snoozedMemo?.category ?: fallbackCategory,
                            content = snoozedMemo?.plainContent ?: fallbackContent,
                            deadlineMillis = snoozedMemo?.deadlineMillis ?: fallbackDeadlineMillis,
                            isAllDay = snoozedMemo?.isAllDay ?: fallbackIsAllDay,
                            startTimeMillis = snoozedMemo?.startTimeMillis ?: fallbackStartTimeMillis,
                            reminderMode = snoozedMemo?.reminderMode?.ifBlank { fallbackReminderMode }
                                ?: fallbackReminderMode,
                            delayMinutes = delayMinutes
                        )

                        val refreshedMemos = LocalMemoStore.readMemosSnapshotDirect(context)
                        DDLNotificationHelper.updateOngoingDDLNotification(context, refreshedMemos)
                        DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, refreshedMemos)
                        DDLNotificationHelper.emitInAppBanner(
                            WeChatBannerMessage(
                                id = memoId,
                                senderTitle = snoozedMemo?.title ?: fallbackTitle,
                                category = snoozedMemo?.category ?: fallbackCategory,
                                title = snoozedMemo?.title ?: fallbackTitle,
                                body = "已推迟 $delayMinutes 分钟再次提醒"
                            )
                        )
                    } catch (e: Exception) {
                        Log.w("MemoAlarmReceiver", "Failed to snooze reminder by $delayMinutes minutes", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            MemoAlarmScheduler.ACTION_ONGOING_NOTIFICATION_DISMISSED -> {
                val ongoingEnabled = context.getSharedPreferences(
                    ReminderSchedulePolicy.THEME_PREFS_NAME,
                    Context.MODE_PRIVATE
                ).getBoolean("pref_enable_ongoing_notification", true)
                if (ongoingEnabled && DDLNotificationHelper.hasNotificationPermission(context)) {
                    if (OngoingDismissRecoveryThrottle.recordAndShouldRecover(context)) {
                        DDLReminderGuardianWorker.scheduleDelayedOngoingRecovery(
                            context = context,
                            delaySeconds = 5L
                        )
                    }
                }
            }

            MemoAlarmScheduler.ACTION_DAILY_PULSE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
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
                        MemoAlarmScheduler.rescheduleAllActiveReminders(context, activeMemos)
                        MemoAlarmScheduler.scheduleNextDailyPulse(context)
                        DDLNotificationHelper.updateOngoingDDLNotification(context, allMemos)
                        DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, allMemos)
                        DDLReminderGuardianWorker.checkAndSendDailyDigestIfNeeded(context, activeMemos, now)
                        DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(context)
                    } catch (e: Exception) {
                        Log.w("MemoAlarmReceiver", "Failed to recover reminders/ongoing on $action", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
