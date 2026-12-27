package com.example.data.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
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
        isStrikethroughOverall: Boolean = false,
        markerColor: Color? = null,
        italicColor: Color? = null
    ): AnnotatedString {
        val parsed = RichTextMarkdownParser.parse(text)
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
            fun applyStyleSpan(span: RichStyleSpan) {
                val safeStart = span.start.coerceIn(0, len)
                val safeEnd = span.end.coerceIn(0, len)
                if (safeEnd > safeStart) {
                    val style = when (span.type) {
                        RichStyleType.BOLD -> SpanStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            fontSynthesis = FontSynthesis.All
                        )
                        RichStyleType.ITALIC -> SpanStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontStyle = FontStyle.Italic,
                            fontSynthesis = FontSynthesis.All,
                            color = italicColor ?: Color.Unspecified
                        )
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
            // Merge persisted RichStyleSpan + inline Markdown spans (supports arbitrary stacking)
            spans.forEach(::applyStyleSpan)
            parsed.styleSpans.forEach(::applyStyleSpan)

            if (markerColor != null) {
                val markerStyle = SpanStyle(
                    color = markerColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    fontStyle = FontStyle.Normal,
                    textDecoration = TextDecoration.None
                )
                parsed.markerRanges.forEach { range ->
                    val s = range.start.coerceIn(0, len)
                    val e = range.end.coerceIn(0, len)
                    if (e > s) {
                        addStyle(markerStyle, s, e)
                    }
                }
            }
        }
    }

    /**
     * Renders a clean card/triage summary where paired Markdown delimiters
     * (`***`, `**`, `*`, `<u>`, `</u>`) are stripped from the displayed text while
     * preserving visual Bold / Italic / Underline / Highlight styling.
     */
    fun toPreviewAnnotatedString(
        text: String,
        spans: List<RichStyleSpan> = emptyList(),
        isStrikethroughOverall: Boolean = false,
        italicColor: Color? = null
    ): AnnotatedString {
        if (text.isEmpty()) return AnnotatedString("")
        val parsed = RichTextMarkdownParser.parse(text)
        if (parsed.markerRanges.isEmpty()) {
            return toAnnotatedString(
                text = text,
                spans = spans,
                isStrikethroughOverall = isStrikethroughOverall,
                markerColor = null,
                italicColor = italicColor
            )
        }
        val len = text.length
        val isMarker = BooleanArray(len)
        parsed.markerRanges.forEach { range ->
            val s = range.start.coerceIn(0, len)
            val e = range.end.coerceIn(0, len)
            for (idx in s until e) {
                isMarker[idx] = true
            }
        }
        val origToStripped = IntArray(len + 1)
        val out = StringBuilder(len)
        for (i in 0 until len) {
            origToStripped[i] = out.length
            if (!isMarker[i]) {
                out.append(text[i])
            }
        }
        origToStripped[len] = out.length
        val cleanText = out.toString()

        val remappedSpans = buildList {
            spans.forEach { span ->
                val s = origToStripped[span.start.coerceIn(0, len)]
                val e = origToStripped[span.end.coerceIn(0, len)]
                if (e > s) add(RichStyleSpan(s, e, span.type))
            }
            parsed.styleSpans.forEach { span ->
                val s = origToStripped[span.start.coerceIn(0, len)]
                val e = origToStripped[span.end.coerceIn(0, len)]
                if (e > s) add(RichStyleSpan(s, e, span.type))
            }
        }
        return buildAnnotatedString {
            append(cleanText)
            if (isStrikethroughOverall && cleanText.isNotEmpty()) {
                addStyle(
                    SpanStyle(textDecoration = TextDecoration.LineThrough),
                    0,
                    cleanText.length
                )
            }
            val cleanLen = cleanText.length
            remappedSpans.forEach { span ->
                val safeStart = span.start.coerceIn(0, cleanLen)
                val safeEnd = span.end.coerceIn(0, cleanLen)
                if (safeEnd > safeStart) {
                    val style = when (span.type) {
                        RichStyleType.BOLD -> SpanStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            fontSynthesis = FontSynthesis.All
                        )
                        RichStyleType.ITALIC -> SpanStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontStyle = FontStyle.Italic,
                            fontSynthesis = FontSynthesis.All,
                            color = italicColor ?: Color.Unspecified
                        )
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

data class MarkdownMarkerRange(
    val start: Int,
    val end: Int
)

data class ParsedRichMarkdown(
    val styleSpans: List<RichStyleSpan>,
    val markerRanges: List<MarkdownMarkerRange>
)

/**
 * Chinese-safe inline Markdown parser (zero `\b` word-boundary assumptions).
 * Supports `***bold+italic***`, `**bold**`, `*italic*`, `<u>underline</u>` and
 * arbitrary nesting/stacking without `*` swallowing `**`.
 */
object RichTextMarkdownParser {

    fun parse(text: String): ParsedRichMarkdown {
        if (text.isEmpty()) return ParsedRichMarkdown(emptyList(), emptyList())
        val styleSpans = mutableListOf<RichStyleSpan>()
        val markerRanges = mutableListOf<MarkdownMarkerRange>()

        var lineStart = 0
        val totalLen = text.length
        while (lineStart <= totalLen) {
            val nl = text.indexOf('\n', lineStart)
            val lineEnd = if (nl == -1) totalLen else nl
            if (lineEnd > lineStart) {
                parseUnderlineTagsInRange(text, lineStart, lineEnd, styleSpans, markerRanges)
                val contentStart = skipLeadingBulletPrefix(text, lineStart, lineEnd)
                parseEmphasisInRange(
                    text = text,
                    rangeStart = contentStart,
                    rangeEnd = lineEnd,
                    allowTriple = true,
                    allowBold = true,
                    allowItalic = true,
                    styleSpans = styleSpans,
                    markerRanges = markerRanges
                )
            }
            if (nl == -1) break
            lineStart = nl + 1
        }
        return ParsedRichMarkdown(styleSpans = styleSpans, markerRanges = markerRanges)
    }

    fun stripPairedMarkers(text: String): String {
        if (text.isEmpty()) return text
        val parsed = parse(text)
        if (parsed.markerRanges.isEmpty()) return text
        val len = text.length
        val isMarker = BooleanArray(len)
        parsed.markerRanges.forEach { range ->
            val s = range.start.coerceIn(0, len)
            val e = range.end.coerceIn(0, len)
            for (i in s until e) isMarker[i] = true
        }
        val sb = StringBuilder(len)
        for (i in 0 until len) {
            if (!isMarker[i]) sb.append(text[i])
        }
        return sb.toString()
    }

    private fun skipLeadingBulletPrefix(text: String, lineStart: Int, lineEnd: Int): Int {
        var i = lineStart
        while (i < lineEnd && (text[i] == ' ' || text[i] == '\t')) i++
        if (i + 1 < lineEnd && text[i] == '*' && text[i + 1] == ' ') {
            return i + 2
        }
        return lineStart
    }

    private fun parseUnderlineTagsInRange(
        text: String,
        rangeStart: Int,
        rangeEnd: Int,
        styleSpans: MutableList<RichStyleSpan>,
        markerRanges: MutableList<MarkdownMarkerRange>
    ) {
        var cursor = rangeStart
        while (cursor < rangeEnd) {
            val openIdx = indexOfIgnoreCase(text, "<u>", cursor, rangeEnd)
            if (openIdx == -1) break
            val contentStart = openIdx + 3
            val closeIdx = indexOfIgnoreCase(text, "</u>", contentStart, rangeEnd)
            if (closeIdx == -1) break
            markerRanges.add(MarkdownMarkerRange(openIdx, contentStart))
            markerRanges.add(MarkdownMarkerRange(closeIdx, closeIdx + 4))
            if (closeIdx > contentStart) {
                styleSpans.add(RichStyleSpan(contentStart, closeIdx, RichStyleType.UNDERLINE))
            }
            cursor = closeIdx + 4
        }
    }

    private fun parseEmphasisInRange(
        text: String,
        rangeStart: Int,
        rangeEnd: Int,
        allowTriple: Boolean,
        allowBold: Boolean,
        allowItalic: Boolean,
        styleSpans: MutableList<RichStyleSpan>,
        markerRanges: MutableList<MarkdownMarkerRange>
    ) {
        var i = rangeStart
        while (i < rangeEnd) {
            if (text[i] != '*') {
                i++
                continue
            }
            var runEnd = i
            while (runEnd < rangeEnd && text[runEnd] == '*') runEnd++
            val runLen = runEnd - i

            // Empty paired typing placeholders (****** / **** / **)
            if (runLen == 6 && allowTriple) {
                markerRanges.add(MarkdownMarkerRange(i, i + 6))
                i += 6
                continue
            }
            if (runLen == 4 && allowBold) {
                markerRanges.add(MarkdownMarkerRange(i, i + 4))
                i += 4
                continue
            }

            // Priority 1: ***bold+italic***
            if (runLen == 3 && allowTriple) {
                val closeIdx = findClosingStarRun(text, i + 3, rangeEnd, targetStars = 3, allowExtraStars = false)
                if (closeIdx != -1 && closeIdx > i + 3) {
                    markerRanges.add(MarkdownMarkerRange(i, i + 3))
                    markerRanges.add(MarkdownMarkerRange(closeIdx, closeIdx + 3))
                    styleSpans.add(RichStyleSpan(i + 3, closeIdx, RichStyleType.BOLD))
                    styleSpans.add(RichStyleSpan(i + 3, closeIdx, RichStyleType.ITALIC))
                    i = closeIdx + 3
                    continue
                }
            }

            // Priority 2: **bold** (also handles **bold *italic*** where closing has 3 stars)
            if (runLen >= 2 && allowBold) {
                val closeIdx = findClosingStarRun(text, i + 2, rangeEnd, targetStars = 2, allowExtraStars = true)
                if (closeIdx != -1 && closeIdx > i + 2) {
                    // Check if closeIdx is part of a 3-star closing like **bold *italic***
                    val closeRunEnd = runEndOfStars(text, closeIdx, rangeEnd)
                    val closeRunLen = closeRunEnd - closeIdx
                    val actualBoldCloseStart = if (closeRunLen == 3) closeIdx + 1 else closeIdx
                    markerRanges.add(MarkdownMarkerRange(i, i + 2))
                    markerRanges.add(MarkdownMarkerRange(actualBoldCloseStart, actualBoldCloseStart + 2))
                    styleSpans.add(RichStyleSpan(i + 2, actualBoldCloseStart, RichStyleType.BOLD))
                    if (allowItalic) {
                        parseEmphasisInRange(
                            text = text,
                            rangeStart = i + 2,
                            rangeEnd = actualBoldCloseStart,
                            allowTriple = false,
                            allowBold = false,
                            allowItalic = true,
                            styleSpans = styleSpans,
                            markerRanges = markerRanges
                        )
                    }
                    i = actualBoldCloseStart + 2
                    continue
                }
            }

            // Priority 3: *italic* (strictly never swallows ** unless nested cleanly)
            if (runLen == 1 && allowItalic) {
                val nextChar = if (i + 1 < rangeEnd) text[i + 1] else '\u0000'
                if (i + 1 < rangeEnd && !nextChar.isWhitespace()) {
                    val closeIdx = findClosingSingleItalicStar(text, i + 1, rangeEnd)
                    if (closeIdx != -1 && closeIdx > i + 1) {
                        markerRanges.add(MarkdownMarkerRange(i, i + 1))
                        markerRanges.add(MarkdownMarkerRange(closeIdx, closeIdx + 1))
                        styleSpans.add(RichStyleSpan(i + 1, closeIdx, RichStyleType.ITALIC))
                        if (allowBold) {
                            parseEmphasisInRange(
                                text = text,
                                rangeStart = i + 1,
                                rangeEnd = closeIdx,
                                allowTriple = false,
                                allowBold = true,
                                allowItalic = false,
                                styleSpans = styleSpans,
                                markerRanges = markerRanges
                            )
                        }
                        i = closeIdx + 1
                        continue
                    }
                }
            }

            // Empty italic placeholder `**` only if isolated (e.g. cursor just tapped I)
            if (runLen == 2 && allowItalic) {
                val prevIsBlank = (i == rangeStart || text[i - 1].isWhitespace())
                val nextIsBlank = (runEnd == rangeEnd || text[runEnd].isWhitespace())
                if (prevIsBlank && nextIsBlank) {
                    markerRanges.add(MarkdownMarkerRange(i, i + 2))
                }
            }

            i = runEnd
        }
    }

    private fun runEndOfStars(text: String, start: Int, limit: Int): Int {
        var j = start
        while (j < limit && text[j] == '*') j++
        return j
    }

    private fun findClosingStarRun(
        text: String,
        searchStart: Int,
        rangeEnd: Int,
        targetStars: Int,
        allowExtraStars: Boolean
    ): Int {
        var j = searchStart
        while (j < rangeEnd) {
            if (text[j] == '*') {
                val end = runEndOfStars(text, j, rangeEnd)
                val len = end - j
                val matches = if (allowExtraStars) len >= targetStars else len == targetStars
                if (matches && j > searchStart) {
                    return j
                }
                j = end
            } else {
                j++
            }
        }
        return -1
    }

    private fun findClosingSingleItalicStar(text: String, searchStart: Int, rangeEnd: Int): Int {
        var j = searchStart
        while (j < rangeEnd) {
            if (text[j] == '*') {
                val end = runEndOfStars(text, j, rangeEnd)
                val len = end - j
                if (len == 1 && j > searchStart && !text[j - 1].isWhitespace()) {
                    return j
                }
                // Skip over **bold** runs so * never swallows **
                j = end
            } else {
                j++
            }
        }
        return -1
    }

    private fun indexOfIgnoreCase(text: String, needle: String, start: Int, endExclusive: Int): Int {
        val needleLen = needle.length
        if (needleLen == 0 || start + needleLen > endExclusive) return -1
        for (i in start..(endExclusive - needleLen)) {
            if (text.regionMatches(i, needle, 0, needleLen, ignoreCase = true)) {
                return i
            }
        }
        return -1
    }
}
