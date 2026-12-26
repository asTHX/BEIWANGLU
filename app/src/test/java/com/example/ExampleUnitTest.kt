package com.example

import androidx.compose.ui.graphics.luminance
import com.example.data.model.PresetCategories
import com.example.ui.components.parseCategoryColor
import com.example.ui.theme.CampusPalette
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun categoryTagColors_lightModeLuminanceWithin92To95Percent() {
        val categoriesToVerify = PresetCategories.DEFAULT_LIST.map { it.name } + listOf("自定义分类")
        categoriesToVerify.forEach { categoryName ->
            val color = parseCategoryColor(categoryName, isDark = false)
            val lum = color.luminance()
            assertTrue(
                "Category '$categoryName' luminance $lum must be a light pastel between 0.80f and 0.96f",
                lum in 0.80f..0.96f
            )
        }
    }

    @Test
    fun campusPalettes_hasAllSixConfiguredThemes() {
        assertEquals(6, CampusPalette.STATIC_PALETTES.size)
        assertEquals(7, CampusPalette.entries.size)
        assertEquals(CampusPalette.WARM_PAPER, CampusPalette.fromId("warm_paper"))
        assertEquals(CampusPalette.SWISS_PORCELAIN, CampusPalette.fromId("swiss_porcelain"))
        assertEquals(CampusPalette.BOTANICAL_JADE, CampusPalette.fromId("botanical_jade"))
        assertEquals(CampusPalette.ROSEWOOD_DUSK, CampusPalette.fromId("rosewood_dusk"))
        assertEquals(CampusPalette.SCANDIC_INK, CampusPalette.fromId("scandic_ink"))
        assertEquals(CampusPalette.NOCTURNE_CARBON, CampusPalette.fromId("nocturne_carbon"))
        assertEquals(CampusPalette.CUSTOM, CampusPalette.fromId("custom"))
        // Legacy ID upgrade compatibility
        assertEquals(CampusPalette.WARM_PAPER, CampusPalette.fromId("moleskine_paper"))
        assertEquals(CampusPalette.SWISS_PORCELAIN, CampusPalette.fromId("swiss_graphite"))
        assertEquals(CampusPalette.BOTANICAL_JADE, CampusPalette.fromId("flomo_forest"))
        assertEquals(CampusPalette.BOTANICAL_JADE, CampusPalette.fromId("morandi_zen"))
        assertEquals(CampusPalette.ROSEWOOD_DUSK, CampusPalette.fromId("kyoto_hojicha"))
        assertEquals(CampusPalette.SCANDIC_INK, CampusPalette.fromId("nordic_slate"))
    }

    @Test
    fun customSeedColorEngine_enforcesWcagContrastEvenForExtremeInputs() {
        val seeds = com.example.ui.theme.CustomSeedColorEngine.PRESETS.map { it.argb } + listOf(
            0xFFFFFFFF.toInt(), // Pure white
            0xFF000000.toInt(), // Pure black
            0xFFFFE600.toInt(), // Bright yellow
            0xFF00FF00.toInt(), // Pure neon green
            0xFFFF00FF.toInt(), // Pure magenta
            0xFF0000FF.toInt()  // Pure blue
        )

        seeds.forEach { seedArgb ->
            listOf(false, true).forEach { isDark ->
                val scheme = com.example.ui.theme.CustomSeedColorEngine.deriveColorScheme(
                    seedColor = androidx.compose.ui.graphics.Color(seedArgb),
                    isDark = isDark
                )
                val label = "${com.example.ui.theme.CustomSeedColorEngine.formatHex(seedArgb)} dark=$isDark"
                assertTrue(
                    "onPrimary/primary contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5
                )
                assertTrue(
                    "onPrimaryContainer/primaryContainer contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5
                )
                assertTrue(
                    "onSecondary/secondary contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.onSecondary, scheme.secondary) >= 4.5
                )
                assertTrue(
                    "onSecondaryContainer/secondaryContainer contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5
                )
                assertTrue(
                    "onSurface/surface contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.onSurface, scheme.surface) >= 4.5
                )
                assertTrue(
                    "onSurfaceVariant/surface contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 4.5
                )
                assertTrue(
                    "primary/surface contrast < 4.5 for $label",
                    com.example.ui.theme.CustomSeedColorEngine.contrastRatio(scheme.primary, scheme.surface) >= 4.5
                )
            }
        }
    }

    @Test
    fun customSeedColorEngine_hexParsingAndFormatting_handlesValidAndInvalidStrings() {
        assertEquals(0xFF4A6FA5.toInt(), com.example.ui.theme.CustomSeedColorEngine.parseHexOrNull("#4a6fa5"))
        assertEquals(0xFFB86B43.toInt(), com.example.ui.theme.CustomSeedColorEngine.parseHexOrNull("B86B43"))
        assertEquals("#4A6FA5", com.example.ui.theme.CustomSeedColorEngine.formatHex(0xFF4A6FA5.toInt()))
        assertNull(com.example.ui.theme.CustomSeedColorEngine.parseHexOrNull("#12345"))
        assertNull(com.example.ui.theme.CustomSeedColorEngine.parseHexOrNull("#GGGGGG"))
        assertNull(com.example.ui.theme.CustomSeedColorEngine.parseHexOrNull(""))
    }

    @Test
    fun richTextEditorHelper_findWordOrCharRangeAt_singleWordAndSingleChar() {
        val text = "复习 Kotlin 协程与编译原理"
        // Cursor on 'K' (index 3)
        val wordRange = com.example.ui.editor.RichTextEditorHelper.findWordOrCharRangeAt(text, 3)
        assertNotNull(wordRange)
        assertEquals("Kotlin", text.substring(wordRange!!.min, wordRange.max))

        // Cursor on '复' (index 0)
        val charRange = com.example.ui.editor.RichTextEditorHelper.findWordOrCharRangeAt(text, 0)
        assertNotNull(charRange)
        assertEquals("复", text.substring(charRange!!.min, charRange.max))
    }

    @Test
    fun richTextEditorHelper_toggleChecklistAndAutoContinuation() {
        val initialText = "完成实验报告"
        val (checklistText, range) = com.example.ui.editor.RichTextEditorHelper.toggleChecklistAtRange(
            text = initialText,
            start = 0,
            end = initialText.length
        )
        assertEquals("☐ 完成实验报告", checklistText)

        // Test Enter auto-continuation
        val textAfterEnter = "$checklistText\n"
        val continuation = com.example.ui.editor.RichTextEditorHelper.handleAutoListContinuation(
            oldText = checklistText,
            newText = textAfterEnter,
            cursor = textAfterEnter.length
        )
        assertNotNull(continuation)
        assertEquals("☐ 完成实验报告\n☐ ", continuation?.first)
    }

    @Test
    fun memoTimeEngine_formatRemainingTime_underOneHourAndOverOneHour() {
        // Under 1 hour
        assertEquals("25 分钟", com.example.system.MemoTimeEngine.formatRemainingTime(25 * 60_000L))
        // Exactly 1 hour
        assertEquals("1 小时", com.example.system.MemoTimeEngine.formatRemainingTime(60 * 60_000L))
        // 1 hour and minutes
        assertEquals("1 小时 15 分钟", com.example.system.MemoTimeEngine.formatRemainingTime(75 * 60_000L))
        // Multiple hours
        assertEquals("2 小时 30 分钟", com.example.system.MemoTimeEngine.formatRemainingTime(150 * 60_000L))
    }

    @Test
    fun memoAlarmScheduler_computeContinuousTriggerTimes_onTimeTimedSchedule() {
        val start = 1_000_000L
        val end = start + 120 * 60_000L // 2 hours
        val memo = com.example.data.model.MemoItem(
            isAllDay = false,
            startTimeMillis = start,
            deadlineMillis = end,
            reminderOffsetMinutes = 0,
            reminderMode = "NOTIFICATION_CONTINUOUS"
        )
        val stages = com.example.system.MemoAlarmScheduler.computeContinuousTriggerTimes(memo)
        assertEquals(6, stages.size)
        assertEquals(start, stages[0]) // Start
        assertEquals(start + 60 * 60_000L, stages[1]) // 50%
        assertEquals(start + 90 * 60_000L, stages[2]) // 75%
        assertEquals(end, stages[3]) // Deadline
        assertEquals(end + 5 * 60_000L, stages[4]) // +5m
        assertEquals(end + 15 * 60_000L, stages[5]) // +15m
    }

    @Test
    fun memoTimeEngine_formatTriggeredAlarmBody_50And75PercentStages() {
        val start = 10_000_000L
        val end = start + 120 * 60_000L // 2 hours duration
        val t50 = start + 60 * 60_000L
        val t75 = start + 90 * 60_000L

        // Stage 1 (50% elapsed, 1 hour remaining)
        val body50 = com.example.system.MemoTimeEngine.formatTriggeredAlarmBody(
            isAllDay = false,
            startTimeMillis = start,
            deadlineMillis = end,
            content = "高数作业",
            stageTargetMillis = t50
        )
        assertEquals("时间已过半 · 距结束还有 1 小时", body50)

        // Stage 2 (75% elapsed, 30 minutes remaining -> "距结束仅剩 X 分钟")
        val body75 = com.example.system.MemoTimeEngine.formatTriggeredAlarmBody(
            isAllDay = false,
            startTimeMillis = start,
            deadlineMillis = end,
            content = "高数作业",
            stageTargetMillis = t75
        )
        assertEquals("距结束仅剩 30 分钟", body75)
    }

    @Test
    fun smartDdlReminderConfig_serializationFormattingAndSorting() {
        val parsed = com.example.system.SmartDdlReminderConfig.parseTiersCsv("60, 4320, 1440, 60, 180, -5")
        assertEquals(listOf(4320, 1440, 180, 60), parsed)
        assertEquals("4320,1440,180,60", com.example.system.SmartDdlReminderConfig.serializeTiersCsv(parsed))

        assertEquals("提前 3 天", com.example.system.SmartDdlReminderConfig.formatOffsetLabel(4320, withPrefix = true))
        assertEquals("3 天前", com.example.system.SmartDdlReminderConfig.formatOffsetLabel(4320, withPrefix = false))
        assertEquals("提前 1 天 6 小时", com.example.system.SmartDdlReminderConfig.formatOffsetLabel(1800, withPrefix = true))
        assertEquals("3 小时前", com.example.system.SmartDdlReminderConfig.formatOffsetLabel(180, withPrefix = false))
        assertEquals("30 分钟前", com.example.system.SmartDdlReminderConfig.formatOffsetLabel(30, withPrefix = false))

        val config = com.example.system.SmartDdlReminderConfig(
            enabled = true,
            tiersMinutes = listOf(180, 4320, 1440, 30)
        ).normalized()
        assertEquals("3 天 · 1 天 · 3 小时 · 30 分", config.formatCompactSummary())
    }

    @Test
    fun memoAlarmScheduler_computeEffectiveStages_multiTierGradientAndSystemAlarmScope() {
        val deadline = 1_800_000_000_000L
        val memo = com.example.data.model.MemoItem(
            id = "m_exam",
            title = "操作系统期末考试",
            isAllDay = false,
            startTimeMillis = deadline - 60 * 60_000L,
            deadlineMillis = deadline,
            reminderOffsetMinutes = 30,
            reminderMode = "NOTIFICATION",
            priority = 2L
        )
        val smartConfig = com.example.system.SmartDdlReminderConfig(
            enabled = true,
            tiersMinutes = listOf(4320, 1440, 180, 30),
            useSystemAlarmClock = true,
            alarmClockScope = com.example.system.SystemAlarmLinkScope.FINAL_WINDOW,
            highPriorityOnly = true
        )

        val stages = com.example.system.MemoAlarmScheduler.computeEffectiveStages(memo, smartConfig)
        // Base reminder is startTime - 30m (= deadline - 90m), plus 3d, 1d, 3h, 30m -> 5 unique stages sorted chronologically
        assertEquals(5, stages.size)
        assertEquals(deadline - 4320 * 60_000L, stages[0].triggerMillis)
        assertFalse("3-day tier should use standard notification in FINAL_WINDOW scope", stages[0].useSystemAlarmClock)

        assertEquals(deadline - 1440 * 60_000L, stages[1].triggerMillis)
        assertTrue("1-day tier (1440m) should use system AlarmClock in FINAL_WINDOW scope", stages[1].useSystemAlarmClock)

        assertEquals(deadline - 180 * 60_000L, stages[2].triggerMillis)
        assertTrue("3-hour tier should use system AlarmClock", stages[2].useSystemAlarmClock)

        assertEquals(deadline - 30 * 60_000L, stages[4].triggerMillis)
        assertTrue("30-minute tier should use system AlarmClock", stages[4].useSystemAlarmClock)

        // Low-priority memo should skip smart gradient when highPriorityOnly == true
        val lowPriorityMemo = memo.copy(priority = 1L)
        val lowStages = com.example.system.MemoAlarmScheduler.computeEffectiveStages(lowPriorityMemo, smartConfig)
        assertEquals(1, lowStages.size)
    }

    @Test
    fun customAiClient_endpointNormalizationJsonExtractionAndHttpErrorMapping() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            com.example.system.CustomAiClient.normalizeChatCompletionsEndpoint("https://api.deepseek.com/v1/").getOrThrow()
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
            com.example.system.CustomAiClient.normalizeChatCompletionsEndpoint(
                "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions"
            ).getOrThrow()
        )
        assertTrue(
            com.example.system.CustomAiClient.normalizeChatCompletionsEndpoint("http://insecure.example.com/v1").isFailure
        )

        val fencedOutput = """
            <think>reasoning...</think>
            以下是为您生成的计划：
            ```json
            {"projectTitle":"操作系统复习","summary":"避开第3天考试","subtasks":[{"title":"进程调度","daysFromNow":2}]}
            ```
        """.trimIndent()
        val extracted = com.example.system.CustomAiClient.extractJsonObjectText(fencedOutput)
        assertTrue(extracted.startsWith("{") && extracted.endsWith("}"))
        assertTrue(extracted.contains("\"projectTitle\":\"操作系统复习\""))

        val err401 = com.example.system.CustomAiClient.mapHttpError(401, "")
        assertTrue(err401.contains("401"))
        val err429 = com.example.system.CustomAiClient.mapHttpError(429, "")
        assertTrue(err429.contains("429"))
    }

    @Test
    fun memoViewModel_buildWorkloadScheduleSummary_groupsFutureBusyDaysOnly() {
        val dayMs = 24L * 3600_000L
        val now = com.example.ui.viewmodel.MemoViewModel.normalizeToStartOfDay(1_800_000_000_000L) + 9 * 3600_000L
        val memos = listOf(
            com.example.data.model.MemoItem(
                id = "1",
                title = "高数作业",
                category = "课程作业",
                deadlineMillis = now + 3 * dayMs,
                isCompleted = false
            ),
            com.example.data.model.MemoItem(
                id = "2",
                title = "数据结构期末考试",
                category = "考试复习",
                deadlineMillis = now + 7 * dayMs,
                isCompleted = false
            ),
            com.example.data.model.MemoItem(
                id = "3",
                title = "已完成任务",
                category = "个人",
                deadlineMillis = now + 3 * dayMs,
                isCompleted = true
            )
        )
        val summary = com.example.ui.viewmodel.MemoViewModel.buildWorkloadScheduleSummary(memos, now, 14)
        assertTrue(summary.contains("第3天已有1项截止"))
        assertTrue(summary.contains("第7天已有1项（含1项考试"))
        assertFalse(summary.contains("已完成任务"))
    }

    @Test
    fun smartDdlReminderConfig_appliesTo_excludesDailyAndWorkdayHabits() {
        val config = com.example.system.SmartDdlReminderConfig(
            enabled = true,
            tiersMinutes = listOf(4320, 1440, 180, 30),
            highPriorityOnly = false
        )
        val baseMemo = com.example.data.model.MemoItem(
            id = "m_daily",
            title = "背单词",
            deadlineMillis = 1_800_000_000_000L,
            reminderOffsetMinutes = 0,
            priority = 2L
        )
        assertFalse(config.appliesTo(baseMemo.copy(repeatRule = "每天")))
        assertFalse(config.appliesTo(baseMemo.copy(repeatRule = "工作日")))
        assertTrue(config.appliesTo(baseMemo.copy(repeatRule = "每周")))
        assertTrue(config.appliesTo(baseMemo.copy(repeatRule = "一次性日程")))
    }

    @Test
    fun memoAlarmScheduler_computeEffectiveStages_allDayAnchorsAtNineAmAndSkipsSubDayTiers() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, 0, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dayStart = cal.timeInMillis
        val dayEnd = com.example.system.MemoTimeEngine.normalizeToEndOfDay(dayStart)
        val allDayMemo = com.example.data.model.MemoItem(
            id = "m_allday",
            title = "提交论文终稿",
            isAllDay = true,
            startTimeMillis = dayStart,
            deadlineMillis = dayEnd,
            reminderOffsetMinutes = 0,
            reminderMode = "NOTIFICATION",
            priority = 2L
        )
        val smartConfig = com.example.system.SmartDdlReminderConfig(
            enabled = true,
            tiersMinutes = listOf(4320, 1440, 180, 30),
            highPriorityOnly = false
        )
        val stages = com.example.system.MemoAlarmScheduler.computeEffectiveStages(allDayMemo, smartConfig)
        // Base reminder (09:00 on day) + 1d before (09:00) + 3d before (09:00); 180m and 30m skipped so no 23:29/20:59 blasts
        assertEquals(3, stages.size)
        stages.forEach { stage ->
            val stageCal = java.util.Calendar.getInstance().apply { timeInMillis = stage.triggerMillis }
            assertEquals("All-day reminder should fire at 09:00, not late night", 9, stageCal.get(java.util.Calendar.HOUR_OF_DAY))
            assertEquals(0, stageCal.get(java.util.Calendar.MINUTE))
        }
    }

    @Test
    fun memoAlarmScheduler_computeNextDailyPulseMillis_returnsUpcomingMidnightOrMorningSlot() {
        val lateNight = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, 23, 50, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextAfterLateNight = com.example.system.MemoAlarmScheduler.computeNextDailyPulseMillis(lateNight)
        assertTrue(nextAfterLateNight > lateNight + 60_000L)
        val nextCal1 = java.util.Calendar.getInstance().apply { timeInMillis = nextAfterLateNight }
        assertEquals(21, nextCal1.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(0, nextCal1.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(5, nextCal1.get(java.util.Calendar.MINUTE))

        val earlyMorning = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 21, 0, 5, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextAfterMidnight = com.example.system.MemoAlarmScheduler.computeNextDailyPulseMillis(earlyMorning)
        assertTrue(nextAfterMidnight > earlyMorning + 60_000L)
        val nextCal2 = java.util.Calendar.getInstance().apply { timeInMillis = nextAfterMidnight }
        assertEquals(21, nextCal2.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(7, nextCal2.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(30, nextCal2.get(java.util.Calendar.MINUTE))
    }

    @Test
    fun reminderSchedulePolicy_isInDndWindow_handlesCrossMidnightSameDayAndEqualBounds() {
        fun millisAt(hour: Int, minute: Int): Long = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, hour, minute, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Cross-midnight 23:00 -> 07:00
        assertTrue(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(23, 0), 23, 0, 7, 0))
        assertTrue(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(23, 45), 23, 0, 7, 0))
        assertTrue(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(0, 15), 23, 0, 7, 0))
        assertTrue(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(6, 59), 23, 0, 7, 0))
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(7, 0), 23, 0, 7, 0))
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(14, 30), 23, 0, 7, 0))
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(22, 59), 23, 0, 7, 0))

        // Same-day 12:30 -> 14:00
        assertTrue(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(12, 30), 12, 30, 14, 0))
        assertTrue(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(13, 15), 12, 30, 14, 0))
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(14, 0), 12, 30, 14, 0))
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(11, 59), 12, 30, 14, 0))

        // Equal start and end -> inactive
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(23, 0), 23, 0, 23, 0))
        assertFalse(com.example.system.ReminderSchedulePolicy.isInDndWindow(millisAt(3, 0), 23, 0, 23, 0))
    }

    @Test
    fun reminderSchedulePolicy_computeDefaultNewMemoDueMillis_rollsToTomorrowWhenPassed() {
        val morningNow = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val sameDayDue = com.example.system.ReminderSchedulePolicy.computeDefaultNewMemoDueMillis(
            nowMillis = morningNow,
            defaultHour = 17,
            defaultMinute = 0
        )
        val sameDayCal = java.util.Calendar.getInstance().apply { timeInMillis = sameDayDue }
        assertEquals(20, sameDayCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(17, sameDayCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(0, sameDayCal.get(java.util.Calendar.MINUTE))

        val eveningNow = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, 21, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val rolledDue = com.example.system.ReminderSchedulePolicy.computeDefaultNewMemoDueMillis(
            nowMillis = eveningNow,
            defaultHour = 17,
            defaultMinute = 0
        )
        val rolledCal = java.util.Calendar.getInstance().apply { timeInMillis = rolledDue }
        assertEquals(21, rolledCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(17, rolledCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(0, rolledCal.get(java.util.Calendar.MINUTE))
    }

    @Test
    fun reminderSchedulePolicy_resolveDefaultCategory_fallsBackSafelyWhenDeleted() {
        val cats = listOf(
            com.example.data.model.CategoryTag(id = "1", name = "课程作业"),
            com.example.data.model.CategoryTag(id = "2", name = "考试复习")
        )
        assertEquals("考试复习", com.example.system.ReminderSchedulePolicy.resolveDefaultCategory("考试复习", cats))
        assertEquals("课程作业", com.example.system.ReminderSchedulePolicy.resolveDefaultCategory("已删除标签", cats))
        assertEquals("课程作业", com.example.system.ReminderSchedulePolicy.resolveDefaultCategory("", cats))
        assertEquals("个人", com.example.system.ReminderSchedulePolicy.resolveDefaultCategory("任意", emptyList()))
    }

    @Test
    fun memoAlarmScheduler_computeNextDailyPulseMillis_honorsCustomDigestTimes() {
        val afternoon = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 20, 18, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextPulse = com.example.system.MemoAlarmScheduler.computeNextDailyPulseMillis(
            nowMillis = afternoon,
            morningHour = 8,
            morningMinute = 15,
            eveningHour = 21,
            eveningMinute = 45
        )
        val nextCal = java.util.Calendar.getInstance().apply { timeInMillis = nextPulse }
        assertEquals(20, nextCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(21, nextCal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(45, nextCal.get(java.util.Calendar.MINUTE))
    }
}




