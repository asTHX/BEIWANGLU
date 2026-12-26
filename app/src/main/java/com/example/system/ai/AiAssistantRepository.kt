package com.example.system.ai

import android.content.Context
import com.example.data.local.room.FocusSessionEntity
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.system.AmbientSoundPreset
import com.example.system.CustomAiClient
import com.example.system.CustomAiConfig
import com.example.system.MemoTimeEngine
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Dual-mode AI learning assistant repository:
 * - Completely reuses the user's configured [CustomAiConfig] & [CustomAiClient] HTTP transport.
 * - Builds mode-tailored prompts with a unified, vendor-agnostic JSON protocol.
 * - Parses responses with high tolerance (stripping `<think>` / markdown fences / surrounding prose,
 *   skipping malformed or forbidden actions, and degrading gracefully to plain-text replies).
 */
class AiAssistantRepository(
    private val completionSender: suspend (
        config: CustomAiConfig,
        messages: List<Pair<String, String>>,
        expectJson: Boolean,
        temperature: Double,
        maxTokens: Int?
    ) -> Result<String> = { config, messages, expectJson, temperature, maxTokens ->
        CustomAiClient.chatCompletionMessages(
            config = config,
            messages = messages,
            expectJson = expectJson,
            temperature = temperature,
            maxTokens = maxTokens,
            parseJsonStrictly = false
        )
    }
) {

    suspend fun sendMessage(
        context: Context,
        mode: AiAssistantMode,
        userInput: String,
        history: List<AiChatMessage>,
        allMemos: List<MemoItem>,
        categories: List<CategoryTag>,
        focusSessions: List<FocusSessionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        configOverride: CustomAiConfig? = null
    ): Result<AiAssistantResponse> {
        val config = configOverride ?: CustomAiConfig.load(context)
        if (!config.enabled) {
            return Result.failure(IllegalStateException("AI 助手当前已暂停，请先在「设置 → AI 模型与 API」中启用"))
        }
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException("尚未完成 AI 模型配置，请先填写 Base URL、API Key 与模型名称"))
        }
        val cleanInput = userInput.trim()
        if (cleanInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入想记录的内容或规划问题"))
        }

        val snapshot = AiContextBuilder.build(
            context = context,
            mode = mode,
            allMemos = allMemos,
            categories = categories,
            focusSessions = focusSessions,
            nowMillis = nowMillis
        )
        return sendWithSnapshot(
            config = config,
            mode = mode,
            snapshot = snapshot,
            userInput = cleanInput,
            history = history,
            existingMemos = allMemos
        )
    }

    /**
     * Pure JVM-friendly send entry point used by unit tests and custom snapshot callers.
     */
    suspend fun sendWithSnapshot(
        config: CustomAiConfig,
        mode: AiAssistantMode,
        snapshot: AiContextSnapshot,
        userInput: String,
        history: List<AiChatMessage>,
        existingMemos: List<MemoItem>
    ): Result<AiAssistantResponse> {
        val cleanInput = userInput.trim()
        if (cleanInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入想记录的内容或规划问题"))
        }

        val messages = buildRequestMessages(
            mode = mode,
            snapshot = snapshot,
            history = history,
            userInput = cleanInput
        )
        val temperature = when (mode) {
            AiAssistantMode.QUICK_ACTION -> 0.2
            AiAssistantMode.PLAN_QA -> 0.45
        }
        val maxTokens = when (mode) {
            AiAssistantMode.QUICK_ACTION -> 1200
            AiAssistantMode.PLAN_QA -> 1800
        }

        return completionSender(config, messages, true, temperature, maxTokens)
            .map { rawText ->
                parseAssistantResponse(
                    rawText = rawText,
                    existingMemos = existingMemos
                )
            }
    }

    fun buildRequestMessages(
        mode: AiAssistantMode,
        snapshot: AiContextSnapshot,
        history: List<AiChatMessage>,
        userInput: String
    ): List<Pair<String, String>> {
        val systemPrompt = buildSystemPrompt(mode, snapshot)
        val trimmedHistory = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
            .map { msg ->
                val role = if (msg.role == AiMessageRole.USER) "user" else "assistant"
                role to msg.text.trim().take(MAX_HISTORY_ITEM_CHARS)
            }

        return buildList {
            add("system" to systemPrompt)
            addAll(trimmedHistory)
            add("user" to userInput.trim())
        }
    }

    fun buildSystemPrompt(
        mode: AiAssistantMode,
        snapshot: AiContextSnapshot
    ): String {
        val roleSection = when (mode) {
            AiAssistantMode.QUICK_ACTION -> """
                你是「学途备忘录」的速记模式 AI 助手。
                你的核心目标：以最短路径、最高准确度把用户的口语输入、群通知、待办修改或专注指令整理成结构化提案动作，并用 1~3 句简洁温和的中文回复说明结果。
                - 如果一段通知或输入包含多项待办，可在 actions 中一次返回多个 CREATE_MEMO。
                - 如果用户要批量延期/改期或批量完成，可在 actions 中返回多个 UPDATE_MEMO_TIME / COMPLETE_MEMO。
                - 如果用户只是查询日程安排（例如“今天有什么安排”），直接基于上下文清晰作答，actions 设为 []。
            """.trimIndent()

            AiAssistantMode.PLAN_QA -> """
                你是「学途备忘录」的规划模式 AI 学习助手。
                你的核心目标：结合用户当前的未完成任务负荷（逾期/临期/优先级）和近 7 天专注统计，给出具体、克制、可执行的学习建议、排期方案、任务优先级分析或复习答疑。
                - 如果建议包含可落地的阶段拆解、新增安排、改期调整或立即开始专注，请把对应提案放入 actions 数组中供用户一键勾选确认。
                - 如果是纯分析或学习问答且无需改动待办，actions 设为 []。
            """.trimIndent()
        }

        val protocolSection = """
            【严格输出协议】
            请始终输出单个合法 JSON 对象（不要使用函数调用工具格式，不要输出 Markdown 代码块以外的多余前缀）：
            {
              "reply": "给用户的自然语言中文回复",
              "actions": [
                // 0 到多个提案动作对象，仅限以下 7 种受控 type：
              ]
            }

            【仅允许的 7 种 action type 定义】
            1. CREATE_MEMO（新建待办，可多项）：
               {"type":"CREATE_MEMO","title":"必填","startTime":"yyyy-MM-dd HH:mm 或 null","dueTime":"yyyy-MM-dd HH:mm 或 yyyy-MM-dd 或 null","category":"优先选现有分类或 null","priority":"normal|high|urgent 或 null","note":"简短备注或 null","repeatRule":"一次性日程|每天|工作日|每周|每两周|每月|每年 或 null","reminderMethod":"NOTIFICATION|NOTIFICATION_CONTINUOUS|ALARM 或 null","reminderLeadMinutes":提前分钟整数或 null}
            2. CREATE_STAGE_PLAN（多阶段拆解计划）：
               {"type":"CREATE_STAGE_PLAN","projectTitle":"项目总标题","category":"现有分类或 null","stages":[{"title":"阶段标题","dueTime":"yyyy-MM-dd HH:mm 或 yyyy-MM-dd","priority":"normal|high|urgent"}]}
            3. UPDATE_MEMO_TIME（调整已有待办时间，可批量）：
               {"type":"UPDATE_MEMO_TIME","memoId":"必须来自上下文 [id=...]","memoTitle":"原任务标题","newStartTime":"yyyy-MM-dd HH:mm 或 null","newDueTime":"必填 yyyy-MM-dd HH:mm 或 yyyy-MM-dd"}
            4. UPDATE_MEMO_META（仅改元信息，不改时间与正文）：
               {"type":"UPDATE_MEMO_META","memoId":"必须来自上下文 [id=...]","memoTitle":"原任务标题","category":null,"priority":null,"isPinnedToNotification":null,"repeatRule":null,"reminderMethod":null,"reminderLeadMinutes":null}
            5. APPEND_NOTE（在已有待办末尾换行追加纯文本，不覆盖原内容）：
               {"type":"APPEND_NOTE","memoId":"必须来自上下文 [id=...]","memoTitle":"原任务标题","textToAppend":"要追加的内容"}
            6. COMPLETE_MEMO（标记已有待办完成，可批量）：
               {"type":"COMPLETE_MEMO","memoId":"必须来自上下文 [id=...]","memoTitle":"原任务标题"}
            7. START_FOCUS（绑定任务并开启专注）：
               {"type":"START_FOCUS","memoId":"可选，来自上下文或 null","memoTitle":"可选","durationMinutes":25,"ambientNoise":"rain|pad|wind|study 或 null","openFlipClock":false}

            【核心规则与安全红线】
            1. 相对时间换算：必须严格以上下文中的当前时间、星期和教学周为基准，将“今天/明天/后天/这周五/下周三/下月10号/今晚8点”等全部换算为精确的 "yyyy-MM-dd HH:mm"（全天事项可用 "yyyy-MM-dd"）。
            2. 缺省字段处理：用户未提及的可选字段请省略或设为 null，切勿编造；尤其在 UPDATE_MEMO_META 中只填写确实要变更的字段。
            3. 引用真实 ID：涉及已有任务时，memoId 必须严格匹配上下文中的 [id=...]；若上下文中找不到该任务，请在 reply 中说明，不要捏造 ID。
            4. 绝对禁止的危险操作：严禁提出删除备忘、清空已完成、覆写正文或修改应用全局设置（主题/沉浸式/备份等）的动作。若用户要求此类操作，请在 reply 中温和提示用户前往对应页面手动确认，且 actions 不包含任何危险项。
            5. 回复纯净规范：在 reply 字段给用户阅读的自然语言回复中，严禁出现任何 [id=...]、内部 UUID 标识或英文枚举词（如 high/medium/low/urgent/normal，请使用中文“高优先级/重要/紧急/普通”），也不要输出复杂 Markdown 表格；直接提及任务名称即可。
        """.trimIndent()

        return buildString {
            appendLine(roleSection)
            appendLine()
            appendLine(snapshot.toPromptText())
            appendLine()
            append(protocolSection)
        }
    }

    /**
     * High-tolerance response parser:
     * - Strips `<think>...</think>`, markdown fences, and prose wrappers.
     * - Falls back cleanly to a plain-text reply with empty actions if JSON is absent/unparseable.
     * - Validates and normalizes each action individually, silently dropping unknown, forbidden,
     *   or malformed action items while keeping all valid actions intact.
     */
    fun parseAssistantResponse(
        rawText: String,
        existingMemos: List<MemoItem> = emptyList()
    ): AiAssistantResponse {
        val cleanedRaw = stripThinkBlocks(rawText).trim()
        if (cleanedRaw.isEmpty()) {
            return AiAssistantResponse(
                reply = "模型未返回有效内容，请稍后重试。",
                actions = emptyList(),
                rawText = rawText,
                usedPlainTextFallback = true
            )
        }

        val jsonCandidate = CustomAiClient.extractJsonObjectText(cleanedRaw)
        val rootObj = runCatching {
            if (!jsonCandidate.startsWith("{")) null else JSONObject(jsonCandidate)
        }.getOrNull()

        if (rootObj == null) {
            return AiAssistantResponse(
                reply = sanitizeAiReplyText(stripMarkdownFenceMarkers(cleanedRaw)),
                actions = emptyList(),
                rawText = rawText,
                usedPlainTextFallback = true
            )
        }

        val rawReply = rootObj.optNullableString("reply")
            ?: rootObj.optNullableString("message")
            ?: rootObj.optNullableString("answer")
            ?: rootObj.optNullableString("text")
            ?: ""

        val actionsArray = rootObj.optJSONArray("actions")
        val parsedActions = parseActionsArray(actionsArray, existingMemos)

        val finalReply = sanitizeAiReplyText(
            rawReply.trim().ifEmpty {
                if (parsedActions.isNotEmpty()) {
                    "已为你整理好 ${parsedActions.size} 项待确认操作，请核对后执行。"
                } else {
                    stripMarkdownFenceMarkers(cleanedRaw)
                }
            }
        )

        return AiAssistantResponse(
            reply = finalReply,
            actions = parsedActions,
            rawText = rawText,
            usedPlainTextFallback = false
        )
    }

    private fun parseActionsArray(
        array: JSONArray?,
        existingMemos: List<MemoItem>
    ): List<AiProposedAction> {
        if (array == null || array.length() == 0) return emptyList()
        val result = mutableListOf<AiProposedAction>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = runCatching { parseSingleAction(obj, existingMemos) }.getOrNull()
            if (parsed != null) {
                result.add(parsed)
            }
        }
        return result
    }

    private fun parseSingleAction(
        obj: JSONObject,
        existingMemos: List<MemoItem>
    ): AiProposedAction? {
        val rawType = obj.optNullableString("type")
            ?.trim()
            ?.uppercase(Locale.US)
            ?.replace('-', '_')
            ?.replace(' ', '_')
            ?: return null

        // Explicit security blocklist + strict allowlist (only 7 controlled action types)
        if (rawType in FORBIDDEN_ACTION_TYPES) return null

        return when (rawType) {
            TYPE_CREATE_MEMO -> parseCreateMemo(obj)
            TYPE_CREATE_STAGE_PLAN -> parseCreateStagePlan(obj)
            TYPE_UPDATE_MEMO_TIME -> parseUpdateMemoTime(obj, existingMemos)
            TYPE_UPDATE_MEMO_META -> parseUpdateMemoMeta(obj, existingMemos)
            TYPE_APPEND_NOTE -> parseAppendNote(obj, existingMemos)
            TYPE_COMPLETE_MEMO -> parseCompleteMemo(obj, existingMemos)
            TYPE_START_FOCUS -> parseStartFocus(obj, existingMemos)
            else -> null
        }
    }

    private fun parseCreateMemo(obj: JSONObject): AiProposedAction.CreateMemo? {
        val title = obj.optNullableString("title")?.take(120) ?: return null
        val startTime = obj.optNullableString("startTime")
        val dueTime = obj.optNullableString("dueTime") ?: obj.optNullableString("deadline")
        val category = obj.optNullableString("category")?.take(50)
        val priority = AiAssistantProtocol.normalizePriority(obj.optNullableString("priority"))
        val note = (obj.optNullableString("note") ?: obj.optNullableString("plainContent"))?.take(2000)
        val repeatRule = AiAssistantProtocol.normalizeRepeatRule(obj.optNullableString("repeatRule"))
        val reminderMethod = AiAssistantProtocol.normalizeReminderMethod(
            obj.optNullableString("reminderMethod") ?: obj.optNullableString("reminderMode")
        )
        val reminderLeadMinutes = obj.optNullableNonNegativeInt("reminderLeadMinutes")
            ?: obj.optNullableNonNegativeInt("reminderOffsetMinutes")

        return AiProposedAction.CreateMemo(
            actionId = UUID.randomUUID().toString(),
            title = title,
            startTime = startTime,
            dueTime = dueTime,
            category = category,
            priority = priority,
            note = note,
            repeatRule = repeatRule,
            reminderMethod = reminderMethod,
            reminderLeadMinutes = reminderLeadMinutes?.coerceIn(0, MAX_REMINDER_LEAD_MINUTES)
        )
    }

    private fun parseCreateStagePlan(obj: JSONObject): AiProposedAction.CreateStagePlan? {
        val projectTitle = (obj.optNullableString("projectTitle") ?: obj.optNullableString("title"))
            ?.take(100)
            ?: return null
        val category = obj.optNullableString("category")?.take(50)
        val stagesArray = obj.optJSONArray("stages") ?: return null
        val stages = mutableListOf<AiStageItem>()
        for (i in 0 until stagesArray.length()) {
            val sObj = stagesArray.optJSONObject(i) ?: continue
            val sTitle = sObj.optNullableString("title")?.take(120) ?: continue
            val sDue = sObj.optNullableString("dueTime") ?: sObj.optNullableString("deadline")
            val sPriority = AiAssistantProtocol.normalizePriority(sObj.optNullableString("priority"))
            stages.add(
                AiStageItem(
                    title = sTitle,
                    dueTime = sDue,
                    priority = sPriority,
                    selected = true
                )
            )
        }
        if (stages.isEmpty()) return null
        return AiProposedAction.CreateStagePlan(
            actionId = UUID.randomUUID().toString(),
            projectTitle = projectTitle,
            category = category,
            stages = stages
        )
    }

    private fun parseUpdateMemoTime(
        obj: JSONObject,
        existingMemos: List<MemoItem>
    ): AiProposedAction.UpdateMemoTime? {
        val newDueTime = (obj.optNullableString("newDueTime") ?: obj.optNullableString("dueTime"))
            ?: return null
        val newStartTime = obj.optNullableString("newStartTime") ?: obj.optNullableString("startTime")
        val rawId = obj.optNullableString("memoId").orEmpty()
        val rawTitle = obj.optNullableString("memoTitle") ?: obj.optNullableString("title") ?: ""
        val matched = resolveTargetMemo(rawId, rawTitle, existingMemos)
        val effectiveId = matched?.id ?: rawId
        val effectiveTitle = rawTitle.ifBlank { matched?.title.orEmpty() }
        if (effectiveId.isBlank() && effectiveTitle.isBlank()) return null

        val oldDueDisplay = matched?.let { formatMemoDueDisplay(it) }
            ?: obj.optNullableString("oldDueTimeDisplay")

        return AiProposedAction.UpdateMemoTime(
            actionId = UUID.randomUUID().toString(),
            memoId = effectiveId,
            memoTitle = effectiveTitle.ifBlank { "未命名待办" },
            oldDueTimeDisplay = oldDueDisplay,
            newStartTime = newStartTime,
            newDueTime = newDueTime
        )
    }

    private fun parseUpdateMemoMeta(
        obj: JSONObject,
        existingMemos: List<MemoItem>
    ): AiProposedAction.UpdateMemoMeta? {
        val rawId = obj.optNullableString("memoId").orEmpty()
        val rawTitle = obj.optNullableString("memoTitle") ?: obj.optNullableString("title") ?: ""
        val matched = resolveTargetMemo(rawId, rawTitle, existingMemos)
        val effectiveId = matched?.id ?: rawId
        val effectiveTitle = rawTitle.ifBlank { matched?.title.orEmpty() }
        if (effectiveId.isBlank() && effectiveTitle.isBlank()) return null

        val category = obj.optNullableString("category")?.take(50)
        val priority = AiAssistantProtocol.normalizePriority(obj.optNullableString("priority"))
        val isPinned = obj.optNullableBoolean("isPinnedToNotification")
            ?: obj.optNullableBoolean("pinned")
        val repeatRule = AiAssistantProtocol.normalizeRepeatRule(obj.optNullableString("repeatRule"))
        val reminderMethod = AiAssistantProtocol.normalizeReminderMethod(
            obj.optNullableString("reminderMethod") ?: obj.optNullableString("reminderMode")
        )
        val reminderLeadMinutes = (obj.optNullableNonNegativeInt("reminderLeadMinutes")
            ?: obj.optNullableNonNegativeInt("reminderOffsetMinutes"))
            ?.coerceIn(0, MAX_REMINDER_LEAD_MINUTES)

        // Require at least one valid metadata change
        if (
            category == null &&
            priority == null &&
            isPinned == null &&
            repeatRule == null &&
            reminderMethod == null &&
            reminderLeadMinutes == null
        ) {
            return null
        }

        return AiProposedAction.UpdateMemoMeta(
            actionId = UUID.randomUUID().toString(),
            memoId = effectiveId,
            memoTitle = effectiveTitle.ifBlank { "未命名待办" },
            category = category,
            priority = priority,
            isPinnedToNotification = isPinned,
            repeatRule = repeatRule,
            reminderMethod = reminderMethod,
            reminderLeadMinutes = reminderLeadMinutes
        )
    }

    private fun parseAppendNote(
        obj: JSONObject,
        existingMemos: List<MemoItem>
    ): AiProposedAction.AppendNote? {
        val textToAppend = (obj.optNullableString("textToAppend") ?: obj.optNullableString("note"))
            ?.take(2000)
            ?: return null
        val rawId = obj.optNullableString("memoId").orEmpty()
        val rawTitle = obj.optNullableString("memoTitle") ?: obj.optNullableString("title") ?: ""
        val matched = resolveTargetMemo(rawId, rawTitle, existingMemos)
        val effectiveId = matched?.id ?: rawId
        val effectiveTitle = rawTitle.ifBlank { matched?.title.orEmpty() }
        if (effectiveId.isBlank() && effectiveTitle.isBlank()) return null

        return AiProposedAction.AppendNote(
            actionId = UUID.randomUUID().toString(),
            memoId = effectiveId,
            memoTitle = effectiveTitle.ifBlank { "未命名待办" },
            textToAppend = textToAppend
        )
    }

    private fun parseCompleteMemo(
        obj: JSONObject,
        existingMemos: List<MemoItem>
    ): AiProposedAction.CompleteMemo? {
        val rawId = obj.optNullableString("memoId").orEmpty()
        val rawTitle = obj.optNullableString("memoTitle") ?: obj.optNullableString("title") ?: ""
        val matched = resolveTargetMemo(rawId, rawTitle, existingMemos)
        val effectiveId = matched?.id ?: rawId
        val effectiveTitle = rawTitle.ifBlank { matched?.title.orEmpty() }
        if (effectiveId.isBlank() && effectiveTitle.isBlank()) return null

        return AiProposedAction.CompleteMemo(
            actionId = UUID.randomUUID().toString(),
            memoId = effectiveId,
            memoTitle = effectiveTitle.ifBlank { "未命名待办" }
        )
    }

    private fun parseStartFocus(
        obj: JSONObject,
        existingMemos: List<MemoItem>
    ): AiProposedAction.StartFocus {
        val rawId = obj.optNullableString("memoId")
        val rawTitle = obj.optNullableString("memoTitle") ?: obj.optNullableString("title")
        val matched = if (!rawId.isNullOrBlank() || !rawTitle.isNullOrBlank()) {
            resolveTargetMemo(rawId.orEmpty(), rawTitle.orEmpty(), existingMemos)
        } else {
            null
        }
        val duration = (obj.optNullableNonNegativeInt("durationMinutes") ?: 25).coerceIn(5, 180)
        val ambientNoise = normalizeAmbientNoiseId(obj.optNullableString("ambientNoise"))
        val openFlipClock = obj.optNullableBoolean("openFlipClock") ?: false

        return AiProposedAction.StartFocus(
            actionId = UUID.randomUUID().toString(),
            memoId = matched?.id ?: rawId,
            memoTitle = rawTitle?.ifBlank { null } ?: matched?.title,
            durationMinutes = duration,
            ambientNoise = ambientNoise,
            openFlipClock = openFlipClock
        )
    }

    companion object {
        private const val MAX_HISTORY_MESSAGES = 8
        private const val MAX_HISTORY_ITEM_CHARS = 500
        private const val MAX_REMINDER_LEAD_MINUTES = 7 * 24 * 60

        const val TYPE_CREATE_MEMO = "CREATE_MEMO"
        const val TYPE_CREATE_STAGE_PLAN = "CREATE_STAGE_PLAN"
        const val TYPE_UPDATE_MEMO_TIME = "UPDATE_MEMO_TIME"
        const val TYPE_UPDATE_MEMO_META = "UPDATE_MEMO_META"
        const val TYPE_APPEND_NOTE = "APPEND_NOTE"
        const val TYPE_COMPLETE_MEMO = "COMPLETE_MEMO"
        const val TYPE_START_FOCUS = "START_FOCUS"

        private val FORBIDDEN_ACTION_TYPES = setOf(
            "DELETE_MEMO",
            "REMOVE_MEMO",
            "CLEAR_COMPLETED",
            "CLEAR_ALL",
            "OVERWRITE_NOTE",
            "OVERWRITE_CONTENT",
            "REPLACE_CONTENT",
            "UPDATE_SETTINGS",
            "MODIFY_SETTINGS",
            "CHANGE_THEME",
            "SET_IMMERSIVE",
            "EXPORT_BACKUP",
            "RESET_APP"
        )

        private val LEAKED_MEMO_ID_TAG_REGEX = Regex("""\[id=[^\]]+\]\s*""")
        private val PRIORITY_URGENT_EN_REGEX = Regex("""(?i)\b(?:priority\s*[:：=]\s*)?urgent\s*(?:优先级)?""")
        private val PRIORITY_HIGH_EN_REGEX = Regex("""(?i)\b(?:priority\s*[:：=]\s*)?high\s*优先级|\bpriority\s*[:：=]\s*high\b|(?<=[（(])high(?=[）)])""")
        private val PRIORITY_MEDIUM_EN_REGEX = Regex("""(?i)\b(?:priority\s*[:：=]\s*)?medium\s*优先级|\bpriority\s*[:：=]\s*medium\b|(?<=[（(])medium(?=[）)])""")
        private val PRIORITY_LOW_EN_REGEX = Regex("""(?i)\b(?:priority\s*[:：=]\s*)?low\s*优先级|\bpriority\s*[:：=]\s*low\b|(?<=[（(])low(?=[）)])""")
        private val PRIORITY_NORMAL_EN_REGEX = Regex("""(?i)\b(?:priority\s*[:：=]\s*)?normal\s*优先级|\bpriority\s*[:：=]\s*normal\b|(?<=[（(])normal(?=[）)])""")

        fun sanitizeAiReplyText(text: String): String {
            return text
                .replace(LEAKED_MEMO_ID_TAG_REGEX, "")
                .replace(PRIORITY_URGENT_EN_REGEX, "紧急优先级")
                .replace(PRIORITY_HIGH_EN_REGEX, "高优先级")
                .replace(PRIORITY_MEDIUM_EN_REGEX, "中优先级")
                .replace(PRIORITY_LOW_EN_REGEX, "低优先级")
                .replace(PRIORITY_NORMAL_EN_REGEX, "普通优先级")
                .replace(Regex("""[ \t]{2,}"""), " ")
                .trim()
        }

        fun stripThinkBlocks(text: String): String =
            text.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")

        private fun stripMarkdownFenceMarkers(text: String): String =
            text.replace(Regex("^```(?:json|text|markdown)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*```$"), "")
                .trim()

        fun normalizeAmbientNoiseId(raw: String?): String? {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return null
            val lower = cleaned.lowercase(Locale.US)
            return when {
                lower in setOf("rain", "pink", "warm_deep_rain") ||
                    cleaned.contains("雨") -> AmbientSoundPreset.WARM_DEEP_RAIN.id
                lower in setOf("pad", "fireplace", "ambient_pad", "hearth", "fire") ||
                    cleaned.contains("炉") || cleaned.contains("火") -> AmbientSoundPreset.AMBIENT_PAD.id
                lower in setOf("wind", "breeze", "late_night_breeze") ||
                    cleaned.contains("风") -> AmbientSoundPreset.LATE_NIGHT_BREEZE.id
                lower in setOf("study", "quiet_study", "library") ||
                    cleaned.contains("自习") || cleaned.contains("翻页") -> AmbientSoundPreset.QUIET_STUDY.id
                else -> null
            }
        }

        fun resolveTargetMemo(
            memoId: String,
            memoTitle: String,
            existingMemos: List<MemoItem>
        ): MemoItem? {
            val cleanId = memoId.trim()
            if (cleanId.isNotEmpty()) {
                existingMemos.firstOrNull { it.id == cleanId }?.let { return it }
            }
            val cleanTitle = memoTitle.trim()
            if (cleanTitle.isNotEmpty()) {
                val activeMatches = existingMemos.filter {
                    !it.isCompleted && it.title.trim().equals(cleanTitle, ignoreCase = true)
                }
                if (activeMatches.size == 1) return activeMatches.first()
                val allMatches = existingMemos.filter {
                    it.title.trim().equals(cleanTitle, ignoreCase = true)
                }
                if (allMatches.size == 1) return allMatches.first()
            }
            return null
        }

        fun formatMemoDueDisplay(memo: MemoItem): String {
            val effectiveDeadline = MemoTimeEngine.effectiveDeadlineMillis(memo)
            if (effectiveDeadline <= 0L) return "无截止时间"
            return if (memo.isAllDay) {
                val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                "${dateFmt.format(Date(effectiveDeadline))} 全天"
            } else {
                val dtFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                dtFmt.format(Date(effectiveDeadline))
            }
        }

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val value = opt(key) ?: return null
            if (value == JSONObject.NULL) return null
            val text = value.toString().trim()
            if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
            return text
        }

        private fun JSONObject.optNullableNonNegativeInt(key: String): Int? {
            if (!has(key) || isNull(key)) return null
            val value = opt(key) ?: return null
            if (value == JSONObject.NULL) return null
            val parsed = when (value) {
                is Number -> value.toInt()
                is String -> value.trim().toIntOrNull()
                else -> null
            }
            return parsed?.takeIf { it >= 0 }
        }

        private fun JSONObject.optNullableBoolean(key: String): Boolean? {
            if (!has(key) || isNull(key)) return null
            val value = opt(key) ?: return null
            if (value == JSONObject.NULL) return null
            return when (value) {
                is Boolean -> value
                is String -> when (value.trim().lowercase(Locale.US)) {
                    "true", "1", "yes" -> true
                    "false", "0", "no" -> false
                    else -> null
                }
                else -> null
            }
        }
    }
}

data class ParsedAiDateTime(
    val millis: Long,
    val isAllDay: Boolean
)

/**
 * Tolerant local date/time parser for AI-produced ISO / `yyyy-MM-dd HH:mm` / `yyyy-MM-dd` timestamps.
 */
object AiDateTimeParser {
    fun parse(raw: String?, treatDateOnlyAsStart: Boolean = false): ParsedAiDateTime? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null

        val normalized = cleaned
            .replace('/', '-')
            .replace('T', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

        val dateTimePatterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-M-d HH:mm",
            "yyyy-M-d H:mm"
        )
        for (pattern in dateTimePatterns) {
            val fmt = SimpleDateFormat(pattern, Locale.CHINA).apply { isLenient = false }
            val candidate = when (pattern) {
                "yyyy-MM-dd HH:mm:ss" -> normalized.take(19)
                "yyyy-MM-dd HH:mm" -> normalized.take(16)
                else -> normalized
            }
            val parsed = runCatching { fmt.parse(candidate)?.time }.getOrNull()
            if (parsed != null && parsed > 0L) {
                return ParsedAiDateTime(millis = parsed, isAllDay = false)
            }
        }

        // Date-only formats (e.g. "2026-04-20" or "2026-04-20 全天")
        val dateToken = normalized.substringBefore(' ')
        val datePatterns = listOf("yyyy-MM-dd", "yyyy-M-d")
        for (pattern in datePatterns) {
            val fmt = SimpleDateFormat(pattern, Locale.CHINA).apply { isLenient = false }
            val parsed = runCatching { fmt.parse(dateToken)?.time }.getOrNull()
            if (parsed != null && parsed > 0L) {
                val millis = if (treatDateOnlyAsStart) {
                    MemoTimeEngine.normalizeToStartOfDay(parsed)
                } else {
                    MemoTimeEngine.normalizeToEndOfDay(parsed)
                }
                return ParsedAiDateTime(millis = millis, isAllDay = true)
            }
        }

        return null
    }
}
