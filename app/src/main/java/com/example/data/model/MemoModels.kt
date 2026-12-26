package com.example.data.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

enum class RichStyleType {
    BOLD,
    ITALIC,
    UNDERLINE,
    HIGHLIGHT
}

@Immutable
data class RichStyleSpan(
    val start: Int = 0,
    val end: Int = 0,
    val type: RichStyleType = RichStyleType.BOLD
)

@Immutable
@IgnoreExtraProperties
data class MemoItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val plainContent: String = "",
    val styleSpansJson: String = "[]",
    val imageUrisJson: String = "[]",
    val category: String = "个人",
    val isAllDay: Boolean = false,
    val startTimeMillis: Long = 0L,
    val deadlineMillis: Long = 0L,
    val reminderMillis: Long = 0L,
    val reminderOffsetMinutes: Int = 5,
    val reminderMode: String = "NOTIFICATION",
    val repeatRule: String = "一次性日程",
    val location: String = "",
    val isCompleted: Boolean = false,
    val isPinnedToNotification: Boolean = false,
    val showInCountdown: Boolean = true,
    val priority: Long = 1L,
    val focusedMinutes: Int = 0,
    val estimatedPomodoros: Int = 0,
    val projectId: String = "",
    val projectTitle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
@IgnoreExtraProperties
data class CategoryTag(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorHex: String = "#F2F8FC",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object PresetCategories {
    // All category tag colors in light mode strictly maintain 92%~95% relative luminance (zero neon)
    val DEFAULT_LIST = listOf(
        CategoryTag(id = "preset_personal", name = "个人", colorHex = "#F2F8FC"),   // Luminance: 93.0%
        CategoryTag(id = "preset_work", name = "工作", colorHex = "#FCF5F6"),       // Luminance: 92.6%
        CategoryTag(id = "preset_course", name = "课程作业", colorHex = "#F3F9F5"), // Luminance: 93.4%
        CategoryTag(id = "preset_exam", name = "考试复习", colorHex = "#FCF6F2"),   // Luminance: 93.0%
        CategoryTag(id = "preset_birthday", name = "生日", colorHex = "#FCF8EE"),   // Luminance: 94.0%
        CategoryTag(id = "preset_countdown", name = "倒数日", colorHex = "#F1F9F7"),// Luminance: 93.1%
        CategoryTag(id = "preset_lab", name = "科研实验", colorHex = "#F5F6FB")     // Luminance: 92.3%
    )
}

/**
 * Parses unchecked checklist items from memo plainContent so completion flows can
 * gently remind the user before marking a task done.
 */
object ChecklistSafeguardParser {
    private val uncheckedLineRegex = Regex("""^\s*(?:[-*+]\s*\[\s?\]|☐)\s*(.*)$""")

    fun extractUncheckedItems(plainContent: String): List<String> {
        if (plainContent.isBlank()) return emptyList()
        return plainContent.lineSequence()
            .mapNotNull { line ->
                val match = uncheckedLineRegex.find(line) ?: return@mapNotNull null
                val label = match.groupValues[1].trim()
                label.ifEmpty { "未命名清单项" }
            }
            .toList()
    }
}

object RichTextSerializer {
    fun serializeSpans(spans: List<RichStyleSpan>): String {
        val array = JSONArray()
        spans.forEach { span ->
            if (span.end > span.start && span.start >= 0) {
                val obj = JSONObject().apply {
                    put("s", span.start)
                    put("e", span.end)
                    put("t", span.type.name)
                }
                array.put(obj)
            }
        }
        return array.toString()
    }

    fun deserializeSpans(json: String): List<RichStyleSpan> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            val result = mutableListOf<RichStyleSpan>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val start = obj.optInt("s", 0)
                val end = obj.optInt("e", 0)
                val typeStr = obj.optString("t", RichStyleType.BOLD.name)
                val type = try {
                    RichStyleType.valueOf(typeStr)
                } catch (_: Exception) {
                    RichStyleType.BOLD
                }
                if (end > start && start >= 0) {
                    result.add(RichStyleSpan(start, end, type))
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun serializeImages(uris: List<String>): String {
        val array = JSONArray()
        uris.forEach { uri ->
            if (uri.isNotBlank()) array.put(uri)
        }
        return array.toString()
    }

    fun deserializeImages(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val item = array.optString(i, "")
                if (item.isNotBlank()) result.add(item)
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toAnnotatedString(
        text: String,
        spans: List<RichStyleSpan>,
        isStrikethroughOverall: Boolean = false
    ): AnnotatedString {
        return buildAnnotatedString {
            append(text)
            if (isStrikethroughOverall && text.isNotEmpty()) {
                addStyle(
                    SpanStyle(textDecoration = TextDecoration.LineThrough),
                    0,
                    text.length
                )
            }
            val len = text.length
            spans.forEach { span ->
                val safeStart = span.start.coerceIn(0, len)
                val safeEnd = span.end.coerceIn(0, len)
                if (safeEnd > safeStart) {
                    val style = when (span.type) {
                        RichStyleType.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                        RichStyleType.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                        RichStyleType.UNDERLINE -> SpanStyle(
                            textDecoration = if (isStrikethroughOverall) {
                                TextDecoration.combine(
                                    listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                                )
                            } else {
                                TextDecoration.Underline
                            }
                        )
                        RichStyleType.HIGHLIGHT -> SpanStyle(
                            background = Color(0xFFFFF176).copy(alpha = 0.55f)
                        )
                    }
                    addStyle(style, safeStart, safeEnd)
                }
            }
        }
    }
}
