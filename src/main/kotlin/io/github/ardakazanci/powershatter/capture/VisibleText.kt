package io.github.ardakazanci.powershatter.capture

import com.intellij.openapi.editor.Editor
import com.intellij.util.concurrency.annotations.RequiresEdt
import io.github.ardakazanci.powershatter.engine.Ledge
import java.awt.Point
import java.awt.Rectangle

/** The part of a visual line that's inside the visible area. */
internal class VisibleLine(val y: Int, val startOffset: Int, val endOffset: Int)

/** Visual lines in [area] that overlap the given offsets. The cost depends on the area, not on the file. */
internal fun visibleLines(
    editor: Editor, area: Rectangle, startOffset: Int = 0, endOffset: Int = editor.document.textLength,
): List<VisibleLine> {
    if (area.isEmpty) return emptyList()
    val first = maxOf(editor.yToVisualLine(area.y), editor.offsetToVisualLine(startOffset, false))
    val last = minOf(editor.yToVisualLine(area.y + area.height - 1), editor.offsetToVisualLine(endOffset, true))
    return (first..last).map { line ->
        val y = editor.visualLineToY(line)
        fun offsetAt(x: Int) = editor.visualPositionToOffset(editor.xyToVisualPosition(Point(x, y)))
        VisibleLine(y, maxOf(offsetAt(area.x), startOffset), minOf(offsetAt(area.x + area.width), endOffset))
    }
}

/** The tops of the lines in [area], from [top] to [bottom], that pieces can bounce off. */
@RequiresEdt
fun textLedges(editor: Editor, area: Rectangle, top: Double, bottom: Double): List<Ledge> {
    val text = editor.document.immutableCharSequence
    val from = top.toInt().coerceAtLeast(area.y)
    val below = Rectangle(area.x, from, area.width, minOf(bottom.toInt(), area.y + area.height) - from)
    return visibleLines(editor, below).mapNotNull { line ->
        val offsets = line.startOffset until line.endOffset
        val first = offsets.firstOrNull { !text[it].isWhitespace() } ?: return@mapNotNull null
        val last = offsets.last { !text[it].isWhitespace() }
        Ledge(
            left = editor.offsetToPoint2D(first, true, false).x,
            right = editor.offsetToPoint2D(last + 1, false, true).x,
            // Letters start a little below the top of the line.
            top = line.y + editor.ascent * 0.25,
        )
    }
}
