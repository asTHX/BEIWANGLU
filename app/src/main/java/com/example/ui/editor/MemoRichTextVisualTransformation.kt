package com.example.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.model.RichStyleSpan
import com.example.data.model.RichStyleType
import com.example.data.model.RichTextSerializer
import kotlin.math.max
import kotlin.math.min

/**
 * VisualTransformation that renders rich text styling (Bold, Italic, Underline, Highlight)
 * directly inline in BasicTextField using OffsetMapping.Identity, avoiding duplicate preview boxes.
 */
class MemoRichTextVisualTransformation(
    private val spans: List<RichStyleSpan>
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annotated = RichTextSerializer.toAnnotatedString(
            text = text.text,
            spans = spans,
            isStrikethroughOverall = false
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
}
