package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.TodayProgress
import com.example.data.local.TodayProgressCalculator
import com.example.data.local.TodayRecurringCompletionLedger
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.data.model.PresetCategories
import com.example.data.repository.MemoRepository
import com.example.system.CampusAcademicHelper
import com.example.system.CustomAiClient
import com.example.system.CustomAiConfig
import com.example.system.DDLNotificationHelper
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import com.example.ui.home.MilestoneProjectGroup
import com.example.ui.home.extractMilestoneGroups
import com.example.ui.settings.MemoSortOrder
import com.example.widget.DDLAppWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class TaskStatusFilter(val label: String) {
    ALL("全部"),
    PENDING("待完成"),
    COMPLETED("已完成")
}

enum class CalendarViewMode(val label: String) {
    MONTH("月视图"),
    HEATMAP("热力图"),
    WEEK("周视图"),
    DAY("日视图")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PlannerEngineMode(val label: String, val badge: String) {
    SCHEME_A_CLOUD_AI("AI 智能拆解", "AI 规划"),
    SCHEME_C_LOCAL_CALCULATOR("倒推排期", "倒推排期")
}

enum class LocalStudyTemplate(
    val label: String,
    val defaultCategory: String,
    val description: String
) {
    AUTO_DETECT(
        label = "智能识别",
        defaultCategory = "学习计划",
        description = "根据目标内容自动匹配最合适的阶段拆解模板"
    ),
    CHAPTER_AUTO(
        label = "章节切分",
        defaultCategory = "课程作业",
        description = "用顿号、逗号或换行分隔多个章节，自动按周期平摊"
    ),
    EXAM_REVIEW(
        label = "考试复习",
        defaultCategory = "考试复习",
        description = "考纲梳理 → 核心精读 → 真题实训 → 错题冲刺"
    ),
    CODING_PROJECT(
        label = "编程课设",
        defaultCategory = "课程作业",
        description = "环境搭建 → 核心模块 → 功能实现 → 联调测试 → 答辩报告"
    ),
    PAPER_REPORT(
        label = "论文报告",
        defaultCategory = "科研实验",
        description = "文献大纲 → 初稿撰写 → 实验图表 → 格式定稿"
    ),
    GENERAL_STUDY(
        label = "学习计划",
        defaultCategory = "个人",
        description = "目标拆解 → 核心推进 → 复盘巩固 → 总结验收"
    )
}

enum class DailyEffortIntensity(
    val id: String,
    val label: String,
    val hoursLabel: String,
    val promptHint: String
) {
    LIGHT("LIGHT", "轻度", "1h/天", "轻度投入（约 1 小时/天，任务粒度偏小、节奏舒缓，避免单日过载）"),
    NORMAL("NORMAL", "常规", "2h/天", "常规投入（约 2 小时/天，均衡稳步推进）"),
    SPRINT("SPRINT", "冲刺", "4h/天", "冲刺投入（约 4 小时/天，允许高强度连续攻关）")
}

data class SuggestedSubtask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val category: String,
    val daysFromNow: Int,
    val priority: Long,
    val isSelected: Boolean = true
)

data class MemoSnackbarEvent(
    val id: Long = System.nanoTime(),
    val message: String,
    val actionLabel: String? = null,
    val isUndoable: Boolean = false
)

sealed interface AiPlannerState {
    data object Idle : AiPlannerState
    data object Thinking : AiPlannerState
    data class Success(
        val projectTitle: String,
        val summary: String,
        val subtasks: List<SuggestedSubtask>,
        val engineUsed: PlannerEngineMode = PlannerEngineMode.SCHEME_A_CLOUD_AI,
        val generationToken: Long = System.currentTimeMillis(),
        val appliedTemplate: LocalStudyTemplate? = null,
        val wasAutoDetected: Boolean = false,
        val sourceGoal: String = "",
        val sourceTotalDays: Int = 14
    ) : AiPlannerState
    data class Error(
        val message: String,
        val needsApiConfig: Boolean = false
    ) : AiPlannerState
}

@Immutable
data class HomeDerivedState(
    val urgentDdlList: List<MemoItem> = emptyList(),
    val overdueMemos: List<MemoItem> = emptyList(),
    val todayMemos: List<MemoItem> = emptyList(),
    val todayProgress: TodayProgress = TodayProgress(),
    val milestoneGroups: List<MilestoneProjectGroup> = emptyList(),
    val sortedFilteredMemos: List<MemoItem> = emptyList()
)

class MemoViewModel(
    private val repository: MemoRepository,
    private val currentUserId: String,
    private val recurringLedger: TodayRecurringCompletionLedger? = null,
    initialStatusFilter: TaskStatusFilter = TaskStatusFilter.ALL
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("全部")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _statusFilter = MutableStateFlow(initialStatusFilter)
    val statusFilter: StateFlow<TaskStatusFilter> = _statusFilter.asStateFlow()

    private val _calendarViewMode = MutableStateFlow(CalendarViewMode.MONTH)
    val calendarViewMode: StateFlow<CalendarViewMode> = _calendarViewMode.asStateFlow()

    private val _selectedDateMillis = MutableStateFlow(normalizeToStartOfDay(System.currentTimeMillis()))
    val selectedDateMillis: StateFlow<Long> = _selectedDateMillis.asStateFlow()

    private val _currentTimeMillis = MutableStateFlow(System.currentTimeMillis())
    val currentTimeMillis: StateFlow<Long> = _currentTimeMillis.asStateFlow()

    private val _memoSortOrder = MutableStateFlow(MemoSortOrder.BY_DEADLINE)

    private val fallbackCompletedRecurringIds = MutableStateFlow<Set<String>>(emptySet())
    private val completedRecurringIdsToday: StateFlow<Set<String>> =
        recurringLedger?.completedIdsToday ?: fallbackCompletedRecurringIds.asStateFlow()

    private val _snackbarEvents = Channel<MemoSnackbarEvent>(Channel.BUFFERED)
    val snackbarEvents: Flow<MemoSnackbarEvent> = _snackbarEvents.receiveAsFlow()

    private sealed interface UndoableAction {
        data class RestoreDeletedMemo(val memo: MemoItem) : UndoableAction
        data class RevertMemoUpdate(
            val previousMemo: MemoItem,
            val label: String,
            val recordedRecurringTodayId: String? = null
        ) : UndoableAction
    }

    private var pendingUndoAction: UndoableAction? = null

    private val _aiPlannerState = MutableStateFlow<AiPlannerState>(AiPlannerState.Idle)
    val aiPlannerState: StateFlow<AiPlannerState> = _aiPlannerState.asStateFlow()

    private var hasSyncedAlarmsOnStartup = false

    fun createAiMemoGateway(context: Context): com.example.system.ai.AiMemoExecutionGateway {
        return com.example.system.ai.AndroidAiMemoExecutionGateway(context, repository)
    }

    private fun emitSnackbar(message: String, undoable: Boolean = false) {
        _snackbarEvents.trySend(
            MemoSnackbarEvent(
                message = message,
                actionLabel = if (undoable) "撤销" else null,
                isUndoable = undoable
            )
        )
    }

    private fun recordRecurringCompletedToday(memoId: String, nowMillis: Long) {
        if (recurringLedger != null) {
            recurringLedger.recordCompleted(memoId, nowMillis)
        } else {
            fallbackCompletedRecurringIds.value = fallbackCompletedRecurringIds.value + memoId
        }
    }

    private fun removeRecurringCompletedToday(memoId: String, nowMillis: Long) {
        if (recurringLedger != null) {
            recurringLedger.removeCompleted(memoId, nowMillis)
        } else {
            fallbackCompletedRecurringIds.value = fallbackCompletedRecurringIds.value - memoId
        }
    }

    val memosState: StateFlow<UiState<List<MemoItem>>> = repository.observeMemos(currentUserId)
        .map<List<MemoItem>, UiState<List<MemoItem>>> { UiState.Success(it) }
        .catch { error ->
            Log.w(TAG, "Error observing memos", error)
            emit(UiState.Error(error.localizedMessage ?: "无法加载云端备忘数据"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val categoriesState: StateFlow<List<CategoryTag>> = repository.observeCustomCategories(currentUserId)
        .catch { error ->
            Log.w(TAG, "Error observing custom categories", error)
            emit(PresetCategories.DEFAULT_LIST)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PresetCategories.DEFAULT_LIST
        )

    val filteredMemos: StateFlow<List<MemoItem>> = combine(
        memosState,
        _searchQuery,
        _selectedCategory,
        _statusFilter
    ) { state, query, category, status ->
        val list = (state as? UiState.Success)?.data ?: emptyList()
        list.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.plainContent.contains(query, ignoreCase = true) ||
                item.category.contains(query, ignoreCase = true)

            val matchesCategory = category == "全部" || item.category == category

            val matchesStatus = when (status) {
                TaskStatusFilter.ALL -> true
                TaskStatusFilter.PENDING -> !item.isCompleted
                TaskStatusFilter.COMPLETED -> item.isCompleted
            }

            matchesQuery && matchesCategory && matchesStatus
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val uncompletedMemos: StateFlow<List<MemoItem>> = memosState
        .map { state ->
            val list = (state as? UiState.Success)?.data ?: emptyList()
            list.filter { !it.isCompleted }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val homeDerivedState: StateFlow<HomeDerivedState> = combine(
        memosState,
        filteredMemos,
        _currentTimeMillis,
        _memoSortOrder,
        completedRecurringIdsToday
    ) { state, filtered, nowMs, sortOrder, recurringDoneIds ->
        val all = (state as? UiState.Success)?.data ?: emptyList()
        val urgentDdlList = all.filter {
            !it.isCompleted && MemoTimeEngine.effectiveDeadlineMillis(it) > 0L && it.showInCountdown
        }.sortedWith(
            compareBy<MemoItem> { memo ->
                when (MemoTimeEngine.resolvePhase(memo, nowMs)) {
                    MemoLifecyclePhase.OVERDUE -> 0
                    MemoLifecyclePhase.IN_PROGRESS -> 1
                    MemoLifecyclePhase.UPCOMING -> 2
                    MemoLifecyclePhase.ALL_DAY_TODAY -> 3
                    MemoLifecyclePhase.ALL_DAY_UPCOMING -> 4
                    MemoLifecyclePhase.NO_DEADLINE -> 5
                }
            }.thenByDescending { it.category == "考试复习" || it.priority >= 3L }
                .thenBy { MemoTimeEngine.effectiveDeadlineMillis(it) }
        )

        val overdueMemos = all.filter {
            !it.isCompleted && MemoTimeEngine.resolvePhase(it, nowMs) == MemoLifecyclePhase.OVERDUE
        }.sortedBy { MemoTimeEngine.effectiveDeadlineMillis(it) }

        val todayMemos = all.filter { memo ->
            MemoTimeEngine.isMemoOnDay(memo, nowMs)
        }.sortedWith(
            compareBy<MemoItem> { it.isCompleted }
                .thenBy { if (it.isAllDay) 1 else 0 }
                .thenBy {
                    val startMs = MemoTimeEngine.effectiveStartMillis(it)
                    val endMs = MemoTimeEngine.effectiveDeadlineMillis(it)
                    if (startMs in 1 until endMs) startMs else endMs
                }
                .thenByDescending { it.priority }
        )

        val todayProgress = TodayProgressCalculator.computeTodayProgress(
            allMemos = all,
            nowMillis = nowMs,
            completedRecurringIdsToday = recurringDoneIds
        )

        val milestoneGroups = extractMilestoneGroups(all)

        val sortedFilteredMemos = when (sortOrder) {
            MemoSortOrder.BY_DEADLINE -> filtered.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
            )
            MemoSortOrder.BY_PRIORITY -> filtered.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenByDescending { it.priority }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
            )
            MemoSortOrder.BY_CATEGORY -> filtered.sortedWith(
                compareBy<MemoItem> { it.isCompleted }
                    .thenBy { it.category }
                    .thenBy {
                        val eff = MemoTimeEngine.effectiveDeadlineMillis(it)
                        if (eff > 0L) eff else Long.MAX_VALUE
                    }
            )
        }

        HomeDerivedState(
            urgentDdlList = urgentDdlList,
            overdueMemos = overdueMemos,
            todayMemos = todayMemos,
            todayProgress = todayProgress,
            milestoneGroups = milestoneGroups,
            sortedFilteredMemos = sortedFilteredMemos
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = HomeDerivedState()
    )

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                val now = System.currentTimeMillis()
                _currentTimeMillis.value = now
                recurringLedger?.refreshForDay(now)
                val currentList = (memosState.value as? UiState.Success)?.data.orEmpty()
                currentList.forEach { memo ->
                    val rolled = MemoTimeEngine.rollRecurringMemoIfNeeded(memo, now)
                    if (rolled != null) {
                        repository.updateMemo(rolled)
                    }
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
    }

    fun selectStatusFilter(filter: TaskStatusFilter) {
        _statusFilter.value = filter
    }

    fun setMemoSortOrder(order: MemoSortOrder) {
        if (_memoSortOrder.value != order) {
            _memoSortOrder.value = order
        }
    }

    fun setCalendarViewMode(mode: CalendarViewMode) {
        _calendarViewMode.value = mode
    }

    fun selectCalendarDate(dateMillis: Long) {
        _selectedDateMillis.value = normalizeToStartOfDay(dateMillis)
    }

    fun syncSystemOutputs(context: Context, memos: List<MemoItem>) {
        val now = System.currentTimeMillis()
        val effectiveList = memos.map { memo ->
            val rolled = MemoTimeEngine.rollRecurringMemoIfNeeded(memo, now)
            if (rolled != null) {
                viewModelScope.launch {
                    repository.updateMemo(rolled).onSuccess {
                        if (rolled.reminderOffsetMinutes >= 0) {
                            MemoAlarmScheduler.scheduleReminder(context, rolled)
                        }
                    }
                }
                rolled
            } else {
                memo
            }
        }
        DDLNotificationHelper.updateOngoingDDLNotification(context, effectiveList)
        DDLAppWidgetProvider.syncWidgetCacheAndRefresh(context, effectiveList)
        if (!hasSyncedAlarmsOnStartup) {
            hasSyncedAlarmsOnStartup = true
            val appCtx = context.applicationContext
            val snapshot = effectiveList
            viewModelScope.launch(Dispatchers.IO) {
                com.example.system.DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(appCtx)
                MemoAlarmScheduler.scheduleNextDailyPulse(appCtx)
                if (snapshot.isNotEmpty()) {
                    MemoAlarmScheduler.rescheduleAllActiveReminders(appCtx, snapshot.filter { !it.isCompleted })
                }
            }
        }
    }

    fun saveMemo(
        context: Context,
        existingId: String?,
        title: String,
        plainContent: String,
        styleSpansJson: String,
        imageUrisJson: String,
        category: String,
        isAllDay: Boolean = false,
        startTimeMillis: Long = 0L,
        deadlineMillis: Long,
        reminderMillis: Long,
        reminderOffsetMinutes: Int = 5,
        reminderMode: String = "NOTIFICATION",
        repeatRule: String = "一次性日程",
        location: String = "",
        isCompleted: Boolean,
        isPinnedToNotification: Boolean,
        showInCountdown: Boolean = true,
        priority: Long,
        estimatedPomodoros: Int = 0
    ) {
        viewModelScope.launch {
            val rawStart = if (deadlineMillis <= 0L) {
                0L
            } else if (isAllDay) {
                MemoTimeEngine.normalizeToStartOfDay(startTimeMillis)
            } else {
                startTimeMillis
            }
            val rawEnd = if (deadlineMillis <= 0L) {
                0L
            } else if (isAllDay) {
                MemoTimeEngine.normalizeToEndOfDay(deadlineMillis.coerceAtLeast(rawStart))
            } else {
                deadlineMillis
            }
            val effectiveReminderOffset = if (rawEnd <= 0L) -1 else reminderOffsetMinutes
            val normalizedDraft = MemoTimeEngine.normalizeMemoBounds(
                MemoItem(
                    isAllDay = isAllDay,
                    startTimeMillis = rawStart,
                    deadlineMillis = rawEnd,
                    reminderOffsetMinutes = effectiveReminderOffset,
                    repeatRule = repeatRule,
                    isCompleted = isCompleted
                )
            )
            val normStart = normalizedDraft.startTimeMillis
            val normEnd = normalizedDraft.deadlineMillis
            val rawTargetMillis = if (effectiveReminderOffset < 0) {
                0L
            } else {
                MemoTimeEngine.computePrimaryReminderMillis(
                    isAllDay = isAllDay,
                    startTimeMillis = normStart,
                    deadlineMillis = normEnd,
                    reminderOffsetMinutes = effectiveReminderOffset
                )
            }
            val normReminder = if (effectiveReminderOffset < 0) {
                0L
            } else if (rawTargetMillis > 0L) {
                rawTargetMillis
            } else {
                reminderMillis
            }

            if (existingId.isNullOrBlank()) {
                val result = repository.createMemo(
                    title = title,
                    plainContent = plainContent,
                    styleSpansJson = styleSpansJson,
                    imageUrisJson = imageUrisJson,
                    category = category,
                    isAllDay = isAllDay,
                    startTimeMillis = normStart,
                    deadlineMillis = normEnd,
                    reminderMillis = normReminder,
                    reminderOffsetMinutes = effectiveReminderOffset,
                    reminderMode = reminderMode,
                    repeatRule = repeatRule,
                    location = location,
                    isCompleted = isCompleted,
                    isPinnedToNotification = isPinnedToNotification,
                    showInCountdown = showInCountdown,
                    priority = priority,
                    estimatedPomodoros = estimatedPomodoros.coerceIn(0, 12)
                )
                result.onSuccess { newId ->
                    val createdItem = MemoItem(
                        id = newId,
                        userId = currentUserId,
                        title = title,
                        plainContent = plainContent,
                        category = category,
                        isAllDay = isAllDay,
                        startTimeMillis = normStart,
                        deadlineMillis = normEnd,
                        reminderMillis = normReminder,
                        reminderOffsetMinutes = effectiveReminderOffset,
                        reminderMode = reminderMode,
                        repeatRule = repeatRule,
                        location = location,
                        showInCountdown = showInCountdown,
                        priority = priority,
                        estimatedPomodoros = estimatedPomodoros.coerceIn(0, 12)
                    )
                    val now = System.currentTimeMillis()
                    val smartConfig = com.example.system.SmartDdlReminderConfig.load(context)
                    val hasSmartGradient = smartConfig.appliesTo(createdItem)
                    val isRecurring = MemoTimeEngine.isRecurring(createdItem)
                    if ((normReminder > now || reminderMode == "NOTIFICATION_CONTINUOUS" || hasSmartGradient || isRecurring) && !isCompleted && effectiveReminderOffset >= 0) {
                        MemoAlarmScheduler.scheduleReminder(context, createdItem)
                        MemoAlarmScheduler.scheduleNextDailyPulse(context)
                        com.example.system.DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(context)
                    }
                    if (reminderMode.startsWith("NOTIFICATION") && effectiveReminderOffset >= 0 && !isCompleted &&
                        rawTargetMillis in (now - 30_000L)..now
                    ) {
                        com.example.system.DDLReminderGuardianWorker.markStageNotified(context, newId, rawTargetMillis)
                        DDLNotificationHelper.showAlarmTriggeredNotification(
                            context = context,
                            memoId = newId,
                            title = title,
                            category = category,
                            content = plainContent,
                            deadlineMillis = normEnd,
                            isAllDay = isAllDay,
                            startTimeMillis = normStart,
                            stageTargetMillis = rawTargetMillis,
                            reminderMode = reminderMode
                        )
                    }
                    emitSnackbar(
                        buildSaveFeedbackMessage(
                            context = context,
                            prefix = "已保存",
                            reminderOffsetMinutes = effectiveReminderOffset,
                            reminderMode = reminderMode,
                            reminderMillis = normReminder,
                            smartConfig = if (hasSmartGradient) smartConfig else null
                        )
                    )
                }.onFailure { e ->
                    emitSnackbar("保存失败：${e.localizedMessage ?: "请重试"}")
                }
            } else {
                val existingMemo = (memosState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == existingId }
                val updatedItem = MemoItem(
                    id = existingId,
                    userId = currentUserId,
                    title = title,
                    plainContent = plainContent,
                    styleSpansJson = styleSpansJson,
                    imageUrisJson = imageUrisJson,
                    category = category,
                    isAllDay = isAllDay,
                    startTimeMillis = normStart,
                    deadlineMillis = normEnd,
                    reminderMillis = normReminder,
                    reminderOffsetMinutes = effectiveReminderOffset,
                    reminderMode = reminderMode,
                    repeatRule = repeatRule,
                    location = location,
                    isCompleted = isCompleted,
                    isPinnedToNotification = isPinnedToNotification,
                    showInCountdown = showInCountdown,
                    priority = priority,
                    focusedMinutes = existingMemo?.focusedMinutes ?: 0,
                    estimatedPomodoros = estimatedPomodoros.coerceIn(0, 12),
                    projectId = existingMemo?.projectId.orEmpty(),
                    projectTitle = existingMemo?.projectTitle.orEmpty()
                )
                val result = repository.updateMemo(updatedItem)
                result.onSuccess {
                    val now = System.currentTimeMillis()
                    val smartConfig = com.example.system.SmartDdlReminderConfig.load(context)
                    val hasSmartGradient = smartConfig.appliesTo(updatedItem)
                    val isRecurring = MemoTimeEngine.isRecurring(updatedItem)
                    if ((normReminder > now || reminderMode == "NOTIFICATION_CONTINUOUS" || hasSmartGradient || isRecurring) && !isCompleted && effectiveReminderOffset >= 0) {
                        MemoAlarmScheduler.scheduleReminder(context, updatedItem)
                        MemoAlarmScheduler.scheduleNextDailyPulse(context)
                        com.example.system.DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(context)
                    } else {
                        MemoAlarmScheduler.cancelReminder(context, existingId)
                    }
                    if (reminderMode.startsWith("NOTIFICATION") && effectiveReminderOffset >= 0 && !isCompleted &&
                        rawTargetMillis in (now - 30_000L)..now
                    ) {
                        com.example.system.DDLReminderGuardianWorker.markStageNotified(context, existingId, rawTargetMillis)
                        DDLNotificationHelper.showAlarmTriggeredNotification(
                            context = context,
                            memoId = existingId,
                            title = title,
                            category = category,
                            content = plainContent,
                            deadlineMillis = normEnd,
                            isAllDay = isAllDay,
                            startTimeMillis = normStart,
                            stageTargetMillis = rawTargetMillis,
                            reminderMode = reminderMode
                        )
                    }
                    emitSnackbar(
                        buildSaveFeedbackMessage(
                            context = context,
                            prefix = "已更新",
                            reminderOffsetMinutes = effectiveReminderOffset,
                            reminderMode = reminderMode,
                            reminderMillis = normReminder,
                            smartConfig = if (hasSmartGradient) smartConfig else null
                        )
                    )
                }.onFailure { e ->
                    emitSnackbar("更新失败：${e.localizedMessage}")
                }
            }
        }
    }

    private fun buildSaveFeedbackMessage(
        context: Context,
        prefix: String,
        reminderOffsetMinutes: Int,
        reminderMode: String,
        reminderMillis: Long,
        smartConfig: com.example.system.SmartDdlReminderConfig? = null
    ): String {
        if (reminderOffsetMinutes < 0) return prefix
        val hasSmartGradient = smartConfig != null && smartConfig.enabled && smartConfig.tiersMinutes.isNotEmpty()
        if (!hasSmartGradient && reminderMillis <= 0L) return prefix

        val hasNotifPerm = DDLNotificationHelper.hasNotificationPermission(context)
        if (!hasNotifPerm) {
            return "$prefix（尚未开启通知权限，暂无法推送提醒）"
        }

        val canExactAlarm = com.example.system.OemKeepAliveHelper.canScheduleExactAlarms(context)
        if (!canExactAlarm) {
            return "$prefix（尚未授权精确闹钟，当前仅推送通知提醒）"
        }

        if (hasSmartGradient && smartConfig != null) {
            return if (smartConfig.useSystemAlarmClock || reminderMode == "ALARM") {
                "$prefix，将在截止前按梯度提醒并联动系统闹钟"
            } else {
                "$prefix，已注册 ${smartConfig.tiersMinutes.size} 级智能提醒梯度"
            }
        }

        val now = System.currentTimeMillis()
        return when (reminderMode) {
            "NOTIFICATION_CONTINUOUS" -> {
                "$prefix，已开启持续提醒（${MemoAlarmScheduler.formatContinuousScheduleSummary(reminderOffsetMinutes)}）"
            }
            "ALARM" -> {
                "$prefix，将于 ${MemoAlarmScheduler.formatDateTime(reminderMillis)} 联动系统闹钟提醒"
            }
            else -> {
                if (reminderMillis > now) {
                    "$prefix，将于 ${MemoAlarmScheduler.formatDateTime(reminderMillis)} 准时推送提醒"
                } else {
                    prefix
                }
            }
        }
    }

    fun toggleCompletion(context: Context, memo: MemoItem) {
        if (!memo.isCompleted && MemoTimeEngine.isRecurring(memo)) {
            viewModelScope.launch {
                val now = System.currentTimeMillis()
                val wasOnToday = MemoTimeEngine.isMemoOnDay(memo, now)
                val rolledMemo = MemoTimeEngine.advanceMemoToNextCycle(memo, now)
                repository.updateMemo(rolledMemo).onSuccess {
                    if (wasOnToday) {
                        recordRecurringCompletedToday(memo.id, now)
                    }
                    pendingUndoAction = UndoableAction.RevertMemoUpdate(
                        previousMemo = memo,
                        label = "已撤销周期顺延，恢复「${memo.title}」原截止时间",
                        recordedRecurringTodayId = if (wasOnToday) memo.id else null
                    )
                    if (rolledMemo.reminderOffsetMinutes >= 0) {
                        MemoAlarmScheduler.scheduleReminder(context, rolledMemo)
                    }
                    emitSnackbar(
                        message = "已完成本期「${memo.title}」，自动顺延至下周期（${MemoAlarmScheduler.formatDateTime(rolledMemo.deadlineMillis)}）",
                        undoable = true
                    )
                }
            }
            return
        }

        val nextState = !memo.isCompleted
        viewModelScope.launch {
            repository.toggleMemoCompletion(memo.id, nextState)
                .onSuccess {
                    pendingUndoAction = UndoableAction.RevertMemoUpdate(
                        previousMemo = memo,
                        label = "已撤销操作，恢复「${memo.title}」状态"
                    )
                    if (nextState) {
                        MemoAlarmScheduler.cancelReminder(context, memo.id)
                        emitSnackbar("已完成「${memo.title}」", undoable = true)
                    } else {
                        if (memo.reminderOffsetMinutes >= 0) {
                            MemoAlarmScheduler.scheduleReminder(context, memo.copy(isCompleted = false))
                        }
                        emitSnackbar("已恢复待办「${memo.title}」", undoable = true)
                    }
                }
        }
    }

    fun togglePinToNotification(memo: MemoItem) {
        val nextPin = !memo.isPinnedToNotification
        viewModelScope.launch {
            repository.toggleMemoPin(memo.id, nextPin)
                .onSuccess {
                    emitSnackbar(
                        if (nextPin) {
                            "已固定至通知栏常驻展示"
                        } else {
                            "已取消通知栏常驻"
                        }
                    )
                }
        }
    }

    fun addFocusedMinutesToMemo(memoId: String, deltaMinutes: Int) {
        if (memoId.isBlank() || deltaMinutes <= 0) return
        viewModelScope.launch {
            repository.addFocusedMinutes(memoId, deltaMinutes)
        }
    }

    fun syncFocusedMinutesFromPomodoro(memoId: String, deltaMinutes: Int) {
        if (memoId.isBlank() || deltaMinutes <= 0) return
        viewModelScope.launch {
            repository.syncFocusedMinutesFromEngine(memoId, deltaMinutes)
        }
    }

    fun deleteMemo(context: Context, memo: MemoItem) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            MemoAlarmScheduler.cancelReminder(context, memo.id)
            repository.deleteMemo(memo.id)
                .onSuccess {
                    removeRecurringCompletedToday(memo.id, now)
                    pendingUndoAction = UndoableAction.RestoreDeletedMemo(memo)
                    emitSnackbar("已删除「${memo.title}」", undoable = true)
                }
                .onFailure { e ->
                    emitSnackbar("删除失败：${e.localizedMessage}")
                }
        }
    }

    fun undoLastAction(context: Context) {
        val action = pendingUndoAction ?: return
        pendingUndoAction = null
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            when (action) {
                is UndoableAction.RestoreDeletedMemo -> {
                    val m = action.memo
                    repository.createMemo(
                        title = m.title,
                        plainContent = m.plainContent,
                        styleSpansJson = m.styleSpansJson,
                        imageUrisJson = m.imageUrisJson,
                        category = m.category,
                        isAllDay = m.isAllDay,
                        startTimeMillis = m.startTimeMillis,
                        deadlineMillis = m.deadlineMillis,
                        reminderMillis = m.reminderMillis,
                        reminderOffsetMinutes = m.reminderOffsetMinutes,
                        reminderMode = m.reminderMode,
                        repeatRule = m.repeatRule,
                        location = m.location,
                        isCompleted = m.isCompleted,
                        isPinnedToNotification = m.isPinnedToNotification,
                        showInCountdown = m.showInCountdown,
                        priority = m.priority,
                        focusedMinutes = m.focusedMinutes,
                        estimatedPomodoros = m.estimatedPomodoros,
                        projectId = m.projectId,
                        projectTitle = m.projectTitle
                    ).onSuccess { newId ->
                        val restored = m.copy(id = newId)
                        if (!restored.isCompleted && restored.reminderOffsetMinutes >= 0) {
                            MemoAlarmScheduler.scheduleReminder(context, restored)
                        }
                        emitSnackbar("已撤销删除，恢复「${m.title}」")
                    }
                }
                is UndoableAction.RevertMemoUpdate -> {
                    val prev = action.previousMemo
                    repository.updateMemo(prev).onSuccess {
                        action.recordedRecurringTodayId?.let { recId ->
                            removeRecurringCompletedToday(recId, now)
                        }
                        if (!prev.isCompleted && prev.reminderOffsetMinutes >= 0) {
                            MemoAlarmScheduler.scheduleReminder(context, prev)
                        } else if (prev.isCompleted) {
                            MemoAlarmScheduler.cancelReminder(context, prev.id)
                        }
                        emitSnackbar(action.label)
                    }
                }
            }
        }
    }

    fun addCustomCategory(name: String, colorHex: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createCategory(name.trim(), colorHex)
                .onSuccess {
                    _selectedCategory.value = name.trim()
                    emitSnackbar("已添加分类标签「${name.trim()}」")
                }
        }
    }

    fun deleteCategory(category: CategoryTag) {
        viewModelScope.launch {
            repository.deleteCategory(category.name)
                .onSuccess {
                    if (_selectedCategory.value == category.name) {
                        _selectedCategory.value = "全部"
                    }
                    emitSnackbar("已删除分类标签「${category.name}」")
                }
                .onFailure { e ->
                    emitSnackbar("删除标签失败：${e.localizedMessage ?: "请重试"}")
                }
        }
    }

    fun restoreDefaultCategories() {
        viewModelScope.launch {
            repository.restoreDefaultCategories()
                .onSuccess { restoredCount ->
                    emitSnackbar(
                        if (restoredCount > 0) {
                            "已恢复 $restoredCount 个默认分类标签"
                        } else {
                            "默认分类标签已全部存在，无需恢复"
                        }
                    )
                }
                .onFailure { e ->
                    emitSnackbar("恢复默认标签失败：${e.localizedMessage ?: "请重试"}")
                }
        }
    }


    fun postponeMemoOneDay(context: Context, memo: MemoItem) {
        postponeMemoByHours(context, memo, 24)
    }

    fun postponeMemoByHours(context: Context, memo: MemoItem, hoursOffset: Int) {
        viewModelScope.launch {
            val offsetMs = hoursOffset.toLong() * 3600_000L
            val now = System.currentTimeMillis()
            val effEnd = MemoTimeEngine.effectiveDeadlineMillis(memo)
            val baseDeadline = if (effEnd > now) effEnd else now
            val newDeadline = baseDeadline + offsetMs
            val updated = MemoTimeEngine.shiftMemoSchedule(memo, newDeadline, now)
            repository.updateMemo(updated).onSuccess {
                pendingUndoAction = UndoableAction.RevertMemoUpdate(memo, "已撤销顺延，恢复「${memo.title}」原截止时间")
                if (!updated.isCompleted && updated.reminderOffsetMinutes >= 0) {
                    MemoAlarmScheduler.scheduleReminder(context, updated)
                }
                val label = when {
                    hoursOffset % (24 * 7) == 0 -> "${hoursOffset / (24 * 7)} 周"
                    hoursOffset % 24 == 0 -> "${hoursOffset / 24} 天"
                    else -> "$hoursOffset 小时"
                }
                emitSnackbar(
                    message = "已顺延 $label 至 ${MemoAlarmScheduler.formatDateTime(updated.deadlineMillis)}",
                    undoable = true
                )
            }
        }
    }

    fun postponeMemoToCustomDeadline(context: Context, memo: MemoItem, newDeadline: Long) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val updated = MemoTimeEngine.shiftMemoSchedule(memo, newDeadline, now)
            repository.updateMemo(updated).onSuccess {
                pendingUndoAction = UndoableAction.RevertMemoUpdate(memo, "已撤销顺延，恢复「${memo.title}」原截止时间")
                if (!updated.isCompleted && updated.reminderOffsetMinutes >= 0) {
                    MemoAlarmScheduler.scheduleReminder(context, updated)
                }
                emitSnackbar(
                    message = "已顺延至 ${MemoAlarmScheduler.formatDateTime(updated.deadlineMillis)}",
                    undoable = true
                )
            }
        }
    }

    fun postponeAllOverdueMemos(context: Context, overdueMemos: List<MemoItem>) {
        if (overdueMemos.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val dayMs = 24L * 3600_000L
            overdueMemos.forEach { memo ->
                val updated = if (MemoTimeEngine.isRecurring(memo)) {
                    MemoTimeEngine.advanceMemoToNextCycle(memo, now)
                } else {
                    val origCal = Calendar.getInstance().apply {
                        timeInMillis = MemoTimeEngine.effectiveDeadlineMillis(memo).takeIf { it > 0L } ?: now
                    }
                    val targetCal = Calendar.getInstance().apply {
                        timeInMillis = now + dayMs
                        set(Calendar.HOUR_OF_DAY, origCal.get(Calendar.HOUR_OF_DAY))
                        set(Calendar.MINUTE, origCal.get(Calendar.MINUTE))
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val newDeadline = targetCal.timeInMillis.coerceAtLeast(now + 2 * 3600_000L)
                    MemoTimeEngine.shiftMemoSchedule(memo, newDeadline, now)
                }
                repository.updateMemo(updated)
                if (!updated.isCompleted && updated.reminderOffsetMinutes >= 0) {
                    MemoAlarmScheduler.scheduleReminder(context, updated)
                }
            }
            emitSnackbar("已将 ${overdueMemos.size} 项逾期任务顺延至明天同一时段")
        }
    }

    fun clearCompletedMemos(context: Context, completedMemos: List<MemoItem>) {
        if (completedMemos.isEmpty()) {
            emitSnackbar("当前没有已完成的归档事项需要清理")
            return
        }
        viewModelScope.launch {
            completedMemos.forEach { memo ->
                MemoAlarmScheduler.cancelReminder(context, memo.id)
                repository.deleteMemo(memo.id)
            }
            emitSnackbar("已清理 ${completedMemos.size} 项已完成事项，释放存储空间")
        }
    }

    fun batchCompleteMemos(context: Context, memos: List<MemoItem>) {
        if (memos.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            var rolledCount = 0
            var completedCount = 0
            memos.forEach { memo ->
                if (!memo.isCompleted) {
                    if (MemoTimeEngine.isRecurring(memo)) {
                        val wasOnToday = MemoTimeEngine.isMemoOnDay(memo, now)
                        val rolled = MemoTimeEngine.advanceMemoToNextCycle(memo, now)
                        repository.updateMemo(rolled).onSuccess {
                            if (wasOnToday) {
                                recordRecurringCompletedToday(memo.id, now)
                            }
                        }
                        if (rolled.reminderOffsetMinutes >= 0) {
                            MemoAlarmScheduler.scheduleReminder(context, rolled)
                        }
                        rolledCount++
                    } else {
                        repository.toggleMemoCompletion(memo.id, true)
                        MemoAlarmScheduler.cancelReminder(context, memo.id)
                        completedCount++
                    }
                }
            }
            emitSnackbar(
                when {
                    rolledCount > 0 && completedCount > 0 -> {
                        "已完成 $completedCount 项待办，另有 $rolledCount 项周期日程已自动顺延至下周期"
                    }
                    rolledCount > 0 -> {
                        "已完成本期 $rolledCount 项周期日程，并自动顺延至下周期"
                    }
                    else -> {
                        "已批量完成 ${memos.size} 项待办"
                    }
                }
            )
        }
    }

    fun batchPostponeMemosOneDay(context: Context, memos: List<MemoItem>) {
        if (memos.isEmpty()) return
        viewModelScope.launch {
            val dayMs = 24L * 3600_000L
            val now = System.currentTimeMillis()
            memos.forEach { memo ->
                val effEnd = MemoTimeEngine.effectiveDeadlineMillis(memo)
                val baseDeadline = if (effEnd > now) effEnd else now
                val newDeadline = baseDeadline + dayMs
                val updated = MemoTimeEngine.shiftMemoSchedule(memo, newDeadline, now)
                repository.updateMemo(updated)
                if (!updated.isCompleted && updated.reminderOffsetMinutes >= 0) {
                    MemoAlarmScheduler.scheduleReminder(context, updated)
                }
            }
            emitSnackbar("已将选中的 ${memos.size} 项待办顺延 1 天")
        }
    }

    fun batchDeleteMemos(context: Context, memos: List<MemoItem>) {
        if (memos.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            memos.forEach { memo ->
                MemoAlarmScheduler.cancelReminder(context, memo.id)
                repository.deleteMemo(memo.id)
                removeRecurringCompletedToday(memo.id, now)
            }
            emitSnackbar("已批量删除 ${memos.size} 项备忘")
        }
    }

    fun exportBackupJson(): String {
        return repository.exportBackupJson()
    }

    fun importBackupJson(context: Context, rawJson: String) {
        viewModelScope.launch {
            repository.importBackupJson(rawJson)
                .onSuccess { (memoCount, catCount, focusCount) ->
                    val currentMemos = (memosState.value as? UiState.Success)?.data ?: emptyList()
                    MemoAlarmScheduler.rescheduleAllActiveReminders(context, currentMemos)
                    emitSnackbar("恢复成功：已导入 $memoCount 条备忘、$catCount 个分类与 $focusCount 条专注记录")
                }
                .onFailure { e ->
                    emitSnackbar("恢复失败：请检查备份 JSON 格式是否正确（${e.localizedMessage ?: "解析异常"}）")
                }
        }
    }

    fun showMessage(msg: String) {
        emitSnackbar(msg)
    }

    fun generateStudyBreakdown(
        context: Context,
        goalDescription: String,
        mode: PlannerEngineMode = PlannerEngineMode.SCHEME_A_CLOUD_AI,
        totalDays: Int = 14,
        template: LocalStudyTemplate = LocalStudyTemplate.CHAPTER_AUTO,
        effortIntensity: DailyEffortIntensity = DailyEffortIntensity.NORMAL
    ) {
        if (goalDescription.isBlank()) return
        val safeTotalDays = totalDays.coerceIn(1, 180)

        if (mode == PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR) {
            _aiPlannerState.value = buildLocalBackwardBreakdown(
                goalDescription = goalDescription,
                totalDays = safeTotalDays,
                template = template
            )
            return
        }

        val config = CustomAiConfig.load(context)
        if (!config.isConfigured) {
            _aiPlannerState.value = AiPlannerState.Error(
                message = "尚未配置大模型 API Key，请先完成接口配置或切换至「倒推排期」。",
                needsApiConfig = true
            )
            return
        }

        // Scheme A: BYOK OpenAI-compatible context-aware structured breakdown
        viewModelScope.launch {
            _aiPlannerState.value = AiPlannerState.Thinking
            try {
                val now = System.currentTimeMillis()
                val dateStr = SimpleDateFormat("yyyy年MM月dd日", Locale.CHINA).format(Date(now))
                val weekdayStr = SimpleDateFormat("EEEE", Locale.CHINA).format(Date(now))
                val weekBadge = CampusAcademicHelper.formatAcademicWeekBadge(context, now)
                val existingMemos = (memosState.value as? UiState.Success)?.data.orEmpty()
                val workloadSummary = buildWorkloadScheduleSummary(
                    memos = existingMemos,
                    nowMillis = now,
                    totalDays = safeTotalDays
                )
                val styleLabel = when (template) {
                    LocalStudyTemplate.AUTO_DETECT -> "智能识别"
                    LocalStudyTemplate.EXAM_REVIEW -> "考试冲刺"
                    LocalStudyTemplate.CODING_PROJECT -> "课程大作业"
                    LocalStudyTemplate.PAPER_REPORT -> "科研论文"
                    LocalStudyTemplate.CHAPTER_AUTO -> "章节切分"
                    LocalStudyTemplate.GENERAL_STUDY -> "通用学习"
                }

                val systemPrompt = """
                    你是一位懂大学生真实作息与日程负荷的学业规划教练。请严格输出单个合法 JSON 对象，不要输出任何额外说明或 Markdown 围栏：
                    {
                      "projectTitle": "精炼项目名（6~18字）",
                      "summary": "1句有洞察的统筹建议（说明排期节奏与避开高峰日的策略，不超过42字）",
                      "subtasks": [
                        {
                          "title": "具体可执行的阶段动作标题（拒绝空洞套话）",
                          "content": "2~3条可直接落地的清单步骤（每条以 ☐ 开头并换行）+ 最后一行写明建议番茄轮次（如：建议专注：3轮番茄钟）",
                          "category": "课程作业 / 考试复习 / 科研实验 / 社团活动 / 个人 / 工作",
                          "daysFromNow": 3,
                          "priority": 2
                        }
                      ]
                    }
                    硬性要求：
                    1. subtasks 数量为 3 到 7 项，严格按 daysFromNow 从小到大递增，范围在 1..${safeTotalDays}，最后一项定在第 ${safeTotalDays} 天。
                    2. 必须结合用户未来日程负荷分布，尽量避开已拥挤的日期（尤其已有考试或多项截止的日子）安排重度阶段。
                    3. 根据每日可投入强度控制单阶段工作量与建议番茄轮次（每轮25分钟）。
                    4. priority 为 1(常规)、2(重要) 或 3(紧急关键)。
                """.trimIndent()

                val userPrompt = """
                    【当前时间】$dateStr（$weekdayStr，$weekBadge）
                    【规划风格】$styleLabel
                    【总时间窗口】距离最终截止还有 $safeTotalDays 天
                    【每日可投入强度】${effortIntensity.promptHint}
                    【现有日程负荷分布】$workloadSummary
                    【用户目标描述】
                    $goalDescription
                """.trimIndent()

                val aiResult = withTimeout(55_000L) {
                    CustomAiClient.chatCompletion(
                        config = config,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        expectJson = true,
                        temperature = 0.3
                    )
                }

                val jsonText = aiResult.getOrElse { err ->
                    val errMsg = err.message ?: "模型请求失败，请检查接口配置或网络状态"
                    val isConfigIssue = errMsg.contains("401") ||
                        errMsg.contains("403") ||
                        errMsg.contains("404") ||
                        errMsg.contains("API Key") ||
                        errMsg.contains("HTTPS")
                    _aiPlannerState.value = AiPlannerState.Error(
                        message = errMsg,
                        needsApiConfig = isConfigIssue
                    )
                    return@launch
                }

                val json = JSONObject(jsonText)
                val cleanPrefix = goalDescription.trim()
                    .split(Regex("[:：\\n]"), limit = 2)
                    .firstOrNull()
                    ?.trim()
                    ?.take(20)
                    .orEmpty()
                val aiProjectTitle = json.optString("projectTitle").trim().take(30)
                    .ifEmpty { cleanPrefix.ifEmpty { goalDescription.trim().take(24).ifEmpty { "阶段计划" } } }
                val summary = json.optString("summary").trim()
                    .ifEmpty { "已结合日程负荷按 $safeTotalDays 天周期生成阶段计划" }
                val array = json.optJSONArray("subtasks")
                if (array == null || array.length() == 0) {
                    _aiPlannerState.value = AiPlannerState.Error(
                        message = "模型未返回有效子任务列表，请重试或切换至「倒推排期」。"
                    )
                    return@launch
                }

                val tasks = mutableListOf<SuggestedSubtask>()
                val count = array.length().coerceAtMost(7)
                for (i in 0 until count) {
                    val obj = array.optJSONObject(i) ?: continue
                    val rawTitle = obj.optString("title", "任务 ${i + 1}").trim()
                        .replace(Regex("^阶段[0-9一二三四五六七八九十]+[：:\\s]*"), "")
                    val formattedTitle = "阶段 ${i + 1}：$rawTitle"

                    val rawContentAny = obj.opt("content")
                    val formattedContent = when (rawContentAny) {
                        is JSONArray -> buildString {
                            for (j in 0 until rawContentAny.length()) {
                                val line = rawContentAny.optString(j).trim()
                                if (line.isNotEmpty()) {
                                    if (isNotEmpty()) append('\n')
                                    append(line)
                                }
                            }
                        }
                        else -> obj.optString("content", "").trim()
                    }

                    tasks.add(
                        SuggestedSubtask(
                            title = formattedTitle,
                            content = formattedContent,
                            category = obj.optString("category", template.defaultCategory)
                                .trim()
                                .ifEmpty { template.defaultCategory },
                            daysFromNow = obj.optInt(
                                "daysFromNow",
                                ((i + 1) * safeTotalDays / count.coerceAtLeast(1)).coerceAtLeast(1)
                            ).coerceIn(1, safeTotalDays),
                            priority = obj.optInt("priority", 2).toLong().coerceIn(1L, 3L)
                        )
                    )
                }

                if (tasks.isEmpty()) {
                    _aiPlannerState.value = AiPlannerState.Error(
                        message = "拆解结果解析为空，请重试或改用「倒推排期」。"
                    )
                    return@launch
                }

                _aiPlannerState.value = AiPlannerState.Success(
                    projectTitle = aiProjectTitle,
                    summary = summary,
                    subtasks = ensureStrictlyIncreasingDays(tasks.sortedBy { it.daysFromNow }, safeTotalDays),
                    engineUsed = PlannerEngineMode.SCHEME_A_CLOUD_AI,
                    generationToken = System.currentTimeMillis()
                )
            } catch (_: TimeoutCancellationException) {
                _aiPlannerState.value = AiPlannerState.Error(
                    message = "请求超时（超过 55 秒），请检查网络、更换更快模型或改用「倒推排期」。"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Custom AI breakdown failed", e)
                _aiPlannerState.value = AiPlannerState.Error(
                    message = e.message?.take(120) ?: "AI 拆解出现异常，请重试或切换至「倒推排期」。"
                )
            }
        }
    }

    fun adjustSuggestedSubtaskDays(index: Int, deltaDays: Int) {
        val current = _aiPlannerState.value as? AiPlannerState.Success ?: return
        if (index !in current.subtasks.indices) return
        val updated = current.subtasks.toMutableList()
        val item = updated[index]
        updated[index] = item.copy(daysFromNow = (item.daysFromNow + deltaDays).coerceIn(1, 365))
        _aiPlannerState.value = current.copy(subtasks = updated)
    }

    fun toggleSuggestedSubtaskSelected(index: Int) {
        val current = _aiPlannerState.value as? AiPlannerState.Success ?: return
        if (index !in current.subtasks.indices) return
        val updated = current.subtasks.toMutableList()
        val item = updated[index]
        updated[index] = item.copy(isSelected = !item.isSelected)
        _aiPlannerState.value = current.copy(subtasks = updated)
    }

    fun applyCategoryToAllSuggestedSubtasks(category: String) {
        val clean = category.trim().take(50)
        if (clean.isEmpty()) return
        val current = _aiPlannerState.value as? AiPlannerState.Success ?: return
        val updated = current.subtasks.map { it.copy(category = clean) }
        _aiPlannerState.value = current.copy(subtasks = updated)
    }

    fun removeSuggestedSubtask(index: Int) {
        val current = _aiPlannerState.value as? AiPlannerState.Success ?: return
        if (index !in current.subtasks.indices || current.subtasks.size <= 1) return
        val updated = current.subtasks.toMutableList().apply { removeAt(index) }
        _aiPlannerState.value = current.copy(subtasks = updated)
    }

    fun clearAiPlannerState() {
        _aiPlannerState.value = AiPlannerState.Idle
    }

    /**
     * Scheme C: Pure-Local Offline DDL Backward Milestone Calculator & Strict Chapter Splitter.
     * Supports:
     * 1. Strict chapter splitting when [LocalStudyTemplate.CHAPTER_AUTO] is chosen (requires >= 2 delimiter-separated chapters).
     * 2. Explicit [LocalStudyTemplate.AUTO_DETECT] that detects multi-chapter lists or bilingual keywords, falling back to generic [LocalStudyTemplate.GENERAL_STUDY] (never silently to CODING_PROJECT).
     * 3. Explicit discipline-specific golden-ratio milestone templates matching user selection.
     */
    fun buildLocalBackwardBreakdown(
        goalDescription: String,
        totalDays: Int,
        template: LocalStudyTemplate
    ): AiPlannerState {
        val raw = goalDescription.trim()
        val safeTotalDays = totalDays.coerceIn(1, 180)
        val lowerRaw = raw.lowercase(Locale.ROOT)

        fun detectTemplateFromKeywords(): LocalStudyTemplate {
            val examKeywords = listOf(
                "考", "复习", "六级", "四级", "真题", "期末", "期中", "考研", "测验",
                "高数", "线代", "概率", "exam", "final", "midterm", "quiz", "review",
                "algebra", "calculus", "math", "physics", "test"
            )
            val paperKeywords = listOf(
                "实验", "论文", "科研", "开题", "文献", "报告", "调研", "综述",
                "paper", "thesis", "essay", "report", "lab", "research", "experiment"
            )
            val codingKeywords = listOf(
                "课设", "代码", "编程", "开发", "程序", "算法", "系统", "软件",
                "前端", "后端", "网页", "coding", "code", "program", "project",
                "app", "web", "software", "android", "system"
            )
            return when {
                examKeywords.any { lowerRaw.contains(it) } -> LocalStudyTemplate.EXAM_REVIEW
                paperKeywords.any { lowerRaw.contains(it) } -> LocalStudyTemplate.PAPER_REPORT
                codingKeywords.any { lowerRaw.contains(it) } -> LocalStudyTemplate.CODING_PROJECT
                else -> LocalStudyTemplate.GENERAL_STUDY
            }
        }

        fun detectCategoryFor(effective: LocalStudyTemplate): String {
            return when (effective) {
                LocalStudyTemplate.EXAM_REVIEW -> "考试复习"
                LocalStudyTemplate.PAPER_REPORT -> "科研实验"
                LocalStudyTemplate.CODING_PROJECT -> "课程作业"
                LocalStudyTemplate.GENERAL_STUDY -> "个人"
                LocalStudyTemplate.CHAPTER_AUTO, LocalStudyTemplate.AUTO_DETECT -> {
                    when (detectTemplateFromKeywords()) {
                        LocalStudyTemplate.EXAM_REVIEW -> "考试复习"
                        LocalStudyTemplate.PAPER_REPORT -> "科研实验"
                        LocalStudyTemplate.CODING_PROJECT -> "课程作业"
                        else -> "课程作业"
                    }
                }
            }
        }

        // Parse delimiter-separated chapters/modules:
        // e.g. "《操作系统》期末复习：进程调度、死锁银行家算法、虚拟内存页面置换、文件系统"
        val colonSplit = raw.split(Regex("[:：]"), limit = 2)
        val hasPrefix = colonSplit.size == 2 && colonSplit[0].trim().length in 2..28
        val coursePrefix = if (hasPrefix) colonSplit[0].trim() else raw.lineSequence().firstOrNull()?.take(20)?.trim().orEmpty()
        val candidateBody = if (hasPrefix) colonSplit[1].trim() else raw

        val rawSegments = candidateBody
            .split(Regex("[、，,；;\\n]+"))
            .map { it.replace(Regex("^\\s*([0-9]+[.、）)]|[①②③④⑤⑥⑦⑧⑨⑩]|[-*•])\\s*"), "").trim() }
            .filter { it.length >= 2 }

        fun buildChapterSplitSuccess(wasAuto: Boolean): AiPlannerState.Success {
            val modules = rawSegments.take(8)
            val includeFinalBuffer = modules.size <= 5 && safeTotalDays >= modules.size + 2
            val totalStages = if (includeFinalBuffer) modules.size + 1 else modules.size
            val chapterCategory = detectCategoryFor(LocalStudyTemplate.CHAPTER_AUTO)
            val subtasks = mutableListOf<SuggestedSubtask>()

            modules.forEachIndexed { idx, moduleName ->
                val ratio = (idx + 1).toDouble() / totalStages.toDouble()
                val dayOffset = kotlin.math.round(safeTotalDays * ratio).toInt().coerceIn(1, safeTotalDays)
                val titlePrefix = if (hasPrefix) "$coursePrefix · " else ""
                subtasks.add(
                    SuggestedSubtask(
                        title = "阶段 ${idx + 1}：${titlePrefix}${moduleName}",
                        content = "完成「$moduleName」核心知识点梳理、配套习题/代码实现与重点复盘（倒推进度 ${(ratio * 100).toInt()}%）。",
                        category = chapterCategory,
                        daysFromNow = dayOffset,
                        priority = if (idx >= modules.size - 1) 3L else 2L
                    )
                )
            }

            if (includeFinalBuffer) {
                val titlePrefix = if (hasPrefix) "$coursePrefix · " else ""
                subtasks.add(
                    SuggestedSubtask(
                        title = "阶段 ${modules.size + 1}：${titlePrefix}综合总复盘与终稿定稿",
                        content = "串联全部 ${modules.size} 个模块查漏补缺，完成全真模拟/联调验证并提前归档提交（预留缓冲期）。",
                        category = chapterCategory,
                        daysFromNow = safeTotalDays,
                        priority = 3L
                    )
                )
            }

            val summaryPrefix = if (wasAuto) "已智能匹配「章节切分」" else "已按「章节切分」"
            return AiPlannerState.Success(
                projectTitle = coursePrefix.ifEmpty { raw.take(24).ifEmpty { "阶段计划" } },
                summary = "${summaryPrefix}拆解为 ${subtasks.size} 个阶段（共 $safeTotalDays 天）",
                subtasks = ensureStrictlyIncreasingDays(subtasks, safeTotalDays),
                engineUsed = PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR,
                generationToken = System.currentTimeMillis(),
                appliedTemplate = LocalStudyTemplate.CHAPTER_AUTO,
                wasAutoDetected = wasAuto,
                sourceGoal = raw,
                sourceTotalDays = safeTotalDays
            )
        }

        // 1. Strict chapter splitting when CHAPTER_AUTO is selected: NEVER silently fall back to CODING_PROJECT
        if (template == LocalStudyTemplate.CHAPTER_AUTO) {
            if (rawSegments.size < 2) {
                return AiPlannerState.Error(
                    message = "未检测到多个章节，请用顿号、逗号或换行分隔，或改选下方具体模板（如考试复习）",
                    needsApiConfig = false
                )
            }
            return buildChapterSplitSuccess(wasAuto = false)
        }

        // 2. AUTO_DETECT checks multi-chapter delimiters first, then bilingual keywords, defaulting to GENERAL_STUDY
        val wasAutoDetected = template == LocalStudyTemplate.AUTO_DETECT
        if (wasAutoDetected && rawSegments.size >= 2) {
            return buildChapterSplitSuccess(wasAuto = true)
        }

        val effectiveTemplate = if (wasAutoDetected) {
            detectTemplateFromKeywords()
        } else {
            template
        }
        val cleanGoal = raw.take(26)
        val effectiveCategory = detectCategoryFor(effectiveTemplate)

        data class StageSpec(val ratio: Double, val titleSuffix: String, val detail: String, val priority: Long)

        val specs: List<StageSpec> = when (effectiveTemplate) {
            LocalStudyTemplate.EXAM_REVIEW -> listOf(
                StageSpec(0.15, "考纲划重点与资料汇总", "整理教材章节目录、课件与历年真题卷，明确分值分布。", 2L),
                StageSpec(0.55, "核心章节精读与推导", "攻克高频重难点章节，完成课后核心习题与公式整理。", 3L),
                StageSpec(0.85, "历年真题限时模考", "按考试时长刷完 2~3 套真题，标注薄弱题型与失分点。", 3L),
                StageSpec(1.00, "错题复盘与考前冲刺", "集中复盘错题本与高频必考大题，查漏补缺。", 3L)
            )
            LocalStudyTemplate.CODING_PROJECT -> listOf(
                StageSpec(0.15, "需求分析与环境搭建", "梳理课程设计任务书，初始化工程并配置开发环境。", 2L),
                StageSpec(0.45, "数据模型与核心模块实现", "完成数据库表结构/数据结构设计与核心算法编码。", 3L),
                StageSpec(0.70, "业务功能与界面串联", "完成全部功能模块与交互界面，处理异常边界。", 3L),
                StageSpec(0.85, "测试验证与数据分析", "运行测试用例并导出实验结果截图与对比图表。", 3L),
                StageSpec(1.00, "实验报告与答辩准备", "排版实验报告、整理源码附件并完成答辩演示自检。", 3L)
            )
            LocalStudyTemplate.PAPER_REPORT -> listOf(
                StageSpec(0.20, "文献调研与提纲拟定", "检索核心文献，提炼核心论点并列出章节提纲。", 2L),
                StageSpec(0.60, "核心章节与初稿撰写", "完成方法设计、理论推导或主体章节初稿编写。", 3L),
                StageSpec(0.85, "图表美化与结论补充", "绘制架构图与实验对比数据表，完善引言与结论。", 3L),
                StageSpec(1.00, "格式校对与终稿提交", "检查引用格式、语言润色并在截止前提交归档。", 3L)
            )
            LocalStudyTemplate.GENERAL_STUDY,
            LocalStudyTemplate.AUTO_DETECT,
            LocalStudyTemplate.CHAPTER_AUTO -> listOf(
                StageSpec(0.20, "目标拆解与资料准备", "明确核心交付标准，梳理所需资料并划分阶段清单。", 2L),
                StageSpec(0.55, "核心内容推进与攻关", "集中精力完成主体任务与关键难点突破。", 3L),
                StageSpec(0.85, "阶段复盘与查漏补缺", "对照目标逐项自检，补齐薄弱环节与细节打磨。", 3L),
                StageSpec(1.00, "总结验收与归档收尾", "完成最终整理、复核交付物并按时收尾。", 3L)
            )
        }

        val rawTasks = specs.mapIndexed { idx, spec ->
            val dayOffset = kotlin.math.round(safeTotalDays * spec.ratio).toInt().coerceIn(1, safeTotalDays)
            SuggestedSubtask(
                title = "阶段 ${idx + 1}：$cleanGoal · ${spec.titleSuffix}",
                content = spec.detail,
                category = effectiveCategory,
                daysFromNow = dayOffset,
                priority = spec.priority
            )
        }

        val summaryPrefix = if (wasAutoDetected) {
            "已智能匹配「${effectiveTemplate.label}」"
        } else {
            "已按「${effectiveTemplate.label}」"
        }
        return AiPlannerState.Success(
            projectTitle = cleanGoal.ifEmpty { effectiveTemplate.label },
            summary = "${summaryPrefix}拆解为 ${rawTasks.size} 个阶段（共 $safeTotalDays 天）",
            subtasks = ensureStrictlyIncreasingDays(rawTasks, safeTotalDays),
            engineUsed = PlannerEngineMode.SCHEME_C_LOCAL_CALCULATOR,
            generationToken = System.currentTimeMillis(),
            appliedTemplate = effectiveTemplate,
            wasAutoDetected = wasAutoDetected,
            sourceGoal = raw,
            sourceTotalDays = safeTotalDays
        )
    }

    private fun ensureStrictlyIncreasingDays(
        tasks: List<SuggestedSubtask>,
        totalDays: Int
    ): List<SuggestedSubtask> {
        if (tasks.isEmpty()) return tasks
        var prevDay = 0
        return tasks.mapIndexed { idx, task ->
            val minAllowed = (prevDay + 1).coerceAtMost(totalDays)
            val adjusted = if (idx == tasks.lastIndex) {
                totalDays
            } else {
                task.daysFromNow.coerceAtLeast(minAllowed).coerceAtMost(totalDays)
            }
            prevDay = adjusted
            task.copy(daysFromNow = adjusted)
        }
    }

    fun importSuggestedSubtasks(
        context: Context,
        projectTitle: String,
        subtasks: List<SuggestedSubtask>,
        defaultReminderOffsetMinutes: Int = 60,
        defaultReminderMode: String = "NOTIFICATION",
        defaultShowInCountdown: Boolean = true
    ) {
        val selectedSubtasks = subtasks.filter { it.isSelected }
        if (selectedSubtasks.isEmpty()) {
            emitSnackbar("请至少勾选 1 项阶段子任务")
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val dayMs = 24L * 60 * 60 * 1000L
            val sharedProjectId = "proj_${UUID.randomUUID().toString().take(8)}"
            val cleanProjectTitle = projectTitle.trim().take(60).ifEmpty { "阶段计划" }

            selectedSubtasks.forEach { sub ->
                val deadlineCal = Calendar.getInstance().apply {
                    timeInMillis = now + sub.daysFromNow * dayMs
                    set(Calendar.HOUR_OF_DAY, 20)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val deadline = deadlineCal.timeInMillis.coerceAtLeast(now + 2 * 3600_000L)
                val startTime = 0L
                val reminder = if (defaultReminderOffsetMinutes < 0) {
                    0L
                } else {
                    MemoTimeEngine.computePrimaryReminderMillis(
                        isAllDay = false,
                        startTimeMillis = startTime,
                        deadlineMillis = deadline,
                        reminderOffsetMinutes = defaultReminderOffsetMinutes
                    )
                }
                repository.createMemo(
                    title = sub.title,
                    plainContent = sub.content,
                    category = sub.category,
                    isAllDay = false,
                    startTimeMillis = startTime,
                    deadlineMillis = deadline,
                    reminderMillis = reminder,
                    reminderOffsetMinutes = defaultReminderOffsetMinutes,
                    reminderMode = defaultReminderMode,
                    isPinnedToNotification = sub.priority >= 2L,
                    showInCountdown = defaultShowInCountdown,
                    priority = sub.priority,
                    projectId = sharedProjectId,
                    projectTitle = cleanProjectTitle
                ).onSuccess { id ->
                    if (defaultReminderOffsetMinutes >= 0) {
                        MemoAlarmScheduler.scheduleReminder(
                            context,
                            MemoItem(
                                id = id,
                                userId = currentUserId,
                                title = sub.title,
                                plainContent = sub.content,
                                category = sub.category,
                                isAllDay = false,
                                startTimeMillis = startTime,
                                deadlineMillis = deadline,
                                reminderMillis = reminder,
                                reminderOffsetMinutes = defaultReminderOffsetMinutes,
                                reminderMode = defaultReminderMode,
                                showInCountdown = defaultShowInCountdown,
                                priority = sub.priority,
                                projectId = sharedProjectId,
                                projectTitle = cleanProjectTitle
                            )
                        )
                    }
                }
            }
            emitSnackbar("已导入「$cleanProjectTitle」共 ${selectedSubtasks.size} 项阶段待办")
            _aiPlannerState.value = AiPlannerState.Idle
        }
    }

    fun seedSampleCampusMemosIfNeeded(context: Context) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val hourMs = 3600_000L
            val dayMs = 24 * hourMs

            repository.createMemo(
                title = "数据结构与算法课程设计答辩",
                plainContent = "重点整理红黑树平衡旋转分析与图最短路径 Dijkstra 复杂度推导，附实验性能对比图。",
                styleSpansJson = """[{"s":0,"e":13,"t":"BOLD"},{"s":23,"e":36,"t":"UNDERLINE"}]""",
                imageUrisJson = """["preset://board_algorithm"]""",
                category = "课程作业",
                deadlineMillis = now + dayMs + 5 * hourMs,
                reminderMillis = now + dayMs + 2 * hourMs,
                isPinnedToNotification = true,
                priority = 3L
            )
            repository.createMemo(
                title = "大学英语六级真题限时模考",
                plainContent = "完成 2025 年 12 月第 2 套听力与深度阅读，整理高频学术词汇。",
                styleSpansJson = """[{"s":0,"e":14,"t":"ITALIC"}]""",
                imageUrisJson = "[]",
                category = "考试复习",
                deadlineMillis = now + 3 * dayMs + 4 * hourMs,
                reminderMillis = now + 3 * dayMs,
                isPinnedToNotification = true,
                priority = 2L
            )
            repository.createMemo(
                title = "ACM 校赛招新宣讲会场地申请",
                plainContent = "联系团委老师提交多媒体教室使用申请表，并准备纳新海报。",
                styleSpansJson = "[]",
                imageUrisJson = "[]",
                category = "社团活动",
                deadlineMillis = now + 5 * dayMs,
                reminderMillis = 0L,
                isPinnedToNotification = false,
                priority = 1L
            )
            emitSnackbar("已生成示例大学课程 DDL 与富文本备忘！")
        }
    }

    companion object {
        private const val TAG = "MemoViewModel"

        fun normalizeToStartOfDay(millis: Long): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = millis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        fun isSameDay(millis1: Long, millis2: Long): Boolean {
            if (millis1 <= 0L || millis2 <= 0L) return false
            val c1 = Calendar.getInstance().apply { timeInMillis = millis1 }
            val c2 = Calendar.getInstance().apply { timeInMillis = millis2 }
            return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
                c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
        }

        /**
         * Summarizes existing uncompleted DDL workload over the next [totalDays] days so the AI planner
         * can avoid scheduling heavy milestones on already crowded or exam days.
         */
        fun buildWorkloadScheduleSummary(
            memos: List<MemoItem>,
            nowMillis: Long,
            totalDays: Int
        ): String {
            val safeDays = totalDays.coerceIn(1, 180)
            val todayStart = normalizeToStartOfDay(nowMillis)
            val dayMs = 24L * 3600_000L
            val grouped = mutableMapOf<Int, MutableList<MemoItem>>()

            memos.forEach { memo ->
                if (memo.isCompleted || memo.deadlineMillis <= 0L) return@forEach
                val memoDayStart = normalizeToStartOfDay(memo.deadlineMillis)
                val dayOffset = ((memoDayStart - todayStart) / dayMs).toInt()
                if (dayOffset in 1..safeDays) {
                    grouped.getOrPut(dayOffset) { mutableListOf() }.add(memo)
                }
            }

            if (grouped.isEmpty()) {
                return "未来 $safeDays 天暂无其他已排截止事项，可自由均衡排期"
            }

            return grouped.entries
                .sortedBy { it.key }
                .take(12)
                .joinToString("，") { (dayOffset, items) ->
                    val examCount = items.count { it.category == "考试复习" || it.title.contains("考") }
                    val sampleTitle = items.first().title.take(12)
                    if (examCount > 0) {
                        "第${dayOffset}天已有${items.size}项（含${examCount}项考试：$sampleTitle）"
                    } else {
                        "第${dayOffset}天已有${items.size}项截止（$sampleTitle）"
                    }
                }
        }
    }
}
