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
)

/**
 * Reads how the text in the given range looks. Must run while the text is still in the document.
 * Returns null when there's nothing visible to break.
 */
@RequiresEdt
fun captureGlyph(editor: Editor, startOffset: Int, endOffset: Int): CapturedGlyph? {
    val text = editor.document.immutableCharSequence.subSequence(startOffset, endOffset).toString()
    if (text.isBlank() || editor.foldingModel.isOffsetCollapsed(startOffset)) return null

    // Lean towards the character on both sides, so inlays and soft wraps next to it aren't included.
    val start = editor.offsetToPoint2D(startOffset, true, false)
    val end = editor.offsetToPoint2D(endOffset, false, true)
    val width = abs(end.x - start.x)
    if (start.y != end.y || width < 1) return null

    val attributes = attributesAt(editor, startOffset)
    val font = editor.colorsScheme.getFont(EditorFontType.forJavaStyle(attributes.fontType))
    return CapturedGlyph(
        text = text,
        x = min(start.x, end.x),
        y = start.y,
        width = width,
        lineHeight = editor.lineHeight,
        ascent = editor.ascent,
        font = UIUtil.getFontWithFallbackIfNeeded(font, text),
        color = attributes.foregroundColor ?: editor.colorsScheme.defaultForeground,
    )
}

/** Merges lexer colors with the highlighting that code analysis adds on top. */
private fun attributesAt(editor: Editor, offset: Int): TextAttributes {
    val result = TextAttributes()
    val iterator = editor.highlighter.createIterator(offset)
    if (!iterator.atEnd()) iterator.textAttributes?.let { overlay(result, it) }

    val highlighters = ArrayList<RangeHighlighterEx>()
    val models = listOfNotNull((editor as? EditorEx)?.filteredDocumentMarkupModel, editor.markupModel as? MarkupModelEx)
    for (model in models) {
        model.processRangeHighlightersOverlappingWith(offset, offset + 1) {
            if (it.affectedAreaStartOffset <= offset && offset < it.affectedAreaEndOffset) highlighters += it
            true
        }
    }
    highlighters.sortBy { it.layer }
    for (highlighter in highlighters) {
        highlighter.getTextAttributes(editor.colorsScheme)?.let { overlay(result, it) }
    }
    return result
}

private fun overlay(target: TextAttributes, source: TextAttributes) {
    source.foregroundColor?.let { target.foregroundColor = it }
    if (source.fontType != Font.PLAIN) target.fontType = source.fontType
}
