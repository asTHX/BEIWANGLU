package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MemoItem
import com.example.system.MemoLifecyclePhase
import com.example.system.MemoTimeEngine
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun readStringFromContext() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("学途备忘录", appName)
  }

  @Test
  fun allDayMemoNormalizesBoundsAndDisplaysAllDay() {
    val cal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 21, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val legacyAllDay = MemoItem(
      id = "1",
      title = "英语四级报名",
      isAllDay = true,
      startTimeMillis = cal.timeInMillis - 3600_000L,
      deadlineMillis = cal.timeInMillis
    )
    val normalized = MemoTimeEngine.normalizeMemoBounds(legacyAllDay)
    val startCal = Calendar.getInstance().apply { timeInMillis = normalized.startTimeMillis }
    val endCal = Calendar.getInstance().apply { timeInMillis = normalized.deadlineMillis }

    assertEquals(0, startCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(0, startCal.get(Calendar.MINUTE))
    assertEquals(23, endCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(59, endCal.get(Calendar.MINUTE))

    val nowSameDay = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 14, 0, 0)
    }.timeInMillis

    assertEquals("全天", MemoTimeEngine.formatTodayCardPill(normalized, nowSameDay))
    val cardPres = MemoTimeEngine.formatCardTimePresentation(normalized, nowSameDay)
    assertEquals("今日全天", cardPres.statusBadgeText)
  }

  @Test
  fun threeStageLifecycleResolvesAccurately() {
    val startCal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 20, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val endCal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 21, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val memo = MemoItem(
      id = "2",
      title = "十教北403交通宣讲",
      isAllDay = false,
      startTimeMillis = startCal.timeInMillis,
      deadlineMillis = endCal.timeInMillis
    )

    val beforeStart = startCal.timeInMillis - 30 * 60_000L // 20:00
    assertEquals(MemoLifecyclePhase.UPCOMING, MemoTimeEngine.resolvePhase(memo, beforeStart))
    assertEquals("20:30 开始", MemoTimeEngine.formatTodayCardPill(memo, beforeStart))
    val upcomingBanner = MemoTimeEngine.computeBannerCountdownState(memo, beforeStart)
    assertEquals("距离开始", upcomingBanner.statusLabel)

    val inProgress = startCal.timeInMillis + 15 * 60_000L // 20:45
    assertEquals(MemoLifecyclePhase.IN_PROGRESS, MemoTimeEngine.resolvePhase(memo, inProgress))
    assertEquals("进行中 · 21:30 截止", MemoTimeEngine.formatTodayCardPill(memo, inProgress))
    val activeBanner = MemoTimeEngine.computeBannerCountdownState(memo, inProgress)
    assertEquals("距离截止", activeBanner.statusLabel)

    val afterDeadline = endCal.timeInMillis + 10 * 60_000L // 21:40
    assertEquals(MemoLifecyclePhase.OVERDUE, MemoTimeEngine.resolvePhase(memo, afterDeadline))
  }

  @Test
  fun reminderAnchorUsesStartTimeForTimedAndMorningForAllDay() {
    val startCal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 20, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val endCal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 22, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }

    // 15 minutes before 20:30 -> 20:15
    val timedTrigger = MemoTimeEngine.computePrimaryReminderMillis(
      isAllDay = false,
      startTimeMillis = startCal.timeInMillis,
      deadlineMillis = endCal.timeInMillis,
      reminderOffsetMinutes = 15
    )
    val expectedTimed = startCal.timeInMillis - 15 * 60_000L
    assertEquals(expectedTimed, timedTrigger)

    // All-day task with 0 offset -> 09:00 on that day
    val allDayTrigger = MemoTimeEngine.computePrimaryReminderMillis(
      isAllDay = true,
      startTimeMillis = startCal.timeInMillis,
      deadlineMillis = endCal.timeInMillis,
      reminderOffsetMinutes = 0
    )
    val triggerCal = Calendar.getInstance().apply { timeInMillis = allDayTrigger }
    assertEquals(9, triggerCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(0, triggerCal.get(Calendar.MINUTE))
  }

  @Test
  fun ongoingNotificationInboxLinePutsStatusPrefixFirst() {
    val startCal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 20, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val endCal = Calendar.getInstance().apply {
      set(2026, Calendar.OCTOBER, 30, 21, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val memo = MemoItem(
      id = "3",
      title = "十教北403交通宣讲8点半开始提前十五分钟到场签到",
      isAllDay = false,
      startTimeMillis = startCal.timeInMillis,
      deadlineMillis = endCal.timeInMillis
    )
    val now = startCal.timeInMillis - 15 * 60_000L
    val line = MemoTimeEngine.formatOngoingInboxLine(memo, now)
    assertTrue("Expected time prefix first, got: $line", line.startsWith("今天 20:30 · "))
    assertTrue("Expected long title truncation, got: $line", line.endsWith("…"))
  }
}

