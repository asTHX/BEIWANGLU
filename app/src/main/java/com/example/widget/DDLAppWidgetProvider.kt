package com.example.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalMemoStore
import com.example.data.local.room.CampusDdlDatabase
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.MemoAlarmReceiver
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class DDLAppWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refreshFromDatabaseAndUpdate(appCtx, null)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        val idsCopy = appWidgetIds.copyOf()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refreshFromDatabaseAndUpdate(appCtx, idsCopy)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    private data class CachedWidgetMemo(
        val id: String,
        val title: String,
        val category: String,
        val isAllDay: Boolean = false,
        val startTimeMillis: Long = 0L,
        val deadlineMillis: Long,
        val repeatRule: String = "一次性日程",
        val priority: Long = 1L,
        val showInCountdown: Boolean = true
    ) {
        fun toMemoItem(): MemoItem = MemoItem(
            id = id,
            title = title,
            category = category,
            isAllDay = isAllDay,
            startTimeMillis = startTimeMillis,
            deadlineMillis = deadlineMillis,
            repeatRule = repeatRule,
            priority = priority,
            showInCountdown = showInCountdown
        )
    }

    companion object {
        private const val PREFS_NAME = "campus_ddl_widget_cache"
        private const val KEY_MEMOS_SNAPSHOT = "cached_memos_json"
        const val EXTRA_WIDGET_QUICK_ADD = "widget_quick_add"

        private val ROW_CONTAINER_IDS = intArrayOf(
            R.id.widget_row_1,
            R.id.widget_row_2,
            R.id.widget_row_3,
            R.id.widget_row_4
        )
        private val ROW_DOT_IDS = intArrayOf(
            R.id.widget_row_1_dot,
            R.id.widget_row_2_dot,
            R.id.widget_row_3_dot,
            R.id.widget_row_4_dot
        )
        private val ROW_TITLE_IDS = intArrayOf(
            R.id.widget_row_1_title,
            R.id.widget_row_2_title,
            R.id.widget_row_3_title,
            R.id.widget_row_4_title
        )
        private val ROW_TIME_IDS = intArrayOf(
            R.id.widget_row_1_time,
            R.id.widget_row_2_time,
            R.id.widget_row_3_time,
            R.id.widget_row_4_time
        )
        private val ROW_CHECK_IDS = intArrayOf(
            R.id.widget_row_1_check,
            R.id.widget_row_2_check,
            R.id.widget_row_3_check,
            R.id.widget_row_4_check
        )
        private val ROW_CHECK_ICON_IDS = intArrayOf(
            R.id.widget_row_1_check_icon,
            R.id.widget_row_2_check_icon,
            R.id.widget_row_3_check_icon,
            R.id.widget_row_4_check_icon
        )

        private fun writeWidgetCache(context: Context, memos: List<MemoItem>) {
            val activeMemos = memos.filter { !it.isCompleted }
                .map { MemoTimeEngine.normalizeMemoBounds(it) }
                .sortedWith(
                    compareByDescending<MemoItem> { it.showInCountdown }
                        .thenBy { if (it.deadlineMillis > 0L) it.deadlineMillis else Long.MAX_VALUE }
                        .thenByDescending { it.priority }
                )

            val jsonArray = JSONArray()
            activeMemos.take(12).forEach { memo ->
                val obj = JSONObject().apply {
                    put("id", memo.id)
                    put("title", memo.title)
                    put("category", memo.category)
                    put("isAllDay", memo.isAllDay)
                    put("startTimeMillis", memo.startTimeMillis)
                    put("deadlineMillis", memo.deadlineMillis)
                    put("repeatRule", memo.repeatRule)
                    put("priority", memo.priority)
                    put("showInCountdown", memo.showInCountdown)
                }
                jsonArray.put(obj)
            }

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MEMOS_SNAPSHOT, jsonArray.toString())
                .putInt("active_total_count", activeMemos.size)
                .apply()
        }

        fun syncWidgetCacheAndRefresh(context: Context, memos: List<MemoItem>) {
            writeWidgetCache(context, memos)
            requestWidgetUpdate(context)
        }

        suspend fun refreshFromDatabaseAndUpdate(
            context: Context,
            appWidgetIds: IntArray? = null
        ) {
            val appCtx = context.applicationContext
            val memos = runCatching {
                val roomMemos = CampusDdlDatabase.getInstance(appCtx)
                    .campusDdlDao()
                    .getAllMemosSnapshot()
                    .map { it.toDomain() }
                if (roomMemos.isNotEmpty()) {
                    roomMemos
                } else {
                    LocalMemoStore(appCtx).getMemosSnapshot()
                }
            }.getOrElse {
                runCatching { LocalMemoStore(appCtx).getMemosSnapshot() }.getOrDefault(emptyList())
            }

            writeWidgetCache(appCtx, memos)

            val manager = AppWidgetManager.getInstance(appCtx)
            val targetIds = appWidgetIds?.takeIf { it.isNotEmpty() }
                ?: manager.getAppWidgetIds(ComponentName(appCtx, DDLAppWidgetProvider::class.java))
            if (targetIds != null && targetIds.isNotEmpty()) {
                for (id in targetIds) {
                    updateSingleWidget(appCtx, manager, id)
                }
            }
        }

        fun pinOrRefreshWidget(context: Context, memos: List<MemoItem>): Boolean {
            syncWidgetCacheAndRefresh(context, memos)
            val manager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, DDLAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(componentName)
            if (ids != null && ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context, manager, id)
                }
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
                runCatching {
                    manager.requestPinAppWidget(componentName, null, null)
                }
            }
            return false
        }

        fun requestWidgetUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, DDLAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(componentName)
            if (ids != null && ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context, manager, id)
                }
            }
        }

        private fun loadActiveMemosForWidget(context: Context): Pair<List<CachedWidgetMemo>, Int> {
            val parsedList = mutableListOf<CachedWidgetMemo>()
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val rawJson = prefs.getString(KEY_MEMOS_SNAPSHOT, null)
            if (!rawJson.isNullOrBlank()) {
                try {
                    val arr = JSONArray(rawJson)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        parsedList.add(
                            CachedWidgetMemo(
                                id = obj.optString("id", ""),
                                title = obj.optString("title", ""),
                                category = obj.optString("category", "待办"),
                                isAllDay = obj.optBoolean("isAllDay", false),
                                startTimeMillis = obj.optLong("startTimeMillis", 0L),
                                deadlineMillis = obj.optLong("deadlineMillis", 0L),
                                repeatRule = obj.optString("repeatRule", "一次性日程"),
                                priority = obj.optLong("priority", 1L),
                                showInCountdown = obj.optBoolean("showInCountdown", true)
                            )
                        )
                    }
                    val total = prefs.getInt("active_total_count", parsedList.size).coerceAtLeast(parsedList.size)
                    return parsedList to total
                } catch (_: Exception) {
                }
            }

            return runCatching {
                val activeAll = LocalMemoStore(context).getMemosSnapshot()
                    .filter { !it.isCompleted }
                    .map { MemoTimeEngine.normalizeMemoBounds(it) }
                    .sortedWith(
                        compareByDescending<MemoItem> { it.showInCountdown }
                            .thenBy { if (it.deadlineMillis > 0L) it.deadlineMillis else Long.MAX_VALUE }
                            .thenByDescending { it.priority }
                    )
                val cached = activeAll.take(12).map {
                    CachedWidgetMemo(
                        id = it.id,
                        title = it.title,
                        category = it.category,
                        isAllDay = it.isAllDay,
                        startTimeMillis = it.startTimeMillis,
                        deadlineMillis = it.deadlineMillis,
                        repeatRule = it.repeatRule,
                        priority = it.priority,
                        showInCountdown = it.showInCountdown
                    )
                }
                cached to activeAll.size
            }.getOrDefault(emptyList<CachedWidgetMemo>() to 0)
        }

        private fun applyTint(views: RemoteViews, viewId: Int, argb: Int) {
            val alpha = (argb ushr 24) and 0xFF
            val opaque = ColorUtils.setAlphaComponent(argb, 0xFF)
            views.setInt(viewId, "setColorFilter", opaque)
            views.setInt(viewId, "setImageAlpha", alpha)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            explicitOptions: Bundle? = null
        ) {
            MemoTimeEngine.syncRequireManualCheckPreference(context)
            val views = RemoteViews(context.packageName, R.layout.widget_ddl_layout)
            val options = explicitOptions ?: runCatching {
                appWidgetManager.getAppWidgetOptions(appWidgetId)
            }.getOrNull()

            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280) ?: 280
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140) ?: 140

            // Adaptive secondary row budget tuned for 2x3 / 4x2 / 4x3 launcher grids
            val maxSecondaryRows = when {
                minHeightDp < 96 -> 0    // Compact 4x1 strip: header + spotlight only
                minHeightDp < 134 -> 1   // Tight 4x2: header + spotlight + 1 row
                minHeightDp < 174 -> 2   // Standard 2x3 / 4x2+: header + spotlight + 2 rows
                minHeightDp < 216 -> 3   // Expanded 2x3+ / 4x3: header + spotlight + 3 rows
                else -> 4                // Tall 4x4+: header + spotlight + 4 rows
            }

            // 1. Resolve live app theme palette (Dark/Warm-Gold, Light, 6 Paper-Ink themes, Material You)
            val palette = WidgetThemeRenderer.resolvePalette(context)
            val cardBgBitmap = WidgetThemeRenderer.renderRoundedPanelBitmap(
                widthDp = minWidthDp,
                heightDp = minHeightDp,
                cornerRadiusDp = 24f,
                fillArgb = palette.cardFillArgb,
                strokeArgb = palette.cardBorderArgb,
                strokeWidthDp = 1f
            )
            views.setImageViewBitmap(R.id.widget_bg_image, cardBgBitmap)

            val spotlightBgBitmap = WidgetThemeRenderer.renderRoundedPanelBitmap(
                widthDp = (minWidthDp - 30).coerceAtLeast(140),
                heightDp = 60,
                cornerRadiusDp = 16f,
                fillArgb = palette.spotlightFillArgb,
                strokeArgb = palette.spotlightBorderArgb,
                strokeWidthDp = 0.75f
            )
            views.setImageViewBitmap(R.id.widget_spotlight_bg_image, spotlightBgBitmap)

            // Header colors & circular '+' quick-add button styling (rendered as bitmaps to avoid OEM tint bugs)
            views.setTextColor(R.id.widget_header_title, palette.secondaryTextArgb)
            views.setImageViewBitmap(
                R.id.widget_add_memo_bg,
                WidgetThemeRenderer.renderCircleButtonBitmap(
                    sizeDp = 28,
                    fillArgb = palette.addBtnBgArgb,
                    strokeArgb = palette.addBtnBorderArgb
                )
            )
            views.setImageViewBitmap(
                R.id.widget_add_memo_icon,
                WidgetThemeRenderer.renderPlusIconBitmap(
                    sizeDp = 15,
                    strokeArgb = palette.addBtnIconArgb
                )
            )

            // Wire circular '+' quick-add button (with Android 14+ BAL opt-in)
            val quickAddIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_WIDGET_QUICK_ADD, true)
            }
            val launchOptions = buildWidgetActivityLaunchOptions()
            val quickAddPi = PendingIntent.getActivity(
                context,
                appWidgetId * 31 + 7,
                quickAddIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                launchOptions
            )
            views.setOnClickPendingIntent(R.id.widget_add_memo_btn, quickAddPi)

            // 2. Load tasks and build clean single-line header ("第 17 周 · 3 项" or "第 17 周")
            val now = System.currentTimeMillis()
            val (parsedList, totalPendingCount) = loadActiveMemosForWidget(context)
            val weekNum = runCatching {
                CampusAcademicHelper.getAcademicWeekNumber(context, now)
            }.getOrDefault(1)
            val headerText = if (totalPendingCount > 0) {
                "第 $weekNum 周 · $totalPendingCount 项"
            } else {
                "第 $weekNum 周"
            }
            views.setTextViewText(R.id.widget_header_title, headerText)

            val topWithDdl = parsedList.firstOrNull { it.showInCountdown && it.deadlineMillis > 0L }
                ?: parsedList.firstOrNull { it.deadlineMillis > 0L }
                ?: parsedList.firstOrNull()

            // Reset secondary rows
            for (rowId in ROW_CONTAINER_IDS) {
                views.setViewVisibility(rowId, View.GONE)
            }

            if (topWithDdl != null) {
                views.setViewVisibility(R.id.widget_spotlight_container, View.VISIBLE)
                views.setViewVisibility(R.id.widget_empty_container, View.GONE)

                val topMemo = topWithDdl.toMemoItem()
                val topPhase = MemoTimeEngine.resolvePhase(topMemo, now)
                val topDotColor = WidgetThemeRenderer.resolveCategoryDotArgb(topWithDdl.category, palette.isDark)
                applyTint(views, R.id.widget_top_dot, topDotColor)

                views.setTextViewText(R.id.widget_top_ddl_title, topWithDdl.title)
                views.setTextColor(R.id.widget_top_ddl_title, palette.primaryTextArgb)

                val spotlightTimeText = MemoTimeEngine.formatWidgetSpotlightTime(topMemo, now)
                views.setTextViewText(R.id.widget_top_ddl_countdown, spotlightTimeText)
                views.setTextColor(
                    R.id.widget_top_ddl_countdown,
                    if (topPhase == MemoLifecyclePhase.OVERDUE) palette.overdueTextArgb else palette.accentArgb
                )

                if (topWithDdl.id.isNotBlank()) {
                    views.setViewVisibility(R.id.widget_complete_top_btn, View.VISIBLE)
                    applyTint(views, R.id.widget_complete_top_icon, palette.checkSpotlightTintArgb)
                    views.setOnClickPendingIntent(
                        R.id.widget_complete_top_btn,
                        buildCompletePendingIntent(context, topWithDdl.id, topWithDdl.title, topWithDdl.deadlineMillis)
                    )
                } else {
                    views.setViewVisibility(R.id.widget_complete_top_btn, View.GONE)
                }

                val secondaryItems = parsedList
                    .filterNot { it.id == topWithDdl.id && it.title == topWithDdl.title }
                    .take(maxSecondaryRows)

                if (maxSecondaryRows > 0 && secondaryItems.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_secondary_list_container, View.VISIBLE)
                    secondaryItems.forEachIndexed { idx, item ->
                        val itemMemo = item.toMemoItem()
                        val itemPhase = MemoTimeEngine.resolvePhase(itemMemo, now)
                        views.setViewVisibility(ROW_CONTAINER_IDS[idx], View.VISIBLE)

                        val dotColor = WidgetThemeRenderer.resolveCategoryDotArgb(item.category, palette.isDark)
                        applyTint(views, ROW_DOT_IDS[idx], dotColor)

                        views.setTextViewText(ROW_TITLE_IDS[idx], item.title)
                        views.setTextColor(ROW_TITLE_IDS[idx], palette.primaryTextArgb)

                        val shortTimeTag = MemoTimeEngine.formatWidgetShortTimeTag(itemMemo, now)
                        views.setTextViewText(ROW_TIME_IDS[idx], shortTimeTag)
                        views.setTextColor(
                            ROW_TIME_IDS[idx],
                            if (itemPhase == MemoLifecyclePhase.OVERDUE) {
                                palette.overdueTextArgb
                            } else {
                                palette.secondaryTextArgb
                            }
                        )

                        applyTint(views, ROW_CHECK_ICON_IDS[idx], palette.checkRowTintArgb)
                        if (item.id.isNotBlank()) {
                            views.setOnClickPendingIntent(
                                ROW_CHECK_IDS[idx],
                                buildCompletePendingIntent(context, item.id, item.title, item.deadlineMillis)
                            )
                        }
                    }
                } else {
                    views.setViewVisibility(R.id.widget_secondary_list_container, View.GONE)
                }
            } else {
                // Calm minimalist empty state
                views.setViewVisibility(R.id.widget_spotlight_container, View.GONE)
                views.setViewVisibility(R.id.widget_secondary_list_container, View.GONE)
                views.setViewVisibility(R.id.widget_empty_container, View.VISIBLE)
                views.setTextViewText(R.id.widget_empty_title, "此刻清净，暂无待办")
                views.setTextColor(R.id.widget_empty_title, palette.primaryTextArgb)
                views.setTextViewText(R.id.widget_empty_subtitle, "轻触右上角 + 记录新日程")
                views.setTextColor(R.id.widget_empty_subtitle, palette.secondaryTextArgb)
            }

            // Tap anywhere on the widget surface to open the app
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                launchOptions
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildWidgetActivityLaunchOptions(): Bundle? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActivityOptions.makeBasic()
                    .setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
            } else {
                null
            }
        }

        private fun buildCompletePendingIntent(
            context: Context,
            memoId: String,
            memoTitle: String,
            occurrenceDeadlineMillis: Long = 0L
        ): PendingIntent {
            val completeIntent = Intent(context, MemoAlarmReceiver::class.java).apply {
                action = MemoAlarmScheduler.ACTION_MARK_COMPLETE
                putExtra("memo_id", memoId)
                putExtra("memo_title", memoTitle)
                putExtra("notification_id", -1)
                putExtra("occurrence_deadline_millis", occurrenceDeadlineMillis)
            }
            return PendingIntent.getBroadcast(
                context,
                (memoId.hashCode() and 0x7FFFFFFF),
                completeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
