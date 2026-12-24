package com.example

import com.example.data.local.TodayProgressCalculator
import com.example.data.model.MemoItem
import com.example.data.repository.MemoRepository
import com.example.system.AmbientSoundPreset
import com.example.system.MemoTimeEngine
import com.example.system.computeEqualPowerCrossfadeGains
import com.example.ui.settings.AppPreferencesState
import com.example.ui.viewmodel.AiPlannerState
import com.example.ui.viewmodel.LocalStudyTemplate
import com.example.ui.viewmodel.MemoViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CoreDefectsRegressionTest {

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
    fun recurringCompletion_keepsTodayTotalAndIncrementsCompleted() {
        val now = localTimeMillis(2026, 12, 24, 10, 0)
        val todayDue = localTimeMillis(2026, 12, 24, 18, 0)
        val recurring = MemoItem(
            id = "rec_1",
            title = "每日单词打卡",
            deadlineMillis = todayDue,
            repeatRule = "DAILY",
            isCompleted = false
        )
        val oneOff1 = MemoItem(id = "m1", title = "高数作业", deadlineMillis = todayDue)
        val oneOff2 = MemoItem(id = "m2", title = "实验报告", deadlineMillis = todayDue)
        val oneOff3 = MemoItem(id = "m3", title = "英语听力", deadlineMillis = todayDue)

        val before = TodayProgressCalculator.computeTodayProgress(
            allMemos = listOf(recurring, oneOff1, oneOff2, oneOff3),
            nowMillis = now,
            completedRecurringIdsToday = emptySet()
        )
        assertEquals(4, before.totalCount)
        assertEquals(0, before.completedCount)
        assertEquals(4, before.pendingCount)

        // Complete recurring task -> rolled to tomorrow + recorded in today's ledger
        val rolledRecurring = MemoTimeEngine.advanceMemoToNextCycle(recurring, now)
        assertFalse(MemoTimeEngine.isMemoOnDay(rolledRecurring, now))

        val afterRecurring = TodayProgressCalculator.computeTodayProgress(
            allMemos = listOf(rolledRecurring, oneOff1, oneOff2, oneOff3),
            nowMillis = now,
            completedRecurringIdsToday = setOf(recurring.id)
        )
        assertEquals(4, afterRecurring.totalCount)
        assertEquals(1, afterRecurring.completedCount)
        assertEquals(3, afterRecurring.pendingCount)

        // Complete all remaining one-off tasks -> 4/4 all completed
        val allDone = TodayProgressCalculator.computeTodayProgress(
            allMemos = listOf(
                rolledRecurring,
                oneOff1.copy(isCompleted = true),
                oneOff2.copy(isCompleted = true),
                oneOff3.copy(isCompleted = true)
            ),
            nowMillis = now,
            completedRecurringIdsToday = setOf(recurring.id)
        )
        assertEquals(4, allDone.totalCount)
        assertEquals(4, allDone.completedCount)
        assertEquals(0, allDone.pendingCount)
        assertTrue(allDone.isAllCompleted)

        // Next day dateKey rolls over cleanly
        val tomorrow = localTimeMillis(2026, 12, 25, 0, 5)
        assertNotEquals(
            TodayProgressCalculator.dateKeyFor(now),
            TodayProgressCalculator.dateKeyFor(tomorrow)
        )
    }

    @Test
    fun stagePlanner_chapterAutoNeverFallsBackToCodingProject() {
        val viewModel = MemoViewModel(MemoRepository(db = null, localStore = null), "test_user")

        val chapterError = viewModel.buildLocalBackwardBreakdown(
            goalDescription = "Linear Algebra Final",
            totalDays = 14,
            template = LocalStudyTemplate.CHAPTER_AUTO
        )
        assertTrue("Expected Error when CHAPTER_AUTO has < 2 segments", chapterError is AiPlannerState.Error)
        assertFalse((chapterError as AiPlannerState.Error).needsApiConfig)

        val chapterSuccess = viewModel.buildLocalBackwardBreakdown(
            goalDescription = "线性代数期末：行列式、矩阵运算、线性方程组、特征值",
            totalDays = 14,
            template = LocalStudyTemplate.CHAPTER_AUTO
        )
        assertTrue(chapterSuccess is AiPlannerState.Success)
        chapterSuccess as AiPlannerState.Success
        assertEquals(LocalStudyTemplate.CHAPTER_AUTO, chapterSuccess.appliedTemplate)
        assertTrue(chapterSuccess.summary.contains("章节切分"))
        assertFalse(chapterSuccess.wasAutoDetected)

        val autoExam = viewModel.buildLocalBackwardBreakdown(
            goalDescription = "Linear Algebra Final",
            totalDays = 14,
            template = LocalStudyTemplate.AUTO_DETECT
        )
        assertTrue(autoExam is AiPlannerState.Success)
        autoExam as AiPlannerState.Success
        assertEquals(LocalStudyTemplate.EXAM_REVIEW, autoExam.appliedTemplate)
        assertTrue(autoExam.wasAutoDetected)
        assertTrue(autoExam.summary.contains("考试复习"))
        assertTrue(autoExam.subtasks.none { it.title.contains("需求分析") || it.content.contains("数据库") })

        val autoGeneral = viewModel.buildLocalBackwardBreakdown(
            goalDescription = "周末摄影外拍筹备",
            totalDays = 10,
            template = LocalStudyTemplate.AUTO_DETECT
        )
        assertTrue(autoGeneral is AiPlannerState.Success)
        autoGeneral as AiPlannerState.Success
        assertEquals(LocalStudyTemplate.GENERAL_STUDY, autoGeneral.appliedTemplate)
        assertTrue(autoGeneral.summary.contains("学习计划"))
        assertTrue(autoGeneral.subtasks.none { it.title.contains("需求分析") || it.content.contains("数据库") })
    }

    @Test
    fun ongoingNotification_countsAndInboxLinesNeverDuplicateTopTitle() {
        val now = localTimeMillis(2026, 12, 24, 15, 0)
        val overdue = MemoItem(
            id = "o1",
            title = "提交线性代数作业",
            deadlineMillis = localTimeMillis(2026, 12, 24, 13, 0),
            isCompleted = false
        )
        val tomorrow = MemoItem(
            id = "o2",
            title = "计算机网络期末复习与真题模拟训练重点整理清单超长标题测试",
            deadlineMillis = localTimeMillis(2026, 12, 25, 11, 50),
            isCompleted = false
        )
        val far1 = MemoItem(id = "f1", title = "远期计划1", deadlineMillis = localTimeMillis(2027, 1, 10, 18, 0))
        val far2 = MemoItem(id = "f2", title = "远期计划2", deadlineMillis = localTimeMillis(2027, 1, 12, 18, 0))
        val far3 = MemoItem(id = "f3", title = "远期计划3", deadlineMillis = localTimeMillis(2027, 1, 15, 18, 0))
        val done = MemoItem(id = "d1", title = "已完成项", deadlineMillis = now, isCompleted = true)

        val content = MemoTimeEngine.buildOngoingNotificationContent(
            memos = listOf(overdue, tomorrow, far1, far2, far3, done),
            nowMillis = now
        )

        assertEquals(5, content.totalPendingCount)
        assertEquals(2, content.focusedCount)
        assertEquals("提交线性代数作业", content.titleText)
        assertTrue(
            "Subtitle must reflect totalPendingCount - 1 = 4, got: ${content.subtitleText}",
            content.subtitleText.contains("另有 4 项待办")
        )
        assertEquals("重点 2 项 · 共 5 项待办", content.summaryText)

        // Line 1 must ONLY contain top memo time/status, never repeating top memo title
        assertEquals(2, content.inboxLines.size)
        assertFalse(
            "Line 1 must not duplicate top title: ${content.inboxLines[0]}",
            content.inboxLines[0].contains(overdue.title)
        )
        // Line 2 must contain " · " and truncate overly long title with ellipsis
        assertTrue(content.inboxLines[1].contains(" · "))
        assertTrue(content.inboxLines[1].endsWith("…"))

        // When focused == totalPending (2 == 2), summary should be "共 2 项待办"
        val exactContent = MemoTimeEngine.buildOngoingNotificationContent(
            memos = listOf(overdue, tomorrow),
            nowMillis = now
        )
        assertEquals("共 2 项待办", exactContent.summaryText)
        assertTrue(exactContent.subtitleText.contains("另有 1 项待办"))
    }

    @Test
    fun overdueDurationFormatter_handlesMinutesHoursAndDaysCleanly() {
        val minuteMs = 60_000L
        val hourMs = 60 * minuteMs
        val dayMs = 24 * hourMs

        assertEquals("已逾期 1 分钟", MemoTimeEngine.formatOverdueDuration(20_000L))
        assertEquals("已逾期 15 分钟", MemoTimeEngine.formatOverdueDuration(15 * minuteMs))
        assertEquals("已逾期 1 小时", MemoTimeEngine.formatOverdueDuration(1 * hourMs))
        assertEquals("已逾期 1 小时 2 分", MemoTimeEngine.formatOverdueDuration(1 * hourMs + 2 * minuteMs))
        assertEquals("已逾期 2 小时 30 分", MemoTimeEngine.formatOverdueDuration(2 * hourMs + 30 * minuteMs))
        assertEquals("已逾期 1 天", MemoTimeEngine.formatOverdueDuration(1 * dayMs + 3 * hourMs))
        assertEquals("已逾期 3 天", MemoTimeEngine.formatOverdueDuration(3 * dayMs))
        assertEquals("1 小时 2 分", MemoTimeEngine.formatOverdueDuration(1 * hourMs + 2 * minuteMs, includePrefix = false))
    }

    @Test
    fun ambientSoundPreset_preservesPadIdAndExposesFireplaceMetadata() {
        val resolvedFromPad = AmbientSoundPreset.fromId("pad")
        assertEquals(AmbientSoundPreset.AMBIENT_PAD, resolvedFromPad)
        assertEquals("pad", resolvedFromPad.id)
        assertEquals("暖炉微火", resolvedFromPad.label)
        assertEquals("ambient_fireplace", resolvedFromPad.rawResName)
        assertEquals(AmbientSoundPreset.AMBIENT_PAD, AmbientSoundPreset.fromId("fireplace"))
        assertEquals("ambient_rain", AmbientSoundPreset.WARM_DEEP_RAIN.rawResName)
        assertEquals("ambient_wind", AmbientSoundPreset.LATE_NIGHT_BREEZE.rawResName)
        assertEquals("ambient_study", AmbientSoundPreset.QUIET_STUDY.rawResName)
    }

    @Test
    fun equalPowerCrossfade_conservesPowerAcrossTransition() {
        val (outStart, inStart) = computeEqualPowerCrossfadeGains(0f)
        assertEquals(1f, outStart, 1e-4f)
        assertEquals(0f, inStart, 1e-4f)

        val (outMid, inMid) = computeEqualPowerCrossfadeGains(0.5f)
        assertEquals(1f, outMid * outMid + inMid * inMid, 1e-4f)

        val (outEnd, inEnd) = computeEqualPowerCrossfadeGains(1f)
        assertEquals(0f, outEnd, 1e-4f)
        assertEquals(1f, inEnd, 1e-4f)
    }

    @Test
    fun appPreferences_defaultsPermissionGuideFlagToFalse() {
        val defaults = AppPreferencesState()
        assertFalse(defaults.hasCompletedPermissionGuide)
        assertTrue(defaults.copy(hasCompletedPermissionGuide = true).hasCompletedPermissionGuide)
    }
}
