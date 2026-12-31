package io.github.ardakazanci.powershatter.capture

import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.ex.MarkupModelEx
import com.intellij.openapi.editor.ex.RangeHighlighterEx
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.util.concurrency.annotations.RequiresEdt
import com.intellij.util.ui.UIUtil
import java.awt.Color
import java.awt.Font
import java.awt.Rectangle
import kotlin.math.abs
import kotlin.math.min

/** A character as it looked in the editor. The position is in editor content coordinates. */
data class CapturedGlyph(
    val text: String,
    val x: Double,
    val y: Double,
    val width: Double,
    val lineHeight: Int,
    val ascent: Int,
    val font: Font,
    val color: Color,
    /** Where the text started in the document when it was captured. */
    val offset: Int = 0,
)

/**
 * Reads how the text in the given range looks. Must run while the text is still in the document.
 * Returns null when there's nothing visible to break.
 */
@RequiresEdt
fun captureGlyph(editor: Editor, startOffset: Int, endOffset: Int): CapturedGlyph? =
    captureGlyph(editor, startOffset, endOffset, TextStyles(editor, startOffset, endOffset).at(startOffset))

/**
 * Captures the part of a range that's inside [area], one character at a time. When there are more than
 * [limit] characters, neighbors with the same style are captured together. If that's still too many,
 * some are left out evenly, so the cost stays bounded.
 */
@RequiresEdt
fun captureText(editor: Editor, startOffset: Int, endOffset: Int, area: Rectangle, limit: Int): List<CapturedGlyph> {
    val lines = visibleLines(editor, area, startOffset, endOffset).filter { it.startOffset < it.endOffset }
    if (lines.isEmpty() || limit <= 0) return emptyList()
    val characters = lines.map { visibleCharacters(editor, it) }
    val count = characters.sumOf { it.size }
    if (count == 0) return emptyList()

    val styles = TextStyles(editor, lines.first().startOffset, lines.last().endOffset)
    val groupSize = (count + limit - 1) / limit
    val groups = characters.flatMap { group(it, groupSize, styles) }
    return spread(groups, limit).mapNotNull { (range, style) -> captureGlyph(editor, range.first, range.last + 1, style) }
}

/** Joins up to [size] neighbors that look the same. A single blank between them is allowed. */
private fun group(characters: List<IntRange>, size: Int, styles: TextStyles): List<Pair<IntRange, TextStyle>> = buildList {
    var i = 0
    while (i < characters.size) {
        val first = characters[i]
        val style = styles.at(first.first)
        var last = characters[i++]
        var joined = 1
        while (joined < size && i < characters.size) {
            val next = characters[i]
            if (next.first - last.last > 2 || styles.at(next.first) != style) break
            last = next
            joined++
            i++
        }
        add(first.first..last.last to style)
    }
}

/** Keeps at most [limit] items, taken evenly from the whole list. */
internal fun <T> spread(items: List<T>, limit: Int): List<T> =
    if (items.size <= limit) items else List(limit) { items[(it.toLong() * items.size / limit).toInt()] }

/** Offsets of the characters in a line that aren't blank or folded. Some, such as emoji, take two chars. */
private fun visibleCharacters(editor: Editor, line: VisibleLine): List<IntRange> = buildList {
    val text = editor.document.immutableCharSequence
    var offset = line.startOffset
    while (offset < line.endOffset) {
        val fold = editor.foldingModel.getCollapsedRegionAtOffset(offset)
        if (fold != null) {
            offset = maxOf(fold.endOffset, offset + 1)
            continue
        }
        val length = Character.charCount(Character.codePointAt(text, offset))
        if (!text[offset].isWhitespace()) add(offset until offset + length)
        offset += length
    }
}

private fun captureGlyph(editor: Editor, startOffset: Int, endOffset: Int, style: TextStyle): CapturedGlyph? {
    val text = editor.document.immutableCharSequence.subSequence(startOffset, endOffset).toString()
    if (text.isBlank() || editor.foldingModel.isOffsetCollapsed(startOffset)) return null

    // Lean towards the character on both sides, so inlays and soft wraps next to it aren't included.
    val start = editor.offsetToPoint2D(startOffset, true, false)
    val end = editor.offsetToPoint2D(endOffset, false, true)
    val width = abs(end.x - start.x)
    if (start.y != end.y || width < 1) return null

    val font = editor.colorsScheme.getFont(EditorFontType.forJavaStyle(style.fontType))
    return CapturedGlyph(
        text = text,
        x = min(start.x, end.x),
        y = start.y,
        width = width,
        lineHeight = editor.lineHeight,
        ascent = editor.ascent,
        font = UIUtil.getFontWithFallbackIfNeeded(font, text),
        color = style.color,
        offset = startOffset,
    )
}

private data class TextStyle(val color: Color, val fontType: Int)

/** Merges lexer colors with the highlighting that code analysis adds on top. Ask for offsets in order. */
private class TextStyles(private val editor: Editor, startOffset: Int, endOffset: Int) {
    private val iterator = editor.highlighter.createIterator(startOffset)
    private val highlighters = ArrayList<RangeHighlighterEx>()

    init {
        val models = listOfNotNull((editor as? EditorEx)?.filteredDocumentMarkupModel, editor.markupModel as? MarkupModelEx)
        for (model in models) {
            model.processRangeHighlightersOverlappingWith(startOffset, endOffset) {
                highlighters += it
                true
            }
        }
        highlighters.sortBy { it.layer }
    }

    fun at(offset: Int): TextStyle {
        while (!iterator.atEnd() && iterator.end <= offset) iterator.advance()
        val result = TextAttributes()
        if (!iterator.atEnd()) iterator.textAttributes?.let { overlay(result, it) }
        for (highlighter in highlighters) {
            if (offset < highlighter.affectedAreaStartOffset || offset >= highlighter.affectedAreaEndOffset) continue
            highlighter.getTextAttributes(editor.colorsScheme)?.let { overlay(result, it) }
        }
        return TextStyle(result.foregroundColor ?: editor.colorsScheme.defaultForeground, result.fontType)
    }

    private fun overlay(target: TextAttributes, source: TextAttributes) {
        // Skip text that's hidden while its pieces come together, and use the color it really has.
        source.foregroundColor?.takeIf { it.alpha > 0 }?.let { target.foregroundColor = it }
        if (source.fontType != Font.PLAIN) target.fontType = source.fontType
    }
}
