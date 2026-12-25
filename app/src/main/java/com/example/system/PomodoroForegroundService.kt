package com.example.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Foreground Service keeping the Pomodoro / Flow session alive in the background,
 * rendering real-time remaining/elapsed progress in the status bar with quick
 * "Pause / Resume" and "End" actions, and firing system sound + vibration on completion.
 */
class PomodoroForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)

        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> {
                PomodoroTimerEngine.toggleStartPause(applicationContext)
            }
            ACTION_STOP -> {
                PomodoroTimerEngine.stopFromNotification(applicationContext)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SKIP_BREAK -> {
                PomodoroTimerEngine.skipBreak(applicationContext)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val snapshot = PomodoroTimerEngine.state.value
        if (!snapshot.isSessionActive) {
            // Always satisfy startForeground contract briefly if launched via startForegroundService
            // before stopping cleanly to avoid ForegroundServiceDidNotStartInTimeException.
            try {
                startForegroundCompat(buildOngoingNotification(snapshot))
            } catch (_: Exception) {
            }
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            startForegroundCompat(buildOngoingNotification(snapshot))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enter foreground state", e)
            stopSelf()
            return START_NOT_STICKY
        }

        observeEngineState()
        return START_STICKY
    }

    private fun observeEngineState() {
        if (stateObserverJob?.isActive == true) return
        stateObserverJob = serviceScope.launch {
            PomodoroTimerEngine.state
                .distinctUntilChangedBy { st ->
                    NotificationRenderKey(
                        timerMode = st.timerMode,
                        phase = st.currentPhase,
                        displaySeconds = st.displaySeconds,
                        totalSeconds = st.totalSeconds,
                        isRunning = st.isRunning,
                        isSessionActive = st.isSessionActive,
                        cycleCount = st.cycleCompletedCount,
                        memoTitle = st.boundMemo?.title
                    )
                }
                .collect { st ->
                    if (!st.isSessionActive) {
                        stopForegroundCompat()
                        stopSelf()
                    } else if (DDLNotificationHelper.hasNotificationPermission(this@PomodoroForegroundService)) {
                        try {
                            NotificationManagerCompat.from(this@PomodoroForegroundService)
                                .notify(ONGOING_NOTIFICATION_ID, buildOngoingNotification(st))
                        } catch (e: SecurityException) {
                            Log.w(TAG, "Notification permission missing during update", e)
                        }
                    }
                }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                ONGOING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(ONGOING_NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
        }
    }

    private fun buildOngoingNotification(state: PomodoroEngineState): Notification {
        val timeText = state.formattedDisplayTime()
        val phaseTitle = when {
            !state.isRunning -> "⏸ 已暂停 · $timeText"
            state.timerMode == PomodoroTimerMode.STOPWATCH -> "✨ 心流正计时 · $timeText"
            state.currentPhase == PomodoroPhase.LONG_BREAK -> "☀️ 长休息中 · $timeText"
            state.currentPhase == PomodoroPhase.SHORT_BREAK -> "🌿 短休息中 · $timeText"
            else -> "🍅 专注倒计时 · $timeText"
        }

        val taskLabel = state.boundMemo?.title?.takeIf { it.isNotBlank() }?.let { "事项：$it" } ?: "自由自习"
        val roundDisplay = if (state.isBreakActive) {
            "已完成 ${state.cycleCompletedCount}/${state.cyclesPerLongBreak} 轮"
        } else {
            val activeRound = (state.cycleCompletedCount % state.cyclesPerLongBreak) + 1
            "第 $activeRound/${state.cyclesPerLongBreak} 轮"
        }
        val subtitle = "$taskLabel · $roundDisplay"

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_POMODORO_TAB, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val togglePauseIntent = Intent(this, PomodoroForegroundService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePausePendingIntent = PendingIntent.getService(
            this,
            REQ_TOGGLE_PAUSE,
            togglePauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, PomodoroForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_POMODORO_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_stat_campus_memo)
            .setColor(DDLNotificationHelper.BRAND_NOTIFICATION_COLOR)
            .apply { DDLNotificationHelper.getAppLargeIcon(this@PomodoroForegroundService)?.let { setLargeIcon(it) } }
            .setContentTitle(phaseTitle)
            .setContentText(subtitle)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                if (state.isRunning) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (state.isRunning) "暂停" else "继续",
                togglePausePendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "结束",
                stopPendingIntent
            )

        if (state.isBreakActive) {
            val skipIntent = Intent(this, PomodoroForegroundService::class.java).apply {
                action = ACTION_SKIP_BREAK
            }
            val skipPendingIntent = PendingIntent.getService(
                this,
                REQ_SKIP_BREAK,
                skipIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_next,
                "跳过休息",
                skipPendingIntent
            )
        }

        if (state.timerMode == PomodoroTimerMode.COUNTDOWN && state.totalSeconds > 0) {
            val elapsed = (state.totalSeconds - state.remainingSeconds).coerceIn(0, state.totalSeconds)
            builder.setProgress(state.totalSeconds, elapsed, false)
        }

        return builder.build()
    }

    override fun onDestroy() {
        stateObserverJob?.cancel()
        serviceScope.cancel()
        if (!PomodoroTimerEngine.state.value.isSessionActive) {
            PomodoroAmbientAudioController.releaseAllImmediate()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private data class NotificationRenderKey(
        val timerMode: PomodoroTimerMode,
        val phase: PomodoroPhase,
        val displaySeconds: Int,
        val totalSeconds: Int,
        val isRunning: Boolean,
        val isSessionActive: Boolean,
        val cycleCount: Int,
        val memoTitle: String?
    )

    companion object {
        private const val TAG = "PomodoroFGS"
        const val CHANNEL_POMODORO_ONGOING_ID = "campus_ddl_pomodoro_ongoing_v1"
        const val CHANNEL_POMODORO_COMPLETE_ID = "campus_ddl_pomodoro_complete_v1"
        const val ONGOING_NOTIFICATION_ID = 2041
        const val COMPLETE_NOTIFICATION_ID = 2042

        const val ACTION_START_OR_UPDATE = "com.aistudio.campusddl.ACTION_POMODORO_START_OR_UPDATE"
        const val ACTION_TOGGLE_PAUSE = "com.aistudio.campusddl.ACTION_POMODORO_TOGGLE_PAUSE"
        const val ACTION_STOP = "com.aistudio.campusddl.ACTION_POMODORO_STOP"
        const val ACTION_SKIP_BREAK = "com.aistudio.campusddl.ACTION_POMODORO_SKIP_BREAK"
        const val EXTRA_OPEN_POMODORO_TAB = "extra_open_pomodoro_tab"

        private const val REQ_OPEN_APP = 3001
        private const val REQ_TOGGLE_PAUSE = 3002
        private const val REQ_STOP = 3003
        private const val REQ_SKIP_BREAK = 3004

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                val ongoingChannel = NotificationChannel(
                    CHANNEL_POMODORO_ONGOING_ID,
                    context.getString(R.string.notification_channel_pomodoro_ongoing_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_pomodoro_ongoing_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }

                val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val completeChannel = NotificationChannel(
                    CHANNEL_POMODORO_COMPLETE_ID,
                    context.getString(R.string.notification_channel_pomodoro_complete_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_pomodoro_complete_desc)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 260, 120, 260, 120, 420)
                    setSound(soundUri, audioAttrs)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }

                manager.createNotificationChannel(ongoingChannel)
                manager.createNotificationChannel(completeChannel)
            }
        }

        fun startOrUpdate(context: Context) {
            val appContext = context.applicationContext
            ensureChannels(appContext)
            val intent = Intent(appContext, PomodoroForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (e: Exception) {
                // Gracefully swallow Android 12+ ForegroundServiceStartNotAllowedException
                // when app is restricted from background starts; timer kernel still runs accurately.
                Log.w(TAG, "Foreground service start deferred/blocked by OS", e)
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            try {
                appContext.stopService(Intent(appContext, PomodoroForegroundService::class.java))
            } catch (_: Exception) {
            }
            try {
                NotificationManagerCompat.from(appContext).cancel(ONGOING_NOTIFICATION_ID)
            } catch (_: Exception) {
            }
        }

        fun triggerCompletionFeedback(
            context: Context,
            title: String,
            body: String,
            category: String = "番茄专注"
        ) {
            val appContext = context.applicationContext
            ensureChannels(appContext)

            // 1. In-app floating banner for immediate visibility when app is in foreground
            DDLNotificationHelper.emitInAppBanner(
                WeChatBannerMessage(
                    id = "pomodoro_done_${System.currentTimeMillis()}",
                    senderTitle = title,
                    category = category,
                    title = title,
                    body = body,
                    timeLabel = "刚刚"
                )
            )

            // 2. Direct system haptic vibration
            playSystemVibration(appContext)

            // 3. Direct system notification chime (auto-stopped cleanly after 2.6s)
            playSystemChime(appContext)

            // 4. High-priority system notification for lockscreen & background awareness
            if (!DDLNotificationHelper.hasNotificationPermission(appContext)) return

            val openIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_POMODORO_TAB, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                COMPLETE_NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_POMODORO_COMPLETE_ID)
                .setSmallIcon(R.drawable.ic_stat_campus_memo)
                .setColor(DDLNotificationHelper.BRAND_NOTIFICATION_COLOR)
                .apply { DDLNotificationHelper.getAppLargeIcon(appContext)?.let { setLargeIcon(it) } }
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                NotificationManagerCompat.from(appContext).notify(COMPLETE_NOTIFICATION_ID, notification)
            } catch (e: SecurityException) {
                Log.w(TAG, "Notification permission missing on completion", e)
            }
        }

        private fun playSystemVibration(context: Context) {
            runCatching {
                val pattern = longArrayOf(0L, 260L, 120L, 260L, 120L, 420L)
                val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vibrator?.hasVibrator() == true) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(pattern, -1)
                    }
                }
            }
        }

        private fun playSystemChime(context: Context) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: return
                val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
                ringtone.play()
                Handler(Looper.getMainLooper()).postDelayed(
                    {
                        runCatching {
                            if (ringtone.isPlaying) ringtone.stop()
                        }
                    },
                    2600L
                )
            }
        }
    }
}
