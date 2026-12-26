package com.example.system

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.MemoItem

enum class ReminderLeadUnit(
    val label: String,
    val shortLabel: String,
    val minutesPerUnit: Int,
    val minValue: Int,
    val maxValue: Int,
    val quickValues: List<Int>
) {
    DAYS(
        label = "按天",
        shortLabel = "天",
        minutesPerUnit = 1440,
        minValue = 1,
        maxValue = 30,
        quickValues = listOf(1, 2, 3, 5, 7, 14)
    ),
    HOURS(
        label = "按小时",
        shortLabel = "小时",
        minutesPerUnit = 60,
        minValue = 1,
        maxValue = 72,
        quickValues = listOf(1, 2, 3, 6, 12, 18)
    ),
    MINUTES(
        label = "按分钟",
        shortLabel = "分钟",
        minutesPerUnit = 1,
        minValue = 5,
        maxValue = 120,
        quickValues = listOf(5, 10, 15, 30, 45)
    )
}

enum class SystemAlarmLinkScope(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    FINAL_WINDOW(
        id = "FINAL_WINDOW",
        label = "临近 24 小时梯度",
        shortLabel = "24h 内强唤醒",
        subtitle = "距截止 24 小时内的梯度注册为系统级 AlarmClock 闹钟，更早梯度用轻量通知"
    ),
    ALL_TIERS(
        id = "ALL_TIERS",
        label = "全部自定义梯度",
        shortLabel = "全梯度强唤醒",
        subtitle = "每一级自定义提醒梯度均注册为系统级 AlarmClock 闹钟，穿透 Doze 休眠"
    ),
    ALARM_MODE_ONLY(
        id = "ALARM_MODE_ONLY",
        label = "仅闹钟模式待办",
        shortLabel = "仅闹钟待办",
        subtitle = "仅对编辑页单独选择「闹钟提醒」的事项调用系统级 AlarmClock 服务"
    );

    companion object {
        fun fromId(id: String?): SystemAlarmLinkScope =
            entries.firstOrNull { it.id == id } ?: FINAL_WINDOW
    }
}

data class SmartReminderPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val tiersMinutes: List<Int>
)

data class SmartDdlReminderConfig(
    val enabled: Boolean = true,
    val tiersMinutes: List<Int> = DEFAULT_TIERS_MINUTES,
    val useSystemAlarmClock: Boolean = true,
    val alarmClockScope: SystemAlarmLinkScope = SystemAlarmLinkScope.FINAL_WINDOW,
    val highPriorityOnly: Boolean = false,
    val autoSyncNativeClockOnSave: Boolean = false
) {
    fun normalized(): SmartDdlReminderConfig {
        val cleaned = tiersMinutes
            .filter { it in 0..MAX_OFFSET_MINUTES }
            .distinct()
            .sortedDescending()
            .take(MAX_TIERS)
        return copy(tiersMinutes = cleaned)
    }

    fun withAddedTier(offsetMinutes: Int): SmartDdlReminderConfig {
        val clamped = offsetMinutes.coerceIn(0, MAX_OFFSET_MINUTES)
        val merged = (tiersMinutes + clamped).distinct().sortedDescending().take(MAX_TIERS)
        return copy(tiersMinutes = merged)
    }

    fun withRemovedTier(offsetMinutes: Int): SmartDdlReminderConfig {
        return copy(tiersMinutes = tiersMinutes.filterNot { it == offsetMinutes })
    }

    fun appliesTo(memo: MemoItem): Boolean {
        if (!enabled || tiersMinutes.isEmpty()) return false
        if (memo.isCompleted || memo.reminderOffsetMinutes < 0) return false
        val rule = memo.repeatRule.trim()
        if (rule == "每天" || rule == "工作日") return false
        val deadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
        if (deadline <= 0L) return false
        if (highPriorityOnly && memo.priority < 2L) return false
        return true
    }

    fun shouldUseSystemAlarmClock(memo: MemoItem, offsetMinutes: Int): Boolean {
        if (memo.reminderMode == "ALARM") return true
        if (!enabled || !useSystemAlarmClock) return false
        return when (alarmClockScope) {
            SystemAlarmLinkScope.ALL_TIERS -> true
            SystemAlarmLinkScope.FINAL_WINDOW -> offsetMinutes in 0..1440
            SystemAlarmLinkScope.ALARM_MODE_ONLY -> false
        }
    }

    fun formatCompactSummary(): String {
        if (!enabled) return "已关闭"
        val normalizedTiers = normalized().tiersMinutes
        if (normalizedTiers.isEmpty()) return "未添加梯度"
        return normalizedTiers.joinToString(" · ") { formatShortToken(it) }
    }

    companion object {
        const val PREFS_NAME = "campus_ddl_theme_prefs"
        private const val KEY_ENABLED = "pref_smart_ddl_gradient_enabled"
        private const val KEY_TIERS_CSV = "pref_smart_ddl_gradient_tiers_csv"
        private const val KEY_USE_SYSTEM_ALARM = "pref_smart_ddl_use_system_alarm"
        private const val KEY_ALARM_SCOPE = "pref_smart_ddl_alarm_scope"
        private const val KEY_HIGH_PRIORITY_ONLY = "pref_smart_ddl_high_priority_only"
        private const val KEY_AUTO_SYNC_NATIVE_CLOCK = "pref_smart_ddl_auto_sync_native_clock"

        const val MAX_TIERS = 8
        const val MAX_OFFSET_MINUTES = 30 * 1440 // 30 days
        val DEFAULT_TIERS_MINUTES = listOf(4320, 1440, 180, 30) // 3天、1天、3小时、30分钟

        val PRESETS = listOf(
            SmartReminderPreset(
                id = "light",
                label = "轻度提醒",
                subtitle = "1 天 · 2 小时",
                tiersMinutes = listOf(1440, 120)
            ),
            SmartReminderPreset(
                id = "campus_standard",
                label = "校园标准",
                subtitle = "3 天 · 1 天 · 3 小时 · 30 分",
                tiersMinutes = listOf(4320, 1440, 180, 30)
            ),
            SmartReminderPreset(
                id = "exam_sprint",
                label = "考前强攻",
                subtitle = "7 天 · 3 天 · 1 天 · 6 小时 · 1 小时",
                tiersMinutes = listOf(10080, 4320, 1440, 360, 60)
            )
        )

        fun load(context: Context): SmartDdlReminderConfig {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return load(prefs)
        }

        fun load(prefs: SharedPreferences): SmartDdlReminderConfig {
            val csv = prefs.getString(KEY_TIERS_CSV, null)
            val parsedTiers = if (csv == null) {
                DEFAULT_TIERS_MINUTES
            } else {
                parseTiersCsv(csv)
            }
            return SmartDdlReminderConfig(
                enabled = prefs.getBoolean(KEY_ENABLED, true),
                tiersMinutes = parsedTiers,
                useSystemAlarmClock = prefs.getBoolean(KEY_USE_SYSTEM_ALARM, true),
                alarmClockScope = SystemAlarmLinkScope.fromId(
                    prefs.getString(KEY_ALARM_SCOPE, SystemAlarmLinkScope.FINAL_WINDOW.id)
                ),
                highPriorityOnly = prefs.getBoolean(KEY_HIGH_PRIORITY_ONLY, false),
                autoSyncNativeClockOnSave = prefs.getBoolean(KEY_AUTO_SYNC_NATIVE_CLOCK, false)
            ).normalized()
        }

        fun save(context: Context, config: SmartDdlReminderConfig) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            save(prefs, config)
        }

        fun save(prefs: SharedPreferences, config: SmartDdlReminderConfig) {
            val clean = config.normalized()
            prefs.edit()
                .putBoolean(KEY_ENABLED, clean.enabled)
                .putString(KEY_TIERS_CSV, serializeTiersCsv(clean.tiersMinutes))
                .putBoolean(KEY_USE_SYSTEM_ALARM, clean.useSystemAlarmClock)
                .putString(KEY_ALARM_SCOPE, clean.alarmClockScope.id)
                .putBoolean(KEY_HIGH_PRIORITY_ONLY, clean.highPriorityOnly)
                .putBoolean(KEY_AUTO_SYNC_NATIVE_CLOCK, clean.autoSyncNativeClockOnSave)
                .apply()
        }

        fun parseTiersCsv(csv: String?): List<Int> {
            if (csv.isNullOrBlank()) return emptyList()
            return csv.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 0..MAX_OFFSET_MINUTES }
                .distinct()
                .sortedDescending()
                .take(MAX_TIERS)
        }

        fun serializeTiersCsv(tiers: List<Int>): String {
            return tiers
                .filter { it in 0..MAX_OFFSET_MINUTES }
                .distinct()
                .sortedDescending()
                .take(MAX_TIERS)
                .joinToString(",")
        }

        fun formatOffsetLabel(minutes: Int, withPrefix: Boolean = false): String {
            if (minutes == -1) return "不提醒"
            if (minutes == 0) return if (withPrefix) "准时到期提醒" else "准时"
            if (minutes < 0) return "超时 ${-minutes} 分钟"

            val days = minutes / 1440
            val remAfterDays = minutes % 1440
            val hours = remAfterDays / 60
            val mins = remAfterDays % 60

            val body = when {
                days > 0 && hours > 0 -> "$days 天 $hours 小时"
                days > 0 -> "$days 天"
                hours > 0 && mins > 0 -> "$hours 小时 $mins 分钟"
                hours > 0 -> "$hours 小时"
                else -> "$mins 分钟"
            }
            return if (withPrefix) "提前 $body" else "${body}前"
        }

        fun formatShortToken(minutes: Int): String {
            if (minutes <= 0) return "准时"
            val days = minutes / 1440
            val remAfterDays = minutes % 1440
            val hours = remAfterDays / 60
            val mins = remAfterDays % 60
            return when {
                days > 0 && hours > 0 -> "$days 天 $hours 时"
                days > 0 -> "$days 天"
                hours > 0 && mins > 0 -> "$hours 时 $mins 分"
                hours > 0 -> "$hours 小时"
                else -> "$mins 分"
            }
        }
    }
}
