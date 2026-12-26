package com.example.system

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AiProviderPreset(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val subtitle: String
) {
    DEEPSEEK(
        id = "DEEPSEEK",
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        subtitle = "高性价比中文推理"
    ),
    QWEN(
        id = "QWEN",
        displayName = "通义千问",
        defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        subtitle = "阿里云百炼兼容端点"
    ),
    GEMINI(
        id = "GEMINI",
        displayName = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        subtitle = "Google OpenAI 兼容端点"
    ),
    OPENAI(
        id = "OPENAI",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        subtitle = "OpenAI 官方标准接口"
    ),
    CUSTOM(
        id = "CUSTOM",
        displayName = "自定义",
        defaultBaseUrl = "",
        defaultModel = "",
        subtitle = "兼容 OpenAI / OneAPI / 中转站端点"
    );

    companion object {
        fun fromId(id: String?): AiProviderPreset {
            if (id.isNullOrBlank()) return DEEPSEEK
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CUSTOM
        }

        fun isPresetDefaultBaseUrl(url: String): Boolean {
            val trimmed = url.trim().trimEnd('/')
            return trimmed.isEmpty() || entries.any {
                it.defaultBaseUrl.isNotEmpty() && it.defaultBaseUrl.trimEnd('/').equals(trimmed, ignoreCase = true)
            }
        }

        fun isPresetDefaultModel(model: String): Boolean {
            val trimmed = model.trim()
            return trimmed.isEmpty() || entries.any {
                it.defaultModel.isNotEmpty() && it.defaultModel.equals(trimmed, ignoreCase = true)
            }
        }
    }
}

data class CustomAiConfig(
    val enabled: Boolean = true,
    val presetId: String = AiProviderPreset.DEEPSEEK.id,
    val baseUrl: String = AiProviderPreset.DEEPSEEK.defaultBaseUrl,
    val apiKey: String = "",
    val modelName: String = AiProviderPreset.DEEPSEEK.defaultModel
) {
    val preset: AiProviderPreset
        get() = AiProviderPreset.fromId(presetId)

    val isConfigured: Boolean
        get() = enabled &&
            baseUrl.trim().isNotEmpty() &&
            apiKey.trim().isNotEmpty() &&
            modelName.trim().isNotEmpty()

    fun formatCompactSummary(): String {
        if (!enabled) return "已暂停"
        if (apiKey.isBlank() || baseUrl.isBlank() || modelName.isBlank()) return "未配置"
        val providerName = if (preset == AiProviderPreset.CUSTOM) {
            modelName.trim().take(14)
        } else {
            preset.displayName
        }
        return "已配置 · $providerName"
    }

    companion object {
        private const val PREFS_NAME = "campus_ddl_custom_ai_prefs"
        private const val KEY_ENABLED = "ai_enabled"
        private const val KEY_PRESET_ID = "ai_preset_id"
        private const val KEY_BASE_URL = "ai_base_url"
        private const val KEY_API_KEY = "ai_api_key"
        private const val KEY_MODEL_NAME = "ai_model_name"

        fun load(context: Context): CustomAiConfig {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val preset = AiProviderPreset.fromId(prefs.getString(KEY_PRESET_ID, AiProviderPreset.DEEPSEEK.id))
            return CustomAiConfig(
                enabled = prefs.getBoolean(KEY_ENABLED, true),
                presetId = preset.id,
                baseUrl = prefs.getString(KEY_BASE_URL, preset.defaultBaseUrl).orEmpty(),
                apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
                modelName = prefs.getString(KEY_MODEL_NAME, preset.defaultModel).orEmpty()
            )
        }

        fun save(context: Context, config: CustomAiConfig) {
            val cleanBaseUrl = config.baseUrl.trim()
            val cleanKey = config.apiKey.trim()
            val cleanModel = config.modelName.trim()
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, config.enabled)
                .putString(KEY_PRESET_ID, config.presetId)
                .putString(KEY_BASE_URL, cleanBaseUrl)
                .putString(KEY_API_KEY, cleanKey)
                .putString(KEY_MODEL_NAME, cleanModel)
                .apply()
        }
    }
}

/**
 * Lightweight zero-dependency OpenAI-compatible (`/chat/completions`) BYOK client using
 * standard [HttpURLConnection] + `org.json` on [Dispatchers.IO].
 */
object CustomAiClient {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 45_000

    fun normalizeChatCompletionsEndpoint(baseUrl: String): Result<String> {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("请先填写接口 Base URL"))
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("出于安全限制，接口地址仅支持 HTTPS 协议（请以 https:// 开头）"))
        }
        val endpoint = if (trimmed.endsWith("/chat/completions", ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
        return Result.success(endpoint)
    }

    fun normalizeModelsEndpoint(baseUrl: String): Result<String> {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("请先填写接口 Base URL"))
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("出于安全限制，接口地址仅支持 HTTPS 协议（请以 https:// 开头）"))
        }
        val base = when {
            trimmed.endsWith("/chat/completions", ignoreCase = true) ->
                trimmed.dropLast("/chat/completions".length).trimEnd('/')
            trimmed.endsWith("/models", ignoreCase = true) ->
                trimmed.dropLast("/models".length).trimEnd('/')
            else -> trimmed
        }
        return Result.success("$base/models")
    }

    fun parseModelIdsFromJson(rawJson: String): List<String> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = JSONObject(trimmed)
        val array = root.optJSONArray("data") ?: root.optJSONArray("models") ?: return emptyList()
        val seen = LinkedHashSet<String>()
        for (i in 0 until array.length()) {
            val item = array.opt(i)
            val rawId = when (item) {
                is JSONObject -> item.optString("id").ifBlank { item.optString("name") }
                is String -> item
                else -> ""
            }.trim()
            if (rawId.isEmpty()) continue
            val normalizedId = rawId.removePrefix("models/").trim()
            if (normalizedId.isNotEmpty()) {
                seen.add(normalizedId)
            }
        }
        return seen.toList()
    }

    private val NON_CHAT_MODEL_TOKENS = listOf(
        "embedding",
        "embed",
        "tts",
        "whisper",
        "dall-e",
        "imagen",
        "moderation",
        "rerank",
        "audio",
        "realtime",
        "transcribe",
        "veo",
        "aqa",
        "babbage",
        "davinci",
        "omni-moderation",
        "text-moderation",
        "speech",
        "sora",
        "wanx",
        "paraformer",
        "cosyvoice",
        "sambert"
    )

    fun isLikelyChatModel(modelId: String): Boolean {
        val lower = modelId.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return false
        return NON_CHAT_MODEL_TOKENS.none { token -> lower.contains(token) }
    }

    fun sortModelsForProvider(models: List<String>, preset: AiProviderPreset): List<String> {
        val priorityList = when (preset) {
            AiProviderPreset.DEEPSEEK -> listOf("deepseek-chat", "deepseek-reasoner")
            AiProviderPreset.QWEN -> listOf("qwen-plus", "qwen-max", "qwen-turbo", "qwen-long", "qwen2.5-72b-instruct")
            AiProviderPreset.GEMINI -> listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash", "gemini-1.5-pro", "gemini-1.5-flash")
            AiProviderPreset.OPENAI -> listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1", "o4-mini", "o3-mini")
            AiProviderPreset.CUSTOM -> emptyList()
        }
        return models.sortedWith(
            compareBy<String> { id ->
                val exactIdx = priorityList.indexOfFirst { it.equals(id, ignoreCase = true) }
                if (exactIdx >= 0) exactIdx else Int.MAX_VALUE
            }.thenBy { id ->
                val prefixIdx = priorityList.indexOfFirst { id.startsWith(it, ignoreCase = true) }
                if (prefixIdx >= 0) prefixIdx else Int.MAX_VALUE
            }.thenBy { it.lowercase(Locale.US) }
        )
    }

    suspend fun fetchAvailableModels(
        baseUrl: String,
        apiKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Key 再拉取模型列表"))
        }
        val endpoint = normalizeModelsEndpoint(baseUrl).getOrElse {
            return@withContext Result.failure(it)
        }
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 20_000
                doInput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $cleanKey")
            }
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            when {
                statusCode in 200..299 -> {
                    val models = runCatching { parseModelIdsFromJson(body) }.getOrDefault(emptyList())
                    if (models.isEmpty()) {
                        Result.failure(IllegalStateException("该服务商未返回可用模型列表，可手动输入模型名称"))
                    } else {
                        Result.success(models)
                    }
                }
                statusCode == 401 || statusCode == 403 -> {
                    Result.failure(IllegalStateException("API Key 无效或无权限（$statusCode），请核对后重试"))
                }
                statusCode == 404 || statusCode == 405 -> {
                    Result.failure(IllegalStateException("该服务商暂不支持自动拉取模型列表，可手动输入模型名称"))
                }
                else -> {
                    Result.failure(IllegalStateException(mapHttpError(statusCode, body)))
                }
            }
        } catch (_: SocketTimeoutException) {
            Result.failure(IllegalStateException("拉取模型超时，请检查网络或手动输入模型名称"))
        } catch (_: UnknownHostException) {
            Result.failure(IllegalStateException("无法连接服务器，请检查网络连接或核对 Base URL"))
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(80) ?: "网络连接异常"
            Result.failure(IllegalStateException("拉取失败：$reason"))
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Strips `<think>...</think>` blocks, Markdown code fences, and surrounding prose,
     * returning the outermost balanced `{ ... }` JSON object string.
     */
    fun extractJsonObjectText(rawContent: String): String {
        val withoutThink = rawContent
            .replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
            .trim()

        val fencedMatch = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            .find(withoutThink)
        val candidate = fencedMatch?.groupValues?.getOrNull(1)?.trim() ?: withoutThink

        val firstBrace = candidate.indexOf('{')
        if (firstBrace < 0) return candidate

        var depth = 0
        var inString = false
        var escaped = false
        for (i in firstBrace until candidate.length) {
            val ch = candidate[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return candidate.substring(firstBrace, i + 1).trim()
                    }
                }
            }
        }
        val lastBrace = candidate.lastIndexOf('}')
        return if (lastBrace > firstBrace) {
            candidate.substring(firstBrace, lastBrace + 1).trim()
        } else {
            candidate
        }
    }

    fun extractAssistantContentFromResponse(responseBody: String): String {
        val root = JSONObject(responseBody)
        val choices = root.optJSONArray("choices")
            ?: throw IllegalStateException("接口响应缺少 choices 字段")
        if (choices.length() == 0) {
            throw IllegalStateException("模型未返回任何候选内容")
        }
        val firstChoice = choices.getJSONObject(0)
        val message = firstChoice.optJSONObject("message")
        val contentAny = message?.opt("content") ?: firstChoice.opt("text")
        return when (contentAny) {
            is String -> contentAny.trim()
            is JSONArray -> buildString {
                for (i in 0 until contentAny.length()) {
                    val part = contentAny.optJSONObject(i)
                    val text = part?.optString("text").orEmpty()
                    if (text.isNotEmpty()) append(text)
                }
            }.trim()
            else -> ""
        }
    }

    fun mapHttpError(statusCode: Int, errorBody: String): String {
        val apiDetail = runCatching {
            val obj = JSONObject(errorBody)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()?.take(80)

        val detailSuffix = if (!apiDetail.isNullOrBlank()) "：$apiDetail" else ""
        return when (statusCode) {
            400 -> "请求参数不被当前模型支持（HTTP 400）$detailSuffix"
            401 -> "API Key 无效或已过期（HTTP 401），请核对密钥是否正确"
            403 -> "无权限调用该模型或接口（HTTP 403）$detailSuffix"
            404 -> "接口路径或模型名称不存在（HTTP 404），请检查 Base URL 与模型名"
            429 -> "请求过于频繁或账号额度不足（HTTP 429），请稍后重试"
            in 500..599 -> "模型服务商临时异常（HTTP $statusCode），请稍后重试"
            else -> "接口请求失败（HTTP $statusCode）$detailSuffix"
        }
    }

    suspend fun chatCompletion(
        config: CustomAiConfig,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean = true,
        temperature: Double = 0.3,
        maxTokens: Int? = null
    ): Result<String> = chatCompletionMessages(
        config = config,
        messages = listOf(
            "system" to systemPrompt,
            "user" to userPrompt
        ),
        expectJson = expectJson,
        temperature = temperature,
        maxTokens = maxTokens,
        parseJsonStrictly = expectJson
    )

    /**
     * Multi-turn OpenAI-compatible `/chat/completions` call reusing the exact same HTTPS check,
     * timeouts, Bearer auth, `response_format` 400/422 auto-fallback, and error mapping as [chatCompletion].
     *
     * Set [expectJson] = `true` and [parseJsonStrictly] = `false` when the caller wants the server
     * to prefer JSON output while handling tolerant parsing / plain-text fallback on the client side.
     */
    suspend fun chatCompletionMessages(
        config: CustomAiConfig,
        messages: List<Pair<String, String>>,
        expectJson: Boolean = true,
        temperature: Double = 0.3,
        maxTokens: Int? = null,
        parseJsonStrictly: Boolean = expectJson
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = config.apiKey.trim()
        val cleanModel = config.modelName.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("尚未填写 API Key，请先完成模型接口配置"))
        }
        if (cleanModel.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请填写模型名称（如 deepseek-chat）"))
        }
        if (messages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("对话消息不能为空"))
        }
        val endpoint = normalizeChatCompletionsEndpoint(config.baseUrl)
            .getOrElse { return@withContext Result.failure(it) }

        val firstAttempt = executeHttpRequest(
            endpoint = endpoint,
            apiKey = cleanKey,
            modelName = cleanModel,
            messages = messages,
            temperature = temperature,
            useJsonResponseFormat = expectJson,
            maxTokens = maxTokens
        )

        val rawResponseResult = if (firstAttempt.isFailure && expectJson) {
            val errMsg = firstAttempt.exceptionOrNull()?.message.orEmpty()
            val unsupportedJsonFormat = errMsg.contains("HTTP 400") ||
                errMsg.contains("HTTP 422") ||
                errMsg.contains("response_format", ignoreCase = true) ||
                errMsg.contains("json_object", ignoreCase = true)
            if (unsupportedJsonFormat) {
                executeHttpRequest(
                    endpoint = endpoint,
                    apiKey = cleanKey,
                    modelName = cleanModel,
                    messages = messages,
                    temperature = temperature,
                    useJsonResponseFormat = false,
                    maxTokens = maxTokens
                )
            } else {
                firstAttempt
            }
        } else {
            firstAttempt
        }

        val responseBody = rawResponseResult.getOrElse { return@withContext Result.failure(it) }

        runCatching {
            val assistantText = extractAssistantContentFromResponse(responseBody)
            if (assistantText.isBlank()) {
                throw IllegalStateException("模型返回内容为空，请重试或更换模型")
            }
            if (parseJsonStrictly) {
                val extracted = extractJsonObjectText(assistantText)
                // Validate legal JSON object before returning
                JSONObject(extracted)
                extracted
            } else {
                assistantText
            }
        }.recoverCatching { parseErr ->
            throw IllegalStateException("模型输出格式解析失败，请重试（${parseErr.message?.take(48) ?: "非合法 JSON"}）")
        }
    }

    suspend fun testConnection(config: CustomAiConfig): Result<String> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val result = chatCompletion(
            config = config,
            systemPrompt = "You are a connectivity test assistant. Reply briefly with OK.",
            userPrompt = "Ping",
            expectJson = false,
            temperature = 0.0,
            maxTokens = 16
        )
        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        result.map { reply ->
            val preview = reply.replace("\n", " ").trim().take(24).ifEmpty { "OK" }
            "连接成功（${elapsedMs}ms）· 回复：$preview"
        }
    }

    /**
     * Uses the user's configured BYOK LLM to extract structured schedule fields from complex
     * WeChat/QQ group notices, safely falling back to local regex fields when timestamps are omitted.
     */
    suspend fun parseCampusNoticeWithAi(
        config: CustomAiConfig,
        rawNoticeText: String,
        nowMillis: Long,
        academicWeekBadge: String,
        availableCategories: List<String>,
        fallbackLocalParsed: ParsedCampusNotice
    ): Result<ParsedCampusNotice> = withContext(Dispatchers.IO) {
        val nowFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        val weekdayFormat = SimpleDateFormat("EEEE", Locale.CHINA)
        val nowStr = nowFormat.format(Date(nowMillis))
        val weekdayStr = weekdayFormat.format(Date(nowMillis))
        val categoriesStr = availableCategories.ifEmpty {
            listOf("课程作业", "考试复习", "科研实验", "社团活动", "个人", "工作")
        }.joinToString("、")

        val systemPrompt = """
            你是大学生日程提取助手。请从微信/QQ群通知文本中精准提取结构化日程，严格输出单个 JSON 对象，不要附加额外解释：
            {
              "title": "精炼明确的事项标题（不超过26字，去掉群通知/各位同学等客套前缀）",
              "startTime": "yyyy-MM-dd HH:mm（若只有截止时间点则与 endTime 相同；若完全无时间则为空字符串）",
              "endTime": "yyyy-MM-dd HH:mm（精确截止或结束时间；若完全无时间则为空字符串）",
              "location": "教室/会议室/提交平台或链接简称（无则空字符串）",
              "category": "必须从可选分类中选一个最匹配的",
              "plainContent": "提炼 2~4 条关键要求与注意事项，适合直接存入备忘正文（可用 ☐ 列出待办动作）"
            }
        """.trimIndent()

        val userPrompt = """
            当前基准时间：$nowStr（$weekdayStr，$academicWeekBadge）
            可选分类：$categoriesStr
            群通知原文：
            $rawNoticeText
        """.trimIndent()

        chatCompletion(
            config = config,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            expectJson = true,
            temperature = 0.2
        ).map { jsonStr ->
            val obj = JSONObject(jsonStr)
            val parsedTitle = obj.optString("title").trim().take(48)
                .ifEmpty { fallbackLocalParsed.title }
            val parsedLocation = obj.optString("location").trim().take(48)
                .ifEmpty { fallbackLocalParsed.location }
            val rawCategory = obj.optString("category").trim()
            val parsedCategory = if (rawCategory.isNotEmpty() && availableCategories.contains(rawCategory)) {
                rawCategory
            } else {
                fallbackLocalParsed.category
            }
            val parsedContent = obj.optString("plainContent").trim()
                .ifEmpty { fallbackLocalParsed.plainContent }

            val dateTimeParser = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).apply {
                isLenient = false
            }
            val aiEndMillis = parseFlexibleDateTime(obj.optString("endTime").trim(), dateTimeParser)
            val aiStartMillis = parseFlexibleDateTime(obj.optString("startTime").trim(), dateTimeParser)

            val finalEnd = when {
                aiEndMillis > 0L -> aiEndMillis
                aiStartMillis > 0L -> aiStartMillis
                else -> fallbackLocalParsed.deadlineMillis
            }
            val finalStart = when {
                aiStartMillis in 1L..finalEnd -> aiStartMillis
                finalEnd > 0L && aiEndMillis > 0L -> finalEnd
                else -> fallbackLocalParsed.startTimeMillis.coerceAtMost(finalEnd)
            }

            ParsedCampusNotice(
                title = parsedTitle,
                plainContent = parsedContent,
                category = parsedCategory,
                location = parsedLocation,
                startTimeMillis = finalStart,
                deadlineMillis = finalEnd,
                summaryHint = "AI 深度提取完成（${config.preset.displayName}）"
            )
        }
    }

    private fun parseFlexibleDateTime(raw: String, primaryFormat: SimpleDateFormat): Long {
        if (raw.isBlank()) return 0L
        val normalized = raw.replace('T', ' ').take(16)
        runCatching { primaryFormat.parse(normalized)?.time }.getOrNull()?.let { return it }
        if (normalized.length >= 10) {
            val dateOnly = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply { isLenient = false }
            runCatching { dateOnly.parse(normalized.take(10))?.time }.getOrNull()?.let {
                // Default to 23:59 when only date is provided
                return it + (23 * 60 + 59) * 60_000L
            }
        }
        return 0L
    }

    private fun executeHttpRequest(
        endpoint: String,
        apiKey: String,
        modelName: String,
        messages: List<Pair<String, String>>,
        temperature: Double,
        useJsonResponseFormat: Boolean,
        maxTokens: Int?
    ): Result<String> {
        var connection: HttpURLConnection? = null
        return try {
            val payload = JSONObject().apply {
                put("model", modelName)
                put("temperature", temperature)
                if (maxTokens != null && maxTokens > 0) {
                    put("max_tokens", maxTokens)
                }
                if (useJsonResponseFormat) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
                put(
                    "messages",
                    JSONArray().apply {
                        messages.forEach { (role, content) ->
                            put(JSONObject().put("role", role).put("content", content))
                        }
                    }
                )
            }

            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doInput = true
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.let { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            if (statusCode in 200..299) {
                Result.success(body)
            } else {
                Result.failure(IllegalStateException(mapHttpError(statusCode, body)))
            }
        } catch (_: SocketTimeoutException) {
            Result.failure(IllegalStateException("请求超时（超过 ${READ_TIMEOUT_MS / 1000} 秒），请检查网络或更换模型接口"))
        } catch (_: UnknownHostException) {
            Result.failure(IllegalStateException("无法连接服务器，请检查网络连接或核对 Base URL 域名"))
        } catch (e: Exception) {
            val reason = e.localizedMessage?.take(80) ?: "网络连接异常"
            Result.failure(IllegalStateException("请求失败：$reason"))
        } finally {
            connection?.disconnect()
        }
    }
}
