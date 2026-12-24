package com.example

import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.PomodoroTimerEngine
import com.example.system.ai.AiActionExecutor
import com.example.system.ai.AiAssistantMode
import com.example.system.ai.AiAssistantRepository
import com.example.system.ai.AiContextBuilder
import com.example.system.ai.AiExecutionDefaults
import com.example.system.ai.AiFocusExecutionGateway
import com.example.system.ai.AiMemoExecutionGateway
import com.example.system.ai.AiProposedAction
import com.example.system.ai.AiStageItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiAssistantCoreTest {

    private fun localTimeMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun contextBuilder_enforcesPrivacyRedlineAndModeItemCaps() {
        val now = localTimeMillis(2026, 4, 15, 10, 0)
        val secretBody = "PRIVATE_DIARY_SECRET_TOKEN_999"
        val secretSpans = """[{"s":0,"e":10,"t":"BOLD"}]"""
        val secretImages = """["content://media/private_photo_123.jpg"]"""

        val memos = (1..35).map { idx ->
            MemoItem(
                id = "memo_$idx",
                title = "任务 $idx",
                plainContent = "$secretBody #$idx",
                styleSpansJson = secretSpans,
                imageUrisJson = secretImages,
                category = if (idx % 2 == 0) "课程作业" else "考试复习",
                deadlineMillis = now + (idx - 5) * 3_600_000L, // items 1..4 are overdue
                priority = if (idx % 3 == 0) 3L else 1L,
                isCompleted = idx == 35 // completed memo should never enter context
            )
        }
        val categories = listOf(
            CategoryTag(id = "c1", name = "课程作业"),
            CategoryTag(id = "c2", name = "考试复习"),
            CategoryTag(id = "c3", name = "科研实验")
        )
        val focusSessions = listOf(
            FocusSessionEntity(
                id = "f1",
                taskTitle = "高数",
                category = "考试复习",
                timerMode = "COUNTDOWN",
                plannedMinutes = 45,
                actualMinutes = 45,
                startTimeMillis = now - 2 * 86_400_000L,
                endTimeMillis = now - 2 * 86_400_000L + 45 * 60_000L,
                status = PomodoroTimerEngine.STATUS_COMPLETED
            ),
            FocusSessionEntity(
                id = "f2",
                taskTitle = "线代",
                category = "课程作业",
                timerMode = "COUNTDOWN",
                plannedMinutes = 25,
                actualMinutes = 12,
                startTimeMillis = now - 1 * 86_400_000L,
                endTimeMillis = now - 1 * 86_400_000L + 12 * 60_000L,
                status = PomodoroTimerEngine.STATUS_ABANDONED
            ),
            // Older than 7 days -> must be excluded
            FocusSessionEntity(
                id = "f_old",
                taskTitle = "旧专注",
                category = "课程作业",
                timerMode = "COUNTDOWN",
                plannedMinutes = 120,
                actualMinutes = 120,
                startTimeMillis = now - 10 * 86_400_000L,
                endTimeMillis = now - 10 * 86_400_000L + 120 * 60_000L,
                status = PomodoroTimerEngine.STATUS_COMPLETED
            )
        )

        val quickSnapshot = AiContextBuilder.build(
            mode = AiAssistantMode.QUICK_ACTION,
            allMemos = memos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = now,
            academicWeekLabel = "第 7 周"
        )
        assertEquals(AiContextBuilder.MAX_QUICK_ACTION_MEMOS, quickSnapshot.memos.size)
        assertEquals(34, quickSnapshot.totalActiveMemoCount)
        assertNull(quickSnapshot.sevenDayFocusSummary)
        assertTrue(quickSnapshot.memos.all { it.category == null && it.priority == null && it.isOverdue == null })

        val quickPrompt = quickSnapshot.toPromptText()
        assertFalse(quickPrompt.contains(secretBody))
        assertFalse(quickPrompt.contains("styleSpansJson"))
        assertFalse(quickPrompt.contains("private_photo_123"))
        assertFalse(quickPrompt.contains("memo_35"))
        assertTrue(quickPrompt.contains("第 7 周"))
        assertTrue(quickPrompt.contains("ALARM（同步系统闹钟强唤醒）"))
        assertTrue(quickPrompt.contains("pad（暖炉微火）"))

        val planSnapshot = AiContextBuilder.build(
            mode = AiAssistantMode.PLAN_QA,
            allMemos = memos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = now,
            academicWeekLabel = "第 7 周"
        )
        assertEquals(AiContextBuilder.MAX_PLAN_QA_MEMOS, planSnapshot.memos.size)
        assertNotNull(planSnapshot.sevenDayFocusSummary)
        assertEquals(57, planSnapshot.sevenDayFocusSummary?.totalFocusMinutes)
        assertEquals(1, planSnapshot.sevenDayFocusSummary?.completedSessions)
        assertEquals(1, planSnapshot.sevenDayFocusSummary?.abandonedSessions)
        assertTrue(planSnapshot.memos.first().isOverdue == true)

        val planPrompt = planSnapshot.toPromptText()
        assertFalse(planPrompt.contains(secretBody))
        assertFalse(planPrompt.contains("private_photo_123"))
        assertTrue(planPrompt.contains("累计专注 57 分钟"))
    }

    @Test
    fun parser_handlesWrappedJson_filtersForbiddenAndMalformedActions_andHydratesOldDue() {
        val repo = AiAssistantRepository()
        val existing = listOf(
            MemoItem(
                id = "m_algo",
                title = "算法实验报告",
                deadlineMillis = localTimeMillis(2026, 4, 18, 22, 0),
                category = "课程作业"
            ),
            MemoItem(
                id = "m_english",
                title = "英语演讲稿",
                deadlineMillis = localTimeMillis(2026, 4, 19, 18, 0),
                category = "考试复习"
            )
        )

        val rawResponse = """
            <think>先帮用户拆出动作，忽略危险操作。</think>
            好的，帮你整理好了：
            ```json
            {
              "reply": "已为你整理 7 项可执行提案，确认后生效。",
              "actions": [
                {
                  "type": "CREATE_MEMO",
                  "title": "交离散数学作业",
                  "dueTime": "2026-04-20 20:00",
                  "category": "课程作业",
                  "priority": "紧急",
                  "repeatRule": "WEEKLY",
                  "reminderMethod": "系统闹钟",
                  "reminderLeadMinutes": 30
                },
                {
                  "type": "DELETE_MEMO",
                  "memoId": "m_algo"
                },
                {
                  "type": "CLEAR_COMPLETED"
                },
                {
                  "type": "UPDATE_SETTINGS",
                  "theme": "light"
                },
                {
                  "type": "CREATE_MEMO",
                  "title": ""
                },
                {
                  "type": "CREATE_STAGE_PLAN",
                  "projectTitle": "操作系统期中复习",
                  "category": "考试复习",
                  "stages": [
                    {"title": "梳理进程调度", "dueTime": "2026-04-17 21:00", "priority": "high"},
                    {"title": "刷历年真题", "dueTime": "2026-04-19 21:00", "priority": "urgent"}
                  ]
                },
                {
                  "type": "UPDATE_MEMO_TIME",
                  "memoId": "m_algo",
                  "memoTitle": "算法实验报告",
                  "newDueTime": "2026-04-21 23:00"
                },
                {
                  "type": "UPDATE_MEMO_META",
                  "memoId": "m_english",
                  "priority": "high",
                  "isPinnedToNotification": true,
                  "reminderMethod": "ALARM"
                },
                {
                  "type": "APPEND_NOTE",
                  "memoId": "m_algo",
                  "textToAppend": "补充时间复杂度对比表"
                },
                {
                  "type": "COMPLETE_MEMO",
                  "memoId": "m_english"
                },
                {
                  "type": "START_FOCUS",
                  "memoId": "m_algo",
                  "durationMinutes": 45,
                  "ambientNoise": "暖炉微火",
                  "openFlipClock": true
                }
              ]
            }
            ```
            希望这些安排有帮助！
        """.trimIndent()

        val parsed = repo.parseAssistantResponse(rawResponse, existing)
        assertFalse(parsed.usedPlainTextFallback)
        assertEquals("已为你整理 7 项可执行提案，确认后生效。", parsed.reply)
        assertEquals(7, parsed.actions.size)

        val a1 = parsed.actions[0] as AiProposedAction.CreateMemo
        assertEquals("交离散数学作业", a1.title)
        assertEquals("urgent", a1.priority)
        assertEquals("每周", a1.repeatRule)
        assertEquals("ALARM", a1.reminderMethod)
        assertEquals(30, a1.reminderLeadMinutes)

        val a2 = parsed.actions[1] as AiProposedAction.CreateStagePlan
        assertEquals("操作系统期中复习", a2.projectTitle)
        assertEquals(2, a2.stages.size)

        val a3 = parsed.actions[2] as AiProposedAction.UpdateMemoTime
        assertEquals("m_algo", a3.memoId)
        assertEquals("2026-04-18 22:00", a3.oldDueTimeDisplay)
        assertEquals("2026-04-21 23:00", a3.newDueTime)

        val a4 = parsed.actions[3] as AiProposedAction.UpdateMemoMeta
        assertEquals("m_english", a4.memoId)
        assertEquals("high", a4.priority)
        assertEquals(true, a4.isPinnedToNotification)
        assertEquals("ALARM", a4.reminderMethod)
        assertNull(a4.category)

        val a5 = parsed.actions[4] as AiProposedAction.AppendNote
        assertEquals("补充时间复杂度对比表", a5.textToAppend)

        val a6 = parsed.actions[5] as AiProposedAction.CompleteMemo
        assertEquals("m_english", a6.memoId)

        val a7 = parsed.actions[6] as AiProposedAction.StartFocus
        assertEquals(45, a7.durationMinutes)
        assertEquals("pad", a7.ambientNoise)
        assertTrue(a7.openFlipClock)
    }

    @Test
    fun parser_degradesGracefullyToPlainTextWhenModelDoesNotOutputJson() {
        val repo = AiAssistantRepository()
        val rawText = "<think>用户只是在问建议</think>建议今晚先花 45 分钟完成算法实验，再复盘英语演讲稿。"
        val parsed = repo.parseAssistantResponse(rawText)
        assertTrue(parsed.usedPlainTextFallback)
        assertTrue(parsed.actions.isEmpty())
        assertEquals("建议今晚先花 45 分钟完成算法实验，再复盘英语演讲稿。", parsed.reply)
    }

    @Test
    fun executor_executesAllSevenActionsSafely_preservesRichSpans_andHandlesRecurringAndSkipReasons() = runBlocking {
        val now = localTimeMillis(2026, 4, 15, 10, 0)
        val initialSpans = """[{"s":0,"e":4,"t":"BOLD"}]"""
        val initialImages = """["content://media/lab_fig1.png"]"""

        val memoEditTarget = MemoItem(
            id = "m_edit",
            title = "编译原理实验",
            plainContent = "第一行重点内容",
            styleSpansJson = initialSpans,
            imageUrisJson = initialImages,
            category = "课程作业",
            startTimeMillis = localTimeMillis(2026, 4, 16, 14, 0),
            deadlineMillis = localTimeMillis(2026, 4, 16, 16, 0),
            reminderOffsetMinutes = 15,
            priority = 1L
        )
        val memoRecurring = MemoItem(
            id = "m_daily",
            title = "背 30 个四六级单词",
            deadlineMillis = localTimeMillis(2026, 4, 15, 22, 0),
            repeatRule = "每天",
            reminderOffsetMinutes = 10,
            isCompleted = false
        )
        val memoOneOff = MemoItem(
            id = "m_done",
            title = "提交实验预约表",
            deadlineMillis = localTimeMillis(2026, 4, 15, 18, 0),
            isCompleted = false
        )

        val fakeMemoGateway = FakeMemoGateway(listOf(memoEditTarget, memoRecurring, memoOneOff))
        val fakeFocusGateway = FakeFocusGateway()

        val actions = listOf(
            // 1. CreateMemo
            AiProposedAction.CreateMemo(
                title = "物理实验预习",
                dueTime = "2026-04-17 19:00",
                category = "科研实验",
                priority = "high",
                reminderMethod = "ALARM",
                reminderLeadMinutes = 30
            ),
            // 2. CreateStagePlan (1 selected, 1 unselected)
            AiProposedAction.CreateStagePlan(
                projectTitle = "论文开题",
                category = "科研实验",
                stages = listOf(
                    AiStageItem(title = "文献调研", dueTime = "2026-04-18 20:00", priority = "high", selected = true),
                    AiStageItem(title = "跳过阶段", dueTime = "2026-04-19 20:00", selected = false)
                )
            ),
            // 3. UpdateMemoMeta (must preserve time & rich body)
            AiProposedAction.UpdateMemoMeta(
                memoId = "m_edit",
                memoTitle = "编译原理实验",
                priority = "urgent",
                isPinnedToNotification = true
            ),
            // 4. AppendNote (must append after newline and preserve spans & images byte-for-byte)
            AiProposedAction.AppendNote(
                memoId = "m_edit",
                memoTitle = "编译原理实验",
                textToAppend = "附：检查 LL(1) 文法冲突"
            ),
            // 5. UpdateMemoTime
            AiProposedAction.UpdateMemoTime(
                memoId = "m_edit",
                memoTitle = "编译原理实验",
                newDueTime = "2026-04-18 21:00"
            ),
            // 6a. CompleteMemo (recurring -> advances cycle & logs today ledger)
            AiProposedAction.CompleteMemo(
                memoId = "m_daily",
                memoTitle = "背 30 个四六级单词"
            ),
            // 6b. CompleteMemo (one-off -> marks completed & cancels alarm)
            AiProposedAction.CompleteMemo(
                memoId = "m_done",
                memoTitle = "提交实验预约表"
            ),
            // 7. StartFocus
            AiProposedAction.StartFocus(
                memoId = "m_edit",
                memoTitle = "编译原理实验",
                durationMinutes = 45,
                ambientNoise = "rain",
                openFlipClock = true
            ),
            // Unselected action -> must stay untouched
            AiProposedAction.CreateMemo(
                title = "未勾选不该创建",
                selected = false
            ),
            // Missing ID -> must skip with clear reason
            AiProposedAction.CompleteMemo(
                memoId = "non_existent_id",
                memoTitle = "不存在的待办"
            )
        )

        val result = AiActionExecutor.executeSelectedActions(
            actions = actions,
            existingMemos = listOf(memoEditTarget, memoRecurring, memoOneOff),
            memoGateway = fakeMemoGateway,
            focusGateway = fakeFocusGateway,
            defaults = AiExecutionDefaults(),
            nowMillis = now
        )

        assertEquals(8, result.executedCount)
        assertEquals(1, result.skippedCount)
        assertEquals(1, fakeMemoGateway.syncCallCount)

        // Verify edited memo preserved spans & images while updating meta, note, and deadline
        val edited = fakeMemoGateway.store["m_edit"]!!
        assertEquals(3L, edited.priority)
        assertTrue(edited.isPinnedToNotification)
        assertEquals("第一行重点内容\n附：检查 LL(1) 文法冲突", edited.plainContent)
        assertEquals(initialSpans, edited.styleSpansJson)
        assertEquals(initialImages, edited.imageUrisJson)
        assertEquals(localTimeMillis(2026, 4, 18, 21, 0), edited.deadlineMillis)

        // Verify stage plan created only selected stage with non-empty shared projectId
        val stageMemos = fakeMemoGateway.store.values.filter { it.projectTitle == "论文开题" }
        assertEquals(1, stageMemos.size)
        assertEquals("文献调研", stageMemos.first().title)
        assertTrue(stageMemos.first().projectId.startsWith("proj_"))

        // Verify unselected memo was NOT created
        assertFalse(fakeMemoGateway.store.values.any { it.title == "未勾选不该创建" })

        // Verify recurring completion rolled to next day and recorded today's ledger
        val rolledDaily = fakeMemoGateway.store["m_daily"]!!
        assertFalse(rolledDaily.isCompleted)
        assertTrue(rolledDaily.deadlineMillis > localTimeMillis(2026, 4, 15, 22, 0))
        assertTrue(fakeMemoGateway.recordedRecurringToday.contains("m_daily"))

        // Verify one-off completion marked completed and canceled alarm
        assertTrue(fakeMemoGateway.store["m_done"]!!.isCompleted)
        assertTrue(fakeMemoGateway.canceledAlarmIds.contains("m_done"))

        // Verify focus launch request & gateway call
        assertNotNull(result.startFocusRequest)
        assertEquals(45, result.startFocusRequest?.durationMinutes)
        assertEquals("rain", result.startFocusRequest?.ambientPresetId)
        assertTrue(result.startFocusRequest?.openFlipClock == true)
        assertEquals("m_edit", fakeFocusGateway.lastMemo?.id)
        assertEquals(45, fakeFocusGateway.lastDuration)
        assertEquals("rain", fakeFocusGateway.lastPresetId)

        // Verify missing ID item got skipReason and unselected remained not executed
        assertFalse(result.updatedActions[8].isExecuted)
        assertNull(result.updatedActions[8].skipReason)
        assertFalse(result.updatedActions[9].isExecuted)
        assertNotNull(result.updatedActions[9].skipReason)
    }

    private class FakeMemoGateway(initial: List<MemoItem>) : AiMemoExecutionGateway {
        val store = LinkedHashMap<String, MemoItem>().apply {
            initial.forEach { put(it.id, it) }
        }
        val recordedRecurringToday = mutableListOf<String>()
        val scheduledAlarmIds = mutableListOf<String>()
        val canceledAlarmIds = mutableListOf<String>()
        var syncCallCount = 0
        private var idSeq = 1

        override suspend fun createMemo(memo: MemoItem): Result<String> {
            val newId = "created_${idSeq++}"
            store[newId] = memo.copy(id = newId)
            return Result.success(newId)
        }

        override suspend fun updateMemo(memo: MemoItem): Result<Unit> {
            store[memo.id] = memo
            return Result.success(Unit)
        }

        override suspend fun toggleMemoCompletion(memoId: String, isCompleted: Boolean): Result<Unit> {
            val existing = store[memoId] ?: return Result.failure(IllegalArgumentException("missing"))
            store[memoId] = existing.copy(isCompleted = isCompleted)
            return Result.success(Unit)
        }

        override fun recordRecurringCompletedToday(memoId: String, nowMillis: Long) {
            recordedRecurringToday.add(memoId)
        }

        override fun scheduleReminder(memo: MemoItem, nowMillis: Long) {
            scheduledAlarmIds.add(memo.id)
        }

        override fun cancelReminder(memoId: String) {
            canceledAlarmIds.add(memoId)
        }

        override fun syncExternalSurfaces(allMemos: List<MemoItem>) {
            syncCallCount++
        }
    }

    private class FakeFocusGateway : AiFocusExecutionGateway {
        var lastMemo: MemoItem? = null
        var lastDuration: Int = 0
        var lastPresetId: String? = null

        override fun startFocus(memo: MemoItem?, durationMinutes: Int, ambientPresetId: String?) {
            lastMemo = memo
            lastDuration = durationMinutes
            lastPresetId = ambientPresetId
        }
    }
}
