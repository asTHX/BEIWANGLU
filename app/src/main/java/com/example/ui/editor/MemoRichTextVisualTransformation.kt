package com.example.ui.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.model.RichStyleSpan
import com.example.data.model.RichStyleType
import com.example.data.model.RichTextMarkdownParser
import com.example.data.model.RichTextSerializer
import kotlin.math.max
import kotlin.math.min

/**
 * VisualTransformation that renders rich text styling (Bold, Italic, Underline, Highlight)
 * from both persisted [RichStyleSpan]s and inline Markdown (`**bold**`, `*italic*`,
 * `***bold+italic***`, `<u>underline</u>`) directly inside BasicTextField using
 * [OffsetMapping.Identity] so cursor & Chinese IME composition never jump or crash.
 *
 * Declared as a data class over an immutable snapshot list so Compose always invalidates
 * and re-runs [filter] whenever spans or theme colors change.
 */
data class MemoRichTextVisualTransformation(
    private val spans: List<RichStyleSpan>,
    private val markerColor: Color = Color(0x6B6B7280),
    private val italicColor: Color? = null
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annotated = RichTextSerializer.toAnnotatedString(
            text = text.text,
            spans = spans,
            isStrikethroughOverall = false,
            markerColor = markerColor,
            italicColor = italicColor
        )
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

object RichTextEditorHelper {

    /**
     * Finds the range of the character or word under the cursor,
     * ensuring single-word or single-character formatting instead of document-wide changes.
     */
    fun findWordOrCharRangeAt(text: String, pos: Int): TextRange? {
        if (text.isEmpty()) return null
        val safePos = pos.coerceIn(0, text.length)
        val targetIdx = if (safePos >= text.length) text.length - 1 else safePos
        val ch = text[targetIdx]

        if (ch == '\n' || ch == ' ') {
            if (targetIdx > 0 && text[targetIdx - 1] != '\n' && text[targetIdx - 1] != ' ') {
                return findWordOrCharRangeAt(text, targetIdx - 1)
            }
            return null
        }

        // If English alphanumeric: expand to word boundaries
        if (ch.isLetterOrDigit() && ch.code < 128) {
            var s = targetIdx
            while (s > 0 && text[s - 1].isLetterOrDigit() && text[s - 1].code < 128) s--
            var e = targetIdx
            while (e < text.length && text[e].isLetterOrDigit() && text[e].code < 128) e++
            return TextRange(s, e)
        }

        // For Chinese/CJK or punctuation: format the current single character
        return TextRange(targetIdx, targetIdx + 1)
    }

    /**
     * Shifts or shrinks rich text spans when the user types or deletes characters in BasicTextField,
     * so that applied styles stay locked to the intended characters without drifting.
     */
    fun adjustSpansOnTextChange(
        oldText: String,
        newText: String,
        oldSpans: List<RichStyleSpan>,
        cursorPosition: Int
    ): List<RichStyleSpan> {
        val delta = newText.length - oldText.length
        if (delta == 0) return oldSpans

        val newLength = newText.length
        val editPoint = if (delta > 0) cursorPosition - delta else cursorPosition

        val adjusted = mutableListOf<RichStyleSpan>()

        for (span in oldSpans) {
            var s = span.start
            var e = span.end

            if (delta > 0) {
                // Characters inserted
                if (s >= editPoint) {
                    s += delta
                    e += delta
                } else if (e >= editPoint) {
                    // Inside span: expand span
                    e += delta
                }
            } else {
                // Characters deleted: deleted range is [editPoint, editPoint - delta)
                val delStart = editPoint
                val delEnd = editPoint - delta

                if (s >= delEnd) {
                    s += delta
                    e += delta
                } else if (e <= delStart) {
                    // Span is strictly before deleted region: unchanged
                } else {
                    if (s >= delStart && e <= delEnd) {
                        s = delStart
                        e = delStart
                    } else if (s < delStart && e > delEnd) {
                        e += delta
                    } else if (s < delStart && e <= delEnd) {
                        e = delStart
                    } else if (s >= delStart && e > delEnd) {
                        s = delStart
                        e += delta
                    }
                }
            }

            val safeStart = s.coerceIn(0, newLength)
            val safeEnd = e.coerceIn(0, newLength)
            if (safeEnd > safeStart) {
                adjusted.add(RichStyleSpan(safeStart, safeEnd, span.type))
            }
        }

        return mergeAndCleanSpans(adjusted)
    }

    /**
     * Toggles a formatting style (Bold, Italic, Underline, Highlight) on the specified range.
     * Strictly applies only to [start, end) without leaking to unaffected text.
     */
    fun toggleStyleSpan(
        spans: List<RichStyleSpan>,
        selectionStart: Int,
        selectionEnd: Int,
        type: RichStyleType
    ): List<RichStyleSpan> {
        val start = min(selectionStart, selectionEnd)
        val end = max(selectionStart, selectionEnd)
        if (start >= end) {
            return spans
        }

        // Check if selection is already covered by this type
        val existingOfType = spans.filter { it.type == type }
        val isAlreadyCovered = isRangeCovered(existingOfType, start, end)

        val result = mutableListOf<RichStyleSpan>()

        if (isAlreadyCovered) {
            // Remove style from [start, end)
            for (span in spans) {
                if (span.type != type) {
                    result.add(span)
                    continue
                }
                if (span.end <= start || span.start >= end) {
                    result.add(span)
                } else {
                    if (span.start < start) {
                        result.add(RichStyleSpan(span.start, start, span.type))
                    }
                    if (span.end > end) {
                        result.add(RichStyleSpan(end, span.end, span.type))
                    }
                }
            }
        } else {
            // Add style to [start, end)
            result.addAll(spans)
            result.add(RichStyleSpan(start, end, type))
        }

        return mergeAndCleanSpans(result)
    }

    /**
     * Clears all styles in the selected range, or all styles in the document if no selection.
     */
    fun clearStyles(
        spans: List<RichStyleSpan>,
        selectionStart: Int,
        selectionEnd: Int
    ): List<RichStyleSpan> {
        val start = min(selectionStart, selectionEnd)
        val end = max(selectionStart, selectionEnd)
        if (start == end) {
            return emptyList()
        }

        val result = mutableListOf<RichStyleSpan>()
        for (span in spans) {
            if (span.end <= start || span.start >= end) {
                result.add(span)
            } else {
                if (span.start < start) {
                    result.add(RichStyleSpan(span.start, start, span.type))
                }
                if (span.end > end) {
                    result.add(RichStyleSpan(end, span.end, span.type))
                }
            }
        }
        return result
    }

    /**
     * Toggles checklist markers on current line or multiple selected lines.
     * Unchecked: `☐ ` (or `[ ] `)
     * Checked: `☑ ` (or `[x] `)
     */
    fun toggleChecklistAtRange(text: String, start: Int, end: Int): Pair<String, TextRange> {
        val s = min(start, end).coerceIn(0, text.length)
        val e = max(start, end).coerceIn(0, text.length)

        if (text.isEmpty()) {
            return Pair("☐ ", TextRange(2))
        }

        val rangeStartLine = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
        val rangeEndLine = text.indexOf('\n', e).let { if (it == -1) text.length else it }

        val prefixBefore = text.substring(0, rangeStartLine)
        val linesBlock = text.substring(rangeStartLine, rangeEndLine)
        val suffixAfter = text.substring(rangeEndLine)

        val lines = linesBlock.split('\n')
        val updatedLines = lines.map { line ->
            when {
                line == "☐ " || line == "☑ " || line == "[ ] " || line == "[x] " -> ""
                line.startsWith("☐ ") -> "☑ " + line.removePrefix("☐ ")
                line.startsWith("[ ] ") -> "☑ " + line.removePrefix("[ ] ")
                line.startsWith("☑ ") -> "☐ " + line.removePrefix("☑ ")
                line.startsWith("[x] ") -> "☐ " + line.removePrefix("[x] ")
                line.startsWith("• ") -> "☐ " + line.removePrefix("• ")
                else -> "☐ $line"
            }
        }

        val newBlock = updatedLines.joinToString("\n")
        val updatedText = prefixBefore + newBlock + suffixAfter

        val newStart = (s + 2).coerceIn(0, updatedText.length)
        val newEnd = (e + (newBlock.length - linesBlock.length)).coerceIn(newStart, updatedText.length)
        return Pair(updatedText, TextRange(newStart, newEnd))
    }

    /**
     * Toggles bullet point `• ` markers on current line or multiple selected lines.
     */
    fun toggleBulletAtRange(text: String, start: Int, end: Int): Pair<String, TextRange> {
        val s = min(start, end).coerceIn(0, text.length)
        val e = max(start, end).coerceIn(0, text.length)

        if (text.isEmpty()) {
            return Pair("• ", TextRange(2))
        }

        val rangeStartLine = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
        val rangeEndLine = text.indexOf('\n', e).let { if (it == -1) text.length else it }

        val prefixBefore = text.substring(0, rangeStartLine)
        val linesBlock = text.substring(rangeStartLine, rangeEndLine)
        val suffixAfter = text.substring(rangeEndLine)

        val lines = linesBlock.split('\n')
        val updatedLines = lines.map { line ->
            when {
                line.startsWith("• ") -> line.removePrefix("• ")
                line.startsWith("☐ ") -> "• " + line.removePrefix("☐ ")
                line.startsWith("☑ ") -> "• " + line.removePrefix("☑ ")
                line.startsWith("[ ] ") -> "• " + line.removePrefix("[ ] ")
                line.startsWith("[x] ") -> "• " + line.removePrefix("[x] ")
                else -> "• $line"
            }
        }

        val newBlock = updatedLines.joinToString("\n")
        val updatedText = prefixBefore + newBlock + suffixAfter

        val newStart = (s + 2).coerceIn(0, updatedText.length)
        val newEnd = (e + (newBlock.length - linesBlock.length)).coerceIn(newStart, updatedText.length)
        return Pair(updatedText, TextRange(newStart, newEnd))
    }

    /**
     * Automatic continuation of checklists and bullet points when user presses Enter,
     * or escapes the list when pressing Enter on an empty list item.
     */
    fun handleAutoListContinuation(oldText: String, newText: String, cursor: Int): Pair<String, Int>? {
        if (newText.length != oldText.length + 1) return null
        if (cursor <= 0 || cursor > newText.length) return null
        if (newText[cursor - 1] != '\n') return null

        val prevLineStart = newText.lastIndexOf('\n', cursor - 2).let { if (it == -1) 0 else it + 1 }
        val prevLine = newText.substring(prevLineStart, cursor - 1)

        // Empty list item escape: if previous line was just "☐ " or "• ", remove it and return blank line
        if (prevLine == "☐ " || prevLine == "• " || prevLine == "[ ] " || prevLine == "☑ ") {
            val updated = newText.substring(0, prevLineStart) + newText.substring(cursor)
            val newCursor = prevLineStart.coerceIn(0, updated.length)
            return Pair(updated, newCursor)
        }

        // List continuation
        val prefix = when {
            prevLine.startsWith("☐ ") || prevLine.startsWith("☑ ") -> "☐ "
            prevLine.startsWith("[ ] ") || prevLine.startsWith("[x] ") -> "☐ "
            prevLine.startsWith("• ") -> "• "
            else -> null
        } ?: return null

        val updated = newText.substring(0, cursor) + prefix + newText.substring(cursor)
        val newCursor = cursor + prefix.length
        return Pair(updated, newCursor)
    }

    private fun isRangeCovered(spans: List<RichStyleSpan>, start: Int, end: Int): Boolean {
        if (spans.isEmpty() || start >= end) return false
        return spans.any { it.start <= start && it.end >= end }
    }

    private fun mergeAndCleanSpans(spans: List<RichStyleSpan>): List<RichStyleSpan> {
        if (spans.isEmpty()) return emptyList()
        val grouped = spans.groupBy { it.type }
        val result = mutableListOf<RichStyleSpan>()

        for ((type, list) in grouped) {
            val sorted = list.sortedBy { it.start }
            var currentStart = -1
            var currentEnd = -1

            for (span in sorted) {
                if (span.end <= span.start) continue
                if (currentStart == -1) {
                    currentStart = span.start
                    currentEnd = span.end
                } else if (span.start <= currentEnd) {
                    currentEnd = max(currentEnd, span.end)
                } else {
                    result.add(RichStyleSpan(currentStart, currentEnd, type))
                    currentStart = span.start
                    currentEnd = span.end
                }
            }
            if (currentStart != -1 && currentEnd > currentStart) {
                result.add(RichStyleSpan(currentStart, currentEnd, type))
            }
        }

        return result.sortedBy { it.start }
    }

    /**
     * Toggles inline Markdown formatting (`**bold**`, `*italic*`, `<u>underline</u>`) cleanly
     * around the current selection or inserts a paired delimiter with the cursor dead-center
     * (`**|**`, `*|*`, `<u>|</u>`) when the selection is empty.
     * Supports stacking (`***bold+italic***`, `**<u>bold+underline</u>**`) and symmetric unwrapping.
     */
    fun toggleInlineMarkdownFormat(
        value: TextFieldValue,
        styleType: RichStyleType
    ): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(0, text.length)
        val before = text.substring(0, start)
        val selected = text.substring(start, end)
        val after = text.substring(end)

        return when (styleType) {
            RichStyleType.UNDERLINE -> {
                if (selected.length >= 7 &&
                    selected.startsWith("<u>", ignoreCase = true) &&
                    selected.endsWith("</u>", ignoreCase = true)
                ) {
                    val inner = selected.substring(3, selected.length - 4)
                    TextFieldValue(
                        text = before + inner + after,
                        selection = TextRange(start, start + inner.length)
                    )
                } else if (before.endsWith("<u>", ignoreCase = true) &&
                    after.startsWith("</u>", ignoreCase = true)
                ) {
                    val newText = before.dropLast(3) + selected + after.drop(4)
                    TextFieldValue(
                        text = newText,
                        selection = TextRange(start - 3, end - 3)
                    )
                } else {
                    val newText = before + "<u>" + selected + "</u>" + after
                    TextFieldValue(
                        text = newText,
                        selection = TextRange(start + 3, end + 3)
                    )
                }
            }
            RichStyleType.BOLD, RichStyleType.ITALIC -> {
                val isBold = styleType == RichStyleType.BOLD
                val tokenLen = if (isBold) 2 else 1
                val token = if (isBold) "**" else "*"

                // 1. If non-empty selection itself includes wrapping markers, unwrap cleanly
                if (selected.isNotEmpty()) {
                    val leadStars = countLeadingStars(selected)
                    val trailStars = countTrailingStars(selected)
                    val innerPaired = min(leadStars, trailStars)
                    val hasInnerContent = leadStars + trailStars < selected.length
                    val shouldUnwrapInside = if (isBold) {
                        hasInnerContent && innerPaired >= 2
                    } else {
                        hasInnerContent && (innerPaired % 2 == 1)
                    }
                    if (shouldUnwrapInside) {
                        val inner = selected.substring(tokenLen, selected.length - tokenLen)
                        return TextFieldValue(
                            text = before + inner + after,
                            selection = TextRange(start, start + inner.length)
                        )
                    }
                }

                // 2. Check symmetric star counts immediately outside [start, end)
                val leftStars = countTrailingStars(before)
                val rightStars = countLeadingStars(after)
                val pairedOutside = min(leftStars, rightStars)
                val isWrappedOutside = if (isBold) {
                    pairedOutside >= 2
                } else {
                    pairedOutside % 2 == 1
                }

                if (isWrappedOutside) {
                    val newText = before.dropLast(tokenLen) + selected + after.drop(tokenLen)
                    TextFieldValue(
                        text = newText,
                        selection = TextRange(start - tokenLen, end - tokenLen)
                    )
                } else {
                    val newText = before + token + selected + token + after
                    TextFieldValue(
                        text = newText,
                        selection = TextRange(start + tokenLen, end + tokenLen)
                    )
                }
            }
            RichStyleType.HIGHLIGHT -> value
        }
    }

    /**
     * Computes which rich styles are active at the current cursor/selection by inspecting
     * both inline Markdown structure (including empty typing pairs `**|**`, `*|*`, `<u>|</u>`)
     * and persisted [RichStyleSpan]s.
     */
    fun resolveActiveStylesAtSelection(
        value: TextFieldValue,
        spans: List<RichStyleSpan>,
        pendingHighlight: Boolean = false
    ): Set<RichStyleType> {
        val result = mutableSetOf<RichStyleType>()
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(0, text.length)
        val parsedSpans = RichTextMarkdownParser.parse(text).styleSpans
        val combined = if (spans.isEmpty()) parsedSpans else parsedSpans + spans

        if (start < end) {
            for (type in RichStyleType.entries) {
                if (combined.any { it.type == type && it.start <= start && it.end >= end }) {
                    result.add(type)
                }
            }
        } else {
            val cursor = start
            for (type in RichStyleType.entries) {
                if (combined.any { it.type == type && cursor in it.start..it.end }) {
                    result.add(type)
                }
            }
        }

        // Also inspect immediate surrounding delimiters (handles empty pairs `**|**`, `*|*`, `<u>|</u>`)
        val before = text.substring(0, start)
        val after = text.substring(end)
        val pairedStars = min(countTrailingStars(before), countLeadingStars(after))
        if (pairedStars >= 2) result.add(RichStyleType.BOLD)
        if (pairedStars % 2 == 1) result.add(RichStyleType.ITALIC)
        if (before.endsWith("<u>", ignoreCase = true) && after.startsWith("</u>", ignoreCase = true)) {
            result.add(RichStyleType.UNDERLINE)
        }
        if (pendingHighlight) result.add(RichStyleType.HIGHLIGHT)

        return result
    }

    private fun countLeadingStars(s: String): Int {
        var c = 0
        while (c < s.length && s[c] == '*') c++
        return c
    }

    private fun countTrailingStars(s: String): Int {
        var c = 0
        var i = s.length - 1
        while (i >= 0 && s[i] == '*') {
            c++
            i--
        }
        return c
    }
}
