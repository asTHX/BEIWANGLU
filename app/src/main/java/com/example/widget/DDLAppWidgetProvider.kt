package com.example.widget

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
import com.example.MainActivity
import com.example.R
import com.example.data.local.LocalMemoStore
import com.example.data.model.MemoItem
import com.example.system.CampusAcademicHelper
import com.example.system.DDLNotificationHelper
import com.example.system.MemoAlarmReceiver
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoTimeEngine
import org.json.JSONArray
import org.json.JSONObject

class DDLAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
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

        fun syncWidgetCacheAndRefresh(context: Context, memos: List<MemoItem>) {
            val activeMemos = memos.filter { !it.isCompleted }
                .map { MemoTimeEngine.normalizeMemoBounds(it) }
                .sortedWith(
                    compareByDescending<MemoItem> { it.showInCountdown }
                        .thenBy { if (it.deadlineMillis > 0L) it.deadlineMillis else Long.MAX_VALUE }
                        .thenByDescending { it.priority }
                )

            val jsonArray = JSONArray()
            activeMemos.take(8).forEach { memo ->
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
                .apply()

            requestWidgetUpdate(context)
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

        private fun loadActiveMemosForWidget(context: Context): List<CachedWidgetMemo> {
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
                } catch (_: Exception) {
                }
            }
            if (parsedList.isNotEmpty()) return parsedList

            return runCatching {
                LocalMemoStore(context).getMemosSnapshot()
                    .filter { !it.isCompleted }
                    .map { MemoTimeEngine.normalizeMemoBounds(it) }
                    .sortedWith(
                        compareByDescending<MemoItem> { it.showInCountdown }
                            .thenBy { if (it.deadlineMillis > 0L) it.deadlineMillis else Long.MAX_VALUE }
                            .thenByDescending { it.priority }
                    )
                    .take(8)
                    .map {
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
            }.getOrDefault(emptyList())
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

            // Determine how many secondary rows to show based on user's current widget height
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
            val maxSecondaryRows = when {
                minHeightDp < 95 -> 0   // Compact 4x1 strip: show only header + top spotlight DDL
                minHeightDp < 155 -> 2  // Standard 4x2 card: show spotlight + up to 2 rows
                minHeightDp < 215 -> 3  // Expanded 4x3 card: show spotlight + up to 3 rows
                else -> 4               // Large 4x4 card: show spotlight + up to 4 rows
            }

            val now = System.currentTimeMillis()
            val weekBadge = runCatching {
                CampusAcademicHelper.formatAcademicWeekBadge(context, now)
            }.getOrDefault("学途备忘录")
            views.setTextViewText(R.id.widget_header_title, "学途备忘录 · $weekBadge")

            // Wire "+ 新建" button to open MainActivity and immediately pop up New Memo sheet
            val quickAddIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_WIDGET_QUICK_ADD, true)
            }
            val quickAddPi = PendingIntent.getActivity(
                context,
                appWidgetId * 31 + 7,
                quickAddIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_add_memo_btn, quickAddPi)

            val parsedList = loadActiveMemosForWidget(context)
            val topWithDdl = parsedList.firstOrNull { it.showInCountdown && it.deadlineMillis > 0L }
                ?: parsedList.firstOrNull { it.deadlineMillis > 0L }
                ?: parsedList.firstOrNull()

            // Hide all secondary rows first
            for (rowId in ROW_CONTAINER_IDS) {
                views.setViewVisibility(rowId, View.GONE)
            }

            if (topWithDdl != null) {
                views.setTextViewText(R.id.widget_urgent_badge, "待办 ${parsedList.size} 项")
                views.setTextViewText(
                    R.id.widget_top_ddl_title,
                    "[${topWithDdl.category}] ${topWithDdl.title}"
                )
                val countdownStr = if (topWithDdl.deadlineMillis > 0L) {
                    MemoTimeEngine.formatOngoingSummaryStatus(topWithDdl.toMemoItem(), now)
                } else {
                    "常驻待办事项 · 点击查看详情"
                }
                views.setTextViewText(R.id.widget_top_ddl_countdown, countdownStr)

                if (topWithDdl.id.isNotBlank()) {
                    views.setViewVisibility(R.id.widget_complete_top_btn, View.VISIBLE)
                    views.setOnClickPendingIntent(
                        R.id.widget_complete_top_btn,
                        buildCompletePendingIntent(context, topWithDdl.id, topWithDdl.title)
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
                        views.setViewVisibility(ROW_CONTAINER_IDS[idx], View.VISIBLE)
                        views.setTextViewText(ROW_TITLE_IDS[idx], "• [${item.category}] ${item.title}")
                        val timeTag = if (item.deadlineMillis > 0L) {
                            MemoTimeEngine.formatCardTimePresentation(item.toMemoItem(), now).statusBadgeText
                        } else {
                            "待办"
                        }
                        views.setTextViewText(ROW_TIME_IDS[idx], timeTag)
                        if (item.id.isNotBlank()) {
                            views.setOnClickPendingIntent(
                                ROW_CHECK_IDS[idx],
                                buildCompletePendingIntent(context, item.id, item.title)
                            )
                        }
                    }
                } else {
                    views.setViewVisibility(
                        R.id.widget_secondary_list_container,
                        if (maxSecondaryRows > 0) View.VISIBLE else View.GONE
                    )
                }

                val remainingMore = (parsedList.size - 1 - secondaryItems.size).coerceAtLeast(0)
                val footerText = when {
                    minHeightDp < 95 -> ""
                    remainingMore > 0 -> "还有 $remainingMore 项待办 · 可下拉放大组件查看更多"
                    else -> "点击「✓」可直接完成打卡 · 长按边框可自由缩放尺寸"
                }
                if (footerText.isEmpty()) {
                    views.setViewVisibility(R.id.widget_task_list_summary, View.GONE)
                } else {
                    views.setViewVisibility(R.id.widget_task_list_summary, View.VISIBLE)
                    views.setTextViewText(R.id.widget_task_list_summary, footerText)
                }
            } else {
                views.setTextViewText(R.id.widget_urgent_badge, "全部清空")
                views.setViewVisibility(R.id.widget_complete_top_btn, View.GONE)
                views.setViewVisibility(R.id.widget_secondary_list_container, View.GONE)
                views.setTextViewText(R.id.widget_top_ddl_title, "当前待办已全部完成")
                views.setTextViewText(R.id.widget_top_ddl_countdown, "点击右上角「+ 新建」添加新的课程作业或提醒")
                views.setViewVisibility(
                    R.id.widget_task_list_summary,
                    if (minHeightDp < 95) View.GONE else View.VISIBLE
                )
                views.setTextViewText(
                    R.id.widget_task_list_summary,
                    "长按小组件拖动边框可自由调整为紧凑条（4×1）或大看板（4×4）"
                )
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildCompletePendingIntent(
            context: Context,
            memoId: String,
            memoTitle: String
        ): PendingIntent {
            val completeIntent = Intent(context, MemoAlarmReceiver::class.java).apply {
                action = MemoAlarmScheduler.ACTION_MARK_COMPLETE
                putExtra("memo_id", memoId)
                putExtra("memo_title", memoTitle)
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
