package com.example

import com.example.data.local.room.CampusDdlDatabase
import com.example.data.local.room.toEntity
import com.example.data.model.ChecklistSafeguardParser
import com.example.data.model.MemoItem
import com.example.system.MemoAlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch4UpgradesTest {

    @Test
    fun checklistSafeguardParser_extractsOnlyUncheckedMarkdownAndUnicodeItems() {
        val content = """
            本周实验提交前核对：
            - [x] 已完成数据采集
            - [ ] 导出实验图表 PNG
            * [ ] 检查参考文献格式
            + [X] 已署名
            ☐ 压缩为学号命名 ZIP
            ☑ 已备份到云盘
        """.trimIndent()

        val unchecked = ChecklistSafeguardParser.extractUncheckedItems(content)
        assertEquals(
            listOf("导出实验图表 PNG", "检查参考文献格式", "压缩为学号命名 ZIP"),
            unchecked
        )
    }

    @Test
    fun checklistSafeguardParser_returnsEmptyWhenAllCheckedOrPlainText() {
        val allChecked = """
            - [x] 步骤一
            ☑ 步骤二
            普通正文行
        """.trimIndent()
        assertTrue(ChecklistSafeguardParser.extractUncheckedItems(allChecked).isEmpty())
        assertTrue(ChecklistSafeguardParser.extractUncheckedItems("只是普通备忘录内容").isEmpty())
        assertTrue(ChecklistSafeguardParser.extractUncheckedItems("").isEmpty())
    }

    @Test
    fun migration5To6_metadataAndEntityMappingPreserveEstimatedPomodoros() {
        assertEquals(5, CampusDdlDatabase.MIGRATION_5_6.startVersion)
        assertEquals(6, CampusDdlDatabase.MIGRATION_5_6.endVersion)
        assertEquals(
            "ALTER TABLE memos ADD COLUMN estimatedPomodoros INTEGER NOT NULL DEFAULT 0",
            CampusDdlDatabase.MIGRATION_5_6_SQL
        )

        val memo = MemoItem(
            id = "m_est_1",
            title = "撰写毕业设计开题报告",
            focusedMinutes = 50,
            estimatedPomodoros = 4
        )
        val roundTripped = memo.toEntity().toDomain()
        assertEquals(50, roundTripped.focusedMinutes)
        assertEquals(4, roundTripped.estimatedPomodoros)
    }

    @Test
    fun snooze30Minutes_shiftsReminderAndDueDeadlineAppropriately() {
        val now = 1_700_000_000_000L
        val thirtyMinMs = 30 * 60_000L

        // Case 1: overdue / due-now timed task shifts both reminder and deadline by +30m
        val dueNowMemo = MemoItem(
            id = "m_due",
            title = "提交作业",
            deadlineMillis = now - 60_000L,
            reminderMillis = now - 60_000L,
            isAllDay = false
        )
        val snoozedDue = MemoAlarmScheduler.computeSnoozedMemo(dueNowMemo, 30, now)
        assertEquals(now + thirtyMinMs, snoozedDue.reminderMillis)
        assertEquals(now + thirtyMinMs, snoozedDue.deadlineMillis)

        // Case 2: future deadline (> 30m away) keeps deadline intact, shifts reminder by +30m
        val futureDeadline = now + 4 * 3600_000L
        val futureMemo = MemoItem(
            id = "m_future",
            title = "高等数学期末考试",
            deadlineMillis = futureDeadline,
            reminderMillis = now,
            isAllDay = false
        )
        val snoozedFuture = MemoAlarmScheduler.computeSnoozedMemo(futureMemo, 30, now)
        assertEquals(now + thirtyMinMs, snoozedFuture.reminderMillis)
        assertEquals(futureDeadline, snoozedFuture.deadlineMillis)

        // Case 3: all-day memo preserves all-day bounds and updates reminderMillis only
        val allDayMemo = MemoItem(
            id = "m_allday",
            title = "返校注册",
            deadlineMillis = now + 10_000L,
            reminderMillis = now,
            isAllDay = true
        )
        val snoozedAllDay = MemoAlarmScheduler.computeSnoozedMemo(allDayMemo, 30, now)
        assertEquals(now + thirtyMinMs, snoozedAllDay.reminderMillis)
        assertEquals(allDayMemo.deadlineMillis, snoozedAllDay.deadlineMillis)
    }
}
