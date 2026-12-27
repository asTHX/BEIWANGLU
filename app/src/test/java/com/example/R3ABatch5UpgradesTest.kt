package com.example

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.data.model.MemoItem
import com.example.system.AiProviderPreset
import com.example.system.CustomAiClient
import com.example.system.MemoAlarmReceiver
import com.example.system.MemoTimeEngine
import com.example.system.ai.AiAssistantRepository
import com.example.ui.assistant.buildAiMarkdownAnnotatedString
import com.example.ui.assistant.findMentionedLocalMemos
import com.example.ui.home.formatTriageDateKey
import com.example.ui.home.parseMemoBodyPreviewLines
import com.example.ui.home.selectEveningTriageCandidates
import com.example.ui.home.shouldShowEveningTriageBanner
import com.example.ui.pomodoro.CategorySlice
import com.example.ui.pomodoro.FocusBriefingData
import com.example.ui.pomodoro.buildBookplateCompanionQuote
import com.example.ui.pomodoro.resolveWeeklySealLabel
import com.example.ui.theme.NocturneCarbonDarkScheme
import com.example.ui.theme.NocturneCarbonLightScheme
import com.example.ui.theme.atelierGroupedItemShape
import kotlin.math.abs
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
class R3ABatch5UpgradesTest {

    @Test
    fun parseMemoBodyPreviewLines_stripsMarkdownAndUnicodeChecklists() {
        val raw = """
            - [ ] 整理高数第三章笔记
            * [x] 提交线代作业
            + [X] 复习概率论公式
            ☐ 准备明早实验预习报告
            ☑ 打卡英语单词
        """.trimIndent()

        val parsed = parseMemoBodyPreviewLines(raw, maxLines = 5)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals(5, parsed.size)

        assertTrue(parsed[0].isChecklist)
        assertFalse(parsed[0].isChecked)
        assertEquals("整理高数第三章笔记", parsed[0].text)

        assertTrue(parsed[1].isChecklist)
        assertTrue(parsed[1].isChecked)
        assertEquals("提交线代作业", parsed[1].text)

        assertTrue(parsed[2].isChecklist)
        assertTrue(parsed[2].isChecked)
        assertEquals("复习概率论公式", parsed[2].text)

        assertTrue(parsed[3].isChecklist)
        assertFalse(parsed[3].isChecked)
        assertEquals("准备明早实验预习报告", parsed[3].text)

        assertTrue(parsed[4].isChecklist)
        assertTrue(parsed[4].isChecked)
        assertEquals("打卡英语单词", parsed[4].text)

        assertNull(parseMemoBodyPreviewLines("普通备忘正文，不含待办清单", maxLines = 2))
    }

    @Test
    fun aiReplySanitization_removesLeakedIdsFormatsMarkdownAndFindsMentionedMemos() {
        val leaked = "建议先完成 [id=550e8400-e29b-41d4-a716-446655440000] **操作系统实验报告**，再推进：\n- [id=abc-123] 复习计算机网络"
        val clean = AiAssistantRepository.sanitizeAiReplyText(leaked)
        assertFalse(clean.contains("[id="))
        assertTrue(clean.contains("操作系统实验报告"))

        val styled = buildAiMarkdownAnnotatedString(leaked)
        assertFalse(styled.text.contains("[id="))
        assertFalse(styled.text.contains("**"))
        assertTrue(styled.text.contains("· 复习计算机网络"))
        assertTrue(styled.spanStyles.isNotEmpty())

        val memos = listOf(
            MemoItem(id = "m1", title = "操作系统实验报告", isCompleted = false),
            MemoItem(id = "m2", title = "计算机网络", isCompleted = false),
            MemoItem(id = "m3", title = "已完成旧任务", isCompleted = true)
        )
        val mentioned = findMentionedLocalMemos(leaked, memos, maxMatches = 2)
        assertEquals(listOf("m1", "m2"), mentioned.map { it.id })
    }

    @Test
    fun aiProviderPresets_slimmedToFiveAndLegacyIdsMapToCustom() {
        val presets = AiProviderPreset.entries
        assertEquals(
            listOf(
                AiProviderPreset.DEEPSEEK,
                AiProviderPreset.QWEN,
                AiProviderPreset.GEMINI,
                AiProviderPreset.OPENAI,
                AiProviderPreset.CUSTOM
            ),
            presets
        )
        assertEquals(AiProviderPreset.CUSTOM, AiProviderPreset.fromId("SILICONFLOW"))
        assertEquals(AiProviderPreset.CUSTOM, AiProviderPreset.fromId("KIMI"))
        assertEquals(AiProviderPreset.CUSTOM, AiProviderPreset.fromId("UNKNOWN_OLD"))
        assertEquals(AiProviderPreset.DEEPSEEK, AiProviderPreset.fromId("DEEPSEEK"))
    }

    @Test
    fun customAiClient_parsesFiltersAndSortsModels() {
        val openAiJson = """
            {"data":[
                {"id":"text-embedding-3-large"},
                {"id":"gpt-4o-mini"},
                {"id":"tts-1"},
                {"id":"gpt-4.1"},
                {"id":"whisper-1"}
            ]}
        """.trimIndent()
        val openAiModels = CustomAiClient.parseModelIdsFromJson(openAiJson)
        assertEquals(5, openAiModels.size)

        val chatOnly = openAiModels.filter { CustomAiClient.isLikelyChatModel(it) }
        assertEquals(listOf("gpt-4o-mini", "gpt-4.1"), chatOnly)

        val sortedOpenAi = CustomAiClient.sortModelsForProvider(chatOnly, AiProviderPreset.OPENAI)
        assertEquals("gpt-4o-mini", sortedOpenAi.first())

        val geminiJson = """
            {"models":[
                {"name":"models/gemini-2.5-flash"},
                {"name":"models/embedding-001"},
                {"name":"models/gemini-2.5-pro"}
            ]}
        """.trimIndent()
        val geminiModels = CustomAiClient.parseModelIdsFromJson(geminiJson)
        assertTrue("gemini-2.5-flash" in geminiModels)
        assertFalse(geminiModels.any { it.startsWith("models/") })
        val geminiChat = geminiModels.filter { CustomAiClient.isLikelyChatModel(it) }
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), geminiChat)
    }

    @Test
    fun weeklyBookplate_resolvesSealsAndCompanionQuotes() {
        assertEquals("心流拉满", resolveWeeklySealLabel(completedTodos = 1, completedRounds = 2, totalMinutes = 320))
        assertEquals("心流拉满", resolveWeeklySealLabel(completedTodos = 0, completedRounds = 10, totalMinutes = 250))
        assertEquals("死线突围", resolveWeeklySealLabel(completedTodos = 6, completedRounds = 2, totalMinutes = 50))
        assertEquals("稳扎稳打", resolveWeeklySealLabel(completedTodos = 2, completedRounds = 2, totalMinutes = 65))
        assertEquals("蓄力启程", resolveWeeklySealLabel(completedTodos = 0, completedRounds = 0, totalMinutes = 0))

        val lateNightBriefing = FocusBriefingData(
            periodLabel = "本周",
            dateRangeText = "03/17 - 03/23",
            academicWeekText = "第 4 周",
            totalMinutes = 150,
            completedRounds = 5,
            completedTodosCount = 3,
            topCategories = listOf(CategorySlice(label = "高数", minutes = 90, ratio = 0.6f, color = Color.Blue)),
            effectiveSessionCount = 5,
            latestSessionEndTimeText = "23:15"
        )
        assertTrue(buildBookplateCompanionQuote(lateNightBriefing).contains("23:15"))

        val topCatBriefing = lateNightBriefing.copy(latestSessionEndTimeText = "16:40")
        assertTrue(buildBookplateCompanionQuote(topCatBriefing).contains("高数"))
    }

    @Test
    fun eveningTriage_selectsOverdueAndTodayCandidatesAndRespectsTriggerTime() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 20, 21, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis
        val twoHoursAgo = nowMillis - 2L * 3600_000L
        val oneHourLater = nowMillis + 1L * 3600_000L
        val tomorrowNoon = nowMillis + 15L * 3600_000L

        val memos = listOf(
            MemoItem(id = "today", title = "今日作业", deadlineMillis = oneHourLater, isCompleted = false),
            MemoItem(id = "overdue", title = "逾期实验", deadlineMillis = twoHoursAgo, isCompleted = false),
            MemoItem(id = "tomorrow", title = "明日报告", deadlineMillis = tomorrowNoon, isCompleted = false),
            MemoItem(id = "done", title = "已完成", deadlineMillis = twoHoursAgo, isCompleted = true)
        )

        val candidates = selectEveningTriageCandidates(memos, nowMillis)
        assertEquals(listOf("overdue", "today"), candidates.map { it.id })

        // Evening trigger at 21:00 -> 21:30 should show banner
        assertTrue(
            shouldShowEveningTriageBanner(
                nowMillis = nowMillis,
                eveningHour = 21,
                eveningMinute = 0,
                candidateCount = candidates.size,
                doneDateKey = null
            )
        )
        // Already completed today -> hide banner
        assertFalse(
            shouldShowEveningTriageBanner(
                nowMillis = nowMillis,
                eveningHour = 21,
                eveningMinute = 0,
                candidateCount = candidates.size,
                doneDateKey = formatTriageDateKey(nowMillis)
            )
        )
        // Before trigger time (22:00) -> hide banner
        assertFalse(
            shouldShowEveningTriageBanner(
                nowMillis = nowMillis,
                eveningHour = 22,
                eveningMinute = 0,
                candidateCount = candidates.size,
                doneDateKey = null
            )
        )
    }

    @Test
    fun atelierGroupedItemShape_appliesOuter24dpAndInner6dpCorners() {
        val outer = CornerSize(24.dp)
        val inner = CornerSize(6.dp)

        val single = atelierGroupedItemShape(index = 0, count = 1)
        assertEquals(outer, single.topStart)
        assertEquals(outer, single.topEnd)
        assertEquals(outer, single.bottomStart)
        assertEquals(outer, single.bottomEnd)

        val first = atelierGroupedItemShape(index = 0, count = 3)
        assertEquals(outer, first.topStart)
        assertEquals(outer, first.topEnd)
        assertEquals(inner, first.bottomStart)
        assertEquals(inner, first.bottomEnd)

        val middle = atelierGroupedItemShape(index = 1, count = 3)
        assertEquals(inner, middle.topStart)
        assertEquals(inner, middle.topEnd)
        assertEquals(inner, middle.bottomStart)
        assertEquals(inner, middle.bottomEnd)

        val last = atelierGroupedItemShape(index = 2, count = 3)
        assertEquals(inner, last.topStart)
        assertEquals(inner, last.topEnd)
        assertEquals(outer, last.bottomStart)
        assertEquals(outer, last.bottomEnd)
    }

    @Test
    fun nocturneCarbonSchemes_maintainDistinctHeroAndDockTonalSeparation() {
        // Light mode: primaryContainer & secondaryContainer clearly distinct from surface & surfaceContainerLow
        val lightSurfaceLum = NocturneCarbonLightScheme.surface.luminance()
        val lightHeroLum = NocturneCarbonLightScheme.primaryContainer.luminance()
        val lightDockPillLum = NocturneCarbonLightScheme.secondaryContainer.luminance()
        assertTrue(abs(lightSurfaceLum - lightHeroLum) > 0.15f)
        assertTrue(abs(lightSurfaceLum - lightDockPillLum) > 0.15f)

        // Dark mode: primaryContainer & secondaryContainer lifted distinctly above surface and surfaceContainerLow
        val darkSurfaceLum = NocturneCarbonDarkScheme.surface.luminance()
        val darkHeroLum = NocturneCarbonDarkScheme.primaryContainer.luminance()
        val darkDockPillLum = NocturneCarbonDarkScheme.secondaryContainer.luminance()
        assertTrue(darkHeroLum > darkSurfaceLum + 0.03f)
        assertTrue(darkDockPillLum > darkSurfaceLum + 0.03f)
        // High-contrast ink on containers
        assertTrue(NocturneCarbonDarkScheme.onPrimaryContainer.luminance() > 0.75f)
        assertTrue(NocturneCarbonLightScheme.onPrimaryContainer.luminance() < 0.05f)
    }

    @Test
    fun recurringNotificationComplete_preventsDoubleAdvanceAndRecordsTodayLedger() {
        val occurrenceCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 23, 50, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val occurrenceDeadlineMs = occurrenceCal.timeInMillis

        val tomorrowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 27, 23, 50, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val expectedTomorrowMs = tomorrowCal.timeInMillis

        val markCompleteNowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 23, 51, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val markCompleteNowMs = markCompleteNowCal.timeInMillis

        // Case A: ACTION_MEMO_ALARM at 23:50 already auto-rolled Room to 12.27 23:50
        val alreadyRolledMemo = MemoItem(
            id = "notif_recur_r3",
            title = "Notif_Recur_R3",
            deadlineMillis = expectedTomorrowMs,
            repeatRule = "每天",
            isCompleted = false
        )
        val resAlreadyRolled = MemoAlarmReceiver.resolveRecurringNotificationCompletion(
            targetMemo = alreadyRolledMemo,
            occurrenceDeadlineMillis = occurrenceDeadlineMs,
            nowMillis = markCompleteNowMs
        )
        assertTrue(resAlreadyRolled.wasAlreadyRolled)
        assertTrue(resAlreadyRolled.shouldRecordTodayLedger)
        assertEquals(expectedTomorrowMs, resAlreadyRolled.updatedMemo.deadlineMillis)

        // Case B: User taps "标为完成" before alarm fires (23:45) while Room still holds 12.26 23:50
        val earlyNowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 23, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val unrolledMemo = alreadyRolledMemo.copy(deadlineMillis = occurrenceDeadlineMs)
        val resUnrolled = MemoAlarmReceiver.resolveRecurringNotificationCompletion(
            targetMemo = unrolledMemo,
            occurrenceDeadlineMillis = occurrenceDeadlineMs,
            nowMillis = earlyNowCal.timeInMillis
        )
        assertFalse(resUnrolled.wasAlreadyRolled)
        assertTrue(resUnrolled.shouldRecordTodayLedger)
        assertEquals(expectedTomorrowMs, resUnrolled.updatedMemo.deadlineMillis)
    }

    @Test
    fun aiReplySanitization_translatesEnglishPriorityEnumsToChinese() {
        val raw = "建议优先推进这项 high 优先级任务，以及 priority: urgent 的实验报告（medium）"
        val cleaned = AiAssistantRepository.sanitizeAiReplyText(raw)
        assertFalse(cleaned.contains("high", ignoreCase = true))
        assertFalse(cleaned.contains("urgent", ignoreCase = true))
        assertFalse(cleaned.contains("medium", ignoreCase = true))
        assertTrue(cleaned.contains("高优先级"))
        assertTrue(cleaned.contains("紧急优先级"))
        assertTrue(cleaned.contains("中优先级"))
    }

    @Test
    fun richTextMarkdownParser_handlesChineseBoldItalicUnderlineAndNesting() {
        val text = "**高数重点** 与 *英语作文* 以及 ***必考公式*** 和 **<u>粗下划线</u>**，还有 3 * 5 = 15"
        val parsed = com.example.data.model.RichTextMarkdownParser.parse(text)

        assertTrue(parsed.styleSpans.any {
            it.type == com.example.data.model.RichStyleType.BOLD &&
                text.substring(it.start, it.end) == "高数重点"
        })
        assertTrue(parsed.styleSpans.any {
            it.type == com.example.data.model.RichStyleType.ITALIC &&
                text.substring(it.start, it.end) == "英语作文"
        })
        assertTrue(parsed.styleSpans.any {
            it.type == com.example.data.model.RichStyleType.BOLD &&
                text.substring(it.start, it.end) == "必考公式"
        })
        assertTrue(parsed.styleSpans.any {
            it.type == com.example.data.model.RichStyleType.ITALIC &&
                text.substring(it.start, it.end) == "必考公式"
        })
        assertTrue(parsed.styleSpans.any {
            it.type == com.example.data.model.RichStyleType.UNDERLINE &&
                text.substring(it.start, it.end) == "粗下划线"
        })

        // Verify FontSynthesis.All + ExtraBold + Italic on rendered AnnotatedString
        val rendered = com.example.data.model.RichTextSerializer.toAnnotatedString(
            text = text,
            spans = emptyList(),
            markerColor = androidx.compose.ui.graphics.Color.Gray,
            italicColor = androidx.compose.ui.graphics.Color.Blue
        )
        assertTrue(rendered.spanStyles.any {
            it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.ExtraBold &&
                it.item.fontSynthesis == androidx.compose.ui.text.font.FontSynthesis.All
        })
        assertTrue(rendered.spanStyles.any {
            it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic &&
                it.item.fontSynthesis == androidx.compose.ui.text.font.FontSynthesis.All
        })

        // Verify preview strips paired markers without touching math `3 * 5 = 15`
        val preview = com.example.data.model.RichTextSerializer.toPreviewAnnotatedString(text)
        assertEquals("高数重点 与 英语作文 以及 必考公式 和 粗下划线，还有 3 * 5 = 15", preview.text)
        assertFalse(preview.text.contains("**"))
        assertFalse(preview.text.contains("<u>"))
    }

    @Test
    fun richTextEditorHelper_toggleInlineMarkdown_wrapsUnwrapsAndInsertsCenteredCursor() {
        // 1. Empty cursor -> insert paired markers with cursor dead-center & active state lit
        val empty = androidx.compose.ui.text.input.TextFieldValue("", androidx.compose.ui.text.TextRange(0))
        val afterBold = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            empty,
            com.example.data.model.RichStyleType.BOLD
        )
        assertEquals("****", afterBold.text)
        assertEquals(androidx.compose.ui.text.TextRange(2), afterBold.selection)
        assertTrue(
            com.example.data.model.RichStyleType.BOLD in
                com.example.ui.editor.RichTextEditorHelper.resolveActiveStylesAtSelection(afterBold, emptyList())
        )

        // Stack Italic on empty Bold -> `***|***`
        val afterBoldItalic = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            afterBold,
            com.example.data.model.RichStyleType.ITALIC
        )
        assertEquals("******", afterBoldItalic.text)
        assertEquals(androidx.compose.ui.text.TextRange(3), afterBoldItalic.selection)
        val activeBoth = com.example.ui.editor.RichTextEditorHelper.resolveActiveStylesAtSelection(afterBoldItalic, emptyList())
        assertTrue(com.example.data.model.RichStyleType.BOLD in activeBoth)
        assertTrue(com.example.data.model.RichStyleType.ITALIC in activeBoth)

        // Toggle Italic back off -> `**|**`
        val backToBold = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            afterBoldItalic,
            com.example.data.model.RichStyleType.ITALIC
        )
        assertEquals("****", backToBold.text)
        assertEquals(androidx.compose.ui.text.TextRange(2), backToBold.selection)

        // 2. Selected Chinese text -> wrap & unwrap cleanly preserving inner selection
        val selected = androidx.compose.ui.text.input.TextFieldValue("重点章节", androidx.compose.ui.text.TextRange(0, 4))
        val wrappedBold = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            selected,
            com.example.data.model.RichStyleType.BOLD
        )
        assertEquals("**重点章节**", wrappedBold.text)
        assertEquals(androidx.compose.ui.text.TextRange(2, 6), wrappedBold.selection)

        val wrappedBoth = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            wrappedBold,
            com.example.data.model.RichStyleType.ITALIC
        )
        assertEquals("***重点章节***", wrappedBoth.text)
        assertEquals(androidx.compose.ui.text.TextRange(3, 7), wrappedBoth.selection)

        val unwrappedBold = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            wrappedBoth,
            com.example.data.model.RichStyleType.BOLD
        )
        assertEquals("*重点章节*", unwrappedBold.text)
        assertEquals(androidx.compose.ui.text.TextRange(1, 5), unwrappedBold.selection)

        val wrappedUnderline = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            selected,
            com.example.data.model.RichStyleType.UNDERLINE
        )
        assertEquals("<u>重点章节</u>", wrappedUnderline.text)
        assertEquals(androidx.compose.ui.text.TextRange(3, 7), wrappedUnderline.selection)
        val unwrappedUnderline = com.example.ui.editor.RichTextEditorHelper.toggleInlineMarkdownFormat(
            wrappedUnderline,
            com.example.data.model.RichStyleType.UNDERLINE
        )
        assertEquals("重点章节", unwrappedUnderline.text)
        assertEquals(androidx.compose.ui.text.TextRange(0, 4), unwrappedUnderline.selection)
    }

    @Test
    fun parseMemoBodyPreviewLines_stripsInlineMarkdownMarkersFromChecklistItems() {
        val raw = "☐ **提交实验报告** 与 *附件*\n☑ <u>核对实验数据</u>"
        val parsed = parseMemoBodyPreviewLines(raw, maxLines = 3)
        assertEquals(2, parsed?.size)
        assertEquals("提交实验报告 与 附件", parsed?.get(0)?.text)
        assertEquals("核对实验数据", parsed?.get(1)?.text)
    }
}
