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

  @Test
  fun appPreferencesState_prefsAndJsonRoundTrip_andLegacyMalformedTolerance() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("test_round7_prefs", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    val custom = com.example.ui.settings.AppPreferencesState(
      defaultDueHour = 18,
      defaultDueMinute = 30,
      defaultCategory = "课程作业",
      showHomeRadarCard = false,
      collapseHomeMilestonesByDefault = true,
      defaultHomeStatusFilter = com.example.ui.settings.HomeStatusFilterDefault.PENDING,
      confirmBeforeComplete = false,
      morningDigestHour = 8,
      morningDigestMinute = 15,
      eveningDigestHour = 21,
      eveningDigestMinute = 45,
      dndEnabled = true,
      dndStartHour = 22,
      dndStartMinute = 30,
      dndEndHour = 6,
      dndEndMinute = 45,
      widgetBgStyle = com.example.ui.settings.WidgetBgStyle.TRANSLUCENT
    )
    com.example.ui.settings.AppPreferencesState.save(prefs, custom)
    val loadedFromPrefs = com.example.ui.settings.AppPreferencesState.load(prefs)
    assertEquals(18, loadedFromPrefs.defaultDueHour)
    assertEquals(30, loadedFromPrefs.defaultDueMinute)
    assertEquals("课程作业", loadedFromPrefs.defaultCategory)
    assertEquals(false, loadedFromPrefs.showHomeRadarCard)
    assertEquals(true, loadedFromPrefs.collapseHomeMilestonesByDefault)
    assertEquals(com.example.ui.settings.HomeStatusFilterDefault.PENDING, loadedFromPrefs.defaultHomeStatusFilter)
    assertEquals(false, loadedFromPrefs.confirmBeforeComplete)
    assertEquals(8, loadedFromPrefs.morningDigestHour)
    assertEquals(15, loadedFromPrefs.morningDigestMinute)
    assertEquals(21, loadedFromPrefs.eveningDigestHour)
    assertEquals(45, loadedFromPrefs.eveningDigestMinute)
    assertEquals(true, loadedFromPrefs.dndEnabled)
    assertEquals(22, loadedFromPrefs.dndStartHour)
    assertEquals(30, loadedFromPrefs.dndStartMinute)
    assertEquals(6, loadedFromPrefs.dndEndHour)
    assertEquals(45, loadedFromPrefs.dndEndMinute)
    assertEquals(com.example.ui.settings.WidgetBgStyle.TRANSLUCENT, loadedFromPrefs.widgetBgStyle)

    val json = com.example.ui.settings.AppPreferencesState.toPreferencesJson(custom)
    val restored = com.example.ui.settings.AppPreferencesState.mergeFromPreferencesJson(
      current = com.example.ui.settings.AppPreferencesState(),
      obj = json
    )
    assertEquals(18, restored.defaultDueHour)
    assertEquals("课程作业", restored.defaultCategory)
    assertEquals(false, restored.showHomeRadarCard)
    assertEquals(com.example.ui.settings.WidgetBgStyle.TRANSLUCENT, restored.widgetBgStyle)

    val malformed = org.json.JSONObject().apply {
      put("default_due_hour", "not_a_number")
      put("show_home_radar_card", "invalid_bool")
      put("widget_bg_style", "UNKNOWN_STYLE")
    }
    val baseline = com.example.ui.settings.AppPreferencesState()
    val safeMerged = com.example.ui.settings.AppPreferencesState.mergeFromPreferencesJson(baseline, malformed)
    assertEquals(baseline.defaultDueHour, safeMerged.defaultDueHour)
    assertEquals(baseline.showHomeRadarCard, safeMerged.showHomeRadarCard)
    assertEquals(baseline.widgetBgStyle, safeMerged.widgetBgStyle)
  }

  @Test
  fun widgetThemeRenderer_switchesCardAlphaBetweenSolidAndTranslucent() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("campus_ddl_theme_prefs", Context.MODE_PRIVATE)
    com.example.ui.settings.AppPreferencesState.save(
      prefs,
      com.example.ui.settings.AppPreferencesState(widgetBgStyle = com.example.ui.settings.WidgetBgStyle.SOLID)
    )
    val solidAlpha = (com.example.widget.WidgetThemeRenderer.resolvePalette(context).cardFillArgb ushr 24) and 0xFF

    com.example.ui.settings.AppPreferencesState.save(
      prefs,
      com.example.ui.settings.AppPreferencesState(widgetBgStyle = com.example.ui.settings.WidgetBgStyle.TRANSLUCENT)
    )
    val translucentAlpha = (com.example.widget.WidgetThemeRenderer.resolvePalette(context).cardFillArgb ushr 24) and 0xFF

    assertTrue("Solid alpha ($solidAlpha) should be >= 245 (~96%)", solidAlpha >= 245)
    assertTrue("Translucent alpha ($translucentAlpha) should be in 215..228 (~85-89%)", translucentAlpha in 215..228)
    assertTrue("Solid alpha should exceed translucent alpha", solidAlpha > translucentAlpha)
  }
}

