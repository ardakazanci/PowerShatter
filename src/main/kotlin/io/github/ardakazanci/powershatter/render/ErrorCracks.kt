package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.Disposable
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.VisualPosition
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.openapi.editor.markup.CustomHighlighterRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.ui.ColorUtil
import com.intellij.util.ui.TimerUtil
import io.github.ardakazanci.powershatter.engine.Crack
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.Repair
import io.github.ardakazanci.powershatter.engine.Vec
import io.github.ardakazanci.powershatter.engine.growErrorCrack
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import kotlin.math.round
import kotlin.random.Random

/**
 * Cracks on lines with errors. They stay until the error is gone, so each one is a highlighter that the
 * editor draws behind the text and moves along with it. A timer runs only while a crack grows or is repaired.
 */
class ErrorCracks(private val editor: Editor, private val look: () -> Look) : Disposable {
    private val cracks = ArrayList<ErrorCrack>()
    private val timer = TimerUtil.createNamedTimer("Power Shatter errors", FRAME_MILLIS) { onFrame() }
    private var lastFrame = 0L
    private val renderer = CustomHighlighterRenderer { _, highlighter, g -> paint(highlighter, g) }

    /** Cracks that aren't being repaired. */
    val open: List<ErrorCrack> get() = cracks.filter { it.repair == null }
    val isAnimating: Boolean get() = timer.isRunning

    /** Cracks the line around the error at [offset]. A blank line has nothing to crack. */
    fun show(offset: Int) {
        val document = editor.document
        val line = document.getLineNumber(offset)
        val text = document.immutableCharSequence
        var start = document.getLineStartOffset(line)
        var end = document.getLineEndOffset(line)
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start == end) return

        // With soft wraps, only the row with the error cracks.
        val at = offset.coerceIn(start, end)
        val row = editor.offsetToVisualPosition(at).line
        val rowStart = editor.visualPositionToOffset(VisualPosition(row, 0)).coerceIn(start, at)
        val rowEnd = editor.visualPositionToOffset(VisualPosition(row + 1, 0)).let { if (it <= at) end else it.coerceAtMost(end) }

        val left = editor.offsetToPoint2D(rowStart)
        val right = editor.offsetToPoint2D(rowEnd, true, true)
        val width = if (right.y == left.y) right.x - left.x else 0.0
        val shape = growErrorCrack(
            editor.offsetToPoint2D(at).x - left.x, width, editor.lineHeight.toDouble(), Random.Default,
        )
        if (shape.isEmpty()) return
        val highlighter = editor.markupModel.addRangeHighlighter(
            null, start, end, HighlighterLayer.ADDITIONAL_SYNTAX, HighlighterTargetArea.EXACT_RANGE,
        )
        cracks += ErrorCrack(highlighter, rowStart - start, shape, spaceWidth(), editor.lineHeight.toDouble())
        highlighter.customRenderer = renderer
        animate()
    }

    /** Fills [crack] with gold, which then fades away. */
    fun seal(crack: ErrorCrack) {
        if (crack.isDeleted) return remove(crack)
        crack.repair = Repair()
        animate()
    }

    fun remove(crack: ErrorCrack) {
        area(crack)?.let(::repaint)
        cracks -= crack
        crack.highlighter.dispose()
    }

    fun clear() {
        timer.stop()
        cracks.toList().forEach(::remove)
    }

    fun repaintAll() = cracks.forEach { area(it)?.let(::repaint) }

    private fun animate() {
        if (timer.isRunning) return
        lastFrame = System.nanoTime()
        timer.start()
    }

    private fun onFrame() {
        try {
            val now = System.nanoTime()
            advance(((now - lastFrame) / 1e9).coerceAtMost(MAX_FRAME_SECONDS))
            lastFrame = now
        } catch (e: Exception) {
            LOG.warn("Effect stopped", e)
            clear()
        }
    }

    internal fun advance(seconds: Double) {
        for (crack in cracks.toList()) {
            val repair = crack.repair
            if (crack.isDeleted || repair != null && repair.isOver) {
                remove(crack)
            } else if (repair != null) {
                repair.age += seconds
                area(crack)?.let(::repaint)
            } else if (!crack.isGrown) {
                crack.age += seconds
                area(crack)?.let(::repaint)
            }
        }
        if (cracks.all { it.isGrown && it.repair == null }) timer.stop()
    }

    private fun paint(highlighter: RangeHighlighter, g: Graphics) {
        val crack = cracks.firstOrNull { it.highlighter === highlighter } ?: return
        if (crack.isBroken) return
        val g2 = g.create() as Graphics2D
        try {
            val area = area(crack) ?: return
            g2.clip(area)
            if (g2.clipBounds.isEmpty) return
            val zoomX = spaceWidth() / crack.spaceWidth
            val zoomY = editor.lineHeight / crack.lineHeight
            // Start on a whole pixel, so the picture of a grown crack is sharp and doesn't jump.
            val pixels = g2.transform.scaleX
            val origin = origin(crack).let { Vec(round(it.x * pixels) / pixels, round(it.y * pixels) / pixels) }
            val repair = crack.repair
            val painter = CrackPainter(g2, editor.lineHeight, editor.colorsScheme.defaultForeground) {
                Vec(origin.x + it.x * zoomX, origin.y + it.y * zoomY)
            }
            if (crack.isGrown) {
                val style = CrackStyle(
                    look().intensity.mark, zoomX, zoomY, pixels, editor.lineHeight, editor.colorsScheme.defaultForeground,
                )
                val picture = crack.picture?.takeIf { it.style == style } ?: CrackPicture(crack, style).also { crack.picture = it }
                picture.paint(g2, origin, 1 - (repair?.filled ?: 0.0))
            } else {
                painter.paintGlass(crack, look())
            }
            if (repair != null) {
                val isDark = ColorUtil.isDark(editor.colorsScheme.defaultBackground)
                painter.paintGold(crack, repair, look(), isDark, isPlain = cracks.count { it.repair != null } > MAX_SHINY)
            }
        } catch (e: Exception) {
            // The editor is going through its highlighters right now, so this one can't be removed yet.
            crack.isBroken = true
            LOG.warn("Effect skipped", e)
        } finally {
            g2.dispose()
        }
    }

    private fun origin(crack: ErrorCrack): Vec {
        val offset = (crack.highlighter.startOffset + crack.rowStart).coerceAtMost(crack.highlighter.endOffset)
        val point = editor.offsetToPoint2D(offset)
        return Vec(point.x, point.y + editor.lineHeight / 2.0)
    }

    /** The part of the line that the crack can cover, or null if it can't be seen. */
    private fun area(crack: ErrorCrack): Rectangle? {
        if (crack.isDeleted || editor.isDisposed || editor.document.isInBulkUpdate) return null
        if (editor.foldingModel.isOffsetCollapsed(crack.highlighter.startOffset)) return null
        val origin = origin(crack)
        val end = editor.offsetToPoint2D(crack.highlighter.endOffset, true, true)
        val top = origin.y - editor.lineHeight / 2.0
        val grown = crack.width * spaceWidth() / crack.spaceWidth
        // If text was removed, the crack ends with what's left of it.
        val width = if (end.y == top) minOf(grown, end.x - origin.x) else grown
        val edge = editor.lineHeight / 2
        return Rectangle(origin.x.toInt() - edge, top.toInt(), width.toInt() + 2 * edge, editor.lineHeight)
    }

    private fun repaint(area: Rectangle) = editor.contentComponent.repaint(area)

    private fun spaceWidth() = EditorUtil.getPlainSpaceWidth(editor).toDouble()

    override fun dispose() = clear()

    /** The crack of one line. [shape] is relative to the start of its row, at the size the font had when it grew. */
    inner class ErrorCrack internal constructor(
        internal val highlighter: RangeHighlighter,
        internal val rowStart: Int,
        internal val shape: List<Crack>,
        internal val spaceWidth: Double,
        internal val lineHeight: Double,
    ) {
        internal val width = shape.maxOf { crack -> crack.points.maxOf { it.x } }
        internal val grownAt = shape.maxOf { it.reachedAt.last() }
        internal var age = 0.0
        internal var repair: Repair? = null
        internal var isBroken = false
        internal var picture: CrackPicture? = null
        internal val isGrown get() = age > grownAt

        /** Whether the text it was on is gone. */
        val isDeleted: Boolean get() = !highlighter.isValid || highlighter.startOffset == highlighter.endOffset

        val lines: IntRange
            get() = if (isDeleted) IntRange.EMPTY else
                editor.document.getLineNumber(highlighter.startOffset)..editor.document.getLineNumber(highlighter.endOffset)
    }

    private companion object {
        val LOG = logger<ErrorCracks>()
        const val FRAME_MILLIS = 16
        const val MAX_FRAME_SECONDS = 0.05

        /** With more repairs than this at once, for example after adding an import, the gold is drawn without its glow. */
        const val MAX_SHINY = 8
    }
}
