package com.example.system.ai

import android.content.Context
import com.example.data.local.TodayRecurringCompletionLedger
import com.example.data.model.MemoItem
import com.example.data.repository.MemoRepository
import com.example.system.AmbientSoundPreset
import com.example.system.DDLNotificationHelper
import com.example.system.DDLReminderGuardianWorker
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoTimeEngine
import com.example.system.PomodoroTimerEngine
import com.example.system.SmartDdlReminderConfig
import com.example.widget.DDLAppWidgetProvider
import java.util.UUID

/**
 * Default values applied when an AI-proposed create action omits optional fields.
 */
data class AiExecutionDefaults(
    val defaultCategory: String = "个人",
    val defaultReminderOffsetMinutes: Int = 5,
    val defaultReminderMode: String = "NOTIFICATION",
    val defaultShowInCountdown: Boolean = true,
    val defaultDueHour: Int? = null,
    val defaultDueMinute: Int? = null
)

/**
 * Abstraction over memo persistence, reminder scheduling, recurring ledger, and surface sync.
 * Enables deterministic JVM unit testing without Android mocks while delegating directly to
 * [MemoRepository], [MemoAlarmScheduler], [TodayRecurringCompletionLedger], [DDLNotificationHelper],
 * and [DDLAppWidgetProvider] in production.
 */
interface AiMemoExecutionGateway {
    suspend fun createMemo(memo: MemoItem): Result<String>
    suspend fun updateMemo(memo: MemoItem): Result<Unit>
    suspend fun toggleMemoCompletion(memoId: String, isCompleted: Boolean): Result<Unit>
    fun recordRecurringCompletedToday(memoId: String, nowMillis: Long)
    fun scheduleReminder(memo: MemoItem, nowMillis: Long)
    fun cancelReminder(memoId: String)
    fun syncExternalSurfaces(allMemos: List<MemoItem>)
}

interface AiFocusExecutionGateway {
    fun startFocus(
        memo: MemoItem?,
        durationMinutes: Int,
        ambientPresetId: String?
    )
}

class AndroidAiMemoExecutionGateway(
    context: Context,
    private val repository: MemoRepository
) : AiMemoExecutionGateway {
    private val appContext = context.applicationContext

    override suspend fun createMemo(memo: MemoItem): Result<String> {
        return repository.createMemo(
            title = memo.title,
            plainContent = memo.plainContent,
            styleSpansJson = memo.styleSpansJson,
            imageUrisJson = memo.imageUrisJson,
            category = memo.category,
            isAllDay = memo.isAllDay,
            startTimeMillis = memo.startTimeMillis,
            deadlineMillis = memo.deadlineMillis,
            reminderMillis = memo.reminderMillis,
            reminderOffsetMinutes = memo.reminderOffsetMinutes,
            reminderMode = memo.reminderMode,
            repeatRule = memo.repeatRule,
            location = memo.location,
            isCompleted = memo.isCompleted,
            isPinnedToNotification = memo.isPinnedToNotification,
            showInCountdown = memo.showInCountdown,
            priority = memo.priority,
            focusedMinutes = memo.focusedMinutes,
            estimatedPomodoros = memo.estimatedPomodoros,
            projectId = memo.projectId,
            projectTitle = memo.projectTitle
        )
    }

    override suspend fun updateMemo(memo: MemoItem): Result<Unit> = repository.updateMemo(memo)

    override suspend fun toggleMemoCompletion(memoId: String, isCompleted: Boolean): Result<Unit> =
        repository.toggleMemoCompletion(memoId, isCompleted)

    override fun recordRecurringCompletedToday(memoId: String, nowMillis: Long) {
        TodayRecurringCompletionLedger.getInstance(appContext).recordCompleted(memoId, nowMillis)
    }

    override fun scheduleReminder(memo: MemoItem, nowMillis: Long) {
        if (memo.isCompleted || memo.reminderOffsetMinutes < 0) return
        val smartConfig = SmartDdlReminderConfig.load(appContext)
        val hasSmartGradient = smartConfig.appliesTo(memo)
        val isRecurring = MemoTimeEngine.isRecurring(memo)
        if (
            memo.reminderMillis > nowMillis ||
            memo.reminderMode == "NOTIFICATION_CONTINUOUS" ||
            hasSmartGradient ||
            isRecurring
        ) {
            MemoAlarmScheduler.scheduleReminder(appContext, memo)
            MemoAlarmScheduler.scheduleNextDailyPulse(appContext)
            DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(appContext)
        }
    }

    override fun cancelReminder(memoId: String) {
        MemoAlarmScheduler.cancelReminder(appContext, memoId)
    }

    override fun syncExternalSurfaces(allMemos: List<MemoItem>) {
        runCatching {
            DDLNotificationHelper.updateOngoingDDLNotification(appContext, allMemos)
            DDLAppWidgetProvider.syncWidgetCacheAndRefresh(appContext, allMemos)
        }
    }
}

class AndroidAiFocusExecutionGateway(
    context: Context
) : AiFocusExecutionGateway {
    private val appContext = context.applicationContext

    override fun startFocus(
        memo: MemoItem?,
        durationMinutes: Int,
        ambientPresetId: String?
    ) {
        val preset = ambientPresetId?.let { id ->
            AmbientSoundPreset.entries.firstOrNull { it.id == id }
        }
        PomodoroTimerEngine.startFocusedCountdown(
            context = appContext,
            memo = memo,
            durationMinutes = durationMinutes,
            ambientPreset = preset
        )
    }
}

/**
 * Controlled execution engine for user-confirmed [AiProposedAction] batches.
 *
 * Safety guarantees:
 * - Executes ONLY actions where `selected == true && !isExecuted`.
 * - Never deletes memos, clears completed memos, overwrites rich-text bodies, or changes global settings.
 * - Preserves `styleSpansJson` and `imageUrisJson` on all memo edits (`UpdateMemoTime`, `UpdateMemoMeta`, `AppendNote`).
 * - Handles recurring completion with proper next-cycle advancement and today's completion ledger update.
 */
object AiActionExecutor {

    suspend fun executeSelectedActions(
        actions: List<AiProposedAction>,
        existingMemos: List<MemoItem>,
        memoGateway: AiMemoExecutionGateway,
        focusGateway: AiFocusExecutionGateway,
        defaults: AiExecutionDefaults = AiExecutionDefaults(),
        nowMillis: Long = System.currentTimeMillis()
    ): AiExecutionResult {
        if (actions.isEmpty()) {
            return AiExecutionResult(
                updatedActions = emptyList(),
                executedCount = 0,
                skippedCount = 0,
                executionSummary = "暂无可执行的操作"
            )
        }

        val liveMemosById = LinkedHashMap<String, MemoItem>(existingMemos.size + actions.size)
        existingMemos.forEach { memo ->
            if (memo.id.isNotBlank()) {
                liveMemosById[memo.id] = memo
            }
        }

        val updatedActions = ArrayList<AiProposedAction>(actions.size)
        var executedCount = 0
        var skippedCount = 0
        var createdMemoCount = 0
        var createdStagePlans = 0
        var createdStageItems = 0
        var updatedTimeCount = 0
        var updatedMetaCount = 0
        var appendedNoteCount = 0
        var completedCount = 0
        var startedFocusRequest: StartFocusLaunchRequest? = null
        var anyMemoMutated = false

        for (action in actions) {
            if (!action.selected || action.isExecuted) {
                updatedActions.add(action)
                continue
            }

            when (action) {
                is AiProposedAction.CreateMemo -> {
                    val outcome = executeCreateMemo(action, memoGateway, defaults, nowMillis)
                    if (outcome.createdMemo != null) {
                        liveMemosById[outcome.createdMemo.id] = outcome.createdMemo
                        anyMemoMutated = true
                        createdMemoCount++
                        executedCount++
                        updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                    } else {
                        skippedCount++
                        updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = outcome.error))
                    }
                }

                is AiProposedAction.CreateStagePlan -> {
                    val selectedStages = action.stages.filter { it.selected && it.title.trim().isNotEmpty() }
                    if (selectedStages.isEmpty()) {
                        skippedCount++
                        updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "未勾选有效阶段子任务"))
                    } else {
                        val projectId = "proj_${UUID.randomUUID().toString().take(8)}"
                        val cleanProjectTitle = action.projectTitle.trim().take(100).ifEmpty { "学习阶段计划" }
                        val planCategory = action.category?.trim()?.take(50)?.ifEmpty { null }
                            ?: defaults.defaultCategory
                        var stageSuccessCount = 0
                        var lastStageError: String? = null

                        selectedStages.forEach { stage ->
                            val stageAction = AiProposedAction.CreateMemo(
                                title = stage.title.trim(),
                                dueTime = stage.dueTime,
                                category = planCategory,
                                priority = stage.priority
                            )
                            val outcome = executeCreateMemo(
                                action = stageAction,
                                memoGateway = memoGateway,
                                defaults = defaults,
                                nowMillis = nowMillis,
                                projectId = projectId,
                                projectTitle = cleanProjectTitle
                            )
                            if (outcome.createdMemo != null) {
                                liveMemosById[outcome.createdMemo.id] = outcome.createdMemo
                                stageSuccessCount++
                                anyMemoMutated = true
                            } else {
                                lastStageError = outcome.error
                            }
                        }

                        if (stageSuccessCount > 0) {
                            createdStagePlans++
                            createdStageItems += stageSuccessCount
                            executedCount++
                            val partialNote = if (stageSuccessCount < selectedStages.size) {
                                "部分阶段创建失败（已导入 $stageSuccessCount/${selectedStages.size} 项）"
                            } else {
                                null
                            }
                            updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = partialNote))
                        } else {
                            skippedCount++
                            updatedActions.add(
                                action.withExecutionOutcome(
                                    executed = false,
                                    skipReason = lastStageError ?: "阶段计划写入失败"
                                )
                            )
                        }
                    }
                }

                is AiProposedAction.UpdateMemoTime -> {
                    val target = resolveLiveMemo(action.memoId, action.memoTitle, liveMemosById.values)
                    if (target == null) {
                        skippedCount++
                        updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "未找到对应待办，可能已被移除"))
                    } else {
                        val parsedDue = AiDateTimeParser.parse(action.newDueTime, treatDateOnlyAsStart = false)
                        if (parsedDue == null) {
                            skippedCount++
                            updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "新截止时间格式无法识别"))
                        } else {
                            val parsedStart = AiDateTimeParser.parse(action.newStartTime, treatDateOnlyAsStart = true)
                            val nextIsAllDay = parsedDue.isAllDay && (parsedStart == null || parsedStart.isAllDay)
                            val nextDeadline = parsedDue.millis
                            val nextStart = when {
                                parsedStart != null && parsedStart.millis in 1L..nextDeadline -> parsedStart.millis
                                target.startTimeMillis > 0L && target.deadlineMillis > target.startTimeMillis && !nextIsAllDay -> {
                                    // Preserve original task duration if user only shifted deadline and had an explicit range
                                    val origSpan = (target.deadlineMillis - target.startTimeMillis)
                                        .coerceAtMost(12L * 3600_000L)
                                    (nextDeadline - origSpan).coerceAtLeast(0L)
                                }
                                else -> 0L
                            }
                            val nextReminder = if (target.reminderOffsetMinutes >= 0) {
                                MemoTimeEngine.computePrimaryReminderMillis(
                                    isAllDay = nextIsAllDay,
                                    startTimeMillis = nextStart,
                                    deadlineMillis = nextDeadline,
                                    reminderOffsetMinutes = target.reminderOffsetMinutes
                                )
                            } else {
                                0L
                            }
                            val updatedMemo = MemoTimeEngine.normalizeMemoBounds(
                                target.copy(
                                    isAllDay = nextIsAllDay,
                                    startTimeMillis = nextStart,
                                    deadlineMillis = nextDeadline,
                                    reminderMillis = nextReminder
                                )
                            )
                            val updateResult = memoGateway.updateMemo(updatedMemo)
                            if (updateResult.isSuccess) {
                                liveMemosById[updatedMemo.id] = updatedMemo
                                anyMemoMutated = true
                                if (!updatedMemo.isCompleted && updatedMemo.reminderOffsetMinutes >= 0) {
                                    memoGateway.scheduleReminder(updatedMemo, nowMillis)
                                }
                                updatedTimeCount++
                                executedCount++
                                updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                            } else {
                                skippedCount++
                                updatedActions.add(
                                    action.withExecutionOutcome(
                                        executed = false,
                                        skipReason = updateResult.exceptionOrNull()?.localizedMessage ?: "更新时间失败"
                                    )
                                )
                            }
                        }
                    }
                }

                is AiProposedAction.UpdateMemoMeta -> {
                    val target = resolveLiveMemo(action.memoId, action.memoTitle, liveMemosById.values)
                    if (target == null) {
                        skippedCount++
                        updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "未找到对应待办，可能已被移除"))
                    } else {
                        val nextCategory = action.category?.trim()?.take(50)?.ifEmpty { null } ?: target.category
                        val nextPriority = action.priority?.let { AiAssistantProtocol.priorityLabelToLong(it) }
                            ?: target.priority
                        val nextPinned = action.isPinnedToNotification ?: target.isPinnedToNotification
                        val nextRepeatRule = AiAssistantProtocol.normalizeRepeatRule(action.repeatRule)
                            ?: target.repeatRule
                        val nextReminderMode = AiAssistantProtocol.normalizeReminderMethod(action.reminderMethod)
                            ?: target.reminderMode
                        val nextReminderOffset = action.reminderLeadMinutes ?: target.reminderOffsetMinutes

                        val reminderChanged =
                            nextReminderMode != target.reminderMode ||
                                nextReminderOffset != target.reminderOffsetMinutes ||
                                nextRepeatRule != target.repeatRule

                        val nextReminderMillis = if (reminderChanged) {
                            if (nextReminderOffset >= 0) {
                                MemoTimeEngine.computePrimaryReminderMillis(
                                    isAllDay = target.isAllDay,
                                    startTimeMillis = target.startTimeMillis,
                                    deadlineMillis = target.deadlineMillis,
                                    reminderOffsetMinutes = nextReminderOffset
                                )
                            } else {
                                0L
                            }
                        } else {
                            target.reminderMillis
                        }

                        // Strictly preserve timestamps, plainContent, styleSpansJson, and imageUrisJson
                        val updatedMemo = target.copy(
                            category = nextCategory,
                            priority = nextPriority,
                            isPinnedToNotification = nextPinned,
                            repeatRule = nextRepeatRule,
                            reminderMode = nextReminderMode,
                            reminderOffsetMinutes = nextReminderOffset,
                            reminderMillis = nextReminderMillis
                        )
                        val updateResult = memoGateway.updateMemo(updatedMemo)
                        if (updateResult.isSuccess) {
                            liveMemosById[updatedMemo.id] = updatedMemo
                            anyMemoMutated = true
                            if (reminderChanged && !updatedMemo.isCompleted) {
                                if (updatedMemo.reminderOffsetMinutes >= 0) {
                                    memoGateway.scheduleReminder(updatedMemo, nowMillis)
                                } else {
                                    memoGateway.cancelReminder(updatedMemo.id)
                                }
                            }
                            updatedMetaCount++
                            executedCount++
                            updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                        } else {
                            skippedCount++
                            updatedActions.add(
                                action.withExecutionOutcome(
                                    executed = false,
                                    skipReason = updateResult.exceptionOrNull()?.localizedMessage ?: "更新属性失败"
                                )
                            )
                        }
                    }
                }

                is AiProposedAction.AppendNote -> {
                    val target = resolveLiveMemo(action.memoId, action.memoTitle, liveMemosById.values)
                    val cleanAppend = action.textToAppend.trim()
                    when {
                        target == null -> {
                            skippedCount++
                            updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "未找到对应待办，可能已被移除"))
                        }
                        cleanAppend.isEmpty() -> {
                            skippedCount++
                            updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "追加内容为空"))
                        }
                        else -> {
                            val nextContent = if (target.plainContent.isBlank()) {
                                cleanAppend
                            } else {
                                "${target.plainContent.trimEnd()}\n$cleanAppend"
                            }
                            // Strictly preserve existing styleSpansJson and imageUrisJson
                            val updatedMemo = target.copy(plainContent = nextContent)
                            val updateResult = memoGateway.updateMemo(updatedMemo)
                            if (updateResult.isSuccess) {
                                liveMemosById[updatedMemo.id] = updatedMemo
                                anyMemoMutated = true
                                appendedNoteCount++
                                executedCount++
                                updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                            } else {
                                skippedCount++
                                updatedActions.add(
                                    action.withExecutionOutcome(
                                        executed = false,
                                        skipReason = updateResult.exceptionOrNull()?.localizedMessage ?: "追加备注失败"
                                    )
                                )
                            }
                        }
                    }
                }

                is AiProposedAction.CompleteMemo -> {
                    val target = resolveLiveMemo(action.memoId, action.memoTitle, liveMemosById.values)
                    when {
                        target == null -> {
                            skippedCount++
                            updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "未找到对应待办，可能已被移除"))
                        }
                        target.isCompleted -> {
                            skippedCount++
                            updatedActions.add(action.withExecutionOutcome(executed = false, skipReason = "该待办已完成"))
                        }
                        MemoTimeEngine.isRecurring(target) -> {
                            val wasOnToday = MemoTimeEngine.isMemoOnDay(target, nowMillis)
                            val rolledMemo = MemoTimeEngine.advanceMemoToNextCycle(target, nowMillis)
                            val updateResult = memoGateway.updateMemo(rolledMemo)
                            if (updateResult.isSuccess) {
                                if (wasOnToday) {
                                    memoGateway.recordRecurringCompletedToday(target.id, nowMillis)
                                }
                                if (rolledMemo.reminderOffsetMinutes >= 0) {
                                    memoGateway.scheduleReminder(rolledMemo, nowMillis)
                                }
                                liveMemosById[rolledMemo.id] = rolledMemo
                                anyMemoMutated = true
                                completedCount++
                                executedCount++
                                updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                            } else {
                                skippedCount++
                                updatedActions.add(
                                    action.withExecutionOutcome(
                                        executed = false,
                                        skipReason = updateResult.exceptionOrNull()?.localizedMessage ?: "周期顺延失败"
                                    )
                                )
                            }
                        }
                        else -> {
                            val toggleResult = memoGateway.toggleMemoCompletion(target.id, true)
                            if (toggleResult.isSuccess) {
                                memoGateway.cancelReminder(target.id)
                                liveMemosById[target.id] = target.copy(isCompleted = true)
                                anyMemoMutated = true
                                completedCount++
                                executedCount++
                                updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                            } else {
                                skippedCount++
                                updatedActions.add(
                                    action.withExecutionOutcome(
                                        executed = false,
                                        skipReason = toggleResult.exceptionOrNull()?.localizedMessage ?: "完成状态写入失败"
                                    )
                                )
                            }
                        }
                    }
                }

                is AiProposedAction.StartFocus -> {
                    val boundMemo = if (!action.memoId.isNullOrBlank() || !action.memoTitle.isNullOrBlank()) {
                        resolveLiveMemo(
                            memoId = action.memoId.orEmpty(),
                            memoTitle = action.memoTitle.orEmpty(),
                            memos = liveMemosById.values
                        )
                    } else {
                        null
                    }
                    val safeDuration = action.durationMinutes.coerceIn(5, 180)
                    val presetId = AiAssistantRepository.normalizeAmbientNoiseId(action.ambientNoise)
                    focusGateway.startFocus(
                        memo = boundMemo,
                        durationMinutes = safeDuration,
                        ambientPresetId = presetId
                    )
                    startedFocusRequest = StartFocusLaunchRequest(
                        memoId = boundMemo?.id ?: action.memoId,
                        memoTitle = boundMemo?.title ?: action.memoTitle,
                        durationMinutes = safeDuration,
                        ambientPresetId = presetId,
                        openFlipClock = action.openFlipClock
                    )
                    executedCount++
                    updatedActions.add(action.withExecutionOutcome(executed = true, skipReason = null))
                }
            }
        }

        if (anyMemoMutated) {
            memoGateway.syncExternalSurfaces(liveMemosById.values.toList())
        }

        val summary = buildExecutionSummary(
            createdMemoCount = createdMemoCount,
            createdStagePlans = createdStagePlans,
            createdStageItems = createdStageItems,
            updatedTimeCount = updatedTimeCount,
            updatedMetaCount = updatedMetaCount,
            appendedNoteCount = appendedNoteCount,
            completedCount = completedCount,
            startedFocusRequest = startedFocusRequest,
            skippedCount = skippedCount
        )

        return AiExecutionResult(
            updatedActions = updatedActions,
            executedCount = executedCount,
            skippedCount = skippedCount,
            executionSummary = summary,
            startFocusRequest = startedFocusRequest
        )
    }

    private data class CreateMemoOutcome(
        val createdMemo: MemoItem? = null,
        val error: String? = null
    )

    private suspend fun executeCreateMemo(
        action: AiProposedAction.CreateMemo,
        memoGateway: AiMemoExecutionGateway,
        defaults: AiExecutionDefaults,
        nowMillis: Long,
        projectId: String = "",
        projectTitle: String = ""
    ): CreateMemoOutcome {
        val cleanTitle = action.title.trim().take(120)
        if (cleanTitle.isEmpty()) {
            return CreateMemoOutcome(error = "待办标题为空")
        }

        val parsedDue = AiDateTimeParser.parse(action.dueTime, treatDateOnlyAsStart = false)
        val parsedStart = AiDateTimeParser.parse(action.startTime, treatDateOnlyAsStart = true)
        val isAllDay = when {
            parsedDue != null && parsedStart != null -> parsedDue.isAllDay && parsedStart.isAllDay
            parsedDue != null -> parsedDue.isAllDay
            parsedStart != null -> parsedStart.isAllDay
            else -> false
        }

        val deadlineMillis = when {
            parsedDue != null -> parsedDue.millis
            parsedStart != null -> parsedStart.millis
            defaults.defaultDueHour != null && defaults.defaultDueMinute != null -> {
                com.example.system.ReminderSchedulePolicy.computeDefaultNewMemoDueMillis(
                    nowMillis = nowMillis,
                    defaultHour = defaults.defaultDueHour,
                    defaultMinute = defaults.defaultDueMinute
                )
            }
            else -> 0L
        }
        val startTimeMillis = when {
            parsedStart != null && deadlineMillis > 0L && parsedStart.millis <= deadlineMillis -> parsedStart.millis
            else -> 0L
        }

        val category = action.category?.trim()?.take(50)?.ifEmpty { null } ?: defaults.defaultCategory
        val priority = AiAssistantProtocol.priorityLabelToLong(action.priority)
        val repeatRule = AiAssistantProtocol.normalizeRepeatRule(action.repeatRule) ?: "一次性日程"
        val reminderMode = AiAssistantProtocol.normalizeReminderMethod(action.reminderMethod)
            ?: defaults.defaultReminderMode
        val reminderOffset = action.reminderLeadMinutes ?: defaults.defaultReminderOffsetMinutes
        val reminderMillis = if (deadlineMillis > 0L && reminderOffset >= 0) {
            MemoTimeEngine.computePrimaryReminderMillis(
                isAllDay = isAllDay,
                startTimeMillis = startTimeMillis,
                deadlineMillis = deadlineMillis,
                reminderOffsetMinutes = reminderOffset
            )
        } else {
            0L
        }

        val draftMemo = MemoTimeEngine.normalizeMemoBounds(
            MemoItem(
                title = cleanTitle,
                plainContent = action.note?.trim().orEmpty(),
                styleSpansJson = "[]",
                imageUrisJson = "[]",
                category = category,
                isAllDay = isAllDay,
                startTimeMillis = startTimeMillis,
                deadlineMillis = deadlineMillis,
                reminderMillis = reminderMillis,
                reminderOffsetMinutes = reminderOffset,
                reminderMode = reminderMode,
                repeatRule = repeatRule,
                isCompleted = false,
                isPinnedToNotification = priority >= 3L,
                showInCountdown = defaults.defaultShowInCountdown,
                priority = priority,
                projectId = projectId,
                projectTitle = projectTitle
            )
        )

        val createResult = memoGateway.createMemo(draftMemo)
        return createResult.fold(
            onSuccess = { newId ->
                val persisted = draftMemo.copy(id = newId)
                if (persisted.deadlineMillis > 0L && persisted.reminderOffsetMinutes >= 0) {
                    memoGateway.scheduleReminder(persisted, nowMillis)
                }
                CreateMemoOutcome(createdMemo = persisted)
            },
            onFailure = { err ->
                CreateMemoOutcome(error = err.localizedMessage ?: "创建待办失败")
            }
        )
    }

    private fun resolveLiveMemo(
        memoId: String,
        memoTitle: String,
        memos: Collection<MemoItem>
    ): MemoItem? {
        return AiAssistantRepository.resolveTargetMemo(
            memoId = memoId,
            memoTitle = memoTitle,
            existingMemos = memos.toList()
        )
    }

    private fun buildExecutionSummary(
        createdMemoCount: Int,
        createdStagePlans: Int,
        createdStageItems: Int,
        updatedTimeCount: Int,
        updatedMetaCount: Int,
        appendedNoteCount: Int,
        completedCount: Int,
        startedFocusRequest: StartFocusLaunchRequest?,
        skippedCount: Int
    ): String {
        val parts = mutableListOf<String>()
        if (createdMemoCount > 0) parts.add("新建 $createdMemoCount 项待办")
        if (createdStagePlans > 0) parts.add("导入 $createdStageItems 项阶段任务")
        if (updatedTimeCount > 0) parts.add("调整 $updatedTimeCount 项时间")
        if (updatedMetaCount > 0) parts.add("更新 $updatedMetaCount 项属性")
        if (appendedNoteCount > 0) parts.add("补充 $appendedNoteCount 条备注")
        if (completedCount > 0) parts.add("完成 $completedCount 项待办")
        if (startedFocusRequest != null) {
            val suffix = if (startedFocusRequest.openFlipClock) "并准备进入翻页时钟" else ""
            parts.add("开启 ${startedFocusRequest.durationMinutes} 分钟专注$suffix")
        }

        val mainText = if (parts.isNotEmpty()) {
            "已执行：${parts.joinToString("、")}"
        } else {
            "未执行任何变更"
        }

        return if (skippedCount > 0) {
            "$mainText（$skippedCount 项跳过）"
        } else {
            mainText
        }
    }
}
